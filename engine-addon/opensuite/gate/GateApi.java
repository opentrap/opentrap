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
 * Lists the alerts raised since a given one.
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
    private static final int MOST = 2000;

    public GateApi() {
        addApiView(new ApiView(VIEW_ALERT_IDS, new String[]{"after"}, new String[]{"baseurl", "count"}));
    }

    @Override public String getPrefix() { return PREFIX; }

    @Override
    public ApiResponse handleApiView(String name, JSONObject params) throws ApiException {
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
}
