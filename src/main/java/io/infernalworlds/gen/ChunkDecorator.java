package io.infernalworlds.gen;

import java.util.Random;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.loot.LootService;
import io.infernalworlds.util.Rand;
import io.infernalworlds.util.Util;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

/**
 * Shared decoration pipeline (ores, magma chambers, structures, lava pools, vegetation).
 * Used by the generator-world populator AND the simulated overlay. Writes never leave the target chunk.
 */
public final class ChunkDecorator {
    private ChunkDecorator() {}

    @FunctionalInterface
    public interface ColumnFilter {
        boolean ok(int x, int z);
    }

    public static void decorate(Canvas cv, Surface sf, ColumnFilter flt, Cfg cfg, LootService loot, long seed, int cx, int cz) {
        Random rnd = new Random(Rand.mix(seed, cx, cz, 99));
        int x0 = cx << 4, z0 = cz << 4;
        ores(cv, flt, cfg, rnd, x0, z0);
        chambers(cv, sf, flt, cfg, rnd, x0, z0);
        Cfg.StructDef sd = StructureBuilder.structureFor(cfg, seed, cx, cz);
        if (sd != null && StructureBuilder.tryBuild(sd, cv, sf, flt, rnd, cx, cz, loot)) return;
        pools(cv, sf, flt, cfg, rnd, x0, z0);
        vegetation(cv, sf, flt, cfg, rnd, x0, z0);
    }

    private static void ores(Canvas cv, ColumnFilter flt, Cfg cfg, Random rnd, int x0, int z0) {
        for (Cfg.OreDef o : cfg.ores()) {
            if (!o.enabled()) continue;
            for (int a = 0; a < o.attempts(); a++) {
                if (rnd.nextDouble() > o.chance()) continue;
                int x = x0 + rnd.nextInt(16), z = z0 + rnd.nextInt(16);
                if (!flt.ok(x, z)) continue;
                int lo = Math.max(o.minY(), cv.minY + 1), hi = Math.min(o.maxY(), cv.maxY - 2);
                if (hi < lo) continue;
                int sx = x, sy = lo + rnd.nextInt(hi - lo + 1), sz = z;
                for (int i = 0; i < o.size(); i++) {
                    if (o.replace().contains(cv.type(sx, sy, sz))) cv.set(sx, sy, sz, o.material());
                    switch (rnd.nextInt(6)) {
                        case 0 -> sx++;
                        case 1 -> sx--;
                        case 2 -> sy++;
                        case 3 -> sy--;
                        case 4 -> sz++;
                        default -> sz--;
                    }
                }
            }
        }
    }

    private static void chambers(Canvas cv, Surface sf, ColumnFilter flt, Cfg cfg, Random rnd, int x0, int z0) {
        Cfg.ChamberCfg c = cfg.chambers();
        if (!c.enabled()) return;
        for (int a = 0; a < c.attempts(); a++) {
            if (rnd.nextDouble() > c.chance()) continue;
            int r = Util.between(rnd, c.rMin(), c.rMax());
            int px = x0 + 5 + rnd.nextInt(6), pz = z0 + 5 + rnd.nextInt(6);
            if (!flt.ok(px, pz)) continue;
            int surf = sf.topY(px, pz);
            if (surf == Surface.NONE) continue;
            int loY = Math.max(c.minY(), cv.minY + 8), hiY = Math.min(c.maxY(), surf - r - 4);
            if (hiY < loY) continue;
            int cy = loY + rnd.nextInt(hiY - loY + 1);
            double ry = r * 0.7;
            int lavaY = cy - (int) Math.round(ry * 0.3);
            int ryi = (int) Math.ceil(ry);
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++)
                    for (int dy = -ryi; dy <= ryi; dy++) {
                        double d = (dx * dx + dz * dz) / (double) (r * r) + (dy * dy) / (ry * ry);
                        if (d > 1) continue;
                        int x = px + dx, y = cy + dy, z = pz + dz;
                        if (!c.replace().contains(cv.type(x, y, z))) continue;
                        cv.set(x, y, z, y <= lavaY ? Material.LAVA : Material.AIR);
                    }
        }
    }

    private static void pools(Canvas cv, Surface sf, ColumnFilter flt, Cfg cfg, Random rnd, int x0, int z0) {
        Cfg.PoolCfg pc = cfg.pools();
        if (!pc.enabled()) return;
        for (int a = 0; a < pc.attempts(); a++) {
            if (rnd.nextDouble() > pc.chance()) continue;
            int r = Util.between(rnd, pc.rMin(), pc.rMax());
            int px = x0 + 6 + rnd.nextInt(4), pz = z0 + 6 + rnd.nextInt(4);
            if (!flt.ok(px, pz)) continue;
            int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
            boolean bad = false;
            for (int dx = -(r + 1); dx <= r + 1 && !bad; dx++)
                for (int dz = -(r + 1); dz <= r + 1; dz++) {
                    int s = sf.topY(px + dx, pz + dz);
                    if (s == Surface.NONE) { bad = true; break; }
                    min = Math.min(min, s);
                    max = Math.max(max, s);
                }
            if (bad || max - min > pc.maxSlope()) continue;
            int poolY = min - 1;
            for (int dx = -(r + 1); dx <= r + 1; dx++)
                for (int dz = -(r + 1); dz <= r + 1; dz++) {
                    int x = px + dx, z = pz + dz;
                    double d2 = dx * dx + dz * dz;
                    if (d2 <= r * r) {
                        int s = sf.topY(x, z);
                        for (int y = poolY + 1; y <= s; y++) cv.set(x, y, z, Material.AIR);
                        cv.set(x, poolY, z, Material.LAVA);
                        if (cv.type(x, poolY - 1, z).isSolid()) cv.set(x, poolY - 1, z, Material.LAVA);
                    } else if (!cv.type(x, poolY, z).isSolid()) {
                        cv.set(x, poolY, z, Material.BASALT);   // seal the rim so lava cannot flow out
                    }
                }
        }
    }

    private static void vegetation(Canvas cv, Surface sf, ColumnFilter flt, Cfg cfg, Random rnd, int x0, int z0) {
        for (Cfg.VegDef v : cfg.veg()) {
            if (!v.enabled()) continue;
            for (int a = 0; a < v.attempts(); a++) {
                if (rnd.nextDouble() > v.chance()) continue;
                int x = x0 + 2 + rnd.nextInt(12), z = z0 + 2 + rnd.nextInt(12);
                if (!flt.ok(x, z)) continue;
                int y = sf.topY(x, z);
                if (y == Surface.NONE || !cv.type(x, y, z).isSolid()) continue;
                plant(cv, sf, v, rnd, x, y + 1, z);
            }
        }
    }

    private static void plant(Canvas cv, Surface sf, Cfg.VegDef v, Random rnd, int x, int y, int z) {
        int h = Util.between(rnd, v.minH(), v.maxH());
        BlockData data = v.data(), top = v.top();
        switch (v.shape()) {
            case "SINGLE" -> cv.setIfAir(x, y, z, data);
            case "COLUMN" -> {
                for (int i = 0; i < h; i++) cv.setIfAir(x, y + i, z, i == h - 1 ? top : data);
            }
            case "SNAG" -> {
                for (int i = 0; i < h; i++) cv.setIfAir(x, y + i, z, i == h - 1 ? top : data);
                int branches = rnd.nextInt(3);
                int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int k = 0; k < branches; k++) {
                    int by = y + h / 2 + rnd.nextInt(Math.max(1, h - h / 2));
                    int[] d = dirs[rnd.nextInt(4)];
                    cv.setIfAir(x + d[0], by, z + d[1], data);
                }
            }
            case "MOUND" -> {
                int r = 2;
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        double dist = Math.sqrt(dx * dx + dz * dz);
                        if (dist > r) continue;
                        int s = sf.topY(x + dx, z + dz);
                        if (s == Surface.NONE) continue;
                        int height = (int) Math.round(h * (1 - dist / (r + 0.5)));
                        for (int i = 0; i < height; i++) cv.setIfAir(x + dx, s + 1 + i, z + dz, data);
                    }
            }
            default -> { }
        }
    }
}
