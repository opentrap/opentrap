package opensuite.ui;

import opensuite.core.SuiteContext;
import javax.swing.SwingUtilities;
import java.nio.file.Path;

/** Registers every tool with the suite shell, in tab order. */
public final class Bootstrap {
    private Bootstrap() {}

    /** Registers every tool with the suite shell, in tab order, and returns the loader that runs extensions loaded at run time. */
    public static opensuite.extensions.ExtensionLoader registerTools(SuiteContext ctx, SuiteFrame frame, Path home) throws Exception {
        // Extensions loaded at run time come and go after the window is built; their loader is made here so it lives as long as the shell,
        // and keeps its list under the home folder so the extensions load again next time.
        opensuite.extensions.ExtensionLoader extensions =
                new opensuite.extensions.ExtensionLoader(ctx, frame, home.resolve("extensions.tsv"));

        // Top-level tabs, one per tool. WebSockets lives
        // under Proxy; session handling is a window from the menu; CSRF PoC and
        // content discovery are right-click engagement tools (registered below).
        frame.register(new opensuite.dashboard.DashboardTool());
        frame.register(new opensuite.target.TargetTool());
        frame.register(new opensuite.proxy.ProxyTool());
        frame.register(new opensuite.scanner.ScannerTool());
        frame.register(new opensuite.intruder.IntruderTool(ctx));
        frame.register(new opensuite.repeater.RepeaterTool());
        frame.register(new opensuite.collaborator.CollaboratorTool());
        frame.register(new opensuite.sequencer.SequencerTool());
        frame.register(new opensuite.decoder.DecoderTool());
        frame.register(new opensuite.comparer.ComparerTool());
        frame.register(new opensuite.logger.LoggerTool());
        frame.register(new opensuite.organizer.OrganizerTool());
        frame.register(new opensuite.extensions.ExtensionsTool(extensions));
        frame.register(new opensuite.discover.DiscoverTool());

        registerEngagementActions(ctx);
        return extensions;
    }

    /**
     * Right-click actions that open their own window (engagement tools),
     * plus the session-macro recorder, all surfaced through the "send to ..."
     * context menu rather than as main tabs.
     */
    private static void registerEngagementActions(SuiteContext ctx) {
        // Registered in the order the submenu lists them.
        ctx.registerSink("find references", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opensuite.engagement.FindWindow(ctx, opensuite.engagement.FindWindow.Kind.REFERENCES, svc, req).setVisible(true)));
        ctx.registerSink("find comments", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opensuite.engagement.FindWindow(ctx, opensuite.engagement.FindWindow.Kind.COMMENTS, svc, req).setVisible(true)));
        ctx.registerSink("find scripts", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opensuite.engagement.FindWindow(ctx, opensuite.engagement.FindWindow.Kind.SCRIPTS, svc, req).setVisible(true)));
        ctx.registerSink("analyse target", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opensuite.engagement.AnalysisWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("compare site maps", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opensuite.engagement.CompareSiteMapsWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("CSRF PoC", (svc, req, resp, cap) ->
                SwingUtilities.invokeLater(() -> new opensuite.csrf.CsrfWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("clickjacking PoC", (svc, req, resp, cap) ->
                SwingUtilities.invokeLater(() -> new opensuite.clickjack.ClickjackWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("content discovery", (svc, req, resp, cap) ->
                SwingUtilities.invokeLater(() -> new opensuite.discovery.DiscoveryWindow(ctx, svc).setVisible(true)));
        ctx.registerSink("session macro", (svc, req, resp, cap) ->
                ctx.sessions().recordToMacro(svc, req));
    }
}
