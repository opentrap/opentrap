package opensuite.intruder;

import opensuite.ui.Ui;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds payloads from every combination of the items in up to eight
 * positions, each followed by its separator: a list of first parts, an "@", and
 * a list of second parts, for instance, gives every pairing.
 */
class CustomIteratorGenerator extends AbstractGenerator {

    static final int POSITIONS = 8;

    private final String[] items = new String[POSITIONS];
    private final String[] separators = new String[POSITIONS];
    private final JComboBox<String> position = Ui.combo(new String[]{"1", "2", "3", "4", "5", "6", "7", "8"});
    private final JTextArea list = new JTextArea(6, 28);
    private final JTextField separator = Ui.shortField("");
    private final JPanel panel;
    private int shown = 0;
    private boolean loading;

    CustomIteratorGenerator() {
        java.util.Arrays.fill(items, "");
        java.util.Arrays.fill(separators, "");
        list.setFont(Ui.MONO);
        position.addActionListener(e -> { store(); shown = position.getSelectedIndex(); load(); });
        javax.swing.event.DocumentListener dl = new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e)  { edited(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e)  { edited(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { edited(); }
        };
        list.getDocument().addDocumentListener(dl);
        separator.getDocument().addDocumentListener(dl);
        JScrollPane sp = Ui.scroll(list);
        sp.setPreferredSize(new Dimension(320, 120));
        panel = Ui.vbox(
                Ui.note("Each position holds a list of items, one per line. Each payload combines one "
                        + "item from every non-empty position, each followed by that "
                        + "position's separator."),
                Ui.form("position:", Ui.natural(position),
                        "items for this position:", sp,
                        "separator after this position:", Ui.natural(separator)));
    }

    private void edited() { if (loading) return; store(); fire(); }

    private void store() {
        items[shown] = list.getText();
        separators[shown] = separator.getText();
    }

    private void load() {
        loading = true;
        list.setText(items[shown]);
        separator.setText(separators[shown]);
        loading = false;
    }

    private List<List<String>> lists() {
        List<List<String>> out = new ArrayList<>();
        for (String s : items) {
            List<String> l = new ArrayList<>();
            for (String line : s.split("\r\n|\r|\n")) if (!line.isEmpty()) l.add(line);
            out.add(l);
        }
        return out;
    }

    @Override public String label() { return " custom iterator"; }
    @Override public JComponent config() { return panel; }

    @Override public int count() {
        long n = 1;
        boolean any = false;
        for (List<String> l : lists()) {
            if (l.isEmpty()) continue;
            any = true;
            n = Math.min((long) CAP, n * l.size());
        }
        return any ? (int) n : 0;
    }

    @Override public List<String> generate() { return combine(lists(), List.of(separators), CAP); }

    /**
     * Every combination, the last used position changing fastest. Positions
     * with no items are skipped along with their separators.
     */
    static List<String> combine(List<List<String>> positions, List<String> separators, int cap) {
        List<List<String>> used = new ArrayList<>();
        List<String> seps = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++) {
            if (positions.get(i).isEmpty()) continue;
            used.add(positions.get(i));
            seps.add(i < separators.size() && separators.get(i) != null ? separators.get(i) : "");
        }
        List<String> out = new ArrayList<>();
        if (used.isEmpty()) return out;
        int[] idx = new int[used.size()];
        while (out.size() < cap) {
            StringBuilder sb = new StringBuilder();
            for (int p = 0; p < used.size(); p++) sb.append(used.get(p).get(idx[p])).append(seps.get(p));
            out.add(sb.toString());
            int p = used.size() - 1;
            while (p >= 0) {
                if (++idx[p] < used.get(p).size()) break;
                idx[p] = 0;
                p--;
            }
            if (p < 0) break;
        }
        return out;
    }
}
