package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** /scosmetics check: revisa la instalación y dice cómo arreglar cada problema (Poka-Yoke). */
final class Doctor {

    private static final Set<String> MODES = Set.of("auto", "on", "off");

    private final SourceCosmetics plugin;
    private int ok, warn, bad;
    private CommandSender to;

    Doctor(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    private boolean es() {
        return !plugin.lang().code().equals("en");
    }

    private String t(String es, String en) {
        return es() ? es : en;
    }

    private void line(String level, String text) {
        switch (level) {
            case "ok" -> ok++;
            case "warn" -> warn++;
            default -> bad++;
        }
        to.sendMessage(plugin.lang().fmt("check-" + level, Placeholder.unparsed("text", text)));
    }

    void run(CommandSender sender) {
        to = sender;
        ok = warn = bad = 0;
        plugin.lang().sendFmt(sender, "check-header");
        catalog();
        currency();
        integration();
        config();
        effects();
        menus();
        sender.sendMessage(plugin.lang().fmt("check-summary", Placeholder.unparsed("ok", String.valueOf(ok)),
                Placeholder.unparsed("warn", String.valueOf(warn)), Placeholder.unparsed("bad", String.valueOf(bad))));
    }

    /**
     * NAMECOLOR and CHATCOLOR deliberately store an opening MiniMessage style fragment.
     * Runtime rendering appends the player's name/message after it; validating the fragment
     * as a standalone component incorrectly reports every valid open gradient/rainbow as bad.
     * Only the exact generated open-fragment grammar is completed here. Arbitrary/custom
     * MiniMessage still has to pass STRICT unchanged, so forbidden click/hover tags remain rejected.
     */
    private void validateValue(CType type, String value) {
        try {
            Text.STRICT.deserialize(value, Placeholder.unparsed("player", "x"));
            return;
        } catch (RuntimeException original) {
            if (type != CType.NAMECOLOR && type != CType.CHATCOLOR) throw original;
        }

        String normalized = value;
        boolean gradient = normalized.matches("(?is)^<gradient:(?:#[0-9a-f]{6}:?)+>(?:<bold>)?$");
        boolean rainbow = normalized.matches("(?is)^<rainbow>(?:<bold>)?$");
        boolean hexColor = normalized.matches("(?is)^<#[0-9a-f]{6}>(?:<bold>)?$");
        if (!gradient && !rainbow && !hexColor) {
            throw new IllegalArgumentException("Unsupported or incomplete style fragment");
        }

        StringBuilder completed = new StringBuilder(normalized).append("SourceQA");
        if (normalized.endsWith("<bold>")) completed.append("</bold>");
        if (gradient) completed.append("</gradient>");
        else if (rainbow) completed.append("</rainbow>");
        else if (hexColor) completed.append("</").append(normalized.substring(1, normalized.indexOf('>'))).append(">");
        Text.STRICT.deserialize(completed.toString(), Placeholder.unparsed("player", "x"));
    }

    private void catalog() {
        Set<CType> loggedStyleFailures = new HashSet<>();
        Cosmetics c = plugin.cosmetics();
        if (c == null) {
            line("bad", t("El catálogo no cargó. Mira la consola y revisa los archivos de cosmetics/.",
                    "The catalog did not load. Check the console and the files in cosmetics/."));
            return;
        }
        line("ok", t("Catálogo cargado: ", "Catalog loaded: ") + c.total() + t(" cosméticos.", " cosmetics."));
        for (CType ty : CType.values()) {
            var list = c.list(ty, false);
            if (list.stream().noneMatch(Cosmetics.Item::enabled)) {
                line("warn", t("No hay cosméticos activos de tipo " + ty.id + ". Crea con /scosmetics quick " + ty.id + " Nombre1, Nombre2.",
                        "No enabled cosmetics of type " + ty.id + ". Create with /scosmetics quick " + ty.id + " Name1, Name2."));
            }
            for (Cosmetics.Item it : list) {
                try {
                    validateValue(ty, it.value());
                    if (!it.subtitle().isEmpty()) Text.STRICT.deserialize(it.subtitle(), Placeholder.unparsed("player", "x"));
                } catch (RuntimeException ex) {
                    if ((ty == CType.NAMECOLOR || ty == CType.CHATCOLOR) && loggedStyleFailures.add(ty)) {
                        plugin.getLogger().warning("Doctor style sample " + ty.id + "/" + it.id()
                                + " value=[" + it.value() + "] cause=" + ex.getClass().getSimpleName()
                                + ": " + java.util.Objects.toString(ex.getMessage(), ""));
                    }
                    line("bad", t("cosmetics/" + ty.id + ".yml · '" + it.id() + "' tiene un formato inválido o etiquetas no permitidas (solo colores, negrita, degradados, arcoíris). Corrige su 'value'.",
                            "cosmetics/" + ty.id + ".yml · '" + it.id() + "' has an invalid format or disallowed tags (only colors, bold, gradients, rainbow). Fix its 'value'."));
                }
                if (ty == CType.PARTICLE || ty == CType.ARROWTRAIL) {
                    String effect = it.value();
                    if (effect.startsWith("anim:") && !Effects.validAnimation(effect)) {
                        line("bad", t("'" + it.id() + "' usa una animación desconocida: " + effect + ".",
                                "'" + it.id() + "' uses an unknown animation: " + effect + "."));
                    } else if (!effect.startsWith("anim:") && !Effects.validParticle(effect)) {
                        line("warn", t("'" + it.id() + "' usa una partícula incompatible: " + effect + ". Se aplicará el efecto seguro predeterminado.",
                                "'" + it.id() + "' uses an unsupported particle: " + effect + ". The safe fallback will be used."));
                    }
                }
                if ((ty == CType.JOINMSG || ty == CType.QUITMSG) && !it.value().contains("<player>")) {
                    line("warn", t("'" + it.id() + "' (" + ty.id + ") no incluye <player>: no se verá quién entra o sale.",
                            "'" + it.id() + "' (" + ty.id + ") has no <player>: nobody will see who joined or left."));
                }
            }
        }
    }

    private void currency() {
        String problem = plugin.money().problem();
        if (problem != null) {
            line("bad", problem + t(" Revisa la sección currency de config.yml.", " Check the currency section in config.yml."));
        } else {
            line("ok", t("Moneda: ", "Currency: ") + plugin.money().describe());
        }
        if (plugin.money().mode() == Money.Mode.INTERNAL) {
            line("warn", t("Usas monedas internas: dalas con /scosmetics coins give <jugador> <cantidad> o instala Vault + un plugin de economía.",
                    "You use internal coins: give them with /scosmetics coins give <player> <amount> or install Vault + an economy plugin."));
        } else if (plugin.money().mode() == Money.Mode.COMMAND
                && java.util.Objects.toString(plugin.getConfig().getString("currency.command.deposit", ""), "").isBlank()) {
            line("warn", t("Moneda por comandos sin currency.command.deposit: si el comando de cobro retira una cantidad incorrecta, no habrá reembolso automático.",
                    "Command currency has no currency.command.deposit: if the withdrawal command deducts the wrong amount, automatic refund is unavailable."));
        }
    }

    private void integration() {
        line(plugin.papi() ? "ok" : "warn", plugin.papi()
                ? t("PlaceholderAPI detectado: %sourcecosmetics_prefix% y compañía están disponibles.", "PlaceholderAPI found: %sourcecosmetics_prefix% and friends are available.")
                : t("Sin PlaceholderAPI: otros plugins de chat solo podrán leer los metadatos. Instálalo para usar %sourcecosmetics_prefix% en cualquier plugin.",
                "No PlaceholderAPI: other chat plugins can only read the metadata. Install it to use %sourcecosmetics_prefix% in any plugin."));
        boolean sc = plugin.bridge().sourceChat();
        line("ok", sc ? t("SourceChat detectado: él muestra prefijos, tags y colores; SourceCosmetics solo los publica.",
                "SourceChat found: it shows prefixes, tags and colors; SourceCosmetics only publishes them.")
                : t("Modo independiente (sin SourceChat): se aplican color de nombre, tab y mensajes; para el chat usa tu plugin de chat con PlaceholderAPI o activa integration.chat-format.",
                "Standalone mode (no SourceChat): name color, tab and messages are applied; for chat use your chat plugin with PlaceholderAPI or enable integration.chat-format."));
        for (String k : new String[]{"display-name", "tab", "join-quit", "chat-color", "chat-format", "sourcechat-refresh"}) {
            String v = java.util.Objects.toString(plugin.getConfig().get("integration." + k), "auto").toLowerCase(Locale.ROOT).trim();
            if (v.equals("true")) v = "on";
            else if (v.equals("false")) v = "off";
            if (!MODES.contains(v)) {
                line("bad", "integration." + k + t(" vale '" + v + "'. Usa auto, on u off.", " is '" + v + "'. Use auto, on or off."));
            }
        }
        String chatFormatMode = java.util.Objects.toString(plugin.getConfig().get("integration.chat-format"), "off").toLowerCase(Locale.ROOT).trim();
        if (chatFormatMode.equals("false")) chatFormatMode = "off";
        else if (chatFormatMode.equals("true")) chatFormatMode = "on";
        if (!sc && chatFormatMode.equals("off")
                && Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) {
            line("warn", t("Prefijos y tags no se verán en el chat: no hay SourceChat, PlaceholderAPI ni integration.chat-format.",
                    "Prefixes and tags will not show in chat: no SourceChat, PlaceholderAPI or integration.chat-format."));
        }
        if (plugin.store().nameMode()) {
            line("ok", t("Identidad por nombre (servidor no premium): los datos no se pierden si cambia el UUID.",
                    "Name-based identity (offline-mode server): data is kept even if the UUID changes."));
        }
    }

    private void config() {
        String aud = java.util.Objects.toString(plugin.getConfig().getString("titles.audience", "self"), "self");
        if (!aud.equalsIgnoreCase("self") && !aud.equalsIgnoreCase("all")) {
            line("bad", t("titles.audience vale '" + aud + "'. Usa self o all.", "titles.audience is '" + aud + "'. Use self or all."));
        }
        String currency = java.util.Objects.toString(plugin.getConfig().getString("currency.type", "auto"), "auto").toLowerCase(Locale.ROOT);
        if (!Set.of("auto", "vault", "internal", "command").contains(currency)) {
            line("bad", t("currency.type inválido: " + currency + ". Usa auto, vault, internal o command.",
                    "Invalid currency.type: " + currency + ". Use auto, vault, internal or command."));
        }
        String identity = java.util.Objects.toString(plugin.getConfig().getString("identity.mode", "auto"), "auto").toLowerCase(Locale.ROOT);
        if (!Set.of("auto", "uuid", "name").contains(identity)) {
            line("bad", t("identity.mode inválido: " + identity + ". Usa auto, uuid o name.",
                    "Invalid identity.mode: " + identity + ". Use auto, uuid or name."));
        } else if (!identity.equals("auto")) {
            line("warn", t("identity.mode se fija al iniciar; reinicia el servidor después de cambiarlo.",
                    "identity.mode is fixed at startup; restart the server after changing it."));
        }
        long scan = plugin.getConfig().getLong("quick.auto-scan-seconds", 30);
        if (scan < 0 || scan > 86_400) line("warn", t("quick.auto-scan-seconds se limita a 0–86400 segundos.",
                "quick.auto-scan-seconds is clamped to 0–86400 seconds."));
        String lang = java.util.Objects.toString(plugin.getConfig().getString("language", "es"), "es");
        if (!new java.io.File(plugin.getDataFolder(), "lang/" + lang.toLowerCase(Locale.ROOT) + ".yml").isFile()) {
            line("bad", t("language '" + lang + "' no existe en lang/.", "language '" + lang + "' does not exist in lang/."));
        }
        if (plugin.getConfig().getLong("quick.base-price", 250) < 0) {
            line("bad", t("quick.base-price no puede ser negativo.", "quick.base-price cannot be negative."));
        }
    }

    private void effects() {
        int budget = plugin.getConfig().getInt("effects.animations.particles-per-player", 14);
        int tracked = plugin.getConfig().getInt("effects.arrow-trails.max-tracked-projectiles", 512);
        if (budget < 1 || budget > 24) line("warn", t("effects.animations.particles-per-player se limita a 1–24.",
                "effects.animations.particles-per-player is clamped to 1–24."));
        if (tracked < 1 || tracked > 512) line("warn", t("effects.arrow-trails.max-tracked-projectiles se limita a 1–512.",
                "effects.arrow-trails.max-tracked-projectiles is clamped to 1–512."));
        line("ok", t("Los efectos usan un planificador compartido y límites de partículas/proyectiles.",
                "Effects use shared scheduling and particle/projectile limits."));
    }

    private void menus() {
        var f = new java.io.File(plugin.getDataFolder(), "menus.yml");
        var y = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f);
        String[][] menus = {{"shop", "5"}, {"category", "6"}, {"confirm", "3"}};
        boolean allOk = true;
        for (String[] m : menus) {
            int rows = y.getInt(m[0] + ".rows", Integer.parseInt(m[1]));
            int minimum = m[0].equals("shop") || m[0].equals("category") ? 6 : 3;
            if (rows < minimum || rows > 6) {
                allOk = false;
                line("bad", "menus.yml · " + m[0] + ".rows" + t(" debe estar entre " + minimum + " y 6 para que no desaparezcan los controles.", " must be between " + minimum + " and 6 so controls remain visible."));
                continue;
            }
            var sec = y.getConfigurationSection(m[0]);
            if (sec == null) continue;
            for (String k : sec.getKeys(true)) {
                if (k.endsWith("-slot") || k.endsWith(".slot")) {
                    int s = y.getInt(m[0] + "." + k, 0);
                    if (s < 0 || s >= rows * 9) {
                        allOk = false;
                        line("bad", "menus.yml · " + m[0] + "." + k + " = " + s + t(" queda fuera del menú (0 a " + (rows * 9 - 1) + ").",
                                " is outside the menu (0 to " + (rows * 9 - 1) + ")."));
                    }
                }
            }
        }
        if (allOk) line("ok", t("menus.yml correcto.", "menus.yml is fine."));
    }
}
