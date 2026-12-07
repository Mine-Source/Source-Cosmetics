package dev.minesource.sourcecosmetics;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Datos de jugadores en data.yml (escritura asíncrona, atómica y solo si hubo cambios).
 * <p>
 * Identidad: servidores premium → UUID de Mojang. Servidores no premium (cracked) o proxies con UUID inestables →
 * UUID derivado del nombre (identity.mode: auto | uuid | name). La sal "SourceChat:" es la misma que usa SourceChat,
 * así los datos importados de SourceChat encajan sin conversión.
 */
final class Store {

    /** Datos de un jugador. */
    static final class PData {
        final Set<String> owned = ConcurrentHashMap.newKeySet();
        final Map<String, String> equipped = new ConcurrentHashMap<>();
        final Map<String, Map<String, String>> loadouts = new ConcurrentHashMap<>();
        final Map<String, Integer> serials = new ConcurrentHashMap<>();
        volatile boolean showPrefix = true;
        /** Probados por un admin sin comprar (no se guardan). */
        final Set<String> testing = ConcurrentHashMap.newKeySet();
        volatile long coins;
        volatile String name;

        boolean isDefault() {
            return owned.isEmpty() && equipped.isEmpty() && loadouts.isEmpty() && serials.isEmpty() && showPrefix && coins == 0 && name == null;
        }
    }

    record Target(UUID id, String name, Player online) {
    }

    private final SourceCosmetics plugin;
    private final Path file;
    private final Map<UUID, PData> map = new ConcurrentHashMap<>();
    private final AtomicBoolean dirty = new AtomicBoolean();
    /** Evita que un flush antiguo sobrescriba cambios o el guardado final. */
    private final AtomicLong revision = new AtomicLong();
    private final Object writeLock = new Object();
    private volatile Stats aggregate;
    private record Stats(Map<String, Integer> circulation, Map<String, Integer> serials) {}
    private final boolean nameMode;
    private volatile boolean loaded;

    Store(SourceCosmetics plugin) {
        this.plugin = plugin;
        this.file = plugin.getDataFolder().toPath().resolve("data.yml");
        String mode = java.util.Objects.toString(plugin.getConfig().getString("identity.mode", "auto"), "auto").toLowerCase(Locale.ROOT);
        this.nameMode = mode.equals("name") || (mode.equals("auto") && !Bukkit.getOnlineMode());
    }

    boolean nameMode() {
        return nameMode;
    }

    private static UUID derive(String name) {
        return UUID.nameUUIDFromBytes(("SourceChat:" + name.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8));
    }

    UUID id(OfflinePlayer p) {
        if (nameMode && p.getName() != null) return derive(p.getName());
        return p.getUniqueId();
    }

    PData of(OfflinePlayer p) {
        return get(id(p));
    }

    PData get(UUID id) {
        return map.computeIfAbsent(id, k -> new PData());
    }

    Target target(String name) {
        Player on = Bukkit.getPlayerExact(name);
        if (on != null) return new Target(id(on), on.getName(), on);
        if (nameMode) return new Target(derive(name), name, null);
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(name);
        if (op == null) return null;
        return new Target(op.getUniqueId(), op.getName() != null ? op.getName() : name, null);
    }

    int size() {
        return map.size();
    }

    Map<UUID, PData> snapshot() {
        return Map.copyOf(map);
    }

    private Stats stats() {
        Stats current = aggregate;
        if (current != null) return current;
        synchronized (this) {
            current = aggregate;
            if (current != null) return current;
            Map<String, Integer> circulation = new java.util.HashMap<>();
            Map<String, Integer> serials = new java.util.HashMap<>();
            for (PData data : map.values()) {
                for (String key : data.owned) circulation.merge(key, 1, Integer::sum);
                data.serials.forEach((key, value) -> serials.merge(key, value, Math::max));
            }
            current = new Stats(Map.copyOf(circulation), Map.copyOf(serials));
            aggregate = current;
            return current;
        }
    }

    int circulation(String cosmeticKey) {
        return stats().circulation().getOrDefault(cosmeticKey, 0);
    }

    int serial(String cosmeticKey) {
        return stats().serials().getOrDefault(cosmeticKey, 0);
    }

    // ------------------------------------------------------------ persistencia

    void load() {
        if (!Files.exists(file)) {
            loaded = true;
            return;
        }
        YamlConfiguration y = SafeYaml.load(file.toFile(), "data.yml");
        ConfigurationSection root = y.getConfigurationSection("players");
        if (root == null && y.contains("players")) {
            throw new IllegalStateException("data.yml contiene una sección 'players' inválida; no se sobrescribirá.");
        }
        if (root != null) {
            for (String key : root.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                ConfigurationSection c = root.getConfigurationSection(key);
                if (c == null) continue;
                PData p = new PData();
                p.name = c.getString("name");
                p.coins = Math.max(0, c.getLong("coins", 0L));
                p.owned.addAll(c.getStringList("owned"));
                p.showPrefix = c.getBoolean("show-prefix", true);
                ConfigurationSection serials = c.getConfigurationSection("serials");
                if (serials != null) for (String key2 : serials.getKeys(false)) p.serials.put(key2, Math.max(1, serials.getInt(key2, 1)));
                ConfigurationSection loadouts = c.getConfigurationSection("loadouts");
                if (loadouts != null) for (String set : loadouts.getKeys(false)) {
                    ConfigurationSection setSection = loadouts.getConfigurationSection(set);
                    if (setSection == null) continue;
                    Map<String, String> saved = new ConcurrentHashMap<>();
                    for (String type : setSection.getKeys(false)) { String value = setSection.getString(type); if (value != null) saved.put(type, value); }
                    p.loadouts.put(set, saved);
                }
                ConfigurationSection eq = c.getConfigurationSection("equipped");
                if (eq != null) {
                    for (String t : eq.getKeys(false)) {
                        String v = eq.getString(t);
                        if (v != null) p.equipped.put(t, v);
                    }
                }
                map.put(id, p);
                } catch (IllegalArgumentException ignored) {
                    // clave inválida: se omite
                }
            }
        }
        loaded = true;
    }

    void start() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::flush, 1200L, 1200L);
    }

    void touch() {
        // Serializa la invalidación con la sustitución del archivo para cerrar la carrera
        // entre el último chequeo de revisión y el movimiento atómico.
        synchronized (writeLock) {
            revision.incrementAndGet();
            aggregate = null;
            dirty.set(true);
        }
    }

    void flush() {
        if (!loaded) return;
        if (dirty.compareAndSet(true, false)) {
            long version = revision.get();
            String data = serialize();
            plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(data, version));
        }
    }

    /** Invalida snapshots antiguos y persiste siempre el estado actual al apagar el plugin. */
    void saveNow() {
        if (!loaded) return;
        dirty.set(false);
        long version = revision.incrementAndGet();
        write(serialize(), version);
    }

    private String serialize() {
        YamlConfiguration y = new YamlConfiguration();
        map.forEach((id, p) -> {
            if (p.isDefault()) return;
            String b = "players." + id + ".";
            if (p.name != null) y.set(b + "name", p.name);
            if (p.coins != 0) y.set(b + "coins", p.coins);
            if (!p.owned.isEmpty()) y.set(b + "owned", p.owned.stream().sorted().toList());
            if (!p.showPrefix) y.set(b + "show-prefix", false);
            p.serials.forEach((key, serial) -> y.set(b + "serials." + key, serial));
            p.loadouts.forEach((set, values) -> values.forEach((type, value) -> y.set(b + "loadouts." + set + "." + type, value)));
            p.equipped.forEach((t, v) -> y.set(b + "equipped." + t, v));
        });
        return y.saveToString();
    }

    private void write(String data, long version) {
        synchronized (writeLock) {
            // Un snapshot deja de ser válido en cuanto se registra una modificación posterior.
            if (version != revision.get()) return;
            try {
                Files.createDirectories(file.getParent());
                Path tmp = file.resolveSibling("data.yml.tmp");
                Files.writeString(tmp, data, StandardCharsets.UTF_8);
                // También comprobar después de escribir el temporal: touch() puede ocurrir mientras se escribe.
                if (version != revision.get()) {
                    Files.deleteIfExists(tmp);
                    return;
                }
                try {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ex) {
                // Mantener el estado pendiente para que el siguiente flush periódico reintente.
                if (version == revision.get()) dirty.set(true);
                plugin.getLogger().warning("No se pudo guardar data.yml; se reintentará: " + ex.getMessage());
            }
        }
    }
}
