package dev.minesource.sourcecosmetics;

import org.bukkit.Material;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Generador de estilos: colores, degradados, decoraciones y símbolos para la configuración rápida. */
final class Styler {

    /** Estilo MiniMessage: etiqueta de apertura, de cierre y primer color (#rrggbb). */
    record Spec(String open, String close, String hex) {
    }

    private static final String[] PAIRS = {
            "#f43f5e:#f59e0b", "#8b5cf6:#22d3ee", "#22c55e:#06b6d4", "#f97316:#eab308",
            "#ec4899:#8b5cf6", "#3b82f6:#06b6d4", "#ef4444:#f97316", "#10b981:#84cc16",
            "#a855f7:#ec4899", "#0ea5e9:#6366f1", "#facc15:#f97316", "#14b8a6:#3b82f6",
            "#e11d48:#7c3aed", "#84cc16:#22c55e", "#f472b6:#fb7185", "#38bdf8:#818cf8",
            "#ff6b6b:#ffd166", "#06d6a0:#118ab2", "#8338ec:#ff006e", "#3a86ff:#ffbe0b",
            "#00f5d4:#00bbf9", "#fee440:#f15bb5", "#9b5de5:#00f5d4", "#fb5607:#ffbe0b",
            "#c77dff:#ffafcc", "#80ffdb:#5390d9", "#ff4d6d:#c9184a", "#fca311:#e5e5e5"
    };

    private static final String[][] BRACKETS = {
            {"[", "]"}, {"❰", "❱"}, {"«", "»"}, {"⟦", "⟧"}, {"⌈", "⌉"}, {"(", ")"}, {"✦ ", " ✦"}
    };

    private static final Map<String, String> NAMED = Map.ofEntries(
            Map.entry("black", "#000000"), Map.entry("dark_blue", "#0000aa"), Map.entry("dark_green", "#00aa00"),
            Map.entry("dark_aqua", "#00aaaa"), Map.entry("dark_red", "#aa0000"), Map.entry("dark_purple", "#aa00aa"),
            Map.entry("gold", "#ffaa00"), Map.entry("gray", "#aaaaaa"), Map.entry("dark_gray", "#555555"),
            Map.entry("blue", "#5555ff"), Map.entry("green", "#55ff55"), Map.entry("aqua", "#55ffff"),
            Map.entry("red", "#ff5555"), Map.entry("light_purple", "#ff55ff"), Map.entry("yellow", "#ffff55"),
            Map.entry("white", "#ffffff"),
            Map.entry("negro", "#000000"), Map.entry("azul", "#5555ff"), Map.entry("azul_oscuro", "#0000aa"),
            Map.entry("verde", "#55ff55"), Map.entry("verde_oscuro", "#00aa00"), Map.entry("celeste", "#55ffff"),
            Map.entry("cian", "#00aaaa"), Map.entry("rojo", "#ff5555"), Map.entry("rojo_oscuro", "#aa0000"),
            Map.entry("morado", "#aa00aa"), Map.entry("rosa", "#ff55ff"), Map.entry("dorado", "#ffaa00"),
            Map.entry("naranja", "#ff8800"), Map.entry("amarillo", "#ffff55"), Map.entry("gris", "#aaaaaa"),
            Map.entry("gris_oscuro", "#555555"), Map.entry("blanco", "#ffffff"),
            Map.entry("orange", "#ff8800"), Map.entry("pink", "#ff55ff"), Map.entry("purple", "#aa00aa"),
            Map.entry("cyan", "#00aaaa"), Map.entry("lime", "#84cc16"), Map.entry("brown", "#835432"),
            Map.entry("light_blue", "#3ab3da"), Map.entry("light_gray", "#9d9d97"),
            Map.entry("magenta", "#c74ebd"), Map.entry("dark_orange", "#c65b00"),
            Map.entry("turquoise", "#40e0d0"), Map.entry("coral", "#ff7f50"),
            Map.entry("lavender", "#b57edc"), Map.entry("mint", "#98ffcc"),
            Map.entry("crimson", "#dc143c"), Map.entry("indigo", "#4b0082"), Map.entry("teal", "#008080"));

    private static final String[] DYE = {"WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
            "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"};
    private static final int[] DYE_RGB = {0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
            0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21};

    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀsᴛᴜᴠᴡxʏᴢ";

    private Styler() {
    }

    // ------------------------------------------------------------ colores

    /** Convierte "#rrggbb", "rrggbb" o un nombre (en/es) a "#rrggbb"; null si no es un color. */
    static String hex(String s) {
        if (s == null) return null;
        String c = s.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (c.matches("#[0-9a-f]{6}")) return c;
        if (c.matches("[0-9a-f]{6}")) return "#" + c;
        return NAMED.get(c);
    }

    private static Spec gradient(String pair) {
        String[] p = pair.split(":");
        return new Spec("<gradient:" + p[0] + ":" + p[1] + ">", "</gradient>", p[0]);
    }

    /** Interpreta "a > b", "#hex", "rainbow"; si está vacío elige una combinación según la semilla. */
    static Spec spec(String colors, int seed) {
        if (colors == null || colors.isBlank()) return gradient(PAIRS[Math.floorMod(seed, PAIRS.length)]);
        String c = colors.trim().toLowerCase(Locale.ROOT);
        if (c.equals("rainbow") || c.equals("arcoiris") || c.equals("arcoíris")) {
            return new Spec("<rainbow>", "</rainbow>", "#ff5555");
        }
        List<String> hexes = new ArrayList<>();
        for (String part : c.split("\\s*>\\s*")) {
            String h = hex(part);
            if (h != null) hexes.add(h);
        }
        if (hexes.isEmpty()) return spec(null, seed);
        if (hexes.size() == 1) return new Spec("<" + hexes.get(0) + ">", "</" + hexes.get(0) + ">", hexes.get(0));
        return new Spec("<gradient:" + String.join(":", hexes) + ">", "</gradient>", hexes.get(0));
    }

    static String wrap(Spec sp, String text, boolean bold) {
        return sp.open() + (bold ? "<bold>" : "") + text + (bold ? "</bold>" : "") + sp.close();
    }

    // ------------------------------------------------------------ rareza y precio

    static boolean isRarity(String s) {
        String k = s.toLowerCase(Locale.ROOT);
        return k.equals("common") || k.equals("rare") || k.equals("epic") || k.equals("legendary") || k.equals("mythic");
    }

    static String autoRarity(int h) {
        int r = Math.floorMod(h, 100);
        if (r < 45) return "common";
        if (r < 75) return "rare";
        if (r < 90) return "epic";
        if (r < 98) return "legendary";
        return "mythic";
    }

    static long multiplier(String rarity) {
        return switch (rarity) {
            case "rare" -> 2;
            case "epic" -> 4;
            case "legendary" -> 8;
            case "mythic" -> 16;
            default -> 1;
        };
    }

    // ------------------------------------------------------------ texto

    static String[] brackets(int seed) {
        return BRACKETS[Math.floorMod(seed, BRACKETS.length)];
    }

    static String smallCaps(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char ch : s.toCharArray()) {
            char lower = Character.toLowerCase(ch);
            sb.append(lower >= 'a' && lower <= 'z' ? SMALL_CAPS.charAt(lower - 'a') : ch);
        }
        return sb.toString();
    }

    /** Texto visible sin etiquetas MiniMessage, recortado. */
    static String plain(String s, int max) {
        String t = s.replaceAll("<[^>]*>", "").trim();
        return t.length() > max ? t.substring(0, max).trim() : t;
    }

    static String slug(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (n.length() > 24) n = n.substring(0, 24).replaceAll("-+$", "");
        return n.isEmpty() ? "item" : n;
    }

    // ------------------------------------------------------------ iconos

    private static String nearest(String hex) {
        int rgb = Integer.parseInt(hex.substring(1), 16);
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int best = 0;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < DYE_RGB.length; i++) {
            int dr = r - ((DYE_RGB[i] >> 16) & 255), dg = g - ((DYE_RGB[i] >> 8) & 255), db = b - (DYE_RGB[i] & 255);
            long d = (long) dr * dr + (long) dg * dg + (long) db * db;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return DYE[best];
    }

    static Material dye(String hex) {
        Material m = Material.matchMaterial(nearest(hex) + "_DYE");
        return m != null ? m : Material.WHITE_DYE;
    }

    static Material wool(String hex) {
        Material m = Material.matchMaterial(nearest(hex) + "_WOOL");
        return m != null ? m : Material.WHITE_WOOL;
    }

    // ------------------------------------------------------------ valores por defecto (primer arranque)

    static List<String> defaults(CType t) {
        return switch (t) {
            case PREFIX -> List.of(); // Los nombres de rango son propios del servidor; no se inventan.
            case TAG -> List.of(
                    "✦ VIP ✦ | 350 | #ffb703 > #fb5607 | rare", "✧ MVP ✧ | 500 | #f72585 > #7209b7 | epic",
                    "⚡ PRO ⚡ | 450 | #00bbf9 > #4361ee | rare", "♛ REY ♛ | 900 | #ffd166 > #f77f00 | epic",
                    "♕ REINA ♕ | 900 | #ffafcc > #c9184a | epic", "☄ LEYENDA ☄ | 1500 | #f72585 > #7209b7 | legendary",
                    "✪ ÉLITE ✪ | 1200 | #80ffdb > #5390d9 | legendary", "☠ CAZADOR ☠ | 650 | #e63946 > #6a040f | rare",
                    "❖ GAMER ❖ | 250 | #06d6a0 > #118ab2 | common", "☘ SUERTE ☘ | 300 | #80b918 > #2b9348 | common",
                    "♨ FUEGO ♨ | 700 | #ff4d00 > #ffbe0b | rare", "❄ HIELO ❄ | 700 | #caf0f8 > #0077b6 | rare",
                    "☾ NOCTURNO ☾ | 800 | #240046 > #7b2cbf | epic", "☀ SOLAR ☀ | 800 | #ffba08 > #faa307 | epic",
                    "✿ FLORAL ✿ | 450 | #ff70a6 > #ff9770 | rare", "♬ MELODÍA ♬ | 500 | #9b5de5 > #f15bb5 | rare",
                    "⚓ MARINO ⚓ | 500 | #00b4d8 > #0077b6 | rare", "☁ NUBE ☁ | 300 | #e0fbfc > #98c1d9 | common",
                    "✧ AURORA ✧ | 1100 | #80ffdb > #9b5de5 | epic", "♢ GALAXIA ♢ | 1300 | #5a189a > #00b4d8 | legendary",
                    "☄ COMETA ☄ | 950 | #ff006e > #3a86ff | epic", "✹ NEÓN ✹ | 1000 | #39ff14 > #00f5ff | epic",
                    "⚔ GUERRERO ⚔ | 650 | #d00000 > #6a040f | rare", "♜ ESTRATEGA ♜ | 650 | #4361ee > #3a0ca3 | rare",
                    "✦ DIAMANTE ✦ | 1400 | #caf0f8 > #48cae4 | legendary", "✧ ESMERALDA ✧ | 1000 | #2dc653 > #007f5f | epic",
                    "♛ IMPERIAL ♛ | 1600 | #ffd60a > #9d0208 | legendary", "☯ ZEN ☯ | 500 | #b7e4c7 > #40916c | rare",
                    "⚡ RAYO ⚡ | 700 | #fff200 > #ff6d00 | rare", "✪ TITÁN ✪ | 1800 | #adb5bd > #495057 | legendary",
                    "❖ MÍSTICO ❖ | 1200 | #c77dff > #7b2cbf | epic", "♧ BOSQUE ♧ | 550 | #386641 > #a7c957 | rare",
                    "♨ MAGMA ♨ | 900 | #ff4800 > #9d0208 | epic", "❄ GLACIAR ❄ | 900 | #ade8f4 > #48cae4 | epic",
                    "✦ CRISTAL ✦ | 1000 | #e0aaff > #c8b6ff | epic", "☾ SOMBRA ☾ | 1100 | #343a40 > #6c757d | epic",
                    "✧ PRISMA ✧ | 1500 | rainbow | legendary", "♬ DJ ♬ | 500 | #f15bb5 > #fee440 | rare",
                    "☘ NATURA ☘ | 450 | #55a630 > #aacc00 | rare", "⚓ ABISMO ⚓ | 1200 | #03045e > #00b4d8 | epic",
                    "✪ SUPERNOVA ✪ | 1800 | #ff006e > #ffbe0b | legendary", "❖ CYBER ❖ | 950 | #00f5d4 > #8338ec | epic",
                    "♛ SOBERANO ♛ | 2000 | #ffd166 > #9d4edd | mythic", "✦ INMORTAL ✦ | 2200 | #f8f9fa > #7209b7 | mythic"
            );
            case NAMECOLOR -> List.of(
                    "Rojo Carmesí | 250 | #dc143c", "Naranja Solar | 300 | #ff8800", "Amarillo Oro | 300 | #ffd700",
                    "Verde Lima | 300 | #84cc16", "Verde Esmeralda | 350 | #2dc653", "Turquesa | 350 | #40e0d0",
                    "Cian Eléctrico | 350 | #00ffff", "Azul Cielo | 300 | #38bdf8", "Azul Real | 350 | #4169e1",
                    "Índigo | 400 | #4b0082", "Violeta | 350 | #8b5cf6", "Púrpura | 350 | #a855f7",
                    "Rosa Neón | 400 | #ff00ff", "Rosa Pastel | 300 | #ffb6c1", "Coral | 350 | #ff7f50",
                    "Lavanda | 350 | #b57edc", "Menta | 350 | #98ffcc", "Blanco Perla | 250 | #f9fffe",
                    "Gris Plata | 250 | #c0c0c0", "Marrón Tierra | 250 | #835432",
                    "Arcoíris | 1500 | rainbow | legendary", "Fuego | 1000 | #ff0000 > #ff8800 > #ffff00 | epic",
                    "Océano | 1000 | #03045e > #0077b6 > #90e0ef | epic",
                    "Aurora | 1200 | #80ffdb > #9b5de5 > #ff70a6 | legendary"
            );
            case CHATCOLOR -> List.of(
                    "Blanco | 200 | #ffffff", "Negro Suave | 250 | #555555", "Rojo | 250 | #ff5555",
                    "Rojo Oscuro | 250 | #aa0000", "Naranja | 250 | #ff8800", "Dorado | 350 | #ffaa00",
                    "Amarillo | 250 | #ffff55", "Verde | 250 | #55ff55", "Verde Oscuro | 250 | #00aa00",
                    "Lima | 300 | #84cc16", "Aqua | 250 | #55ffff", "Cian | 300 | #00aaaa",
                    "Azul | 250 | #5555ff", "Azul Oscuro | 250 | #0000aa", "Índigo | 350 | #4b0082",
                    "Violeta | 300 | #aa00aa", "Rosa | 300 | #ff55ff", "Rosa Pastel | 300 | #ffb6c1",
                    "Gris | 200 | #aaaaaa", "Gris Oscuro | 200 | #555555", "Arcoíris | 1500 | rainbow | legendary",
                    "Atardecer | 1000 | #ff006e > #fb5607 > #ffbe0b | epic",
                    "Galaxia | 1200 | #7209b7 > #4361ee > #4cc9f0 | legendary",
                    "Menta | 900 | #80ffdb > #06d6a0 | epic"
            );
            case JOINMSG -> List.of(
                    "✦ ¡Una estrella ha llegado! <player> ✦ | 350 | #f9c74f > #f94144",
                    "⚡ <player> entró con toda la energía | 400 | #fee440 > #f15bb5",
                    "☄ El universo recibe a <player> | 500 | #9b5de5 > #00bbf9",
                    "♛ Denle la bienvenida a <player> | 450 | #ffd166 > #f77f00",
                    "❄ <player> acaba de aparecer | 300 | #caf0f8 > #48cae4",
                    "✧ ¡Qué bueno verte, <player>! | 300 | #80ffdb > #5390d9",
                    "♬ <player> se unió a la aventura | 400 | #f15bb5 > #9b5de5",
                    "☀ ¡El sol salió para <player>! | 350 | #ffd60a > #ff8800"
            );
            case QUITMSG -> List.of(
                    "☾ <player> se pierde entre las estrellas | 350 | #7209b7 > #3a0ca3",
                    "✦ <player> salió de la aventura | 250 | #adb5bd > #495057",
                    "❄ <player> se fue dejando escarcha | 350 | #90e0ef > #0077b6",
                    "♬ <player> cerró el concierto | 300 | #f15bb5 > #9b5de5",
                    "☄ Hasta la próxima, <player> | 250 | #ff006e > #8338ec",
                    "🌙 <player> se desconectó por ahora | 300 | #c77dff > #4361ee"
            );
            case JOINTITLE -> List.of(
                    "✦ ¡BIENVENIDO! ; <player> | 400 | #80ffdb > #5390d9",
                    "♛ ¡QUÉ HONOR! ; Ha llegado <player> | 600 | #ffd166 > #f77f00 | epic",
                    "☄ NUEVA AVENTURA ; <player> ya está aquí | 450 | #f15bb5 > #9b5de5",
                    "❄ MODO INVIERNO ; Bienvenido <player> | 400 | #caf0f8 > #48cae4",
                    "⚡ ENERGÍA TOTAL ; <player> se ha conectado | 500 | #fee440 > #f15bb5",
                    "✧ ESTRELLA INVITADA ; <player> | 700 | #c77dff > #00bbf9 | epic"
            );
            case PARTICLE -> List.of(
                    "Destellos | 350 | common", "Llama | 500 | rare", "Fuego de Alma | 650 | epic",
                    "Corazones | 450 | rare", "Notas Musicales | 450 | rare", "Portal | 650 | epic",
                    "Chispa Eléctrica | 800 | legendary", "Hojas de Cerezo | 550 | rare"
            );
            case ARROWTRAIL -> List.of(
                    "Estela de Llama | 500 | rare", "Estela del End | 700 | epic",
                    "Estela de Alma | 650 | epic", "Estela de Corazones | 600 | rare",
                    "Estela Musical | 600 | rare", "Estela Eléctrica | 850 | legendary",
                    "Estela de Cerezo | 750 | epic", "Estela de Nubes | 450 | common"
            );
            case GLOW -> List.of("Contorno Blanco | 500 | rare");
        };
    }
}
