package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempBlock;

/** Preflights a native earth mass shift before it edits any cell. */
final class EarthColumnGuard {
    private EarthColumnGuard() {}

    /** A placement ray owns its target. Only an empty ray can request a fresh column. */
    static Block target(EarthAbility owner, double range, int height, boolean up) {
        Block target = EarthAim.resolve(owner, range, 96, cell -> {
            if (up) return canShift(owner, cell, BlockFace.UP, risingDepth(owner, cell, height));
            return canCollapse(owner, cell, collapseDepth(owner, cell, height));
        });
        return target != null && !target.isLiquid() && canCaptureDrySource(owner, target) ? target : null;
    }

    static boolean canReadRisingCell(EarthAbility ability, Block cell) {
        var policy = BloodGate.EarthColumnGuard_canReadRisingCell;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> canReadDryCell(ability, cell);
                case 2 -> unclaimed(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean canCaptureRisingSource(EarthAbility ability, Block cell) {
        return canCaptureDrySource(ability, cell);
    }

    static int risingDepth(EarthAbility ability, Block source, int maximum) {
        return scanDepth(ability, source, BloodRules.pillars_span(maximum, true, false));
    }

    static int wallDepth(EarthAbility ability, Block source, int height) {
        return scanDepth(ability, source, BloodRules.pillars_span(height, true, true));
    }

    private static int scanDepth(EarthAbility ability, Block cell, int span) {
        BlockFace next = span < 0 ? BlockFace.DOWN : BlockFace.UP;
        int depth = 0;
        while (depth < Math.abs(span) && canCaptureDrySource(ability, cell)) {
            depth++;
            cell = cell.getRelative(next);
        }
        return depth;
    }

    static boolean canCaptureDrySource(EarthAbility ability, Block cell) {
        var policy = BloodGate.EarthColumnGuard_canCaptureDrySource;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> canReadDryCell(ability, cell);
                case 2 -> unclaimed(cell);
                case 3 -> EarthAbility.isEarthRevertOn();
                case 4 -> EarthLayers.settledSource(cell);
                case 5 -> ability.isEarthbendable(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean unclaimed(Block cell) {
        var policy = BloodGate.EarthColumnGuard_unclaimed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> TempBlock.isTempBlock(cell);
                case 2 -> TempBlock.owns(cell);
                case 3 -> TempBlock.hasRecoveryRecord(cell);
                case 4 -> EarthAbility.isEarthRevertOn();
                case 5 -> EarthAbility.getMovedEarth().containsKey(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean canReadDryCell(EarthAbility ability, Block cell) {
        var policy = BloodGate.EarthColumnGuard_canReadDryCell;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> ability.isRemoved();
                case 2 -> cell.getWorld() == ability.getPlayer().getWorld();
                case 3 -> canEdit(ability, cell);
                case 4 -> EarthAbility.isWater(cell.getBlockData());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static int collapseDepth(EarthAbility ability, Block source, int maximum) {
        return scanDepth(ability, source, BloodRules.pillars_span(maximum, false, false));
    }

    static boolean canCollapse(EarthAbility ability, Block source, int depth) {
        var policy = BloodGate.EarthColumnGuard_canCollapse;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> canShift(ability, source, BlockFace.DOWN, depth);
                case 2 -> occupants(source.getRelative(BlockFace.DOWN)).isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static boolean canShift(EarthAbility ability, Block leadingSource, BlockFace direction, int depth) {
        int[] probes = new int[3];
        if (!BloodRules.pillars_guard(depth, direction == BlockFace.UP, probes)) return false;
        Block destination = leadingSource.getRelative(direction);
        boolean rising = probes[0] > 0;
        var liveBranch295 = BloodGate.EarthColumnGuard_canShift_branch1.observe(canReadDryCell(ability, destination));
        if (liveBranch295.probe == 2) liveBranch295 = liveBranch295.observe(rising ? EarthLayers.openSurface(ability, destination) : destination.isPassable());
        if (liveBranch295.probe == 3) liveBranch295 = liveBranch295.observe(unclaimed(destination));
        if (liveBranch295.accept()) return false;
        boolean reversible = EarthAbility.isEarthRevertOn();
        var decision413 = BloodGate.EarthColumnGuard_canShift_decision1.observe(reversible);
        if (decision413.probe == 2) decision413 = decision413.observe(rising);
        if (decision413.probe == 3) decision413 = decision413.observe(destination.getType().isAir());
        boolean air = decision413.accept();
        var decision414 = BloodGate.EarthColumnGuard_canShift_decision2.observe(rising);
        if (decision414.probe == 2) decision414 = decision414.observe(BloodRules.pillars_cover(true, reversible, air, !reversible && !air && destination.getType() == Material.SNOW, false, false) == 1);
        if (decision414.probe == 3) decision414 = decision414.observe(canReadRisingCell(ability, destination.getRelative(BlockFace.UP)));
        if (decision414.accept()) return false;
        Block cell = leadingSource;
        for (int i = 0; i < probes[1]; i++, cell = cell.getRelative(direction.getOppositeFace())) {
            if (!canCaptureDrySource(ability, cell)) return false;
        }
        if (probes[2] != 0) {
            boolean belowLimit = cell.getY() < cell.getWorld().getMaxHeight();
            var decision415 = BloodGate.EarthColumnGuard_canShift_decision3.observe(belowLimit);
            if (decision415.probe == 2) decision415 = decision415.observe(TempBlock.loaded(cell));
            boolean loaded = decision415.accept();
            int cover = BloodRules.pillars_cover(false, false, false,
                    loaded && cell.getType() == Material.SNOW, belowLimit, loaded);
            var gate620 = BloodGate.EarthColumnGuard_canShift_gate1.observe(cover < 0);
            if (gate620.probe == 2) gate620 = gate620.observe(cover == 1);
            if (gate620.probe == 3) gate620 = gate620.observe(canReadRisingCell(ability, cell));
            if (gate620.accept()) return false;
        }
        var decision416 = BloodGate.EarthColumnGuard_canShift_decision4.observe(EarthAbility.isEarthRevertOn());
        if (decision416.probe == 2) decision416 = decision416.observe(direction != BlockFace.DOWN);
        if (decision416.probe == 3) decision416 = decision416.observe(canReadRisingCell(ability, cell));
        return decision416.accept();
    }

    static java.util.Collection<Entity> occupants(Block block) {
        return block.getWorld().getNearbyEntities(BoundingBox.of(block).expand(-1e-7),
                entity -> entity instanceof LivingEntity && entity.isValid() && !entity.isDead());
    }

    static boolean canLift(EarthAbility ability, Entity entity) {
        return canMove(ability, entity, true);
    }

    static boolean canMove(EarthAbility ability, Entity entity, boolean up) {
        var caster = ability.getPlayer();
        // The caster still occupies the cell. Skip a blocked attack column rather than
        // pushing its owner out of the way or placing solid terrain through them.
        var liveBranch296 = BloodGate.EarthColumnGuard_canMove_branch1.observe(GeneralMethods.canContact(ability, entity));
        if (liveBranch296.probe == 2) liveBranch296 = liveBranch296.observe(ability.isRemoved());
        if (liveBranch296.probe == 3) liveBranch296 = liveBranch296.observe(entity instanceof LivingEntity);
        if (liveBranch296.probe == 4) liveBranch296 = liveBranch296.observe(entity.getWorld() != caster.getWorld());
        if (liveBranch296.probe == 5) liveBranch296 = liveBranch296.observe(entity.isValid());
        if (liveBranch296.probe == 6) liveBranch296 = liveBranch296.observe(entity.isDead());
        if (liveBranch296.accept()) return false;
        var other = entity instanceof org.bukkit.entity.Player p && !entity.equals(caster) ? p : null;
        var box = entity.getBoundingBox();
        var world = entity.getWorld();
        int[] limits = new int[6];
        if (!com.projectsevenhavens.util.BloodRules.lands_rider(up,
                entity.hasMetadata("BendingImmunity") || entity.hasMetadata("BendingMovementImmunity"),
                MovementHandler.isStopped(entity), entity.isInsideVehicle(), entity == caster,
                entity.isInvulnerable(), entity != caster && BendingBoardManager.isTeammate(caster, entity),
                other != null, world.getPVP(), other != null && caster.canSee(other),
                other != null && (other.getGameMode() == org.bukkit.GameMode.CREATIVE
                        || other.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || com.projectsevenhavens.command.Commands.invincible.contains(other.getName())),
                box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(),
                world.getMinHeight(), world.getMaxHeight(), limits)) return false;
        int low = limits[2], high = limits[3];
        for (int x = limits[0]; x <= limits[1]; x++) {
            for (int z = limits[4]; z <= limits[5]; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = low; y <= high; y++) {
                    Block room = world.getBlockAt(x, y, z);
                    var liveBranch297 = BloodGate.EarthColumnGuard_canMove_branch2.observe(up ? EarthLayers.clearAtFeet(ability, room, box.getMinY()) : room.isPassable());
                    if (liveBranch297.probe == 2) liveBranch297 = liveBranch297.observe(world.getWorldBorder().isInside(room.getLocation().add(.5, .5, .5)));
                    if (liveBranch297.probe == 3) liveBranch297 = liveBranch297.observe(GeneralMethods.isRegionProtectedFromBuild(ability, room.getLocation()));
                    if (liveBranch297.accept()) return false;
                }
            }
        }
        var decision417 = BloodGate.EarthColumnGuard_canMove_decision1.observe(ability.isRemoved());
        if (decision417.probe == 2) decision417 = decision417.observe(entity.getWorld() == world);
        if (decision417.probe == 3) decision417 = decision417.observe(caster.getWorld() == world);
        return decision417.accept();
    }

    private static boolean canEdit(EarthAbility ability, Block block) {
        var policy = BloodGate.EarthColumnGuard_canEdit;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> TempBlock.loaded(block);
                case 2 -> EarthAbility.getPreventEarthbendingBlocks().contains(block);
                case 3 -> block.getWorld().getWorldBorder().isInside(block.getLocation().add(.5, .5, .5));
                case 4 -> block.isLiquid();
                case 5 -> block.getState() instanceof TileState;
                case 6 -> GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation());
                case 7 -> TempBlock.loaded(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
}
