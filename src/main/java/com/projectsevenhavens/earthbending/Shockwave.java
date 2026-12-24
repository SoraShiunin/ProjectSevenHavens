package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.command.Commands;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.BlockDisplay;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ChargeParticles;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.team.TeamContact;

public class Shockwave extends EarthAbility {

	private record Fall(BendingPlayer profile, int slot, Location at, long tick, double distance) {
		boolean continuous(Player player, BendingPlayer current) {
			return profile == current && slot == player.getInventory().getHeldItemSlot()
					&& at.getWorld() == player.getWorld() && at.distanceSquared(player.getLocation()) <= 144
					&& getCurrentTick() - tick >= 0 && getCurrentTick() - tick <= 1;
		}
	}
	private static final Map<UUID, Fall> FALLS = new HashMap<>();
	private static final Map<UUID, Long> IMPACTS = new HashMap<>();

	private boolean charged;
	private record Ray(Location position, Vector heading) {}
	private record Crest(BlockDisplay display, int born, Ray ray) {}
	private final List<Ray> rays = new ArrayList<>();
	private final List<Crest> crests = new ArrayList<>();
	private Set<Ripple> ripples;
	// Each ray can reuse only its own just-expired crest, and only on the same tick.
	// Ray.position is mutable, so key by identity.
	private final Map<Ray, BlockDisplay> expired = new java.util.IdentityHashMap<>();
	private final Set<UUID> hit = new HashSet<>();
	private boolean released;
	private static final double WAVE_STEP = .375;
	private int waveTick;
	@Attribute(Attribute.CHARGE_DURATION)
	private long chargeTime;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private double angle;
	private double threshold;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	final int castSlot;

	public boolean charging() { return !released; }

	public boolean movesTerrain() { return ripples != null; }

	// A terrain wave stays registered only to own its paid children and end them together.
	@Override public boolean consumesSustainedStamina() { return !movesTerrain(); }
	@Override public boolean isCollidable() { return !movesTerrain(); }

	void rippleEnded(Ripple ripple) {
		if (ripples.remove(ripple) && ripples.isEmpty()) remove();
	}

	public Shockwave(final Player player, final boolean fall) {
		this(player, fall, fall ? player.getFallDistance() : 0);
	}

	private Shockwave(final Player player, final boolean fall, double distance) {
		super(player);

		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		damage = getConfig().getDouble("Abilities.Earth.Shockwave.Damage");
		knockback = getConfig().getDouble("Abilities.Earth.Shockwave.Knockback");
		this.angle = Math.toRadians(Math.clamp(getConfig().getDouble("Abilities.Earth.Shockwave.Angle"), 0, 90));
		this.cooldown = getConfig().getLong("Abilities.Earth.Shockwave.Cooldown");
		this.chargeTime = getConfig().getLong("Abilities.Earth.Shockwave.ChargeTime");
		this.threshold = getConfig().getDouble("Abilities.Earth.Shockwave.FallThreshold");
		this.range = getConfig().getDouble("Abilities.Earth.Shockwave.Range");

		if (fall) {
			fallShockwave(distance);
			return;
		}
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Shockwave.class)) return;
		this.start(false);
	}

	public void fallShockwave() {
		fallShockwave(player.getFallDistance());
	}

	private void fallShockwave(double distance) {
		// Native damage and the sampled transition can describe the same landing.
		// Claim it before callbacks, including callbacks that veto or immediately remove the wave.
		UUID id = player.getUniqueId();
		Fall previous = FALLS.remove(id);
		if (previous != null && !previous.continuous(player, bPlayer)) return;
		if (previous != null) distance = Math.max(distance, previous.distance());
		if (!Double.isFinite(distance) || !Double.isFinite(threshold) || distance < threshold
				|| !canLand(player, bPlayer) || IMPACTS.putIfAbsent(id, getCurrentTick()) != null) return;
		if (hasAbility(player, Shockwave.class) || bPlayer.isOnCooldown(this) || !bPlayer.canBend(this)
				|| earthSupport(player.getLocation()) == null) return;
		this.start(false);
		if (!isStarted() || isRemoved()) return;
		if (!IMPACTS.containsKey(id) || !canLand(player, bPlayer) || castSlot != player.getInventory().getHeldItemSlot() + 1) {
			remove();
			return;
		}
		areaShockwave();
	}

	@Override
	public void progress() {
		if (released) {
			if (!movesTerrain()) advance();
			return;
		}
		if (!EarthInput.bound(player, castSlot, getName()) || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		}

		if (!this.charged && this.chargeReady()) {
			this.charged = true;
		}

		if (!this.player.isSneaking()) {
			if (this.charged) {
				this.areaShockwave();
				return;
			} else {
				this.remove();
				return;
			}
		} else {
			ChargeParticles.gather(player.getLocation().add(0, .3, 0), getRunningTicks(),
					CastTiming.ticksFromMillis(chargeTime), charged, 6,
					at -> at.getWorld().spawnParticle(Particle.SMOKE, at, 1, 0, 0, 0, 0, null, true));
		}
	}

	public static void progressAll() {
		Ripple.progressAllCleanup();
		long now = getCurrentTick();
		IMPACTS.values().removeIf(tick -> now - tick > 1);
		FALLS.values().removeIf(sample -> now - sample.tick() > 1);
		for (Player player : Bukkit.getOnlinePlayers()) {
			observeLanding(player, player.isOnGround(), player.getFallDistance());
		}
	}

	private static boolean canLand(Player player, BendingPlayer profile) {
		return profile != null && profile.getPlayer() == player && player.isOnline() && !player.isDead()
				&& "Shockwave".equalsIgnoreCase(profile.getBoundAbilityName())
				&& !Commands.isToggledForAll && profile.isToggled() && profile.hasElement(Element.EARTH)
				&& profile.isElementToggled(Element.EARTH) && !profile.isPermaRemoved()
				&& profile.canBendInWorld() && profile.canCurrentlyBendWithWeapons() && !profile.isChiBlocked()
				&& !Stamina.exhausted(player) && !MultiAbilityManager.hasMultiAbilityBound(player)
				&& !player.isFlying() && !player.isGliding() && !player.isInsideVehicle() && !player.isInWater()
				&& !BendingListener.supportedByFlight(player) && !BendingListener.spiritInputReserved(player, "Shockwave");
	}

	private static void observeLanding(Player player, boolean grounded, double distance) {
		UUID id = player.getUniqueId();
		Fall previous = FALLS.remove(id);
		if ((grounded && previous == null) || !Double.isFinite(distance) || (!grounded && distance <= 0)
				|| IMPACTS.containsKey(id)) return;
		var profile = BendingPlayer.getBendingPlayer(player);
		if (!canLand(player, profile) || previous != null && !previous.continuous(player, profile)) return;
		if (grounded) {
			// Spigot normally resets fall distance before this tick, even on a damage-free landing.
			new Shockwave(player, true, Math.max(previous.distance(), distance));
		} else {
			if (previous != null) distance = Math.max(distance, previous.distance());
			FALLS.put(id, new Fall(profile, player.getInventory().getHeldItemSlot(), player.getLocation(),
					getCurrentTick(), distance));
		}
	}

	public static void forgetLanding(Player player) {
		FALLS.remove(player.getUniqueId());
		IMPACTS.remove(player.getUniqueId());
	}

	public static void clearLandings() {
		FALLS.clear();
		IMPACTS.clear();
	}

	public void areaShockwave() {
		launch(false);
	}

	void releaseInput() {
		if (released || isRemoved()) return;
		if (EarthInput.bound(player, castSlot, getName()) && bPlayer.canBendIgnoreCooldowns(this) && (charged || chargeReady())) areaShockwave();
		else remove();
	}

	public static void coneShockwave(final Player player) {
		Shockwave wave = getAbility(player, Shockwave.class);
		if (wave == null || wave.released) return;
		if (wave.charged || wave.chargeReady()) wave.launch(true);
		else wave.remove();
	}

	private boolean chargeReady() {
		return this.getRunningTicks() * 50L >= Math.max(0L, this.chargeTime);
	}

	private Block earthSupport(Location at) {
		var world = at.getWorld();
		int x = at.getBlockX(), z = at.getBlockZ();
		if (!world.isChunkLoaded(x >> 4, z >> 4)) return null;
		int high = Math.min(at.getBlockY(), world.getMaxHeight() - 2);
		int low = Math.max(at.getBlockY() - 2, world.getMinHeight());
		for (int y = high; y >= low; y--) {
			Block floor = world.getBlockAt(x, y, z);
			if (floor.getType() == org.bukkit.Material.SNOW) {
				if (!EarthLayers.openSurface(this, floor)) return null;
				continue;
			}
			if (floor.isPassable()) {
				if (floor.isLiquid()) return null;
				continue;
			}
			Block above = world.getBlockAt(x, y + 1, z);
			return isEarthbendable(floor) && !floor.isLiquid() && EarthLayers.openSurface(this, above) && !above.isLiquid()
					&& !GeneralMethods.isRegionProtectedFromBuild(this, floor.getLocation().add(.5, .5, .5))
					? floor : null;
		}
		return null;
	}

	private static double surfaceY(Block ground) {
		Block above = ground.getRelative(org.bukkit.block.BlockFace.UP);
		if (above.getBlockData() instanceof org.bukkit.block.data.type.Snow snow)
			return above.getY() + (snow.getLayers() - 1.0) / snow.getMaximumLayers();
		return above.getY();
	}

	private void launch(boolean cone) {
		if (released) return;
		Block source = earthSupport(player.getLocation());
		if (source == null || !Stamina.spend(this, false)) {
			remove();
			return;
		}
		released = true;
		bPlayer.addCooldown(this);
		boolean moveBlocks = getConfig().getBoolean("Abilities.Earth.Shockwave.MoveTerrain");
		if (moveBlocks) ripples = new HashSet<>();
		double angularStep = Math.max(1, 360 / (2 * Math.PI * Math.clamp(range, .1, 128)) - 1);
		int count = moveBlocks
				? (cone ? Math.max(2, (int) Math.ceil(2 * Math.toDegrees(angle) / angularStep) + 1)
						: (int) Math.ceil(360 / angularStep))
				: (cone ? 7 : 32);
		double facing = Math.toRadians(GeneralMethods.getBendingPosition(player).getYaw() + 90);
		Location origin = source.getLocation().add(.5, 1, .5);
		origin.setY(surfaceY(source));
		var material = source.getType();
		Set<Block> visited = new HashSet<>();
		var lastHit = new java.util.HashMap<UUID, Long>();
		for (int i = 0; i < count; i++) {
			double theta = cone ? facing - angle + i * 2 * angle / (count - 1) : i * 2 * Math.PI / count;
			Vector heading = new Vector(Math.cos(theta), 0, Math.sin(theta));
			if (moveBlocks) {
				Ripple ripple = new Ripple(player, heading, this, visited, lastHit);
				if (isRemoved()) {
					if (ripple.isStarted()) ripple.remove();
					return;
				}
				if (ripple.isStarted() && !ripple.isRemoved()) ripples.add(ripple);
			} else rays.add(new Ray(origin.clone(), heading));
		}
		if (isStarted() && !isRemoved() && material.isSolid()
				&& !com.projectsevenhavens.airbending.AirShield.blocksAttack(this, origin))
			ExplosionDebris.burst(this, origin, material);
		if (moveBlocks && ripples.isEmpty()) remove();
	}

	private void advance() {
		if (waveTick >= 100 || !rays.isEmpty() && rays.getFirst().position().getWorld() != player.getWorld()) {
			remove();
			return;
		}
		waveTick++;
		crests.removeIf(crest -> {
			int age = waveTick - crest.born();
			if (age >= 8) {
				expired.put(crest.ray(), crest.display());
				return true;
			}
			// A new display starts as air. Match that one-frame gap before moving
			// the old one, so it never sweeps sideways between successive crests.
			if (age == 7 && waveTick * WAVE_STEP < Math.min(32, range) && crest.display().isValid()) {
				crest.display().setBlock(org.bukkit.Material.AIR.createBlockData());
			}
			// A crest lives eight ticks. Its only two updates move .46 and .11 blocks,
			// both above the quiet limit. No per-crest tracking allocation is needed.
			if (age % DisplayMotion.TICKS != 0) return false;
			var transform = crest.display().getTransformation();
			transform.getTranslation().y = (float) Math.sin(age * Math.PI / 8) * .5f;
			if (age == DisplayMotion.TICKS && crest.display().getInterpolationDuration() == 0)
				crest.display().setInterpolationDuration(DisplayMotion.TICKS);
			DisplayMotion.transform(crest.display(), transform);
			return false;
		});
		try {
			rays.removeIf(ray -> !advanceRay(ray));
		} finally {
			discardExpired();
		}
		if (rays.isEmpty() && crests.isEmpty()) remove();
	}

	private void discardExpired() {
		if (expired.isEmpty()) return;
		expired.values().forEach(BlockDisplay::remove);
		expired.clear();
	}

	private boolean emitCrest(Ray ray, Location at, Block ground) {
		Location base = at.clone().subtract(.325, 0, .325);
		BlockDisplay display = expired.get(ray);
		boolean reused = display != null && display.isValid() && display.getWorld() == base.getWorld()
				&& display.getBlock().getMaterial().isAir() && display.teleport(base);
		if (isRemoved()) return false;
		if (!reused) display = DisplaySpawn.pending(base);
		if (isRemoved() || !display.isValid()) { display.remove(); return false; }
		if (reused) expired.remove(ray);
		else display.setPersistent(false);
		crests.add(new Crest(display, waveTick, ray));
		display.setInterpolationDuration(reused ? 0 : DisplayMotion.TICKS);
		var transform = display.getTransformation();
		transform.getTranslation().zero();
		transform.getScale().set(.65f, .28f, .65f);
		display.setTransformation(transform);
		display.setBlock(ground.getBlockData());
		return true;
	}

	private boolean advanceRay(Ray ray) {
		double remaining = Math.min(32, range) - (waveTick - 1) * WAVE_STEP;
		if (isRemoved() || !(remaining > 0)) return false;
		Location at = ray.position();
		Location next = at.clone().add(ray.heading().clone().multiply(Math.min(WAVE_STEP, remaining)));
		Block ground = earthSupport(next);
		if (ground == null) return false;
		next.setY(surfaceY(ground));
		if (Math.abs(next.getY() - at.getY()) > 1.1 || GeneralMethods.isRegionProtectedFromBuild(this, next)) return false;
		Vector step = next.toVector().subtract(at.toVector());
		Location rayStart = at.clone().add(0, .2, 0);
		Vector path = step.clone();
		// Follow an uneven layer on the same level while keeping real walls and steps solid.
		if (at.getBlockY() == next.getBlockY() && at.getY() != next.getY()) {
			rayStart.setY(Math.max(at.getY(), next.getY()) + .2);
			path.setY(0);
		}
		if (at.getWorld().rayTraceBlocks(rayStart, path.clone().normalize(), path.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) return false;
		at.add(step);
		if (waveTick % 2 == 0) {
			if (getConfig().getBoolean("Abilities.Earth.Shockwave.BlockDisplays", true)) {
				if (!emitCrest(ray, at, ground)) return false;
			} else at.getWorld().spawnParticle(Particle.BLOCK, at, 4, .25, .15, .25, 0, ground.getBlockData());
			TeamContact.sample(this, next.add(0, .15, 0), ray.heading());
		}
		for (var entity : GeneralMethods.getEntitiesAroundPoint(this, at, 1.2)) {
			if (!(entity instanceof LivingEntity victim) || entity.equals(player) || hit.contains(entity.getUniqueId())
					|| Math.abs(entity.getLocation().getY() - at.getY()) >= 1.2
					|| GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())
					|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, entity.getLocation())) continue;
			if (!victim.isValid() || victim.isDead() || victim.isInvulnerable() || victim.hasMetadata("BendingImmunity")
					|| entity instanceof Player other && (!player.getWorld().getPVP() || !player.canSee(other)
					|| other.getGameMode() == org.bukkit.GameMode.CREATIVE || other.getGameMode() == org.bukkit.GameMode.SPECTATOR
					|| com.projectsevenhavens.command.Commands.invincible.contains(entity.getName()))) continue;
			if (BendingBoardManager.isTeammate(player, entity)) continue;
			Vector line = victim.getLocation().add(0, victim.getHeight() / 2, 0).toVector().subtract(at.clone().add(0,.3,0).toVector());
			if (line.lengthSquared() > .001 && at.getWorld().rayTraceBlocks(at.clone().add(0,.3,0), line.clone().normalize(), line.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
			final Player caster = player;
			final Location struckAt = victim.getLocation();
			double health = victim.getHealth() + victim.getAbsorptionAmount();
			if (!DamageHandler.damageEntityConfirmed(victim, damage, this)
					|| victim.getHealth() + victim.getAbsorptionAmount() >= health || isRemoved()) continue;
			hit.add(victim.getUniqueId());
			applyHitImpulse(this, caster, at.getWorld(), victim, struckAt,
					ray.heading().clone().multiply(knockback).setY(.3));
			com.projectsevenhavens.ability.AirAbility.breakBreathbendingHold(victim);
		}
		return true;
	}

	static void applyHitImpulse(final EarthAbility source, final Player caster, final World world,
			final LivingEntity victim, final Location struckAt, final Vector impulse) {
		if (!permitsHitImpulse(source, caster, world, victim, struckAt, impulse)) return;
		GeneralMethods.trySetVelocity(source, victim, impulse, (affected, actual) ->
				affected == victim && permitsHitImpulse(source, caster, world, victim, struckAt, actual));
	}

	private static boolean permitsHitImpulse(final EarthAbility source, final Player caster, final World world,
			final LivingEntity victim, final Location struckAt, final Vector impulse) {
		if (source.isRemoved() || source.getPlayer() != caster || caster == null || !caster.isOnline() || caster.isDead()
				|| caster.getWorld() != world || struckAt.getWorld() != world || victim.getWorld() != world
				|| !victim.isValid() || victim.isDead() || victim.hasMetadata("BendingMovementImmunity")
				|| victim.getLocation().distanceSquared(struckAt) > .000001 || !Double.isFinite(impulse.lengthSquared())) return false;
		// Check the direction actually sent after Spigot's velocity cap, including event modifications.
		final Vector applied = new Vector(Math.clamp(impulse.getX(), -4, 4), Math.clamp(impulse.getY(), -4, 4),
				Math.clamp(impulse.getZ(), -4, 4));
		final int samples = Math.max(1, (int) Math.ceil(applied.length() / .2));
		for (int i = 0; i <= samples; ++i) {
			final Location at = struckAt.clone().add(applied.clone().multiply(i / (double) samples));
			final int y = at.getBlockY();
			if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
					|| !world.getWorldBorder().isInside(at) || GeneralMethods.isRegionProtectedFromBuild(source, at)) return false;
		}
		return true;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		discardExpired();
		for (Crest crest : crests) crest.display().remove();
		crests.clear();
		super.remove();
		if (movesTerrain()) for (Ripple ripple : List.copyOf(ripples)) ripple.remove();
	}

	@Override
	public String getName() {
		return "Shockwave";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public boolean isCharged() {
		return this.charged;
	}

	public void setCharged(final boolean charged) {
		this.charged = charged;
	}

	public long getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final long chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getAngle() {
		return this.angle;
	}

	public void setAngle(final double angle) {
		this.angle = angle;
	}

	public double getThreshold() {
		return this.threshold;
	}

	public void setThreshold(final double threshold) {
		this.threshold = threshold;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
