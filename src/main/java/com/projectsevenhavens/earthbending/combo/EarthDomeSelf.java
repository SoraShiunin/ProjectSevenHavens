package com.projectsevenhavens.earthbending.combo;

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
		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreBinds(this)) {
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
			if (!player.isOnline() || player.isDead() || player.getWorld() != clicked.getWorld()
					|| !clicked.getWorld().isChunkLoaded(clicked.getX() >> 4, clicked.getZ() >> 4)
					|| clicked.getCollisionShape().getBoundingBoxes().isEmpty()
					|| player.getEyeLocation().distanceSquared(clicked.getLocation().add(.5, .5, .5)) > 36
					|| com.projectsevenhavens.region.RegionProtection.isRegionProtected(player, clicked.getLocation(), "EarthDome")
					|| !expected.equals(clicked.getBlockData())) return;
			new EarthDomeSelf(player);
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
		return false;
	}

	@Override
	public long getCooldown() {
		return 0;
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
