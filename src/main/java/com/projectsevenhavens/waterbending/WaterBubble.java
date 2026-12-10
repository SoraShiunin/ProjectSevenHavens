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
	private boolean removing = false; // Is true when the radius is shrinking.
	private final Map<Block, TempBlock> waterOrigins = new ConcurrentHashMap<>();
	private Location location;
	private long lastActivationTick; // Age of this cast at the last accepted input.

	public WaterBubble(final Player player, final boolean isShift) {
		super(player);

		this.setFields();

		if (this.bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		}

		final WaterBubble bubble = CoreAbility.getAbility(player, WaterBubble.class);
		if (bubble != null) {
			if (bubble.location.getWorld().equals(player.getWorld())) {
				bubble.removing = false;
				bubble.isShift = isShift;
				bubble.lastActivationTick = bubble.getRunningTicks();
				return;
			}
			bubble.remove();
		}

		final Block eye = player.getEyeLocation().getBlock();
		if (this.requireAir && (eye.getType().isSolid() || eye.isLiquid())) {
			return;
		}

		this.radius = 0;
		this.isShift = isShift;
		this.location = player.getLocation();

		this.start(false);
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
		if (!this.location.getWorld().equals(this.player.getWorld())) {
			remove();
			return;
		}
		if (!this.bPlayer.canBend(this) || (this.isShift && !this.player.isSneaking())) this.removing = true;

		if ((!this.isShift && getRunningTicks() - this.lastActivationTick > Math.max(0, this.clickDuration / 50))
				|| this.maxRadius < this.radius) {
			this.removing = true;
		}

		if (this.removing) {
			this.radius -= this.speed;

			if (this.radius <= 0.1) {
				this.remove();
				return;
			}
		} else {
			this.radius += this.speed;

			if (this.radius > this.maxRadius) {
				this.radius = this.maxRadius;
			}
		}

		final Location center = this.player.getLocation();
		this.location = center;
		double squared = radius * radius;
		this.waterOrigins.entrySet().removeIf(entry -> {
			Block block = entry.getKey();
			if (block.getLocation().add(.5, .5, .5).distanceSquared(center) <= squared
					&& !com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, block.getLocation())) return false;
			entry.getValue().revertBlock();
			return true;
		});
		int extent = (int)Math.ceil(radius);
		for (int x = -extent; x <= extent; x++) {
			for (int z = -extent; z <= extent; z++) {
				if (!center.getWorld().isChunkLoaded((center.getBlockX() + x) >> 4, (center.getBlockZ() + z) >> 4)) continue;
				for (int y = -extent; y <= extent; y++) {
					Block block = center.getBlock().getRelative(x, y, z);
					if (block.getY() < center.getWorld().getMinHeight() || block.getY() >= center.getWorld().getMaxHeight()
							|| waterOrigins.containsKey(block) || block.getLocation().add(.5, .5, .5).distanceSquared(center) > squared
							|| !isWater(block) || TempBlock.isTempBlock(block) || block.getState() instanceof org.bukkit.inventory.InventoryHolder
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
                        committed = true;
                    }
                    waterOrigins.put(block, new TempBlock(block, data, this).setBendableSource(false));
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
		super.remove();

		this.waterOrigins.values().forEach(TempBlock::revertBlock);
		this.waterOrigins.clear();
	}

    @Override
    public boolean consumesSustainedStamina() {
        return committed && !removing;
    }

	/**
	 * Returns whether the block provided is one of the air blocks used by
	 * WaterBubble
	 *
	 * @param block The block being tested
	 * @return True if it's in use
	 */
	public static boolean isAir(final Block block) {
		for (final WaterBubble bubble : CoreAbility.getAbilities(WaterBubble.class)) {
			if (bubble.waterOrigins.containsKey(block)) {
				return true;
			}
		}
		return false;
	}

}
