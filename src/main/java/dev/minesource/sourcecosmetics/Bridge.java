package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Puente con el resto de plugins. Este es el "contrato" que permite que SourceCosmetics funcione con cualquier plugin de chat:
 * <ol>
 *   <li><b>Metadatos del jugador</b>: <code>sourcecosmetics:prefix</code>, <code>:tag</code>, <code>:namecolor</code>, <code>:chatcolor</code>,
 *       <code>:joinmsg</code>, <code>:quitmsg</code>, <code>:jointitle</code> (texto MiniMessage; el metadato no existe si no hay nada equipado).
 *       Cualquier plugin puede leerlos con <code>player.getMetadata(clave)</code> sin depender de este .jar.</li>
 *   <li><b>PlaceholderAPI</b>: %sourcecosmetics_prefix%, %sourcecosmetics_tag%, %sourcecosmetics_chatcolor%... (ver README).</li>
 *   <li><b>Comandos de aviso</b>: al cambiar algo se pueden ejecutar comandos de consola (integration.on-change-commands).</li>
 * </ol>
 * Además, si no hay otro plugin que se encargue, puede aplicar el color del nombre al nombre visible y a la lista de jugadores (tab).
 */
final class Bridge {

    static final String KEY = "sourcecosmetics:";

    private final SourceCosmetics plugin;
    private final Map<UUID, String> last = new ConcurrentHashMap<>();
    private volatile boolean applied;

    Bridge(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    /** true si SourceChat está instalado (para los modos "auto"). */
    boolean sourceChat() {
        return Bukkit.getPluginManager().isPluginEnabled("SourceChat");
    }

    /** integration.<key>: on = sí · off = no · auto = solo si SourceChat no está instalado. */
    boolean own(String key) {
        String v = plugin.getConfig().getString("integration." + key, "auto").toLowerCase(Locale.ROOT).trim();
        if (v.equals("on") || v.equals("true") || v.equals("si") || v.equals("sí")) return true;
        if (v.equals("off") || v.equals("false") || v.equals("no")) return false;
        return !sourceChat();
    }

    // ------------------------------------------------------------ sincronizar

    /** Publica lo equipado como metadatos, aplica nombre/tab si corresponde y avisa si cambió. Hilo principal. */
    void refresh(Player p) {
        Cosmetics cos = plugin.cosmetics();
        if (cos == null) return;
        Store.PData d = plugin.store().of(p);
        StringBuilder sig = new StringBuilder();
        for (CType t : CType.values()) {
            String v = cos.value(d, t);
            if (v == null) p.removeMetadata(KEY + t.id, plugin);
            else p.setMetadata(KEY + t.id, new FixedMetadataValue(plugin, v));
            sig.append(t.id).append('=').append(v).append(';');
        }
        String now = sig.toString();
        String before = last.put(p.getUniqueId(), now);
        applyNames(p, d);
        if (plugin.effects() != null) plugin.effects().refresh(p);
        // Si SourceChat se cargó antes que SourceCosmetics, sus nombres/tab se calcularon
        // antes de que existieran estos metadatos. También hay que refrescar en la primera publicación.
        if ((before == null && sourceChat()) || (before != null && !before.equals(now))) notifyChange(p);
    }

    void refreshAll() {
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }

    void clear(Player p) {
        for (CType t : CType.values()) p.removeMetadata(KEY + t.id, plugin);
        last.remove(p.getUniqueId());
    }

    /** Al apagar o recargar el plugin: quita los metadatos y deja los nombres como estaban. */
    void clearAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            clear(p);
            if (applied) {
                p.displayName(null);
                p.playerListName(null);
            }
            // SourceChat mantiene una caché segura para AsyncChatEvent: hay que invalidarla
            // cuando SourceCosmetics se desactiva y retira sus metadatos.
            if (sourceChat()) run("sourcechat refresh %player%", p);
        }
        applied = false;
    }

    // ------------------------------------------------------------ nombre y tab propios

    Component name(Player p, Store.PData d) {
        Cosmetics cos = plugin.cosmetics();
        String style = cos == null ? null : cos.nameStyle(d);
        if (style == null) return Component.text(p.getName());
        return Text.SAFE.deserialize(style + Text.MM.escapeTags(p.getName()));
    }

    private void applyNames(Player p, Store.PData d) {
        Cosmetics cos = plugin.cosmetics();
        if (cos == null) return;
        try {
            if (own("display-name")) {
                p.displayName(name(p, d));
                applied = true;
            }
            if (own("tab")) {
                String fmt = plugin.getConfig().getString("integration.tab-format", "<prefix><name> <tag>");
                p.playerListName(Text.MM.deserialize(fmt, TagResolver.resolver(
                        Placeholder.component("prefix", cos.slot(d, CType.PREFIX)),
                        Placeholder.component("tag", cos.slot(d, CType.TAG)),
                        Placeholder.component("name", name(p, d)),
                        Placeholder.unparsed("player", p.getName()))));
                applied = true;
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("No se pudo aplicar el nombre/tab de " + p.getName() + ": " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------ avisos a otros plugins

    private void notifyChange(Player p) {
        var cfg = plugin.getConfig();
        String mode = cfg.getString("integration.sourcechat-refresh", "auto").toLowerCase(Locale.ROOT).trim();
        boolean refresh = mode.equals("on") || (mode.equals("auto") && sourceChat());
        if (refresh) run("sourcechat refresh %player%", p);
        List<String> extra = cfg.getStringList("integration.on-change-commands");
        for (String c : extra) run(c, p);
    }

    private void run(String cmd, Player p) {
        String c = cmd.replace("%player%", p.getName()).trim();
        if (c.startsWith("/")) c = c.substring(1);
        if (c.isEmpty()) return;
        try {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("integration: el comando '" + c + "' falló: " + ex.getMessage());
        }
    }
}
