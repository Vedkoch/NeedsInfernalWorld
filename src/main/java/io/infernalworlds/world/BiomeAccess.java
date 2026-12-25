package io.infernalworlds.world;

import io.infernalworlds.InfernalWorldsPlugin;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Biome;

/**
 * Resolves the REGISTERED custom biome (from the bundled datapack). Resolution is lazy and retried, because
 * datapack registries are not available while STARTUP plugins are still enabling.
 * If the server does not know the biome, the configured vanilla fallback is used and we say so honestly.
 */
public final class BiomeAccess {
    private final InfernalWorldsPlugin plugin;
    private Registry<Biome> registry;
    private NamespacedKey customKey;
    private Biome custom;
    private Biome fallback;
    private boolean resolved;

    public BiomeAccess(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void reset() {
        resolved = false;
        custom = null;
        fallback = null;
    }

    private synchronized void ensure() {
        if (resolved) return;
        try {
            registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME);
            customKey = NamespacedKey.fromString(plugin.cfg().biomeKey());
            custom = customKey == null ? null : registry.get(customKey);
            NamespacedKey fb = NamespacedKey.fromString(plugin.cfg().fallbackBiome().contains(":")
                    ? plugin.cfg().fallbackBiome() : "minecraft:" + plugin.cfg().fallbackBiome());
            fallback = fb == null ? null : registry.get(fb);
            if (fallback == null) fallback = registry.get(NamespacedKey.minecraft("basalt_deltas"));
            resolved = true;
            if (custom == null) {
                plugin.getLogger().warning("Custom biome '" + plugin.cfg().biomeKey()
                        + "' is NOT registered on this server. Generator worlds use FALLBACK vanilla biome '"
                        + fallback.getKey() + "' (simulated). Check datapack loading / biome JSON format.");
            } else {
                plugin.getLogger().info("Registered custom biome active: " + customKey);
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Biome registry not ready yet: " + t.getMessage());
        }
    }

    /** True only if the server really has the custom biome in its registry. */
    public boolean registered() {
        ensure();
        return custom != null;
    }

    public Biome generatorBiome() {
        ensure();
        return custom != null ? custom : fallback;
    }

    public boolean isInfernalBiome(World w, int x, int y, int z) {
        if (!registered()) return false;
        Biome b = w.getBiome(x, y, z);
        return customKey.equals(registry.getKey(b));
    }

    public String describe() {
        ensure();
        if (!resolved) return "unresolved (registry not ready)";
        return custom != null ? "REGISTERED custom biome " + customKey
                : "FALLBACK vanilla biome " + (fallback == null ? "?" : fallback.getKey()) + " (custom biome not registered)";
    }
}
