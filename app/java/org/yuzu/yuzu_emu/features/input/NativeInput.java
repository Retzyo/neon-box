package org.yuzu.yuzu_emu.features.input;

public final class NativeInput {
    public static native void onOverlayButtonEventImpl(int player, int button, int down);
    public static native void onOverlayJoystickEventImpl(int player, int stick, float x, float y);
    public static native void onTouchPressed(int finger, float x, float y);
    public static native void onTouchMoved(int finger, float x, float y);
    public static native void onTouchReleased(int finger);
    public static native void setStyleIndexImpl(int player, int style);
    public static native void connectControllersImpl(boolean[] connected);
    public static native void reloadInputDevices();
    public static native void registerController(YuzuInputDevice device);
    public static native void setButtonParamImpl(int player, int button, String param);
    public static native void onDeviceMotionEvent(int port, long micros, float gx, float gy, float gz, float ax, float ay, float az);
}
