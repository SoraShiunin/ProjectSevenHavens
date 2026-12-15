package com.projectsevenhavens.earthbending.lava;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.wilds.Wilds;

/** A moving three-cell crest followed by a shallow pool and a gradual stone cooling front. */
public final class LavaFlux extends LavaFront {
    public LavaFlux(Player player) {
        super(player, false);
        open();
    }

    @Override protected void advance(Source row) {
        boolean wave = Wilds.flag(this, "wave", true);
        double damage = contactDamage(row.block());
        crest(row, wave, damage);
        for (int sign : new int[] { -1, 1 }) {
            Source lane = adjacent(row.block(), sideX() * sign, sideZ() * sign);
            if (melt(lane)) crest(lane, wave, damage);
        }
    }

    @Override double contactDamage(Block block) { return number("damage", 1, 0, 100); }
    @Override public String getName() { return "LavaFlux"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 2000); }
    @Override public boolean isSneakAbility() { return false; }
}
