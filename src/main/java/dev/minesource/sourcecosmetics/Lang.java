package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Textos del plugin (lang/es.yml, lang/en.yml). El idioma se elige en config.yml (language).
 * Si falta una clave en tu archivo se usa la del plugin, así actualizar nunca deja mensajes vacíos.
 */
final class Lang {

    static final List<String> BUNDLED = List.of("es", "en");

    private final SourceCosmetics plugin;
    private YamlConfiguration cur = new YamlConfiguration();
    private YamlConfiguration bundled = new YamlConfiguration();
    private String code = "es";

    Lang(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    void load() {
        for (String c : BUNDLED) {
            if (!new File(plugin.getDataFolder(), "lang/" + c + ".yml").exists()) plugin.saveResource("lang/" + c + ".yml", false);
        }
        code = java.util.Objects.toString(plugin.getConfig().getString("language", "es"), "es").toLowerCase(Locale.ROOT).trim();
        File f = new File(plugin.getDataFolder(), "lang/" + code + ".yml");
        if (!f.isFile()) {
            plugin.getLogger().warning("language: '" + code + "' no existe en lang/. Se usa 'es'.");
            code = "es";
            f = new File(plugin.getDataFolder(), "lang/es.yml");
        }
        cur = YamlConfiguration.loadConfiguration(f);
        bundled = jar(BUNDLED.contains(code) ? code : "es");
    }

    private YamlConfiguration jar(String c) {
        try (InputStream in = plugin.getResource("lang/" + c + ".yml")) {
            if (in != null) return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (java.io.IOException ignored) {
            // sin respaldo
        }
        return new YamlConfiguration();
    }

    String code() {
        return code;
    }

    String raw(String key) {
        String v = cur.getString(key);
        if (v == null) v = bundled.getString(key);
        return v == null ? key : v;
    }

    boolean has(String key) {
        return cur.isString(key) || bundled.isString(key);
    }

    Component fmt(String key, TagResolver... r) {
        return Text.MM.deserialize(raw(key), TagResolver.resolver(r));
    }

    /** Mensaje con prefijo. */
    Component msg(String key, TagResolver... r) {
        return Text.MM.deserialize(raw("prefix") + raw(key), TagResolver.resolver(r));
    }

    List<Component> lines(String key, TagResolver... r) {
        List<Component> out = new ArrayList<>();
        for (String l : raw(key).split("\\n")) out.add(Text.MM.deserialize(l, TagResolver.resolver(r)));
        return out;
    }

    void send(CommandSender to, String key, TagResolver... r) {
        to.sendMessage(msg(key, r));
    }

    void sendFmt(CommandSender to, String key, TagResolver... r) {
        to.sendMessage(fmt(key, r));
    }
}
