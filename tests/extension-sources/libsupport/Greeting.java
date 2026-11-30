package libsupport;

/** A library a test extension uses but does not bundle, so it comes from the extension's library folder or from the suite. */
public final class Greeting {
    private Greeting() {}

    public static String text() { return "hello from libsupport"; }
}
