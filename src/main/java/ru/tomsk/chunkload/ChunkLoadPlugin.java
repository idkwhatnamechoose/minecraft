package ru.tomsk.chunkload;

import org.bukkit.ChatColor;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Главный класс плагина. Совместим с Paper/PaperSpigot 1.8.8–1.8.9 (Java 8).
 */
public final class ChunkLoadPlugin extends JavaPlugin {

    private ChunkLoadManager manager;

    public static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        manager = new ChunkLoadManager(this);

        ChunkLoadCommand command = new ChunkLoadCommand(this, manager);
        getCommand("chunkload").setExecutor(command);
        getCommand("chunkload").setTabCompleter(command);

        getServer().getPluginManager().registerEvents(new ChunkUnloadListener(manager), this);
        getLogger().info("ChunkLoad включён.");
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.shutdown();
        }
    }

    public ChunkLoadManager getManager() {
        return manager;
    }
}
