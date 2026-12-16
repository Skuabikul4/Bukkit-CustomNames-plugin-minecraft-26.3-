package dev.customnames;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.ArrayList;
import java.util.List;

/** Convierte el resultado de {@link FormatCore} en Components de Adventure. */
public final class TextFormatter {

    private TextFormatter() {
    }

    /** Sin eventos (hover/clic): para nametags, yunque, etc. */
    public static Component format(String input, boolean legacy) {
        return format(input, legacy, false);
    }

    public static Component format(String input, boolean legacy, boolean events) {
        TextComponent.Builder out = Component.text();
        for (FormatCore.Run r : FormatCore.parse(input, legacy, events)) {
            out.append(Component.text(r.text(), style(r, legacy)));
        }
        return out.build();
    }

    /**
     * Formatea varias líneas como un solo texto: los colores, estilos y degradados continúan
     * de una línea a la siguiente (útil en carteles, donde cada línea es muy corta).
     */
    public static List<Component> formatLines(List<String> lines, boolean legacy, boolean events) {
        List<TextComponent.Builder> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            out.add(Component.text());
        }
        int idx = 0;
        for (FormatCore.Run r : FormatCore.parse(String.join("\n", lines), legacy, events)) {
            Style style = style(r, legacy);
            String[] parts = r.text().split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    idx = Math.min(idx + 1, out.size() - 1);
                }
                if (!parts[i].isEmpty()) {
                    out.get(idx).append(Component.text(parts[i], style));
                }
            }
        }
        List<Component> result = new ArrayList<>();
        for (TextComponent.Builder b : out) {
            result.add(b.build());
        }
        return result;
    }

    /**
     * Procesa un Component ya construido (por ejemplo la línea de chat completa): todo texto que
     * contenga tags o códigos & se reemplaza por su versión con formato. Respeta el estilo del
     * nodo original, los hijos y los argumentos de componentes traducibles.
     */
    public static Component process(Component component, boolean legacy, boolean events) {
        return component.replaceText(cfg -> cfg
                .match(FormatCore.wholeTextPattern(legacy))
                .replacement((match, builder) -> format(match.group(), legacy, events)));
    }

    private static Style style(FormatCore.Run r, boolean legacy) {
        Style.Builder sb = Style.style();
        if (r.rgb() >= 0) {
            sb.color(TextColor.color(r.rgb()));
        }
        if ((r.deco() & FormatCore.BOLD) != 0) {
            sb.decoration(TextDecoration.BOLD, true);
        }
        if ((r.deco() & FormatCore.ITALIC) != 0) {
            sb.decoration(TextDecoration.ITALIC, true);
        }
        if ((r.deco() & FormatCore.UNDERLINED) != 0) {
            sb.decoration(TextDecoration.UNDERLINED, true);
        }
        if ((r.deco() & FormatCore.STRIKETHROUGH) != 0) {
            sb.decoration(TextDecoration.STRIKETHROUGH, true);
        }
        if ((r.deco() & FormatCore.OBFUSCATED) != 0) {
            sb.decoration(TextDecoration.OBFUSCATED, true);
        }

        FormatCore.Extra ex = r.extra();
        if (ex != null) {
            if (ex.hover() != null) {
                sb.hoverEvent(HoverEvent.showText(format(ex.hover(), legacy, false)));
            }
            if (ex.clickType() != null) {
                ClickEvent click = switch (ex.clickType()) {
                    case "url" -> ClickEvent.openUrl(ex.clickValue());
                    case "cmd" -> ClickEvent.runCommand(ex.clickValue());
                    case "suggest" -> ClickEvent.suggestCommand(ex.clickValue());
                    case "copy" -> ClickEvent.copyToClipboard(ex.clickValue());
                    default -> null;
                };
                if (click != null) {
                    sb.clickEvent(click);
                }
            }
            if (ex.font() != null) {
                try {
                    sb.font(Key.key(ex.font()));
                } catch (RuntimeException ignored) {
                    // fuente con formato inválido: se ignora
                }
            }
        }
        return sb.build();
    }
}
