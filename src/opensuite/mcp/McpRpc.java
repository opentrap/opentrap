package opensuite.mcp;

import java.util.List;
import java.util.function.Supplier;

/**
 * The Model Context Protocol (MCP) endpoint: an AI client (Claude Desktop, Claude
 * Code, any MCP-speaking agent) connects and drives the suite through tools.
 *
 * <p>The wire protocol is JSON-RPC 2.0; only the lifecycle methods of the MCP
 * "Streamable HTTP" transport live here, in a server that keeps no session
 * state: every POST carries a complete request and gets a complete answer, and
 * clients that offer a stream are answered with plain JSON. Tool names and
 * their schemas are listed through {@link McpRegistry}.
 */
public final class McpRpc {

    /** The newest protocol version this server speaks; a matching client gets its own echoed back. */
    public static final String PROTOCOL_VERSION = "2025-06-18";
    private static final List<String> KNOWN_VERSIONS = List.of("2024-11-05", "2025-03-26", PROTOCOL_VERSION);

    /** One tool an MCP client can call. Implementations live beside the suite data they expose. */
    public interface Tool {
        String name();
        String description();
        /** The JSON Schema object for the arguments, as JSON text. */
        String inputSchema();
        /**
         * Runs the tool and returns the full MCP result object as JSON text —
         * usually {@link #textResult(String)}. Throwing fails the call with
         * the exception's message.
         */
        String call(opensuite.spider.Cdp.JsonValue arguments) throws Exception;
    }

    private final Supplier<List<Tool>> tools;

    /** Serves the protocol against the tools the supplier lists (read live, so tools can come and go). */
    public McpRpc(Supplier<List<Tool>> tools) {
        this.tools = tools;
    }

    /**
     * One request body in, one response body out. Returns {@code null} when
     * nothing must be sent back: a notification, or a request that failed to
     * parse so badly that it carried no id.
     */
    public String handle(String body) {
        opensuite.spider.Cdp.JsonValue msg;
        try {
            msg = opensuite.spider.Cdp.JsonValue.parse(body);
        } catch (RuntimeException e) {
            return error(null, -32700, "Parse error");
        }
        if (!msg.isObject()) return error(null, -32600, "Invalid Request");

        opensuite.spider.Cdp.JsonValue id = msg.get("id");
        opensuite.spider.Cdp.JsonValue method = msg.get("method");
        if (method == null || !method.isString()) {
            return id == null ? null : error(id, -32600, "Invalid Request");
        }
        if (id == null) return null; // a notification: nothing to answer

        opensuite.spider.Cdp.JsonValue params = msg.get("params");
        String what = method.asString();
        try {
            switch (what) {
                case "initialize" -> {
                    String client = params != null && params.get("protocolVersion") != null && params.get("protocolVersion").isString()
                            ? params.get("protocolVersion").asString() : PROTOCOL_VERSION;
                    String agreed = KNOWN_VERSIONS.contains(client) ? client : PROTOCOL_VERSION;
                    return ok(id, "{\"protocolVersion\":\"" + agreed + "\""
                            + ",\"capabilities\":{\"tools\":{\"listChanged\":false}}"
                            + ",\"serverInfo\":{\"name\":\"Open Suite\",\"version\":\"" + serverVersion() + "\"}}");
                }
                case "notifications/initialized" -> { return null; }
                case "ping" -> { return ok(id, "{}"); }
                case "tools/list" -> {
                    StringBuilder sb = new StringBuilder("{\"tools\":[");
                    for (Tool t : tools.get()) {
                        if (sb.length() > 10) sb.append(',');
                        sb.append("{\"name\":\"").append(opensuite.spider.Cdp.jsonEscape(t.name()))
                          .append("\",\"description\":\"").append(opensuite.spider.Cdp.jsonEscape(t.description()))
                          .append("\",\"inputSchema\":").append(t.inputSchema()).append('}');
                    }
                    return ok(id, sb.append("]}").toString());
                }
                case "tools/call" -> {
                    opensuite.spider.Cdp.JsonValue name = params == null ? null : params.get("name");
                    if (name == null || !name.isString()) return error(id, -32602, "Invalid params: name");
                    Tool tool = null;
                    for (Tool t : tools.get()) if (t.name().equals(name.asString())) { tool = t; break; }
                    if (tool == null) return error(id, -32602, "Unknown tool: " + name.asString());
                    opensuite.spider.Cdp.JsonValue args = params == null ? null : params.get("arguments");
                    if (args == null) args = opensuite.spider.Cdp.JsonValue.parse("{}");
                    return ok(id, tool.call(args));
                }
                default -> { return error(id, -32601, "Method not found: " + what); }
            }
        } catch (Exception e) {
            return error(id, -32603, String.valueOf(e.getMessage()));
        }
    }

    /** The standard result shape for a tool that answers with text. */
    public static String textResult(String text) {
        return "{\"content\":[{\"type\":\"text\",\"text\":\"" + opensuite.spider.Cdp.jsonEscape(text) + "\"}],\"isError\":false}";
    }

    /** The standard result shape for a tool that failed but answered cleanly. */
    public static String errorResult(String text) {
        return "{\"content\":[{\"type\":\"text\",\"text\":\"" + opensuite.spider.Cdp.jsonEscape(text) + "\"}],\"isError\":true}";
    }

    private static String serverVersion() {
        try { return opensuite.ui.Main.VERSION; } catch (Throwable t) { return "dev"; }
    }

    private static String ok(opensuite.spider.Cdp.JsonValue id, String result) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + (id == null ? "null" : id.raw()) + ",\"result\":" + result + "}";
    }

    private static String error(opensuite.spider.Cdp.JsonValue id, int code, String message) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + (id == null ? "null" : id.raw())
                + ",\"error\":{\"code\":" + code + ",\"message\":\"" + opensuite.spider.Cdp.jsonEscape(message) + "\"}}";
    }
}
