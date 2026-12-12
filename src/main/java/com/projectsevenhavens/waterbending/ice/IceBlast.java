package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.Random;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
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
import com.projectsevenhavens.waterbending.util.WaterReturn;

public class IceBlast extends IceAbility {

	private boolean prepared;
	private int preparedSlot;
	private org.bukkit.block.data.BlockData selectedData;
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
	private Location destination;
	private boolean allowSnow;
	public TempBlock source;
	private org.bukkit.entity.BlockDisplay display;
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

		if (!this.bPlayer.canBend(this) || !this.bPlayer.canIcebend()) {
			return;
		}

		block(player);
		final Block sourceBlock = BlockSource.getWaterSourceBlock(player, getConfig().getDouble("Abilities.Water.IceBlast.SelectRange", 16), ClickType.SHIFT_DOWN, false, true, false, this.allowSnow, false);
		final IceBlast oldAbil = getAbility(player, IceBlast.class);
		if (oldAbil != null) {
			if (oldAbil.prepared && sourceBlock != null && !GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation())) {
				oldAbil.sourceBlock = sourceBlock;
				oldAbil.selectedData = sourceBlock.getBlockData();
				oldAbil.preparedSlot = player.getInventory().getHeldItemSlot();
				oldAbil.location = sourceBlock.getLocation();
			}
			return;
		}

		if (sourceBlock == null) {
			return;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation())) {
			return;
		} else {
			this.prepare(sourceBlock);
		}
	}

	private void prepare(final Block block) {
		for (final IceBlast iceBlast : getAbilities(this.player, IceBlast.class)) {
			if (iceBlast.prepared) {
				iceBlast.remove();
			}
		}

		this.sourceBlock = block;
		this.selectedData = block.getBlockData();
		this.preparedSlot = player.getInventory().getHeldItemSlot();
		this.location = this.sourceBlock.getLocation();
		this.prepared = true;

		if (getAbilities(this.player, IceBlast.class).isEmpty()) {
			this.start(false);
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
			} else if (GeneralMethods.isRegionProtectedFromBuild(iceBlast, iceBlast.location)) {
				continue;
			}

			final Location location = player.getEyeLocation();
			final Vector vector = location.getDirection();
			final Location mloc = iceBlast.location;

			if (mloc.distanceSquared(location) <= iceBlast.range * iceBlast.range && GeneralMethods.getDistanceFromLine(vector, location, iceBlast.location) < iceBlast.deflectRange && mloc.distanceSquared(location.clone().add(vector)) < mloc.distanceSquared(location.clone().add(vector.clone().multiply(-1)))) {
				iceBlast.remove();
			}
		}
	}

	public static void activate(final Player player) {
		final IceBlast ice = getAbility(player, IceBlast.class);
		if (ice == null) return;
		if (ice.progressing) {
			final Location steerFrom = ice.lifting ? ice.firstDestination : ice.location;
			ice.destination = steerFrom.clone().add(player.getEyeLocation().getDirection().multiply(ice.range));
			ice.settingUp = false;
		} else if (ice.prepared && !ice.bPlayer.isOnCooldown("IceBlast")) ice.throwIce();
	}

	@Override
	public void remove() {
		super.remove();
		if (display != null) { display.remove(); display = null; }
		if (source != null) { source.revertBlock(); source = null; }
		progressing = false;
		lifting = false;
	}

	private void returnWater() {
		new WaterReturn(this.player, this.sourceBlock);
	}

	private void affect(final LivingEntity entity) {
		DamageHandler.damageEntity(entity, this.damage, this);
		if (entity instanceof Player) {
			if (this.bPlayer.canBeSlowed()) {
				final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, 70, 2);
				new TempPotionEffect(entity, effect);
				this.bPlayer.slow(this.slowCooldown);
			}
		} else {
			final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, 70, 2);
			new TempPotionEffect(entity, effect);
		}
		AirAbility.breakBreathbendingHold(entity);

        location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 8, .25, .25, .25, 0);
        location.getWorld().spawnParticle(Particle.BLOCK, location, 8, .25, .25, .25, 0,
                Material.BLUE_ICE.createBlockData());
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
		return sourceBlock != null && sourceBlock.getWorld() == player.getWorld()
				&& player.getInventory().getHeldItemSlot() == preparedSlot
				&& getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& isLoaded(sourceBlock.getLocation()) && sourceBlock.getBlockData().equals(selectedData)
				&& (isIce(sourceBlock) || allowSnow && isSnow(sourceBlock))
				&& !GeneralMethods.isRegionProtectedFromBuild(this, sourceBlock.getLocation());
	}

	private void throwIce() {
		if (!this.prepared) return;
		if (!readySource() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}

		final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range, new ArrayList<Entity>());
		if (!(target instanceof LivingEntity living)) {
			this.destination = GeneralMethods.getTargetedLocation(this.player, this.range, getTransparentMaterials());
		} else {
			this.destination = living.getEyeLocation();
		}

		this.location = this.sourceBlock.getLocation();
		if (this.destination.distanceSquared(this.location) < 1) {
			return;
		}

		final Location start = this.location.clone().add(.5, 1.05, .5);
		final Location sourceCenter = this.location.clone().add(.5, .5, .5);
		final double liftLimit = Math.clamp(getConfig().getDouble("Abilities.Water.IceBlast.SelectRange", 16), 2, 128);
		final double rise = Math.clamp(this.destination.getY() - sourceCenter.getY() - 1, 2, liftLimit);
		this.firstDestination = sourceCenter.add(0, rise, 0);
		if (this.destination.distanceSquared(this.firstDestination) < .001
				|| GeneralMethods.isRegionProtectedFromBuild(this, this.location) || !this.canLiftThrough(start, this.firstDestination)
				|| !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
		this.destination = GeneralMethods.getPointOnLine(this.firstDestination, this.destination, this.range);
		this.progressing = true;
		this.lifting = true;
		this.settingUp = false;
		this.prepared = false;
		bPlayer.addCooldown(this);
		this.location = start;
		if (org.bukkit.entity.EntityType.fromName("block_display") != null && getConfig().getBoolean("Abilities.Water.IceBlast.BlockDisplays", true)) {
			display = location.getWorld().spawn(location.clone().subtract(.325,.325,.325), org.bukkit.entity.BlockDisplay.class);
			display.setPersistent(false);
			display.setBlock(Material.BLUE_ICE.createBlockData());
			var transform = display.getTransformation();
			transform.getScale().set(.65F);
			display.setTransformation(transform);
		}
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
		final Location next = this.location.clone().add(0, Math.min(.8, remaining), 0);
		if (!this.canLiftThrough(this.location, next)) { remove(); return; }
		this.location = next;
		if (this.display != null) this.display.teleport(next.clone().subtract(.325, .325, .325));
		else next.getWorld().spawnParticle(Particle.SNOWFLAKE, next, 4, .1, .1, .1, 0);
		if (remaining <= .8) {
			this.lifting = false;
			next.getWorld().playSound(next, Sound.BLOCK_GLASS_BREAK, .55f, 1.4f);
		}
	}

	@Override
	public void progress() {
		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this) || !player.getWorld().equals(location.getWorld())) {
			this.remove();
			return;
		}

		if (this.player.getEyeLocation().distanceSquared(this.location) >= this.range * this.range) {
			if (this.progressing) {
				this.breakParticles(20);
				this.remove();
				
			} else {
				this.breakParticles(20);
				this.remove();
			}
			return;
		}

		if (this.prepared && !readySource()) {
			this.remove();
			return;
		}

		if (this.lifting) {
			this.progressLift();
			return;
		}

		if (System.currentTimeMillis() < this.time + this.interval) {
			return;
		}

		this.time = System.currentTimeMillis();
		if (this.progressing) {
			Vector direction = destination.toVector().subtract(location.toVector());
			if (direction.lengthSquared() < .001 || traveled >= range) { remove(); return; }
			double step = Math.min(Math.clamp(getConfig().getDouble("Abilities.Water.IceBlast.Speed",1), .05, 4), Math.min(range - traveled, direction.length()));
			direction.normalize();
			for (int i = 0, samples = (int)Math.ceil(step / .2); i < samples; i++) {
				Location next = location.clone().add(direction.clone().multiply(step / samples));
				if (GeneralMethods.isRegionProtectedFromBuild(this, next)
						|| location.getWorld().rayTraceBlocks(location, direction, step / samples, org.bukkit.FluidCollisionMode.NEVER, true) != null) {
					breakParticles(4); remove(); return;
				}
				location = next;
				for (Entity entity : GeneralMethods.getEntitiesAroundPoint(location, collisionRadius)) {
					if (!(entity instanceof LivingEntity living) || living == player || living.isDead()
                            || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())) continue;
                    if (living instanceof Player recipient) {
                        if (!recipient.getWorld().getPVP() || BendingBoardManager.isTeammate(player, recipient)
                                || com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName())) continue;
                    }
					Vector line = living.getEyeLocation().toVector().subtract(location.toVector());
					if (line.lengthSquared() > .001 && location.getWorld().rayTraceBlocks(location, line.clone().normalize(), line.length(), org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
					affect(living);
					GeneralMethods.setVelocity(this, living, direction.clone().multiply(getConfig().getDouble("Abilities.Water.IceBlast.Push", .1)));
					remove(); return;
				}
			}
			traveled += step;
			if (display != null) display.teleport(location.clone().subtract(.325,.325,.325));
			location.getWorld().spawnParticle(Particle.SNOWFLAKE, location, 4, .1, .1, .1, 0);
		} else if (this.prepared) {
			playFocusWaterEffect(this.sourceBlock);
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

}
