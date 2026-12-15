package com.projectsevenhavens.airbending.combo;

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
                if (!prior.isRemoved() && prior.getRunningTicks() <= prior.duration) return;
            }
            if (hasAbility(player, FlightMultiAbility.class) && !Wilds.flag(this, "augment-parent", true)) return;
            duration = Wilds.ticks(this, "duration", 20);
            speed = Wilds.number(this, "launch-speed", 4.25);
            // Preserve the shared PSH self-movement safety limit for large overrides.
            limit = Math.clamp(Wilds.number(this, "self-velocity-limit", 12), 0, 5);
            radius = Math.clamp(Wilds.number(this, "radius", 2.5), 0, 8);
            drag = Math.clamp(Wilds.number(this, "drag", 1.5), 0, 12);
            cooldown = Wilds.cooldown(this, 4000);
            start(false);
            if (!CastChecks.active(this)) return;
            duration = Math.clamp(duration, 1, 1200);
            Location origin = player.getLocation();
            Vector launch = GeneralMethods.getBendingEye(player).getDirection().multiply(Math.clamp(speed, 0, 12));
            launch.setY(launch.getY() + .2);
            if (launch.lengthSquared() > limit * limit) launch.normalize().multiply(limit);
            if (!canLaunch(origin, launch) || !GeneralMethods.tryDirectMotion(this, player, launch,
                    (body, adjusted) -> body == player && canLaunch(origin, adjusted) && WindCombos.commit(this))) {
                remove();
                return;
            }
            launched = true;
            bPlayer.addCooldown(this);
            // The first impulse can travel farther than the wake radius within one tick.
            if (world == player.getWorld() && CastChecks.maintain(this, false)) wake();
        });
    }

    private boolean canLaunch(Location origin, Vector velocity) {
        return world == player.getWorld() && origin.distanceSquared(player.getLocation()) < .000001
                && velocity.lengthSquared() > .000001 && velocity.lengthSquared() <= limit * limit + .000001
                && CastChecks.canMove(this, player, velocity)
                && (player.getPassengers().isEmpty() || hasAbility(player, FlightMultiAbility.class)
                && FlightMultiAbility.permitsLevitationMove(player, origin, origin.clone().add(velocity)));
    }

    public static boolean launching(Player player) {
        for (SwiftStream cast : getAbilities(player, SwiftStream.class)) {
            if (cast.launched && !cast.isRemoved() && cast.getRunningTicks() == 0) return true;
        }
        return false;
    }

    @Override public void progress() {
        if (world != player.getWorld() || !CastChecks.maintain(this, false)) { remove(); return; }
        for (AirWallImpact impact : List.copyOf(impacts)) {
            if (!impact.advance()) impacts.remove(impact);
            if (isRemoved()) return;
        }
        if (getRunningTicks() > duration) {
            if (impacts.isEmpty()) remove();
            return;
        }
        if (getRunningTicks() > 0) wake();
    }

    private void wake() {
        Location at = player.getLocation();
        Vector motion = player.getVelocity();
        Vector wake = new Vector(motion.getX() * drag, motion.getY() + .15, motion.getZ() * drag);
        if (!Double.isFinite(wake.lengthSquared()) || wake.lengthSquared() > 64 * 64
                || reactAt(at, ElementalPart.WIND, motion)) { remove(); return; }
        world.spawnParticle(Particle.CLOUD, at, 4, .15, .12, .15, 0);
        if (radius <= 0 || swept.size() >= 128) return;

        int seen = 0;
        for (var body : ProjectileContact.between(this, at, at, radius)) {
            if (++seen > 128 || swept.size() >= 128 || isRemoved()) break;
            if (!(body instanceof LivingEntity target) || target == player || swept.contains(target.getUniqueId())) continue;
            if (!WindImpulse.push(this, target, wake.clone(),
                    () -> CastChecks.maintain(this, false) && world == player.getWorld()
                            && ProjectileContact.touches(at, at, radius, target.getBoundingBox()), () -> true)) continue;
            swept.add(target.getUniqueId());
            world.spawnParticle(Particle.CLOUD, target.getBoundingBox().getCenter().toLocation(world),
                    4, .16, .25, .16, .025);
            AirWallImpact impact = AirWallImpact.observe(this, target, target.getVelocity(), 4);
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

    @Override public boolean consumesSustainedStamina() { return launched && getRunningTicks() <= duration; }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public Object createNewComboInstance(Player player) { return new SwiftStream(player); }
    @Override public String getName() { return "SwiftStream"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 4000); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
