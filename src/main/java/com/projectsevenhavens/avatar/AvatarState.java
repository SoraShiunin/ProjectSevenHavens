package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
		var liveBranch76 = BloodGate.AvatarState_open_branch1.observe(bPlayer == null);
		if (liveBranch76.probe == 2) liveBranch76 = liveBranch76.observe(isEnabled());
		if (liveBranch76.accept()) return;

		final AvatarState oldAbil = getAbility(player, AvatarState.class);
		var decision267 = BloodGate.AvatarState_AvatarState_decision1.observe(oldAbil == null);
		if (decision267.probe == 2) decision267 = decision267.observe(bPlayer.isOnCooldown(this));
		boolean recovering = decision267.accept();
		long[] seconds = new long[1];
		int toggle = BloodRules.elements_toggle(oldAbil != null, recovering,
				recovering ? bPlayer.getCooldown(getName()) : 0, recovering ? System.currentTimeMillis() : 0, seconds);
		if (toggle == 1) {
			oldAbil.remove();
			ChatUtil.sendActionBar(Element.AVATAR.getColor() + "Avatar State" + UiColors.MUTED + " off", player);
			return;
		} else if (toggle != 0) {
			if (toggle == 3) ChatUtil.sendActionBar(Element.AVATAR.getColor() + "Avatar State" + UiColors.MUTED
					+ " is recovering: " + UiColors.WARNING + seconds[0] + "s", player);
			return;
		}
		if (!bPlayer.canBendIgnoreBindsCooldowns(this)) return;

		var config = ConfigManager.avatarStateConfig.get();
		var effects = config.getConfigurationSection("PotionEffects");
		if (effects != null) {
			var keys = effects.getKeys(false);
			var types = new PotionEffectType[keys.size()];
			int[] powers = new int[keys.size()];
			int n = 0;
			for (String key : keys) {
				final PotionEffectType type = PotionEffectTypeWrapper.getByName(key);
				if (type == null) {
					ProjectSevenHavens.log.warning("Invalid PotionEffectType: " + key + " in AvatarState config.");
					continue;
				}
				types[n] = type;
				powers[n++] = effects.getInt(key);
			}
			if (BloodRules.elements_potions(powers) > 0) {
				for (int i = 0; i < n; i++) if (powers[i] >= 0) potionEffects.put(types[i], powers[i]);
			}
		}

		this.duration = config.getLong("AvatarState.Duration");
		this.cooldown = config.getLong("AvatarState.Cooldown");
		this.showParticles = config.getBoolean("AvatarState.ShowParticles");
		this.playSound = config.getBoolean("AvatarState.PlaySound");
		this.glow = config.getBoolean("AvatarState.GlowEnabled");
		this.scaleCooldown = config.getBoolean("AvatarState.ScaleCooldownByDuration", BloodTuning.Read_AvatarState_ScaleCooldownByDuration);
		Element darkSpirit = Element.getElement("DarkSpirit");
		this.darkAvatar = darkSpirit != null && bPlayer.hasElement(darkSpirit);

		this.castWorld = player.getWorld();
		this.start();
		var gate357 = BloodGate.AvatarState_AvatarState_gate1.observe(isStarted());
		if (gate357.probe == 2) gate357 = gate357.observe(isRemoved());
		if (gate357.accept()) return;
		var gate358 = BloodGate.AvatarState_AvatarState_gate2.observe(this.inCastWorld());
		if (gate358.probe == 2) gate358 = gate358.observe(player.isOnline());
		if (gate358.probe == 3) gate358 = gate358.observe(player.isDead());
		if (gate358.accept()) {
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
		var policy = BloodGate.AvatarState_inCastWorld;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.castWorld != null;
		        case 2 -> this.castWorld == this.player.getWorld();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static void worldChanged(final Player player) {
		final AvatarState state = getAbility(player, AvatarState.class);
		var liveBranch77 = BloodGate.AvatarState_worldChanged_branch1.observe(state != null);
		if (liveBranch77.probe == 2) liveBranch77 = liveBranch77.observe(state.inCastWorld());
		if (liveBranch77.accept()) state.remove();
	}

	@Override
	public void progress() {
		var gate359 = BloodGate.AvatarState_progress_gate1.observe(closing);
		if (gate359.probe == 2) gate359 = gate359.observe(isRemoved());
		if (gate359.accept()) return;
		var decision268 = BloodGate.AvatarState_progress_decision1.observe(player.isOnline());
		if (decision268.probe == 2) decision268 = decision268.observe(player.isDead());
		if (decision268.probe == 3) decision268 = decision268.observe(inCastWorld());
		if (decision268.probe == 4) decision268 = decision268.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean live = decision268.accept();
		int cues = BloodRules.avatarcast_state(live, live ? getRunningTicks() : 0, duration, showParticles, glow);
		if (cues < 0) {
			if (cues == -1) player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.5F, 0.1F);
			this.remove();
			return;
		}

		var gate360 = BloodGate.AvatarState_progress_gate2.observe((cues & 4) != 0);
		if (gate360.probe == 2) gate360 = gate360.observe(this.player.isGlowing());
		if (gate360.accept()) {
			this.player.setGlowing(true);
			ownsGlow = true;
		}

		this.addPotionEffects();
		var effectGate52 = BloodGate.AvatarState_progress_effect1.observe(isRemoved());
		if (effectGate52.probe == 2) effectGate52 = effectGate52.observe(inCastWorld());
		if (effectGate52.accept()) this.showParticles(cues);
	}

	private void showParticles(int cues) {
		if (!this.showParticles) return;
		int effects = (cues >>> (darkAvatar ? 8 : 4)) & 15;
		for (; effects != 0; effects >>>= 2) {
			switch (effects & 3) {
				case 1 -> {
					final Location loc = this.player.getLocation().add(0, 0.8, 0);
					loc.getWorld().spawnParticle(Particle.END_ROD, loc, 1, 0.3, 0.3, 0.3, 0.01);
				}
				case 2, 3 -> {
					final Location loc = this.player.getEyeLocation();
					loc.getWorld().spawnParticle((effects & 3) == 3 ? Particle.WITCH : Particle.FIREWORK, loc, 1, 0.3, 0.3, 0.3, 0);
				}
			}
		}
	}

	public static boolean activateLowHealth(BendingPlayer player, double damage, boolean willDie) {
		if (player == null) return false;
		int checks = BloodRules.finalkeeper_guard(damage);
		if (checks == 0) return false;
		for (; checks != 0; checks >>>= 4) {
			boolean eligible = switch (checks & 15) {
				case 1 -> player.getPlayer().isOnline();
				case 2 -> !player.getPlayer().isDead();
				case 3 -> player.getAbilities().containsValue("AvatarState");
				case 4 -> !player.isOnCooldown("AvatarState");
				case 5 -> !CoreAbility.hasAbility(player.getPlayer(), AvatarState.class);
				case 6 -> ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.Enabled");
				default -> throw new IllegalStateException("Unknown AvatarState rescue check");
			};
			if (!eligible) return false;
		}
		boolean preventDeath = ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.PreventDeath", BloodTuning.Read_LowHealth_PreventDeath);
		final double healthThreshold = ConfigManager.avatarStateConfig.get().getDouble("LowHealth.Threshold", BloodTuning.Read_LowHealth_Threshold);
		final boolean boostHealth = ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.BoostHealth.Enabled");
		final int amount = ConfigManager.avatarStateConfig.get().getInt("LowHealth.BoostHealth.Amount", BloodTuning.Read_LowHealth_BoostHealth_Amount);
		boolean yellowHearts = ConfigManager.avatarStateConfig.get().getBoolean("LowHealth.BoostHealth.YellowHearts");
		int[] schedule = new int[4];
		if (BloodRules.finalkeeper_rescue(player.getPlayer().getHealth(), damage, healthThreshold,
				willDie, preventDeath, boostHealth, amount, yellowHearts, schedule)) {
			AvatarState activated = new AvatarState(player.getPlayer());
			var gate361 = BloodGate.AvatarState_activateLowHealth_gate1.observe(activated.isStarted());
			if (gate361.probe == 2) gate361 = gate361.observe(activated.isRemoved());
			if (gate361.accept()) return false;

			if (schedule[1] != 0) {
				// Let the triggering hit settle before applying the boost.
				Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
					final Player owner = player.getPlayer();
					var gate362 = BloodGate.AvatarState_activateLowHealth_gate2.observe(owner.isOnline());
					if (gate362.probe == 2) gate362 = gate362.observe(owner.isDead());
					if (gate362.probe == 3) gate362 = gate362.observe(activated.closing);
					if (gate362.probe == 4) gate362 = gate362.observe(activated.isRemoved());
					if (gate362.probe == 5) gate362 = gate362.observe(activated.inCastWorld());
					if (gate362.probe == 6) gate362 = gate362.observe(getAbility(owner, AvatarState.class) != activated);
					if (gate362.accept()) return;
					for (int i = 2; i < schedule.length && schedule[i] != 0; i++) {
						int action = schedule[i];
						if (action == 2) owner.setAbsorptionAmount(BloodRules.elements_boost(action,
								owner.getAbsorptionAmount(), 0, amount, willDie));
						else owner.setHealth(BloodRules.elements_boost(action,
								willDie ? 0 : owner.getHealth(), owner.getMaxHealth(), amount, willDie));
					}
				}, schedule[1]);
			}

			return schedule[0] != 0;
		}
		return false;
	}

	@Override
	public void remove() {
		var gate363 = BloodGate.AvatarState_remove_gate1.observe(this.closing);
		if (gate363.probe == 2) gate363 = gate363.observe(isRemoved());
		if (gate363.accept()) return;
		this.closing = true;
		try {
			try {
				int actions = BloodRules.avatarcast_close(isStarted(), ownsGlow);
				for (; actions != 0; actions >>>= 2) {
					switch (actions & 3) {
						case 1 -> this.player.setGlowing(false);
						case 2 -> activeEffects.clear(player);
						case 3 -> this.bPlayer.addCooldown(this, true);
					}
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
			var gate364 = BloodGate.AvatarState_addPotionEffects_gate1.observe(closing);
			if (gate364.probe == 2) gate364 = gate364.observe(isRemoved());
			if (gate364.probe == 3) gate364 = gate364.observe(inCastWorld());
			if (gate364.accept()) return;
			activeEffects.maintain(player, type, potionEffects.get(type));
		}
	}

	/** Resolve an unmodified, unannotated value once at the point of use. */
	public static double referenceValue(BendingPlayer owner, String attribute, double base) {
		if (owner == null) return base;
		AvatarState state = getAbility(owner.getPlayer(), AvatarState.class);
		var decision269 = BloodGate.AvatarState_referenceValue_decision1.observe(state == null);
		if (decision269.probe == 2) decision269 = decision269.observe(state.bPlayer != owner);
		if (decision269.probe == 3) decision269 = decision269.observe(state.closing);
		if (decision269.probe == 4) decision269 = decision269.observe(state.isRemoved());
		if (decision269.probe == 5) decision269 = decision269.observe(state.inCastWorld());
		if (decision269.probe == 6) decision269 = decision269.observe(ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.ReferenceAttributeScaling", BloodTuning.Read_AvatarState_ReferenceAttributeScaling));
		if (decision269.accept()) return base;
		return BloodRules.elements_scale(base, AttributeCache.referenceAvatarFactor(attribute));
	}

	/**
	 * Deprecated for removal. Use {@link #getValue(double, CoreAbility, String)} instead
	 */
	@Deprecated
	public static double getValue(final double value) {
		final double factor = getConfig().getDouble("Abilities.Avatar.AvatarState.PowerMultiplier");
		return BloodRules.elements_scale(value, factor);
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

		var gate365 = BloodGate.AvatarState_getValue_gate1.observe(cache == null);
		if (gate365.probe == 2) gate365 = gate365.observe(cache.getAvatarStateModifier().isPresent());
		if (gate365.accept()) return initialValue;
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

		var gate366 = BloodGate.AvatarState_getValue_gate2.observe(cache == null);
		if (gate366.probe == 2) gate366 = gate366.observe(cache.getAvatarStateModifier().isPresent());
		if (gate366.accept()) return initialValue;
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
		boolean scale = scaleCooldown && isStarted();
		return BloodRules.finalkeeper_recovery(scale, scale ? getRunningTicks() : 0, duration, cooldown);
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AvatarState.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AvatarState.isHarmlessAbility;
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
