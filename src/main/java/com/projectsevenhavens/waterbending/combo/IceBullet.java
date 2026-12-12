package com.projectsevenhavens.waterbending.combo;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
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
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceGrabber;

public class IceBullet extends IceAbility implements ComboAbility {
	private static final int SOURCE_UNITS = com.projectsevenhavens.waterbending.util.WaterSourceVolume.LARGE_DRAW_UNITS;
	private WaterSourceVolume.Selection selectedSource;
	private boolean fieldEnded;
	private Location cavernCenter;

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
	private double shootTime;
	private double shots;
	@Attribute("MaxShots")
	private double maxShots;
	private double animationSpeed;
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
			this.cooldown = getConfig().getLong("Abilities.Avatar.AvatarState.Water.IceBullet.Cooldown");
			this.damage = AvatarState.getValue(this.damage);
			this.range = AvatarState.getValue(this.range);
			this.shootTime = AvatarState.getValue(this.shootTime);
			this.maxShots = AvatarState.getValue(this.maxShots);
		}

		this.castWorld = this.player.getWorld();
		this.castSlot = this.player.getInventory().getHeldItemSlot();
		this.castBinding = this.bPlayer.getBoundAbilityName();
		this.start(false);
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
		private long lastTick = -1;

		Pellet(Location start, Vector direction) {
			at = start.clone();
			heading = direction.clone().normalize();
			velocity = Math.clamp(speed, .05, 4);
			remaining = Math.clamp(range, 0, 128);
		}

		@Override public boolean isCancelled() { return cancelled; }
		@Override public void cancel() { cancelled = true; }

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
						|| !WaterSpout.clearTravelPath(at, step, .01) || cancelled || isRemoved()) {
					cancel();
					return;
				}
				at.add(step);
				for (Entity entity : castWorld.getNearbyEntities(at, .25, .25, .25)) {
					if (!(entity instanceof LivingEntity living) || living == player || living.isDead() || !living.isValid()
							|| living instanceof org.bukkit.entity.ArmorStand || living.hasMetadata("BendingImmunity")
							|| RegionProtection.isRegionProtected(IceBullet.this, living.getLocation())) continue;
					if (living instanceof Player recipient) {
						if (!player.getWorld().getPVP() || !player.canSee(recipient) || BendingBoardManager.isTeammate(player, recipient)
								|| recipient.getGameMode() == org.bukkit.GameMode.CREATIVE
								|| recipient.getGameMode() == org.bukkit.GameMode.SPECTATOR
								|| com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName())) continue;
					}
					if (cancelled || isRemoved()) return;
					cancel();
					if (damage > 0) DamageHandler.damageEntity(living, damage, IceBullet.this);
					return;
				}
			}
			castWorld.spawnParticle(Particle.SNOWFLAKE, at, 3, .12, .12, .12, 0);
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
            if (!this.loaded(location) || RegionProtection.isRegionProtected(this, location)
                    || AirShield.blocksAttack(this, location)) return false;
            Block block = location.getBlock();
            TempBlock owned = affectedBlocks.get(block);
            if (!block.isPassable() && !this.exposedIce(block, owned)) return false;
        }
        return true;
    }
    private boolean loaded(final Location at) {
        World world = at.getWorld();
        return world != null && world == this.castWorld && world == this.player.getWorld()
                && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean exposedIce(final Block cell, final TempBlock owned) {
        return owned != null && !owned.isReverted() && this.loaded(cell.getLocation())
                && TempBlock.get(cell) == owned && cell.getType() == Material.ICE
                && cell.getBlockData().equals(owned.getBlockData());
    }

    private boolean hasCavernSpace() {
        if (!Double.isFinite(radius) || radius <= 0 || !Double.isFinite(animationSpeed) || animationSpeed <= 0) return false;
        Location center = player.getEyeLocation();
        var seen = new java.util.HashSet<Block>();
        // Sample the same rings drawn below, before spending either stamina or the reserved supply.
        for (int height = 0; height < radius && height < 384; height++) {
            for (int angle = -180; angle < 180; angle += 5) {
                Vector offset = GeneralMethods.rotateXZ(direction, angle).normalize().multiply(radius - height);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Location point = center.clone().add(offset).add(0, sign * height, 0);
                    if (!loaded(point)) continue;
                    Block cell = point.getBlock();
                    if (seen.add(cell) && ElementalAbility.isAir(cell.getType()) && !TempBlock.isTempBlock(cell)
                            && !RegionProtection.isRegionProtected(this, cell.getLocation())
                            && cell.getWorld().getNearbyEntities(cell.getLocation().add(.5, .5, .5), .5, .5, .5,
                                    entity -> entity instanceof LivingEntity).isEmpty()) return true;
                }
            }
        }
        return false;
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

    private boolean held() {
        return !fieldEnded && !closing && !this.isRemoved() && this.player.isOnline() && !this.player.isDead()
                && this.player.getWorld() == this.castWorld && this.player.isSneaking()
                && this.player.getInventory().getHeldItemSlot() == this.castSlot
                && java.util.Objects.equals(this.castBinding, this.bPlayer.getBoundAbilityName())
                && this.bPlayer.canBendIgnoreBindsCooldowns(this);
    }

    private boolean canFire(boolean use, long now) {
        if (this.readyAtTick < 0 || this.shootTime <= 0 || this.shots >= this.maxShots
                || now - this.readyAtTick >= CastTiming.ticksFromMillis(Math.round(this.shootTime))) return false;
        long delay = CastTiming.ticksFromMillis(this.shotcooldown);
        if (this.lastShotTick >= 0 && now - this.lastShotTick < delay * (use == this.lastShotWasUse ? 2 : 1)) return false;
        return !this.bPlayer.isOnCooldown(use ? "IceBullet Right" : "IceBullet Left");
    }

	public void createBlock(final Block block, final Material mat) {
		this.createBlock(block, mat, mat.createBlockData());
	}

	public void createBlock(final Block block, final Material mat, final BlockData data) {
		this.affectedBlocks.put(block, new TempBlock(block, data, this).setCanSuffocate(false));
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
		if (player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}
		manageShots();
		if (isRemoved()) return;
		if (fieldEnded || !held() || shots >= maxShots || readyAtTick >= 0
				&& (player.getEyeLocation().distanceSquared(cavernCenter) >= Math.pow(Math.max(.5, radius - 1), 2)
				|| affectedBlocks.isEmpty() || affectedBlocks.entrySet().stream().anyMatch(entry ->
				!exposedIce(entry.getKey(), entry.getValue()) || RegionProtection.isRegionProtected(this, entry.getKey().getLocation())))) {
			endField();
			return;
		}

		if (this.origin == null) {
			if (this.bPlayer.isOnCooldown("IceBullet")) {
				this.remove();
				return;
			}

            final Block waterBlock = WaterSourceVolume.hasRecovered(this) ? null
                    : BlockSource.getWaterSourceBlock(player, range, ClickType.SHIFT_DOWN, true, true, bPlayer.canPlantbend());
            if (waterBlock == null) {
                this.origin = player.getEyeLocation();
                if (!loaded(origin) || RegionProtection.isRegionProtected(this, origin)
                        || !WaterSourceVolume.selectPortable(this)) {
                    WaterSourceVolume.shortDraw(this, null);
                    remove();
                    return;
                }
                portable = true;
            } else {
                if (!loaded(waterBlock.getLocation()) || !WaterSourceVolume.canDraw(this, waterBlock, SOURCE_UNITS)) {
                    WaterSourceVolume.shortDraw(this, waterBlock);
                    remove();
                    return;
                }
                this.origin = waterBlock.getLocation();
				this.selectedSource = WaterSourceVolume.Selection.capture(waterBlock);
            }
            this.time = 0;
			this.location = this.origin.clone();
			this.state = AbilityState.ICE_BULLET_FORMING;
			this.direction = new Vector(1, 0, 1);
			this.waterGrabber = new WaterSourceGrabber(this.player, this.origin.clone());
            // A portable portion already starts at eye height. Never place temporary water in the owner's head.
            if (portable) waterGrabber.setState(WaterSourceGrabber.AnimationState.FINISHED);
		} else if (this.waterGrabber.getState() == WaterSourceGrabber.AnimationState.FAILED) {
			this.remove();
			return;
		} else if (this.waterGrabber.getState() == WaterSourceGrabber.AnimationState.FINISHED) {
			if (this.drawnAtTick < 0) {
                if (!hasCavernSpace() || !held()) {
                    if (!isRemoved()) remove();
                    return;
                }
                java.util.function.BooleanSupplier payment = () -> held()
                        && com.projectsevenhavens.ability.util.Stamina.spend(this, false);
                boolean paid = portable ? loaded(origin) && !RegionProtection.isRegionProtected(this, origin)
                        && WaterSourceVolume.usePortable(this, payment)
						: loaded(origin) && selectedSource.matches(origin.getBlock())
                        && WaterSourceVolume.draw(this, origin.getBlock(), SOURCE_UNITS, payment);
                if (!paid || isRemoved()) {
					remove();
					return;
				}
				this.time = System.currentTimeMillis();
				this.drawnAtTick = getCurrentTick();
				this.cavernCenter = player.getEyeLocation();
			}

			final long now = getCurrentTick();
			final long timeDiff = (now - this.drawnAtTick) * 50;
			if (this.state == AbilityState.ICE_BULLET_FORMING) {
				if (timeDiff < 1000 * this.animationSpeed) {
					final double steps = this.radius * ((timeDiff + 100) / (1000.0 * this.animationSpeed));
					this.revertBlocks();
					for (double i = 0; i < steps; i++) {
						this.drawWaterCircle(this.cavernCenter.clone().add(0, i, 0), 360, 5, this.radius - i);
						this.drawWaterCircle(this.cavernCenter.clone().add(0, -i, 0), 360, 5, this.radius - i);
					}
				} else if (timeDiff < 2500 * this.animationSpeed
						&& (timeDiff + 50 < 2500 * this.animationSpeed || !this.hasOwnedIce())) {
					this.revertBlocks();
					for (double i = 0; i < this.radius; i++) {
						this.drawWaterCircle(this.cavernCenter.clone().add(0, i, 0), 360, 5, this.radius - i, Material.ICE, Material.ICE.createBlockData());
						this.drawWaterCircle(this.cavernCenter.clone().add(0, -i, 0), 360, 5, this.radius - i, Material.ICE, Material.ICE.createBlockData());
					}
				}

				if (this.readyAtTick < 0) {
					if (timeDiff < 2500 * this.animationSpeed) return;
					if (!this.hasOwnedIce()) {
						this.remove();
						return;
					}
					if (player.getEyeLocation().distanceSquared(cavernCenter) >= Math.pow(Math.max(.5, radius - 1), 2)) {
						endField();
						return;
					}
					this.readyAtTick = now;
				}
				if (this.shootTime <= 0 || now - this.readyAtTick >= CastTiming.ticksFromMillis(Math.round(this.shootTime))) {
					this.endField();
					return;
				}

				if (this.rightClicks > 0 || this.leftClicks > 0) {
					final boolean use = this.leftClicks <= 0;
					this.leftClicks = 0;
					this.rightClicks = 0;
					final Location eye = player.getEyeLocation();
					final Vector vec = eye.getDirection();
					final Location loc = eye.clone().add(vec.clone().multiply(radius + 1.3));
					if (this.canFire(use, now) && tasks.size() < 32 && this.clearMuzzle(eye, loc)) {
						if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Shot")) {
							this.endField();
							return;
						}
						this.tasks.add(new Pellet(loc, vec));
						this.shots++;
						this.lastShotTick = now;
						this.lastShotWasUse = use;
						this.bPlayer.addCooldown(use ? "IceBullet Right" : "IceBullet Left", this.shotcooldown);
					}
				}
				if (shots >= maxShots) endField();
			}

		} else {
			this.waterGrabber.progress();
		}
	}

	public void doLeftClick() {
		if (this.held() && this.canFire(false, getCurrentTick()) && this.leftClicks == 0 && this.rightClicks == 0)
			this.leftClicks = 1;
	}

	public void doRightClick() {
		if (this.held() && this.canFire(true, getCurrentTick()) && this.leftClicks == 0 && this.rightClicks == 0)
			this.rightClicks = 1;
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
}
