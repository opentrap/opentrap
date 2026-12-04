package opensuite.mcp;

import opensuite.core.Debug;
import opensuite.core.HttpMessage;
import opensuite.core.Settings;
import opensuite.core.SuiteContext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * The MCP server of Settings &gt; Suite &gt; MCP (the "MCP" tab): a loopback
 * HTTP endpoint an AI client connects to, speaking the Streamable HTTP
 * transport at {@code /mcp}.
 *
 * <p>The shape follows {@link opensuite.core.RestApi}: one daemon accept thread,
 * one daemon thread per connection, settings drive start/stop/move through
 * {@link #sync()}. Requests are answered statelessly with plain JSON, which the
 * transport permits; a client that opens the stream with GET is told so.
 */
public final class McpServer {

    public static final String RUNNING = "mcp.running", URL = "mcp.url", TOKEN = "mcp.token", NO_AUTH = "mcp.noAuth";
    public static final String DEFAULT_URL = "http://127.0.0.1:9876";

    private final SuiteContext ctx;
    private final McpRpc rpc;
    private volatile ServerSocket server;
    private volatile String boundTo = "";
    private volatile String problem = "";

    public McpServer(SuiteContext ctx, McpRpc rpc) {
        this.ctx = ctx;
        this.rpc = rpc;
        ctx.settings().addListener(key -> { if (key != null && (key.equals(RUNNING) || key.equals(URL))) sync(); });
    }

    /** Why the service is not running although asked to, or empty. */
    public String problem() { return problem; }
    public boolean running() { return server != null; }

    /** The URL the client configures, as the settings say, or the bound one when a port of 0 was handed one by the system. */
    public String endpoint() {
        ServerSocket s = server;
        if (s == null) return String.valueOf(ctx.settings().get(URL, DEFAULT_URL));
        URI u = URI.create(String.valueOf(ctx.settings().get(URL, DEFAULT_URL)).trim());
        int port = s.getLocalPort();
        return u.getHost() == null ? "http://127.0.0.1:" + port + "/mcp"
                : "http://" + u.getHost() + ":" + port + "/mcp";
    }

    /** Start, stop or move the service so that it is as the settings say. */
    public synchronized void sync() {
        boolean want = ctx.settings().getBool(RUNNING, false);
        String url = ctx.settings().get(URL, DEFAULT_URL);
        if (want && ctx.settings().get(TOKEN, "").isEmpty()) ctx.settings().set(TOKEN, newToken());
        if (server != null && (!want || !url.equals(boundTo))) {
            try { server.close(); } catch (IOException ignored) { }
            server = null;
        }
        problem = "";
        if (!want || server != null) return;
        try {
            URI u = URI.create(url.trim());
            int port = u.getPort() < 0 ? 9876 : u.getPort();
            ServerSocket s = new ServerSocket(port, 50, InetAddress.getByName(u.getHost() == null ? "127.0.0.1" : u.getHost()));
            server = s;
            boundTo = url;
            Thread t = new Thread(() -> accept(s), "mcp-server");
            t.setDaemon(true);
            t.start();
            ctx.alert("mcp", "listening on " + endpoint());
        } catch (Exception e) {
            problem = String.valueOf(e.getMessage());
            ctx.alert("mcp", "could not listen on " + url + ": " + e.getMessage());
        }
    }

    public int port() { ServerSocket s = server; return s == null ? -1 : s.getLocalPort(); }

    /** A fresh API token: 32 hex characters of SecureRandom, compared constant-time in {@link #authorised}. */
    public static String newToken() {
        byte[] raw = new byte[16];
        new java.security.SecureRandom().nextBytes(raw);
        StringBuilder sb = new StringBuilder(32);
        for (byte b : raw) sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        return sb.toString();
    }

    /** Stops the listener (the tool's shutdown). */
    public void close() {
        ServerSocket s = server;
        if (s != null) {
            try { s.close(); } catch (IOException ignored) { }
            server = null;
        }
    }

    private void accept(ServerSocket s) {
        while (!s.isClosed()) {
            try {
                Socket c = s.accept();
                Thread t = new Thread(() -> serve(c), "mcp-request");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                return;
            }
        }
    }

    private void serve(Socket c) {
        try (c) {
            c.setSoTimeout(30_000);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int b, state = 0;
            while (state < 4 && (b = in.read()) >= 0) {
                head.write(b);
                state = (b == '\r' && (state == 0 || state == 2)) || (b == '\n' && (state == 1 || state == 3)) ? state + 1 : (b == '\r' ? 1 : 0);
                if (head.size() > 64 * 1024) break;
            }
            HttpMessage req = new HttpMessage(head.toByteArray());
            int length = 0;
            try { length = Integer.parseInt(String.valueOf(req.header("Content-Length")).trim()); } catch (NumberFormatException ignored) { }
            length = Math.max(0, Math.min(length, 8 * 1024 * 1024));
            byte[] body = in.readNBytes(length);

            String method = req.method() == null ? "" : req.method().toUpperCase(java.util.Locale.ROOT);
            String target = req.requestTarget() == null ? "/" : req.requestTarget();
            int q = target.indexOf('?');
            if (q >= 0) target = target.substring(0, q);

            if (!authorised(req)) {
                answer(c, "401 Unauthorized", "text/plain", "The MCP API token is missing or wrong: an Authorization: Bearer header".getBytes(StandardCharsets.UTF_8));
                return;
            }
            switch (target) {
                case "/mcp" -> {
                    if (!method.equals("POST")) {
                        // Stateless server: only POSTs carry messages. A 405 with Allow is what the transport says to send.
                        answer(c, "405 Method Not Allowed", "text/plain", "MCP here is stateless: POST JSON-RPC messages to /mcp".getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                    String response = rpc.handle(new String(body, StandardCharsets.UTF_8));
                    if (response == null) {
                        // A notification: accepted, nothing to say.
                        answer(c, "202 Accepted", "application/json", new byte[0]);
                    } else {
                        answer(c, "200 OK", "application/json", response.getBytes(StandardCharsets.UTF_8));
                    }
                }
                default -> answer(c, "404 Not Found", "text/plain", "The MCP endpoint is /mcp".getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            Debug.error("mcp request failed", e);
        }
    }

    /** Constant-time token check; every header form a client might send is accepted. */
    private boolean authorised(HttpMessage req) {
        if (ctx.settings().getBool(NO_AUTH, false)) return true;
        String token = ctx.settings().get(TOKEN, "");
        if (token.isEmpty()) return true; // nothing configured yet: nothing to protect
        String given = String.valueOf(req.header("Authorization")).trim();
        if (given.startsWith("Bearer ")) given = given.substring(7).trim();
        else {
            String alt = String.valueOf(req.header("X-Api-Key")).trim();
            if (!alt.isEmpty()) given = alt;
        }
        return MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }

    private static void answer(Socket c, String status, String type, byte[] out) throws IOException {
        StringBuilder h = new StringBuilder("HTTP/1.1 ").append(status).append("\r\n")
                .append("Content-Type: ").append(type).append("; charset=utf-8\r\n")
                .append("Content-Length: ").append(out.length).append("\r\n")
                .append("X-Content-Type-Options: nosniff\r\n")
                .append("Connection: close\r\n")
                .append("MCP-Protocol-Version: ").append(McpRpc.PROTOCOL_VERSION).append("\r\n")
                .append("\r\n");
        OutputStream os = c.getOutputStream();
        os.write(h.toString().getBytes(StandardCharsets.ISO_8859_1));
        os.write(out);
        os.flush();
    }
}
