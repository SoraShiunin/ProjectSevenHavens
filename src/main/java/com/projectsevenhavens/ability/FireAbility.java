package com.projectsevenhavens.ability;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
		createTempFire(loc, BloodRules.matter_flame_ticks(getConfig().getLong("Properties.Fire.RevertTicks"),
				new Random().nextDouble(), getConfig().getLong("Properties.Fire.RevertTicks")));
	}

	public void createTempFire(final Location loc, final long time) {
		World world = loc.getWorld();
		var gate67 = BloodGate.FireAbility_createTempFire_gate1.observe(world == null);
		if (gate67.probe == 2) gate67 = gate67.observe(world != player.getWorld());
		if (gate67.probe == 3) gate67 = gate67.observe(loc.getBlockY() <= world.getMinHeight());
		if (gate67.probe == 4) gate67 = gate67.observe(loc.getBlockY() >= world.getMaxHeight());
		if (gate67.probe == 5) gate67 = gate67.observe(!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4));
		if (gate67.probe == 6) gate67 = gate67.observe(GeneralMethods.isRegionProtectedFromBuild(this, loc));
		if (gate67.accept()) return;
		Block cell = loc.getBlock();
		boolean temporary = TempBlock.isTempBlock(cell);
		int kind = temporary ? 0 : materialKind(cell.getType());
		var decision46 = BloodGate.FireAbility_createTempFire_decision1.observe(temporary);
		if (decision46.probe == 2) decision46 = decision46.observe((kind & 2) == 0);
		if (decision46.probe == 3) decision46 = decision46.observe(cell.isPassable());
		boolean passable = decision46.accept();
		long ticks = BloodRules.matter_flame_lease(kind, temporary, passable,
				passable && cell.getState() instanceof org.bukkit.block.TileState, time);
		var gate68 = BloodGate.FireAbility_createTempFire_gate2.observe(ticks == 0);
		if (gate68.probe == 2) gate68 = gate68.observe(isIgnitable(cell));
		if (gate68.accept()) return;
		TempBlock flame = new TempBlock(cell, createFireState(cell, getFireType() == Material.SOUL_FIRE), ticks, this);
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
		if (player == null) return BloodRules.elementals_factor(value, 1, false, 0, false, false);
		return getDayFactor(value, player.getWorld());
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
		long time = world.getTime();
		var decision47 = BloodGate.FireAbility_getDayFactor_decision1.observe(world.getEnvironment() == World.Environment.NETHER);
		if (decision47.probe == 2) decision47 = decision47.observe(world.getEnvironment() == World.Environment.THE_END);
		boolean fixed = decision47.accept();
		return BloodRules.elementals_factor(value, getDayFactor(), false, time, fixed, true);
	}

	public static double getDayFactor(final World world) {
		return getDayFactor(1, world);
	}

	public static ChatColor getSubChatColor() {
		return legacySubColor("Fire", ChatColor.DARK_RED);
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
		boolean water = isWater(block), liquid = block.isLiquid();
		int action = BloodRules.element_ignite(water, liquid, !water && !liquid && GeneralMethods.isTransparent(block),
				supported, supported && support.getType().isSolid());
		return action == 1 || (action == 2 && IGNITE_FACES.stream()
				.map(face -> block.getRelative(face).getType()).anyMatch(FireAbility::isIgnitable));
	}

	public static boolean isIgnitable(final Material material) {
		var policy = BloodGate.FireAbility_isIgnitable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> material.isFlammable();
		        case 2 -> material.isBurnable();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/**
	 * Create a fire block with the correct blockstate at the given position
	 * @param position The position to test
	 * @param blue If its soul fire or not
	 * @return The fire blockstate
	 */
	public static BlockData createFireState(Block position, boolean blue) {
		Fire fire = (Fire) Material.FIRE.createBlockData();
		boolean ignite = isIgnitable(position);
		switch (BloodRules.matter_flame_state(ignite, ignite && position.getRelative(BlockFace.DOWN).getType().isSolid(), blue)) {
			case 1 -> { return fire; }
			case 2 -> { return Material.SOUL_FIRE.createBlockData(); }
		}
		for (BlockFace face : IGNITE_FACES) {
			fire.setFace(face, false);
			if (isIgnitable(position.getRelative(face))) fire.setFace(face, true);
		}
		return fire;
	}

	public static boolean canAffectTarget(CoreAbility ability, org.bukkit.entity.LivingEntity target) {
		Player caster = ability.getPlayer();
		var decision48 = BloodGate.FireAbility_canAffectTarget_decision1.observe(BloodRules.elementals_target(caster.equals(target), target.isValid(), target.isDead(), caster.getWorld().equals(target.getWorld()), false, false));
		if (decision48.probe == 2) decision48 = decision48.observe(GeneralMethods.isRegionProtectedFromBuild(ability, target.getLocation()));
		if (decision48.accept()) return false;
		boolean immune = target.hasMetadata("BendingImmunity"), stand = target instanceof org.bukkit.entity.ArmorStand;
		var decision49 = BloodGate.FireAbility_canAffectTarget_decision2.observe(immune);
		if (decision49.probe == 2) decision49 = decision49.observe(stand);
		if (decision49.probe == 3) decision49 = decision49.observe(target.isInvulnerable());
		boolean invulnerable = decision49.accept();
		int policy = BloodRules.matter_fire_target(immune, stand, invulnerable,
				!immune && !stand && !invulnerable && BendingBoardManager.isTeammate(caster, target), target instanceof Player);
		if (policy != 2) return policy == 1;
		Player other = (Player) target;
		boolean pvp = caster.getWorld().getPVP(), online = other.isOnline();
		return BloodRules.element_pvp(online, pvp && online && caster.canSee(other), pvp, false,
				other.getGameMode() == org.bukkit.GameMode.SPECTATOR, other.getGameMode() == org.bukkit.GameMode.CREATIVE,
				com.projectsevenhavens.command.Commands.invincible.contains(other.getName()));
	}
	protected void dryProjectileBlock(Block block, Location source, java.util.Map<Block, TempBlock> drying) {
		applyHeatContact(block, source, this, true, drying);
	}

	protected void revertProjectileDrying(java.util.Map<Block, TempBlock> drying) {
		// The snow and sponge leases outlast the projectile.
		drying.clear();
	}
	public static void dryContactedBlock(Block block, Location source, CoreAbility ability) {
		applyHeatContact(block, source, ability, false, null);
	}

	private static void applyHeatContact(Block block, Location source, CoreAbility ability, boolean projectile, Map<Block, TempBlock> drying) {
		Material type = block.getType();
		int action = BloodRules.matter_heat(projectile, projectile ? drying.size() : 0, TerrainReactions.snow(type),
				!projectile && TerrainReactions.frozen(type), type == Material.WET_SPONGE);
		var gate69 = BloodGate.FireAbility_applyHeatContact_gate1.observe(action == 0);
		if (gate69.probe == 2) gate69 = gate69.observe(GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation()));
		if (gate69.accept()) return;
		Location center = block.getLocation().add(.5, .5, .5);
		double[] ray = new double[4];
		if (BloodRules.matter_heat_ray(center.getX(), center.getY(), center.getZ(), source.getX(), source.getY(), source.getZ(), ray)) {
			var contact = source.getWorld().rayTraceBlocks(source, new Vector(ray[0], ray[1], ray[2]), ray[3],
					org.bukkit.FluidCollisionMode.NEVER, true);
			var gate70 = BloodGate.FireAbility_applyHeatContact_gate2.observe(contact != null);
			if (gate70.probe == 2) gate70 = gate70.observe(block.equals(contact.getHitBlock()));
			if (gate70.accept()) return;
		}
		switch (action) {
			case 1 -> {
				if (TerrainReactions.thaw(ability, block)) drying.put(block, TempBlock.get(block));
			}
			case 2 -> {
				var effectGate11 = BloodGate.FireAbility_applyHeatContact_effect1.observe(TempBlock.isTempBlock(block));
				if (effectGate11.probe == 2) effectGate11 = effectGate11.observe(TempBlock.hasRecoveryRecord(block));
				if (effectGate11.accept())
					drying.put(block, new TempBlock(block, Material.SPONGE.createBlockData(), TempBlock.terrainRecoveryTime(), ability));
			}
			case 3 -> TerrainReactions.thaw(ability, block);
			case 4, 5 -> {
				if (action == 4) {
					if (!TerrainReactions.thaw(ability, block)) return;
					block.getWorld().playSound(center, Sound.BLOCK_SNOW_BREAK, .35F, 1);
				} else dryWetBlocks(block, ability, true);
				block.getWorld().spawnParticle(Particle.SMOKE, center, 2, .15, .15, .15, 0);
			}
		}
	}
	public static void dryWetBlocks(final Block block, final CoreAbility ability, boolean playSound) {
		if (GeneralMethods.isRegionProtectedFromBuild(ability, block.getLocation())) return;
		boolean sponge = block.getType() == Material.WET_SPONGE;
		var decision50 = BloodGate.FireAbility_dryWetBlocks_decision1.observe(sponge);
		if (decision50.probe == 2) decision50 = decision50.observe(TempBlock.isTempBlock(block));
		boolean temporary = decision50.accept();
		int action = BloodRules.matter_dry(sponge, temporary, sponge && !temporary && TempBlock.hasRecoveryRecord(block),
				!sponge && TerrainReactions.snow(block.getType()), playSound);
		switch (action) {
			case 1, 2 -> {
				new TempBlock(block, Material.SPONGE.createBlockData(), TempBlock.terrainRecoveryTime(), ability);
				if (action == 2) block.getWorld().playSound(block.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.5F, 1);
			}
			case 3, 4 -> {
				if (!TerrainReactions.thaw(ability, block)) return;
				block.getWorld().spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 2, 0.5, 0.5, 0.5, 0.1, Material.SNOW_BLOCK.createBlockData());
				if (action == 4) block.getWorld().playSound(block.getLocation(), Sound.BLOCK_SNOW_BREAK, 1, 1);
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

			var gate71 = BloodGate.FireAbility_emitFirebendingLight_gate1.observe(brightness < 1);
			if (gate71.probe == 2) gate71 = gate71.observe(brightness > 15);
			if (gate71.accept()) {
				throw new IllegalArgumentException("Properties.Fire.DynamicLight.Brightness must be between 1 and 15.");
			}

			LightManager.createLight(location).brightness(brightness).timeUntilFadeout(keepAlive).emit();
		}
	}

	public static String resolveParticleColor(String style) {
		int rgb = BloodRules.elementals_color(style.toLowerCase(java.util.Locale.ROOT).chars().toArray(), false);
		return rgb < 0 ? style : "#" + java.util.HexFormat.of().toHexDigits(rgb, 6);
	}

	public void playFirebendingParticles(final Location loc, final int amount, final double xOffset, final double yOffset, final double zOffset) {
		playFirebendingParticles(loc, amount, xOffset, yOffset, zOffset, 0);
	}

	/** Collapse only coincident, same-tick bursts. Rainbow samples the clock for each burst. */
	protected final void playFirebendingBursts(Location loc, int repeats, int count, double spread) {
		var gate72 = BloodGate.FireAbility_playFirebendingBursts_gate1.observe(repeats < 1);
		if (gate72.probe == 2) gate72 = gate72.observe(count < 1);
		if (gate72.accept()) return;
		refreshParticleStyle();
		int[] amount = new int[1];
		int bursts = BloodRules.matter_bursts(count, repeats, rainbow, amount);
		for (int i = 0; i < bursts; i++) playFirebendingParticles(loc, amount[0], spread, spread, spread);
	}

	private void refreshParticleStyle() {
		// Re-read the live preference so a command or reload can change an active cast.
		String style = player.getPersistentDataContainer().get(FIRE_COLOR, org.bukkit.persistence.PersistentDataType.STRING);
		if (style == null) style = getConfig().getString("Properties.Fire.ParticleColors." + getName(), "");
		if (!style.equals(lastStyle)) {
			int rgb = BloodRules.elementals_color(style.toLowerCase(java.util.Locale.ROOT).chars().toArray(), true);
			var decision51 = BloodGate.FireAbility_refreshParticleStyle_decision1.observe(rgb == -2);
			if (decision51.probe == 2) decision51 = decision51.observe(style.equalsIgnoreCase("rainbow"));
			rainbow = decision51.accept();
			chosenFlame = style.equalsIgnoreCase("orange") ? Particle.FLAME
					: style.equalsIgnoreCase("blue") ? Particle.SOUL_FIRE_FLAME : null;
			fixedTint = chosenFlame == null && rgb >= 0 ? new Particle.Spell(Color.fromRGB(rgb), 1f) : null;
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
		int rgb = BloodRules.elementals_rainbow(System.currentTimeMillis());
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
		double day = getDayFactor(1.0);
		boolean blue = bPlayer.hasElement(Element.BLUE_FIRE);
		return BloodRules.elementals_blue(value, day, blue,
				blue ? getConfig().getDouble("Properties.Fire.BlueFire.DamageFactor", BloodTuning.Read_Properties_Fire_BlueFire_DamageFactor) : 1, false);
	}

	/**
	 * Apply modifiers to this value. Applies the day factor and the blue fire factor (for range)
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public double applyModifiersRange(double value) {
		double day = getDayFactor(1.0);
		boolean blue = bPlayer.hasElement(Element.BLUE_FIRE);
		return BloodRules.elementals_blue(value, day, blue,
				blue ? getConfig().getDouble("Properties.Fire.BlueFire.RangeFactor", BloodTuning.Read_Properties_Fire_BlueFire_RangeFactor) : 1, false);
	}

	/**
	 * Apply modifiers to this value. Applies the day factor and the blue fire factor (for cooldowns)
	 * @param value The value to modify
	 * @return The modified value
	 */
	@Deprecated
	public long applyModifiersCooldown(long value) {
		double day = getDayFactor(1.0);
		boolean blue = bPlayer.hasElement(Element.BLUE_FIRE);
		return (long) BloodRules.elementals_blue(value, day, blue,
				blue ? getConfig().getDouble("Properties.Fire.BlueFire.CooldownFactor", BloodTuning.Read_Properties_Fire_BlueFire_CooldownFactor) : 1, true);
	}

	public static void stopBending() {
		SOURCE_FLAMES.clear();
		SOURCE_PLAYERS.clear();
	}

	protected static boolean sameFlame(Block cell, TempBlock layer) {
		var gate73 = BloodGate.FireAbility_sameFlame_gate1.observe(layer == null);
		if (gate73.probe == 2) gate73 = gate73.observe(TempBlock.get(cell) != layer);
		if (gate73.probe == 3) gate73 = gate73.observe(layer.isReverted());
		if (gate73.probe == 4) gate73 = gate73.observe(!cell.getWorld().isChunkLoaded(cell.getX() >> 4, cell.getZ() >> 4));
		if (gate73.probe == 5) gate73 = gate73.observe(isFire(cell.getType()));
		if (gate73.probe == 6) gate73 = gate73.observe(cell.getType() != layer.getBlockData().getMaterial());
		if (gate73.accept()) return false;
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
