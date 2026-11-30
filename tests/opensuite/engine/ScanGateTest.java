package opensuite.engine;

import opensuite.testkit.Expect;
import opensuite.testkit.Harness;

import java.util.List;

/** What Open Suite writes for the engine's gate to read: the sites to hold and the time to hold them until. */
public final class ScanGateTest {

    public void run() {
        Harness.suite("scan gate");

        Harness.test("sites are written as host and port, the usual port filled in", () -> {
            Expect.equal(ScanGate.sitesValue(List.of("http://127.0.0.1:8394", "https://app.test", "http://api.test")),
                    "127.0.0.1:8394 app.test:443 api.test:80", "sites");
        });

        Harness.test("a site named twice is held once", () -> {
            Expect.equal(ScanGate.sitesValue(List.of("https://app.test", "https://app.test:443")), "app.test:443", "sites");
        });

        Harness.test("a hold is its time, then its sites", () -> {
            Expect.equal(ScanGate.value(1700000000000L, "app.test:443 api.test:80"), "1700000000000 app.test:443 api.test:80", "value");
        });

        Harness.test("a task that was never held is not holding, and letting it go does nothing", () -> {
            Expect.isTrue(!ScanGate.holding(987654), "not holding");
            ScanGate.release(null, 987654);
            Expect.isTrue(!ScanGate.holding(987654), "still not holding");
        });
    }
}
