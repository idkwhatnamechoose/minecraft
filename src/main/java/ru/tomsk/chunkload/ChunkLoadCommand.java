package ru.tomsk.chunkload;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class ChunkLoadCommand implements CommandExecutor, TabCompleter {

    private final ChunkLoadPlugin plugin;
    private final ChunkLoadManager manager;

    public ChunkLoadCommand(ChunkLoadPlugin plugin, ChunkLoadManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String prefix = prefix();

        if (args.length == 0) {
            sendUsage(sender, prefix);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ENGLISH);

        if (sub.equals("reload")) {
            if (!hasPermission(sender, "chunkload.admin", prefix)) {
                return true;
            }
            plugin.reloadConfig();
            sender.sendMessage(ChunkLoadPlugin.color(prefix + "&aКонфиг перезагружен."));
            return true;
        }

        if (sub.equals("clear") || sub.equals("stop")) {
            if (!hasPermission(sender, "chunkload.admin", prefix)) {
                return true;
            }
            int released = manager.clearAll();
            sender.sendMessage(ChunkLoadPlugin.color(prefix
                    + "&aУдержание снято с &f" + released
                    + " &aчанков (сервер выгрузит их обычным порядком)."));
            return true;
        }

        if (sub.equals("status")) {
            if (!hasPermission(sender, "chunkload.use", prefix)) {
                return true;
            }
            sender.sendMessage(new String[] {
                    ChunkLoadPlugin.color(prefix + "&7Активных прогрузок: &a" + manager.getActiveTaskCount()),
                    ChunkLoadPlugin.color(prefix + "&7Осталось прогрузить: &a" + manager.getRemainingChunks() + " &7чанков"),
                    ChunkLoadPlugin.color(prefix + "&7Удерживается чанков: &a" + manager.getForcedChunkCount())
            });
            return true;
        }

        if (!hasPermission(sender, "chunkload.use", prefix)) {
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage(ChunkLoadPlugin.color(prefix
                    + "&cЭту команду можно выполнить только в игре."));
            return true;
        }

        int radius;
        try {
            radius = Integer.parseInt(sub);
        } catch (NumberFormatException ex) {
            sendUsage(sender, prefix);
            return true;
        }

        int maxRadius = Math.max(1, plugin.getConfig().getInt("max-radius", 64));
        if (radius < 1 || radius > maxRadius) {
            sender.sendMessage(ChunkLoadPlugin.color(prefix
                    + "&cРадиус должен быть от 1 до " + maxRadius + " чанков."));
            return true;
        }

        manager.startCircle((Player) sender, radius);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String typed = args[0].toLowerCase(Locale.ENGLISH);
            List<String> result = new ArrayList<String>();
            for (String suggestion : Arrays.asList("status", "clear", "reload")) {
                if (suggestion.startsWith(typed)) {
                    result.add(suggestion);
                }
            }
            return result;
        }
        return Collections.emptyList();
    }

    private String prefix() {
        return ChunkLoadPlugin.color(
                plugin.getConfig().getString("prefix", "&8[&aChunkLoad&8] &r"));
    }

    private static boolean hasPermission(CommandSender sender, String permission, String prefix) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        sender.sendMessage(ChunkLoadPlugin.color(prefix + "&cНедостаточно прав."));
        return false;
    }

    private static void sendUsage(CommandSender sender, String prefix) {
        sender.sendMessage(new String[] {
                ChunkLoadPlugin.color(prefix + "&7Использование:"),
                ChunkLoadPlugin.color(prefix + "&a/chunkload <радиус> &7— прогрузить круг чанков вокруг вас"),
                ChunkLoadPlugin.color(prefix + "&a/chunkload status &7— состояние прогрузки"),
                ChunkLoadPlugin.color(prefix + "&a/chunkload clear &7— перестать удерживать чанки"),
                ChunkLoadPlugin.color(prefix + "&a/chunkload reload &7— перезагрузить конфиг")
        });
    }
}
