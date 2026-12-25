package io.infernalworlds.gen;

import io.infernalworlds.config.Cfg;
import io.infernalworlds.config.Cfg.Weighted;
import io.infernalworlds.util.Rand;
import org.bukkit.Material;
import org.bukkit.util.noise.SimplexOctaveGenerator;

/**
 * Pure, seed-driven terrain function. Immutable after construction => safe for Paper's parallel chunk generation.
 */
public final class VolcanicTerrain {

    /** top = surface block Y. lavaTop = lava surface Y inside a crater (or -1). volcano = height added by a cone. */
    public record Column(int top, int lavaTop, double volcano) {}

    private final Cfg.Gen p;
    private final long seed;
    private final int minY, maxY;
    private final SimplexOctaveGenerator hills, detail, patch, tunA, tunB, cavern;

    public VolcanicTerrain(Cfg.Gen p, long seed, int minY, int maxY) {
        this.p = p;
        this.seed = seed;
        this.minY = minY;
        this.maxY = maxY;
        hills = new SimplexOctaveGenerator(seed, 4);
        hills.setScale(1.0 / p.hillScale());
        detail = new SimplexOctaveGenerator(seed + 1, 2);
        detail.setScale(1.0 / p.detailScale());
        patch = new SimplexOctaveGenerator(seed + 2, 2);
        patch.setScale(1.0 / p.patchScale());
        tunA = new SimplexOctaveGenerator(seed + 3, 2);
        tunA.setScale(1.0 / p.tunScaleXZ());
        tunB = new SimplexOctaveGenerator(seed + 4, 2);
        tunB.setScale(1.0 / p.tunScaleXZ());
        cavern = new SimplexOctaveGenerator(seed + 5, 2);
        cavern.setScale(1.0 / p.cavScale());
    }

    public Column column(int x, int z) {
        double h = p.baseHeight()
                + hills.noise(x, z, 0.5, 0.5, true) * p.hillAmp()
                + detail.noise(x, z, 0.5, 0.5, true) * p.detailAmp();
        double bestAdd = 0;
        int lava = -1;
        if (p.volcanoes()) {
            int cx = Math.floorDiv(x, p.cell());
            int cz = Math.floorDiv(z, p.cell());
            boolean any = false;
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    int gx = cx + i, gz = cz + j;
                    if (Rand.unit(Rand.mix(seed, gx, gz, 11)) > p.vChance()) continue;
                    double ox = (gx + 0.2 + 0.6 * Rand.unit(Rand.mix(seed, gx, gz, 12))) * p.cell();
                    double oz = (gz + 0.2 + 0.6 * Rand.unit(Rand.mix(seed, gx, gz, 13))) * p.cell();
                    double r = p.rMin() + (p.rMax() - p.rMin()) * Rand.unit(Rand.mix(seed, gx, gz, 14));
                    double height = p.hMin() + (p.hMax() - p.hMin()) * Rand.unit(Rand.mix(seed, gx, gz, 15));
                    double dx = x - ox, dz = z - oz;
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d >= r) continue;
                    double cr = r * p.craterFrac();
                    double add;
                    int lt = -1;
                    if (d < cr) {
                        double rim = height * Math.pow(1 - p.craterFrac(), 1.6);
                        double q = d / cr;
                        add = rim - p.craterDepth() * (1 - q * q);
                        lt = (int) Math.round(p.baseHeight() + rim - p.craterDepth() * p.lavaOff());
                    } else {
                        add = height * Math.pow(1 - d / r, 1.6);
                    }
                    if (!any || add > bestAdd) {
                        any = true;
                        bestAdd = add;
                        lava = lt;
                    }
                }
            }
        }
        int top = (int) Math.round(h + bestAdd);
        top = Math.max(minY + 10, Math.min(maxY - 12, top));
        return new Column(top, lava > top ? lava : -1, bestAdd);
    }

    public Material surfaceAt(int x, int z, Column c) {
        if (c.top() < p.lavaSea()) return p.subsurface();
        if (c.volcano() > 12 && Rand.unit(Rand.mix(seed, x, z, 21)) < 0.03) return Material.MAGMA_BLOCK;
        double v = (patch.noise(x, z, 0.5, 0.5, true) + 1) * 0.5;
        v = Math.max(0, Math.min(0.9999, v)) * p.paletteTotal();
        for (Weighted<Material> w : p.palette()) {
            v -= w.weight();
            if (v <= 0) return w.value();
        }
        return p.palette().get(p.palette().size() - 1).value();
    }

    public Material stoneAt(int x, int z) {
        return patch.noise(x, z, 0.5, 0.5, true) > 0 ? p.stone() : p.stoneAlt();
    }

    /** 3D carve test for tunnels and caverns. */
    public boolean isCave(int x, int y, int z) {
        double yScale = p.tunScaleXZ() / p.tunScaleY();
        double a = tunA.noise(x, y * yScale, z, 0.5, 0.5, true);
        if (Math.abs(a) < p.tunThr()) {
            double b = tunB.noise(x, y * yScale, z, 0.5, 0.5, true);
            if (Math.abs(b) < p.tunThr()) return true;
        }
        return y <= p.cavMaxY() && cavern.noise(x, y, z, 0.5, 0.5, true) > p.cavThr();
    }

    public int minY() { return minY; }
    public int maxY() { return maxY; }
}
