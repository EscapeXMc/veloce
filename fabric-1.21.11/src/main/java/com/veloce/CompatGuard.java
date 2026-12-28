package com.veloce;

import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Detects other rendering / optimization mods that overlap with Veloce's
 * OpenGL hooks. Every mod is queried independently - no early returns - so the
 * HUD and the logs always report the full set of detected mods.
 * <p>
 * Policy:
 * <ul>
 *   <li>Sodium and VulkanMod own the GL backend, so Veloce's GL state cache
 *       and persistent staging ring are disabled when either is present.</li>
 *   <li>Iris, Lithium, FerriteCore and ImmediatelyFast are only reported;
 *       Veloce's deduplication and particle batching stay active.</li>
 * </ul>
 */
public final class CompatGuard {

    public static final String MOD_SODIUM = "sodium";
    public static final String MOD_IRIS = "iris";
    public static final String MOD_LITHIUM = "lithium";
    public static final String MOD_FERRITECORE = "ferritecore";
    public static final String MOD_IMMEDIATELYFAST = "immediatelyfast";
    public static final String MOD_VULKANMOD = "vulkanmod";

    private static boolean sodiumPresent;
    private static boolean irisPresent;
    private static boolean lithiumPresent;
    private static boolean ferriteCorePresent;
    private static boolean immediatelyFastPresent;
    private static boolean vulkanModPresent;

    private static boolean initialized;
    private static String description = "not detected yet";

    private CompatGuard() {
    }

    /** Queries every known mod once. Safe to call more than once. */
    public static synchronized void init() {
        sodiumPresent = isLoaded(MOD_SODIUM);
        irisPresent = isLoaded(MOD_IRIS);
        lithiumPresent = isLoaded(MOD_LITHIUM);
        ferriteCorePresent = isLoaded(MOD_FERRITECORE);
        immediatelyFastPresent = isLoaded(MOD_IMMEDIATELYFAST);
        vulkanModPresent = isLoaded(MOD_VULKANMOD);

        List<String> found = new ArrayList<>(6);
        if (sodiumPresent) found.add(MOD_SODIUM);
        if (irisPresent) found.add(MOD_IRIS);
        if (lithiumPresent) found.add(MOD_LITHIUM);
        if (ferriteCorePresent) found.add(MOD_FERRITECORE);
        if (immediatelyFastPresent) found.add(MOD_IMMEDIATELYFAST);
        if (vulkanModPresent) found.add(MOD_VULKANMOD);
        Collections.sort(found);
        description = found.isEmpty() ? "none" : String.join(", ", found);
        initialized = true;
    }

    private static boolean isLoaded(String modId) {
        try {
            return FabricLoader.getInstance().isModLoaded(modId);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Returns whether the given mod id is known to be present. */
    public static synchronized boolean has(String modId) {
        if (modId == null) {
            return false;
        }
        switch (modId) {
            case MOD_SODIUM:
                return sodiumPresent;
            case MOD_IRIS:
                return irisPresent;
            case MOD_LITHIUM:
                return lithiumPresent;
            case MOD_FERRITECORE:
                return ferriteCorePresent;
            case MOD_IMMEDIATELYFAST:
                return immediatelyFastPresent;
            case MOD_VULKANMOD:
                return vulkanModPresent;
            default:
                return false;
        }
    }

    public static synchronized boolean hasSodium() {
        return sodiumPresent;
    }

    public static synchronized boolean hasIris() {
        return irisPresent;
    }

    public static synchronized boolean hasLithium() {
        return lithiumPresent;
    }

    public static synchronized boolean hasFerriteCore() {
        return ferriteCorePresent;
    }

    public static synchronized boolean hasImmediatelyFast() {
        return immediatelyFastPresent;
    }

    public static synchronized boolean hasVulkanMod() {
        return vulkanModPresent;
    }

    /** GL backend mods that own buffer bindings: disable the GL state cache. */
    public static synchronized boolean blocksGlCache() {
        return sodiumPresent || vulkanModPresent;
    }

    /** GL backend mods that own buffer storage: disable the staging ring. */
    public static synchronized boolean blocksPersistentRing() {
        return sodiumPresent || vulkanModPresent;
    }

    public static synchronized boolean isInitialized() {
        return initialized;
    }

    /** Comma separated list of detected mods, or {@code "none"}. */
    public static synchronized String describe() {
        return description;
    }
}
