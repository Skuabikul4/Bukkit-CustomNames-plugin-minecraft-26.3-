package dev.customnames;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.List;

/** Convierte el resultado de {@link FormatCore} en un Component de Adventure. */
public final class TextFormatter {

    private TextFormatter() {
    }

    public static Component format(String input, boolean legacy) {
        List<FormatCore.Run> runs = FormatCore.parse(input, legacy);
        TextComponent.Builder out = Component.text();
        for (FormatCore.Run r : runs) {
            Style.Builder style = Style.style();
            if (r.rgb() >= 0) {
                style.color(TextColor.color(r.rgb()));
            }
            if ((r.deco() & FormatCore.BOLD) != 0) {
                style.decoration(TextDecoration.BOLD, true);
            }
            if ((r.deco() & FormatCore.ITALIC) != 0) {
                style.decoration(TextDecoration.ITALIC, true);
            }
            if ((r.deco() & FormatCore.UNDERLINED) != 0) {
                style.decoration(TextDecoration.UNDERLINED, true);
            }
            if ((r.deco() & FormatCore.STRIKETHROUGH) != 0) {
                style.decoration(TextDecoration.STRIKETHROUGH, true);
            }
            if ((r.deco() & FormatCore.OBFUSCATED) != 0) {
                style.decoration(TextDecoration.OBFUSCATED, true);
            }
            out.append(Component.text(r.text(), style.build()));
        }
        return out.build();
    }
}
