package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.ability.dark.Corruption;
import com.projectsevenhavens.spirit.ability.primal.CallingRift;
import com.projectsevenhavens.spirit.ability.primal.CallingRift2;
import com.projectsevenhavens.spirit.ability.darkspirit.passive.DarkAlliance;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.spirit.Calling;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vex;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkull;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;

/** Owns disposable combat summons and every projectile they create. Main thread only. */
public final class SpiritSummons implements Listener {
    private static final NamespacedKey SUMMONED = NamespacedKey.fromString("projectsevenhavens:summoned");
    private static final Map<UUID, Lease> MOBS = new HashMap<>();
    private static final Map<UUID, Shot> SHOTS = new HashMap<>();
    private static final Map<UUID, Integer> OPENING = new HashMap<>();
    private static final Map<CoreAbility, Integer> RESERVED = new IdentityHashMap<>();
    private static final Set<UUID> STARTING = new HashSet<>();
    private static final List<Hit> HITS = new ArrayList<>();
    private static int pending;
    private static long generation;

    private record Shot(Projectile projectile, Lease lease, Location last) {
        boolean advance(Location point) {
            if (point.getWorld() != last.getWorld() || projectile.getShooter() != lease.mob
                    || !AirMovementRoute.permitted(lease.cast, last, point.toVector().subtract(last.toVector()))
                    || AirShield.blocksAttack(lease.cast, last, point)) return false;
            last.setX(point.getX());
            last.setY(point.getY());
            last.setZ(point.getZ());
            return true;
        }
    }
    private record Hit(Lease lease, LivingEntity victim, double damage) {}

    /** A nested start event must not open another rift before this cast is in CoreAbility's registry. */
    public static boolean begin(CoreAbility cast) {
        return begin(cast, 0, () -> {
            cast.start();
            return cast.isStarted() && !cast.isRemoved();
        });
    }

    /** A detached portal reserves its entire group before any cancellable start or spawn callback. */
    public static boolean begin(CoreAbility cast, int amount, BooleanSupplier admission) {
        UUID owner = cast.getPlayer().getUniqueId();
        if (amount < 0 || amount > 16 || cast.isStarted() || cast.isRemoved() || !STARTING.add(owner)) return false;
        long epoch = generation;
        boolean accepted = false;
        try {
            if (amount > 0) {
                // Multiple server events for one gesture must not open another portal.
                for (var active : CoreAbility.getAbilities(cast.getPlayer(), cast.getClass()))
                    if (!active.isRemoved() && active.getRunningTicks() == 0) return false;
                if (!reserve(owner, amount)) return false;
                RESERVED.put(cast, amount);
            }
            if (!admission.getAsBoolean() || generation != epoch || !cast.isStarted() || cast.isRemoved()) return false;
            if (amount > 0) {
                if (!Stamina.spend(cast, false)) return false;
                ChatUtil.castStarted(cast);
            }
            accepted = generation == epoch && !cast.isRemoved();
            return accepted;
        } finally {
            try {
                if (!accepted) {
                    releaseReservation(cast);
                    if (cast.isStarted() && !cast.isRemoved()) cast.remove();
                }
            } finally {
                STARTING.remove(owner);
            }
        }
    }

    // Both counters include pending spawns and all promised bodies of portals still charging.
    private static boolean reserve(UUID owner, int amount) {
        if (MOBS.size() + pending + amount > 64 || OPENING.getOrDefault(owner, 0) + amount
                + MOBS.values().stream().filter(lease -> owner.equals(lease.cast.getPlayer().getUniqueId())).count() > 16)
            return false;
        pending += amount;
        OPENING.merge(owner, amount, Integer::sum);
        return true;
    }

    private static void unreserve(UUID owner, int amount) {
        pending -= amount;
        OPENING.computeIfPresent(owner, (key, n) -> n <= amount ? null : n - amount);
    }

    /** Release skipped positions, or the whole group if interrupted during charge. */
    public static void releaseReservation(CoreAbility cast) {
        Integer amount = RESERVED.remove(cast);
        if (amount != null) unreserve(cast.getPlayer().getUniqueId(), amount);
    }

    /** One pool per portal. The summon's lifetime starts when the rim finishes charging. */
    public static final class Portal implements AutoCloseable {
        private final DisplayMotion motion = new DisplayMotion();
        private final BlockDisplay[] rim = new BlockDisplay[16];
        private boolean closed;

        public boolean draw(CoreAbility cast, Location origin, SpiritPalette palette, int charge) {
            long age = cast.getRunningTicks();
            double growth = Math.min(1, age / (double) Math.max(1, charge));
            Location anchor = origin.clone();
            anchor.setYaw(0);
            anchor.setPitch(0);
            for (int i = 0; i < rim.length; i++) {
                if (closed || cast.isRemoved()) return false;
                double angle = i * Math.PI / 8 + age * .06;
                float x = (float) (growth * Math.cos(angle)), y = (float) (growth * Math.sin(angle));
                Location center = anchor.clone().add(x, y, 0);
                if (!SpiritRelocation.allowed(cast, center)) {
                    if (rim[i] != null) rim[i].remove();
                    rim[i] = null;
                    continue;
                }
                if (closed || cast.isRemoved()) return false;
                boolean draw = motion.due() || rim[i] == null;
                if (rim[i] == null) {
                    BlockDisplay piece = DisplaySpawn.block(anchor, display -> {
                        display.setPersistent(false);
                        display.setInvulnerable(true);
                        display.setGravity(false);
                        display.setBlock(palette.core.createBlockData());
                        display.setBrightness(palette.brightness);
                        display.setInterpolationDuration(DisplayMotion.TICKS);
                    });
                    if (closed || cast.isRemoved() || !piece.isValid()) {
                        piece.remove();
                        return false;
                    }
                    rim[i] = piece;
                }
                BlockDisplay piece = rim[i];
                if (!piece.isValid() || piece.getWorld() != anchor.getWorld()
                        || piece.getLocation().distanceSquared(anchor) > .01) return false;
                if (!draw) continue;
                Quaternionf rotation = new Quaternionf().rotateZ((float) (angle + Math.PI / 2)).rotateY((float) (Math.PI / 2));
                if (!motion.pose(i, piece, center, .12f, .12f, .3f, rotation)) continue;
                Vector3f offset = rotation.transform(new Vector3f(-.06f, -.06f, -.15f)).add(x, y, 0);
                DisplayMotion.transform(piece, new Transformation(offset, rotation, new Vector3f(.12f, .12f, .3f), new Quaternionf()));
            }
            if (age >= charge && age % 4 == 0)
                anchor.getWorld().spawnParticle(Particle.REVERSE_PORTAL, anchor, 5, .5, .5, .5, 0);
            return !closed && !cast.isRemoved();
        }

        @Override public void close() {
            if (closed) return;
            closed = true;
            for (int i = 0; i < rim.length; i++) {
                if (rim[i] != null) rim[i].remove();
                rim[i] = null;
            }
        }
    }

    public static void dismiss(CoreAbility cast, Entity mob) {
        Lease lease = MOBS.get(mob.getUniqueId());
        if (lease == null || lease.mob != mob || lease.cast != cast) return;
        try {
            Location at = mob.getLocation();
            if (mob.isValid() && !mob.isDead() && SpiritRelocation.allowed(cast, at)) {
                at.getWorld().spawnParticle(Particle.ASH, at.clone().add(0, 1, 0), 4, .2, .2, .2, .2);
                at.getWorld().spawnParticle(Particle.PORTAL, at, 3, .2, .2, .2, .2);
                at.getWorld().playSound(at, org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT, .5f, .2f);
            }
        } finally {
            lease.close();
        }
    }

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

        boolean canStrike(LivingEntity victim) {
            // A Warden can react to vibrations and retaliation independently of Bukkit's target event.
            if ((mob instanceof Vex || mob instanceof Warden || cast instanceof CallingRift2) && victim != focus)
                return false;
            if (!permits(victim)) return false;
            Location from = mob.getEyeLocation(), to = victim.getBoundingBox().getCenter().toLocation(world);
            if (AirShield.blocksAttack(cast, from, to)) return false;
            return !(mob instanceof Warden || mob instanceof Vex)
                    || AirMovementRoute.clear(cast, from, to.toVector().subtract(from.toVector()), .08);
        }

        void close() {
            if (!MOBS.remove(mob.getUniqueId(), this)) return;
            for (var shot : List.copyOf(SHOTS.values())) if (shot.lease == this) discard(shot);
            if (mob.isValid()) mob.remove();
        }
    }

    /** Calling and the two rifts share native pursuit and attack timing. Strength I is amplifier zero. */
    public static Mob spawnAttacker(CoreAbility cast, Location at, Class<? extends Mob> type, int duration,
            int strength, Predicate<LivingEntity> permitted) {
        return spawn(cast, at, type, duration, permitted, mob -> {
            mob.setAI(true);
            mob.setInvulnerable(false);
            mob.setCollidable(false);
            if (mob.getEquipment() != null) mob.getEquipment().setItemInMainHand(new ItemStack(Material.AIR));
            mob.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, duration, Math.clamp(strength, 0, 255)));
        });
    }

    /** The Bukkit spawn event can synchronously close the cast or try to spawn again. */
    public static <T extends Mob> T spawn(CoreAbility cast, Location at, Class<T> type, int duration,
            Predicate<LivingEntity> permitted, Consumer<T> initialize) {
        Player owner = cast.getPlayer();
        long epoch = generation;
        if (cast.isRemoved() || owner == null || owner.getWorld() != at.getWorld()
                || owner.getLocation().distanceSquared(at) > 24 * 24 || !SpiritRelocation.allowed(cast, at)) return null;
        UUID id = owner.getUniqueId();
        if (cast.isRemoved() || epoch != generation) return null;
        Integer held = RESERVED.get(cast);
        if (held == null) {
            if (!reserve(id, 1)) return null;
        } else if (held == 1) RESERVED.remove(cast);
        else RESERVED.put(cast, held - 1);
        try {
            T mob = at.getWorld().spawn(at, type, entity -> {
                entity.getPersistentDataContainer().set(SUMMONED, PersistentDataType.BYTE, (byte) 1);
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
                if (!mob.isValid() || mob.isDead() || !owner.isOnline() || !owner.isValid() || owner.isDead()
                        || owner.getWorld() != at.getWorld() || mob.getWorld() != at.getWorld()
                        || mob.getLocation().distanceSquared(at) > .01 || !SpiritRelocation.canOccupy(cast, mob, at)
                        || cast.isRemoved() || epoch != generation) return null;
                MOBS.put(mob.getUniqueId(), new Lease(cast, mob, duration, permitted));
                keep = true;
                return mob;
            } finally {
                if (!keep) mob.remove();
            }
        } finally {
            unreserve(id, 1);
        }
    }

    public static boolean marked(Entity entity) {
        return entity != null && (MOBS.containsKey(entity.getUniqueId()) || SHOTS.containsKey(entity.getUniqueId()));
    }

    // Spawn callbacks run before the lease can be indexed. Death and impact may outlive that index.
    private static boolean tagged(Entity entity) {
        return entity != null && (marked(entity) || entity.getPersistentDataContainer().has(SUMMONED, PersistentDataType.BYTE));
    }

    private static boolean owned(Entity entity) {
        return tagged(entity) || entity instanceof Projectile shot && shot.getShooter() instanceof Mob mob && tagged(mob);
    }

    /** Match the DarkAlliance veto for focus selection and event-driven attacks. */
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
        if (MOBS.get(mob.getUniqueId()) != lease || lease.cast.isRemoved()) return;
        LivingEntity previous = lease.focus;
        lease.focus = target;
        if (mob instanceof Warden warden) {
            // CraftWarden reads its target from the brain. Generic Mob.setTarget alone cannot steer it.
            LivingEntity current = warden.getTarget();
            if (previous != null && previous != target) warden.clearAnger(previous);
            if (current != null && current != target) warden.clearAnger(current);
            LivingEntity angry = warden.getEntityAngryAt();
            if (angry != null && angry != target) warden.clearAnger(angry);
            if (target != null && warden.getAnger(target) < 80) warden.setAnger(target, 100);
        } else if (mob.getTarget() != target) mob.setTarget(target);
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
        for (CoreAbility cast : List.copyOf(RESERVED.keySet())) {
            releaseReservation(cast);
            if (cast.isStarted() && !cast.isRemoved()) cast.remove();
        }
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
                    || !shot.advance(shot.projectile.getLocation())) discard(shot);
        }
        if (HITS.isEmpty()) return;
        var work = List.copyOf(HITS);
        HITS.clear();
        for (Hit hit : work) {
            var lease = hit.lease;
            if (!lease.canStrike(hit.victim)) continue;
            if (lease.cast instanceof Calling calling) calling.strike(hit.victim, hit.damage);
            else if (lease.cast instanceof CallingRift rift) rift.strike(hit.victim, hit.damage);
            else if (lease.cast instanceof CallingRift2 charged) charged.strike(hit.victim, hit.damage);
            else if (lease.cast instanceof Corruption field) field.strike(hit.victim, hit.damage);
        }
    }

    private static void hit(Lease lease, Entity entity, double damage) {
        if (lease != null && entity instanceof LivingEntity living && damage > 0 && Double.isFinite(damage)
                && HITS.size() < 1024 && lease.canStrike(living)) HITS.add(new Hit(lease, living, Math.min(20, damage)));
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void attack(EntityDamageByEntityEvent event) {
        Entity source = event.getDamageSource().getDirectEntity() instanceof WitherSkull skull
                ? skull : event.getDamager();
        if (!owned(source)) return;
        event.setCancelled(true);
        Lease lease;
        if (source instanceof Projectile projectile) {
            Shot shot = SHOTS.get(projectile.getUniqueId());
            if (shot == null || shot.projectile != projectile || !shot.advance(projectile.getLocation())) return;
            lease = shot.lease;
            // Consume this contact once. The persistent tag still guards the ensuing explosion event.
            discard(shot);
        } else lease = MOBS.get(source.getUniqueId());
        if (lease == null) return;
        double damage = event.getFinalDamage();
        // Keep Corruption's existing absorption handling independent of the Calling attacks.
        if (lease.cast instanceof Corruption && event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION))
            damage -= Math.min(0, event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION));
        hit(lease, event.getEntity(), damage);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void projectile(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile.getShooter() instanceof Mob mob)) return;
        Lease lease = MOBS.get(mob.getUniqueId());
        if (lease == null) {
            if (tagged(mob)) event.setCancelled(true);
            return;
        }
        if (!(projectile instanceof WitherSkull) || !mob.hasAI() || !lease.permits(lease.focus)
                || !SpiritRelocation.allowed(lease.cast, projectile.getLocation()) || SHOTS.size() >= 512
                || SHOTS.values().stream().filter(shot -> shot.lease == lease).count() >= 32) {
            event.setCancelled(true);
            return;
        }
        projectile.setPersistent(false);
        projectile.getPersistentDataContainer().set(SUMMONED, PersistentDataType.BYTE, (byte) 1);
        SHOTS.put(projectile.getUniqueId(), new Shot(projectile, lease, projectile.getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void impact(ProjectileHitEvent event) {
        var shot = SHOTS.get(event.getEntity().getUniqueId());
        if (shot == null) return;
        // Let Spigot calculate direct contact damage, including armor and plugin vetoes. A block,
        // protected path or invalid target ends the skull without a blast or a synthetic impact hit.
        if (!event.isCancelled() && event.getHitEntity() instanceof LivingEntity victim
                && shot.advance(shot.projectile.getLocation()) && shot.lease.canStrike(victim)) return;
        event.setCancelled(true);
        discard(shot);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void darkness(EntityPotionEffectEvent event) {
        if (event.getCause() != EntityPotionEffectEvent.Cause.WARDEN || event.getNewEffect() == null
                || event.getModifiedType() != PotionEffectType.DARKNESS || !(event.getEntity() instanceof Player victim)) return;
        // Spigot 26.3 omits the source. Scope this guard to a leased Warden's own pulse tick and sphere.
        for (Lease lease : List.copyOf(MOBS.values())) {
            if (!(lease.mob instanceof Warden warden) || warden.getWorld() != victim.getWorld()
                    || (warden.getTicksLived() + warden.getEntityId()) % 120 != 0
                    || warden.getLocation().distanceSquared(victim.getLocation()) >= 20 * 20) continue;
            if (!lease.canStrike(victim)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        var lease = MOBS.get(event.getEntity().getUniqueId());
        if (lease == null && event.getTarget() != null && tagged(event.getEntity())) event.setCancelled(true);
        if (lease != null && event.getTarget() != null
                && (event.getTarget() != lease.focus || !lease.permits(event.getTarget()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (tagged(event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interactAt(PlayerInteractAtEntityEvent event) {
        interact(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void ignite(BlockIgniteEvent event) {
        if (owned(event.getIgnitingEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void combust(EntityCombustByEntityEvent event) {
        if (owned(event.getCombuster())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void changeBlock(EntityChangeBlockEvent event) {
        if (owned(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void prime(ExplosionPrimeEvent event) {
        if (owned(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explode(EntityExplodeEvent event) {
        if (owned(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void death(EntityDeathEvent event) {
        if (!tagged(event.getEntity())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        release(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void unload(ChunkUnloadEvent event) {
        if (MOBS.isEmpty() && SHOTS.isEmpty()) return;
        int x = event.getChunk().getX(), z = event.getChunk().getZ();
        for (Lease lease : List.copyOf(MOBS.values())) {
            Location at = lease.mob.getLocation();
            if (at.getWorld() == event.getWorld() && (at.getBlockX() >> 4) == x && (at.getBlockZ() >> 4) == z)
                lease.close();
        }
        for (Shot shot : List.copyOf(SHOTS.values())) {
            Location at = shot.projectile.getLocation();
            if (at.getWorld() == event.getWorld() && (at.getBlockX() >> 4) == x && (at.getBlockZ() >> 4) == z)
                discard(shot);
        }
    }
}
