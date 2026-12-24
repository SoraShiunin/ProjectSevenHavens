package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempPotionEffect;

public class IceBlast extends IceAbility {
	private final DisplayMotion displayMotion = new DisplayMotion();

	private static final int PREPARATION_TICKS = 200;
	private static final double SHARD_RADIUS = .325;
	private boolean prepared;
	private int preparedSlot;
	private WaterSourceVolume.Selection selection;
	private boolean launching;
	private boolean committed;
	private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
	private boolean settingUp;
	private boolean progressing;
	private boolean lifting;
	private byte data;
	private long time;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute("Slow" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long slowCooldown;
	private long interval;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private double collisionRadius;
	@Attribute("Deflect" + Attribute.RANGE) @DayNightFactor
	private double deflectRange;
	private Block sourceBlock;
	private Location location;
	private Location firstDestination;
	private Location liftAim;
	private Location destination;
	private boolean allowSnow;
	public TempBlock source;
	private BlockDisplay display;
	private double traveled;

	public IceBlast(final Player player) {
		super(player);

		this.data = 0;
		this.interval = getConfig().getLong("Abilities.Water.IceBlast.Interval");
		this.collisionRadius = getConfig().getDouble("Abilities.Water.IceBlast.CollisionRadius");
		this.deflectRange = getConfig().getDouble("Abilities.Water.IceBlast.DeflectRange");
		this.range = getConfig().getDouble("Abilities.Water.IceBlast.Range");
		this.damage = getConfig().getInt("Abilities.Water.IceBlast.Damage");
		this.cooldown = getConfig().getInt("Abilities.Water.IceBlast.Cooldown");
		this.slowCooldown = getConfig().getLong("Abilities.Water.IceBlast.SlowCooldown");
		this.allowSnow = getConfig().getBoolean("Abilities.Water.IceBlast.AllowSnow");

		if (bPlayer == null || !this.bPlayer.canBend(this) || !this.bPlayer.canIcebend()) {
			return;
		}

		block(player);
		// IceBlast stays with its caster even in flight. Another sneak cannot replace the selection or start a second shot.
		if (hasAbility(player, IceBlast.class) || STARTING.contains(player.getUniqueId())) return;
		double reach = getConfig().getDouble("Abilities.Water.IceBlast.SelectRange", 16);
		final Block sourceBlock = WaterSourceVolume.followUp(this, BlockSource.getWaterSourceBlock(player, reach,
				ClickType.SHIFT_DOWN, false, true, false, this.allowSnow, false), reach, 2,
				cell -> isIcebendable(cell) || allowSnow && isSnow(cell));

		if (sourceBlock == null) {
			WaterSourceVolume.shortDraw(this, null);
			return;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation())
				|| WaterSourceVolume.isIceMaterial(sourceBlock.getType()) && !WaterSourceVolume.canSelect(this, sourceBlock, 2)) {
			return;
		} else {
			this.prepare(sourceBlock);
		}
	}

	private void prepare(final Block block) {
		this.sourceBlock = block;
		this.selection = WaterSourceVolume.Selection.capture(block);
		this.preparedSlot = player.getInventory().getHeldItemSlot();
		this.location = block.getLocation().add(.5, .5, .5);
		this.prepared = true;

		if (getAbilities(this.player, IceBlast.class).isEmpty() && STARTING.add(player.getUniqueId())) {
			try {
				this.start(false);
				if (isStarted() && !isRemoved() && prepared) {
					if (readySource()) playFocusWaterEffect(player, selection);
					else remove();
				}
			} finally {
				STARTING.remove(player.getUniqueId());
			}
		}
	}

	private void showIce() {
		if (isRemoved() || !getConfig().getBoolean("Abilities.Water.IceBlast.BlockDisplays", true)) return;
		final BlockDisplay preview = DisplaySpawn.block(location.clone().subtract(SHARD_RADIUS, SHARD_RADIUS, SHARD_RADIUS), entity -> {
			entity.setPersistent(false);
			entity.setBlock(Material.BLUE_ICE.createBlockData());
			entity.setTeleportDuration(DisplayMotion.TICKS);
			var transform = entity.getTransformation();
			transform.getScale().set((float) (2 * SHARD_RADIUS));
			entity.setTransformation(transform);
		});
		// An entity spawn listener can end this cast before spawn returns.
		if (isRemoved() || !preview.isValid()) preview.remove();
		else display = preview;
	}

	private void moveIce() {
		final BlockDisplay shard = display;
		if (shard != null && (!shard.isValid() || displayMotion.due() && displayMotion.position(0, shard, location)
				&& !shard.teleport(location.clone().subtract(SHARD_RADIUS, SHARD_RADIUS, SHARD_RADIUS)))) {
			display = null;
			shard.remove();
		}
	}

	private static void block(final Player player) {
		for (final IceBlast iceBlast : getAbilities(IceBlast.class)) {
			if (!iceBlast.location.getWorld().equals(player.getWorld())) {
				continue;
			} else if (!iceBlast.isCollidable()) {
				continue;
			} else if (iceBlast.getPlayer().equals(player)) {
				continue;
			} else if (!isLoaded(iceBlast.location) || GeneralMethods.isRegionProtectedFromBuild(iceBlast, iceBlast.location)
					|| com.projectsevenhavens.region.RegionProtection.isRegionProtected(player, iceBlast.location, iceBlast)
					|| !player.getWorld().getPVP() || BendingBoardManager.isTeammate(player, iceBlast.player)) {
				continue;
			}

			final Location location = GeneralMethods.getBendingEye(player);
			final Vector vector = location.getDirection();
			final Location mloc = iceBlast.location;

			if (mloc.distanceSquared(location) <= iceBlast.range * iceBlast.range && GeneralMethods.getDistanceFromLine(vector, location, iceBlast.location) < iceBlast.deflectRange && mloc.distanceSquared(location.clone().add(vector)) < mloc.distanceSquared(location.clone().add(vector.clone().multiply(-1)))) {
				Vector path = mloc.toVector().subtract(location.toVector());
				if (path.lengthSquared() > .001 && location.getWorld().rayTraceBlocks(location, path.clone().normalize(),
						path.length(), org.bukkit.FluidCollisionMode.NEVER, true) == null) iceBlast.remove();
			}
		}
	}

	public static void activate(final Player player) {
		final IceBlast ice = getAbility(player, IceBlast.class);
		if (ice == null || ice.isRemoved() || ice.player.getWorld() != ice.location.getWorld()
				|| !ice.bPlayer.canBendIgnoreCooldowns(ice)) return;
		if (ice.progressing) {
			final Location steerFrom = ice.lifting ? ice.firstDestination : ice.location;
			final Location aim = ice.aimLocation();
			if (aim == null || steerFrom == null || ice.isRemoved() || steerFrom.getWorld() != aim.getWorld()
					|| steerFrom.distanceSquared(aim) < .001) return;
			if (ice.lifting) ice.liftAim = aim;
			ice.destination = GeneralMethods.getPointOnLine(steerFrom, aim, ice.range);
			ice.settingUp = false;
		} else if (ice.prepared && !ice.bPlayer.isOnCooldown("IceBlast")) ice.throwIce();
	}

	private Location aimLocation() {
		return BlockSource.projectileAim(player, range, .9, this::hostile);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		prepared = false;
		progressing = false;
		lifting = false;
		// Hold the single-shot slot through cleanup and the cancellable cooldown event.
		final boolean guard = committed && STARTING.add(player.getUniqueId());
		try {
			super.remove();
			if (display != null) { display.remove(); display = null; }
			if (source != null) { WaterSourceVolume.releaseLayer(source); source = null; }
			if (committed) bPlayer.addCooldown(this);
		} finally {
			if (guard) STARTING.remove(player.getUniqueId());
		}
	}

	private boolean hostile(LivingEntity target) {
		if (isRemoved() || target == player || !target.isValid() || target.isDead() || target.isInvulnerable()
				|| target.getWorld() != location.getWorld() || target instanceof org.bukkit.entity.ArmorStand
				|| target.hasMetadata("BendingImmunity") || BendingBoardManager.isTeammate(player, target)
				|| GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
		return !(target instanceof Player other) || other.isOnline() && other.getWorld().getPVP() && player.canSee(other)
				&& other.getGameMode() != org.bukkit.GameMode.CREATIVE && other.getGameMode() != org.bukkit.GameMode.SPECTATOR
				&& !com.projectsevenhavens.command.Commands.invincible.contains(other.getName());
	}

	private boolean affect(final LivingEntity entity) {
		if (!DamageHandler.damageEntityConfirmed(entity, this.damage, this)) return false;
		if (!hostile(entity)) return true;
		if (entity instanceof Player recipient) {
			BendingPlayer victim = BendingPlayer.getBendingPlayer(recipient);
			if (victim != null && victim.canBeSlowed()) {
				final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, 70, 2);
				new TempPotionEffect(entity, effect);
				victim.slow(this.slowCooldown);
			}
		} else {
			final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, 70, 2);
			new TempPotionEffect(entity, effect);
		}
		AirAbility.breakBreathbendingHold(entity);

        location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 8, .25, .25, .25, 0);
        location.getWorld().spawnParticle(Particle.BLOCK, location, 8, .25, .25, .25, 0,
                Material.BLUE_ICE.createBlockData());
		return true;
    }
	public static void slotChanged(Player player, int slot) {
		IceBlast cast = getAbility(player, IceBlast.class);
		if (cast != null && cast.prepared && slot != cast.preparedSlot) cast.remove();
	}

	public static void bindingChanged(Player player, int slot) {
		IceBlast cast = getAbility(player, IceBlast.class);
		if (cast != null && cast.prepared && slot == cast.preparedSlot + 1) cast.remove();
	}

	private boolean readySource() {
		return !isRemoved() && getRunningTicks() <= PREPARATION_TICKS && bPlayer.canIcebend()
				&& sourceBlock != null && sourceBlock.getWorld() == player.getWorld()
				&& player.getInventory().getHeldItemSlot() == preparedSlot
				&& getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& isLoaded(sourceBlock.getLocation()) && selection != null && selection.matches(sourceBlock)
				&& isSource(player, sourceBlock)
				&& (isIce(sourceBlock) || allowSnow && isSnow(sourceBlock))
				&& !GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation());
	}

	private void throwIce() {
		if (!prepared || launching || isRemoved()) return;
		launching = true;
		try {
			launchPrepared();
		} finally {
			launching = false;
		}
	}

	private void launchPrepared() {
		if (!readySource() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}

		this.destination = aimLocation();
		if (!readySource()) {
			remove();
			return;
		}
		if (this.destination == null || this.destination.getWorld() != this.sourceBlock.getWorld()) return;

		final Location sourceCenter = this.sourceBlock.getLocation().add(.5, .5, .5);
		final double liftLimit = Math.clamp(getConfig().getDouble("Abilities.Water.IceBlast.SelectRange", 16), 2, 128);
		final double rise = Math.clamp(this.destination.getY() - sourceCenter.getY() - 1, 2, liftLimit);
		this.firstDestination = sourceCenter.clone().add(0, rise, 0);
		if (this.destination.distanceSquared(this.firstDestination) < .001
				|| !this.canLiftThrough(sourceCenter.clone().add(0, .55, 0), this.firstDestination)
				|| !WaterSourceVolume.draw(this, sourceBlock, 2, () -> !isRemoved() && prepared
						&& com.projectsevenhavens.ability.util.Stamina.spend(this, false)) || isRemoved()) { remove(); return; }
		this.committed = true;
		this.liftAim = this.destination;
		this.destination = GeneralMethods.getPointOnLine(this.firstDestination, this.destination, this.range);
		this.progressing = true;
		this.lifting = true;
		this.settingUp = false;
		this.prepared = false;
		this.location = sourceCenter;
		showIce();
	}

	private static boolean isLoaded(final Location at) {
		final var world = at.getWorld();
		return world != null && Double.isFinite(at.getY()) && at.getBlockY() >= world.getMinHeight()
				&& at.getBlockY() < world.getMaxHeight() && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean canLiftThrough(final Location from, final Location to) {
		if (to == null || !isLoaded(from) || !isLoaded(to) || from.getWorld() != to.getWorld()
				|| from.getBlockX() != to.getBlockX() || from.getBlockZ() != to.getBlockZ()
				|| to.getY() < from.getY() || to.getY() - from.getY() > 128) return false;
		final Location cell = from.clone();
		for (int y = from.getBlockY(); y <= to.getBlockY(); y++) {
			cell.setY(y + .5);
			if (GeneralMethods.isRegionProtectedFromBuild(this, cell) || !cell.getBlock().isPassable()) return false;
		}
		final double height = to.getY() - from.getY();
		return height < .001 || from.getWorld().rayTraceBlocks(from, new Vector(0, 1, 0), height,
				org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private void progressLift() {
		if (this.firstDestination == null) { remove(); return; }
		final double remaining = this.firstDestination.getY() - this.location.getY();
		if (remaining <= .3) {
			if (location.distanceSquared(liftAim) < .001) { remove(); return; }
			destination = GeneralMethods.getPointOnLine(location, liftAim, range);
			this.lifting = false;
			location.getWorld().playSound(location, Sound.BLOCK_GLASS_BREAK, .55f, 1.4f);
			return;
		}
		final Location next = this.location.clone().add(0, Math.min(.8, remaining), 0);
		// The still-intact reusable source is the only solid cell the first upward step may leave.
		final Location from = selection.matchesIce(location.getBlock()) ? location.clone().add(0, .55, 0) : location;
		if (!canLiftThrough(from, next) || isRemoved()) { remove(); return; }
		this.location = next;
		moveIce();
		if (display == null && !isRemoved()) next.getWorld().spawnParticle(Particle.SNOWFLAKE, next, 4, .1, .1, .1, 0);
	}

	@Override
	public void progress() {
		if (isRemoved() || !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !player.getWorld().equals(location.getWorld())
				|| !isLoaded(location)) {
			this.remove();
			return;
		}

		if (prepared) {
			if (!readySource()) {
				remove();
			} else if (getRunningTicks() % 4 == 0) {
				playFocusWaterEffect(player, selection);
			}
			return;
		}

		if (this.lifting) {
			this.progressLift();
			return;
		}

		if (getCurrentTick() * 50L < this.time + this.interval) {
			return;
		}

		this.time = getCurrentTick() * 50L;
		if (this.progressing) {
			Vector direction = destination.toVector().subtract(location.toVector());
			if (direction.lengthSquared() < .001 || traveled >= range) { remove(); return; }
			double step = Math.min(WaterPace.ATTACK.scale(Math.clamp(getConfig().getDouble("Abilities.Water.IceBlast.Speed",1), .05, 4)), Math.min(range - traveled, direction.length()));
			direction.normalize();
			for (int i = 0, samples = (int)Math.ceil(step / .2); i < samples; i++) {
				Location next = location.clone().add(direction.clone().multiply(step / samples));
				if (!isLoaded(next) || !next.getWorld().getWorldBorder().isInside(next)
						|| GeneralMethods.isRegionProtectedFromBuild(this, next) || AirShield.blocksAttack(this, location, next)) {
					breakParticles(4); remove(); return;
				}
				var impact = location.getWorld().rayTraceBlocks(location, direction, step / samples, org.bukkit.FluidCollisionMode.NEVER, true);
				if (impact != null) {
					breakParticles(4);
					Block face = impact.getHitBlock();
					if (committed && face != null && face.getType().isSolid() && CastChecks.permitted(this, face.getLocation()))
						ExplosionDebris.burst(this, location, Material.BLUE_ICE);
					remove(); return;
				}
				if (reactAt(next, direction)) { remove(); return; }
				Location previous = location;
				location = next;
				for (Entity entity : ProjectileContact.between(this, previous, next, ProjectileContact.radius(collisionRadius, SHARD_RADIUS))) {
					if (!(entity instanceof LivingEntity living) || !hostile(living)) continue;
					Vector line = living.getEyeLocation().toVector().subtract(location.toVector());
					if (line.lengthSquared() > .001 && location.getWorld().rayTraceBlocks(location, line.clone().normalize(), line.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
					if (!affect(living)) {
						remove();
						return;
					}
					if (hostile(living)) {
						Vector push = direction.clone().multiply(getConfig().getDouble("Abilities.Water.IceBlast.Push", .1));
						GeneralMethods.trySetVelocity(this, living, push, (victim, applied) ->
								victim == living && hostile(living) && !living.hasMetadata("BendingMovementImmunity")
										&& Double.isFinite(applied.lengthSquared()) && isLoaded(living.getLocation().add(applied))
										&& !GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation().add(applied)));
					}
					remove(); return;
				}
			}
			traveled += step;
			moveIce();
			if (isRemoved()) return;
			location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 4, .1, .1, .1, 0);
			if (traveled >= range) remove();
		}
	}

	public void breakParticles(final int amount) {
		for (int x = 0; x < amount; x++) {
			this.location.getWorld().spawnParticle(Particle.ITEM, this.location, 2, Math.random(), Math.random(), Math.random(), 0, new ItemStack(Material.ICE), true);
			this.location.getWorld().spawnParticle(Particle.ITEM_SNOWBALL, this.location, 2, Math.random(), Math.random(), Math.random(), 0, null, true);
		}
		this.location.getWorld().playSound(this.location, Sound.BLOCK_GLASS_BREAK, 5, 1.3f);
	}

	@Override
	public String getName() {
		return "IceBlast";
	}

	@Override
	public Location getLocation() {
		if (this.location != null) {
			return this.location;
		} else if (this.sourceBlock != null) {
			return this.sourceBlock.getLocation();
		}
		return this.player != null ? this.player.getLocation() : null;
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
	public boolean isCollidable() {
		return this.progressing && !this.lifting;
	}

	@Override
	public double getCollisionRadius() {
		return this.collisionRadius;
	}

	public boolean isPrepared() {
		return this.prepared;
	}

	public void setPrepared(final boolean prepared) {
		this.prepared = prepared;
	}

	public boolean isSettingUp() {
		return this.settingUp;
	}

	public void setSettingUp(final boolean settingUp) {
		this.settingUp = settingUp;
	}

	public boolean isProgressing() {
		return this.progressing;
	}

	public void setProgressing(final boolean progressing) {
		this.progressing = progressing;
	}

	public byte getData() {
		return this.data;
	}

	public void setData(final byte data) {
		this.data = data;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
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

	public void setCollisionRadius(final double collisionRadius) {
		this.collisionRadius = collisionRadius;
	}

	public double getDeflectRange() {
		return this.deflectRange;
	}

	public void setDeflectRange(final double deflectRange) {
		this.deflectRange = deflectRange;
	}

	@Override
	public Block getSourceBlock() {
		return this.sourceBlock;
	}

	public void setSourceBlock(final Block sourceBlock) {
		this.sourceBlock = sourceBlock;
	}

	public Location getFirstDestination() {
		return this.firstDestination;
	}

	public void setFirstDestination(final Location firstDestination) {
		this.firstDestination = firstDestination;
	}

	public Location getDestination() {
		return this.destination;
	}

	public void setDestination(final Location destination) {
		this.destination = destination;
	}

	public TempBlock getSource() {
		return this.source;
	}

	public void setSource(final TempBlock source) {
		this.source = source;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}
	
	public long getSlowCooldown() {
		return this.slowCooldown;
	}

	public void setSlowCooldown(final long slowCooldown) {
		this.slowCooldown = slowCooldown;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return progressing && !lifting ? ElementalPart.ICE_SHOT : ElementalPart.NONE;
    }
}
