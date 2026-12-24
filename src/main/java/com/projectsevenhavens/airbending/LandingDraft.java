package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.wilds.HeldTechnique;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary cushion consumed by one consenting player's damaging landing. */
public final class LandingDraft extends AirAbility implements HeldTechnique {
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double radius, range, cap;
    private int charge, duration;
    private SurfaceMark floor;
    private Location center;
    private long ready = -1;
    private boolean reserved;

    public LandingDraft(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!SurfaceMark.grounded(player)) return;
            radius = Math.clamp(Wilds.number(this, "radius", 1.5), .5, 3);
            range = Math.clamp(Wilds.number(this, "range", 8), 1, 16);
            charge = Math.clamp(Wilds.ticks(this, "charge", 8), 1, 100);
            duration = Math.clamp(Wilds.ticks(this, "duration", 60), 10, 400);
            cap = Math.clamp(Wilds.number(this, "maximum-reduction", 6), 0, 20);
            cooldown = Wilds.cooldown(this, 8000);
            floor = SurfaceMark.aim(this, range);
            if (floor == null || floor.face() != BlockFace.UP) return;
            center = floor.point().clone().subtract(0, .04, 0);
            if (clearPatch()) start(false);
        });
    }

    private boolean clearPatch() {
        if (!floor.intact(this)) return false;
        int minX = Location.locToBlock(center.getX() - radius), maxX = Location.locToBlock(center.getX() + radius);
        int minZ = Location.locToBlock(center.getZ() - radius), maxZ = Location.locToBlock(center.getZ() + radius);
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            double dx = center.getX() - Math.clamp(center.getX(), x, x + 1);
            double dz = center.getZ() - Math.clamp(center.getZ(), z, z + 1);
            if (dx * dx + dz * dz >= radius * radius) continue;
            var column = new BoundingBox(x + .001, center.getY() + .001, z + .001,
                    x + .999, center.getY() + 1.8, z + .999);
            if (!CastChecks.clearBody(this, player, column, null)) return false;
        }
        return true;
    }

    @Override public boolean holding() { return ready < 0; }

    @Override public void progress() {
        if (!CastChecks.maintain(this, holding()) || !floor.intact(this)) { remove(); return; }
        if (holding()) {
            if (!player.isSneaking() || !SurfaceMark.grounded(player) || !floor.visible(this, range)) { remove(); return; }
            Location from = GeneralMethods.getBendingEye(player);
            double distance = EffectTravel.reach(getRunningTicks(), 1.1, range);
            if (from.distanceSquared(floor.point()) > distance * distance) {
                Location gust = EffectTravel.tip(from, floor.point(), distance);
                gust.getWorld().spawnParticle(Particle.CLOUD, gust, 3, .075, .075, .075, .008);
                return;
            }
            if (getRunningTicks() >= charge) {
                if (!clearPatch() || !CastChecks.pay(this)) { remove(); return; }
                ready = getRunningTicks();
                bPlayer.addCooldown(this);
                if (getConfig().getBoolean("Properties.Air.PlaySound"))
                    center.getWorld().playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .7f, 1.4f);
            }
        }
        long left = holding() ? duration : duration - (getRunningTicks() - ready);
        if (left <= 0) { remove(); return; }
        if (getRunningTicks() % 3 != 0 && left > 10 && getRunningTicks() != ready) return;
        int samples = holding() ? 8 : 13;
        for (int i = 0; i < samples; i++) {
            double angle = getRunningTicks() * .16 + i * Math.PI * 2 / samples;
            double r = radius * Math.min(1, left / 10.0) * (holding() ? 1 : .45 + .55 * i / samples);
            Location point = center.clone().add(r * Math.cos(angle), .08 + .1 * i / samples, r * Math.sin(angle));
            if (CastChecks.permitted(this, point))
                point.getWorld().spawnParticle(Particle.CLOUD, point, 1, .01, .01, .01, .002);
        }
    }

    public double reserve(Player recipient, double damage) {
        if (reserved || holding() || getRunningTicks() - ready >= duration || cap <= 0 || !recipient.isSneaking()
                || recipient.getWorld() != center.getWorld() || recipient.getGameMode() == GameMode.SPECTATOR
                || recipient.isDead() || recipient.isInvulnerable() || recipient.hasMetadata("BendingImmunity")
                || !player.canSee(recipient)) return 0;
        Location feet = recipient.getLocation();
        double dx = feet.getX() - center.getX(), dz = feet.getZ() - center.getZ();
        if (Math.abs(feet.getY() - center.getY()) > .08 || dx * dx + dz * dz > radius * radius
                || !CastChecks.maintain(this, false) || !CastChecks.permitted(this, feet)
                || RegionProtection.isRegionProtected(recipient, feet, this) || !clearPatch()) return 0;
        Location support = feet.clone().subtract(0, .05, 0);
        if (!CastChecks.permitted(this, support) || !support.getBlock().getType().isSolid()
                || Math.abs(GeneralMethods.collisionTop(support.getBlock(), feet) - center.getY()) > .05) return 0;
        reserved = true;
        return Math.min(cap, damage * .5);
    }

    public void settle(boolean used) {
        reserved = false;
        if (!used || isRemoved()) return;
        center.getWorld().spawnParticle(Particle.CLOUD, center.clone().add(0, .18, 0), 12, .4, .08, .4, .035);
        remove();
    }

    @Override public boolean consumesSustainedStamina() { return false; }
    @Override public String getName() { return "LandingDraft"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
