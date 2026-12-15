package com.projectsevenhavens.waterbending;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.TempBlock;

public class WaterBubble extends WaterAbility {

	@Attribute("Click" + Attribute.DURATION)
	private long clickDuration;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double maxRadius;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute("RequireAir")
	private boolean requireAir;

	private boolean isShift;
    private boolean committed;
	private double radius;
	private boolean removing;
	private boolean detached;
	private static final int MAX_SHRINKING = 32;
	private final Map<Block, TempBlock> waterOrigins = new ConcurrentHashMap<>();
	private Location location;
	private int preparedSlot;
	private long lastActivationTick; // Age of this cast at the last accepted input.

	public WaterBubble(final Player player, final boolean isShift) {
		super(player);

		this.setFields();

		if (this.bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		}

		// A paid, shrinking pocket finishes on its own. Only the live pocket accepts a refresh.
		WaterBubble bubble = active(player);
		if (bubble != null && bubble.location.getWorld() == player.getWorld()) {
			bubble.removing = false;
			bubble.isShift = isShift;
			bubble.lastActivationTick = bubble.getRunningTicks();
			bubble.preparedSlot = player.getInventory().getHeldItemSlot() + 1;
			return;
		}
		if (bubble != null) bubble.remove();
		if (active(player) != null || getAbilities(player, WaterBubble.class).size() >= MAX_SHRINKING) return;

		if (this.requireAir) {
			final Location eyeLocation = player.getEyeLocation();
			final var world = player.getWorld();
			if (eyeLocation.getBlockY() < world.getMinHeight() || eyeLocation.getBlockY() >= world.getMaxHeight()
					|| !world.isChunkLoaded(eyeLocation.getBlockX() >> 4, eyeLocation.getBlockZ() >> 4)) return;
			final Block eye = eyeLocation.getBlock();
			if (!eye.isPassable() || eye.isLiquid() || eye.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()) return;
		}

		this.radius = 0;
		this.isShift = isShift;
		this.location = player.getLocation();
		this.preparedSlot = player.getInventory().getHeldItemSlot() + 1;

		this.start(false);
		// AbilityStartEvent can have opened a pocket already.
		if (isStarted() && !isRemoved() && getAbilities(player, WaterBubble.class).stream()
				.anyMatch(other -> other != this && !other.isRemoved() && !other.detached)) remove();
	}

	private static WaterBubble active(Player player) {
		for (WaterBubble bubble : getAbilities(player, WaterBubble.class)) {
			if (!bubble.isRemoved() && !bubble.detached) return bubble;
		}
		return null;
	}

	static void release(Player player) {
		WaterBubble bubble = active(player);
		if (bubble != null && bubble.isShift) bubble.removing = true;
	}

	static void bindingChanged(Player player, int slot) {
		WaterBubble bubble = active(player);
		if (bubble != null && bubble.preparedSlot == slot) bubble.remove();
	}

	public void setFields() {
		this.clickDuration = ConfigManager.defaultConfig.get().getLong("Abilities.Water.WaterBubble.ClickDuration");
		this.maxRadius = Math.clamp(ConfigManager.defaultConfig.get().getDouble("Abilities.Water.WaterBubble.Radius"), .1, 8);
		this.speed = Math.clamp(ConfigManager.defaultConfig.get().getDouble("Abilities.Water.WaterBubble.Speed"), .05, 2);
		this.requireAir = ConfigManager.defaultConfig.get().getBoolean("Abilities.Water.WaterBubble.MustStartAboveWater");
	}

	@Override
	public String getName() {
		return "WaterBubble";
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || this.location.getWorld() != player.getWorld()
				|| !detached && !getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot))
				|| !committed && getRunningTicks() > 2400
				|| !this.bPlayer.canBendIgnoreBindsCooldowns(this) || isRemoved()
				|| !Double.isFinite(this.maxRadius) || !Double.isFinite(this.speed)) {
			remove();
			return;
		}
		if (this.isShift && !this.player.isSneaking()) this.removing = true;

		if ((!this.isShift && getRunningTicks() - this.lastActivationTick > Math.max(0, this.clickDuration / 50))
				|| this.maxRadius < this.radius) {
			this.removing = true;
		}

		if (this.removing) {
			if (committed) detached = true;
			this.radius -= WaterPace.UTILITY.scale(this.speed);

			if (this.radius <= 0.1) {
				this.remove();
				return;
			}
		} else {
			this.radius += WaterPace.UTILITY.scale(this.speed);

			if (this.radius > this.maxRadius) {
				this.radius = this.maxRadius;
			}
		}

		final Location center = this.player.getLocation();
		this.location = center;
		double squared = radius * radius;
		this.waterOrigins.entrySet().removeIf(entry -> {
			final Block block = entry.getKey();
			final TempBlock displacement = entry.getValue();
			if (!ownsDisplacement(block, displacement) || displacement.forgetIfExternallyChanged()) return true;
			if (block.getLocation().add(.5, .5, .5).distanceSquared(center) <= squared
					&& !com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, block.getLocation())) return false;
			displacement.revertBlock();
			return true;
		});
		int extent = (int)Math.ceil(radius);
		for (int x = -extent; x <= extent; x++) {
			for (int z = -extent; z <= extent; z++) {
				if (!center.getWorld().isChunkLoaded((center.getBlockX() + x) >> 4, (center.getBlockZ() + z) >> 4)) continue;
				for (int y = -extent; y <= extent; y++) {
					int height = center.getBlockY() + y;
					if (height < center.getWorld().getMinHeight() || height >= center.getWorld().getMaxHeight()) continue;
					Block block = center.getBlock().getRelative(x, y, z);
					if (isRemoved() || center.getWorld() != player.getWorld()) return;
					if (waterOrigins.containsKey(block) || block.getLocation().add(.5, .5, .5).distanceSquared(center) > squared
							|| !isWater(block) || TempBlock.isTempBlock(block) || block.getState() instanceof org.bukkit.block.TileState
							|| com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, block.getLocation())) continue;
					var data = block.getBlockData();
                    if (data instanceof Waterlogged wet && wet.isWaterlogged()) {
                        wet.setWaterlogged(false);
                    } else if (isWater(block.getType())) {
                        data = Material.AIR.createBlockData();
                    } else {
                        continue;
                    }
                    if (!committed) {
                        if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
                            remove();
                            return;
                        }
						if (isRemoved() || center.getWorld() != player.getWorld()) return;
						committed = true;
						if (removing) detached = true;
                    }
                    final TempBlock displacement = new TempBlock(block, data, this).setBendableSource(false);
					if (isRemoved() || center.getWorld() != player.getWorld()) {
						com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(displacement);
						return;
					}
					if (ownsDisplacement(block, displacement) && !displacement.forgetIfExternallyChanged()) {
                        waterOrigins.put(block, displacement);
                    }
				}
			}
		}
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return 0;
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
	public void remove() {
		if (isRemoved()) return;
		super.remove();

		this.waterOrigins.forEach((block, displacement) -> {
			if (ownsDisplacement(block, displacement) && !displacement.forgetIfExternallyChanged()) {
				displacement.revertBlock();
			}
		});
		this.waterOrigins.clear();
	}

    @Override
    public boolean consumesSustainedStamina() {
        return committed && !removing;
    }

	private static boolean ownsDisplacement(final Block block, final TempBlock displacement) {
		final var leases = TempBlock.getAll(block);
		return !displacement.isReverted() && leases != null && leases.contains(displacement);
	}

	/**
	 * Returns whether a current WaterBubble displacement is still exposed in the world.
	 *
	 * @param block The block being tested
	 * @return True if it's in use
	 */
	public static boolean isAir(final Block block) {
		if (block == null) return false;
		for (final WaterBubble bubble : CoreAbility.getAbilities(WaterBubble.class)) {
			final TempBlock displacement = bubble.waterOrigins.get(block);
			if (displacement != null && displacement.isExposed()) {
				return true;
			}
		}
		return false;
	}

}
