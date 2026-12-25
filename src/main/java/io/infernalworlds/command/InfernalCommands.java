package io.infernalworlds.command;

import java.util.List;
import java.util.regex.Pattern;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.infernalworlds.InfernalWorldsPlugin;
import io.infernalworlds.effects.EffectsTask;
import io.infernalworlds.world.RegionService.Source;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class InfernalCommands {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    private InfernalCommands() {}

    public static void register(InfernalWorldsPlugin pl, Commands cmds) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("infernal")
                .requires(s -> s.getSender().hasPermission("infernalworlds.admin"));

        root.then(Commands.literal("reload").executes(c -> {
            pl.reloadAll();
            c.getSource().getSender().sendMessage(pl.settings().msg("reloaded"));
            return Command.SINGLE_SUCCESS;
        }));

        root.then(Commands.literal("status").executes(c -> {
            CommandSender s = c.getSource().getSender();
            s.sendMessage(Component.text("Biome: " + pl.biomes().describe()));
            s.sendMessage(Component.text("Overlay queue: " + pl.overlay().queued()));
            for (World w : Bukkit.getWorlds()) {
                String mode = pl.rules().isGeneratorWorld(w) ? "generator" : pl.rules().isOverlayWorld(w) ? "overlay (simulated)" : "off";
                s.sendMessage(Component.text(" - " + w.getName() + ": " + (pl.rules().allows(w) ? mode : "restricted")
                        + (pl.effects().ashActive(w) ? ", ashfall ACTIVE" : "")));
            }
            return Command.SINGLE_SUCCESS;
        }));

        root.then(Commands.literal("info").executes(c -> {
            if (!(c.getSource().getSender() instanceof Player p)) {
                c.getSource().getSender().sendMessage(pl.settings().msg("no-player"));
                return Command.SINGLE_SUCCESS;
            }
            Source src = pl.regions().classify(p.getLocation());
            if (src == Source.NONE) p.sendMessage(pl.settings().msg("info-none"));
            else p.sendMessage(pl.settings().msg("info-here", "source", EffectsTask.pretty(src),
                    "value", pl.effects().ashActive(p.getWorld()) ? "active" : "clear"));
            return Command.SINGLE_SUCCESS;
        }));

        root.then(Commands.literal("eruption").executes(c -> {
            if (!(c.getSource().getSender() instanceof Player p)) {
                c.getSource().getSender().sendMessage(pl.settings().msg("no-player"));
                return Command.SINGLE_SUCCESS;
            }
            p.sendMessage(pl.settings().msg(pl.effects().triggerEruption(p.getWorld()) ? "eruption-forced" : "eruption-no-spot"));
            return Command.SINGLE_SUCCESS;
        }));

        root.then(Commands.literal("ashfall")
                .then(Commands.literal("start").executes(c -> ash(pl, c.getSource().getSender(), true)))
                .then(Commands.literal("stop").executes(c -> ash(pl, c.getSource().getSender(), false))));

        root.then(Commands.literal("createworld").then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
            CommandSender s = c.getSource().getSender();
            String name = StringArgumentType.getString(c, "name");
            if (!NAME.matcher(name).matches()) { s.sendMessage(pl.settings().msg("world-invalid-name")); return Command.SINGLE_SUCCESS; }
            if (Bukkit.getWorld(name) != null) { s.sendMessage(pl.settings().msg("world-exists", "world", name)); return Command.SINGLE_SUCCESS; }
            s.sendMessage(pl.settings().msg("world-creating", "world", name));
            World w = pl.createInfernalWorld(name);
            if (w == null) { s.sendMessage(pl.settings().msg("unknown-world", "world", name)); return Command.SINGLE_SUCCESS; }
            pl.rememberWorld(name);
            s.sendMessage(pl.settings().msg("world-created", "world", name));
            if (s instanceof Player p) p.teleport(w.getSpawnLocation());
            return Command.SINGLE_SUCCESS;
        })));

        root.then(Commands.literal("tp").then(Commands.argument("world", StringArgumentType.word()).executes(c -> {
            CommandSender s = c.getSource().getSender();
            String name = StringArgumentType.getString(c, "world");
            World w = Bukkit.getWorld(name);
            if (w == null) { s.sendMessage(pl.settings().msg("unknown-world", "world", name)); return Command.SINGLE_SUCCESS; }
            if (s instanceof Player p) p.teleport(w.getSpawnLocation());
            else s.sendMessage(pl.settings().msg("no-player"));
            return Command.SINGLE_SUCCESS;
        })));

        cmds.register(root.build(), "Need's Infernal World administration", List.of("iw"));
    }

    private static int ash(InfernalWorldsPlugin pl, CommandSender s, boolean on) {
        if (!(s instanceof Player p)) {
            s.sendMessage(pl.settings().msg("no-player"));
            return Command.SINGLE_SUCCESS;
        }
        pl.effects().setAshfall(p.getWorld(), on);
        p.sendMessage(pl.settings().msg(on ? "ashfall-forced-start" : "ashfall-forced-stop", "world", p.getWorld().getName()));
        return Command.SINGLE_SUCCESS;
    }
}
