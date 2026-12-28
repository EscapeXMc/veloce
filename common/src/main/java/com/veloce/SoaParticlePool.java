package com.veloce;

/**
 * Veloce Structure-of-Arrays particle pool.
 * <p>
 * 100% loader-free. Stores every particle attribute in its own contiguous
 * primitive array instead of an array of objects, so a batch of particle
 * ticks touches dense linear memory with zero per-tick allocation.
 * <p>
 * The caller drives the pool slot by slot:
 * <ol>
 *   <li>{@link #reset()} once per tick, then {@link #allocate()} per particle;</li>
 *   <li>{@link #load(int, double, double, double, double, double, double, int, int, float, float, boolean)};</li>
 *   <li>{@link #advance(int)} - performs age/last-position bookkeeping and
 *       gravity integration; returns {@code false} when the particle died of age;</li>
 *   <li>the caller lets the particle perform its movement/collision step;</li>
 *   <li>{@link #postMove(int, double, double, double, double, double, double, boolean)}
 *       - stores the moved position/velocity and applies the vanilla ascending
 *       and damping rules.</li>
 * </ol>
 * The arithmetic mirrors vanilla's base particle tick exactly (all in double
 * precision, same operation order).
 */
public final class SoaParticlePool {

    /** Vanilla gravity coefficient per tick. */
    public static final double GRAVITY = 0.04;
    /** Vanilla extra horizontal boost for ascending particles. */
    public static final double ASCENDING_BOOST = 1.1;
    /** Vanilla horizontal velocity retention when resting on the ground. */
    public static final double GROUND_FRICTION = 0.699999988079071;

    private final int capacity;

    // --- Structure-of-Arrays storage ---------------------------------
    private final double[] posX;
    private final double[] posY;
    private final double[] posZ;
    private final double[] lastX;
    private final double[] lastY;
    private final double[] lastZ;
    private final double[] velX;
    private final double[] velY;
    private final double[] velZ;
    private final int[] age;
    private final int[] maxAge;
    private final float[] gravity;
    private final float[] velocityMultiplier;
    private final boolean[] ascending;
    private final boolean[] onGround;

    private int count;

    public SoaParticlePool(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be > 0");
        }
        this.capacity = capacity;
        this.posX = new double[capacity];
        this.posY = new double[capacity];
        this.posZ = new double[capacity];
        this.lastX = new double[capacity];
        this.lastY = new double[capacity];
        this.lastZ = new double[capacity];
        this.velX = new double[capacity];
        this.velY = new double[capacity];
        this.velZ = new double[capacity];
        this.age = new int[capacity];
        this.maxAge = new int[capacity];
        this.gravity = new float[capacity];
        this.velocityMultiplier = new float[capacity];
        this.ascending = new boolean[capacity];
        this.onGround = new boolean[capacity];
    }

    public int getCapacity() {
        return capacity;
    }

    public int getCount() {
        return count;
    }

    /** Clears the pool for a new tick batch. */
    public void reset() {
        count = 0;
    }

    /** Reserves the next slot, or returns {@code -1} when the pool is full. */
    public int allocate() {
        if (count >= capacity) {
            return -1;
        }
        return count++;
    }

    /** Loads the current state of a particle into a slot. */
    public void load(int slot,
                     double x, double y, double z,
                     double vx, double vy, double vz,
                     int particleAge, int particleMaxAge,
                     float gravityStrength, float velocityMultiplierValue,
                     boolean isAscending) {
        posX[slot] = x;
        posY[slot] = y;
        posZ[slot] = z;
        velX[slot] = vx;
        velY[slot] = vy;
        velZ[slot] = vz;
        age[slot] = particleAge;
        maxAge[slot] = particleMaxAge;
        gravity[slot] = gravityStrength;
        velocityMultiplier[slot] = velocityMultiplierValue;
        ascending[slot] = isAscending;
    }

    /**
     * Performs the age/last-position/gravity part of the base tick.
     *
     * @return {@code true} when the particle is still alive and should move;
     *         {@code false} when it reached its maximum age and is now dead.
     */
    public boolean advance(int slot) {
        double x = posX[slot];
        double y = posY[slot];
        double z = posZ[slot];
        lastX[slot] = x;
        lastY[slot] = y;
        lastZ[slot] = z;
        int newAge = age[slot] + 1;
        age[slot] = newAge;
        if (newAge >= maxAge[slot]) {
            return false;
        }
        velY[slot] = velY[slot] - GRAVITY * (double) gravity[slot];
        return true;
    }

    /**
     * Stores the state produced by the particle's move/collision step and
     * applies the remaining base-tick rules (ascending boost, velocity
     * multiplier, ground friction).
     */
    public void postMove(int slot,
                         double x, double y, double z,
                         double vx, double vy, double vz,
                         boolean isOnGround) {
        posX[slot] = x;
        posY[slot] = y;
        posZ[slot] = z;
        if (ascending[slot] && y == lastY[slot]) {
            vx *= ASCENDING_BOOST;
            vz *= ASCENDING_BOOST;
        }
        double multiplier = (double) velocityMultiplier[slot];
        vx *= multiplier;
        vy *= multiplier;
        vz *= multiplier;
        if (isOnGround) {
            vx *= GROUND_FRICTION;
            vz *= GROUND_FRICTION;
        }
        velX[slot] = vx;
        velY[slot] = vy;
        velZ[slot] = vz;
        onGround[slot] = isOnGround;
    }

    // ------------------------------------------------------------------
    // Slot readers
    // ------------------------------------------------------------------

    public double getX(int slot) {
        return posX[slot];
    }

    public double getY(int slot) {
        return posY[slot];
    }

    public double getZ(int slot) {
        return posZ[slot];
    }

    public double getLastX(int slot) {
        return lastX[slot];
    }

    public double getLastY(int slot) {
        return lastY[slot];
    }

    public double getLastZ(int slot) {
        return lastZ[slot];
    }

    public double getVelocityX(int slot) {
        return velX[slot];
    }

    public double getVelocityY(int slot) {
        return velY[slot];
    }

    public double getVelocityZ(int slot) {
        return velZ[slot];
    }

    public int getAge(int slot) {
        return age[slot];
    }

    public boolean isOnGround(int slot) {
        return onGround[slot];
    }
}
