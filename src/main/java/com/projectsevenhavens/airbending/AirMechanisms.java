package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.Collection;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Switch;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.event.block.BlockRedstoneEvent;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.util.TempBlock;

/** Applies a gust's interaction once to each native block mechanism. */
final class AirMechanisms {
    private AirMechanisms() {}

    /** Give protection plugins a veto, then recheck the original cell and live cast after callbacks. */
    static boolean mayBreak(CoreAbility ability, Block block) {
        return mayBreak(ability, block, false);
    }

    static boolean mayHarvest(CoreAbility ability, Block block) {
        return mayBreak(ability, block, true);
    }

    private static boolean mayBreak(CoreAbility ability, Block block, boolean harvest) {
        if (!canEdit(ability, block)) return false;
        var before = block.getBlockData();
        var caster = ability.getPlayer().getLocation();
        var event = new org.bukkit.event.block.BlockBreakEvent(block, ability.getPlayer());
        event.setDropItems(harvest);
        event.setExpToDrop(0);
        Bukkit.getPluginManager().callEvent(event);
        var decision112 = BloodGate.AirMechanisms_mayBreak_decision1.observe(event.isCancelled());
        if (decision112.probe == 2) decision112 = decision112.observe(harvest);
        if (decision112.probe == 3) decision112 = decision112.observe(event.isDropItems());
        if (decision112.probe == 4) decision112 = decision112.observe(canEdit(ability, block));
        if (decision112.probe == 5) decision112 = decision112.observe(caster.getWorld() == ability.getPlayer().getWorld());
        if (decision112.probe == 6) decision112 = decision112.observe(caster.distanceSquared(ability.getPlayer().getLocation()) < .000001);
        if (decision112.probe == 7) decision112 = decision112.observe(before.equals(block.getBlockData()));
        return decision112.accept();
    }

    static void harden(CoreAbility ability, Block block) {
        harden(ability, block, TempBlock.terrainRecoveryTime());
    }

    static void harden(CoreAbility ability, Block block, long lifetime) {
    	if (block.getType() != org.bukkit.Material.LAVA || TempBlock.isTempBlock(block)
    			|| !(block.getBlockData() instanceof org.bukkit.block.data.Levelled level)) return;
    	var stone = level.getLevel() == 0 ? org.bukkit.Material.OBSIDIAN : org.bukkit.Material.COBBLESTONE;
    	var layer = new TempBlock(block, stone.createBlockData(), lifetime, ability);
    	if (layer.isExposed()) com.projectsevenhavens.earthbending.EarthLayers.settled(layer);
    }

    static boolean extinguish(CoreAbility ability, Block block) {
        return TerrainReactions.consumeFlame(ability, block,
                Reaction.AIR_EXTINGUISHES_FIRE);
    }

    static void activate(CoreAbility ability, Block block, Collection<Block> touched, boolean doors, boolean levers, boolean buttons) {
        var decision113 = BloodGate.AirMechanisms_activate_decision1.observe(BloodTuning.Quota_AirMechanisms_touched.admit(touched.size()));
        if (decision113.probe == 2) decision113 = decision113.observe(touched.contains(block));
        if (decision113.probe == 3) decision113 = decision113.observe(canEdit(ability, block));
        if (decision113.accept()) return;
        var data = block.getBlockData();
        if (doors && data instanceof Door door && Tag.WOODEN_DOORS.isTagged(block.getType())) {
            int offset = door.getHalf() == Bisected.Half.TOP ? -1 : 1;
            Block other = block.getRelative(0, offset, 0);
            if (!canEdit(ability, other) || other.getType() != block.getType()
                    || !(other.getBlockData() instanceof Door half)) return;
            int desired = BloodRules.breeze_door(half.getHalf() != door.getHalf(), half.getFacing() == door.getFacing(),
                    half.getHinge() == door.getHinge(), door.isOpen(), half.isOpen());
            if (desired < 0) return;
            boolean open = desired != 0;
            door.setOpen(open);
            half.setOpen(open);
            block.setBlockData(door, false);
            other.setBlockData(half, false);
            touched.add(block);
            touched.add(other);
            block.getWorld().playSound(block.getLocation(), open ? Sound.BLOCK_WOODEN_DOOR_OPEN : Sound.BLOCK_WOODEN_DOOR_CLOSE, .5f, 1);
            return;
        }
        if (doors && data instanceof TrapDoor trap && Tag.WOODEN_TRAPDOORS.isTagged(block.getType())) {
            trap.setOpen(!trap.isOpen());
            block.setBlockData(trap);
            touched.add(block);
            block.getWorld().playSound(block.getLocation(), trap.isOpen() ? Sound.BLOCK_WOODEN_TRAPDOOR_OPEN : Sound.BLOCK_WOODEN_TRAPDOOR_CLOSE, .5f, 1);
            return;
        }
        if (!(data instanceof Switch control)) return;
        boolean button = Tag.BUTTONS.isTagged(block.getType());
        int state = BloodRules.breeze_switch(button, block.getType() == Material.LEVER, buttons, levers, control.isPowered());
        if (state < 0) return;
        boolean powered = state != 0;
        var gate166 = BloodGate.AirMechanisms_activate_gate1.observe(redstone(block, control, powered));
        if (gate166.probe == 2) gate166 = gate166.observe(canEdit(ability, block));
        if (gate166.accept()) return;
        control.setPowered(powered);
        block.setBlockData(control);
        touched.add(block);
        var decision114 = BloodGate.AirMechanisms_activate_decision2.observe(block.getType() == Material.STONE_BUTTON);
        if (decision114.probe == 2) decision114 = decision114.observe(block.getType() == Material.POLISHED_BLACKSTONE_BUTTON);
        boolean stone = decision114.accept();
        Sound start = button ? stone ? Sound.BLOCK_STONE_BUTTON_CLICK_ON : Sound.BLOCK_WOODEN_BUTTON_CLICK_ON : Sound.BLOCK_LEVER_CLICK;
        block.getWorld().playSound(block.getLocation(), start, .5f, 1);
        if (!button) return;
        Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
            var gate167 = BloodGate.AirMechanisms_activate_gate2.observe(!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4));
            if (gate167.probe == 2) gate167 = gate167.observe(TempBlock.isTempBlock(block));
            if (gate167.probe == 3) gate167 = gate167.observe(block.getBlockData().equals(control));
            if (gate167.probe == 4) gate167 = gate167.observe(redstone(block, control, false));
            if (gate167.accept()) return;
            control.setPowered(false);
            block.setBlockData(control);
            block.getWorld().playSound(block.getLocation(), stone ? Sound.BLOCK_STONE_BUTTON_CLICK_OFF : Sound.BLOCK_WOODEN_BUTTON_CLICK_OFF, .5f, 1);
        }, stone ? 20 : 30);
    }

    private static boolean redstone(Block block, Switch data, boolean powered) {
        var event = new BlockRedstoneEvent(block, data.isPowered() ? 15 : 0, powered ? 15 : 0);
        Bukkit.getPluginManager().callEvent(event);
        var decision115 = BloodGate.AirMechanisms_redstone_decision1.observe((event.getNewCurrent() > 0) == powered);
        if (decision115.probe == 2) decision115 = decision115.observe(block.getBlockData().equals(data));
        return decision115.accept();
    }

    private static boolean canEdit(CoreAbility ability, Block block) {
        var policy = BloodGate.AirMechanisms_canEdit;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> ability.isRemoved();
                case 2 -> ability.getPlayer().isOnline();
                case 3 -> ability.getPlayer().getWorld() == block.getWorld();
                case 4 -> AirMovementRoute.loaded(block.getLocation());
                case 5 -> TempBlock.isTempBlock(block);
                case 6 -> GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
}
