package dev.customnames;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dibuja el nombre personalizado sobre los jugadores.
 *
 * Oculta el nametag vanilla (equipo del scoreboard con visibilidad NEVER) y monta
 * un TextDisplay como pasajero del jugador. La tablist y el chat no se tocan.
 */
public final class NameManager {

    private static final String TEAM_NAME = "cn_hidden";
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private final CustomNames plugin;
    private final Map<UUID, TextDisplay> displays = new HashMap<>();

    private Team hiddenTeam;
    private BukkitTask task;

    // Vault (por reflexión, para no depender de su API al compilar)
    private Object vaultChat;
    private Method vaultPrefix;
    private Method vaultSuffix;

    public NameManager(CustomNames plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void start() {
        setupTeam();
        hookVault();

        for (Player p : Bukkit.getOnlinePlayers()) {
            attach(p);
        }

        int ticks = Math.max(1, plugin.getConfig().getInt("display.refresh-ticks", 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, ticks, ticks);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            remove(p);
        }
        for (TextDisplay d : displays.values()) {
            d.remove();
        }
        displays.clear();

        if (hiddenTeam != null) {
            try {
                hiddenTeam.unregister();
            } catch (IllegalStateException ignored) {
            }
            hiddenTeam = null;
        }
    }

    /** Reinicia la tarea periódica y redibuja todo (tras /nc reload). */
    public void restart() {
        if (task != null) {
            task.cancel();
        }
        int ticks = Math.max(1, plugin.getConfig().getInt("display.refresh-ticks", 20));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, ticks, ticks);
        for (Player p : Bukkit.getOnlinePlayers()) {
            attach(p);
        }
    }

    private void setupTeam() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = board.getTeam(TEAM_NAME);
        if (team == null) {
            team = board.registerNewTeam(TEAM_NAME);
        }
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        hiddenTeam = team;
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

    // ------------------------------------------------------------------ jugadores

    public void attach(Player p) {
        if (hiddenTeam == null || !p.isOnline() || p.isDead()) {
            return;
        }
        remove(p);

        hiddenTeam.addEntry(p.getName());

        TextDisplay d = p.getWorld().spawn(p.getLocation(), TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setBillboard(Display.Billboard.CENTER);
            e.setAlignment(TextDisplay.TextAlignment.CENTER);
            e.setShadowed(false);
            e.setLineWidth(1000);
            e.setViewRange(1.0f);
        });
        p.addPassenger(d);

        if (plugin.getConfig().getBoolean("display.hide-from-self", true)) {
            p.hideEntity(plugin, d);
        }

        displays.put(p.getUniqueId(), d);
        update(p, d);
    }

    public void remove(Player p) {
        TextDisplay d = displays.remove(p.getUniqueId());
        if (d != null) {
            d.remove();
        }
        if (hiddenTeam != null && hiddenTeam.hasEntry(p.getName())) {
            hiddenTeam.removeEntry(p.getName());
        }
    }

    /** Quita solo el display (por ejemplo al morir), conservando el equipo. */
    public void detachDisplay(Player p) {
        TextDisplay d = displays.remove(p.getUniqueId());
        if (d != null) {
            d.remove();
        }
    }

    /** Si el display dejó de ser pasajero (teletransporte, cambio de mundo...), lo recrea. */
    public void ensureAttached(Player p) {
        if (!p.isOnline() || p.isDead()) {
            return;
        }
        TextDisplay d = displays.get(p.getUniqueId());
        if (d == null || !d.isValid() || !p.getPassengers().contains(d) || d.getWorld() != p.getWorld()) {
            attach(p);
        }
    }

    public void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            ensureAttached(p);
            TextDisplay d = displays.get(p.getUniqueId());
            if (d != null) {
                update(p, d);
            }
        }
    }

    private void tick() {
        if (vaultChat == null) {
            hookVault();
        }
        refreshAll();
    }

    // ------------------------------------------------------------------ render

    private void update(Player p, TextDisplay d) {
        var cfg = plugin.getConfig();

        List<Component> lines = new ArrayList<>();

        String up = cfg.getString("format.up", "");
        if (!up.isBlank()) {
            for (String line : splitLines(resolve(p, up))) {
                lines.add(parse(line));
            }
        }

        String nameLine = cfg.getString("format.pre", "")
                + cfg.getString("format.name", "%Player_name%")
                + cfg.getString("format.post", "");
        lines.add(parse(resolve(p, nameLine)));

        int downCount = 0;
        String down = cfg.getString("format.down", "");
        if (!down.isBlank()) {
            for (String line : splitLines(resolve(p, down))) {
                lines.add(parse(line));
                downCount++;
            }
        }

        Component text = Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines);
        d.text(text);

        float base = (float) cfg.getDouble("display.base-offset", 0.45);
        float lineHeight = (float) cfg.getDouble("display.line-height", 0.25);
        float y = base - downCount * lineHeight;
        d.setTransformation(new Transformation(
                new Vector3f(0f, y, 0f),
                new AxisAngle4f(),
                new Vector3f(1f, 1f, 1f),
                new AxisAngle4f()));

        d.setDefaultBackground(cfg.getBoolean("display.default-background", true));
        d.setSeeThrough(cfg.getBoolean("display.see-through", true));

        boolean hidden = p.hasPotionEffect(PotionEffectType.INVISIBILITY)
                || p.getGameMode() == GameMode.SPECTATOR;
        d.setVisibleByDefault(!hidden);
    }

    private String resolve(Player p, String input) {
        String prefix = "";
        String suffix = "";
        if (vaultChat != null) {
            try {
                Object pre = vaultPrefix.invoke(vaultChat, p);
                Object suf = vaultSuffix.invoke(vaultChat, p);
                prefix = pre == null ? "" : pre.toString();
                suffix = suf == null ? "" : suf.toString();
            } catch (Throwable ignored) {
            }
        }

        String out = input.replace("\\n", "\n").replace('§', '&');
        out = replaceIgnoreCase(out, "%Vault_prefix%", prefix);
        out = replaceIgnoreCase(out, "%Vault_suffix%", suffix);
        out = replaceIgnoreCase(out, "%Player_name%", p.getName());
        return out;
    }

    private static String replaceIgnoreCase(String text, String token, String value) {
        return Pattern.compile(Pattern.quote(token), Pattern.CASE_INSENSITIVE)
                .matcher(text)
                .replaceAll(Matcher.quoteReplacement(value.replace('§', '&')));
    }

    private static String[] splitLines(String s) {
        return s.split("\n", -1);
    }

    private static Component parse(String s) {
        return LEGACY.deserialize(s);
    }
}
