package com.projectsevenhavens.waterbending.combo;

import java.util.ArrayList;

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


	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private Location origin;
	private WaterSpoutWave attachedWave;
    private WaterSpoutWave reservedWave;
    private boolean attaching;
    private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
    // Maximum configured radius is eight and SHRINK removes 0.20 per tick.
    private static final long SHRINK_LIMIT = 40;

	public IceWave(final Player player) {
		super(player);

        if (bPlayer == null || hasAbility(player, IceWave.class) || getAbilities(IceWave.class).size() >= 128
                || !STARTING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBendIgnoreBindsCooldowns(this)
                    || bPlayer.isOnCooldown("IceWave") && !bPlayer.isAvatarState()) return;
            for (WaterSpoutWave wave : WaterSpoutWave.getType(player, WaterSpoutWave.AbilityType.RELEASE)) {
                if (wave.acceptsIceWave(player)) {
                    reservedWave = wave;
                    break;
                }
            }
            if (reservedWave == null) return;
            origin = player.getLocation();
            cooldown = getConfig().getLong("Abilities.Water.IceWave.Cooldown");
            start(false);
            if (isStarted() && !isRemoved()) progress();
        } finally {
            STARTING.remove(player.getUniqueId());
        }
    }

	@Override
	public String getName() {
		return "IceWave";
	}

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline() || !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| origin != null && origin.getWorld() != player.getWorld()) {
			this.remove();
			return;
		}

        if (this.attachedWave == null) {
            if (attaching || isRemoved()) return;
            WaterSpoutWave wave = reservedWave;
            if (wave == null || getRunningTicks() > SHRINK_LIMIT || !wave.acceptsIceWave(player)
                    || isRemoved() || bPlayer.isOnCooldown("IceWave") && !bPlayer.isAvatarState()) {
                if (!isRemoved()) remove();
                return;
            }
            if (wave.getAnimation() == WaterSpoutWave.AnimateState.SHRINK) return;
            attaching = true;
            try {
                if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)
                        || isRemoved() || !wave.acceptsIceWave(player) || isRemoved()) {
                    if (!isRemoved()) remove();
                    return;
                }
                attachedWave = wave;
                reservedWave = null;
                wave.setIceWave(true);
                bPlayer.addCooldown("IceWave", cooldown);
            } finally {
                attaching = false;
            }
		} else {
			WaterSpoutWave ride = attachedWave;
			boolean pending = ride.maintainIceSpheres();
			if (!pending && ride.isRemoved() && attachedWave == ride) remove();
		}
	}

	public boolean ownsRide(WaterSpoutWave ride) {
		return !isRemoved() && attachedWave == ride && origin != null && origin.getWorld() == player.getWorld();
	}

	@Override public boolean consumesSustainedStamina() { return attachedWave != null && !attachedWave.isRemoved(); }

	public static boolean canThaw(final Block block) {
		return WaterSpoutWave.canThaw(block);
	}

	public static void thaw(final Block block) {
		WaterSpoutWave.thaw(block);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		reservedWave = null;
		WaterSpoutWave owned = attachedWave;
		attachedWave = null;
		if (owned != null) owned.setIceWave(false);
		super.remove();
		if (owned != null) {
			for (TempBlock ice : WaterSpoutWave.getFrozenBlocks().values()) {
				if (ice.getAbility().orElse(null) == owned)
					com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(ice);
			}
			if (player.isOnline() && !player.isDead() && origin != null && origin.getWorld() == player.getWorld()
					&& cooldown > 0 && !hasAbility(player, IceWave.class)) bPlayer.addCooldown("IceWave", cooldown);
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
	public IceWave createNewComboInstance(final Player player) {
        IceWave combo = new IceWave(player);
        return combo.isStarted() && !combo.isRemoved()
                && (combo.attachedWave != null || combo.reservedWave != null) ? combo : null;
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Water.IceWave.Combination"));
	}
}
