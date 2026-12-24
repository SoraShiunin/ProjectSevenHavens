package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Lightable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class AirBlast extends AirAbility {

	private static final int MAX_TICKS = 400;
	private record Selection(Location location, long expires, int slot) {}
    private static final Map<Player, Selection> ORIGINS = new ConcurrentHashMap<>();
	public static final Material[] DOORS = Tag.WOODEN_DOORS.getValues().toArray(new Material[0]);
	public static final Material[] TDOORS = Tag.WOODEN_TRAPDOORS.getValues().toArray(new Material[0]);
	public static final Material[] BUTTONS = Tag.BUTTONS.getValues().toArray(new Material[0]);

	private boolean canFlickLevers;
	private boolean canOpenDoors;
	private boolean canPressButtons;
	private boolean canCoolLava;
	private boolean isFromOtherOrigin;
	private boolean showParticles;
	private int ticks;
	private int particles;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private double speedFactor;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.SELF_PUSH)
	private double pushFactor;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactorForOthers;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RADIUS)
	private double radius;
	private Location location;
	private Location previous;
	private Location origin;
	private Vector direction;
	private AirBurst source;
	private Random random;
	private ArrayList<Block> affectedLevers;
	private ArrayList<Entity> affectedEntities;

	public AirBlast(final Player player) {
		super(player);
		if (this.bPlayer == null || !this.bPlayer.canBend(this) || AirInput.gustLimitReached()) {
			return;
		} else if (!loaded(player.getEyeLocation()) || player.getEyeLocation().getBlock().isLiquid()) {
			return;
		}

		this.setFields();

		Selection selection = ORIGINS.remove(player);
        Location eye = GeneralMethods.getBendingEye(player);
		if (selection != null && !isSelectionValid(player, selection)) return;
		if (selection != null) {
            this.isFromOtherOrigin = true;
            this.origin = selection.location().clone();
            Location target = aimed(player, this.range);
            this.direction = target.toVector().subtract(this.origin.toVector());
        } else {
            this.origin = eye;
            this.direction = eye.getDirection();
        }
        if (this.direction.lengthSquared() < .000001 || RegionProtection.isRegionProtected(player, this.origin, getName())) return;
        this.direction.normalize();
        if(!Double.isFinite(this.direction.getX()) || !Double.isFinite(this.direction.getY()) || !Double.isFinite(this.direction.getZ())) {
			return;
		}
		this.location = this.origin.clone();
		this.start();
		if (isStarted() && !isRemoved()) this.bPlayer.addCooldown(this);
	}

	public AirBlast(final Player player, final Location location, final Vector direction, final double modifiedPushFactor, final AirBurst burst) {
		super(player);
		if (!loaded(player.getEyeLocation()) || player.getEyeLocation().getBlock().isLiquid()
                || !loaded(location) || location.getBlock().isLiquid()) {
			return;
		}
		this.source = burst;
		this.origin = location.clone();
		this.direction = direction.clone();
		this.location = location.clone();

		this.setFields();

		this.affectedLevers = new ArrayList<>();
		this.affectedEntities = new ArrayList<>();

		// prevent the airburst related airblasts from triggering doors/levers/buttons.
		this.canOpenDoors = false;
		this.canPressButtons = false;
		this.canFlickLevers = false;

		if (this.bPlayer.isAvatarState()) {
			this.pushFactor = getConfig().getDouble("Abilities.Avatar.AvatarState.Air.AirBlast.Push.Self");
			this.pushFactorForOthers = getConfig().getDouble("Abilities.Avatar.AvatarState.Air.AirBlast.Push.Entities");
		}

		this.pushFactor *= modifiedPushFactor;

		this.start(burst == null);
	}

	private void setFields() {
		this.particles = getConfig().getInt("Abilities.Air.AirBlast.Particles");
		this.cooldown = getConfig().getLong("Abilities.Air.AirBlast.Cooldown");
		this.range = Math.clamp(getConfig().getDouble("Abilities.Air.AirBlast.Range"), .25, 128);
		this.speed = getConfig().getDouble("Abilities.Air.AirBlast.Speed");
		this.radius = Math.clamp(getConfig().getDouble("Abilities.Air.AirBlast.Radius"), .05, 3);
        this.damage = getConfig().getDouble("Abilities.Air.AirBlast.Damage", 0);
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirBlast.Push.Self");
		this.pushFactorForOthers = getConfig().getDouble("Abilities.Air.AirBlast.Push.Entities");
		this.canFlickLevers = getConfig().getBoolean("Abilities.Air.AirBlast.CanFlickLevers");
		this.canOpenDoors = getConfig().getBoolean("Abilities.Air.AirBlast.CanOpenDoors");
		this.canPressButtons = getConfig().getBoolean("Abilities.Air.AirBlast.CanPressButtons");
		this.canCoolLava = getConfig().getBoolean("Abilities.Air.AirBlast.CanCoolLava");

		this.isFromOtherOrigin = false;
		this.showParticles = true;
		this.random = new Random();
		this.affectedLevers = new ArrayList<>();
		this.affectedEntities = new ArrayList<>();
	}

	private static boolean isSelectionValid(Player player, Selection selection) {
        Location origin = selection.location();
        BendingPlayer bender = BendingPlayer.getBendingPlayer(player);
        return selection.expires() >= getCurrentTick() && bender != null && player.isOnline() && !player.isDead()
                && selection.slot() == player.getInventory().getHeldItemSlot() + 1
                && "AirBlast".equalsIgnoreCase(bender.getAbilities().get(selection.slot()))
                && loaded(origin) && origin.getWorld() == player.getWorld() && !origin.getBlock().isLiquid() && origin.getBlock().isPassable()
                && origin.distanceSquared(player.getEyeLocation()) <= Math.pow(Math.clamp(getSelectRange(), .5, 64), 2)
                && bender.canBendIgnoreCooldowns(getAbility("AirBlast")) && !RegionProtection.isRegionProtected(player, origin, "AirBlast");
    }

    static Location aimed(Player player, double range) {
        return AirMovementRoute.aimGust(player, "AirBlast", range);
    }

    boolean independent() {
		return source == null && !isRemoved();
	}

	static void selectionChanged(Player player, int slot, boolean rebinding) {
		var origin = ORIGINS.get(player);
		if (origin != null && (origin.slot() == slot) == rebinding) ORIGINS.remove(player, origin);
	}

	static void forgetOrigin(Player player) {
        ORIGINS.remove(player);
    }

	static boolean hasOrigin(Player player) {
		Selection selected = ORIGINS.get(player);
		return selected != null && selected.expires() >= getCurrentTick()
				&& selected.slot() == player.getInventory().getHeldItemSlot() + 1
				&& selected.location().getWorld() == player.getWorld();
	}

    public static void progressOrigins() {
        for (var entry : ORIGINS.entrySet()) {
            if (isSelectionValid(entry.getKey(), entry.getValue())) {
                playAirbendingParticles(entry.getValue().location(), getSelectParticles(), .275F, .275F, .275F);
            } else {
                ORIGINS.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    public static void setOrigin(final Player player) {
		if (!loaded(player.getEyeLocation()) || player.getEyeLocation().getBlock().isLiquid()) return;
        Location location = aimed(player, Math.clamp(getSelectRange(), .5, 64));
        if (!loaded(location) || location.getBlock().isLiquid() || !location.getBlock().isPassable()
                || RegionProtection.isRegionProtected(player, location, "AirBlast")) return;
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var ability = getAbility(AirBlast.class);
		if (profile == null || ability == null || !profile.canBend(ability)) return;
		int slot = player.getInventory().getHeldItemSlot() + 1;
		Selection previous = ORIGINS.get(player);
		long expires = previous != null && previous.slot() == slot && previous.expires() >= getCurrentTick()
				? previous.expires() : getCurrentTick() + 600L;
		ORIGINS.put(player, new Selection(location, expires, slot));
    }

	private static boolean loaded(Location at) {
		return AirMovementRoute.loaded(at);
	}

    private boolean clearLoadedPath(Vector path) {
        final double length = path.length();
        if (length <= .001) return true;
        final int samples = Math.max(1, (int) Math.ceil(length / .2));
        for (int i = 1; i <= samples; i++) {
            if (!loaded(this.location.clone().add(path.clone().multiply(i / (double) samples)))) return false;
        }
        return this.location.getWorld().rayTraceBlocks(this.location, path, length,
                org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    private void advanceLocation() {
		if (this.showParticles) {
			playAirbendingParticles(this.location, this.particles, 0.275F, 0.275F, 0.275F);
		}
		if (this.random.nextInt(4) == 0) {
			playAirbendingSound(this.location);
		}

		int samples = Math.max(1, (int) Math.ceil(speedFactor / .2));
        for (int i = 0; i < samples; i++) {
            Location next = this.location.clone().add(this.direction.clone().multiply(speedFactor / samples));
            if (!loaded(next) || !AirMovementRoute.clearGustCorner(this.location, next)
                    || AirShield.blocksAttack(this, this.location, next) || next.distanceSquared(this.origin) > this.range * this.range) {
                this.remove();
                return;
            }
			// A moving water cell itself can be the contact. Stop the gust there even without a match.
			Block cell = next.getBlock();
			boolean water = cell.getType() == Material.WATER && independent();
			if (water) {
				if (RegionProtection.isRegionProtected(this, next)) { remove(); return; }
			} else if (!checkLocation(cell) || isRemoved()) return;
            if (next.getWorld().rayTraceBlocks(this.location, this.direction, speedFactor / samples,
                    org.bukkit.FluidCollisionMode.NEVER, true) != null) { remove(); return; }
			if ((independent() && TeamContact.sample(this, next)) || water || reactAt(next, direction)) { remove(); return; }
            this.location = next;
        }
    }

    public boolean checkLocation(Block block) {
		if (GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation())) {
			this.remove();
			return false;
		}

		if (block.isLiquid()) {
            if (block.getType() == Material.LAVA && this.canCoolLava) {
                if (LavaFlow.isLavaFlowBlock(block)) LavaFlow.removeBlock(block);
                else if (block.getBlockData() instanceof Levelled level && AirMechanisms.mayBreak(this, block)) {
                    AirMechanisms.harden(this, block, coolingMillis());
                }
            }
            remove();
            return false;
        }
        if (!this.affectedLevers.contains(block) && !processBlock(block.getLocation())) {
            if (FireAbility.isFire(block.getType()) || block.getType().isAir()) return true;
            remove();
            return false;
        }
        if (!block.isPassable() && !this.affectedLevers.contains(block)) {
            remove();
            return false;
        }
        return true;
    }

    private long coolingMillis() {
		return 50L * Math.clamp(getConfig().getInt("Abilities.Air.AirBlast.CoolingTicks", 2400), 1, 12000);
	}

	private void affect(final Entity entity) {
		if (entity instanceof Player) {
			if (Commands.invincible.contains(((Player) entity).getName())) {
				return;
			}
		}
			
		final Player caster = this.player;
		final Location struckAt = entity.getLocation();
		final boolean isUser = entity.getUniqueId().equals(caster.getUniqueId());
		double knockback = Math.clamp(this.pushFactorForOthers, 0, 6);

		if (isUser) {
			if (isFromOtherOrigin) {
				knockback = Math.clamp(this.pushFactor, 0, 6);
			} else {
				return;
			}
		}

		

		if (this.location.getWorld().equals(this.origin.getWorld())) {
			knockback *= 1 - this.location.distance(this.origin) / (2 * this.range);
		}
		
		if (entity.isOnGround() && source == null) {
			knockback *= 0.85;
		}
		
		if (!Double.isFinite(knockback) || knockback <= 0 || direction.lengthSquared() <= .000001
				|| !permitsPushContact(caster, entity, struckAt)) return;
		final Vector push = AirMovementRoute.gustImpulse(direction, entity.getVelocity(), knockback, false);
		// Native damage can impart its own knockback. Apply and track the gust last.
		if (this.damage > 0 && entity instanceof LivingEntity && !isUser
				&& this.affectedEntities.size() < 128 && !this.affectedEntities.contains(entity)) {
			if (this.source != null) {
				DamageHandler.damageEntity(entity, this.damage, this.source);
			} else {
				DamageHandler.damageEntity(entity, this.damage, this);
			}
			
			this.affectedEntities.add(entity);
			if (!permitsPushContact(caster, entity, struckAt)) return;
		}

		final boolean moved = (entity instanceof LivingEntity || AirMovementRoute.loose(this, entity, push))
				&& GeneralMethods.trySetVelocity(this, entity, push, (affected, actual) ->
						affected == entity && permitsPushRoute(caster, affected, struckAt, actual));
		if (!permitsPushContact(caster, entity, struckAt)) return;
		if (moved && entity instanceof LivingEntity victim && !isUser) AirWallImpact.track(this, victim, victim.getVelocity(), 0);
		if (!isUser && entity.getFireTicks() > 0) {
			entity.getWorld().playEffect(entity.getLocation(), Effect.EXTINGUISH, 0);
			entity.setFireTicks(0);
		}
		breakBreathbendingHold(entity);
	}

	private boolean permitsPushContact(final Player caster, final Entity target, final Location struckAt) {
		final var world = struckAt.getWorld();
		if (isRemoved() || location == null || caster != player || !caster.isOnline() || caster.isDead()
				|| caster.getWorld() != world || location.getWorld() != world || target.getWorld() != world
				|| !target.isValid() || target.isDead() || target.getLocation().distanceSquared(struckAt) > .000001
				|| !loaded(struckAt) || !world.getWorldBorder().isInside(struckAt)
				|| GeneralMethods.isRegionProtectedFromBuild(this, struckAt)) return false;
		return !target.hasMetadata("BendingImmunity")
				&& (!(target instanceof LivingEntity living) || AirWallImpact.allowed(this, living));
	}

	private boolean permitsPushRoute(final Player caster, final Entity target, final Location struckAt, final Vector impulse) {
		return permitsPushContact(caster, target, struckAt) && AirMovementRoute.permitsImpulse(this, target, impulse)
				&& (target instanceof LivingEntity || AirMovementRoute.loose(this, target, impulse));
	}

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline()
				|| this.player.getWorld() != this.location.getWorld() || !loaded(this.location)) {
			this.remove();
			return;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, this.location)
				|| AirShield.blocksAttack(this, this.location)) {
			this.remove();
			return;
		}

		this.speedFactor = Math.clamp(this.speed / 20.0, .05, 8);
		this.ticks++;

		if (this.ticks > MAX_TICKS) {
			this.remove();
			return;
		}

		final double contactRadius = Math.clamp(this.radius, .05, 3);
		final int cells = (int) Math.ceil(contactRadius + .5);
		final Location floor = new Location(this.location.getWorld(), this.location.getBlockX() + .5,
				this.location.getBlockY() + .5, this.location.getBlockZ() + .5);
		for (int x = -cells; x <= cells; x++) for (int y = -cells; y <= cells; y++) for (int z = -cells; z <= cells; z++) {
			final Location cell = floor.clone().add(x, y, z);
			if (cell.distanceSquared(this.location) > contactRadius * contactRadius || !loaded(cell)) continue;
			if (FireAbility.isFire(cell.getBlock().getType()) && !RegionProtection.isRegionProtected(this, cell)
					&& clearLoadedPath(cell.toVector().subtract(this.location.toVector()))) processBlock(cell);
			if (isRemoved()) return;
		}

        /*
		 * If a player presses shift and AirBlasts straight down then the
		 * AirBlast's location gets messed up and reading the distance returns
		 * Double.NaN. If we don't remove this instance then the AirBlast will
		 * never be removed.
		 */
		double dist = 0;
		if (this.location.getWorld().equals(this.origin.getWorld())) {
			dist = this.location.distance(this.origin);
		}
		if (Double.isNaN(dist) || dist > this.range) {
			this.remove();
			return;
		}

		int visited = 0;
		for (final Entity entity : AirMovementRoute.gustTargets(player, previous, location, contactRadius)) {
			if (++visited > 128) break;
			if (!entity.isValid()) continue;
			if (!(entity instanceof LivingEntity || entity instanceof org.bukkit.entity.Item
					|| entity instanceof org.bukkit.entity.FallingBlock) || entity.hasMetadata("BendingImmunity")) continue;
			if (entity == player && (!isFromOtherOrigin || entity.getLocation().distanceSquared(this.location) > contactRadius * contactRadius)) continue;
			if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))) {
				continue;
			}
			if (entity instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) continue;
			Vector path = entity.getLocation().add(0, .5, 0).toVector().subtract(this.location.toVector());
			if (!AirMovementRoute.clear(this, this.location, path, .01)) continue;
			this.affect(entity);
			if (isRemoved() || player.getWorld() != this.location.getWorld()) return;
		}

		previous = location;
		this.advanceLocation();
		return;
	}

	/**
	 * Process all blocks that should be modified for the selected location
	 * @param location The location of the block
	 * @return False if the ability should be removed
	 */
	private boolean processBlock(Location location) {
		Block testblock = location.getBlock();
		if (GeneralMethods.isRegionProtectedFromBuild(this, location)) {
			return false;
		} else if (FireAbility.isFire(testblock.getType())) {
			if (!AirMechanisms.extinguish(this, testblock)) {
				return false;
			}
			
			testblock.getWorld().playEffect(testblock.getLocation(), Effect.EXTINGUISH, 0);
			return true;
		} else if (this.affectedLevers.contains(testblock)) {
			return false;
		}

		AirMechanisms.activate(this, testblock, affectedLevers, canOpenDoors, canFlickLevers, canPressButtons);
        if (testblock.getType().toString().contains("CANDLE") || testblock.getType().toString().contains("CAMPFIRE") || testblock.getType() == Material.REDSTONE_WALL_TORCH) {
			if (testblock.getBlockData() instanceof Lightable) {
				final Lightable lightable = (Lightable) testblock.getBlockData();
				if (lightable.isLit()) {
					lightable.setLit(false);
					testblock.setBlockData(lightable);
					testblock.getWorld().playEffect(testblock.getLocation(), Effect.EXTINGUISH, 0);
				}
			}
		}
		return true;
	}

	/**
	 * This method was used for the old collision detection system. Please see
	 * {@link Collision} for the new system.
	 */
	@Deprecated
	public static boolean removeAirBlastsAroundPoint(final Location location, final double radius) {
		boolean removed = false;
		for (final AirBlast airBlast : getAbilities(AirBlast.class)) {
			final Location airBlastlocation = airBlast.location;
			if (location.getWorld() == airBlastlocation.getWorld()) {
				if (location.distanceSquared(airBlastlocation) <= radius * radius) {
					airBlast.remove();
				}
				removed = true;
			}
		}
		return removed;
	}

	@Override
	public String getName() {
		return "AirBlast";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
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
	public double getCollisionRadius() {
		return this.getRadius();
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

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public double getPushFactorForOthers() {
		return this.pushFactorForOthers;
	}

	public void setPushFactorForOthers(final double pushFactorForOthers) {
		this.pushFactorForOthers = pushFactorForOthers;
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

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public boolean isCanFlickLevers() {
		return this.canFlickLevers;
	}

	public void setCanFlickLevers(final boolean canFlickLevers) {
		this.canFlickLevers = canFlickLevers;
	}

	public boolean isCanOpenDoors() {
		return this.canOpenDoors;
	}

	public void setCanOpenDoors(final boolean canOpenDoors) {
		this.canOpenDoors = canOpenDoors;
	}

	public boolean isCanPressButtons() {
		return this.canPressButtons;
	}

	public void setCanPressButtons(final boolean canPressButtons) {
		this.canPressButtons = canPressButtons;
	}

	public boolean isCanCoolLava() {
		return this.canCoolLava;
	}

	public void setCanCoolLava(final boolean canCoolLava) {
		this.canCoolLava = canCoolLava;
	}

	@Override public boolean allowsSelfContact() { return isFromOtherOrigin; }

	public boolean isFromOtherOrigin() {
		return this.isFromOtherOrigin;
	}

	public void setFromOtherOrigin(final boolean isFromOtherOrigin) {
		this.isFromOtherOrigin = isFromOtherOrigin;
	}

	public boolean isShowParticles() {
		return this.showParticles;
	}

	public void setShowParticles(final boolean showParticles) {
		this.showParticles = showParticles;
	}

	public AirBurst getSource() {
		return this.source;
	}

	public void setSource(final AirBurst source) {
		this.source = source;
	}

	public ArrayList<Block> getAffectedLevers() {
		return this.affectedLevers;
	}

	public ArrayList<Entity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public void setLocation(final Location location) {
		this.location = location;
		previous = null;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public int getParticles() {
		return this.particles;
	}

	public void setParticles(final int particles) {
		this.particles = particles;
	}

	public static int getSelectParticles() {
		return getConfig().getInt("Abilities.Air.AirBlast.SelectParticles");
	}

	public static double getSelectRange() {
		return Math.clamp(getConfig().getDouble("Abilities.Air.AirBlast.SelectRange"), .5, 64);
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.AIR_SHOT;
    }
}
