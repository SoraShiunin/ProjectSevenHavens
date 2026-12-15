package com.projectsevenhavens.ability.passive;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.MovementHandler;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import java.util.List;

/** Aim-directed physical wall burst, ported from the original WallRun behavior. */
public final class WallRun extends CoreAbility implements PassiveAbility {
    private static final String CONFIG = "Abilities.Global.Passive.WallRun.";
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    private final World originWorld;
    private final BlockDisplay[] chips = new BlockDisplay[3];
    private Block contact;

    public WallRun(final Player player) {
        super(player);
        this.originWorld = player.getWorld();
    }

    public static void punch(final Player player) {
        final CoreAbility definition = CoreAbility.getAbility(WallRun.class);
        if (!PassiveManager.hasPassive(player, definition)) return;
        final BendingPlayer bender = BendingPlayer.getBendingPlayer(player);
        if (bender == null || bender.isOnCooldown("WallRun")) return;
        final WallRun active = CoreAbility.getAbility(player, WallRun.class);
        if (active != null && active.originWorld == player.getWorld()) {
            active.remove();
            return;
        }
        if (active != null) active.remove();
        final WallRun burst = new WallRun(player);
        if (burst.canMove(player.getLocation())) burst.start(false);
    }

    private boolean canMove(final Location at) {
        if (isRemoved() || originWorld == null || player.getWorld() != originWorld || !player.isOnline() || player.isDead() || player.isOnGround()
                || !player.isSprinting() || player.isInsideVehicle() || player.isSwimming() || player.isGliding()
                || player.isFlying() || bPlayer == null || bPlayer.isChiBlocked() || bPlayer.isParalyzed()
                || bPlayer.isBloodbent() || MovementHandler.isStopped(player) || Suffocate.isBreathbent(player)
                || !PassiveManager.hasPassive(player, this) || RegionProtection.isRegionProtected(this, at)) return false;
        final List<String> invalid = getConfig().getStringList(CONFIG + "InvalidBlocks");
        // Keep the nearest eligible face, including when a velocity listener changes the wall.
        contact = null;
        double closest = Double.POSITIVE_INFINITY;
        for (final BlockFace side : SIDES) {
            final int x = at.getBlockX() + side.getModX();
            final int z = at.getBlockZ() + side.getModZ();
            if (!originWorld.isChunkLoaded(x >> 4, z >> 4)) continue;
            final double distance = side.getModX() == 0 ? Math.abs(z + .5 - at.getZ()) : Math.abs(x + .5 - at.getX());
            if (distance >= closest) continue;
            final Block block = originWorld.getBlockAt(x, at.getBlockY(), z);
            final Material type = block.getType();
            if (type.isSolid() && type != Material.BARRIER && !invalid.contains(type.name())
                    && !RegionProtection.isRegionProtected(this, block.getLocation())) {
                contact = block;
                closest = distance;
            }
        }
        return contact != null;
    }

    @Override
    public void progress() {
        final long age = getRunningTicks();
        if (age <= 0) return;
        final Location at = player.getLocation();
        final int duration = Math.clamp(getConfig().getInt(CONFIG + "DurationTicks", 2), 1, 40);
        if (age > duration || !canMove(at)) {
            remove();
            return;
        }
        final double configuredSpeed = AvatarState.referenceValue(bPlayer, "Speed", getConfig().getDouble(CONFIG + "Speed", 1.15));
        final double speed = Double.isFinite(configuredSpeed) ? Math.clamp(configuredSpeed, 0, 4) : 1.15;
        final Vector velocity = at.getDirection().multiply(speed);
        if (age > 1) bPlayer.addCooldown("WallRun", getCooldown());
        if (!acceptsBurst(player, at, velocity) || !GeneralMethods.trySetVelocity(this, player, velocity,
                (affected, actual) -> acceptsBurst(affected, at, actual))) {
            if (!isRemoved()) remove();
            return;
        }
        if (getConfig().getBoolean(CONFIG + "Particles", true)
                && originWorld.isChunkLoaded(contact.getX() >> 4, contact.getZ() >> 4)) {
            final BlockData data = contact.getBlockData();
            originWorld.spawnParticle(Particle.CRIT, at, 4, .4, .4, .4, 0);
            originWorld.spawnParticle(Particle.BLOCK, at, 3, .4, .4, .4, .1, data);
            originWorld.spawnParticle(Particle.CLOUD, at, 5, .4, .4, .4, 0);
            scatter(at, data, age);
        } else clearChips();
    }

    /** A shallow fan on the exposed side of the wall. Reuse it even on longer configured runs. */
    private void scatter(Location feet, BlockData data, long age) {
        int nx = feet.getBlockX() - contact.getX(), nz = feet.getBlockZ() - contact.getZ();
        float yaw = (float) Math.atan2(nx, nz);
        double x = nx == 0 ? Math.clamp(feet.getX(), contact.getX() + .26, contact.getX() + .74) : contact.getX() + .5;
        double z = nz == 0 ? Math.clamp(feet.getZ(), contact.getZ() + .26, contact.getZ() + .74) : contact.getZ() + .5;
        double y = Math.clamp(feet.getY() + .12, contact.getY() + .18, contact.getY() + .78);
        double kick = (age % 2 == 0) ? .06 : 0;
        for (int i = 0; i < chips.length; i++) {
            double side = (i - 1) * (.16 + kick);
            double outward = .60 + kick + (i == 1 ? .04 : 0);
            Location center = new Location(originWorld, x + nx * outward + nz * side,
                    y + (i == 1 ? .10 : -.06) - kick, z + nz * outward - nx * side);
            float size = i == 1 ? .16f : .10f;
            BlockDisplay chip = chips[i];
            if (chip == null) {
                chip = MovingBlock.spawn(this, center, data, size);
                if (chip == null) return;
                chips[i] = chip;
                chip.addScoreboardTag("psh_wallrun");
                chip.setShadowRadius(0);
            } else if (!MovingBlock.move(this, chip, center)) {
                clearChips();
                return;
            } else if (!chip.getBlock().equals(data)) chip.setBlock(data);
            MovingBlock.pose(chip, size, size * .72f, size * .6f, new Quaternionf()
                    .rotateY(yaw).rotateZ((float) (side * 3 + age * .28)).rotateX(.38f));
        }
    }

    private void clearChips() {
        for (int i = 0; i < chips.length; i++) {
            if (chips[i] == null) continue;
            chips[i].remove();
            chips[i] = null;
        }
    }

    @Override public void remove() {
        if (player == null || isRemoved()) return;
        try { super.remove(); } finally { clearChips(); }
    }

    private boolean acceptsBurst(final Entity affected, final Location start, final Vector velocity) {
        if (affected != player || isRemoved() || player.getWorld() != originWorld
                || !Double.isFinite(velocity.lengthSquared())) return false;
        final Location at = player.getLocation();
        if (at.distanceSquared(start) >= .000001 || !canMove(at)) return false;
        final Location destination = at.clone().add(velocity);
        return destination.getBlockY() >= originWorld.getMinHeight() && destination.getBlockY() < originWorld.getMaxHeight()
                && originWorld.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4)
                && originWorld.getWorldBorder().isInside(destination)
                && !RegionProtection.isRegionProtected(this, destination) && !isRemoved()
                && player.getWorld() == originWorld && player.getLocation().distanceSquared(start) < .000001;
    }

    @Override public boolean isInstantiable() { return false; }
    @Override public boolean isProgressable() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public String getName() { return "WallRun"; }
    @Override public Element getElement() { return Element.GLOBAL; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.clamp(getConfig().getLong(CONFIG + "RecoveryTicks", 16), 0, 1200) * 50L; }
    @Override public String getDescription() {
        return ConfigManager.languageConfig.get().getString(CONFIG + "Description",
                "A global physical passive that gives you a short burst in the direction you aim while airborne beside a wall. It needs no bind or element.");
    }
    @Override public String getInstructions() {
        return ConfigManager.languageConfig.get().getString(CONFIG + "Instructions",
                "Sprint, jump beside a solid wall, and left-click. Aim upward to climb or along the wall to move sideways.");
    }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
}
