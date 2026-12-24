package com.projectsevenhavens.interaction;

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
    private Block surface;
    private long updated = CoreAbility.getCurrentTick();

    public ThermalPulse(CoreAbility cast, double range) {
        head = GeneralMethods.getBendingEye(cast.getPlayer()).clone();
        direction = head.getDirection();
        remaining = Double.isFinite(range) ? Math.clamp(range, 0, 128) : 0;
    }

    public Location head() { return head.clone(); }
    public Block surface() { return surface; }

    public Result advance(CoreAbility cast, ElementalPart part, BooleanSupplier commit) {
        if (updated == CoreAbility.getCurrentTick()) return Result.MOVING;
        updated = CoreAbility.getCurrentTick();
        if (!CastChecks.permitted(cast, head)) return Result.BLOCKED;
        for (int step = 0; step < 4 && remaining > 0; step++) {
            double length = Math.min(.25, remaining);
            Location next = head.clone().add(direction.clone().multiply(length));
            if (!CastChecks.permitted(cast, next)) return Result.BLOCKED;
            var hit = head.getWorld().rayTraceBlocks(head, direction, length, FluidCollisionMode.ALWAYS, false);
            if (hit != null && hit.getHitBlock() != null) {
                surface = hit.getHitBlock();
                if (!CastChecks.permitted(cast, surface.getLocation())) return Result.BLOCKED;
                head.add(hit.getHitPosition().subtract(head.toVector()));
            } else {
                head.add(direction.clone().multiply(length));
            }
            remaining -= length;
            if (ContactFields.transform(cast, head, part, commit)) return Result.CONTACT;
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
