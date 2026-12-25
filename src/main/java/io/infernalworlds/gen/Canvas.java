package io.infernalworlds.gen;

import java.util.Random;
import io.infernalworlds.loot.LootService;
import org.bukkit.Material;
import org.bukkit.RegionAccessor;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;

/**
 * Write-guarded view over a RegionAccessor (a LimitedRegion during generation, or a World for the overlay).
 * Every write is clamped to ONE chunk column range, so decoration can never trigger neighbour chunk loads.
 */
public final class Canvas {
    private final RegionAccessor acc;
    public final int minX, maxX, minZ, maxZ, minY, maxY;

    public Canvas(RegionAccessor acc, int chunkX, int chunkZ, int minY, int maxY) {
        this.acc = acc;
        this.minX = chunkX << 4;
        this.maxX = minX + 15;
        this.minZ = chunkZ << 4;
        this.maxZ = minZ + 15;
        this.minY = minY;
        this.maxY = maxY;
    }

    public boolean in(int x, int y, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ && y >= minY && y < maxY;
    }

    public Material type(int x, int y, int z) {
        return in(x, y, z) ? acc.getType(x, y, z) : Material.BEDROCK;
    }

    public boolean set(int x, int y, int z, Material m) {
        if (!in(x, y, z)) return false;
        acc.setType(x, y, z, m);
        return true;
    }

    public boolean set(int x, int y, int z, BlockData d) {
        if (!in(x, y, z)) return false;
        acc.setBlockData(x, y, z, d);
        return true;
    }

    public void setIfAir(int x, int y, int z, BlockData d) {
        if (type(x, y, z) == Material.AIR) set(x, y, z, d);
    }

    public void box(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, m);
    }

    public void chest(int x, int y, int z, BlockFace face, String lootTable, Random rnd, LootService loot) {
        org.bukkit.block.data.type.Chest data = (org.bukkit.block.data.type.Chest) Material.CHEST.createBlockData();
        data.setFacing(face);
        if (!set(x, y, z, data)) return;
        BlockState st = acc.getBlockState(x, y, z);
        if (st instanceof Container c && lootTable != null && !lootTable.isEmpty()) {
            loot.fill(c.getInventory(), lootTable, rnd);
            st.update(true, false);
        }
    }

    public void facing(int x, int y, int z, Material m, BlockFace face) {
        BlockData d = m.createBlockData();
        if (d instanceof org.bukkit.block.data.Directional dir) dir.setFacing(face);
        set(x, y, z, d);
    }
}
