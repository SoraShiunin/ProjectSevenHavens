package com.projectsevenhavens.airbending;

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
        return !event.isCancelled() && (!harvest || event.isDropItems()) && canEdit(ability, block)
                && caster.getWorld() == ability.getPlayer().getWorld()
                && caster.distanceSquared(ability.getPlayer().getLocation()) < .000001
                && before.equals(block.getBlockData());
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
        if (touched.size() >= 192 || touched.contains(block) || !canEdit(ability, block)) return;
        var data = block.getBlockData();
        if (doors && data instanceof Door door && Tag.WOODEN_DOORS.isTagged(block.getType())) {
            int offset = door.getHalf() == Bisected.Half.TOP ? -1 : 1;
            Block other = block.getRelative(0, offset, 0);
            if (!canEdit(ability, other) || other.getType() != block.getType()
                    || !(other.getBlockData() instanceof Door half) || half.getHalf() == door.getHalf()
                    || half.getFacing() != door.getFacing() || half.getHinge() != door.getHinge()
                    || half.isOpen() != door.isOpen()) return;
            boolean open = !door.isOpen();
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
        if (button ? !buttons || control.isPowered() : !levers || block.getType() != Material.LEVER) return;
        boolean powered = !control.isPowered();
        if (!redstone(block, control, powered) || !canEdit(ability, block)) return;
        control.setPowered(powered);
        block.setBlockData(control);
        touched.add(block);
        boolean stone = block.getType() == Material.STONE_BUTTON || block.getType() == Material.POLISHED_BLACKSTONE_BUTTON;
        Sound start = button ? stone ? Sound.BLOCK_STONE_BUTTON_CLICK_ON : Sound.BLOCK_WOODEN_BUTTON_CLICK_ON : Sound.BLOCK_LEVER_CLICK;
        block.getWorld().playSound(block.getLocation(), start, .5f, 1);
        if (!button) return;
        Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
            if (!block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)
                    || TempBlock.isTempBlock(block) || !block.getBlockData().equals(control) || !redstone(block, control, false)) return;
            control.setPowered(false);
            block.setBlockData(control);
            block.getWorld().playSound(block.getLocation(), stone ? Sound.BLOCK_STONE_BUTTON_CLICK_OFF : Sound.BLOCK_WOODEN_BUTTON_CLICK_OFF, .5f, 1);
        }, stone ? 20 : 30);
    }

    private static boolean redstone(Block block, Switch data, boolean powered) {
        var event = new BlockRedstoneEvent(block, data.isPowered() ? 15 : 0, powered ? 15 : 0);
        Bukkit.getPluginManager().callEvent(event);
        return (event.getNewCurrent() > 0) == powered && block.getBlockData().equals(data);
    }

    private static boolean canEdit(CoreAbility ability, Block block) {
        return !ability.isRemoved() && ability.getPlayer().isOnline() && ability.getPlayer().getWorld() == block.getWorld()
                && AirMovementRoute.loaded(block.getLocation()) && !TempBlock.isTempBlock(block)
                && !GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation());
    }
}
