package com.projectsevenhavens.ability;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.LightManager;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Fire;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public abstract class FireAbility extends ElementalAbility {

	private static final org.bukkit.NamespacedKey FIRE_COLOR = new org.bukkit.NamespacedKey("projectsevenhavens", "fire_color");
	private static final java.util.regex.Pattern HEX_COLOR = java.util.regex.Pattern.compile("#[0-9a-fA-F]{6}");
	private String lastStyle;
	private Particle chosenFlame;
	private Particle.Spell fixedTint;
	private boolean rainbow;

	private static final Map<Block, Player> SOURCE_PLAYERS = new ConcurrentHashMap<>();
	private static final Map<Block, TempBlock> SOURCE_FLAMES = new ConcurrentHashMap<>();
	private static final Set<BlockFace> IGNITE_FACES = new HashSet<>(Arrays.asList(BlockFace.EAST, BlockFace.WEST, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.UP));

	public FireAbility(final Player player) {
		super(player);
	}

	@Override
	public boolean isIgniteAbility() {
		return true;
	}

	@Override
	public boolean isExplosiveAbility() {
		return false;
	}

	@Override
	public Element getElement() {
		return Element.FIRE;
	}

	/**
	 * 
	 * @return Material based on whether the player is a Blue Firebender, SOUL_FIRE if true, FIRE if false.
	 */
	public Material getFireType() {
		return getBendingPlayer().canUseSubElement(SubElement.BLUE_FIRE) ? Material.SOUL_FIRE : Material.FIRE;
	}
	
	/**
	 * Returns if fire is allowed to completely replace blocks or if it should
	 * place a temp fire block.
	 */
	public static boolean canFireGrief() {
		return ConfigManager.ownerSettings().getBoolean("Properties.Fire.FireGriefing");
	}

	/**
	 * Creates a fire block meant to replace other blocks but reverts when the
	 * fire dissipates or is destroyed.
	 */
	public void createTempFire(final Location loc) {
		createTempFire(loc, getConfig().getLong("Properties.Fire.RevertTicks") + (long) ((new Random()).nextDouble() * getConfig().getLong("Properties.Fire.RevertTicks")));
	}

	public void createTempFire(final Location loc, final long time) {
		World world = loc.getWorld();
		if (world == null || world != player.getWorld() || loc.getBlockY() <= world.getMinHeight()
				|| loc.getBlockY() >= world.getMaxHeight() || !world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)
				|| GeneralMethods.isRegionProtectedFromBuild(this, loc)) return;
		Block cell = loc.getBlock();
		if (TempBlock.isTempBlock(cell) || isFire(cell.getType()) || !cell.isPassable()
				|| cell.getState() instanceof org.bukkit.block.TileState || !isIgnitable(cell)) return;
		TempBlock flame = new TempBlock(cell, createFireState(cell, getFireType() == Material.SOUL_FIRE),
				Math.max(1L, time), this);
		if (!flame.isExposed()) return;
		flame.surface(ElementalPart.FLAME, null);
		SOURCE_FLAMES.put(cell, flame);
		SOURCE_PLAYERS.put(cell, player);
		// Expiring one flame must not clear a newer caster's attribution at this cell.
		flame.setRevertTask((Runnable) () -> {
			if (SOURCE_FLAMES.remove(cell, flame)) SOURCE_PLAYERS.remove(cell);
		});
	}

	public double getDayFactor(final double value) {
		return (this.player != null ? value * getDayFactor(player.getWorld()) : value);
	}

	public static double getDayFactor() {
		return getConfig().getDouble("Properties.Fire.DayFactor");
	}

	/**
	 * Gets the firebending dayfactor from the config multiplied by a specific
	 * value if it is day.
	 *
	 * @param value The value
	 * @param world The world to pass into {@link #isDay(World)}
	 * @return value DayFactor multiplied by specified value when
	 *         {@link #isDay(World)} is true <br />
	 *         else <br />
	 *         value The specified value in the parameters
	 */
	public static double getDayFactor(final double value, final World world) {
		if (isDay(world)) {
			return value * getDayFactor();
		}
		return value;
	}

	public static double getDayFactor(final World world) {
		return getDayFactor(1, world);
	}

	public static ChatColor getSubChatColor() {
		return ChatColor.valueOf(ConfigManager.getConfig().getString("Properties.Chat.Colors.FireSub"));
	}

	/**
	 * Can fire be placed in the provided block
	 * @param block The block to check
	 * @return True if fire can be placed here
	 */
	public static boolean isIgnitable(final Block block) {
		Block support = block.getRelative(BlockFace.DOWN);
		Location loc = support.getLocation();
		boolean supported = support.getBoundingBox().overlaps(loc.add(0, 0.8, 0).toVector(), loc.add(1, 1, 1).toVector());
		return (!isWater(block) && !block.isLiquid() && GeneralMethods.isTransparent(block)) && ((supported && support.getType().isSolid())
				|| (IGNITE_FACES.stream().map(face -> block.getRelative(face).getType()).anyMatch(FireAbility::isIgnitable)));
	}

	public static boolean isIgnitable(final Material material) {
		return material.isFlammable() || material.isBurnable();
	}

	/**
	 * Create a fire block with the correct blockstate at the given position
	 * @param position The position to test
	 * @param blue If its soul fire or not
	 * @return The fire blockstate
	 */
	public static BlockData createFireState(Block position, boolean blue) {
		Fire fire = (Fire) Material.FIRE.createBlockData();
		
		if (isIgnitable(position) && position.getRelative(BlockFace.DOWN).getType().isSolid())
			return (blue) ? Material.SOUL_FIRE.createBlockData() : fire; //Default fire for when there is a solid block bellow

		for (BlockFace face : IGNITE_FACES) {
			fire.setFace(face, false);
			if (isIgnitable(position.getRelative(face))) {
				fire.setFace(face, true);
			}
		}

		return fire;
	}

	public static boolean canAffectTarget(CoreAbility ability, org.bukkit.entity.LivingEntity target) {
		Player caster = ability.getPlayer();
		if (caster.equals(target) || !target.isValid() || target.isDead()
				|| !caster.getWorld().equals(target.getWorld())
				|| GeneralMethods.isRegionProtectedFromBuild(ability, target.getLocation())) return false;
		if (target.hasMetadata("BendingImmunity") || target instanceof org.bukkit.entity.ArmorStand
				|| target.isInvulnerable() || BendingBoardManager.isTeammate(caster, target)) return false;
		if (!(target instanceof Player other)) return true;
		return caster.getWorld().getPVP() && other.isOnline() && caster.canSee(other)
				&& other.getGameMode() != org.bukkit.GameMode.SPECTATOR && other.getGameMode() != org.bukkit.GameMode.CREATIVE
				&& !com.projectsevenhavens.command.Commands.invincible.contains(other.getName());
	}
	protected void dryProjectileBlock(Block block, Location source, java.util.Map<Block, TempBlock> drying) {
		Material type = block.getType();
		if (drying.size() >= 128 || !TerrainReactions.snow(type) && type != Material.WET_SPONGE
				|| GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) return;
		Location center = block.getLocation().add(.5, .5, .5);
		Vector delta = center.toVector().subtract(source.toVector());
		if (delta.lengthSquared() > .0001) {
			var contact = source.getWorld().rayTraceBlocks(source, delta.clone().normalize(), delta.length(),
					org.bukkit.FluidCollisionMode.NEVER, true);
			if (contact != null && !block.equals(contact.getHitBlock())) return;
		}
		if (TerrainReactions.snow(type)) {
			if (TerrainReactions.thaw(this, block)) drying.put(block, TempBlock.get(block));
		} else if (!TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block)) {
			drying.put(block, new TempBlock(block, Material.SPONGE.createBlockData(), TempBlock.terrainRecoveryTime(), this));
		}
	}

	protected void revertProjectileDrying(java.util.Map<Block, TempBlock> drying) {
		// The snow and sponge leases outlast the projectile.
		drying.clear();
	}
	public static void dryContactedBlock(Block block, Location source, CoreAbility ability) {
		Material type = block.getType();
		if (!TerrainReactions.frozen(type) && type != Material.WET_SPONGE) return;
		if (GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation())) return;
		Location center = block.getLocation().add(.5, .5, .5);
		Vector delta = center.toVector().subtract(source.toVector());
		if (delta.lengthSquared() > .0001) {
			var contact = source.getWorld().rayTraceBlocks(source, delta.clone().normalize(), delta.length(),
					org.bukkit.FluidCollisionMode.NEVER, true);
			if (contact != null && !block.equals(contact.getHitBlock())) return;
		}
		if (TerrainReactions.frozen(type)) {
			if (!TerrainReactions.thaw(ability, block) || !TerrainReactions.snow(type)) return;
			block.getWorld().playSound(center, Sound.BLOCK_SNOW_BREAK, .35F, 1);
		} else {
			dryWetBlocks(block, ability, true);
		}
		block.getWorld().spawnParticle(Particle.SMOKE, center, 2, .15, .15, .15, 0);
	}
	public static void dryWetBlocks(final Block block, final CoreAbility ability, boolean playSound) {
		if (GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation())) {
			return;
		}
		if (block.getType() == Material.WET_SPONGE) {
			if (TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)) return;
			new TempBlock(block, Material.SPONGE.createBlockData(), TempBlock.terrainRecoveryTime(), ability);

			if (playSound) {
				block.getWorld().playSound(block.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5F, 1);
			}
		} else if (TerrainReactions.snow(block.getType()) && TerrainReactions.thaw(ability, block)) {
			block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 2, 0.5, 0.5, 0.5, 0.1, Material.SNOW_BLOCK.createBlockData());

			if (playSound) {
				block.getWorld().playSound(block.getLocation(), Sound.BLOCK_SNOW_BREAK, 1, 1);
			}
		}
	}

	public static void dryWetBlocks(final Block block, final CoreAbility ability) {
		dryWetBlocks(block, ability, false);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 * <p>
	 * Checks whether a location is within a FireShield.
	 *
	 * @param loc The location to check
	 * @return true If the location is inside a FireShield.
	 */
	@Deprecated
	public static boolean isWithinFireShield(final Location loc) {
		final List<String> list = new ArrayList<String>();
		list.add("FireShield");
		return GeneralMethods.blockAbilities(null, list, loc, 0);
	}

	public static void playCombustionSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Fire.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Fire.CombustionSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Fire.CombustionSound.Pitch");

			Sound sound = Sound.ENTITY_FIREWORK_ROCKET_BLAST;
			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Fire.CombustionSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Fire.CombustionSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	/**
	 * Emits a dynamic firebending light at the specified location. This light will
	 * remain active for a configurable amount of time before fading out. The brightness
	 * and keep-alive time are configurable via the plugin's configuration file.
	 *
	 * <p>The dynamic light feature must be enabled in the configuration for this method to take effect.
	 * Brightness should be between 1 and 15, with 1 being the dimmest and 15 the brightest.
	 * The keep-alive time is specified in milliseconds and determines how long the light persists.
	 *
	 * <p>Configuration file paths:
	 * <ul>
	 *     <li><b>Properties.Fire.DynamicLight.Enabled</b>: Determines if dynamic light is enabled.</li>
	 *     <li><b>Properties.Fire.DynamicLight.Brightness</b>: Sets the light brightness (1-15).</li>
	 *     <li><b>Properties.Fire.DynamicLight.KeepAlive</b>: Specifies how long the light remains before fading (in ms).</li>
	 * </ul>
	 *
	 * @param location the {@link Location} where the firebending light will be emitted
	 * @throws IllegalArgumentException if the brightness is outside the valid range (1-15)
	 */
	public void emitFirebendingLight(final Location location) {
		if (getConfig().getBoolean("Properties.Fire.DynamicLight.Enabled")) {
			int brightness = getConfig().getInt("Properties.Fire.DynamicLight.Brightness");
			long keepAlive = getConfig().getLong("Properties.Fire.DynamicLight.KeepAlive");

			if (brightness < 1 || brightness > 15) {
				throw new IllegalArgumentException("Properties.Fire.DynamicLight.Brightness must be between 1 and 15.");
			}

			LightManager.createLight(location).brightness(brightness).timeUntilFadeout(keepAlive).emit();
		}
	}

	public static String resolveParticleColor(String style) {
		return switch (style.toLowerCase(java.util.Locale.ROOT)) {
			case "orange" -> "#ff850d";
			case "blue" -> "#28c9ff";
			case "jade" -> "#36dc80";
			case "violet" -> "#ad68ff";
			case "crimson" -> "#f43453";
			case "pearl" -> "#fff4db";
			default -> style;
		};
	}

	public void playFirebendingParticles(final Location loc, final int amount, final double xOffset, final double yOffset, final double zOffset) {
		playFirebendingParticles(loc, amount, xOffset, yOffset, zOffset, 0);
	}

	/** Collapse only coincident, same-tick bursts. Rainbow samples the clock for each burst. */
	protected final void playFirebendingBursts(Location loc, int repeats, int count, double spread) {
		if (repeats < 1 || count < 1) return;
		refreshParticleStyle();
		if (rainbow) {
			for (int i = 0; i < repeats; i++) playFirebendingParticles(loc, count, spread, spread, spread);
		} else playFirebendingParticles(loc, count * repeats, spread, spread, spread);
	}

	private void refreshParticleStyle() {
		// Re-read the live preference so a command or reload can change an active cast.
		String style = player.getPersistentDataContainer().get(FIRE_COLOR, org.bukkit.persistence.PersistentDataType.STRING);
		if (style == null) style = getConfig().getString("Properties.Fire.ParticleColors." + getName(), "");
		if (!style.equals(lastStyle)) {
			String color = resolveParticleColor(style);
			rainbow = color.equalsIgnoreCase("rainbow");
			chosenFlame = style.equalsIgnoreCase("orange") ? Particle.FLAME
					: style.equalsIgnoreCase("blue") ? Particle.SOUL_FIRE_FLAME : null;
			fixedTint = chosenFlame == null && HEX_COLOR.matcher(color).matches()
					? new Particle.Spell(Color.fromRGB(Integer.parseInt(color, 1, 7, 16)), 1f) : null;
			lastStyle = style;
		}
	}

	private Particle flameParticle() {
		if (chosenFlame != null) return chosenFlame;
		return getFireType() == Material.SOUL_FIRE ? Particle.SOUL_FIRE_FLAME : Particle.FLAME;
	}

	// Vanilla flames have no tint parameter. Keep custom hex and rainbow choices via spell sparks.
	private Particle.Spell customTint() {
		if (!rainbow) return fixedTint;
		int rgb = java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 3000) / 3000f, .8f, 1f) & 0xFFFFFF;
		return new Particle.Spell(Color.fromRGB(rgb), 1f);
	}

	protected void playCuppedFlame(Location loc) {
		refreshParticleStyle();
		Particle.Spell tint = customTint();
		if (tint != null) loc.getWorld().spawnParticle(Particle.INSTANT_EFFECT, loc, 1, 0, 0, 0, 0, tint);
		else loc.getWorld().spawnParticle(flameParticle() == Particle.FLAME ? Particle.SMALL_FLAME : Particle.SOUL_FIRE_FLAME,
				loc, 1, 0, 0, 0, 0);
	}

	protected void playFirebendingParticles(Location loc, int amount, double xOffset, double yOffset, double zOffset, double speed) {
		refreshParticleStyle();
		Particle.Spell tint = customTint();
		if (tint != null) loc.getWorld().spawnParticle(Particle.INSTANT_EFFECT, loc, amount, xOffset, yOffset, zOffset, 0, tint, true);
		else loc.getWorld().spawnParticle(flameParticle(), loc, amount, xOffset, yOffset, zOffset, speed, null, true);
	}

	public static void playFirebendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Fire.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Fire.FireSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Fire.FireSound.Pitch");

			Sound sound = Sound.BLOCK_FIRE_AMBIENT;
			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Fire.FireSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Fire.FireSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playLightningbendingParticle(final Location loc) {
		playLightningbendingParticle(loc, Math.random(), Math.random(), Math.random());
	}

	public static void playLightningbendingParticle(final Location loc, final double xOffset, final double yOffset, final double zOffset) {
		loc.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, loc, 1, xOffset, yOffset, zOffset, 0);
	}

	public static void playLightningbendingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Fire.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Fire.LightningSound.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Fire.LightningSound.Pitch");

			Sound sound = Sound.ENTITY_CREEPER_HURT;
			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Fire.LightningSound.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Fire.LightningSound.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	public static void playLightningbendingChargingSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Fire.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Fire.LightningCharge.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Fire.LightningCharge.Pitch");

			Sound sound = Sound.BLOCK_BEEHIVE_WORK;
			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Fire.LightningCharge.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Fire.LightningCharge.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}
	
	public static void playLightningbendingHitSound(final Location loc) {
		if (getConfig().getBoolean("Properties.Fire.PlaySound")) {
			final float volume = (float) getConfig().getDouble("Properties.Fire.LightningHit.Volume");
			final float pitch = (float) getConfig().getDouble("Properties.Fire.LightningHit.Pitch");

			Sound sound = Sound.ENTITY_LIGHTNING_BOLT_THUNDER;
			try {
				sound = Sound.valueOf(getConfig().getString("Properties.Fire.LightningHit.Sound"));
			} catch (final IllegalArgumentException exception) {
				ProjectSevenHavens.log.warning("Your current value for 'Properties.Fire.LightningHit.Sound' is not valid.");
			} finally {
				loc.getWorld().playSound(loc, sound, volume, pitch);
			}
		}
	}

	/**
	 * Apply modifiers to this value. Applies the day factor to it
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Override
	@Deprecated
	public double applyModifiers(double value) {
		return GeneralMethods.applyModifiers(value, getDayFactor(1.0));
	}

	/**
	 * Apply modifiers to this value. Applies the day factor to it
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public double applyInverseModifiers(double value) {
		return GeneralMethods.applyInverseModifiers(value, getDayFactor(1.0));
	}

	/**
	 * Apply modifiers to this value. Applies the day factor and the blue fire factor (for damage)
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public double applyModifiersDamage(double value) {
		return GeneralMethods.applyModifiers(value, getDayFactor(1.0), bPlayer.hasElement(Element.BLUE_FIRE) ? getConfig().getDouble("Properties.Fire.BlueFire.DamageFactor", 1.1) : 1);
	}

	/**
	 * Apply modifiers to this value. Applies the day factor and the blue fire factor (for range)
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public double applyModifiersRange(double value) {
		return GeneralMethods.applyModifiers(value, getDayFactor(1.0), bPlayer.hasElement(Element.BLUE_FIRE) ? getConfig().getDouble("Properties.Fire.BlueFire.RangeFactor", 1.2) : 1);
	}

	/**
	 * Apply modifiers to this value. Applies the day factor and the blue fire factor (for cooldowns)
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public long applyModifiersCooldown(long value) {
		return (long) GeneralMethods.applyInverseModifiers(value, getDayFactor(1.0), bPlayer.hasElement(Element.BLUE_FIRE) ? 1 / getConfig().getDouble("Properties.Fire.BlueFire.CooldownFactor", 0.9) : 1);
	}

	public static void stopBending() {
		SOURCE_FLAMES.clear();
		SOURCE_PLAYERS.clear();
	}

	protected static boolean sameFlame(Block cell, TempBlock layer) {
		if (layer == null || TempBlock.get(cell) != layer || layer.isReverted()
				|| !cell.getWorld().isChunkLoaded(cell.getX() >> 4, cell.getZ() >> 4)
				|| !isFire(cell.getType()) || cell.getType() != layer.getBlockData().getMaterial()) return false;
		BlockData actual = cell.getBlockData();
		if (actual instanceof Fire fire && layer.getBlockData() instanceof Fire installed) fire.setAge(installed.getAge());
		return actual.equals(layer.getBlockData());
	}

	public static FireAbility getFlameSource(Block cell) {
		TempBlock layer = SOURCE_FLAMES.get(cell);
		if (!sameFlame(cell, layer)) return null;
		return layer.getAbility().orElse(null) instanceof FireAbility source ? source : null;
	}

	public static Map<Block, Player> getSourcePlayers() {
		return SOURCE_PLAYERS;
	}

}
