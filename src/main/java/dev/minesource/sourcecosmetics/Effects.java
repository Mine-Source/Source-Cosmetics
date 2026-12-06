package dev.minesource.sourcecosmetics;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.ProjectileHitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Efectos visuales ligeros: partículas de jugador, estelas de proyectil y brillo vanilla. */
final class Effects implements Listener {
    private final SourceCosmetics plugin;
    private final Map<UUID,String> projectileTrails = new ConcurrentHashMap<>();
    private final Map<UUID,Boolean> appliedGlow = new ConcurrentHashMap<>();
    private org.bukkit.scheduler.BukkitTask playerTask;
    private org.bukkit.scheduler.BukkitTask projectileTask;

    Effects(SourceCosmetics plugin) { this.plugin=plugin; }

    void start() {
        playerTask=Bukkit.getScheduler().runTaskTimer(plugin,this::tickPlayers,10L,10L);
        projectileTask=Bukkit.getScheduler().runTaskTimer(plugin,this::tickProjectiles,1L,1L);
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }

    void stop() {
        if(playerTask!=null)playerTask.cancel();
        if(projectileTask!=null)projectileTask.cancel();
        for(Player p:Bukkit.getOnlinePlayers()) {
            if(Boolean.TRUE.equals(appliedGlow.remove(p.getUniqueId()))) p.setGlowing(false);
        }
        projectileTrails.clear();
    }

    void refresh(Player p) {
        Cosmetics c=plugin.cosmetics();
        if(c==null)return;
        Cosmetics.Item glow=c.equipped(plugin.store().of(p),CType.GLOW);
        if(glow!=null && plugin.getConfig().getBoolean("effects.glow.enabled",true)) {
            if(!p.isGlowing()) {
                p.setGlowing(true);
                appliedGlow.put(p.getUniqueId(),true);
            }
        } else if(Boolean.TRUE.equals(appliedGlow.remove(p.getUniqueId()))) {
            p.setGlowing(false);
        }
    }

    private Particle particle(String raw,Particle fallback) {
        if(raw==null)return fallback;
        try{return Particle.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));}
        catch(IllegalArgumentException ex){return fallback;}
    }

    private void tickPlayers() {
        if(plugin.cosmetics()==null || !plugin.getConfig().getBoolean("effects.particles.enabled",true))return;
        for(Player p:Bukkit.getOnlinePlayers()) {
            Cosmetics.Item item=plugin.cosmetics().equipped(plugin.store().of(p),CType.PARTICLE);
            if(item==null)continue;
            Particle particle=particle(item.value(),Particle.END_ROD);
            Location at=p.getLocation().add(0,0.15,0);
            p.getWorld().spawnParticle(particle,at,2,0.28,0.12,0.28,0.005);
        }
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if(!(event.getEntity() instanceof Projectile projectile))return;
        if(!(projectile.getShooter() instanceof Player shooter))return;
        if(plugin.cosmetics()==null)return;
        Cosmetics.Item item=plugin.cosmetics().equipped(plugin.store().of(shooter),CType.ARROWTRAIL);
        if(item==null)return;
        if(projectileTrails.size()>=plugin.getConfig().getInt("effects.arrow-trails.max-tracked-projectiles",512))return;
        projectileTrails.put(projectile.getUniqueId(),item.value());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        String value = projectileTrails.remove(projectile.getUniqueId());
        if (value == null || !projectile.isValid()) return;
        Location at = projectile.getLocation();
        at.getWorld().spawnParticle(particle(value, Particle.FLAME), at, 4, 0.04, 0.04, 0.04, 0);
    }

    private void tickProjectiles() {
        if(projectileTrails.isEmpty())return;
        projectileTrails.forEach((id,value)->{
            Entity entity=Bukkit.getEntity(id);
            if (!(entity instanceof Projectile projectile) || !projectile.isValid() || projectile.isDead()) {
                projectileTrails.remove(id, value);
                return;
            }
            Particle particle = particle(value, Particle.FLAME);
            Location at = projectile.getLocation();
            at.getWorld().spawnParticle(particle, at, 2, 0.015, 0.015, 0.015, 0);
            // No descartar antes de emitir: las flechas rápidas pueden tocar suelo entre dos ticks.
            if (projectile.isOnGround()) projectileTrails.remove(id, value);
        });
    }
}
