package com.armsx2;

/** Made by libemucore.so when it is asked about a BIOS file. */
public class BiosInfo { public final int version, region; public final String description, zone; public BiosInfo(int version, int region, String description, String zone) { this.version = version; this.region = region; this.description = description; this.zone = zone; } }
