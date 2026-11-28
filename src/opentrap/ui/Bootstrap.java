package opentrap.ui;

import opentrap.core.SuiteContext;
import javax.swing.SwingUtilities;
import java.nio.file.Path;

/** Registers every tool with the suite shell, in tab order. */
public final class Bootstrap {
    private Bootstrap() {}

    public static void registerTools(SuiteContext ctx, SuiteFrame frame, Path home) throws Exception {
        // Top-level tabs, one per tool. WebSockets lives
        // under Proxy; session handling is a window from the menu; CSRF PoC and
        // content discovery are right-click engagement tools (registered below).
        frame.register(new opentrap.dashboard.DashboardTool());
        frame.register(new opentrap.target.TargetTool());
        frame.register(new opentrap.proxy.ProxyTool());
        frame.register(new opentrap.scanner.ScannerTool());
        frame.register(new opentrap.intruder.IntruderTool(ctx));
        frame.register(new opentrap.repeater.RepeaterTool());
        frame.register(new opentrap.collaborator.CollaboratorTool());
        frame.register(new opentrap.sequencer.SequencerTool());
        frame.register(new opentrap.decoder.DecoderTool());
        frame.register(new opentrap.comparer.ComparerTool());
        frame.register(new opentrap.logger.LoggerTool());
        frame.register(new opentrap.organizer.OrganizerTool());
        frame.register(new opentrap.extensions.ExtensionsTool());
        frame.register(new opentrap.discover.DiscoverTool());

        registerEngagementActions(ctx);
    }

    /**
     * Right-click actions that open their own window (engagement tools),
     * plus the session-macro recorder, all surfaced through the "send to ..."
     * context menu rather than as main tabs.
     */
    private static void registerEngagementActions(SuiteContext ctx) {
        // Registered in the order the submenu lists them.
        ctx.registerSink("find references", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opentrap.engagement.FindWindow(ctx, opentrap.engagement.FindWindow.Kind.REFERENCES, svc, req).setVisible(true)));
        ctx.registerSink("find comments", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opentrap.engagement.FindWindow(ctx, opentrap.engagement.FindWindow.Kind.COMMENTS, svc, req).setVisible(true)));
        ctx.registerSink("find scripts", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opentrap.engagement.FindWindow(ctx, opentrap.engagement.FindWindow.Kind.SCRIPTS, svc, req).setVisible(true)));
        ctx.registerSink("analyse target", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opentrap.engagement.AnalysisWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("compare site maps", (svc, req, resp, cap) -> SwingUtilities.invokeLater(() ->
                new opentrap.engagement.CompareSiteMapsWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("CSRF PoC", (svc, req, resp, cap) ->
                SwingUtilities.invokeLater(() -> new opentrap.csrf.CsrfWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("clickjacking PoC", (svc, req, resp, cap) ->
                SwingUtilities.invokeLater(() -> new opentrap.clickjack.ClickjackWindow(ctx, svc, req).setVisible(true)));
        ctx.registerSink("content discovery", (svc, req, resp, cap) ->
                SwingUtilities.invokeLater(() -> new opentrap.discovery.DiscoveryWindow(ctx, svc).setVisible(true)));
        ctx.registerSink("session macro", (svc, req, resp, cap) ->
                ctx.sessions().recordToMacro(svc, req));
    }
}
