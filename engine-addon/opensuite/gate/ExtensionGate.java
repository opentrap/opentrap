package opensuite.gate;

import org.parosproxy.paros.extension.ExtensionAdaptor;
import org.parosproxy.paros.extension.ExtensionHook;
import org.parosproxy.paros.network.HttpMessage;
import org.parosproxy.paros.network.HttpSender;
import org.zaproxy.zap.extension.script.ScriptVars;
import org.zaproxy.zap.network.HttpSenderListener;

import java.util.Map;

/**
 * Holds the scanner's requests to a site while Open Suite says so.
 *
 * <p>The engine's own pause is soft: tests already under way go on sending.
 * This is a hard stop. Open Suite sets a variable naming the sites to hold and
 * a time to hold them until; each request the crawler or the auditor is about
 * to send to one of those sites waits here until the variable is cleared or
 * its time passes. Open Suite keeps moving the time forward while it wants the
 * hold, so a hold cannot outlive Open Suite by more than a few seconds.
 *
 * <p>It runs before the engine's header rules, so a request that waited goes
 * out with whatever session those rules carry when it is let go: after a new
 * login, the new one. Logins, manual requests and proxied browsing are never
 * held.
 */
public class ExtensionGate extends ExtensionAdaptor implements HttpSenderListener {

    /** A hold is a variable with this prefix; its value is "untilMillis host:port host:port ...". */
    public static final String PREFIX = "opensuite.hold.";

    public ExtensionGate() {
        super("ExtensionOpenSuiteGate");
    }

    @Override
    public void hook(ExtensionHook hook) {
        super.hook(hook);
        hook.addHttpSenderListener(this);
    }

    @Override public boolean canUnload() { return true; }
    @Override public String getAuthor() { return "Open Suite"; }
    @Override public String getDescription() { return "Holds scanner requests while a scan's session is being restored or the scan is paused."; }
    @Override public String getUIName() { return "Open Suite gate"; }

    /** Before the header rules (order 0), so a held request takes the rules as they are when it is let go. */
    @Override public int getListenerOrder() { return -100; }

    @Override
    public void onHttpRequestSend(HttpMessage msg, int initiator, HttpSender sender) {
        if (initiator != HttpSender.ACTIVE_SCANNER_INITIATOR && initiator != HttpSender.SPIDER_INITIATOR
                && initiator != HttpSender.AJAX_SPIDER_INITIATOR) return;
        String site;
        try {
            org.apache.commons.httpclient.URI u = msg.getRequestHeader().getURI();
            int port = u.getPort();
            if (port < 0) port = "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80;
            site = u.getHost() + ":" + port;
        } catch (Exception e) {
            return;
        }
        try {
            while (held(site, ScriptVars.getGlobalVars(), System.currentTimeMillis())) Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void onHttpResponseReceive(HttpMessage msg, int initiator, HttpSender sender) { }

    /** Whether any hold that has not run out names this site. */
    static boolean held(String site, Map<String, String> vars, long now) {
        for (Map.Entry<String, String> v : vars.entrySet()) {
            if (!v.getKey().startsWith(PREFIX) || v.getValue() == null) continue;
            String[] parts = v.getValue().trim().split("\\s+");
            try {
                if (Long.parseLong(parts[0]) <= now) continue;
            } catch (NumberFormatException e) {
                continue;
            }
            for (int i = 1; i < parts.length; i++) if (parts[i].equalsIgnoreCase(site)) return true;
        }
        return false;
    }
}
