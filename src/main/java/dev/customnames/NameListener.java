package dev.customnames;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

public final class NameListener implements Listener {

    private final CustomNames plugin;
    private final NameManager manager;

    public NameListener(CustomNames plugin, NameManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> manager.attach(p));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        manager.remove(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        // Al teletransportar, los pasajeros se bajan: se comprueba y recrea el display.
        Bukkit.getScheduler().runTask(plugin, () -> manager.ensureAttached(p));
        Bukkit.getScheduler().runTaskLater(plugin, () -> manager.ensureAttached(p), 5L);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        manager.detachDisplay(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> manager.attach(p), 2L);
    }
}
