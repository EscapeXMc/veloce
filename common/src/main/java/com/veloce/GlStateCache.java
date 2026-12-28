package com.veloce;

import java.util.Arrays;

/**
 * Veloce OpenGL binding state cache.
 * <p>
 * 100% loader-free. Tracks which buffer is bound to {@code GL_ARRAY_BUFFER}
 * and which vertex array object is bound on the render thread, so consecutive
 * identical binds can be skipped before they reach the driver.
 * <p>
 * Only {@code GL_ARRAY_BUFFER} is deduplicated: {@code GL_ELEMENT_ARRAY_BUFFER}
 * is part of vertex-array-object state (so it can change behind our back when
 * a VAO is bound), and Minecraft's command encoder issues raw
 * {@code glBindBufferRange} calls for uniform buffers that bypass the binding
 * wrapper. Untracked targets are always forwarded unchanged and are still
 * counted in the metrics.
 * <p>
 * Safety: the shadow state is reset at the start of every frame
 * ({@link #beginFrame()}) and on context reset ({@link #resetForContextLoss()}).
 * Buffer deletions are reported through {@link #invalidateBuffer(int)} so a
 * stale id can never be mistaken for a live binding. Unknown targets are never
 * deduplicated.
 */
public final class GlStateCache {

    /**
     * Buffer targets tracked by the cache. Values are OpenGL enum constants;
     * they are declared here as plain integers so this class stays free of any
     * GL binding dependency.
     */
    private static final int[] TRACKED_TARGETS = {
            0x8892 // GL_ARRAY_BUFFER
    };

    private static final int UNKNOWN = -1;

    private static final int[] boundBuffers = new int[TRACKED_TARGETS.length];
    private static int boundVertexArray = UNKNOWN;

    static {
        Arrays.fill(boundBuffers, UNKNOWN);
    }

    private static volatile boolean enabled = true;

    // Per-frame accumulators (written on render thread only).
    private static long frameTotal;
    private static long frameSaved;

    // Published snapshots (read by the HUD on the render thread).
    private static volatile long lastFrameTotal;
    private static volatile long lastFrameSaved;
    private static volatile long totalCalls;
    private static volatile long totalSaved;

    private GlStateCache() {
    }

    // ------------------------------------------------------------------
    // Configuration
    // ------------------------------------------------------------------

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    // ------------------------------------------------------------------
    // Frame lifecycle
    // ------------------------------------------------------------------

    /**
     * Starts a new frame: publishes the counters of the frame that just ended,
     * clears the per-frame counters and forgets all shadowed bindings.
     */
    public static void beginFrame() {
        lastFrameTotal = frameTotal;
        lastFrameSaved = frameSaved;
        frameTotal = 0;
        frameSaved = 0;
        Arrays.fill(boundBuffers, UNKNOWN);
        boundVertexArray = UNKNOWN;
    }

    /** Drops all shadowed state (call when the GL context is recreated). */
    public static void resetForContextLoss() {
        Arrays.fill(boundBuffers, UNKNOWN);
        boundVertexArray = UNKNOWN;
    }

    // ------------------------------------------------------------------
    // Bind hooks
    // ------------------------------------------------------------------

    /**
     * Records a {@code glBindBuffer(target, buffer)} request and returns
     * whether the real GL call still has to be issued.
     */
    public static boolean shouldBindBuffer(int target, int buffer) {
        int index = indexOfTarget(target);
        if (index < 0) {
            // Untracked target: never deduplicate, still count the call.
            frameTotal++;
            totalCalls++;
            return true;
        }
        frameTotal++;
        totalCalls++;
        if (enabled && boundBuffers[index] == buffer) {
            frameSaved++;
            totalSaved++;
            return false;
        }
        boundBuffers[index] = buffer;
        return true;
    }

    /**
     * Records a {@code glBindVertexArray(array)} request and returns whether
     * the real GL call still has to be issued.
     */
    public static boolean shouldBindVertexArray(int array) {
        frameTotal++;
        totalCalls++;
        if (enabled && boundVertexArray == array) {
            frameSaved++;
            totalSaved++;
            return false;
        }
        boundVertexArray = array;
        return true;
    }

    /**
     * Must be called after code bypasses this cache and binds a buffer
     * directly, so the shadow state stays truthful.
     */
    public static void onRawBufferBind(int target, int buffer) {
        int index = indexOfTarget(target);
        if (index >= 0) {
            boundBuffers[index] = buffer;
        }
    }

    /** Must be called after code bypasses this cache and binds a VAO directly. */
    public static void onRawVertexArrayBind(int array) {
        boundVertexArray = array;
    }

    /**
     * A deleted buffer is automatically unbound to 0 by OpenGL. Mirror that
     * in the shadow state so no stale id is ever skipped.
     */
    public static void invalidateBuffer(int buffer) {
        for (int i = 0; i < boundBuffers.length; i++) {
            if (boundBuffers[i] == buffer) {
                boundBuffers[i] = 0;
            }
        }
    }

    private static int indexOfTarget(int target) {
        for (int i = 0; i < TRACKED_TARGETS.length; i++) {
            if (TRACKED_TARGETS[i] == target) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------
    // Metrics
    // ------------------------------------------------------------------

    public static long getLastFrameTotal() {
        return lastFrameTotal;
    }

    public static long getLastFrameSaved() {
        return lastFrameSaved;
    }

    public static long getTotalCalls() {
        return totalCalls;
    }

    public static long getTotalSaved() {
        return totalSaved;
    }

    /** Saved fraction of the last completed frame, in percent (0..100). */
    public static double getLastFrameSavedPercent() {
        long total = lastFrameTotal;
        if (total <= 0L) {
            return 0.0;
        }
        return (lastFrameSaved * 100.0) / (double) total;
    }
}
