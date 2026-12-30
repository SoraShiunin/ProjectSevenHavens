package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.airbending.combo.WindCombos;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A separate accelerating gust follows each opponent initially in the forward cone. */
public final class AirSpin extends AirAbility implements ComboAbility {
    private static final double WIDTH = BloodTuning.Constant_AirSpin_WIDTH;
    private static final double[] TRIG = new double[25*3];
    static {
        for (int i = 0; i <= 24; i++) {
            double phase = i * Math.PI / 24;
            TRIG[3*i] = Math.sin(phase);
            TRIG[3*i+1] = Math.cos(phase*5);
            TRIG[3*i+2] = Math.sin(phase*5);
        }
    }
    private final List<Gust> gusts = new ArrayList<>();
    private Location origin;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private int duration;
    private final double[] cone = new double[6];

    public AirSpin(Player player) {
        super(player);
        WindCombos.open(this, this::launch);
    }

    private void launch() {
        if (hasAbility(player, AirSpin.class)) return;
        range = Wilds.number(this, "range", BloodTuning.Wilds_AirSpin_Range);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_AirSpin_Cooldown);
        duration = BloodRules.finalduration_spin(Wilds.ticks(this, "duration", BloodTuning.Wilds_AirSpin_Duration), range, cone);
        Location feet = GeneralMethods.getBendingPosition(player);
        origin = feet.clone().add(0, cone[0], 0);
        var gate205 = BloodGate.AirSpin_launch_gate1.observe(duration == 0);
        if (gate205.probe == 2) gate205 = gate205.observe(CastChecks.permitted(this, origin));
        if (gate205.accept()) return;
        start(false);
        if (!CastChecks.active(this)) return;
        range = BloodRules.finalduration_chase(range, true, cone);
        Vector aim = feet.getDirection();
        for (var entity : feet.getWorld().getNearbyEntities(feet, range, range, range)) {
            if (!(entity instanceof LivingEntity living) || living == player) continue;
            Vector offset = living.getLocation().toVector().subtract(feet.toVector());
            var decision132 = BloodGate.AirSpin_launch_decision1.observe(BloodRules.sky_cone(true, offset.getX(), offset.getY(), offset.getZ(), aim.getX(), aim.getY(), aim.getZ()));
            if (decision132.probe == 2) decision132 = decision132.observe(valid(living));
            if (decision132.accept()) continue;
            gusts.add(new Gust(living));
            if (!BloodTuning.Quota_AirSpin_gusts.admit(gusts.size())) break;
        }
        var gate206 = BloodGate.AirSpin_launch_gate2.observe(gusts.isEmpty());
        if (gate206.probe == 2) gate206 = gate206.observe(WindCombos.commit(this));
        if (gate206.accept()) { remove(); return; }
        bPlayer.addCooldown(this);
        var gate207 = BloodGate.AirSpin_launch_gate3.observe(isRemoved());
        if (gate207.probe == 2) gate207 = gate207.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
        if (gate207.accept()) {
            feet.getWorld().playSound(feet, Sound.ENTITY_CREEPER_HURT, 1, 2);
        }
    }

    private double chaseReachSquared() {
        if (range != cone[5]) BloodRules.finalduration_chase(range, false, cone);
        return cone[4];
    }

    private boolean valid(LivingEntity target) {
        var policy = BloodGate.AirSpin_valid;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> GustContact.movable(this, target);
                case 2 -> target.getWorld() == origin.getWorld();
                case 3 -> target.getLocation().distanceSquared(origin) <= chaseReachSquared();
                case 4 -> GustContact.clear(this, origin, GustContact.center(target), cone[1]);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static final int[] GATES = new int[30];
    private static final int ADVANCE = BloodRules.vaporair_spin(GATES);

    @Override public void progress() {
        int op = BloodRules.vaporair_steps(getRunningTicks(), duration, ADVANCE);
        resolveGusts(op, null, null);
    }

    // Snapshot only after maintenance or collision checks. A push or
    // teleport listener may remove another member during traversal.
    private void resolveGusts(int op, Collision collision, Location hit) {
        java.util.Iterator<Gust> snapshot = null;
        Gust gust = null;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> CastChecks.maintain(this, false);
                case 2, 11 -> {
                    if (snapshot == null) snapshot = List.copyOf(gusts).iterator();
                    if (!snapshot.hasNext()) yield false;
                    gust = snapshot.next();
                    yield true;
                }
                case 3 -> isRemoved();
                case 4 -> gusts.contains(gust);
                case 5 -> gust.advance();
                case 6, 14 -> gusts.remove(gust);
                case 7 -> gusts.isEmpty();
                case 8 -> collision.isRemovingFirst();
                case 9 -> hit != null;
                case 10 -> isCollidable();
                case 12 -> gust.point.getWorld() == hit.getWorld();
                case 13 -> gust.point.distanceSquared(hit) > cone[3];
                default -> throw new IllegalStateException("Unknown gust step");
            };
            op = GATES[op * 2 + (result ? 1 : 0)];
        }
        if (op == -1) remove();
    }

    private final class Gust {
        private final LivingEntity target;
        private Location point = origin;
        private final double[] steering = new double[6];
        private final double[] path = new double[64*3];

        Gust(LivingEntity target) {
            this.target = target;
            Location center = GustContact.center(target);
            BloodRules.draft_heading(center.getX(), center.getY(), center.getZ(),
                    origin.getX(), origin.getY(), origin.getZ(), steering);
        }

        boolean advance() {
            var gate208 = BloodGate.AirSpin_advance_gate1.observe(valid(target));
            if (gate208.probe == 2) gate208 = gate208.observe(point.distanceSquared(origin) > chaseReachSquared());
            if (gate208.accept()) return false;
            Location to = GustContact.center(target);
            int steps = BloodRules.draft_spin(point.getX(), point.getY(), point.getZ(),
                    to.getX(), to.getY(), to.getZ(), steering, path);
            Vector step = new Vector(steering[3], steering[4], steering[5]);
            for (int n = 0; n < steps; n++) {
                Location from = point;
                Location next = point.clone();
                next.setX(path[n*3]); next.setY(path[n*3+1]); next.setZ(path[n*3+2]);
                var gate209 = BloodGate.AirSpin_advance_gate2.observe(GustContact.clear(AirSpin.this, point, next, cone[2]));
                if (gate209.probe == 2) gate209 = gate209.observe(next.getBlock().getType().isAir());
                if (gate209.probe == 3) gate209 = gate209.observe(reactAt(next, step));
                if (gate209.probe == 4) gate209 = gate209.observe(isRemoved());
                if (gate209.accept()) return false;
                point = next;
                var gate210 = BloodGate.AirSpin_advance_gate3.observe(ProjectileContact.touches(from, point, WIDTH, target.getBoundingBox()));
                if (gate210.probe == 2) gate210 = gate210.observe(GustContact.exposed(AirSpin.this, point, target));
                if (gate210.accept()) {
                    reverse(target);
                    return false;
                }
            }
            GustContact.cloud(point, 5, WIDTH / 2);
            return true;
        }
    }

    private void reverse(LivingEntity target) {
        Location before = target.getLocation();
        Vector facing = target.getEyeLocation().getDirection().multiply(-1);
        Location turn = before.clone().setDirection(facing);
        // Spigot requires teleport for a player's camera. Only turn in place and respect both events.
        double[] spiral = new double[TRIG.length];
        if (!GustContact.push(this, target, target.getVelocity().multiply(-1), () -> {
            var gate211 = BloodGate.AirSpin_reverse_gate1.observe(target.teleport(turn, TeleportCause.PLUGIN));
            if (gate211.probe == 2) gate211 = gate211.observe(target.getWorld() != before.getWorld());
            if (gate211.accept()) return false;
            double distance = before.distanceSquared(target.getLocation());
            Vector current = distance < cone[3] ? target.getEyeLocation().getDirection() : facing;
            var decision133 = BloodGate.AirSpin_reverse_decision1.observe(BloodRules.draft_reverse(distance, facing.getX(), facing.getY(), facing.getZ(), current.getX(), current.getY(), current.getZ(), TRIG, spiral));
            if (decision133.probe == 2) decision133 = decision133.observe(GustContact.movable(this, target));
            return decision133.accept();
        })) return;
        for (int i = 0; i < spiral.length; i += 3) {
            Location at = before.clone().add(spiral[i], spiral[i+1], spiral[i+2]);
            if (GustContact.visible(this, before, at)) GustContact.cloud(at, 1, 0);
        }
    }

    @Override public void handleCollision(Collision collision) {
        resolveGusts(8, collision, collision.getLocationFirst());
    }

    @Override public Object createNewComboInstance(Player player) { return new AirSpin(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "AirSpin"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_AirSpin_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.AirSpin.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.AirSpin.isHarmlessAbility; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.AirSpin_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> isRemoved();
                case 3 -> gusts.isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return WIDTH; }
    @Override public Location getLocation() { return isCollidable() ? gusts.getFirst().point : origin; }
    @Override public List<Location> getLocations() { return isCollidable() ? gusts.stream().map(g -> g.point).toList() : List.of(); }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.AIR_SHOT; }
}
