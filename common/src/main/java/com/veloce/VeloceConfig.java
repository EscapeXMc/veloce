package com.veloce;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Veloce configuration.
 * <p>
 * 100% loader-free: the loader entry point calls {@link #init(Path)} with the
 * game's config directory and the JSON document is stored at
 * {@code <config dir>/veloce.json}. Serialization uses Minecraft's bundled
 * Gson (no extra runtime dependency, no Jar-in-Jar).
 * <p>
 * Three presets are provided: {@code LOW_SPEC_8GB}, {@code BALANCED} and
 * {@code COMPETITIVE}. Applying a preset only changes optimization switches;
 * it never touches game visuals.
 */
public final class VeloceConfig {

    public static final String PRESET_LOW_SPEC_8GB = "LOW_SPEC_8GB";
    public static final String PRESET_BALANCED = "BALANCED";
    public static final String PRESET_COMPETITIVE = "COMPETITIVE";

    /** All preset names, in menu display order. */
    public static final String[] PRESETS = {
            PRESET_LOW_SPEC_8GB, PRESET_BALANCED, PRESET_COMPETITIVE
    };

    public static final String FILE_NAME = "veloce.json";

    public static final int MIN_RING_KIB = 64;
    public static final int MAX_RING_KIB = 65536;
    public static final int MIN_POOL_CAPACITY = 256;
    public static final int MAX_POOL_CAPACITY = 65536;
    public static final int DEFAULT_RING_KIB = 1024;
    public static final int DEFAULT_POOL_CAPACITY = 4096;

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private static VeloceConfig instance;
    private static Path configFile;

    // ------------------------------------------------------------------
    // Persisted fields
    // ------------------------------------------------------------------
    private String preset = PRESET_BALANCED;
    private boolean enabled = true;
    private boolean debugHudVisible = false;
    private boolean glStateCache = true;
    private boolean persistentRingBuffer = true;
    private boolean soaParticleBatch = true;
    private int ringBufferSizeKiB = 1024;
    private int particlePoolCapacity = 4096;

    private VeloceConfig() {
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /**
     * Initializes the configuration from {@code configDir/veloce.json}.
     * Creates the file with defaults when it does not exist and falls back to
     * defaults (rewriting the file) when the document is unreadable.
     */
    public static synchronized void init(Path configDir) {
        if (configDir == null) {
            throw new IllegalArgumentException("configDir must not be null");
        }
        configFile = configDir.resolve(FILE_NAME);
        VeloceConfig cfg = new VeloceConfig();
        cfg.load();
        instance = cfg;
    }

    /** Returns the process-wide configuration instance (defaults if {@link #init(Path)} was not called). */
    public static synchronized VeloceConfig get() {
        if (instance == null) {
            instance = new VeloceConfig();
        }
        return instance;
    }

    /** Path of the config file, or {@code null} when not initialized. */
    public static synchronized Path getConfigFile() {
        return configFile;
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    private void load() {
        if (configFile == null) {
            return;
        }
        if (!Files.exists(configFile)) {
            save();
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (parsed == null || !parsed.isJsonObject()) {
                throw new IllegalStateException("root element is not a JSON object");
            }
            readFrom(parsed.getAsJsonObject());
            clamp();
        } catch (Exception e) {
            // Corrupt or unreadable config: keep defaults and rewrite the file
            // so the user can recover without editing it by hand.
            resetToDefaults();
        }
    }

    private void readFrom(JsonObject root) {
        String loadedPreset = getString(root, "preset", preset);
        if (isKnownPreset(loadedPreset)) {
            preset = loadedPreset.toUpperCase(Locale.ROOT);
        }
        enabled = getBoolean(root, "enabled", enabled);
        debugHudVisible = getBoolean(root, "debugHudVisible", debugHudVisible);
        glStateCache = getBoolean(root, "glStateCache", glStateCache);
        persistentRingBuffer = getBoolean(root, "persistentRingBuffer", persistentRingBuffer);
        soaParticleBatch = getBoolean(root, "soaParticleBatch", soaParticleBatch);
        ringBufferSizeKiB = getInt(root, "ringBufferSizeKiB", ringBufferSizeKiB);
        particlePoolCapacity = getInt(root, "particlePoolCapacity", particlePoolCapacity);
    }

    private void clamp() {
        if (ringBufferSizeKiB < MIN_RING_KIB) {
            ringBufferSizeKiB = MIN_RING_KIB;
        } else if (ringBufferSizeKiB > MAX_RING_KIB) {
            ringBufferSizeKiB = MAX_RING_KIB;
        }
        if (particlePoolCapacity < MIN_POOL_CAPACITY) {
            particlePoolCapacity = MIN_POOL_CAPACITY;
        } else if (particlePoolCapacity > MAX_POOL_CAPACITY) {
            particlePoolCapacity = MAX_POOL_CAPACITY;
        }
    }

    /** Writes the current values to {@code <config dir>/veloce.json}. Never throws. */
    public synchronized void save() {
        if (configFile == null) {
            return;
        }
        try {
            Path parent = configFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (BufferedWriter writer = Files.newBufferedWriter(configFile, StandardCharsets.UTF_8)) {
                GSON.toJson(toJsonObject(), writer);
            }
        } catch (IOException e) {
            // Config persistence is best-effort; the game must keep running.
        }
    }

    private JsonObject toJsonObject() {
        JsonObject root = new JsonObject();
        root.addProperty("preset", preset);
        root.addProperty("enabled", enabled);
        root.addProperty("debugHudVisible", debugHudVisible);
        root.addProperty("glStateCache", glStateCache);
        root.addProperty("persistentRingBuffer", persistentRingBuffer);
        root.addProperty("soaParticleBatch", soaParticleBatch);
        root.addProperty("ringBufferSizeKiB", ringBufferSizeKiB);
        root.addProperty("particlePoolCapacity", particlePoolCapacity);
        return root;
    }

    private static String getString(JsonObject root, String key, String fallback) {
        if (root.has(key) && root.get(key).isJsonPrimitive()) {
            return root.get(key).getAsString();
        }
        return fallback;
    }

    private static boolean getBoolean(JsonObject root, String key, boolean fallback) {
        if (root.has(key) && root.get(key).isJsonPrimitive()) {
            try {
                return root.get(key).getAsBoolean();
            } catch (RuntimeException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static int getInt(JsonObject root, String key, int fallback) {
        if (root.has(key) && root.get(key).isJsonPrimitive()) {
            try {
                return root.get(key).getAsInt();
            } catch (RuntimeException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    // ------------------------------------------------------------------
    // Presets
    // ------------------------------------------------------------------

    public static boolean isKnownPreset(String name) {
        if (name == null) {
            return false;
        }
        String upper = name.toUpperCase(Locale.ROOT);
        for (String p : PRESETS) {
            if (p.equals(upper)) {
                return true;
            }
        }
        return false;
    }

    /** Applies the optimization switches of a preset and persists the result. */
    public synchronized void applyPreset(String name) {
        if (name == null) {
            return;
        }
        String upper = name.toUpperCase(Locale.ROOT);
        if (PRESET_LOW_SPEC_8GB.equals(upper)) {
            preset = PRESET_LOW_SPEC_8GB;
            enabled = true;
            glStateCache = true;
            // Low-spec machines are the least likely to expose OpenGL 4.4;
            // keep the ring disabled on this preset.
            persistentRingBuffer = false;
            soaParticleBatch = true;
            ringBufferSizeKiB = 512;
            particlePoolCapacity = 2048;
        } else if (PRESET_COMPETITIVE.equals(upper)) {
            preset = PRESET_COMPETITIVE;
            enabled = true;
            glStateCache = true;
            persistentRingBuffer = true;
            soaParticleBatch = true;
            ringBufferSizeKiB = 2048;
            particlePoolCapacity = 8192;
        } else if (PRESET_BALANCED.equals(upper)) {
            preset = PRESET_BALANCED;
            enabled = true;
            glStateCache = true;
            persistentRingBuffer = true;
            soaParticleBatch = true;
            ringBufferSizeKiB = 1024;
            particlePoolCapacity = 4096;
        } else {
            return;
        }
        save();
    }

    /** Restores every option to its default value and persists the result. */
    public synchronized void resetToDefaults() {
        preset = PRESET_BALANCED;
        enabled = true;
        debugHudVisible = false;
        glStateCache = true;
        persistentRingBuffer = true;
        soaParticleBatch = true;
        ringBufferSizeKiB = DEFAULT_RING_KIB;
        particlePoolCapacity = DEFAULT_POOL_CAPACITY;
        save();
    }

    // ------------------------------------------------------------------
    // Accessors
    // ------------------------------------------------------------------

    public synchronized String getPreset() {
        return preset;
    }

    public synchronized boolean isEnabled() {
        return enabled;
    }

    public synchronized void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public synchronized boolean isDebugHudVisible() {
        return debugHudVisible;
    }

    public synchronized void setDebugHudVisible(boolean debugHudVisible) {
        this.debugHudVisible = debugHudVisible;
    }

    public synchronized boolean isGlStateCache() {
        return glStateCache;
    }

    public synchronized void setGlStateCache(boolean glStateCache) {
        this.glStateCache = glStateCache;
    }

    public synchronized boolean isPersistentRingBuffer() {
        return persistentRingBuffer;
    }

    public synchronized void setPersistentRingBuffer(boolean persistentRingBuffer) {
        this.persistentRingBuffer = persistentRingBuffer;
    }

    public synchronized boolean isSoaParticleBatch() {
        return soaParticleBatch;
    }

    public synchronized void setSoaParticleBatch(boolean soaParticleBatch) {
        this.soaParticleBatch = soaParticleBatch;
    }

    public synchronized int getRingBufferSizeKiB() {
        return ringBufferSizeKiB;
    }

    public synchronized void setRingBufferSizeKiB(int ringBufferSizeKiB) {
        this.ringBufferSizeKiB = clampInt(ringBufferSizeKiB, MIN_RING_KIB, MAX_RING_KIB);
    }

    public synchronized int getParticlePoolCapacity() {
        return particlePoolCapacity;
    }

    public synchronized void setParticlePoolCapacity(int particlePoolCapacity) {
        this.particlePoolCapacity = clampInt(particlePoolCapacity, MIN_POOL_CAPACITY, MAX_POOL_CAPACITY);
    }

    private static int clampInt(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        return Math.min(value, max);
    }
}
