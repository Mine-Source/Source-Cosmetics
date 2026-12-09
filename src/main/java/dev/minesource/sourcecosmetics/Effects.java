package dev.minesource.sourcecosmetics;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Efectos visuales centralizados. Una sola tarea atiende partículas de jugadores,
 * animaciones y estelas; no crea una tarea por cosmético ni modifica scoreboards ajenos.
 */
final class Effects implements Listener {
    static final String SOURCE_GAMES_SESSION_METADATA = "sourcegames:active-session";
    static final String SOURCE_ADMIN_VANISH_METADATA = "sourceadmin:vanished";

    private record Trail(AbstractArrow arrow, String particle) {}

    private static final Set<String> ANIMATIONS = Set.of(
            "aurora", "orbit", "spiral", "halo", "wings", "runes",
            "inferno", "frost", "galaxy", "hearts", "volt", "totem"
    );

    static boolean validAnimation(String value) {
        return value != null && value.startsWith("anim:")
                && ANIMATIONS.contains(value.substring(5).toLowerCase(java.util.Locale.ROOT));
    }

    static boolean validParticle(String value) {
        if (value == null) return false;
        try {
            return Particle.valueOf(value.trim().toUpperCase(java.util.Locale.ROOT)).getDataType() == Void.class;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private final SourceCosmetics plugin;
    private final Map<UUID, Trail> projectileTrails = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> appliedGlow = new ConcurrentHashMap<>();
    private org.bukkit.scheduler.BukkitTask playerTask;
    private org.bukkit.scheduler.BukkitTask projectileTask;
    private long animationTick;

    Effects(SourceCosmetics plugin) { this.plugin = plugin; }

    void start() {
        // 4 actualizaciones por segundo: suficiente para movimiento fluido sin saturar el servidor.
        playerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPlayers, 5L, 5L);
        projectileTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickProjectiles, 2L, 2L);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void stop() {
        if (playerTask != null) playerTask.cancel();
        if (projectileTask != null) projectileTask.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (Boolean.TRUE.equals(appliedGlow.remove(p.getUniqueId()))) p.setGlowing(false);
        }
        appliedGlow.clear();
        projectileTrails.clear();
    }

    void refresh(Player p) {
        refreshGlow(p);
    }

    private void refreshGlow(Player p) {
        Cosmetics c = plugin.cosmetics();
        if (c == null) return;
        boolean allowed = !suppressedByGame(p);
        Cosmetics.Item glow = allowed ? c.equipped(plugin.store().of(p), CType.GLOW) : null;
        if (glow != null && plugin.getConfig().getBoolean("effects.glow.enabled", true)) {
            if (!p.isGlowing()) {
                p.setGlowing(true);
                appliedGlow.put(p.getUniqueId(), true);
            }
        } else if (Boolean.TRUE.equals(appliedGlow.remove(p.getUniqueId()))) {
            p.setGlowing(false);
        }
    }

    static boolean suppressForActiveGame(boolean respectSourceGames, boolean activeSession) {
        return respectSourceGames && activeSession;
    }

    static boolean suppressForVanishedStaff(boolean respectSourceAdmin, boolean vanished) {
        return respectSourceAdmin && vanished;
    }

    private boolean suppressedByGame(Player player) {
        boolean game = suppressForActiveGame(
                plugin.getConfig().getBoolean("effects.respect-sourcegames-session", true),
                player.hasMetadata(SOURCE_GAMES_SESSION_METADATA));
        boolean vanished = suppressForVanishedStaff(
                plugin.getConfig().getBoolean("effects.hide-when-sourceadmin-vanished", true),
                player.hasMetadata(SOURCE_ADMIN_VANISH_METADATA));
        return game || vanished;
    }

    private Particle particle(String raw, Particle fallback) {
        if (raw == null) return fallback;
        try {
            Particle parsed = Particle.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
            // El overload usado abajo solo admite partículas sin payload (Void). Evita
            // IllegalArgumentException repetidas por DUST, ITEM, BLOCK, etc.
            return parsed.getDataType() == Void.class ? parsed : fallback;
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private void tickPlayers() {
        if (plugin.cosmetics() == null) return;
        boolean particlesEnabled = plugin.getConfig().getBoolean("effects.particles.enabled", true);
        boolean animations = plugin.getConfig().getBoolean("effects.animations.enabled", true);
        int cap = Math.max(1, Math.min(24, plugin.getConfig().getInt("effects.animations.particles-per-player", 14)));
        long phase = ++animationTick;
        for (Player p : Bukkit.getOnlinePlayers()) {
            // SourceGames publica una marca Bukkit opcional; no hay dependencia entre plugins.
            // Reconciliar también aquí detecta el inicio/fin de una partida sin polling adicional.
            refreshGlow(p);
            if (!particlesEnabled || suppressedByGame(p)) continue;
            Cosmetics.Item item = plugin.cosmetics().equipped(plugin.store().of(p), CType.PARTICLE);
            if (item == null) continue;
            String value = item.value();
            if (animations && value != null && value.startsWith("anim:")) {
                spawnAnimated(p.getWorld(), p.getLocation(), value, phase, cap);
            } else {
                Particle effect = particle(value, Particle.END_ROD);
                Location at = p.getLocation().add(0, 0.15, 0);
                p.getWorld().spawnParticle(effect, at, 2, 0.28, 0.12, 0.28, 0.005);
            }
        }
    }

    /** Patrones deterministas; cada patrón emite como máximo el presupuesto configurado. */
    private void spawnAnimated(World world, Location origin, String id, long phase, int budget) {
        if (world == null || id == null || !id.startsWith("anim:")) return;
        String key = id.substring(5).toLowerCase(java.util.Locale.ROOT);
        double t = phase * 0.22;
        double baseY = origin.getY() + 0.15;
        int count = Math.max(1, Math.min(32, budget));
        switch (key) {
            case "aurora" -> ring(world, origin, baseY + 0.25 + Math.sin(t) * 0.12, 0.72, count, Particle.END_ROD, t);
            case "orbit" -> {
                for (int i = 0; i < count; i++) {
                    double a = t + (Math.PI * 2 * i / count);
                    point(world, origin, Math.cos(a) * 0.78, 0.85 + Math.sin(a * 2) * 0.28, Math.sin(a) * 0.78, Particle.PORTAL);
                }
            }
            case "spiral" -> {
                for (int i = 0; i < count; i++) {
                    double a = t + i * 0.48;
                    double y = 0.12 + (i / (double) count) * 1.65;
                    point(world, origin, Math.cos(a) * (0.18 + y * 0.24), y, Math.sin(a) * (0.18 + y * 0.24), Particle.SOUL_FIRE_FLAME);
                }
            }
            case "halo" -> ring(world, origin, baseY + 2.05, 0.58, count, Particle.END_ROD, t);
            case "wings" -> {
                for (int i = 0; i < count / 2; i++) {
                    double f = i / (double) Math.max(1, count / 2);
                    double y = 0.55 + f * 1.0;
                    double x = 0.25 + f * 0.95;
                    point(world, origin, x, y, Math.sin(t + f * 2) * 0.12, Particle.END_ROD);
                    point(world, origin, -x, y, Math.sin(t + f * 2) * 0.12, Particle.END_ROD);
                }
            }
            case "runes" -> {
                for (int i = 0; i < count; i++) {
                    double a = (Math.PI * 2 * i / count) + t * 0.35;
                    double r = i % 2 == 0 ? 0.72 : 0.48;
                    point(world, origin, Math.cos(a) * r, 0.45 + (i % 3) * 0.42, Math.sin(a) * r, Particle.WITCH);
                }
            }
            case "inferno" -> {
                for (int i = 0; i < count; i++) {
                    double a = t * 1.5 + i * 0.62;
                    double y = 0.12 + (i / (double) count) * 1.5;
                    point(world, origin, Math.cos(a) * 0.38, y, Math.sin(a) * 0.38, i % 2 == 0 ? Particle.FLAME : Particle.SOUL_FIRE_FLAME);
                }
            }
            case "frost" -> {
                for (int i = 0; i < count; i++) {
                    double a = t + i * (Math.PI * 2 / count);
                    point(world, origin, Math.cos(a) * 0.68, 0.35 + Math.sin(t + i) * 0.55, Math.sin(a) * 0.68, Particle.CHERRY_LEAVES);
                }
            }
            case "galaxy" -> {
                ring(world, origin, baseY + 0.45, 0.9, count / 2 + 1, Particle.PORTAL, -t);
                ring(world, origin, baseY + 1.15, 0.52, count / 2 + 1, Particle.END_ROD, t * 1.4);
            }
            case "hearts" -> {
                double pulse = 0.75 + Math.sin(t * 1.8) * 0.16;
                for (int i = 0; i < count; i++) {
                    double a = Math.PI * 2 * i / count;
                    point(world, origin, Math.cos(a) * pulse, 0.85 + Math.sin(a * 2) * 0.18, Math.sin(a) * pulse, Particle.HEART);
                }
            }
            case "volt" -> {
                for (int i = 0; i < count; i++) {
                    double a = t * 1.7 + i * 2.4;
                    double r = 0.25 + (i % 3) * 0.22;
                    point(world, origin, Math.cos(a) * r, 0.25 + (i % 4) * 0.4, Math.sin(a) * r, Particle.ELECTRIC_SPARK);
                }
            }
            case "totem" -> ring(world, origin, baseY + 0.9 + Math.sin(t) * 0.35, 0.65, count, Particle.TOTEM_OF_UNDYING, t);
            default -> world.spawnParticle(Particle.END_ROD, origin.clone().add(0, 0.2, 0), 2, 0.25, 0.2, 0.25, 0.01);
        }
    }

    private void ring(World world, Location origin, double y, double radius, int count, Particle particle, double phase) {
        int n = Math.max(1, count);
        for (int i = 0; i < n; i++) {
            double a = phase + Math.PI * 2 * i / n;
            point(world, origin, Math.cos(a) * radius, y - origin.getY(), Math.sin(a) * radius, particle);
        }
    }

    private void point(World world, Location origin, double x, double y, double z, Particle particle) {
        world.spawnParticle(particle, origin.clone().add(x, y, z), 1, 0, 0, 0, 0);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        // El estado visual del jugador desaparece con la entidad; no retener UUIDs offline.
        appliedGlow.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!plugin.getConfig().getBoolean("effects.particles.enabled", true)) return;
        Projectile projectile = event.getEntity();
        if (!(projectile instanceof AbstractArrow arrow)) return;
        if (!(arrow.getShooter() instanceof Player shooter)) return;
        if (suppressedByGame(shooter)) return;
        if (plugin.cosmetics() == null) return;
        Cosmetics.Item item = plugin.cosmetics().equipped(plugin.store().of(shooter), CType.ARROWTRAIL);
        if (item == null) return;
        int cap = Math.max(1, Math.min(512, plugin.getConfig().getInt("effects.arrow-trails.max-tracked-projectiles", 512)));
        if (projectileTrails.size() >= cap) return;
        projectileTrails.put(arrow.getUniqueId(), new Trail(arrow, item.value()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Trail trail = projectileTrails.remove(event.getEntity().getUniqueId());
        if (trail == null || !plugin.getConfig().getBoolean("effects.particles.enabled", true)) return;
        if (event.getEntity().getShooter() instanceof Player shooter && suppressedByGame(shooter)) return;
        Location at = event.getEntity().getLocation();
        if (at.getWorld() == null) return;
        if (trail.particle().startsWith("anim:")) {
            if (plugin.getConfig().getBoolean("effects.animations.enabled", true)) {
                spawnAnimated(at.getWorld(), at, trail.particle(), animationTick++, 8);
            }
        } else {
            at.getWorld().spawnParticle(particle(trail.particle(), Particle.FLAME), at, 5, 0.05, 0.05, 0.05, 0);
        }
    }

    private void tickProjectiles() {
        if (projectileTrails.isEmpty()) return;
        if (!plugin.getConfig().getBoolean("effects.particles.enabled", true)) {
            projectileTrails.clear();
            return;
        }
        boolean animations = plugin.getConfig().getBoolean("effects.animations.enabled", true);
        long phase = animationTick;
        projectileTrails.forEach((id, trail) -> {
            AbstractArrow arrow = trail.arrow();
            if (arrow.getShooter() instanceof Player shooter && suppressedByGame(shooter)) {
                projectileTrails.remove(id, trail);
                return;
            }
            if (!arrow.isValid() || arrow.isDead()) {
                projectileTrails.remove(id, trail);
                return;
            }
            Location at = arrow.getLocation();
            if (at.getWorld() != null) {
                if (trail.particle().startsWith("anim:")) {
                    if (animations && (phase & 1L) == 0L) spawnAnimated(at.getWorld(), at, trail.particle(), phase, 5);
                } else {
                    at.getWorld().spawnParticle(particle(trail.particle(), Particle.FLAME), at, 3, 0.025, 0.025, 0.025, 0);
                }
            }
            if (arrow.isOnGround()) projectileTrails.remove(id, trail);
        });
    }
}
