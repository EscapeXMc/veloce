package com.veloce;

import com.veloce.mixin.ParticleAccessor;
import net.minecraft.client.particle.Particle;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Locale;

/**
 * Render-thread runtime that ties the loader-free {@code common} primitives to
 * the Fabric 1.21.11 hooks:
 * <ul>
 *   <li>{@link GlStateCache} - enabled when the config allows it and no GL
 *       backend mod (Sodium / VulkanMod) is installed;</li>
 *   <li>{@link PersistentRingBuffer} - lazily created / resized / closed on
 *       the render thread at frame boundaries;</li>
 *   <li>{@link SoaParticlePool} - drives eligible particles in batches;</li>
 *   <li>frame timing statistics (FPS, frame time, 1% low) for the debug HUD.</li>
 * </ul>
 * Nothing here touches OpenGL during {@link #syncFromConfig()}: that method
 * may run from the config screen or during mod initialization. All GL work
 * happens in {@link #beginFrame()} / {@link #stageBufferUpload(ByteBuffer)},
 * which are only called from the render thread with a current context.
 */
public final class VeloceRuntime {

    /** Number of frame-time samples kept for FPS / 1% low statistics. */
    public static final int FRAME_SAMPLES = 256;

    // ------------------------------------------------------------------
    // Configuration-derived flags (safe to read from any thread)
    // ------------------------------------------------------------------
    private static volatile boolean glCacheActive;
    private static volatile boolean stagingRequested;
    private static volatile int desiredRingKiB = 1024;
    private static volatile boolean soaRequested;
    private static volatile int desiredPoolCapacity = 4096;
    private static volatile boolean hudVisible;

    // ------------------------------------------------------------------
    // Render-thread state
    // ------------------------------------------------------------------
    private static PersistentRingBuffer stagingRing;
    private static int activeRingKiB = -1;

    private static SoaParticlePool particlePool;

    private static long frameStartNanos;
    private static long frameCounter;
    private static long lastHudFrame = -1L;
    private static boolean emaInitialized;
    private static double emaFrameMs;

    private static final long[] frameNanos = new long[FRAME_SAMPLES];
    private static int frameSampleCount;
    private static int frameSampleIndex;

    // Published statistics (read by the HUD on the render thread).
    private static volatile double lastFrameMs;
    private static volatile double averageFrameMs;
    private static volatile double fps;
    private static volatile double onePercentLowMs;
    private static volatile double onePercentLowFps;

    // Counters.
    private static volatile long particlesSpawned;
    private static volatile long particlesSoaTicked;
    private static volatile long particlesVanillaTicked;

    // ------------------------------------------------------------------
    // Particle eligibility cache
    // ------------------------------------------------------------------
    /**
     * A particle is eligible for the SoA fast path only when both its
     * {@code tick()} and its {@code move(double, double, double)} resolve to
     * the base {@link Particle} implementations. Subclasses that override
     * either method keep the full vanilla {@code tickParticle} call.
     */
    private static final ClassValue<Boolean> SOA_ELIGIBLE = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Method tick = type.getMethod("tick");
                if (tick.getDeclaringClass() != Particle.class) {
                    return Boolean.FALSE;
                }
                Method move = type.getMethod("move", double.class, double.class, double.class);
                if (move.getDeclaringClass() != Particle.class) {
                    return Boolean.FALSE;
                }
                return Boolean.TRUE;
            } catch (NoSuchMethodException e) {
                return Boolean.FALSE;
            }
        }
    };

    private VeloceRuntime() {
    }

    // ------------------------------------------------------------------
    // Config synchronization
    // ------------------------------------------------------------------

    /**
     * Applies the current {@link VeloceConfig} and {@link CompatGuard} state to
     * the runtime switches. Performs no GL calls; GL objects are reconciled at
     * the next {@link #beginFrame()}.
     */
    public static void syncFromConfig() {
        VeloceConfig cfg = VeloceConfig.get();
        boolean enabled = cfg.isEnabled();

        boolean glActive = enabled && cfg.isGlStateCache() && !CompatGuard.blocksGlCache();
        glCacheActive = glActive;
        GlStateCache.setEnabled(glActive);
        if (!glActive) {
            GlStateCache.resetForContextLoss();
        }

        stagingRequested = enabled && cfg.isPersistentRingBuffer() && !CompatGuard.blocksPersistentRing();
        desiredRingKiB = cfg.getRingBufferSizeKiB();

        soaRequested = enabled && cfg.isSoaParticleBatch();
        desiredPoolCapacity = cfg.getParticlePoolCapacity();

        hudVisible = enabled && cfg.isDebugHudVisible();
    }

    public static boolean isGlCacheActive() {
        return glCacheActive;
    }

    // ------------------------------------------------------------------
    // Frame lifecycle (render thread)
    // ------------------------------------------------------------------

    /** Called at the head of {@code MinecraftClient.render}. */
    public static void beginFrame() {
        reconcileRenderState();
        GlStateCache.beginFrame();
        frameStartNanos = System.nanoTime();
        frameCounter++;
    }

    /** Called at the tail of {@code MinecraftClient.render}. */
    public static void endFrame() {
        long elapsed = System.nanoTime() - frameStartNanos;
        if (elapsed <= 0L) {
            elapsed = 1L;
        }
        frameNanos[frameSampleIndex] = elapsed;
        frameSampleIndex = (frameSampleIndex + 1) % FRAME_SAMPLES;
        if (frameSampleCount < FRAME_SAMPLES) {
            frameSampleCount++;
        }

        double ms = elapsed / 1_000_000.0;
        lastFrameMs = ms;
        emaFrameMs = emaInitialized ? emaFrameMs * 0.95 + ms * 0.05 : ms;
        emaInitialized = true;

        if (hudVisible) {
            recomputeStatistics();
        }
    }

    private static void reconcileRenderState() {
        boolean wantRing = stagingRequested;
        int wantKiB = desiredRingKiB;
        if (stagingRing != null && (!wantRing || activeRingKiB != wantKiB)) {
            stagingRing.close();
            stagingRing = null;
            activeRingKiB = -1;
        }
        if (wantRing && stagingRing == null) {
            stagingRing = new PersistentRingBuffer(wantKiB * 1024, "fabric-1.21.11");
            activeRingKiB = wantKiB;
        }

        boolean wantSoa = soaRequested;
        int wantCapacity = desiredPoolCapacity;
        if (wantSoa && (particlePool == null || particlePool.getCapacity() != wantCapacity)) {
            particlePool = new SoaParticlePool(wantCapacity);
        }
    }

    private static void recomputeStatistics() {
        int n = frameSampleCount;
        if (n <= 0) {
            return;
        }
        long sum = 0L;
        for (int i = 0; i < n; i++) {
            sum += frameNanos[i];
        }
        double meanMs = (sum / (double) n) / 1_000_000.0;
        averageFrameMs = meanMs;
        fps = meanMs > 0.0 ? 1000.0 / meanMs : 0.0;

        long[] sorted = new long[n];
        System.arraycopy(frameNanos, 0, sorted, 0, n);
        Arrays.sort(sorted);
        int worstCount = Math.max(1, n / 100);
        long worstSum = 0L;
        for (int i = n - worstCount; i < n; i++) {
            worstSum += sorted[i];
        }
        double worstMs = (worstSum / (double) worstCount) / 1_000_000.0;
        onePercentLowMs = worstMs;
        onePercentLowFps = worstMs > 0.0 ? 1000.0 / worstMs : 0.0;
    }

    /** Closes GL resources; called from {@code ClientLifecycleEvents.CLIENT_STOPPING}. */
    public static void shutdown() {
        PersistentRingBuffer ring = stagingRing;
        stagingRing = null;
        activeRingKiB = -1;
        if (ring != null) {
            ring.close();
        }
        particlePool = null;
        GlStateCache.resetForContextLoss();
    }

    // ------------------------------------------------------------------
    // Buffer staging (render thread, called from BufferStagingMixin)
    // ------------------------------------------------------------------

    /**
     * Stages the remaining bytes of {@code source} in the persistent ring and
     * returns the mapped slice to upload, or {@code null} when the ring is
     * disabled, unavailable, or cannot serve this upload. A {@code null} result
     * means the caller must let the vanilla upload run unchanged.
     * <p>
     * The returned slice is only valid until the next staged upload.
     */
    public static ByteBuffer stageBufferUpload(ByteBuffer source) {
        if (source == null || !stagingRequested) {
            return null;
        }
        PersistentRingBuffer ring = stagingRing;
        if (ring == null || !ring.ensureInitialized()) {
            return null;
        }
        return ring.stage(source);
    }

    // ------------------------------------------------------------------
    // Particles (render thread, called from the particle mixins)
    // ------------------------------------------------------------------

    public static boolean isSoaActive() {
        return soaRequested && particlePool != null;
    }

    /** Returns the active SoA pool, or {@code null} when batching is off. */
    public static SoaParticlePool getParticlePool() {
        return isSoaActive() ? particlePool : null;
    }

    public static boolean isSoaEligible(Particle particle) {
        return particle != null && SOA_ELIGIBLE.get(particle.getClass());
    }

    /**
     * Runs the vanilla {@link Particle#tick()} body for one particle through
     * the SoA pool. The collision / bounding-box step still executes on the
     * particle itself via {@link Particle#move(double, double, double)}; every
     * scalar read and write goes through the structure-of-arrays storage.
     */
    public static void tickParticleSoa(SoaParticlePool pool, int slot, Particle particle) {
        ParticleAccessor accessor = (ParticleAccessor) (Object) particle;

        pool.load(slot,
                accessor.veloce$getX(), accessor.veloce$getY(), accessor.veloce$getZ(),
                accessor.veloce$getVelocityX(), accessor.veloce$getVelocityY(), accessor.veloce$getVelocityZ(),
                accessor.veloce$getAge(), accessor.veloce$getMaxAge(),
                accessor.veloce$getGravityStrength(), accessor.veloce$getVelocityMultiplier(),
                accessor.veloce$isAscending());

        boolean alive = pool.advance(slot);

        accessor.veloce$setLastX(pool.getLastX(slot));
        accessor.veloce$setLastY(pool.getLastY(slot));
        accessor.veloce$setLastZ(pool.getLastZ(slot));
        accessor.veloce$setAge(pool.getAge(slot));

        if (!alive) {
            particle.markDead();
            particlesSoaTicked++;
            return;
        }

        accessor.veloce$setVelocityY(pool.getVelocityY(slot));
        particle.move(pool.getVelocityX(slot), pool.getVelocityY(slot), pool.getVelocityZ(slot));

        pool.postMove(slot,
                accessor.veloce$getX(), accessor.veloce$getY(), accessor.veloce$getZ(),
                accessor.veloce$getVelocityX(), accessor.veloce$getVelocityY(), accessor.veloce$getVelocityZ(),
                accessor.veloce$isOnGround());

        accessor.veloce$setVelocityX(pool.getVelocityX(slot));
        accessor.veloce$setVelocityY(pool.getVelocityY(slot));
        accessor.veloce$setVelocityZ(pool.getVelocityZ(slot));
        accessor.veloce$setOnGround(pool.isOnGround(slot));
        particlesSoaTicked++;
    }

    public static void onParticleSpawned() {
        particlesSpawned++;
    }

    public static void onParticleVanillaTicked() {
        particlesVanillaTicked++;
    }

    // ------------------------------------------------------------------
    // Debug HUD support
    // ------------------------------------------------------------------

    public static boolean shouldRenderDebugHud() {
        return hudVisible;
    }

    /**
     * Ensures the debug HUD is drawn at most once per frame even when both
     * the in-game HUD and an open {@code Screen} invoke the overlay hook.
     */
    public static boolean markHudRendered() {
        long frame = frameCounter;
        if (lastHudFrame == frame) {
            return false;
        }
        lastHudFrame = frame;
        return true;
    }

    public static double getFps() {
        return fps;
    }

    public static double getAverageFrameMs() {
        return averageFrameMs;
    }

    public static double getLastFrameMs() {
        return lastFrameMs;
    }

    public static double getEmaFrameMs() {
        return emaFrameMs;
    }

    public static double getOnePercentLowFps() {
        return onePercentLowFps;
    }

    public static double getOnePercentLowMs() {
        return onePercentLowMs;
    }

    public static long getParticlesSpawned() {
        return particlesSpawned;
    }

    public static long getParticlesSoaTicked() {
        return particlesSoaTicked;
    }

    public static long getParticlesVanillaTicked() {
        return particlesVanillaTicked;
    }

    public static boolean isStagingRequested() {
        return stagingRequested;
    }

    public static boolean isStagingPersistent() {
        PersistentRingBuffer ring = stagingRing;
        return ring != null && ring.isPersistent();
    }

    public static int getStagingCapacityKiB() {
        PersistentRingBuffer ring = stagingRing;
        return ring == null ? 0 : ring.getCapacityBytes() / 1024;
    }

    public static long getStagingUploads() {
        PersistentRingBuffer ring = stagingRing;
        return ring == null ? 0L : ring.getStagedUploads();
    }

    public static long getStagingBytes() {
        PersistentRingBuffer ring = stagingRing;
        return ring == null ? 0L : ring.getStagedBytes();
    }

    /** Human readable staging status line for the debug HUD. */
    public static String describeStaging() {
        if (!stagingRequested) {
            return "disabled";
        }
        PersistentRingBuffer ring = stagingRing;
        if (ring == null) {
            return "starting";
        }
        if (ring.isPersistent()) {
            double mib = ring.getStagedBytes() / (1024.0 * 1024.0);
            return String.format(Locale.ROOT, "persistent ring %d KiB | %d uploads (%.2f MiB)",
                    ring.getCapacityBytes() / 1024, ring.getStagedUploads(), mib);
        }
        if (ring.isDisabled()) {
            return "fallback (direct uploads)";
        }
        return "lazy (first upload pending)";
    }
}
