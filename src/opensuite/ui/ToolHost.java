package opensuite.ui;

import opensuite.core.ToolModule;

/**
 * What the shell does with a tool that arrives after the window is built, or
 * leaves before it closes. Built-in tools register before {@code buildUi}; a
 * tool loaded at run time comes and goes through this instead.
 */
public interface ToolHost {

    /** Put the tool's tab and menus up. Called on the event thread. */
    void toolAdded(ToolModule m);

    /** Take the tool's tab and menus down. Called on the event thread. */
    void toolRemoved(ToolModule m);
}
