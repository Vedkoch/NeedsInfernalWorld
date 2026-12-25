package io.infernalworlds.gen;

import java.util.concurrent.ConcurrentHashMap;
import io.infernalworlds.config.Cfg;
import org.bukkit.util.noise.SimplexOctaveGenerator;

/** Deterministic low-frequency noise that defines SIMULATED volcanic regions on existing worlds. */
public final class RegionNoise {
    private static final ConcurrentHashMap<Long, SimplexOctaveGenerator> GENS = new ConcurrentHashMap<>();

    private RegionNoise() {}

    public static boolean inRegion(long seed, int x, int z, Cfg.Overlay o, int spawnX, int spawnZ) {
        long dx = x - spawnX, dz = z - spawnZ;
        long pr = o.spawnProtect();
        if (dx * dx + dz * dz < pr * pr) return false;
        long key = seed ^ Double.doubleToLongBits(o.regionSize());
        SimplexOctaveGenerator g = GENS.computeIfAbsent(key, k -> {
            SimplexOctaveGenerator n = new SimplexOctaveGenerator(seed ^ 0x1F3A5C7EL, 3);
            n.setScale(1.0 / o.regionSize());
            return n;
        });
        return g.noise(x, z, 0.5, 0.5, true) > o.threshold();
    }
}
