package com.veloce;

/**
 * Version information – 100 % loader‑free.
 * Holds mod metadata that does not depend on any Minecraft/Fabric API.
 * Used by both the common source set and the loader‑specific sub‑projects.
 */
public final class VersionInfo {

    public static final String MOD_ID = "veloce";
    public static final String MOD_NAME = "Veloce";
    public static final String MOD_VERSION = "1.0.0";
    public static final String MOD_AUTHOR = "EscapeXOG, IsolateClient Mods";
    public static final String MOD_DESCRIPTION = "Less stuttering, more frames—without touching how the game looks.";

    private VersionInfo() {
        // utility class
    }
}
