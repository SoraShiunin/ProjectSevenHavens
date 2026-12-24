package com.projectsevenhavens.waterbending;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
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
		if (bubble != null && bubble.isShift) bubble.closePocket();
	}

	private void closePocket() {
		if (!committed || waterOrigins.isEmpty()) { remove(); return; }
		detached = true;
		removing = true;
	}

	private void ripple() {
		for (int i = 0; i < 10; i++) {
			double angle = i * Math.PI / 5;
			double x = Math.cos(angle), z = Math.sin(angle);
			Location edge = location.clone().add(radius * x, 0, radius * z);
			if (com.projectsevenhavens.interaction.CastChecks.permitted(this, edge))
				edge.getWorld().spawnParticle(Particle.SPLASH, edge, 0, -x, .1, -z, .06);
		}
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
		if (!removing && (isShift && !player.isSneaking()
				|| !isShift && getRunningTicks() - lastActivationTick > Math.max(0, clickDuration / 50)
				|| maxRadius < radius)) {
			closePocket();
			if (isRemoved()) return;
		}

		if (this.removing) {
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

		if (!detached) location = player.getLocation();
		final Location center = location;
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
		if (detached) {
			if (waterOrigins.isEmpty()) remove();
			else if (getRunningTicks() % 2 == 0) ripple();
			return;
		}
		int extent = (int)Math.ceil(radius);
		var world = center.getWorld();
		int baseX = center.getBlockX(), baseZ = center.getBlockZ();
		int bottom = Math.max(world.getMinHeight(), center.getBlockY() - extent);
		int top = Math.min(world.getMaxHeight() - 1, center.getBlockY() + extent);
		// Reject outside cell centers before fetching block wrappers. Keep the same
		// x/z/y visit order and every check on water that could actually be displaced.
		for (int x = -extent; x <= extent; x++) {
			double dx = baseX + x + .5 - center.getX();
			for (int z = -extent; z <= extent; z++) {
				double dz = baseZ + z + .5 - center.getZ();
				if (dx * dx + dz * dz > squared || !world.isChunkLoaded((baseX + x) >> 4, (baseZ + z) >> 4)) continue;
				for (int height = bottom; height <= top; height++) {
					double dy = height + .5 - center.getY();
					if (dx * dx + dy * dy + dz * dz > squared) continue;
					if (isRemoved() || world != player.getWorld()) return;
					Block block = world.getBlockAt(baseX + x, height, baseZ + z);
					if (waterOrigins.containsKey(block)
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
		return location == null ? null : location.clone();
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
