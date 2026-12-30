package com.projectsevenhavens.waterbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.TSUNAMI_OP_CANCEL;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ProjectileVisual;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceGrabber;

public class IceBullet extends IceAbility implements ComboAbility {
	private static final int SOURCE_UNITS = com.projectsevenhavens.waterbending.util.WaterSourceVolume.LARGE_DRAW_UNITS;
	private WaterSourceVolume.Selection selectedSource;
	private boolean fieldEnded;
	private boolean progressing;
	private boolean firing;
	private Location cavernCenter;
	private final java.util.ArrayDeque<WaterSourceVolume.Selection> shell = new java.util.ArrayDeque<>();
	private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();

	public static enum AbilityState {
		ICE_PILLAR_RISING, ICE_BULLET_FORMING
	}

	private int leftClicks;
	private int rightClicks;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute(Attribute.DURATION)
	private double shootTime;
	private double shots;
	@Attribute("MaxShots")
	private double maxShots;
	private double animationSpeed;
	private final long[] cadence = {19, -1};
	private final int[] shellBudget = new int[1];
	private final int[] limits = new int[2];
	private final int fieldLimit = BloodRules.cephalopod_capacity(limits);
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute("ShotCooldown") @DayNightFactor(invert = true)
	private long shotcooldown;
	private long time;
	private long drawnAtTick = -1;
	private long readyAtTick = -1;
	private long lastShotTick = -1;
	private boolean lastShotWasUse;
	private World castWorld;
	private int castSlot;
	private String castBinding;
	private AbilityState state;
	private Location origin;
	private Location location;
	private Vector direction;
	private WaterSourceGrabber waterGrabber;
    private boolean portable, closing;
	private ArrayList<BukkitRunnable> tasks;
	private ConcurrentHashMap<Block, TempBlock> affectedBlocks;

	public IceBullet(final Player player) {
		super(player);

		this.time = System.currentTimeMillis();
		this.tasks = new ArrayList<>();
		this.affectedBlocks = new ConcurrentHashMap<>();

		var gate2708 = BloodGate.IceBullet_IceBullet_gate1.observe(this.bPlayer == null);
		if (gate2708.probe == 2) gate2708 = gate2708.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2708.probe == 3) gate2708 = gate2708.observe(this.bPlayer.isOnCooldown("IceBullet"));
		if (gate2708.probe == 4) gate2708 = gate2708.observe(hasAbility(player, IceBullet.class));
		if (gate2708.probe == 5) gate2708 = gate2708.observe(getAbilities(IceBullet.class).size() >= fieldLimit);
		if (gate2708.accept()) {
			return;
		}

		this.damage = getConfig().getDouble("Abilities.Water.IceBullet.Damage");
		this.range = getConfig().getDouble("Abilities.Water.IceBullet.Range");
		this.radius = getConfig().getDouble("Abilities.Water.IceBullet.Radius");
		this.cooldown = getConfig().getLong("Abilities.Water.IceBullet.Cooldown");
		this.shotcooldown = getConfig().getLong("Abilities.Water.IceBullet.ShotCooldown");
		this.shootTime = getConfig().getLong("Abilities.Water.IceBullet.ShootTime");
		this.maxShots = getConfig().getInt("Abilities.Water.IceBullet.MaxShots");
		this.animationSpeed = getConfig().getDouble("Abilities.Water.IceBullet.AnimationSpeed");
		this.speed = BloodRules.cephalopod_speed(getConfig().getDouble("Abilities.Water.IceBullet.Speed", BloodTuning.Read_Water_IceBullet_Speed));

		if (this.bPlayer.isAvatarState()) {
			this.cooldown = getConfig().getLong("Abilities.Avatar.AvatarState.Water.IceBullet.Cooldown", this.cooldown);
		}

		this.castWorld = this.player.getWorld();
		this.castSlot = this.player.getInventory().getHeldItemSlot();
		this.castBinding = this.bPlayer.getBoundAbilityName();
		if (!STARTING.add(player.getUniqueId())) return;
		try {
			this.start(false);
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	@Override
	public String getName() {
		return "IceBullet";
	}

	@Override
	public boolean isCollidable() {
		return com.projectsevenhavens.util.BloodCatalog.IceBullet.isCollidable;
	}

	@Override
	public void handleCollision(final Collision collision) {
		if (!collision.isRemovingFirst()) return;
		double reach = getCollisionRadius() + collision.getAbilitySecond().getCollisionRadius();
		Location hit = collision.getLocationSecond();
		if (tasks.isEmpty()) return;
		double[] distances = new double[tasks.size()];
		for (int i = 0; i < distances.length; i++) {
			distances[i] = tasks.get(i) instanceof Pellet pellet && pellet.at.getWorld() == hit.getWorld()
					? pellet.at.distanceSquared(hit) : -1;
		}
		if (BloodRules.tsunami_collisions(reach, distances) == 0) return;
		var iterator = tasks.iterator();
		for (double strike : distances) {
			BukkitRunnable task = iterator.next();
			if (strike != 0) {
				task.cancel();
				iterator.remove();
			}
		}
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (BukkitRunnable task : tasks) {
			if (task instanceof Pellet pellet && !pellet.isCancelled()) locations.add(pellet.at.clone());
		}
		return locations;
	}

	// Pellets stay in the ability's collision list. Only progress() drives them, even after the cavern ends.
	private final class Pellet extends BukkitRunnable {
		private final Location at;
		private final Vector heading;
		private final double velocity;
		private double remaining;
		private boolean cancelled;
		private ProjectileVisual display;
		private Block struckSurface;
		private long lastTick = -1;

		Pellet(Location start, Vector direction) {
			at = start.clone();
			double[] shot = new double[5];
			BloodRules.flood_pellet(direction.getX(), direction.getY(), direction.getZ(), speed, range, shot);
			heading = new Vector(shot[0], shot[1], shot[2]);
			velocity = shot[3];
			remaining = shot[4];
		}

		private void show() {
			display = ProjectileVisual.create(ProjectileVisual.Shape.ICE,
					getConfig().getBoolean("Abilities.Water.IceBullet.BlockDisplays",
							getConfig().getBoolean("Abilities.Water.IceBlast.BlockDisplays", BloodTuning.Read_Water_IceBlast_BlockDisplays)));
			if (display != null) display.launch(IceBullet.this, heading);
		}

		// Invoked only for an actual shape overlap, never for a border or unloaded chunk.
		private boolean passSurface(Block block) {
			struckSurface = canExitThrough(block) ? null : block;
			return struckSurface == null;
		}

		private void shatter() {
			castWorld.spawnParticle(Particle.BLOCK, at, 8, .14, .14, .14, .04, Material.PACKED_ICE.createBlockData());
			castWorld.spawnParticle(Particle.SNOWFLAKE, at, 5, .12, .12, .12, .025);
			// Entity hits retain their particles. Only a solid contact can scatter chips.
			var liveBranch703 = BloodGate.IceBullet_shatter_branch1.observe(struckSurface != null);
			if (liveBranch703.probe == 2) liveBranch703 = liveBranch703.observe(struckSurface.getType().isSolid());
			if (liveBranch703.probe == 3) liveBranch703 = liveBranch703.observe(CastChecks.permitted(IceBullet.this, struckSurface.getLocation()));
			if (liveBranch703.accept())
				ExplosionDebris.burst(IceBullet.this, at, Material.PACKED_ICE);
		}

		@Override public boolean isCancelled() { return cancelled; }
		@Override public void cancel() {
			cancelled = true;
			if (display != null) {
				display.close();
				display = null;
			}
		}

		@Override public void run() {
			long tick = getCurrentTick();
			double[] plan = new double[10];
			int steps = BloodRules.tsunami_pellet(cancelled, lastTick, tick, heading.getX(), heading.getY(),
					heading.getZ(), velocity, remaining, plan);
			if (steps == -2) return;
			lastTick = tick;
			var gate2709 = BloodGate.IceBullet_run_gate1.observe(steps < 0);
			if (gate2709.probe == 2) gate2709 = gate2709.observe(loaded(at));
			if (gate2709.probe == 3) gate2709 = gate2709.observe(RegionProtection.isRegionProtected(IceBullet.this, at));
			if (gate2709.probe == 4) gate2709 = gate2709.observe(AirShield.blocksAttack(IceBullet.this, at));
			if (gate2709.accept()) {
				cancel();
				return;
			}
			Vector step = new Vector(plan[5], plan[6], plan[7]);
			double[] path = new double[steps * 3];
			BloodRules.cephalopod_path(at.getX(), at.getY(), at.getZ(), plan, path);
			for (int p = 0; p < path.length; p += 3) {
				Location next = at.clone();
				next.setX(path[p]);
				next.setY(path[p+1]);
				next.setZ(path[p+2]);
				var gate2710 = BloodGate.IceBullet_run_gate2.observe(loaded(next));
				if (gate2710.probe == 2) gate2710 = gate2710.observe(next.getWorld().getWorldBorder().isInside(next));
				if (gate2710.probe == 3) gate2710 = gate2710.observe(RegionProtection.isRegionProtected(IceBullet.this, next));
				if (gate2710.probe == 4) gate2710 = gate2710.observe(AirShield.blocksAttack(IceBullet.this, at, next));
				if (gate2710.probe == 5) gate2710 = gate2710.observe(WaterSpout.clearProjectilePath(at, step, .25, this::passSurface));
				if (gate2710.probe == 6) gate2710 = gate2710.observe(cancelled);
				if (gate2710.probe == 7) gate2710 = gate2710.observe(isRemoved());
				if (gate2710.accept()) {
					var effectGate516 = BloodGate.IceBullet_run_effect1.observe(struckSurface != null);
					if (effectGate516.probe == 2) effectGate516 = effectGate516.observe(BloodRules.tsunami_impact(true, cancelled, isRemoved(), 0) == 1);
					if (effectGate516.probe == 3) effectGate516 = effectGate516.observe(loaded(at));
					if (effectGate516.accept()) shatter();
					cancel();
					return;
				}
				var gate2711 = BloodGate.IceBullet_run_gate3.observe(reactAt(next, ElementalPart.ICE_SHOT, heading));
				if (gate2711.probe == 2) gate2711 = gate2711.observe(cancelled);
				if (gate2711.accept()) { cancel(); return; }
				at.setX(path[p]);
				at.setY(path[p+1]);
				at.setZ(path[p+2]);
				for (Entity entity : castWorld.getNearbyEntities(at, .25, .25, .25)) {
					if (!(entity instanceof LivingEntity living)) continue;
					var liveBranch704 = BloodGate.IceBullet_run_branch1.observe(living == player);
					if (liveBranch704.probe == 2) liveBranch704 = liveBranch704.observe(living.isDead());
					if (liveBranch704.probe == 3) liveBranch704 = liveBranch704.observe(living.isValid());
					if (liveBranch704.probe == 4) liveBranch704 = liveBranch704.observe(living instanceof org.bukkit.entity.ArmorStand);
					if (liveBranch704.probe == 5) liveBranch704 = liveBranch704.observe(living.hasMetadata("BendingImmunity"));
					if (liveBranch704.probe == 6) liveBranch704 = liveBranch704.observe(living.isInvulnerable());
					if (liveBranch704.probe == 7) liveBranch704 = liveBranch704.observe(BendingBoardManager.isTeammate(player, living));
					if (liveBranch704.probe == 8) liveBranch704 = liveBranch704.observe(RegionProtection.isRegionProtected(IceBullet.this, living.getLocation()));
					if (liveBranch704.accept()) continue;
					if (living instanceof Player recipient) {
						var gate2712 = BloodGate.IceBullet_run_gate4.observe(recipient.isOnline());
						if (gate2712.probe == 2) gate2712 = gate2712.observe(player.getWorld().getPVP());
						if (gate2712.probe == 3) gate2712 = gate2712.observe(player.canSee(recipient));
						if (gate2712.probe == 4) gate2712 = gate2712.observe(recipient.getGameMode() == org.bukkit.GameMode.CREATIVE);
						if (gate2712.probe == 5) gate2712 = gate2712.observe(recipient.getGameMode() == org.bukkit.GameMode.SPECTATOR);
						if (gate2712.probe == 6) gate2712 = gate2712.observe(com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName()));
						if (gate2712.accept()) continue;
					}
					int impact = BloodRules.tsunami_impact(false, cancelled, isRemoved(), damage);
					if (impact == 0) return;
					cancel();
					var gate2713 = BloodGate.IceBullet_run_gate5.observe(impact == 2);
					if (gate2713.probe == 2) gate2713 = gate2713.observe(DamageHandler.damageEntityConfirmed(living, damage, IceBullet.this));
					if (gate2713.accept()) {
						shatter();
					}
					return;
				}
			}
			boolean rendered = display != null && display.move(at, heading);
			var gate2714 = BloodGate.IceBullet_run_gate6.observe(cancelled);
			if (gate2714.probe == 2) gate2714 = gate2714.observe(isRemoved());
			if (gate2714.accept()) return;
			castWorld.spawnParticle(Particle.SNOWFLAKE, at, rendered ? 1 : 3, .07, .07, .07, .005);
			remaining = plan[8];
			if (plan[9] != 0) cancel();
		}
	}

	public void manageShots() {
		var snapshot = List.copyOf(tasks);
		var gate2715 = BloodGate.IceBullet_manageShots_gate1.observe(snapshot.isEmpty());
		if (gate2715.probe == 2) gate2715 = gate2715.observe(isRemoved());
		if (gate2715.accept()) return;
		int[] batch = new int[snapshot.size()];
		for (int i = 0; i < batch.length; i++) batch[i] = snapshot.get(i) instanceof Pellet ? 1 : 0;
		int count = BloodRules.spearcast_pellets(batch);
		for (int i = 0; i < count; i++) {
			if (isRemoved()) return;
			Pellet pellet = (Pellet) snapshot.get(batch[i]);
			pellet.run();
			if (pellet.isCancelled()) tasks.remove(pellet);
		}
	}

    private boolean clearMuzzle(Location eye, Location muzzle) {
        Vector offset = muzzle.toVector().subtract(eye.toVector());
        // Stock casts fit one batch. Keep memory bounded for larger API overrides.
        double[] points = new double[52 * 3];
        long start = 0;
        int count = 0;
        int p = 0;
        while (true) {
            if (p == count * 3) {
                var gate2716 = BloodGate.IceBullet_clearMuzzle_gate1.observe(start > 0);
                if (gate2716.probe == 2) gate2716 = gate2716.observe(p < points.length);
                if (gate2716.accept()) break;
                count = BloodRules.hail_muzzle(offset.getX(), offset.getY(), offset.getZ(), start, points);
                if (count == 0) break;
                start += count;
                p = 0;
            }
            Location location = eye.clone().add(points[p], points[p + 1], points[p + 2]);
            p += 3;
            var gate2717 = BloodGate.IceBullet_clearMuzzle_gate2.observe(this.loaded(location));
            if (gate2717.probe == 2) gate2717 = gate2717.observe(castWorld.getWorldBorder().isInside(location));
            if (gate2717.probe == 3) gate2717 = gate2717.observe(RegionProtection.isRegionProtected(this, location));
            if (gate2717.probe == 4) gate2717 = gate2717.observe(AirShield.blocksAttack(this, location));
            if (gate2717.accept()) return false;
            Block block = location.getBlock();
            var gate2718 = BloodGate.IceBullet_clearMuzzle_gate3.observe(block.isPassable());
            if (gate2718.probe == 2) gate2718 = gate2718.observe(canExitThrough(block));
            if (gate2718.accept()) return false;
        }
        return true;
    }

	// When the caster moves off center the pellet can still overlap the shell beyond the muzzle.
	// A covered, replaced or retired layer must behave like ordinary terrain.
	private boolean canExitThrough(Block block) {
		TempBlock owned = affectedBlocks.get(block);
		var decision1299 = BloodGate.IceBullet_canExitThrough_decision1.observe(owned != null);
		if (decision1299.probe == 2) decision1299 = decision1299.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
		if (decision1299.probe == 3) decision1299 = decision1299.observe(fieldEnded);
		if (decision1299.probe == 4) decision1299 = decision1299.observe(isRemoved());
		if (decision1299.probe == 5) decision1299 = decision1299.observe(affectedBlocks.get(block) == owned);
		if (decision1299.probe == 6) decision1299 = decision1299.observe(owned.getAbility().orElse(null) == this);
		if (decision1299.probe == 7) decision1299 = decision1299.observe(exposedIce(block, owned));
		return decision1299.accept();
	}
    private boolean loaded(final Location at) {
        World world = at.getWorld();
        return world != null && world == this.castWorld && world == this.player.getWorld()
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean exposedIce(final Block cell, final TempBlock owned) {
        var policy = BloodGate.IceBullet_exposedIce;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> owned != null;
                case 2 -> owned.isExposed();
                case 3 -> this.loaded(cell.getLocation());
                case 4 -> TempBlock.get(cell) == owned;
                case 5 -> cell.getType() == Material.ICE;
                case 6 -> cell.getBlockData().equals(owned.getBlockData());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

	private boolean occupied(Block block) {
		return !castWorld.getNearbyEntities(block.getLocation().add(.5, .5, .5), .5, .5, .5,
				entity -> entity instanceof LivingEntity && !entity.isDead()).isEmpty();
	}

	/** Plan the entire upper shell before charging for it. Never claim a changed or occupied cell. */
	private boolean planCavern() {
		double size = BloodRules.flood_shell(radius, animationSpeed);
		if (size < 0) return false;
		radius = size;
		cavernCenter = player.getLocation().add(0, .1, 0);
		Location base = cavernCenter.getBlock().getLocation();
		int[] shellCells = new int[5 * 9 * 9 * 3];
		int count = BloodRules.hail_cavern(cavernCenter.getX(), cavernCenter.getY(), cavernCenter.getZ(),
				base.getBlockX(), base.getBlockY(), base.getBlockZ(), radius, shellCells);
		if (count < 0) return false;
		for (int p = 0; p < count; p += 3) {
			Location center = base.clone().add(shellCells[p] + .5, shellCells[p + 1] + .5, shellCells[p + 2] + .5);
			var gate2719 = BloodGate.IceBullet_planCavern_gate1.observe(loaded(center));
			if (gate2719.probe == 2) gate2719 = gate2719.observe(castWorld.getWorldBorder().isInside(center));
			if (gate2719.probe == 3) gate2719 = gate2719.observe(RegionProtection.isRegionProtected(this, center));
			if (gate2719.accept()) return false;
			Block block = center.getBlock();
			var gate2720 = BloodGate.IceBullet_planCavern_gate2.observe(TempBlock.isTempBlock(block));
			if (gate2720.probe == 2) gate2720 = gate2720.observe(block.getState() instanceof org.bukkit.block.TileState);
			if (gate2720.probe == 3) gate2720 = gate2720.observe(block.isPassable());
			if (gate2720.probe == 4) gate2720 = gate2720.observe(isWater(block));
			if (gate2720.probe == 5) gate2720 = gate2720.observe(block.isLiquid());
			if (gate2720.probe == 6) gate2720 = gate2720.observe(isWater(block));
			if (gate2720.probe == 7) gate2720 = gate2720.observe(occupied(block));
			if (gate2720.accept()) continue;
			if (shell.size() >= limits[0]) return false;
			shell.add(WaterSourceVolume.Selection.capture(block));
		}
		return !shell.isEmpty();
	}

	private void formCavern() {
		int budget = shellBudget[0];
		while (!shell.isEmpty() && budget-- > 0) {
			var expected = shell.removeFirst();
			Block block = expected.source();
			Location center = block.getLocation().add(.5, .5, .5);
			var gate2721 = BloodGate.IceBullet_formCavern_gate1.observe(loaded(center));
			if (gate2721.probe == 2) gate2721 = gate2721.observe(RegionProtection.isRegionProtected(this, center));
			if (gate2721.probe == 3) gate2721 = gate2721.observe(expected.matches(block));
			if (gate2721.accept()) {
				endField();
				return;
			}
			if (occupied(block)) continue;
			var ice = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
			    .surface(ElementalPart.ICE, null);
			var gate2722 = BloodGate.IceBullet_formCavern_gate2.observe(fieldEnded);
			if (gate2722.probe == 2) gate2722 = gate2722.observe(isRemoved());
			if (gate2722.probe == 3) gate2722 = gate2722.observe(exposedIce(block, ice));
			if (gate2722.accept()) {
				WaterSourceVolume.releaseLayer(ice);
				endField();
				return;
			}
			affectedBlocks.put(block, ice);
			castWorld.spawnParticle(Particle.SNOWFLAKE, center, 1, .08, .08, .08, 0);
		}
		boolean empty = shell.isEmpty();
		var decision1300 = BloodGate.IceBullet_formCavern_decision1.observe(empty);
		if (decision1300.probe == 2) decision1300 = decision1300.observe(hasOwnedIce());
		boolean ice = decision1300.accept();
		long ready = BloodRules.tsunami_shell_end(empty, ice, ice ? getCurrentTick() : 0, readyAtTick);
		var effectGate517 = BloodGate.IceBullet_formCavern_effect1.observe(empty);
		if (effectGate517.probe == 2) effectGate517 = effectGate517.observe(ready < 0);
		if (effectGate517.accept()) endField();
		else readyAtTick = ready;
	}

    private boolean hasOwnedIce() {
        return this.affectedBlocks.entrySet().stream().anyMatch(entry -> this.exposedIce(entry.getKey(), entry.getValue()));
    }

	public boolean ownsInput() { return held(); }

	public static boolean controlsInput(Player player) {
		IceBullet field = getAbility(player, IceBullet.class);
		return field != null && field.ownsInput();
	}

	@Override public boolean consumesSustainedStamina() {
		var policy = BloodGate.IceBullet_consumesSustainedStamina;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> drawnAtTick >= 0;
		        case 2 -> fieldEnded;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

    public static void slotChanged(Player owner, int newSlot) {
        IceBullet field = getAbility(owner, IceBullet.class);
        var effectGate518 = BloodGate.IceBullet_slotChanged_effect1.observe(field != null);
        if (effectGate518.probe == 2) effectGate518 = effectGate518.observe(BloodRules.cephalopod_unbind(false, field.castSlot, newSlot, false));
        if (effectGate518.accept()) field.endField();
    }

    public static void bindingChanged(Player owner, int slot, String replacement) {
        IceBullet field = getAbility(owner, IceBullet.class);
        var effectGate519 = BloodGate.IceBullet_bindingChanged_effect1.observe(field != null);
        if (effectGate519.probe == 2) effectGate519 = effectGate519.observe(BloodRules.cephalopod_unbind(true, field.castSlot, slot, java.util.Objects.equals(field.castBinding, replacement)));
        if (effectGate519.accept()) field.endField();
    }

    private boolean ownsField() {
        var policy = BloodGate.IceBullet_ownsField;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> fieldEnded;
                case 2 -> closing;
                case 3 -> this.isRemoved();
                case 4 -> this.player.isOnline();
                case 5 -> this.player.isDead();
                case 6 -> this.player.getWorld() == this.castWorld;
                case 7 -> this.player.isSneaking();
                case 8 -> this.player.getInventory().getHeldItemSlot() == this.castSlot;
                case 9 -> java.util.Objects.equals(this.castBinding, this.bPlayer.getBoundAbilityName());
                case 10 -> this.bPlayer == com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
                case 11 -> getAbility(player, IceBullet.class) == this;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean held() {
        var policy = BloodGate.IceBullet_held;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> ownsField();
                case 2 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 3 -> ownsField();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

	/** Finite cells are staged by PlantRegrowth before this callback, so they are already dry.
	 * Ownership must survive all protection and bending hooks before stamina is debited. */
	private boolean pay(boolean finite) {
		var gate2723 = BloodGate.IceBullet_pay_gate1.observe(drawnAtTick >= 0);
		if (gate2723.probe == 2) gate2723 = gate2723.observe(ownsField());
		if (gate2723.probe == 3) gate2723 = gate2723.observe(loaded(origin));
		if (gate2723.accept()) return false;
		var expected = finite ? WaterSourceVolume.Selection.capture(origin.getBlock()) : selectedSource;
		var decision1301 = BloodGate.IceBullet_pay_decision1.observe(RegionProtection.isRegionProtected(this, origin));
		if (decision1301.probe == 2) decision1301 = decision1301.observe(bPlayer.isOnCooldown(getName()));
		if (decision1301.probe == 3) decision1301 = decision1301.observe(held());
		if (decision1301.probe == 4) decision1301 = decision1301.observe(portable);
		if (decision1301.probe == 5) decision1301 = decision1301.observe(expected != null);
		if (decision1301.probe == 6) decision1301 = decision1301.observe(expected.matches(origin.getBlock()));
		if (decision1301.probe == 7) decision1301 = decision1301.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
		if (decision1301.probe == 8) decision1301 = decision1301.observe(ownsField());
		return decision1301.accept();
	}

	private boolean drawSupply() {
		boolean drawn = drawnAtTick >= 0;
		boolean valid = drawn ? ownsField() : held() && loaded(origin);
		var decision1302 = BloodGate.IceBullet_drawSupply_decision1.observe(valid);
		if (decision1302.probe == 2) decision1302 = decision1302.observe(drawn);
		if (decision1302.probe == 3) decision1302 = decision1302.observe(portable);
		if (decision1302.probe == 4) decision1302 = decision1302.observe(WaterSourceVolume.isFinite(this, origin.getBlock()));
		boolean finite = decision1302.accept();
		int supply = BloodRules.tsunami_payment(drawn ? drawnAtTick : -1, valid, portable, finite,
				valid && !drawn && !portable && selectedSource != null && selectedSource.matches(origin.getBlock()));
		if (supply == TSUNAMI_OP_CANCEL) return false;
		if (supply == 0) return true;
		boolean paid = supply == BloodRules.TSUNAMI_OP_PORTABLE ? WaterSourceVolume.usePortable(this, () -> pay(false))
				: WaterSourceVolume.draw(this, origin.getBlock(), SOURCE_UNITS, () -> pay(supply == BloodRules.TSUNAMI_OP_GATHER));
		if (!paid) return false;
		drawnAtTick = getCurrentTick();
		time = System.currentTimeMillis();
		return ownsField();
	}

	/** Use one physical intake. The legacy grabber only mirrors the position for API callers. */
	private boolean gather() {
		var gate2724 = BloodGate.IceBullet_gather_gate1.observe(selectedSource == null);
		if (gate2724.probe == 2) gate2724 = gate2724.observe(loaded(origin));
		if (gate2724.probe == 3) gate2724 = gate2724.observe(selectedSource.matches(origin.getBlock()));
		if (gate2724.probe == 4) gate2724 = gate2724.observe(isSource(player, selectedSource.source()));
		if (gate2724.probe == 5) gate2724 = gate2724.observe(RegionProtection.isRegionProtected(this, origin));
		if (gate2724.probe == 6) gate2724 = gate2724.observe(ownsField());
		if (gate2724.accept()) {
			remove();
			return false;
		}
		Location eye = GeneralMethods.getBendingEye(player);
		Vector aim = eye.getDirection();
		double[] hand = new double[4];
		BloodRules.cephalopod_gather(false, portable, aim.getX(), aim.getY(), aim.getZ(), hand);
		Location target = eye.clone().add(hand[0], hand[1], hand[2]);
		WaterIntake.Status status = WaterIntake.step(this, selectedSource.source(), target);
		var gate2725 = BloodGate.IceBullet_gather_gate2.observe(status == WaterIntake.Status.BLOCKED);
		if (gate2725.probe == 2) gate2725 = gate2725.observe(ownsField());
		if (gate2725.accept()) {
			remove();
			return false;
		}
		boolean arrived = status == WaterIntake.Status.ARRIVED;
		location = arrived ? target : WaterIntake.head(this);
		waterGrabber.setCurrentLoc(location.clone());
		waterGrabber.setState(arrived ? WaterSourceGrabber.AnimationState.FINISHED : WaterSourceGrabber.AnimationState.TOWARD);
		return arrived;
	}

    private boolean canFire(boolean use, long now) {
        if (!BloodRules.hail_fire(now, readyAtTick, lastShotTick, shootTime, Math.round(shootTime), shotcooldown,
                use == lastShotWasUse, shots, maxShots)) return false;
        return !this.bPlayer.isOnCooldown(use ? "IceBullet Right" : "IceBullet Left");
    }

	public void createBlock(final Block block, final Material mat) {
		this.createBlock(block, mat, mat.createBlockData());
	}

	public void createBlock(final Block block, final Material mat, final BlockData data) {
		if (fieldEnded || closing || isRemoved()) return;
		var gate2726 = BloodGate.IceBullet_createBlock_gate1.observe(mat == Material.WATER);
		if (gate2726.probe == 2) gate2726 = gate2726.observe(contactWater(block));
		if (gate2726.accept() || fieldEnded || closing || isRemoved()) return;
		var layer = new TempBlock(block, data, this).setCanSuffocate(false);
		if (mat == Material.ICE) layer.surface(ElementalPart.ICE, null);
		var effectGate520 = BloodGate.IceBullet_createBlock_effect1.observe(layer.isExposed());
		if (effectGate520.probe == 2) effectGate520 = effectGate520.observe(isRemoved());
		if (effectGate520.accept() && !fieldEnded && !closing) {
			// An API caller may replace a water cell with ice. Retire the now-covered
			// layer so teardown restores the original terrain instead of the old water.
			TempBlock previous = affectedBlocks.put(block, layer);
			if (previous != null && previous.getAbility().orElse(null) == this) WaterSourceVolume.releaseLayer(previous);
		} else WaterSourceVolume.releaseLayer(layer);
	}

	public void drawWaterCircle(final Location loc, final double theta, final double increment, final double radius) {
		this.drawWaterCircle(loc, theta, increment, radius, Material.WATER, GeneralMethods.getWaterData(0));
	}

	public void drawWaterCircle(final Location loc, final double theta, final double increment, final double radius, final Material mat, final BlockData data) {
		direction = GeneralMethods.rotateXZ(direction, theta);
		double[] offsets = new double[48];
		double[] turns = new double[offsets.length + 1];
		double x = 0, y = 0, z = 0;
		int index = 0, end = 0;
		while (turns[index] < theta) {
			// Replan from the current angle if a live callback redirects the circle.
			var liveBranch705 = BloodGate.IceBullet_drawWaterCircle_branch1.observe(index == end);
			if (liveBranch705.probe == 2) liveBranch705 = liveBranch705.observe(direction.getX() != x);
			if (liveBranch705.probe == 3) liveBranch705 = liveBranch705.observe(direction.getY() != y);
			if (liveBranch705.probe == 4) liveBranch705 = liveBranch705.observe(direction.getZ() != z);
			if (liveBranch705.accept()) {
				x = direction.getX();
				y = direction.getY();
				z = direction.getZ();
				end = BloodRules.cephalopod_circle(turns[index], theta, increment, turns);
				if (end == 0) break;
				index = 0;
				for (int p = 0; p < end; p += 2) {
					double radians = Math.toRadians(turns[p+1]);
					offsets[p] = Math.cos(radians);
					offsets[p+1] = Math.sin(radians);
				}
				BloodRules.surge_ring(x, y, z, radius, offsets, end);
			}
			final Location candidate = loc.clone().add(offsets[index], 0, offsets[index + 1]);
			index += 2;
			if (!this.loaded(candidate)) continue;
			final Block block = candidate.getBlock();
			this.location = block.getLocation();

			if (affectedBlocks.size() < limits[1] && ElementalAbility.isAir(block.getType()) && !TempBlock.isTempBlock(block)
					&& !RegionProtection.isRegionProtected(this, block.getLocation())
					&& (mat != Material.ICE || block.getWorld().getNearbyEntities(block.getLocation().add(.5, .5, .5),
						.5, .5, .5, entity -> entity instanceof LivingEntity).isEmpty())) {
				this.createBlock(block, mat, data);
			}
		}
	}

	@Override
	public void progress() {
		var gate2727 = BloodGate.IceBullet_progress_gate1.observe(progressing);
		if (gate2727.probe == 2) gate2727 = gate2727.observe(closing);
		if (gate2727.probe == 3) gate2727 = gate2727.observe(isRemoved());
		if (gate2727.probe == 4) gate2727 = gate2727.observe(isStarted());
		if (gate2727.accept()) return;
		progressing = true;
		try {
			advance();
		} finally {
			progressing = false;
		}
	}

	private void advance() {
		var gate2728 = BloodGate.IceBullet_advance_gate1.observe(player.getWorld() != castWorld);
		if (gate2728.probe == 2) gate2728 = gate2728.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate2728.accept()) {
			remove();
			return;
		}
		manageShots();
		if (isRemoved()) return;
		var decision1303 = BloodGate.IceBullet_advance_decision1.observe(fieldEnded);
		if (decision1303.probe == 2) decision1303 = decision1303.observe(held());
		boolean attached = decision1303.accept();
		int field = BloodRules.tsunami_field(fieldEnded, attached, shots, maxShots, readyAtTick, origin != null);
		if (field == BloodRules.TSUNAMI_OP_WALL) field = BloodRules.cephalopod_field(intactCavern(), origin != null);
		if (field == BloodRules.TSUNAMI_OP_CLOSE) {
			endField();
			return;
		}

		if (field == BloodRules.TSUNAMI_OP_FOCUS) {
			if (!BloodRules.tsunami_select(bPlayer.isOnCooldown("IceBullet"), radius, animationSpeed, shootTime)) {
				this.remove();
				return;
			}

			final double selectRange = getConfig().getDouble("Abilities.Water.IceBullet.SelectRange", BloodTuning.Read_Water_IceBullet_SelectRange);
            final Block waterBlock = WaterSourceVolume.hasRecovered(this) ? null
                    : WaterSourceVolume.followUp(this, BlockSource.getWaterSourceBlock(player, selectRange,
                            ClickType.SHIFT_DOWN, true, true, bPlayer.canPlantbend()), selectRange, SOURCE_UNITS);
            if (waterBlock == null) {
                this.origin = player.getEyeLocation();
                var gate2729 = BloodGate.IceBullet_advance_gate2.observe(loaded(origin));
                if (gate2729.probe == 2) gate2729 = gate2729.observe(RegionProtection.isRegionProtected(this, origin));
                if (gate2729.probe == 3) gate2729 = gate2729.observe(WaterSourceVolume.selectPortable(this));
                if (gate2729.accept()) {
                    WaterSourceVolume.missingSource(this, selectRange);
                    remove();
                    return;
                }
                portable = true;
            } else {
                if (!loaded(waterBlock.getLocation())) { remove(); return; }
                selectedSource = WaterSourceVolume.Selection.capture(waterBlock);
                var gate2730 = BloodGate.IceBullet_advance_gate3.observe(WaterSourceVolume.canSelect(this, waterBlock, SOURCE_UNITS));
                if (gate2730.probe == 2) gate2730 = gate2730.observe(selectedSource.matches(waterBlock));
                if (gate2730.probe == 3) gate2730 = gate2730.observe(ownsField());
                if (gate2730.accept()) {
                    remove();
                    return;
                }
                this.origin = waterBlock.getLocation();
            }
            this.time = 0;
			this.location = this.origin.clone();
			this.state = AbilityState.ICE_BULLET_FORMING;
			this.direction = new Vector(1, 0, 1);
			double[] anchor = new double[4];
			boolean atEye = BloodRules.cephalopod_gather(true, portable, 0, 0, 0, anchor);
			this.waterGrabber = new WaterSourceGrabber(player,
					atEye ? origin : origin.clone().add(anchor[0], anchor[1], anchor[2]), anchor[3]);
			// A portable portion already starts at eye height. Keep its original timing.
			if (atEye) {
				waterGrabber.setState(WaterSourceGrabber.AnimationState.FINISHED);
				return;
			}
		}
		int intake = BloodRules.tsunami_intake(waterGrabber.getState() == WaterSourceGrabber.AnimationState.FAILED,
				drawnAtTick, portable, getRunningTicks());
		if (intake == TSUNAMI_OP_CANCEL) { remove(); return; }
		if (intake != 0) {
			var decision1304 = BloodGate.IceBullet_advance_decision2.observe(intake == BloodRules.TSUNAMI_OP_GATHER);
			if (decision1304.probe == 2) decision1304 = decision1304.observe(gather());
			if (decision1304.accept()) return;
			// Arrival releases the intake cells before the shell is planned or any supply is consumed.
			var liveBranch706 = BloodGate.IceBullet_advance_branch1.observe(planCavern());
			if (liveBranch706.probe == 2) liveBranch706 = liveBranch706.observe(held());
			if (liveBranch706.probe == 3) liveBranch706 = liveBranch706.observe(drawSupply());
			if (liveBranch706.accept()) {
				remove();
				return;
			}
			// Leave cells harvested by this draw free to recover.
			shell.removeIf(cell -> PlantRegrowth.extracted(this, cell.source()) || WaterSourceVolume.spentIce(this, cell.source()));
		}
		if (PlantRegrowth.drying(this)) return;

		int phase = BloodRules.tsunami_cavern(state == AbilityState.ICE_BULLET_FORMING, getCurrentTick(), readyAtTick,
				shootTime, Math.round(shootTime), leftClicks, rightClicks, (int) animationSpeed, cadence, shellBudget);
		switch (phase) {
			case BloodRules.TSUNAMI_OP_CLOSE -> { endField(); return; }
			case BloodRules.TSUNAMI_OP_FORM -> { formCavern(); return; }
			case BloodRules.TSUNAMI_OP_LEFT, BloodRules.TSUNAMI_OP_RIGHT -> {
				leftClicks = rightClicks = 0;
				fire(phase == BloodRules.TSUNAMI_OP_RIGHT);
			}
			case 0 -> { return; }
		}
		if (BloodRules.cephalopod_empty(shots, maxShots)) endField();
	}

	private boolean intactCavern() {
		return cavernCenter != null && player.getWorld() == castWorld
				&& BloodRules.tsunami_attached(player.getLocation().distanceSquared(cavernCenter), radius, affectedBlocks.size()) && affectedBlocks.entrySet().stream().allMatch(entry ->
				exposedIce(entry.getKey(), entry.getValue()) && !RegionProtection.isRegionProtected(this, entry.getKey().getLocation()));
	}

	// Resolve the shot against the input tick. Turning or releasing before the next
	// progress call must not redirect or erase a shot that has already been paid for.
	private void fire(boolean use) {
		if (!BloodRules.tsunami_arm(firing, fieldEnded, isRemoved(), tasks.size())) return;
		firing = true;
		try {
			long now = getCurrentTick();
			var gate2731 = BloodGate.IceBullet_fire_gate1.observe(canFire(use, now));
			if (gate2731.probe == 2) gate2731 = gate2731.observe(held());
			if (gate2731.probe == 3) gate2731 = gate2731.observe(intactCavern());
			if (gate2731.accept()) return;
			Location eye = GeneralMethods.getBendingEye(player);
			Vector aim = eye.getDirection();
			double[] muzzleOffset = new double[3];
			BloodRules.tsunami_muzzle(radius, aim.getX(), aim.getY(), aim.getZ(), muzzleOffset);
			Location muzzle = eye.clone().add(muzzleOffset[0], muzzleOffset[1], muzzleOffset[2]);
			var gate2732 = BloodGate.IceBullet_fire_gate2.observe(clearMuzzle(eye, muzzle));
			if (gate2732.probe == 2) gate2732 = gate2732.observe(ownsField());
			if (gate2732.probe == 3) gate2732 = gate2732.observe(canFire(use, now));
			if (gate2732.accept()) return;
			boolean paid = com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Shot");
			int side = BloodRules.cephalopod_charge(paid, paid && ownsField(), shots, use, muzzleOffset);
			if (side == BloodRules.TSUNAMI_OP_CLOSE) { endField(); return; }
			if (side == 0) return;
			lastShotTick = now;
			lastShotWasUse = side == BloodRules.TSUNAMI_OP_RIGHT;
			shots = muzzleOffset[0];
			Pellet pellet = new Pellet(muzzle, aim);
			tasks.add(pellet);
			pellet.show();
			if (isRemoved()) return;
			castWorld.playSound(muzzle, org.bukkit.Sound.BLOCK_GLASS_BREAK, .35F, 1.8F);
			bPlayer.addCooldown(side == BloodRules.TSUNAMI_OP_RIGHT ? "IceBullet Right" : "IceBullet Left", shotcooldown);
			if (BloodRules.cephalopod_empty(shots, maxShots)) endField();
		} finally {
			firing = false;
		}
	}

	public void doLeftClick() {
		fire(false);
	}

	public void doRightClick() {
		fire(true);
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceBullet.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceBullet.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new IceBullet(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Water.IceBullet.Combination"));
	}

	private void endField() {
		int close = BloodRules.tsunami_retire(fieldEnded, drawnAtTick, tasks.size(), closing);
		var decision1305 = BloodGate.IceBullet_endField_decision1.observe(close == BloodRules.TSUNAMI_OP_CLOSE);
		if (decision1305.probe == 2) decision1305 = decision1305.observe(close == BloodRules.TSUNAMI_OP_RECALL);
		if (decision1305.accept()) {
			fieldEnded = true;
			shell.clear();
			WaterSourceVolume.releasePortable(this);
			revertBlocks();
			if (waterGrabber != null) waterGrabber.remove();
			if (close == BloodRules.TSUNAMI_OP_CLOSE) bPlayer.addCooldown(this);
			close = BloodRules.tsunami_retire(true, drawnAtTick, tasks.size(), closing);
		}
		if (close == TSUNAMI_OP_CANCEL) remove();
	}

	@Override
	public void remove() {
		var gate2733 = BloodGate.IceBullet_remove_gate1.observe(closing);
		if (gate2733.probe == 2) gate2733 = gate2733.observe(isRemoved());
		if (gate2733.accept()) return;
		closing = true;
		for (BukkitRunnable task : tasks) task.cancel();
		tasks.clear();
		endField();
		super.remove();
	}

	public void revertBlocks() {
		final Enumeration<Block> keys = this.affectedBlocks.keys();
		while (keys.hasMoreElements()) {
			final Block block = keys.nextElement();
			WaterSourceVolume.releaseLayer(this.affectedBlocks.get(block));
			this.affectedBlocks.remove(block);
		}
	}

	public int getLeftClicks() {
		return this.leftClicks;
	}

	public void setLeftClicks(final int leftClicks) {
		this.leftClicks = leftClicks;
	}

	public int getRightClicks() {
		return this.rightClicks;
	}

	public void setRightClicks(final int rightClicks) {
		this.rightClicks = rightClicks;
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

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getShootTime() {
		return this.shootTime;
	}

	public void setShootTime(final double shootTime) {
		this.shootTime = shootTime;
	}

	public double getShots() {
		return this.shots;
	}

	public void setShots(final double shots) {
		this.shots = shots;
	}

	public double getMaxShots() {
		return this.maxShots;
	}

	public void setMaxShots(final double maxShots) {
		this.maxShots = maxShots;
	}

	public double getAnimationSpeed() {
		return this.animationSpeed;
	}

	public void setAnimationSpeed(final double animationSpeed) {
		this.animationSpeed = animationSpeed;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public AbilityState getState() {
		return this.state;
	}

	public void setState(final AbilityState state) {
		this.state = state;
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

	public WaterSourceGrabber getWaterGrabber() {
		return this.waterGrabber;
	}

	public void setWaterGrabber(final WaterSourceGrabber waterGrabber) {
		this.waterGrabber = waterGrabber;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public void setTasks(final ArrayList<BukkitRunnable> tasks) {
		this.tasks = tasks;
	}

	public Map<Block, TempBlock> getAffectedBlocks() {
		return this.affectedBlocks;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return fieldEnded ? ElementalPart.ICE_SHOT : readyAtTick >= 0 ? ElementalPart.ICE : ElementalPart.WATER;
    }
}
