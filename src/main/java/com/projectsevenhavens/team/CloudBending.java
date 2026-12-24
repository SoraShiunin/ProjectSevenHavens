package com.projectsevenhavens.team;

import java.util.HashMap;
import java.util.Map;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** The sweep guides a bank of mist from the spout. Only eyes inside the mist are affected. */
public final class CloudBending extends CooperativeMove {
    private final Map<Player, PotionEffectType> covered = new HashMap<>();
    private Location center;
    private WaterSourceVolume.Selection supply;

    public CloudBending(Player player) { super(player); }

    public boolean takesColumn(WaterSpout spout) {
        return openerCast() == spout && supply != null && !isRemoved() && maintained();
    }

    private boolean open(Location at) {
        return CastChecks.permitted(this, at) && (solo() || !RegionProtection.isRegionProtected(partner(), at, this))
                && !isRemoved() && at.getBlock().isPassable() && !AirShield.blocksAttack(this, at);
    }

    private boolean clear(Location from, Location to) {
        var path = to.toVector().subtract(from.toVector());
        return open(to) && !GeneralMethods.checkDiagonalWall(from, path)
                && AirMovementRoute.clear(this, partner(), from, path, .05)
                && !AirShield.blocksAttack(this, from, to) && !isRemoved();
    }

    @Override protected boolean prepare() {
        center = contact();
        if (!open(center) || !(openerCast() instanceof WaterSpout spout)) return false;
        supply = spout.cloudSupport(center.getBlock());
        if (supply == null || !sourceAllowed()) return false;
        var cell = supply.source();
        var cover = spout.getBaseBlock();
        // A live spout releases its own snow cover only after the combo commits.
        if (cover != null && cover.getBlock().equals(cell) && cover.isExposed()
                && supply.data().equals(cover.getState().getBlockData())) return true;
        return supply.matches(cell) && WaterSourceVolume.canFeed(this, cell);
    }

    private boolean sourceAllowed() {
        Location at = supply.source().getLocation();
        return CastChecks.permitted(this, at) && (solo() || !RegionProtection.isRegionProtected(partner(), at, this))
                && !isRemoved();
    }

    @Override protected boolean activate() {
        return open(arrival()) && clear(arrival(), center);
    }

    @Override protected void advance(int tick) {
        if (tick > 120 || !open(center) || center.distanceSquared(partner().getLocation()) > 24 * 24) {
            remove();
            return;
        }
        // Only the first held tick transfers water. The detached mist never refills.
        if (tick == 1 && (!sourceAllowed() || !supply.matches(supply.source())
                || !WaterSourceVolume.feed(this, supply.source(), () -> maintained() && holdingChannel()
                        && sourceAllowed() && open(center)))) {
            remove();
            return;
        }
        Location eye = GeneralMethods.getBendingEye(partner());
        Location aim = eye.clone().add(eye.getDirection().multiply(8));
        Location next = EffectTravel.tip(center, aim, WaterPace.UTILITY.scale(.34));
        if (clear(center, next)) center = next;
        if (isRemoved()) return;
        double radius = Math.min(3, .7 + tick * .2);
        if (tick % 2 == 1) {
            center.getWorld().spawnParticle(Particle.CLOUD, center, 18, radius * .4, .45, radius * .4, .012);
            // Trace the widest cross-section of the eye check. Swap mist and spray on each pulse.
            double spread = radius * .055;
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4 + tick * .065;
                Location edge = center.clone().add(radius * Math.cos(angle), 0, radius * Math.sin(angle));
                if (!clear(center, edge)) continue;
                if ((i + tick / 2) % 2 == 0)
                    edge.getWorld().spawnParticle(Particle.CLOUD, edge, 6, spread, .34, spread, .006);
                else
                    edge.getWorld().spawnParticle(Particle.SPLASH, edge, 4, spread, .14, spread, .01);
            }
        }
        Map<Player, PotionEffectType> inside = new HashMap<>();
        for (var body : center.getWorld().getNearbyEntities(center, radius, 3.5, radius)) {
            if (!(body instanceof Player target) || !target.isValid() || target.isDead()
                    || target.getGameMode() == GameMode.SPECTATOR) continue;
            Location eyes = target.getEyeLocation();
            if (Math.abs(eyes.getY() - center.getY()) > 1.65 || center.distanceSquared(eyes) > radius * radius
                    || !clear(center, eyes) || !CastChecks.permitted(this, target.getLocation())
                    || !solo() && RegionProtection.isRegionProtected(partner(), target.getLocation(), this)) continue;
            if (target == player || target == partner() || BendingBoardManager.isTeammate(player, target)
                    || BendingBoardManager.isTeammate(partner(), target)) inside.put(target, PotionEffectType.INVISIBILITY);
            else if (enemy(target)) inside.put(target, PotionEffectType.BLINDNESS);
        }
        // Shared grants preserve other clouds and any independently applied potion.
        Map.copyOf(covered).forEach((target, type) -> {
            if (inside.get(target) != type) {
                covered.remove(target);
                SpiritBuffs.release(target, this, type);
            }
        });
        inside.forEach((target, type) -> {
            if (isRemoved()) return;
            covered.put(target, type);
            SpiritBuffs.maintain(target, this, type, 0);
        });
    }

    @Override protected void cleanup() {
        covered.forEach((target, type) -> SpiritBuffs.release(target, this, type));
        covered.clear();
    }

    @Override public Location getLocation() { return center == null ? super.getLocation() : center.clone(); }
}
