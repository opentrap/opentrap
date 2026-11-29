package opensuite.intruder;

import opensuite.ui.Ui;

import javax.swing.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Payloads made of a repeated string at a range of lengths, for exercising an
 * application's length handling and input limits.
 */
class CharacterBlocksGenerator extends AbstractGenerator {

    private final JTextField base = Ui.field("A", 12);
    private final JTextField min = Ui.shortField("100");
    private final JTextField max = Ui.shortField("1000");
    private final JTextField step = Ui.shortField("100");
    private final JPanel panel;

    CharacterBlocksGenerator() {
        javax.swing.event.DocumentListener dl = new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e)  { fire(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e)  { fire(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { fire(); }
        };
        for (JTextField f : new JTextField[]{base, min, max, step}) f.getDocument().addDocumentListener(dl);
        panel = Ui.form("base string:", Ui.natural(base),
                "min length:", Ui.natural(min),
                "max length:", Ui.natural(max),
                "step:", Ui.natural(step));
    }

    private static int num(JTextField f, int def) {
        try { return Integer.parseInt(f.getText().trim()); } catch (Exception e) { return def; }
    }

    @Override public String label() { return " character blocks"; }
    @Override public JComponent config() { return panel; }
    @Override public int count() { return blocks(base.getText(), num(min, 0), num(max, 0), num(step, 0), CAP, true).size(); }
    @Override public List<String> generate() { return blocks(base.getText(), num(min, 0), num(max, 0), num(step, 0), CAP, false); }

    /** Largest single block: beyond this a payload is no longer a sensible request. */
    static final int MAX_BLOCK = 1_000_000;

    /**
     * The base string repeated (and cut) to each length from min to max in
     * steps. {@code countOnly} skips building the strings.
     */
    static List<String> blocks(String base, int min, int max, int step, int cap, boolean countOnly) {
        List<String> out = new ArrayList<>();
        if (base == null || base.isEmpty() || min < 0 || max < min || step <= 0) return out;
        for (long len = min; len <= max && len <= MAX_BLOCK && out.size() < cap; len += step) {
            if (countOnly) { out.add(""); continue; }
            StringBuilder sb = new StringBuilder((int) len);
            while (sb.length() < len) sb.append(base);
            sb.setLength((int) len);
            out.add(sb.toString());
        }
        return out;
    }
}
