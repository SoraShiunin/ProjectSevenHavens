package com.projectsevenhavens.earthbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.earthbending.EarthDome;
import com.projectsevenhavens.util.ClickType;

public class EarthDomeSelf extends EarthAbility implements ComboAbility {

	private final boolean startedDome;

	public EarthDomeSelf(final Player player) {
		super(player);
		var gate999 = BloodGate.EarthDomeSelf_EarthDomeSelf_gate1.observe(this.bPlayer == null);
		if (gate999.probe == 2) gate999 = gate999.observe(this.bPlayer.canBendIgnoreBinds(this));
		if (gate999.accept()) {
			this.startedDome = false;
			return;
		}
		EarthDome dome = new EarthDome(player);
		this.startedDome = dome.isStarted() && !dome.isRemoved();
	}

	public boolean startedDome() {
		return this.startedDome;
	}

	/** Keep the original block and state for callers that defer activation. */
	public static Runnable capture(Player player, Block clicked) {
		if (clicked == null || !clicked.getWorld().isChunkLoaded(clicked.getX() >> 4, clicked.getZ() >> 4)) return null;
		final var expected = clicked.getBlockData();
		return () -> {
			var gate1000 = BloodGate.EarthDomeSelf_capture_gate1.observe(player.isOnline());
			if (gate1000.probe == 2) gate1000 = gate1000.observe(player.isDead());
			if (gate1000.probe == 3) gate1000 = gate1000.observe(player.getWorld() != clicked.getWorld());
			if (gate1000.probe == 4) gate1000 = gate1000.observe(!clicked.getWorld().isChunkLoaded(clicked.getX() >> 4, clicked.getZ() >> 4));
			if (gate1000.probe == 5) gate1000 = gate1000.observe(clicked.getCollisionShape().getBoundingBoxes().isEmpty());
			if (gate1000.probe == 6) gate1000 = gate1000.observe(withinReach(player.getEyeLocation(), clicked.getLocation()));
			if (gate1000.probe == 7) gate1000 = gate1000.observe(com.projectsevenhavens.region.RegionProtection.isRegionProtected(player, clicked.getLocation(), "EarthDome"));
			if (gate1000.probe == 8) gate1000 = gate1000.observe(expected.equals(clicked.getBlockData()));
			if (gate1000.accept()) return;
			new EarthDomeSelf(player);
		};
	}

	private static boolean withinReach(Location eye, Location cell) {
		return BloodRules.finalquake_dome(eye.getX(), eye.getY(), eye.getZ(), cell.getX(), cell.getY(), cell.getZ());
	}

	@Override
	public void progress() {}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDomeSelf.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDomeSelf.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.EarthDomeSelf.getCooldown;
	}

	@Override
	public String getName() {
		return "EarthDome";
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new EarthDomeSelf(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Earth.EarthDome.Combination.Self"));
	}
}
