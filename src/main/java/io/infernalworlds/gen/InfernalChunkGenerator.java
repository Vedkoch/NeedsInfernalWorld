package io.infernalworlds.gen;

import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Custom volcanic world generator. Terrain, surface and caves are generated here; ores, pools,
 * vegetation and structures are placed by {@link InfernalPopulator}.
 */
public final class InfernalChunkGenerator extends ChunkGenerator {
    private final InfernalWorldsPlugin plugin;
    private final ConcurrentHashMap<Long, VolcanicTerrain> terrains = new ConcurrentHashMap<>();

    public InfernalChunkGenerator(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
    }

    public VolcanicTerrain terrain(WorldInfo wi) {
        // note: parameters come from an immutable snapshot taken when the terrain is first requested for this seed
        return terrains.computeIfAbsent(wi.getSeed(),
                s -> new VolcanicTerrain(plugin.cfg().gen(), s, wi.getMinHeight(), wi.getMaxHeight()));
    }

    /** Drops cached terrain functions (used after /infernal reload so generation settings are re-read). */
    public void clearCache() {
        terrains.clear();
    }

    @Override
    public void generateNoise(@NotNull WorldInfo wi, @NotNull Random random, int chunkX, int chunkZ, @NotNull ChunkData data) {
        Cfg.Gen p = plugin.cfg().gen();
        VolcanicTerrain t = terrain(wi);
        int minY = data.getMinHeight();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = (chunkX << 4) + x, wz = (chunkZ << 4) + z;
                VolcanicTerrain.Column c = t.column(wx, wz);
                int top = c.top();
                int stoneTop = top - p.subDepth() - 1;
                data.setBlock(x, minY, z, Material.BEDROCK);
                int deepEnd = Math.min(p.deepBelow(), stoneTop + 1);
                fill(data, x, minY + 1, z, deepEnd, p.deep());
                fill(data, x, Math.max(minY + 1, p.deepBelow()), z, stoneTop + 1, t.stoneAt(wx, wz));
                fill(data, x, Math.max(minY + 1, stoneTop + 1), z, top, p.subsurface());
                data.setBlock(x, top, z, t.surfaceAt(wx, wz, c));
                int fluidTop = Math.max(p.lavaSea(), c.lavaTop());
                if (fluidTop > top) fill(data, x, top + 1, z, fluidTop + 1, Material.LAVA);
            }
        }
    }

    private static void fill(ChunkData d, int x, int y0, int z, int y1Exclusive, Material m) {
        if (y1Exclusive > y0) d.setRegion(x, y0, z, x + 1, y1Exclusive, z + 1, m);
    }

    @Override
    public void generateCaves(@NotNull WorldInfo wi, @NotNull Random random, int chunkX, int chunkZ, @NotNull ChunkData data) {
        Cfg.Gen p = plugin.cfg().gen();
        if (!p.caves()) return;
        VolcanicTerrain t = terrain(wi);
        int minY = data.getMinHeight();
        int from = Math.max(minY + 3, p.caveMinY());
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = (chunkX << 4) + x, wz = (chunkZ << 4) + z;
                int limit = t.column(wx, wz).top() - p.caveBuffer();
                for (int y = from; y <= limit; y++) {
                    Material cur = data.getType(x, y, z);
                    if (cur == Material.AIR || cur == Material.LAVA || cur == Material.BEDROCK) continue;
                    if (t.isCave(wx, y, wz)) data.setBlock(x, y, z, y <= p.caveLava() ? Material.LAVA : Material.AIR);
                }
            }
        }
    }

    @Override
    public @Nullable BiomeProvider getDefaultBiomeProvider(@NotNull WorldInfo worldInfo) {
        return new InfernalBiomeProvider(plugin.biomes().generatorBiome());
    }

    @Override
    public @NotNull List<BlockPopulator> getDefaultPopulators(@NotNull World world) {
        return List.of(new InfernalPopulator(plugin, this));
    }

    @Override
    public @Nullable Location getFixedSpawnLocation(@NotNull World world, @NotNull Random random) {
        VolcanicTerrain t = terrain(world);
        Cfg.Gen p = plugin.cfg().gen();
        for (int r = 0; r <= 512; r += 8) {
            for (int a = 0; a < 360; a += 30) {
                int x = (int) Math.round(Math.cos(Math.toRadians(a)) * r);
                int z = (int) Math.round(Math.sin(Math.toRadians(a)) * r);
                VolcanicTerrain.Column c = t.column(x, z);
                if (c.lavaTop() < 0 && c.top() > p.lavaSea() + 1 && c.volcano() < 6) {
                    return new Location(world, x + 0.5, c.top() + 1, z + 0.5);
                }
            }
        }
        return new Location(world, 0.5, t.column(0, 0).top() + 1, 0.5);
    }
}
