package opensuite.script;

import opensuite.script.api.HttpRequestResponse;
import opensuite.script.api.Utilities;

/** A compiled custom action: the script's body is the body of {@link #action}. */
public interface CustomActionFn {
    void action(HttpRequestResponse requestResponse, Utilities utilities) throws Exception;
}
