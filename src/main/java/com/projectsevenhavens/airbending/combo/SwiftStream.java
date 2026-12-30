package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FlightAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.airbending.WindImpulse;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A single launch, then a short moving wake. Flight is optional and retains its current mode. */
public final class SwiftStream extends FlightAbility implements ComboAbility {
    private final Set<UUID> swept = new HashSet<>();
    private final List<AirWallImpact> impacts = new ArrayList<>();
    private World world;
    private double drag, radius, limit;
    private boolean launched;
    @Attribute("LaunchSpeed") private double speed;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public SwiftStream(Player player) {
        super(player);
        WindCombos.open(this, () -> {
            world = player.getWorld();
            for (SwiftStream prior : getAbilities(player, SwiftStream.class)) {
                if (BloodRules.vortexes_wake_owner(prior.isRemoved(), prior.launched,
                        prior.getRunningTicks(), prior.duration, 0)) return;
            }
            var decision231 = BloodGate.SwiftStream_SwiftStream_decision1.observe(hasAbility(player, FlightMultiAbility.class));
            if (decision231.probe == 2) decision231 = decision231.observe(Wilds.flag(this, "augment-parent", BloodTuning.Wilds_SwiftStream_AugmentParent));
            if (decision231.accept()) return;
            duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_SwiftStream_Duration);
            speed = Wilds.number(this, "launch-speed", BloodTuning.Wilds_SwiftStream_LaunchSpeed);
            // Preserve the shared PSH self-movement safety limit for large overrides.
            double[] bounds = {Wilds.number(this, "self-velocity-limit", BloodTuning.Wilds_SwiftStream_SelfVelocityLimit), Wilds.number(this, "radius", BloodTuning.Wilds_SwiftStream_Radius),
                    Wilds.number(this, "drag", BloodTuning.Wilds_SwiftStream_Drag)};
            limit = BloodRules.currents_wake_bounds(bounds);
            radius = bounds[1];
            drag = bounds[2];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_SwiftStream_Cooldown);
            start(false);
            if (!CastChecks.active(this)) return;
            duration = BloodRules.currents_duration(duration, false);
            Location origin = player.getLocation();
            Vector look = GeneralMethods.getBendingEye(player).getDirection();
            double[] shot = {look.getX(), look.getY(), look.getZ()};
            BloodRules.wind_launch(speed, limit, shot);
            Vector launch = new Vector(shot[0], shot[1], shot[2]);
            if (!canLaunch(origin, launch) || !GeneralMethods.tryDirectMotion(this, player, launch,
                    (body, adjusted) -> body == player && canLaunch(origin, adjusted) && WindCombos.commit(this))) {
                remove();
                return;
            }
            launched = true;
            bPlayer.addCooldown(this);
            // The first impulse can travel farther than the wake radius within one tick.
            advanceWake(true);
        });
    }

    private boolean canLaunch(Location origin, Vector velocity) {
        var decision232 = BloodGate.SwiftStream_canLaunch_decision1.observe(world == player.getWorld());
        if (decision232.probe == 2) decision232 = decision232.observe(BloodRules.currents_launch(origin.distanceSquared(player.getLocation()), velocity.lengthSquared(), limit));
        if (decision232.probe == 3) decision232 = decision232.observe(CastChecks.canMove(this, player, velocity));
        if (decision232.probe == 4) decision232 = decision232.observe(player.getPassengers().isEmpty());
        if (decision232.probe == 5) decision232 = decision232.observe(hasAbility(player, FlightMultiAbility.class));
        if (decision232.probe == 6) decision232 = decision232.observe(FlightMultiAbility.permitsLevitationMove(player, origin, origin.clone().add(velocity)));
        return decision232.accept();
    }

    public static boolean launching(Player player) {
        for (SwiftStream cast : getAbilities(player, SwiftStream.class)) {
            if (BloodRules.vortexes_wake_owner(cast.isRemoved(), cast.launched,
                    cast.getRunningTicks(), cast.duration, 1)) return true;
        }
        return false;
    }

    @Override public void progress() {
        advanceWake(false);
    }

    private void advanceWake(boolean initial) {
        var decision233 = BloodGate.SwiftStream_advanceWake_decision1.observe(world == player.getWorld());
        if (decision233.probe == 2) decision233 = decision233.observe(CastChecks.maintain(this, false));
        boolean active = decision233.accept();
        var gate334 = BloodGate.SwiftStream_advanceWake_gate1.observe(initial);
        if (gate334.probe == 2) gate334 = gate334.observe(active);
        if (gate334.accept()) {
            for (AirWallImpact impact : List.copyOf(impacts)) {
                if (!impact.advance()) impacts.remove(impact);
                if (isRemoved()) return;
            }
        }
        int phase = BloodRules.vortexes_wake_tick(initial, active,
                active && !initial ? getRunningTicks() : 0, duration, impacts.isEmpty());
        if (phase < 0) remove();
        else if (phase > 0) wake();
    }

    private void wake() {
        Location at = player.getLocation();
        Vector motion = player.getVelocity();
        double[] trail = {motion.getX(), motion.getY(), motion.getZ()};
        var decision234 = BloodGate.SwiftStream_wake_decision1.observe(BloodRules.wind_wake(drag, trail));
        if (decision234.probe == 2) decision234 = decision234.observe(reactAt(at, ElementalPart.WIND, motion));
        if (decision234.accept()) { remove(); return; }
        Vector wake = new Vector(trail[0], trail[1], trail[2]);
        world.spawnParticle(Particle.CLOUD, at, 4, .15, .12, .15, 0);
        int[] limits = new int[3];
        if (!BloodRules.vortexes_wake_query(radius, swept.size(), limits)) return;

        int seen = 0;
        for (var body : ProjectileContact.between(this, at, at, radius)) {
            var liveBranch46 = BloodGate.SwiftStream_wake_branch1.observe(++seen > limits[0]);
            if (liveBranch46.probe == 2) liveBranch46 = liveBranch46.observe(swept.size() >= limits[1]);
            if (liveBranch46.probe == 3) liveBranch46 = liveBranch46.observe(isRemoved());
            if (liveBranch46.accept()) break;
            if (!(body instanceof LivingEntity target)) continue;
            var liveBranch47 = BloodGate.SwiftStream_wake_branch2.observe(target == player);
            if (liveBranch47.probe == 2) liveBranch47 = liveBranch47.observe(swept.contains(target.getUniqueId()));
            if (liveBranch47.accept()) continue;
            if (!WindImpulse.push(this, target, wake.clone(),
                    () -> CastChecks.maintain(this, false) && world == player.getWorld()
                            && ProjectileContact.touches(at, at, radius, target.getBoundingBox()), () -> true)) continue;
            swept.add(target.getUniqueId());
            world.spawnParticle(Particle.CLOUD, target.getBoundingBox().getCenter().toLocation(world),
                    4, .16, .25, .16, .025);
            AirWallImpact impact = AirWallImpact.observe(this, target, target.getVelocity(), limits[2]);
            if (impact != null) impacts.add(impact);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        impacts.forEach(AirWallImpact::finish);
        impacts.clear();
        swept.clear();
    }

    @Override public boolean consumesSustainedStamina() { return BloodRules.vortexes_wake_owner(false, launched, getRunningTicks(), duration, 2); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public Object createNewComboInstance(Player player) { return new SwiftStream(player); }
    @Override public String getName() { return "SwiftStream"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_SwiftStream_Cooldown); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.SwiftStream.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SwiftStream.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SwiftStream.isHarmlessAbility; }
}
