package opentrap.intruder;

import opentrap.testkit.Expect;
import opentrap.testkit.Harness;

/**
 * Tests the Intruder options panel's engine-option mapping and defaults, which
 * carry the reference's request-header, error-handling, result and auto-pause
 * settings into the attack engine.
 */
public final class IntruderOptionsTest {

    public void run() {
        Harness.suite("intruder options");

        Harness.test("engine options carry the reference defaults", () -> {
            OptionsPanel p = new OptionsPanel();
            AttackEngine.Options o = p.engineOptions();
            Expect.isTrue(o.updateContentLength, "update Content-Length on by default");
            Expect.isTrue(o.setConnectionHeader, "set Connection header on by default");
            Expect.equal(o.retries, 3, "three retries by default");
            Expect.equal(o.retryPauseMs, 2000, "2000 ms pause before retry");
            Expect.isTrue(o.storeRequests && o.storeResponses, "store requests and responses");
            Expect.isTrue(o.baselineRequest, "a baseline request by default, as the reference ticks it");
            Expect.isFalse(o.dosMode, "denial-of-service mode off");
            Expect.isFalse(o.autoPause, "auto-pause off");
        });

        Harness.test("the default grep-match list matches the reference markers", () -> {
            OptionsPanel p = new OptionsPanel();
            java.util.List<String> grep = p.grepExpressions();
            Expect.isTrue(grep.contains("error") && grep.contains("exception"), "error and exception");
            Expect.isTrue(grep.contains("SQL") && grep.contains("ORA-"), "SQL and Oracle markers");
            Expect.isTrue(grep.contains("not found") && grep.contains("stack"), "not found and stack");
            Expect.isTrue(grep.size() >= 15, "a full default list");
        });

        Harness.test("a fresh engine Options has safe defaults", () -> {
            AttackEngine.Options o = new AttackEngine.Options();
            Expect.equal(o.retries, 0, "no retries unless configured");
            Expect.isTrue(o.updateContentLength, "content length updated");
            Expect.isFalse(o.dosMode, "results kept");
        });
    }
}
