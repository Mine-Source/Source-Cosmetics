package dev.minesource.sourcecosmetics;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * SourceCosmetics: tienda de cosméticos de chat (prefijos, tags, colores, mensajes y títulos) independiente.
 * Funciona con cualquier plugin de chat: PlaceholderAPI, metadatos del jugador y comandos de aviso (ver Bridge).
 */
public final class SourceCosmetics extends JavaPlugin {

    private Lang lang;
    private Store store;
    private Money money;
    private Cosmetics cosmetics;
    private Bridge bridge;
    private Shop shop;
    private QuickSetup quick;
    private Events events;
    private CosmeticsExpansion expansion;
    private Effects effects;
    private boolean papi;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateLegacyChatFormats();
        papi = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
        lang = new Lang(this);
        lang.load();
        store = new Store(this);
        store.load();
        store.start();
        money = new Money(this);
        bridge = new Bridge(this);
        shop = new Shop(this);
        shop.load();
        cosmetics = new Cosmetics(this);
        try {
            cosmetics.load();
        } catch (RuntimeException ex) {
            getLogger().severe("No se pudo cargar el catálogo: " + ex);
            cosmetics = null;
        }
        quick = new QuickSetup(this);
        events = new Events(this);
        effects = new Effects(this);
        effects.start();
        getServer().getPluginManager().registerEvents(events, this);
        getServer().getPluginManager().registerEvents(new MenuListener(), this);

        PlayerCommands pc = new PlayerCommands(this);
        for (String c : new String[]{"cosmetics", "chatcolor", "namecolor", "prefix", "tag", "joinmsg", "quitmsg", "jointitle", "particle", "arrowtrail", "glow"}) bind(pc, c);
        bind(new AdminCommand(this), "sourcecosmetics");

        if (papi) {
            try {
                expansion = new CosmeticsExpansion(this);
                expansion.register();
            } catch (RuntimeException | LinkageError ex) {
                getLogger().warning("No se pudo registrar la expansión de PlaceholderAPI: " + ex);
            }
        }
        quick.start();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (cosmetics != null) cosmetics.sanitize(p, store.of(p));
            bridge.refresh(p);
        }
        String problem = money.problem();
        if (problem != null) getLogger().warning("Moneda: " + problem + " Usa /scosmetics check para ver cómo arreglarlo.");
        getLogger().info("SourceCosmetics " + getPluginMeta().getVersion() + " listo: " + (cosmetics == null ? 0 : cosmetics.total())
                + " cosméticos · moneda: " + money.describe() + " · chat: " + (bridge.sourceChat() ? "SourceChat" : "independiente"));
        if (bridge.sourceChat() && cosmetics != null && cosmetics.total() > 0 && store.size() == 0
                && new java.io.File(getDataFolder().getParentFile(), "SourceChat/data.yml").isFile()) {
            getLogger().info("Se encontraron datos de SourceChat. Para traer compras y equipados escribe: /scosmetics import");
        }
    }

    @Override
    public void onDisable() {
        if (quick != null) quick.stop();
        if (effects != null) effects.stop();
        if (bridge != null) bridge.clearAll();
        if (expansion != null) {
            try {
                expansion.unregister();
            } catch (RuntimeException | LinkageError ignored) {
                // ya estaba desregistrada
            }
        }
        if (store != null) store.saveNow();
    }

    /** Migra los formatos predeterminados antiguos sin pisar formatos personalizados. */
    private void migrateLegacyChatFormats() {
        boolean changed = false;
        if ("<prefix><tag><name>".equals(getConfig().getString("integration.tab-format"))) {
            getConfig().set("integration.tab-format", "<prefix><name> <tag>");
            changed = true;
        }
        if ("<prefix><tag><name><dark_gray> › <white><message>".equals(getConfig().getString("integration.chat-format-text"))) {
            getConfig().set("integration.chat-format-text", "<prefix><name> <tag><dark_gray> › <white><message>");
            changed = true;
        }
        if (changed) saveConfig();
    }

    private void bind(TabExecutor ex, String name) {
        PluginCommand c = getCommand(name);
        if (c == null) {
            getLogger().warning("Comando no declarado en plugin.yml: " + name);
            return;
        }
        c.setExecutor(ex);
        c.setTabCompleter(ex);
    }

    /** Recarga config, idioma, menús y catálogo sin reiniciar. */
    void reload() {
        reloadConfig();
        migrateLegacyChatFormats();
        if (events != null) events.reload();
        lang.load();
        shop.load();
        quick.stop();
        Cosmetics refreshed = cosmetics == null ? new Cosmetics(this) : cosmetics;
        try {
            refreshed.load();
            cosmetics = refreshed;
        } catch (RuntimeException ex) {
            getLogger().severe("No se pudo recargar el catálogo: " + ex);
            // Si el catálogo nunca llegó a cargar, no continuar con un objeto nulo ni
            // dejar que el refresco de jugadores provoque otra excepción.
            if (cosmetics == null) {
                quick.stop();
                return;
            }
        }
        quick.start();
        if (cosmetics != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                cosmetics.sanitize(p, store.of(p));
                bridge.refresh(p);
            }
        }
    }

    boolean papi() {
        return papi;
    }

    Lang lang() {
        return lang;
    }

    Store store() {
        return store;
    }

    Money money() {
        return money;
    }

    Cosmetics cosmetics() {
        return cosmetics;
    }

    Bridge bridge() {
        return bridge;
    }

    Shop shop() {
        return shop;
    }

    QuickSetup quick() {
        return cosmetics == null ? null : quick;
    }

    Events events() {
        return events;
    }

    Effects effects() { return effects; }
}
