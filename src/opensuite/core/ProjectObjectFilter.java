package opensuite.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Strict per-site deserialization allowlists and resource bounds for Open Suite
 * project files (v6 zip archives and v7 {@link ProjectStore} records).
 *
 * <p>Each read site gets only the exact JDK value/collection types and Open Suite
 * domain classes written by its matching serializer. Everything else on the
 * classpath is rejected before instantiation.
 */
public final class ProjectObjectFilter {

    private static final long SNAPSHOT_MAX_DEPTH = 32;
    private static final long SNAPSHOT_MAX_REFS = 2_000_000;
    private static final long SNAPSHOT_MAX_BYTES = 512L * 1024 * 1024;
    private static final long SNAPSHOT_MAX_ARRAY = 64L * 1024 * 1024;

    private static final long ENTRY_MAX_DEPTH = 16;
    private static final long ENTRY_MAX_REFS = 1024;
    private static final long INDEX_MAX_BYTES = 16L * 1024 * 1024;
    private static final long INDEX_MAX_ARRAY = 16L * 1024 * 1024;

    private static final long WS_MAX_DEPTH = 8;
    private static final long WS_MAX_REFS = 256;

    private static final Set<String> ENTRY_INDEX_ALLOWED = Set.of(
            "java.lang.String",
            "java.util.Date",
            "opensuite.core.LogEntry",
            "opensuite.core.HttpService",
            "opensuite.core.HttpMessage"
    );

    private static final Set<String> WS_INDEX_ALLOWED = Set.of(
            "java.lang.String",
            "java.lang.Enum",
            "opensuite.core.WebSocketMessage",
            "opensuite.core.WebSocketMessage$Direction",
            "opensuite.core.WebSocketMessage$Op"
    );

    private static final Set<String> SNAPSHOT_ALLOWED = Set.of(
            // Core JDK value and collection types present in session-state graphs.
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

            // Open Suite domain classes and enums serialized by StateIO.sessionStateBytes.
            "opensuite.core.HttpMessage",
            "opensuite.core.HttpService",
            "opensuite.core.Scope",
            "opensuite.core.Scope$Rule",
            "opensuite.core.Issue",
            "opensuite.core.Issue$Severity",
            "opensuite.core.Issue$Confidence",
            "opensuite.core.Issue$Dedupe",
            "opensuite.core.ScanTask$Snapshot",
            "opensuite.core.ScanTask$Type",
            "opensuite.session.SessionManager$State",
            "opensuite.session.CookieJar",
            "opensuite.session.Cookie",
            "opensuite.session.SessionRule",
            "opensuite.session.SessionRule$Trigger",
            "opensuite.session.Macro",
            "opensuite.session.Macro$Item",
            "opensuite.session.Extraction",
            "opensuite.session.Extraction$From",
            "opensuite.organizer.OrganizerItem",
            "opensuite.proxy.HistoryFilter",
            "opensuite.repeater.RepeaterTool$TabState"
    );

    private static final Set<String> ARCHIVE_ALLOWED = union(SNAPSHOT_ALLOWED, Set.of(
            "java.util.Date",
            "opensuite.core.LogEntry"
    ));

    private static final ObjectInputFilter ENTRY_FILTER = filterFor(
            ENTRY_INDEX_ALLOWED, ENTRY_MAX_DEPTH, ENTRY_MAX_REFS, INDEX_MAX_BYTES, INDEX_MAX_ARRAY);
    private static final ObjectInputFilter WS_FILTER = filterFor(
            WS_INDEX_ALLOWED, WS_MAX_DEPTH, WS_MAX_REFS, INDEX_MAX_BYTES, INDEX_MAX_ARRAY);
    private static final ObjectInputFilter SNAPSHOT_FILTER = filterFor(
            SNAPSHOT_ALLOWED, SNAPSHOT_MAX_DEPTH, SNAPSHOT_MAX_REFS, SNAPSHOT_MAX_BYTES, SNAPSHOT_MAX_ARRAY);
    private static final ObjectInputFilter ARCHIVE_FILTER = filterFor(
            ARCHIVE_ALLOWED, SNAPSHOT_MAX_DEPTH, SNAPSHOT_MAX_REFS, SNAPSHOT_MAX_BYTES, SNAPSHOT_MAX_ARRAY);

    private ProjectObjectFilter() {}

    private static Set<String> union(Set<String> base, Set<String> extra) {
        Set<String> all = new HashSet<>(base);
        all.addAll(extra);
        return Set.copyOf(all);
    }

    private static ObjectInputFilter filterFor(
            Set<String> allowed, long maxDepth, long maxRefs, long maxBytes, long maxArray) {
        return info -> {
            if (info.depth() > maxDepth
                    || info.references() > maxRefs
                    || info.streamBytes() > maxBytes
                    || info.arrayLength() > maxArray) {
                return ObjectInputFilter.Status.REJECTED;
            }
            Class<?> c = info.serialClass();
            if (c == null) return ObjectInputFilter.Status.UNDECIDED;
            while (c.isArray()) c = c.getComponentType();
            if (c.isPrimitive()) return ObjectInputFilter.Status.ALLOWED;
            return allowed.contains(c.getName())
                    ? ObjectInputFilter.Status.ALLOWED
                    : ObjectInputFilter.Status.REJECTED;
        };
    }

    private static ObjectInputStream openWith(InputStream in, ObjectInputFilter filter) throws IOException {
        ObjectInputStream ois = new Renamed(in);
        ois.setObjectInputFilter(filter);
        return ois;
    }

    /** The package this suite's classes were in before it was renamed. */
    private static final String OLD_PACKAGE = "opentrap.";
    private static final String PACKAGE = "opensuite.";

    /**
     * Reads a file saved before the rename: a class recorded under the old
     * package is looked up under the present one. The filter then judges the
     * class that was found, so nothing gets past it under an old name.
     */
    private static final class Renamed extends ObjectInputStream {
        Renamed(InputStream in) throws IOException { super(in); }

        @Override protected Class<?> resolveClass(java.io.ObjectStreamClass desc) throws IOException, ClassNotFoundException {
            String name = desc.getName();
            int at = name.lastIndexOf('[') + 1;          // an array of them is "[Lopentrap.x.Y;"
            if (at > 0 && at < name.length() && name.charAt(at) == 'L') at++;
            if (name.startsWith(OLD_PACKAGE, at)) {
                String now = name.substring(0, at) + PACKAGE + name.substring(at + OLD_PACKAGE.length());
                return Class.forName(now, false, ProjectObjectFilter.class.getClassLoader());
            }
            return super.resolveClass(desc);
        }
    }

    /** Whether a session-state snapshot may hold this class; for the check that the list keeps up with the code. */
    static boolean snapshotAllows(String className) { return SNAPSHOT_ALLOWED.contains(className); }

    /** Read a session-state snapshot through to its end and throw if anything in it is refused. */
    public static void checkSnapshot(byte[] block, int objects) throws IOException, ClassNotFoundException {
        try (ObjectInputStream ois = forSnapshot(new java.io.ByteArrayInputStream(block))) {
            for (int i = 0; i < objects; i++) ois.readObject();
        }
    }

    /** Open a stream for a single v7 {@link LogEntry} index record. */
    public static ObjectInputStream forEntryIndex(InputStream in) throws IOException {
        return openWith(in, ENTRY_FILTER);
    }

    /** Open a stream for a single v7 {@link WebSocketMessage} index record. */
    public static ObjectInputStream forWsIndex(InputStream in) throws IOException {
        return openWith(in, WS_FILTER);
    }

    /** Open a stream for a v7 session-state snapshot record. */
    public static ObjectInputStream forSnapshot(InputStream in) throws IOException {
        return openWith(in, SNAPSHOT_FILTER);
    }

    /** Open a stream for a v6 zip archive. */
    public static ObjectInputStream forArchive(InputStream in) throws IOException {
        return openWith(in, ARCHIVE_FILTER);
    }
}
