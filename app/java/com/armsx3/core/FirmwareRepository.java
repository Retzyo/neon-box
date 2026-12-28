package com.armsx3.core;

public class FirmwareRepository { public static volatile String version; public static void onFirmwareInstalled(String v) { version = v; } public static void onFirmwareCompiled(String v) { version = v; } }
