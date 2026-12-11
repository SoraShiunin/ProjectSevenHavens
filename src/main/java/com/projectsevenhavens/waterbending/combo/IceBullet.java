package com.projectsevenhavens.waterbending.combo;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ComboUtil;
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
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.firebending.combo.FireComboStream;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceGrabber;

public class IceBullet extends IceAbility implements ComboAbility {
	private static final int SOURCE_UNITS = 12;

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
	private ArrayList<BukkitRunnable> tasks;
	private ConcurrentHashMap<Block, TempBlock> affectedBlocks;

	public IceBullet(final Player player) {
		super(player);

		this.time = System.currentTimeMillis();
		this.tasks = new ArrayList<>();
		this.affectedBlocks = new ConcurrentHashMap<>();

		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| hasAbility(player, IceBullet.class)) {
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
		if (collision.isRemovingFirst()) {
			final ArrayList<BukkitRunnable> newTasks = new ArrayList<>();
			final double collisionDistanceSquared = Math.pow(this.getCollisionRadius() + collision.getAbilitySecond().getCollisionRadius(), 2);
			// Remove all of the streams that are by this specific ourLocation.
			// Don't just do a single stream at a time or this algorithm becomes O(n^2) with Collision's detection algorithm.
			for (final BukkitRunnable task : this.getTasks()) {
				if (task instanceof FireComboStream) {
					final FireComboStream stream = (FireComboStream) task;
					if (stream.getLocation().distanceSquared(collision.getLocationSecond()) > collisionDistanceSquared) {
						newTasks.add(stream);
					} else {
						stream.cancel();
					}
				} else {
					newTasks.add(task);
				}
			}
			this.setTasks(newTasks);
		}
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final BukkitRunnable task : this.getTasks()) {
			if (task instanceof FireComboStream) {
				final FireComboStream stream = (FireComboStream) task;
				locations.add(stream.getLocation());
			}
		}
		return locations;
	}

    public void manageShots() {
        for (var iterator = tasks.iterator(); iterator.hasNext();) {
            var stream = (FireComboStream) iterator.next();
            Location at = stream.getLocation();
            if (stream.isCancelled()) {
                iterator.remove();
                continue;
            }
            if (!at.getBlock().isPassable() || RegionProtection.isRegionProtected(this, at) || AirShield.blocksAttack(this, at)) {
                stream.remove();
                iterator.remove();
                continue;
            }
            for (Entity entity : GeneralMethods.getEntitiesAroundPoint(at, 3)) {
                if (!(entity instanceof LivingEntity living) || living == player || living.isDead()
                        || !living.getBoundingBox().expand(1.5).contains(at.toVector())
                        || RegionProtection.isRegionProtected(this, living.getLocation())) continue;
                if (living instanceof Player recipient) {
                    var team = player.getScoreboard().getEntryTeam(player.getName());
                    if (!player.getWorld().getPVP() || (team != null && team.hasEntry(recipient.getName()))
                            || com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName())) continue;
                }
                if (damage > 0) DamageHandler.damageEntity(living, damage, this);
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

    private boolean hasOwnedIce() {
        return this.affectedBlocks.entrySet().stream().anyMatch(entry -> this.exposedIce(entry.getKey(), entry.getValue()));
    }

    private boolean held() {
        return !this.isRemoved() && this.player.isOnline() && !this.player.isDead()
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
		if (!this.held() || this.shots >= this.maxShots) {
			this.remove();
			return;
		}

		if (this.origin == null) {
			if (this.bPlayer.isOnCooldown("IceBullet")) {
				this.remove();
				return;
			}

			final Block waterBlock = BlockSource.getWaterSourceBlock(this.player, this.range, ClickType.SHIFT_DOWN, true, true, this.bPlayer.canPlantbend());
			if (waterBlock == null || !this.loaded(waterBlock.getLocation())
					|| !com.projectsevenhavens.waterbending.util.WaterSourceVolume.canDraw(this, waterBlock, SOURCE_UNITS)) {
				this.remove();
				return;
			}

			this.time = 0;
			this.origin = waterBlock.getLocation();
			this.location = this.origin.clone();
			this.state = AbilityState.ICE_BULLET_FORMING;
			this.direction = new Vector(1, 0, 1);
			this.waterGrabber = new WaterSourceGrabber(this.player, this.origin.clone());
		} else if (this.waterGrabber.getState() == WaterSourceGrabber.AnimationState.FAILED) {
			this.remove();
			return;
		} else if (this.waterGrabber.getState() == WaterSourceGrabber.AnimationState.FINISHED) {
			if (this.drawnAtTick < 0) {
				if (!this.loaded(this.origin) || !com.projectsevenhavens.waterbending.util.WaterSourceVolume.draw(this, origin.getBlock(), SOURCE_UNITS, () -> com.projectsevenhavens.ability.util.Stamina.spend(this, false))) {
					remove();
					return;
				}
				this.time = System.currentTimeMillis();
				this.drawnAtTick = getCurrentTick();
			}

			final long now = getCurrentTick();
			final long timeDiff = (now - this.drawnAtTick) * 50;
			if (this.state == AbilityState.ICE_BULLET_FORMING) {
				if (timeDiff < 1000 * this.animationSpeed) {
					final double steps = this.radius * ((timeDiff + 100) / (1000.0 * this.animationSpeed));
					this.revertBlocks();
					for (double i = 0; i < steps; i++) {
						this.drawWaterCircle(this.player.getEyeLocation().clone().add(0, i, 0), 360, 5, this.radius - i);
						this.drawWaterCircle(this.player.getEyeLocation().clone().add(0, -i, 0), 360, 5, this.radius - i);
					}
				} else if (timeDiff < 2500 * this.animationSpeed
						&& (timeDiff + 50 < 2500 * this.animationSpeed || !this.hasOwnedIce())) {
					this.revertBlocks();
					for (double i = 0; i < this.radius; i++) {
						this.drawWaterCircle(this.player.getEyeLocation().clone().add(0, i, 0), 360, 5, this.radius - i, Material.ICE, Material.ICE.createBlockData());
						this.drawWaterCircle(this.player.getEyeLocation().clone().add(0, -i, 0), 360, 5, this.radius - i, Material.ICE, Material.ICE.createBlockData());
					}
				}

				if (this.readyAtTick < 0) {
					if (timeDiff < 2500 * this.animationSpeed) return;
					if (!this.hasOwnedIce()) {
						this.remove();
						return;
					}
					this.readyAtTick = now;
				}
				if (this.shootTime <= 0 || now - this.readyAtTick >= CastTiming.ticksFromMillis(Math.round(this.shootTime))) {
					this.remove();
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
							this.remove();
							return;
						}
						final FireComboStream fs = new FireComboStream(this.player, this, vec, loc, this.range, this.speed);
						fs.setDensity(10);
						fs.setSpread(0.1F);
						fs.setUseNewParticles(true);
						fs.setParticle(Particle.SNOWFLAKE);
						fs.setCollides(false);
						fs.runTaskTimer(ProjectSevenHavens.plugin, 0, 1L);
						this.tasks.add(fs);
						this.shots++;
						this.lastShotTick = now;
						this.lastShotWasUse = use;
						this.bPlayer.addCooldown(use ? "IceBullet Right" : "IceBullet Left", this.shotcooldown);
					}
				}
				this.manageShots();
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

	@Override
	public void remove() {
		super.remove();
		for (final BukkitRunnable task : this.tasks) {
			task.cancel();
		}
		this.revertBlocks();
		if (this.waterGrabber != null) {
			this.waterGrabber.remove();
		}

		if (this.drawnAtTick >= 0) this.bPlayer.addCooldown(this);

	}

	public void revertBlocks() {
		final Enumeration<Block> keys = this.affectedBlocks.keys();
		while (keys.hasMoreElements()) {
			final Block block = keys.nextElement();
			this.affectedBlocks.get(block).revertBlock();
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
