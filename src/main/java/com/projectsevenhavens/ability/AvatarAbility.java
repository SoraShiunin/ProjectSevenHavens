package com.projectsevenhavens.ability;

import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;

public abstract class AvatarAbility extends ElementalAbility {

	public AvatarAbility(final Player player) {
		super(player);
	}

	@Override
	public boolean isIgniteAbility() {
		return false;
	}

	@Override
	public boolean isExplosiveAbility() {
		return false;
	}

	@Override
	public final Element getElement() {
		return Element.AVATAR;
	}

	public static void playAvatarSound(final Location loc) {
		if (ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.PlaySound")) {
			final float volume = (float) ConfigManager.avatarStateConfig.get().getDouble("AvatarState.Sound.Volume");
			final float pitch = (float) ConfigManager.avatarStateConfig.get().getDouble("AvatarState.Sound.Pitch");

			Sound sound = Sound.BLOCK_BEACON_ACTIVATE;

			try {
				String configured = ConfigManager.avatarStateConfig.get().getString("AvatarState.Sound.Sound", "block.beacon.activate");
				org.bukkit.NamespacedKey key = org.bukkit.NamespacedKey.fromString(configured);
				Sound registered = key == null ? null : org.bukkit.Registry.SOUNDS.get(key);
				sound = registered == null ? Sound.valueOf(configured) : registered;
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'AvatarState.Sound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	/**
	 * Determines whether the ability requires the user to be an avatar in order
	 * to be able to use it. Set this to <code>false</code> for moves that should be
	 * able to be used without players needing to have the avatar element
	 */
	public boolean requireAvatar() {
		return true;
	}

}
