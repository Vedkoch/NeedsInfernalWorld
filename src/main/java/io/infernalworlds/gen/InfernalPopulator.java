package io.infernalworlds.gen;

import java.util.Random;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;

/** Decorates freshly generated chunks of InfernalWorlds generator worlds (runs on the generation thread). */
public final class InfernalPopulator extends BlockPopulator {
    private final InfernalWorldsPlugin plugin;
    private final InfernalChunkGenerator generator;

    public InfernalPopulator(InfernalWorldsPlugin plugin, InfernalChunkGenerator generator) {
        this.plugin = plugin;
        this.generator = generator;
    }

    @Override
    public void populate(@NotNull WorldInfo wi, @NotNull Random random, int chunkX, int chunkZ, @NotNull LimitedRegion region) {
        Cfg cfg = plugin.cfg();
        VolcanicTerrain t = generator.terrain(wi);
        int lavaSea = cfg.gen().lavaSea();
        Surface sf = (x, z) -> {
            VolcanicTerrain.Column c = t.column(x, z);
            return (c.lavaTop() >= 0 || c.top() < lavaSea) ? Surface.NONE : c.top();
        };
        Canvas cv = new Canvas(region, chunkX, chunkZ, wi.getMinHeight(), wi.getMaxHeight());
        ChunkDecorator.decorate(cv, sf, (x, z) -> true, cfg, plugin.loot(), wi.getSeed(), chunkX, chunkZ);
    }
}
