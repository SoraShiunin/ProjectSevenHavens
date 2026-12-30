package com.projectsevenhavens.ability.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.interaction.ExplosionDebris;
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
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String CONFIG = "Abilities.Global.Passive.WallRun.";
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    private final World originWorld;
    private final BlockDisplay[] chips = new BlockDisplay[3];
    private Block contact;
    private final double[] poses = new double[27];

    public WallRun(final Player player) {
        super(player);
        this.originWorld = player.getWorld();
    }

    public static void punch(final Player player) {
        final CoreAbility definition = CoreAbility.getAbility(WallRun.class);
        if (!PassiveManager.hasPassive(player, definition)) return;
        final BendingPlayer bender = BendingPlayer.getBendingPlayer(player);
        var decision58 = BloodGate.WallRun_punch_decision1.observe(bender != null);
        if (decision58.probe == 2) decision58 = decision58.observe(bender.isOnCooldown("WallRun"));
        boolean cooling = decision58.accept();
        final WallRun active = bender == null || cooling ? null : CoreAbility.getAbility(player, WallRun.class);
        int action = BloodRules.runtime_wall_punch(bender != null, cooling, active != null,
                active != null && active.originWorld == player.getWorld());
        if ((action & 2) != 0) active.remove();
        if ((action & 1) == 0) return;
        final WallRun burst = new WallRun(player);
        if (burst.canMove(player.getLocation())) burst.start(false);
    }

    private boolean canMove(final Location at) {
        var gate80 = BloodGate.WallRun_canMove_gate1.observe(isRemoved());
        if (gate80.probe == 2) gate80 = gate80.observe(originWorld == null);
        if (gate80.probe == 3) gate80 = gate80.observe(player.getWorld() != originWorld);
        if (gate80.probe == 4) gate80 = gate80.observe(player.isOnline());
        if (gate80.probe == 5) gate80 = gate80.observe(player.isDead());
        if (gate80.probe == 6) gate80 = gate80.observe(bPlayer == null);
        if (gate80.accept()) return false;
        var decision59 = BloodGate.WallRun_canMove_decision1.observe(BloodRules.element_wall_eligible(player.isOnGround(), player.isSprinting(), player.isInsideVehicle(), player.isSwimming(), player.isGliding(), player.isFlying(), bPlayer.isChiBlocked(), bPlayer.isParalyzed(), bPlayer.isBloodbent(), MovementHandler.isStopped(player), Suffocate.isBreathbent(player)));
        if (decision59.probe == 2) decision59 = decision59.observe(PassiveManager.hasPassive(player, this));
        if (decision59.probe == 3) decision59 = decision59.observe(RegionProtection.isRegionProtected(this, at));
        if (decision59.accept()) return false;
        final List<String> invalid = getConfig().getStringList(CONFIG + "InvalidBlocks");
        // Keep the nearest eligible face, including when a velocity listener changes the wall.
        contact = null;
        int masks = BloodRules.runtime_wall_faces(at.getX(), at.getZ(), at.getBlockX(), at.getBlockZ());
        int selected = 0;
        for (int i = 0; i < SIDES.length; i++) {
            BlockFace side = SIDES[i];
            final int x = at.getBlockX() + side.getModX();
            final int z = at.getBlockZ() + side.getModZ();
            if (!originWorld.isChunkLoaded(x >> 4, z >> 4)) continue;
            if (((masks >>> (i * 4)) & selected) != 0) continue;
            final Block block = originWorld.getBlockAt(x, at.getBlockY(), z);
            final Material type = block.getType();
            var gate81 = BloodGate.WallRun_canMove_gate2.observe(type.isSolid());
            if (gate81.probe == 2) gate81 = gate81.observe(type != Material.BARRIER);
            if (gate81.probe == 3) gate81 = gate81.observe(invalid.contains(type.name()));
            if (gate81.probe == 4) gate81 = gate81.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
            if (gate81.accept()) {
                contact = block;
                selected = 1 << i;
            }
        }
        return contact != null;
    }

    @Override
    public void progress() {
        final long age = getRunningTicks();
        final int step = BloodRules.element_wall_step(age, getConfig().getInt(CONFIG + "DurationTicks", BloodTuning.Read_WallRun_DurationTicks));
        if (step == 0) return;
        final Location at = player.getLocation();
        var gate82 = BloodGate.WallRun_progress_gate1.observe(step == 1);
        if (gate82.probe == 2) gate82 = gate82.observe(canMove(at));
        if (gate82.accept()) {
            // The boost may end after just one step off the wall. Let the kick finish independently.
            releaseChips();
            remove();
            return;
        }
        final double configuredSpeed = AvatarState.referenceValue(bPlayer, "Speed", getConfig().getDouble(CONFIG + "Speed", BloodTuning.Read_WallRun_Speed));
        final Vector aim = at.getDirection();
        if (!BloodRules.element_wall_motion(configuredSpeed, Double.isFinite(configuredSpeed),
                aim.getX(), aim.getY(), aim.getZ(), poses)) {
            remove();
            return;
        }
        final Vector velocity = new Vector(poses[0], poses[1], poses[2]);
        if (step == 3) bPlayer.addCooldown("WallRun", getCooldown());
        if (!acceptsBurst(player, at, velocity) || !GeneralMethods.tryDirectMotion(this, player, velocity,
                (affected, actual) -> acceptsBurst(affected, at, actual))) {
            if (!isRemoved()) remove();
            return;
        }
        var decision60 = BloodGate.WallRun_progress_decision1.observe(getConfig().getBoolean(CONFIG + "Particles", BloodTuning.Read_WallRun_Particles));
        if (decision60.probe == 2) decision60 = decision60.observe(originWorld.isChunkLoaded(contact.getX() >> 4, contact.getZ() >> 4));
        if (decision60.accept()) {
            final BlockData data = contact.getBlockData();
            originWorld.spawnParticle(Particle.CRIT, at, 4, .4, .4, .4, 0);
            originWorld.spawnParticle(Particle.BLOCK, at, 3, .4, .4, .4, .1, data);
            originWorld.spawnParticle(Particle.CLOUD, at, 5, .4, .4, .4, 0);
            scatter(at, data, age, velocity);
        } else clearChips();
    }

    /** A shallow fan on the exposed side of the wall. Reuse it even on longer configured runs. */
    private void scatter(Location feet, BlockData data, long age, Vector velocity) {
        int nx = feet.getBlockX() - contact.getX(), nz = feet.getBlockZ() - contact.getZ();
        Vector look = feet.getDirection();
        if (!BloodRules.element_wall_chips(age, feet.getX(), feet.getY(), feet.getZ(),
                contact.getX(), contact.getY(), contact.getZ(), nx, nz, velocity.getX(), velocity.getZ(),
                look.getX(), look.getY(), look.getZ(), player.getEyeHeight(), poses)) return;
        float yaw = (float) Math.atan2(nx, nz);
        for (int i = 0; i < chips.length; i++) {
            int p = i * 8;
            Location center = new Location(originWorld, poses[p], poses[p + 1], poses[p + 2]);
            // The low chips fall behind the camera almost immediately. Kick one along the wall
            // into the runner's peripheral view, falling back to the contact face in tight spaces.
            var liveBranch6 = BloodGate.WallRun_scatter_branch1.observe(i == 2);
            if (liveBranch6.probe == 2) liveBranch6 = liveBranch6.observe(age == 1);
            if (liveBranch6.probe == 3) liveBranch6 = liveBranch6.observe(displayMotion.due());
            if (liveBranch6.accept()) {
                Location ahead = new Location(originWorld, poses[24], poses[25], poses[26]);
                Vector travel = ahead.toVector().subtract(center.toVector());
                var liveBranch7 = BloodGate.WallRun_scatter_branch2.observe(AirMovementRoute.clear(this, center, travel, .13));
                if (liveBranch7.probe == 2) liveBranch7 = liveBranch7.observe(originWorld.getWorldBorder().isInside(ahead));
                if (liveBranch7.accept()) center = ahead;
            }
            float size = (float) poses[p + 4];
            BlockDisplay chip = chips[i];
            var decision61 = BloodGate.WallRun_scatter_decision1.observe(displayMotion.due());
            if (decision61.probe == 2) decision61 = decision61.observe(chip == null);
            boolean draw = decision61.accept();
            var rotation = draw ? new Quaternionf().rotateY(yaw).rotateZ((float) poses[p + 3]).rotateX(.38f) : null;
            var decision62 = BloodGate.WallRun_scatter_decision2.observe(draw);
            if (decision62.probe == 2) decision62 = decision62.observe(chip == null);
            if (decision62.probe == 3) decision62 = decision62.observe(chip.getBlock().equals(data));
            if (decision62.probe == 4) decision62 = decision62.observe(displayMotion.pose(i, chip, center, size, size, size, rotation));
            draw = decision62.accept();
            if (chip == null) {
                chip = MovingBlock.spawn(this, center, data, size);
                if (chip == null) return;
                chips[i] = chip;
                chip.addScoreboardTag("psh_wallrun");
                chip.setShadowRadius(0);
            } else if (!MovingBlock.move(this, chip, center, draw)) {
                clearChips();
                return;
            } else if (!draw) continue;
            else if (!chip.getBlock().equals(data)) chip.setBlock(data);
            MovingBlock.pose(chip, size, size, size, rotation);
        }
    }

    private static final class Release {
        static final int[] PLAN = new int[36];
        static final int FIRST = BloodRules.clashes_release(PLAN);
    }

    private void releaseChips() {
        int[] plan = Release.PLAN;
        for (int step = Release.FIRST; step >= 0;) {
            int slot = plan[step], op = plan[step + 1];
            boolean success = switch (op) {
                case -1 -> chips[slot] != null;
                case -2 -> {
                    chips[slot] = null;
                    yield true;
                }
                default -> {
                    Vector impulse = new Vector(poses[op], poses[op + 1], poses[op + 2]);
                    yield ExplosionDebris.releaseChip(this, chips[slot], impulse);
                }
            };
            step = plan[step + (success ? 3 : 2)];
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
        var liveBranch8 = BloodGate.WallRun_remove_branch1.observe(player == null);
        if (liveBranch8.probe == 2) liveBranch8 = liveBranch8.observe(isRemoved());
        if (liveBranch8.accept()) return;
        try { super.remove(); } finally { clearChips(); }
    }

    private boolean acceptsBurst(final Entity affected, final Location start, final Vector velocity) {
        var gate83 = BloodGate.WallRun_acceptsBurst_gate1.observe(affected != player);
        if (gate83.probe == 2) gate83 = gate83.observe(isRemoved());
        if (gate83.probe == 3) gate83 = gate83.observe(player.getWorld() != originWorld);
        if (gate83.probe == 4) gate83 = gate83.observe(Double.isFinite(velocity.lengthSquared()));
        if (gate83.accept()) return false;
        final Location at = player.getLocation();
        var gate84 = BloodGate.WallRun_acceptsBurst_gate2.observe(at.distanceSquared(start) >= .000001);
        if (gate84.probe == 2) gate84 = gate84.observe(canMove(at));
        if (gate84.accept()) return false;
        double[] point = new double[3];
        if (!BloodRules.runtime_wall_destination(at.getX(), at.getY(), at.getZ(), velocity.getX(),
                velocity.getY(), velocity.getZ(), originWorld.getMinHeight(), originWorld.getMaxHeight(), point)) return false;
        final Location destination = new Location(at.getWorld(), point[0], point[1], point[2], at.getYaw(), at.getPitch());
        var decision63 = BloodGate.WallRun_acceptsBurst_decision1.observe(originWorld.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4));
        if (decision63.probe == 2) decision63 = decision63.observe(originWorld.getWorldBorder().isInside(destination));
        if (decision63.probe == 3) decision63 = decision63.observe(RegionProtection.isRegionProtected(this, destination));
        if (decision63.probe == 4) decision63 = decision63.observe(isRemoved());
        if (decision63.probe == 5) decision63 = decision63.observe(player.getWorld() == originWorld);
        if (decision63.probe == 6) decision63 = decision63.observe(player.getLocation().distanceSquared(start) < .000001);
        return decision63.accept();
    }

    @Override public boolean isInstantiable() { return com.projectsevenhavens.util.BloodCatalog.WallRun.isInstantiable; }
    @Override public boolean isProgressable() { return com.projectsevenhavens.util.BloodCatalog.WallRun.isProgressable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.WallRun.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.WallRun.isSneakAbility; }
    @Override public String getName() { return "WallRun"; }
    @Override public Element getElement() { return Element.GLOBAL; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return BloodRules.element_wall_recovery(getConfig().getLong(CONFIG + "RecoveryTicks", BloodTuning.Read_WallRun_RecoveryTicks)); }
    @Override public String getDescription() {
        return ConfigManager.languageConfig.get().getString(CONFIG + "Description",
                "A global physical passive that gives you a short burst in the direction you aim while airborne beside a wall. It needs no bind or element.");
    }
    @Override public String getInstructions() {
        return ConfigManager.languageConfig.get().getString(CONFIG + "Instructions",
                "Sprint, jump beside a solid wall, and left-click. Aim upward to climb or along the wall to move sideways.");
    }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.WallRun.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.WallRun.isExplosiveAbility; }
}
