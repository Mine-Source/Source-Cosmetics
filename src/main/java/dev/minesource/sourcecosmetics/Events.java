package dev.minesource.sourcecosmetics;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Eventos del servidor. Todo lo que toca el chat, la entrada y la salida respeta a los demás plugins:
 * los modos "auto" de config.yml (integration.*) solo actúan si SourceChat no está instalado, y con cualquier otro plugin
 * de chat se puede usar PlaceholderAPI o los metadatos (ver Bridge).
 */
final class Events implements Listener {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final SourceCosmetics plugin;
    private final Map<UUID, CType> prompts = new ConcurrentHashMap<>();
    // Snapshot de configuración: AsyncChatEvent puede ejecutarse fuera del hilo principal.
    private volatile boolean ownChatColor;
    private volatile boolean ownChatFormat;
    private volatile String chatFormat;

    Events(SourceCosmetics plugin) {
        this.plugin = plugin;
        reload();
    }

    void reload() {
        ownChatColor = plugin.bridge().own("chat-color");
        ownChatFormat = plugin.bridge().own("chat-format");
        chatFormat = java.util.Objects.toString(plugin.getConfig().getString("integration.chat-format-text",
                "<prefix><name> <tag><dark_gray> › <white><message>"), "<prefix><name> <tag><dark_gray> › <white><message>");
    }

    /** Pide al admin que escriba una lista en el chat (configuración rápida). */
    void ask(Player p, CType type) {
        prompts.put(p.getUniqueId(), type);
    }

    // ------------------------------------------------------------ entrada y salida

    /** Primero de todos (LOWEST): así otros plugins ya encuentran los metadatos cuando manejan la entrada. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoinFirst(PlayerJoinEvent e) {
        Cosmetics cos = plugin.cosmetics();
        if (cos == null) return;
        Player p = e.getPlayer();
        try {
            Store.PData d = plugin.store().of(p);
            if (!p.getName().equals(d.name)) { d.name = p.getName(); plugin.store().touch(); }
            cos.sanitize(p, d);
            plugin.bridge().refresh(p);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Error al preparar a " + p.getName() + ": " + ex);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || plugin.cosmetics() == null) return;
            try {
                plugin.bridge().refresh(p);
                cos.joinTitle(p, plugin.store().of(p));
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Error en el título de entrada: " + ex);
            }
        }, 10L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoinMessage(PlayerJoinEvent e) {
        Cosmetics cos = plugin.cosmetics();
        if (cos == null || !plugin.bridge().own("join-quit") || e.joinMessage() == null) return;
        Player p = e.getPlayer();
        Store.PData d = plugin.store().of(p);
        Component m = cos.message(CType.JOINMSG, p, d, plugin.bridge().name(p, d));
        if (m != null) e.joinMessage(m);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuitMessage(PlayerQuitEvent e) {
        Cosmetics cos = plugin.cosmetics();
        if (cos == null || !plugin.bridge().own("join-quit") || e.quitMessage() == null) return;
        Player p = e.getPlayer();
        Store.PData d = plugin.store().of(p);
        Component m = cos.message(CType.QUITMSG, p, d, plugin.bridge().name(p, d));
        if (m != null) e.quitMessage(m);
    }

    /** Último de todos (MONITOR): otros plugins aún leen los metadatos al despedir al jugador. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuitLast(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        plugin.store().of(p).testing.clear();
        prompts.remove(p.getUniqueId());
        plugin.shop().clearPlayer(p.getUniqueId());
        plugin.bridge().clear(p);
    }

    // ------------------------------------------------------------ chat

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPrompt(AsyncChatEvent e) {
        CType t = prompts.remove(e.getPlayer().getUniqueId());
        if (t == null) return;
        e.setCancelled(true);
        String text = PLAIN.serialize(e.message()).trim();
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            QuickSetup q = plugin.quick();
            if (q == null) return;
            String k = text.toLowerCase(Locale.ROOT);
            if (k.equals("cancel") || k.equals("cancelar")) {
                plugin.lang().send(p, "quick-cancelled");
                return;
            }
            int n = q.apply(t, QuickSetup.split(t, text));
            plugin.lang().send(p, "quick-done", Placeholder.unparsed("count", String.valueOf(Math.max(0, n))),
                    Placeholder.unparsed("type", t.id));
        });
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Cosmetics cos = plugin.cosmetics();
        if (cos == null) return;
        // Si SourceChat está a cargo del chat, SourceCosmetics solo publica metadatos.
        boolean color = ownChatColor;
        boolean format = ownChatFormat;
        if (!color && !format) return;

        // AsyncChatEvent se procesa de forma asíncrona. Solo se leen snapshots concurrentes
        // y campos volatile; nunca se consulta la configuración mutable de Bukkit desde aquí.
        handleOwnChat(e, color, format);
    }

    private void handleOwnChat(AsyncChatEvent e, boolean ownChatColor, boolean ownChatFormat) {
        Cosmetics cos = plugin.cosmetics();
        if (cos == null) return;
        Player p = e.getPlayer();
        Store.PData d = plugin.store().of(p);
        try {
            if (ownChatColor) {
                String style = cos.chatStyle(d);
                if (style != null) e.message(Text.SAFE.deserialize(style + Text.MM.escapeTags(PLAIN.serialize(e.message()))));
            }
            if (ownChatFormat) {
                final Component prefix = cos.slot(d, CType.PREFIX);
                final Component tag = cos.slot(d, CType.TAG);
                final String fmt = chatFormat;
                e.renderer(ChatRenderer.viewerUnaware((source, name, message) -> Text.MM.deserialize(fmt, TagResolver.resolver(
                        Placeholder.component("prefix", prefix),
                        Placeholder.component("tag", tag),
                        Placeholder.component("name", name),
                        Placeholder.component("message", message)))));
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Error en el chat de " + p.getName() + ": " + ex);
        }
    }
}
