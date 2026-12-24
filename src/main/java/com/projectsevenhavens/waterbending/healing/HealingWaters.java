package com.projectsevenhavens.waterbending.healing;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.HealingAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.LightManager;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.Location;
import org.bukkit.Particle;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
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
	private static final int RECIPIENT_GRACE = 12;
	private long pausedAt = -1;
	private Location origin;
	private Location location;
	private long lastHealTick;
	private long channelStartTick;
	private boolean closing;
	private static final java.util.Set<java.util.UUID> STARTING = new java.util.HashSet<>();
	private Block supply;
	private boolean gathered;
	private int startingSlot;
	private WaterSourceVolume.Selection selectedSupply;
	private boolean paidFinite;
	private boolean progressing;
	private boolean recovered;
	private int pstage;
	private int tstage1;
	private int tstage2;
	private boolean healing = false;
	private boolean healingSelf = false;
	public boolean charged = false;
	private boolean bottle = false;
	private boolean hasReached = false;

	public HealingWaters(final Player player) {
		super(player);

		if (this.bPlayer == null || STARTING.contains(player.getUniqueId()) || hasAbility(player, HealingWaters.class)) return;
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
		Block preferred = recovered ? null : BlockSource.recentWater(player, 5, bPlayer.canPlantbend());
		this.supply = recovered ? null : locateSupply(preferred);
		if (supply != null) {
			selectedSupply = WaterSourceVolume.Selection.capture(supply);
		} else if (!WaterSourceVolume.selectPortable(this)) {
			if (preferred != null && validSupply(preferred)
					&& clearPath(preferred.getLocation().add(.5, 1.1, .5), player.getEyeLocation()))
				WaterSourceVolume.canSelect(this, preferred, 2);
			else WaterSourceVolume.missingSource(this, 5);
			return;
		}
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
	}

	@Override
	public void progress() {
		if (closing || progressing || isRemoved() || !isStarted()) return;
		progressing = true;
		try {
			advance();
		} finally {
			progressing = false;
		}
	}

	private void advance() {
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

		if (!charged && !paidFinite) {
			if (supply != null ? !validSupply(supply) || !selectedSupply.matches(supply)
					: !WaterSourceVolume.available(this)) {
				remove();
				return;
			}
			if (supply != null && !gathered && !gatherWater()) return;
		}
		if (target != null) updateRecipient(tick);
		if (closing || isRemoved()) return;
		if (enableParticles) {
			if (pausedAt >= 0) retract(tick);
			else if (target == null) displayHealingParticlesSelf();
			else if (hasReached) displayHealingParticlesOther();
		}

		// Arrival and charge are independent. Wait for both before consuming any supply.
		if (!charged && tick >= WaterPace.UTILITY.ticks(intervalTicks(chargeTime))) {
			if (!paidFinite) {
				boolean finite = supply != null && WaterSourceVolume.isFinite(this, supply);
				boolean paid = supply != null
						? selectedSupply.matches(supply) && WaterSourceVolume.draw(this, supply, 2, this::pay)
						: WaterSourceVolume.usePortable(this, this::pay);
				if (!paid || closing || isRemoved()) { remove(); return; }
				paidFinite = finite;
			}
			if (paidFinite && !WaterSourceVolume.isIceMaterial(selectedSupply.data().getMaterial())) {
				if (PlantRegrowth.drying(this)) return;
				if (!accessible(supply) || !PlantRegrowth.extracted(this, supply)) { remove(); return; }
			}
			bottle = supply == null;
			this.charged = true;
			if (enableParticles) player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation().add(0, .85, 0),
					6, .3, .12, .3, .01);
			com.projectsevenhavens.util.ChatUtil.castStarted(this);
			this.channelStartTick = tick;
			this.lastHealTick = tick - WaterPace.UTILITY.ticks(intervalTicks(interval));
		}

		// If the ability is charged, try healing.
		if (this.charged) {

			if (pausedAt < 0) {
				displayHealingWater(target == null ? player : target);
				if (target != null && !hasReached) return;
			}

			if (tick - this.lastHealTick >= WaterPace.UTILITY.ticks(intervalTicks(interval))) {
				this.lastHealTick = tick;
				// Skip missed pulses without moving the next scheduled pulse.
				if (pausedAt >= 0) return;
				this.heal(this.player);
				if (this.closing || this.isRemoved()) return;
			}

		}
	}

	private long intervalTicks(final long millis) {
		return Math.max(0L, Math.round(millis / 50.0));
	}

	private boolean pay() {
		// Finite extraction fires callbacks before this debit. They may revoke the cast.
		if (supply != null && (!gathered || !accessible(supply) || !bPlayer.canBend(this)
				|| !player.isSneaking() || player.getInventory().getHeldItemSlot() != startingSlot
				|| player.getWorld() != supply.getWorld() || getAbility(player, HealingWaters.class) != this)) return false;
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
		if (this.closing || this.isRemoved() || !player.isSneaking() || supply != null && !gathered) return;
		if (target != null) updateRecipient(getRunningTicks());
		if (closing || isRemoved()) return;
		Location eye = GeneralMethods.getBendingEye(player);
		LivingEntity selected = null;
		double nearest = range * range;
		for (Entity entity : player.getNearbyEntities(range, range, range)) {
			if (!(entity instanceof LivingEntity candidate) || !eligible(candidate)) continue;
			Vector delta = candidate.getLocation().add(0, candidate.getHeight() / 2, 0).toVector().subtract(eye.toVector());
			double distance = delta.lengthSquared();
			if (distance <= nearest && distance > .0001 && delta.normalize().dot(eye.getDirection()) >= .9) {
				selected = candidate;
				nearest = distance;
			}
		}
		if (selected == null || selected == target || closing || isRemoved()) return;
		target = selected;
		location = eye.clone();
		pausedAt = -1;
		hasReached = healing = healingSelf = false;
		releaseRecipient();
	}

	private void updateRecipient(long tick) {
		if (!validRecipient(target) || pausedAt >= 0 && tick - pausedAt >= RECIPIENT_GRACE) {
			finish(charged);
		} else if (withinReach(target)) {
			if (pausedAt >= 0) location = GeneralMethods.getBendingEye(player);
			pausedAt = -1;
		} else if (pausedAt < 0) {
			pausedAt = tick;
			hasReached = healing = healingSelf = false;
			releaseRecipient();
		}
	}

	private void retract(long tick) {
		Location eye = player.getEyeLocation();
		Vector toward = location.toVector().subtract(eye.toVector());
		double distance = toward.length();
		double reach = .45 + .85 * (1 - (tick - pausedAt) / (double) RECIPIENT_GRACE);
		if (distance > .001) toward.multiply(Math.min(distance, reach) / distance);
		else toward = eye.getDirection().multiply(.45);
		location = eye.clone().add(toward);
		if (!clearPath(eye, location)) location = player.getLocation().add(0, .9, 0);
		location.getWorld().spawnParticle(Particle.FALLING_WATER, location, 2, .06, .06, .06, 0);
	}

	private boolean gatherWater() {
		Location eye = GeneralMethods.getBendingEye(player);
		Location end = eye.clone().add(eye.getDirection().multiply(.8));
		WaterIntake.Status status = WaterIntake.step(this, supply, end);
		if (status == WaterIntake.Status.BLOCKED || closing || isRemoved()) {
			remove();
			return false;
		}
		gathered = status == WaterIntake.Status.ARRIVED;
		location = gathered ? end : WaterIntake.head(this);
		return gathered;
	}

	private boolean eligible(LivingEntity candidate) {
		return validRecipient(candidate) && withinReach(candidate);
	}

	private boolean validRecipient(LivingEntity candidate) {
		if (candidate == player || !candidate.isValid() || candidate.isDead() || candidate instanceof org.bukkit.entity.ArmorStand
				|| player.getWorld() != candidate.getWorld() || RegionProtection.isRegionProtected(this, candidate.getLocation())
				|| candidate instanceof Player other && (!other.isOnline() || !player.canSee(other)
				|| other.getGameMode() == org.bukkit.GameMode.SPECTATOR)) return false;
		return !RegionProtection.isRegionProtected(this, candidate.getBoundingBox().getCenter().toLocation(candidate.getWorld()));
	}

	private boolean withinReach(LivingEntity candidate) {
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
		return accessible(block) && isSource(player, block);
    }

    private boolean accessible(Block block) {
        if (!BlockSource.loaded(block.getLocation()) || RegionProtection.isRegionProtected(this, block.getLocation())
                || closing || isRemoved()) return false;
		var feet = player.getLocation();
		int x = feet.getBlockX() - block.getX(), y = feet.getBlockY() - block.getY(), z = feet.getBlockZ() - block.getZ();
		return Math.abs((long) x) <= 5 && Math.abs(y) <= 5 && Math.abs((long) z) <= 5 && x*x + y*y + z*z <= 25;
	}

	private boolean reachableSupply(Block block) {
		return validSupply(block) && clearPath(block.getLocation().add(.5, 1.1, .5), player.getEyeLocation());
	}

	private Block locateSupply(Block preferred) {
		Block source = WaterSourceVolume.followUp(this, preferred, 5, 2, this::reachableSupply);
		return source != null && reachableSupply(source) && WaterSourceVolume.canDraw(this, source, 2) ? source : null;
	}

	private void heal(Player caster) {
		LivingEntity recipient = target == null ? caster : target;
		if (target != null && !eligible(recipient)) {
			updateRecipient(getRunningTicks());
			return;
		}
		if (recipient.isDead() || !recipient.isValid() || RegionProtection.isRegionProtected(this, recipient.getLocation())) {
			releaseRecipient();
			healing = false;
			return;
		}

		// Maintain the channel even at full health; a healing recipient can take damage between pulses.
		applyHealing(recipient);
		for (PotionEffect effect : recipient.getActivePotionEffects()) {
			if (this.closing || this.isRemoved() || recipient != (target == null ? caster : target)
					|| recipient != caster && !eligible(recipient)) break;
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
		boolean refreshPending;
		PotionEffect owned;

		Regeneration(LivingEntity recipient) {
			this.recipient = recipient;
		}

		void refresh() {
			if (applying) {
				refreshPending = true;
				return;
			}
			// A potion callback may end or retarget this very channel before addPotionEffect returns.
			for (int pass = 0; pass < 4; pass++) {
				refreshPending = false;
				refreshOnce();
				if (!refreshPending) break;
			}
			if (sources.isEmpty()) channels.remove(recipient.getUniqueId(), this);
		}

		private void refreshOnce() {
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
				if (!refreshPending && strength >= 0 && recipient.isValid() && !recipient.isDead() && !recipient.hasPotionEffect(PotionEffectType.REGENERATION)) {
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
	}

	private void applyHealing(final LivingEntity livingEntity) {
		if (RegionProtection.isRegionProtected(this, livingEntity.getLocation())) return;
		if (channel == null || channel.recipient != livingEntity) {
			releaseRecipient();
			if (closing || isRemoved()) return;
			channel = channels.computeIfAbsent(livingEntity.getUniqueId(), id -> new Regeneration(livingEntity));
		}
		channel.sources.put(this, Math.clamp(potionPotency, 0, 15));
		channel.refresh();
		if (closing || isRemoved() || channel == null || channel.recipient != livingEntity) return;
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
			displayOrbitParticle(loc);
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

				displayOrbitParticle(point1);
				displayOrbitParticle(point2);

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

	private void displayOrbitParticle(Location point) {
		if (charged) {
			Particle particle = getRunningTicks() % 6 == 0 ? Particle.HAPPY_VILLAGER : Particle.SPLASH;
			point.getWorld().spawnParticle(particle, point, 1, 0, 0, 0, 0);
			return;
		}
		double progress = ChargeParticles.progress(getRunningTicks(), WaterPace.UTILITY.ticks(intervalTicks(chargeTime)));
		double spread = .15 * (1 - progress);
		point.getWorld().spawnParticle(Particle.DRIPPING_WATER, point, 1 + (int) (progress * 2), spread, spread, spread, 0);
	}

	public void displayHealingWater(final LivingEntity target) {
		final Location targetLoc = target.getBoundingBox().getCenter().toLocation(target.getWorld());
		if (location.getWorld() != targetLoc.getWorld()) return;
		Vector delta = targetLoc.toVector().subtract(location.toVector());
		double distance = delta.length();
		if (target != player && !clearPath(location, targetLoc)) {
			location = GeneralMethods.getBendingEye(player);
			hasReached = false;
			releaseRecipient();
			return;
		}
		double speed = WaterPace.UTILITY.scale(target == player ? .2 : .65);
		if (distance > .001) location.add(delta.multiply(Math.min(speed, distance) / distance));
		if (target != player && distance > speed + .5 && hasReached) releaseRecipient();
		hasReached = location.distanceSquared(targetLoc) <= .25;

		if (enableParticles) location.getWorld().spawnParticle(Particle.FALLING_WATER, location, 1, 0, 0, 0, 0);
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
			if (paidFinite || applyCooldown && charged) this.bPlayer.addCooldown(this);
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
