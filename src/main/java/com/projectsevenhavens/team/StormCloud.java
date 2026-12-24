package com.projectsevenhavens.team;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterIntake;

/** The struck water carries its gust or charge upward. Steering begins when it reaches cloud height. */
abstract class StormCloud extends CooperativeMove {
    private Block source;
    private Location origin;
    protected Location cloud;
    private boolean gathered;
    private int age;
    protected final Set<UUID> struck = new HashSet<>();
    private final Set<UUID> attempted = new HashSet<>();

    protected StormCloud(Player player) { super(player); }

    protected abstract ElementalPart charge();
    protected abstract void storm(int age);

    @Override protected final boolean prepare() {
        origin = contact();
        if (!permitted(origin)) return false;
        source = origin.getBlock();
        cloud = origin.clone().add(0, 7, 0);
        return clearLift();
    }

    protected final boolean permitted(Location at) {
        Player other = partner();
        return CastChecks.permitted(this, at) && (other == null || other == player
                || other.getWorld() == at.getWorld() && !RegionProtection.isRegionProtected(other, at, this))
                && !isRemoved();
    }

    private boolean clearLift() {
        if (!permitted(cloud) || AirShield.blocksAttack(this, origin, cloud)) return false;
        for (int i = 0; i <= 8; i++) {
            Location cell = origin.clone().add(0, i, 0);
            if (!permitted(cell)) return false;
            Block block = cell.getBlock();
            TempBlock layer = TempBlock.get(block);
            // The opener can still own visible water until the combo commits. A recent trail
            // may already be air. Neither case authorizes taking water from another layer.
            Material type = block.getType();
            if (layer != null) {
                var owner = layer.getAbility().orElse(null);
                if (!layer.isExposed() || type != Material.WATER || owner != openerCast()) return false;
                type = layer.getState().getType();
            } else if (TempBlock.hasRecoveryRecord(block)) return false;
            if (!type.isAir() && !(i == 0 && type == Material.WATER)) return false;
        }
        return room(cloud);
    }

    @Override protected final boolean activate() {
        Location impact = arrival();
        return permitted(impact) && partner().getEyeLocation().distanceSquared(cloud) <= 24 * 24
                && AirMovementRoute.clear(this, partner(), impact, origin.toVector().subtract(impact.toVector()), .025)
                && !AirShield.blocksAttack(this, impact, origin) && clearLift();
    }

    @Override protected final void advance(int tick) {
        if (!permitted(cloud) || partner().getWorld() != cloud.getWorld()
                || partner().getLocation().distanceSquared(cloud) > 26 * 26) { remove(); return; }
        if (!gathered) {
            if (!lift()) remove();
            return;
        }
        if (!room(cloud)) { remove(); return; }
        attempted.clear();
        storm(++age);
        if (!isRemoved() && tick % 2 == 0) render(tick);
    }

    private boolean lift() {
        Location head = WaterIntake.head(this);
        if (head == null) {
            if (!clearLift()) return false;
            WaterAbility.playWaterbendingSound(origin);
            origin.getWorld().spawnParticle(Particle.SPLASH, origin, 12, .22, .12, .22, .04);
            head = origin.clone();
            // WaterIntake starts within one block of the cell's top center, even at a low corner.
            head.setY(Math.max(head.getY(), source.getY() + .25));
        }
        Location next = EffectTravel.tip(head, cloud, .5);
        if (!permitted(origin) || !permitted(next)) return false;
        var status = WaterIntake.step(this, source, head, cloud, true);
        if (status == WaterIntake.Status.BLOCKED) return false;
        Location tip = status == WaterIntake.Status.ARRIVED ? cloud : WaterIntake.head(this);
        if (!permitted(tip) || intercepted(tip) || reactAt(tip, charge(), tip.toVector().subtract(head.toVector())))
            return false;
        if (status == WaterIntake.Status.ARRIVED) {
            if (!room(cloud)) return false;
            gathered = true;
            cloud.getWorld().spawnParticle(Particle.CLOUD, cloud, 24, .45, .16, .45, .05);
        } else {
            tip.getWorld().spawnParticle(Particle.SPLASH, tip, 4, .25, .15, .25, .02);
            tip.getWorld().spawnParticle(Particle.CLOUD, tip, 3, .18, .12, .18, .02);
        }
        return true;
    }

    protected boolean intercepted(Location at) { return false; }

    private boolean room(Location next) {
        return permitted(next) && next.getBlock().getType().isAir()
                && AirMovementRoute.clear(this, partner(), cloud, next.toVector().subtract(cloud.toVector()), 1)
                && !AirShield.blocksAttack(this, cloud, next);
    }

    /** Steer only the horizontal position. A roof beneath the cloud still catches every falling front. */
    protected final void steer() {
        Location aim = BlockSource.projectileAim(partner(), 18, .5,
                target -> !(target instanceof ArmorStand) && enemy(target));
        if (aim == null || aim.getWorld() != cloud.getWorld()) return;
        aim.setY(cloud.getY());
        Location next = EffectTravel.tip(cloud, aim, .72);
        if (next.distanceSquared(origin) <= 26 * 26 && room(next)) cloud = next;
    }

    private void render(int tick) {
        var world = cloud.getWorld();
        world.spawnParticle(Particle.CLOUD, cloud.clone().add(0, .25, 0), 6, .45, .16, .45, .008);
        for (int i = 0; i < 5; i++) {
            double angle = tick * .045 + i * Math.PI * .4;
            Location lobe = cloud.clone().add(.93 * Math.cos(angle), .14 * Math.sin(2 * angle), .93 * Math.sin(angle));
            world.spawnParticle(Particle.CLOUD, lobe, 3, .32, .14, .32, .005);
            world.spawnParticle(Particle.SPLASH, lobe.subtract(0, .24, 0), 4, .26, .08, .26, 0);
        }
        world.spawnParticle(Particle.DRIPPING_WATER, cloud.clone().subtract(0, .36, 0), 4, .6, .04, .6, .02);
    }

    protected final void hit(Location from, Location to, double width, double damage) {
        for (var body : ProjectileContact.between(this, from, to, width)) {
            if (isRemoved() || struck.size() >= 12) return;
            if (!(body instanceof LivingEntity target) || target instanceof ArmorStand
                    || struck.contains(target.getUniqueId()) || !enemy(target)) continue;
            Location center = body.getBoundingBox().getCenter().toLocation(body.getWorld());
            if (!permitted(center) || !SurfaceMark.clear(this, from, center)
                    || AirShield.blocksAttack(this, from, center) || !attempted.add(body.getUniqueId())) continue;
            if (DamageHandler.damageEntityConfirmed(target, damage, this)) struck.add(body.getUniqueId());
        }
    }

    @Override protected void cleanup() { WaterIntake.release(this); }

    @Override public Location getLocation() {
        Location head = WaterIntake.head(this);
        if (head != null) return head;
        Location at = gathered ? cloud : origin;
        return at == null ? null : at.clone();
    }
}
