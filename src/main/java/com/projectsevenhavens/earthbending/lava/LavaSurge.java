package com.projectsevenhavens.earthbending.lava;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.LavaAbility;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.util.TempBlock;

public class LavaSurge extends LavaAbility {

	private static final HashSet<FallingBlock> ALL_FALLING_BLOCKS = new HashSet<>();

	private boolean hasSurgeStarted;
	private boolean isFractureOpen;
	private boolean canSourceBeEarth;
	private int fallingBlocksCount;
	private int maxBlocks;
	private int particleInterval;
	private int fallingBlockInterval;
	private long time;
	private long lastTime;
	private long cooldown;
	private double impactDamage;
	private double fractureRadius;
	private double prepareRange;
	private double travelRange;
	private Block sourceBlock;
	private Random random;
	private Vector direction;
	private Location startLocation;
	private ArrayList<FallingBlock> fallingBlocks;
	private ArrayList<Block> fracture;
	private ArrayList<TempBlock> fractureTempBlocks;
	private ArrayList<TempBlock> movingLava;
	private Map<FallingBlock, TempBlock> lavaBlocks;
	private ListIterator<Block> listIterator;

	public LavaSurge(final Player player) {
		super(player);

		this.impactDamage = getConfig().getInt("Abilities.Earth.LavaSurge.Damage");
		this.cooldown = getConfig().getLong("Abilities.Earth.LavaSurge.Cooldown");
		this.fractureRadius = getConfig().getDouble("Abilities.Earth.LavaSurge.FractureRadius");
		this.prepareRange = getConfig().getInt("Abilities.Earth.LavaSurge.PrepareRange");
		this.travelRange = getConfig().getInt("Abilities.Earth.LavaSurge.TravelRange");
		this.maxBlocks = getConfig().getInt("Abilities.Earth.LavaSurge.MaxLavaWaves");
		this.canSourceBeEarth = getConfig().getBoolean("Abilities.Earth.LavaSurge.SourceCanBeEarth");
		this.particleInterval = 100;
		this.fallingBlockInterval = 100;

		this.random = new Random();
		this.fallingBlocks = new ArrayList<>();
		this.fracture = new ArrayList<>();
		this.fractureTempBlocks = new ArrayList<>();
		this.movingLava = new ArrayList<>();
		this.lavaBlocks = new ConcurrentHashMap<>();

		if (!this.isEligible()) {
			return;
		} else if (this.bPlayer.isOnCooldown(this)) {
			return;
		}

		this.lastTime = System.currentTimeMillis();

		if (this.prepare()) {
			this.start();
		}
	}

	public boolean isEligible() {
		var policy = BloodGate.LavaSurge_isEligible;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.bPlayer.canBend(this);
		        case 2 -> this.bPlayer.canLavabend();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public boolean prepare() {
		final Block targetBlock = BlockSource.getEarthSourceBlock(this.player, this.prepareRange, ClickType.SHIFT_DOWN);

		var gate1060 = BloodGate.LavaSurge_prepare_gate1.observe(targetBlock == null);
		if (gate1060.probe == 2) gate1060 = gate1060.observe(ElementalAbility.isAir(targetBlock.getRelative(BlockFace.UP).getType()));
		if (gate1060.probe == 3) gate1060 = gate1060.observe(isLava(targetBlock.getRelative(BlockFace.UP)));
		if (gate1060.accept()) {
			return false;
		}

		final LavaSurge otherSurge = getAbility(this.player, this.getClass());
		if (otherSurge != null) {
			otherSurge.revertFracture();
		}

		var gate1061 = BloodGate.LavaSurge_prepare_gate2.observe(this.canSourceBeEarth);
		if (gate1061.probe == 2) gate1061 = gate1061.observe(this.isEarthbendable(targetBlock));
		if (gate1061.probe == 3) gate1061 = gate1061.observe(this.isLavabendable(targetBlock));
		if (gate1061.accept()) {
			this.startLocation = targetBlock.getLocation().add(0, 1, 0);
			this.sourceBlock = targetBlock;
			return true;
		}

		return false;
	}

	public void launch() {
		Location targetLocation = GeneralMethods.getTargetedLocation(this.player, this.travelRange * 2);

		try {
			targetLocation = GeneralMethods.getTargetedEntity(this.player, this.travelRange * 2, null).getLocation();
		} catch (final NullPointerException e) {}

		if (targetLocation == null) {
			this.remove();
			return;
		}

		this.time = System.currentTimeMillis();
		Vector delta = GeneralMethods.getDirection(this.startLocation, targetLocation);
		double[] heading = new double[3];
		int launch = BloodRules.volcano_eruption(delta.getX(), delta.getY(), delta.getZ(), travelRange, canSourceBeEarth, heading);
		if (launch == BloodRules.VOLCANO_OP_STOP) throw new IllegalStateException("Missing eruption trajectory");
		this.direction = new Vector(heading[0], heading[1], heading[2]);
		if (launch == BloodRules.VOLCANO_OP_CRACK) openFracture();
		else skipFracture();
	}

	public void openFracture() {
		final List<Block> affectedBlocks = GeneralMethods.getBlocksAroundPoint(this.sourceBlock.getLocation(), this.fractureRadius);

		for (final Block b : affectedBlocks) {
			if (this.isEarthbendable(b)) {
				this.fracture.add(b);
			}
		}

		this.listIterator = this.fracture.listIterator();
		this.isFractureOpen = true;
		this.bPlayer.addCooldown(this);
	}

	public void skipFracture() {
		this.listIterator = this.fracture.listIterator();
		this.isFractureOpen = true;
	}

	public void revertFracture() {
		for (final TempBlock tb : this.fractureTempBlocks) {
			tb.revertBlock();
		}
		this.fracture.clear();
	}

	@Override
	public void remove() {
		super.remove();
		this.revertFracture();
	}

	public boolean canMoveThrough(final Block block) {
		var gate1062 = BloodGate.LavaSurge_canMoveThrough_gate1.observe(this.isTransparent(this.startLocation.getBlock()));
		if (gate1062.probe == 2) gate1062 = gate1062.observe(this.isEarthbendable(this.startLocation.getBlock()));
		if (gate1062.probe == 3) gate1062 = gate1062.observe(this.isLavabendable(this.startLocation.getBlock()));
		if (gate1062.accept()) {
			return true;
		}
		return false;
	}

	private Vector spray(boolean main) {
		double[] velocity = new double[3];
		if (!BloodRules.magma_surge_velocity(direction.getX(), direction.getY(), direction.getZ(),
				random.nextDouble(), random.nextDouble(), main && random.nextBoolean(), main && random.nextBoolean(),
				main, velocity)) throw new IllegalStateException("Invalid surge vector");
		return new Vector(velocity[0], velocity[1], velocity[2]);
	}

	public void removeLava() {
		for (final TempBlock tb : this.lavaBlocks.values()) {
			tb.revertBlock();
		}
		this.movingLava.clear();
	}

	@Override
	public void progress() {
		final long curTime = System.currentTimeMillis();
		var decision596 = BloodGate.LavaSurge_progress_decision1.observe(player.isOnline());
		if (decision596.probe == 2) decision596 = decision596.observe(player.isDead());
		boolean alive = decision596.accept();
		int effect = BloodRules.melt_eruption(curTime, lastTime, particleInterval, alive, hasSurgeStarted,
				alive && !hasSurgeStarted && bPlayer.getBoundAbilityName().equals(getName()), sourceBlock != null);
		if (effect < 0) { remove(); return; }
		if (effect == 1) {
			this.lastTime = curTime;
			SourceFocus.earth(player, sourceBlock, Material.LAVA);
		} else if (effect == 2) {
			this.lastTime = curTime;
			for (final FallingBlock fblock : this.fallingBlocks) {
				fblock.getWorld().spawnParticle(Particle.LAVA, fblock.getLocation(), 0, 0, 0, 0, 1, null, true);
			}
		}

		int[] plan = new int[3];
		int phase = BloodRules.volcano_volley(hasSurgeStarted, isFractureOpen,
				isFractureOpen && !hasSurgeStarted && listIterator.hasNext(), fallingBlocksCount,
				maxBlocks, curTime, time, fallingBlockInterval, plan);
		if (phase == BloodRules.VOLCANO_OP_CRACK) {
			Block cell = listIterator.next();
			playEarthbendingSound(cell.getLocation());
			for (int i = 0; i < plan[0]; i++) fractureTempBlocks.add(new TempBlock(cell, Material.LAVA));
			phase = BloodRules.volcano_volley(hasSurgeStarted, false, false, fallingBlocksCount,
					maxBlocks, curTime, time, fallingBlockInterval, plan);
		}
		if (phase != BloodRules.VOLCANO_OP_HOLD) {
			hasSurgeStarted = true;
			if (phase == BloodRules.VOLCANO_OP_CLOSE) return;
			if (phase == BloodRules.VOLCANO_OP_ERUPT) {
				final FallingBlock fbs = GeneralMethods.spawnFallingBlock(this.sourceBlock.getLocation().add(0, plan[2], 0), Material.MAGMA_BLOCK, Material.MAGMA_BLOCK.createBlockData());
				this.fallingBlocks.add(fbs);
				ALL_FALLING_BLOCKS.add(fbs);
				GeneralMethods.setVelocity(this, fbs, spray(true));
				fbs.setDropItem(false);

				for (final Block b : this.fracture) {
					var gate1063 = BloodGate.LavaSurge_progress_gate1.observe(this.random.nextBoolean());
					if (gate1063.probe == 2) gate1063 = gate1063.observe(b != this.sourceBlock);
					if (gate1063.accept()) {
						final FallingBlock fb = GeneralMethods.spawnFallingBlock(b.getLocation().add(new Vector(0, plan[2], 0)), Material.MAGMA_BLOCK, Material.MAGMA_BLOCK.createBlockData());
						ALL_FALLING_BLOCKS.add(fb);
						this.fallingBlocks.add(fb);
						GeneralMethods.setVelocity(this, fb, spray(false));
						fb.setDropItem(false);
					}
				}

				this.fallingBlocksCount++;
			}

			for (final FallingBlock fb : this.fallingBlocks) {
				if (!fb.isValid()) continue;
				for (final Entity e : fb.getWorld().getNearbyEntities(fb.getBoundingBox(), GeneralMethods.getEntityFilter())) {
					if (e instanceof LivingEntity) {
						if (e.getEntityId() != this.player.getEntityId()) {
							DamageHandler.damageEntity(e, this.impactDamage, this);
							e.setFireTicks(plan[1]);
							GeneralMethods.setVelocity(this, e, this.direction.clone());
						}
					}
				}
			}
		}
	}

	@Override
	public String getName() {
		return "LavaSurge";
	}

	@Override
	public Location getLocation() {
		return this.startLocation;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaSurge.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LavaSurge.isHarmlessAbility;
	}

	@Override
	public boolean isHiddenAbility() {
		return true; // disabled
	}

	public static HashSet<FallingBlock> getAllFallingBlocks() {
		return ALL_FALLING_BLOCKS;
	}

	public boolean isHasSurgeStarted() {
		return this.hasSurgeStarted;
	}

	public void setHasSurgeStarted(final boolean hasSurgeStarted) {
		this.hasSurgeStarted = hasSurgeStarted;
	}

	public boolean isFractureOpen() {
		return this.isFractureOpen;
	}

	public void setFractureOpen(final boolean isFractureOpen) {
		this.isFractureOpen = isFractureOpen;
	}

	public boolean isCanSourceBeEarth() {
		return this.canSourceBeEarth;
	}

	public void setCanSourceBeEarth(final boolean canSourceBeEarth) {
		this.canSourceBeEarth = canSourceBeEarth;
	}

	public int getFallingBlocksCount() {
		return this.fallingBlocksCount;
	}

	public void setFallingBlocksCount(final int fallingBlocksCount) {
		this.fallingBlocksCount = fallingBlocksCount;
	}

	public int getMaxBlocks() {
		return this.maxBlocks;
	}

	public void setMaxBlocks(final int maxBlocks) {
		this.maxBlocks = maxBlocks;
	}

	public int getParticleInterval() {
		return this.particleInterval;
	}

	public void setParticleInterval(final int particleInterval) {
		this.particleInterval = particleInterval;
	}

	public int getFallingBlockInterval() {
		return this.fallingBlockInterval;
	}

	public void setFallingBlockInterval(final int fallingBlockInterval) {
		this.fallingBlockInterval = fallingBlockInterval;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getLastTime() {
		return this.lastTime;
	}

	public void setLastTime(final long lastTime) {
		this.lastTime = lastTime;
	}

	public double getImpactDamage() {
		return this.impactDamage;
	}

	public void setImpactDamage(final double impactDamage) {
		this.impactDamage = impactDamage;
	}

	public double getFractureRadius() {
		return this.fractureRadius;
	}

	public void setFractureRadius(final double fractureRadius) {
		this.fractureRadius = fractureRadius;
	}

	public double getPrepareRange() {
		return this.prepareRange;
	}

	public void setPrepareRange(final double prepareRange) {
		this.prepareRange = prepareRange;
	}

	public double getTravelRange() {
		return this.travelRange;
	}

	public void setTravelRange(final double travelRange) {
		this.travelRange = travelRange;
	}

	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Random getRandom() {
		return this.random;
	}

	public void setRandom(final Random random) {
		this.random = random;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public Location getStartLocation() {
		return this.startLocation;
	}

	public void setStartLocation(final Location startLocation) {
		this.startLocation = startLocation;
	}

	public ListIterator<Block> getListIterator() {
		return this.listIterator;
	}

	public void setListIterator(final ListIterator<Block> listIterator) {
		this.listIterator = listIterator;
	}

	public ArrayList<FallingBlock> getFallingBlocks() {
		return this.fallingBlocks;
	}

	public ArrayList<Block> getFracture() {
		return this.fracture;
	}

	public ArrayList<TempBlock> getFractureTempBlocks() {
		return this.fractureTempBlocks;
	}

	public ArrayList<TempBlock> getMovingLava() {
		return this.movingLava;
	}

	public Map<FallingBlock, TempBlock> getLavaBlocks() {
		return this.lavaBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
