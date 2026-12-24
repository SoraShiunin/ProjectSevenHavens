package com.projectsevenhavens.team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;

/** Fire feeds the tail. Air steers the flying head, the only part that strikes. */
public final class DragonDance extends CooperativeMove implements ContactFields.Receiver {
    private static final int TICKS = 80, SPANS = 14;
    private static final double SPEED = .36, RADIUS = .39, TURN = Math.toRadians(14);
    private static final Display.Brightness LIT = new Display.Brightness(15, 15);
    private final Map<UUID, Integer> nextHit = new HashMap<>();
    private final List<Location> flight = new ArrayList<>(TICKS + 1);
    private final Location[] spine = new Location[SPANS + 1];
    private final double[] flare = new double[SPANS];
    private final BeamRope body = new BeamRope(this, SPANS);
    private final BlockDisplay[] flames = new BlockDisplay[5];
    private final DisplayMotion motion = new DisplayMotion();
    private Location head;
    private Vector heading;
    private Material flame, ember;
    private Particle sparks;

    public DragonDance(Player player) { super(player); }

    private boolean open(Location point) {
        if (!CastChecks.permitted(this, point)) return false;
        Player other = partner();
        if (other != null && other != player && (point.getWorld() != other.getWorld()
                || RegionProtection.isRegionProtected(other, point, this))) return false;
        if (isRemoved() || AirShield.blocksAttack(this, point) || FireShield.isWithinShield(point, player)) return false;
        var cell = point.getBlock();
        return cell.isPassable() && !(cell.isLiquid() ? BlockSource.liquidStopsFire(cell)
                : ElementalAbility.isWater(cell.getBlockData()));
    }

    @Override protected boolean prepare() {
        heading = openerDirection();
        return open(contact()) && open(arrival());
    }

    @Override protected boolean activate() {
        Location start = contact();
        if (!open(start) || !clear(start, start.clone().add(heading.clone().multiply(SPEED)))) return false;
        // Keep the FireBlast opener's palette for the whole cast, including the particle fallback.
        flame = openerCast() instanceof FireAbility fire ? fire.getFireType() : Material.FIRE;
        ember = flame == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK;
        sparks = flame == Material.SOUL_FIRE ? Particle.SOUL_FIRE_FLAME : Particle.FLAME;
        head = start;
        flight.add(head);
        return true;
    }

    private boolean clear(Location from, Location to) {
        Vector step = to.toVector().subtract(from.toVector());
        return open(to) && !AirShield.blocksAttack(this, from, to)
                && AirMovementRoute.clear(this, partner(), from, step, RADIUS)
                && BlockSource.fireObstacle(from, step.normalize(), SPEED) == null && !isRemoved();
    }

    /** A reversed aim needs a deterministic turn axis, even when looking straight up. */
    private void steer(Vector aim) {
        double dot = Math.clamp(heading.dot(aim), -1, 1);
        // Carry the turn down the tail. A brief flick still reaches the next spark sample.
        for (int i = flare.length - 1; i > 0; i--) flare[i] = flare[i - 1];
        double turn = Math.min(1, (1 - dot) / (1 - Math.cos(TURN)));
        flare[0] = Math.max(turn, Math.max(0, flare[0] - .15));
        if (dot >= Math.cos(TURN)) {
            heading = aim;
            return;
        }
        Vector axis = heading.clone().crossProduct(aim);
        if (axis.lengthSquared() < 1e-10)
            axis = heading.clone().crossProduct(Math.abs(heading.getY()) < .9 ? new Vector(0, 1, 0) : new Vector(1, 0, 0));
        heading.rotateAroundAxis(axis.normalize(), TURN).normalize();
    }

    @Override protected void advance(int tick) {
        Location source = flight.getFirst();
        if (tick > TICKS || !open(source) || !open(head)) { remove(); return; }
        ContactFields.forget(this);
        if (tick > 1) steer(GeneralMethods.getBendingEye(partner()).getDirection());
        Location before = head;
        Vector step = heading.clone().multiply(SPEED);
        Location next = before.clone().add(step);
        if (!clear(before, next) || reactAlong(before, step) || !open(next)) { remove(); return; }
        head = next;
        flight.add(head);
        if (!trace(source, tick)) { remove(); return; }
        drawHead(tick);
        if (isRemoved()) return;
        head.getWorld().spawnParticle(sparks, head, 7, .19, .16, .19, .015);
        if (tick == 1 && getConfig().getBoolean("Properties.Fire.PlaySound"))
            head.getWorld().playSound(head, Sound.ENTITY_BLAZE_SHOOT, .85f, .65f);
        ContactFields.publish(this, List.of(head), RADIUS);
        for (var candidate : ProjectileContact.between(this, before, head, RADIUS)) {
            if (isRemoved()) return;
            if (candidate instanceof LivingEntity target && !(target instanceof ArmorStand)
                    && nextHit.getOrDefault(target.getUniqueId(), 0) <= tick && enemy(target)) {
                strike(target, tick);
            }
        }
        if (tick >= TICKS) remove();
    }

    private void strike(LivingEntity target, int tick) {
        Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        if (!open(center) || AirShield.blocksAttack(this, head, center)) return;
        Vector ray = center.toVector().subtract(head.toVector());
        if (!AirMovementRoute.permitted(this, partner(), head, ray) || ray.lengthSquared() > .000001
                && !BlockSource.clearAim(head, ray.clone().normalize(), ray.length(), null)) return;
        Location before = target.getLocation();
        nextHit.put(target.getUniqueId(), tick + 12);
        if (!DamageHandler.damageEntityConfirmed(target, 6, this) || isRemoved()) return;
        head.getWorld().spawnParticle(Particle.CRIT, head, 12, .21, .22, .21, .18);
        if (getConfig().getBoolean("Properties.Fire.PlaySound"))
            head.getWorld().playSound(head, Sound.ITEM_FIRECHARGE_USE, .8f, .85f);
        Vector push = heading.clone().multiply(.46).setY(.18);
        if (canPush(target, before, push)) {
            GeneralMethods.tryDirectMotion(this, target, push,
                    (actual, adjusted) -> actual == target && canPush(target, before, adjusted));
        }
    }

    // A velocity listener can redirect the push across the airbender's region boundary.
    private boolean canPush(LivingEntity target, Location before, Vector push) {
        return maintained() && target.getWorld() == before.getWorld()
                && target.getLocation().distanceSquared(before) < .000001 && enemy(target)
                && GeneralMethods.canContact(this, target) && CastChecks.canMove(this, target, push)
                && (solo() || AirMovementRoute.permitted(this, partner(), before, push)) && !isRemoved();
    }

    /** Keep the original tail anchored where the gust reached the fire. */
    private boolean trace(Location source, int tick) {
        int last = flight.size() - 1;
        int spans = Math.min(SPANS, (last + 2) / 3);
        spine[0] = source;
        for (int i = 1; i < spans; i++) {
            double t = i / (double) spans;
            double position = last * t;
            int index = (int) position;
            Location at = flight.get(index);
            Vector along = flight.get(index + 1).toVector().subtract(at.toVector());
            double wave = Math.sin(t * Math.PI) * Math.sin(position * .34 - tick * .47);
            spine[i] = at.clone().add(along.getZ() * wave, .12 * wave, -along.getX() * wave)
                    .add(along.multiply(position - index));
        }
        spine[spans] = head;
        for (int i = 1; i <= spans; i++) {
            Location from = spine[i - 1], to = spine[i];
            Vector delta = to.toVector().subtract(from.toVector());
            double length = delta.length();
            if (length > 5 || !open(to)
                    || !from.getWorld().isChunkLoaded(from.getBlockX() >> 4, to.getBlockZ() >> 4)
                    || !from.getWorld().isChunkLoaded(to.getBlockX() >> 4, from.getBlockZ() >> 4)
                    || length > .001 && BlockSource.fireObstacle(from, delta.normalize(), length) != null) return false;
        }
        body.begin(spans, i -> spine[i], i -> girth(i, spans));
        for (int i = 0; i < spans; i++) {
            boolean shown = body.segment(spine[i], spine[i + 1], ember, flame, flame, girth(i, spans));
            if (isRemoved()) return false;
            if (!shown || (tick + i) % 4 == 0) {
                double heat = flare[spans - 1 - i];
                double spread = .075 + .09 * heat;
                int count = (shown ? 1 : 4) + (int) Math.round(5 * heat);
                source.getWorld().spawnParticle(sparks, spine[i], count, spread, spread + .045 * heat,
                        spread, .01 + .018 * heat);
            }
        }
        body.end();
        return !isRemoved();
    }

    private double girth(int index, int spans) {
        return .075 + .30 * (index + 1) / spans;
    }

    private void drawHead(int tick) {
        if (!motion.due()) return;
        Quaternionf aim = new Quaternionf().rotateY((float) Math.atan2(heading.getX(), heading.getZ()))
                .rotateX((float) -Math.asin(Math.clamp(heading.getY(), -1, 1)));
        float pulse = (float) Math.sin(.42 * tick);
        float core = .39f + .025f * pulse;
        piece(0, aim, ember, 0, 0, .04f, core, core, core, .48f, .58f);
        piece(1, aim, flame, 0, -.07f, -.03f, .72f, .56f, .67f, -.28f + .08f * pulse, .12f);

        // Sweep the animated fire textures back from the core, each stretching on its own beat.
        for (int i = 0; i < 3; i++) {
            float flicker = (float) Math.sin(tick * (.31 + .06 * i) + 2.4 * i);
            float length = .68f + .18f * flicker;
            Quaternionf around = new Quaternionf(aim).rotateZ(2.1f * i + .18f * flicker);
            piece(i + 2, around, flame, 0, .14f, .08f - length * .5f,
                    .39f, length, .32f, -1.43f + .12f * flicker, .32f * i);
        }
    }

    private void piece(int index, Quaternionf aim, Material material, float x, float y, float z,
                       float width, float height, float depth, float pitch, float yaw) {
        if (isRemoved()) return;
        Vector3f offset = aim.transform(new Vector3f(x, y, z));
        Location at = head.clone().add(offset.x, offset.y, offset.z);
        BlockDisplay part = flames[index];
        if (part == null || !part.isValid()) {
            part = MovingBlock.spawn(this, at, material.createBlockData(), width);
            if (part == null) return;
            part.setBrightness(LIT);
            flames[index] = part;
        } else if (!MovingBlock.move(this, part, at)) {
            part.remove();
            flames[index] = null;
            return;
        }
        MovingBlock.pose(part, width, height, depth, new Quaternionf(aim).rotateX(pitch).rotateY(yaw));
    }

    @Override public Location getLocation() {
        if (head != null) return head.clone();
        return player == null ? null : player.getLocation();
    }

    @Override public boolean isCollidable() { return head != null && !isRemoved() && flight.size() > 1; }
    @Override public double getCollisionRadius() { return RADIUS; }
    @Override public List<Location> getLocations() { return isCollidable() ? List.of(head.clone()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return head == null ? ElementalPart.NONE : ElementalPart.FIRE_SHOT; }
    @Override public ElementalPart material(CoreAbility cast, Location point) { return ElementalPart.FLAME; }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return isCollidable() && (reaction == Reaction.FIRE_ABSORPTION || reaction == Reaction.WATER_EXTINGUISHES_FIRE
                || reaction == Reaction.AIR_EXTINGUISHES_FIRE);
    }

    @Override public boolean breaksOn(Reaction reaction) { return true; }
    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        remove();
        return true;
    }

    @Override protected void cleanup() {
        // A cancelled start event can end the cast before the subclass fields initialize.
        if (body == null) return;
        body.close();
        for (BlockDisplay part : flames) if (part != null) part.remove();
        flight.clear();
        nextHit.clear();
    }
}
