package com.projectsevenhavens.waterbending.healing;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.HealingAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.LightManager;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.Location;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;

public class HealingWaters extends HealingAbility {

	// Configurable Variables.
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private long interval;
	@Attribute(Attribute.CHARGE_DURATION) @DayNightFactor(invert = true)
	private long chargeTime;
	@Attribute("PotionPotency")
	private int potionPotency;
	@Attribute(Attribute.DURATION) @DayNightFactor(invert = true)
	private long duration;
	private boolean enableParticles;
	private boolean dynamicLighting;
	private int brightness;
	private long keepAlive;

	// Instance related and predefined variables.
	private Player player;
	private LivingEntity target;
	private Location origin;
	private Location location;
	private long lastHealTick;
	private long channelStartTick;
	private boolean closing;
	private Block supply;
	private Location gatheredWater;
	private int startingSlot;
	private WaterSourceVolume.Selection selectedSupply;
	private boolean recovered;
	private int pstage;
	private int tstage1;
	private int tstage2;
	private boolean healing = false;
	private boolean healingSelf = false;
	public boolean charged = false;
	private boolean bottle = false;
	private boolean hasReached = false;
	private String hex;

	public HealingWaters(final Player player) {
		super(player);

		if (this.bPlayer == null || hasAbility(player, HealingWaters.class)) return;
		if (!this.bPlayer.canBend(this)) {
			this.remove();
			return;
		}

		this.setFields();
		this.player = player;
		this.origin = player.getLocation().clone().add(player.getLocation().getDirection()).add(0, 1.5, 0);
		this.location = this.origin.clone();
		this.pstage = 0;
		this.tstage1 = 0;
		this.tstage2 = 18;

		this.startingSlot = player.getInventory().getHeldItemSlot();
		this.recovered = WaterSourceVolume.hasRecovered(this);
		this.supply = recovered ? null : locateSupply();
		if (supply != null) {
			selectedSupply = WaterSourceVolume.Selection.capture(supply);
			gatheredWater = supply.getLocation().add(.5, 1.1, .5);
		} else if (!WaterSourceVolume.selectPortable(this)) {
			WaterSourceVolume.shortDraw(this, null);
			return;
		}
		this.start(false);
	}

	public void setFields() {

		this.cooldown = getConfig().getLong("Abilities.Water.HealingWaters.Cooldown");
		this.range = getConfig().getDouble("Abilities.Water.HealingWaters.Range");
		this.range = Double.isFinite(range) ? Math.clamp(range, 0, 16) : 0;
		this.interval = getConfig().getLong("Abilities.Water.HealingWaters.Interval");
		this.chargeTime = getConfig().getLong("Abilities.Water.HealingWaters.ChargeTime");
		this.potionPotency = getConfig().getInt("Abilities.Water.HealingWaters.PotionPotency");
		this.duration = getConfig().getLong("Abilities.Water.HealingWaters.Duration");
		this.enableParticles = getConfig().getBoolean("Abilities.Water.HealingWaters.EnableParticles");
		this.dynamicLighting = getConfig().getBoolean("Abilities.Water.HealingWaters.DynamicLight.Enabled");
		this.brightness = getConfig().getInt("Abilities.Water.HealingWaters.DynamicLight.Brightness");
		this.keepAlive = getConfig().getLong("Abilities.Water.HealingWaters.DynamicLight.KeepAlive");
		this.hex = "00ffff";
	}

	@Override
	public void progress() {

		if (!this.origin.getWorld().equals(this.player.getWorld())) {
			this.finish(this.charged);
			return;
		}
		if (!getName().equalsIgnoreCase(bPlayer.getAbilities().get(startingSlot + 1))
				|| (!charged && player.getInventory().getHeldItemSlot() != startingSlot)
				|| !(charged ? bPlayer.canBendIgnoreBindsCooldowns(this) : bPlayer.canBend(this))) {
			this.remove();
			return;
		}

		final long tick = this.getRunningTicks();
		if (this.charged && this.duration > 0
				&& tick - this.channelStartTick >= Math.max(1L, this.intervalTicks(this.duration))) {
			this.finish(true);
			return;
		}

		if (!this.player.isSneaking()) {
			this.finish(true);
			return;
		}

        if (!charged && (supply != null ? !validSupply(supply) || !selectedSupply.matches(supply)
                : !WaterSourceVolume.available(this))) {
            remove();
            return;
        }
        boolean gathered = charged || supply == null || gatherWater();
        if (isRemoved()) return;
		if (target != null && !eligible(target)) { releaseRecipient(); target = null; hasReached = false; }

		// If ability is is charged, set charged = true. If not, play charging particles.
		if (gathered && tick >= this.intervalTicks(this.chargeTime)) {
			if (!this.charged) {
				boolean paid = supply != null
						? WaterSourceVolume.draw(this, supply, 2, this::pay)
						: WaterSourceVolume.usePortable(this, this::pay);
				if (!paid || closing || isRemoved()) { remove(); return; }
				bottle = supply == null;
				this.charged = true;
				com.projectsevenhavens.util.ChatUtil.castStarted(this);
				this.channelStartTick = tick;
				this.lastHealTick = tick - this.intervalTicks(this.interval);
			}
		} else {
			GeneralMethods.displayColoredParticle(this.hex, this.origin);
			emitLight(this.origin);
		}

		// If the ability is charged, try healing.
		if (this.charged) {

			if (this.target != null) {
				this.displayHealingWater(this.target);
			} else {
				this.displayHealingWater(this.player);
			}

			if (tick - this.lastHealTick >= this.intervalTicks(this.interval)) {
				this.lastHealTick = tick;
				this.heal(this.player);
				if (this.closing || this.isRemoved()) return;
			}

			// Display healing particles.
			if (this.enableParticles) {
				if (this.target == null) {
					this.displayHealingParticlesSelf();
				} else {
					this.displayHealingParticlesOther();
				}
			}
		}
	}

	private long intervalTicks(final long millis) {
		return Math.max(0L, Math.round(millis / 50.0));
	}

	private boolean pay() {
		return !closing && !isRemoved() && com.projectsevenhavens.ability.util.Stamina.spend(this, false);
	}

	@Override public boolean consumesSustainedStamina() { return charged; }

	public static void slotChanged(Player player, int newSlot) {
		HealingWaters channel = getAbility(player, HealingWaters.class);
		if (channel != null && !channel.charged && newSlot != channel.startingSlot) channel.remove();
	}

	public static void bindingChanged(Player player, int editedSlot) {
		HealingWaters channel = getAbility(player, HealingWaters.class);
		if (channel != null && channel.startingSlot + 1 == editedSlot) channel.finish(channel.charged);
	}

	public void click() {
		if (this.closing || this.isRemoved() || !player.isSneaking()) return;
		Location eye = player.getEyeLocation();
		LivingEntity selected = null;
		double nearest = range * range;
		for (Entity entity : player.getNearbyEntities(range, range, range)) {
			if (!(entity instanceof LivingEntity candidate) || !eligible(candidate)) continue;
			Vector delta = candidate.getLocation().add(0, candidate.getHeight() / 2, 0).toVector().subtract(eye.toVector());
			double distance = delta.lengthSquared();
			if (distance < nearest && distance > .0001 && delta.normalize().dot(eye.getDirection()) >= .9) {
				selected = candidate;
				nearest = distance;
			}
		}
		if (target != selected) { releaseRecipient(); hasReached = false; }
		target = selected;
	}

    private boolean gatherWater() {
        Location eye = player.getEyeLocation();
        Location end = eye.clone().add(eye.getDirection().multiply(.8));
        Vector offset = end.toVector().subtract(gatheredWater.toVector());
        if (offset.lengthSquared() <= .16) return true;
        double step = Math.min(.55, offset.length());
        Vector direction = offset.normalize();
        Location next = gatheredWater.clone().add(direction.clone().multiply(step));
        if (!BlockSource.loaded(next) || !BlockSource.loaded(gatheredWater) || RegionProtection.isRegionProtected(this, next)
                || gatheredWater.getWorld().rayTraceBlocks(gatheredWater, direction, step,
                    org.bukkit.FluidCollisionMode.NEVER, true) != null) {
            remove();
            return false;
        }
        gatheredWater = next;
        GeneralMethods.displayColoredParticle(hex, gatheredWater);
        return gatheredWater.distanceSquared(end) <= .16;
    }
	private boolean eligible(LivingEntity candidate) {
		if (candidate == player || !candidate.isValid() || candidate.isDead() || candidate instanceof org.bukkit.entity.ArmorStand
				|| player.getWorld() != candidate.getWorld() || RegionProtection.isRegionProtected(this, candidate.getLocation())
				|| candidate instanceof Player other && (!other.isOnline() || !player.canSee(other)
				|| other.getGameMode() == org.bukkit.GameMode.SPECTATOR)) return false;
		Location center = candidate.getBoundingBox().getCenter().toLocation(candidate.getWorld());
		Location eye = player.getEyeLocation();
		return eye.distanceSquared(center) <= range * range && clearPath(eye, center);
	}

	private boolean clearPath(Location from, Location to) {
		if (!BlockSource.loaded(from) || from.getWorld() != player.getWorld() || from.getWorld() != to.getWorld()) return false;
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		if (!Double.isFinite(distance) || distance > 20) return false;
		int samples = Math.max(1, (int) Math.ceil(distance * 5));
		for (int i = 0; i <= samples; ++i) {
			Location point = from.clone().add(delta.clone().multiply(i / (double) samples));
			if (!BlockSource.loaded(point) || RegionProtection.isRegionProtected(this, point)) return false;
		}
		return distance < .001 || from.getWorld().rayTraceBlocks(from, delta.normalize(), distance,
				org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private boolean validSupply(Block block) {
		if (!isSource(player, block) || RegionProtection.isRegionProtected(this, block.getLocation())) return false;
		var feet = player.getLocation();
		int x = feet.getBlockX() - block.getX(), y = feet.getBlockY() - block.getY(), z = feet.getBlockZ() - block.getZ();
		return Math.abs((long) x) <= 5 && Math.abs(y) <= 5 && Math.abs((long) z) <= 5 && x*x + y*y + z*z <= 25;
	}

	private record Offset(int x, int y, int z) {
		int distance() { return x*x + y*y + z*z; }
	}

	private static final java.util.List<Offset> NEARBY = nearbyOffsets();

	private static java.util.List<Offset> nearbyOffsets() {
		var offsets = new java.util.ArrayList<Offset>();
		for (int z = 5; z >= -5; z--)
			for (int y = 3; y >= -3; y--)
				for (int x = 5; x >= -5; x--) {
					Offset delta = new Offset(x, y, z);
					if (delta.distance() <= 25) offsets.add(delta);
				}
		offsets.sort(java.util.Comparator.comparingInt(Offset::distance));
		return java.util.List.copyOf(offsets);
	}

	private Block locateSupply() {
		Block preferred = BlockSource.getWaterSourceBlock(player, 5, ClickType.SHIFT_DOWN, true, true, bPlayer.canPlantbend());
		if (preferred != null && validSupply(preferred) && WaterSourceVolume.canDraw(this, preferred, 2)) return preferred;
		Block feet = player.getLocation().getBlock();
		Location eye = player.getEyeLocation();
		for (Offset offset : NEARBY) {
			Block block = feet.getRelative(offset.x(), offset.y(), offset.z());
			if (block.equals(preferred) || !validSupply(block)) continue;
			if (clearPath(block.getLocation().add(.5, 1.1, .5), eye) && WaterSourceVolume.canDraw(this, block, 2)) return block;
		}
		return null;
	}

	private void heal(Player caster) {
		LivingEntity recipient = target == null ? caster : target;
		if (recipient.isDead() || !recipient.isValid() || RegionProtection.isRegionProtected(this, recipient.getLocation())) {
			releaseRecipient();
			healing = false;
			return;
		}

		// Maintain the channel even at full health; a healing recipient can take damage between pulses.
		applyHealing(recipient);
		for (PotionEffect effect : recipient.getActivePotionEffects()) {
			if (this.closing || this.isRemoved()) break;
			if (!ElementalAbility.isNegativeEffect(effect.getType())) continue;
			if (PotionEffectType.BLINDNESS.equals(effect.getType()) && recipient instanceof Player affected
					&& Smokescreen.getBlindedTimes().containsKey(affected.getName())) continue;
			recipient.removePotionEffect(effect.getType());
		}
	}

	private static final java.util.Map<java.util.UUID, Regeneration> channels = new HashMap<>();
	private Regeneration channel;

	private static final class Regeneration {
		final LivingEntity recipient;
		final java.util.Map<HealingWaters, Integer> sources = new HashMap<>();
		boolean applying;
		PotionEffect owned;

		Regeneration(LivingEntity recipient) {
			this.recipient = recipient;
		}

		void refresh() {
			PotionEffect current = recipient.getPotionEffect(PotionEffectType.REGENERATION);
			if (current != null && !current.equals(owned)) {
				owned = null;
				return;
			}
			int strength = sources.values().stream().mapToInt(Integer::intValue).max().orElse(-1);
			if (strength >= 0 && current != null && current.getAmplifier() == strength) return;
			applying = true;
			try {
				if (current != null) recipient.removePotionEffect(PotionEffectType.REGENERATION);
				owned = null;
				if (strength >= 0 && recipient.isValid() && !recipient.isDead() && !recipient.hasPotionEffect(PotionEffectType.REGENERATION)) {
					PotionEffect next = new PotionEffect(PotionEffectType.REGENERATION, PotionEffect.INFINITE_DURATION, strength);
					if (recipient.addPotionEffect(next)) owned = next;
				}
			} finally {
				applying = false;
			}
		}
	}

	public static void potionChanged(org.bukkit.event.entity.EntityPotionEffectEvent event) {
		if (!PotionEffectType.REGENERATION.equals(event.getModifiedType())) return;
		Regeneration state = channels.get(event.getEntity().getUniqueId());
		if (state != null && !state.applying) state.owned = null;
	}

	private void releaseRecipient() {
		if (channel == null) return;
		Regeneration previous = channel;
		channel = null;
		previous.sources.remove(this);
		previous.refresh();
		if (previous.sources.isEmpty()) channels.remove(previous.recipient.getUniqueId(), previous);
	}

	private void applyHealing(final LivingEntity livingEntity) {
		if (RegionProtection.isRegionProtected(this, livingEntity.getLocation())) return;
		if (channel == null || channel.recipient != livingEntity) {
			releaseRecipient();
			channel = channels.computeIfAbsent(livingEntity.getUniqueId(), id -> new Regeneration(livingEntity));
		}
		channel.sources.put(this, Math.clamp(potionPotency, 0, 15));
		channel.refresh();
		AirAbility.breakBreathbendingHold(livingEntity);
		healing = true;
		healingSelf = livingEntity == player;
	}

	private boolean inWater(final Player player) {
		final Block block = player.getLocation().getBlock();
		return (isWater(block) || isCauldron(block)) && !TempBlock.isTempBlock(block);
	}

	public void displayHealingParticlesSelf() {
		{
			final Location centre = this.player.getLocation().clone().add(0, 1, 0);
			final double increment = (2 * Math.PI) / 36;
			final double angle = this.pstage * increment;
			final double x = centre.getX() + (0.75 * Math.cos(angle));
			final double z = centre.getZ() + (0.75 * Math.sin(angle));
			Location loc = new Location(centre.getWorld(), x, centre.getY(), z);
			GeneralMethods.displayColoredParticle(this.hex, loc);
			emitLight(loc);

			if (this.pstage >= 36) {
				this.pstage = 0;
			}
			this.pstage++;
		}
	}

	public void displayHealingParticlesOther() {
		if (this.target != null) {
			{
				final Location centre = this.target.getLocation().clone().add(0, 1, 0);
				final double increment = (2 * Math.PI) / 36;
				final double angle1 = this.tstage1 * increment;
				final double angle2 = this.tstage2 * increment;
				final double x1 = centre.getX() + (0.75 * Math.cos(angle1));
				final double z1 = centre.getZ() + (0.75 * Math.sin(angle1));
				final double x2 = centre.getX() + (0.75 * Math.cos(angle2));
				final double z2 = centre.getZ() + (0.75 * Math.sin(angle2));

				Location point1 = new Location(centre.getWorld(), x1, centre.getY() + (0.75 * Math.cos(angle1)), z1);
				Location point2 = new Location(centre.getWorld(), x2, centre.getY() + (0.75 * Math.cos(angle2)), z2);

				GeneralMethods.displayColoredParticle(this.hex, point1);
				GeneralMethods.displayColoredParticle(this.hex, point2);

				emitLight(point1);
				emitLight(point2);

				if (this.tstage1 >= 36) {
					this.tstage1 = 0;
				}
				this.tstage1++;

				if (this.tstage2 >= 36) {
					this.tstage2 = 0;
				}
				this.tstage2++;
			}

		}
	}

	public void displayHealingWater(final LivingEntity target) {
		final double factor = 0.2;

		final Location targetLoc = target.getLocation().clone().add(0, 1, 0);
		double distance = 0;
		if (this.location.getWorld().equals(targetLoc.getWorld())) {
			distance = this.location.distance(targetLoc);
		}
		final Vector vec = new Vector(targetLoc.getX() - this.location.getX(), targetLoc.getY() - this.location.getY(), targetLoc.getZ() - this.location.getZ()).normalize();

		if (this.location.getWorld().equals(targetLoc.getWorld()) && this.location.distance(targetLoc) <= distance) {
			this.location = this.location.clone().add(vec.clone().multiply(factor));
			if (this.location.distance(targetLoc) <= 0.5) {
				this.hasReached = true;
			} else {
				this.hasReached = false;
			}
		}

		GeneralMethods.displayColoredParticle(this.hex, this.location);
		emitLight(this.location);
	}

	private void emitLight(Location loc) {
		if (!dynamicLighting) return;
		LightManager.createLight(loc).brightness(this.brightness).timeUntilFadeout(this.keepAlive).emit();
	}

	public static void release(final Player player) {
		final HealingWaters channel = getAbility(player, HealingWaters.class);
		if (channel != null) channel.finish(true);
	}

	public static void worldChanged(final Player player) {
		final HealingWaters channel = getAbility(player, HealingWaters.class);
		if (channel != null) channel.finish(channel.charged);
	}

	@Override
	public void remove() {
		this.finish(false);
	}

	private void finish(final boolean applyCooldown) {
		if (this.closing) return;
		this.closing = true;
		try {
			if (applyCooldown && charged) this.bPlayer.addCooldown(this);
		} finally {
			try {
				WaterSourceVolume.releasePortable(this);
				releaseRecipient();
				if (this.bottle && this.charged) {
					this.bottle = false;
					if (!player.isDead() && player.isOnline() && this.origin.getWorld().equals(player.getWorld())
							&& !RegionProtection.isRegionProtected(this, player.getLocation())) {
						WaterSourceVolume.recover(this, () -> true);
					}
				}
			} finally {
				super.remove();
			}
		}
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "HealingWaters";
	}

	@Override
	public Location getLocation() {
		return this.location;
	}

}
