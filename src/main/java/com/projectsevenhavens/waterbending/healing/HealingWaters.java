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
import com.projectsevenhavens.waterbending.util.WaterReturn;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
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

		this.supply = locateSupply();
		if (supply != null) gatheredWater = supply.getLocation().add(.5, .5, .5);
		this.start(false);
	}

	public void setFields() {

		this.cooldown = getConfig().getLong("Abilities.Water.HealingWaters.Cooldown");
		this.range = getConfig().getDouble("Abilities.Water.HealingWaters.Range");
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
		if (!this.bPlayer.canBend(this)) {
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

        if (!bottle && (supply != null ? !validSupply(supply) : !WaterReturn.hasPortableWater(player))) {
            remove();
            return;
        }
        boolean gathered = charged || supply == null || gatherWater();
        if (isRemoved()) return;
		if (target != null && !eligible(target)) { releaseRecipient(); target = null; hasReached = false; }

		// If ability is is charged, set charged = true. If not, play charging particles.
		if (gathered && tick >= this.intervalTicks(this.chargeTime)) {
			if (!this.charged) {
				if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
				if (supply == null) {
					if (!WaterReturn.consumePortableWater(player)) { remove(); return; }
					bottle = true;
				}
				this.charged = true;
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

	public void click() {
		if (this.closing || this.isRemoved()) return;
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
        if (RegionProtection.isRegionProtected(this, next)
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
		return candidate != player && candidate.isValid() && !candidate.isDead() && player.getWorld().equals(candidate.getWorld())
				&& player.getEyeLocation().distanceSquared(candidate.getLocation().add(0, candidate.getHeight() / 2, 0)) <= range * range
				&& player.hasLineOfSight(candidate) && !RegionProtection.isRegionProtected(this, candidate.getLocation());
	}

	private boolean validSupply(Block block) {
		return block != null && block.getWorld().equals(player.getWorld()) && block.getLocation().add(.5,.5,.5).distanceSquared(player.getLocation()) <= 25
				&& !TempBlock.isTempBlock(block) && (isWater(block) || block.getType() == Material.WATER_CAULDRON)
				&& !RegionProtection.isRegionProtected(this, block.getLocation());
	}

	private Block locateSupply() {
		return GeneralMethods.getBlocksAroundPoint(player.getLocation(), 5).stream().filter(this::validSupply)
				.min(java.util.Comparator.comparingDouble(b -> b.getLocation().distanceSquared(player.getLocation()))).orElse(null);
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

	private void fillBottle() {
		final PlayerInventory inventory = this.player.getInventory();
		if (inventory.contains(Material.GLASS_BOTTLE)) {
			final int index = inventory.first(Material.GLASS_BOTTLE);
			final ItemStack item = inventory.getItem(index);

			final ItemStack water = WaterReturn.waterBottleItem();

			if (item.getAmount() == 1) {
				inventory.setItem(index, water);
			} else {
				item.setAmount(item.getAmount() - 1);
				inventory.setItem(index, item);
				final HashMap<Integer, ItemStack> leftover = inventory.addItem(water);
				for (final int left : leftover.keySet()) {
					this.player.getWorld().dropItemNaturally(this.player.getLocation(), leftover.get(left));
				}
			}
		}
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
			if (applyCooldown) this.bPlayer.addCooldown(this);
		} finally {
			try {
				releaseRecipient();
				if (this.bottle && this.charged) {
					this.bottle = false;
					if (!player.isDead() && player.isOnline() && this.origin.getWorld().equals(player.getWorld())
							&& !RegionProtection.isRegionProtected(this, player.getLocation())) {
						if (player.getInventory().contains(Material.GLASS_BOTTLE)) fillBottle();
						else if (WaterReturn.offerRecoveredWater(player)) player.sendMessage("Water recovered for your next water ability (10 seconds).");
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
