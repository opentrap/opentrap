package hello;

/** A class of the hello extension that nothing refers to, so a test can show that a closed loader will no longer load it. */
public final class Idle {
    private Idle() {}
}
