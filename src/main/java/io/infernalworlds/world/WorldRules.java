package io.infernalworlds.world;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.gen.InfernalChunkGenerator;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;

/** Configurable world restrictions (config.yml -> worlds.*). */
public final class WorldRules {
    private final InfernalWorldsPlugin plugin;
    private volatile boolean whitelist;
    private volatile Set<String> listed = Set.of();
    private volatile Set<String> environments = Set.of();
    private volatile Set<String> overlayWorlds = Set.of();

    public WorldRules(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        YamlConfiguration c = plugin.settings().config;
        whitelist = "WHITELIST".equalsIgnoreCase(c.getString("worlds.mode", "BLACKLIST"));
        listed = lower(c.getStringList("worlds.list"));
        environments = upper(c.getStringList("worlds.allowed-environments"));
        overlayWorlds = lower(c.getStringList("worlds.overlay-worlds"));
    }

    private static Set<String> lower(Iterable<String> in) {
        Set<String> s = new HashSet<>();
        for (String x : in) s.add(x.toLowerCase(Locale.ROOT));
        return s;
    }

    private static Set<String> upper(Iterable<String> in) {
        Set<String> s = new HashSet<>();
        for (String x : in) s.add(x.toUpperCase(Locale.ROOT));
        return s;
    }

    public boolean allows(World w) {
        boolean inList = listed.contains(w.getName().toLowerCase(Locale.ROOT));
        if (whitelist ? !inList : inList) return false;
        return environments.isEmpty() || environments.contains(w.getEnvironment().name());
    }

    public boolean isGeneratorWorld(World w) {
        return w.getGenerator() instanceof InfernalChunkGenerator;
    }

    /** Existing (non-generator) world that receives SIMULATED volcanic regions. */
    public boolean isOverlayWorld(World w) {
        return !isGeneratorWorld(w) && overlayWorlds.contains(w.getName().toLowerCase(Locale.ROOT)) && allows(w);
    }
}
