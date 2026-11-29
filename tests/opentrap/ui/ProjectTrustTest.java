package opentrap.ui;

import opentrap.core.Settings;
import opentrap.core.SuiteContext;
import opentrap.testkit.Expect;
import opentrap.testkit.Harness;

import java.util.LinkedHashMap;
import java.util.Map;

/** Settings > Suite > Startup behavior > Unrecognized project files. */
public final class ProjectTrustTest {

    public void run() {
        Harness.suite("project file trust");

        Harness.test("an untrusted file brings only what describes the project", () -> {
            Map<String, String> saved = new LinkedHashMap<>();
            saved.put("project.bodyCapKb", "64");
            saved.put("proxy.logOutOfScope", "false");
            saved.put("rest.running", "true");
            saved.put("rest.noKey", "true");
            saved.put("temp.dir", "/somewhere/else");
            saved.put("browser.binary", "/tmp/not-a-browser");
            saved.put("hotkey.Send to Repeater", "Ctrl+Q");
            Map<String, String> kept = StateIO.harmless(saved);
            Expect.isTrue(kept.size() == 2 && kept.containsKey("project.bodyCapKb") && kept.containsKey("proxy.logOutOfScope"), "kept " + kept.keySet());
        });

        Harness.test("a file is trusted when saved here, when trust is the default, or when the owner says so", () -> {
            SuiteContext ctx = new SuiteContext();
            Settings s = ctx.settings();
            String before = s.get(StateIO.INSTALL_ID, "");
            try {
                Map<String, String> foreign = new LinkedHashMap<>();
                foreign.put(StateIO.INSTALL_ID, "someone-else");
                Expect.isTrue(StateIO.trusted(ctx, foreign), "trusting is the default, as in the reference");
                s.setBool(StateIO.ALWAYS_TRUST, false);
                Expect.isTrue(!StateIO.trusted(ctx, foreign), "another installation's file");
                Expect.isTrue(!StateIO.trusted(ctx, new LinkedHashMap<>()), "a file with no mark at all");
                Map<String, String> ours = new LinkedHashMap<>();
                ours.put(StateIO.INSTALL_ID, StateIO.installId(s));
                Expect.isTrue(StateIO.trusted(ctx, ours), "our own file");
            } finally {
                s.remove(StateIO.ALWAYS_TRUST);
                if (before.isEmpty()) s.remove(StateIO.INSTALL_ID); else s.set(StateIO.INSTALL_ID, before);
                opentrap.core.HttpClient.setGate(null);
            }
        });
    }
}
