package dev.customnames;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class CustomNames extends JavaPlugin {

    private NameManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        manager = new NameManager(this);

        Bukkit.getPluginManager().registerEvents(new NameListener(this, manager), this);
        Bukkit.getPluginManager().registerEvents(new FormatListener(this), this);

        PluginCommand cmd = getCommand("nc");
        if (cmd != null) {
            NcCommand handler = new NcCommand(this, manager);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        // Se arranca un tick después para que Vault/PlaceholderAPI ya estén listos
        // y para los jugadores ya conectados (por ejemplo tras /reload).
        Bukkit.getScheduler().runTask(this, manager::start);
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.shutdown();
        }
    }
}
