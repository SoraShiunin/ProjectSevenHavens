package com.projectsevenhavens.waterbending.combo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.waterbending.WaterSpoutWave;

public class IceWave extends IceAbility implements ComboAbility {


	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private Location origin;
	private WaterSpoutWave parent;
	private boolean committed;
	private long detachedAt = -1;
	private static final Set<UUID> STARTING = new HashSet<>();
	private static final long MAX_DETACHED_TICKS = 12000;

	public IceWave(final Player player) {
		super(player);

		if (bPlayer == null || getAbilities(IceWave.class).size() >= 128 || !STARTING.add(player.getUniqueId())) return;
		try {
			// A detached cast still owns its terrain and delayed hits, but no longer owns input.
			var casts = getAbilities(player, IceWave.class);
			if (casts.size() >= 32 || casts.stream().anyMatch(cast -> !cast.isRemoved() && cast.detachedAt < 0)
					|| !canAttach()) return;
			for (WaterSpoutWave wave : WaterSpoutWave.getType(player, WaterSpoutWave.AbilityType.RELEASE)) {
				if (wave.acceptsIceWave(player)) {
					parent = wave;
					break;
				}
			}
			if (parent == null) return;
			origin = player.getLocation();
			cooldown = getConfig().getLong("Abilities.Water.IceWave.Cooldown");
			start(false);
			if (!isStarted() || isRemoved()) return;
			// Recheck the exact release after start hooks. SHRINK is already a paid WaterSpout.
			if (!canAttach() || isRemoved() || !parent.attachIceWave(this) || !Stamina.spend(this, false)) {
				remove();
				return;
			}
			committed = true;
			refreshCooldown();
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	private boolean canAttach() {
		return bPlayer.canBendIgnoreBindsCooldowns(this) && BendingPlayer.getBendingPlayer(player) == bPlayer
				&& (!bPlayer.isOnCooldown(getName()) || bPlayer.isAvatarState());
	}

	private void refreshCooldown() {
		if (cooldown > 0 && BendingPlayer.getBendingPlayer(player) == bPlayer
				&& bPlayer.getCooldown(getName()) - System.currentTimeMillis() < cooldown) {
			bPlayer.addCooldown(getName(), cooldown);
		}
	}

	@Override
	public String getName() {
		return "IceWave";
	}

	@Override
	public void progress() {
		if (!committed || isRemoved()) return;
		if (!ownsIce(parent) || !bPlayer.canBendIgnoreBindsCooldowns(this) || isRemoved()
				|| detachedAt >= 0 && getCurrentTick() - detachedAt >= MAX_DETACHED_TICKS) {
			remove();
			return;
		}
		if (!parent.maintainIceSpheres() && detachedAt >= 0) remove();
	}

	public void detachRide(WaterSpoutWave ride) {
		if (parent == ride && detachedAt < 0) detachedAt = getCurrentTick();
	}

	public boolean belongsTo(WaterSpoutWave wave) {
		return isStarted() && !isRemoved() && wave != null && parent == wave && player.isOnline() && !player.isDead()
				&& origin != null && origin.getWorld() == player.getWorld() && BendingPlayer.getBendingPlayer(player) == bPlayer;
	}

	public boolean ownsIce(WaterSpoutWave wave) {
		return committed && belongsTo(wave);
	}

	public boolean ownsRide(WaterSpoutWave ride) {
		return detachedAt < 0 && ownsIce(ride) && !ride.isRemoved();
	}

	@Override public boolean consumesSustainedStamina() { return ownsRide(parent); }

	public static boolean canThaw(final Block block) {
		return WaterSpoutWave.canThaw(block);
	}

	public static void thaw(final Block block) {
		WaterSpoutWave.thaw(block);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		WaterSpoutWave owned = parent;
		parent = null;
		super.remove();
		if (owned != null) owned.releaseIceWave(this);
		if (committed && player.isOnline() && !player.isDead() && origin != null && origin.getWorld() == player.getWorld()) refreshCooldown();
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
		return combo.isStarted() && !combo.isRemoved() && combo.committed ? combo : null;
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Water.IceWave.Combination"));
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FROST;
    }
}
