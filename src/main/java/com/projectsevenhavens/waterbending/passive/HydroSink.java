package com.projectsevenhavens.waterbending.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
		int[] probes = new int[5];
		boolean toggled = Commands.isToggledForAll;
		int count = BloodRules.spearcast_landing(toggled, toggled
				&& ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"), probes);
		Block block = null, below = null;
		boolean exposed = false;
		for (int i = 0; i < count; i++) {
			switch (probes[i]) {
				case BloodRules.SPEARCAST_OP_LOADED -> {
					final Location feet = player.getLocation();
					final var world = player.getWorld();
					var gate2971 = BloodGate.HydroSink_applyNoFall_gate1.observe(feet.getBlockY() < world.getMinHeight());
					if (gate2971.probe == 2) gate2971 = gate2971.observe(feet.getBlockY() >= world.getMaxHeight());
					if (gate2971.probe == 3) gate2971 = gate2971.observe(!world.isChunkLoaded(feet.getBlockX() >> 4, feet.getBlockZ() >> 4));
					if (gate2971.accept()) return false;
					block = feet.getBlock();
					if (block.getY() > world.getMinHeight()) below = block.getRelative(BlockFace.DOWN);
				}
				case BloodRules.SPEARCAST_OP_ICE_FLOOR -> exposed = exposedSurface(below, Material.ICE);
				case BloodRules.SPEARCAST_OP_SNOW_LAYER -> exposed = exposed || exposedSurface(block, Material.SNOW);
				case BloodRules.SPEARCAST_OP_FEET -> { if (softWaterSurface(player, block, exposed, false)) return true; }
				case BloodRules.SPEARCAST_OP_FLOOR -> { return below != null && softWaterSurface(player, below, false, true); }
			}
		}
		return false;
	}

    private static boolean exposedSurface(final Block block, final Material expected) {
        var gate2972 = BloodGate.HydroSink_exposedSurface_gate1.observe(block == null);
        if (gate2972.probe == 2) gate2972 = gate2972.observe(block.getType() != expected);
        if (gate2972.accept()) return false;
        final TempBlock lease = TempBlock.get(block);
        return lease != null && lease.isExposed();
    }

    private static boolean softWaterSurface(final Player player, final Block block) {
        return softWaterSurface(player, block, false, false);
    }

    private static boolean softWaterSurface(Player player, Block block, boolean exposed, boolean below) {
        var decision1412 = BloodGate.HydroSink_softWaterSurface_decision1.observe(below);
        if (decision1412.probe == 2) decision1412 = decision1412.observe(ElementalAbility.isAir(block.getType()));
        boolean air = decision1412.accept();
        var decision1413 = BloodGate.HydroSink_softWaterSurface_decision2.observe(below);
        if (decision1413.probe == 2) decision1413 = decision1413.observe(air);
        if (decision1413.probe == 3) decision1413 = decision1413.observe(block.getType() == Material.SNOW_BLOCK);
        boolean packed = decision1413.accept();
        var decision1414 = BloodGate.HydroSink_softWaterSurface_decision3.observe(exposed);
        if (decision1414.probe == 2) decision1414 = decision1414.observe(air);
        if (decision1414.probe == 3) decision1414 = decision1414.observe(packed);
        boolean inspect = decision1414.accept();
        var decision1415 = BloodGate.HydroSink_softWaterSurface_decision4.observe(inspect);
        if (decision1415.probe == 2) decision1415 = decision1415.observe(ElementalAbility.isPlant(block));
        boolean plant = decision1415.accept();
        boolean wet = inspect && switch (block.getType()) {
            case WET_SPONGE, MUD, MUDDY_MANGROVE_ROOTS, WATER_CAULDRON -> true;
            default -> false;
        };
        int surface = BloodRules.armswing_surface(exposed, below, air, packed, plant, wet,
                inspect && isWater(block), inspect && isIce(block), inspect && isSnow(block));
        var decision1416 = BloodGate.HydroSink_softWaterSurface_decision5.observe(surface == 1);
        if (decision1416.probe == 2) decision1416 = decision1416.observe(surface == 2);
        if (decision1416.probe == 3) decision1416 = decision1416.observe(WaterAbility.isWaterbendable(player, null, block));
        return decision1416.accept();
    }

	@Override
	public void progress() {}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.HydroSink.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.HydroSink.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.HydroSink.getCooldown;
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
		return com.projectsevenhavens.util.BloodCatalog.HydroSink.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.HydroSink.isProgressable;
	}
}
