package opensuite.mcp;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The tools the MCP endpoint offers. Tools register here rather than being
 * hard-coded into {@link McpRpc}, so each PR can add its group without
 * touching the protocol.
 */
public final class McpRegistry {

    private final List<McpRpc.Tool> tools = new CopyOnWriteArrayList<>();

    /** Makes a tool callable by connected clients. */
    public void register(McpRpc.Tool tool) {
        tools.add(tool);
    }

    /** Removes a tool (an unloaded extension, a disabled group). */
    public void unregister(McpRpc.Tool tool) {
        tools.remove(tool);
    }

    /** The tools as the list is served: registration order. */
    public List<McpRpc.Tool> all() {
        return List.copyOf(tools);
    }
}
