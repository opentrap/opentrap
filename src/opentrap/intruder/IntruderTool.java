package opentrap.intruder;

import opentrap.core.HttpService;
import opentrap.core.SuiteContext;
import opentrap.core.ToolModule;
import opentrap.ui.Ui;
import opentrap.ui.ResourcePoolPanel;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Intruder tool: automated customised attacks. Each numbered tab is one
 * attack configuration with its own target, payload positions, payload sets,
 * resource pool and settings, as in the reference; sending a request to
 * Intruder opens it in a new tab. Starting an attack opens a results window
 * that fills in as responses arrive.
 */
public class IntruderTool implements ToolModule {

    private final SuiteContext ctx;
    private final JTabbedPane tabs = new JTabbedPane();
    private final AtomicInteger tabCounter = new AtomicInteger(0);
    private final AtomicInteger attackCounter = new AtomicInteger(0);

    public IntruderTool(SuiteContext ctx) {
        this.ctx = ctx;
    }

    /** One attack configuration: everything a numbered tab holds. */
    private final class AttackTab extends JPanel {
        final TargetPanel target = new TargetPanel();
        final PositionsPanel positions = new PositionsPanel();
        final PayloadsPanel payloads = new PayloadsPanel();
        final OptionsPanel options = new OptionsPanel();
        final ResourcePoolPanel resourcePool = new ResourcePoolPanel();

        AttackTab() {
            super(new BorderLayout());
            positions.onChange(() ->
                    payloads.setAttack(positions.attackType(), positions.positionCount()));
            positions.setStartAction(() -> startAttack(this));
            payloads.setStartAction(() -> startAttack(this));
            payloads.setAttack(positions.attackType(), positions.positionCount());
            if (ctx != null) options.applyDefaults(ctx.settings());

            // Single-view layout, as in the reference: the attack header, target row
            // and positions editor on the left; on the right the Payloads, Resource
            // pool and Settings panes, switched by a vertical tab strip on the edge.
            positions.setTargetRow(target);

            final CardLayout cards = new CardLayout();
            final JPanel panes = new JPanel(cards);
            panes.setOpaque(false);
            JPanel strip = new JPanel();
            strip.setLayout(new BoxLayout(strip, BoxLayout.Y_AXIS));
            strip.setOpaque(true);
            strip.setBackground(opentrap.ui.Theme.CHROME);
            strip.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0, Ui.GRID));
            ButtonGroup group = new ButtonGroup();
            Object[][] items = {
                {"Payloads", payloads, opentrap.ui.Glyphs.section(18, opentrap.ui.Theme.ICON)},
                {"Resource pool", resourcePool, opentrap.ui.Glyphs.clock(18, opentrap.ui.Theme.ICON)},
                {"Settings", options, opentrap.ui.Glyphs.gear(18, opentrap.ui.Theme.ICON)},
            };
            for (Object[] it : items) {
                final String name = (String) it[0];
                panes.add((Component) it[1], name);
                opentrap.ui.VerticalTab t = new opentrap.ui.VerticalTab(name, (javax.swing.Icon) it[2]);
                t.addActionListener(e -> cards.show(panes, name));
                group.add(t);
                strip.add(t);
            }
            ((AbstractButton) strip.getComponent(0)).setSelected(true);
            strip.add(Box.createVerticalGlue());

            JPanel right = new JPanel(new BorderLayout());
            right.add(panes, BorderLayout.CENTER);
            right.add(strip, BorderLayout.EAST);

            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, positions, right);
            split.setDividerSize(5);
            Ui.balance(split, 0.69);
            add(split, BorderLayout.CENTER);
        }

        /** Concurrency from the chosen resource pool, capped by the Settings pane's thread count when it is lower. */
        int poolThreads() {
            opentrap.core.ResourcePool p = resourcePool.selected();
            return Math.max(1, Math.min(options.threads(), p.effectiveConcurrent()));
        }

        /** Pacing: the pool's delay when it has one, else the Settings pane's throttle. */
        long poolThrottle() {
            opentrap.core.ResourcePool p = resourcePool.selected();
            return p.delayOn() ? p.delayMs() : options.throttleMs();
        }
    }

    @Override public String name() { return "intruder"; }

    @Override public boolean alwaysTabbed() { return false; }

    @Override public void init(SuiteContext ctx) {
        // Settings > Intruder holds the defaults a new attack tab starts with;
        // the per-attack values stay on each tab's Settings pane.
        opentrap.ui.SettingsDialog.register("Intruder", () -> new IntruderSettingsPanel(ctx.settings()));
        ctx.registerSink("intruder", (svc, req, resp, cap) ->
                SwingUtilities.invokeLater(() -> {
                    AttackTab t = newTab(null);
                    t.target.set(svc);
                    t.positions.setRequest(svc, req);
                    t.payloads.setAttack(t.positions.attackType(), t.positions.positionCount());
                }));
        opentrap.ui.TabStrip.tabMenu(tabs, this::tabMenu, c -> renameTab(tabs.indexOfComponent(c)));
    }

    /** Open a new attack tab holding the example request, and select it. */
    private AttackTab newTab(String title) {
        AttackTab t = new AttackTab();
        String name = title != null && !title.isBlank() ? title : String.valueOf(tabCounter.incrementAndGet());
        tabs.addTab(name, t);
        opentrap.ui.TabStrip.closable(tabs, tabs.indexOfComponent(t));
        tabs.setSelectedComponent(t);
        return t;
    }

    /** The tab in front, or null when only the "+" tab is showing. */
    private AttackTab current() {
        return tabs.getSelectedComponent() instanceof AttackTab t ? t : null;
    }

    /** Every attack tab, in order (the "+" tab is not one). */
    private List<AttackTab> attackTabs() {
        List<AttackTab> out = new ArrayList<>();
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (tabs.getComponentAt(i) instanceof AttackTab t) out.add(t);
        }
        return out;
    }

    private void renameTab(int i) {
        if (i < 0) return;
        String name = JOptionPane.showInputDialog(ctx.frame(), "enter the new tab name", tabs.getTitleAt(i));
        if (name != null && !name.isBlank()) opentrap.ui.TabStrip.rename(tabs, i, name.trim());
    }

    private void closeTabs(java.util.function.Predicate<AttackTab> which) {
        for (AttackTab t : attackTabs()) {
            if (which.test(t) && opentrap.ui.TabStrip.count(tabs) > 1) tabs.remove(t);
        }
    }

    /** A copy of a tab: the same target and marked request in a new tab. */
    private void duplicate(AttackTab from) {
        AttackTab t = newTab(null);
        t.target.setText(from.target.text());
        t.target.setUpdateHostHeader(from.target.updateHostHeader());
        t.positions.setMarkedText(from.positions.markedText());
        t.payloads.setAttack(t.positions.attackType(), t.positions.positionCount());
    }

    /** The right-click menu of one tab's header, as the reference offers it. */
    private JPopupMenu tabMenu(Component c) {
        JPopupMenu m = new JPopupMenu();
        if (!(c instanceof AttackTab tab)) return m;
        int index = tabs.indexOfComponent(tab);
        item(m, "Rename tab", () -> renameTab(index));
        item(m, "Duplicate tab", () -> duplicate(tab));
        m.addSeparator();
        JMenuItem close = item(m, "Close tab", () -> closeTabs(t -> t == tab));
        JMenuItem others = item(m, "Close other tabs", () -> closeTabs(t -> t != tab));
        JMenuItem left = item(m, "Close tabs to the left",
                () -> closeTabs(t -> tabs.indexOfComponent(t) < tabs.indexOfComponent(tab)));
        JMenuItem right = item(m, "Close tabs to the right",
                () -> closeTabs(t -> tabs.indexOfComponent(t) > tabs.indexOfComponent(tab)));
        boolean many = opentrap.ui.TabStrip.count(tabs) > 1;
        close.setEnabled(many);
        others.setEnabled(many);
        left.setEnabled(index > 0);
        right.setEnabled(index < attackTabs().size() - 1);
        return m;
    }

    private static JMenuItem item(JPopupMenu m, String text, Runnable action) {
        JMenuItem mi = new JMenuItem(text);
        mi.setFont(Ui.PLAIN);
        mi.addActionListener(e -> action.run());
        m.add(mi);
        return mi;
    }

    @Override public Tab[] tabs() {
        if (tabs.getTabCount() == 0) newTab(null);
        return new Tab[]{ new Tab("intruder", opentrap.ui.TabStrip.wrap(tabs, () -> newTab(null))) };
    }

    /** One saved tab: its title, target, marked request and the Host-header tick. */
    private static final int S_TITLE = 0, S_TARGET = 1, S_MARKED = 2, S_HOST = 3;

    @Override public java.io.Serializable saveState() {
        ArrayList<String[]> out = new ArrayList<>();
        for (AttackTab t : attackTabs()) {
            out.add(new String[]{ tabs.getTitleAt(tabs.indexOfComponent(t)), t.target.text(),
                    t.positions.markedText(), String.valueOf(t.target.updateHostHeader()) });
        }
        return out.isEmpty() ? null : out;
    }

    @Override public void restoreState(java.io.Serializable state) {
        if (state instanceof String marked) {
            // A project saved before Intruder had tabs holds one marked request.
            AttackTab t = current() != null ? current() : newTab(null);
            t.positions.setMarkedText(marked);
            t.payloads.setAttack(t.positions.attackType(), t.positions.positionCount());
            return;
        }
        if (!(state instanceof List<?> saved) || saved.isEmpty()) return;
        for (AttackTab t : attackTabs()) tabs.remove(t);
        for (Object o : saved) {
            if (!(o instanceof String[] row) || row.length <= S_MARKED) continue;
            AttackTab t = newTab(row[S_TITLE]);
            t.target.setText(row[S_TARGET]);
            if (row.length > S_HOST) t.target.setUpdateHostHeader(Boolean.parseBoolean(row[S_HOST]));
            t.positions.setMarkedText(row[S_MARKED]);
            t.payloads.setAttack(t.positions.attackType(), t.positions.positionCount());
        }
        if (attackTabs().isEmpty()) newTab(null);
        // Keep the tab numbering above any restored numeric title.
        for (int i = 0; i < tabs.getTabCount(); i++) {
            try { tabCounter.accumulateAndGet(Integer.parseInt(tabs.getTitleAt(i).trim()), Math::max); }
            catch (NumberFormatException ignored) { /* a renamed tab */ }
        }
    }

    @Override public JMenu[] menus() {
        JMenu menu = new JMenu("intruder");
        JMenuItem start = new JMenuItem("Start attack");
        start.addActionListener(e -> { if (current() != null) startAttack(current()); });
        JMenuItem clear = new JMenuItem("Clear positions");
        clear.addActionListener(e -> { if (current() != null) current().positions.clearPositions(); });
        JMenuItem nt = new JMenuItem("New tab");
        nt.addActionListener(e -> newTab(null));
        JMenuItem open = new JMenuItem("Open saved attack...");
        open.addActionListener(e -> ResultsWindow.openSaved(ctx, ctx.frame()));
        for (JMenuItem mi : new JMenuItem[]{ start, open, clear, nt }) { mi.setFont(Ui.PLAIN); menu.add(mi); }
        return new JMenu[]{ menu };
    }

    private void startAttack(AttackTab tab) {
        final TargetPanel target = tab.target;
        final PositionsPanel positions = tab.positions;
        final PayloadsPanel payloads = tab.payloads;
        final OptionsPanel options = tab.options;
        int positionCount = positions.positionCount();
        if (positionCount == 0) {
            JOptionPane.showMessageDialog(ctx.frame(),
                    "No payload positions are defined. Use the positions tab to mark them.",
                    "intruder", JOptionPane.WARNING_MESSAGE);
            return;
        }

        List<PayloadSet> sets = payloads.activeSets();
        // Feed the marked positions' original values to transforming payload
        // types (character and case substitution) so they have base items.
        List<String> base = originalValues(positions.markedText());
        for (PayloadSet s : sets) s.setBase(base);
        List<List<String>> materialised = new ArrayList<>();
        boolean any = false;
        for (PayloadSet s : sets) {
            List<String> p = s.payloads();
            materialised.add(p);
            if (!p.isEmpty()) any = true;
        }
        if (!any) {
            JOptionPane.showMessageDialog(ctx.frame(),
                    "No payloads are configured. Add payloads on the payloads tab.",
                    "intruder", JOptionPane.WARNING_MESSAGE);
            return;
        }

        HttpService svc = target.service();
        if (svc.host().isEmpty()) {
            JOptionPane.showMessageDialog(ctx.frame(),
                    "No target host is set. Fill in the target tab.",
                    "intruder", JOptionPane.WARNING_MESSAGE);
            return;
        }

        ResponseGrep grep = options.responseGrep();
        ResultsWindow window = new ResultsWindow(ctx, attackCounter.incrementAndGet(), grep);
        String marked = positions.markedText();
        if (target.updateHostHeader()) marked = withHost(marked, svc);
        AttackEngine engine = new AttackEngine(ctx, svc, marked,
                positions.attackType(), positionCount, materialised, grep,
                tab.poolThreads(), options.followRedirects(), tab.poolThrottle(), options.mode(), window,
                options.engineOptions());
        window.setOnClose(engine::stop);
        window.setPauseControl(engine::setPaused);
        window.setVisible(true);
        engine.start();
    }

    /**
     * Rewrite the request's Host header so it names the target, which is what
     * "Update Host header to match target" asks for. A request with no Host
     * header gains one after the start line.
     */
    static String withHost(String marked, HttpService svc) {
        String host = svc.host() + (svc.defaultPort() ? "" : ":" + svc.port());
        String[] lines = marked.split("\r?\n", -1);
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isEmpty()) break;                     // end of the headers
            if (lines[i].regionMatches(true, 0, "Host:", 0, 5)) {
                lines[i] = "Host: " + host;
                return String.join("\r\n", lines);
            }
        }
        if (lines.length < 2) return marked;
        StringBuilder sb = new StringBuilder(lines[0]).append("\r\nHost: ").append(host);
        for (int i = 1; i < lines.length; i++) sb.append("\r\n").append(lines[i]);
        return sb.toString();
    }

    /** The original text between each marker pair, for transforming payloads. */
    private static List<String> originalValues(String markedText) {
        List<String> out = new ArrayList<>();
        String[] parts = markedText.split(String.valueOf(PositionsPanel.MARK), -1);
        for (int i = 1; i < parts.length; i += 2) out.add(parts[i]);
        return out;
    }
}
