package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.Comparator;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Color;
import org.bukkit.Effect;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Server;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.attribute.Attribute;

public class Tremorsense extends EarthAbility {

	private static final Particle.DustOptions FOOTSTEP = new Particle.DustOptions(Color.fromRGB(214, 174, 108), .65f);
	private long senseUntil = -1;
	private byte lightThreshold;
	@Attribute("Depth")
	private int maxDepth;
	@Attribute(Attribute.RADIUS)
	private int radius;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Block block;
	@Attribute(Attribute.RANGE)
	private int stickyRange;

	private boolean canBreak = false;
	private Block breakBlock;
	private boolean glowing;

	public Tremorsense(final Player player, final boolean clicked) {
		super(player);

		if (this.bPlayer == null || (clicked ? !this.bPlayer.canBendIgnoreBinds(this) : !this.canGlow())) return;

		this.setFields();
		final Location feet = player.getLocation();
		if (!loaded(feet) || !player.isOnGround() || feet.getBlock().getLightLevel() >= this.lightThreshold
				|| !this.validSupport(feet.clone().subtract(0, 1, 0).getBlock())) return;

		final boolean alreadySensing = hasAbility(player, Tremorsense.class);
		this.start();
		if (clicked && this.isStarted() && !this.isRemoved()) {
			try {
				this.bPlayer.addCooldown(this);
				this.activate();
			} finally {
				if (alreadySensing) this.remove();
			}
		}
	}

	private void setFields() {
		this.maxDepth = getConfig().getInt("Abilities.Earth.Tremorsense.MaxDepth");
		this.radius = getConfig().getInt("Abilities.Earth.Tremorsense.Radius");
		this.lightThreshold = (byte) getConfig().getInt("Abilities.Earth.Tremorsense.LightThreshold");
		this.cooldown = getConfig().getLong("Abilities.Earth.Tremorsense.Cooldown");
		this.stickyRange = getConfig().getInt("Abilities.Earth.Tremorsense.StickyRange");
	}

	private void activate() {
		final Block block = this.player.getLocation().subtract(0, 1, 0).getBlock();
		if (!this.player.isOnGround() || !this.validSupport(block)) return;
		for (int i = -this.radius; i <= this.radius; i++) {
			for (int j = -this.radius; j <= this.radius; j++) {
				boolean earth = false;
				boolean foundAir = false;
				Block smokeBlock = null;

				for (int k = 0; k <= this.maxDepth; k++) {
					final Block blocki = block.getRelative(BlockFace.EAST, i).getRelative(BlockFace.NORTH, j).getRelative(BlockFace.DOWN, k);
					// An unavailable or protected cell stops this column; it cannot reveal what is beneath.
					if (!loaded(blocki.getLocation()) || RegionProtection.isRegionProtected(this, blocki.getLocation())) {
						break;
					}
					if (this.isEarthbendable(blocki) && !earth) {
						earth = true;
						smokeBlock = blocki;
					} else if (!this.isEarthbendable(blocki) && earth) {
						foundAir = ElementalAbility.isAir(blocki.getType());
						break;
					} else if (!this.isEarthbendable(blocki) && !earth && !ElementalAbility.isAir(blocki.getType())) {
						break;
					}
				}
				if (foundAir && smokeBlock != null) {
					final Location marker = smokeBlock.getLocation().add(0, 1, 0);
					if (loaded(marker) && !RegionProtection.isRegionProtected(this, marker)) {
						this.player.playEffect(marker, Effect.SMOKE, 4);
					}
				}
			}
		}
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean validSupport(final Block support) {
		final Location at = support.getLocation();
		return loaded(at) && support.getWorld().equals(this.player.getWorld()) && support.getType().isSolid()
				&& !support.isLiquid() && this.isEarthbendable(support) && !RegionProtection.isRegionProtected(this, at);
	}

	private boolean canGlow() {
		return this.player.isOnline() && this.player.isValid() && !this.player.isDead() && this.player.getGameMode() != GameMode.SPECTATOR
				&& this.isEnabled() && this.bPlayer != null && this.bPlayer.isTremorSensing() && this.bPlayer.canBendPassive(this)
				&& this.bPlayer.canBind(this) && this.bPlayer.isElementToggled(this.getElement())
				&& (this.bPlayer.isToggled()
					|| !ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"))
				&& !this.bPlayer.isChiBlocked() && !this.bPlayer.isParalyzed() && !this.bPlayer.isBloodbent()
				&& !this.bPlayer.isControlledByMetalClips();
	}

	private void tryToSetGlowBlock() {
		if (this.block != null && !this.player.getWorld().equals(this.block.getWorld())) {
			this.remove();
			return;
		}
		if (!this.player.isOnGround()) {
			this.discardGlowBlock();
			return;
		}
		final Location at = this.player.getLocation().subtract(0, 1, 0);
		if (!loaded(at) || RegionProtection.isRegionProtected(this, at)) {
			this.discardGlowBlock();
			return;
		}
		final Block standBlock = at.getBlock();
		if (this.validSupport(standBlock) && !(standBlock.getBlockData() instanceof Slab)) {
			if (!standBlock.equals(this.block)) {
				this.revertGlowBlock();
				this.block = standBlock;
			}
			if (!this.glowing) this.showGlowBlock();
		} else if (this.block != null
				&& (!this.validSupport(this.block) || this.stickyRange <= 0
					|| at.distanceSquared(this.block.getLocation()) > (double)this.stickyRange * this.stickyRange)) {
			this.discardGlowBlock();
		}
	}

	private void discardGlowBlock() {
		this.senseUntil = -1;
		this.revertGlowBlock();
		this.block = null;
	}

	// Only mark feet that are already visible to this viewer. No client outlines or cached targets.
	private void sense(final Location feet) {
		if (!this.glowing || this.block == null || !this.block.equals(feet.clone().subtract(0, .06, 0).getBlock())
				|| this.player.hasPotionEffect(PotionEffectType.DARKNESS)
				|| Smokescreen.getBlindedToAbility().containsKey(this.player.getName())) {
			this.senseUntil = -1;
			return;
		}
		final long now = this.getRunningTicks();
		final boolean blind = this.player.hasPotionEffect(PotionEffectType.BLINDNESS);
		if (blind || this.player.isSneaking()) this.senseUntil = now + 15;
		if (now > this.senseUntil || (now + this.player.getEntityId()) % 3 != 0 || this.radius <= 0) return;
		if (!grounded(this.player, feet)) return;
		// Cap the blind multiplier at near visibility, even with a large configured scan radius.
		final double range = Math.min(blind ? 4 : 16, this.radius * (blind ? 5.0 : 1.0) * (isSand(this.block) ? .4 : 1));
		final var filter = GeneralMethods.getEntityFilter();
		final var candidates = new ArrayList<LivingEntity>();
		int inspected = 0;
		for (var entity : feet.getWorld().getNearbyEntities(feet, range, range, range)) {
			if (++inspected > 128) break;
			if (!(entity instanceof LivingEntity target) || target == this.player || target instanceof ArmorStand
					|| !filter.test(target) || target.isDead() || target.isInvisible() || target.hasMetadata("NPC")
					|| target instanceof Player other && other.getGameMode() == GameMode.CREATIVE
					|| target.getLocation().distanceSquared(feet) > range * range) continue;
			candidates.add(target);
		}
		candidates.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(feet)));
		int shown = 0;
		for (int i = 0; i < Math.min(candidates.size(), 16) && shown < 8; i++) {
			final var target = candidates.get(i);
			final Location at = target.getLocation();
			if (this.isRemoved() || feet.getWorld() != this.player.getWorld()) return;
			if (at.getWorld() != feet.getWorld() || !this.player.canSee(target) || !target.getTrackedBy().contains(this.player)
					|| !grounded(target, at)) continue;
			final Location marker = at.clone().add(0, .12, 0);
			if (!clearSight(marker) || !this.player.hasLineOfSight(target) || this.isRemoved()) continue;
			this.player.spawnParticle(Particle.DUST, marker, 1, .08, .02, .08, 0, FOOTSTEP);
			shown++;
		}
	}

	private boolean grounded(LivingEntity body, Location at) {
		if (!body.isOnGround() || !EarthAim.loaded(at) || RegionProtection.isRegionProtected(this, at)) return false;
		final Location below = at.clone().subtract(0, .06, 0);
		if (!EarthAim.loaded(below)) return false;
		final Block floor = below.getBlock();
		if (!EarthColumnGuard.canCaptureDrySource(this, floor)) return false;
		final var bounds = body.getBoundingBox().expand(.08);
		for (var shape : floor.getCollisionShape().getBoundingBoxes()) {
			if (shape.clone().shift(floor.getX(), floor.getY(), floor.getZ()).overlaps(bounds)) return true;
		}
		return false;
	}

	private boolean clearSight(Location marker) {
		final Location eye = this.player.getEyeLocation();
		if (eye.getWorld() != marker.getWorld() || !EarthAim.loaded(eye) || !EarthAim.loaded(marker)
				|| RegionProtection.isRegionProtected(this, marker)) return false;
		final var direction = marker.toVector().subtract(eye.toVector());
		final double distance = direction.length();
		if (distance < .01 || distance > 18) return false;
		// Avoid ray traces loading adjacent chunks, including at a diagonal corner.
		final int maxX = Math.max(eye.getBlockX(), marker.getBlockX()) >> 4;
		final int maxZ = Math.max(eye.getBlockZ(), marker.getBlockZ()) >> 4;
		for (int x = Math.min(eye.getBlockX(), marker.getBlockX()) >> 4; x <= maxX; x++) {
			for (int z = Math.min(eye.getBlockZ(), marker.getBlockZ()) >> 4; z <= maxZ; z++) {
				if (!eye.getWorld().isChunkLoaded(x, z)) return false;
			}
		}
		return eye.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.ALWAYS, false) == null;
	}

	public boolean canBreak() {
		return canBreak;
	}

	public void setUpBreaking() {
		this.canBreak = true;
		this.breakBlock = this.block;
		revertGlowBlock();
	}

	public void revertGlowBlock() {
		if (this.glowing && this.block != null && this.player.isOnline() && this.player.getWorld().equals(this.block.getWorld())
				&& loaded(this.block.getLocation())) {
			this.player.sendBlockChange(this.block.getLocation(), this.block.getBlockData());
		}
		this.glowing = false;
	}

	public void showGlowBlock() {
		if (this.block != null && this.player.isOnGround() && this.validSupport(this.block)) {
			if (this.canBreak && this.block.getX() == this.breakBlock.getX() && this.block.getZ() == this.breakBlock.getZ()) {
				return;
			}
			this.canBreak = false;
			this.player.sendBlockChange(this.block.getLocation(), Material.GLOWSTONE.createBlockData());
			this.glowing = true;
		}
	}

	/**
	 * @return True if Tremorsense has a light right now
	 */
	public boolean isGlowing() {
		return this.glowing;
	}

	@Override
	public void remove() {
		super.remove();
		this.revertGlowBlock();
	}

	@Override
	public void progress() {
		final Location feet = this.player.getLocation();
		if (!this.canGlow() || !EarthAim.loaded(feet) || feet.getBlock().getLightLevel() > this.lightThreshold
				|| RegionProtection.isRegionProtected(this, feet)) {
			this.remove();
		} else {
			this.tryToSetGlowBlock();
			if (!this.isRemoved()) this.sense(feet);
		}
	}

	public static void manage(final Server server) {
		for (final Player player : server.getOnlinePlayers()) {

			if (canTremorSense(player) && !hasAbility(player, Tremorsense.class)) {
				new Tremorsense(player, false);
			}
		}
	}

	public static boolean canTremorSense(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

		final Tremorsense this_ = (Tremorsense) getAbility(Tremorsense.class);

		if (this_ != null && bPlayer != null && this_.isEnabled() && bPlayer.canBendPassive(this_) && bPlayer.canUsePassive(this_)) {
			return true;
		}

		return false;
	}

	@Override
	public String getName() {
		return "Tremorsense";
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
		return true;
	}

	public byte getLightThreshold() {
		return this.lightThreshold;
	}

	public void setLightThreshold(final byte lightThreshold) {
		this.lightThreshold = lightThreshold;
	}

	public int getMaxDepth() {
		return this.maxDepth;
	}

	public void setMaxDepth(final int maxDepth) {
		this.maxDepth = maxDepth;
	}

	public int getRadius() {
		return this.radius;
	}

	public void setRadius(final int radius) {
		this.radius = radius;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
