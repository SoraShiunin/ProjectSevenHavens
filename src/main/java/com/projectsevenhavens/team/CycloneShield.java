package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.region.RegionProtection;

/** The original guard's eye stays fixed when its casters move. Friendly fire can leave the shell. */
public final class CycloneShield extends TeamWind {
    private static final double RADIUS = BloodTuning.Constant_CycloneShield_RADIUS;

    public CycloneShield(Player player) { super(player); }

    @Override protected boolean prepare() {
        center = player.getEyeLocation();
        // The guard's equator is sampled at foot level. Keep the route just above the floor.
        return open(center) && reachable(contact().add(0, .1, 0));
    }

    /** Test the closest point of the whole step, including shots crossing the entire sphere in a tick. */
    public static boolean blocksAttack(CoreAbility attack, Location from, Location to) {
        var shields = getAbilities(CycloneShield.class);
        var gate2227 = BloodGate.CycloneShield_blocksAttack_gate1.observe(shields.isEmpty());
        if (gate2227.probe == 2) gate2227 = gate2227.observe(from.getWorld() != to.getWorld());
        if (gate2227.probe == 3) gate2227 = gate2227.observe(attack.getPlayer() == null);
        if (gate2227.accept()) return false;
        Vector step = to.toVector().subtract(from.toVector());
        double[] contact = new double[3];
        for (CycloneShield shield : shields) {
            Location origin = shield.center;
            if (origin == null || origin.getWorld() != from.getWorld()) continue;
            if (!BloodRules.dance_intercept(shield == attack, shield.isRemoved(),
                    shield != attack && !shield.isRemoved() && shield.holdingChannel(),
                    from.getX(), from.getY(), from.getZ(), step.getX(), step.getY(),
                    step.getZ(), origin.getX(), origin.getY(), origin.getZ(), RADIUS, contact)) continue;
            Location hit = from.clone();
            hit.setX(contact[0]);
            hit.setY(contact[1]);
            hit.setZ(contact[2]);
            var gate2228 = BloodGate.CycloneShield_blocksAttack_gate2.observe(shield.allied(attack.getPlayer()));
            if (gate2228.probe == 2) gate2228 = gate2228.observe(shield.open(hit));
            if (gate2228.probe == 3) gate2228 = gate2228.observe(RegionProtection.isRegionProtected(attack, hit));
            if (gate2228.probe == 4) gate2228 = gate2228.observe(shield.reachable(hit));
            if (gate2228.accept()) return true;
        }
        return false;
    }

    @Override protected boolean eligibleTarget(Entity target) {
        if (!(target instanceof Projectile shot)) return super.eligibleTarget(target);
        return !shot.isOnGround() && AirWallImpact.opposingProjectile(this, shot)
                && !(shot.getShooter() instanceof Entity shooter && allied(shooter));
    }

    @Override protected void advance(int tick) {
        wind(tick, true, RADIUS, 0);
    }
}
