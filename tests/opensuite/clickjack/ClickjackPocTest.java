package opensuite.clickjack;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

/** Tests the clickjacking proof-of-concept generator. */
public final class ClickjackPocTest {

    public void run() {
        Harness.suite("clickjack poc");

        Harness.test("the target url is framed and the decoy carries the bait text", () -> {
            String html = ClickjackPoc.generate("https://example.com/account", 60, 40, 120, "Win a prize");
            Expect.isTrue(html.contains("<iframe id=\"target\" src=\"https://example.com/account\">"), "iframe src");
            Expect.isTrue(html.contains(">Win a prize</div>"), "decoy text");
            Expect.isTrue(html.contains("top: 120px;") && html.contains("left: 40px;"), "offsets applied");
            Expect.isTrue(html.contains("opacity: 0.6;"), "opacity from percentage");
        });

        Harness.test("opacity is clamped to the 0-100 range", () -> {
            Expect.isTrue(ClickjackPoc.generate("http://x", 250, 0, 0, null).contains("opacity: 1.0;"), "over 100 clamps to full");
            Expect.isTrue(ClickjackPoc.generate("http://x", -20, 0, 0, null).contains("opacity: 0.0;"), "under 0 clamps to none");
        });

        Harness.test("a blank decoy falls back to default bait", () -> {
            Expect.isTrue(ClickjackPoc.generate("http://x", 50, 0, 0, "  ").contains(">Click here</div>"), "default bait");
        });

        Harness.test("markup in the url or bait cannot break out of the attribute or element", () -> {
            String html = ClickjackPoc.generate("http://x/\"><script>bad()</script>", 50, 0, 0, "<b>x</b>");
            Expect.isTrue(!html.contains("<script>bad()</script>"), "url script not literal");
            Expect.isTrue(html.contains("&quot;&gt;&lt;script&gt;"), "url escaped");
            Expect.isTrue(html.contains(">&lt;b&gt;x&lt;/b&gt;</div>"), "bait escaped");
        });
    }
}
