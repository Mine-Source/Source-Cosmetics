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
    private static final String JOINTITLE_SUBTITLE_KEY = KEY + "jointitle:subtitle";
    private static final String JOINTITLE_AUDIENCE_KEY = KEY + "jointitle:audience";

    private final SourceCosmetics plugin;
    private final Map<UUID, String> last = new ConcurrentHashMap<>();
    private final Map<UUID, NameState> nameStates = new ConcurrentHashMap<>();

    private static final class NameState {
        final Component originalDisplay;
        final Component originalTab;
        Component lastDisplay;
        Component lastTab;
        boolean displayApplied;
        boolean tabApplied;
        NameState(Player player) {
            originalDisplay = player.displayName();
            originalTab = player.playerListName();
        }
    }

    Bridge(SourceCosmetics plugin) {
        this.plugin = plugin;
    }

    /** true si SourceChat está instalado (para los modos "auto"). */
    boolean sourceChat() {
        return Bukkit.getPluginManager().isPluginEnabled("SourceChat");
    }

    /** integration.<key>: on = sí · off = no · auto = solo si SourceChat no está instalado. */
    boolean own(String key) {
        String v = java.util.Objects.toString(plugin.getConfig().getString("integration." + key, "auto"), "auto").toLowerCase(Locale.ROOT).trim();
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
        Cosmetics.Item joinTitle = cos.equipped(d, CType.JOINTITLE);
        if (joinTitle == null) {
            p.removeMetadata(JOINTITLE_SUBTITLE_KEY, plugin);
            p.removeMetadata(JOINTITLE_AUDIENCE_KEY, plugin);
        } else {
            String subtitle = joinTitle.subtitle();
            if (subtitle == null || subtitle.isBlank()) p.removeMetadata(JOINTITLE_SUBTITLE_KEY, plugin);
            else p.setMetadata(JOINTITLE_SUBTITLE_KEY, new FixedMetadataValue(plugin, subtitle));
            String audience = java.util.Objects.toString(plugin.getConfig().getString("titles.audience", "self"), "self");
            audience = audience.equalsIgnoreCase("all") ? "all" : "self";
            p.setMetadata(JOINTITLE_AUDIENCE_KEY, new FixedMetadataValue(plugin, audience));
        }
        sig.append("jointitle.subtitle=").append(joinTitle == null ? null : joinTitle.subtitle()).append(';');
        String titleAudience = java.util.Objects.toString(plugin.getConfig().getString("titles.audience", "self"), "self");
        sig.append("jointitle.audience=").append(titleAudience.equalsIgnoreCase("all") ? "all" : "self").append(';');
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
        p.removeMetadata(JOINTITLE_SUBTITLE_KEY, plugin);
        p.removeMetadata(JOINTITLE_AUDIENCE_KEY, plugin);
        last.remove(p.getUniqueId());
        restoreNames(p);
    }

    /** Al apagar o recargar el plugin: quita los metadatos y deja los nombres como estaban. */
    void clearAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            clear(p);
            // SourceChat mantiene una caché segura para AsyncChatEvent: hay que invalidarla
            // cuando SourceCosmetics se desactiva y retira sus metadatos.
            if (sourceChat()) run("sourcechat refresh %player%", p);
        }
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
            boolean display = own("display-name");
            boolean tab = own("tab");
            NameState state = nameStates.get(p.getUniqueId());
            if (display || tab) {
                if (state == null) {
                    state = new NameState(p);
                    nameStates.put(p.getUniqueId(), state);
                }
            }
            if (display) {
                Component value = name(p, d);
                p.displayName(value);
                state.lastDisplay = value;
                state.displayApplied = true;
            } else if (state != null && state.displayApplied) {
                if (java.util.Objects.equals(p.displayName(), state.lastDisplay)) p.displayName(state.originalDisplay);
                state.displayApplied = false;
            }
            if (tab) {
                String fmt = java.util.Objects.toString(plugin.getConfig().getString("integration.tab-format", "<prefix><name> <tag>"), "<prefix><name> <tag>");
                Component value = Text.MM.deserialize(fmt, TagResolver.resolver(
                        Placeholder.component("prefix", cos.slot(d, CType.PREFIX)),
                        Placeholder.component("tag", cos.slot(d, CType.TAG)),
                        Placeholder.component("name", name(p, d)),
                        Placeholder.unparsed("player", p.getName())));
                p.playerListName(value);
                state.lastTab = value;
                state.tabApplied = true;
            } else if (state != null && state.tabApplied) {
                if (java.util.Objects.equals(p.playerListName(), state.lastTab)) p.playerListName(state.originalTab);
                state.tabApplied = false;
            }
            if (state != null && !state.displayApplied && !state.tabApplied) nameStates.remove(p.getUniqueId(), state);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("No se pudo aplicar el nombre/tab de " + p.getName() + ": " + ex.getMessage());
        }
    }

    private void restoreNames(Player p) {
        NameState state = nameStates.remove(p.getUniqueId());
        if (state == null) return;
        if (state.displayApplied && java.util.Objects.equals(p.displayName(), state.lastDisplay)) {
            p.displayName(state.originalDisplay);
        }
        if (state.tabApplied && java.util.Objects.equals(p.playerListName(), state.lastTab)) {
            p.playerListName(state.originalTab);
        }
    }

    // ------------------------------------------------------------ avisos a otros plugins

    private void notifyChange(Player p) {
        var cfg = plugin.getConfig();
        String mode = java.util.Objects.toString(cfg.getString("integration.sourcechat-refresh", "auto"), "auto").toLowerCase(Locale.ROOT).trim();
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
