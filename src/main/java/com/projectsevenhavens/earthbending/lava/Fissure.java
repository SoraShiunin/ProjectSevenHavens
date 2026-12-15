package com.projectsevenhavens.earthbending.lava;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.wilds.Wilds;

/** A single shallow cut. Each deliberate tap adds one connected strip on both sides. */
public final class Fissure extends LavaFront {
    private record Edge(Block prior, Source next) {}
    private record Boundary(Block block, int sign) {}
    private final ArrayDeque<Edge> widening = new ArrayDeque<>();
    private final List<Boundary> sides = new ArrayList<>();
    private int width;

    public Fissure(Player player) {
        super(player, true);
        open();
    }

    @Override protected void advance(Source row) {
        sides.add(new Boundary(row.block(), -1));
        sides.add(new Boundary(row.block(), 1));
    }

    void tap() {
        if (!formed() || !maintain(true)) return;
        if (width >= Math.min(7, Wilds.ticks(this, "max-width", 7))) {
            Block target = BlockSource.aimed(player, 10);
            if (target != null && owned(target) && CastChecks.permitted(this, center(target))) closeFront();
            return;
        }
        width++;
        // Keep the two edges separate, even when a sloped or denied cell stops one of them.
        List<Boundary> previous = List.copyOf(sides);
        sides.clear();
        for (Boundary edge : previous) {
            Source next = adjacent(edge.block, sideX() * edge.sign, sideZ() * edge.sign);
            if (next == null || isRemoved()) continue;
            widening.addLast(new Edge(edge.block, next));
            sides.add(new Boundary(next.block(), edge.sign));
        }
    }

    @Override public void remove() {
        super.remove();
        widening.clear();
        sides.clear();
    }

    @Override protected void widen() {
        for (int n = 0; n < 2 && !widening.isEmpty() && !isRemoved(); n++) {
            Edge edge = widening.removeFirst();
            if (owned(edge.prior)) melt(edge.next);
        }
    }

    @Override double contactDamage(Block block) { return number("lava-damage", 4, 0, 100); }
    @Override public String getName() { return "Fissure"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 4000); }
    @Override public boolean isSneakAbility() { return true; }
}
