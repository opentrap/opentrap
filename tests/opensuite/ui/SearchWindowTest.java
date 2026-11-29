package opensuite.ui;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

/** The Search window's negative search. */
public final class SearchWindowTest {

    public void run() {
        Harness.suite("search window");

        Harness.test("a negative search keeps what the term is not in", () -> {
            Expect.isTrue(SearchWindow.wanted(true, false), "found, ordinary search");
            Expect.isFalse(SearchWindow.wanted(false, false), "not found, ordinary search");
            Expect.isFalse(SearchWindow.wanted(true, true), "found, negative search");
            Expect.isTrue(SearchWindow.wanted(false, true), "not found, negative search");
        });
    }
}
