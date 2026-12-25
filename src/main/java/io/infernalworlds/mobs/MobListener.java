package io.infernalworlds.mobs;

import java.util.List;
import java.util.Random;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.util.Util;
import io.infernalworlds.world.RegionService.Source;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Slime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Custom spawning: a natural hostile spawn inside a volcanic area may be swapped for a custom mob.
 * No extra spawn loop exists; each replacement is 1-for-1 and capped per chunk.
 */
public final class MobListener implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final InfernalWorldsPlugin plugin;
    private final NamespacedKey mobKey;
    private final Random rnd = new Random();

    public MobListener(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
        this.mobKey = new NamespacedKey(plugin, "custom_mob");
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onSpawn(CreatureSpawnEvent e) {
        Cfg.MobCfg mc = plugin.cfg().mobs();
        if (!mc.enabled() || mc.mobs().isEmpty()) return;
        if (!mc.reasons().contains(e.getSpawnReason()) || !mc.replaceable().contains(e.getEntityType())) return;
        if (rnd.nextDouble() > mc.chance()) return;
        Location loc = e.getLocation();
        World w = loc.getWorld();
        if (plugin.regions().classify(w, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()) == Source.NONE) return;

        int count = 0;
        for (Entity ent : loc.getChunk().getEntities()) {
            if (ent.getPersistentDataContainer().has(mobKey, PersistentDataType.STRING) && ++count >= mc.maxPerChunk()) return;
        }
        Cfg.MobDef def = Util.pick(mc.weighted(), mc.total(), rnd);
        if (def == null || def.type().getEntityClass() == null) return;
        e.setCancelled(true);
        spawn(w, loc, def.type().getEntityClass(), def);
    }

    private <T extends Entity> void spawn(World w, Location loc, Class<T> cls, Cfg.MobDef def) {
        w.spawn(loc, cls, ent -> apply(ent, def));
    }

    private void apply(Entity ent, Cfg.MobDef def) {
        ent.getPersistentDataContainer().set(mobKey, PersistentDataType.STRING, def.id());
        if (!(ent instanceof LivingEntity le)) return;
        if (def.name() != null) le.customName(MM.deserialize(def.name()));
        if (def.health() > 0) {
            AttributeInstance a = le.getAttribute(Attribute.MAX_HEALTH);
            if (a != null) {
                a.setBaseValue(def.health());
                le.setHealth(def.health());
            }
        }
        if (def.speedMult() != 1.0) {
            AttributeInstance s = le.getAttribute(Attribute.MOVEMENT_SPEED);
            if (s != null) s.setBaseValue(s.getBaseValue() * def.speedMult());
        }
        if (def.size() > 0 && le instanceof Slime slime) slime.setSize(def.size());
        if (def.fireImmune())
            le.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, true, false, false));
        EntityEquipment eq = le.getEquipment();
        if (eq != null) {
            def.equipment().forEach((slot, mat) -> {
                ItemStack it = new ItemStack(mat);
                switch (slot) {
                    case "helmet" -> { eq.setHelmet(it); eq.setHelmetDropChance(0f); }
                    case "chest" -> { eq.setChestplate(it); eq.setChestplateDropChance(0f); }
                    case "legs" -> { eq.setLeggings(it); eq.setLeggingsDropChance(0f); }
                    case "boots" -> { eq.setBoots(it); eq.setBootsDropChance(0f); }
                    case "mainhand" -> { eq.setItemInMainHand(it); eq.setItemInMainHandDropChance(0f); }
                    default -> { }
                }
            });
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDeath(EntityDeathEvent e) {
        String id = e.getEntity().getPersistentDataContainer().get(mobKey, PersistentDataType.STRING);
        if (id == null) return;
        for (Cfg.MobDef d : plugin.cfg().mobs().mobs()) {
            if (d.id().equals(id) && d.drops() != null) {
                List<ItemStack> drops = plugin.loot().roll(d.drops(), rnd);
                e.getDrops().addAll(drops);
                return;
            }
        }
    }
}
