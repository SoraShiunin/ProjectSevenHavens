package com.projectsevenhavens.firebending;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.BlueFireAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

public class BlazeArc extends FireAbility {

	private static final long DISSIPATE_REMOVE_TIME = 400;

	private long time;
	private long interval;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	private Location origin;
	private Location location;
	private Vector direction;

	public BlazeArc(final Player player, final Location location, final Vector direction, final double range) {
		super(player);
		this.range = range;
		this.speed = getConfig().getLong("Abilities.Fire.Blaze.Speed");
		this.interval = (long) Math.max(50, Math.ceil(1000.0 / Math.clamp(this.speed, 1, 200)));

		/*if(bPlayer.canUseSubElement(SubElement.BLUE_FIRE)) {
			this.range += BlueFireAbility.getRangeFactor() * range - range;
		}*/

		this.origin = location.clone();
		this.location = this.origin.clone();

		this.direction = direction.clone();
		this.direction.setY(0);
		this.direction = this.direction.clone().normalize();
		this.location = this.location.clone().add(this.direction);

		this.time = System.currentTimeMillis();
		this.start(false);
	}

	private void ignite(final Block block) {
		if (!isFire(block.getType()) && !isAir(block.getType())) {
			if (canFireGrief()) {
				if (isPlant(block) || isSnow(block)) {
					new PlantRegrowth(this.player, block);
				}
			}
		}

		if (isIgnitable(block)) {
			createTempFire(block.getLocation(), Math.max(1L, getConfig().getLong("Abilities.Fire.Blaze.FireDuration", DISSIPATE_REMOVE_TIME)));
		}
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		} else if (System.currentTimeMillis() - this.time >= this.interval) {
			this.location = this.location.clone().add(this.direction);
			this.time = System.currentTimeMillis();

			final Block block = this.location.getBlock();
			if (this.location.distanceSquared(this.origin) > this.range * this.range) {
				this.remove();
				return;
			} else if (GeneralMethods.isRegionProtectedFromBuild(this, this.location)) {
				this.remove();
				return;
			} else if (isFire(block.getType())) {
				return;
			}

			final Block ignitable = getIgnitable(block);
			if (ignitable != null && !GeneralMethods.isRegionProtectedFromBuild(this, ignitable.getLocation())) {
				this.ignite(ignitable);
				int difference = ignitable.getY() - this.location.getBlockY();
				this.location.add(0, difference, 0);
			} else {
				remove();
				return;
			}
		}
	}

	public Block getIgnitable(final Block block) {
		return findIgnitable(block);
	}

	static boolean canStartBranch(Location origin, Vector direction, FireAbility parent) {
		Vector flat = direction.clone().setY(0);
		if (flat.lengthSquared() < .000001) return false;
		Location start = origin.clone().add(flat.normalize().multiply(2));
		if (GeneralMethods.isRegionProtectedFromBuild(parent, start)) return false;
		Block candidate = findIgnitable(start.getBlock());
		return candidate != null && !GeneralMethods.isRegionProtectedFromBuild(parent, candidate.getLocation());
	}

	private static Block findIgnitable(final Block block) {

		Block[] blockArr = { block.getRelative(BlockFace.UP), block, block.getRelative(BlockFace.DOWN) };

		for (int i = 0; i < 3; i++) {
			if (isFire(blockArr[i].getType()) || (!TempBlock.isTempBlock(blockArr[i])
                    && isIgnitable(blockArr[i]) && blockArr[i].getRelative(BlockFace.DOWN).getType().isSolid())) {
				return blockArr[i];
			}
		}

		return null;
	}

	public static void removeAroundPoint(final Location location, final double radius) {
		for (final BlazeArc stream : getAbilities(BlazeArc.class)) {
			if (stream.location.getWorld().equals(location.getWorld())) {
				if (stream.location.distanceSquared(location) <= radius * radius) {
					stream.remove();
				}
			}
		}
	}

	@Override
	public String getName() {
		return "Blaze";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		}
		return this.origin;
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

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public static long getDissipateRemoveTime() {
		return DISSIPATE_REMOVE_TIME;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
