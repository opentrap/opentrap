package opensuite.engine;

import opensuite.spider.Cdp;
import opensuite.spider.Cdp.JsonValue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks at the pages open in the engine's own browsers, for the Live crawl
 * view. The engine drives a headless browser when it logs in and when it
 * crawls pages built by JavaScript; this takes a picture of the page that
 * browser has open, as the browser itself drew it, so what is shown is what the
 * scan is really seeing and not a second visit to the application.
 *
 * <p>The browsers are started with a debugging port on this machine only. They
 * are found as children of the engine's process, and a picture is asked of each
 * page over that port. Nothing is sent to the application.
 */
public final class CrawlWatch {

    /** The browser argument that lets a page be looked at. The port is picked by the system, on this machine only. */
    public static final String PORT_ARG = "--remote-debugging-port=0";

    /** One look: the page a browser has open, with how many browsers are at work. */
    public record Frame(BufferedImage image, String url, String title, int pages) {}

    /** The size the engine's browsers open at. Their default is 800 by 600, which most pages treat as a small screen. */
    public static final String WINDOW_ARG = "--window-size=1366,768";

    private static final Pattern DATA_DIR = Pattern.compile("--user-data-dir=(\\S+)");
    private static final long EVERY_MS = 600;

    private final java.util.function.Supplier<ZapEngine> engine;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
    private final Map<String, Cdp> open = new HashMap<>();          // by a page's socket address
    private final Map<String, String> lastUrl = new HashMap<>();    // by a page's id
    private final Map<String, Long> movedAt = new HashMap<>();      // by a page's id
    private volatile boolean stopped;

    public CrawlWatch(java.util.function.Supplier<ZapEngine> engine) { this.engine = engine; }

    /** Have the engine start its browsers so that their pages can be looked at. */
    public static void arm(ZapApi api) {
        try { api.setBrowserArgument(PORT_ARG, true); } catch (Exception ignore) { /* the view stays empty */ }
        // A window the size of an ordinary desktop one, so a page is laid out and shown as it usually looks.
        try { api.setBrowserArgument(WINDOW_ARG, true); } catch (Exception ignore) { /* the browser keeps its small default */ }
    }

    /**
     * Keep looking, while it is wanted, and hand each look to the sink: a
     * frame, or null when no browser has a page open.
     */
    public void start(BooleanSupplier wanted, Consumer<Frame> sink) {
        Thread t = new Thread(() -> {
            boolean showing = false;
            while (!stopped) {
                try {
                    if (wanted.getAsBoolean()) {
                        Frame f = look();
                        if (f != null || showing) sink.accept(f);
                        showing = f != null;
                    } else if (showing || !open.isEmpty()) {
                        closeAll();
                        if (showing) sink.accept(null);
                        showing = false;
                    }
                    Thread.sleep(EVERY_MS);
                } catch (InterruptedException e) {
                    return;
                } catch (RuntimeException e) {
                    opensuite.core.Debug.log("crawl watch: " + e);
                }
            }
        }, "crawl-watch");
        t.setDaemon(true);
        t.start();
    }

    public void stop() { stopped = true; closeAll(); }

    /** The debugging ports of the engine's browsers that are running now. */
    List<Integer> ports() {
        List<Integer> out = new ArrayList<>();
        ZapEngine e = engine.get();
        if (e == null) return out;
        for (ProcessHandle h : e.descendants()) {
            Integer port = portOf(commandLine(h));
            if (port != null) out.add(port);
        }
        return out;
    }

    /**
     * A process's command line. A browser rewrites its own once it is running,
     * and what Java reports is then cut down to the program's path, so on Linux
     * it is read from the system as it stands.
     */
    static String commandLine(ProcessHandle h) {
        try {
            byte[] raw = Files.readAllBytes(Path.of("/proc", Long.toString(h.pid()), "cmdline"));
            if (raw.length > 0) return new String(raw, java.nio.charset.StandardCharsets.UTF_8).replace('\0', ' ');
        } catch (Exception ignore) { /* not Linux, or the process has gone */ }
        return h.info().commandLine().orElse("");
    }

    /** The port a browser started with this command line is listening on, or null if it is not one of ours to watch. */
    static Integer portOf(String commandLine) {
        if (!commandLine.contains(PORT_ARG) || commandLine.contains("--type=")) return null;
        Matcher m = DATA_DIR.matcher(commandLine);
        if (!m.find()) return null;
        try {
            // The browser writes the port it was given on the first line of this file.
            List<String> lines = Files.readAllLines(Path.of(m.group(1), "DevToolsActivePort"));
            return lines.isEmpty() ? null : Integer.valueOf(lines.get(0).trim());
        } catch (Exception e) {
            return null;   // not written yet, or the browser has gone
        }
    }

    /** One page a browser has open. */
    record Page(String id, String url, String title, String socket) {}

    /** The application pages among a browser's list of what it has open. */
    static List<Page> pagesIn(String json) {
        List<Page> out = new ArrayList<>();
        JsonValue root;
        try { root = JsonValue.parse(json); } catch (RuntimeException e) { return out; }
        if (!root.isArray()) return out;
        for (JsonValue t : root.asArray()) {
            String url = ZapApi.str(t, "url");
            if (!"page".equals(ZapApi.str(t, "type")) || url == null || !url.startsWith("http")) continue;
            String socket = ZapApi.str(t, "webSocketDebuggerUrl");
            if (socket == null || socket.isEmpty()) continue;
            out.add(new Page(ZapApi.str(t, "id"), url, ZapApi.str(t, "title"), socket));
        }
        return out;
    }

    /** Look once. Null when no browser has an application page open. */
    public synchronized Frame look() {
        List<Page> pages = new ArrayList<>();
        for (int port : ports()) {
            try {
                HttpRequest rq = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/json/list"))
                        .timeout(Duration.ofSeconds(1)).build();
                pages.addAll(pagesIn(http.send(rq, HttpResponse.BodyHandlers.ofString()).body()));
            } catch (Exception ignore) { /* that browser has just closed */ }
        }
        // Let go of pages that have closed.
        Set<String> live = new HashSet<>();
        for (Page p : pages) live.add(p.socket());
        for (String s : new ArrayList<>(open.keySet())) if (!live.contains(s)) { quiet(open.remove(s)); }
        if (pages.isEmpty()) { lastUrl.clear(); movedAt.clear(); return null; }

        // Show the page that moved last: with several browsers at work, that is where the crawl is.
        long now = System.currentTimeMillis();
        Page pick = null;
        long newest = Long.MIN_VALUE;
        for (Page p : pages) {
            if (!p.url().equals(lastUrl.put(p.id(), p.url()))) movedAt.put(p.id(), now);
            long at = movedAt.getOrDefault(p.id(), 0L);
            if (at > newest) { newest = at; pick = p; }
        }
        try {
            Cdp cdp = open.get(pick.socket());
            if (cdp == null) { cdp = Cdp.connect(pick.socket()); open.put(pick.socket(), cdp); }
            String data = cdp.send("Page.captureScreenshot", "{\"format\":\"jpeg\",\"quality\":72}").get("data").asString();
            BufferedImage img = javax.imageio.ImageIO.read(new ByteArrayInputStream(java.util.Base64.getDecoder().decode(data)));
            return img == null ? null : new Frame(img, pick.url(), pick.title() == null ? "" : pick.title(), pages.size());
        } catch (RuntimeException | java.io.IOException e) {
            quiet(open.remove(pick.socket()));
            return null;
        }
    }

    private synchronized void closeAll() {
        for (Cdp c : open.values()) quiet(c);
        open.clear();
        lastUrl.clear();
        movedAt.clear();
    }

    private static void quiet(Cdp c) {
        if (c == null) return;
        try { c.close(); } catch (RuntimeException ignore) { }
    }
}
