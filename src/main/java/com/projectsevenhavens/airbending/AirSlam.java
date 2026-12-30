package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.Set;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.airbending.combo.WindCombos;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** Lift once, steer the airborne target for eight ticks, then observe its native flight. */
public final class AirSlam extends AirAbility implements ComboAbility {
    private LivingEntity target;
    private RaiseEarth pillar;
    private Block impact;
    private Location face;
    private Location previous;
    private EffectTravel.Flight gust;
    private long lifted;
    private boolean collided;
    private final double[] limits = new double[8];
    @Attribute(Attribute.RANGE) private double range;
    @Attribute("Power") private double power;
    @Attribute("CollisionDamage") private double collisionDamage;
    @Attribute("CollisionSelfDamage") private double selfDamage;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private AirWallImpact wall;

    public AirSlam(Player player) {
        super(player);
        WindCombos.open(this, this::lift);
    }

    private void lift() {
        if (hasAbility(player, AirSlam.class)) return;
        Location eye = GeneralMethods.getBendingEye(player);
        range = Wilds.number(this, "range", BloodTuning.Wilds_AirSlam_Range);
        power = Wilds.number(this, "power", BloodTuning.Wilds_AirSlam_Power);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_AirSlam_Cooldown);
        collisionDamage = Wilds.number(this, "collision-damage", BloodTuning.Wilds_AirSlam_CollisionDamage);
        selfDamage = Wilds.number(this, "collision-self-damage", BloodTuning.Wilds_AirSlam_CollisionSelfDamage);
        double tolerance = Wilds.number(this, "collision-tolerance", BloodTuning.Wilds_AirSlam_CollisionTolerance);
        var decision129 = BloodGate.AirSlam_lift_decision1.observe(BloodRules.finalduration_lift(power, range, tolerance, limits));
        if (decision129.probe == 2) decision129 = decision129.observe(CastChecks.permitted(this, eye));
        if (decision129.accept()) return;
        start(false);
        if (!CastChecks.active(this)) return;
        Vector look = eye.getDirection();
        double[] direction = {look.getX(), look.getY(), look.getZ()};
        range = BloodRules.finalduration_slam_ray(range, direction);
        Location end = eye.clone().add(direction[0], direction[1], direction[2]);
        for (var entity : ProjectileContact.between(this, eye, end, limits[1])) {
            if (entity instanceof LivingEntity living) {
                var liveBranch36 = BloodGate.AirSlam_lift_branch1.observe(GustContact.movable(this, living));
                if (liveBranch36.probe == 2) liveBranch36 = liveBranch36.observe(GustContact.exposed(this, eye, living));
                if (liveBranch36.accept()) {
                target = living;
                break;
            }
            }
        }
        var gate193 = BloodGate.AirSlam_lift_gate1.observe(target == null);
        if (gate193.probe == 2) gate193 = gate193.observe(aimAtPillar(eye));
        if (gate193.accept()) { remove(); return; }
        gust = new EffectTravel.Flight(eye, limits[2]);
        previous = eye;
    }

    // Let the same travelling gust strike a partner's raised block without requiring a mob.
    private boolean aimAtPillar(Location eye) {
        if (TeamLinks.partner(player.getUniqueId()) == null) return false;
        Block cell = BlockSource.aimed(player, range);
        RaiseEarth column = cell == null ? null : TeamContact.slamColumn(player, cell);
        var gate194 = BloodGate.AirSlam_aimAtPillar_gate1.observe(column == null);
        if (gate194.probe == 2) gate194 = gate194.observe(TeamLinks.linked(player, column.getPlayer()));
        if (gate194.accept()) return false;
        var hit = cell.rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER);
        if (hit == null) return false;
        Vector hitPoint = hit.getHitPosition();
        Vector look = eye.getDirection();
        double[] xyz = {hitPoint.getX(), hitPoint.getY(), hitPoint.getZ()};
        if (!BloodRules.draft_pillar(eye.getX(), eye.getY(), eye.getZ(),
                look.getX(), look.getY(), look.getZ(), xyz)) return false;
        pillar = column;
        impact = cell;
        face = new Location(eye.getWorld(), xyz[0], xyz[1], xyz[2]);
        return true;
    }

    private void strikePillar() {
        var gate195 = BloodGate.AirSlam_strikePillar_gate1.observe(CastChecks.maintain(this, false));
        if (gate195.probe == 2) gate195 = gate195.observe(TeamLinks.linked(player, pillar.getPlayer()));
        if (gate195.probe == 3) gate195 = gate195.observe(pillar.liveRaisedCell(impact));
        if (gate195.probe == 4) gate195 = gate195.observe(gust.advance(this, face));
        if (gate195.probe == 5) gate195 = gate195.observe(GustContact.clear(this, previous, gust.head(), 0));
        if (gate195.accept()) {
            remove();
            return;
        }
        previous = gust.head();
        GustContact.cloud(previous, 4, .095);
        if (!gust.arrived()) return;
        Location center = impact.getLocation().add(.5, .5, .5);
        var gate196 = BloodGate.AirSlam_strikePillar_gate2.observe(CastChecks.permitted(this, center));
        if (gate196.probe == 2) gate196 = gate196.observe(TeamContact.awaitingSlam(player, center));
        if (gate196.probe == 3) gate196 = gate196.observe(WindCombos.commit(this));
        if (gate196.accept()) {
            bPlayer.addCooldown(this);
            TeamContact.sample(this, center);
        }
        remove();
    }

    private void catchTarget() {
        Location eye = GeneralMethods.getBendingEye(player);
        Location center = GustContact.center(target);
        double[] impulse = new double[2];
        long tick = getRunningTicks();
        var liveBranch37 = BloodGate.AirSlam_catchTarget_branch1.observe(BloodRules.draft_catch(tick, range, tick > (long) limits[7] ? 0 : eye.distanceSquared(center), impulse));
        if (liveBranch37.probe == 2) liveBranch37 = liveBranch37.observe(GustContact.exposed(this, eye, target));
        if (liveBranch37.probe == 3) liveBranch37 = liveBranch37.observe(gust.advance(this, center));
        if (liveBranch37.probe == 4) liveBranch37 = liveBranch37.observe(GustContact.clear(this, previous, gust.head(), limits[3]));
        if (liveBranch37.accept()) { remove(); return; }
        previous = gust.head();
        GustContact.cloud(previous, 4, .095);
        if (!gust.arrived()) return;
        gust = null;
        lifted = getRunningTicks();
        // The velocity hook may veto the lift or move its subject. Neither case spends stamina.
        if (!CastChecks.active(this) || !GeneralMethods.tryLiftGroup(this, Set.of(target), new Vector(0, impulse[0], 0),
                (entity, lift) -> entity == target && CastChecks.active(this) && GustContact.movable(this, target)
                        && previous.getWorld() == target.getWorld() && GustContact.center(target).distanceSquared(previous) < limits[4]
                        && GustContact.exposed(this, eye, target) && AirMovementRoute.permitsImpulse(this, target, lift)
                        && CastChecks.canMove(this, target, new Vector(0, impulse[1], 0)),
                () -> WindCombos.commit(this))) {
            remove();
            return;
        }
        bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        int phase = BloodRules.draft_slam(getRunningTicks(), lifted, pillar != null);
        if (phase == -2) { strikePillar(); return; }
        var gate197 = BloodGate.AirSlam_progress_gate1.observe(phase < 0);
        if (gate197.probe == 2) gate197 = gate197.observe(CastChecks.maintain(this, false));
        if (gate197.probe == 3) gate197 = gate197.observe(GustContact.movable(this, target));
        if (gate197.probe == 4) gate197 = gate197.observe(!previous.isWorldLoaded()
                || previous.getWorld() != target.getWorld() || player.getWorld() != target.getWorld());
        if (gate197.probe == 5) gate197 = gate197.observe(target.getLocation().distanceSquared(player.getLocation()) > limits[5]);
        if (gate197.accept()) {
            remove();
            return;
        }
        if (gust != null) { catchTarget(); return; }
        Location center = GustContact.center(target);
        var gate198 = BloodGate.AirSlam_progress_gate2.observe(previous.distanceSquared(center) > limits[6]);
        if (gate198.probe == 2) gate198 = gate198.observe(GustContact.clear(this, previous, center, limits[3]));
        if (gate198.accept()) {
            remove();
            return;
        }
        if ((phase & 1) != 0) {
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            double[] motion = {aim.getX(), aim.getY(), aim.getZ()};
            boolean observe = BloodRules.draft_throw(phase, power, motion);
            Vector force = new Vector(motion[0], motion[1], motion[2]);
            if (!WindImpulse.push(this, target, force, () -> CastChecks.maintain(this, false), () -> true)) {
                remove();
                return;
            }
            target.setFallDistance(0);
            if (observe) wall = AirWallImpact.observe(this, target, target.getVelocity(), 0);
        }
        if ((phase & 4) != 0) {
            Location at = target.getLocation();
            var gate199 = BloodGate.AirSlam_progress_gate3.observe(reactAt(at, target.getVelocity()));
            if (gate199.probe == 2) gate199 = gate199.observe(isRemoved());
            if (gate199.accept()) { remove(); return; }
            GustContact.cloud(at, 10, .12);
        }
        var decision130 = BloodGate.AirSlam_progress_decision1.observe((phase & 8) != 0);
        if (decision130.probe == 2) decision130 = decision130.observe(collided);
        if (decision130.probe == 3) decision130 = decision130.observe(Wilds.flag(this, "mob-collisions", BloodTuning.Wilds_AirSlam_MobCollisions));
        if (decision130.probe == 4) decision130 = decision130.observe(target.isOnGround());
        boolean flight = decision130.accept();
        if (flight) checkCollision(center);
        previous = center;
        var liveBranch38 = BloodGate.AirSlam_progress_branch1.observe(wall != null);
        if (liveBranch38.probe == 2) liveBranch38 = liveBranch38.observe(wall.advance());
        if (liveBranch38.accept()) wall = null;
        if (BloodRules.draft_slam_end(phase, wall != null, flight, collided)) remove();
    }

    private record Contact(LivingEntity other, BoundingBox bounds, double distanceSquared) {
        /** The nearest point on the bystander's body when the thrown center first enters. */
        Location point(Location from, Location to) {
            double[] hit = {from.getX(), from.getY(), from.getZ(),
                    bounds.getMinX(), bounds.getMinY(), bounds.getMinZ(),
                    bounds.getMaxX(), bounds.getMaxY(), bounds.getMaxZ()};
            BloodRules.wind_slam(distanceSquared, to.getX(), to.getY(), to.getZ(), hit);
            return new Location(from.getWorld(), hit[0], hit[1], hit[2]);
        }
    }

    /** Sweep the thrown body's center against boxes expanded by its half-size on each axis. */
    private void checkCollision(Location center) {
        BoundingBox body = target.getBoundingBox();
        double[] span = new double[3];
        BloodRules.draft_search(body.getWidthX(), body.getHeight(), body.getWidthZ(), limits[0], span);
        BoundingBox search = BoundingBox.of(previous, center).expand(span[0], span[1], span[2]);
        var nearby = center.getWorld().getNearbyEntities(search, GeneralMethods.getContactFilter(this));
        var bodies = new ArrayList<LivingEntity>();
        var bounds = new ArrayList<BoundingBox>();
        for (var entity : nearby) {
            if (!(entity instanceof LivingEntity other) || other == target) continue;
            bodies.add(other);
            bounds.add(other.getBoundingBox());
        }
        if (bodies.isEmpty() || center.getWorld() != previous.getWorld()) return;
        double[] rows = new double[bodies.size()*7];
        int[] order = new int[bodies.size()*2];
        for (int i = 0; i < bodies.size(); i++) {
            BoundingBox box = bounds.get(i);
            int k = i*7;
            rows[k] = box.getMinX(); rows[k+1] = box.getMinY(); rows[k+2] = box.getMinZ();
            rows[k+3] = box.getMaxX(); rows[k+4] = box.getMaxY(); rows[k+5] = box.getMaxZ();
            rows[k+6] = bodies.get(i).getEntityId();
        }
        int hits = BloodRules.draft_sweep(previous.getX(), previous.getY(), previous.getZ(),
                center.getX(), center.getY(), center.getZ(), span, Double.POSITIVE_INFINITY, rows, order);
        // Recheck the observed geometry after any earlier candidate's veto.
        for (int i = 0; i < hits; i++) {
            int k = order[i];
            Contact contact = new Contact(bodies.get(k), bounds.get(k), rows[7*k]);
            var gate200 = BloodGate.AirSlam_checkCollision_gate1.observe(isRemoved());
            if (gate200.probe == 2) gate200 = gate200.observe(target.isOnGround());
            if (gate200.probe == 3) gate200 = gate200.observe(GustContact.movable(this, target));
            if (gate200.probe == 4) gate200 = gate200.observe(target.getWorld() != center.getWorld());
            if (gate200.probe == 5) gate200 = gate200.observe(target.getBoundingBox().equals(body));
            if (gate200.accept()) return;
            LivingEntity other = contact.other();
            var gate201 = BloodGate.AirSlam_checkCollision_gate2.observe(contact.bounds().equals(other.getBoundingBox()));
            if (gate201.probe == 2) gate201 = gate201.observe(GustContact.movable(this, other));
            if (gate201.probe == 3) gate201 = gate201.observe(GustContact.exposed(this, center, other));
            if (gate201.accept()) continue;
            Location point = contact.point(previous, center);
            if (!CastChecks.permitted(this, point)) continue;
            Vector motion = target.getVelocity();
            Vector contactPoint = other.getLocation().toVector();
            Vector thrown = target.getLocation().toVector();
            double[] v = {motion.getX(), motion.getY(), motion.getZ(), 0, 0, 0, 0};
            int impactMode = BloodRules.finalduration_impact(collisionDamage,
                    contactPoint.getX(), contactPoint.getY(), contactPoint.getZ(),
                    thrown.getX(), thrown.getY(), thrown.getZ(), v);
            var gate202 = BloodGate.AirSlam_checkCollision_gate3.observe(impactMode > 0);
            if (gate202.probe == 2) gate202 = gate202.observe(DamageHandler.damageEntityConfirmed(other, v[6], this));
            if (gate202.accept()) continue;
            if (isRemoved()) return;
            boolean pushed = GustContact.push(this, other, new Vector(v[3], v[4], v[5]), () -> true);
            var gate203 = BloodGate.AirSlam_checkCollision_gate4.observe(impactMode == 0);
            if (gate203.probe == 2) gate203 = gate203.observe(pushed);
            if (gate203.accept()) continue;
            collided = true;
            if (isRemoved()) return;
            GustContact.cloud(point, 10, .16);
            var gate204 = BloodGate.AirSlam_checkCollision_gate5.observe(GustContact.movable(this, target));
            if (gate204.probe == 2) gate204 = gate204.observe(isRemoved());
            if (gate204.accept()) return;
            var decision131 = BloodGate.AirSlam_checkCollision_decision1.observe(BloodRules.finalduration_recoil(selfDamage, v));
            if (decision131.probe == 2) decision131 = decision131.observe(DamageHandler.damageEntityConfirmed(target, v[6], this));
            if (decision131.accept()) {
                GustContact.push(this, target, new Vector(v[0], v[1], v[2]), () -> true);
            }
            return;
        }
    }

    @Override public void remove() {
        if (wall != null) {
            wall.finish();
            wall = null;
        }
        super.remove();
    }

    @Override public Object createNewComboInstance(Player player) { return new AirSlam(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "AirSlam"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_AirSlam_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.AirSlam.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.AirSlam.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.AirSlam.isCollidable; }
    @Override public Location getLocation() { return previous; }
    @Override public ElementalPart elementAt(Location at) { return ElementalPart.WIND; }
}
