package io.infernalworlds.effects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.util.Util;
import io.infernalworlds.world.RegionService.Source;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * ONE repeating task drives all atmosphere and hazards (no per-entity tasks, no spawned entities).
 * Particles are packets sent per player, capped per second and paused when TPS is low.
 */
public final class EffectsTask implements Runnable {
    public static final int RATE = 10;

    private static final class PS {
        Source src = Source.NONE;
        long nextSound, nextHeat, lastWarn = -100000;
    }

    private static final class Ash {
        boolean active;
        long until, next;
    }

    private final InfernalWorldsPlugin plugin;
    private final Random rnd = new Random();
    private final Map<UUID, PS> states = new HashMap<>();
    private final Map<UUID, Ash> ash = new HashMap<>();
    private final Map<UUID, Long> nextEruption = new HashMap<>();
    private long tick;

    public EffectsTask(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
    }

    public void forget(UUID player) {
        states.remove(player);
    }

    public boolean ashActive(World w) {
        Ash a = ash.get(w.getUID());
        return a != null && a.active;
    }

    public void setAshfall(World w, boolean on) {
        Ash a = ash.computeIfAbsent(w.getUID(), k -> new Ash());
        if (on) {
            a.active = true;
            a.until = tick + 20L * Util.between(rnd, plugin.cfg().ash().durMin(), plugin.cfg().ash().durMax());
            notifyWorld(w, "ashfall-start");
        } else {
            a.active = false;
            a.next = tick + 20L * Util.between(rnd, plugin.cfg().ash().cdMin(), plugin.cfg().ash().cdMax());
            notifyWorld(w, "ashfall-end");
        }
    }

    @Override
    public void run() {
        tick += RATE;
        Cfg cfg = plugin.cfg();
        boolean lag = Bukkit.getTPS()[0] < cfg.particles().minTps();
        Set<UUID> worlds = new HashSet<>();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission("infernalworlds.bypass")) continue;
            World w = p.getWorld();
            Location l = p.getLocation();
            PS st = states.computeIfAbsent(p.getUniqueId(), k -> new PS());
            Source src = plugin.regions().classify(w, l.getBlockX(), l.getBlockY(), l.getBlockZ());
            Cfg.ZoneDef zone = cfg.zonesEnabled() ? findZone(cfg, w, l, src) : null;
            transition(p, st, src);
            if (src == Source.NONE && zone == null) continue;

            if (src != Source.NONE) {
                worlds.add(w.getUID());
                boolean ashing = ashActive(w) && (!cfg.ash().openSky() || exposed(w, l));
                if (!lag) particles(p, l, ashing);
                if (ashing) for (Cfg.EffectDef e : cfg.ash().effects()) applyEffect(p, e);
                sound(p, st, l);
            }
            if (zone != null) for (Cfg.EffectDef e : zone.effects()) applyEffect(p, e);
            heat(p, st, l, src, zone, lag);
        }

        updateAshfall(worlds);
        eruptions(worlds);
        states.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
    }

    // ---------- area transitions ----------
    private void transition(Player p, PS st, Source src) {
        if (src == st.src) return;
        Source old = st.src;
        st.src = src;
        if (old == Source.NONE) {
            st.nextHeat = tick + plugin.cfg().heat().interval();
            st.nextSound = tick + Util.between(rnd, plugin.cfg().sounds().intMin(), plugin.cfg().sounds().intMax());
            p.showTitle(Title.title(plugin.settings().msg("enter-title"), plugin.settings().msg("enter-subtitle")));
            p.sendActionBar(plugin.settings().msg("enter-actionbar", "source", pretty(src)));
        } else if (src == Source.NONE) {
            p.sendActionBar(plugin.settings().msg("leave-actionbar"));
        }
    }

    public static String pretty(Source s) {
        return switch (s) {
            case REGISTERED_BIOME -> "registered biome";
            case GENERATOR_WORLD -> "generator world";
            case SIMULATED_REGION -> "simulated region";
            case NONE -> "none";
        };
    }

    private static boolean exposed(World w, Location l) {
        return l.getBlockY() >= w.getHighestBlockYAt(l);
    }

    private Cfg.ZoneDef findZone(Cfg cfg, World w, Location l, Source src) {
        for (Cfg.ZoneDef z : cfg.zones()) {
            if (!z.world().equalsIgnoreCase(w.getName())) continue;
            if (z.requiresVolcanic() && src == Source.NONE) continue;
            if (l.getBlockY() < z.minY() || l.getBlockY() > z.maxY()) continue;
            double dx = l.getX() - z.x(), dz = l.getZ() - z.z();
            if (dx * dx + dz * dz <= z.radius() * z.radius()) return z;
        }
        return null;
    }

    private void applyEffect(Player p, Cfg.EffectDef e) {
        p.addPotionEffect(new PotionEffect(e.type(), RATE * 3, e.amplifier(), true, false, false));
    }

    // ---------- particles & sound ----------
    private void particles(Player p, Location l, boolean ashing) {
        Cfg.PartCfg pc = plugin.cfg().particles();
        if (!pc.enabled()) return;
        double budget = pc.maxPerSecond() * (RATE / 20.0);
        budget -= emit(p, l, ashing ? pc.ashfall() : pc.ambient(), budget);
        emit(p, l, pc.embers(), budget);
    }

    private double emit(Player p, Location l, Cfg.PartDef d, double budget) {
        int c = (int) Math.min(d.count(), budget);
        if (c <= 0) return 0;
        try {
            p.spawnParticle(d.particle(), l.getX(), l.getY() + d.height() * 0.5, l.getZ(), c,
                    d.radius(), d.height(), d.radius(), d.speed());
        } catch (IllegalArgumentException ex) {
            return 0;   // particle type needs extra data; ignore misconfiguration
        }
        return c;
    }

    private void sound(Player p, PS st, Location l) {
        Cfg.SoundCfg sc = plugin.cfg().sounds();
        if (!sc.enabled() || sc.sounds().isEmpty() || tick < st.nextSound) return;
        st.nextSound = tick + Util.between(rnd, sc.intMin(), sc.intMax());
        Cfg.SoundDef s = Util.pick(sc.sounds(), sc.total(), rnd);
        if (s == null) return;
        Location at = l.clone().add(rnd.nextInt(17) - 8, rnd.nextInt(5) - 2, rnd.nextInt(17) - 8);
        p.playSound(at, s.key(), SoundCategory.AMBIENT, s.volume(), s.pitch());
    }

    // ---------- heat ----------
    private void heat(Player p, PS st, Location l, Source src, Cfg.ZoneDef zone, boolean lag) {
        Cfg.HeatCfg h = plugin.cfg().heat();
        if (!h.enabled() || tick < st.nextHeat || !h.modes().contains(p.getGameMode())) return;
        st.nextHeat = tick + h.interval();
        if (h.fireResImmune() && p.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)) return;
        if (h.waterImmune() && p.isInWater()) return;

        double mult = src == Source.NONE ? 1.0 : h.sourceMult().getOrDefault(src.name(), 1.0);
        if (zone != null) mult *= zone.heatMult();
        double depth = 1.0;
        if (l.getBlockY() < h.depthBelow())
            depth = Math.min(h.depthMax(), 1.0 + (h.depthBelow() - l.getBlockY()) / 10.0 * h.depthPer10());
        double dmg = h.base() * mult * depth;
        if (h.lavaProx() && lavaNear(l, h.lavaRadius())) dmg += h.lavaBonus();

        Enchantment fp = Util.enchant("fire_protection");
        if (fp != null) {
            int levels = 0;
            for (ItemStack a : p.getInventory().getArmorContents()) if (a != null) levels += a.getEnchantmentLevel(fp);
            dmg *= 1.0 - Math.min(h.maxReduction(), levels * h.fpPerLevel());
        }
        if (!h.lethal()) dmg = Math.min(dmg, p.getHealth() - h.minHealth());
        if (dmg <= 0) return;

        p.damage(dmg);
        if (h.setFire()) p.setFireTicks(40);
        if (!lag) {
            Cfg.PartDef hz = plugin.cfg().particles().haze();
            try {
                p.spawnParticle(hz.particle(), l.getX(), l.getY() + 1, l.getZ(), hz.count(), hz.radius() * 0.4, hz.height() * 0.5, hz.radius() * 0.4, hz.speed());
            } catch (IllegalArgumentException ignored) { }
        }
        if (tick - st.lastWarn >= h.warnCooldown()) {
            st.lastWarn = tick;
            p.sendActionBar(plugin.settings().msg("heat-warning"));
        }
    }

    private static boolean lavaNear(Location l, int r) {
        World w = l.getWorld();
        int bx = l.getBlockX(), by = l.getBlockY(), bz = l.getBlockZ();
        for (int dx = -r; dx <= r; dx++)
            for (int dy = -r; dy <= r; dy++)
                for (int dz = -r; dz <= r; dz++) {
                    int y = by + dy;
                    if (y < w.getMinHeight() || y >= w.getMaxHeight()) continue;
                    if (!w.isChunkLoaded((bx + dx) >> 4, (bz + dz) >> 4)) continue;
                    if (w.getType(bx + dx, y, bz + dz) == Material.LAVA) return true;
                }
        return false;
    }

    // ---------- ashfall weather ----------
    private void updateAshfall(Set<UUID> worlds) {
        Cfg.AshCfg ac = plugin.cfg().ash();
        if (!ac.enabled()) {
            ash.clear();
            return;
        }
        for (UUID id : worlds) {
            World w = Bukkit.getWorld(id);
            if (w == null) continue;
            Ash s = ash.computeIfAbsent(id, k -> {
                Ash a = new Ash();
                a.next = tick + 20L * Util.between(rnd, ac.cdMin(), ac.cdMax());
                return a;
            });
            if (s.active) {
                if (tick >= s.until) setAshfall(w, false);
            } else if (tick >= s.next) {
                if (rnd.nextDouble() < ac.chance()) setAshfall(w, true);
                else s.next = tick + 20L * Util.between(rnd, ac.cdMin(), ac.cdMax());
            }
        }
    }

    private void notifyWorld(World w, String key) {
        for (Player p : w.getPlayers()) {
            PS st = states.get(p.getUniqueId());
            if (st != null && st.src != Source.NONE) p.sendActionBar(plugin.settings().msg(key));
        }
    }

    // ---------- eruptions (particles + sound only, no entities) ----------
    private void eruptions(Set<UUID> worlds) {
        Cfg.EruptCfg ec = plugin.cfg().erupt();
        if (!ec.enabled()) return;
        for (UUID id : worlds) {
            long next = nextEruption.computeIfAbsent(id, k -> tick + 20L * Util.between(rnd, ec.intMin(), ec.intMax()));
            if (tick < next) continue;
            nextEruption.put(id, tick + 20L * Util.between(rnd, ec.intMin(), ec.intMax()));
            World w = Bukkit.getWorld(id);
            if (w != null) triggerEruption(w);
        }
    }

    public boolean triggerEruption(World w) {
        Cfg.EruptCfg ec = plugin.cfg().erupt();
        List<Player> inside = new ArrayList<>();
        for (Player p : w.getPlayers()) {
            PS st = states.get(p.getUniqueId());
            if (st != null && st.src != Source.NONE) inside.add(p);
        }
        if (inside.isEmpty()) return false;
        Player anchor = inside.get(rnd.nextInt(inside.size()));
        double ang = rnd.nextDouble() * Math.PI * 2;
        int dist = Util.between(rnd, ec.distMin(), ec.distMax());
        int x = (int) (anchor.getLocation().getX() + Math.cos(ang) * dist);
        int z = (int) (anchor.getLocation().getZ() + Math.sin(ang) * dist);
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return false;
        int y = w.getHighestBlockYAt(x, z);
        double step = ec.columnHeight() / (double) Math.max(1, ec.bursts());
        for (int i = 0; i < ec.bursts(); i++) {
            double yy = y + 1 + i * step;
            w.spawnParticle(Particle.LARGE_SMOKE, x, yy, z, 6, 1.5, 1.0, 1.5, 0.03, null, true);
            w.spawnParticle(Particle.FLAME, x, yy, z, 4, 1.0, 1.0, 1.0, 0.05, null, true);
            w.spawnParticle(Particle.LAVA, x, yy, z, 3, 1.5, 1.0, 1.5, 0.0, null, true);
        }
        double r2 = (double) ec.notifyRadius() * ec.notifyRadius();
        for (Player p : inside) {
            if (p.getLocation().distanceSquared(new Location(w, x, y, z)) > r2) continue;
            p.playSound(p.getLocation(), ec.sound(), SoundCategory.AMBIENT, ec.volume(), ec.pitch());
            p.sendActionBar(plugin.settings().msg("eruption-warning"));
        }
        return true;
    }
}
