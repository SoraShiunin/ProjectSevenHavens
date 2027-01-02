package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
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
    private static final int TICKS = BloodTuning.Constant_DragonDance_TICKS, SPANS = BloodTuning.Constant_DragonDance_SPANS;
    private static final double SPEED = BloodTuning.Constant_DragonDance_SPEED, RADIUS = BloodTuning.Constant_DragonDance_RADIUS, TURN = Math.toRadians(14);
    private static final Display.Brightness LIT = new Display.Brightness(15, 15);
    private static final int[] GATES = new int[50];
    static {
        if (!BloodRules.teamwork_dragon(GATES)) throw new IllegalStateException("Invalid team contact plan");
    }
    private final Map<UUID, Integer> nextHit = new HashMap<>();
    private final List<Location> flight = new ArrayList<>(TICKS + 1);
    private final Location[] spine = new Location[SPANS + 1];
    private final double[] flare = new double[SPANS];
    private final double[] frame = new double[8 + 8 * SPANS];
    private final double[] route = new double[6 * SPANS];
    private final double[] rays = new double[7 * SPANS]; // six ray values and one saved flight fraction per span
    private final double[] beat = new double[7];
    private final double[] flickers = new double[3];
    private final double[] poses = new double[5 * 8];
    private final BeamRope body = new BeamRope(this, SPANS);
    private final BlockDisplay[] flames = new BlockDisplay[5];
    private final DisplayMotion motion = new DisplayMotion();
    private enum Flight { VERIFY, FORGET, STEER, MOVE, REACT, ARRIVE, TRACE, DRAW, PUBLISH, STRIKE, FINISH, REMOVE }
    private enum Hit { CHECK, PERMIT, RESERVE, DAMAGE, CRIT, SOUND, PUSH }
    private final int[] hitProgram = new int[7];
    private static final Flight[] FLIGHT = Flight.values();
    private static final Hit[] HITS = Hit.values();
    private Location head;
    private Vector heading;
    private Material flame, ember;
    private Particle sparks;

    public DragonDance(Player player) { super(player); }

    private boolean open(Location point) {
        return pointStatus(point) == -1;
    }

    /** Return the failed probe so a terrain contact stays distinct from a live veto. */
    private int pointStatus(Location point) {
        Player other = null;
        Block cell = null;
        int op = 1;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> CastChecks.permitted(this, point);
                case 2 -> (other = partner()) != null;
                case 3 -> other != player;
                case 4 -> point.getWorld() == other.getWorld();
                case 5 -> RegionProtection.isRegionProtected(other, point, this);
                case 6 -> isRemoved();
                case 7 -> AirShield.blocksAttack(this, point);
                case 8 -> FireShield.isWithinShield(point, player);
                case 9 -> (cell = point.getBlock()).isPassable();
                case 10 -> cell.isLiquid();
                case 11 -> BlockSource.liquidStopsFire(cell);
                case 12 -> ElementalAbility.isWater(cell.getBlockData());
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            int next = GATES[op * 2 + (result ? 1 : 0)];
            if (next == 0) return op;
            op = next;
        }
        return op;
    }

    @Override protected boolean prepare() {
        heading = openerDirection();
        var decision1049 = BloodGate.DragonDance_prepare_decision1.observe(open(contact()));
        if (decision1049.probe == 2) decision1049 = decision1049.observe(open(arrival()));
        return decision1049.accept();
    }

    @Override protected boolean activate() {
        Location start = contact();
        if (!open(start)) return false;
        var decision1050 = BloodGate.DragonDance_activate_decision1.observe(BloodRules.arcdance_launch(heading.getX(), heading.getY(), heading.getZ(), SPEED, frame));
        if (decision1050.probe == 2) decision1050 = decision1050.observe(clear(start, start.clone().add(frame[0], frame[1], frame[2])));
        if (decision1050.accept()) return false;
        // Keep the FireBlast opener's palette for the whole cast, including the particle fallback.
        flame = openerCast() instanceof FireAbility fire ? fire.getFireType() : Material.FIRE;
        ember = flame == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK;
        sparks = flame == Material.SOUL_FIRE ? Particle.SOUL_FIRE_FLAME : Particle.FLAME;
        head = start;
        flight.add(head);
        return true;
    }

    private boolean clear(Location from, Location to) {
        double[] ray = new double[6];
        double range = BloodRules.arcdance_ray(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), true, SPEED, ray);
        Vector step = new Vector(ray[0], ray[1], ray[2]);
        int op = 13;
        while (op > 0) {
            boolean result = switch (op) {
                case 13 -> open(to);
                case 14 -> AirShield.blocksAttack(this, from, to);
                case 15 -> AirMovementRoute.clear(this, partner(), from, step, RADIUS);
                case 16 -> BlockSource.fireObstacle(from, new Vector(ray[3], ray[4], ray[5]), range) == null;
                case 17 -> isRemoved();
                default -> throw new IllegalStateException("Unknown team contact check");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    /** A reversed aim needs a deterministic turn axis, even when looking straight up. */
    private void steer(Vector aim) {
        double[] axis = new double[3];
        heading = BloodRules.finalresonance_steer(heading.getX(), heading.getY(), heading.getZ(), aim.getX(),
                aim.getY(), aim.getZ(), Math.cos(TURN), Math.sin(TURN), flare, axis)
                ? new Vector(axis[0], axis[1], axis[2]) : aim;
    }

    @Override protected void advance(int tick) {
        Location source = flight.getFirst();
        int[] actions = new int[12];
        int count = BloodRules.arcdance_flight(tick, TICKS, actions);
        Location before = null, next = null;
        Vector step = null;
        int spans = 0;
        for (int i = 0; i < count; i++) {
            switch (FLIGHT[actions[i]]) {
                case VERIFY -> { var liveBranch642 = BloodGate.DragonDance_advance_branch1.observe(open(source));
                if (liveBranch642.probe == 2) liveBranch642 = liveBranch642.observe(open(head));
                if (liveBranch642.accept()) { remove(); return; } }
                case FORGET -> ContactFields.forget(this);
                case STEER -> steer(GeneralMethods.getBendingEye(partner()).getDirection());
                case MOVE -> {
                    before = head;
                    spans = BloodRules.dance_dragon(tick, TICKS, flight.size(), SPANS, heading.getX(),
                            heading.getY(), heading.getZ(), SPEED, Math.PI, frame, beat);
                    step = new Vector(frame[0], frame[1], frame[2]);
                    next = before.clone().add(step);
                    if (!clear(before, next)) { remove(); return; }
                }
                case REACT -> { var liveBranch643 = BloodGate.DragonDance_advance_branch2.observe(reactAlong(before, step));
                if (liveBranch643.probe == 2) liveBranch643 = liveBranch643.observe(open(next));
                if (liveBranch643.accept()) { remove(); return; } }
                case ARRIVE -> { head = next; flight.add(head); }
                case TRACE -> { if (!trace(source, tick, spans)) { remove(); return; } }
                case DRAW -> {
                    drawHead(tick);
                    if (isRemoved()) return;
                    head.getWorld().spawnParticle(sparks, head, 7, .19, .16, .19, .015);
                    var effectGate427 = BloodGate.DragonDance_advance_effect1.observe(beat[1] != 0);
                    if (effectGate427.probe == 2) effectGate427 = effectGate427.observe(getConfig().getBoolean("Properties.Fire.PlaySound"));
                    if (effectGate427.accept())
                        head.getWorld().playSound(head, Sound.ENTITY_BLAZE_SHOOT, .85f, .65f);
                }
                case PUBLISH -> ContactFields.publish(this, List.of(head), RADIUS);
                case STRIKE -> {
                    for (var candidate : ProjectileContact.between(this, before, head, RADIUS)) {
                        if (isRemoved()) return;
                        if (!(candidate instanceof LivingEntity target)) continue;
                        boolean stand = target instanceof ArmorStand;
                        int due = stand ? 0 : nextHit.getOrDefault(target.getUniqueId(), 0);
                        int length = BloodRules.arcdance_attack(tick, due, stand, hitProgram);
                        var effectGate428 = BloodGate.DragonDance_advance_effect2.observe(length != 0);
                        if (effectGate428.probe == 2) effectGate428 = effectGate428.observe(enemy(target));
                        if (effectGate428.accept()) strike(target, (int) frame[6]);
                    }
                }
                case FINISH -> { if (frame[7] != 0) remove(); }
                case REMOVE -> { remove(); return; }
            }
        }
    }

    private void strike(LivingEntity target, int ready) {
        Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        Location saved = null;
        for (int opcode : hitProgram) {
            switch (HITS[opcode]) {
                case CHECK -> { var liveBranch644 = BloodGate.DragonDance_strike_branch1.observe(open(center));
                if (liveBranch644.probe == 2) liveBranch644 = liveBranch644.observe(AirShield.blocksAttack(this, head, center));
                if (liveBranch644.accept()) return; }
                case PERMIT -> {
                    double[] ray = new double[6];
                    double range = BloodRules.arcdance_ray(head.getX(), head.getY(), head.getZ(), center.getX(),
                            center.getY(), center.getZ(), false, SPEED, ray);
                    var gate2229 = BloodGate.DragonDance_strike_gate1.observe(AirMovementRoute.permitted(this, partner(), head, new Vector(ray[0], ray[1], ray[2])));
                    if (gate2229.probe == 2) gate2229 = gate2229.observe(range > 0);
                    if (gate2229.probe == 3) gate2229 = gate2229.observe(BlockSource.clearAim(head, new Vector(ray[3], ray[4], ray[5]), range, null));
                    if (gate2229.accept()) return;
                }
                case RESERVE -> {
                    saved = target.getLocation();
                    nextHit.put(target.getUniqueId(), ready);
                }
                case DAMAGE -> { var liveBranch645 = BloodGate.DragonDance_strike_branch2.observe(DamageHandler.damageEntityConfirmed(target, beat[0], this));
                if (liveBranch645.probe == 2) liveBranch645 = liveBranch645.observe(isRemoved());
                if (liveBranch645.accept()) return; }
                case CRIT -> head.getWorld().spawnParticle(Particle.CRIT, head, 12, .21, .22, .21, .18);
                case SOUND -> {
                    if (getConfig().getBoolean("Properties.Fire.PlaySound"))
                        head.getWorld().playSound(head, Sound.ITEM_FIRECHARGE_USE, .8f, .85f);
                }
                case PUSH -> {
                    Location before = saved;
                    Vector push = new Vector(frame[3], frame[4], frame[5]);
                    if (canPush(target, before, push)) GeneralMethods.tryDirectMotion(this, target, push,
                            (actual, adjusted) -> actual == target && canPush(target, before, adjusted));
                }
            }
        }
    }

    // A velocity listener can redirect the push across the airbender's region boundary.
    private boolean canPush(LivingEntity target, Location before, Vector push) {
        var gate2230 = BloodGate.DragonDance_canPush_gate1.observe(maintained());
        if (gate2230.probe == 2) gate2230 = gate2230.observe(target.getWorld() != before.getWorld());
        if (gate2230.accept()) return false;
        int routeCheck = BloodRules.arcdance_push(target.getLocation().distanceSquared(before), solo());
        var decision1051 = BloodGate.DragonDance_canPush_decision1.observe(routeCheck != 0);
        if (decision1051.probe == 2) decision1051 = decision1051.observe(enemy(target));
        if (decision1051.probe == 3) decision1051 = decision1051.observe(GeneralMethods.canContact(this, target));
        if (decision1051.probe == 4) decision1051 = decision1051.observe(CastChecks.canMove(this, target, push));
        if (decision1051.probe == 5) decision1051 = decision1051.observe(routeCheck == 1);
        if (decision1051.probe == 6) decision1051 = decision1051.observe(AirMovementRoute.permitted(this, partner(), before, push));
        if (decision1051.probe == 7) decision1051 = decision1051.observe(isRemoved());
        return decision1051.accept();
    }

    /** Keep the original tail anchored where the gust reached the fire. */
    private boolean trace(Location source, int tick, int spans) {
        spine[0] = source;
        for (int i = 1; i < spans; i++) {
            int b = 8 + 8 * i;
            int index = (int) frame[b + 2];
            Location at = flight.get(index), next = flight.get(index + 1);
            spine[i] = at.clone();
            frame[b] = Math.sin(frame[b]) * Math.sin(frame[b + 1]);
            int p = i * 6;
            route[p] = at.getX();
            route[p + 1] = at.getY();
            route[p + 2] = at.getZ();
            route[p + 3] = next.getX();
            route[p + 4] = next.getY();
            route[p + 5] = next.getZ();
        }
        spine[spans] = head;
        if (!traceSpine(source, tick, spans, true)) return false;
        body.begin(spans, i -> spine[i], i -> frame[11 + i * 8]);
        for (int i = 0; i < spans; i++) {
            boolean shown = body.segment(spine[i], spine[i + 1], ember, flame, flame, frame[11 + i * 8]);
            if (isRemoved()) return false;
            int b = 8 + i * 8;
            int count = (int) (shown ? rays[i * 6 + 5] : frame[b + 5]);
            if (count > 0) {
                double spread = frame[b + 4];
                source.getWorld().spawnParticle(sparks, spine[i], count, spread, rays[i * 6 + 4],
                        spread, frame[b + 6]);
            }
        }
        body.end();
        return !isRemoved();
    }

    private boolean traceSpine(Location source, int tick, int spans, boolean curled) {
        int probes = BloodRules.dance_spine(tick, spans, flare, route, source.getX(), source.getY(), source.getZ(),
                head.getX(), head.getY(), head.getZ(), frame, rays);
        for (int i = 1; i < spans; i++) {
            int b = 8 + 8 * i;
            spine[i].setX(frame[b]);
            spine[i].setY(frame[b + 1]);
            spine[i].setZ(frame[b + 2]);
        }
        for (int i = 0; i < probes; i++) {
            Location from = spine[i], to = spine[i + 1];
            int p = i * 6;
            double length = rays[p + 3];
            Block obstacle = null;
            var gate2231 = BloodGate.DragonDance_trace_gate1.observe(length < 0);
            if (gate2231.probe == 2) {
                int status = pointStatus(to);
                if (status == 9) obstacle = to.getBlock(); // failed isPassable after all live vetoes
                gate2231 = gate2231.observe(status == -1);
            }
            if (gate2231.probe == 3) gate2231 = gate2231.observe(!from.getWorld().isChunkLoaded(from.getBlockX() >> 4, to.getBlockZ() >> 4));
            if (gate2231.probe == 4) gate2231 = gate2231.observe(!from.getWorld().isChunkLoaded(to.getBlockX() >> 4, from.getBlockZ() >> 4));
            if (gate2231.probe == 5) gate2231 = gate2231.observe(length > 0);
            if (gate2231.probe == 6) {
                obstacle = BlockSource.fireObstacle(from, new Vector(rays[p], rays[p + 1], rays[p + 2]), length);
                gate2231 = gate2231.observe(obstacle != null);
            }
            if (gate2231.accept()) {
                if (obstacle == null || !BloodRules.dance_uncurl(spans, curled, isRemoved(), obstacle.isLiquid(),
                        ElementalAbility.isWater(obstacle.getBlockData()), frame, rays)) return false;
                return traceSpine(source, tick, spans, false);
            }
            // A sampled bend can cut inside the original flight. Check the full
            // replacement span, including its braid width, before drawing any part.
            var clearance = BloodGate.DragonDance_trace_gate2.observe(!curled);
            if (clearance.probe == 2) clearance = clearance.observe(AirShield.blocksAttack(this, from, to));
            if (clearance.probe == 3) clearance = clearance.observe(AirMovementRoute.clear(this, partner(), from,
                    to.toVector().subtract(from.toVector()), frame[11 + i * 8]));
            if (clearance.probe == 4) clearance = clearance.observe(isRemoved());
            if (clearance.accept()) return false;
        }
        return true;
    }

    private void drawHead(int tick) {
        if (!motion.due()) return;
        Quaternionf aim = new Quaternionf().rotateY((float) Math.atan2(heading.getX(), heading.getZ()))
                .rotateX((float) -Math.asin(beat[6]));
        for (int i = 0; i < flickers.length; i++) flickers[i] = Math.sin(beat[3 + i]);
        int count = BloodRules.dance_head((float) Math.sin(beat[2]), flickers, poses);
        for (int i = 0; i < count; i++) {
            int b = i * 8;
            Quaternionf axis = i < 2 ? aim : new Quaternionf(aim).rotateZ((float) poses[b + 7]);
            piece(i, axis, i == 0 ? ember : flame, 0, (float) poses[b], (float) poses[b + 1],
                    (float) poses[b + 2], (float) poses[b + 3], (float) poses[b + 4],
                    (float) poses[b + 5], (float) poses[b + 6]);
        }
    }

    private void piece(int index, Quaternionf aim, Material material, float x, float y, float z,
                       float width, float height, float depth, float pitch, float yaw) {
        Location at = null;
        BlockDisplay part = null;
        int op = 18;
        while (op > 0) {
            boolean passed = switch (op) {
                case 18 -> isRemoved();
                case 19 -> {
                    Vector3f offset = aim.transform(new Vector3f(x, y, z));
                    at = head.clone().add(offset.x, offset.y, offset.z);
                    part = flames[index];
                    yield part != null && part.isValid();
                }
                case 20 -> (part = MovingBlock.spawn(this, at, material.createBlockData(), width)) != null;
                case 21 -> {
                    part.setBrightness(LIT);
                    flames[index] = part;
                    yield true;
                }
                case 22 -> MovingBlock.move(this, part, at);
                case 23 -> {
                    part.remove();
                    flames[index] = null;
                    yield true;
                }
                case 24 -> {
                    MovingBlock.pose(part, width, height, depth, new Quaternionf(aim).rotateX(pitch).rotateY(yaw));
                    yield true;
                }
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
    }

    @Override public Location getLocation() {
        if (head != null) return head.clone();
        return player == null ? null : player.getLocation();
    }

    private boolean collides(boolean probe, Reaction reaction) {
        return BloodRules.arcdance_collision(head != null, isRemoved(), flight == null ? 0 : flight.size(), probe,
                reaction == Reaction.FIRE_ABSORPTION, reaction == Reaction.WATER_EXTINGUISHES_FIRE, reaction == Reaction.AIR_EXTINGUISHES_FIRE);
    }

    @Override public boolean isCollidable() { return collides(true, null); }
    @Override public double getCollisionRadius() { return RADIUS; }
    @Override public List<Location> getLocations() { return isCollidable() ? List.of(head.clone()) : List.of(); }
    @Override public ElementalPart elementAt(Location point) { return head == null ? ElementalPart.NONE : ElementalPart.FIRE_SHOT; }
    @Override public ElementalPart material(CoreAbility cast, Location point) { return ElementalPart.FLAME; }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return collides(false, reaction);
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
