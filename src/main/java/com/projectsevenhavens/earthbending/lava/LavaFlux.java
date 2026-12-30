package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        double[] plan = new double[5];
        int count = BloodRules.melting_flux(Wilds.flag(this, "wave", BloodTuning.Wilds_LavaFlux_Wave),
                Wilds.number(this, "damage", BloodTuning.Rule_LavaFlux_Wilds_number_damage_Default), plan);
        int[] offsets = new int[4];
        int side = 0;
        for (int i = 0; i < count; i++) {
            switch ((int) plan[i+2]) {
                case BloodRules.MELTING_OP_CENTER -> {
                    crest(row, plan[0] != 0, plan[1]);
                    BloodRules.melt_lanes(0, 1, sideX(), sideZ(), offsets);
                }
                case BloodRules.MELTING_OP_LANE -> {
                    Source lane = adjacent(row.block(), offsets[side], offsets[side+1]);
                    side += 2;
                    if (melt(lane)) crest(lane, plan[0] != 0, plan[1]);
                }
            }
        }
    }

    @Override double contactDamage(Block block) { return number("damage", BloodTuning.Rule_LavaFlux_number_damage_Default, BloodTuning.Rule_LavaFlux_number_damage_Min, BloodTuning.Rule_LavaFlux_number_damage_Max); }
    @Override public String getName() { return "LavaFlux"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.LavaFlux.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LavaFlux.isSneakAbility; }
}
