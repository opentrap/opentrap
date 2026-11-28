package opentrap.ui.theme;

import opentrap.ui.Theme;

import javax.swing.*;
import javax.swing.plaf.ComponentUI;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import java.awt.*;

/**
 * A split pane whose divider reads as a single hairline, as in the reference:
 * the grab area keeps a comfortable width but only one pixel of it is drawn.
 */
public class FlatSplitPaneUI extends BasicSplitPaneUI {

    public static ComponentUI createUI(JComponent c) { return new FlatSplitPaneUI(); }

    @Override public BasicSplitPaneDivider createDefaultDivider() {
        return new BasicSplitPaneDivider(this) {
            @Override public void paint(Graphics g) {
                g.setColor(Theme.BG);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(Theme.BORDER);
                if (orientation == JSplitPane.HORIZONTAL_SPLIT) g.fillRect(getWidth() / 2, 0, 1, getHeight());
                else g.fillRect(0, getHeight() / 2, getWidth(), 1);
            }
        };
    }
}
