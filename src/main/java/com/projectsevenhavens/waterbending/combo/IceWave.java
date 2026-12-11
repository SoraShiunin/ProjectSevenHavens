package com.projectsevenhavens.waterbending.combo;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterSpoutWave;

public class IceWave extends IceAbility implements ComboAbility {

	private static final Map<Block, TempBlock> FROZEN_BLOCKS = new ConcurrentHashMap<>();

	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private Location origin;
	private WaterSpoutWave attachedWave;

	public IceWave(final Player player) {
		super(player);

		if (!hasAbility(player, WaterSpoutWave.class) || hasAbility(player, IceWave.class)) {
			return;
		}

		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			return;
		}

		if (this.bPlayer.isOnCooldown("IceWave") && !this.bPlayer.isAvatarState()) {
			this.remove();
			return;
		}

		this.cooldown = getConfig().getLong("Abilities.Water.IceWave.Cooldown");

		this.start();
	}

	@Override
	public String getName() {
		return "IceWave";
	}

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline()) {
			this.remove();
			return;
		}

		if (this.attachedWave == null) {
			final var rides = WaterSpoutWave.getType(this.player, WaterSpoutWave.AbilityType.RELEASE);
			if (rides.isEmpty()) {
				// PSH's combo can be queued during the release gesture, before the ride progresses.
				if (!hasAbility(this.player, WaterSpoutWave.class)) this.remove();
				return;
			}
			final WaterSpoutWave wave = rides.get(0);
			if (wave.isRemoved() || wave.isIceWave()) {
				this.remove();
				return;
			}
			this.bPlayer.addCooldown("IceWave", this.cooldown);
			this.origin = this.player.getLocation();
			this.attachedWave = wave;
			wave.setIceWave(true);
		} else if (this.attachedWave.isRemoved() && !this.attachedWave.maintainIceSpheres()) {
			this.remove();
		}
	}

	public static boolean canThaw(final Block block) {
		return FROZEN_BLOCKS.containsKey(block);
	}

	public static void thaw(final Block block) {
		if (FROZEN_BLOCKS.containsKey(block)) {
			FROZEN_BLOCKS.get(block).revertBlock();
			FROZEN_BLOCKS.remove(block);
		}
	}

	@Override
	public void remove() {
		super.remove();
        if (attachedWave != null) {
            for (TempBlock ice : WaterSpoutWave.getFrozenBlocks().values()) {
                if (ice.getAbility().orElse(null) == attachedWave) ice.revertBlock();
            }
        }
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	@Override
	public Location getLocation() {
		return this.origin;
	}

	public void setLocation(final Location location) {
		this.origin = location;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new IceWave(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Water.IceWave.Combination"));
	}
}
