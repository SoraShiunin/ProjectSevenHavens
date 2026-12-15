package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A three-throw window. Every rope retains its own model from launch through release. */
public final class Bola extends ChiAbility {
    private static int models;
    private final List<Rope> ropes = new ArrayList<>();
    private final Map<UUID, Integer> hits = new HashMap<>();
    private int used;
    private long next;
    private boolean cooling, busy, closing;

    public static void punch(Player player) {
        for (Bola volley : getAbilities(player, Bola.class)) {
            if (!volley.cooling) {
                volley.throwRope();
                return;
            }
        }
        new Bola(player);
    }

    public Bola(Player player) {
        super(player);
        if (getAbilities(player, Bola.class).stream().noneMatch(volley -> !volley.cooling))
            ToolsInputs.openVolley(this, this::throwRope);
    }

    private boolean expired() {
        return getRunningTicks() > Math.min(1200, Wilds.ticks(this, "window", 100));
    }

    private void throwRope() {
        if (busy || closing || isRemoved() || cooling || used >= 3 || used > 0 && (expired() || getRunningTicks() < next)) return;
        busy = true;
        try {
            Location eye = GeneralMethods.getBendingEye(player);
            int slot = player.getInventory().getHeldItemSlot();
            if (!CastChecks.permitted(this, eye)) return;
            if (used == 0) start(false);
            if (!CastChecks.active(this) || !bPlayer.canBend(this)) return;
            Rope rope = new Rope(eye);
            boolean accepted = false;
            try {
                if (!rope.create() || !bPlayer.canBend(this) || !CastChecks.bound(this, slot + 1)
                        || player.getInventory().getHeldItemSlot() != slot || player.getWorld() != eye.getWorld()
                        || player.getEyeLocation().distanceSquared(eye) > .0001 || !rope.visible()
                        || used == 0 && !Stamina.spend(this, false)) return;
                ropes.add(rope);
                accepted = true;
                used++;
                next = getRunningTicks() + Math.max(1, Wilds.ticks(this, "shot-delay", 10));
                if (used == 1) ChatUtil.castStarted(this);
                eye.getWorld().playSound(eye, Sound.ENTITY_ARROW_SHOOT, 1, .5f);
                if (used == 3) recover();
            } finally {
                if (!accepted) rope.close();
            }
        } finally {
            busy = false;
            if (used == 0 && isStarted()) remove();
        }
    }

    private void recover() {
        if (cooling || used == 0) return;
        cooling = true;
        if (BendingPlayer.getBendingPlayer(player) == bPlayer) bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        if (closing || busy || isRemoved()) return;
        busy = true;
        try {
            if (!CastChecks.maintain(this, false)) {
                remove();
                return;
            }
            if (expired()) recover();
            // Unwind stronger overlays before their earlier, weaker effects on simultaneous release.
            for (Rope rope : List.copyOf(ropes).reversed()) {
                if (isRemoved()) return;
                if (!rope.tick()) rope.close();
            }
            ropes.removeIf(rope -> rope.closed);
            if (cooling && ropes.isEmpty()) remove();
        } finally {
            busy = false;
        }
    }

    private boolean allowed(LivingEntity victim) {
        return !(victim instanceof ArmorStand) && !victim.hasMetadata("BendingMovementImmunity")
                && (!(victim instanceof Player target) || ChiPassive.canReceiveChiBlock(target))
                && Wilds.hostile(this, victim) && CastChecks.active(this);
    }

    private final class Rope {
        private final DisplayMotion displayMotion = new DisplayMotion();
        private boolean wrapPending;
        private final DisplayMotion.Path band = new DisplayMotion.Path(1);
        private final DisplayMotion.Path flight = new DisplayMotion.Path(2);
        private final BlockDisplay[] parts = new BlockDisplay[8];
        private final Vector direction;
        private final Vector across;
        private final double speed = Math.clamp(Wilds.number(Bola.this, "speed", 1.25), .1, 8);
        private final double range = Math.clamp(Wilds.number(Bola.this, "range", 20), .1, 128);
        private Location center;
        private Vector axis;
        private double traveled, angle;
        private LivingEntity bound;
        private long until;
        private StanceEffects slow;
        private TemporarySpiritEffects npcSlow;
        private int slowLevel;
        private Runnable releaseChi;
        private boolean reserved, closed;

        Rope(Location origin) {
            center = origin;
            direction = origin.getDirection();
            Location flat = origin.clone();
            flat.setPitch(0);
            Vector forward = flat.getDirection();
            across = new Vector(-forward.getZ(), 0, forward.getX());
            axis = across.clone();
        }

        boolean create() {
            if (models >= 32) return false;
            models++;
            reserved = true;
            Location root = DisplayOrigin.body(player);
            for (int i = 0; i < parts.length; i++) {
                Location point = point(i);
                if (!clear(point, i < 6 ? .05 : .11)) return false;
                var material = i < 6 ? Material.STRIPPED_DARK_OAK_LOG : Material.IRON_BLOCK;
                // The rope unfurls from the torso. Its full sweep above still checks clearance.
                Location launch = root.clone().add(point.toVector().subtract(center.toVector()).multiply(.31));
                var piece = MovingBlock.spawn(Bola.this, launch, material.createBlockData(), .1f);
                if (piece == null) return false;
                parts[i] = piece;
                piece.setBrightness(new Display.Brightness(i < 6 ? 9 : 12, 14));
                piece.addScoreboardTag("psh_bola");
                pose(piece, axis, i < 6 ? .1f : .22f, i < 6 ? .23f : .22f);
            }
            return true;
        }

        boolean visible() {
            if (closed) return false;
            for (var part : parts) if (part == null || !part.isValid()) return false;
            return true;
        }

        private Location point(int index) {
            double offset = index < 6 ? (index - 2.5) * .18 : index == 6 ? -.65 : .65;
            return center.clone().add(axis.clone().multiply(offset));
        }

        private boolean clear(Location at, double width) {
            return !closed && CastChecks.permitted(Bola.this, at)
                    && GeneralMethods.projectileClear(at.getWorld(), at.toVector(), width);
        }

        private void pose(BlockDisplay part, Vector along, float width, float length) {
            Quaternionf turn = new Quaternionf().rotationTo(0, 0, 1,
                    (float) along.getX(), (float) along.getY(), (float) along.getZ());
            MovingBlock.pose(part, width, width, length, turn);
        }

        boolean tick() {
            if (!visible()) return false;
            if (bound != null) return follow();
            double distance = Math.min(speed, range - traveled);
            if (distance <= 1e-6) return false;
            Vector motion = direction.clone().multiply(distance);
            Location end = center.clone().add(motion);
            var bodies = center.getWorld().getNearbyEntities(BoundingBox.of(center, end).expand(.8),
                    entity -> entity != player && entity instanceof LivingEntity && !(entity instanceof ArmorStand)
                            && entity.isValid() && !entity.isDead());
            int steps = (int) Math.ceil((distance + .26) / .16);
            Vector stride = motion.multiply(1d / steps);
            for (int step = 0; step < steps; step++) {
                Location next = center.clone().add(stride);
                angle += .4 / steps;
                Vector nextAxis = across.clone().multiply(Math.cos(angle)).setY(Math.sin(angle));
                LivingEntity first = null;
                double best = Double.POSITIVE_INFINITY;
                // Sweep the spinning cord at its actual thickness, with wider weights only at its ends.
                for (int i = -7; i <= 7; i++) {
                    boolean weight = Math.abs(i) == 7;
                    double offset = weight ? Math.copySign(.65, i) : i * .09;
                    double half = weight ? .11 : .05;
                    Location from = center.clone().add(axis.clone().multiply(offset));
                    Location to = next.clone().add(nextAxis.clone().multiply(offset));
                    if (!clear(to, half) || GeneralMethods.crossesClosedCorner(from, to)
                            || reactAt(to, ElementalPart.METAL_SHOT, stride) || closed) return false;
                    for (var body : bodies) {
                        double entry = ProjectileContact.entryDistanceSquared(from, to, half, body.getBoundingBox());
                        if (entry < best) {
                            best = entry;
                            first = (LivingEntity) body;
                        }
                    }
                }
                center = next;
                axis = nextAxis;
                if (first != null) return catchTarget(first);
            }
            traveled += distance;
            boolean draw = displayMotion.due();
            if (draw) {
                // Both weights define the whole rotating line, including the six links.
                flight.put(0, point(6));
                flight.put(1, point(7));
                draw = flight.draw(2);
            }
            for (int i = 0; i < parts.length; i++) {
                if (draw) flight.interpolate(parts[i]);
                if (!MovingBlock.move(Bola.this, parts[i], point(i), draw) || closed) return false;
                if (draw) pose(parts[i], axis, i < 6 ? .1f : .22f, i < 6 ? .23f : .22f);
            }
            return true;
        }

        private boolean catchTarget(LivingEntity victim) {
            if (!allowed(victim) || closed) return false;
            int stage = hits.getOrDefault(victim.getUniqueId(), 0) + 1;
            String prefix = stage == 1 ? "first-" : stage == 2 ? "second-" : "third-";
            if (!(victim instanceof Player) && !victim.hasMetadata("NPC") && !victim.getType().name().equals("MANNEQUIN")) {
                double damage = Wilds.number(Bola.this, stage == 1 ? "damage" : prefix + "damage", 12);
                if (DamageHandler.damageEntityConfirmed(victim, damage, Bola.this)) hits.put(victim.getUniqueId(), stage);
                return false;
            }
            int duration = Math.clamp(Wilds.ticks(Bola.this, prefix + "duration",
                    Wilds.ticks(Bola.this, "duration", 100)), 1, 600);
            int level = Math.clamp(Wilds.ticks(Bola.this, prefix + "slowness", stage == 1 ? 1 : stage == 2 ? 3 : 6), 0, 255);
            bound = victim;
            center = victim.getLocation();
            until = getRunningTicks() + duration;
            for (var part : parts) DisplayMotion.smooth(part);
            if (!wrap()) return false;
            if (victim instanceof Player target) {
                slow = new StanceEffects(duration);
                slow.maintain(target, PotionEffectType.SLOWNESS, level);
                PotionEffect applied = target.getPotionEffect(PotionEffectType.SLOWNESS);
                if (applied == null || applied.getAmplifier() < level) return false;
            } else {
                npcSlow = new TemporarySpiritEffects();
                slowLevel = level;
                npcSlow.maintain(victim, PotionEffectType.SLOWNESS, level);
                if (!victim.hasPotionEffect(PotionEffectType.SLOWNESS)) return false;
            }
            if (closed || !allowed(victim)) return false;
            if (Wilds.flag(Bola.this, "dismount", false) && victim.isInsideVehicle()) victim.leaveVehicle();
            if (closed || !allowed(victim)) return false;
            hits.put(victim.getUniqueId(), stage);
            if (stage >= 2 && victim instanceof Player target) {
                long ticks = Math.min(1200, Wilds.ticks(Bola.this, "chi-duration", 16));
                if (ticks > 0) {
                    Runnable release = ChiPassive.blockChiFor(target, ticks * 50L);
                    if (closed || !allowed(target)) {
                        release.run();
                        return false;
                    }
                    releaseChi = release;
                }
            }
            center.getWorld().playSound(center, Sound.ENTITY_PLAYER_ATTACK_CRIT, 2, .5f);
            return true;
        }

        private boolean follow() {
            if (getRunningTicks() >= until || !allowed(bound) || bound.getWorld() != center.getWorld()
                    || bound.getLocation().distanceSquared(center) > 16
                    || bound.getLocation().distanceSquared(player.getLocation()) > 64 * 64) return false;
            if (npcSlow != null) npcSlow.maintain(bound, PotionEffectType.SLOWNESS, slowLevel);
            if (bound.getLocation().distanceSquared(center) >= .000001) {
                center = bound.getLocation();
                wrapPending = true;
            }
            if (!wrapPending || !displayMotion.due()) return true;
            band.put(0, center);
            if (!band.draw(1)) return true;
            for (var part : parts) band.interpolate(part);
            wrapPending = false;
            return wrap();
        }

        private boolean wrap() {
            Location waist = center.clone().add(0, .45, 0);
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3, b = (i + 1) * Math.PI / 3;
                Vector from = new Vector(.43 * Math.cos(a), 0, .43 * Math.sin(a));
                Vector to = new Vector(.43 * Math.cos(b), 0, .43 * Math.sin(b));
                Location mid = waist.clone().add(from.clone().midpoint(to));
                if (!MovingBlock.move(Bola.this, parts[i], mid) || closed) return false;
                pose(parts[i], to.subtract(from).normalize(), .1f, .435f);
            }
            for (int i = 6; i < 8; i++) {
                if (!MovingBlock.move(Bola.this, parts[i], waist.clone().add(i == 6 ? -.45 : .45, -.1, 0))
                        || closed) return false;
                MovingBlock.pose(parts[i], .16f, .16f, .16f, new Quaternionf());
            }
            return true;
        }

        void close() {
            if (closed) return;
            closed = true;
            if (reserved) models--;
            for (BlockDisplay part : parts) if (part != null) part.remove();
            if (releaseChi != null) releaseChi.run();
            if (slow != null && bound instanceof Player target) slow.clear(target);
            if (npcSlow != null) npcSlow.release(bound);
        }
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        try {
            for (Rope rope : ropes.reversed()) rope.close();
            ropes.clear();
            recover();
        } finally {
            super.remove();
        }
    }

    @Override public boolean isCollidable() {
        return ropes != null && ropes.stream().anyMatch(rope -> !rope.closed && rope.bound == null);
    }

    @Override public List<Location> getLocations() {
        if (ropes == null) return List.of();
        List<Location> points = new ArrayList<>();
        for (Rope rope : ropes) if (!rope.closed && rope.bound == null) {
            for (int i = 0; i < 8; i++) points.add(rope.point(i));
        }
        return points;
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst() || collision.getLocationFirst() == null) return;
        for (Rope rope : ropes) if (!rope.closed && rope.bound == null) {
            for (int i = 0; i < 8; i++) if (rope.point(i).equals(collision.getLocationFirst())) {
                rope.close();
                return;
            }
        }
    }

    @Override public Location getLocation() {
        if (ropes != null) for (Rope rope : ropes) if (!rope.closed) return rope.center.clone();
        return player == null ? null : player.getLocation();
    }

    @Override public ElementalPart elementAt(Location point) { return isCollidable() ? ElementalPart.METAL_SHOT : ElementalPart.NONE; }
    @Override public double getCollisionRadius() { return .11; }
    @Override public String getName() { return "Bola"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 4000); }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
