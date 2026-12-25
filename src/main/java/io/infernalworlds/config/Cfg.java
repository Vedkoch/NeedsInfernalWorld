package io.infernalworlds.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import io.infernalworlds.util.Util;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.potion.PotionEffectType;

/**
 * Immutable snapshot of every YAML file. Built once per (re)load so hot paths and async chunk generation
 * never touch the live YamlConfiguration objects.
 */
public final class Cfg {

    // ---------- records ----------
    public record Weighted<T>(T value, double weight) {}

    public record Gen(int baseHeight, int lavaSea, double hillAmp, double hillScale, double detailAmp, double detailScale,
                      boolean volcanoes, int cell, double vChance, double rMin, double rMax, double hMin, double hMax,
                      double craterFrac, double craterDepth, double lavaOff,
                      List<Weighted<Material>> palette, double paletteTotal, double patchScale,
                      Material subsurface, int subDepth, Material stone, Material stoneAlt, Material deep, int deepBelow,
                      boolean caves, int caveMinY, int caveBuffer, int caveLava,
                      double tunScaleXZ, double tunScaleY, double tunThr, double cavScale, double cavThr, int cavMaxY) {}

    public record Overlay(boolean replaceSurface, boolean clearVeg, double regionSize, double threshold, int spawnProtect,
                          int perTick, boolean transformedOnly, Set<Material> replaceable) {}

    public record OreDef(String id, boolean enabled, Material material, Set<Material> replace, int minY, int maxY,
                         int attempts, double chance, int size) {}

    public record VegDef(String id, boolean enabled, String shape, BlockData data, BlockData top, int minH, int maxH,
                         int attempts, double chance) {}

    public record PoolCfg(boolean enabled, int attempts, double chance, int rMin, int rMax, int maxSlope) {}

    public record ChamberCfg(boolean enabled, int attempts, double chance, int rMin, int rMax, int minY, int maxY,
                             Set<Material> replace) {}

    public record StructDef(String id, String type, boolean enabled, int spacing, int separation, double chance,
                            long salt, int maxSlope, String loot) {}

    public record LootEntry(Material material, double weight, int min, int max, String name, List<String> lore,
                            Map<String, Integer> enchants, String uniqueId) {}

    public record LootTable(int minRolls, int maxRolls, List<LootEntry> entries, double total) {}

    public record MobDef(String id, EntityType type, double weight, String name, double health, double speedMult,
                         int size, boolean fireImmune, String drops, Map<String, Material> equipment) {}

    public record MobCfg(boolean enabled, double chance, int maxPerChunk, Set<SpawnReason> reasons,
                         Set<EntityType> replaceable, List<MobDef> mobs, double total, List<Weighted<MobDef>> weighted) {}

    public record DiscoveryDef(String id, Set<Material> blocks, double chance, double fortuneBonus, int minY, int maxY,
                               String loot) {}

    public record EffectDef(PotionEffectType type, int amplifier) {}

    public record ZoneDef(String id, String world, double x, double z, double radius, int minY, int maxY,
                          double heatMult, boolean requiresVolcanic, List<EffectDef> effects) {}

    public record HeatCfg(boolean enabled, int interval, double base, boolean lethal, double minHealth, boolean setFire,
                          Set<GameMode> modes, boolean fireResImmune, boolean waterImmune, double fpPerLevel,
                          double maxReduction, Map<String, Double> sourceMult, boolean lavaProx, int lavaRadius,
                          double lavaBonus, int depthBelow, double depthPer10, double depthMax, int warnCooldown) {}

    public record AshCfg(boolean enabled, int cdMin, int cdMax, int durMin, int durMax, double chance,
                         boolean openSky, List<EffectDef> effects) {}

    public record PartDef(Particle particle, int count, double radius, double height, double speed) {}

    public record PartCfg(boolean enabled, double minTps, int maxPerSecond, PartDef ambient, PartDef ashfall,
                          PartDef embers, PartDef haze) {}

    public record EruptCfg(boolean enabled, int intMin, int intMax, int distMin, int distMax, int notifyRadius,
                           int columnHeight, int bursts, String sound, float volume, float pitch) {}

    public record SoundDef(String key, float volume, float pitch, double weight) {}

    public record SoundCfg(boolean enabled, int intMin, int intMax, List<Weighted<SoundDef>> sounds, double total) {}

    // ---------- fields ----------
    private final Gen gen;
    private final Overlay overlay;
    private final List<OreDef> ores;
    private final List<VegDef> veg;
    private final PoolCfg pools;
    private final ChamberCfg chambers;
    private final List<StructDef> structures;
    private final Map<String, LootTable> loot;
    private final MobCfg mobs;
    private final List<DiscoveryDef> discoveries;
    private final HeatCfg heat;
    private final boolean zonesEnabled;
    private final List<ZoneDef> zones;
    private final AshCfg ash;
    private final PartCfg particles;
    private final EruptCfg erupt;
    private final SoundCfg sounds;
    private final String biomeKey;
    private final String fallbackBiome;
    private final boolean debug;

    public Cfg(Settings s) {
        YamlConfiguration gy = s.generation, by = s.biome, ry = s.resources, ey = s.effects, sy = s.structures;
        this.debug = s.config.getBoolean("debug", false);
        this.biomeKey = by.getString("biome.key", "infernalworlds:volcanic_wasteland");
        this.fallbackBiome = by.getString("biome.fallback-vanilla-biome", "basalt_deltas");

        // ----- generation -----
        List<Weighted<Material>> palette = new ArrayList<>();
        double ptotal = 0;
        ConfigurationSection ps = gy.getConfigurationSection("surface.palette");
        if (ps != null) {
            for (String k : ps.getKeys(false)) {
                Material m = Material.matchMaterial(k);
                double w = ps.getDouble(k, 1);
                if (m != null && w > 0) {
                    palette.add(new Weighted<>(m, w));
                    ptotal += w;
                }
            }
        }
        if (palette.isEmpty()) {
            palette.add(new Weighted<>(Material.BLACKSTONE, 1));
            ptotal = 1;
        }
        this.gen = new Gen(
                gy.getInt("terrain.base-height", 72), gy.getInt("terrain.lava-sea-level", 62),
                gy.getDouble("terrain.hill-amplitude", 14), Math.max(8, gy.getDouble("terrain.hill-scale", 180)),
                gy.getDouble("terrain.detail-amplitude", 3), Math.max(4, gy.getDouble("terrain.detail-scale", 26)),
                gy.getBoolean("volcanoes.enabled", true), Math.max(64, gy.getInt("volcanoes.cell-size", 320)),
                gy.getDouble("volcanoes.chance", 0.65),
                gy.getDouble("volcanoes.radius.min", 70), gy.getDouble("volcanoes.radius.max", 130),
                gy.getDouble("volcanoes.height.min", 50), gy.getDouble("volcanoes.height.max", 110),
                Math.min(0.5, gy.getDouble("volcanoes.crater-radius-fraction", 0.16)),
                gy.getDouble("volcanoes.crater-depth", 14), gy.getDouble("volcanoes.crater-lava-offset", 0.45),
                palette, ptotal, Math.max(2, gy.getDouble("surface.patch-scale", 12)),
                Util.material(gy.getString("surface.subsurface"), Material.BASALT), gy.getInt("surface.subsurface-depth", 3),
                Util.material(gy.getString("surface.stone"), Material.BLACKSTONE),
                Util.material(gy.getString("surface.stone-alt"), Material.BASALT),
                Util.material(gy.getString("surface.deep"), Material.DEEPSLATE), gy.getInt("surface.deep-below-y", 0),
                gy.getBoolean("caves.enabled", true), gy.getInt("caves.min-y", -40), gy.getInt("caves.surface-buffer", 8),
                gy.getInt("caves.lava-level", -20),
                Math.max(4, gy.getDouble("caves.tunnels.scale-xz", 40)), Math.max(4, gy.getDouble("caves.tunnels.scale-y", 24)),
                gy.getDouble("caves.tunnels.threshold", 0.075),
                Math.max(8, gy.getDouble("caves.caverns.scale", 70)), gy.getDouble("caves.caverns.threshold", 0.55),
                gy.getInt("caves.caverns.max-y", 30));

        this.overlay = new Overlay(
                gy.getBoolean("overlay.replace-surface", true), gy.getBoolean("overlay.clear-vegetation", true),
                Math.max(64, gy.getDouble("overlay.region-size", 900)), gy.getDouble("overlay.threshold", 0.15),
                gy.getInt("overlay.spawn-protection-radius", 160), Math.max(1, gy.getInt("overlay.max-chunks-per-tick", 2)),
                gy.getBoolean("overlay.effects-only-in-transformed-chunks", true),
                Util.materials(gy.getStringList("overlay.replaceable-surface")));

        this.pools = new PoolCfg(gy.getBoolean("lava-pools.enabled", true), gy.getInt("lava-pools.attempts-per-chunk", 1),
                gy.getDouble("lava-pools.chance", 0.35), Math.max(1, gy.getInt("lava-pools.radius.min", 2)),
                Math.min(5, gy.getInt("lava-pools.radius.max", 4)), gy.getInt("lava-pools.max-slope", 4));

        this.chambers = new ChamberCfg(gy.getBoolean("magma-chambers.enabled", true),
                gy.getInt("magma-chambers.attempts-per-chunk", 1), gy.getDouble("magma-chambers.chance", 0.3),
                Math.max(2, gy.getInt("magma-chambers.radius.min", 3)), Math.min(5, gy.getInt("magma-chambers.radius.max", 4)),
                gy.getInt("magma-chambers.y.min", -30), gy.getInt("magma-chambers.y.max", 40),
                Util.materials(gy.getStringList("magma-chambers.replace")));

        // ----- ores -----
        Set<Material> defReplace = Util.materials(ry.getStringList("default-replace"));
        List<OreDef> oreList = new ArrayList<>();
        ConfigurationSection os = ry.getConfigurationSection("ores");
        if (os != null) {
            for (String id : os.getKeys(false)) {
                ConfigurationSection o = os.getConfigurationSection(id);
                Material m = o == null ? null : Material.matchMaterial(o.getString("material", ""));
                if (o == null || m == null) continue;
                Set<Material> rep = o.contains("replace") ? Util.materials(o.getStringList("replace")) : defReplace;
                oreList.add(new OreDef(id, o.getBoolean("enabled", true), m, rep, o.getInt("min-y", -50), o.getInt("max-y", 60),
                        o.getInt("attempts", 1), o.getDouble("chance", 1), Math.max(1, o.getInt("size", 6))));
            }
        }
        this.ores = List.copyOf(oreList);

        // ----- discoveries -----
        List<DiscoveryDef> disc = new ArrayList<>();
        ConfigurationSection ds = ry.getConfigurationSection("discoveries");
        if (ds != null) {
            for (String id : ds.getKeys(false)) {
                ConfigurationSection d = ds.getConfigurationSection(id);
                if (d == null) continue;
                disc.add(new DiscoveryDef(id, Util.materials(d.getStringList("blocks")), d.getDouble("chance", 0.01),
                        d.getDouble("fortune-bonus", 0.3), d.getInt("min-y", -64), d.getInt("max-y", 320), d.getString("loot", "")));
            }
        }
        this.discoveries = List.copyOf(disc);

        // ----- loot -----
        Map<String, LootTable> lt = new HashMap<>();
        ConfigurationSection ls = ry.getConfigurationSection("loot-tables");
        if (ls != null) {
            for (String id : ls.getKeys(false)) {
                ConfigurationSection t = ls.getConfigurationSection(id);
                if (t == null) continue;
                List<LootEntry> entries = new ArrayList<>();
                double total = 0;
                ConfigurationSection es = t.getConfigurationSection("entries");
                if (es != null) {
                    for (String eid : es.getKeys(false)) {
                        ConfigurationSection e = es.getConfigurationSection(eid);
                        Material m = e == null ? null : Material.matchMaterial(e.getString("material", ""));
                        if (e == null || m == null) continue;
                        Map<String, Integer> ench = new LinkedHashMap<>();
                        ConfigurationSection cs = e.getConfigurationSection("enchants");
                        if (cs != null) for (String ek : cs.getKeys(false)) if (cs.getInt(ek) > 0) ench.put(ek, cs.getInt(ek));
                        double w = Math.max(0.0001, e.getDouble("weight", 1));
                        entries.add(new LootEntry(m, w, e.getInt("min", 1), e.getInt("max", e.getInt("min", 1)),
                                e.getString("name"), e.getStringList("lore"), ench, e.getString("unique-id")));
                        total += w;
                    }
                }
                lt.put(id, new LootTable(t.getInt("rolls.min", 1), t.getInt("rolls.max", 1), List.copyOf(entries), total));
            }
        }
        this.loot = Map.copyOf(lt);

        // ----- structures -----
        List<StructDef> sl = new ArrayList<>();
        ConfigurationSection ss = sy.getConfigurationSection("structures");
        if (ss != null) {
            for (String id : ss.getKeys(false)) {
                ConfigurationSection c = ss.getConfigurationSection(id);
                if (c == null) continue;
                int spacing = Math.max(3, c.getInt("spacing", 16));
                int sep = Math.max(0, Math.min(spacing - 1, c.getInt("separation", 6)));
                sl.add(new StructDef(id, c.getString("type", "SPIRE").toUpperCase(Locale.ROOT), c.getBoolean("enabled", true),
                        spacing, sep, c.getDouble("chance", 1), c.getLong("salt", id.hashCode()), c.getInt("max-slope", 5),
                        c.getString("loot", "")));
            }
        }
        this.structures = List.copyOf(sl);

        // ----- vegetation -----
        List<VegDef> vl = new ArrayList<>();
        ConfigurationSection vs = by.getConfigurationSection("vegetation");
        if (vs != null) {
            for (String id : vs.getKeys(false)) {
                ConfigurationSection v = vs.getConfigurationSection(id);
                if (v == null) continue;
                BlockData d = Util.blockData(v.getString("data"), null);
                if (d == null) continue;
                BlockData top = Util.blockData(v.getString("top"), d);
                vl.add(new VegDef(id, v.getBoolean("enabled", true), v.getString("shape", "SINGLE").toUpperCase(Locale.ROOT), d, top,
                        v.getInt("height.min", 1), v.getInt("height.max", 1), v.getInt("attempts", 1), v.getDouble("chance", 0.5)));
            }
        }
        this.veg = List.copyOf(vl);

        // ----- mobs -----
        ConfigurationSection ms = by.getConfigurationSection("mob-spawning");
        List<MobDef> mobList = new ArrayList<>();
        List<Weighted<MobDef>> weighted = new ArrayList<>();
        double mtotal = 0;
        Set<SpawnReason> reasons = EnumSet.noneOf(SpawnReason.class);
        Set<EntityType> replaceable = EnumSet.noneOf(EntityType.class);
        boolean menabled = false;
        double mchance = 0;
        int mcap = 5;
        if (ms != null) {
            menabled = ms.getBoolean("enabled", true);
            mchance = ms.getDouble("replace-chance", 0.4);
            mcap = ms.getInt("max-custom-per-chunk", 5);
            for (String r : ms.getStringList("reasons")) {
                try { reasons.add(SpawnReason.valueOf(r.toUpperCase(Locale.ROOT))); } catch (IllegalArgumentException ignored) { }
            }
            for (String r : ms.getStringList("replaceable-types")) {
                try { replaceable.add(EntityType.valueOf(r.toUpperCase(Locale.ROOT))); } catch (IllegalArgumentException ignored) { }
            }
            ConfigurationSection mm = ms.getConfigurationSection("mobs");
            if (mm != null) {
                for (String id : mm.getKeys(false)) {
                    ConfigurationSection m = mm.getConfigurationSection(id);
                    if (m == null) continue;
                    EntityType type;
                    try { type = EntityType.valueOf(m.getString("type", "ZOMBIE").toUpperCase(Locale.ROOT)); }
                    catch (IllegalArgumentException e) { continue; }
                    Map<String, Material> eq = new HashMap<>();
                    ConfigurationSection eqs = m.getConfigurationSection("equipment");
                    if (eqs != null) for (String slot : eqs.getKeys(false)) {
                        Material em = Material.matchMaterial(eqs.getString(slot, ""));
                        if (em != null) eq.put(slot.toLowerCase(Locale.ROOT), em);
                    }
                    MobDef def = new MobDef(id, type, Math.max(0.0001, m.getDouble("weight", 1)), m.getString("name"),
                            m.getDouble("health", -1), m.getDouble("speed-multiplier", 1.0), m.getInt("size", 0),
                            m.getBoolean("fire-immune", false), m.getString("drops"), Map.copyOf(eq));
                    mobList.add(def);
                    weighted.add(new Weighted<>(def, def.weight()));
                    mtotal += def.weight();
                }
            }
        }
        this.mobs = new MobCfg(menabled, mchance, mcap, reasons, replaceable, List.copyOf(mobList), mtotal, List.copyOf(weighted));

        // ----- heat -----
        Set<GameMode> modes = EnumSet.noneOf(GameMode.class);
        for (String g : ey.getStringList("heat.game-modes")) {
            try { modes.add(GameMode.valueOf(g.toUpperCase(Locale.ROOT))); } catch (IllegalArgumentException ignored) { }
        }
        Map<String, Double> srcMult = new HashMap<>();
        ConfigurationSection sm = ey.getConfigurationSection("heat.source-multiplier");
        if (sm != null) for (String k : sm.getKeys(false)) srcMult.put(k.toUpperCase(Locale.ROOT), sm.getDouble(k, 1));
        this.heat = new HeatCfg(ey.getBoolean("heat.enabled", true), Math.max(10, ey.getInt("heat.interval-ticks", 40)),
                ey.getDouble("heat.base-damage", 1), ey.getBoolean("heat.lethal", true), ey.getDouble("heat.min-health", 2),
                ey.getBoolean("heat.set-on-fire", false), modes, ey.getBoolean("heat.fire-resistance-immune", true),
                ey.getBoolean("heat.water-immune", true), ey.getDouble("heat.fire-protection-reduction-per-level", 0.08),
                ey.getDouble("heat.max-reduction", 0.6), Map.copyOf(srcMult), ey.getBoolean("heat.lava-proximity.enabled", true),
                Math.min(6, ey.getInt("heat.lava-proximity.radius", 3)), ey.getDouble("heat.lava-proximity.bonus-damage", 1),
                ey.getInt("heat.depth.below-y", 20), ey.getDouble("heat.depth.extra-per-10-blocks", 0.15),
                ey.getDouble("heat.depth.max-multiplier", 3), ey.getInt("heat.warning-cooldown-ticks", 200));

        // ----- zones -----
        this.zonesEnabled = ey.getBoolean("hazard-zones.enabled", true);
        List<ZoneDef> zl = new ArrayList<>();
        ConfigurationSection zs = ey.getConfigurationSection("hazard-zones.zones");
        if (zs != null) {
            for (String id : zs.getKeys(false)) {
                ConfigurationSection z = zs.getConfigurationSection(id);
                if (z == null || !z.getBoolean("enabled", true)) continue;
                zl.add(new ZoneDef(id, z.getString("world", ""), z.getDouble("x"), z.getDouble("z"), z.getDouble("radius", 50),
                        z.getInt("min-y", -64), z.getInt("max-y", 320), z.getDouble("heat-multiplier", 1),
                        z.getBoolean("requires-volcanic-area", false), parseEffects(z.getMapList("effects"))));
            }
        }
        this.zones = List.copyOf(zl);

        // ----- ashfall -----
        this.ash = new AshCfg(ey.getBoolean("ashfall.enabled", true), ey.getInt("ashfall.cooldown-seconds.min", 240),
                ey.getInt("ashfall.cooldown-seconds.max", 720), ey.getInt("ashfall.duration-seconds.min", 60),
                ey.getInt("ashfall.duration-seconds.max", 180), ey.getDouble("ashfall.chance", 0.6),
                ey.getBoolean("ashfall.requires-open-sky", true), parseEffects(ey.getMapList("ashfall.effects")));

        // ----- particles -----
        this.particles = new PartCfg(ey.getBoolean("particles.enabled", true), ey.getDouble("particles.min-tps", 17.5),
                Math.max(1, ey.getInt("particles.max-per-second-per-player", 90)),
                part(ey, "particles.ambient", Particle.ASH, 8, 10, 5, 0),
                part(ey, "particles.ashfall", Particle.WHITE_ASH, 28, 12, 8, 0),
                part(ey, "particles.embers", Particle.SMALL_FLAME, 2, 8, 3, 0.01),
                part(ey, "particles.heat-haze", Particle.SMOKE, 5, 1, 1, 0.02));

        // ----- eruptions -----
        this.erupt = new EruptCfg(ey.getBoolean("eruptions.enabled", true), ey.getInt("eruptions.interval-seconds.min", 300),
                ey.getInt("eruptions.interval-seconds.max", 900), ey.getInt("eruptions.distance.min", 50),
                ey.getInt("eruptions.distance.max", 120), ey.getInt("eruptions.notify-radius", 180),
                ey.getInt("eruptions.column-height", 18), Math.min(16, ey.getInt("eruptions.particle-bursts", 8)),
                ey.getString("eruptions.sound", "entity.generic.explode"), (float) ey.getDouble("eruptions.sound-volume", 2),
                (float) ey.getDouble("eruptions.sound-pitch", 0.5));

        // ----- ambient sounds -----
        List<Weighted<SoundDef>> sdl = new ArrayList<>();
        double stotal = 0;
        for (Map<?, ?> m : ey.getMapList("ambient-sounds.sounds")) {
            Object key = m.get("sound");
            if (key == null) continue;
            double w = num(m.get("weight"), 1);
            sdl.add(new Weighted<>(new SoundDef(key.toString(), (float) num(m.get("volume"), 1), (float) num(m.get("pitch"), 1), w), w));
            stotal += w;
        }
        this.sounds = new SoundCfg(ey.getBoolean("ambient-sounds.enabled", true), ey.getInt("ambient-sounds.interval-ticks.min", 200),
                ey.getInt("ambient-sounds.interval-ticks.max", 700), List.copyOf(sdl), stotal);
    }

    public Gen gen() { return gen; }
    public Overlay overlay() { return overlay; }
    public List<OreDef> ores() { return ores; }
    public List<VegDef> veg() { return veg; }
    public PoolCfg pools() { return pools; }
    public ChamberCfg chambers() { return chambers; }
    public List<StructDef> structures() { return structures; }
    public Map<String, LootTable> loot() { return loot; }
    public MobCfg mobs() { return mobs; }
    public List<DiscoveryDef> discoveries() { return discoveries; }
    public HeatCfg heat() { return heat; }
    public boolean zonesEnabled() { return zonesEnabled; }
    public List<ZoneDef> zones() { return zones; }
    public AshCfg ash() { return ash; }
    public PartCfg particles() { return particles; }
    public EruptCfg erupt() { return erupt; }
    public SoundCfg sounds() { return sounds; }
    public String biomeKey() { return biomeKey; }
    public String fallbackBiome() { return fallbackBiome; }
    public boolean debug() { return debug; }

    private static PartDef part(YamlConfiguration y, String path, Particle def, int count, double radius, double height, double speed) {
        return new PartDef(Util.particle(y.getString(path + ".particle"), def), y.getInt(path + ".count", count),
                y.getDouble(path + ".radius", radius), y.getDouble(path + ".height", height), y.getDouble(path + ".speed", speed));
    }

    private static List<EffectDef> parseEffects(List<Map<?, ?>> raw) {
        List<EffectDef> out = new ArrayList<>();
        for (Map<?, ?> m : raw) {
            Object t = m.get("type");
            if (t == null) continue;
            PotionEffectType type = Util.effect(t.toString());
            if (type != null) out.add(new EffectDef(type, (int) num(m.get("amplifier"), 0)));
        }
        return Collections.unmodifiableList(out);
    }

    private static double num(Object o, double def) {
        return o instanceof Number n ? n.doubleValue() : def;
    }
}
