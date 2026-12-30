package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.util.BlockSource;

/** A visible face locked in world space. Keep the effect just outside the supporting shape. */
public record SurfaceMark(Block block, BlockData data, BlockFace face, Location point) {
    public static SurfaceMark aim(CoreAbility cast, double range) {
        return aim(cast, range, false);
    }

    public static SurfaceMark aim(CoreAbility cast, double range, boolean conductors) {
        Player player = cast.getPlayer();
        Block block = BlockSource.aimed(player, range);
        var gate1598 = BloodGate.SurfaceMark_aim_gate1.observe(block == null);
        if (gate1598.probe == 2) gate1598 = gate1598.observe(CastChecks.permitted(cast, block.getLocation()));
        if (gate1598.accept()) return null;
        var decision815 = BloodGate.SurfaceMark_aim_decision1.observe(conductors);
        if (decision815.probe == 2) decision815 = decision815.observe(com.projectsevenhavens.ability.ElementalAbility.isWater(block));
        boolean water = decision815.accept();
        int surface = BloodRules.impact_surface(block.getType().isSolid(), conductors, water,
                block.getType() == org.bukkit.Material.LIGHTNING_ROD);
        if (surface == 0) return null;
        Location eye = GeneralMethods.getBendingEye(player);
        var hit = block.rayTrace(eye, eye.getDirection(), range, surface == 2 ? FluidCollisionMode.ALWAYS : FluidCollisionMode.NEVER);
        var gate1599 = BloodGate.SurfaceMark_aim_gate2.observe(hit == null);
        if (gate1599.probe == 2) gate1599 = gate1599.observe(hit.getHitBlockFace() == null);
        if (gate1599.accept()) return null;
        BlockFace face = hit.getHitBlockFace();
        Location point = hit.getHitPosition().toLocation(eye.getWorld()).add(face.getDirection().multiply(.04));
        return clear(cast, eye, point) ? new SurfaceMark(block, block.getBlockData(), face, point) : null;
    }

    public boolean sameFace(SurfaceMark other) {
        var policy = BloodGate.SurfaceMark_sameFace;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> other != null;
                case 2 -> face == other.face;
                case 3 -> block.equals(other.block);
                case 4 -> data.equals(other.data);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public boolean anchored(CoreAbility cast) {
        var policy = BloodGate.SurfaceMark_anchored;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(cast, block.getLocation());
                case 2 -> CastChecks.permitted(cast, point);
                case 3 -> block.getBlockData().equals(data);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public boolean intact(CoreAbility cast) {
        var policy = BloodGate.SurfaceMark_intact;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> anchored(cast);
                case 2 -> AirMovementRoute.clear(cast, point, face.getDirection().multiply(.005), .005);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public boolean visible(CoreAbility cast, double range) {
        if (!intact(cast)) return false;
        Location eye = GeneralMethods.getBendingEye(cast.getPlayer());
        var decision816 = BloodGate.SurfaceMark_visible_decision1.observe(eye.distanceSquared(point) <= range * range);
        if (decision816.probe == 2) decision816 = decision816.observe(clear(cast, eye, point));
        return decision816.accept();
    }

    public static boolean clear(CoreAbility cast, Location from, Location to) {
        if (from.getWorld() != to.getWorld()) return false;
        if (from.distanceSquared(to) < .000001) return CastChecks.permitted(cast, from);
        return SourceExit.clear(cast, from, to, 0);
    }

    public static boolean grounded(Player player) {
        if (!BloodRules.impact_ground(player.isOnGround(), player.isInsideVehicle(), player.isGliding(), player.isFlying(),
                player.isSwimming(), player.isInWater(), player.isClimbing())) return false;
        Location feet = player.getLocation();
        Location below = feet.clone().subtract(0, .05, 0);
        var decision817 = BloodGate.SurfaceMark_grounded_decision1.observe(BlockSource.loaded(below));
        if (decision817.probe == 2) decision817 = decision817.observe(below.getBlock().getType().isSolid());
        if (decision817.probe == 3) decision817 = decision817.observe(Math.abs(GeneralMethods.collisionTop(below.getBlock(), feet) - feet.getY()) < .06);
        return decision817.accept();
    }
}
