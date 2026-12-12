package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.ability.dark.Corruption;
import com.projectsevenhavens.spirit.ability.primal.CallingRift;
import com.projectsevenhavens.spirit.ability.primal.CallingRift2;
import com.projectsevenhavens.spirit.ability.darkspirit.passive.DarkAlliance;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.spirit.Calling;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkull;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;

/** Owns disposable combat summons and every projectile they create. Main thread only. */
public final class SpiritSummons implements Listener {
    private static final Map<UUID, Lease> MOBS = new HashMap<>();
    private static final Map<UUID, Shot> SHOTS = new HashMap<>();
    private static final Map<UUID, Integer> OPENING = new HashMap<>();
    private static final List<Hit> HITS = new ArrayList<>();
    private static int pending;
    private static long generation;

    private record Shot(Projectile projectile, Lease lease) {}
    private record Hit(Lease lease, LivingEntity victim, double damage) {}

    private static final class Lease {
        final CoreAbility cast;
        final Mob mob;
        final org.bukkit.World world;
        final long expiry;
        final Predicate<LivingEntity> permitted;
        LivingEntity focus;

        Lease(CoreAbility cast, Mob mob, int duration, Predicate<LivingEntity> permitted) {
            this.cast = cast;
            this.mob = mob;
            this.world = mob.getWorld();
            this.expiry = CoreAbility.getCurrentTick() + Math.clamp(duration, 1, 1210);
            this.permitted = permitted;
        }

        boolean active() {
            Player owner = cast.getPlayer();
            return !cast.isRemoved() && owner.isOnline() && owner.isValid() && !owner.isDead()
                    && mob.isValid() && !mob.isDead() && mob.getWorld() == world && owner.getWorld() == world
                    && CoreAbility.getCurrentTick() < expiry && owner.getLocation().distanceSquared(mob.getLocation()) <= 48 * 48
                    && SpiritRelocation.allowed(cast, mob.getLocation()) && MOBS.get(mob.getUniqueId()) == this;
        }

        boolean permits(LivingEntity victim) {
            if (victim == null || victim == mob || victim == cast.getPlayer() || marked(victim) || !active()
                    || victim.getWorld() != mob.getWorld() || mob.getLocation().distanceSquared(victim.getLocation()) > 48 * 48)
                return false;
            var profile = BendingPlayer.getBendingPlayer(cast.getPlayer());
            return profile != null && profile.canBendIgnoreBindsCooldowns(cast) && canHunt(cast, victim)
                    && permitted.test(victim) && !cast.isRemoved() && MOBS.get(mob.getUniqueId()) == this;
        }

        void close() {
            if (!MOBS.remove(mob.getUniqueId(), this)) return;
            for (var shot : List.copyOf(SHOTS.values())) if (shot.lease == this) discard(shot);
            if (mob.isValid()) mob.remove();
        }
    }

    /** The Bukkit spawn event can synchronously close the cast or try to spawn again. */
    public static <T extends Mob> T spawn(CoreAbility cast, Location at, Class<T> type, int duration,
            Predicate<LivingEntity> permitted, Consumer<T> initialize) {
        Player owner = cast.getPlayer();
        long epoch = generation;
        if (cast.isRemoved() || owner == null || owner.getWorld() != at.getWorld()
                || owner.getLocation().distanceSquared(at) > 24 * 24 || !SpiritRelocation.allowed(cast, at)) return null;
        UUID id = owner.getUniqueId();
        if (MOBS.size() + pending >= 64 || OPENING.getOrDefault(id, 0)
                + MOBS.values().stream().filter(lease -> lease.cast.getPlayer() == owner).count() >= 16) return null;
        pending++;
        OPENING.merge(id, 1, Integer::sum);
        try {
            T mob = at.getWorld().spawn(at, type, entity -> {
                entity.setSilent(true);
                entity.setCanPickupItems(false);
                entity.setPersistent(false);
                entity.setRemoveWhenFarAway(false);
                entity.setGlowing(true);
                if (entity instanceof Wither wither) wither.setInvulnerabilityTicks(0);
                initialize.accept(entity);
            });
            boolean keep = false;
            try {
                if (!mob.isValid() || mob.isDead() || owner.getWorld() != at.getWorld() || mob.getWorld() != at.getWorld()
                        || mob.getLocation().distanceSquared(at) > .01 || !SpiritRelocation.canOccupy(cast, mob, at)
                        || cast.isRemoved() || epoch != generation) return null;
                MOBS.put(mob.getUniqueId(), new Lease(cast, mob, duration, permitted));
                keep = true;
                return mob;
            } finally {
                if (!keep) mob.remove();
            }
        } finally {
            pending--;
            OPENING.computeIfPresent(id, (key, n) -> n <= 1 ? null : n - 1);
        }
    }

    public static boolean marked(Entity entity) {
        return entity != null && (MOBS.containsKey(entity.getUniqueId()) || SHOTS.containsKey(entity.getUniqueId()));
    }

    /** Match the DarkAlliance target veto even for manually steered mobs. */
    public static boolean canHunt(CoreAbility cast, LivingEntity victim) {
        if (cast.isRemoved() || marked(victim) || !Methods.canHarm(cast, victim)) return false;
        if (!(victim instanceof Player target)) return true;
        var profile = BendingPlayer.getBendingPlayer(target);
        if (profile == null || !profile.hasElement(SpiritElement.DARK)) return true;
        var passive = CoreAbility.getAbility(DarkAlliance.class);
        return passive == null || !passive.isEnabled() || !profile.canUsePassive(passive) || !profile.canBendPassive(passive);
    }

    public static boolean focused(CoreAbility cast, Mob mob, LivingEntity target) {
        if (mob == null || target == null || cast.isRemoved()) return false;
        Lease lease = MOBS.get(mob.getUniqueId());
        return lease != null && lease.mob == mob && lease.cast == cast && lease.focus == target && lease.permits(target);
    }

    public static LivingEntity maintainFocus(CoreAbility cast, Mob mob) {
        Lease lease = MOBS.get(mob.getUniqueId());
        if (lease == null || lease.mob != mob || lease.cast != cast || !lease.active()) return null;
        direct(mob, lease.focus);
        return MOBS.get(mob.getUniqueId()) == lease ? lease.focus : null;
    }

    public static void direct(Mob mob, LivingEntity desired) {
        if (mob == null) return;
        Lease lease = MOBS.get(mob.getUniqueId());
        if (lease == null || lease.mob != mob || !lease.active()) return;
        LivingEntity target = lease.permits(desired) ? desired : null;
        lease.focus = target;
        if (mob.getTarget() != target) {
            if (mob instanceof Warden warden && warden.hasAI()) {
                if (warden.getTarget() != null) warden.clearAnger(warden.getTarget());
                if (target != null) warden.setAnger(target, 100);
            }
            mob.setTarget(target);
        }
        if (mob instanceof Wither wither && lease.active()) {
            for (Wither.Head head : List.of(Wither.Head.LEFT, Wither.Head.RIGHT))
                if (wither.getTarget(head) != target) wither.setTarget(head, target);
        }
    }

    public static void release(Entity mob) {
        if (mob == null) return;
        var lease = MOBS.get(mob.getUniqueId());
        if (lease != null && lease.mob == mob) lease.close();
    }

    private static void discard(Shot shot) {
        if (SHOTS.remove(shot.projectile.getUniqueId(), shot) && shot.projectile.isValid()) shot.projectile.remove();
    }

    public static void closeAll() {
        generation++;
        HITS.clear();
        for (Lease lease : List.copyOf(MOBS.values())) lease.close();
        for (Shot shot : List.copyOf(SHOTS.values())) discard(shot);
    }

    /** Defer attribution until the original mob or skull event has finished. */
    public static void tick() {
        if (MOBS.isEmpty() && SHOTS.isEmpty() && HITS.isEmpty()) return;
        for (Lease lease : List.copyOf(MOBS.values())) if (!lease.active()) lease.close();
        for (Shot shot : List.copyOf(SHOTS.values())) {
            if (!shot.projectile.isValid() || shot.projectile.getWorld() != shot.lease.mob.getWorld()
                    || !SpiritRelocation.allowed(shot.lease.cast, shot.projectile.getLocation())) discard(shot);
        }
        if (HITS.isEmpty()) return;
        var work = List.copyOf(HITS);
        HITS.clear();
        for (Hit hit : work) {
            var lease = hit.lease;
            if (!lease.permits(hit.victim) || AirShield.blocksAttack(lease.cast,
                    lease.mob.getEyeLocation(), hit.victim.getEyeLocation())) continue;
            if (lease.cast instanceof Calling calling) calling.strike(hit.victim, hit.damage);
            else if (lease.cast instanceof CallingRift rift) rift.strike(hit.victim, hit.damage);
            else if (lease.cast instanceof CallingRift2 charged) charged.strike(hit.victim);
            else if (lease.cast instanceof Corruption field) field.strike(hit.victim, hit.damage);
        }
    }

    private static void hit(Lease lease, Entity entity, double damage) {
        if (lease != null && entity instanceof LivingEntity living && damage > 0 && Double.isFinite(damage)
                && HITS.size() < 1024 && lease.permits(living)) HITS.add(new Hit(lease, living, Math.min(20, damage)));
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void attack(EntityDamageByEntityEvent event) {
        Entity source = event.getDamager();
        if (SHOTS.containsKey(source.getUniqueId())
                || source instanceof Projectile shot && shot.getShooter() instanceof Mob shooter && marked(shooter)) {
            event.setCancelled(true); // Skull damage is handled once at impact.
            return;
        }
        var lease = MOBS.get(source.getUniqueId());
        if (lease == null) return;
        event.setCancelled(true);
        // The canceled event never consumes absorption. Preserve that portion for the attributed hit,
        // but do not convert a shield block or a zeroed hit into raw attack damage.
        double damage = event.getFinalDamage();
        if (event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION))
            damage -= Math.min(0, event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION));
        hit(lease, event.getEntity(), damage);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void projectile(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile.getShooter() instanceof Mob mob)) return;
        Lease lease = MOBS.get(mob.getUniqueId());
        if (lease == null) return;
        if (!(projectile instanceof WitherSkull) || !mob.hasAI() || !lease.permits(lease.focus) || SHOTS.size() >= 512
                || SHOTS.values().stream().filter(shot -> shot.lease == lease).count() >= 32) {
            event.setCancelled(true);
            return;
        }
        projectile.setPersistent(false);
        SHOTS.put(projectile.getUniqueId(), new Shot(projectile, lease));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void impact(ProjectileHitEvent event) {
        var shot = SHOTS.get(event.getEntity().getUniqueId());
        if (shot == null) return;
        boolean permitted = !event.isCancelled();
        event.setCancelled(true);
        if (permitted && SpiritRelocation.allowed(shot.lease.cast, shot.projectile.getLocation()))
            hit(shot.lease, event.getHitEntity(), 8);
        // Keep ownership through the rest of the impact so an explosion cannot escape the guard.
        shot.projectile.remove();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        var lease = MOBS.get(event.getEntity().getUniqueId());
        if (lease != null && event.getTarget() != null
                && (event.getTarget() != lease.focus || !lease.permits(event.getTarget()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (marked(event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void changeBlock(EntityChangeBlockEvent event) {
        if (marked(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void prime(ExplosionPrimeEvent event) {
        if (marked(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explode(EntityExplodeEvent event) {
        if (marked(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(EntityDeathEvent event) {
        if (!marked(event.getEntity())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }
}
