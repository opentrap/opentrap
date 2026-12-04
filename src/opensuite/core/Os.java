package opensuite.core;

/** The few places the suite does something different on macOS or Windows ask here. */
public final class Os {
    private Os() {}

    public static final boolean MAC = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("mac");
    public static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");
}
