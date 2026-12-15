package com.projectsevenhavens.interaction;

import java.util.WeakHashMap;
import java.util.UUID;

import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;

/** A brief, single-use horizontal impulse passed between independent movement actions. */
public final class Momentum {
    private Momentum() {}
    private record Glide(long tick, UUID world, Vector from, Vector motion) {}
    private static final WeakHashMap<Player, Glide> LAST = new WeakHashMap<>();

    public static void carry(Player player, Vector accepted) {
        if (!Reaction.CARRY_MOMENTUM.enabled() || !Double.isFinite(accepted.lengthSquared())) {
            LAST.remove(player);
            return;
        }
        Vector horizontal = accepted.clone().setY(0);
        if (horizontal.lengthSquared() > 1) horizontal.normalize();
        LAST.put(player, new Glide(CoreAbility.getCurrentTick(), player.getWorld().getUID(),
                player.getLocation().toVector(), horizontal));
    }

    public static Vector launch(Player player, Vector impulse) {
        Glide glide = LAST.remove(player);
        if (glide == null || !Reaction.CARRY_MOMENTUM.enabled() || !player.getWorld().getUID().equals(glide.world)
                || CoreAbility.getCurrentTick() - glide.tick > 10 || CoreAbility.getCurrentTick() < glide.tick
                || player.getLocation().toVector().distanceSquared(glide.from) > 25) return impulse;
        Vector combined = impulse.clone().add(glide.motion);
        return combined.lengthSquared() > 25 ? combined.normalize().multiply(5) : combined;
    }

    public static void clear(Player player) { LAST.remove(player); }
}
