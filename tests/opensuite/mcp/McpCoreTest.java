package opensuite.mcp;

import opensuite.core.Settings;
import opensuite.core.SuiteContext;
import opensuite.spider.Cdp.JsonValue;
import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Tests the MCP protocol core: the lifecycle handshake, the tool catalogue and
 * calls, the JSON-RPC error codes, and a real client over a real socket.
 */
public final class McpCoreTest {

    private static final String CRLF = "\r\n";

    public void run() {
        Harness.suite("MCP core");

        McpRpc.Tool echo = new McpRpc.Tool() {
            @Override public String name() { return "echo"; }
            @Override public String description() { return "Returns its input text."; }
            @Override public String inputSchema() { return "{\"type\":\"object\",\"properties\":{\"text\":{\"type\":\"string\"}},\"required\":[\"text\"]}"; }
            @Override public String call(JsonValue arguments) {
                JsonValue text = arguments.get("text");
                return McpRpc.textResult(text == null ? "" : text.asString());
            }
        };

        Harness.test("initialize agrees on a known protocol version", () -> {
            McpRpc rpc = new McpRpc(List::of);
            JsonValue r = JsonValue.parse(rpc.handle(
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"t\"}}}"));
            Expect.equal(r.get("result").get("protocolVersion").asString(), "2025-06-18", "agreed version");
            Expect.equal(r.get("result").get("serverInfo").get("name").asString(), "Open Suite", "server name");
            Expect.isTrue(r.get("result").get("capabilities").get("tools") != null, "tools capability");
        });

        Harness.test("initialize falls back to the newest version it speaks", () -> {
            McpRpc rpc = new McpRpc(List::of);
            JsonValue r = JsonValue.parse(rpc.handle(
                    "{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"1999-01-01\"}}"));
            Expect.equal(r.get("result").get("protocolVersion").asString(), McpRpc.PROTOCOL_VERSION, "fallback version");
            Expect.equal(r.get("id").asString(), "a", "string id echoed");
        });

        Harness.test("a notification gets no response", () -> {
            McpRpc rpc = new McpRpc(List::of);
            Expect.isNull(rpc.handle("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"), "notification");
        });

        Harness.test("ping answers an empty result", () -> {
            McpRpc rpc = new McpRpc(List::of);
            JsonValue r = JsonValue.parse(rpc.handle("{\"jsonrpc\":\"2.0\",\"id\":9,\"method\":\"ping\"}"));
            Expect.equal(r.get("result").raw(), "{}", "ping result");
        });

        Harness.test("tools/list carries the registry's catalogue", () -> {
            McpRpc rpc = new McpRpc(() -> List.of(echo));
            JsonValue r = JsonValue.parse(rpc.handle("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}"));
            JsonValue tools = r.get("result").get("tools");
            Expect.equal(tools.asArray().size(), 1, "one tool");
            Expect.equal(tools.at(0).get("name").asString(), "echo", "tool name");
            Expect.isTrue(tools.at(0).get("inputSchema").get("required") != null, "schema present");
        });

        Harness.test("tools/call runs the tool and wraps the text", () -> {
            McpRpc rpc = new McpRpc(() -> List.of(echo));
            JsonValue r = JsonValue.parse(rpc.handle(
                    "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\",\"arguments\":{\"text\":\"hello\\nworld\"}}}"));
            JsonValue result = r.get("result");
            Expect.isFalse(result.get("isError").asBoolean(), "not an error");
            Expect.equal(result.get("content").at(0).get("text").asString(), "hello\nworld", "escaped text round-trips");
        });

        Harness.test("tools/call of an unknown tool is an invalid-params error", () -> {
            McpRpc rpc = new McpRpc(List::of);
            JsonValue r = JsonValue.parse(rpc.handle("{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"nope\"}}"));
            Expect.equal(r.get("error").get("code").asInt(), -32602, "error code");
            Expect.isTrue(r.get("error").get("message").asString().contains("nope"), "tool named in the message");
        });

        Harness.test("an unknown method is method-not-found", () -> {
            McpRpc rpc = new McpRpc(List::of);
            JsonValue r = JsonValue.parse(rpc.handle("{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"resources/list\"}"));
            Expect.equal(r.get("error").get("code").asInt(), -32601, "error code");
        });

        Harness.test("a body that does not parse is a parse error with a null id", () -> {
            McpRpc rpc = new McpRpc(List::of);
            JsonValue r = JsonValue.parse(rpc.handle("{not json"));
            Expect.equal(r.get("error").get("code").asInt(), -32700, "error code");
            Expect.equal(r.get("id").raw(), "null", "null id");
        });

        Harness.test("a tool that throws is an internal error", () -> {
            McpRpc.Tool bad = new McpRpc.Tool() {
                @Override public String name() { return "bad"; }
                @Override public String description() { return "Always throws."; }
                @Override public String inputSchema() { return "{\"type\":\"object\"}"; }
                @Override public String call(JsonValue arguments) { throw new IllegalStateException("boom"); }
            };
            McpRpc rpc = new McpRpc(() -> List.of(bad));
            JsonValue r = JsonValue.parse(rpc.handle("{\"jsonrpc\":\"2.0\",\"id\":6,\"method\":\"tools/call\",\"params\":{\"name\":\"bad\"}}"));
            Expect.equal(r.get("error").get("code").asInt(), -32603, "error code");
        });

        Harness.test("the registry lists in registration order and can be amended", () -> {
            McpRegistry reg = new McpRegistry();
            McpRpc.Tool other = new McpRpc.Tool() {
                @Override public String name() { return "other"; }
                @Override public String description() { return ""; }
                @Override public String inputSchema() { return "{}"; }
                @Override public String call(JsonValue arguments) { return "{}"; }
            };
            reg.register(echo);
            reg.register(other);
            Expect.equal(reg.all().size(), 2, "two tools");
            Expect.equal(reg.all().get(0).name(), "echo", "first registered first");
            reg.unregister(echo);
            Expect.equal(reg.all().size(), 1, "one left");
        });

        Harness.test("the server token generator is hex and long enough", () -> {
            String a = McpServer.newToken(), b = McpServer.newToken();
            Expect.equal(a.length(), 32, "token length");
            Expect.isFalse(a.equals(b), "two tokens differ");
            Expect.isTrue(a.matches("[0-9a-f]{32}"), "hex characters");
        });

        Harness.test("a real client talks to the listening server", () -> {
            SuiteContext ctx = new SuiteContext();
            Settings s = ctx.settings();
            McpServer server = ctx.mcp();
            try {
                s.set(McpServer.URL, "http://127.0.0.1:0");   // a port of 0: one handed out by the system
                s.set(McpServer.RUNNING, "true");
                Expect.isTrue(server.running(), "listening");
                int port = server.port();
                String token = s.get(McpServer.TOKEN, "");
                Expect.isTrue(token.length() == 32, "a token was made when the server started");

                JsonValue r = JsonValue.parse(post(port, token,
                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\"}}"));
                Expect.equal(r.get("result").get("protocolVersion").asString(), "2025-06-18", "handshake over the socket");
                Expect.equal(r.get("id").asInt(), 1, "id echoed");

                Expect.isTrue(post(port, token, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}").isEmpty(),
                        "a notification is accepted with no body");

                Expect.isTrue(post(port, "the-wrong-token", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}").startsWith("401 "),
                        "a wrong token is refused");
                Expect.isTrue(get(port, token).startsWith("405 "), "the streamless server refuses GET");

                r = JsonValue.parse(post(port, token, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}"));
                Expect.isTrue(r.get("result").get("tools").asArray().isEmpty(), "no tools until a PR adds them");
            } finally {
                s.set(McpServer.RUNNING, "false");
                server.close();
            }
            Expect.isFalse(server.running(), "the switch stopped it");
        });
    }

    /** POSTs a body; the response body when it answered 200 or 202, otherwise "status: <status line>". */
    private static String post(int port, String token, String body) {
        String[] r = http(port, token, "POST", body);
        return r[0].startsWith("200") || r[0].startsWith("202") ? r[1] : r[0] + ": " + r[1];
    }

    /** GETs the endpoint; the status line only, since a stateless server has no stream to give. */
    private static String get(int port, String token) {
        return http(port, token, "GET", "")[0];
    }

    /** One HTTP request: {status line without "HTTP/1.1", body}. */
    private static String[] http(int port, String token, String method, String body) {
        try {
            byte[] out = body.getBytes(StandardCharsets.UTF_8);
            try (java.net.Socket c = new java.net.Socket("127.0.0.1", port)) {
                c.setSoTimeout(10_000);
                c.getOutputStream().write((method + " /mcp HTTP/1.1" + CRLF
                        + "Host: 127.0.0.1" + CRLF
                        + "Authorization: Bearer " + token + CRLF
                        + "Content-Type: application/json" + CRLF
                        + "Content-Length: " + out.length + CRLF
                        + "Connection: close" + CRLF + CRLF).getBytes(StandardCharsets.ISO_8859_1));
                c.getOutputStream().write(out);
                return read(c);
            }
        } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }

    private static String[] read(java.net.Socket c) throws java.io.IOException {
        java.io.InputStream in = c.getInputStream();
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int b, state = 0;
        while (state < 4 && (b = in.read()) >= 0) {
            head.write(b);
            state = (b == '\r' && (state == 0 || state == 2)) || (b == '\n' && (state == 1 || state == 3)) ? state + 1 : (b == '\r' ? 1 : 0);
        }
        int length = 0;
        String headers = head.toString(StandardCharsets.ISO_8859_1);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Content-Length: (\\d+)").matcher(headers);
        if (m.find()) length = Integer.parseInt(m.group(1));
        String status = headers.substring(0, headers.indexOf(CRLF)).replaceFirst("^HTTP/1.1 ", "");
        byte[] body = in.readNBytes(length);
        return new String[] { status, new String(body, StandardCharsets.UTF_8) };
    }
}
