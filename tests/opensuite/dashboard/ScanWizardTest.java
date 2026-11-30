package opensuite.dashboard;

import opensuite.core.SuiteContext;
import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import javax.swing.JSpinner;

/**
 * Builds the scan configuration panel and drives it the way the wizard does.
 *
 * <p>New scan did nothing at all in a shipped build. The panel pulled the text
 * field out of each spinner's editor and put it on a row, which takes it out of
 * the editor, since a component has one parent. The editor was left childless
 * and the next setValue threw, so the wizard died on the way up and no window
 * ever appeared.
 *
 * <p>Nothing caught it because the tests and the manual sweeps opened tabs and
 * pages; neither pressed the button. These cases press it.
 */
public final class ScanWizardTest {

    private interface Body { void run() throws Exception; }

    private static void check(String name, Body body) {
        Harness.test(name, () -> {
            try { body.run(); }
            catch (AssertionError e) { throw e; }
            catch (Exception e) { throw new AssertionError(e.toString(), e); }
        });
    }

    public void run() {
        Harness.suite("scan wizard");

        Harness.test("a new scan starts where the scoped host was really seen", () -> {
            java.util.List<String> seen = java.util.List.of("http://127.0.0.1:3000", "https://shop.test", "http://127.0.0.1:8392", "http://shop.test");
            Expect.equal(NewScanWizard.startingUrls("any", "127.0.0.1", "", seen),
                    java.util.List.of("http://127.0.0.1:3000/", "http://127.0.0.1:8392/"), "any protocol and port: each site seen there");
            Expect.equal(NewScanWizard.startingUrls("any", "127.0.0.1", "8392", seen), java.util.List.of("http://127.0.0.1:8392/"), "a named port");
            Expect.equal(NewScanWizard.startingUrls("http", "shop.test", "", seen), java.util.List.of("http://shop.test/"), "a named protocol");
            Expect.equal(NewScanWizard.startingUrls("any", "new.test", "", seen), java.util.List.of("https://new.test/"), "never seen: guessed");
            Expect.equal(NewScanWizard.startingUrls("http", "new.test", "8080", seen), java.util.List.of("http://new.test:8080/"), "never seen, with a port");
            Expect.equal(NewScanWizard.prefixUrls("127.0.0.1", seen),
                    java.util.List.of("http://127.0.0.1:3000/", "http://127.0.0.1:8392/"), "a prefix that is only a host");
            Expect.equal(NewScanWizard.prefixUrls("127.0.0.1:3000/rest", seen), java.util.List.of("http://127.0.0.1:3000/rest"), "a prefix with a port and a path");
            Expect.equal(NewScanWizard.prefixUrls("new.test", seen), java.util.List.of("https://new.test/"), "a prefix never seen: guessed, as before");
        });

        Harness.test("the page picker finds a page by a piece of its address", () -> {
            java.util.List<String> pages = java.util.List.of("http://shop.test/rest/user/Logout", "http://shop.test/api/Users/",
                    "http://shop.test/rest/user/whoami", "http://shop.test/assets/logo.png");
            Expect.equal(ApplicationLoginPanel.matching(pages, "logout"), java.util.List.of("http://shop.test/rest/user/Logout"), "capitals make no difference");
            Expect.equal(ApplicationLoginPanel.matching(pages, "  user  "), java.util.List.of("http://shop.test/rest/user/Logout",
                    "http://shop.test/api/Users/", "http://shop.test/rest/user/whoami"), "every page with it, in the order given");
            Expect.equal(ApplicationLoginPanel.matching(pages, "rest who"), java.util.List.of("http://shop.test/rest/user/whoami"), "several words: all of them");
            Expect.equal(ApplicationLoginPanel.matching(pages, ""), pages, "nothing typed: every page");
            Expect.equal(ApplicationLoginPanel.matching(pages, null), pages, "no text at all: every page");
            Expect.equal(ApplicationLoginPanel.matching(pages, "signout"), java.util.List.of(), "no page has it: none");
        });

        Harness.test("the login step shares its height and counts what each tab holds", () -> {
            Expect.equal(ApplicationLoginPanel.tabTitle("Out of scope", 0), "Out of scope", "an empty list: the name alone");
            Expect.equal(ApplicationLoginPanel.tabTitle("Out of scope", 3), "Out of scope (3)", "a list with entries: how many");
            Expect.equal(ApplicationLoginPanel.sessionShare(500), 225, "the session takes a little under half of what is left");
            Expect.equal(ApplicationLoginPanel.sessionShare(0), 0, "no room: none");
        });


        check("the configuration panel builds in every mode", () -> {
            for (ScanConfigPanel.Mode m : ScanConfigPanel.Mode.values()) {
                ScanConfigPanel panel = new ScanConfigPanel(m);
                Expect.notNull(panel.config(), m + " produced no configuration");
            }
        });

        check("every spinner keeps its own editor", () -> {
            // A spinner whose editor has been emptied throws on setValue, and
            // the failure surfaces far from the cause.
            ScanConfigPanel panel = new ScanConfigPanel(ScanConfigPanel.Mode.CRAWL_AND_AUDIT);
            int checked = 0;
            for (JSpinner s : spinnersIn(panel)) {
                javax.swing.JComponent ed = (javax.swing.JComponent) s.getEditor();
                Expect.isTrue(ed.getComponentCount() > 0,
                        "a spinner was left with an empty editor");
                s.setValue(s.getValue());   // the operation that used to throw
                checked++;
            }
            Expect.isTrue(checked > 0, "the panel has spinners to check");
        });

        check("the wizard itself can be constructed", () -> {
            SuiteContext ctx = new SuiteContext();
            NewScanWizard w = new NewScanWizard(ctx, null);
            Expect.isFalse(w.started(), "a wizard that was never run reports started");
            w.dispose();
        });
    }

    private static java.util.List<JSpinner> spinnersIn(java.awt.Component c) {
        java.util.List<JSpinner> out = new java.util.ArrayList<>();
        collect(c, out);
        return out;
    }

    private static void collect(java.awt.Component c, java.util.List<JSpinner> out) {
        if (c instanceof JSpinner s) out.add(s);
        if (c instanceof java.awt.Container k) {
            for (java.awt.Component ch : k.getComponents()) collect(ch, out);
        }
    }
}
