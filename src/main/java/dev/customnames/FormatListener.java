package dev.customnames;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * Aplica colores, degradados, estilos y extras al texto que escriben los jugadores:
 * chat, carteles, yunque y libros firmados.
 *
 * Permisos:
 *   customnames.format          colores, degradados y estilos (por defecto: todos)
 *   customnames.format.events   además HOVER / URL / CMD / SUGGEST / COPY (por defecto: solo OP)
 *
 * En estos sitios NO se resuelven placeholders de PAPI (un jugador podría pedir datos de otros).
 */
public final class FormatListener implements Listener {

    private static final String PERM = "customnames.format";
    private static final String EVENTS_PERM = "customnames.format.events";

    private final CustomNames plugin;
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    public FormatListener(CustomNames plugin) {
        this.plugin = plugin;
    }

    private boolean on(String key) {
        return plugin.getConfig().getBoolean("formatting." + key, true);
    }

    private boolean legacy() {
        return on("allow-legacy-codes");
    }

    private boolean events(Player p) {
        return on("events") && p.hasPermission(EVENTS_PERM);
    }

    // ------------------------------------------------------------------ chat

    /** 1) El mensaje que escribe el jugador. */
    @EventHandler(ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!on("chat") || !p.hasPermission(PERM)) {
            return;
        }
        boolean lg = legacy();
        String text = plain.serialize(e.message());
        if (FormatCore.hasTokens(text, lg)) {
            e.message(TextFormatter.format(text, lg, events(p)));
        }
    }

    /**
     * 2) La línea de chat ya renderizada (prefijo, formato, mensaje). Se envuelve el renderer
     * final, cuando los demás plugins de chat ya pusieron el suyo (MONITOR), y se procesan los
     * códigos que hayan quedado sin traducir, por ejemplo los del prefijo de Vault:
     * &x&F&F&0&0&0&0 o &#rrggbb.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChatRender(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (!on("chat") || !p.hasPermission(PERM)) {
            return;
        }
        boolean lg = legacy();
        boolean ev = events(p);
        ChatRenderer original = e.renderer();
        e.renderer((source, name, message, viewer) ->
                TextFormatter.process(original.render(source, name, message, viewer), lg, ev));
    }

    // ------------------------------------------------------------------ carteles

    @EventHandler(ignoreCancelled = true)
    public void onSign(SignChangeEvent e) {
        Player p = e.getPlayer();
        if (!on("signs") || !p.hasPermission(PERM)) {
            return;
        }
        boolean lg = legacy();

        List<String> texts = new ArrayList<>();
        boolean any = false;
        for (Component line : e.lines()) {
            String t = line == null ? "" : plain.serialize(line);
            texts.add(t);
            if (FormatCore.hasTokens(t, lg)) {
                any = true;
            }
        }
        if (!any) {
            return;
        }

        // Las 4 líneas se leen como un solo texto: un color o degradado puede empezar en una
        // línea y terminar en otra, así no hace falta repetir los tags en cada línea.
        List<Component> formatted = TextFormatter.formatLines(texts, lg, events(p));
        for (int i = 0; i < formatted.size(); i++) {
            e.line(i, formatted.get(i));
        }
    }

    // ------------------------------------------------------------------ yunque

    @EventHandler
    public void onAnvil(PrepareAnvilEvent e) {
        if (!on("anvil") || !e.getView().getPlayer().hasPermission(PERM)) {
            return;
        }
        ItemStack result = e.getResult();
        if (result == null || !result.hasItemMeta()) {
            return;
        }
        ItemMeta meta = result.getItemMeta();
        Component name = meta.displayName();
        if (name == null) {
            return;
        }
        boolean lg = legacy();
        String text = plain.serialize(name);
        if (!FormatCore.hasTokens(text, lg)) {
            return;
        }
        meta.displayName(TextFormatter.format(text, lg)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        result.setItemMeta(meta);
        e.setResult(result);
    }

    // ------------------------------------------------------------------ libros

    @EventHandler(ignoreCancelled = true)
    public void onBook(PlayerEditBookEvent e) {
        // Solo los libros firmados guardan componentes; un libro sin firmar es texto plano.
        Player p = e.getPlayer();
        if (!on("books") || !e.isSigning() || !p.hasPermission(PERM)) {
            return;
        }
        boolean lg = legacy();
        boolean ev = events(p);
        BookMeta meta = e.getNewBookMeta();
        List<Component> pages = new ArrayList<>();
        boolean changed = false;
        for (Component page : meta.pages()) {
            String text = plain.serialize(page);
            if (FormatCore.hasTokens(text, lg)) {
                pages.add(TextFormatter.format(text, lg, ev));
                changed = true;
            } else {
                pages.add(page);
            }
        }
        if (changed) {
            meta.pages(pages);
            e.setNewBookMeta(meta);
        }
    }
}
