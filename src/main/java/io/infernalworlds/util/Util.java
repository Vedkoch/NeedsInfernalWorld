package io.infernalworlds.util;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import io.infernalworlds.config.Cfg.Weighted;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.potion.PotionEffectType;

public final class Util {
    private Util() {}

    public static Material material(String name, Material def) {
        if (name == null) return def;
        Material m = Material.matchMaterial(name.trim());
        return m != null ? m : def;
    }

    public static Set<Material> materials(Collection<String> names) {
        Set<Material> out = EnumSet.noneOf(Material.class);
        for (String n : names) {
            Material m = Material.matchMaterial(n.trim());
            if (m != null) out.add(m);
        }
        return out;
    }

    public static Particle particle(String name, Particle def) {
        if (name == null) return def;
        try {
            return Particle.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    public static Enchantment enchant(String key) {
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key.toLowerCase(Locale.ROOT)));
    }

    public static PotionEffectType effect(String key) {
        return Registry.EFFECT.get(NamespacedKey.minecraft(key.toLowerCase(Locale.ROOT)));
    }

    public static BlockData blockData(String s, BlockData def) {
        if (s == null) return def;
        try {
            return Bukkit.createBlockData(s);
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    public static <T> T pick(List<Weighted<T>> list, double total, Random rnd) {
        if (list.isEmpty()) return null;
        double r = rnd.nextDouble() * total;
        for (Weighted<T> w : list) {
            r -= w.weight();
            if (r <= 0) return w.value();
        }
        return list.get(list.size() - 1).value();
    }

    public static int between(Random r, int min, int max) {
        return max <= min ? min : min + r.nextInt(max - min + 1);
    }
}
