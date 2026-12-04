package opensuite.ui;

import opensuite.core.Bytes;
import opensuite.core.HttpMessage;
import opensuite.core.HttpService;
import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.util.ArrayList;
import java.util.List;

/** The message editor's right-click menu: its items in the reference's order, and the request a pasted URL makes. */
public final class EditorMenuTest {

    private static List<String> labels(JPopupMenu menu) {
        List<String> out = new ArrayList<>();
        for (java.awt.Component c : menu.getComponents()) out.add(c instanceof JMenuItem mi ? mi.getText() : "-");
        return out;
    }

    public void run() {
        Harness.suite("editor menu");

        Harness.test("an editable request has the reference's editing and saving items, in its order", () -> {
            List<String>[] got = new List[1];
            try {
                javax.swing.SwingUtilities.invokeAndWait(() -> {
                    MessageEditor ed = new MessageEditor(null, MessageEditor.REQUEST, true);
                    ed.setMessage(new HttpService("a.test", 443, true), new HttpMessage(Bytes.bytes("GET /p?x=1 HTTP/1.1\r\nHost: a.test\r\n\r\n")));
                    ed.setToolDocs("Repeater");
                    ed.setHistorySaver(() -> { });
                    got[0] = labels(ed.buildMenu());
                });
            } catch (Exception e) { throw new RuntimeException(e); }
            Expect.equal(got[0], List.of(
                    "Request in browser", "-",
                    "Change request method", "Cut", "Paste host / URL as request", "Copy", "Copy prettified",
                    "Save selected text to file", "Paste", "Paste text from file", "URL-encode as you type",
                    "Convert selection", "Change body encoding", "-",
                    "Save entire history", "Copy URL", "Copy as curl command (bash)", "Save item", "-",
                    "Message editor documentation", "Repeater documentation"), "items");
        });

        Harness.test("a host or a URL becomes a GET for it; other text does not", () -> {
            Expect.equal(new String(MessageEditor.requestFor("https://a.test/x/y?q=1").raw()), "GET /x/y?q=1 HTTP/1.1\r\nHost: a.test\r\n\r\n", "url");
            Expect.equal(new String(MessageEditor.requestFor("a.test:8080").raw()), "GET / HTTP/1.1\r\nHost: a.test:8080\r\n\r\n", "host and port");
            Expect.isTrue(MessageEditor.requestFor("two words") == null, "not an address");
            Expect.isTrue(MessageEditor.requestFor("ftp://a.test/") == null, "not http");
        });
    }
}
