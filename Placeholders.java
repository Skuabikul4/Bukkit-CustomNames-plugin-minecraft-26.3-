package dev.customnames;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resuelve los placeholders: variables propias (siempre disponibles), Vault y PlaceholderAPI.
 *
 * Orden: 1) variables propias  2) PlaceholderAPI (todo lo que quede con formato %algo%).
 * Las claves son insensibles a mayúsculas: %Player_name% == %player_name%.
 */
public final class Placeholders {

    private static final Pattern TOKEN = Pattern.compile("%([A-Za-z0-9_]+)%");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CustomNames plugin;
    private final Map<String, Function<Player, String>> vars = new LinkedHashMap<>();

    // Vault (reflexión, no hace falta compilar contra su API)
    private Object vaultChat;
    private Method vaultPrefix;
    private Method vaultSuffix;

    // PlaceholderAPI (reflexión: el plugin carga aunque PAPI no esté)
    private Method papiSet;
    private boolean papiWarned;

    public Placeholders(CustomNames plugin) {
        this.plugin = plugin;

        reg("player_name", Player::getName);
        reg("player_displayname", p -> PlainTextComponentSerializer.plainText().serialize(p.displayName()));
        reg("player_uuid", p -> p.getUniqueId().toString());
        reg("player_world", p -> p.getWorld().getName());
        reg("player_gamemode", p -> p.getGameMode().name().toLowerCase(Locale.ROOT));
        reg("player_level", p -> String.valueOf(p.getLevel()));
        reg("player_health", p -> num(p.getHealth()));
        reg("player_max_health", p -> {
            AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
            return num(a == null ? 20.0 : a.getValue());
        });
        reg("player_food", p -> String.valueOf(p.getFoodLevel()));
        reg("player_ping", p -> String.valueOf(p.getPing()));
        reg("player_x", p -> String.valueOf(p.getLocation().getBlockX()));
        reg("player_y", p -> String.valueOf(p.getLocation().getBlockY()));
        reg("player_z", p -> String.valueOf(p.getLocation().getBlockZ()));

        reg("server_online", p -> String.valueOf(Bukkit.getOnlinePlayers().size()));
        reg("server_max_players", p -> String.valueOf(Bukkit.getMaxPlayers()));
        reg("server_tps", p -> String.format(Locale.ROOT, "%.1f", Math.min(20.0, Bukkit.getTPS()[0])));
        reg("server_time", p -> LocalTime.now().format(TIME));
        reg("server_date", p -> LocalDate.now().format(DATE));

        reg("vault_prefix", p -> vault(p, true));
        reg("vault_suffix", p -> vault(p, false));
    }

    private void reg(String key, Function<Player, String> fn) {
        vars.put(key, fn);
    }

    public List<String> names() {
        return new ArrayList<>(vars.keySet());
    }

    public boolean papiActive() {
        return papiSet != null;
    }

    public boolean vaultActive() {
        return vaultChat != null;
    }

    // ------------------------------------------------------------------ enganches

    public void hook() {
        hookVault();
        hookPapi();
    }

    private void hookVault() {
        if (vaultChat != null) {
            return;
        }
        try {
            Class<?> chatClass = Class.forName("net.milkbowl.vault.chat.Chat");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(chatClass);
            if (rsp == null) {
                return;
            }
            vaultChat = rsp.getProvider();
            vaultPrefix = chatClass.getMethod("getPlayerPrefix", Player.class);
            vaultSuffix = chatClass.getMethod("getPlayerSuffix", Player.class);
        } catch (Throwable ignored) {
            vaultChat = null;
        }
    }

    private void hookPapi() {
        if (!plugin.getConfig().getBoolean("placeholders.placeholderapi", true)) {
            papiSet = null;
            return;
        }
        if (papiSet != null) {
            return;
        }
        Plugin papi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI");
        if (papi == null || !papi.isEnabled()) {
            return;
        }
        try {
            Class<?> c = Class.forName("me.clip.placeholderapi.PlaceholderAPI", true, papi.getClass().getClassLoader());
            papiSet = c.getMethod("setPlaceholders", OfflinePlayer.class, String.class);
            plugin.getLogger().info("PlaceholderAPI detectado: placeholders de PAPI activados.");
        } catch (Throwable t) {
            papiSet = null;
            plugin.getLogger().warning("No se pudo enlazar PlaceholderAPI: " + t);
        }
    }

    // ------------------------------------------------------------------ resolución

    public String apply(Player p, String input) {
        String out = builtins(p, input);

        if (papiSet == null) {
            hookPapi();
        }
        if (papiSet != null && out.indexOf('%') >= 0) {
            try {
                String res = (String) papiSet.invoke(null, p, out);
                if (res != null) {
                    out = res;
                }
            } catch (Throwable t) {
                if (!papiWarned) {
                    papiWarned = true;
                    plugin.getLogger().warning("Error resolviendo placeholders de PAPI: " + t);
                }
            }
        }
        return out;
    }

    private String builtins(Player p, String input) {
        Matcher m = TOKEN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            Function<Player, String> fn = vars.get(m.group(1).toLowerCase(Locale.ROOT));
            String rep = m.group();
            if (fn != null) {
                try {
                    String v = fn.apply(p);
                    rep = v == null ? "" : v;
                } catch (Throwable ignored) {
                    rep = "";
                }
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String vault(Player p, boolean prefix) {
        if (vaultChat == null) {
            hookVault();
        }
        if (vaultChat == null) {
            return "";
        }
        try {
            Object v = (prefix ? vaultPrefix : vaultSuffix).invoke(vaultChat, p);
            return v == null ? "" : v.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String num(double v) {
        double r = Math.round(v * 10.0) / 10.0;
        if (r == Math.floor(r)) {
            return String.valueOf((long) r);
        }
        return String.format(Locale.ROOT, "%.1f", r);
    }
}
