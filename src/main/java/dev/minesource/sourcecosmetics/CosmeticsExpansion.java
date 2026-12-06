package dev.minesource.sourcecosmetics;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PlaceholderAPI: %sourcecosmetics_<tipo>% (texto con colores &amp;#rrggbb), _mini (MiniMessage), _plain (sin colores),
 * _id (id del cosmético) y _name (nombre). Tipos: prefix, tag, namecolor, chatcolor, joinmsg, quitmsg, jointitle.
 * Extras: %sourcecosmetics_coins% (saldo de la tienda), _owned (cuántos tiene) y _equipped (cuántos lleva puestos).
 * Para namecolor y chatcolor, el valor normal es el primer color ("&amp;#rrggbb") para usarlo delante de un nombre o mensaje.
 */
final class CosmeticsExpansion extends PlaceholderExpansion {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Pattern TAG = Pattern.compile("<([a-z_]+)>");

    private final SourceCosmetics plugin;

    CosmeticsExpansion(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "sourcecosmetics";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Mine Source";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        Cosmetics cos = plugin.cosmetics();
        if (cos == null) return "";
        Store.PData d = plugin.store().of(player);
        String key = params.toLowerCase(Locale.ROOT);
        switch (key) {
            case "coins", "balance" -> {
                var online = player.getPlayer();
                return String.valueOf(online != null ? plugin.money().balance(online) : d.coins);
            }
            case "owned" -> {
                return String.valueOf(d.owned.size());
            }
            case "equipped" -> {
                return String.valueOf(d.equipped.size());
            }
            default -> {
            }
        }
        for (CType t : CType.values()) {
            String suffix;
            if (key.equals(t.id)) suffix = "";
            else if (key.startsWith(t.id + "_")) suffix = key.substring(t.id.length() + 1);
            else continue;
            if (t == CType.PREFIX && !d.showPrefix) return "";
            Cosmetics.Item it = cos.equipped(d, t);
            if (it == null) return "";
            String pname = player.getName() == null ? "" : player.getName();
            boolean style = t == CType.NAMECOLOR || t == CType.CHATCOLOR;
            switch (suffix) {
                case "mini" -> {
                    return it.value();
                }
                case "id" -> {
                    return it.id();
                }
                case "name" -> {
                    return Styler.plain(it.name(), 60);
                }
                case "plain" -> {
                    return style ? Styler.plain(it.name(), 60) : PLAIN.serialize(render(it, pname));
                }
                case "" -> {
                    return style ? firstColor(it.value()) : LEGACY.serialize(render(it, pname));
                }
                default -> {
                    return null;
                }
            }
        }
        return null;
    }

    private static Component render(Cosmetics.Item it, String player) {
        return Text.SAFE.deserialize(it.value(), Placeholder.unparsed("player", player));
    }

    /** Primer color de un estilo MiniMessage como "&#rrggbb" (vacío si no tiene). */
    static String firstColor(String style) {
        Matcher m = HEX.matcher(style);
        if (m.find()) return "&" + m.group().toLowerCase(Locale.ROOT);
        Matcher n = TAG.matcher(style);
        while (n.find()) {
            NamedTextColor c = NamedTextColor.NAMES.value(n.group(1));
            if (c != null) return String.format("&#%06x", c.value());
        }
        return "";
    }
}
