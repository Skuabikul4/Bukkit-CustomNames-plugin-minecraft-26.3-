package dev.customnames;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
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
import java.util.Map;

public final class NcCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SECTIONS = List.of("pre", "post", "up", "down");
    private static final List<String> TAGS = List.of(
            "<RED>", "<GREEN>", "<BLUE>", "<YELLOW>", "<GOLD>", "<AQUA>", "<PINK>", "<#ff8800>", "</C>",
            "<B>", "</B>", "<I>", "</I>", "<U>", "</U>", "<S>", "</S>", "<O>", "</O>", "<RESET>", "<BR>",
            "<G:RED>", "<G:BLUE>", "<RGB-G:0,255,0>", "<RGB-G:255,0,0>", "<RAINBOW>", "</RAINBOW>",
            "<HOVER:texto>", "</HOVER>", "<URL:https://>", "</URL>", "<CMD:/comando>", "</CMD>",
            "<COPY:texto>", "<FONT:alt>");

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
            case "colors" -> colors(sender);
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
            msg(sender, "Uso: /nc edit <pre|post|up|down> <contenido>", NamedTextColor.RED);
            msg(sender, "     /nc edit <contenido>   (línea del nombre)", NamedTextColor.GRAY);
            return;
        }

        String path;
        String content;

        String first = args[1].toLowerCase(Locale.ROOT);
        if (SECTIONS.contains(first)) {
            if (args.length < 3) {
                // Sin contenido: se muestran los placeholders y colores disponibles para esta sección.
                sectionHelp(sender, first);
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

    /** Ayuda de /nc edit <sección>: aquí es donde se listan placeholders, colores y estilos. */
    private void sectionHelp(CommandSender sender, String section) {
        String current = plugin.getConfig().getString("format." + section, "");
        msg(sender, "/nc edit " + section + " <contenido>   (actual: "
                + (current.isEmpty() ? "vacío" : current) + ")", NamedTextColor.GOLD);

        StringBuilder sb = new StringBuilder();
        for (String n : manager.placeholders().names()) {
            sb.append('%').append(n).append("%  ");
        }
        msg(sender, "Placeholders: " + sb.toString().trim(), NamedTextColor.GRAY);
        msg(sender, manager.placeholders().papiActive()
                ? "También cualquier placeholder de PlaceholderAPI (ej. %luckperms_prefix%)."
                : "PlaceholderAPI no detectado: instálalo para usar sus placeholders.", NamedTextColor.GRAY);
        msg(sender, "Colores: <RED>texto   <#ff8800>   <C:255,128,0>   (más con /nc colors)", NamedTextColor.GRAY);
        msg(sender, "Degradados: <G:RED>texto<G:BLUE>   <RGB-G:0,255,0>texto<RGB-G:255,0,0>   <RAINBOW>texto</RAINBOW>",
                NamedTextColor.GRAY);
        msg(sender, "Estilos: <B> <I> <U> <S> <O> (se cierran con </B> ...)   <RESET>   <BR>   &a &l &#ff8800",
                NamedTextColor.GRAY);
        msg(sender, "Usa \"none\" para vaciar la sección.", NamedTextColor.GRAY);
    }

    /** /nc preview <texto>: muestra cómo se ve (resuelve placeholders si lo ejecuta un jugador). */
    private void preview(CommandSender sender, String[] args) {
        if (args.length < 2) {
            msg(sender, "Uso: /nc preview <texto con placeholders, <RED>, <G:..>, <B>...>", NamedTextColor.RED);
            return;
        }
        String text = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        if (sender instanceof Player p) {
            text = manager.resolve(p, text);
        }
        boolean events = sender.hasPermission("customnames.format.events");
        sender.sendMessage(TextFormatter.format(text, true, events));
    }

    private void colors(CommandSender sender) {
        msg(sender, "Colores disponibles (<NOMBRE>, <C:NOMBRE> o <G:NOMBRE>):", NamedTextColor.GOLD);
        TextComponent.Builder b = Component.text();
        for (Map.Entry<String, Integer> e : FormatCore.colorNames().entrySet()) {
            b.append(Component.text(e.getKey() + "  ", TextColor.color(e.getValue())));
        }
        sender.sendMessage(b.build());
        msg(sender, "También <#rrggbb> y <C:r,g,b>.", NamedTextColor.GRAY);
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
        msg(sender, "/nc edit <pre|post|up|down> <contenido>", NamedTextColor.GRAY);
        msg(sender, "/nc edit <contenido>   (línea del nombre)", NamedTextColor.GRAY);
        msg(sender, "/nc preview <texto> | /nc vars | /nc colors", NamedTextColor.GRAY);
        msg(sender, "/nc info | /nc reset | /nc reload", NamedTextColor.GRAY);
        msg(sender, "Escribe /nc edit <pre|post|up|down> para ver los placeholders, colores y estilos.",
                NamedTextColor.DARK_GRAY);
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }

    // ------------------------------------------------------------------ tab

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String last = args[args.length - 1];
        List<String> out = new ArrayList<>();

        if (args.length == 1) {
            out.addAll(List.of("edit", "preview", "vars", "colors", "info", "reset", "reload"));
        } else if (args[0].equalsIgnoreCase("edit")) {
            if (args.length == 2) {
                // /nc edit <TAB>: solo las secciones. Los placeholders aparecen después de ellas.
                out.addAll(SECTIONS);
                // Si ya empezó a escribir un %placeholder% o <color>, se completa eso (línea del nombre).
                out.addAll(content(last, false));
            } else {
                boolean section = SECTIONS.contains(args[1].toLowerCase(Locale.ROOT));
                return content(last, section);
            }
        } else if (args[0].equalsIgnoreCase("preview")) {
            return content(last, true);
        }

        String l = last.toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(l));
        return out;
    }

    /**
     * Sugerencias de placeholders y tags para la última palabra escrita.
     *
     * @param offerAll true: sugiere aunque aún no haya empezado un % o < (ej. justo tras "/nc edit pre ")
     *                 false: solo si ya está escribiendo un placeholder o un tag sin cerrar
     */
    private List<String> content(String last, boolean offerAll) {
        List<String> pool = new ArrayList<>();
        for (String n : manager.placeholders().names()) {
            pool.add("%" + n + "%");
        }
        pool.addAll(TAGS);

        int start = openStart(last);
        String base;
        String partial;
        if (start >= 0) {
            base = last.substring(0, start);
            partial = last.substring(start);
        } else if (offerAll) {
            base = last;
            partial = "";
        } else {
            return new ArrayList<>();
        }

        String p = partial.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String c : pool) {
            if (c.toLowerCase(Locale.ROOT).startsWith(p)) {
                out.add(base + c);
            }
        }
        return out;
    }

    /** Posición del último % o < que aún no se cerró, o -1. */
    private static int openStart(String s) {
        long percents = s.chars().filter(c -> c == '%').count();
        int pct = percents % 2 == 1 ? s.lastIndexOf('%') : -1;
        int tag = s.lastIndexOf('<') > s.lastIndexOf('>') ? s.lastIndexOf('<') : -1;
        return Math.max(pct, tag);
    }
}
