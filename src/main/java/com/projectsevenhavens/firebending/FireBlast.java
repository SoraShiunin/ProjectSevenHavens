package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.LinkedHashMap;
import java.util.Map;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ProjectileContact;
import org.bukkit.Location;
import org.bukkit.Material;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.block.Furnace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.FluidCollisionMode;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

public class FireBlast extends FireAbility {

	private static final int MAX_TICKS = BloodTuning.Constant_FireBlast_MAX_TICKS;
	private static final BlockFace[] FACES = {
		BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.WEST, BlockFace.EAST
	};

	@Attribute("PowerFurnace")
	private boolean powerFurnace;
	private boolean showParticles;
	private boolean dissipate;
	private boolean isFireBurst = false;
	private boolean inheritsBurstAttributes;
	private boolean fireBurstIgnite;
	private int ticks;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double speedFactor;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double collisionRadius;
	@Attribute(Attribute.FIRE_TICK) @DayNightFactor
	private double fireTicks;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	private double flameRadius;
	private final double[] blastPlan = new double[6], impulsePlan = new double[3];
	private Random random;
	private Location location;
	private Location origin;

	// Initialize on the first terrain contact, after the native library is available.
	static final class HeatTrail {
		static final BlockFace[] DIRECT = order(false);
		static final BlockFace[] CHARGED = order(true);

		private static BlockFace[] order(boolean charged) {
			int[] path = new int[FACES.length];
			int count = BloodRules.combustionflight_neighbors(charged, path);
			BlockFace[] neighbors = new BlockFace[count];
			for (int i = 0; i < count; i++) neighbors[i] = FACES[path[i]];
			return neighbors;
		}
	}
	private Vector direction;
	private Steering steering;
	private List<Block> safeBlocks;
	private Map<Block, TempBlock> drying = new LinkedHashMap<>();
	private BurstGroup group;
	private long visibleAfter = Long.MAX_VALUE;
	private boolean retiring;
	private long lastObjectPush = Long.MIN_VALUE;

	/** The last live ray retires terrain borrowed by this burst, including earlier rays. */
	static final class BurstGroup {
		final Map<Block, TempBlock> drying = new LinkedHashMap<>();
		final int[] ledger = new int[3];

		double join(double radius) { return BloodRules.combustionflight_group(0, radius, ledger); }
		boolean retire() { return BloodRules.combustionflight_group(1, 0, ledger) != 0; }
		void credit() { BloodRules.combustionflight_group(2, 0, ledger); }
		boolean saturated() { return ledger[2] != 0; }
	}

	static long blastCapacityUsed() {
		return blastCapacity(false);
	}

	private static long blastCapacity(boolean admission) {
		return BloodRules.finalcoal_capacity(getAbilities(FireBlastCharged.class).size(),
				getAbilities(FireBlast.class).stream().filter(ray -> !ray.isFireBurst).limit(256).count(), admission);
	}

	static long activeBursts() {
		return getAbilities(FireBlast.class).stream().map(ray -> ray.group)
				.filter(java.util.Objects::nonNull).distinct().limit(128).count();
	}

	void joinBurst(BurstGroup group) {
		this.group = group;
		drying = group.drying;
		collisionRadius = group.join(collisionRadius);
	}

	void showAfter(long age) {
		visibleAfter = age;
	}

	@Override
	public boolean consumesSustainedStamina() {
		return BloodGate.FireBlast_consumesSustainedStamina.observe(isFireBurst).accept();
	}

	public FireBlast(final Location location, final Vector direction, final Player player, final double damage, final List<Block> safeBlocks) {
		this(location, direction, player, damage, safeBlocks, null);
	}

	FireBlast(final Location location, final Vector direction, final Player player, final double damage, final List<Block> safeBlocks, FireBurst parent) {
		super(player);

		var gate1172 = BloodGate.FireBlast_FireBlast_gate1.observe(bPlayer == null);
		if (gate1172.probe == 2) gate1172 = gate1172.observe(loaded(location));
		if (gate1172.probe == 3) gate1172 = gate1172.observe(player.getWorld() != location.getWorld());
		if (gate1172.probe == 4) gate1172 = gate1172.observe(immersed(location.getBlock()));
		if (gate1172.accept()) {
			return;
		}

		this.setFields(true);
		this.safeBlocks = safeBlocks;
		this.damage = damage;
		// Inherit the parent's final values before start() caches attributes for future recalculation.
		if (parent != null) {
			inheritsBurstAttributes = true;
			range = parent.getRange();
		}
		this.location = location.clone();
		this.origin = location.clone();
		this.direction = aimAt(direction.clone());

		this.start(false);
	}

	public boolean inheritsBurstAttributes() {
		return inheritsBurstAttributes;
	}
	
	public FireBlast(final Player player) {
		super(player);

		var gate1173 = BloodGate.FireBlast_FireBlast_gate2.observe(this.bPlayer == null);
		if (gate1173.probe == 2) gate1173 = gate1173.observe(this.bPlayer.isOnCooldown("FireBlast"));
		if (gate1173.probe == 3) gate1173 = gate1173.observe(FireBlastCharged.isCharging(player));
		if (gate1173.probe == 4) gate1173 = gate1173.observe(blastCapacity(true) < 0);
		if (gate1173.accept()) return;
		final Location eye = GeneralMethods.getBendingEye(player);
		var gate1174 = BloodGate.FireBlast_FireBlast_gate3.observe(loaded(eye));
		if (gate1174.probe == 2) gate1174 = gate1174.observe(immersed(eye.getBlock()));
		if (gate1174.probe == 3) gate1174 = gate1174.observe(RegionProtection.isRegionProtected(this, eye));
		if (gate1174.accept()) return;

		this.setFields(false);
		this.isFireBurst = false;
		this.safeBlocks = new ArrayList<>();
		this.location = eye.clone();
		this.origin = eye.clone();
		this.direction = aimAt(eye.getDirection());
		steering = new Steering();
		// Sweep the opening offset on the first tick, before any target behind it can be hit.

		this.start();
		var effectGate204 = BloodGate.FireBlast_FireBlast_effect1.observe(isStarted());
		if (effectGate204.probe == 2) effectGate204 = effectGate204.observe(isRemoved());
		if (effectGate204.accept()) this.bPlayer.addCooldown("FireBlast", this.cooldown);
	}

	private Vector aimAt(Vector muzzle) {
		range = BloodRules.combustionflight_muzzle(inheritsBurstAttributes, range, muzzle.getX(), muzzle.getY(), muzzle.getZ(), impulsePlan);
		return muzzle.setX(impulsePlan[0]).setY(impulsePlan[1]).setZ(impulsePlan[2]);
	}

	private void setFields(boolean burst) {
		this.isFireBurst = burst;
		this.powerFurnace = true;
		this.showParticles = true;
		this.fireBurstIgnite = getConfig().getBoolean("Abilities.Fire.FireBurst.Ignite");
		this.dissipate = getConfig().getBoolean("Abilities.Fire.FireBlast.Dissipate");
		String base = "Abilities.Fire.FireBlast.";
		String mode = burst ? "Abilities.Fire.FireBurst." : base;
		this.cooldown = getConfig().getLong(base + "Cooldown");
		this.range = getConfig().getDouble(mode + "Range", getConfig().getDouble(base + "Range"));
		this.speed = getConfig().getDouble(mode + "Speed", getConfig().getDouble(base + "Speed"));
		this.collisionRadius = getConfig().getDouble(mode + "CollisionRadius", getConfig().getDouble(base + "CollisionRadius"));
		this.fireTicks = getConfig().getDouble(mode + "FireTicks", getConfig().getDouble(base + "FireTicks"));
		this.knockback = getConfig().getDouble(mode + "Knockback", getConfig().getDouble(base + "Knockback"));
		this.flameRadius = getConfig().getDouble(mode + "FlameParticleRadius", getConfig().getDouble(base + "FlameParticleRadius"));
		this.damage = getConfig().getDouble(mode + "Damage");
		this.random = new Random();
	}

	private void advanceLocation(java.util.Collection<Entity> candidates) {
		int count = BloodRules.combustionflight_plume(isFireBurst, showParticles, flameRadius, blastPlan);
		flameRadius = blastPlan[0];
		int soundChance = (int) blastPlan[1];
		if (count != 0) playFirebendingParticles(location, count, flameRadius, flameRadius, flameRadius);

		emitFirebendingLight(this.location);

		sweep(candidates, speedFactor);
		var effectGate205 = BloodGate.FireBlast_advanceLocation_effect1.observe(isRemoved());
		if (effectGate205.probe == 2) effectGate205 = effectGate205.observe(this.random.nextInt(soundChance) == 0);
		if (effectGate205.accept()) playFirebendingSound(this.location);
	}

	/** Direct casts can follow small corrections. Spend a finite angle so sweeping the view cannot orbit a shot. */
	static final class Steering {
		private double remaining = Math.toRadians(8);
		private boolean spent;
		private final double[] correction = new double[4];

		Vector step(Player caster, Vector heading) {
			if (spent) return heading;
			Vector look = GeneralMethods.getBendingEye(caster).getDirection();
			double alignment = heading.dot(look);
			double turn = BloodRules.fire_turn(alignment, Math.acos(alignment), remaining, Math.toRadians(.75));
			if (turn == 0) return heading;
			spent = BloodRules.finalcoal_correct(heading.getX(), heading.getY(), heading.getZ(),
					look.getX(), look.getY(), look.getZ(), alignment, remaining, turn, Math.sin(turn), Math.cos(turn), correction);
			remaining = correction[3];
			return new Vector(correction[0], correction[1], correction[2]);
		}
	}

	static Location advanceSample(Location from, Location origin, double reach, double[] cursor) {
		int action = BloodRules.flare_step(from.getX(), from.getY(), from.getZ(), origin.getX(), origin.getY(), origin.getZ(), reach, cursor);
		Location next = from.clone();
		next.setX(cursor[5]);
		next.setY(cursor[6]);
		next.setZ(cursor[7]);
		if (!hasLoadedPath(from, next)) return null;
		if (next.getWorld() != origin.getWorld()) next.distanceSquared(origin);
		return action > 0 ? next : null;
	}

	private void sweep(java.util.Collection<Entity> candidates, double distance) {
		double[] stride = new double[8];
		stride[4] = BloodRules.blaze_stride(distance, false, direction.getX(), direction.getY(), direction.getZ(), stride);
		final double stepLength = stride[3];
		Block previousCell = null;
		while (stride[4] > 0) {
			Location next = advanceSample(location, origin, range, stride);
			var gate1175 = BloodGate.FireBlast_sweep_gate1.observe(next == null);
			if (gate1175.probe == 2) gate1175 = gate1175.observe(RegionProtection.isRegionProtected(this, next));
			if (gate1175.probe == 3) gate1175 = gate1175.observe(AirShield.blocksAttack(this, next));
			if (gate1175.probe == 4) gate1175 = gate1175.observe(FireShield.isWithinShield(next, player));
			if (gate1175.accept()) {
				remove();
				return;
			}
			Block contact = BlockSource.fireObstacle(location, direction, stepLength);
			var decision642 = BloodGate.FireBlast_sweep_decision1.observe(contact != null);
			if (decision642.probe == 2) decision642 = decision642.observe(BloodRules.combustionflight_probe(false, true, isFireBurst) == 1);
			if (decision642.probe == 3) decision642 = decision642.observe(touchesEarthBlast(this, contact, location, direction, stepLength));
			if (decision642.accept()) {
				remove();
				return;
			}
			if (isRemoved()) return;
			if (contact == null) contact = next.getBlock();
			var gate1176 = BloodGate.FireBlast_sweep_gate2.observe(contact != null);
			if (gate1176.probe == 2) gate1176 = gate1176.observe(contact.equals(previousCell));
			if (gate1176.probe == 3) gate1176 = gate1176.observe(checkLocation(contact, next));
			if (gate1176.accept()) return;
			if (isRemoved()) return;
			var gate1177 = BloodGate.FireBlast_sweep_gate3.observe(isFireBurst);
			if (gate1177.probe == 2) gate1177 = gate1177.observe(TeamContact.sample(this, next));
			if (gate1177.probe == 3) gate1177 = gate1177.observe(reactAt(next, direction));
			if (gate1177.accept()) { remove(); return; }
			previousCell = contact;
			Location from = location;
			location = next;
			checkTargets(candidates, from);
			if (isRemoved()) return;
		}
	}

	/** Both direct and legacy EarthBlast have a solid head. Meet its exposed face before wall impact. */
	static boolean touchesEarthBlast(FireAbility cast, Block block, Location from, Vector direction, double distance) {
		TempBlock layer = TempBlock.get(block);
		EarthBlast earth;
		if (layer == null) {
			Player partner = TeamComboManager.partner(cast.getPlayer());
			if (partner == null) return false;
			earth = getAbilities(partner, EarthBlast.class).stream()
					.filter(shot -> shot.liveLegacyStone(block)).findFirst().orElse(null);
			if (earth == null) return false;
		} else {
			if (!(layer.getAbility().orElse(null) instanceof EarthBlast shot)) return false;
			var liveBranch426 = BloodGate.FireBlast_touchesEarthBlast_branch1.observe(shot.isRemoved());
			if (liveBranch426.probe == 2) liveBranch426 = liveBranch426.observe(shot.isProgressing());
			if (liveBranch426.probe == 3) liveBranch426 = liveBranch426.observe(shot.isSettingUp());
			if (liveBranch426.probe == 4) liveBranch426 = liveBranch426.observe(layer.isExposed());
			if (liveBranch426.probe == 5) liveBranch426 = liveBranch426.observe(BlockSource.loaded(shot.getLocation()));
			if (liveBranch426.probe == 6) liveBranch426 = liveBranch426.observe(block.equals(shot.getLocation().getBlock()));
			if (liveBranch426.accept()) return false;
			earth = shot;
		}
		var hit = block.rayTrace(from, direction, distance + 1e-6, FluidCollisionMode.NEVER);
		if (hit == null) return false;
		Location face = hit.getHitPosition().toLocation(from.getWorld());
		double[] retreat = new double[3];
		BloodRules.flare_face(direction.getX(), direction.getY(), direction.getZ(), from.distance(face), retreat);
		face.subtract(retreat[0], retreat[1], retreat[2]);
		return CastChecks.permitted(cast, block.getLocation()) && CastChecks.permitted(earth, block.getLocation())
				&& CastChecks.permitted(cast, face) && !AirShield.blocksAttack(cast, from, face)
				&& !FireShield.isWithinShield(face, cast.getPlayer()) && !earth.isRemoved()
				&& (layer == null ? earth.liveLegacyStone(block) : layer.isExposed())
				&& TeamContact.sample(cast, face);
	}

	public boolean checkLocation(Block block) {
		return checkLocation(block, null);
	}

	private boolean checkLocation(Block block, Location next) {
		var decision643 = BloodGate.FireBlast_checkLocation_decision1.observe(loaded(block.getLocation()));
		if (decision643.probe == 2) decision643 = decision643.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
		boolean permitted = decision643.accept();
		var decision644 = BloodGate.FireBlast_checkLocation_decision2.observe(permitted);
		if (decision644.probe == 2) decision644 = decision644.observe(immersed(block));
		boolean wet = decision644.accept();
		int cellAction = BloodRules.combustionflight_cell(permitted, wet,
				wet && block.isLiquid() && !BlockSource.liquidStopsFire(block),
				permitted && !wet && isIce(block) && TerrainReactions.thaw(this, block));
		if (cellAction < 0) { remove(); return false; }
		if (cellAction > 0) return true;
		dryProjectileBlock(block, location, drying);
		for (BlockFace face : HeatTrail.DIRECT) {
			Block neighbor = block.getRelative(face);
			var liveBranch427 = BloodGate.FireBlast_checkLocation_branch1.observe(hasLoadedPath(location, neighbor.getLocation().add(.5, .5, .5)));
			if (liveBranch427.probe == 2) liveBranch427 = liveBranch427.observe(TerrainReactions.snow(neighbor.getType()));
			if (liveBranch427.accept()) dryProjectileBlock(neighbor, location, drying);
		}
		if (!block.isPassable()) {
			Furnace furnace = powerFurnace && block.getState() instanceof Furnace f ? f : null;
			Campfire camp = furnace == null && block.getBlockData() instanceof Campfire c ? c : null;
			boolean lit = camp != null && camp.isLit();
			var decision645 = BloodGate.FireBlast_checkLocation_decision3.observe(camp != null);
			if (decision645.probe == 2) decision645 = decision645.observe(lit);
			if (decision645.probe == 3) decision645 = decision645.observe(block.getType() == Material.SOUL_CAMPFIRE);
			boolean soul = decision645.accept();
			var decision646 = BloodGate.FireBlast_checkLocation_decision4.observe(furnace == null);
			if (decision646.probe == 2) decision646 = decision646.observe(camp == null);
			if (decision646.probe == 3) decision646 = decision646.observe(safeToInspectFire(location));
			if (decision646.probe == 4) decision646 = decision646.observe(isIgnitable(location.getBlock()));
			boolean ignitable = decision646.accept();
			var decision647 = BloodGate.FireBlast_checkLocation_decision5.observe(furnace == null);
			if (decision647.probe == 2) decision647 = decision647.observe(camp == null);
			if (decision647.probe == 3) decision647 = decision647.observe(ignitable);
			if (decision647.probe == 4) decision647 = decision647.observe(block.getType() == Material.WET_SPONGE);
			boolean sponge = decision647.accept();
			int action = BloodRules.flare_wall(furnace != null, camp != null, lit, soul,
					soul && bPlayer.canUseSubElement(SubElement.BLUE_FIRE), ignitable, isFireBurst, fireBurstIgnite, sponge);
			switch (action) {
				case 1 -> heatFurnace(block, furnace);
				case 2 -> {
					camp.setLit(true);
					block.setBlockData(camp);
				}
				case 3 -> ignite(location);
				case 4 -> dryContactedBlock(block, location, this);
			}
			var gate1178 = BloodGate.FireBlast_checkLocation_gate1.observe(next != null);
			if (gate1178.probe == 2) gate1178 = gate1178.observe(showParticles);
			if (gate1178.probe == 3) gate1178 = gate1178.observe(isFireBurst);
			if (gate1178.probe == 4) gate1178 = gate1178.observe(group == null);
			if (gate1178.probe == 5) gate1178 = gate1178.observe(drying.containsKey(block));
			if (gate1178.accept()) {
				wallImpact(this, block, location, next);
			}
			this.remove();
			return false;
		}
		return true;
	}

	/** Cosmetic only. A stopped shot must actually cross a solid face, even on partial blocks. */
	public static void wallImpact(FireAbility cast, Block block, Location from, Location to) {
		var gate1179 = BloodGate.FireBlast_wallImpact_gate1.observe(CastChecks.active(cast));
		if (gate1179.probe == 2) gate1179 = gate1179.observe(from.getWorld() != block.getWorld());
		if (gate1179.probe == 3) gate1179 = gate1179.observe(CastChecks.permitted(cast, block.getLocation()));
		if (gate1179.probe == 4) gate1179 = gate1179.observe(hasLoadedPath(from, to));
		if (gate1179.probe == 5) gate1179 = gate1179.observe(block.getType().isSolid());
		if (gate1179.probe == 6) gate1179 = gate1179.observe(block.isPassable());
		if (gate1179.probe == 7) gate1179 = gate1179.observe(immersed(from.getBlock()));
		if (gate1179.probe == 8) gate1179 = gate1179.observe(immersed(block));
		if (gate1179.probe == 9) gate1179 = gate1179.observe(isIce(block));
		if (gate1179.probe == 10) gate1179 = gate1179.observe(isSnow(block));
		if (gate1179.probe == 11) gate1179 = gate1179.observe(isPlant(block));
		if (gate1179.probe == 12) gate1179 = gate1179.observe(block.getType() == Material.WET_SPONGE);
		if (gate1179.probe == 13) gate1179 = gate1179.observe(TempBlock.isTempBlock(block));
		if (gate1179.probe == 14) gate1179 = gate1179.observe(block.getState() instanceof org.bukkit.block.TileState);
		if (gate1179.accept()) return;
		double[] ray = new double[3];
		double reach = BloodRules.flare_wall_ray(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), ray);
		if (reach < 0) return;
		var hit = block.rayTrace(from, new Vector(ray[0], ray[1], ray[2]), reach, FluidCollisionMode.NEVER);
		if (hit == null) return;
		Location face = hit.getHitPosition().toLocation(from.getWorld());
		if (AirShield.blocksAttack(cast, from, face)) return;
		for (FireShield shield : getAbilities(FireShield.class)) {
			var gate1180 = BloodGate.FireBlast_wallImpact_gate2.observe(shield.getPlayer() != cast.getPlayer());
			if (gate1180.probe == 2) gate1180 = gate1180.observe(shield.intercepts(cast, face));
			if (gate1180.accept()) return;
		}
		if (!CastChecks.active(cast)) return;
		Material accent = cast instanceof LightningAbility ? Material.LIGHT_BLUE_CONCRETE_POWDER
				: cast.getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK;
		ExplosionDebris.burst(cast, face, accent);
	}

	/** Check the live furnace and its inventory again after protection hooks, including smokers and blast furnaces. */
	private void heatFurnace(Block block, Furnace furnace) {
		String ability = isFireBurst ? "FireBurst" : "FireBlast";
		int setting = getConfig().getInt("Abilities.Fire." + ability + ".FurnaceHeatTicks", 800);
		int burn = furnace.getBurnTime();
		int desired = BloodRules.flare_furnace(setting, burn);
		var gate1181 = BloodGate.FireBlast_heatFurnace_gate1.observe(desired < 0);
		if (gate1181.probe == 2) gate1181 = gate1181.observe(TempBlock.isTempBlock(block));
		if (gate1181.accept()) return;
		var before = furnace.getSnapshotInventory().getContents();
		if (RegionProtection.isRegionProtected(this, block.getLocation()) || isRemoved() || !player.isOnline()
				|| player.isDead() || block.getWorld() != player.getWorld() || !loaded(block.getLocation())
				|| TempBlock.isTempBlock(block) || !(block.getState() instanceof Furnace current)
				|| !current.getBlockData().equals(furnace.getBlockData()) || current.getBurnTime() != burn
				|| !java.util.Arrays.equals(current.getSnapshotInventory().getContents(), before)) return;
		current.setBurnTime((short) desired);
		if (current.update(false, false)) return;
		// Only undo our own partial write. Never install an old inventory over a later edit.
		if (loaded(block.getLocation()) && block.getType() == furnace.getType()
				&& block.getState() instanceof Furnace partial && partial.getBurnTime() == desired) {
			partial.setBurnTime((short) burn);
			partial.update(false, false);
		}
	}

	@Override
	public void remove() {
		var gate1182 = BloodGate.FireBlast_remove_gate1.observe(retiring);
		if (gate1182.probe == 2) gate1182 = gate1182.observe(isRemoved());
		if (gate1182.accept()) return;
		retiring = true;
		try {
			var liveBranch428 = BloodGate.FireBlast_remove_branch1.observe(group == null);
			if (liveBranch428.probe == 2) liveBranch428 = liveBranch428.observe(group.retire());
			if (liveBranch428.accept()) revertProjectileDrying(drying);
		} finally {
			super.remove();
		}
	}
	private boolean movableContact(Entity entity) {
		var gate1183 = BloodGate.FireBlast_movableContact_gate1.observe(entity.isValid());
		if (gate1183.probe == 2) gate1183 = gate1183.observe(entity.isDead());
		if (gate1183.probe == 3) gate1183 = gate1183.observe(entity.getWorld() != location.getWorld());
		if (gate1183.probe == 4) gate1183 = gate1183.observe(entity.isInsideVehicle());
		if (gate1183.probe == 5) gate1183 = gate1183.observe(BendingBoardManager.blocksFriendlyFire(player, entity));
		if (gate1183.probe == 6) gate1183 = gate1183.observe(entity.hasMetadata("BendingImmunity"));
		if (gate1183.probe == 7) gate1183 = gate1183.observe(entity.isInvulnerable());
		if (gate1183.probe == 8) gate1183 = gate1183.observe(loaded(entity.getLocation()));
		if (gate1183.probe == 9) gate1183 = gate1183.observe(RegionProtection.isRegionProtected(this, entity.getLocation()));
		if (gate1183.accept()) return false;
		// Avoid moving displays, markers, passengers and occupied vehicles.
		if (entity instanceof org.bukkit.entity.Projectile projectile) {
			boolean excluded = projectile.getShooter() instanceof Entity owner && (owner.equals(player)
					|| BendingBoardManager.blocksFriendlyFire(player, owner)
					|| owner instanceof LivingEntity living && !canAffectTarget(this, living));
			return BloodRules.combustionflight_movable(true, excluded, !excluded && projectile.isOnGround(), false, false, false);
		}
		var decision648 = BloodGate.FireBlast_movableContact_decision1.observe(entity instanceof org.bukkit.entity.Item);
		if (decision648.probe == 2) decision648 = decision648.observe(entity instanceof org.bukkit.entity.ExperienceOrb);
		boolean loose = decision648.accept();
		var decision649 = BloodGate.FireBlast_movableContact_decision2.observe(loose);
		if (decision649.probe == 2) decision649 = decision649.observe(entity instanceof org.bukkit.entity.Vehicle);
		boolean vehicle = decision649.accept();
		return BloodRules.combustionflight_movable(false, false, false, loose, vehicle, vehicle && entity.getPassengers().isEmpty());
	}

	private void checkTargets(java.util.Collection<Entity> candidates, Location from) {
        var gate1184 = BloodGate.FireBlast_checkTargets_gate1.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, location));
        if (gate1184.probe == 2) gate1184 = gate1184.observe(FireShield.isWithinShield(location, player));
        if (gate1184.accept()) {
            remove();
            return;
        }
		Entity closest = null;
		double nearestDistance = Double.POSITIVE_INFINITY;
		double[] line = null;
		// Burst flames grow in flight. Two particle spreads cover the visible core of each ray.
		double extent = BloodRules.flare_extent(collisionRadius, flameRadius);
        for (Entity entity : candidates) {
			var box = entity.getBoundingBox();
			if (from.getWorld() != location.getWorld()) continue;
			double entry = BloodRules.flare_candidate(from.getX(), from.getY(), from.getZ(),
					location.getX(), location.getY(), location.getZ(), extent,
					box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(),
					Double.POSITIVE_INFINITY, nearestDistance, entity.getEntityId(), closest == null ? 0 : closest.getEntityId());
			if (entry < 0) continue;
			if (entity instanceof LivingEntity living ? !loaded(living.getLocation()) || !canAffectTarget(this, living)
					: !movableContact(entity)) continue;
			Vector center = entity.getBoundingBox().getCenter();
			if (line == null) line = new double[6];
			double length = BloodRules.combustionflight_sight(location.getX(), location.getY(), location.getZ(),
					center.getX(), center.getY(), center.getZ(), line);
			if (!hasLoadedPath(location, location.clone().add(line[0], line[1], line[2]))) continue;
			var gate1185 = BloodGate.FireBlast_checkTargets_gate2.observe(length > 0);
			if (gate1185.probe == 2) gate1185 = gate1185.observe(location.getWorld().rayTraceBlocks(location, new Vector(line[3], line[4], line[5]), length, FluidCollisionMode.NEVER, true) != null);
			if (gate1185.accept()) continue;
			closest = entity;
			nearestDistance = entry;
		}
		var liveBranch429 = BloodGate.FireBlast_checkTargets_branch1.observe(closest == null);
		if (liveBranch429.probe == 2) liveBranch429 = liveBranch429.observe(isRemoved());
		if (liveBranch429.accept()) return;
		if (!(closest instanceof LivingEntity nearest)) {
			Entity object = closest;
			long tick = getCurrentTick();
			if (!BloodRules.blaze_impulse(false, lastObjectPush, tick, knockback, direction.getX(),
					direction.getY(), direction.getZ(), impulsePlan)) return;
			lastObjectPush = tick;
			GeneralMethods.trySetVelocity(this, object, new Vector(impulsePlan[0], impulsePlan[1], impulsePlan[2]),
					(affected, velocity) -> affected == object && !isRemoved() && movableContact(object)
							&& ProjectileContact.touches(from, location, extent, object.getBoundingBox())
							&& com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, object, velocity));
			return;
		}
		// A wide blast can overlap the body before its centerline reaches an attached material.
		if (reactAt(nearest.getBoundingBox().getCenter().toLocation(location.getWorld()), direction)) { remove(); return; }
		double before = nearest.getHealth() + nearest.getAbsorptionAmount();
		// A vetoing listener may independently change health. Only an accepted strike can push or ignite.
		boolean confirmed = DamageHandler.damageEntityConfirmed(nearest, damage, this);
		double after = confirmed ? nearest.getHealth() + nearest.getAbsorptionAmount() : before;
		int hit = BloodRules.flare_hit(!isRemoved(), before, after);
		if (hit < 0) return;
		if (hit > 0) {
			var gate1186 = BloodGate.FireBlast_checkTargets_gate3.observe(loaded(nearest.getLocation()));
			if (gate1186.probe == 2) gate1186 = gate1186.observe(nearest.getWorld() != location.getWorld());
			if (gate1186.probe == 3) gate1186 = gate1186.observe(ProjectileContact.touches(from, location, extent, nearest.getBoundingBox()));
			if (gate1186.probe == 4) gate1186 = gate1186.observe(canAffectTarget(this, nearest));
			if (gate1186.accept()) {
				remove();
				return;
			}
			BloodRules.blaze_impulse(true, lastObjectPush, getCurrentTick(), knockback,
					direction.getX(), direction.getY(), direction.getZ(), impulsePlan);
			final Vector impulse = new Vector(impulsePlan[0], impulsePlan[1], impulsePlan[2]);
			final LivingEntity target = nearest;
			GeneralMethods.trySetVelocity(this, target, impulse, (affected, applied) -> {
				var decision650 = BloodGate.FireBlast_checkTargets_decision1.observe(affected == target);
				if (decision650.probe == 2) decision650 = decision650.observe(isRemoved());
				if (decision650.probe == 3) decision650 = decision650.observe(target.getWorld() == location.getWorld());
				if (decision650.probe == 4) decision650 = decision650.observe(canAffectTarget(this, target));
				if (decision650.probe == 5) decision650 = decision650.observe(ProjectileContact.touches(from, location, extent, target.getBoundingBox()));
				if (decision650.probe == 6) decision650 = decision650.observe(com.projectsevenhavens.airbending.AirMovementRoute.permitsImpulse(this, target, applied));
				return decision650.accept();
			});
			if (isRemoved()) return;
			var gate1187 = BloodGate.FireBlast_checkTargets_gate4.observe(target.getWorld() != location.getWorld());
			if (gate1187.probe == 2) gate1187 = gate1187.observe(ProjectileContact.touches(from, location, extent, target.getBoundingBox()));
			if (gate1187.probe == 3) gate1187 = gate1187.observe(canAffectTarget(this, target));
			if (gate1187.accept()) { remove(); return; }
			AirAbility.breakBreathbendingHold(nearest);
			if (fireTicks > 0) {
				FireDamageTimer.ignite(this, nearest, BloodRules.fire_burn_ticks(fireTicks));
			}
		}
		remove();
	}
	static boolean safeToInspectFire(Location point) {
		return hasLoadedPath(point.clone().subtract(1, 1, 1), point.clone().add(1, 1, 1));
	}

	private static final class Ignition {
		static final int[] NODES = new int[16];
		static final int FIRST = BloodRules.firecharge_ignition(NODES);
	}

	private void ignite(final Location location) {
		for (final Block block : GeneralMethods.getBlocksAroundPoint(location, this.collisionRadius)) {
			int cursor = Ignition.FIRST;
			while (cursor != 0) {
				int node = Ignition.NODES[cursor];
				boolean ok = true;
				switch (node & 15) {
					case BloodRules.FIRECHARGE_OP_LIVE -> ok = !isRemoved();
					case BloodRules.FIRECHARGE_OP_BUDGET -> ok = group == null || !group.saturated();
					case BloodRules.FIRECHARGE_OP_BURNABLE -> ok = canBurnCell(block);
					case BloodRules.FIRECHARGE_OP_IGNITABLE -> ok = isIgnitable(block);
					case BloodRules.FIRECHARGE_OP_BUILD -> ok = !RegionProtection.isRegionProtected(this, block.getLocation());
					case BloodRules.FIRECHARGE_OP_GRIEF -> ok = canFireGrief();
					case BloodRules.FIRECHARGE_OP_PLANT -> ok = isPlant(block);
					case BloodRules.FIRECHARGE_OP_SNOW -> ok = isSnow(block);
					case BloodRules.FIRECHARGE_OP_REGROWTH -> ok = PlantRegrowth.burn(this, block,
							cell -> canBurnCell(cell) && (!cell.equals(block) || isIgnitable(cell)),
							() -> createTempFire(block.getLocation()));
					case BloodRules.FIRECHARGE_OP_CREATE -> createTempFire(block.getLocation());
					case BloodRules.FIRECHARGE_OP_OWNED -> ok = group != null && getFlameSource(block) == this;
					case BloodRules.FIRECHARGE_OP_CREDIT -> group.credit();
					case BloodRules.FIRECHARGE_OP_STOP -> { return; }
					default -> throw new IllegalStateException("Unknown blast ignition operation");
				}
				cursor = (node >>> (ok ? 4 : 8)) & 15;
			}
		}
	}

	private boolean canBurnCell(Block block) {
		var gate1188 = BloodGate.FireBlast_canBurnCell_gate1.observe(isRemoved());
		if (gate1188.probe == 2) gate1188 = gate1188.observe(player.isOnline());
		if (gate1188.probe == 3) gate1188 = gate1188.observe(player.isDead());
		if (gate1188.probe == 4) gate1188 = gate1188.observe(player.getWorld() != block.getWorld());
		if (gate1188.probe == 5) gate1188 = gate1188.observe(safeToInspectFire(block.getLocation()));
		if (gate1188.accept()) return false;
		boolean safe = safeBlocks.contains(block);
		var decision651 = BloodGate.FireBlast_canBurnCell_decision1.observe(safe);
		if (decision651.probe == 2) decision651 = decision651.observe(TempBlock.isTempBlock(block));
		boolean temporary = decision651.accept();
		return BloodRules.combustionflight_burn(safe, temporary, isFireBurst,
				!safe && !temporary && isFireBurst ? player.getLocation().distanceSquared(block.getLocation()) : 0);
	}

	private static boolean immersed(Block block) {
		var policy = BloodGate.FireBlast_immersed;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> block.isLiquid();
		        case 2 -> isWater(block.getBlockData());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static boolean loaded(Location point) {
		final var world = point.getWorld();
		return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	/** Guard every chunk touched by a short ray, including corners between the sampled endpoints. */
	static boolean hasLoadedPath(Location from, Location to) {
		final var world = from.getWorld();
		if (world != to.getWorld() || !loaded(from) || !loaded(to)) return false;
		int ax = from.getBlockX(), bx = to.getBlockX(), az = from.getBlockZ(), bz = to.getBlockZ();
		var gate1189 = BloodGate.FireBlast_hasLoadedPath_gate1.observe((ax >> 4) == (bx >> 4));
		if (gate1189.probe == 2) gate1189 = gate1189.observe((az >> 4) == (bz >> 4));
		if (gate1189.accept()) return world.isChunkLoaded(ax >> 4, az >> 4);
		int[] bounds = new int[4];
		if (!BloodRules.combustionflight_chunks(ax, az, bx, bz, bounds)) return false;
		int minX = bounds[0], maxX = bounds[1], minZ = bounds[2], maxZ = bounds[3];
		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				if (!world.isChunkLoaded(x, z)) return false;
			}
		}
		return true;
	}

	@Override
	public void progress() {
		var gate1190 = BloodGate.FireBlast_progress_gate1.observe(loaded(this.location));
		if (gate1190.probe == 2) gate1190 = gate1190.observe(player.getWorld() != this.location.getWorld());
		if (gate1190.probe == 3) gate1190 = gate1190.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1190.probe == 4) gate1190 = gate1190.observe(RegionProtection.isRegionProtected(this, this.location));
		if (gate1190.accept()) {
			this.remove();
			return;
		}

		int phase = BloodRules.flare_blast(speed, range, collisionRadius, ticks, MAX_TICKS,
				isFireBurst, getRunningTicks(), visibleAfter, location.distanceSquared(origin), showParticles, blastPlan);
		if (phase < 0) { remove(); return; }
		ticks = (int) blastPlan[5];
		range = blastPlan[0];
		collisionRadius = blastPlan[1];
		speedFactor = blastPlan[2];
		showParticles = (phase & 8) != 0;
		if ((phase & 1) == 0) { remove(); return; }

		double scanRadius = blastPlan[4];
		boolean opening = (phase & 4) != 0;
		var effectGate206 = BloodGate.FireBlast_progress_effect1.observe((phase & 2) != 0);
		if (effectGate206.probe == 2) effectGate206 = effectGate206.observe(steering != null);
		if (effectGate206.probe == 3) effectGate206 = effectGate206.observe("FireBlast".equalsIgnoreCase(bPlayer.getBoundAbilityName()));
		if (effectGate206.accept())
			direction = steering.step(player, direction);
		var candidates = location.getWorld().getNearbyEntities(location, scanRadius, scanRadius, scanRadius);
		if (opening) sweep(candidates, 1);
		else checkTargets(candidates, location);
		if (isRemoved()) return;
		this.advanceLocation(candidates);
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean annihilateBlasts(final Location location, final double radius, final Player source) {
		final int checks = BloodRules.firecharge_search(false, true);
		boolean broke = false;
		shots: for (final FireBlast blast : getAbilities(FireBlast.class)) {
			final Location shot = blast.location;
			for (int plan = checks; plan != 0; plan >>>= 4) {
				switch (plan & 15) {
					case BloodRules.FIRECHARGE_OP_WORLD -> { if (!location.getWorld().equals(shot.getWorld())) continue shots; }
					case BloodRules.FIRECHARGE_OP_FOREIGN -> { if (blast.player.equals(source)) continue shots; }
					case BloodRules.FIRECHARGE_OP_NEAR -> { if (!withinRadius(location, shot, radius)) continue shots; }
					case BloodRules.FIRECHARGE_OP_REMOVE -> {
						blast.remove();
						broke = true;
					}
					default -> throw new IllegalStateException("Unknown direct blast scan operation");
				}
			}
		}
		// Still visit charged shots if a direct blast was removed.
		return FireBlastCharged.annihilateBlasts(location, radius, source) || broke;
	}

	static boolean withinRadius(Location at, Location shot, double radius) {
		if (at.getWorld() != shot.getWorld()) at.distanceSquared(shot);
		return BloodRules.combustionflight_near(at.getX(), at.getY(), at.getZ(), shot.getX(), shot.getY(), shot.getZ(), radius);
	}

	public static ArrayList<FireBlast> getAroundPoint(final Location location, final double radius) {
		final ArrayList<FireBlast> list = new ArrayList<FireBlast>();
		for (final FireBlast fireBlast : getAbilities(FireBlast.class)) {
			final Location fireblastlocation = fireBlast.location;
			if (location.getWorld().equals(fireblastlocation.getWorld())) {
				if (withinRadius(location, fireblastlocation, radius)) {
					list.add(fireBlast);
				}
			}
		}
		return list;
	}

	public static void removeFireBlastsAroundPoint(final Location location, final double radius) {
		for (final FireBlast fireBlast : getAbilities(FireBlast.class)) {
			final Location fireBlastLocation = fireBlast.location;
			if (location.getWorld().equals(fireBlastLocation.getWorld())) {
				if (withinRadius(location, fireBlastLocation, radius)) {
					fireBlast.remove();
				}
			}
		}
		FireBlastCharged.removeFireballsAroundPoint(location, radius);
	}

	@Override
	public String getName() {
		return this.isFireBurst ? "FireBurst" : "FireBlast";
	}

	@Override
	public Location getLocation() {
		return this.location != null ? this.location : this.origin;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireBlast.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireBlast.isHarmlessAbility;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isPowerFurnace() {
		return this.powerFurnace;
	}

	public void setPowerFurnace(final boolean powerFurnace) {
		this.powerFurnace = powerFurnace;
	}

	public boolean isShowParticles() {
		return this.showParticles;
	}

	public void setShowParticles(final boolean showParticles) {
		this.showParticles = showParticles;
	}

	public boolean isDissipate() {
		return this.dissipate;
	}

	public void setDissipate(final boolean dissipate) {
		this.dissipate = dissipate;
	}

	public int getTicks() {
		return this.ticks;
	}

	public void setTicks(final int ticks) {
		this.ticks = ticks;
	}

	public double getSpeedFactor() {
		return this.speedFactor;
	}

	public void setSpeedFactor(final double speedFactor) {
		this.speedFactor = speedFactor;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public double getFireTicks() {
		return this.fireTicks;
	}

	public void setFireTicks(final double fireTicks) {
		this.fireTicks = fireTicks;
	}

	public double getPushFactor() {
		return this.knockback;
	}

	public void setPushFactor(final double pushFactor) {
		this.knockback = pushFactor;
	}

	public Random getRandom() {
		return this.random;
	}

	public void setRandom(final Random random) {
		this.random = random;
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
		steering = null; // Respect explicit redirections by other abilities.
		this.direction = direction;
	}

	public static int getMaxTicks() {
		return MAX_TICKS;
	}

	public List<Block> getSafeBlocks() {
		return this.safeBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public boolean isFireBurst() {
		return this.isFireBurst;
	}

	public void setFireBurst(final boolean isFireBurst) {
		this.isFireBurst = isFireBurst;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FIRE_SHOT;
    }
}
