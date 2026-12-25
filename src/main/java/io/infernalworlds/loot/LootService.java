package io.infernalworlds.loot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.config.Cfg;
import io.infernalworlds.util.Util;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Rolls loot tables from resources.yml into (optionally unique/named/enchanted) items. Thread-safe. */
public final class LootService {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final InfernalWorldsPlugin plugin;
    private final NamespacedKey uniqueKey;

    public LootService(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
        this.uniqueKey = new NamespacedKey(plugin, "unique_item");
    }

    public List<ItemStack> roll(String tableId, Random rnd) {
        List<ItemStack> out = new ArrayList<>();
        Cfg.LootTable t = plugin.cfg().loot().get(tableId);
        if (t == null || t.entries().isEmpty()) return out;
        int rolls = Util.between(rnd, t.minRolls(), t.maxRolls());
        for (int i = 0; i < rolls; i++) {
            double r = rnd.nextDouble() * t.total();
            for (Cfg.LootEntry e : t.entries()) {
                r -= e.weight();
                if (r <= 0) {
                    out.add(build(e, rnd));
                    break;
                }
            }
        }
        return out;
    }

    public void fill(Inventory inv, String tableId, Random rnd) {
        for (ItemStack it : roll(tableId, rnd)) {
            for (int tries = 0; tries < 12; tries++) {
                int slot = rnd.nextInt(inv.getSize());
                ItemStack cur = inv.getItem(slot);
                if (cur == null || cur.getType().isAir()) {
                    inv.setItem(slot, it);
                    break;
                }
            }
        }
    }

    public ItemStack build(Cfg.LootEntry e, Random rnd) {
        ItemStack item = new ItemStack(e.material(), Util.between(rnd, e.min(), e.max()));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        if (e.name() != null && !e.name().isEmpty())
            meta.displayName(MM.deserialize(e.name()).decoration(TextDecoration.ITALIC, false));
        if (!e.lore().isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String l : e.lore()) lore.add(MM.deserialize(l).decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
        }
        for (Map.Entry<String, Integer> en : e.enchants().entrySet()) {
            Enchantment ench = Util.enchant(en.getKey());
            if (ench != null) meta.addEnchant(ench, en.getValue(), true);
        }
        if (e.uniqueId() != null)
            meta.getPersistentDataContainer().set(uniqueKey, PersistentDataType.STRING, e.uniqueId());
        item.setItemMeta(meta);
        return item;
    }
}
