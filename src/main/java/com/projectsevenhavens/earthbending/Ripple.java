package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.BoundingBox;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class Ripple extends EarthAbility {

	private static final Map<Integer[], Block> BLOCKS = new ConcurrentHashMap<Integer[], Block>();

	private final Shockwave wave;

	public boolean belongsTo(Shockwave parent) {
		var policy = BloodGate.Ripple_belongsTo;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> wave != null;
		        case 2 -> wave == parent;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	@Override
	public boolean consumesSustainedStamina() { return BloodGate.Ripple_consumesSustainedStamina.observe(wave == null).accept(); }

	private Set<Block> visited = new HashSet<>();
	private Map<UUID, Long> lastHit = new HashMap<>();
	private final List<Crest> crests = new ArrayList<>();
	private int step;
	private int travelTicks;
	private final int[] travelState = new int[2];
	private final double[] probe = new double[8];
	private final double[] field = new double[4];
	private int maxStep;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	private Vector direction;
	private Location origin;
	private Location location;
	private Block block1;
	private Block block2;
	private Block block3;
	private Block block4;
	private ArrayList<Location> locations = new ArrayList<Location>();
	private ArrayList<Entity> entities = new ArrayList<Entity>();

	public Ripple(final Player player, final Vector direction) {
		this(player, direction, null, new HashSet<>(), new HashMap<>());
	}

	Ripple(Player player, Vector direction, Shockwave wave, Set<Block> visited, Map<UUID, Long> lastHit) {
		super(player);
		this.wave = wave;
		this.visited = visited;
		this.lastHit = lastHit;
		this.setNoiseReduction(3);
		this.initialize(player, this.getInitialLocation(player, direction), direction);
	}

	public Ripple(final Player player, final Location origin, final Vector direction) {
		super(player);
		this.wave = null;
		this.initialize(player, origin, direction);
	}

	private void initialize(final Player player, final Location origin, final Vector direction) {
		if (origin == null) {
			return;
		}

		this.range = BloodRules.finalseismic_ripple(getConfig().getDouble("Abilities.Earth.Shockwave.Range"), field);
		this.damage = getConfig().getDouble("Abilities.Earth.Shockwave.Damage");
		this.knockback = getConfig().getDouble("Abilities.Earth.Shockwave.Knockback");
		this.direction = direction.clone().normalize();
		this.origin = origin.clone();
		this.location = origin.clone();
		this.locations = new ArrayList<>();
		this.entities = new ArrayList<>();

		this.initializeLocations();
		this.maxStep = this.locations.size();

		if (!this.locations.isEmpty()) {
			this.start(wave == null);
		}
	}

	private Location getInitialLocation(Player player, Vector direction) {
		Location at = player.getLocation().subtract(0, 1, 0);
		double[] points = new double[12];
		if (!BloodRules.quake_seed(at.getX(), at.getY(), at.getZ(), direction.getX(), direction.getY(), direction.getZ(),
				direction.length(), direction.lengthSquared(), points, probe)) return null;
		Block start = at.getBlock();
		for (int i = 0; i < points.length && start.equals(at.getBlock()); i += 3) {
			at.setX(points[i]);
			at.setY(points[i + 1]);
			at.setZ(points[i + 2]);
		}

		Block floor = survey(at);
		if (floor == null) return null;
		at.setY(floor.getY());
		return at;
	}

	private final class Crest {
		private final Block floor;
		private final List<BlockData> source = new ArrayList<>(2);
		private final EarthLayers.SnowCover cover;
		private final List<List<TempBlock>> stages = new ArrayList<>(2);
		private int phase;
		private int attempts;
		private final int[] plan = new int[6];

		private Crest(Block floor) {
			this.floor = floor;
			cover = EarthLayers.snowOver(Ripple.this, floor);
			var gate855 = BloodGate.Ripple_Crest_gate1.observe(cover != null);
			if (gate855.probe == 2) gate855 = gate855.observe(usableSource(floor));
			if (gate855.accept()) {
				source.add(floor.getBlockData());
				Block below = floor.getRelative(BlockFace.DOWN);
				if (usableSource(below)) source.add(below.getBlockData());
			}
		}

		private boolean tick() {
			int next = BloodRules.quake_column(true, source.size(), phase, attempts, plan);
			if (next == 0) return false;
			if (next < 0) {
				EarthLayers.rollback(stages.removeLast());
				phase++;
				return !stages.isEmpty();
			}
			Block front = floor.getRelative(0, plan[0], 0);
			var liveBranch363 = BloodGate.Ripple_tick_branch1.observe(available(front));
			if (liveBranch363.probe == 2) liveBranch363 = liveBranch363.observe(plan[3] != 0 && cover.before() != null
					? !cover.matches(Ripple.this) : !front.getType().isAir());
			if (liveBranch363.accept()) return false;
			for (int offset = 0; offset < source.size(); offset++) {
				Block from = front.getRelative(0, -offset - 1, 0);
				BlockData expected = plan[3] != 0 ? source.get(offset) : harden(source.get(offset));
				var gate856 = BloodGate.Ripple_tick_gate1.observe(available(from));
				if (gate856.probe == 2) gate856 = gate856.observe(from.getBlockData().equals(expected));
				if (gate856.accept()) return false;
			}
			var occupants = front.getWorld().getNearbyEntities(BoundingBox.of(front), entity -> entity instanceof LivingEntity);
			if (!occupants.isEmpty()) {
				attempts = plan[5];
				if (attempts < 0 || occupants.stream().anyMatch(entity -> !EarthColumnGuard.canLift(Ripple.this, entity))) return false;
				for (Entity occupant : occupants) {
					if (isRemoved() || !GeneralMethods.trySetVelocity(Ripple.this, occupant, new Vector(0, field[0], 0),
							(entity, motion) -> entity == occupant
							&& com.projectsevenhavens.util.BloodRules.stone_lift(motion.getX(), motion.getY(), motion.getZ(), 1, 0) && EarthColumnGuard.canLift(Ripple.this, entity))) return false;
				}
				return true;
			}
			attempts = 0;
			var changes = new ArrayList<TempBlock>();
			stages.add(changes);
			for (int offset = 0; offset < source.size(); offset++) {
				Block cell = front.getRelative(0, -offset, 0);
				BlockData data = harden(source.get(offset));
				var gate857 = BloodGate.Ripple_tick_gate2.observe(available(cell));
				if (gate857.probe == 2) gate857 = gate857.observe(cell.getBlockData().equals(data));
				if (gate857.probe == 3) gate857 = gate857.observe(EarthLayers.place(Ripple.this, cell, data, changes));
				if (gate857.accept()) return false;
			}
			Block tail = floor.getRelative(0, plan[1], 0);
			var gate858 = BloodGate.Ripple_tick_gate3.observe(available(tail));
			if (gate858.probe == 2) gate858 = gate858.observe(EarthLayers.place(Ripple.this, tail, Material.AIR.createBlockData(), changes));
			if (gate858.accept()) return false;
			phase = plan[2];
			Location at = front.getLocation().add(.5, .5, .5);
			// Only a completed rise contributes a contact, just above the new solid face.
			if (wave != null) TeamContact.sample(wave, at.clone().add(0, field[1], 0), direction);
			if (isRemoved()) return false;
			at.getWorld().playSound(at, Sound.BLOCK_GRAVEL_BREAK, 1, 1);
			for (Entity entity : GeneralMethods.getEntitiesAroundPoint(Ripple.this, at, field[2])) {
				if (entity.getLocation().distanceSquared(at) <= field[3]) affect(entity);
			}
			return true;
		}

		private boolean available(Block block) {
			if (!editable(block)) return false;
			if (!TempBlock.isTempBlock(block)) return true;
			TempBlock temporary = TempBlock.get(block);
			return temporary.isExposed() && stages.stream().anyMatch(stage -> stage.contains(temporary));
		}

		private void close() {
			while (!stages.isEmpty()) EarthLayers.rollback(stages.removeLast());
		}
	}

	@Override
	public void progress() {
		var decision507 = BloodGate.Ripple_progress_decision1.observe(player.isOnline());
		if (decision507.probe == 2) decision507 = decision507.observe(player.isDead());
		if (decision507.probe == 3) decision507 = decision507.observe(player.getWorld() == origin.getWorld());
		boolean active = decision507.accept();
		int move = BloodRules.quake_ripple(active, step, maxStep, travelTicks, travelState);
		if (move < 0) { remove(); return; }
		travelTicks = travelState[1];
		if (move > 0) {
			int index = step;
			step = travelState[0];
			location = locations.get(index).clone();
			Block floor = location.getBlock();
			var gate859 = BloodGate.Ripple_progress_gate1.observe(visited.add(floor));
			if (gate859.probe == 2) gate859 = gate859.observe(usableSource(floor));
			if (gate859.accept()) {
				BLOCKS.put(new Integer[]{floor.getX(), floor.getZ()}, floor);
				crests.add(new Crest(floor));
			}
		}
		for (Crest crest : List.copyOf(crests)) {
			if (isRemoved()) return;
			if (!crest.tick()) {
				crests.remove(crest);
				crest.close();
			}
		}
		var effectGate148 = BloodGate.Ripple_progress_effect1.observe(step >= maxStep);
		if (effectGate148.probe == 2) effectGate148 = effectGate148.observe(crests.isEmpty());
		if (effectGate148.accept()) remove();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		while (!crests.isEmpty()) crests.removeLast().close();
		if (wave != null) wave.rippleEnded(this);
	}

	private void initializeLocations() {
		Location cursor = origin.clone();
		var seenColumns = new HashSet<Long>();
		for (int step = 0; BloodRules.quake_survey(step, range, origin.getX(), origin.getY(), origin.getZ(),
				cursor.getX(), cursor.getY(), cursor.getZ(), direction.getX(), direction.getY(), direction.getZ(), probe); step++) {
			cursor.setX(probe[0]);
			cursor.setY(probe[1]);
			cursor.setZ(probe[2]);
			Block floor = survey(cursor);
			if (floor == null) break;
			cursor.setY(floor.getY());
			long column = ((long) floor.getX() << 32) ^ (floor.getZ() & 0xFFFFFFFFL);
			if (seenColumns.add(column)) locations.add(cursor.clone());
		}
	}

	private Block survey(Location location) {
		for (int i = 3; i < 8; i++) {
			int dy = (int) probe[i];
			Block floor = location.getBlock().getRelative(0, dy, 0);
			Block top = floor.getRelative(BlockFace.UP);
			var gate860 = BloodGate.Ripple_survey_gate1.observe(usableSource(floor));
			if (gate860.probe == 2) gate860 = gate860.observe(editable(top));
			if (gate860.probe == 3) gate860 = gate860.observe(TempBlock.isTempBlock(top));
			if (gate860.probe == 4) gate860 = gate860.observe(top.getType().isAir());
			if (gate860.probe == 5) gate860 = gate860.observe(top.getType() == Material.SNOW);
			if (gate860.probe == 6) gate860 = gate860.observe(EarthLayers.openSurface(this, top));
			if (gate860.accept()) return floor;
		}
		return null;
	}

	private boolean editable(Block block) {
		var policy = BloodGate.Ripple_editable;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isRemoved();
		        case 2 -> block.getWorld() == player.getWorld();
		        case 3 -> EarthAim.loaded(block.getLocation());
		        case 4 -> block.isLiquid();
		        case 5 -> isWater(block.getBlockData());
		        case 6 -> block.getState() instanceof TileState;
		        case 7 -> GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean usableSource(Block block) {
		var policy = BloodGate.Ripple_usableSource;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> editable(block);
		        case 2 -> TempBlock.isTempBlock(block);
		        case 3 -> isEarthbendable(block);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static BlockData harden(BlockData source) {
		return switch (source.getMaterial()) {
			case SAND -> Material.SANDSTONE.createBlockData();
			case RED_SAND -> Material.RED_SANDSTONE.createBlockData();
			case GRAVEL -> Material.STONE.createBlockData();
			default -> {
				String name = source.getMaterial().name();
				Material concrete = name.endsWith("_CONCRETE_POWDER") ? Material.getMaterial(name.replace("_POWDER", "")) : null;
				yield concrete != null ? concrete.createBlockData() : source;
			}
		};
	}

	private boolean canAffect(Entity entity) {
		var gate861 = BloodGate.Ripple_canAffect_gate1.observe(GeneralMethods.canContact(this, entity));
		if (gate861.probe == 2) gate861 = gate861.observe(isRemoved());
		if (gate861.probe == 3) gate861 = gate861.observe(entity instanceof LivingEntity);
		if (gate861.probe == 4) gate861 = gate861.observe(entity.isValid());
		if (gate861.probe == 5) gate861 = gate861.observe(entity.isDead());
		if (gate861.probe == 6) gate861 = gate861.observe(entity.getWorld() != player.getWorld());
		if (gate861.probe == 7) gate861 = gate861.observe(entity.hasMetadata("BendingImmunity"));
		if (gate861.probe == 8) gate861 = gate861.observe(GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()));
		if (gate861.accept()) return false;
		if (entity instanceof Player other) {
			var liveBranch364 = BloodGate.Ripple_canAffect_branch1.observe(player.getWorld().getPVP());
			if (liveBranch364.probe == 2) liveBranch364 = liveBranch364.observe(player.canSee(other));
			if (liveBranch364.probe == 3) liveBranch364 = liveBranch364.observe(other.getGameMode() == org.bukkit.GameMode.CREATIVE);
			if (liveBranch364.probe == 4) liveBranch364 = liveBranch364.observe(other.getGameMode() == org.bukkit.GameMode.SPECTATOR);
			if (liveBranch364.probe == 5) liveBranch364 = liveBranch364.observe(Commands.invincible.contains(entity.getName()));
			if (liveBranch364.accept()) return false;
		}
		return !BendingBoardManager.isTeammate(player, entity);
	}

	private final double[] impulse = new double[3];

	private void affect(Entity entity) {
		if (!(entity instanceof LivingEntity victim)) return;
		var liveBranch365 = BloodGate.Ripple_affect_branch1.observe(canAffect(entity));
		if (liveBranch365.probe == 2) liveBranch365 = liveBranch365.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, entity.getLocation()));
		if (liveBranch365.accept()) return;
		long tick = getCurrentTick();
		if (lastHit.getOrDefault(entity.getUniqueId(), -1L) == tick) return;
		lastHit.put(entity.getUniqueId(), tick);
		final Player caster = player;
		final Location struckAt = victim.getLocation();
		double before = victim.getHealth(), shield = victim.getAbsorptionAmount();
		if (!DamageHandler.damageEntityConfirmed(victim, damage, this)) return;
		double after = victim.getHealth(), remaining = victim.getAbsorptionAmount();
		if (isRemoved()) return;
		int actions = BloodRules.finalseismic_hit(before, shield, after, remaining,
				direction.getX(), direction.getZ(), knockback, impulse);
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case 1 -> Shockwave.applyHitImpulse(this, caster, origin.getWorld(), victim, struckAt,
						new Vector(impulse[0], impulse[1], impulse[2]));
				case 2 -> AirAbility.breakBreathbendingHold(entity);
			}
		}
	}

	public static void progressAllCleanup() {
		BLOCKS.clear();
	}

	public static Map<Integer[], Block> getBlocks() {
		return BLOCKS;
	}

	@Override
	public String getName() {
		return "Shockwave";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.Ripple.getCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Ripple.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Ripple.isHarmlessAbility;
	}

	@Override
	public ArrayList<Location> getLocations() {
		return this.locations;
	}

	public int getStep() {
		return this.step;
	}

	public void setStep(final int step) {
		this.step = step;
	}

	public int getMaxStep() {
		return this.maxStep;
	}

	public void setMaxStep(final int maxStep) {
		this.maxStep = maxStep;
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

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public Block getBlock1() {
		return this.block1;
	}

	public void setBlock1(final Block block1) {
		this.block1 = block1;
	}

	public Block getBlock2() {
		return this.block2;
	}

	public void setBlock2(final Block block2) {
		this.block2 = block2;
	}

	public Block getBlock3() {
		return this.block3;
	}

	public void setBlock3(final Block block3) {
		this.block3 = block3;
	}

	public Block getBlock4() {
		return this.block4;
	}

	public void setBlock4(final Block block4) {
		this.block4 = block4;
	}

	public ArrayList<Entity> getEntities() {
		return this.entities;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

}
