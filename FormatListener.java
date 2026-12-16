package dev.customnames;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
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
 * Aplica {G:..} {RGB-G:..} {C:..} (y opcionalmente &-códigos) al texto que escriben
 * los jugadores: chat, carteles, yunque y libros firmados.
 *
 * En estos sitios NO se resuelven placeholders de PAPI (un jugador podría pedir datos
 * de otros): solo colores y degradados.
 */
public final class FormatListener implements Listener {

    private static final String PERM = "customnames.format";

    private final CustomNames plugin;
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();

    public FormatListener(CustomNames plugin) {
        this.plugin = plugin;
    }

    private boolean on(String key) {
        return plugin.getConfig().getBoolean("formatting." + key, true);
    }

    private boolean legacy() {
        return plugin.getConfig().getBoolean("formatting.allow-legacy-codes", true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!on("chat") || !e.getPlayer().hasPermission(PERM)) {
            return;
        }
        boolean lg = legacy();
        String text = plain.serialize(e.message());
        if (FormatCore.hasTokens(text, lg)) {
            e.message(TextFormatter.format(text, lg));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSign(SignChangeEvent e) {
        if (!on("signs") || !e.getPlayer().hasPermission(PERM)) {
            return;
        }
        boolean lg = legacy();
        for (int i = 0; i < 4; i++) {
            Component line = e.line(i);
            if (line == null) {
                continue;
            }
            String text = plain.serialize(line);
            if (FormatCore.hasTokens(text, lg)) {
                e.line(i, TextFormatter.format(text, lg));
            }
        }
    }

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

    @EventHandler(ignoreCancelled = true)
    public void onBook(PlayerEditBookEvent e) {
        // Solo los libros firmados guardan componentes; un libro sin firmar es texto plano.
        if (!on("books") || !e.isSigning() || !e.getPlayer().hasPermission(PERM)) {
            return;
        }
        boolean lg = legacy();
        BookMeta meta = e.getNewBookMeta();
        List<Component> pages = new ArrayList<>();
        boolean changed = false;
        for (Component page : meta.pages()) {
            String text = plain.serialize(page);
            if (FormatCore.hasTokens(text, lg)) {
                pages.add(TextFormatter.format(text, lg));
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
