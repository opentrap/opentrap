package opensuite.ui;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import javax.swing.JButton;
import javax.swing.JTextField;

/**
 * The interface follows the desktop's font size. These check how a desktop
 * font name becomes a pixel size, and that the sizing helpers leave every
 * measurement alone at the smallest size (the one the tests run at).
 */
public final class FontSizingTest {

    public void run() {
        Harness.suite("font sizing");

        Harness.test("a desktop font name and resolution give a pixel size", () -> {
            Expect.equal(Theme.pixelSize("Noto Sans 10", 96), 13, "10pt at 96 dpi");
            Expect.equal(Theme.pixelSize("Sans 8", 96), 11, "8pt at 96 dpi");
            Expect.equal(Theme.pixelSize("Ubuntu 11", 96), 15, "11pt at 96 dpi");
            Expect.equal(Theme.pixelSize("DejaVu Sans Bold 10.5", 96), 14, "a fractional size");
        });

        Harness.test("a name with no size, or an absurd one, gives nothing", () -> {
            Expect.equal(Theme.pixelSize(null, 96), 0, "no name");
            Expect.equal(Theme.pixelSize("Noto Sans", 96), 0, "no size");
            Expect.equal(Theme.pixelSize("Noto Sans 2", 96), 0, "too small to be real");
            Expect.equal(Theme.pixelSize("Noto Sans 40", 96), 0, "too large to be real");
        });

        Harness.test("at the smallest size every measurement is as it was taken", () -> {
            Expect.equal(Theme.FONT_SIZE, Theme.DEFAULT_FONT_SIZE, "the tests run at the smallest size");
            Expect.equal(Ui.fontGrowth(), 0, "no growth");
            Expect.equal(Ui.tall(22), 22, "a row");
            Expect.equal(Ui.roomy(25), 25, "a heading row");
            Expect.equal(Ui.wide(420), 420, "a table");
            Expect.equal(Ui.em(314), 314, "a field");
            Expect.equal(Ui.column(96, Ui.PLAIN, "Payload position:"), 96, "a label column");
            JButton b = new JButton("Remove");
            Ui.sized(b, 87);
            Expect.equal(b.getPreferredSize().width, 87, "a button's width");
            Expect.equal(b.getPreferredSize().height, 22, "a button's height");
            JTextField f = new JTextField();
            Ui.sized(f, 64);
            Expect.equal(f.getPreferredSize().width, 64, "a field's width");
        });
    }
}
