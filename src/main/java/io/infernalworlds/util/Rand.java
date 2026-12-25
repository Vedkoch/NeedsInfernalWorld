package io.infernalworlds.util;

/** Stateless, thread-safe hashing used for deterministic placement (safe for async chunk generation). */
public final class Rand {
    private Rand() {}

    public static long mix(long seed, int a, int b, long salt) {
        long z = seed + a * 0x9E3779B97F4A7C15L + b * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Maps a hash to [0,1). */
    public static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }
}
