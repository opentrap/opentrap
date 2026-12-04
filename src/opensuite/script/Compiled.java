package opensuite.script;

import java.util.List;

/** A compiled script, or its errors, each as {@code line N: message} at the script's own line. */
public record Compiled(CustomActionFn fn, String className, List<String> errors) {

    public boolean ok() { return errors.isEmpty(); }
}
