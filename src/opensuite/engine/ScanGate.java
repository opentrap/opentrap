package opensuite.engine;

import opensuite.core.HttpService;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A hard stop for a scan's requests, kept by Open Suite's own add-on inside
 * the engine (engine-addon/). The engine's pause lets tests under way go on
 * sending; a hold here makes every request the crawler or the auditor is about
 * to send to the scan's sites wait until it is let go.
 *
 * <p>A hold is a lease: it names a time a few seconds ahead, and is renewed
 * while it is wanted. If Open Suite stops renewing it, for any reason, the
 * engine lets the requests go by itself, so a scan cannot be left stuck.
 * An engine without the add-on ignores all of this and pauses softly as before.
 */
public final class ScanGate {

    static final String PREFIX = "opensuite.hold.";
    private static final long LEASE_MS = 10_000, RENEW_MS = 3_000;

    private record Hold(ZapApi api, String sites) {}

    private static final Map<Integer, Hold> HELD = new ConcurrentHashMap<>();
    private static Thread renewer;

    private ScanGate() {}

    /** Hold the requests of this task to these sites ("http://host:port"). Asking again changes nothing. */
    public static void hold(ZapApi api, int task, Collection<String> sites) {
        if (api == null || sites == null || sites.isEmpty()) return;
        Hold h = new Hold(api, sitesValue(sites));
        if (h.sites().isEmpty()) return;
        HELD.put(task, h);
        write(task, h);
        startRenewer();
    }

    /** Let this task's requests go. */
    public static void release(ZapApi api, int task) {
        Hold h = HELD.remove(task);
        if (h == null) return;
        try { h.api().clearGlobalVar(PREFIX + task); } catch (Exception ignore) { /* the lease runs out by itself */ }
    }

    public static boolean holding(int task) { return HELD.containsKey(task); }

    /**
     * The number of another task that is holding one of these sites, or null.
     * The add-on tells requests apart by where they go and not by which scan
     * sent them, so one scan's hold stops every scan of the same site; a scan
     * that is stopped so has to be able to say whose hold it is waiting on.
     */
    public static Integer heldByOther(int task, Collection<String> sites) {
        List<String> mine = List.of(sitesValue(sites).split(" "));
        for (Map.Entry<Integer, Hold> e : HELD.entrySet()) {
            if (e.getKey() == task) continue;
            for (String theirs : e.getValue().sites().split(" "))
                if (!theirs.isEmpty() && mine.contains(theirs)) return e.getKey();
        }
        return null;
    }

    private static void write(int task, Hold h) {
        try { h.api().setGlobalVar(PREFIX + task, value(System.currentTimeMillis() + LEASE_MS, h.sites())); }
        catch (Exception ignore) { /* an engine that cannot be reached is not sending either */ }
    }

    private static synchronized void startRenewer() {
        if (renewer != null && renewer.isAlive()) return;
        renewer = new Thread(() -> {
            try {
                while (!HELD.isEmpty()) {
                    Thread.sleep(RENEW_MS);
                    for (Map.Entry<Integer, Hold> e : HELD.entrySet()) write(e.getKey(), e.getValue());
                }
            } catch (InterruptedException ignore) { }
        }, "scan-gate");
        renewer.setDaemon(true);
        renewer.start();
    }

    /** What the add-on reads: the time the hold runs out, then each site as host:port. */
    static String value(long until, String sites) { return until + " " + sites; }

    /** Sites written "http://host:port" as the add-on compares them: "host:port", the usual port filled in. */
    static String sitesValue(Collection<String> sites) {
        List<String> out = new ArrayList<>();
        for (String s : sites) {
            try {
                HttpService svc = HttpService.parse(s);
                String hp = svc.host() + ":" + svc.port();
                if (!out.contains(hp)) out.add(hp);
            } catch (RuntimeException ignore) { }
        }
        return String.join(" ", out);
    }
}
