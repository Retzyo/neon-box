package org.yuzu.yuzu_emu.applets.keyboard;

/** The Switch's on-screen keyboard. The game waits in executeNormal until the text is typed on Android's own keyboard. */
public final class SoftwareKeyboard {
    public interface Out { void ask(String text, int max); }
    public static volatile Out out;
    private static boolean inline, waiting, away; private static int had; private static String answer;
    public static final class KeyboardConfig {
        public boolean disable_cancel_button;
        public boolean enable_backspace_button;
        public boolean enable_return_button;
        public java.lang.String guide_text;
        public java.lang.String header_text;
        public int initial_cursor_position;
        public java.lang.String initial_text;
        public int key_disable_flags;
        public short left_optional_symbol_key;
        public int max_text_length;
        public int min_text_length;
        public java.lang.String ok_text;
        public int password_mode;
        public short right_optional_symbol_key;
        public java.lang.String sub_text;
        public int text_draw_type;
        public int type;
        public boolean use_blur_background;
        public KeyboardConfig() {  }
    }
    public static final class KeyboardData {
        public int result;
        public String text;
        public KeyboardData(int result, String text) { this.result = result; this.text = text; }
    }
    private static String text(KeyboardConfig c) { return c.initial_text == null ? "" : c.initial_text; }
    /** 0: this text. 1: taken back. */
    public static KeyboardData executeNormal(KeyboardConfig c) {
        Out o = out; synchronized (SoftwareKeyboard.class) { inline = false; if (o == null || away) return new KeyboardData(1, ""); waiting = true; answer = null; }
        o.ask(text(c), c.max_text_length); synchronized (SoftwareKeyboard.class) { while (answer == null && !away) try { SoftwareKeyboard.class.wait(); } catch (InterruptedException e) { away = true; } waiting = false; return answer == null ? new KeyboardData(1, "") : new KeyboardData(0, answer); } }
    public static void executeInline(KeyboardConfig c) { Out o = out; synchronized (SoftwareKeyboard.class) { inline = true; had = text(c).length(); } if (o != null) o.ask(text(c), c.max_text_length); }
    /** The game is being stopped: whoever waits for text is let go, and nobody new may wait until this is taken back. */
    public static synchronized void away(boolean on) { away = on; SoftwareKeyboard.class.notifyAll(); }
    /** -1 when nothing is left to do; otherwise the text has to be handed over the inline way, after taking out this many letters. */
    public static synchronized int reply(String s) { if (inline) { inline = false; return had; } if (waiting) { answer = s; SoftwareKeyboard.class.notifyAll(); } return -1; }
}
