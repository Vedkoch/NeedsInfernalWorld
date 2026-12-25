package io.infernalworlds.listeners;

import java.util.List;
import java.util.Random;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.util.Util;
import io.infernalworlds.world.RegionService.Source;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;

/** Rare volcanic resource discoveries when mining inside volcanic areas. */
public final class ResourceListener implements Listener {
    private final InfernalWorldsPlugin plugin;
    private final Random rnd = new Random();

    public ResourceListener(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent e) {
        Cfg cfg = plugin.cfg();
        if (cfg.discoveries().isEmpty()) return;
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL) return;
        Block b = e.getBlock();
        boolean relevant = false;
        for (Cfg.DiscoveryDef d : cfg.discoveries()) if (d.blocks().contains(b.getType())) { relevant = true; break; }
        if (!relevant) return;
        if (plugin.regions().classify(b.getLocation()) == Source.NONE) return;

        ItemStack tool = p.getInventory().getItemInMainHand();
        Enchantment silk = Util.enchant("silk_touch"), fortune = Util.enchant("fortune");
        if (silk != null && tool.getEnchantmentLevel(silk) > 0) return;
        int fl = fortune == null ? 0 : tool.getEnchantmentLevel(fortune);

        for (Cfg.DiscoveryDef d : cfg.discoveries()) {
            if (!d.blocks().contains(b.getType()) || b.getY() < d.minY() || b.getY() > d.maxY()) continue;
            if (rnd.nextDouble() > d.chance() * (1 + fl * d.fortuneBonus())) continue;
            List<ItemStack> items = plugin.loot().roll(d.loot(), rnd);
            if (items.isEmpty()) continue;
            Location at = b.getLocation().add(0.5, 0.5, 0.5);
            for (ItemStack it : items) {
                b.getWorld().dropItemNaturally(at, it);
                p.sendMessage(plugin.settings().msg("discovery",
                        "name", PlainTextComponentSerializer.plainText().serialize(it.displayName())));
            }
            b.getWorld().spawnParticle(Particle.FLAME, at, 12, 0.3, 0.3, 0.3, 0.03);
            p.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 0.6f);
            return;
        }
    }
}
