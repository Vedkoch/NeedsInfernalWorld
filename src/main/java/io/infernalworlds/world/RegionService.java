package io.infernalworlds.world;

import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.gen.RegionNoise;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * Single source of truth for "is this spot volcanic, and how do we know?".
 * The source is reported explicitly so simulated areas are never presented as registered biomes.
 */
public final class RegionService {
    public enum Source { NONE, REGISTERED_BIOME, GENERATOR_WORLD, SIMULATED_REGION }

    private final InfernalWorldsPlugin plugin;

    public RegionService(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
    }

    public Source classify(Location l) {
        return classify(l.getWorld(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }

    public Source classify(World w, int x, int y, int z) {
        WorldRules rules = plugin.rules();
        if (!rules.allows(w)) return Source.NONE;
        if (plugin.biomes().isInfernalBiome(w, x, y, z)) return Source.REGISTERED_BIOME;
        if (rules.isGeneratorWorld(w)) return Source.GENERATOR_WORLD;
        if (rules.isOverlayWorld(w)) {
            Cfg.Overlay o = plugin.cfg().overlay();
            Location sp = w.getSpawnLocation();
            if (!io.infernalworlds.gen.RegionNoise.inRegion(w.getSeed(), x, z, o, sp.getBlockX(), sp.getBlockZ())) return Source.NONE;
            if (o.transformedOnly() && !plugin.overlay().isTransformed(w, x >> 4, z >> 4)) return Source.NONE;
            return Source.SIMULATED_REGION;
        }
        return Source.NONE;
    }
}
