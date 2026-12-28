package dev.dfd.fractal.nativeinterface;

public final class NativeInput {
    public interface DeviceCallbacks { void vibrate(long milliseconds, int amplitude); void cancelVibration(); }
    public interface ControllerCallbacks { void vibrateController(String descriptor, long milliseconds, int amplitude); void cancelControllerVibration(String descriptor); }
    public static native void setControllerType(int index, int type);
    public static native void setDeviceControllerIndex(int index);
    public static native void setDeviceRumble(float v);
    public static native void setDeviceCallbacks(DeviceCallbacks c);
    public static native void onOverlayButton(int controller, int id, boolean down);
    public static native void onOverlayAxis(int controller, int id, float v);
    public static native void onTouchDown(int x, int y, boolean tv);
    public static native void onTouchMove(int x, int y, boolean tv);
    public static native void onTouchUp(int x, int y, boolean tv);
}
