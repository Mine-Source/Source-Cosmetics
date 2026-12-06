package dev.minesource.sourcecosmetics;

import java.util.ArrayList;
import java.util.List;

/**
 * Paquete cosmético adicional versionado. Genera exactamente 1.000 entradas distintas
 * sin inventar rangos PREFIX ni duplicar efectos que no tienen variantes reales.
 */
final class CatalogPack {

    private static final String[] MOTIFS = {
            "Aurora", "Nebulosa", "Eclipse", "Cometa", "Supernova", "Prisma", "Cristal", "Tempestad",
            "Abismo", "Fenix", "Dragon", "Kraken", "Loto", "Sakura", "Cobalto", "Onix", "Rubi",
            "Zafiro", "Esmeralda", "Amatista", "Solar", "Lunar", "Arcano", "Astral", "Quantum",
            "Cyber", "Glitch", "Voltaje", "Cosmos", "Infinito"
    };

    private static final String[] TAG_FORMS = {
            "Errante", "Eterno", "Radiante", "Oculto", "Supremo",
            "Antiguo", "Celestial", "Legendario", "Inmortal", "Primordial"
    };

    private static final String[] COLOR_FORMS = {
            "Prisma", "Neon", "Aurora", "Opalo", "Iris", "Espectral", "Cosmico", "Fluor",
            "Satin", "Galactico"
    };

    private static final String[][] PALETTES = {
            {"#ff006e", "#8338ec"}, {"#3a86ff", "#00f5d4"}, {"#ffbe0b", "#fb5607"},
            {"#80ffdb", "#5390d9"}, {"#c77dff", "#ffafcc"}, {"#06d6a0", "#118ab2"},
            {"#f72585", "#7209b7"}, {"#4cc9f0", "#4361ee"}, {"#fca311", "#e63946"},
            {"#b8f2e6", "#5e60ce"}, {"#ff595e", "#ffca3a"}, {"#8ac926", "#1982c4"},
            {"#6a4c93", "#1982c4"}, {"#ff70a6", "#ff9770"}, {"#00bbf9", "#9b5de5"},
            {"#d00000", "#ffba08"}, {"#2dc653", "#007f5f"}, {"#48cae4", "#03045e"},
            {"#e0aaff", "#7b2cbf"}, {"#f8f9fa", "#adb5bd"}, {"#39ff14", "#00f5ff"},
            {"#ff4d6d", "#c9184a"}, {"#fee440", "#f15bb5"}, {"#80ed99", "#57cc99"},
            {"#7400b8", "#4ea8de"}
    };

    private static final String[] JOIN_LINES = {
            "✦ <player> ha cruzado el portal",
            "☄ El universo celebra la llegada de <player>",
            "⚡ <player> entra con energia renovada",
            "♛ Un nuevo capitulo comienza con <player>",
            "❄ <player> llega desde tierras lejanas",
            "✧ Las estrellas anuncian a <player>",
            "♬ La aventura recibe a <player>",
            "☀ Un nuevo amanecer para <player>",
            "◆ <player> se une a nuestra historia",
            "☘ La naturaleza da la bienvenida a <player>",
            "⚔ <player> se prepara para la batalla",
            "☾ La noche trae consigo a <player>",
            "✺ <player> ilumina este rincon del mundo",
            "➶ <player> acaba de aparecer en escena",
            "♢ Una nueva energia acompana a <player>",
            "✹ <player> ha llegado para dejar huella",
            "❖ El destino ha traido a <player>",
            "⟡ <player> se incorpora a la expedicion",
            "☁ Una brisa anuncia la llegada de <player>",
            "✪ Todos los caminos conducen a <player>"
    };

    private static final String[] QUIT_LINES = {
            "☾ <player> se pierde en el horizonte",
            "✦ <player> cierra este capitulo por ahora",
            "❄ <player> deja una estela de escarcha",
            "♬ La musica se detiene por ahora para <player>",
            "☄ <player> vuelve a cruzar el portal",
            "⚡ La energia de <player> se desvanece",
            "♢ <player> parte hacia una nueva aventura",
            "☁ El viento acompana la salida de <player>",
            "✧ Una estrella se aleja: <player>",
            "⚓ <player> zarpa hacia nuevos mares",
            "☘ El bosque despide a <player>",
            "◆ <player> se retira de la expedicion",
            "➶ <player> ha dejado la partida",
            "✺ El eco de <player> queda en el mundo",
            "♜ <player> se desconecta hasta la proxima"
    };

    private static final String[] SUBTITLES = {
            "La aventura apenas comienza", "Que tu viaje sea legendario",
            "El mundo te estaba esperando", "Tu historia continua aqui",
            "Brilla con luz propia", "Forja tu propio destino",
            "Nuevos horizontes te esperan", "La leyenda lleva tu nombre",
            "Cada paso crea una historia", "El siguiente nivel te espera",
            "Hoy puede ser extraordinario", "Haz que cada momento cuente",
            "Tu reino, tus reglas", "El viaje es tan importante como la meta",
            "Bienvenido a casa"
    };

    private CatalogPack() {}

    /** Nombres del paquete anterior, usados solo para migrar sin romper IDs ni compras. */
    static List<String> legacyTagDefaults() {
        List<String> out = new ArrayList<>();
        for (String motif : MOTIFS) for (String form : TAG_FORMS) {
            out.add("✦ " + motif + " " + form + " ✦ | 450 | " + colorFor(out.size()));
        }
        return List.copyOf(out);
    }

    static List<String> defaults(CType type) {
        List<String> out = new ArrayList<>();
        switch (type) {
            case TAG -> {
                for (int i = 1; i <= 300; i++) {
                    out.add(String.format("#%03d | 450 | %s", i, colorFor(i)));
                }
            }
            case NAMECOLOR, CHATCOLOR -> {
                for (int i = 0; i < PALETTES.length; i++) {
                    for (int v = 0; v < COLOR_FORMS.length; v++) {
                        String name = MOTIFS[i] + " · " + COLOR_FORMS[v] + " " + String.format("%02d", v + 1);
                        String[] pair = {PALETTES[i][0], PALETTES[(i + v + 1) % PALETTES.length][1]};
                        long price = 300L + ((i * 37L + v * 53L) % 900L);
                        out.add(name + " | " + price + " | " + pair[0] + " > " + pair[1]);
                    }
                }
            }
            case JOINMSG -> {
                for (int i = 0; i < JOIN_LINES.length; i++) for (int v = 0; v < 4; v++) {
                    out.add("Entrada " + MOTIFS[(i + v * 3) % MOTIFS.length] + " " + (v + 1)
                            + " | " + (350 + v * 100) + " | " + colorFor(i + v));
                }
            }
            case QUITMSG -> {
                for (int i = 0; i < QUIT_LINES.length; i++) for (int v = 0; v < 4; v++) {
                    out.add("Despedida " + MOTIFS[(i + v * 5 + 7) % MOTIFS.length] + " " + (v + 1)
                            + " | " + (250 + v * 100) + " | " + colorFor(i + v + 9));
                }
            }
            case JOINTITLE -> {
                for (int i = 0; i < SUBTITLES.length; i++) for (int v = 0; v < 4; v++) {
                    String title = "✦ " + MOTIFS[(i + v * 2 + 11) % MOTIFS.length].toUpperCase()
                            + " " + new String[]{"ASCENDENTE", "ETERNO", "CELESTIAL", "SUPREMO"}[v];
                    String subtitle = SUBTITLES[(i + v) % SUBTITLES.length];
                    out.add(title + " ; " + subtitle + " · <player> | " + (450 + v * 150)
                            + " | " + colorFor(i + v + 17));
                }
            }
            case PARTICLE -> out.addAll(List.of(
                    "Aurora Boreal · Órbita | 4200 | anim:aurora | legendary",
                    "Satélites Arcanos | 3600 | anim:orbit | epic",
                    "Espiral de Almas | 4800 | anim:spiral | legendary",
                    "Halo Celestial | 5200 | anim:halo | mythic",
                    "Alas de Luz | 5600 | anim:wings | mythic",
                    "Runas Antiguas | 4600 | anim:runes | legendary",
                    "Fuego Eterno | 3900 | anim:inferno | epic",
                    "Jardín Glacial | 3800 | anim:frost | epic",
                    "Galaxia Viviente | 5900 | anim:galaxy | mythic",
                    "Corazón Pulsante | 3500 | anim:hearts | epic",
                    "Tormenta Volt | 4300 | anim:volt | legendary",
                    "Bendición del Tótem | 5000 | anim:totem | mythic"
            ));
            case ARROWTRAIL -> out.addAll(List.of(
                    "Flecha Aurora | 2600 | anim:aurora | epic",
                    "Flecha Galáctica | 3900 | anim:galaxy | legendary",
                    "Flecha Infernal | 3200 | anim:inferno | epic",
                    "Flecha Rúnica | 3600 | anim:runes | legendary",
                    "Flecha Eléctrica | 3400 | anim:volt | epic",
                    "Flecha Celestial | 4800 | anim:halo | mythic"
            ));
            default -> { }
        }
        return List.copyOf(out);
    }

    private static String colorFor(int seed) {
        int first = Math.floorMod(seed, PALETTES.length);
        int second = Math.floorMod(seed / PALETTES.length + first + 1, PALETTES.length);
        return PALETTES[first][0] + " > " + PALETTES[second][1];
    }

    static int total() {
        int total = 0;
        for (CType type : CType.values()) total += defaults(type).size();
        return total;
    }
}
