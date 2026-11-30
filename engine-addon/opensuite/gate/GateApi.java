package opensuite.gate;

import net.sf.json.JSONObject;
import org.parosproxy.paros.db.RecordAlert;
import org.parosproxy.paros.db.TableAlert;
import org.parosproxy.paros.model.Model;
import org.zaproxy.zap.extension.api.ApiException;
import org.zaproxy.zap.extension.api.ApiImplementor;
import org.zaproxy.zap.extension.api.ApiResponse;
import org.zaproxy.zap.extension.api.ApiResponseSet;
import org.zaproxy.zap.extension.api.ApiView;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Two views. One lists the alerts raised since a given one; the other tells
 * which rules an audit has started on which addresses ({@link RuleSteps}).
 *
 * <p>The engine's own listing reads every alert from the start on every call
 * and compares each with all those before it, so its cost grows with the
 * square of the number of alerts: on an application of some tens of thousands
 * of pages one call takes minutes, and it is asked for every few seconds.
 * This view names only the alerts newer than the one the caller last had,
 * which costs the same however many came before. The caller then reads each
 * new alert once, by its number.
 */
public class GateApi extends ApiImplementor {

    public static final String PREFIX = "opensuitegate";
    private static final String VIEW_ALERT_IDS = "alertIds";
    private static final String VIEW_RULE_STEPS = "ruleSteps";
    private static final int MOST = 2000;
    /** The most steps given in one answer; the caller asks again for the rest. */
    private static final int STEPS = 50_000;

    public GateApi() {
        addApiView(new ApiView(VIEW_ALERT_IDS, new String[]{"after"}, new String[]{"baseurl", "count"}));
        addApiView(new ApiView(VIEW_RULE_STEPS, new String[]{"scanId"}, new String[]{"after", "names", "addresses"}));
    }

    @Override public String getPrefix() { return PREFIX; }

    @Override
    public ApiResponse handleApiView(String name, JSONObject params) throws ApiException {
        if (VIEW_RULE_STEPS.equals(name)) return ruleSteps(params);
        if (!VIEW_ALERT_IDS.equals(name)) throw new ApiException(ApiException.Type.BAD_VIEW);
        int after, most;
        try {
            after = Integer.parseInt(params.getString("after").trim());
            most = params.containsKey("count") && !params.getString("count").isBlank()
                    ? Integer.parseInt(params.getString("count").trim()) : MOST;
        } catch (RuntimeException e) {
            throw new ApiException(ApiException.Type.ILLEGAL_PARAMETER, "after");
        }
        String baseurl = params.containsKey("baseurl") ? params.getString("baseurl") : "";
        try {
            TableAlert table = Model.getSingleton().getDb().getTableAlert();
            List<Integer> all = table.getAlertList();
            GateRules.Newer newer = GateRules.newer(all, after, most, baseurl.isEmpty() ? null : id -> {
                try {
                    RecordAlert r = table.read(id);
                    return r != null && r.getUri() != null && r.getUri().startsWith(baseurl);
                } catch (Exception e) {
                    return false;
                }
            });
            Map<String, String> out = new LinkedHashMap<>();
            out.put("ids", newer.idList());
            out.put("last", String.valueOf(newer.last()));
            out.put("top", String.valueOf(newer.top()));
            return new ApiResponseSet<>(VIEW_ALERT_IDS, out);
        } catch (Exception e) {
            throw new ApiException(ApiException.Type.INTERNAL_ERROR, e.getMessage());
        }
    }

    private static int number(JSONObject params, String key) throws ApiException {
        try {
            return params.containsKey(key) && !params.getString(key).isBlank() ? Integer.parseInt(params.getString(key).trim()) : 0;
        } catch (RuntimeException e) {
            throw new ApiException(ApiException.Type.ILLEGAL_PARAMETER, key);
        }
    }

    /**
     * The rules of a scan as they stand, and the steps, rule names and
     * addresses the caller has not had: it says how many of each it holds.
     */
    private ApiResponse ruleSteps(JSONObject params) throws ApiException {
        int id;
        try {
            id = Integer.parseInt(params.getString("scanId").trim());
        } catch (RuntimeException e) {
            throw new ApiException(ApiException.Type.ILLEGAL_PARAMETER, "scanId");
        }
        org.zaproxy.zap.extension.ascan.ExtensionActiveScan ext = org.parosproxy.paros.control.Control.getSingleton()
                .getExtensionLoader().getExtension(org.zaproxy.zap.extension.ascan.ExtensionActiveScan.class);
        org.zaproxy.zap.extension.ascan.ActiveScan scan = ext == null ? null : ext.getScan(id);
        if (scan == null) throw new ApiException(ApiException.Type.DOES_NOT_EXIST, "scanId");
        try {
            RuleWatch watch = RuleWatch.of(scan);
            RuleSteps.Batch b = watch.steps.after(number(params, "after"), number(params, "names"), number(params, "addresses"), STEPS);
            Map<String, String> out = new LinkedHashMap<>();
            out.put("rules", watch.rules(scan));
            out.put("steps", b.steps());
            out.put("names", b.names());
            out.put("addresses", b.addresses());
            out.put("next", String.valueOf(b.next()));
            out.put("more", b.more() ? "1" : "0");
            return new ApiResponseSet<>(VIEW_RULE_STEPS, out);
        } catch (RuntimeException e) {
            throw new ApiException(ApiException.Type.INTERNAL_ERROR, String.valueOf(e));
        }
    }
}
