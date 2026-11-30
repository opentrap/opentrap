package opensuite.core;

/**
 * The class loader of classes that belong to an extension loaded at run time.
 * Its presence on the stack is how the suite tells extension code from its
 * own: every tool is handed the same context, so the loader of the code that
 * is calling is the one sure mark.
 */
public interface ExtensionCode {

    /** The extension's runner, or null before the extension has a thread of its own. */
    ExtensionRunner runner();
}
