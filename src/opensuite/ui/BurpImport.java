package opensuite.ui;

import opensuite.core.*;

import javax.swing.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Import a Burp Suite XML export into the session history.
 *
 * Burp's own .burp project file is a closed format no third-party tool can
 * read, so the bridge is the export Burp itself offers: select history items,
 * right-click, "Export Items", save as XML. This reads that file and adds
 * every request and response to the shared store, so the imported traffic
 * shows up in the proxy history, the Logger and the site map like any other.
 */
public final class BurpImport {
    private BurpImport() {}

    public static void importDialog(SuiteContext ctx, java.awt.Component parent) {
        JFileChooser fc = new opensuite.ui.FileChooser();
        fc.setDialogTitle("import from burp");
        if (fc.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) return;
        File file = fc.getSelectedFile();
        importAsync(ctx, parent, file, n -> {
            ctx.alert("suite", "imported " + n + " items from " + file.getName());
            JOptionPane.showMessageDialog(parent,
                    "Import completed. " + n + " history items loaded from the Burp export.",
                    "import from burp", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    /** What kind of file the user chose: an export this tool reads, a project, or something else. */
    enum Kind { BURP_XML, SUITE_PROJECT, BURP_PROJECT, UNKNOWN }

    /**
     * Decide what a chosen file is by its first bytes. An Open Suite project is
     * a zip; a Burp export is XML; Burp's own project file is neither, which is
     * how we recognise it to explain the way in (export as XML in Burp first).
     */
    static Kind sniff(File f) throws IOException {
        byte[] head = new byte[16];
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            int n = in.read(head);
            if (n < 4) return Kind.UNKNOWN;
        }
        if (head[0] == 'P' && head[1] == 'K') return Kind.SUITE_PROJECT;
        int i = 0;
        // Skip a UTF-8 BOM and whitespace before the first tag.
        if (head[0] == (byte) 0xEF && head[1] == (byte) 0xBB && head[2] == (byte) 0xBF) i = 3;
        while (i < head.length && Character.isWhitespace(head[i] & 0xFF)) i++;
        if (i < head.length && head[i] == '<') return Kind.BURP_XML;
        // Burp writes its own project files as a SQLite database; older ones
        // as Java serialisation. Either way we cannot read them, but we can
        // recognise them to point at the way in.
        boolean sqlite = head[0] == 'S' && head[1] == 'Q' && head[2] == 'L';
        boolean serialized = (head[0] & 0xFF) == 0xAC && (head[1] & 0xFF) == 0xED;
        return sqlite || serialized ? Kind.BURP_PROJECT : Kind.UNKNOWN;
    }

    private static void explain(Kind kind, File file, java.awt.Component parent) {
        switch (kind) {
            case SUITE_PROJECT -> JOptionPane.showMessageDialog(parent,
                    "This is an Open Suite project file.\nUse Project > Import project file to open it.",
                    "import from burp", JOptionPane.INFORMATION_MESSAGE);
            case BURP_PROJECT, UNKNOWN -> JOptionPane.showMessageDialog(parent,
                    "This does not look like a Burp XML export."
                            + (kind == Kind.BURP_PROJECT
                               ? " It looks like a Burp Suite project file, whose format is closed:\n"
                                 + "no other tool can read it directly.\n\n"
                                 + "In Burp Suite, select the history items, right-click, choose\n"
                                 + "\"Export Items\", save as XML, and import that file here."
                               : "Expected a Burp \"Export Items\" XML file."),
                    "import from burp", kind == Kind.BURP_PROJECT
                            ? JOptionPane.WARNING_MESSAGE : JOptionPane.ERROR_MESSAGE);
            default -> {}
        }
    }

    /**
     * Import off the event thread, with a small progress dialog, so a large
     * export never freezes the window. {@code onDone} runs on the event thread
     * with the number of history items imported.
     */
    public static void importAsync(SuiteContext ctx, java.awt.Component parent, File file,
                                   java.util.function.IntConsumer onDone) {
        Kind k = Kind.UNKNOWN;
        try { k = sniff(file); } catch (Exception ignored) {}
        final Kind kind = k;
        if (kind != Kind.BURP_XML) { explain(kind, file, parent); return; }

        java.awt.Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        if (owner == null && parent instanceof java.awt.Window w) owner = w;
        final JDialog progress = new JDialog(owner, "Importing from Burp", java.awt.Dialog.ModalityType.MODELESS);
        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true);
        JLabel label = Ui.label("Reading " + file.getName() + " (" + (file.length() / (1024 * 1024)) + " MB)...");
        JPanel body = new JPanel(new java.awt.BorderLayout(0, 8));
        body.setBorder(Ui.pad(16, 20, 16, 20));
        body.add(label, java.awt.BorderLayout.NORTH);
        body.add(bar, java.awt.BorderLayout.CENTER);
        progress.setContentPane(body);
        progress.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        progress.pack();
        progress.setSize(Math.max(380, progress.getWidth()), progress.getHeight());
        progress.setLocationRelativeTo(owner);
        progress.setVisible(true);

        Thread t = new Thread(() -> {
            int n = -1;
            Exception failure = null;
            try { n = importAll(ctx, file); } catch (Exception e) { failure = e; }
            final int count = n;
            final Exception err = failure;
            SwingUtilities.invokeLater(() -> {
                progress.dispose();
                if (err != null) {
                    JOptionPane.showMessageDialog(parent, "An error occurred: " + err.getMessage(),
                            "error", JOptionPane.ERROR_MESSAGE);
                } else if (onDone != null) {
                    onDone.accept(count);
                }
            });
        }, "burp-import");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Read every {@code <item>} in the export and add it to the session
     * history. Returns the number of items added. Adds one by one through
     * {@link MessageStore#add}, so the proxy history, Logger and site map all
     * fill in live; the restoring flag keeps the proxy quiet about the site
     * map growing, as with a project import.
     */
    public static int importAll(SuiteContext ctx, File file) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        dbf.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        Document doc = dbf.newDocumentBuilder().parse(file);
        NodeList items = doc.getElementsByTagName("item");
        int added = 0;
        ctx.setRestoring(true);
        try {
            for (int i = 0; i < items.getLength(); i++) {
                Element item = (Element) items.item(i);
                LogEntry e = entry(item);
                if (e == null) continue;
                ctx.store().add(e);
                added++;
            }
        } finally {
            ctx.setRestoring(false);
        }
        return added;
    }

    /** One {@code <item>} to a history entry, or null when the item has no readable request. */
    private static LogEntry entry(Element item) {
        String method = text(item, "method", "").trim();
        byte[] request = payload(item, "request");
        if (request == null || request.length == 0) {
            // A rare export without the raw request: rebuild the head from the fields.
            String url = text(item, "url", "").trim();
            if (url.isEmpty() && method.isEmpty()) return null;
            String head = method + " " + target(item) + " HTTP/1.1\r\nHost: "
                    + text(item, "host", "unknown").trim() + "\r\n\r\n";
            request = head.getBytes(StandardCharsets.ISO_8859_1);
        }
        String host = text(item, "host", "unknown").trim();
        if (host.isEmpty()) host = "unknown";
        int port = port(item);
        boolean secure = "https".equalsIgnoreCase(text(item, "protocol", "").trim());
        LogEntry e = new LogEntry("proxy", new HttpService(host, port, secure), new HttpMessage(request));
        byte[] response = payload(item, "response");
        if (response != null && response.length > 0) e.setResponse(new HttpMessage(response));
        String hostIp = attr(textEl(item, "host"), "ip");
        if (hostIp != null && !hostIp.isBlank()) e.setRemoteIp(hostIp);
        String comment = text(item, "comment", "").trim();
        if (!comment.isEmpty()) e.setNotes(comment);
        return e;
    }

    /** The request target: the path field, or the path part of the url. */
    private static String target(Element item) {
        String p = text(item, "path", "").trim();
        if (!p.isEmpty()) return p;
        String url = text(item, "url", "").trim();
        int s = url.indexOf("//");
        int slash = s < 0 ? -1 : url.indexOf('/', s + 2);
        return slash < 0 ? "/" : url.substring(slash);
    }

    private static int port(Element item) {
        String p = text(item, "port", "").trim();
        try { return Integer.parseInt(p); } catch (NumberFormatException e) {
            return "https".equalsIgnoreCase(text(item, "protocol", "").trim()) ? 443 : 80;
        }
    }

    /**
     * A request or response payload: base64-decoded when the export says so
     * (Burp's default), otherwise the raw escaped text as bytes. Empty and
     * missing elements come back as null.
     */
    private static byte[] payload(Element item, String tag) {
        Element el = textEl(item, tag);
        if (el == null) return null;
        String body = el.getTextContent();
        if (body == null || body.isEmpty()) return null;
        if ("true".equalsIgnoreCase(el.getAttribute("base64"))) {
            try { return Base64.getMimeDecoder().decode(body); }
            catch (IllegalArgumentException e) { return null; }
        }
        return body.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Element textEl(Element parent, String tag) {
        NodeList kids = parent.getElementsByTagName(tag);
        return kids.getLength() == 0 ? null : (Element) kids.item(0);
    }

    private static String text(Element parent, String tag, String fallback) {
        Element el = textEl(parent, tag);
        return el == null ? fallback : el.getTextContent();
    }

    private static String attr(Element el, String name) {
        return el == null ? null : el.getAttribute(name);
    }
}
