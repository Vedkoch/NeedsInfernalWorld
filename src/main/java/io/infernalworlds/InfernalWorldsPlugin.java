package io.infernalworlds;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import io.infernalworlds.command.InfernalCommands;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.config.Settings;
import io.infernalworlds.effects.EffectsTask;
import io.infernalworlds.gen.InfernalChunkGenerator;
import io.infernalworlds.listeners.PlayerListener;
import io.infernalworlds.listeners.ResourceListener;
import io.infernalworlds.loot.LootService;
import io.infernalworlds.mobs.MobListener;
import io.infernalworlds.world.BiomeAccess;
import io.infernalworlds.world.OverlayService;
import io.infernalworlds.world.RegionService;
import io.infernalworlds.world.WorldRules;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

public final class InfernalWorldsPlugin extends JavaPlugin {
    private Settings settings;
    private WorldRules rules;
    private BiomeAccess biomes;
    private RegionService regions;
    private LootService loot;
    private OverlayService overlay;
    private EffectsTask effects;
    private InfernalChunkGenerator generator;

    @Override
    public void onEnable() {
        settings = new Settings(this);
        settings.load();
        rules = new WorldRules(this);
        biomes = new BiomeAccess(this);
        loot = new LootService(this);
        overlay = new OverlayService(this);
        regions = new RegionService(this);
        effects = new EffectsTask(this);

        getServer().getPluginManager().addPermission(new Permission("infernalworlds.admin", "Use /infernal", PermissionDefault.OP));
        getServer().getPluginManager().addPermission(new Permission("infernalworlds.bypass", "Ignore volcanic hazards and effects", PermissionDefault.FALSE));

        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        getServer().getPluginManager().registerEvents(new MobListener(this), this);
        getServer().getPluginManager().registerEvents(new ResourceListener(this), this);

        getServer().getScheduler().runTaskTimer(this, effects, 40L, EffectsTask.RATE);
        getServer().getScheduler().runTaskTimer(this, overlay::tick, 40L, 1L);

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> InfernalCommands.register(this, event.registrar()));

        // Recreate generator worlds made with /infernal createworld (after startup worlds are loaded).
        getServer().getScheduler().runTask(this, () -> {
            for (String name : storedWorlds()) if (Bukkit.getWorld(name) == null) createInfernalWorld(name);
            getLogger().info("Biome status: " + biomes.describe());
        });
    }

    public Settings settings() { return settings; }
    public Cfg cfg() { return settings.cfg(); }
    public WorldRules rules() { return rules; }
    public BiomeAccess biomes() { return biomes; }
    public RegionService regions() { return regions; }
    public LootService loot() { return loot; }
    public OverlayService overlay() { return overlay; }
    public EffectsTask effects() { return effects; }

    public synchronized InfernalChunkGenerator generator() {
        if (generator == null) generator = new InfernalChunkGenerator(this);
        return generator;
    }

    /** Used by bukkit.yml: worlds: <name>: generator: InfernalWorlds */
    @Override
    public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return generator();
    }

    public void reloadAll() {
        settings.load();
        rules.reload();
        biomes.reset();
        generator().clearCache();
    }

    public World createInfernalWorld(String name) {
        WorldCreator wc = new WorldCreator(name);
        wc.environment(World.Environment.NORMAL);
        wc.generator(generator());
        return wc.createWorld();
    }

    // ---- tiny persistence for worlds created by /infernal createworld ----
    private File worldsFile() {
        return new File(getDataFolder(), "worlds.yml");
    }

    private List<String> storedWorlds() {
        return YamlConfiguration.loadConfiguration(worldsFile()).getStringList("infernal-worlds");
    }

    public void rememberWorld(String name) {
        List<String> list = new ArrayList<>(storedWorlds());
        if (list.contains(name)) return;
        list.add(name);
        YamlConfiguration y = new YamlConfiguration();
        y.set("infernal-worlds", list);
        try {
            y.save(worldsFile());
        } catch (IOException e) {
            getLogger().warning("Could not save worlds.yml: " + e.getMessage());
        }
    }
}
