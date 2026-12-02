package slowly;

import opensuite.core.SuiteContext;
import opensuite.core.ToolModule;

import javax.swing.*;
import java.io.Serializable;

/**
 * An extension that misbehaves on demand. What it does comes from the system
 * property named by {@link #MODE}, read as it runs, since the test that loads
 * it from a jar cannot reach its fields through its own class loader. It
 * reports what happened to it through its saved state.
 */
public class SlowExtension implements ToolModule {
    /** The system property that says how to misbehave. */
    public static final String MODE = "opensuite.test.slow";

    private SuiteContext ctx;
    private int issues, sites, later, settings, sends;

    private static String mode() { return System.getProperty(MODE, ""); }
    private static boolean is(String mode) { return mode.equals(mode()); }

    /** Sleeps until woken. */
    private static void sleep() {
        try { Thread.sleep(60_000); }
        catch (InterruptedException woken) { Thread.currentThread().interrupt(); }
    }

    /** Sleeps through every interrupt for {@code millis}, or for ever when it is 0: a thread that will not stop. */
    private static void stick(long millis) {
        long until = millis > 0 ? System.currentTimeMillis() + millis : Long.MAX_VALUE;
        while (millis <= 0 || System.currentTimeMillis() < until) {
            try { Thread.sleep(millis > 0 ? Math.max(1, until - System.currentTimeMillis()) : 60_000); }
            catch (InterruptedException ignored) { }
        }
    }

    @Override public String name() { return "slowly"; }

    @Override public void init(SuiteContext ctx) {
        this.ctx = ctx;
        switch (mode()) {
            case "init-sleep" -> sleep();
            case "listener-sleep", "listener-stick", "listener-stick-a-while", "listener-throws" -> {
                boolean stuck = is("listener-stick") || is("listener-stick-a-while");
                ctx.addIssueListener(i -> {
                    issues++;
                    if (is("listener-throws")) throw new IllegalStateException("boom from an extension");
                    if (stuck) stick(is("listener-stick-a-while") ? 1_500 : 0); else sleep();
                });
                ctx.addSiteMapListener(e -> { sites++; if (stuck) stick(is("listener-stick-a-while") ? 1_500 : 0); else sleep(); });
                ctx.addIssueListener(i -> later++);
                ctx.settings().addListener(key -> settings++);
            }
            default -> { }
        }
    }

    @Override public SuiteContext.MessageSink sink() {
        return (svc, req, resp, caption) -> { sends++; if (is("sink-sleep")) sleep(); };
    }

    @Override public Tab[] tabs() { return new Tab[]{ new Tab("slowly", new JPanel()) }; }

    @Override public void shutdown() { ctx.alert("slowly", "shutdown"); }

    @Override public Serializable saveState() {
        if (is("save-sleep")) sleep();
        if (is("save-foreign")) return new Own("a project file may not hold this");
        return "issues=" + issues + ";sites=" + sites + ";later=" + later + ";settings=" + settings
                + ";sends=" + sends + ";thread=" + Thread.currentThread().getName();
    }

    @Override public void restoreState(Serializable state) { if (is("restore-sleep")) sleep(); }

    /** A class of the extension's own, which a project file may not hold. */
    public static final class Own implements Serializable {
        private static final long serialVersionUID = 1L;
        final String what;
        Own(String what) { this.what = what; }
    }
}
