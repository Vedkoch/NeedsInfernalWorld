package io.infernalworlds.gen;

import java.util.Random;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.loot.LootService;
import io.infernalworlds.util.Rand;
import io.infernalworlds.util.Util;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/**
 * Procedural structures. Placement uses a vanilla-style spacing/separation grid driven by a stateless hash,
 * and every structure fits inside its own chunk (radius <= 7 around the chunk centre).
 */
public final class StructureBuilder {
    private StructureBuilder() {}

    /** Returns the structure whose placement chunk is (cx,cz), or null. */
    public static Cfg.StructDef structureFor(Cfg cfg, long seed, int cx, int cz) {
        for (Cfg.StructDef d : cfg.structures()) {
            if (!d.enabled()) continue;
            int rx = Math.floorDiv(cx, d.spacing()), rz = Math.floorDiv(cz, d.spacing());
            int range = d.spacing() - d.separation();
            int tx = rx * d.spacing() + (int) (Rand.unit(Rand.mix(seed, rx, rz, d.salt())) * range);
            int tz = rz * d.spacing() + (int) (Rand.unit(Rand.mix(seed, rx, rz, d.salt() + 7)) * range);
            if (tx != cx || tz != cz) continue;
            if (Rand.unit(Rand.mix(seed, rx, rz, d.salt() + 13)) > d.chance()) continue;
            return d;
        }
        return null;
    }

    public static boolean tryBuild(Cfg.StructDef d, Canvas cv, Surface sf, ChunkDecorator.ColumnFilter flt,
                                   Random rnd, int cx, int cz, LootService loot) {
        int mx = (cx << 4) + 8, mz = (cz << 4) + 8;
        if (!flt.ok(mx, mz)) return false;
        int y0 = sf.topY(mx, mz);
        if (y0 == Surface.NONE) return false;
        int min = y0, max = y0;
        int[][] probes = {{-6, -6}, {6, -6}, {-6, 6}, {6, 6}, {0, 6}, {0, -6}, {6, 0}, {-6, 0}};
        for (int[] o : probes) {
            if (!flt.ok(mx + o[0], mz + o[1])) return false;
            int s = sf.topY(mx + o[0], mz + o[1]);
            if (s == Surface.NONE) return false;
            min = Math.min(min, s);
            max = Math.max(max, s);
        }
        if (max - min > d.maxSlope()) return false;
        switch (d.type()) {
            case "SPIRE" -> spire(cv, sf, rnd, mx, mz, y0, d, loot);
            case "FORGE" -> forge(cv, sf, rnd, mx, mz, y0, d, loot);
            case "SHRINE" -> shrine(cv, sf, rnd, mx, mz, y0, d, loot);
            default -> { return false; }
        }
        return true;
    }

    /** Fills below y0 with blackstone, clears above y0, so the footprint is level. */
    private static void prepare(Canvas cv, Surface sf, int mx, int mz, int radius, int y0, int height) {
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                int x = mx + dx, z = mz + dz;
                int s = sf.topY(x, z);
                if (s == Surface.NONE) s = y0 - 3;
                for (int y = s + 1; y <= y0; y++) cv.set(x, y, z, Material.BLACKSTONE);
                for (int y = y0 + 1; y <= y0 + height; y++) if (cv.type(x, y, z) != Material.AIR) cv.set(x, y, z, Material.AIR);
            }
    }

    private static void spire(Canvas cv, Surface sf, Random rnd, int mx, int mz, int y0, Cfg.StructDef d, LootService loot) {
        int height = Util.between(rnd, 14, 24);
        prepare(cv, sf, mx, mz, 4, y0, height + 3);
        for (int h = 0; h <= height; h++) {
            double rr = 3.2 * (1 - (double) h / height) + 0.6;
            Material m = (h % 5 == 4) ? Material.CRYING_OBSIDIAN : Material.OBSIDIAN;
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++)
                    if (dx * dx + dz * dz <= rr * rr) cv.set(mx + dx, y0 + h, mz + dz, m);
        }
        int top = y0 + height + 1;
        cv.set(mx, top, mz, Material.LAVA);
        cv.set(mx + 1, top, mz, Material.OBSIDIAN);
        cv.set(mx - 1, top, mz, Material.OBSIDIAN);
        cv.set(mx, top, mz + 1, Material.OBSIDIAN);
        cv.set(mx, top, mz - 1, Material.OBSIDIAN);
        cv.set(mx, top + 1, mz, Material.OBSIDIAN);
        cv.chest(mx + 4, y0 + 1, mz, BlockFace.WEST, d.loot(), rnd, loot);
    }

    private static void forge(Canvas cv, Surface sf, Random rnd, int mx, int mz, int y0, Cfg.StructDef d, LootService loot) {
        int r = 5;
        prepare(cv, sf, mx, mz, r, y0, 7);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int x = mx + dx, z = mz + dz;
                cv.set(x, y0, z, rnd.nextDouble() < 0.2 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS);
                boolean edge = Math.abs(dx) == r || Math.abs(dz) == r;
                if (!edge) continue;
                boolean corner = Math.abs(dx) == r && Math.abs(dz) == r;
                if (corner) {
                    for (int h = 1; h <= 5; h++) cv.set(x, y0 + h, z, h == 3 && rnd.nextInt(4) == 0 ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
                    continue;
                }
                if (dz == -r && Math.abs(dx) <= 1) continue;      // entrance
                for (int h = 1; h <= 4; h++)
                    if (rnd.nextDouble() < 0.85 - 0.15 * h)
                        cv.set(x, y0 + h, z, rnd.nextBoolean() ? Material.POLISHED_BLACKSTONE_BRICKS : Material.CRACKED_POLISHED_BLACKSTONE_BRICKS);
            }
        cv.set(mx, y0 + 1, mz, Material.LAVA_CAULDRON);
        cv.facing(mx + 2, y0 + 1, mz, Material.ANVIL, BlockFace.EAST);
        cv.facing(mx - 3, y0 + 1, mz - 3, Material.BLAST_FURNACE, BlockFace.SOUTH);
        cv.chest(mx - 3, y0 + 1, mz + 3, BlockFace.EAST, d.loot(), rnd, loot);
    }

    private static void shrine(Canvas cv, Surface sf, Random rnd, int mx, int mz, int y0, Cfg.StructDef d, LootService loot) {
        int r = 6;
        prepare(cv, sf, mx, mz, r, y0, 8);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > 6.2) continue;
                int x = mx + dx, z = mz + dz;
                Material m = Material.POLISHED_BASALT;
                if (dist >= 5) m = ((dx + dz) & 1) == 0 ? Material.MAGMA_BLOCK : Material.BASALT;
                if (dist >= 2.5 && dist <= 4.2 && dx != 0 && dz != 0) m = Material.LAVA;   // moat with 4 bridges
                cv.set(x, y0, z, m);
                if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) cv.set(x, y0 + 1, z, dx == 0 && dz == 0 ? Material.CRYING_OBSIDIAN : Material.OBSIDIAN);
            }
        cv.chest(mx, y0 + 2, mz, BlockFace.SOUTH, d.loot(), rnd, loot);
        int[][] pillars = {{4, 4}, {-4, 4}, {4, -4}, {-4, -4}};
        for (int[] p : pillars) {
            for (int h = 1; h <= 4; h++) cv.set(mx + p[0], y0 + h, mz + p[1], Material.POLISHED_BASALT);
            cv.set(mx + p[0], y0 + 5, mz + p[1], Material.SOUL_LANTERN);
        }
    }
}
