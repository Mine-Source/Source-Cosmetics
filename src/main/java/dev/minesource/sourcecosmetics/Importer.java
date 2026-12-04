package dev.minesource.sourcecosmetics;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.UUID;

/**
 * Trae el catálogo (cosmetics/*.yml) y las compras/equipados (data.yml) de SourceChat 3.x. No borra nada de SourceChat
 * y se puede repetir sin duplicar: solo añade lo que falta. Las monedas se quedan en SourceChat.
 */
final class Importer {

    record Result(int items, int players, int owned, boolean found) {
    }

    private Importer() {
    }

    static Result run(SourceCosmetics plugin) {
        File root = new File(plugin.getDataFolder().getParentFile(), "SourceChat");
        File cats = new File(root, "cosmetics");
        File data = new File(root, "data.yml");
        if (!cats.isDirectory() && !data.isFile()) return new Result(0, 0, 0, false);
        int items = cats.isDirectory() ? plugin.cosmetics().importFrom(cats) : 0;
        int players = 0;
        int owned = 0;
        if (data.isFile()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(data);
            ConfigurationSection pl = y.getConfigurationSection("players");
            if (pl != null) {
                for (String key : pl.getKeys(false)) {
                    UUID id;
                    try {
                        id = UUID.fromString(key);
                    } catch (IllegalArgumentException ex) {
                        continue;
                    }
                    ConfigurationSection c = pl.getConfigurationSection(key);
                    if (c == null) continue;
                    java.util.List<String> o = c.getStringList("owned");
                    ConfigurationSection eq = c.getConfigurationSection("equipped");
                    if (o.isEmpty() && eq == null) continue;
                    Store.PData d = plugin.store().get(id);
                    boolean changed = false;
                    for (String k : o) if (d.owned.add(k)) {
                        owned++;
                        changed = true;
                    }
                    if (eq != null) {
                        for (String t : eq.getKeys(false)) {
                            String v = eq.getString(t);
                            if (v != null && !d.equipped.containsKey(t)) {
                                d.equipped.put(t, v);
                                changed = true;
                            }
                        }
                    }
                    if (d.name == null && c.getString("name") != null) d.name = c.getString("name");
                    if (changed) players++;
                }
            }
            plugin.store().touch();
        }
        plugin.store().flush();
        return new Result(items, players, owned, true);
    }
}
