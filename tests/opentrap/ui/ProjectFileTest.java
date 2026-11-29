package opentrap.ui;

import opentrap.core.*;
import opentrap.testkit.Expect;
import opentrap.testkit.Harness;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.ObjectOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The single-file project format (issue #37): a bound session records every
 * exchange to the one file as it arrives, updates and removes are kept, the file
 * reopens with the whole session, and a crash mid-write costs at most the last
 * record rather than the project.
 */
public final class ProjectFileTest {

    private static final HttpService SVC = new HttpService("example.com", 443, true);

    private static LogEntry entry(String path, int bodyLen) {
        LogEntry e = new LogEntry("proxy", SVC,
                new HttpMessage(Bytes.bytes("GET " + path + " HTTP/1.1\r\nHost: example.com\r\n\r\n")));
        e.setResponse(new HttpMessage(Bytes.bytes(
                "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\n" + "x".repeat(bodyLen))));
        return e;
    }

    private static File tmp() throws Exception {
        File f = Files.createTempFile("opentrap-projfile", ".otrap").toFile();
        f.delete();   // bindNew/open create it fresh
        return f;
    }

    /** Wait for the frame offloader to spill every payload, as the disk tests do. */
    private static void awaitWsOffload(SuiteContext ctx) {
        long deadline = System.currentTimeMillis() + 5000;
        while (ctx.wsStore().residentBytes() > 0 && System.currentTimeMillis() < deadline) {
            try { Thread.sleep(5); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); return; }
        }
    }

    public void run() {
        Harness.suite("single-file project");

        Harness.test("a bound session records to the file and reopens with everything", () -> {
            try {
                SuiteContext ctx = new SuiteContext();
                File f = tmp();
                StateIO.bindNew(ctx, f, StateIO.SaveOptions.fromSettings(ctx));
                LogEntry a = entry("/a", 1000), b = entry("/b/c?q=1", 2000), c = entry("/d.js", 500);
                byte[] bodyA = a.response().raw().clone();
                byte[] bodyB = b.request().raw().clone();
                ctx.store().add(a); ctx.store().add(b); ctx.store().add(c);
                ctx.alert("note", "state change");   // some session state to snapshot
                StateIO.save(ctx, f);                 // cheap snapshot append
                ctx.store().closeStore();             // drains the index records and fsyncs

                SuiteContext back = new SuiteContext();
                int n = StateIO.restore(back, f);
                Expect.equal(n, 3, "all three entries reopen");
                List<LogEntry> all = back.store().all();
                Expect.equal(all.get(0).pathAndQuery(), "/a", "order and metadata preserved");
                Expect.equal(all.get(1).pathAndQuery(), "/b/c?q=1", "second entry preserved");
                Expect.equal(all.get(2).fileExtension(), "js", "extension from the reopened index");
                Expect.isTrue(Arrays.equals(all.get(0).response().raw(), bodyA), "response bytes reopen exactly");
                Expect.isTrue(Arrays.equals(all.get(1).request().raw(), bodyB), "request bytes reopen exactly");
                back.store().closeStore();
            } catch (Exception e) { throw new RuntimeException(e); }
        });

        Harness.test("an update and a remove survive a reopen", () -> {
            try {
                SuiteContext ctx = new SuiteContext();
                File f = tmp();
                StateIO.bindNew(ctx, f, StateIO.SaveOptions.fromSettings(ctx));
                LogEntry a = entry("/keep", 400), b = entry("/edit", 400), c = entry("/drop", 400);
                ctx.store().add(a); ctx.store().add(b); ctx.store().add(c);
                b.setNotes("look here");
                ctx.store().updated(b);
                ctx.store().remove(c);
                ctx.store().closeStore();

                SuiteContext back = new SuiteContext();
                StateIO.restore(back, f);
                List<LogEntry> all = back.store().all();
                Expect.equal(all.size(), 2, "the removed entry is gone");
                boolean sawEdit = false;
                for (LogEntry e : all) {
                    Expect.isFalse(e.pathAndQuery().equals("/drop"), "the dropped entry does not come back");
                    if (e.pathAndQuery().equals("/edit")) { sawEdit = true; Expect.equal(e.notes(), "look here", "the edit is kept"); }
                }
                Expect.isTrue(sawEdit, "the edited entry is present");
                back.store().closeStore();
            } catch (Exception e) { throw new RuntimeException(e); }
        });

        Harness.test("websocket frames round-trip through a save and reopen", () -> {
            try {
                SuiteContext ctx = new SuiteContext();
                File f = tmp();
                StateIO.bindNew(ctx, f, StateIO.SaveOptions.fromSettings(ctx));
                ctx.wsStore().add(new WebSocketMessage(7, "example.com",
                        WebSocketMessage.Direction.S2C, WebSocketMessage.Op.TEXT,
                        "server frame one".getBytes(StandardCharsets.UTF_8), false));
                ctx.wsStore().add(new WebSocketMessage(7, "example.com",
                        WebSocketMessage.Direction.C2S, WebSocketMessage.Op.TEXT,
                        "client frame two".getBytes(StandardCharsets.UTF_8), true));
                awaitWsOffload(ctx);                // the payloads leave the heap
                StateIO.save(ctx, f);               // cheap snapshot append
                ctx.wsStore().closeStore();         // drains the frame records and fsyncs
                ctx.store().closeStore();

                SuiteContext back = new SuiteContext();
                StateIO.restore(back, f);
                Expect.equal(back.wsStore().size(), 2, "both frames reopen");
                List<WebSocketMessage> frames = back.wsStore().all();
                Expect.equal(frames.get(0).text(), "server frame one", "order and payload preserved");
                Expect.equal(frames.get(1).text(), "client frame two", "the second frame preserved");
                Expect.isTrue(frames.get(0).offloaded(), "the payloads reopen on disk, not in the heap");
                Expect.isTrue(frames.get(1).edited, "frame metadata preserved");
                Expect.equal(frames.get(0).connectionId, 7, "the connection id preserved");

                // A saved copy to another file (the full rewrite path) carries
                // the frames too, payloads included.
                File copy = tmp();
                StateIO.save(back, copy);
                SuiteContext third = new SuiteContext();
                StateIO.restore(third, copy);
                Expect.equal(third.wsStore().size(), 2, "a saved copy carries the frames");
                Expect.equal(third.wsStore().all().get(0).text(), "server frame one", "payloads whole in the copy");
                third.wsStore().closeStore();
                third.store().closeStore();
                copy.delete();

                back.wsStore().closeStore();
                back.store().closeStore();
            } catch (Exception e) { throw new RuntimeException(e); }
        });

        Harness.test("an old-format project migrates to the single file on open", () -> {
            try {
                File f = tmp();
                List<LogEntry> history = new ArrayList<>();
                history.add(entry("/old/a", 500));
                history.add(entry("/old/b", 700));
                // Hand-write a project in the previous zip format (version 6).
                try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(f)))) {
                    zos.putNextEntry(new ZipEntry("opentrap"));
                    ObjectOutputStream oos = new ObjectOutputStream(zos);
                    oos.writeInt(6);
                    oos.writeObject(history);
                    oos.writeObject(new Scope());
                    oos.writeObject(new HashMap<String, String>());
                    oos.writeObject(null); // session
                    oos.writeObject(null); // organizer
                    oos.writeObject(null); // issues
                    oos.writeObject(null); // tool states
                    oos.writeObject(null); // tasks
                    oos.flush();
                    zos.closeEntry();
                }
                Expect.isFalse(ProjectStore.looksLikeStore(f), "starts in the old zip format");

                SuiteContext back = new SuiteContext();
                int n = StateIO.restore(back, f);
                Expect.equal(n, 2, "both old entries load");
                Expect.isTrue(ProjectStore.looksLikeStore(f), "the file is now the single-file format");
                Expect.notNull(back.store().diskStore(), "the migrated session is disk-backed");
                Expect.isTrue(back.store().all().get(0).response().length() > 0, "bodies survive the migration");
                Expect.equal(back.store().all().get(1).pathAndQuery(), "/old/b", "order preserved through migration");
                back.store().closeStore();
            } catch (Exception e) { throw new RuntimeException(e); }
        });

        Harness.test("a torn tail from a crash is dropped, the rest of the project opens", () -> {
            try {
                SuiteContext ctx = new SuiteContext();
                File f = tmp();
                StateIO.bindNew(ctx, f, StateIO.SaveOptions.fromSettings(ctx));
                for (int i = 0; i < 5; i++) ctx.store().add(entry("/r/" + i, 300));
                ctx.store().closeStore();
                long before = f.length();
                // A crash leaves a half-written record at the end.
                try (RandomAccessFile raf = new RandomAccessFile(f, "rw")) { raf.setLength(before - 7); }

                SuiteContext back = new SuiteContext();
                int n = StateIO.restore(back, f);
                Expect.isTrue(n >= 4 && n <= 5, "the intact records open; at most the last is lost (" + n + ")");
                for (LogEntry e : back.store().all()) {
                    Expect.notNull(e.response(), "every reopened entry still has its body");
                }
                back.store().closeStore();
            } catch (Exception e) { throw new RuntimeException(e); }
        });

        Harness.test("all session state types round-trip through the object input filter", () -> {
            try {
                SuiteContext ctx = new SuiteContext();
                ctx.scope().includeUrl(SVC, "/api", true);
                ctx.scope().exclude().add(new Scope.Rule("https", "example\\.com", "443", "^/logout$"));
                ctx.settings().set("filter.test.key", "ok");

                ctx.sessions().jar().set(new opentrap.session.Cookie("sid", "xyz", "example.com", "/", true, 0));
                opentrap.session.SessionRule sr = new opentrap.session.SessionRule();
                sr.name = "r1";
                sr.tools.add("repeater");
                sr.macroName = "login";
                ctx.sessions().rules().add(sr);
                opentrap.session.Macro macro = new opentrap.session.Macro("login");
                macro.items.add(new opentrap.session.Macro.Item(SVC, entry("/login", 10).request()));
                macro.extractions.add(new opentrap.session.Extraction("csrf",
                        opentrap.session.Extraction.From.REGEX, "tok=([a-z]+)"));
                ctx.sessions().macros().add(macro);

                LogEntry orgEntry = entry("/org", 20);
                ctx.organizer().add(new opentrap.organizer.OrganizerItem(
                        SVC, orgEntry.request(), orgEntry.response(), "interesting", "proxy"));

                LogEntry issueEntry = entry("/x", 10);
                Issue issue = Issue.builder("XSS")
                        .high().certain().service(SVC).path("/x").param("q")
                        .tags("owasp-a03", "xss")
                        .dedupe(Issue.Dedupe.SITE)
                        .request(issueEntry.request())
                        .response(issueEntry.response())
                        .build();
                issue.setSource("Scan 1");
                issue.addLocation("/y", "p");
                ctx.addIssue(issue);

                ScanTask task = new ScanTask(ScanTask.Type.AUDIT, "Audit of example.com", "Balanced");
                task.setScope("https://example.com");
                task.log("done");
                task.setState(ScanTask.State.FINISHED);
                ctx.addTask(task);

                ctx.store().add(entry("/a", 100));
                ctx.wsStore().add(new WebSocketMessage(1, "example.com",
                        WebSocketMessage.Direction.C2S, WebSocketMessage.Op.TEXT,
                        "hi".getBytes(StandardCharsets.UTF_8), false));

                var target = new opentrap.target.TargetTool();
                target.init(ctx);
                var comparer = new opentrap.comparer.ComparerTool();
                comparer.restoreState(new ArrayList<>(List.of("cmp-data".getBytes(StandardCharsets.UTF_8))));
                var decoder = new opentrap.decoder.DecoderTool();
                decoder.restoreState("decoded-input");
                var intruder = new opentrap.intruder.IntruderTool(ctx);
                intruder.restoreState("GET /?x=§1§ HTTP/1.1\r\nHost: example.com\r\n\r\n");
                var repeater = new opentrap.repeater.RepeaterTool();
                repeater.init(ctx);
                repeater.tabs();
                ctx.registerTool(target);
                ctx.registerTool(comparer);
                ctx.registerTool(decoder);
                ctx.registerTool(intruder);
                ctx.registerTool(repeater);

                // 1. v7 snapshot + store round-trip
                File v7 = tmp();
                try {
                    StateIO.save(ctx, v7);
                    SuiteContext back = new SuiteContext();
                    var backTarget = new opentrap.target.TargetTool();
                    backTarget.init(back);
                    var backComparer = new opentrap.comparer.ComparerTool();
                    var backDecoder = new opentrap.decoder.DecoderTool();
                    var backIntruder = new opentrap.intruder.IntruderTool(back);
                    var backRepeater = new opentrap.repeater.RepeaterTool();
                    backRepeater.init(back);
                    backRepeater.tabs();
                    back.registerTool(backTarget);
                    back.registerTool(backComparer);
                    back.registerTool(backDecoder);
                    back.registerTool(backIntruder);
                    back.registerTool(backRepeater);

                    int count = StateIO.restore(back, v7);
                    Expect.equal(count, 1, "v7 history entry reopened");
                    Expect.equal(back.scope().include().size(), 1, "scope include preserved");
                    Expect.equal(back.scope().exclude().size(), ctx.scope().exclude().size(), "scope exclude preserved");
                    Expect.equal(back.settings().get("filter.test.key", ""), "ok", "settings preserved");
                    Expect.equal(back.sessions().jar().size(), 1, "cookie jar preserved");
                    Expect.equal(back.sessions().rules().size(), 1, "session rule preserved");
                    Expect.equal(back.sessions().macros().size(), 1, "macro preserved");
                    Expect.equal(back.organizer().all().size(), 1, "organizer item preserved");
                    Expect.equal(back.issues().size(), 1, "issue preserved");
                    Expect.equal(back.issues().get(0).locationCount(), 2, "issue locations preserved");
                    Expect.equal(back.tasks().size(), 1, "scan task snapshot preserved");
                    Expect.equal(back.wsStore().size(), 1, "websocket frame preserved");
                    Expect.notNull(backComparer.saveState(), "comparer state restored");
                    Expect.equal(backDecoder.saveState(), "decoded-input", "decoder state restored");
                    Expect.equal(backIntruder.saveState(), "GET /?x=§1§ HTTP/1.1\r\nHost: example.com\r\n\r\n",
                            "intruder state restored");
                    Expect.notNull(backRepeater.saveState(), "repeater tab state restored");
                    back.wsStore().closeStore();
                    back.store().closeStore();
                } finally {
                    v7.delete();
                }

                // 2. Non-null v6 zip archive round-trip
                File v6 = tmp();
                try {
                    java.util.LinkedHashMap<String, java.io.Serializable> toolStates = new java.util.LinkedHashMap<>();
                    for (ToolModule t : ctx.tools()) {
                        java.io.Serializable s = t.saveState();
                        if (s != null) toolStates.put(t.name(), s);
                    }
                    try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(v6)))) {
                        zos.putNextEntry(new ZipEntry("opentrap"));
                        ObjectOutputStream oos = new ObjectOutputStream(zos);
                        oos.writeInt(6);
                        oos.writeObject(new ArrayList<>(ctx.store().all()));
                        oos.writeObject(ctx.scope());
                        oos.writeObject(ctx.settings().snapshot());
                        oos.writeObject(ctx.sessions().snapshot());
                        oos.writeObject(ctx.organizer().snapshot());
                        oos.writeObject(new ArrayList<>(ctx.issues()));
                        oos.writeObject(toolStates);
                        oos.writeObject(new ArrayList<>(ctx.taskSnapshots()));
                        oos.flush();
                        zos.closeEntry();
                    }
                    SuiteContext backV6 = new SuiteContext();
                    int n = StateIO.restore(backV6, v6);
                    Expect.equal(n, 1, "v6 archive entry restored");
                    Expect.equal(backV6.issues().size(), 1, "v6 archive issue restored");
                    Expect.equal(backV6.tasks().size(), 1, "v6 archive task restored");
                    Expect.equal(backV6.sessions().macros().size(), 1, "v6 archive macro restored");
                    backV6.wsStore().closeStore();
                    backV6.store().closeStore();
                } finally {
                    v6.delete();
                }
            } catch (Exception e) { throw new RuntimeException(e); }
        });

        Harness.test("project deserialization rejects non-allowlisted classes", () -> {
            try {
                java.io.ByteArrayOutputStream badPropBytes = new java.io.ByteArrayOutputStream();
                try (ObjectOutputStream oos = new ObjectOutputStream(badPropBytes)) {
                    oos.writeObject(new java.util.Properties());
                }
                byte[] badObj = badPropBytes.toByteArray();

                // 1. v7 snapshot path (StateIO.applySessionState)
                boolean snapRejected = false;
                try {
                    StateIO.applySessionState(new SuiteContext(), badObj);
                } catch (java.io.InvalidClassException expected) {
                    snapRejected = true;
                }
                Expect.isTrue(snapRejected, "applySessionState rejects non-allowlisted class with InvalidClassException");

                // 2. v6 zip archive path (StateIO.restoreV6), including disallowed element nested in ArrayList
                File badZip = tmp();
                try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(badZip)))) {
                    zos.putNextEntry(new ZipEntry("opentrap"));
                    ObjectOutputStream oos = new ObjectOutputStream(zos);
                    oos.writeInt(6);
                    ArrayList<Object> nested = new ArrayList<>();
                    nested.add(new java.util.Properties());
                    oos.writeObject(nested);
                    oos.flush();
                    zos.closeEntry();
                }
                boolean zipRejected = false;
                try {
                    StateIO.restoreV6(new SuiteContext(), badZip);
                } catch (java.io.InvalidClassException expected) {
                    zipRejected = true;
                } finally {
                    badZip.delete();
                }
                Expect.isTrue(zipRejected, "restoreV6 rejects non-allowlisted nested class with InvalidClassException");

                // 3. v7 entry index path (LogEntry.fromIndex)
                boolean entryRejected = false;
                try {
                    LogEntry.fromIndex(badObj, null);
                } catch (java.io.InvalidClassException expected) {
                    entryRejected = true;
                }
                Expect.isTrue(entryRejected, "LogEntry.fromIndex rejects non-allowlisted class with InvalidClassException");

                // 4. v7 websocket index path (WebSocketMessage.fromIndex)
                boolean wsRejected = false;
                try {
                    WebSocketMessage.fromIndex(badObj, null);
                } catch (java.io.InvalidClassException expected) {
                    wsRejected = true;
                }
                Expect.isTrue(wsRejected, "WebSocketMessage.fromIndex rejects non-allowlisted class with InvalidClassException");
            } catch (AssertionError ae) {
                throw ae;
            } catch (Exception e) {
                throw new AssertionError("expected InvalidClassException, got: " + e, e);
            }
        });
    }
}
