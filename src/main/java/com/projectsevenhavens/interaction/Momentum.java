package com.projectsevenhavens.interaction;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.WeakHashMap;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;

/** A brief, single-use horizontal impulse passed between independent movement actions. */
public final class Momentum {
    private Momentum() {}
    private record Glide(long tick, UUID world, Vector from, double x, double z) {}
    private static final WeakHashMap<Player, Glide> LAST = new WeakHashMap<>();

    public static void carry(Player player, Vector accepted) {
        var gate1579 = BloodGate.Momentum_carry_gate1.observe(Reaction.CARRY_MOMENTUM.enabled());
        if (gate1579.probe == 2) gate1579 = gate1579.observe(Double.isFinite(accepted.lengthSquared()));
        if (gate1579.accept()) {
            LAST.remove(player);
            return;
        }
        LAST.put(player, new Glide(CoreAbility.getCurrentTick(), player.getWorld().getUID(),
                player.getLocation().toVector(), accepted.getX(), accepted.getZ()));
    }

    public static Vector launch(Player player, Vector impulse) {
        Glide glide = LAST.remove(player);
        var gate1580 = BloodGate.Momentum_launch_gate1.observe(glide == null);
        if (gate1580.probe == 2) gate1580 = gate1580.observe(Reaction.CARRY_MOMENTUM.enabled());
        if (gate1580.probe == 3) gate1580 = gate1580.observe(player.getWorld().getUID().equals(glide.world));
        if (gate1580.accept()) return impulse;
        double[] motion = {impulse.getX(), impulse.getY(), impulse.getZ()};
        if (!BloodRules.contact_launch(CoreAbility.getCurrentTick(), glide.tick,
                player.getLocation().toVector().distanceSquared(glide.from), glide.x, glide.z, motion)) return impulse;
        return impulse.clone().setX(motion[0]).setY(motion[1]).setZ(motion[2]);
    }

    public static void clear(Player player) { LAST.remove(player); }
}
