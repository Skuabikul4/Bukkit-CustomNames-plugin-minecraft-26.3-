package dev.customnames;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser de formato sin dependencias externas.
 *
 * Colores:    &lt;RED&gt;  &lt;#ff8800&gt;  &lt;C:RED&gt;  &lt;C:255,0,0&gt;   (cierra con &lt;/C&gt; o &lt;RESET&gt;)
 * Degradados: &lt;G:RED&gt;texto&lt;G:BLUE&gt;   &lt;RGB-G:0,255,0&gt;texto&lt;RGB-G:255,0,0&gt;   &lt;RAINBOW&gt;texto&lt;/RAINBOW&gt;
 * Estilos:    &lt;B&gt; &lt;I&gt; &lt;U&gt; &lt;S&gt; &lt;O&gt;  (se cierran con &lt;/B&gt; etc.)  &lt;RESET&gt;  &lt;BR&gt;
 * Extras:     &lt;HOVER:texto&gt;..&lt;/HOVER&gt;  &lt;URL:enlace&gt;..&lt;/URL&gt;  &lt;CMD:/comando&gt;..&lt;/CMD&gt;
 *             &lt;SUGGEST:/comando&gt;  &lt;COPY:texto&gt;  &lt;FONT:alt&gt;
 * Clásicos:   &amp;a &amp;l &amp;#ff8800 &amp;x&amp;f&amp;f&amp;0&amp;0&amp;0&amp;0 (opcional)
 */
public final class FormatCore {

    public static final int BOLD = 1;
    public static final int ITALIC = 2;
    public static final int UNDERLINED = 4;
    public static final int STRIKETHROUGH = 8;
    public static final int OBFUSCATED = 16;

    /** Hover / clic / fuente de un tramo. clickType: url, cmd, suggest o copy. */
    public record Extra(String hover, String clickType, String clickValue, String font) {
    }

    /** Un tramo de texto con un único estilo. rgb = -1 significa "sin color". */
    public record Run(String text, int rgb, int deco, Extra extra) {
    }

    private static final Pattern TAG =
            Pattern.compile("<(/?)([A-Za-z#][A-Za-z0-9_#-]*)(?::([^<>\\n]*))?>");
    private static final String LEGACY_RX = "[&§](?:#[0-9a-fA-F]{6}|[0-9a-fA-FxXk-oK-OrR])";
    private static final Pattern LEGACY = Pattern.compile(LEGACY_RX);
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Pattern RGB = Pattern.compile("(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})");
    private static final Pattern FONT_RX = Pattern.compile("[a-z0-9_.-]+(?::[a-z0-9_./-]+)?");

    private static final Map<String, Integer> NAMES = new LinkedHashMap<>();
    private static final Map<String, Integer> DECOS = new LinkedHashMap<>();
    private static final List<String> KEYWORDS = List.of(
            "C", "COLOR", "COLOUR", "G", "GRADIENT", "RGB-G", "RBG-G", "RAINBOW",
            "RESET", "R", "BR", "NEWLINE", "N", "HOVER", "URL", "CMD", "SUGGEST", "COPY", "FONT");

    /** Cualquier tag conocido (no confunde con texto normal como "<Steve>"). */
    private static final Pattern KNOWN;
    private static final Pattern WHOLE_TAGS;
    private static final Pattern WHOLE_ANY;

    private static void c(String name, int rgb) {
        NAMES.put(name, rgb);
    }

    static {
        // Colores de Minecraft
        c("BLACK", 0x000000);
        c("DARK_BLUE", 0x0000AA);
        c("DARK_GREEN", 0x00AA00);
        c("DARK_AQUA", 0x00AAAA);
        c("DARK_RED", 0xAA0000);
        c("DARK_PURPLE", 0xAA00AA);
        c("GOLD", 0xFFAA00);
        c("GRAY", 0xAAAAAA);
        c("DARK_GRAY", 0x555555);
        c("BLUE", 0x5555FF);
        c("GREEN", 0x55FF55);
        c("AQUA", 0x55FFFF);
        c("RED", 0xFF5555);
        c("LIGHT_PURPLE", 0xFF55FF);
        c("YELLOW", 0xFFFF55);
        c("WHITE", 0xFFFFFF);
        // Alias
        c("GREY", 0xAAAAAA);
        c("DARK_GREY", 0x555555);
        c("PURPLE", 0xAA00AA);
        c("PINK", 0xFF55FF);
        c("MAGENTA", 0xFF55FF);
        c("ORANGE", 0xFFAA00);
        c("CYAN", 0x55FFFF);
        c("LIME", 0x55FF55);
        // Colores puros
        c("PURE_RED", 0xFF0000);
        c("PURE_GREEN", 0x00FF00);
        c("PURE_BLUE", 0x0000FF);
        c("PURE_YELLOW", 0xFFFF00);
        // Rojos y rosas
        c("CRIMSON", 0xDC143C);
        c("SCARLET", 0xFF2400);
        c("RUBY", 0xE0115F);
        c("MAROON", 0x800000);
        c("ROSE", 0xFF007F);
        c("HOT_PINK", 0xFF69B4);
        c("FUCHSIA", 0xFF00FF);
        c("SALMON", 0xFA8072);
        c("CORAL", 0xFF7F50);
        // Naranjas, amarillos y tierra
        c("DARK_ORANGE", 0xFF8C00);
        c("AMBER", 0xFFBF00);
        c("GOLDEN", 0xFFD700);
        c("MUSTARD", 0xFFDB58);
        c("LEMON", 0xFFF44F);
        c("PEACH", 0xFFDAB9);
        c("CREAM", 0xFFFDD0);
        c("IVORY", 0xFFFFF0);
        c("BEIGE", 0xF5F5DC);
        c("KHAKI", 0xF0E68C);
        c("SAND", 0xC2B280);
        c("TAN", 0xD2B48C);
        c("BRONZE", 0xCD7F32);
        c("COPPER", 0xB87333);
        c("CHOCOLATE", 0xD2691E);
        c("BROWN", 0x8B4513);
        // Verdes
        c("OLIVE", 0x808000);
        c("FOREST", 0x228B22);
        c("LIME_GREEN", 0x32CD32);
        c("LIGHT_GREEN", 0x90EE90);
        c("EMERALD", 0x50C878);
        c("JADE", 0x00A86B);
        c("MINT", 0x98FF98);
        c("NEON_GREEN", 0x39FF14);
        // Azules y cianes
        c("TEAL", 0x008080);
        c("TURQUOISE", 0x40E0D0);
        c("AQUAMARINE", 0x7FFFD4);
        c("SKY", 0x87CEEB);
        c("SKY_BLUE", 0x87CEEB);
        c("LIGHT_BLUE", 0xADD8E6);
        c("AZURE", 0x007FFF);
        c("COBALT", 0x0047AB);
        c("SAPPHIRE", 0x0F52BA);
        c("NAVY", 0x000080);
        c("NEON_BLUE", 0x1F51FF);
        // Morados
        c("INDIGO", 0x4B0082);
        c("VIOLET", 0x8F00FF);
        c("PLUM", 0x8E4585);
        c("ORCHID", 0xDA70D6);
        c("LILAC", 0xC8A2C8);
        c("LAVENDER", 0xE6E6FA);
        // Grises
        c("SILVER", 0xC0C0C0);
        c("LIGHT_GRAY", 0xD3D3D3);
        c("LIGHT_GREY", 0xD3D3D3);
        c("SLATE", 0x708090);
        c("CHARCOAL", 0x36454F);
        c("SNOW", 0xFFFAFA);
        // Más tonos
        c("FIREBRICK", 0xB22222);
        c("TOMATO", 0xFF6347);
        c("ORANGE_RED", 0xFF4500);
        c("GOLDENROD", 0xDAA520);
        c("SIENNA", 0xA0522D);
        c("WHEAT", 0xF5DEB3);
        c("BLUSH", 0xDE5D83);
        c("DEEP_PINK", 0xFF1493);
        c("CHARTREUSE", 0x7FFF00);
        c("SPRING_GREEN", 0x00FF7F);
        c("SEA_GREEN", 0x2E8B57);
        c("DARK_CYAN", 0x008B8B);
        c("DEEP_SKY_BLUE", 0x00BFFF);
        c("DODGER_BLUE", 0x1E90FF);
        c("ROYAL_BLUE", 0x4169E1);
        c("STEEL_BLUE", 0x4682B4);
        c("MIDNIGHT_BLUE", 0x191970);
        c("DARK_MAGENTA", 0x8B008B);
        c("DARK_VIOLET", 0x9400D3);
        c("MAUVE", 0xE0B0FF);
        c("PERIWINKLE", 0xCCCCFF);
        c("ICE", 0xD6F6FF);

        // Estilos
        DECOS.put("B", BOLD);
        DECOS.put("BOLD", BOLD);
        DECOS.put("I", ITALIC);
        DECOS.put("ITALIC", ITALIC);
        DECOS.put("EM", ITALIC);
        DECOS.put("U", UNDERLINED);
        DECOS.put("UNDERLINE", UNDERLINED);
        DECOS.put("UNDERLINED", UNDERLINED);
        DECOS.put("S", STRIKETHROUGH);
        DECOS.put("ST", STRIKETHROUGH);
        DECOS.put("STRIKE", STRIKETHROUGH);
        DECOS.put("STRIKETHROUGH", STRIKETHROUGH);
        DECOS.put("O", OBFUSCATED);
        DECOS.put("OBF", OBFUSCATED);
        DECOS.put("OBFUSCATED", OBFUSCATED);
        DECOS.put("MAGIC", OBFUSCATED);

        StringBuilder alt = new StringBuilder();
        for (String k : KEYWORDS) {
            alt.append(k).append('|');
        }
        for (String k : DECOS.keySet()) {
            alt.append(k).append('|');
        }
        for (String k : NAMES.keySet()) {
            alt.append(k).append('|');
        }
        alt.append("#[0-9a-fA-F]{6}");
        String tagRx = "<(?:/?)(?:" + alt + ")(?::[^<>\\n]*)?>";

        KNOWN = Pattern.compile(tagRx, Pattern.CASE_INSENSITIVE);
        WHOLE_TAGS = Pattern.compile("(?s).*" + tagRx + ".*", Pattern.CASE_INSENSITIVE);
        WHOLE_ANY = Pattern.compile("(?s).*(?:" + tagRx + "|" + LEGACY_RX + ").*", Pattern.CASE_INSENSITIVE);
    }

    private FormatCore() {
    }

    /** Nombres de color disponibles (nombre → 0xRRGGBB), en orden de definición. */
    public static Map<String, Integer> colorNames() {
        return Collections.unmodifiableMap(NAMES);
    }

    /** true si el texto contiene algún tag conocido o (si legacy) códigos &. */
    public static boolean hasTokens(String s, boolean legacy) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        return KNOWN.matcher(s).find() || (legacy && LEGACY.matcher(s).find());
    }

    /** Patrón que coincide con TODO un texto que contenga tags/códigos (para Component#replaceText). */
    public static Pattern wholeTextPattern(boolean legacy) {
        return legacy ? WHOLE_ANY : WHOLE_TAGS;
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
        return parse(input, legacy, false);
    }

    /**
     * @param legacy habilita &-códigos
     * @param events habilita HOVER / URL / CMD / SUGGEST / COPY. Si es false esos tags se descartan
     *               (el texto de dentro se conserva).
     */
    public static List<Run> parse(String input, boolean legacy, boolean events) {
        State st = new State(legacy, events);
        Matcher m = TAG.matcher(input);
        int pos = 0;
        while (m.find()) {
            st.text(input.substring(pos, m.start()));
            pos = m.end();
            if (!st.tag(m.group(2).toUpperCase(Locale.ROOT), !m.group(1).isEmpty(), m.group(3))) {
                st.literal(m.group());
            }
        }
        st.text(input.substring(pos));
        return st.finish();
    }

    // ------------------------------------------------------------------

    private static final class Cell {
        final int cp;
        int rgb;
        final int deco;
        final Extra ex;

        Cell(int cp, int rgb, int deco, Extra ex) {
            this.cp = cp;
            this.rgb = rgb;
            this.deco = deco;
            this.ex = ex;
        }
    }

    private static final class State {
        final boolean legacy;
        final boolean events;
        final List<Cell> cells = new ArrayList<>();

        int color = -1;
        int deco = 0;
        String hover;
        String clickType;
        String clickValue;
        String font;
        Extra ex;

        int gKind = 0;   // 0 ninguno, 1 degradado, 2 arcoíris
        int gStart = -1;
        int gIdx = 0;
        int gPhase = 0;

        State(boolean legacy, boolean events) {
            this.legacy = legacy;
            this.events = events;
        }

        // ---------------------------------------------------------- tags

        boolean tag(String name, boolean closing, String arg) {
            Integer d = DECOS.get(name);
            if (d != null) {
                if (arg != null) {
                    return false;
                }
                deco = closing ? (deco & ~d) : (deco | d);
                return true;
            }
            return switch (name) {
                case "C", "COLOR", "COLOUR" -> colorTag(closing, arg);
                case "G", "GRADIENT", "RGB-G", "RBG-G" -> gradientTag(closing, arg);
                case "RAINBOW" -> rainbowTag(closing, arg);
                case "RESET", "R" -> resetTag(arg);
                case "BR", "NEWLINE", "N" -> newlineTag(arg);
                case "HOVER", "URL", "CMD", "SUGGEST", "COPY", "FONT" -> extraTag(name, closing, arg);
                default -> bareColorTag(name, closing, arg);
            };
        }

        private boolean colorTag(boolean closing, String arg) {
            if (closing) {
                color = -1;
                return true;
            }
            if (arg == null) {
                return false;
            }
            String a = arg.trim();
            if (a.equalsIgnoreCase("RESET") || a.equalsIgnoreCase("R")) {
                color = -1;
                return true;
            }
            int c = parseColor(a);
            if (c < 0) {
                return false;
            }
            color = c;
            return true;
        }

        private boolean bareColorTag(String name, boolean closing, String arg) {
            if (arg != null) {
                return false;
            }
            int c = parseColor(name);
            if (c < 0) {
                return false;
            }
            color = closing ? -1 : c;
            return true;
        }

        private boolean gradientTag(boolean closing, String arg) {
            if (closing) {
                if (gKind == 1) {
                    fill(gIdx, cells.size(), gStart, gStart);
                    gKind = 0;
                } else if (gKind == 2) {
                    rainbow(gIdx, cells.size(), gPhase);
                    gKind = 0;
                }
                return true;
            }
            int c = parseColor(arg);
            if (c < 0) {
                return false;
            }
            if (gKind == 1) {
                fill(gIdx, cells.size(), gStart, c);
                gKind = 0;
            } else {
                endGradient();
                gKind = 1;
                gStart = c;
                gIdx = cells.size();
            }
            return true;
        }

        private boolean rainbowTag(boolean closing, String arg) {
            if (closing) {
                if (gKind == 2) {
                    rainbow(gIdx, cells.size(), gPhase);
                    gKind = 0;
                }
                return true;
            }
            int phase = 0;
            if (arg != null && !arg.isBlank()) {
                try {
                    phase = Integer.parseInt(arg.trim());
                } catch (NumberFormatException e) {
                    return false;
                }
            }
            endGradient();
            gKind = 2;
            gIdx = cells.size();
            gPhase = phase;
            return true;
        }

        private boolean resetTag(String arg) {
            if (arg != null) {
                return false;
            }
            endGradient();
            color = -1;
            deco = 0;
            hover = null;
            clickType = null;
            clickValue = null;
            font = null;
            rebuild();
            return true;
        }

        private boolean newlineTag(String arg) {
            if (arg != null) {
                return false;
            }
            cells.add(new Cell('\n', color, deco, ex));
            return true;
        }

        private boolean extraTag(String name, boolean closing, String arg) {
            if (closing) {
                switch (name) {
                    case "HOVER" -> hover = null;
                    case "FONT" -> font = null;
                    default -> {
                        clickType = null;
                        clickValue = null;
                    }
                }
                rebuild();
                return true;
            }
            if (arg == null || arg.isBlank()) {
                return false;
            }
            switch (name) {
                case "HOVER" -> {
                    if (events) {
                        hover = arg;
                    }
                }
                case "URL" -> {
                    String u = arg.trim();
                    if (!u.contains("://")) {
                        u = "https://" + u;
                    }
                    String low = u.toLowerCase(Locale.ROOT);
                    boolean okScheme = low.startsWith("http://") || low.startsWith("https://");
                    if (!okScheme || u.matches(".*\\s.*")) {
                        return false;
                    }
                    if (events) {
                        clickType = "url";
                        clickValue = u;
                    }
                }
                case "CMD", "SUGGEST" -> {
                    String v = arg.trim();
                    if (!v.startsWith("/")) {
                        v = "/" + v;
                    }
                    if (events) {
                        clickType = name.equals("CMD") ? "cmd" : "suggest";
                        clickValue = v;
                    }
                }
                case "COPY" -> {
                    if (events) {
                        clickType = "copy";
                        clickValue = arg;
                    }
                }
                case "FONT" -> {
                    String f = arg.trim().toLowerCase(Locale.ROOT);
                    if (!FONT_RX.matcher(f).matches()) {
                        return false;
                    }
                    font = f.contains(":") ? f : "minecraft:" + f;
                }
                default -> {
                    return false;
                }
            }
            rebuild();
            return true;
        }

        private void rebuild() {
            if (hover == null && clickType == null && font == null) {
                ex = null;
            } else {
                ex = new Extra(hover, clickType, clickValue, font);
            }
        }

        // ---------------------------------------------------------- texto

        void literal(String s) {
            for (int i = 0; i < s.length(); ) {
                int cp = s.codePointAt(i);
                cells.add(new Cell(cp, color, deco, ex));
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
                cells.add(new Cell(cp, color, deco, ex));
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

        // ---------------------------------------------------------- degradados

        private static boolean visible(Cell c) {
            return c.cp != '\n';
        }

        /** Cierra un degradado/arcoíris que quedó abierto (sin tag de cierre). */
        void endGradient() {
            if (gKind == 1) {
                fill(gIdx, cells.size(), gStart, gStart);
            } else if (gKind == 2) {
                rainbow(gIdx, cells.size(), gPhase);
            }
            gKind = 0;
        }

        void fill(int from, int to, int a, int b) {
            int n = 0;
            for (int k = from; k < to; k++) {
                if (visible(cells.get(k))) {
                    n++;
                }
            }
            int i = 0;
            for (int k = from; k < to; k++) {
                Cell cell = cells.get(k);
                if (!visible(cell)) {
                    continue;
                }
                double t = n <= 1 ? 0.0 : (double) i / (n - 1);
                int r = lerp((a >> 16) & 0xFF, (b >> 16) & 0xFF, t);
                int g = lerp((a >> 8) & 0xFF, (b >> 8) & 0xFF, t);
                int bl = lerp(a & 0xFF, b & 0xFF, t);
                cell.rgb = (r << 16) | (g << 8) | bl;
                i++;
            }
        }

        void rainbow(int from, int to, int phaseDeg) {
            int n = 0;
            for (int k = from; k < to; k++) {
                if (visible(cells.get(k))) {
                    n++;
                }
            }
            double offset = (((phaseDeg % 360) + 360) % 360) / 360.0;
            int i = 0;
            for (int k = from; k < to; k++) {
                Cell cell = cells.get(k);
                if (!visible(cell)) {
                    continue;
                }
                double h = (offset + (n <= 1 ? 0.0 : (double) i / n)) % 1.0;
                cell.rgb = hsv(h, 0.85, 1.0);
                i++;
            }
        }

        static int lerp(int x, int y, double t) {
            return (int) Math.round(x + (y - x) * t);
        }

        static int hsv(double h, double s, double v) {
            double r;
            double g;
            double b;
            double h6 = h * 6.0;
            int i = (int) Math.floor(h6);
            double f = h6 - i;
            double p = v * (1 - s);
            double q = v * (1 - f * s);
            double t = v * (1 - (1 - f) * s);
            switch (((i % 6) + 6) % 6) {
                case 0 -> {
                    r = v;
                    g = t;
                    b = p;
                }
                case 1 -> {
                    r = q;
                    g = v;
                    b = p;
                }
                case 2 -> {
                    r = p;
                    g = v;
                    b = t;
                }
                case 3 -> {
                    r = p;
                    g = q;
                    b = v;
                }
                case 4 -> {
                    r = t;
                    g = p;
                    b = v;
                }
                default -> {
                    r = v;
                    g = p;
                    b = q;
                }
            }
            return ((int) Math.round(r * 255) << 16) | ((int) Math.round(g * 255) << 8) | (int) Math.round(b * 255);
        }

        // ---------------------------------------------------------- salida

        List<Run> finish() {
            endGradient();
            List<Run> runs = new ArrayList<>();
            StringBuilder sb = new StringBuilder();
            int cr = -1;
            int cd = 0;
            Extra ce = null;
            boolean has = false;
            for (Cell c : cells) {
                if (has && (c.rgb != cr || c.deco != cd || !Objects.equals(c.ex, ce))) {
                    runs.add(new Run(sb.toString(), cr, cd, ce));
                    sb.setLength(0);
                }
                cr = c.rgb;
                cd = c.deco;
                ce = c.ex;
                has = true;
                sb.appendCodePoint(c.cp);
            }
            if (has) {
                runs.add(new Run(sb.toString(), cr, cd, ce));
            }
            return runs;
        }
    }

    private static final int[] LEGACY_COLORS = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };
}
