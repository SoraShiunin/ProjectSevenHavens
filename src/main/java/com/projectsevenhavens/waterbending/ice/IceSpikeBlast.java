package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.ProjectileContact;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;

import java.util.Random;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.ability.util.Stamina;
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
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.TempPotionEffect;
import com.projectsevenhavens.waterbending.util.WaterReturn;

public class IceSpikeBlast extends IceAbility {

	private boolean prepared;
	private boolean settingUp;
	private boolean progressing;
	private byte data;
	@Attribute("SlowPotency")
	private int slowPotency;
	@Attribute("Slow" + Attribute.DURATION) @DayNightFactor
	private int slowDuration;
	private long time;
	private final WaterPace.Cadence cadence = new WaterPace.Cadence();
	private long interval;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute("Slow" + Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long slowCooldown;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	private double collisionRadius;
	@Attribute("Deflect" + Attribute.RANGE) @DayNightFactor
	private double deflectRange;
	private boolean portableSource;
	private int preparedSlot;
	private WaterSourceVolume.Selection selected;
	private boolean paidForIntercept;
	private boolean launching;
	private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
    private Player portableOwner;
	private Block sourceBlock;
	private Location location;
	private Location firstDestination;
	private Location destination;
	private TempBlock source;
	private Material sourceType;

	public IceSpikeBlast(final Player player) {
        this(player, null);
    }

    private IceSpikeBlast(final Player player, Block portableOrigin) {
		super(player);

		if (bPlayer == null || !bPlayer.canBend(this) || !bPlayer.canIcebend()) return;

		this.data = 0;
		this.interval = getConfig().getLong("Abilities.Water.IceSpike.Blast.Interval");
		this.slowCooldown = getConfig().getLong("Abilities.Water.IceSpike.Blast.SlowCooldown");
		this.collisionRadius = getConfig().getDouble("Abilities.Water.IceSpike.Blast.CollisionRadius");
		this.deflectRange = getConfig().getDouble("Abilities.Water.IceSpike.Blast.DeflectRange");
		this.range = getConfig().getDouble("Abilities.Water.IceSpike.Blast.Range");
		this.damage = getConfig().getDouble("Abilities.Water.IceSpike.Blast.Damage");
		this.cooldown = getConfig().getLong("Abilities.Water.IceSpike.Blast.Cooldown");
		this.slowPotency = getConfig().getInt("Abilities.Water.IceSpike.Blast.SlowPotency");
		this.slowDuration = getConfig().getInt("Abilities.Water.IceSpike.Blast.SlowDuration");

		if (portableOrigin == null) paidForIntercept = intercept(player, true);
		if (bPlayer.isOnCooldown("IceSpikeBlast") || Stamina.exhausted(player)) return;

        boolean recovered = WaterSourceVolume.hasRecovered(this);
        if (portableOrigin != null || recovered) {
            if (portableOrigin == null) {
                Location eye = GeneralMethods.getBendingEye(player);
                Location at = eye.clone().add(eye.getDirection());
                if (at.getBlockY() < at.getWorld().getMinHeight() || at.getBlockY() >= at.getWorld().getMaxHeight()
                        || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
                portableOrigin = at.getBlock();
            }
            if (!portableOrigin.getType().isAir() || TempBlock.isTempBlock(portableOrigin)
                    || RegionProtection.isRegionProtected(this, portableOrigin.getLocation())
                    || !WaterSourceVolume.selectPortable(this)) return;
            portableSource = true;
            prepare(portableOrigin);
            return;
        }

		this.sourceBlock = WaterSourceVolume.followUp(this,
				BlockSource.recentWater(player, this.range, this.bPlayer.canPlantbend()), this.range, 3);
		if (this.sourceBlock == null) {
			this.sourceBlock = getIceSourceBlock(player, this.range);
		}

		if (this.sourceBlock == null) {
			if (!paidForIntercept) {
				WaterSourceVolume.explainPlantAccess(this, this.range);
				new IceSpikePillarField(player);
			}
		} else if (RegionProtection.isRegionProtected(this, this.sourceBlock.getLocation())
				|| WaterSourceVolume.isIceMaterial(sourceBlock.getType()) && !WaterSourceVolume.canSelect(this, sourceBlock, 3)) {
			return;
		} else {
			this.prepare(this.sourceBlock);
		}
	}

	private boolean affect(final LivingEntity entity) {
		if (!DamageHandler.damageEntityConfirmed(entity, this.damage, this)) return false;
		if (isRemoved() || !hostile(player, entity)) return true;
		if (entity instanceof Player recipient) {
			BendingPlayer victim = BendingPlayer.getBendingPlayer(recipient);
			if (victim != null && victim.canBeSlowed()) {
				final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, this.slowDuration, this.slowPotency);
				new TempPotionEffect(entity, effect);
				victim.slow(this.slowCooldown);
			}
		} else {
			final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, this.slowDuration, this.slowPotency);
			new TempPotionEffect(entity, effect);
		}
		AirAbility.breakBreathbendingHold(entity);
		return true;
	}

	private void prepare(final Block block) {
		for (final IceSpikeBlast iceSpike : getAbilities(this.player, IceSpikeBlast.class)) {
			if (iceSpike.prepared) {
				iceSpike.remove();
			}
		}

		this.sourceBlock = block;
		this.preparedSlot = player.getInventory().getHeldItemSlot();
		this.selected = WaterSourceVolume.Selection.capture(block);
		if (!isIce(block)) {
			this.sourceType = Material.ICE;
		} else {
			this.sourceType = block.getType();
		}
		this.location = this.sourceBlock.getLocation().add(.5, .5, .5);
		this.prepared = true;
		if (!STARTING.add(player.getUniqueId())) {
			WaterSourceVolume.releasePortable(this);
			return;
		}
		try {
			this.start(false);
		} finally {
			STARTING.remove(player.getUniqueId());
			if (!isStarted()) WaterSourceVolume.releasePortable(this);
		}
	}

	public static void slotChanged(Player owner, int slot) {
		for (IceSpikeBlast blast : getAbilities(owner, IceSpikeBlast.class)) {
			if (blast.prepared && blast.preparedSlot != slot) blast.remove();
		}
	}

	public static void bindingChanged(Player owner, int slot) {
		for (IceSpikeBlast blast : getAbilities(owner, IceSpikeBlast.class)) {
			if (blast.prepared && blast.preparedSlot + 1 == slot) blast.remove();
		}
	}

	private boolean readySource() {
		return !isRemoved() && selected != null && location != null && location.getWorld() == player.getWorld()
				&& player.getInventory().getHeldItemSlot() == preparedSlot && getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& selected.matches(sourceBlock) && !RegionProtection.isRegionProtected(this, sourceBlock.getLocation())
				&& player.getEyeLocation().distanceSquared(location) < range * range
				&& (portableSource ? WaterSourceVolume.available(this) : isSource(player, sourceBlock));
	}

	@Override
	public void progress() {
		if (this.location == null || this.location.getWorld() != player.getWorld() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		} else if (this.player.getEyeLocation().distanceSquared(this.location) >= this.range * this.range) {
			if (this.progressing) {
				this.remove();
				this.returnWater();
			} else {
				this.remove();
			}
			return;
		} else if (this.prepared && (!readySource() || getRunningTicks() > 1200)) {
			this.remove();
			return;
		}

		long now = getCurrentTick() * 50L;
		if (progressing ? !cadence.due(getCurrentTick(), interval, WaterPace.ATTACK) : now < this.time + this.interval) return;
		this.time = now;

		if (this.progressing) {
			Vector direction;
			if (this.location.getBlockY() == this.firstDestination.getBlockY()) {
				this.settingUp = false;
			}

			if (this.location.distanceSquared(this.destination) <= 4) {
				this.remove();
				this.returnWater();
				return;
			}

			if (this.settingUp) {
				direction = GeneralMethods.getDirection(this.location, this.firstDestination).normalize();
			} else {
				direction = GeneralMethods.getDirection(this.location, this.destination).normalize();
			}

            Location next = this.location.clone().add(direction);
            if (!BlockSource.loaded(next) || !next.getWorld().getWorldBorder().isInside(next)) {
                remove();
                returnWater();
                return;
            }
            final Block block = next.getBlock();
            if (GeneralMethods.isRegionProtectedFromBuild(this, next) || AirShield.blocksAttack(this, this.location, next)
                    || isRemoved() || !BlockSource.loaded(next)) {
                if (!isRemoved()) { remove(); returnWater(); }
                return;
            }
            TempBlock current = TempBlock.get(block);
            boolean returning = ownTrail(current);
            if (!returning && (!block.equals(sourceBlock) || source != null)
                    && !(settingUp && WaterSourceVolume.spentIce(this, block))
                    && (current != null || TempBlock.hasRecoveryRecord(block) || !block.isPassable()
                    || block.isLiquid() && !isWater(block))) {
                remove();
                returnWater();
                return;
            }
            if (!block.equals(sourceBlock) && reactAt(next, next.toVector().subtract(location.toVector()))) { remove(); return; }
            this.location = next;
            if (block.equals(sourceBlock)) {
                if (returning) current.setRevertTime(150);
                return;
            }
			for (final Entity entity : ProjectileContact.inBlock(this, block, collisionRadius)) {
				if (isRemoved()) return;
				if (entity instanceof LivingEntity living && hostile(this.player, living) && this.affect(living)) {
					this.progressing = false;
					this.returnWater();
					break;
				}
			}

			if (isRemoved()) return;
			if ((new Random()).nextInt(4) == 0) {
				playIcebendingSound(this.location);
			}

			if (!this.progressing) {
				this.remove();
				return;
			}

			this.sourceBlock = block;
			// A tight turn can revisit a still-exposed part of this very flight.
			if (returning && !ownTrail(current)) { remove(); return; }
			this.source = returning ? current : new TempBlock(this.sourceBlock, this.sourceType.createBlockData(), this);
			if (isRemoved() || !source.isExposed()) {
				WaterSourceVolume.releaseLayer(source);
				remove();
				return;
			}
			this.source.setRevertTime(150);
		} else if (this.prepared) {
			if (this.sourceBlock != null) {
				playFocusWaterEffect(player, selected);
			}
		}
	}

    private boolean hostile(Player source, LivingEntity target) {
        if (target == source || target.isDead() || !target.isValid() || target.hasMetadata("BendingImmunity")
                || target instanceof org.bukkit.entity.ArmorStand || target.getWorld() != source.getWorld()
                || RegionProtection.isRegionProtected(this, target.getLocation())) return false;
        if (!(target instanceof Player other)) return true;
        return source.getWorld().getPVP() && source.canSee(other)
                && other.getGameMode() != org.bukkit.GameMode.CREATIVE && other.getGameMode() != org.bukkit.GameMode.SPECTATOR
                && !BendingBoardManager.isTeammate(source, other)
                && !com.projectsevenhavens.command.Commands.invincible.contains(other.getName());
    }

	private boolean ownTrail(TempBlock layer) {
		return layer != null && layer.getAbility().orElse(null) == this && layer.isExposed()
				&& layer.getBlock().getType() == sourceType;
	}

	private boolean deflectable(Player other, boolean block) {
		boolean own = player.equals(other);
		if (!progressing || isRemoved() || block && own || other.getWorld() != location.getWorld()
				|| !BlockSource.loaded(location) || !own && !hostile(other, player)
				|| RegionProtection.isRegionProtected(other, location, getName())
				|| RegionProtection.isRegionProtected(this, location)) return false;
		Location eye = GeneralMethods.getBendingEye(other);
		Vector path = location.toVector().subtract(eye.toVector());
		if (path.lengthSquared() > range * range || path.dot(eye.getDirection()) <= 0
				|| path.clone().crossProduct(eye.getDirection()).length() >= deflectRange) return false;
		// Re-aim through this flight's exposed trail, stopping at real terrain or another shot.
		return BlockSource.clearAim(eye, path.clone().normalize(), path.length(), this::ownTrail);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
        WaterSourceVolume.releasePortable(this);
		super.remove();
		if (this.source != null) {
			WaterSourceVolume.releaseLayer(this.source);
		}
		this.progressing = false;
	}

	private void returnWater() {
        Player owner = portableOwner;
        if (owner == null || location == null || owner.getWorld() != location.getWorld()) return;
        WaterSourceVolume.recover(this, owner, () -> {
            if (portableOwner != owner || !owner.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
                    || RegionProtection.isRegionProtected(owner, location, this)) return false;
            portableOwner = null;
            return true;
        });
	}

	private void throwIce() {
		if (!prepared || launching) return;
		launching = true;
		try {
			launchPrepared();
		} finally {
			launching = false;
		}
	}

	private void launchPrepared() {
		if (!readySource() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}

		final Entity target = GeneralMethods.getTargetedEntity(this.player, this.range);
		if (!(target instanceof LivingEntity living)) {
			this.destination = GeneralMethods.getTargetedLocation(this.player, this.range, true, getTransparentMaterials());
		} else {
			this.destination = living.getLocation();
		}

		if (this.sourceBlock == null) {
			return;
		}
		this.location = this.sourceBlock.getLocation().add(.5, .5, .5);
		if (this.destination.distanceSquared(this.location) < 1) {
			return;
		}

		this.firstDestination = this.location.clone();
		if (this.destination.getY() - this.location.getY() > 2) {
			this.firstDestination.setY(this.destination.getY() - 1);
		} else {
			this.firstDestination.add(0, 2, 0);
		}

        if (firstDestination.distanceSquared(destination) < .001 || !BlockSource.loaded(firstDestination)) return;
        this.destination = GeneralMethods.getPointOnLine(this.firstDestination, this.destination, this.range);
        java.util.function.BooleanSupplier spend = () -> !isRemoved() && prepared
                && (paidForIntercept || Stamina.spend(this, false));
        boolean paid = portableSource
                ? sourceBlock.getType().isAir() && !TempBlock.isTempBlock(sourceBlock)
                    && !RegionProtection.isRegionProtected(this, sourceBlock.getLocation())
                    && WaterSourceVolume.usePortable(this, spend)
                : WaterSourceVolume.draw(this, sourceBlock, 3, spend);
        if (!paid) {
            remove();
            return;
        }
        if (isRemoved()) return;
        if (portableSource) portableOwner = player;
        this.progressing = true;
        this.settingUp = true;
        this.prepared = false;
    }
	public static void activate(final Player player) {
		final BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		if (profile == null) return;
		// A flight accepts the punch even if the aim misses. A prepared blast still gets the same input.
		final boolean flightInput = hasFlight(player);
		if (flightInput) intercept(player, false);
		for (final IceSpikeBlast ice : getAbilities(player, IceSpikeBlast.class)) {
			if (!ice.prepared) continue;
			if (!profile.isOnCooldown("IceSpikeBlast")) {
				ice.throwIce();
				if (ice.progressing) profile.addCooldown("IceSpikeBlast", ice.getCooldown());
			}
			return;
		}
		if (flightInput || intercept(player, false) || profile.isOnCooldown("IceSpikePillar")) return;
		// A launched blast has independent recovery from the single pillar.
		final IceSpikePillar spike = new IceSpikePillar(player);
		if (!spike.isStarted() && !spike.isRemoved() && !profile.isOnCooldown("IceSpikeBlast")) waterBottle(player);
	}

	private static boolean hasFlight(Player player) {
		return getAbilities(player, IceSpikeBlast.class).stream()
				.anyMatch(shot -> shot.progressing && !shot.isRemoved());
	}

	private static boolean intercept(Player player, boolean block) {
		BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
		var definition = getAbility("IceSpike");
		if (profile == null || definition == null || !profile.canBendIgnoreCooldowns(definition) || !profile.canIcebend()) return false;
		boolean paidForHostile = false;
		boolean intercepted = false;
		for (IceSpikeBlast shot : java.util.List.copyOf(getAbilities(IceSpikeBlast.class))) {
			if (!shot.deflectable(player, block)) continue;
			Location aim = block ? null : BlockSource.projectileBlockAim(player, shot.range, shot::ownTrail);
			if (!block && aim == null) continue;
			if (!block && (aim.distanceSquared(shot.location) < .001 || aim.getBlock().equals(shot.sourceBlock))) {
				aim = GeneralMethods.pointAhead(player, shot.range);
			}
			if (!block && aim.distanceSquared(shot.location) < .001) continue;
			// A controller pays once to take ownership. Steering an already paid shot is free.
			if (shot.getPlayer() != player && !paidForHostile) {
				if (!Stamina.spendCombo(player, "IceSpike")) return true;
				paidForHostile = true;
			}
			intercepted = true;
			if (shot.isRemoved() || !shot.progressing) continue;
			if (block) {
				shot.remove();
				shot.returnWater();
			} else {
				shot.destination = GeneralMethods.getPointOnLine(shot.location, aim, shot.range * 2);
				shot.settingUp = false;
				shot.setPlayer(player);
			}
		}
		return intercepted;
	}

    private static void waterBottle(final Player player) {
        if (!WaterReturn.hasPortableWater(player)) return;
        Location eye = GeneralMethods.getBendingEye(player);
        Location muzzle = eye.clone().add(eye.getDirection());
        if (!BlockSource.loaded(muzzle)) return;
        Block block = muzzle.getBlock();
        if (!block.getType().isAir() || !eye.getBlock().isPassable()
                || RegionProtection.isRegionProtected(player, block.getLocation(), "IceSpike")) return;
        var blast = new IceSpikeBlast(player, block);
        if (!blast.isStarted()) return;
        blast.throwIce();
        if (blast.progressing) {
            blast.bPlayer.addCooldown("IceSpikeBlast", blast.getCooldown());
        } else {
            blast.remove();
        }
    }
	@Override
	public String getName() {
		return "IceSpike";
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
		return this.progressing;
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

	public int getSlowPotency() {
		return this.slowPotency;
	}

	public void setSlowPotency(final int slowPotency) {
		this.slowPotency = slowPotency;
	}

	public int getSlowDuration() {
		return this.slowDuration;
	}

	public void setSlowDuration(final int slowDuration) {
		this.slowDuration = slowDuration;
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

	public long getSlowCooldown() {
		return this.slowCooldown;
	}

	public void setSlowCooldown(final long slowCooldown) {
		this.slowCooldown = slowCooldown;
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


    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return progressing ? ElementalPart.ICE_SHOT : ElementalPart.NONE;
    }
}
