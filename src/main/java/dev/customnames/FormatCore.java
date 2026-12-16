package dev.customnames;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser de formato sin dependencias externas.
 *
 * Sintaxis:
 *   {G:RED}Hola mundo!{G:BLUE}              degradado entre dos colores (el 1.º tag abre, el 2.º cierra)
 *   {RGB-G:0,255,0}hola{RGB-G:255,0,0}      degradado RGB (también se acepta RBG-G); admite #rrggbb
 *   {C:RED}Hola {C:BLUE}Mundo!              color sólido desde el tag hasta el siguiente {C:}
 *   {C:RESET}                               quita el color
 *   &a &l &#ff8800 ...                      códigos clásicos (opcional)
 */
public final class FormatCore {

    public static final int BOLD = 1;
    public static final int ITALIC = 2;
    public static final int UNDERLINED = 4;
    public static final int STRIKETHROUGH = 8;
    public static final int OBFUSCATED = 16;

    /** Un tramo de texto con un único estilo. rgb = -1 significa "sin color". */
    public record Run(String text, int rgb, int deco) {
    }

    private static final Pattern TAG =
            Pattern.compile("\\{(RGB-G|RBG-G|G|C):([^{}]*)\\}", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEGACY =
            Pattern.compile("[&§](?:#[0-9a-fA-F]{6}|[0-9a-fA-Fk-oK-OrRxX])");
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Pattern RGB = Pattern.compile("(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})");

    private static final Map<String, Integer> NAMES = new HashMap<>();

    static {
        NAMES.put("BLACK", 0x000000);
        NAMES.put("DARK_BLUE", 0x0000AA);
        NAMES.put("DARK_GREEN", 0x00AA00);
        NAMES.put("DARK_AQUA", 0x00AAAA);
        NAMES.put("DARK_RED", 0xAA0000);
        NAMES.put("DARK_PURPLE", 0xAA00AA);
        NAMES.put("GOLD", 0xFFAA00);
        NAMES.put("GRAY", 0xAAAAAA);
        NAMES.put("DARK_GRAY", 0x555555);
        NAMES.put("BLUE", 0x5555FF);
        NAMES.put("GREEN", 0x55FF55);
        NAMES.put("AQUA", 0x55FFFF);
        NAMES.put("RED", 0xFF5555);
        NAMES.put("LIGHT_PURPLE", 0xFF55FF);
        NAMES.put("YELLOW", 0xFFFF55);
        NAMES.put("WHITE", 0xFFFFFF);
        // alias
        NAMES.put("GREY", 0xAAAAAA);
        NAMES.put("DARK_GREY", 0x555555);
        NAMES.put("PURPLE", 0xAA00AA);
        NAMES.put("PINK", 0xFF55FF);
        NAMES.put("MAGENTA", 0xFF55FF);
        NAMES.put("ORANGE", 0xFFAA00);
        NAMES.put("CYAN", 0x55FFFF);
        NAMES.put("LIME", 0x55FF55);
    }

    private FormatCore() {
    }

    /** true si el texto contiene algún tag {G:..}/{C:..} o (si legacy) códigos &. */
    public static boolean hasTokens(String s, boolean legacy) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        return TAG.matcher(s).find() || (legacy && LEGACY.matcher(s).find());
    }

    /** Devuelve 0xRRGGBB o -1 si no es un color válido. Acepta nombre, #rrggbb o r,g,b. */
    public static int parseColor(String raw) {
        if (raw == null) {
            return -1;
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return -1;
        }
        if (HEX.matcher(s).matches()) {
            return Integer.parseInt(s.substring(1), 16);
        }
        Matcher m = RGB.matcher(s);
        if (m.matches()) {
            return (clamp(m.group(1)) << 16) | (clamp(m.group(2)) << 8) | clamp(m.group(3));
        }
        Integer v = NAMES.get(s.toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_'));
        return v == null ? -1 : v;
    }

    private static int clamp(String n) {
        return Math.min(255, Integer.parseInt(n));
    }

    public static List<Run> parse(String input, boolean legacy) {
        State st = new State(legacy);
        Matcher m = TAG.matcher(input);
        int pos = 0;
        while (m.find()) {
            st.text(input.substring(pos, m.start()));
            pos = m.end();

            String type = m.group(1).toUpperCase(Locale.ROOT);
            String arg = m.group(2);

            if (type.equals("C")) {
                String a = arg.trim();
                if (a.equalsIgnoreCase("RESET") || a.equalsIgnoreCase("R")) {
                    st.color = -1;
                    continue;
                }
                int c = parseColor(arg);
                if (c < 0) {
                    st.literal(m.group());
                } else {
                    st.color = c;
                }
            } else {
                int c = parseColor(arg);
                if (c < 0) {
                    st.literal(m.group());
                } else {
                    st.gradient(c);
                }
            }
        }
        st.text(input.substring(pos));
        return st.finish();
    }

    // ------------------------------------------------------------------

    private static final class State {
        final boolean legacy;
        final List<int[]> cells = new ArrayList<>(); // {codepoint, rgb, deco}
        int color = -1;
        int deco = 0;
        int gStart = -1; // color de apertura del degradado abierto, -1 si no hay
        int gIdx = 0;    // índice de la primera celda del degradado abierto

        State(boolean legacy) {
            this.legacy = legacy;
        }

        void gradient(int c) {
            if (gStart < 0) {
                gStart = c;
                gIdx = cells.size();
            } else {
                fill(gIdx, cells.size(), gStart, c);
                gStart = -1;
            }
        }

        void literal(String s) {
            for (int i = 0; i < s.length(); ) {
                int cp = s.codePointAt(i);
                cells.add(new int[]{cp, color, deco});
                i += Character.charCount(cp);
            }
        }

        void text(String s) {
            int i = 0;
            while (i < s.length()) {
                char ch = s.charAt(i);
                if (legacy && (ch == '&' || ch == '§') && i + 1 < s.length()) {
                    char n = s.charAt(i + 1);
                    // Formato hex de Spigot/Essentials/LuckPerms: &x&r&r&g&g&b&b (14 caracteres)
                    if (n == 'x' || n == 'X') {
                        int rgb = spigotHex(s, i + 2);
                        if (rgb >= 0) {
                            color = rgb;
                            deco = 0;
                            i += 14;
                            continue;
                        }
                    }
                    if (n == '#' && hex6(s, i + 2)) {
                        color = Integer.parseInt(s.substring(i + 2, i + 8), 16);
                        deco = 0;
                        i += 8;
                        continue;
                    }
                    int idx = "0123456789abcdef".indexOf(Character.toLowerCase(n));
                    if (idx >= 0) {
                        color = LEGACY_COLORS[idx];
                        deco = 0;
                        i += 2;
                        continue;
                    }
                    int d = switch (Character.toLowerCase(n)) {
                        case 'l' -> BOLD;
                        case 'o' -> ITALIC;
                        case 'n' -> UNDERLINED;
                        case 'm' -> STRIKETHROUGH;
                        case 'k' -> OBFUSCATED;
                        default -> 0;
                    };
                    if (d != 0) {
                        deco |= d;
                        i += 2;
                        continue;
                    }
                    if (Character.toLowerCase(n) == 'r') {
                        color = -1;
                        deco = 0;
                        i += 2;
                        continue;
                    }
                }
                int cp = s.codePointAt(i);
                cells.add(new int[]{cp, color, deco});
                i += Character.charCount(cp);
            }
        }

        /** Lee seis pares (&|§)+dígito a partir de 'from'. Devuelve 0xRRGGBB o -1. */
        private static int spigotHex(String s, int from) {
            if (from + 12 > s.length()) {
                return -1;
            }
            int rgb = 0;
            for (int k = 0; k < 6; k++) {
                char sep = s.charAt(from + k * 2);
                int d = Character.digit(s.charAt(from + k * 2 + 1), 16);
                if ((sep != '&' && sep != '§') || d < 0) {
                    return -1;
                }
                rgb = (rgb << 4) | d;
            }
            return rgb;
        }

        private static boolean hex6(String s, int from) {
            if (from + 6 > s.length()) {
                return false;
            }
            for (int k = from; k < from + 6; k++) {
                if (Character.digit(s.charAt(k), 16) < 0) {
                    return false;
                }
            }
            return true;
        }

        void fill(int from, int to, int a, int b) {
            int n = to - from;
            for (int k = 0; k < n; k++) {
                double t = n <= 1 ? 0.0 : (double) k / (n - 1);
                int r = lerp((a >> 16) & 0xFF, (b >> 16) & 0xFF, t);
                int g = lerp((a >> 8) & 0xFF, (b >> 8) & 0xFF, t);
                int bl = lerp(a & 0xFF, b & 0xFF, t);
                cells.get(from + k)[1] = (r << 16) | (g << 8) | bl;
            }
        }

        static int lerp(int x, int y, double t) {
            return (int) Math.round(x + (y - x) * t);
        }

        List<Run> finish() {
            if (gStart >= 0) { // degradado sin cerrar: color sólido
                for (int k = gIdx; k < cells.size(); k++) {
                    cells.get(k)[1] = gStart;
                }
                gStart = -1;
            }
            List<Run> runs = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            int cr = -1;
            int cd = 0;
            boolean has = false;
            for (int[] c : cells) {
                if (has && (c[1] != cr || c[2] != cd)) {
                    runs.add(new Run(sb.toString(), cr, cd));
                    sb.setLength(0);
                }
                cr = c[1];
                cd = c[2];
                has = true;
                sb.appendCodePoint(c[0]);
            }
            if (has) {
                runs.add(new Run(sb.toString(), cr, cd));
            }
            return runs;
        }
    }

    private static final int[] LEGACY_COLORS = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };
}
