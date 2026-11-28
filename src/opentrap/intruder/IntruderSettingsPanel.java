package opentrap.intruder;

import opentrap.core.Settings;
import opentrap.ui.OptionsPage;
import opentrap.ui.Sections;
import opentrap.ui.Ui;
import opentrap.ui.settings.SettingsPage;

import javax.swing.*;
import java.awt.*;

/**
 * Settings &gt; Tools &gt; Intruder: how the tool itself behaves. The values of
 * one attack stay on that attack's own Settings pane.
 */
public class IntruderSettingsPanel extends SettingsPage {

    public static final String THREADS_KEY   = "intruder.threads";
    public static final String THROTTLE_KEY  = "intruder.throttleMs";
    public static final String REDIRECTS_KEY = "intruder.followRedirects";

    /** Where the side panel stands: {@code right} or {@code left}. */
    public static final String SIDE_POSITION = "intruder.side.position";
    /** How the side panel opens: {@code auto} or {@code collapsed}. */
    public static final String SIDE_MODE = "intruder.side.mode";
    /** What Auto does to a parameter's value: {@code replace} or {@code append}. */
    public static final String AUTO_PLACE = "intruder.autoPlace";
    /** What a new tab starts with: {@code default}, {@code first} or {@code last}. */
    public static final String NEW_TAB = "intruder.newTab";
    /** Closing a running attack: {@code background}, {@code delete} or {@code ask}. */
    public static final String CLOSE_RUNNING = "intruder.close.running";
    /** Closing a finished attack: {@code save}, {@code delete} or {@code ask}. */
    public static final String CLOSE_FINISHED = "intruder.close.finished";
    /** Where the predefined payload lists come from: {@code builtin} or {@code custom}. */
    public static final String LISTS = "intruder.lists";
    public static final String LISTS_DIR = "intruder.lists.dir";

    public IntruderSettingsPanel(Settings s) {
        // ---- side panel layout: two captioned groups parted by a rule ----
        JRadioButton[] position = radios(s, SIDE_POSITION, "right", new String[] { "left", "right" }, "Left", "Right");
        JRadioButton[] mode = radios(s, SIDE_MODE, "auto", new String[] { "auto", "collapsed" },
                "Auto-expanded when there is enough space", "Always collapsed");
        JPanel layout = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        layout.setOpaque(false);
        layout.add(group("Position", position));
        JComponent rule = new JComponent() {
            @Override public Dimension getPreferredSize() { return new Dimension(83, 46); }
            @Override protected void paintComponent(Graphics g) {
                g.setColor(opentrap.ui.Theme.BORDER);
                g.fillRect(41, 0, 1, getHeight());
            }
        };
        layout.add(rule);
        layout.add(group("Display mode", mode));
        block("Default Intruder side panel layout", Kind.USER,
                "Use these settings to choose the default layout of the Intruder side panel.",
                () -> { s.remove(SIDE_POSITION); s.remove(SIDE_MODE); reselect(position, 1); reselect(mode, 0); },
                layout);

        JRadioButton[] place = radios(s, AUTO_PLACE, "replace", new String[] { "replace", "append" },
                "Replace base parameter value", "Append to base parameter value");
        block("Automatic payload placement", Kind.USER,
                "Use these settings to control whether any automatically-placed payload positions will replace or append to the existing parameter values.",
                () -> { s.remove(AUTO_PLACE); reselect(place, 0); },
                place[0], place[1]);

        JRadioButton[] tab = radios(s, NEW_TAB, "default", new String[] { "default", "first", "last" },
                "Use default attack configuration", "Copy configuration from first tab", "Copy configuration from last tab");
        block("New tab configuration", Kind.USER,
                "Use these settings to control which tab configuration Intruder uses when new tabs are opened.",
                () -> { s.remove(NEW_TAB); reselect(tab, 0); },
                tab[0], tab[1], tab[2]);

        JRadioButton[] running = radios(s, CLOSE_RUNNING, "ask", new String[] { "background", "delete", "ask" },
                "Continue my attack in the background", "Delete my attack", "Ask me what to do each time");
        JRadioButton[] finished = radios(s, CLOSE_FINISHED, "ask", new String[] { "save", "delete", "ask" },
                "Save my attack to the project file", "Delete my attack", "Ask me what to do each time");
        block("Behavior when closing result windows", Kind.USER,
                "Use these settings to control Intruder's behavior when closing result windows.",
                () -> { s.remove(CLOSE_RUNNING); s.remove(CLOSE_FINISHED); reselect(running, 2); reselect(finished, 2); },
                Sections.gap(5), Sections.caption("When closing attacks that are in progress:"), Sections.gap(5),
                wide(running[0]), wide(running[1]), wide(running[2]),
                Sections.gap(15), Sections.caption("When closing finished attacks:"), Sections.gap(5),
                wide(finished[0]), wide(finished[1]), wide(finished[2]));

        JRadioButton[] lists = radios(s, LISTS, "builtin", new String[] { "builtin", "custom" },
                "Use the built-in payload lists", "Load payload lists from a custom directory");
        JPanel dir = pathRow(s, LISTS_DIR, "", true, "Select directory ...");
        block("Predefined payload lists", Kind.USER,
                "Use these settings to choose where Intruder's predefined payload lists come from. A custom directory offers each text file in it as a list, one payload to a line.",
                () -> { s.remove(LISTS); s.remove(LISTS_DIR); reselect(lists, 0); },
                lists[0], lists[1], OptionsPage.indent(dir, 22));
    }

    /** A caption over a row of radios. */
    private static JPanel group(String caption, JRadioButton[] radios) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        for (int i = 0; i < radios.length; i++) {
            if (i > 0) row.add(Box.createHorizontalStrut(14));
            radios[i].setBorder(Ui.pad(0, 2, 0, 0));
            radios[i].setIconTextGap(radios[i].getIconTextGap() + 3);
            row.add(radios[i]);
        }
        JLabel head = Sections.caption(caption);
        head.setPreferredSize(new Dimension(head.getPreferredSize().width, 13));
        return Sections.column(0, head, Sections.gap(14), row);
    }

    /** A radio whose text stands a little further from its mark, as the reference sets these lists. */
    private static JRadioButton wide(JRadioButton r) {
        r.setIconTextGap(r.getIconTextGap() + 6);
        return r;
    }

    /** Put a restored group back on its default without storing anything. */
    private static void reselect(JRadioButton[] radios, int index) {
        if (!radios[index].isSelected()) radios[index].setSelected(true);
    }
}
