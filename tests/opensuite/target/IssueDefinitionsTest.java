package opensuite.target;

import opensuite.core.HttpService;
import opensuite.core.Issue;
import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.util.List;

/** Target > Issues: the typical severity column, its sort order and the definition text. */
public final class IssueDefinitionsTest {

    private static Issue raised(int module, Issue.Severity severity) {
        return Issue.builder("x").severity(severity).service(new HttpService("a.test", 443, true)).path("/").moduleId(module).build();
    }

    public void run() {
        Harness.suite("issue definitions");

        Harness.test("typical severity is the highest the rule has been raised at", () -> {
            List<Issue> seen = List.of(raised(40012, Issue.Severity.LOW), raised(40012, Issue.Severity.HIGH), raised(10020, Issue.Severity.MEDIUM));
            Expect.equal(IssueDefinitionsPanel.typicalSeverity("40012", seen), "High", "highest of two");
            Expect.equal(IssueDefinitionsPanel.typicalSeverity("10020", seen), "Medium", "one");
            Expect.equal(IssueDefinitionsPanel.typicalSeverity("6", seen), "Varies", "never raised");
            Expect.equal(IssueDefinitionsPanel.typicalSeverity("not a number", seen), "Varies", "no index");
            Expect.equal(IssueDefinitionsPanel.typicalSeverity("40012", null), "Varies", "no issues at all");
        });

        Harness.test("severities sort by weight and indexes by number", () -> {
            Expect.isTrue(IssueDefinitionsPanel.weight("High") < IssueDefinitionsPanel.weight("Medium"), "high first");
            Expect.isTrue(IssueDefinitionsPanel.weight("Information") < IssueDefinitionsPanel.weight("Varies"), "unknown last");
            Expect.isTrue(IssueDefinitionsPanel.number("6") < IssueDefinitionsPanel.number("40012"), "6 before 40012");
        });

        Harness.test("a definition names its rule, links its page and escapes its name", () -> {
            String html = IssueDefinitionsPanel.describe(new IssueDefinitionsPanel.Def("Cross <site>", "active", "40012", "79", "8"), "High");
            Expect.isTrue(html.contains("Cross &lt;site&gt;"), "escaped");
            Expect.isTrue(html.contains(IssueDefinitionsPanel.RULE_PAGE + "40012/"), "rule page");
            Expect.isTrue(html.contains("CWE-79") && html.contains("WASC-8"), "classifications");
            String passive = IssueDefinitionsPanel.describe(new IssueDefinitionsPanel.Def("Header", "passive", "10020", "", ""), "Varies");
            Expect.isFalse(passive.contains("Vulnerability classifications"), "none to show");
            Expect.isTrue(passive.contains("passive scan rule"), "kind");
        });
    }
}
