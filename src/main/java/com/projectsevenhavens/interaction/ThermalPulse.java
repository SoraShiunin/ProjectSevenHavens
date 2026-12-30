package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.function.BooleanSupplier;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;

/** A single aimed change of temperature. Only the newly crossed part of the ray can interact. */
public final class ThermalPulse {
    public enum Result { MOVING, CONTACT, SURFACE, MISS, BLOCKED }

    private final Location head;
    private final Vector direction;
    private double remaining;
    private final double[] steps = new double[20];
    private Block surface;
    private long updated = CoreAbility.getCurrentTick();

    public ThermalPulse(CoreAbility cast, double range) {
        head = GeneralMethods.getBendingEye(cast.getPlayer()).clone();
        direction = head.getDirection();
        remaining = Double.isFinite(range) ? Math.clamp(range, BloodTuning.Rule_ThermalPulse_Bounds_range_Min, BloodTuning.Rule_ThermalPulse_Bounds_range_Max) : 0;
    }

    public Location head() { return head.clone(); }
    public Block surface() { return surface; }

    public Result advance(CoreAbility cast, ElementalPart part, BooleanSupplier commit) {
        if (updated == CoreAbility.getCurrentTick()) return Result.MOVING;
        updated = CoreAbility.getCurrentTick();
        if (!CastChecks.permitted(cast, head)) return Result.BLOCKED;
        int count = BloodRules.react_thermal(remaining, direction.getX(), direction.getY(), direction.getZ(), steps);
        for (int step = 0; step < count * 5; step += 5) {
            double length = steps[step + 3];
            Location next = head.clone().add(steps[step], steps[step+1], steps[step+2]);
            if (!CastChecks.permitted(cast, next)) return Result.BLOCKED;
            var hit = head.getWorld().rayTraceBlocks(head, direction, length, FluidCollisionMode.ALWAYS, false);
            var gate1610 = BloodGate.ThermalPulse_advance_gate1.observe(hit != null);
            if (gate1610.probe == 2) gate1610 = gate1610.observe(hit.getHitBlock() != null);
            if (gate1610.accept()) {
                surface = hit.getHitBlock();
                if (!CastChecks.permitted(cast, surface.getLocation())) return Result.BLOCKED;
                head.add(hit.getHitPosition().subtract(head.toVector()));
            } else {
                head.add(steps[step], steps[step+1], steps[step+2]);
            }
            remaining = steps[step + 4];
            if (ContactFields.transformSurface(cast, head, surface, part, commit)) return Result.CONTACT;
            if (cast.isRemoved()) return Result.BLOCKED;
            if (surface != null) break;
        }
        Particle trail = part == ElementalPart.FROST ? Particle.SNOWFLAKE
                : part == ElementalPart.FLAME ? Particle.SMALL_FLAME : Particle.CLOUD;
        head.getWorld().spawnParticle(trail, head, 2, .035, .035, .035, .002);
        if (surface != null) return Result.SURFACE;
        return remaining <= 0 ? Result.MISS : Result.MOVING;
    }
}
