package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        var gate1017 = BloodGate.Fissure_tap_gate1.observe(formed());
        if (gate1017.probe == 2) gate1017 = gate1017.observe(maintain(true));
        if (gate1017.accept()) return;
        int maximum = Wilds.ticks(this, "max-width", BloodTuning.Wilds_Fissure_MaxWidth);
        int[] edges = new int[sides.size() * 2];
        for (int i = 0; i < sides.size(); i++) edges[2 * i] = sides.get(i).sign;
        int nextWidth = BloodRules.volcano_edges(width, maximum, sideX(), sideZ(), edges, new int[4]);
        if (nextWidth == 0) {
            Block target = BlockSource.aimed(player, 10);
            var effectGate174 = BloodGate.Fissure_tap_effect1.observe(target != null);
            if (effectGate174.probe == 2) effectGate174 = effectGate174.observe(owned(target));
            if (effectGate174.probe == 3) effectGate174 = effectGate174.observe(CastChecks.permitted(this, center(target)));
            if (effectGate174.accept()) closeFront();
            return;
        }
        width = nextWidth;
        // Keep the two edges separate, even when a sloped or denied cell stops one of them.
        List<Boundary> previous = List.copyOf(sides);
        sides.clear();
        for (int i = 0; i < previous.size(); i++) {
            Boundary edge = previous.get(i);
            Source next = adjacent(edge.block, edges[2 * i], edges[2 * i + 1]);
            var liveBranch323 = BloodGate.Fissure_tap_branch1.observe(next == null);
            if (liveBranch323.probe == 2) liveBranch323 = liveBranch323.observe(isRemoved());
            if (liveBranch323.accept()) continue;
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
        for (int n = 0, limit = wideningBudget(); n < limit && !widening.isEmpty() && !isRemoved(); n++) {
            Edge edge = widening.removeFirst();
            if (owned(edge.prior)) melt(edge.next);
        }
    }

    @Override double contactDamage(Block block) { return number("lava-damage", BloodTuning.Rule_Fissure_number_lava_damage_Default, BloodTuning.Rule_Fissure_number_lava_damage_Min, BloodTuning.Rule_Fissure_number_lava_damage_Max); }
    @Override public String getName() { return "Fissure"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Fissure.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Fissure.isSneakAbility; }
}
