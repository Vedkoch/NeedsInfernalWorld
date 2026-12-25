package io.infernalworlds.world;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.gen.Canvas;
import io.infernalworlds.gen.ChunkDecorator;
import io.infernalworlds.gen.RegionNoise;
import io.infernalworlds.gen.Surface;
import io.infernalworlds.util.Rand;
import io.infernalworlds.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * SIMULATED volcanic regions for existing worlds. Only brand-new chunks are touched, work is queued and
 * rate-limited, and nothing leaves the chunk being processed. No biome is registered or claimed.
 */
public final class OverlayService {
    private record Key(UUID world, int x, int z) {}

    private static final Set<Material> FOLIAGE = EnumSet.of(Material.SHORT_GRASS, Material.TALL_GRASS, Material.FERN,
            Material.LARGE_FERN, Material.VINE, Material.SWEET_BERRY_BUSH, Material.SNOW, Material.BAMBOO,
            Material.BAMBOO_SAPLING, Material.MOSS_CARPET, Material.BROWN_MUSHROOM, Material.RED_MUSHROOM,
            Material.SUGAR_CANE, Material.DEAD_BUSH, Material.PUMPKIN, Material.MELON);

    private final InfernalWorldsPlugin plugin;
    private final NamespacedKey flag;
    private final ArrayDeque<Key> queue = new ArrayDeque<>();

    public OverlayService(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
        this.flag = new NamespacedKey(plugin, "overlay_done");
    }

    public void onChunkLoad(ChunkLoadEvent e) {
        if (!e.isNewChunk() || !plugin.rules().isOverlayWorld(e.getWorld())) return;
        queue.add(new Key(e.getWorld().getUID(), e.getChunk().getX(), e.getChunk().getZ()));
    }

    public boolean isTransformed(World w, int cx, int cz) {
        if (!w.isChunkLoaded(cx, cz)) return false;
        return w.getChunkAt(cx, cz).getPersistentDataContainer().has(flag, PersistentDataType.BYTE);
    }

    public int queued() {
        return queue.size();
    }

    /** Runs every tick; processes at most overlay.max-chunks-per-tick chunks. */
    public void tick() {
        int budget = plugin.cfg().overlay().perTick();
        while (budget-- > 0 && !queue.isEmpty()) {
            Key k = queue.poll();
            World w = Bukkit.getWorld(k.world());
            if (w == null || !w.isChunkLoaded(k.x(), k.z())) continue;
            try {
                process(w.getChunkAt(k.x(), k.z()));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Overlay failed for chunk " + k.x() + "," + k.z() + " in " + w.getName() + ": " + ex);
            }
        }
    }

    private void process(Chunk ch) {
        World w = ch.getWorld();
        Cfg cfg = plugin.cfg();
        Cfg.Overlay o = cfg.overlay();
        Location sp = w.getSpawnLocation();
        long seed = w.getSeed();
        int cx = ch.getX(), cz = ch.getZ();
        boolean[][] mask = new boolean[16][16];
        boolean any = false;
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
                if (RegionNoise.inRegion(seed, (cx << 4) + x, (cz << 4) + z, o, sp.getBlockX(), sp.getBlockZ())) {
                    mask[x][z] = true;
                    any = true;
                }
        if (!any) return;

        Random rnd = new Random(Rand.mix(seed, cx, cz, 5));
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
                if (mask[x][z]) terraform(w, (cx << 4) + x, (cz << 4) + z, cfg, rnd);

        Canvas cv = new Canvas(w, cx, cz, w.getMinHeight(), w.getMaxHeight());
        Surface sf = (x, z) -> liveSurface(w, x, z);
        ChunkDecorator.decorate(cv, sf, (x, z) -> mask[x & 15][z & 15], cfg, plugin.loot(), seed, cx, cz);
        ch.getPersistentDataContainer().set(flag, PersistentDataType.BYTE, (byte) 1);
    }

    private static int liveSurface(World w, int x, int z) {
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Material m = w.getType(x, y, z);
        if (m == Material.WATER || m == Material.LAVA || !m.isSolid()) return Surface.NONE;
        return y;
    }

    private void terraform(World w, int x, int z, Cfg cfg, Random rnd) {
        Cfg.Overlay o = cfg.overlay();
        if (o.clearVeg()) clearFoliage(w, x, z);
        if (!o.replaceSurface()) return;
        int y = liveSurface(w, x, z);
        if (y == Surface.NONE) return;
        Block top = w.getBlockAt(x, y, z);
        if (!o.replaceable().contains(top.getType())) return;
        Material pick = Util.pick(cfg.gen().palette(), cfg.gen().paletteTotal(), rnd);
        top.setType(pick != null ? pick : Material.BLACKSTONE, false);
        for (int d = 1; d <= cfg.gen().subDepth(); d++) {
            Block b = w.getBlockAt(x, y - d, z);
            if (!o.replaceable().contains(b.getType())) break;
            b.setType(cfg.gen().subsurface(), false);
        }
    }

    private static boolean isFoliage(Material m) {
        return Tag.LEAVES.isTagged(m) || Tag.LOGS.isTagged(m) || Tag.FLOWERS.isTagged(m) || Tag.SAPLINGS.isTagged(m)
                || FOLIAGE.contains(m);
    }

    private static void clearFoliage(World w, int x, int z) {
        int y = w.getHighestBlockYAt(x, z);
        for (int i = 0; i < 48 && y > w.getMinHeight(); i++, y--) {
            Block b = w.getBlockAt(x, y, z);
            Material m = b.getType();
            if (m.isAir()) continue;
            if (isFoliage(m)) b.setType(Material.AIR, false);
            else break;
        }
    }
}
