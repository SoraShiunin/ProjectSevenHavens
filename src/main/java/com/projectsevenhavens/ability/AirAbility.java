package com.projectsevenhavens.ability;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.airbending.Suffocate;
import org.bukkit.inventory.ItemStack;

public abstract class AirAbility extends ElementalAbility {

	private static final Particle.DustOptions WHITE_DUST = new Particle.DustOptions(Color.WHITE, 1.0f);
	private static final Particle.DustTransition WHITE_FADE = new Particle.DustTransition(Color.WHITE, Color.WHITE, 1.0f);
	private static final Particle.Spell WHITE_SPELL = new Particle.Spell(Color.WHITE, 1.0f);

	public AirAbility(final Player player) {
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
	public Element getElement() {
		return Element.AIR;
	}

	/**
	 * Breaks a breathbendng hold on an entity or one a player is inflicting on
	 * an entity.
	 *
	 * @param entity The entity to be acted upon
	 */
	public static void breakBreathbendingHold(final Entity entity) {
		if (Suffocate.isBreathbent(entity)) {
			Suffocate.breakSuffocate(entity);
			return;
		}

		if (entity instanceof Player) {
			final Player player = (Player) entity;
			if (Suffocate.isChannelingSphere(player)) {
				Suffocate.remove(player);
			}
		}
	}

	/**
	 * Gets the Air Particles from the config.
	 *
	 * @return Config specified ParticleEffect
	 */
	public static Particle getAirbendingParticles() {
		final String particle = getConfig().getString("Properties.Air.Particles").toUpperCase();

		try {
			return Particle.valueOf(particle);
		} catch (IllegalArgumentException e) {
			ProjectSevenHavens.log.warning("Your current value for 'Properties.Air.Particles' is not valid. Returning to the default EFFECT particle.");
			return Particle.EFFECT;
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 * <p>
	 * Checks whether a location is within an AirShield.
	 *
	 * @param loc The location to check
	 * @return true If the location is inside an AirShield.
	 */
	@Deprecated
	public static boolean isWithinAirShield(final Location loc) {
		final List<String> list = new ArrayList<String>();
		list.add("AirShield");
		return GeneralMethods.blockAbilities(null, list, loc, 0);
	}

	/**
	 * Plays an integer amount of air particles in a location.
	 *
	 * @param loc The location to use
	 * @param amount The amount of particles
	 */
	public static void playAirbendingParticles(final Location loc, final int amount) {
		playAirbendingParticles(loc, amount, Math.random(), Math.random(), Math.random());
	}

	/**
	 * Plays an integer amount of air particles in a location with a given
	 * xOffset, yOffset, and zOffset.
	 *
	 * @param loc The location to use
	 * @param amount The amount of particles
	 * @param xOffset The xOffset to use
	 * @param yOffset The yOffset to use
	 * @param zOffset The zOffset to use
	 */
	public static void playAirbendingParticles(final Location loc, final int amount, final double xOffset, final double yOffset, final double zOffset) {
		playAirbendingParticles(loc, amount, xOffset, yOffset, zOffset, 0);
	}

	protected static void playAirbendingParticles(Location loc, int amount, double xOffset, double yOffset, double zOffset, double speed) {
		playAirbendingParticles(getAirbendingParticles(), loc, amount, xOffset, yOffset, zOffset, speed);
	}

	protected static void playAirbendingParticles(Particle particle, Location loc, int amount, double xOffset, double yOffset, double zOffset, double speed) {
		Object particleData = switch (particle.getDataType().getSimpleName()) {
			case "Color" -> Color.WHITE;
			case "BlockData" -> Material.WHITE_WOOL.createBlockData();
			case "DustOptions" -> WHITE_DUST;
			case "DustTransition" -> WHITE_FADE;
			case "Float" -> 1.0f;
			case "Integer" -> 1;
			case "ItemStack" -> new ItemStack(Material.WHITE_WOOL);
			case "Spell" -> WHITE_SPELL;
			case "Trail" -> new Particle.Trail(loc, Color.WHITE, 1);
			case "Vibration" -> new Vibration(loc, new Vibration.Destination.BlockDestination(loc.getBlock()), 0);
			default -> null;
		};
		loc.getWorld().spawnParticle(particle, loc, amount, xOffset, yOffset, zOffset, speed, particleData, true);
	}

	/**
	 * Plays the Airbending Sound at a location if enabled in the config.
	 *
	 * @param loc The location to play the sound at
	 */
	public static void playAirbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Air.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Air.Sound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Air.Sound.Pitch");

			Sound sound = Sound.ENTITY_CREEPER_HURT;

			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Air.Sound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Air.Sound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 * <p>
	 * Removes all air spouts in a location within a certain radius.
	 *
	 * @param loc The location to use
	 * @param radius The radius around the location to remove spouts in
	 * @param source The player causing the removal
	 */
	@Deprecated
	public static void removeAirSpouts(final Location loc, final double radius, final Player source) {
		AirSpout.removeSpouts(loc, radius, source);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 * <p>
	 * Removes all air spouts in a location with a radius of 1.5.
	 *
	 * @param loc The location to use
	 * @param source The player causing the removal
	 */
	@Deprecated
	public static void removeAirSpouts(final Location loc, final Player source) {
		removeAirSpouts(loc, 1.5, source);
	}

}
