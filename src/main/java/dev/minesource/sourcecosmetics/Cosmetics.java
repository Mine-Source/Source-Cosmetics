package dev.minesource.sourcecosmetics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Catálogo de cosméticos y su lógica: comprar, equipar, quitar, renderizar.
 * Cada tipo vive en plugins/SourceCosmetics/cosmetics/<tipo>.yml.
 */
final class Cosmetics {

    record Item(CType type, String id, String name, String value, String subtitle, long price,
                Material icon, String rarity, String permission, boolean enabled) {
        String key() { return type.id + ":" + id; }
        Item withPrice(long p) { return new Item(type, id, name, value, subtitle, p, icon, rarity, permission, enabled); }
        Item withEnabled(boolean e) { return new Item(type, id, name, value, subtitle, price, icon, rarity, permission, e); }
    }

    enum Result { OK, ALREADY, NOT_ENOUGH, DISABLED, SOLD_OUT }

    private final SourceCosmetics plugin;
    private volatile Map<CType, Map<String, Item>> items = new EnumMap<>(CType.class);

    Cosmetics(SourceCosmetics plugin) { this.plugin = plugin; }

    // ------------------------------------------------------------ carga y guardado

    void load() {
        Map<CType, Map<String, Item>> m = new EnumMap<>(CType.class);
        File dir = new File(plugin.getDataFolder(), "cosmetics");
        dir.mkdirs();
        for (CType t : CType.values()) {
            File f = new File(dir, t.id + ".yml");
            Map<String, Item> map = new LinkedHashMap<>();
            if (!f.exists()) {
                if (plugin.getConfig().getBoolean("catalog.create-defaults", true)) {
                    for (Item it : QuickSetup.build(plugin, t, Styler.defaults(t), Set.of())) map.put(it.id(), it);
                }
                m.put(t, map);
                if (!write(t, map)) throw new IllegalStateException("No se pudo crear cosmetics/" + t.id + ".yml");
                continue;
            }
            YamlConfiguration y = SafeYaml.load(f, "cosmetics/" + t.id + ".yml");
            ConfigurationSection sec = y.getConfigurationSection("items");
            if (sec != null) {
                for (String id : sec.getKeys(false)) {
                    ConfigurationSection s = sec.getConfigurationSection(id);
                    Item it = s == null ? null : read(t, id.toLowerCase(Locale.ROOT), s);
                    if (it == null) {
                        plugin.getLogger().warning("cosmetics/" + t.id + ".yml: '" + id + "' no tiene 'value' y se ignora.");
                        continue;
                    }
                    map.put(it.id(), it);
                }
            }
            m.put(t, map);
        }

        boolean installPolishedPack = plugin.getConfig().getBoolean("catalog.create-defaults", true)
                && !plugin.getConfig().getBoolean("catalog.polished-pack-installed", false);
        boolean installExpandedPack = plugin.getConfig().getBoolean("catalog.create-defaults", true)
                && plugin.getConfig().getInt("catalog.pack-version", 0) < 2;
        boolean migrateHashtagTags = plugin.getConfig().getBoolean("catalog.create-defaults", true)
                && plugin.getConfig().getInt("catalog.pack-version", 0) < 3;
        boolean installAnimatedPack = plugin.getConfig().getBoolean("catalog.create-defaults", true)
                && plugin.getConfig().getInt("catalog.pack-version", 0) < 4;

        if (installPolishedPack || installExpandedPack || migrateHashtagTags || installAnimatedPack) {
            int added = 0;
            for (CType t : CType.values()) {
                Map<String, Item> existing = m.getOrDefault(t, Map.of());
                if (t == CType.TAG && migrateHashtagTags && !existing.isEmpty()) {
                    Map<String, Item> migrated = new LinkedHashMap<>(existing);
                    // Migra los 300 tags del paquete anterior conservando sus IDs, compras y precios.
                    List<Item> oldPack = QuickSetup.build(plugin, t, CatalogPack.legacyTagDefaults(), Set.of());
                    List<Item> newPack = QuickSetup.build(plugin, t, CatalogPack.defaults(t), Set.of());
                    for (int i = 0; i < Math.min(oldPack.size(), newPack.size()); i++) {
                        Item oldDefault = oldPack.get(i);
                        Item current = migrated.get(oldDefault.id());
                        Item replacement = newPack.get(i);
                        if (current != null && current.name().equals(oldDefault.name())
                                && current.value().equals(oldDefault.value())) {
                            migrated.put(current.id(), new Item(t, current.id(), replacement.name(), replacement.value(),
                                    current.subtitle(), current.price(), current.icon(), current.rarity(),
                                    current.permission(), current.enabled()));
                        }
                    }
                    // Los tags base conservan su ID y pasan de VIP a #VIP, etc.
                    for (Item replacement : QuickSetup.build(plugin, t, Styler.defaults(t), Set.of())) {
                        Item current = migrated.get(replacement.id());
                        if (current != null && replacement.name().startsWith("#")
                                && current.name().equalsIgnoreCase(replacement.name().substring(1))) {
                            migrated.put(current.id(), new Item(t, current.id(), replacement.name(), replacement.value(),
                                    current.subtitle(), current.price(), current.icon(), current.rarity(),
                                    current.permission(), current.enabled()));
                        }
                    }
                    m.put(t, migrated);
                    existing = migrated;
                    if (!write(t, migrated)) throw new IllegalStateException("No se pudo guardar la migración de cosmetics/" + t.id + ".yml");
                }
                List<String> lines = new ArrayList<>();
                // Solo instalaciones que nunca recibieron el paquete anterior necesitan esos defaults.
                if (installPolishedPack) lines.addAll(Styler.defaults(t));
                if (installExpandedPack || installAnimatedPack) lines.addAll(CatalogPack.defaults(t));
                List<Item> additions = QuickSetup.build(plugin, t, lines, existing.keySet());
                if (!additions.isEmpty()) {
                    Map<String, Item> merged = new LinkedHashMap<>(existing);
                    for (Item it : additions) {
                        if (merged.putIfAbsent(it.id(), it) == null) added++;
                    }
                    m.put(t, merged);
                    if (!write(t, merged)) throw new IllegalStateException("No se pudo guardar cosmetics/" + t.id + ".yml");
                }
            }
            if (installPolishedPack) plugin.getConfig().set("catalog.polished-pack-installed", true);
            if (installExpandedPack || migrateHashtagTags || installAnimatedPack) plugin.getConfig().set("catalog.pack-version", 4);
            plugin.saveConfig();
            plugin.getLogger().info("Paquete de catálogo instalado: " + added + " cosméticos nuevos.");
        }
        items = m;
    }

    private static Item read(CType t, String id, ConfigurationSection s) {
        String value = s.getString("value", "");
        if (value.isEmpty()) return null;
        Material icon = Material.matchMaterial(s.getString("icon", t.icon.name()));
        if (icon == null || !icon.isItem()) icon = t.icon;
        String rarity = s.getString("rarity", "common").toLowerCase(Locale.ROOT);
        if (!Styler.isRarity(rarity)) rarity = "common";
        return new Item(t, id, s.getString("name", id), value, s.getString("subtitle", ""),
                Math.max(0, s.getLong("price", 0)), icon, rarity,
                s.getString("permission", ""), s.getBoolean("enabled", true));
    }

    private boolean write(CType t, Map<String, Item> map) {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of("SourceCosmetics · " + t.id, "Edita a mano o usa /scosmetics add y /scosmetics quick."));
        for (Item it : map.values()) {
            String b = "items." + it.id() + ".";
            y.set(b + "name", it.name());
            y.set(b + "value", it.value());
            if (!it.subtitle().isEmpty()) y.set(b + "subtitle", it.subtitle());
            y.set(b + "price", it.price());
            y.set(b + "icon", it.icon().name());
            y.set(b + "rarity", it.rarity());
            if (!it.permission().isEmpty()) y.set(b + "permission", it.permission());
            y.set(b + "enabled", it.enabled());
        }
        Path target = new File(plugin.getDataFolder(), "cosmetics/" + t.id + ".yml").toPath();
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(temp, y.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException ex) {
            try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
            plugin.getLogger().warning("No se pudo guardar cosmetics/" + t.id + ".yml; se conservó la versión anterior: " + ex.getMessage());
            return false;
        }
    }

    private synchronized boolean update(CType t, Consumer<Map<String, Item>> fn) {
        Map<String, Item> m = new LinkedHashMap<>(items.getOrDefault(t, Map.of()));
        fn.accept(m);
        // Primero persistir. Si falla el disco, el estado visible tampoco cambia.
        if (!write(t, m)) return false;
        Map<CType, Map<String, Item>> copy = new EnumMap<>(CType.class);
        copy.putAll(items);
        copy.put(t, m);
        items = copy;
        return true;
    }

    /** Copia al catálogo los cosméticos de otra carpeta cosmetics/ que aún no existan. */
    int importFrom(File dir) {
        int added = 0;
        for (CType t : CType.values()) {
            File f = new File(dir, t.id + ".yml");
            if (!f.isFile()) continue;
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            ConfigurationSection sec = y.getConfigurationSection("items");
            if (sec == null) continue;
            List<Item> fresh = new ArrayList<>();
            for (String id : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(id);
                Item it = s == null ? null : read(t, id.toLowerCase(Locale.ROOT), s);
                if (it != null && get(t, it.id()) == null) fresh.add(it);
            }
            if (!fresh.isEmpty()) {
                if (addAll(t, fresh)) added += fresh.size();
            }
        }
        return added;
    }

    // ------------------------------------------------------------ consulta

    Item get(CType t, String id) {
        return id == null ? null : items.getOrDefault(t, Map.of()).get(id.toLowerCase(Locale.ROOT));
    }

    List<Item> list(CType t, boolean onlyEnabled) {
        List<Item> out = new ArrayList<>();
        for (Item it : items.getOrDefault(t, Map.of()).values()) if (!onlyEnabled || it.enabled()) out.add(it);
        return out;
    }

    Set<String> ids(CType t) { return Set.copyOf(items.getOrDefault(t, Map.of()).keySet()); }

    int total() {
        int n = 0;
        for (Map<String, Item> m : items.values()) n += m.size();
        return n;
    }

    // ------------------------------------------------------------ administración

    boolean addAll(CType t, Collection<Item> add) {
        if (add.isEmpty()) return true;
        return update(t, m -> add.forEach(it -> m.putIfAbsent(it.id(), it)));
    }

    boolean remove(CType t, String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (get(t, key) == null) return false;
        return update(t, m -> m.remove(key));
    }

    boolean setPrice(CType t, String id, long price) {
        Item it = get(t, id);
        if (it == null) return false;
        return update(t, m -> m.put(it.id(), it.withPrice(Math.max(0, price))));
    }

    /** @return nuevo estado, o null si no existe o no pudo persistirse. */
    Boolean toggle(CType t, String id) {
        Item it = get(t, id);
        if (it == null) return null;
        boolean next = !it.enabled();
        return update(t, m -> m.put(it.id(), it.withEnabled(next))) ? next : null;
    }

    boolean visibleTo(Player p, Item it) { return it.permission().isEmpty() || p.hasPermission(it.permission()); }

    boolean owns(Player p, Store.PData d, Item it) {
        Item current = get(it.type(), it.id());
        if (current == null || !current.enabled() || !visibleTo(p, current)) return false;
        boolean unlimitedFree = current.price() <= 0 && plugin.getConfig().getLong("limits." + current.key(), 0L) <= 0;
        return unlimitedFree || d.owned.contains(current.key()) || d.testing.contains(current.key());
    }

    Result buy(Player p, Item it) {
        Store.PData d = plugin.store().of(p);
        // Los inventarios pueden permanecer abiertos mientras un admin edita el catálogo.
        // Nunca cobrar por un objeto obsoleto ni usar su precio antiguo.
        it = get(it.type(), it.id());
        if (it == null || !it.enabled() || !visibleTo(p, it)) return Result.DISABLED;
        if (owns(p, d, it)) return Result.ALREADY;
        long limit = plugin.getConfig().getLong("limits." + it.key(), 0L);
        int circulation = plugin.store().circulation(it.key());
        if (limit > 0 && circulation >= limit) return Result.SOLD_OUT;
        if (!plugin.money().withdraw(p, it.price())) return Result.NOT_ENOUGH;
        d.owned.add(it.key());
        d.serials.put(it.key(), plugin.store().serial(it.key()) + 1);
        d.name = p.getName();
        plugin.store().touch();
        return Result.OK;
    }

    boolean equip(Player p, Item it) {
        Store.PData d = plugin.store().of(p);
        Item current = get(it.type(), it.id());
        boolean adminTest = current != null && d.testing.contains(current.key());
        if (current == null || !current.enabled() || (!adminTest && !owns(p, d, current))) return false;
        d.equipped.put(current.type().id, current.id());
        d.name = p.getName();
        plugin.store().touch();
        plugin.bridge().refresh(p);
        return true;
    }

    void unequip(Player p, CType t) {
        plugin.store().of(p).equipped.remove(t.id);
        plugin.store().touch();
        plugin.bridge().refresh(p);
    }

    Item equipped(Store.PData d, CType t) {
        Item it = get(t, d.equipped.get(t.id));
        return it != null && it.enabled() ? it : null;
    }

    void sanitize(Player p, Store.PData d) {
        for (CType t : CType.values()) {
            String id = d.equipped.get(t.id);
            if (id == null) continue;
            Item it = get(t, id);
            if (it == null || !it.enabled() || !owns(p, d, it)) {
                d.equipped.remove(t.id);
                plugin.store().touch();
            }
        }
    }

    // ------------------------------------------------------------ renderizado

    Component render(Item it, String player) {
        TagResolver pl = Placeholder.unparsed("player", player);
        return switch (it.type()) {
            case NAMECOLOR, CHATCOLOR -> Text.SAFE.deserialize(it.value() + Text.MM.escapeTags(it.name()), pl);
            default -> Text.SAFE.deserialize(it.value(), pl);
        };
    }

    String value(Store.PData d, CType t) {
        if (t == CType.PREFIX && !d.showPrefix) return null;
        Item it = equipped(d, t);
        return it == null ? null : it.value();
    }

    Component component(Store.PData d, CType t) {
        String v = value(d, t);
        return v == null ? null : Text.SAFE.deserialize(v);
    }

    Component slot(Store.PData d, CType t) {
        if (t == CType.PREFIX && !d.showPrefix) return Component.empty();
        Component c = component(d, t);
        return c == null ? Component.empty() : c.append(Component.space());
    }

    String chatStyle(Store.PData d) { return value(d, CType.CHATCOLOR); }
    String nameStyle(Store.PData d) { return value(d, CType.NAMECOLOR); }

    Component message(CType t, Player p, Store.PData d, Component name) {
        String v = value(d, t);
        if (v == null) return null;
        return Text.SAFE.deserialize(v, Placeholder.component("player", name));
    }

    void showTitle(Player target, Item it, String playerName) {
        Title.Times times = Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(3000), Duration.ofMillis(800));
        TagResolver pl = Placeholder.unparsed("player", playerName);
        Component sub = it.subtitle().isEmpty() ? Component.empty() : Text.SAFE.deserialize(it.subtitle(), pl);
        target.showTitle(Title.title(Text.SAFE.deserialize(it.value(), pl), sub, times));
    }

    void joinTitle(Player p, Store.PData d) {
        // SourceChat consumes the published title metadata after its own MOTD, avoiding competing title packets.
        if (plugin.bridge().sourceChat()) return;
        Item it = equipped(d, CType.JOINTITLE);
        if (it == null) return;
        if (plugin.getConfig().getString("titles.audience", "self").equalsIgnoreCase("all")) {
            for (Player v : Bukkit.getOnlinePlayers()) showTitle(v, it, p.getName());
        } else {
            showTitle(p, it, p.getName());
        }
    }

    void preview(Player viewer, Item it) {
        Lang l = plugin.lang();
        Component shown = render(it, viewer.getName());
        String sample = Text.MM.escapeTags(l.raw("preview-sample"));
        switch (it.type()) {
            case JOINTITLE -> showTitle(viewer, it, viewer.getName());
            case CHATCOLOR -> viewer.sendMessage(l.fmt("preview-line", Placeholder.component("cosmetic", Component.empty()),
                    Placeholder.component("text", Text.SAFE.deserialize(it.value() + sample))));
            case NAMECOLOR, PREFIX, TAG -> viewer.sendMessage(l.fmt("preview-line", Placeholder.component("cosmetic", shown),
                    Placeholder.component("text", Text.MM.deserialize(sample))));
            default -> viewer.sendMessage(l.fmt("preview-line", Placeholder.component("cosmetic", Component.empty()),
                    Placeholder.component("text", shown)));
        }
    }
}
