package io.infernalworlds.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class Settings {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    public YamlConfiguration config, biome, generation, structures, resources, effects, messages;
    private volatile Cfg cfg;

    public Settings(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        config = read("config.yml");
        biome = read("biome.yml");
        generation = read("generation.yml");
        structures = read("structures.yml");
        resources = read("resources.yml");
        effects = read("effects.yml");
        messages = read("messages.yml");
        cfg = new Cfg(this);
    }

    public Cfg cfg() {
        return cfg;
    }

    private YamlConfiguration read(String name) {
        File f = new File(plugin.getDataFolder(), name);
        if (!f.exists()) plugin.saveResource(name, false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        try (InputStream in = plugin.getResource(name)) {
            if (in != null) y.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException ignored) {
            // defaults are optional
        }
        return y;
    }

    /** MiniMessage text from messages.yml. Placeholders are plain-text values. */
    public Component msg(String key, String... pairs) {
        String raw = messages.getString(key, "<red>Missing message: " + key);
        TagResolver.Builder b = TagResolver.builder();
        b.resolver(Placeholder.parsed("prefix", messages.getString("prefix", "")));
        for (int i = 0; i + 1 < pairs.length; i += 2) b.resolver(Placeholder.unparsed(pairs[i], pairs[i + 1]));
        return MM.deserialize(raw, b.build());
    }
}
