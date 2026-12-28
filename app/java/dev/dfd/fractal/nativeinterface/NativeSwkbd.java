package dev.dfd.fractal.nativeinterface;

/** The Wii U's on-screen keyboard. The engine opens it; the text comes from Android's own keyboard. */
public final class NativeSwkbd {
    public interface Out { void ask(String text, int max); }
    public static volatile Out out;
    public static final class SwkbdState { public static void makeVisible(String text, int max) { Out o = out; if (o != null) o.ask(text == null ? "" : text, max); } public static void hide() {} }
    public static native void initializeSwkbd();
    public static native void onTextChanged(String text);
    public static native void onFinishedInputEdit();
}
