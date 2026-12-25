package io.infernalworlds.listeners;

import io.infernalworlds.InfernalWorldsPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;

public final class PlayerListener implements Listener {
    private final InfernalWorldsPlugin plugin;

    public PlayerListener(InfernalWorldsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.effects().forget(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        plugin.overlay().onChunkLoad(e);
    }
}
