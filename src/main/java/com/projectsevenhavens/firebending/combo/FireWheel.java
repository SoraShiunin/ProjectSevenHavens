package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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

	private static final double FLAME_EDGE = BloodTuning.Constant_FireWheel_FLAME_EDGE;
	private double launchAngle;
	private double traveled;
	private final double[] chord = new double[4];
	private final double[] wheelMotion = new double[4];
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

		var gate1411 = BloodGate.FireWheel_FireWheel_gate1.observe(bPlayer == null);
		if (gate1411.probe == 2) gate1411 = gate1411.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1411.probe == 3) gate1411 = gate1411.observe(bPlayer.isOnCooldown(this));
		if (gate1411.probe == 4) gate1411 = gate1411.observe(bPlayer.isAvatarState());
		if (gate1411.probe == 5) gate1411 = gate1411.observe(hasAbility(player, FireWheel.class));
		if (gate1411.probe == 6) gate1411 = gate1411.observe(starting.contains(player.getUniqueId()));
		if (gate1411.accept()) return;

		this.damage = getConfig().getDouble("Abilities.Fire.FireWheel.Damage");
		this.range = getConfig().getDouble("Abilities.Fire.FireWheel.Range");
		this.speed = getConfig().getDouble("Abilities.Fire.FireWheel.Speed");
		this.cooldown = getConfig().getLong("Abilities.Fire.FireWheel.Cooldown");
		this.fireTicks = getConfig().getDouble("Abilities.Fire.FireWheel.FireTicks");
		this.height = getConfig().getInt("Abilities.Fire.FireWheel.Height");

		this.affectedEntities = new ArrayList<>();
		this.location = GeneralMethods.getBendingPosition(player);
		this.direction = this.location.getDirection().setY(0);
		double[] launch = new double[6];
		if (!BloodRules.speed_launch(direction.getX(), direction.getZ(), launch)) return;
		direction = new Vector(launch[0], launch[1], launch[2]);
		this.launchAngle = Math.atan2(direction.getZ(), direction.getX());
		this.location.add(launch[3], launch[4], launch[5]).add(0, 1, 0);
		var gate1412 = BloodGate.FireWheel_FireWheel_gate2.observe(support(location.clone().subtract(0, 1, 0), 3) == null);
		if (gate1412.probe == 2) gate1412 = gate1412.observe(allowedWheelPoint(location));
		if (gate1412.accept()) return;
		var decision751 = BloodGate.FireWheel_FireWheel_decision1.observe(BloodTuning.Quota_FireWheelCasts.admit(getAbilities(FireWheel.class).size() + starting.size()));
		if (decision751.probe == 2) decision751 = decision751.observe(hasAbility(player, FireWheel.class));
		if (decision751.probe == 3) decision751 = decision751.observe(starting.add(player.getUniqueId()));
		if (decision751.accept()) return;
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
		var decision752 = BloodGate.FireWheel_progress_decision1.observe(BloodRules.combojet_wheel_live(age, traveled, range));
		if (decision752.probe == 2) decision752 = decision752.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision752.probe == 3) decision752 = decision752.observe(allowedWheelPoint(location));
		if (decision752.accept()) {
			remove();
			return;
		}
		double[] flames = new double[52 * 4];
		boolean rolling = BloodRules.combojet_wheel(age, height, speed, Math.PI, wheelMotion, flames);
		radius = wheelMotion[0];
		if (BloodGate.FireWheel_sneakEdge.observe(player.isSneaking()).accept()) {
			Vector look = GeneralMethods.getBendingEye(player).getDirection();
			double current = Math.atan2(direction.getZ(), direction.getX());
			double relative = Math.IEEEremainder(Math.atan2(look.getZ(), look.getX()) - launchAngle, 2 * Math.PI);
			double angle = BloodRules.combojet_turn(launchAngle, current, relative, Math.toRadians(35), Math.toRadians(2), 2 * Math.PI);
			direction = new Vector(Math.cos(angle), 0, Math.sin(angle));
		}
		if (rolling) {
			double[] stride = new double[4];
			BloodRules.speed_step(direction.getX(), direction.getY(), direction.getZ(), wheelMotion[1], radius, stride);
			Location next = location.clone().add(stride[0], stride[1], stride[2]);
			Block floor = support(next.clone().add(0, stride[3], 0), 2);
			if (floor == null) { remove(); return; }
			next.setY(floor.getY() + 1 + radius);
			var gate1413 = BloodGate.FireWheel_progress_gate1.observe(allowedWheelPoint(next));
			if (gate1413.probe == 2) gate1413 = gate1413.observe(clear(next, .15));
			if (gate1413.accept()) { remove(); return; }
			if (reactAlong(location, next.toVector().subtract(location.toVector()))) { remove(); return; }
			TerrainReactions.thaw(this, floor);
			Block above = floor.getRelative(0, 1, 0);
			if (TerrainReactions.snow(above.getType())) TerrainReactions.thaw(this, above);
			if (isRemoved()) return;
			traveled += location.distance(next);
			location = next;
		}
		double[] trig = new double[((int) wheelMotion[2] / 4) * 3];
		for (int i = 0, j = 0; j < trig.length; i += 4, j += 3) {
			trig[j] = Math.cos(flames[i]);
			trig[j+1] = Math.sin(flames[i]);
			trig[j+2] = Math.sin(flames[i+1]);
		}
		double reach = BloodRules.speed_embers(direction.getX(), direction.getY(), direction.getZ(), radius, FLAME_EDGE, trig, flames);
		for (int i = 0, j = 0; j < trig.length; i += 4, j += 3) {
			Location point = location.clone().add(flames[i], flames[i+1], flames[i+2]).add(0, trig[j], 0);
			double spread = flames[i+3];
			if (allowedWheelPoint(point)) playFirebendingParticles(point, 1, spread, spread, spread);
		}
		if (wheelMotion[3] != 0) location.getWorld().playSound(location, Sound.BLOCK_FIRE_AMBIENT, .5F, 1.15F);
		targets: for (Entity entity : location.getWorld().getNearbyEntities(location, reach, reach, reach)) {
			var gate1414 = BloodGate.FireWheel_progress_gate2.observe(isRemoved());
			if (gate1414.probe == 2) gate1414 = gate1414.observe(allowedWheelPoint(location));
			if (gate1414.accept()) return;
			if (!(entity instanceof LivingEntity living)) continue;
			var liveBranch413 = BloodGate.FireWheel_progress_branch1.observe(hit.contains(living.getUniqueId()));
			if (liveBranch413.probe == 2) liveBranch413 = liveBranch413.observe(loadedWheelPoint(living.getLocation()));
			if (liveBranch413.probe == 3) liveBranch413 = liveBranch413.observe(canAffectTarget(this, living));
			if (liveBranch413.accept()) continue;
			Location center = living.getLocation().add(0, living.getHeight() / 2, 0);
			var gate1415 = BloodGate.FireWheel_progress_gate3.observe(touchesWheel(living));
			if (gate1415.probe == 2) gate1415 = gate1415.observe(GeneralMethods.isRegionProtectedFromBuild(this, center));
			if (gate1415.probe == 3) gate1415 = gate1415.observe(clear(center, .10));
			if (gate1415.probe == 4) gate1415 = gate1415.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center));
			if (gate1415.probe == 5) gate1415 = gate1415.observe(com.projectsevenhavens.firebending.FireShield.isWithinShield(center, player));
			if (gate1415.accept()) continue;
			if (reactAt(center, direction)) { remove(); return; }
			double health = living.getHealth() + living.getAbsorptionAmount();
			if (!DamageHandler.damageEntityConfirmed(living, damage, this)) continue;
			long actions = BloodRules.speed_hit(true, health, living.getHealth(), living.getAbsorptionAmount());
			for (; actions != 0; actions >>>= 4) {
				switch ((int) (actions & 15)) {
					case BloodRules.SPEED_OP_RECORD -> {
						hit.add(living.getUniqueId());
						affectedEntities.add(living);
					}
					case BloodRules.SPEED_OP_CHECK_BURN -> {
						var gate1416 = BloodGate.FireWheel_progress_gate4.observe(isRemoved());
						if (gate1416.probe == 2) gate1416 = gate1416.observe(allowedWheelPoint(location));
						if (gate1416.accept()) return;
						var gate1417 = BloodGate.FireWheel_progress_gate5.observe(fireTicks <= 0);
						if (gate1417.probe == 2) gate1417 = gate1417.observe(loadedWheelPoint(living.getLocation()));
						if (gate1417.probe == 3) gate1417 = gate1417.observe(canAffectTarget(this, living));
						if (gate1417.accept()) continue targets;
						if (!BloodRules.speed_still(true, living.getBoundingBox().getCenter().distanceSquared(center.toVector()))) continue targets;
					}
					case BloodRules.SPEED_OP_IGNITE -> FireDamageTimer.ignite(this, living, BloodRules.fire_burn_ticks(fireTicks));
					default -> throw new IllegalStateException("Unknown wheel contact action");
				}
			}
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
		if (!BloodRules.torches_chord(location.getY(), body.getMinY(), body.getMaxY(), radius,
				direction.getX(), direction.getY(), direction.getZ(), chord)) return false;
		Vector half = new Vector(chord[1], chord[2], chord[3]);
		Location middle = location.clone().add(0, chord[0], 0);
		return ProjectileContact.touches(middle.clone().subtract(half), middle.add(half), FLAME_EDGE, body);
	}

	private Block support(final Location feet, final int drop) {
		int[] levels = new int[5];
		int count = BloodRules.speed_support(drop, levels);
		for (int i = 0; i < count; i++) {
			int dy = levels[i];
			final Location footing = feet.clone().add(0, dy, 0);
			final Location clearance = footing.clone().add(0, 1, 0);
			var gate1418 = BloodGate.FireWheel_support_gate1.observe(loadedWheelPoint(footing));
			if (gate1418.probe == 2) gate1418 = gate1418.observe(loadedWheelPoint(clearance));
			if (gate1418.accept()) continue;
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
		var decision753 = BloodGate.FireWheel_loadedWheelPoint_decision1.observe(world != null);
		if (decision753.probe == 2) decision753 = decision753.observe(world == player.getWorld());
		if (decision753.probe == 3) decision753 = decision753.observe(point.getBlockY() >= world.getMinHeight());
		if (decision753.probe == 4) decision753 = decision753.observe(point.getBlockY() < world.getMaxHeight());
		if (decision753.probe == 5) decision753 = decision753.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
		return decision753.accept();
	}

	private boolean allowedWheelPoint(final Location point) {
		var policy = BloodGate.FireWheel_allowedWheelPoint;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> loadedWheelPoint(point);
		        case 2 -> GeneralMethods.isRegionProtectedFromBuild(this, point);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean clear(Location to, double width) {
		var gate1419 = BloodGate.FireWheel_clear_gate1.observe(to.getWorld() != location.getWorld());
		if (gate1419.probe == 2) gate1419 = gate1419.observe(loadedWheelPoint(to));
		if (gate1419.accept()) return false;
		Vector delta = to.toVector().subtract(location.toVector());
		var world = location.getWorld();
		double[] samples = new double[16 * 3];
		long first = 0;
		int count;
		do {
			count = BloodRules.combojet_samples(delta.getX(), delta.getY(), delta.getZ(), first, samples);
			for (int i = 0; i < 3 * count; i += 3) {
				Vector sample = location.toVector().add(new Vector(samples[i], samples[i+1], samples[i+2]));
				var box = org.bukkit.util.BoundingBox.of(sample, width, width, width);
				for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
					for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
						if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
						for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
							var gate1420 = BloodGate.FireWheel_clear_gate2.observe(y < world.getMinHeight());
							if (gate1420.probe == 2) gate1420 = gate1420.observe(y >= world.getMaxHeight());
							if (gate1420.accept()) return false;
							Block block = world.getBlockAt(x, y, z);
							var gate1421 = BloodGate.FireWheel_clear_gate3.observe(block.isLiquid());
							if (gate1421.probe == 2) gate1421 = gate1421.observe(block.isPassable());
							if (gate1421.probe == 3) gate1421 = gate1421.observe(block.getBoundingBox().overlaps(box));
							if (gate1421.accept()) return false;
						}
					}
				}
			}
			first += count;
		} while (count == samples.length / 3);
		return true;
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
		return com.projectsevenhavens.util.BloodCatalog.FireWheel.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireWheel.isHarmlessAbility;
	}

	public ArrayList<LivingEntity> getAffectedEntities() {
		return this.affectedEntities;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FIRE_SHOT;
    }
}
