package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.ProjectileContact;

import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.DamageHandler;

public class FireWheel extends FireAbility implements ComboAbility {

	private static final double FLAME_EDGE = .125;
	private double launchAngle;
	private double traveled;
	private int age;
	private Location location;
	private Vector direction;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.HEIGHT) @DayNightFactor
	private double height;
	private double radius;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.FIRE_TICK) @DayNightFactor
	private double fireTicks;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private ArrayList<LivingEntity> affectedEntities;
	private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
	private static final java.util.Set<java.util.UUID> starting = new java.util.HashSet<>();

	public FireWheel(final Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBindsCooldowns(this)
				|| bPlayer.isOnCooldown(this) && !bPlayer.isAvatarState()
				|| hasAbility(player, FireWheel.class) || starting.contains(player.getUniqueId())) return;

		this.damage = getConfig().getDouble("Abilities.Fire.FireWheel.Damage");
		this.range = getConfig().getDouble("Abilities.Fire.FireWheel.Range");
		this.speed = getConfig().getDouble("Abilities.Fire.FireWheel.Speed");
		this.cooldown = getConfig().getLong("Abilities.Fire.FireWheel.Cooldown");
		this.fireTicks = getConfig().getDouble("Abilities.Fire.FireWheel.FireTicks");
		this.height = getConfig().getInt("Abilities.Fire.FireWheel.Height");

		this.affectedEntities = new ArrayList<>();
		this.location = GeneralMethods.getBendingPosition(player);
		this.direction = this.location.getDirection().setY(0);
		if (direction.lengthSquared() < 1e-8) return;
		direction.normalize();
		this.launchAngle = Math.atan2(direction.getZ(), direction.getX());
		this.location.add(direction.clone().multiply(1.2)).add(0, 1, 0);
		if (support(location.clone().subtract(0, 1, 0), 3) == null
				|| !allowedWheelPoint(location)) return;
		if (getAbilities(FireWheel.class).size() + starting.size() >= 128 || hasAbility(player, FireWheel.class)
				|| !starting.add(player.getUniqueId())) return;
		try {
			this.start();
		} finally {
			starting.remove(player.getUniqueId());
		}
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new FireWheel(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		var gestures = ConfigManager.defaultConfig.get().getStringList("Abilities.Fire.FireWheel.Combination");
		// Older installations already have the original default serialized in their config.
		if (gestures.equals(java.util.List.of("FireShield:SNEAK_DOWN", "FireShield:RIGHT_CLICK_BLOCK",
				"FireShield:RIGHT_CLICK_BLOCK", "Blaze:SNEAK_UP"))) {
			gestures = java.util.List.of("FireShield:SNEAK_DOWN", "FireShield:RIGHT_CLICK",
					"FireShield:RIGHT_CLICK", "Blaze:SNEAK_UP");
		}
		return ComboUtil.generateCombinationFromList(this, gestures);
	}

	@Override
	public void progress() {
		age = (int) getRunningTicks();
		if (age >= 400 || traveled >= range || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| !allowedWheelPoint(location)) {
			remove();
			return;
		}
		double form = Math.min(1, age / 10.0);
		radius = Math.max(.15, height * .5 * (.12 + .88 * form * form * (3 - 2 * form)));
		if (player.isSneaking()) {
			Vector look = GeneralMethods.getBendingEye(player).getDirection();
			double current = Math.atan2(direction.getZ(), direction.getX());
			double relative = Math.IEEEremainder(Math.atan2(look.getZ(), look.getX()) - launchAngle, 2 * Math.PI);
			double wanted = launchAngle + Math.clamp(relative, -Math.toRadians(35), Math.toRadians(35));
			double turn = Math.IEEEremainder(wanted - current, 2 * Math.PI);
			double angle = current + Math.clamp(turn, -Math.toRadians(2), Math.toRadians(2));
			direction = new Vector(Math.cos(angle), 0, Math.sin(angle));
		}
		if (age > 10) {
			double step = Math.clamp(speed, 0, 2) * Math.min(1, (age - 10) / 8.0);
			Location next = location.clone().add(direction.clone().multiply(step));
			Block floor = support(next.clone().subtract(0, radius, 0), 2);
			if (floor == null) { remove(); return; }
			next.setY(floor.getY() + 1 + radius);
			if (!allowedWheelPoint(next) || !clear(next, .15)) { remove(); return; }
			if (reactAlong(location, next.toVector().subtract(location.toVector()))) { remove(); return; }
			TerrainReactions.thaw(this, floor);
			Block above = floor.getRelative(0, 1, 0);
			if (TerrainReactions.snow(above.getType())) TerrainReactions.thaw(this, above);
			if (isRemoved()) return;
			traveled += location.distance(next);
			location = next;
		}
		for (int i = 0; i < 40; i++) {
			double angle = i * Math.PI / 20 - age * .22;
			ember(angle, radius * (1 + .025 * Math.sin(angle * 3 + age * .18)), 0, .035);
			if (i % 13 == 0) for (int tail = 1; tail <= 3; tail++)
				ember(angle + tail * .12, radius * (1 - tail * .08), tail * .035, .04);
		}
		if (age % 8 == 0) location.getWorld().playSound(location, Sound.BLOCK_FIRE_AMBIENT, .5F, 1.15F);
		double reach = radius + FLAME_EDGE;
		for (Entity entity : location.getWorld().getNearbyEntities(location, reach, reach, reach)) {
			if (isRemoved() || !allowedWheelPoint(location)) return;
			if (!(entity instanceof LivingEntity living) || hit.contains(living.getUniqueId())
					|| !loadedWheelPoint(living.getLocation()) || !canAffectTarget(this, living)) continue;
			Location center = living.getLocation().add(0, living.getHeight() / 2, 0);
			if (!touchesWheel(living) || GeneralMethods.isRegionProtectedFromBuild(this, center) || !clear(center, .10)
                    || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center) || com.projectsevenhavens.firebending.FireShield.isWithinShield(center, player)) continue;
			if (reactAt(center, direction)) { remove(); return; }
			double health = living.getHealth() + living.getAbsorptionAmount();
			DamageHandler.damageEntity(living, damage, this);
			if (living.getHealth() + living.getAbsorptionAmount() >= health) continue;
			hit.add(living.getUniqueId());
			affectedEntities.add(living);
			if (isRemoved() || !allowedWheelPoint(location)) return;
			if (fireTicks <= 0 || !loadedWheelPoint(living.getLocation()) || !canAffectTarget(this, living)) continue;
			if (living.getBoundingBox().getCenter().distanceSquared(center.toVector()) < .000001)
				FireDamageTimer.ignite(this, living, Math.clamp((int) (fireTicks * 20), 1, 1200));
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		boolean recover = isStarted();
		super.remove();
		if (recover) bPlayer.addCooldown(this);
	}

	// The wheel is a vertical disc in the plane of travel. At the nearest body height,
	// only the chord between the front and back rim can touch the target.
	private boolean touchesWheel(LivingEntity target) {
		var body = target.getBoundingBox();
		double y = Math.clamp(location.getY(), body.getMinY(), body.getMaxY());
		double offset = y - location.getY();
		if (Math.abs(offset) > radius) return false;
		Vector half = direction.clone().multiply(Math.sqrt(Math.max(0, radius * radius - offset * offset)));
		Location middle = location.clone().add(0, offset, 0);
		return ProjectileContact.touches(middle.clone().subtract(half), middle.add(half), FLAME_EDGE, body);
	}

	private Block support(final Location feet, final int drop) {
		for (int dy = 1; dy >= -drop; dy--) {
			final Location footing = feet.clone().add(0, dy, 0);
			final Location clearance = footing.clone().add(0, 1, 0);
			if (!loadedWheelPoint(footing) || !loadedWheelPoint(clearance)) continue;
			final Block floor = footing.getBlock();
			final Block above = clearance.getBlock();
			if (floor.getType().isSolid() && !(floor.getState() instanceof org.bukkit.block.TileState)
					&& above.isPassable() && !above.isLiquid()
					&& (!(above.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet) || !wet.isWaterlogged())) return floor;
		}
		return null;
	}

	private boolean loadedWheelPoint(final Location point) {
		final var world = point.getWorld();
		return world != null && world == player.getWorld()
				&& point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private boolean allowedWheelPoint(final Location point) {
		return loadedWheelPoint(point) && !GeneralMethods.isRegionProtectedFromBuild(this, point);
	}

	private boolean clear(Location to, double width) {
		if (to.getWorld() != location.getWorld() || !loadedWheelPoint(to)) return false;
		Vector delta = to.toVector().subtract(location.toVector());
		var world = location.getWorld();
		int steps = Math.max(1, (int) Math.ceil(delta.length() / .2));
		for (int step = 1; step <= steps; step++) {
			Vector sample = location.toVector().add(delta.clone().multiply(step / (double) steps));
			var box = org.bukkit.util.BoundingBox.of(sample, width, width, width);
			for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
				for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
					if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
					for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
						if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
						Block block = world.getBlockAt(x, y, z);
						if (block.isLiquid() || !block.isPassable() && block.getBoundingBox().overlaps(box)) return false;
					}
				}
			}
		}
		return true;
	}
	private void ember(double angle, double size, double lift, double spread) {
		Location point = location.clone().add(direction.clone().multiply(Math.cos(angle) * size)).add(0, Math.sin(angle) * size + lift, 0);
		if (allowedWheelPoint(point)) playFirebendingParticles(point, 1, spread, spread, spread);
	}
	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "FireWheel";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public ArrayList<LivingEntity> getAffectedEntities() {
		return this.affectedEntities;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FIRE_SHOT;
    }
}
