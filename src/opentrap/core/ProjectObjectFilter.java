package opentrap.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.util.Set;

/**
 * Strict deserialization allowlist and resource bounds for OpenTRAP project files
 * (v6 zip archives and v7 {@link ProjectStore} records).
 *
 * <p>Only the exact JDK value/collection types and OpenTRAP domain classes
 * written by {@code StateIO}, {@link LogEntry#indexBytes()}, and
 * {@link WebSocketMessage#indexBytes()} are permitted. Everything else on the
 * classpath is rejected before instantiation.
 */
public final class ProjectObjectFilter {

    private static final long MAX_DEPTH = 32;
    private static final long MAX_REFS = 2_000_000;
    private static final long MAX_BYTES = 512L * 1024 * 1024;
    private static final long MAX_ARRAY = 64L * 1024 * 1024;

    private static final Set<String> ALLOWED = Set.of(
            // Core JDK value and collection types present in .otrap graphs.
            "java.lang.Object",
            "java.lang.String",
            "java.lang.Number",
            "java.lang.Integer",
            "java.lang.Long",
            "java.lang.Boolean",
            "java.lang.Double",
            "java.lang.Float",
            "java.lang.Short",
            "java.lang.Byte",
            "java.lang.Character",
            "java.lang.Enum",
            "java.util.Date",
            "java.util.ArrayList",
            "java.util.LinkedList",
            "java.util.Arrays$ArrayList",
            "java.util.HashMap",
            "java.util.LinkedHashMap",
            "java.util.HashSet",
            "java.util.LinkedHashSet",
            "java.util.Collections$EmptyList",
            "java.util.Collections$EmptySet",
            "java.util.Collections$EmptyMap",
            "java.util.Collections$SingletonList",
            "java.util.Collections$SingletonSet",
            "java.util.Collections$SingletonMap",
            "java.util.Collections$UnmodifiableList",
            "java.util.Collections$UnmodifiableRandomAccessList",
            "java.util.Collections$UnmodifiableSet",
            "java.util.Collections$UnmodifiableMap",
            "java.util.CollSer",
            "java.util.ImmutableCollections$List12",
            "java.util.ImmutableCollections$ListN",
            "java.util.Map$Entry",
            "java.util.concurrent.CopyOnWriteArrayList",

            // OpenTRAP domain classes and enums.
            "opentrap.core.LogEntry",
            "opentrap.core.WebSocketMessage",
            "opentrap.core.WebSocketMessage$Direction",
            "opentrap.core.WebSocketMessage$Op",
            "opentrap.core.HttpMessage",
            "opentrap.core.HttpService",
            "opentrap.core.Param",
            "opentrap.core.Param$Type",
            "opentrap.core.Scope",
            "opentrap.core.Scope$Rule",
            "opentrap.core.Issue",
            "opentrap.core.Issue$Severity",
            "opentrap.core.Issue$Confidence",
            "opentrap.core.Issue$Dedupe",
            "opentrap.core.ScanTask$Snapshot",
            "opentrap.core.ScanTask$Type",
            "opentrap.core.Settings",
            "opentrap.core.Alert",
            "opentrap.core.ResourcePool",
            "opentrap.session.SessionManager$State",
            "opentrap.session.CookieJar",
            "opentrap.session.Cookie",
            "opentrap.session.SessionRule",
            "opentrap.session.SessionRule$Trigger",
            "opentrap.session.Macro",
            "opentrap.session.Macro$Item",
            "opentrap.session.Extraction",
            "opentrap.session.Extraction$From",
            "opentrap.organizer.OrganizerItem",
            "opentrap.proxy.HistoryFilter",
            "opentrap.proxy.ProxyRule",
            "opentrap.proxy.ProxyListener",
            "opentrap.proxy.ProxyListener$Bind",
            "opentrap.proxy.ProxyListener$Cert",
            "opentrap.proxy.MatchReplaceRule",
            "opentrap.repeater.RepeaterTool$TabState"
    );

    private static final ObjectInputFilter FILTER = info -> {
        if (info.depth() > MAX_DEPTH
                || info.references() > MAX_REFS
                || info.streamBytes() > MAX_BYTES
                || info.arrayLength() > MAX_ARRAY) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> c = info.serialClass();
        if (c == null) return ObjectInputFilter.Status.UNDECIDED;
        while (c.isArray()) c = c.getComponentType();
        if (c.isPrimitive()) return ObjectInputFilter.Status.ALLOWED;
        return ALLOWED.contains(c.getName())
                ? ObjectInputFilter.Status.ALLOWED
                : ObjectInputFilter.Status.REJECTED;
    };

    private ProjectObjectFilter() {}

    /** Open an {@link ObjectInputStream} with the project allowlist filter attached. */
    public static ObjectInputStream open(InputStream in) throws IOException {
        ObjectInputStream ois = new ObjectInputStream(in);
        ois.setObjectInputFilter(FILTER);
        return ois;
    }
}
