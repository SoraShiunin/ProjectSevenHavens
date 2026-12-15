package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.UiColors;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.AttributeCache;
import com.projectsevenhavens.attribute.AttributeModification;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.StanceEffects;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.attribute.Attribute;
import org.bukkit.potion.PotionEffectTypeWrapper;

public class AvatarState extends AvatarAbility {

	private Map<PotionEffectType, Integer> potionEffects = new HashMap<>();
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute("ShowParticles")
	private boolean showParticles;
	@Attribute("PlaySound")
	private boolean playSound;
	@Attribute("GlowEnabled")
	private boolean glow;
	@Attribute("DarkAvatar")
	private boolean darkAvatar = false;
	private boolean scaleCooldown, ownsGlow, closing;
	private World castWorld;
	private final StanceEffects activeEffects = new StanceEffects(30);

	public AvatarState(final Player player) {
		super(player);
		if (bPlayer == null || !isEnabled()) return;

		final AvatarState oldAbil = getAbility(player, AvatarState.class);
		if (oldAbil != null) {
			oldAbil.remove();
			ChatUtil.sendActionBar(Element.AVATAR.getColor() + "Avatar State" + UiColors.MUTED + " off", player);
			return;
		} else if (this.bPlayer.isOnCooldown(this)) {
			long remaining = this.bPlayer.getCooldown(getName()) - System.currentTimeMillis();
			if (remaining > 0) ChatUtil.sendActionBar(Element.AVATAR.getColor() + "Avatar State" + UiColors.MUTED + " is recovering: " + UiColors.WARNING + ((remaining + 999) / 1000) + "s", player);
			return;
		}
		if (!bPlayer.canBendIgnoreBindsCooldowns(this)) return;

		var config = ConfigManager.avatarStateConfig.get();
		var effects = config.getConfigurationSection("PotionEffects");
		if (effects != null) {
			for (String key : effects.getKeys(false)) {
				final PotionEffectType type = PotionEffectTypeWrapper.getByName(key);
				if (type == null) {
					ProjectSevenHavens.log.warning("Invalid PotionEffectType: " + key + " in AvatarState config.");
					continue;
				}
				final int power = effects.getInt(key) - 1;
				if (power >= 0) potionEffects.put(type, Math.min(255, power));
			}
		}

		this.duration = config.getLong("AvatarState.Duration");
		this.cooldown = config.getLong("AvatarState.Cooldown");
		this.showParticles = config.getBoolean("AvatarState.ShowParticles");
		this.playSound = config.getBoolean("AvatarState.PlaySound");
		this.glow = config.getBoolean("AvatarState.GlowEnabled");
		this.scaleCooldown = config.getBoolean("AvatarState.ScaleCooldownByDuration", false);
		Element darkSpirit = Element.getElement("DarkSpirit");
		this.darkAvatar = darkSpirit != null && bPlayer.hasElement(darkSpirit);

		this.castWorld = player.getWorld();
		this.start();
		if (!isStarted() || isRemoved()) return;
		if (!this.inCastWorld() || !player.isOnline() || player.isDead()) {
			this.remove();
			return;
		}
		ChatUtil.sendActionBar(Element.AVATAR.getColor() + "Avatar State" + UiColors.POSITIVE + " active" + UiColors.TEXT + ": enhanced bending", player);
		if (playSound) playAvatarSound(player.getLocation().add(0, 1, 0));

		if (showParticles) {
			player.getWorld().spawnParticle(Particle.FLASH, player.getLocation().add(0, 0.8, 0), 1, org.bukkit.Color.WHITE);

			for (int i = 0; i < 60; i++) {
				Particle particle = i % 2 == 0 ? Particle.END_ROD : (darkAvatar ? Particle.WITCH : Particle.FIREWORK);

				player.getWorld().spawnParticle(particle, player.getLocation().add(0, 1, 0), 0, ThreadLocalRandom.current().nextDouble() - 0.5, ThreadLocalRandom.current().nextDouble() - 0.5, ThreadLocalRandom.current().nextDouble() - 0.5, 0.3);
			}
		}

		BendingBoardManager.updateAllSlots(player);
	}

	private boolean inCastWorld() {
		return this.castWorld != null && this.castWorld == this.player.getWorld();
	}

	public static void worldChanged(final Player player) {
		final AvatarState state = getAbility(player, AvatarState.class);
		if (state != null && !state.inCastWorld()) state.remove();
	}

	@Override
	public void progress() {
		if (closing || isRemoved()) return;
		if (!player.isOnline() || player.isDead() || !this.inCastWorld() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		}

		// Follow elapsed game ticks so a slow server does not shorten the state in play.
		if (getRunningTicks() > Math.max(0, this.duration / 50)) {
			player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.5F, 0.1F);
			this.remove();
			return;
		}

		if (this.glow && !this.player.isGlowing()) {
			this.player.setGlowing(true);
			ownsGlow = true;
		}

		this.addPotionEffects();
		if (!isRemoved() && inCastWorld()) this.showParticles();
	}

	private void showParticles() {
		if (this.showParticles) {
			if (this.getRunningTicks() % 4 == 0) {
				final Location loc = this.player.getLocation().add(0, 0.8, 0);
				loc.getWorld().spawnParticle(Particle.END_ROD, loc, 1, 0.3, 0.3, 0.3, 0.01);
			}
			if (this.getRunningTicks() % 6 == 0) {
				final Location loc = this.player.getEyeLocation();
				loc.getWorld().spawnParticle((darkAvatar ? Particle.WITCH : Particle.FIREWORK), loc, 1, 0.3, 0.3, 0.3, 0);
			}

		}
	}

	public static boolean activateLowHealth(BendingPlayer player, double damage, boolean willDie) {
		if (player == null || !Double.isFinite(damage) || damage <= 0 || !player.getPlayer().isOnline()
				|| player.getPlayer().isDead()) return false;
		if (!player.getAbilities().containsValue("AvatarState")) return false;
		if (player.isOnCooldown("AvatarState") || CoreAbility.hasAbility(player.getPlayer(), AvatarState.class)) return false;

		if (ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.Enabled")) {
			boolean preventDeath = ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.PreventDeath", false);
			final double healthThreshold = ConfigManager.avatarStateConfig.get().getDouble("LowHealth.Threshold", 4);
			final boolean boostHealth = ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.BoostHealth.Enabled");
			final int amount = ConfigManager.avatarStateConfig.get().getInt("LowHealth.BoostHealth.Amount", 2);
			boolean yellowHearts = ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.BoostHealth.YellowHearts");
			final double currentHealth = player.getPlayer().getHealth() - damage;

			if (currentHealth <= healthThreshold) {

				if (willDie && !preventDeath) {
					return false;
				}
				AvatarState activated = new AvatarState(player.getPlayer());
				if (!activated.isStarted() || activated.isRemoved()) return false;

				if (boostHealth && amount > 0) {
					//Delay by 1 tick so the event doesn't override our changes
					Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
						final Player owner = player.getPlayer();
						if (!owner.isOnline() || owner.isDead() || activated.closing || activated.isRemoved() || !activated.inCastWorld()
								|| getAbility(owner, AvatarState.class) != activated) return;
						if (yellowHearts) {
							if (willDie) owner.setHealth(Math.min(0.5, owner.getMaxHealth()));
							owner.setAbsorptionAmount(Math.max(owner.getAbsorptionAmount(), amount));
						} else {
							// Preserve healing and damage received since the triggering event.
							owner.setHealth(Math.min(willDie ? amount : owner.getHealth() + amount, owner.getMaxHealth()));
						}
					}, 1L);
				}

				return preventDeath && willDie;
			}
		}
		return false;
	}

	@Override
	public void remove() {
		if (this.closing || isRemoved()) return;
		this.closing = true;
		try {
			try {
				if (isStarted()) {
					if (ownsGlow) this.player.setGlowing(false);
					activeEffects.clear(player);
					this.bPlayer.addCooldown(this, true);
				}
			} finally {
				super.remove();
				if (isStarted()) BendingBoardManager.updateAllSlots(player);
			}
		} finally {
			this.closing = false;
		}
	}

	private void addPotionEffects() {
		for (PotionEffectType type : this.potionEffects.keySet()) {
			if (closing || isRemoved() || !inCastWorld()) return;
			activeEffects.maintain(player, type, potionEffects.get(type));
		}
	}

	/** Resolve an unmodified, unannotated value once at the point of use. */
	public static double referenceValue(BendingPlayer owner, String attribute, double base) {
		if (owner == null) return base;
		AvatarState state = getAbility(owner.getPlayer(), AvatarState.class);
		if (state == null || state.bPlayer != owner || state.closing || state.isRemoved() || !state.inCastWorld()
				|| !ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.ReferenceAttributeScaling", true)) return base;
		return base * AttributeCache.referenceAvatarFactor(attribute);
	}

	/**
	 * Deprecated for removal. Use {@link #getValue(double, CoreAbility, String)} instead
	 */
	@Deprecated
	public static double getValue(final double value) {
		final double factor = getConfig().getDouble("Abilities.Avatar.AvatarState.PowerMultiplier");
		return factor * value;
	}

	/**
	 * Deprecated for removal. Use {@link #getValue(int, CoreAbility, String)} instead
	 */
	@Deprecated
	public static int getValue(final int value) {
		return (int) getValue((double) value);
	}

	/**
	 * Gets the value of an attribute with the AvatarState modifier applied.
	 * @param initialValue The initial value of the attribute
	 * @param ability The ability that the attribute is associated with
	 * @param attribute The attribute to get the value of
	 * @return The value of the attribute with the AvatarState modifier applied
	 */
	public static double getValue(double initialValue, CoreAbility ability, String attribute) {
		AttributeCache cache = CoreAbility.getAttributeCache(ability).get(attribute);

		if (cache == null || !cache.getAvatarStateModifier().isPresent()) return initialValue;
		AttributeModification mod = cache.getAvatarStateModifier().get();

		if (!(mod.getModification() instanceof Number)) return initialValue;

		return mod.getModifier().performModification(initialValue, (Number) mod.getModification()).doubleValue();
	}

	/**
	 * Gets the value of an attribute with the AvatarState modifier applied.
	 * @param initialValue The initial value of the attribute
	 * @param ability The ability that the attribute is associated with
	 * @param attribute The attribute to get the value of
	 * @return The value of the attribute with the AvatarState modifier applied
	 */
	public static int getValue(int initialValue, CoreAbility ability, String attribute) {
		AttributeCache cache = CoreAbility.getAttributeCache(ability).get(attribute);

		if (cache == null || !cache.getAvatarStateModifier().isPresent()) return initialValue;
		AttributeModification mod = cache.getAvatarStateModifier().get();

		if (!(mod.getModification() instanceof Number)) return initialValue;

		return mod.getModifier().performModification(initialValue, (Number) mod.getModification()).intValue();
	}

	@Override
	public String getName() {
		return "AvatarState";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		//Scale the cooldown based on the duration of the ability
		if (!scaleCooldown || !isStarted() || duration <= 0) return cooldown;
		double elapsed = getRunningTicks() * 50.0 / duration;
		return (long) (Math.clamp(elapsed, 0, 1) * cooldown);
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return true;
	}

	@Override
	public boolean isEnabled() {
		return ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.Enabled");
	}

	public Map<PotionEffectType, Integer> getPotionEffects() {
		return potionEffects;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
