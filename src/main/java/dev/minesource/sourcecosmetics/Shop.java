package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Tienda: categorías, catálogo con páginas y confirmación de compra. El diseño se edita en menus.yml. */
final class Shop {

    private static final int[] TYPE_SLOTS = {10, 12, 14, 16, 19, 21, 23, 25, 28, 30};
    private static final String CATEGORY_AREA = "10-16,19-25,28-34,37-43";

    private final SourceCosmetics plugin;
    private YamlConfiguration cfg = new YamlConfiguration();
    private final CollectionMenus collections;

    Shop(SourceCosmetics plugin) {
        this.plugin = plugin;
        this.collections = new CollectionMenus(plugin);
    }

    void load() {
        File f = new File(plugin.getDataFolder(), "menus.yml");
        if (!f.exists()) plugin.saveResource("menus.yml", false);
        cfg = YamlConfiguration.loadConfiguration(f);
    }

    // ------------------------------------------------------------ ayudas de configuración

    private Material mat(String path, Material def) {
        String s = cfg.getString(path, "");
        if (s == null || s.isBlank()) return def;
        Material m = Material.matchMaterial(s.trim());
        if (m == null || !m.isItem()) {
            plugin.getLogger().warning("menus.yml: material inválido en '" + path + "': " + s);
            return def;
        }
        return m;
    }

    private int slot(String path, int def) {
        return cfg.getInt(path, def);
    }

    /** "10-16,19,21-23" -> [10..16,19,21..23]. Valores raros se ignoran. */
    static int[] slots(String spec, int[] def) {
        if (spec == null || spec.isBlank()) return def;
        List<Integer> out = new ArrayList<>();
        for (String part : spec.split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            try {
                int dash = t.indexOf('-', 1);
                if (dash > 0) {
                    int a = Integer.parseInt(t.substring(0, dash).trim());
                    int b = Integer.parseInt(t.substring(dash + 1).trim());
                    for (int i = Math.min(a, b); i <= Math.max(a, b) && out.size() < 54; i++) out.add(i);
                } else {
                    out.add(Integer.parseInt(t));
                }
            } catch (NumberFormatException ignored) {
                // trozo inválido: se omite
            }
        }
        if (out.isEmpty()) return def;
        return out.stream().distinct().mapToInt(Integer::intValue).filter(i -> i >= 0 && i < 54).toArray();
    }

    private void sound(Player p, String id) {
        if (!cfg.getBoolean("sounds.enabled", true)) return;
        String spec = cfg.getString("sounds." + id, "");
        if (spec == null || spec.isBlank() || spec.equalsIgnoreCase("none")) return;
        String[] a = spec.trim().split("\\s+");
        try {
            p.playSound(p.getLocation(), a[0].toLowerCase(Locale.ROOT), a.length > 1 ? Float.parseFloat(a[1]) : 1f,
                    a.length > 2 ? Float.parseFloat(a[2]) : 1f);
        } catch (RuntimeException ignored) {
            // formato inválido: sin sonido
        }
    }

    private Gui gui(Player p, String menu, Component title, int defRows, java.util.function.Consumer<Gui> renderer) {
        String custom = cfg.getString(menu + ".title", "");
        Component t = custom == null || custom.isBlank() ? title : Text.MM.deserialize(custom);
        int configuredRows = cfg.getInt(menu + ".rows", defRows);
        // Estos diseños usan posiciones fijas en la última fila. Nunca permitir que
        // una configuración aparentemente válida oculte navegación/confirmación.
        if (menu.equals("shop") || menu.equals("category")) configuredRows = 6;
        else if (menu.equals("confirm")) configuredRows = 3;
        Gui g = new Gui(p, t, configuredRows, renderer)
                .background(mat(menu + ".background", Material.BLACK_STAINED_GLASS_PANE))
                .border(mat(menu + ".border", Material.PURPLE_STAINED_GLASS_PANE));
        return g;
    }

    void clearPlayer(java.util.UUID playerId) {
        collections.clearPlayer(playerId);
    }

    private Lang l() {
        return plugin.lang();
    }

    private ItemStack button(Material m, String key, TagResolver... r) {
        return Items.of(m, l().fmt(key + "-name", r), l().lines(key + "-lore", r));
    }

    /** Destino del botón "atrás" de la tienda: vacío = cerrar; auto = menú de SourceChat si está instalado. */
    private String backCommand() {
        String c = cfg.getString("shop.back-command", "auto");
        if (c == null) return "";
        c = c.trim();
        if (c.equalsIgnoreCase("auto")) return plugin.bridge().sourceChat() ? "sourcechat" : "";
        return c.startsWith("/") ? c.substring(1) : c;
    }

    private void open(Gui g, Player p) {
        g.open();
        sound(p, "open");
    }

    // ------------------------------------------------------------ menús

    void openShop(Player p) {
        Cosmetics c = plugin.cosmetics();
        if (c == null) {
            l().send(p, "module-disabled");
            return;
        }
        Gui g = gui(p, "shop", l().fmt("menu-shop-title"), 6, gg -> {
            Store.PData d = plugin.store().of(p);
            CType[] types = CType.values();
            for (int i = 0; i < types.length; i++) {
                CType ty = types[i];
                List<Cosmetics.Item> list = c.list(ty, true).stream().filter(it -> c.visibleTo(p, it)).toList();
                long owned = list.stream().filter(it -> c.owns(p, d, it)).count();
                Cosmetics.Item eq = c.equipped(d, ty);
                List<Component> lore = new ArrayList<>(l().lines("type-" + ty.id + "-desc"));
                lore.add(Component.empty());
                lore.add(l().fmt("menu-shop-count", Placeholder.unparsed("owned", String.valueOf(owned)),
                        Placeholder.unparsed("total", String.valueOf(list.size()))));
                lore.add(eq == null ? l().fmt("menu-shop-none")
                        : l().fmt("menu-shop-equipped", Placeholder.component("item", c.render(eq, p.getName()))));
                lore.add(Component.empty());
                lore.add(l().fmt("menu-shop-open"));
                Material icon = mat("shop.types." + ty.id + ".material", ty.icon);
                gg.set(slot("shop.types." + ty.id + ".slot", TYPE_SLOTS[i]), Items.of(icon, l().fmt("type-" + ty.id), lore), cl -> {
                    sound(p, "click");
                    openCategory(p, ty, 0);
                });
            }
            gg.set(0, collections.profileHead(p), null);
            gg.set(8, collections.leaderboardItem(p), cl -> collections.cycleLeaderboard(p, cl));
            gg.set(45, Items.of(Material.ARMOR_STAND, l().fmt("wardrobe-title"), List.of(l().fmt("wardrobe-open-hint"))), cl -> collections.openWardrobe(p));
            gg.set(47, Items.of(Material.SPYGLASS, l().fmt("scout-title"), List.of(l().fmt("scout-open-hint"))), cl -> collections.openScout(p,0));
            gg.set(49, Items.of(Material.EMERALD, l().fmt("official-shop-title"), List.of(l().fmt("official-shop-hint"))), cl -> collections.openOfficialShop(p,0));
            String back = backCommand();
            gg.set(53, back.isEmpty()
                    ? Items.of(Material.BARRIER, l().fmt("menu-close"), null)
                    : Items.of(Material.ARROW, l().fmt("menu-back"), null), cl -> {
                sound(p, "click");
                p.closeInventory();
                if (!back.isEmpty()) p.performCommand(back);
            });
        });
        open(g, p);
    }

    void openCategory(Player p, CType type, int page) {
        Cosmetics c = plugin.cosmetics();
        if (c == null) {
            l().send(p, "module-disabled");
            return;
        }
        Component title = l().fmt("menu-cat-title", Placeholder.unparsed("type", Styler.plain(l().raw("type-" + type.id), 30)));
        Gui g = gui(p, "category", title, 6, gg -> {
            Store.PData d = plugin.store().of(p);
            List<Cosmetics.Item> list = c.list(type, true).stream().filter(it -> c.visibleTo(p, it)).toList();
            int[] area = slots(cfg.getString("category.items-slots", CATEGORY_AREA), slots(CATEGORY_AREA, new int[0]));
            // Slots reservados para controles nunca deben convertirse en slots de cosméticos.
            area = java.util.Arrays.stream(area).filter(s -> s != 45 && s != 48 && s != 49 && s != 50 && s != 53).toArray();
            boolean prefixToggle = type == CType.PREFIX;
            if (area.length == 0 || (prefixToggle && area.length < 2)) {
                area = java.util.Arrays.stream(slots(CATEGORY_AREA, new int[0]))
                        .filter(s -> s != 45 && s != 48 && s != 49 && s != 50 && s != 53).toArray();
            }
            int offset = prefixToggle ? 1 : 0;
            if (prefixToggle && area.length > 0) {
                gg.set(area[0], Items.of(d.showPrefix ? Material.NAME_TAG : Material.BARRIER,
                        l().fmt(d.showPrefix ? "prefix-visible" : "prefix-hidden"),
                        List.of(l().fmt("prefix-toggle-hint"), l().fmt("prefix-rank-style-hint"))), cl -> {
                    d.showPrefix = !d.showPrefix;
                    plugin.store().touch();
                    plugin.bridge().refresh(p);
                    openCategory(p, CType.PREFIX, pgForPrefix(page));
                });
            }
            int per = area.length - offset;
            if (per <= 0) {
                // Última barrera ante una configuración dañada: usar el área segura por defecto.
                area = java.util.Arrays.stream(slots(CATEGORY_AREA, new int[0]))
                        .filter(s -> s != 45 && s != 48 && s != 49 && s != 50 && s != 53).toArray();
                offset = prefixToggle ? 1 : 0;
                per = Math.max(1, area.length - offset);
            }
            int pages = Math.max(1, (list.size() + per - 1) / per);
            int pg = Math.min(Math.max(0, page), pages - 1);
            for (int i = 0; i < per; i++) {
                int idx = pg * per + i;
                if (idx >= list.size()) break;
                Cosmetics.Item it = list.get(idx);
                gg.set(area[i + offset], icon(p, d, it), cl -> clickCosmetic(gg, p, type, pg, it, cl));
            }
            gg.set(slot("category.back-slot", 45), Items.of(Material.ARROW, l().fmt("menu-back"), null), cl -> {
                sound(p, "click");
                openShop(p);
            });
            if (pg > 0) {
                gg.set(slot("category.prev-slot", 48), Items.of(Material.ARROW, l().fmt("menu-prev"), null), cl -> openCategory(p, type, pg - 1));
            }
            gg.set(slot("category.page-slot", 49), Items.of(Material.PAPER,
                    l().fmt("menu-page", Placeholder.unparsed("page", String.valueOf(pg + 1)), Placeholder.unparsed("pages", String.valueOf(pages))),
                    List.of(l().fmt("menu-balance-line", Placeholder.unparsed("coins", plugin.money().fmt(plugin.money().balance(p)))))), null);
            if (pg < pages - 1) {
                gg.set(slot("category.next-slot", 50), Items.of(Material.ARROW, l().fmt("menu-next"), null), cl -> openCategory(p, type, pg + 1));
            }
            gg.set(slot("category.unequip-slot", 53), button(Material.BARRIER, "menu-cat-unequip"), cl -> {
                c.unequip(p, type);
                l().send(p, "cos-unequipped");
                sound(p, "click");
                gg.render();
            });
        });
        open(g, p);
    }

    private int pgForPrefix(int page) { return Math.max(0, page); }

    private ItemStack icon(Player p, Store.PData d, Cosmetics.Item it) {
        Cosmetics c = plugin.cosmetics();
        Cosmetics.Item cur = c.equipped(d, it.type());
        boolean eq = cur != null && cur.id().equals(it.id());
        boolean owns = c.owns(p, d, it);
        List<Component> lore = new ArrayList<>();
        lore.add(l().fmt("rarity-" + it.rarity()));
        lore.add(l().fmt("scout-circulation", Placeholder.unparsed("count", String.valueOf(plugin.store().circulation(it.key()))), Placeholder.unparsed("limit", plugin.getConfig().getLong("limits." + it.key(), 0L) == 0 ? "∞" : String.valueOf(plugin.getConfig().getLong("limits." + it.key())))));
        int serial = plugin.store().serial(it.key());
        if (serial > 0) lore.add(l().fmt("scout-serial", Placeholder.unparsed("serial", String.valueOf(serial))));
        int playerSerial = d.owned.contains(it.key()) ? d.serials.getOrDefault(it.key(), 0) : 0;
        if (playerSerial > 0) lore.add(l().fmt("scout-your-serial", Placeholder.unparsed("serial", String.valueOf(playerSerial))));
        lore.add(Component.empty());
        if (eq) lore.add(l().fmt("menu-cos-equipped"));
        else if (owns) lore.add(l().fmt("menu-cos-owned"));
        else lore.add(l().fmt("menu-cos-price", Placeholder.unparsed("price", plugin.money().fmt(it.price()))));
        lore.add(Component.empty());
        lore.addAll(l().lines(eq ? "menu-cos-hint-unequip" : owns ? "menu-cos-hint-equip" : "menu-cos-hint-buy"));
        return Items.glow(Items.of(it.icon(), c.render(it, p.getName()), lore), eq || it.type() == CType.TAG);
    }

    private void clickCosmetic(Gui g, Player p, CType type, int pg, Cosmetics.Item it, ClickType click) {
        Cosmetics c = plugin.cosmetics();
        if (c == null) return;
        Store.PData d = plugin.store().of(p);
        if (click.isRightClick()) {
            c.preview(p, it);
            return;
        }
        sound(p, "click");
        Cosmetics.Item eq = c.equipped(d, type);
        if (eq != null && eq.id().equals(it.id())) {
            c.unequip(p, type);
            l().send(p, "cos-unequipped");
            g.render();
        } else if (c.owns(p, d, it)) {
            if (!c.equip(p, it)) {
                l().send(p, "cos-disabled");
                g.render();
                return;
            }
            sound(p, "equip");
            l().send(p, "cos-equipped", Placeholder.component("item", c.render(it, p.getName())));
            g.render();
        } else if (cfg.getBoolean("confirm.enabled", true)) {
            openConfirm(p, type, pg, it);
        } else {
            buy(p, it);
            g.render();
        }
    }

    private void openConfirm(Player p, CType type, int pg, Cosmetics.Item it) {
        Cosmetics c = plugin.cosmetics();
        if (c == null) return;
        Gui g = gui(p, "confirm", l().fmt("menu-confirm-title"), 3, gg -> {
            Store.PData d = plugin.store().of(p);
            TagResolver price = Placeholder.unparsed("price", plugin.money().fmt(it.price()));
            gg.set(slot("confirm.yes-slot", 11), button(Material.LIME_CONCRETE, "menu-confirm-yes", price), cl -> {
                buy(p, it);
                openCategory(p, type, pg);
            });
            gg.set(slot("confirm.item-slot", 13), icon(p, d, it), cl -> c.preview(p, it));
            gg.set(slot("confirm.no-slot", 15), button(Material.RED_CONCRETE, "menu-confirm-no"), cl -> {
                sound(p, "click");
                openCategory(p, type, pg);
            });
        });
        open(g, p);
    }

    /** Compra y (según shop.auto-equip) equipa. Envía el resultado al jugador. */
    void buy(Player p, Cosmetics.Item it) {
        Cosmetics c = plugin.cosmetics();
        if (c == null) {
            l().send(p, "module-disabled");
            return;
        }
        it = c.get(it.type(), it.id());
        if (it == null || !it.enabled()) {
            l().send(p, "cos-disabled");
            return;
        }
        Component shown = c.render(it, p.getName());
        switch (c.buy(p, it)) {
            case OK -> {
                l().send(p, "cos-bought", Placeholder.component("item", shown),
                        Placeholder.unparsed("price", plugin.money().fmt(it.price())));
                sound(p, "purchase");
                if (plugin.getConfig().getBoolean("shop.auto-equip", true)) c.equip(p, it);
            }
            case NOT_ENOUGH -> {
                sound(p, "error");
                l().send(p, "cos-not-enough", Placeholder.unparsed("price", plugin.money().fmt(it.price())),
                        Placeholder.unparsed("balance", plugin.money().fmt(plugin.money().balance(p))));
            }
            case ALREADY -> l().send(p, "cos-already");
            case DISABLED -> l().send(p, "cos-disabled");
            case SOLD_OUT -> l().send(p, "cos-sold-out");
        }
    }
}
