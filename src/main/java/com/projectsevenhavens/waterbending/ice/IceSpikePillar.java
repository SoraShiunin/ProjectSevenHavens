package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempPotionEffect;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;

public class IceSpikePillar extends IceAbility {

	/** The list of blocks IceSpike uses */
	private final Map<Block, TempBlock> ice_blocks = new HashMap<Block, TempBlock>();

	@Attribute(Attribute.HEIGHT) @DayNightFactor
	private int height;
	private int progress;
	@Attribute("SlowPotency")
	private int slowPower;
	@Attribute("Slow" + Attribute.DURATION)
	private int slowDuration;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private long time;
	private long removeTimestamp;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	private long interval;
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();
	@Attribute("Slow" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long slowCooldown;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	private Block source_block; // The block clicked on.
	private Block base_block; // The block at the bottom of the pillar.
	private Location origin;
	private Location location;
	@Attribute(Attribute.KNOCKUP)
	private double thrownForce;
	private Vector direction;
	private ArrayList<LivingEntity> damaged;
	private int obstructedSteps;
	private boolean retracting;
	private boolean armed;
	private Location rippleStart;
	private Selection footing;
	protected boolean inField = false; // If it's part of a field or not.

	public IceSpikePillar(final Player player) {
		super(player);
		this.setFields();

		if (this.bPlayer == null || getAbilities(IceSpikePillar.class).size() >= 128 || !this.bPlayer.canBendIgnoreCooldowns(this)
				|| this.bPlayer.isOnCooldown("IceSpikePillar")) return;

		this.recalculateAttributes();
		if (this.height <= 0 || !Double.isFinite(this.range) || this.range <= 0) return;

		final Location eye = GeneralMethods.getBendingEye(player);
		final Vector look = eye.getDirection().normalize();
		final double reach = Math.min(this.range, 64);
		LivingEntity closest = this.aimedVictim(eye, look, reach);
		Block base = closest == null ? null : closest.getLocation().getBlock().getRelative(BlockFace.DOWN);
		if (!this.canInstantiate(base)) {
			double loadedReach = loadedReach(eye, look, reach);
			if (loadedReach <= 0) return;
			var hit = eye.getWorld().rayTraceBlocks(eye, look, loadedReach, FluidCollisionMode.ALWAYS, false);
			base = hit == null ? null : hit.getHitBlock();
			if (!this.canInstantiate(base)) return;
		}
		this.source_block = base;
		this.origin = base.getLocation();
		this.location = this.origin.clone();
		arm(null);
		if (armed) this.bPlayer.addCooldown("IceSpikePillar", this.cooldown);
	}

	private LivingEntity aimedVictim(final Location eye, final Vector look, final double reach) {
		LivingEntity closest = null;
		double best = reach * reach;
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, eye, reach)) {
			if (!(entity instanceof LivingEntity target) || !canAimAt(target)) continue;
			var body = target.getBoundingBox();
			var center = body.getCenter().toLocation(target.getWorld());
			Vector delta = center.toVector().subtract(eye.toVector());
			double along = delta.dot(look);
			double squared = delta.lengthSquared();
			double width = Math.max(.8, body.getWidthX() / 2);
			if (along <= 0 || along > reach || squared > best
					|| delta.clone().subtract(look.clone().multiply(along)).lengthSquared() > width * width
					|| !loaded(center) || RegionProtection.isRegionProtected(this, center)) continue;
			double distance = Math.sqrt(squared);
			Vector direction = delta.multiply(1 / distance);
			if (loadedReach(eye, direction, distance) < distance
					|| eye.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, true) != null) continue;
			closest = target;
			best = squared;
		}
		return closest;
	}

	private boolean canAimAt(final LivingEntity target) {
		if (target.equals(this.player) || target instanceof org.bukkit.entity.ArmorStand || !target.isValid() || target.isDead() || target.getWorld() != this.player.getWorld()
				|| target.hasMetadata("BendingImmunity") || !loaded(target.getLocation())
				|| RegionProtection.isRegionProtected(this, target.getLocation())) return false;
		if (target instanceof Player other && (!this.player.getWorld().getPVP()
				|| other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR
				|| Commands.invincible.contains(other.getName()))) return false;
		return !BendingBoardManager.isTeammate(this.player, target);
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private static double loadedReach(final Location from, final Vector direction, final double reach) {
		if (!loaded(from)) return 0;
		double last = 0;
		for (double at = Math.min(reach, .25); at > 0; at = Math.min(reach, at + .25)) {
			if (!loaded(from.clone().add(direction.clone().multiply(at)))) break;
			last = at;
			if (at >= reach) break;
		}
		return last;
	}


	public IceSpikePillar(final Player player, final Location origin, final int damage, final double throwing, final long aoecooldown) {
		this(player, origin, damage, throwing, aoecooldown, null);
	}

	IceSpikePillar(IceSpikePillarField field, Location origin, double damage, double throwing, long cooldown) {
		this(field.getPlayer(), origin, damage, throwing, cooldown, field);
	}

	private IceSpikePillar(Player player, Location origin, double damage, double throwing, long aoecooldown, IceSpikePillarField field) {
		super(player);
		if (bPlayer == null || origin == null || !loaded(origin) || getAbilities(IceSpikePillar.class).size() >= 128) return;
		this.inField = field != null;
		this.setFields();

		this.cooldown = aoecooldown;
		this.player = player;
		this.origin = origin;
		this.damage = damage;
		this.thrownForce = throwing;
		this.location = origin.clone();
		this.source_block = this.location.getBlock();

		if (!this.canInstantiate(this.source_block)) return;
		arm(field);
	}

	private void arm(IceSpikePillarField field) {
		Selection selected = Selection.capture(source_block);
		start(false);
		if (!isStarted() || isRemoved()) return;
		// A cancellable start can change the column or replace even an identical-looking layer.
		if (getAbilities(IceSpikePillar.class).size() > 128 || !canInstantiate(source_block)
				|| !selected.matches(source_block) || isRemoved()) {
			remove();
			return;
		}
		boolean paid = WaterSourceVolume.draw(this, source_block, 1, () -> field == null
				? !isRemoved() && selected.matches(source_block) && Stamina.spend(this, false)
				: field.commitPillar(this, selected));
		if (!paid || isRemoved() || !selected.source().equals(source_block) || !TempBlock.loaded(source_block)) {
			remove();
			return;
		}
		// A spent layer exposes its old terrain. The ripple may rise only over that exact footing.
		footing = Selection.capture(source_block);
		if (field == null) ChatUtil.castStarted(this);
		rippleStart = player.getLocation().add(0, .1, 0);
		this.armed = true;
		this.time = getCurrentTick() * 50L - this.interval;
	}

	private void setFields() {
		this.direction = new Vector(0, 1, 0);
		this.speed = getConfig().getDouble("Abilities.Water.IceSpike.Speed");
		this.slowCooldown = getConfig().getLong("Abilities.Water.IceSpike.SlowCooldown");
		this.slowPower = getConfig().getInt("Abilities.Water.IceSpike.SlowPower",
				getConfig().getInt("Abilities.Water.IceSpike.SlowPotency"));
		this.slowDuration = getConfig().getInt("Abilities.Water.IceSpike.SlowDuration");
		this.damage = getConfig().getDouble("Abilities.Water.IceSpike.Damage");
		this.range = getConfig().getDouble("Abilities.Water.IceSpike.Range");
		this.cooldown = getConfig().getLong("Abilities.Water.IceSpike.Cooldown");
		this.height = getConfig().getInt("Abilities.Water.IceSpike.Height");
		this.thrownForce = getConfig().getDouble("Abilities.Water.IceSpike.Push");
		this.damaged = new ArrayList<>();

		this.interval = Math.max(1L, Math.round(20.0 / Math.max(1, this.speed))) * 50;
	}

	/**
	 * Reverts the block if it's part of IceSpike
	 *
	 * @param block The Block
	 * @return If the block was removed or not
	 */
	public static boolean revertBlock(final Block block) {
		for (final IceSpikePillar iceSpike : getAbilities(IceSpikePillar.class)) {
			if (iceSpike.ice_blocks.containsKey(block)) {
				WaterSourceVolume.releaseLayer(iceSpike.ice_blocks.remove(block));
				return true;
			}
		}
		return false;
	}

	private boolean canInstantiate(final Block base) {
		return base != null && loaded(base.getLocation()) && this.isIcebendable(base.getType())
				&& base.getType() != Material.POWDER_SNOW_CAULDRON && WaterAbility.isSource(player, base)
				&& clearColumn(base);
	}

	private boolean clearColumn(final Block base) {
		if (base == null || this.height <= 0 || base.getWorld() != this.player.getWorld()
				|| !loaded(base.getLocation()) || RegionProtection.isRegionProtected(this, base.getLocation())
				|| base.getState() instanceof TileState) return false;

		final Location eye = this.player.getEyeLocation();
		if (base.getX() == eye.getBlockX() && base.getZ() == eye.getBlockZ()) return false;
		for (int i = 1; i <= this.height; i++) {
			if (!this.canPlacePillarCell(base.getRelative(BlockFace.UP, i))) return false;
		}
		return true;
	}

	private boolean canPlacePillarCell(final Block cell) {
		final Location at = cell.getLocation();
		return cell.getWorld() == this.player.getWorld() && loaded(at)
				&& !RegionProtection.isRegionProtected(this, at) && cell.getType().isAir() && !TempBlock.isTempBlock(cell);
	}


	@Override
	public boolean consumesSustainedStamina() { return !inField; }

	@Override
	public void progress() {
		if (!armed || isRemoved()) return;
		if (origin == null || player.getWorld() != origin.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}
		if (rippleStart != null) {
			Location base = origin.clone().add(.5, 1.05, .5);
			double reach = EffectTravel.reach(getRunningTicks(), WaterPace.ATTACK.scale(1.25), 128);
			if (reach == 0) return;
			if (base.getWorld() != rippleStart.getWorld() || base.distanceSquared(rippleStart) > 128*128) { remove(); return; }
			Location front = EffectTravel.tip(rippleStart, base, reach);
			if (!loaded(front) || RegionProtection.isRegionProtected(this, front) || isRemoved()) { remove(); return; }
			front.getWorld().spawnParticle(org.bukkit.Particle.SNOWFLAKE, front, 2, .08, .05, .08, .002);
			if (front.distanceSquared(base) > .000001) return;
			if (!bPlayer.canIcebend() || !clearColumn(source_block) || !footing.matches(source_block)) { remove(); return; }
			rippleStart = null;
			footing = null;
		}
		long now = getCurrentTick() * 50L;
		if (!cadence.due(getCurrentTick(), interval, WaterPace.ATTACK)) return;
		time = now;
		if (!retracting && progress < height) {
			risePillar();
			removeTimestamp = now;
		} else if (!retracting) {
			// Pause for one step at full height, then sink one layer each step.
			retracting = true;
		} else if (now - removeTimestamp >= duration && !sinkPillar()) {
			remove();
		}
	}

	/**
	 * Makes the pillar rise by 1 block.
	 *
	 * @return If the block was placed successfully.
	 */
	private boolean risePillar() {
		final Block affectedBlock = this.location.clone().add(this.direction).getBlock();

		if (!this.canPlacePillarCell(affectedBlock)) {
			retracting = true;
			return false;
		}

		Location base = affectedBlock.getLocation();
		if (reactAt(base.clone().add(.5, .5, .5))) return false;
		for (Entity en : ProjectileContact.inBlock(this, affectedBlock, .5)) {
			if (isRemoved()) return false;
			if (en instanceof LivingEntity living && !damaged.contains(living) && canAimAt(living)) affect(living);
		}

        Location center = affectedBlock.getLocation().add(.5, .5, .5);
        if (!center.getWorld().getNearbyEntities(center, .5, .5, .5,
                entity -> entity instanceof LivingEntity).isEmpty()) {
            if (++obstructedSteps >= 20) retracting = true;
            return false;
        }
        obstructedSteps = 0;
        if (isRemoved() || !this.canPlacePillarCell(affectedBlock)) return false;
        final TempBlock b = new TempBlock(affectedBlock, Material.ICE.createBlockData(), this).setCanSuffocate(false)
            .surface(ElementalPart.ICE, null);
		if (isRemoved() || !b.isExposed()) {
			WaterSourceVolume.releaseLayer(b);
			retracting = true;
			return false;
		}
		this.progress++;
		this.location.add(this.direction);
		this.ice_blocks.put(affectedBlock, b);

		if (!this.inField || new Random().nextInt((int) ((this.height + 1) * 1.5)) == 0) {
			playIcebendingSound(this.source_block.getLocation());
		}

		return true;
	}

	private void affect(final LivingEntity entity) {
		if (!DamageHandler.damageEntityConfirmed(entity, this.damage, this)) return;
		this.damaged.add(entity);
		if (isRemoved() || !canAimAt(entity)) return;
		GeneralMethods.setVelocity(this, entity, new Vector(0, this.thrownForce, 0));
		if (isRemoved() || !canAimAt(entity)) return;

		if (entity instanceof Player recipient) {
			BendingPlayer victim = BendingPlayer.getBendingPlayer(recipient);
			if (victim != null && victim.canBeSlowed()) {
				final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, this.slowDuration, this.slowPower);
				new TempPotionEffect(entity, effect);
				victim.slow(this.slowCooldown);
			}
		} else {
			final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, this.slowDuration, this.slowPower);
			new TempPotionEffect(entity, effect);
		}
		AirAbility.breakBreathbendingHold(entity);
	}

	/**
	 * The reverse of risePillar(). Makes the pillar sink
	 *
	 * @return If the move should continue progressing.
	 */
    public boolean sinkPillar() {
        if (progress <= 0) return false;
        TempBlock layer = ice_blocks.remove(location.getBlock());
        WaterSourceVolume.releaseLayer(layer);
        location.subtract(direction);
        return --progress > 0;
    }
	@Override
	public void remove() {
		if (isRemoved()) return;
		armed = false;
		super.remove();
		for (TempBlock layer : new ArrayList<>(ice_blocks.values())) WaterSourceVolume.releaseLayer(layer);
		ice_blocks.clear();
	}

	@Override
	public String getName() {
		return "IceSpike";
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public int getHeight() {
		return this.height;
	}

	public void setHeight(final int height) {
		this.height = height;
	}

	public int getProgress() {
		return this.progress;
	}

	public void setProgress(final int progress) {
		this.progress = progress;
	}

	public int getSlowPower() {
		return this.slowPower;
	}

	public void setSlowPower(final int slowPower) {
		this.slowPower = slowPower;
	}

	public int getSlowDuration() {
		return this.slowDuration;
	}

	public void setSlowDuration(final int slowDuration) {
		this.slowDuration = slowDuration;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public long getTime() {
		return this.time;
	}

	public void setTime(final long time) {
		this.time = time;
	}

	public long getRemoveTimestamp() {
		return this.removeTimestamp;
	}

	public void setRemoveTimestamp(final long removeTimestamp) {
		this.removeTimestamp = removeTimestamp;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	public long getSlowCooldown() {
		return this.slowCooldown;
	}

	public void setSlowCooldown(final long slowCooldown) {
		this.slowCooldown = slowCooldown;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public Block getBlock() {
		return this.source_block;
	}

	public void setBlock(final Block block) {
		this.source_block = block;
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

	public void setLocation(final Location location) {
		this.location = location;
	}

	public double getThrownForce() {
		return this.thrownForce;
	}

	public void setThrownForce(final double thrownForce) {
		this.thrownForce = thrownForce;
	}

	public Vector getDirection() {
		return this.direction;
	}

	public void setDirection(final Vector direction) {
		this.direction = direction;
	}

	public Map<Block, TempBlock> getIceBlocks() {
		return this.ice_blocks;
	}

	public Block getBaseBlock() {
		return this.base_block;
	}


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FROST;
    }
}
