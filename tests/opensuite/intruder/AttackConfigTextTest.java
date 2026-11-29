package opensuite.intruder;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.util.LinkedHashMap;
import java.util.Map;

/** Intruder > Save / Load attack config: the configuration survives the trip through a file or the library. */
public final class AttackConfigTextTest {

    public void run() {
        Harness.suite("intruder attack config text");

        Harness.test("a configuration comes back as it went, awkward characters included", () -> {
            Map<String, String> config = new LinkedHashMap<>();
            config.put("attackType", "SNIPER");
            config.put("payloads/list", "one\ntwo\tthree");
            config.put("settings/grep = match", "a=b:c # not a comment");
            config.put("settings/unicode", "§ café");
            config.put("pool/empty", "");
            Map<String, String> back = IntruderTool.configFrom(IntruderTool.configText(config));
            Expect.equal(back.size(), config.size(), "every key");
            for (Map.Entry<String, String> e : config.entrySet()) Expect.equal(back.get(e.getKey()), e.getValue(), e.getKey());
        });

        Harness.test("text that is not a configuration gives nothing to apply", () -> {
            Expect.isTrue(IntruderTool.configFrom(null).isEmpty(), "null");
            Expect.isTrue(IntruderTool.configFrom("").isEmpty(), "empty");
            Expect.isTrue(IntruderTool.configFrom("# only a comment\n").isEmpty(), "comment");
        });
    }
}
