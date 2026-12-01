package opensuite.proxy;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.util.List;

/** The built-in browser's new tabs: which pages count as one, and how the browser is started for it. */
public final class NewTabPageTest {
    public static void run() {
        Harness.test("the browser's own new-tab page is told from any other page", () -> {
            Expect.isTrue(NewTabPage.isNewTab("chrome://newtab/"), "the new-tab address");
            Expect.isTrue(NewTabPage.isNewTab("chrome://new-tab-page/"), "and the page it resolves to");
            Expect.isTrue(!NewTabPage.isNewTab("http://opensuite/"), "the start page is left alone");
            Expect.isTrue(!NewTabPage.isNewTab("https://example.com/chrome://newtab/"), "as is a site that only mentions it");
            Expect.isTrue(!NewTabPage.isNewTab(null), "and nothing at all");
        });
        Harness.test("the browser is started with a private channel and its own arguments unchanged", () -> {
            List<String> w = NewTabPage.wrapped(List.of("/opt/browser", "--flag", "http://opensuite/"));
            Expect.equal(w.get(0), "/bin/sh", "through the shell, which opens the pipes");
            Expect.equal(w.get(4), "/opt/browser", "the browser itself");
            Expect.equal(w.get(5), "--remote-debugging-pipe", "a pipe, never a network port");
            Expect.equal(w.get(w.size() - 1), "http://opensuite/", "the first page still last");
            for (String a : w) Expect.isTrue(!a.contains("remote-debugging-port"), "no port is opened");
        });
    }
}
