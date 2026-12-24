package com.projectsevenhavens.earthbending;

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

	public boolean belongsTo(Shockwave parent) { return wave != null && wave == parent; }

	@Override
	public boolean consumesSustainedStamina() { return wave == null; }

	private Set<Block> visited = new HashSet<>();
	private Map<UUID, Long> lastHit = new HashMap<>();
	private final List<Crest> crests = new ArrayList<>();
	private int step;
	private int travelTicks;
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

		this.range = Math.clamp(getConfig().getDouble("Abilities.Earth.Shockwave.Range"), .1, 128);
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
		if (direction.lengthSquared() < .000001) return null;
		Vector step = direction.clone().normalize();
		Block start = at.getBlock();
		for (int i = 0; i < 4 && start.equals(at.getBlock()); i++) at.add(step);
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

		private Crest(Block floor) {
			this.floor = floor;
			cover = EarthLayers.snowOver(Ripple.this, floor);
			if (cover != null && usableSource(floor)) {
				source.add(floor.getBlockData());
				Block below = floor.getRelative(BlockFace.DOWN);
				if (usableSource(below)) source.add(below.getBlockData());
			}
		}

		private boolean tick() {
			if (source.isEmpty()) return false;
			if (phase >= 2) {
				EarthLayers.rollback(stages.removeLast());
				phase++;
				return !stages.isEmpty();
			}
			Block front = floor.getRelative(0, phase + 1, 0);
			if (!available(front) || (phase == 0 && cover.before() != null
					? !cover.matches(Ripple.this) : !front.getType().isAir())) return false;
			for (int offset = 0; offset < source.size(); offset++) {
				Block from = front.getRelative(0, -offset - 1, 0);
				BlockData expected = phase == 0 ? source.get(offset) : harden(source.get(offset));
				if (!available(from) || !from.getBlockData().equals(expected)) return false;
			}
			var occupants = front.getWorld().getNearbyEntities(BoundingBox.of(front), entity -> entity instanceof LivingEntity);
			if (!occupants.isEmpty()) {
				if (++attempts > 20 || occupants.stream().anyMatch(entity -> !EarthColumnGuard.canLift(Ripple.this, entity))) return false;
				for (Entity occupant : occupants) {
					if (isRemoved() || !GeneralMethods.trySetVelocity(Ripple.this, occupant, new Vector(0, .75, 0),
							(entity, motion) -> entity == occupant && motion.getX() == 0 && motion.getZ() == 0
							&& motion.getY() > 0 && motion.getY() <= .75 && EarthColumnGuard.canLift(Ripple.this, entity))) return false;
				}
				return true;
			}
			attempts = 0;
			var changes = new ArrayList<TempBlock>();
			stages.add(changes);
			for (int offset = 0; offset < source.size(); offset++) {
				Block cell = front.getRelative(0, -offset, 0);
				BlockData data = harden(source.get(offset));
				if (!available(cell) || !cell.getBlockData().equals(data) && !EarthLayers.place(Ripple.this, cell, data, changes)) return false;
			}
			Block tail = front.getRelative(0, -source.size(), 0);
			if (!available(tail) || !EarthLayers.place(Ripple.this, tail, Material.AIR.createBlockData(), changes)) return false;
			phase++;
			Location at = front.getLocation().add(.5, .5, .5);
			// Only a completed rise contributes a contact, just above the new solid face.
			if (wave != null) TeamContact.sample(wave, at.clone().add(0, .65, 0), direction);
			if (isRemoved()) return false;
			at.getWorld().playSound(at, Sound.BLOCK_GRAVEL_BREAK, 1, 1);
			for (Entity entity : GeneralMethods.getEntitiesAroundPoint(Ripple.this, at, 2)) {
				if (entity.getLocation().distanceSquared(at) <= 4) affect(entity);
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
		if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld()) {
			remove();
			return;
		}
		// The terrain version advances three columns in four ticks. Existing crests still tick every frame.
		if (step < maxStep && ++travelTicks % 4 != 0) {
			location = locations.get(step++).clone();
			Block floor = location.getBlock();
			if (visited.add(floor) && usableSource(floor)) {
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
		if (step >= maxStep && crests.isEmpty()) remove();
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
		for (int step = 0; step < 128 && cursor.distanceSquared(origin) <= range * range; step++) {
			Block floor = survey(cursor);
			if (floor == null) break;
			cursor.setY(floor.getY());
			long column = ((long) floor.getX() << 32) ^ (floor.getZ() & 0xFFFFFFFFL);
			if (seenColumns.add(column)) locations.add(cursor.clone());
			cursor.add(direction);
		}
	}

	private Block survey(Location location) {
		for (int dy : new int[]{0, 1, 2, -1, -2}) {
			Block floor = location.getBlock().getRelative(0, dy, 0);
			Block top = floor.getRelative(BlockFace.UP);
			if (usableSource(floor) && editable(top) && !TempBlock.isTempBlock(top)
					&& (top.getType().isAir() || top.getType() == Material.SNOW && EarthLayers.openSurface(this, top))) return floor;
		}
		return null;
	}

	private boolean editable(Block block) {
		return !isRemoved() && block.getWorld() == player.getWorld() && EarthAim.loaded(block.getLocation())
				&& !block.isLiquid() && !isWater(block.getBlockData()) && !(block.getState() instanceof TileState)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation());
	}

	private boolean usableSource(Block block) {
		return editable(block) && !TempBlock.isTempBlock(block) && isEarthbendable(block);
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
		if (!GeneralMethods.canContact(this, entity) || isRemoved() || !(entity instanceof LivingEntity) || !entity.isValid() || entity.isDead()
				|| entity.getWorld() != player.getWorld() || entity.hasMetadata("BendingImmunity")
				|| GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) return false;
		if (entity instanceof Player other && (!player.getWorld().getPVP() || !player.canSee(other)
				|| other.getGameMode() == org.bukkit.GameMode.CREATIVE || other.getGameMode() == org.bukkit.GameMode.SPECTATOR
				|| Commands.invincible.contains(entity.getName()))) return false;
		return !BendingBoardManager.isTeammate(player, entity);
	}

	private void affect(Entity entity) {
		if (!(entity instanceof LivingEntity victim) || !canAffect(entity)
				|| com.projectsevenhavens.airbending.AirShield.blocksAttack(this, entity.getLocation())) return;
		long tick = getCurrentTick();
		if (lastHit.getOrDefault(entity.getUniqueId(), -1L) == tick) return;
		lastHit.put(entity.getUniqueId(), tick);
		final Player caster = player;
		final Location struckAt = victim.getLocation();
		double vitality = victim.getHealth() + victim.getAbsorptionAmount();
		if (!DamageHandler.damageEntityConfirmed(victim, damage, this)
				|| victim.getHealth() + victim.getAbsorptionAmount() >= vitality || isRemoved()) return;
		Shockwave.applyHitImpulse(this, caster, origin.getWorld(), victim, struckAt,
				direction.clone().setY(.5).normalize().multiply(knockback));
		AirAbility.breakBreathbendingHold(entity);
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
