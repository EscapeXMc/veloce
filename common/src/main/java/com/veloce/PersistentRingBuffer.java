package com.veloce;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL44;
import org.lwjgl.opengl.GLCapabilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;

/**
 * Veloce persistent mapped staging ring buffer (OpenGL 4.4).
 * <p>
 * 100% loader-free. A single {@code GL_ARRAY_BUFFER} is allocated once with
 * {@code glBufferStorage(..., GL_MAP_WRITE_BIT | GL_MAP_PERSISTENT_BIT |
 * GL_MAP_COHERENT_BIT)} and mapped for its whole lifetime. Uploads are copied
 * into the next aligned region of the ring and handed to the driver as a
 * client-memory pointer, so no per-upload mapping or unmapping is needed.
 * <p>
 * Every use of {@code glBufferStorage} / {@code GL_MAP_PERSISTENT_BIT} is
 * guarded by {@link GLCapabilities#OpenGL44}. When OpenGL 4.4 is unavailable
 * (or allocation fails) the ring stays inactive, logs a single fallback
 * message and callers keep using their original upload path unchanged.
 * <p>
 * Synchronization: when the write cursor wraps around, the ring waits on a
 * GL fence sync ({@code glFenceSync} / {@code glClientWaitSync}) before
 * reusing memory the GPU may still be reading. If the wait fails the ring
 * permanently disables itself and callers fall back to direct uploads.
 * <p>
 * Must only be called on the render thread while a GL context is current.
 */
public final class PersistentRingBuffer {

    private static final Logger LOG = LoggerFactory.getLogger("veloce");

    /** GL_ARRAY_BUFFER - the ring's own storage target. */
    private static final int TARGET = GL15.GL_ARRAY_BUFFER;
    /** Maximum time to wait for the fence before giving up on the ring, in nanoseconds. */
    private static final long FENCE_TIMEOUT_NANOS = 1_000_000_000L;
    private static final int ALIGNMENT = 16;

    private final int capacity;
    private final String label;

    private int bufferId;
    private ByteBuffer mapped;

    private int writePos;
    private boolean initialized;
    private boolean persistent;
    private boolean disabled;

    private long stagedUploads;
    private long stagedBytes;
    private long fenceWaits;

    public PersistentRingBuffer(int capacityBytes, String label) {
        if (capacityBytes <= 0) {
            throw new IllegalArgumentException("capacityBytes must be > 0");
        }
        this.capacity = capacityBytes;
        this.label = label == null ? "ring" : label;
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    /**
     * Lazily creates the persistent buffer. Returns {@code true} when the ring
     * is usable. Safe to call repeatedly; logs the fallback reason exactly once.
     */
    public boolean ensureInitialized() {
        if (persistent) {
            return true;
        }
        if (initialized || disabled) {
            return false;
        }
        initialized = true;

        int id = 0;
        boolean bound = false;
        int previousBinding = 0;
        try {
            GLCapabilities caps = GL.getCapabilities();
            if (!caps.OpenGL44) {
                disable("OpenGL 4.4 is not available on this driver");
                return false;
            }
            previousBinding = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            id = GL15.glGenBuffers();
            if (id == 0) {
                disable("glGenBuffers returned 0");
                return false;
            }
            GL15.glBindBuffer(TARGET, id);
            bound = true;
            GL44.glBufferStorage(TARGET, (long) capacity,
                    GL30.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT | GL44.GL_MAP_COHERENT_BIT);
            ByteBuffer map = GL30.glMapBufferRange(TARGET, 0L, (long) capacity,
                    GL30.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT | GL44.GL_MAP_COHERENT_BIT);
            if (map == null) {
                GL15.glDeleteBuffers(id);
                id = 0;
                disable("glMapBufferRange returned null for the persistent mapping");
                return false;
            }
            this.bufferId = id;
            this.mapped = map;
            this.writePos = 0;
            this.persistent = true;
            LOG.info("Veloce persistent ring buffer '{}' active: {} KiB (persistent coherent mapping, OpenGL 4.4+)",
                    label, capacity / 1024);
            return true;
        } catch (Throwable t) {
            disable("setup failed: " + t.getClass().getSimpleName() + ": " + t.getMessage());
            return false;
        } finally {
            if (bound) {
                // Restore the binding that was active before setup and keep the
                // state cache truthful.
                try {
                    GL15.glBindBuffer(TARGET, previousBinding);
                    GlStateCache.onRawBufferBind(TARGET, previousBinding);
                } catch (Throwable ignored) {
                    // context is already gone
                }
            } else if (id != 0) {
                try {
                    GL15.glDeleteBuffers(id);
                } catch (Throwable ignored) {
                    // context is already gone
                }
            }
        }
    }

    private void disable(String reason) {
        persistent = false;
        disabled = true;
        mapped = null;
        LOG.info("Veloce persistent ring buffer '{}' unavailable ({}); using direct buffer uploads.", label, reason);
    }

    /** Releases the GL buffer. Must be called on the render thread. */
    public void close() {
        if (bufferId != 0) {
            try {
                GL15.glDeleteBuffers(bufferId);
                GlStateCache.invalidateBuffer(bufferId);
            } catch (Throwable ignored) {
                // context may already be destroyed
            }
            bufferId = 0;
        }
        persistent = false;
        mapped = null;
    }

    // ------------------------------------------------------------------
    // Staging
    // ------------------------------------------------------------------

    /**
     * Copies the remaining bytes of {@code source} into the ring and returns a
     * slice of the mapped memory containing exactly those bytes, or
     * {@code null} when the ring is inactive or cannot serve this upload
     * (in which case the caller must use {@code source} directly).
     * <p>
     * The returned slice is valid until the ring wraps around, so it must be
     * consumed by the GL upload call before the next {@link #stage(ByteBuffer)}
     * call on this buffer. The source buffer's position and limit are never
     * modified.
     */
    public ByteBuffer stage(ByteBuffer source) {
        if (source == null || !persistent) {
            return null;
        }
        int length = source.remaining();
        if (length <= 0 || length > capacity) {
            return null;
        }
        int aligned = (writePos + (ALIGNMENT - 1)) & ~(ALIGNMENT - 1);
        if (aligned + length > capacity) {
            if (!waitForGpu()) {
                return null;
            }
            aligned = 0;
        }

        ByteBuffer dst = mapped.duplicate();
        dst.position(aligned);
        dst.limit(aligned + length);
        dst.put(source.duplicate());
        dst.position(aligned);
        dst.limit(aligned + length);
        ByteBuffer slice = dst.slice();

        writePos = aligned + length;

        stagedUploads++;
        stagedBytes += length;
        return slice;
    }

    private boolean waitForGpu() {
        long fence = 0L;
        try {
            fenceWaits++;
            fence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            if (fence == 0L) {
                disable("glFenceSync returned 0");
                return false;
            }
            int result = GL32.glClientWaitSync(fence, GL32.GL_SYNC_FLUSH_COMMANDS_BIT, FENCE_TIMEOUT_NANOS);
            if (result == GL32.GL_ALREADY_SIGNALED || result == GL32.GL_CONDITION_SATISFIED) {
                writePos = 0;
                return true;
            }
            disable("GPU fence wait failed (result=" + result + ")");
            return false;
        } catch (Throwable t) {
            disable("fence wait failed: " + t.getMessage());
            return false;
        } finally {
            if (fence != 0L) {
                try {
                    GL32.glDeleteSync(fence);
                } catch (Throwable ignored) {
                    // context lost
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Introspection (HUD / logs)
    // ------------------------------------------------------------------

    public boolean isPersistent() {
        return persistent;
    }

    public boolean isDisabled() {
        return disabled;
    }

    public int getCapacityBytes() {
        return capacity;
    }

    public long getStagedUploads() {
        return stagedUploads;
    }

    public long getStagedBytes() {
        return stagedBytes;
    }

    public long getFenceWaits() {
        return fenceWaits;
    }
}
