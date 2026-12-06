package dev.minesource.sourcecosmetics;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Efectos visuales ligeros: partículas de jugador, estelas de flechas y brillo vanilla. */
final class Effects implements Listener {
    private record Trail(AbstractArrow arrow, String particle) {}

    private final SourceCosmetics plugin;
    private final Map<UUID, Trail> projectileTrails = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> appliedGlow = new ConcurrentHashMap<>();
    private org.bukkit.scheduler.BukkitTask playerTask;
    private org.bukkit.scheduler.BukkitTask projectileTask;

    Effects(SourceCosmetics plugin) { this.plugin = plugin; }

    void start() {
        playerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPlayers, 10L, 10L);
        projectileTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickProjectiles, 1L, 1L);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void stop() {
        if (playerTask != null) playerTask.cancel();
        if (projectileTask != null) projectileTask.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Boolean.TRUE.equals(appliedGlow.remove(p.getUniqueId()))) p.setGlowing(false);
        }
        projectileTrails.clear();
    }

    void refresh(Player p) {
        Cosmetics c = plugin.cosmetics();
        if (c == null) return;
        Cosmetics.Item glow = c.equipped(plugin.store().of(p), CType.GLOW);
        if (glow != null && plugin.getConfig().getBoolean("effects.glow.enabled", true)) {
            if (!p.isGlowing()) {
                p.setGlowing(true);
                appliedGlow.put(p.getUniqueId(), true);
            }
        } else if (Boolean.TRUE.equals(appliedGlow.remove(p.getUniqueId()))) {
            p.setGlowing(false);
        }
    }

    private Particle particle(String raw, Particle fallback) {
        if (raw == null) return fallback;
        try {
            return Particle.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private void tickPlayers() {
        if (plugin.cosmetics() == null || !plugin.getConfig().getBoolean("effects.particles.enabled", true)) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            Cosmetics.Item item = plugin.cosmetics().equipped(plugin.store().of(p), CType.PARTICLE);
            if (item == null) continue;
            Particle effect = particle(item.value(), Particle.END_ROD);
            Location at = p.getLocation().add(0, 0.15, 0);
            p.getWorld().spawnParticle(effect, at, 2, 0.28, 0.12, 0.28, 0.005);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile instanceof AbstractArrow arrow)) return;
        if (!(arrow.getShooter() instanceof Player shooter)) return;
        if (plugin.cosmetics() == null) return;
        Cosmetics.Item item = plugin.cosmetics().equipped(plugin.store().of(shooter), CType.ARROWTRAIL);
        if (item == null) return;
        int cap = Math.max(1, plugin.getConfig().getInt("effects.arrow-trails.max-tracked-projectiles", 512));
        if (projectileTrails.size() >= cap) return;
        projectileTrails.put(arrow.getUniqueId(), new Trail(arrow, item.value()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Trail trail = projectileTrails.remove(event.getEntity().getUniqueId());
        if (trail == null) return;
        Location at = event.getEntity().getLocation();
        if (at.getWorld() != null) {
            at.getWorld().spawnParticle(particle(trail.particle(), Particle.FLAME), at, 5, 0.05, 0.05, 0.05, 0);
        }
    }

    private void tickProjectiles() {
        if (projectileTrails.isEmpty()) return;
        projectileTrails.forEach((id, trail) -> {
            AbstractArrow arrow = trail.arrow();
            if (!arrow.isValid() || arrow.isDead()) {
                projectileTrails.remove(id, trail);
                return;
            }
            Location at = arrow.getLocation();
            if (at.getWorld() != null) {
                at.getWorld().spawnParticle(particle(trail.particle(), Particle.FLAME), at, 3, 0.025, 0.025, 0.025, 0);
            }
            if (arrow.isOnGround()) projectileTrails.remove(id, trail);
        });
    }
}
