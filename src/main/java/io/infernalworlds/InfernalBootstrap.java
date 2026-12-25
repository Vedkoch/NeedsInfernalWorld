package io.infernalworlds;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Writes a plugin-owned datapack (pack.mcmeta + biome JSON) into plugins/InfernalWorlds/datapack and registers it
 * through Paper's DATAPACK_DISCOVERY lifecycle event. This is the supported way to get a REAL registered biome
 * without NMS. The biome JSON is user-editable after first write.
 */
public final class InfernalBootstrap implements PluginBootstrap {

    @Override
    public void bootstrap(BootstrapContext context) {
        Path dir = context.getDataDirectory();
        try {
            Files.createDirectories(dir);
            Path biomeYml = dir.resolve("biome.yml");
            if (!Files.exists(biomeYml)) copy("/biome.yml", biomeYml);
            YamlConfiguration y = YamlConfiguration.loadConfiguration(biomeYml.toFile());
            if (!y.getBoolean("datapack.enabled", true)) return;

            String key = y.getString("biome.key", "infernalworlds:volcanic_wasteland");
            String[] kp = key.split(":", 2);
            String ns = kp.length == 2 ? kp[0] : "minecraft", path = kp.length == 2 ? kp[1] : kp[0];

            Path pack = dir.resolve("datapack");
            Files.createDirectories(pack);
            writePackMeta(pack, y);

            Path json = pack.resolve("data").resolve(ns).resolve("worldgen").resolve("biome").resolve(path + ".json");
            if (!Files.exists(json) || y.getBoolean("datapack.regenerate-biome-json", false)) {
                Files.createDirectories(json.getParent());
                copy("/biome_template.json", json);
            }

            String id = y.getString("datapack.id", "volcanic");
            context.getLifecycleManager().registerEventHandler(LifecycleEvents.DATAPACK_DISCOVERY, event -> {
                try {
                    event.registrar().discoverPack(pack, id);
                } catch (IOException e) {
                    context.getLogger().info("Need's Infernal World: could not register datapack: " + e);
                }
            });
        } catch (IOException e) {
            context.getLogger().info("Need's Infernal World: datapack setup failed, custom biome unavailable: " + e);
        }
    }

    private static void writePackMeta(Path pack, YamlConfiguration y) throws IOException {
        int[] min = fmt(y.getString("datapack.min-format", "101.1"));
        int[] max = fmt(y.getString("datapack.max-format", "999.0"));
        String json = "{\n  \"pack\": {\n    \"description\": \"Need's Infernal World volcanic biome\",\n"
                + "    \"min_format\": [" + min[0] + ", " + min[1] + "],\n"
                + "    \"max_format\": [" + max[0] + ", " + max[1] + "]\n  }\n}\n";
        Files.writeString(pack.resolve("pack.mcmeta"), json, StandardCharsets.UTF_8);
    }

    private static int[] fmt(String s) {
        String[] p = s.split("\\.");
        try {
            return new int[]{Integer.parseInt(p[0].trim()), p.length > 1 ? Integer.parseInt(p[1].trim()) : 0};
        } catch (NumberFormatException e) {
            return new int[]{101, 1};
        }
    }

    private static void copy(String resource, Path target) throws IOException {
        try (InputStream in = InfernalBootstrap.class.getResourceAsStream(resource)) {
            if (in == null) throw new IOException("missing bundled resource " + resource);
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
