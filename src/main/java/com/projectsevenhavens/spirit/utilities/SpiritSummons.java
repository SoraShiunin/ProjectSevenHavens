package com.projectsevenhavens.spirit.utilities;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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
            var gate2175 = BloodGate.SpiritSummons_advance_gate1.observe(point.getWorld() != last.getWorld());
            if (gate2175.probe == 2) gate2175 = gate2175.observe(projectile.getShooter() != lease.mob);
            if (gate2175.probe == 3) gate2175 = gate2175.observe(AirMovementRoute.permitted(lease.cast, last, point.toVector().subtract(last.toVector())));
            if (gate2175.probe == 4) gate2175 = gate2175.observe(AirShield.blocksAttack(lease.cast, last, point));
            if (gate2175.accept()) return false;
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
            var decision1023 = BloodGate.SpiritSummons_begin_decision1.observe(cast.isStarted());
            if (decision1023.probe == 2) decision1023 = decision1023.observe(cast.isRemoved());
            return decision1023.accept();
        });
    }

    /** A detached portal reserves its entire group before any cancellable start or spawn callback. */
    public static boolean begin(CoreAbility cast, int amount, BooleanSupplier admission) {
        UUID owner = cast.getPlayer().getUniqueId();
        long[] blockedAge = new long[1];
        int action = BloodRules.finalsentinel_admission(amount, cast.isStarted(), cast.isRemoved(), blockedAge);
        var gate2176 = BloodGate.SpiritSummons_begin_gate1.observe(action == 0);
        if (gate2176.probe == 2) gate2176 = gate2176.observe(STARTING.add(owner));
        if (gate2176.accept()) return false;
        long epoch = generation;
        boolean accepted = false;
        try {
            while (action > 0 && action != 5) {
                boolean success = true;
                switch (action) {
                    case 1 -> {
                        for (var active : CoreAbility.getAbilities(cast.getPlayer(), cast.getClass())) {
                            var gate2177 = BloodGate.SpiritSummons_begin_gate2.observe(active.isRemoved());
                            if (gate2177.probe == 2) gate2177 = gate2177.observe(active.getRunningTicks() == blockedAge[0]);
                            if (gate2177.accept()) return false;
                        }
                        success = reserve(owner, amount);
                        if (success) RESERVED.put(cast, amount);
                    }
                    case 2 -> success = admission.getAsBoolean();
                    case 3 -> success = Stamina.spend(cast, false);
                    case 4 -> ChatUtil.castStarted(cast);
                    default -> throw new IllegalStateException("Unknown portal phase " + action);
                }
                action = BloodRules.summon_open(action, amount, success && action == 2 && cast.isStarted(),
                        success && (action == 2 || action == 4) && cast.isRemoved(), generation == epoch, success);
            }
            accepted = action == 5;
            return accepted;
        } finally {
            try {
                if (!accepted) {
                    releaseReservation(cast);
                    var effectGate408 = BloodGate.SpiritSummons_begin_effect1.observe(cast.isStarted());
                    if (effectGate408.probe == 2) effectGate408 = effectGate408.observe(cast.isRemoved());
                    if (effectGate408.accept()) cast.remove();
                }
            } finally {
                STARTING.remove(owner);
            }
        }
    }

    // Both counters include pending spawns and all promised bodies of portals still charging.
    private static boolean reserve(UUID owner, int amount) {
        long owned = MOBS.values().stream().filter(lease -> owner.equals(lease.cast.getPlayer().getUniqueId())).count();
        int[] counts = {pending, OPENING.getOrDefault(owner, 0)};
        if (!BloodRules.summon_quota(true, amount, MOBS.size(), owned, counts)) return false;
        pending = counts[0];
        OPENING.put(owner, counts[1]);
        return true;
    }

    private static void unreserve(UUID owner, int amount) {
        int[] counts = {pending, OPENING.getOrDefault(owner, 0)};
        BloodRules.summon_quota(false, amount, 0, 0, counts);
        pending = counts[0];
        if (counts[1] == 0) OPENING.remove(owner);
        else OPENING.put(owner, counts[1]);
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
            double[] frame = new double[37];
            boolean pulse = BloodRules.summon_rim(age, charge, frame);
            float side = (float) frame[34], depth = (float) frame[35];
            double growth = frame[0];
            Location anchor = origin.clone();
            anchor.setYaw(0);
            anchor.setPitch(0);
            for (int i = 0; i < rim.length; i++) {
                var gate2178 = BloodGate.SpiritSummons_draw_gate1.observe(closed);
                if (gate2178.probe == 2) gate2178 = gate2178.observe(cast.isRemoved());
                if (gate2178.accept()) return false;
                double angle = frame[i + 1];
                float x = (float) (growth * Math.cos(angle)), y = (float) (growth * Math.sin(angle));
                Location center = anchor.clone().add(x, y, 0);
                if (!SpiritRelocation.allowed(cast, center)) {
                    if (rim[i] != null) rim[i].remove();
                    rim[i] = null;
                    continue;
                }
                var gate2179 = BloodGate.SpiritSummons_draw_gate2.observe(closed);
                if (gate2179.probe == 2) gate2179 = gate2179.observe(cast.isRemoved());
                if (gate2179.accept()) return false;
                var decision1024 = BloodGate.SpiritSummons_draw_decision1.observe(motion.due());
                if (decision1024.probe == 2) decision1024 = decision1024.observe(rim[i] == null);
                boolean draw = decision1024.accept();
                if (rim[i] == null) {
                    BlockDisplay piece = DisplaySpawn.block(anchor, display -> {
                        display.setPersistent(false);
                        display.setInvulnerable(true);
                        display.setGravity(false);
                        display.setBlock(palette.core.createBlockData());
                        display.setBrightness(palette.brightness);
                        display.setInterpolationDuration(DisplayMotion.TICKS);
                    });
                    var gate2180 = BloodGate.SpiritSummons_draw_gate3.observe(closed);
                    if (gate2180.probe == 2) gate2180 = gate2180.observe(cast.isRemoved());
                    if (gate2180.probe == 3) gate2180 = gate2180.observe(piece.isValid());
                    if (gate2180.accept()) {
                        piece.remove();
                        return false;
                    }
                    rim[i] = piece;
                }
                BlockDisplay piece = rim[i];
                var gate2181 = BloodGate.SpiritSummons_draw_gate4.observe(piece.isValid());
                if (gate2181.probe == 2) gate2181 = gate2181.observe(piece.getWorld() != anchor.getWorld());
                if (gate2181.probe == 3) gate2181 = gate2181.observe(piece.getLocation().distanceSquared(anchor) > frame[36]);
                if (gate2181.accept()) return false;
                if (!draw) continue;
                Quaternionf rotation = new Quaternionf().rotateZ((float) frame[i + 17]).rotateY((float) frame[33]);
                if (!motion.pose(i, piece, center, side, side, depth, rotation)) continue;
                Vector3f offset = rotation.transform(new Vector3f(-side / 2, -side / 2, -depth / 2)).add(x, y, 0);
                DisplayMotion.transform(piece, new Transformation(offset, rotation, new Vector3f(side, side, depth), new Quaternionf()));
            }
            if (pulse)
                anchor.getWorld().spawnParticle(Particle.REVERSE_PORTAL, anchor, 5, .5, .5, .5, 0);
            var decision1025 = BloodGate.SpiritSummons_draw_decision2.observe(closed);
            if (decision1025.probe == 2) decision1025 = decision1025.observe(cast.isRemoved());
            return decision1025.accept();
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
        var gate2182 = BloodGate.SpiritSummons_dismiss_gate1.observe(lease == null);
        if (gate2182.probe == 2) gate2182 = gate2182.observe(lease.mob != mob);
        if (gate2182.probe == 3) gate2182 = gate2182.observe(lease.cast != cast);
        if (gate2182.accept()) return;
        try {
            Location at = mob.getLocation();
            var gate2183 = BloodGate.SpiritSummons_dismiss_gate2.observe(mob.isValid());
            if (gate2183.probe == 2) gate2183 = gate2183.observe(mob.isDead());
            if (gate2183.probe == 3) gate2183 = gate2183.observe(SpiritRelocation.allowed(cast, at));
            if (gate2183.accept()) {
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
            this.expiry = BloodRules.soul_expiry(CoreAbility.getCurrentTick(), duration, false);
            this.permitted = permitted;
        }

        boolean active() {
            Player owner = cast.getPlayer();
            if (owner.getWorld() != world || mob.getWorld() != world) return false;
            var decision1026 = BloodGate.SpiritSummons_active_decision1.observe(owner.isOnline());
            if (decision1026.probe == 2) decision1026 = decision1026.observe(owner.isValid());
            if (decision1026.probe == 3) decision1026 = decision1026.observe(owner.isDead());
            boolean ownerAlive = decision1026.accept();
            var decision1027 = BloodGate.SpiritSummons_active_decision2.observe(mob.isValid());
            if (decision1027.probe == 2) decision1027 = decision1027.observe(mob.isDead());
            boolean mobAlive = decision1027.accept();
            return BloodRules.soul_summon_live(CoreAbility.getCurrentTick(), expiry,
                    ownerAlive && mobAlive ? owner.getLocation().distanceSquared(mob.getLocation()) : 0,
                    cast.isRemoved(), ownerAlive, mobAlive)
                    && SpiritRelocation.allowed(cast, mob.getLocation()) && MOBS.get(mob.getUniqueId()) == this;
        }

        boolean permits(LivingEntity victim) {
            var decision1028 = BloodGate.SpiritSummons_permits_decision1.observe(victim == null);
            if (decision1028.probe == 2) decision1028 = decision1028.observe(!BloodRules.summon_prey(false, victim == mob, victim == cast.getPlayer(), marked(victim), false, 0));
            if (decision1028.probe == 3) decision1028 = decision1028.observe(active());
            if (decision1028.accept()) return false;
            boolean sameWorld = victim.getWorld() == mob.getWorld();
            if (!BloodRules.summon_prey(true, false, false, false, sameWorld,
                    sameWorld ? mob.getLocation().distanceSquared(victim.getLocation()) : 0)) return false;
            var profile = BendingPlayer.getBendingPlayer(cast.getPlayer());
            var decision1029 = BloodGate.SpiritSummons_permits_decision2.observe(profile != null);
            if (decision1029.probe == 2) decision1029 = decision1029.observe(profile.canBendIgnoreBindsCooldowns(cast));
            if (decision1029.probe == 3) decision1029 = decision1029.observe(canHunt(cast, victim));
            if (decision1029.probe == 4) decision1029 = decision1029.observe(permitted.test(victim));
            if (decision1029.probe == 5) decision1029 = decision1029.observe(cast.isRemoved());
            if (decision1029.probe == 6) decision1029 = decision1029.observe(MOBS.get(mob.getUniqueId()) == this);
            return decision1029.accept() && victim.getWorld() == world && mob.getWorld() == world
                    && cast.getPlayer().getWorld() == world;
        }

        boolean canStrike(LivingEntity victim) {
            // A Warden can react to vibrations and retaliation independently of Bukkit's target event.
            int path = BloodRules.spirits_strike(mob instanceof Vex, mob instanceof Warden, cast instanceof CallingRift2,
                    victim == focus);
            var gate2184 = BloodGate.SpiritSummons_canStrike_gate1.observe(path == 0);
            if (gate2184.probe == 2) gate2184 = gate2184.observe(permits(victim));
            if (gate2184.accept()) return false;
            Location from = mob.getEyeLocation(), to = victim.getBoundingBox().getCenter().toLocation(world);
            if (AirShield.blocksAttack(cast, from, to)) return false;
            var decision1030 = BloodGate.SpiritSummons_canStrike_decision1.observe(path == 1);
            if (decision1030.probe == 2) decision1030 = decision1030.observe(AirMovementRoute.clear(cast, from, to.toVector().subtract(from.toVector()), .08));
            return decision1030.accept();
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
            int[] effects = new int[2];
            int traits = BloodRules.finalsentinel_attacker(duration, strength, effects);
            mob.setAI((traits & 1) != 0);
            mob.setInvulnerable((traits & 2) != 0);
            mob.setCollidable((traits & 4) != 0);
            if (mob.getEquipment() != null) mob.getEquipment().setItemInMainHand(new ItemStack(Material.AIR));
            mob.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, effects[0], effects[1]));
        });
    }

    /** The Bukkit spawn event can synchronously close the cast or try to spawn again. */
    public static <T extends Mob> T spawn(CoreAbility cast, Location at, Class<T> type, int duration,
            Predicate<LivingEntity> permitted, Consumer<T> initialize) {
        Player owner = cast.getPlayer();
        long epoch = generation;
        var decision1031 = BloodGate.SpiritSummons_spawnAttacker_decision1.observe(cast.isRemoved());
        if (decision1031.probe == 2) decision1031 = decision1031.observe(owner == null);
        if (decision1031.probe == 3) decision1031 = decision1031.observe(owner.getWorld() != at.getWorld());
        if (decision1031.probe == 4) decision1031 = decision1031.observe(BloodRules.summon_position(false, false, true, owner.getLocation().distanceSquared(at), 0) == -2);
        if (decision1031.probe == 5) decision1031 = decision1031.observe(SpiritRelocation.allowed(cast, at));
        if (decision1031.accept()) return null;
        UUID id = owner.getUniqueId();
        int remaining = BloodRules.summon_position(true, cast.isRemoved(), epoch == generation, 0,
                RESERVED.getOrDefault(cast, 0));
        switch (remaining) {
            case -2 -> { return null; }
            case -1 -> { if (!reserve(id, 1)) return null; }
            case 0 -> RESERVED.remove(cast);
            default -> RESERVED.put(cast, remaining);
        }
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
                var decision1032 = BloodGate.SpiritSummons_spawnAttacker_decision2.observe(owner.getWorld() != at.getWorld());
                if (decision1032.probe == 2) decision1032 = decision1032.observe(mob.getWorld() != at.getWorld());
                if (decision1032.probe == 3) decision1032 = decision1032.observe(BloodRules.spirits_spawn(mob.isValid(), mob.isDead(), owner.isOnline(), owner.isValid(), owner.isDead(), mob.getLocation().distanceSquared(at)));
                if (decision1032.probe == 4) decision1032 = decision1032.observe(SpiritRelocation.canOccupy(cast, mob, at));
                if (decision1032.probe == 5) decision1032 = decision1032.observe(cast.isRemoved());
                if (decision1032.probe == 6) decision1032 = decision1032.observe(epoch != generation);
                if (decision1032.accept()) return null;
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
        var policy = BloodGate.SpiritSummons_marked;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> entity != null;
                case 2 -> MOBS.containsKey(entity.getUniqueId());
                case 3 -> SHOTS.containsKey(entity.getUniqueId());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // Spawn callbacks run before the lease can be indexed. Death and impact may outlive that index.
    private static boolean tagged(Entity entity) {
        var policy = BloodGate.SpiritSummons_tagged;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> entity != null;
                case 2 -> marked(entity);
                case 3 -> entity.getPersistentDataContainer().has(SUMMONED, PersistentDataType.BYTE);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean owned(Entity entity) {
        return tagged(entity) || entity instanceof Projectile shot && shot.getShooter() instanceof Mob mob && tagged(mob);
    }

    /** Match the DarkAlliance veto for focus selection and event-driven attacks. */
    public static boolean canHunt(CoreAbility cast, LivingEntity victim) {
        var gate2185 = BloodGate.SpiritSummons_canHunt_gate1.observe(cast.isRemoved());
        if (gate2185.probe == 2) gate2185 = gate2185.observe(marked(victim));
        if (gate2185.probe == 3) gate2185 = gate2185.observe(Methods.canHarm(cast, victim));
        if (gate2185.accept()) return false;
        if (!(victim instanceof Player target)) return true;
        var profile = BendingPlayer.getBendingPlayer(target);
        var gate2186 = BloodGate.SpiritSummons_canHunt_gate2.observe(profile == null);
        if (gate2186.probe == 2) gate2186 = gate2186.observe(profile.hasElement(SpiritElement.DARK));
        if (gate2186.accept()) return true;
        var passive = CoreAbility.getAbility(DarkAlliance.class);
        var decision1033 = BloodGate.SpiritSummons_canHunt_decision1.observe(passive == null);
        if (decision1033.probe == 2) decision1033 = decision1033.observe(passive.isEnabled());
        if (decision1033.probe == 3) decision1033 = decision1033.observe(profile.canUsePassive(passive));
        if (decision1033.probe == 4) decision1033 = decision1033.observe(profile.canBendPassive(passive));
        return decision1033.accept();
    }

    public static boolean focused(CoreAbility cast, Mob mob, LivingEntity target) {
        var gate2187 = BloodGate.SpiritSummons_focused_gate1.observe(mob == null);
        if (gate2187.probe == 2) gate2187 = gate2187.observe(target == null);
        if (gate2187.probe == 3) gate2187 = gate2187.observe(cast.isRemoved());
        if (gate2187.accept()) return false;
        Lease lease = MOBS.get(mob.getUniqueId());
        var decision1034 = BloodGate.SpiritSummons_focused_decision1.observe(lease != null);
        if (decision1034.probe == 2) decision1034 = decision1034.observe(lease.mob == mob);
        if (decision1034.probe == 3) decision1034 = decision1034.observe(lease.cast == cast);
        if (decision1034.probe == 4) decision1034 = decision1034.observe(lease.focus == target);
        if (decision1034.probe == 5) decision1034 = decision1034.observe(lease.permits(target));
        return decision1034.accept();
    }

    public static LivingEntity maintainFocus(CoreAbility cast, Mob mob) {
        Lease lease = MOBS.get(mob.getUniqueId());
        var gate2188 = BloodGate.SpiritSummons_maintainFocus_gate1.observe(lease == null);
        if (gate2188.probe == 2) gate2188 = gate2188.observe(lease.mob != mob);
        if (gate2188.probe == 3) gate2188 = gate2188.observe(lease.cast != cast);
        if (gate2188.probe == 4) gate2188 = gate2188.observe(lease.active());
        if (gate2188.accept()) return null;
        direct(mob, lease.focus);
        return MOBS.get(mob.getUniqueId()) == lease ? lease.focus : null;
    }

    public static void direct(Mob mob, LivingEntity desired) {
        if (mob == null) return;
        Lease lease = MOBS.get(mob.getUniqueId());
        var gate2189 = BloodGate.SpiritSummons_direct_gate1.observe(lease == null);
        if (gate2189.probe == 2) gate2189 = gate2189.observe(lease.mob != mob);
        if (gate2189.probe == 3) gate2189 = gate2189.observe(lease.active());
        if (gate2189.accept()) return;
        LivingEntity target = lease.permits(desired) ? desired : null;
        var gate2190 = BloodGate.SpiritSummons_direct_gate2.observe(MOBS.get(mob.getUniqueId()) != lease);
        if (gate2190.probe == 2) gate2190 = gate2190.observe(lease.cast.isRemoved());
        if (gate2190.accept()) return;
        LivingEntity previous = lease.focus;
        lease.focus = target;
        boolean brain = mob instanceof Warden;
        LivingEntity current = mob.getTarget();
        int mode = BloodRules.summon_focus(false, brain, mob instanceof Wither,
                previous != null && previous != target, current != null && current != target, 0);
        if ((mode & 4) != 0) {
            Warden warden = (Warden) mob;
            if ((mode & 8) != 0) warden.clearAnger(previous);
            if ((mode & 16) != 0) warden.clearAnger(current);
            LivingEntity angry = warden.getEntityAngryAt();
            var effectGate409 = BloodGate.SpiritSummons_direct_effect1.observe(angry != null);
            if (effectGate409.probe == 2) effectGate409 = effectGate409.observe(angry != target);
            if (effectGate409.accept()) warden.clearAnger(angry);
            if (target != null) {
                int anger = BloodRules.summon_focus(true, true, false, false, false, warden.getAnger(target));
                if (anger > 0) warden.setAnger(target, anger);
            }
        } else if (current != target) mob.setTarget(target);
        if (mode == 2 && mob instanceof Wither wither && lease.active()) {
            for (Wither.Head head : List.of(Wither.Head.LEFT, Wither.Head.RIGHT))
                if (wither.getTarget(head) != target) wither.setTarget(head, target);
        }
    }

    public static void release(Entity mob) {
        if (mob == null) return;
        var lease = MOBS.get(mob.getUniqueId());
        var liveBranch631 = BloodGate.SpiritSummons_release_branch1.observe(lease != null);
        if (liveBranch631.probe == 2) liveBranch631 = liveBranch631.observe(lease.mob == mob);
        if (liveBranch631.accept()) lease.close();
    }

    private static void discard(Shot shot) {
        var effectGate410 = BloodGate.SpiritSummons_discard_effect1.observe(SHOTS.remove(shot.projectile.getUniqueId(), shot));
        if (effectGate410.probe == 2) effectGate410 = effectGate410.observe(shot.projectile.isValid());
        if (effectGate410.accept()) shot.projectile.remove();
    }

    public static void closeAll() {
        maintain(true, null);
    }

    /** Defer attribution until the original mob or skull event has finished. */
    public static void tick() {
        if (MOBS.isEmpty() && SHOTS.isEmpty() && HITS.isEmpty()) return;
        maintain(false, null);
    }

    private static void maintain(boolean shutdown, ChunkUnloadEvent event) {
        int[] steps = new int[4];
        int x = event == null ? 0 : event.getChunk().getX();
        int z = event == null ? 0 : event.getChunk().getZ();
        generation = BloodRules.soulpatch_maintenance(shutdown, event != null, generation, steps);
        for (int step : steps) {
            switch (step) {
                case 0 -> { return; }
                case 1 -> {
                    for (CoreAbility cast : List.copyOf(RESERVED.keySet())) {
                        releaseReservation(cast);
                        var effectGate411 = BloodGate.SpiritSummons_maintain_effect1.observe(cast.isStarted());
                        if (effectGate411.probe == 2) effectGate411 = effectGate411.observe(cast.isRemoved());
                        if (effectGate411.accept()) cast.remove();
                    }
                }
                case 2 -> HITS.clear();
                case 3 -> { for (Lease lease : List.copyOf(MOBS.values())) lease.close(); }
                case 4 -> { for (Shot shot : List.copyOf(SHOTS.values())) discard(shot); }
                case 5 -> {
                    for (Lease lease : List.copyOf(MOBS.values())) {
                        Location at = lease.mob.getLocation();
                        var effectGate412 = BloodGate.SpiritSummons_maintain_effect2.observe(at.getWorld() == event.getWorld());
                        if (effectGate412.probe == 2) effectGate412 = effectGate412.observe((at.getBlockX() >> 4) == x);
                        if (effectGate412.probe == 3) effectGate412 = effectGate412.observe((at.getBlockZ() >> 4) == z);
                        if (effectGate412.accept())
                            lease.close();
                    }
                }
                case 6 -> {
                    for (Shot shot : List.copyOf(SHOTS.values())) {
                        Location at = shot.projectile.getLocation();
                        var effectGate413 = BloodGate.SpiritSummons_maintain_effect3.observe(at.getWorld() == event.getWorld());
                        if (effectGate413.probe == 2) effectGate413 = effectGate413.observe((at.getBlockX() >> 4) == x);
                        if (effectGate413.probe == 3) effectGate413 = effectGate413.observe((at.getBlockZ() >> 4) == z);
                        if (effectGate413.accept())
                            discard(shot);
                    }
                }
                case 7 -> { for (Lease lease : List.copyOf(MOBS.values())) if (!lease.active()) lease.close(); }
                case 8 -> {
                    for (Shot shot : List.copyOf(SHOTS.values())) {
                        var liveBranch632 = BloodGate.SpiritSummons_maintain_branch1.observe(shot.projectile.isValid());
                        if (liveBranch632.probe == 2) liveBranch632 = liveBranch632.observe(shot.projectile.getWorld() != shot.lease.mob.getWorld());
                        if (liveBranch632.probe == 3) liveBranch632 = liveBranch632.observe(shot.advance(shot.projectile.getLocation()));
                        if (liveBranch632.accept()) discard(shot);
                    }
                }
                case 9 -> {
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
                default -> throw new IllegalStateException("Unknown summon operation");
            }
        }
    }

    private static void hit(Lease lease, Entity entity, double damage) {
        if (lease != null && entity instanceof LivingEntity living && damage > 0 && lease.canStrike(living))
            HITS.add(new Hit(lease, living, damage));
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
            var gate2191 = BloodGate.SpiritSummons_attack_gate1.observe(shot == null);
            if (gate2191.probe == 2) gate2191 = gate2191.observe(shot.projectile != projectile);
            if (gate2191.probe == 3) gate2191 = gate2191.observe(shot.advance(projectile.getLocation()));
            if (gate2191.accept()) return;
            lease = shot.lease;
            // Consume this contact once. The persistent tag still guards the ensuing explosion event.
            discard(shot);
        } else lease = MOBS.get(source.getUniqueId());
        if (lease == null) return;
        double damage = event.getFinalDamage();
        double absorbed = lease.cast instanceof Corruption && event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)
                ? event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION) : 0;
        hit(lease, event.getEntity(), BloodRules.soul_contact(damage, absorbed, HITS.size()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void projectile(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile.getShooter() instanceof Mob mob)) return;
        Lease lease = MOBS.get(mob.getUniqueId());
        boolean skull = projectile instanceof WitherSkull;
        int decision = BloodRules.summon_launch(false, lease != null, lease == null && tagged(mob),
                skull, lease != null && skull && mob.hasAI(), false, 0, 0);
        if (decision == 1) {
            LivingEntity focus = lease.focus;
            var decision1035 = BloodGate.SpiritSummons_projectile_decision1.observe(lease.permits(focus));
            if (decision1035.probe == 2) decision1035 = decision1035.observe(SpiritRelocation.allowed(lease.cast, projectile.getLocation()));
            // A permission hook may close the lease or change the shot's target before registration.
            boolean allowed = decision1035.accept() && MOBS.get(mob.getUniqueId()) == lease
                    && !lease.cast.isRemoved() && lease.focus == focus && projectile.getShooter() == mob
                    && projectile.getWorld() == lease.world && mob.getWorld() == lease.world
                    && lease.cast.getPlayer().getWorld() == lease.world && focus != null && focus.getWorld() == lease.world;
            decision = BloodRules.summon_launch(true, true, false, skull, allowed && mob.hasAI(), allowed, SHOTS.size(),
                    allowed ? SHOTS.values().stream().filter(shot -> shot.lease == lease).count() : 0);
        }
        if (decision != 2) {
            if (decision < 0) event.setCancelled(true);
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
            if (!(lease.mob instanceof Warden warden)) continue;
            var liveBranch633 = BloodGate.SpiritSummons_darkness_branch1.observe(warden.getWorld() != victim.getWorld());
            if (liveBranch633.probe == 2) liveBranch633 = liveBranch633.observe(BloodRules.soul_darkness(warden.getTicksLived(), warden.getEntityId(),
                            warden.getLocation().distanceSquared(victim.getLocation())));
            if (liveBranch633.accept()) continue;
            if (!lease.canStrike(victim)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        var lease = MOBS.get(event.getEntity().getUniqueId());
        var desired = event.getTarget();
        if (desired == null) return;
        int decision = BloodRules.summon_acquire(lease != null, lease == null && tagged(event.getEntity()),
                lease != null && desired == lease.focus);
        var effectGate414 = BloodGate.SpiritSummons_target_effect1.observe(decision < 0);
        if (effectGate414.probe == 2) effectGate414 = effectGate414.observe(decision == 1);
        if (effectGate414.probe == 3) effectGate414 = effectGate414.observe(lease.permits(desired));
        if (effectGate414.accept()) event.setCancelled(true);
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
        maintain(false, event);
    }
}
