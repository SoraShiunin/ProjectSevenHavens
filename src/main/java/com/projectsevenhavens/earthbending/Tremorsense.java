package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.attribute.Attribute;

public class Tremorsense extends EarthAbility {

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

		this.start();
		if (clicked && this.isStarted() && !this.isRemoved()) {
			this.bPlayer.addCooldown(this);
			this.activate();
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
						foundAir = true;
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
		return this.isEnabled() && this.bPlayer != null && this.bPlayer.isTremorSensing() && this.bPlayer.canBendPassive(this)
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
		this.revertGlowBlock();
		this.block = null;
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
		if (!this.canGlow() || !loaded(feet) || feet.getBlock().getLightLevel() > this.lightThreshold) {
			this.remove();
		} else {
			this.tryToSetGlowBlock();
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
