package opensuite.proxy;

import opensuite.core.Debug;
import opensuite.spider.Cdp;
import opensuite.spider.Cdp.JsonValue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shows the start page in every new tab of the built-in browser, as it is
 * shown in the first.
 *
 * The browser is started with a private control channel: two pipes that only
 * this process holds, never a network port. Over it Open Suite is told when
 * a tab opens on the browser's own new-tab page and sends that tab to the
 * start page instead. Nothing else is asked of the channel.
 *
 * Where the channel cannot be set up (no shell, no named pipes), the caller
 * starts the browser the plain way and new tabs keep the browser's own page.
 */
final class NewTabPage {

    private NewTabPage() {}

    /** True for the addresses the browser gives its own new-tab page. */
    static boolean isNewTab(String url) {
        if (url == null) return false;
        String u = url.trim().toLowerCase(java.util.Locale.ROOT);
        return u.equals("chrome://newtab/") || u.equals("chrome://newtab")
                || u.startsWith("chrome://new-tab-page") || u.startsWith("chrome-search://local-ntp");
    }

    /** The command that starts the browser with the two pipes on the descriptors it reads its control channel from. */
    static List<String> wrapped(List<String> cmd) {
        List<String> out = new ArrayList<>();
        out.add("/bin/sh");
        out.add("-c");
        out.add("exec \"$@\" 3<\"$OPENSUITE_PIPE_IN\" 4>\"$OPENSUITE_PIPE_OUT\"");
        out.add("sh");
        out.add(cmd.get(0));
        out.add("--remote-debugging-pipe");
        out.addAll(cmd.subList(1, cmd.size()));
        return out;
    }

    /**
     * Start the browser with the channel, or return null when that cannot be
     * done here, having started nothing.
     */
    static Process start(List<String> cmd, File errors, String startPage) {
        if (!new File("/bin/sh").canExecute()) return null;
        Path dir = null;
        try {
            dir = Files.createTempDirectory("opensuite-browser-pipe");
            File in = dir.resolve("in").toFile(), out = dir.resolve("out").toFile();
            Process mk = new ProcessBuilder("mkfifo", "-m", "600", in.getPath(), out.getPath())
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (mk.waitFor() != 0) { tidy(dir); return null; }
            ProcessBuilder pb = new ProcessBuilder(wrapped(cmd))
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(errors);
            pb.environment().put("OPENSUITE_PIPE_IN", in.getPath());
            pb.environment().put("OPENSUITE_PIPE_OUT", out.getPath());
            Process started = pb.start();
            final Path used = dir;
            Thread t = new Thread(() -> serve(started, in, out, used, startPage), "opensuite-new-tab");
            t.setDaemon(true);
            t.start();
            return started;
        } catch (IOException | RuntimeException e) {
            Debug.log("new-tab channel not available: " + e);
            if (dir != null) tidy(dir);
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (dir != null) tidy(dir);
            return null;
        }
    }

    private static void tidy(Path dir) {
        try { Files.deleteIfExists(dir.resolve("in")); Files.deleteIfExists(dir.resolve("out")); Files.deleteIfExists(dir); }
        catch (IOException ignored) { }
    }

    private static void serve(Process browser, File in, File out, Path dir, String startPage) {
        // The shell opens the pipes in this order, each open waiting for its other end.
        try (OutputStream to = new FileOutputStream(in); InputStream from = new FileInputStream(out)) {
            tidy(dir);   // both ends are open: the names are no longer needed
            AtomicInteger ids = new AtomicInteger();
            Map<Integer, String> attaching = new ConcurrentHashMap<>();
            java.util.Set<String> sent = ConcurrentHashMap.newKeySet();
            write(to, "{\"id\":" + ids.incrementAndGet() + ",\"method\":\"Target.setDiscoverTargets\",\"params\":{\"discover\":true}}");
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            int b;
            while ((b = from.read()) >= 0) {
                if (b != 0) { buf.write(b); continue; }
                String msg = buf.toString(StandardCharsets.UTF_8);
                buf.reset();
                try { handle(msg, to, ids, attaching, sent, startPage); }
                catch (RuntimeException e) { Debug.log("new-tab channel: " + e); }
            }
        } catch (IOException e) {
            // The browser closed: the channel goes with it.
        } finally {
            tidy(dir);
        }
    }

    private static void handle(String msg, OutputStream to, AtomicInteger ids, Map<Integer, String> attaching,
                               java.util.Set<String> sent, String startPage) throws IOException {
        JsonValue m = JsonValue.parse(msg);
        if (m == null || !m.isObject()) return;
        JsonValue method = m.get("method");
        if (method != null && method.isString()) {
            String name = method.asString();
            if (!name.equals("Target.targetCreated") && !name.equals("Target.targetInfoChanged")) return;
            JsonValue params = m.get("params");
            JsonValue info = params == null ? null : params.get("targetInfo");
            if (info == null) return;
            String type = text(info.get("type")), url = text(info.get("url")), id = text(info.get("targetId"));
            if (id == null || !"page".equals(type)) return;
            if (!isNewTab(url)) { sent.remove(id); return; }    // the tab has moved on: a later new-tab page in it counts again
            if (!sent.add(id)) return;
            int n = ids.incrementAndGet();
            attaching.put(n, id);
            write(to, "{\"id\":" + n + ",\"method\":\"Target.attachToTarget\",\"params\":{\"targetId\":\""
                    + Cdp.jsonEscape(id) + "\",\"flatten\":true}}");
            return;
        }
        JsonValue idv = m.get("id");
        if (idv == null || !idv.isNumber()) return;
        String target = attaching.remove(idv.asInt());
        if (target == null) return;
        JsonValue result = m.get("result");
        String session = result == null ? null : text(result.get("sessionId"));
        if (session == null) return;
        write(to, "{\"id\":" + ids.incrementAndGet() + ",\"sessionId\":\"" + Cdp.jsonEscape(session)
                + "\",\"method\":\"Page.navigate\",\"params\":{\"url\":\"" + Cdp.jsonEscape(startPage) + "\"}}");
        write(to, "{\"id\":" + ids.incrementAndGet() + ",\"method\":\"Target.detachFromTarget\",\"params\":{\"sessionId\":\""
                + Cdp.jsonEscape(session) + "\"}}");
    }

    private static String text(JsonValue v) { return v != null && v.isString() ? v.asString() : null; }

    private static synchronized void write(OutputStream to, String json) throws IOException {
        to.write(json.getBytes(StandardCharsets.UTF_8));
        to.write(0);
        to.flush();
    }
}
