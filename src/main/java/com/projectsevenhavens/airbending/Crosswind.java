package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.ChatUtil;

/** A stationary current. It owns no terrain and does not participate in gust or ability collisions. */
public final class Crosswind extends AirAbility {
    private static final String CONFIG = "Abilities.Air.Crosswind.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double reach;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute("Length") private double maximum;
    @Attribute("Strength") private double strength;
    private double length, activeLength;
    private int duration, slot, deadline;
    private Location start, end;
    private Vector axis;
    private long placedAt;
    private boolean placing;
    private static final int[] GATES = new int[30];
    private static final double[] BOUNDS = new double[4];
    private static final int PLACE = BloodRules.finalcentering_current(GATES, BOUNDS);

    public static void punch(Player player) {
        Crosswind current = getAbility(player, Crosswind.class);
        if (current == null) new Crosswind(player);
        else if (current.selecting()) current.place();
    }

    public static void cancelSelection(Player player) {
        Crosswind current = getAbility(player, Crosswind.class);
        var liveBranch49 = BloodGate.Crosswind_cancelSelection_branch1.observe(current != null);
        if (liveBranch49.probe == 2) liveBranch49 = liveBranch49.observe(current.selecting());
        if (liveBranch49.accept()) current.remove();
    }

    public Crosswind(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_Crosswind_Cooldown));
            duration = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_Crosswind_Duration_Millis, BloodTuning.Limit_Crosswind_Duration_Cap);
            reach = CastChecks.number(CONFIG + "SelectRange", BloodTuning.Limit_Crosswind_SelectRange_Initial, BloodTuning.Limit_Crosswind_SelectRange_Min, BloodTuning.Limit_Crosswind_SelectRange_Max);
            maximum = CastChecks.number(CONFIG + "Length", BloodTuning.Limit_Crosswind_Length_Initial, BloodTuning.Limit_Crosswind_Length_Min, BloodTuning.Limit_Crosswind_Length_Max);
            radius = CastChecks.number(CONFIG + "Radius", BloodTuning.Limit_Crosswind_Radius_Initial, BloodTuning.Limit_Crosswind_Radius_Min, BloodTuning.Limit_Crosswind_Radius_Max);
            strength = CastChecks.number(CONFIG + "Strength", BloodTuning.Limit_Crosswind_Strength_Initial, BloodTuning.Limit_Crosswind_Strength_Min, BloodTuning.Limit_Crosswind_Strength_Max);
            slot = bPlayer.getCurrentSlot() + 1;
            start = AirMovementRoute.aimGust(player, getName(), reach);
            if (!CastChecks.permitted(this, start) || start.getWorld() != player.getWorld()) return;
            deadline = BloodRules.pressure_anchor(start.distanceSquared(GeneralMethods.getBendingEye(player)));
            if (deadline == 0) return;
            start(false);
            if (CastChecks.active(this)) {
                ChatUtil.castStarted(this);
                playAirbendingParticles(start, 8, .14, .14, .14);
            }
        });
    }

    public boolean selecting() {
        var policy = BloodGate.Crosswind_selecting;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> end == null;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean selectionValid() { return selectionStage() >= 0; }

    private int selectionStage() {
        var gate254 = BloodGate.Crosswind_selectionStage_gate1.observe(bPlayer.getCurrentSlot() + 1 != slot);
        if (gate254.probe == 2) gate254 = gate254.observe(CastChecks.maintain(this, true));
        if (gate254.probe == 3) gate254 = gate254.observe(CastChecks.permitted(this, start));
        if (gate254.accept() || start.getWorld() != player.getWorld()) return -1;
        long age = getRunningTicks();
        return BloodRules.pressure_selection(age, deadline, age < deadline ? player.getLocation().distanceSquared(start) : 0, reach);
    }

    private void place() {
        var gate255 = BloodGate.Crosswind_place_gate1.observe(placing);
        if (gate255.probe == 2) gate255 = gate255.observe(selecting());
        if (gate255.accept()) return;
        placing = true;
        try {
            int op = PLACE;
            Vector span = null;
            double size = 0;
            while (op > 0) {
                boolean result = switch (op) {
                    case 1, 4 -> selectionValid();
                    case 2 -> {
                        Location chosen = AirMovementRoute.aimGust(player, getName(), reach);
                        double[] delta = {chosen.getX(), chosen.getY(), chosen.getZ()};
                        size = BloodRules.pressure_span(start.getX(), start.getY(), start.getZ(), maximum, delta);
                        if (size < 0) yield false;
                        span = new Vector(delta[0], delta[1], delta[2]);
                        yield true;
                    }
                    case 3 -> AirMovementRoute.clearGust(this, start, span, BOUNDS[0]);
                    case 5 -> CastChecks.pay(this);
                    default -> throw new IllegalStateException("Unknown placement check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            if (op == -2) { remove(); return; }
            if (op == -3) { ChatUtil.castProtected(player, this); return; }
            if (op != -1) return;
            length = size;
            end = start.clone().add(span);
            axis = span.normalize();
            placedAt = getRunningTicks();
            bPlayer.addCooldown(this);
            playAirbendingSound(start);
        } finally {
            placing = false;
        }
    }

    private boolean eligible(Entity object) {
        var gate256 = BloodGate.Crosswind_eligible_gate1.observe(PhysicalObjects.loose(object));
        if (gate256.probe == 2) gate256 = gate256.observe(object.getWorld() != start.getWorld());
        if (gate256.accept()) return false;
        Object owner = object instanceof org.bukkit.entity.Projectile missile ? missile.getShooter()
                : object instanceof org.bukkit.entity.TNTPrimed primed ? primed.getSource() : null;
        return !(owner instanceof Player actor) || actor == player || AirWallImpact.allowed(this, actor);
    }

    private boolean inside(Entity object) {
        if (!eligible(object)) return false;
        double length = activeLength;
        Vector center = object.getBoundingBox().getCenter();
        Vector delta = center.clone().subtract(start.toVector());
        boolean projectile = object instanceof org.bukkit.entity.Projectile;
        Vector v = projectile ? object.getVelocity() : new Vector();
        double[] contact = {delta.getX(), delta.getY(), delta.getZ(), 0, 0};
        if (!BloodRules.wind_crosswind(axis.getX(), axis.getY(), axis.getZ(), length, radius,
                projectile, v.getX(), v.getY(), v.getZ(), contact)) return false;
        var gate257 = BloodGate.Crosswind_inside_gate1.observe(contact[4] >= 0);
        if (gate257.probe == 2) gate257 = gate257.observe(AirMovementRoute.clearGust(this, center.toLocation(start.getWorld()), v.multiply(contact[4]), BOUNDS[1]));
        if (gate257.accept()) return false;
        Vector lateral = new Vector(contact[0], contact[1], contact[2]);
        Location near = start.clone().add(axis.clone().multiply(contact[3]));
        var decision155 = BloodGate.Crosswind_inside_decision1.observe(CastChecks.permitted(this, object.getLocation()));
        if (decision155.probe == 2) decision155 = decision155.observe(AirMovementRoute.clearGust(this, near, lateral, BOUNDS[1]));
        return decision155.accept();
    }

    private void carry(Entity object) {
        if (!inside(object)) return;
        Vector current = object.getVelocity();
        double[] boosted = {current.getX(), current.getY(), current.getZ()};
        if (!BloodRules.wind_carry(axis.getX(), axis.getY(), axis.getZ(), strength, boosted)) return;
        Vector push = new Vector(boosted[0], boosted[1], boosted[2]);
        // Item origins often sit on the floor. Trace the center, leaving collisions and drag to the game.
        Location before = object.getLocation();
        GeneralMethods.trySetVelocity(this, object, push, (affected, actual) -> {
            int op = 6;
            while (op > 0) {
                boolean result = switch (op) {
                    case 6 -> affected == object;
                    case 7 -> CastChecks.active(this);
                    case 8 -> actual.lengthSquared() <= BOUNDS[2];
                    case 9 -> inside(object);
                    case 10 -> object.getWorld() == before.getWorld() && object.getLocation().distanceSquared(before) < BOUNDS[3];
                    case 11 -> AirMovementRoute.permitsImpulse(this, object, actual);
                    case 12 -> AirMovementRoute.clearGust(this, object.getBoundingBox().getCenter().toLocation(start.getWorld()), actual, BOUNDS[1]);
                    case 13 -> isRemoved();
                    case 14 -> PhysicalObjects.loose(object);
                    default -> throw new IllegalStateException("Unknown air contact check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            return op == -1;
        });
    }

    @Override public void progress() {
        if (selecting()) {
            int stage = selectionStage();
            if (stage < 0) remove();
            else if (stage > 0) playAirbendingParticles(start, 3, .11, .11, .11);
            return;
        }
        if (axis == null) return;
        double[] motion = new double[3];
        long tick = BloodRules.pressure_current_clock(getRunningTicks(), placedAt, duration, axis.getX(), axis.getY(), axis.getZ(), length, motion);
        var gate258 = BloodGate.Crosswind_progress_gate1.observe(tick < 0);
        if (gate258.probe == 2) gate258 = gate258.observe(CastChecks.maintain(this, false));
        if (gate258.probe == 3) gate258 = gate258.observe(CastChecks.permitted(this, start));
        if (gate258.probe == 4) gate258 = gate258.observe(AirMovementRoute.clearGust(this, start, new Vector(motion[0], motion[1], motion[2]), BOUNDS[0]));
        if (gate258.accept()) { remove(); return; }
        double[] frame = new double[26];
        int end = BloodRules.pressure_current(tick, radius, length, axis.getX(), axis.getY(), axis.getZ(), frame);
        radius = frame[0];
        activeLength = frame[1];
        if (end == 0) return;
        Location tip = start.clone().add(frame[20], frame[21], frame[22]);
        if (frame[23] != 0) playAirbendingParticles(tip, 2, .08, .08, .08);
        BoundingBox bounds = BoundingBox.of(start, tip).expand(radius);
        BoundingBox sweep = bounds.clone().expand(frame[24]);
        int budget = (int) frame[25];
        for (Entity entity : start.getWorld().getNearbyEntities(sweep, object ->
                (object instanceof org.bukkit.entity.Projectile || bounds.overlaps(object.getBoundingBox()))
                        && PhysicalObjects.loose(object))) {
            var liveBranch50 = BloodGate.Crosswind_progress_branch1.observe(isRemoved());
            if (liveBranch50.probe == 2) liveBranch50 = liveBranch50.observe(--budget < 0);
            if (liveBranch50.accept()) break;
            carry(entity);
        }
        if (isRemoved()) return;
        for (int i = 4; i < end; i++) {
            Location pulse = start.clone().add(axis.clone().multiply(frame[i]));
            playAirbendingParticles(pulse, 2, frame[2], frame[2], frame[2]);
        }
        if (frame[3] != 0) playAirbendingSound(tip);
    }

    public Location getEnd() { return end == null ? null : end.clone(); }
    @Override public String getName() { return "Crosswind"; }
    @Override public Location getLocation() { return start == null ? null : start.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Crosswind.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Crosswind.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Crosswind.isHarmlessAbility; }
}
