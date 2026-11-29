package opensuite.core;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** The allowlist for project files: that it keeps up with the code, and reads files from before the rename. */
public final class ProjectObjectFilterTest {

    /** Every class of ours that can be reached from {@code roots} through fields that are saved. */
    private static Set<Class<?>> reachable(Class<?>... roots) {
        Set<Class<?>> seen = new LinkedHashSet<>();
        Deque<Type> todo = new ArrayDeque<>(List.of(roots));
        while (!todo.isEmpty()) {
            Type t = todo.pop();
            if (t instanceof ParameterizedType p) {
                todo.push(p.getRawType());
                for (Type a : p.getActualTypeArguments()) todo.push(a);
                continue;
            }
            if (!(t instanceof Class<?> c)) continue;
            while (c.isArray()) c = c.getComponentType();
            if (!c.getName().startsWith("opensuite.") || !seen.add(c)) continue;
            for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
                for (Field f : k.getDeclaredFields()) {
                    int m = f.getModifiers();
                    if (Modifier.isStatic(m) || Modifier.isTransient(m)) continue;
                    todo.push(f.getGenericType());
                }
            }
        }
        return seen;
    }

    /** The same stream as it would have been written before the rename: every class of ours under the old package. */
    static byte[] asBeforeRename(byte[] stream) {
        byte[] now = "opensuite.".getBytes(StandardCharsets.UTF_8);
        byte[] old = "opentrap.".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int i = 0;
        while (i < stream.length) {
            // A class descriptor: 0x72, a two-byte length, then the name.
            if (stream[i] == 0x72 && i + 3 < stream.length) {
                int len = ((stream[i + 1] & 0xFF) << 8) | (stream[i + 2] & 0xFF);
                int start = i + 3;
                if (len > 0 && start + len <= stream.length) {
                    String name = new String(stream, start, len, StandardCharsets.UTF_8);
                    String bare = name.replaceFirst("^\\[+L", "");
                    if (bare.startsWith("opensuite.")) {
                        byte[] renamed = name.replace("opensuite.", "opentrap.").getBytes(StandardCharsets.UTF_8);
                        out.write(0x72);
                        out.write(renamed.length >> 8);
                        out.write(renamed.length);
                        out.write(renamed, 0, renamed.length);
                        i = start + len;
                        continue;
                    }
                }
            }
            out.write(stream[i++]);
        }
        Expect.isTrue(now.length != old.length, "the two names differ in length, so lengths were rewritten");
        return out.toByteArray();
    }

    private static byte[] bytes(Object o) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ObjectOutputStream oos = new ObjectOutputStream(b)) { oos.writeObject(o); }
        return b.toByteArray();
    }

    public void run() {
        Harness.suite("project file allowlist");

        Harness.test("every class a project's settings block can hold is on the list", () -> {
            Class<?> repeaterTab;
            try { repeaterTab = Class.forName("opensuite.repeater.RepeaterTool$TabState"); }
            catch (ClassNotFoundException e) { throw new RuntimeException(e); }
            Set<Class<?>> all = reachable(Scope.class, opensuite.session.SessionManager.State.class,
                    opensuite.organizer.OrganizerItem.class, Issue.class, ScanTask.Snapshot.class,
                    opensuite.proxy.HistoryFilter.class, repeaterTab);
            List<String> missing = new ArrayList<>();
            for (Class<?> c : all) if (!ProjectObjectFilter.snapshotAllows(c.getName())) missing.add(c.getName());
            Expect.isTrue(missing.isEmpty(), "not on the list: " + missing);
            Expect.isTrue(all.size() > 10, "the walk found the classes: " + all.size());
        });

        Harness.test("a history record saved before the rename still opens", () -> {
            try {
                LogEntry e = new LogEntry("proxy", new HttpService("example.com", 443, true),
                        new HttpMessage(Bytes.bytes("GET /old HTTP/1.1\r\nHost: example.com\r\n\r\n")));
                byte[] old = asBeforeRename(e.indexBytes());
                String text = new String(old, StandardCharsets.ISO_8859_1);
                Expect.isTrue(text.contains("opentrap.core.LogEntry") && !text.contains("opensuite.core.LogEntry"),
                        "the record names the old package");
                LogEntry back = LogEntry.fromIndex(old, null);
                Expect.equal(back.service().host(), "example.com", "host");
                Expect.equal(back.number(), e.number(), "number");
            } catch (Exception ex) { throw new RuntimeException(ex); }
        });

        Harness.test("a settings block saved before the rename still opens, enums and nested classes too", () -> {
            try {
                Scope scope = new Scope();
                scope.include().add(new Scope.Rule("https", "example\\.com", "443", "^/.*"));
                Issue issue = new Issue("Old issue", Issue.Severity.HIGH, Issue.Confidence.FIRM,
                        new HttpService("example.com", 443, true), "/", "", "d", "", "", null, null);
                ArrayList<Object> block = new ArrayList<>(List.of(scope, issue));
                byte[] old = asBeforeRename(bytes(block));
                try (ObjectInputStream in = ProjectObjectFilter.forSnapshot(new ByteArrayInputStream(old))) {
                    List<?> back = (List<?>) in.readObject();
                    Expect.equal(((Scope) back.get(0)).include().size(), 1, "scope rule");
                    Expect.equal(((Issue) back.get(1)).severity(), Issue.Severity.HIGH, "enum");
                }
            } catch (Exception ex) { throw new RuntimeException(ex); }
        });

        Harness.test("an old package name does not get a class past the list", () -> {
            try {
                byte[] old = asBeforeRename(bytes(ResourcePool.defaultPool()));
                boolean refused = false;
                try (ObjectInputStream in = ProjectObjectFilter.forSnapshot(new ByteArrayInputStream(old))) {
                    in.readObject();
                } catch (java.io.InvalidClassException expected) { refused = true; }
                Expect.isTrue(refused, "refused under its old name as under its new one");
            } catch (Exception ex) { throw new RuntimeException(ex); }
        });
    }
}
