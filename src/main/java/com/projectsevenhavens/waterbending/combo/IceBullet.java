package com.projectsevenhavens.waterbending.combo;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.ability.util.CastTiming;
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
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();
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

		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| this.bPlayer.isOnCooldown("IceBullet") || hasAbility(player, IceBullet.class)
				|| getAbilities(IceBullet.class).size() >= 64) {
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
		this.speed = Math.clamp(getConfig().getDouble("Abilities.Water.IceBullet.Speed", 1.5), 0.05, 4);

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
		return true;
	}

	@Override
	public void handleCollision(final Collision collision) {
		if (!collision.isRemovingFirst()) return;
		double reach = getCollisionRadius() + collision.getAbilitySecond().getCollisionRadius();
		Location hit = collision.getLocationSecond();
		tasks.removeIf(task -> {
			if (!(task instanceof Pellet pellet) || pellet.at.getWorld() != hit.getWorld()
					|| pellet.at.distanceSquared(hit) > reach * reach) return false;
			pellet.cancel();
			return true;
		});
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
			heading = direction.clone().normalize();
			velocity = WaterPace.ATTACK.scale(Math.clamp(speed, .05, 4));
			remaining = Math.clamp(range, 0, 128);
		}

		private void show() {
			display = ProjectileVisual.create(ProjectileVisual.Shape.ICE,
					getConfig().getBoolean("Abilities.Water.IceBullet.BlockDisplays",
							getConfig().getBoolean("Abilities.Water.IceBlast.BlockDisplays", true)));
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
			if (struckSurface != null && struckSurface.getType().isSolid()
					&& CastChecks.permitted(IceBullet.this, struckSurface.getLocation()))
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
			if (cancelled || lastTick == getCurrentTick()) return;
			lastTick = getCurrentTick();
			double distance = Math.min(velocity, remaining);
			if (!(distance > 0) || !loaded(at) || RegionProtection.isRegionProtected(IceBullet.this, at)
					|| AirShield.blocksAttack(IceBullet.this, at)) {
				cancel();
				return;
			}
			int steps = (int) Math.ceil(distance / .15);
			Vector step = heading.clone().multiply(distance / steps);
			for (int i = 0; i < steps; i++) {
				Location next = at.clone().add(step);
				if (!loaded(next) || !next.getWorld().getWorldBorder().isInside(next)
						|| RegionProtection.isRegionProtected(IceBullet.this, next)
						|| AirShield.blocksAttack(IceBullet.this, at, next)
						|| !WaterSpout.clearProjectilePath(at, step, .25, this::passSurface)
						|| cancelled || isRemoved()) {
					if (struckSurface != null && !cancelled && !isRemoved() && loaded(at)) shatter();
					cancel();
					return;
				}
				if (reactAt(next, ElementalPart.ICE_SHOT, heading) || cancelled) { cancel(); return; }
				at.add(step);
				for (Entity entity : castWorld.getNearbyEntities(at, .25, .25, .25)) {
					if (!(entity instanceof LivingEntity living) || living == player || living.isDead() || !living.isValid()
							|| living instanceof org.bukkit.entity.ArmorStand || living.hasMetadata("BendingImmunity")
							|| living.isInvulnerable() || BendingBoardManager.isTeammate(player, living)
							|| RegionProtection.isRegionProtected(IceBullet.this, living.getLocation())) continue;
					if (living instanceof Player recipient) {
						if (!recipient.isOnline() || !player.getWorld().getPVP() || !player.canSee(recipient)
								|| recipient.getGameMode() == org.bukkit.GameMode.CREATIVE
								|| recipient.getGameMode() == org.bukkit.GameMode.SPECTATOR
								|| com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName())) continue;
					}
					if (cancelled || isRemoved()) return;
					cancel();
					if (damage > 0 && DamageHandler.damageEntityConfirmed(living, damage, IceBullet.this)) {
						shatter();
					}
					return;
				}
			}
			boolean rendered = display != null && display.move(at, heading);
			if (cancelled || isRemoved()) return;
			castWorld.spawnParticle(Particle.SNOWFLAKE, at, rendered ? 1 : 3, .07, .07, .07, .005);
			remaining -= distance;
			if (remaining <= 0) cancel();
		}
	}

	public void manageShots() {
		for (BukkitRunnable task : List.copyOf(tasks)) {
			if (isRemoved()) return;
			if (task instanceof Pellet pellet) {
				pellet.run();
				if (pellet.isCancelled()) tasks.remove(task);
			}
		}
	}

    private boolean clearMuzzle(Location eye, Location muzzle) {
        Vector offset = muzzle.toVector().subtract(eye.toVector());
        int steps = Math.max(1, (int) Math.ceil(offset.length() / .1));
        for (int step = 0; step <= steps; step++) {
            Location location = eye.clone().add(offset.clone().multiply((double) step / steps));
            if (!this.loaded(location) || !castWorld.getWorldBorder().isInside(location)
                    || RegionProtection.isRegionProtected(this, location)
                    || AirShield.blocksAttack(this, location)) return false;
            Block block = location.getBlock();
            if (!block.isPassable() && !canExitThrough(block)) return false;
        }
        return true;
    }

	// When the caster moves off center the pellet can still overlap the shell beyond the muzzle.
	// A covered, replaced or retired layer must behave like ordinary terrain.
	private boolean canExitThrough(Block block) {
		TempBlock owned = affectedBlocks.get(block);
		return owned != null && !RegionProtection.isRegionProtected(this, block.getLocation())
				&& !fieldEnded && !isRemoved() && affectedBlocks.get(block) == owned
				&& owned.getAbility().orElse(null) == this && exposedIce(block, owned);
	}
    private boolean loaded(final Location at) {
        World world = at.getWorld();
        return world != null && world == this.castWorld && world == this.player.getWorld()
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean exposedIce(final Block cell, final TempBlock owned) {
        return owned != null && owned.isExposed() && this.loaded(cell.getLocation())
                && TempBlock.get(cell) == owned && cell.getType() == Material.ICE
                && cell.getBlockData().equals(owned.getBlockData());
    }

	private boolean occupied(Block block) {
		return !castWorld.getNearbyEntities(block.getLocation().add(.5, .5, .5), .5, .5, .5,
				entity -> entity instanceof LivingEntity && !entity.isDead()).isEmpty();
	}

	/** Plan the entire upper shell before charging for it. Never claim a changed or occupied cell. */
	private boolean planCavern() {
		if (!Double.isFinite(radius) || radius <= 0 || !Double.isFinite(animationSpeed) || animationSpeed <= 0) return false;
		radius = Math.clamp(radius, 1.5, 4);
		cavernCenter = player.getLocation().add(0, .1, 0);
		int bound = (int) Math.ceil(radius);
		for (int y = 0; y <= bound; y++) for (int x = -bound; x <= bound; x++) for (int z = -bound; z <= bound; z++) {
			Location center = cavernCenter.getBlock().getLocation().add(x + .5, y + .5, z + .5);
			double distance = center.distance(cavernCenter);
			if (distance < radius - .65 || distance > radius + .25) continue;
			if (!loaded(center) || !castWorld.getWorldBorder().isInside(center) || RegionProtection.isRegionProtected(this, center)) return false;
			Block block = center.getBlock();
			if (TempBlock.isTempBlock(block) || block.getState() instanceof org.bukkit.block.TileState
					|| !block.isPassable() && !isWater(block) || block.isLiquid() && !isWater(block)
					|| occupied(block)) continue;
			if (shell.size() >= 256) return false;
			shell.add(WaterSourceVolume.Selection.capture(block));
		}
		return !shell.isEmpty();
	}

	private void formCavern() {
		int budget = cadence.budget(Math.clamp((int) animationSpeed, 1, 16), WaterPace.ATTACK);
		while (!shell.isEmpty() && budget-- > 0) {
			var expected = shell.removeFirst();
			Block block = expected.source();
			Location center = block.getLocation().add(.5, .5, .5);
			if (!loaded(center) || RegionProtection.isRegionProtected(this, center) || !expected.matches(block)) {
				endField();
				return;
			}
			if (occupied(block)) continue;
			var ice = new TempBlock(block, Material.ICE.createBlockData(), this).setCanSuffocate(false)
			    .surface(ElementalPart.ICE, null);
			if (fieldEnded || isRemoved() || !exposedIce(block, ice)) {
				WaterSourceVolume.releaseLayer(ice);
				endField();
				return;
			}
			affectedBlocks.put(block, ice);
			castWorld.spawnParticle(Particle.SNOWFLAKE, center, 1, .08, .08, .08, 0);
		}
		if (shell.isEmpty()) {
			if (!hasOwnedIce()) endField();
			else readyAtTick = getCurrentTick();
		}
	}

    private boolean hasOwnedIce() {
        return this.affectedBlocks.entrySet().stream().anyMatch(entry -> this.exposedIce(entry.getKey(), entry.getValue()));
    }

	public boolean ownsInput() { return held(); }

	public static boolean controlsInput(Player player) {
		IceBullet field = getAbility(player, IceBullet.class);
		return field != null && field.ownsInput();
	}

	@Override public boolean consumesSustainedStamina() { return drawnAtTick >= 0 && !fieldEnded; }

    public static void slotChanged(Player owner, int newSlot) {
        IceBullet field = getAbility(owner, IceBullet.class);
        if (field != null && field.castSlot != newSlot) field.endField();
    }

    public static void bindingChanged(Player owner, int slot, String replacement) {
        IceBullet field = getAbility(owner, IceBullet.class);
        if (field != null && field.castSlot + 1 == slot
                && !java.util.Objects.equals(field.castBinding, replacement)) field.endField();
    }

    private boolean ownsField() {
        return !fieldEnded && !closing && !this.isRemoved() && this.player.isOnline() && !this.player.isDead()
                && this.player.getWorld() == this.castWorld && this.player.isSneaking()
                && this.player.getInventory().getHeldItemSlot() == this.castSlot
                && java.util.Objects.equals(this.castBinding, this.bPlayer.getBoundAbilityName())
                && this.bPlayer == com.projectsevenhavens.BendingPlayer.getBendingPlayer(player)
                && getAbility(player, IceBullet.class) == this;
    }

    private boolean held() {
        return ownsField() && bPlayer.canBendIgnoreBindsCooldowns(this) && ownsField();
    }

	/** Finite cells are staged by PlantRegrowth before this callback, so they are already dry.
	 * Ownership must survive all protection and bending hooks before stamina is debited. */
	private boolean pay(boolean finite) {
		if (drawnAtTick >= 0 || !ownsField() || !loaded(origin)) return false;
		var expected = finite ? WaterSourceVolume.Selection.capture(origin.getBlock()) : selectedSource;
		return !RegionProtection.isRegionProtected(this, origin) && !bPlayer.isOnCooldown(getName()) && held()
				&& (portable || expected != null && expected.matches(origin.getBlock()))
				&& com.projectsevenhavens.ability.util.Stamina.spend(this, false) && ownsField();
	}

	private boolean drawSupply() {
		if (drawnAtTick >= 0) return ownsField();
		if (!held() || !loaded(origin)) return false;
		boolean finite = !portable && WaterSourceVolume.isFinite(this, origin.getBlock());
		boolean paid = portable ? WaterSourceVolume.usePortable(this, () -> pay(false))
				: selectedSource != null && selectedSource.matches(origin.getBlock())
						&& WaterSourceVolume.draw(this, origin.getBlock(), SOURCE_UNITS, () -> pay(finite));
		if (!paid) return false;
		drawnAtTick = getCurrentTick();
		time = System.currentTimeMillis();
		return ownsField();
	}

	/** Use one physical intake. The legacy grabber only mirrors the position for API callers. */
	private boolean gather() {
		if (getRunningTicks() > 300 || selectedSource == null || !loaded(origin)
				|| !selectedSource.matches(origin.getBlock()) || !isSource(player, selectedSource.source())
				|| RegionProtection.isRegionProtected(this, origin) || !ownsField()) {
			remove();
			return false;
		}
		Location eye = GeneralMethods.getBendingEye(player);
		Location target = eye.clone().add(eye.getDirection().multiply(.8));
		WaterIntake.Status status = WaterIntake.step(this, selectedSource.source(), target);
		if (status == WaterIntake.Status.BLOCKED || !ownsField()) {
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
        if (this.readyAtTick < 0 || this.shootTime <= 0 || this.shots >= this.maxShots
                || now - this.readyAtTick >= CastTiming.ticksFromMillis(Math.round(this.shootTime))) return false;
        long delay = Math.max(1, CastTiming.ticksFromMillis(this.shotcooldown));
        if (this.lastShotTick >= 0 && now - this.lastShotTick < delay * (use == this.lastShotWasUse ? 2 : 1)) return false;
        return !this.bPlayer.isOnCooldown(use ? "IceBullet Right" : "IceBullet Left");
    }

	public void createBlock(final Block block, final Material mat) {
		this.createBlock(block, mat, mat.createBlockData());
	}

	public void createBlock(final Block block, final Material mat, final BlockData data) {
		if (mat == Material.WATER && !contactWater(block)) return;
		var layer = new TempBlock(block, data, this).setCanSuffocate(false);
		if (mat == Material.ICE) layer.surface(ElementalPart.ICE, null);
		if (layer.isExposed() && !isRemoved()) this.affectedBlocks.put(block, layer);
		else WaterSourceVolume.releaseLayer(layer);
	}

	public void drawWaterCircle(final Location loc, final double theta, final double increment, final double radius) {
		this.drawWaterCircle(loc, theta, increment, radius, Material.WATER, GeneralMethods.getWaterData(0));
	}

	public void drawWaterCircle(final Location loc, final double theta, final double increment, final double radius, final Material mat, final BlockData data) {
		final double rotateSpeed = theta;
		this.direction = GeneralMethods.rotateXZ(this.direction, rotateSpeed);

		for (double i = 0; i < theta; i += increment) {
			final Vector dir = GeneralMethods.rotateXZ(this.direction, i - theta / 2).normalize().multiply(radius);
			dir.setY(0);
			final Location candidate = loc.clone().add(dir);
			if (!this.loaded(candidate)) continue;
			final Block block = candidate.getBlock();
			this.location = block.getLocation();

			if (affectedBlocks.size() < 384 && ElementalAbility.isAir(block.getType()) && !TempBlock.isTempBlock(block)
					&& !RegionProtection.isRegionProtected(this, block.getLocation())
					&& (mat != Material.ICE || block.getWorld().getNearbyEntities(block.getLocation().add(.5, .5, .5),
						.5, .5, .5, entity -> entity instanceof LivingEntity).isEmpty())) {
				this.createBlock(block, mat, data);
			}
		}
	}

	@Override
	public void progress() {
		if (progressing || closing || isRemoved() || !isStarted()) return;
		progressing = true;
		try {
			advance();
		} finally {
			progressing = false;
		}
	}

	private void advance() {
		if (player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}
		manageShots();
		if (isRemoved()) return;
		if (fieldEnded || !held() || shots >= maxShots || readyAtTick >= 0 && !intactCavern()) {
			endField();
			return;
		}

		if (this.origin == null) {
			if (this.bPlayer.isOnCooldown("IceBullet") || !Double.isFinite(radius) || radius <= 0
					|| !Double.isFinite(animationSpeed) || animationSpeed <= 0 || shootTime <= 0) {
				this.remove();
				return;
			}

			final double selectRange = getConfig().getDouble("Abilities.Water.IceBullet.SelectRange", 16);
            final Block waterBlock = WaterSourceVolume.hasRecovered(this) ? null
                    : WaterSourceVolume.followUp(this, BlockSource.getWaterSourceBlock(player, selectRange,
                            ClickType.SHIFT_DOWN, true, true, bPlayer.canPlantbend()), selectRange, SOURCE_UNITS);
            if (waterBlock == null) {
                this.origin = player.getEyeLocation();
                if (!loaded(origin) || RegionProtection.isRegionProtected(this, origin)
                        || !WaterSourceVolume.selectPortable(this)) {
                    WaterSourceVolume.missingSource(this, selectRange);
                    remove();
                    return;
                }
                portable = true;
            } else {
                if (!loaded(waterBlock.getLocation())) { remove(); return; }
                selectedSource = WaterSourceVolume.Selection.capture(waterBlock);
                if (!WaterSourceVolume.canSelect(this, waterBlock, SOURCE_UNITS)
                        || !selectedSource.matches(waterBlock) || !ownsField()) {
                    remove();
                    return;
                }
                this.origin = waterBlock.getLocation();
            }
            this.time = 0;
			this.location = this.origin.clone();
			this.state = AbilityState.ICE_BULLET_FORMING;
			this.direction = new Vector(1, 0, 1);
			this.waterGrabber = new WaterSourceGrabber(player, portable ? origin : origin.clone().add(.5, .92, .5), .5);
			// A portable portion already starts at eye height. Keep its original timing.
			if (portable) {
				waterGrabber.setState(WaterSourceGrabber.AnimationState.FINISHED);
				return;
			}
		}
		if (waterGrabber.getState() == WaterSourceGrabber.AnimationState.FAILED) {
			remove();
			return;
		}
		if (drawnAtTick < 0) {
			if (!portable && !gather()) return;
			// Arrival releases the intake cells before the shell is planned or any supply is consumed.
			if (!planCavern() || !held() || !drawSupply()) {
				remove();
				return;
			}
			// Leave cells harvested by this draw free to recover.
			shell.removeIf(cell -> PlantRegrowth.extracted(this, cell.source()) || WaterSourceVolume.spentIce(this, cell.source()));
		}
		if (PlantRegrowth.drying(this)) return;

		final long now = getCurrentTick();
		if (this.state == AbilityState.ICE_BULLET_FORMING) {
			if (readyAtTick < 0) {
				formCavern();
				return;
			}
			if (this.shootTime <= 0 || now - this.readyAtTick >= CastTiming.ticksFromMillis(Math.round(this.shootTime))) {
				this.endField();
				return;
			}

			if (this.rightClicks > 0 || this.leftClicks > 0) {
				final boolean use = this.leftClicks <= 0;
				this.leftClicks = 0;
				this.rightClicks = 0;
				fire(use);
			}
			if (shots >= maxShots) endField();
		}
	}

	private boolean intactCavern() {
		return cavernCenter != null && player.getWorld() == castWorld
				&& player.getLocation().distanceSquared(cavernCenter) <= Math.pow(radius - 1, 2)
				&& !affectedBlocks.isEmpty() && affectedBlocks.entrySet().stream().allMatch(entry ->
				exposedIce(entry.getKey(), entry.getValue()) && !RegionProtection.isRegionProtected(this, entry.getKey().getLocation()));
	}

	// Resolve the shot against the input tick. Turning or releasing before the next
	// progress call must not redirect or erase a shot that has already been paid for.
	private void fire(boolean use) {
		if (firing || fieldEnded || isRemoved() || tasks.size() >= 32) return;
		firing = true;
		try {
			long now = getCurrentTick();
			if (!canFire(use, now) || !held() || !intactCavern()) return;
			Location eye = GeneralMethods.getBendingEye(player);
			Vector aim = eye.getDirection();
			Location muzzle = eye.clone().add(aim.clone().multiply(radius + 1));
			if (!clearMuzzle(eye, muzzle) || !ownsField() || !canFire(use, now)) return;
			if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Shot")) {
				endField();
				return;
			}
			if (!ownsField()) return;
			lastShotTick = now;
			lastShotWasUse = use;
			shots++;
			Pellet pellet = new Pellet(muzzle, aim);
			tasks.add(pellet);
			pellet.show();
			if (isRemoved()) return;
			castWorld.playSound(muzzle, org.bukkit.Sound.BLOCK_GLASS_BREAK, .35F, 1.8F);
			bPlayer.addCooldown(use ? "IceBullet Right" : "IceBullet Left", shotcooldown);
			if (shots >= maxShots) endField();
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
		if (!fieldEnded) {
			fieldEnded = true;
			shell.clear();
			WaterSourceVolume.releasePortable(this);
			revertBlocks();
			if (waterGrabber != null) waterGrabber.remove();
			if (drawnAtTick >= 0) bPlayer.addCooldown(this);
		}
		if (tasks.isEmpty() && !closing) remove();
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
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
