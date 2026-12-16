package dev.customnames;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class NcCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SECTIONS = List.of("pre", "post", "up", "down");
    private static final List<String> TAGS = List.of(
            "{G:RED}", "{G:BLUE}", "{RGB-G:0,255,0}", "{RGB-G:255,0,0}", "{C:RED}", "{C:RESET}");

    private final CustomNames plugin;
    private final NameManager manager;

    public NcCommand(CustomNames plugin, NameManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            usage(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "edit" -> edit(sender, args);
            case "preview" -> preview(sender, args);
            case "vars" -> vars(sender);
            case "reload" -> {
                plugin.reloadConfig();
                manager.restart();
                msg(sender, "Configuración recargada.", NamedTextColor.GREEN);
            }
            case "reset" -> {
                FileConfiguration cfg = plugin.getConfig();
                cfg.set("format.name", "%Player_name%");
                cfg.set("format.pre", "");
                cfg.set("format.post", "");
                cfg.set("format.up", "");
                cfg.set("format.down", "");
                plugin.saveConfig();
                manager.refreshAll();
                msg(sender, "Formato restablecido.", NamedTextColor.GREEN);
            }
            case "info" -> {
                FileConfiguration cfg = plugin.getConfig();
                msg(sender, "Formato actual:", NamedTextColor.GOLD);
                msg(sender, " name: " + cfg.getString("format.name", ""), NamedTextColor.GRAY);
                for (String s : SECTIONS) {
                    msg(sender, " " + s + ": " + cfg.getString("format." + s, ""), NamedTextColor.GRAY);
                }
                Placeholders ph = manager.placeholders();
                msg(sender, "PlaceholderAPI: " + (ph.papiActive() ? "activo" : "no detectado")
                        + " | Vault: " + (ph.vaultActive() ? "activo" : "no detectado"), NamedTextColor.GRAY);
            }
            default -> usage(sender);
        }
        return true;
    }

    private void edit(CommandSender sender, String[] args) {
        if (args.length < 2) {
            usage(sender);
            return;
        }

        String path;
        String content;

        String first = args[1].toLowerCase(Locale.ROOT);
        if (SECTIONS.contains(first)) {
            if (args.length < 3) {
                msg(sender, "Uso: /nc edit " + first + " <contenido>  (usa \"none\" para vaciarlo)", NamedTextColor.RED);
                return;
            }
            path = "format." + first;
            content = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        } else {
            path = "format.name";
            content = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        }

        if (content.equalsIgnoreCase("none") && !path.equals("format.name")) {
            content = "";
        }

        plugin.getConfig().set(path, content);
        plugin.saveConfig();
        manager.refreshAll();

        String shown = path.substring("format.".length());
        msg(sender, "Actualizado " + shown + ": " + (content.isEmpty() ? "(vacío)" : content), NamedTextColor.GREEN);
    }

    /** /nc preview <texto>: muestra cómo se ve (resuelve placeholders si lo ejecuta un jugador). */
    private void preview(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg(sender, "Uso: /nc preview <texto con placeholders, {G:..}, {C:..}>", NamedTextColor.RED);
            return;
        }
        String text = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        if (sender instanceof Player p) {
            text = manager.resolve(p, text);
        }
        sender.sendMessage(TextFormatter.format(text, true));
    }

    private void vars(CommandSender sender) {
        msg(sender, "Variables propias (no requieren PlaceholderAPI):", NamedTextColor.GOLD);
        StringBuilder sb = new StringBuilder();
        for (String n : manager.placeholders().names()) {
            sb.append('%').append(n).append("%  ");
        }
        msg(sender, sb.toString().trim(), NamedTextColor.GRAY);
        msg(sender, manager.placeholders().papiActive()
                ? "Además funciona cualquier placeholder de PlaceholderAPI (ej. %luckperms_prefix%)."
                : "PlaceholderAPI no detectado: instálalo para usar sus placeholders.", NamedTextColor.GRAY);
    }

    private void usage(CommandSender sender) {
        msg(sender, "CustomNames", NamedTextColor.GOLD);
        msg(sender, "/nc edit <contenido>  - línea del nombre", NamedTextColor.GRAY);
        msg(sender, "/nc edit pre|post|up|down <contenido>", NamedTextColor.GRAY);
        msg(sender, "/nc preview <texto> | /nc vars", NamedTextColor.GRAY);
        msg(sender, "/nc info | /nc reset | /nc reload", NamedTextColor.GRAY);
        msg(sender, "Colores: {C:RED}  Degradados: {G:RED}texto{G:BLUE}  {RGB-G:0,255,0}texto{RGB-G:255,0,0}", NamedTextColor.GRAY);
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("edit", "preview", "vars", "info", "reset", "reload"));
        } else if (args[0].equalsIgnoreCase("edit") || args[0].equalsIgnoreCase("preview")) {
            if (args.length == 2 && args[0].equalsIgnoreCase("edit")) {
                out.addAll(SECTIONS);
            }
            for (String n : manager.placeholders().names()) {
                out.add("%" + n + "%");
            }
            out.addAll(TAGS);
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
