package com.projectsevenhavens.waterbending.passive;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.TempBlock;

public class HydroSink extends WaterAbility implements PassiveAbility {
	public HydroSink(final Player player) {
		super(player);
	}

	public static boolean applyNoFall(final Player player) {
		if (Commands.isToggledForAll && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending")) {
			return false;
		}

		final Location feet = player.getLocation();
		final var world = player.getWorld();
		if (feet.getBlockY() < world.getMinHeight() || feet.getBlockY() >= world.getMaxHeight()
				|| !world.isChunkLoaded(feet.getBlockX() >> 4, feet.getBlockZ() >> 4)) return false;
		final Block block = feet.getBlock();
		final Block below = block.getY() > world.getMinHeight() ? block.getRelative(BlockFace.DOWN) : null;
		if (exposedSurface(below, Material.ICE) || exposedSurface(block, Material.SNOW)
				|| softWaterSurface(player, block)) return true;
		return below != null && (ElementalAbility.isAir(below.getType()) || below.getType() == Material.SNOW_BLOCK
				|| softWaterSurface(player, below));
	}

    private static boolean exposedSurface(final Block block, final Material expected) {
        if (block == null || block.getType() != expected) return false;
        final TempBlock lease = TempBlock.get(block);
        return lease != null && lease.isExposed();
    }

    private static boolean softWaterSurface(final Player player, final Block block) {
        if (ElementalAbility.isPlant(block)) return false;
        return switch (block.getType()) {
            case WET_SPONGE, MUD, MUDDY_MANGROVE_ROOTS, WATER_CAULDRON -> true;
            default -> isWater(block) || (isIce(block) || isSnow(block)) && WaterAbility.isWaterbendable(player, null, block);
        };
    }

	@Override
	public void progress() {}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	@Override
	public long getCooldown() {
		return 0;
	}

	@Override
	public String getName() {
		return "HydroSink";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isInstantiable() {
		return false;
	}

	@Override
	public boolean isProgressable() {
		return false;
	}
}
