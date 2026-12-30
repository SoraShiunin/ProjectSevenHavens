package com.projectsevenhavens.waterbending.healing;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;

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
	private static final int RECIPIENT_GRACE = BloodTuning.Constant_HealingWaters_RECIPIENT_GRACE;
	private long pausedAt = -1;
	private boolean reconnecting;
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

		var gate2737 = BloodGate.HealingWaters_HealingWaters_gate1.observe(this.bPlayer == null);
		if (gate2737.probe == 2) gate2737 = gate2737.observe(STARTING.contains(player.getUniqueId()));
		if (gate2737.probe == 3) gate2737 = gate2737.observe(hasAbility(player, HealingWaters.class));
		if (gate2737.accept()) return;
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
			var liveBranch712 = BloodGate.HealingWaters_open_branch1.observe(preferred != null);
			if (liveBranch712.probe == 2) liveBranch712 = liveBranch712.observe(validSupply(preferred));
			if (liveBranch712.probe == 3) liveBranch712 = liveBranch712.observe(clearPath(preferred.getLocation().add(.5, 1.1, .5), player.getEyeLocation()));
			if (liveBranch712.accept())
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
		this.range = BloodRules.heal_limits(range, false);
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
		var gate2738 = BloodGate.HealingWaters_progress_gate1.observe(closing);
		if (gate2738.probe == 2) gate2738 = gate2738.observe(progressing);
		if (gate2738.probe == 3) gate2738 = gate2738.observe(isRemoved());
		if (gate2738.probe == 4) gate2738 = gate2738.observe(isStarted());
		if (gate2738.accept()) return;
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
		var liveBranch713 = BloodGate.HealingWaters_advance_branch1.observe(getName().equalsIgnoreCase(bPlayer.getAbilities().get(startingSlot + 1)));
		if (liveBranch713.probe == 2) liveBranch713 = liveBranch713.observe(charged);
		if (liveBranch713.probe == 3) liveBranch713 = liveBranch713.observe(player.getInventory().getHeldItemSlot() != startingSlot);
		if (liveBranch713.probe == 4) liveBranch713 = liveBranch713.observe(charged ? bPlayer.canBendIgnoreBindsCooldowns(this) : bPlayer.canBend(this));
		if (liveBranch713.accept()) {
			this.remove();
			return;
		}

		final long tick = this.getRunningTicks();
		boolean sneak = player.isSneaking();
		int stage = 0;
		while (true) {
			stage = BloodRules.heal_channel(stage, tick, channelStartTick, duration, chargeTime, interval,
					lastHealTick, charged, paidFinite, supply != null, sneak, target != null, enableParticles,
					pausedAt >= 0, hasReached, reconnecting);
			switch (stage) {
				case HEAL_OP_FINISH -> { finish(true); return; }
				case HEAL_OP_GATHER -> {
					if (supply != null ? !validSupply(supply) || !selectedSupply.matches(supply)
							: !WaterSourceVolume.available(this)) { remove(); return; }
					var gate2739 = BloodGate.HealingWaters_advance_gate1.observe(supply != null);
					if (gate2739.probe == 2) gate2739 = gate2739.observe(gathered);
					if (gate2739.probe == 3) gate2739 = gate2739.observe(gatherWater());
					if (gate2739.accept()) return;
				}
				case HEAL_OP_RECIPIENT -> {
					if (target != null) updateRecipient(tick);
					var gate2740 = BloodGate.HealingWaters_advance_gate2.observe(closing);
					if (gate2740.probe == 2) gate2740 = gate2740.observe(isRemoved());
					if (gate2740.accept()) return;
				}
				case HEAL_OP_RETRACT -> retract(tick);
				case HEAL_OP_SELF -> displayHealingParticlesSelf();
				case HEAL_OP_PAIR -> displayHealingParticlesOther();
				case HEAL_OP_DRAW, HEAL_OP_BOTTLE -> {
					boolean finite = supply != null && WaterSourceVolume.isFinite(this, supply);
					boolean paid = stage == HEAL_OP_DRAW
							? selectedSupply.matches(supply) && WaterSourceVolume.draw(this, supply, 2, this::pay)
							: WaterSourceVolume.usePortable(this, this::pay);
					var gate2741 = BloodGate.HealingWaters_advance_gate3.observe(paid);
					if (gate2741.probe == 2) gate2741 = gate2741.observe(closing);
					if (gate2741.probe == 3) gate2741 = gate2741.observe(isRemoved());
					if (gate2741.accept()) { remove(); return; }
					paidFinite = finite;
				}
				case HEAL_OP_EXTRACT -> {
					if (!WaterSourceVolume.isIceMaterial(selectedSupply.data().getMaterial())) {
						if (PlantRegrowth.drying(this)) return;
						var gate2742 = BloodGate.HealingWaters_advance_gate4.observe(accessible(supply));
						if (gate2742.probe == 2) gate2742 = gate2742.observe(PlantRegrowth.extracted(this, supply));
						if (gate2742.accept()) { remove(); return; }
					}
				}
				case HEAL_OP_ARM -> {
					bottle = supply == null;
					charged = true;
					if (enableParticles) player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation().add(0, .85, 0),
							6, .3, .12, .3, .01);
					com.projectsevenhavens.util.ChatUtil.castStarted(this);
					channelStartTick = tick;
					lastHealTick = tick - BloodRules.seed_heal_clock(interval);
				}
				case HEAL_OP_STREAM -> {
					displayHealingWater(target == null ? player : target);
					if (hasReached) reconnecting = false;
				}
				case HEAL_OP_MISS, HEAL_OP_PULSE -> {
					lastHealTick = tick;
					if (stage == HEAL_OP_PULSE) heal(player);
					return;
				}
				default -> { return; }
			}
		}
	}

	private boolean pay() {
		// Finite extraction fires callbacks before this debit. They may revoke the cast.
		var liveBranch714 = BloodGate.HealingWaters_pay_branch1.observe(supply != null);
		if (liveBranch714.probe == 2) liveBranch714 = liveBranch714.observe(gathered);
		if (liveBranch714.probe == 3) liveBranch714 = liveBranch714.observe(accessible(supply));
		if (liveBranch714.probe == 4) liveBranch714 = liveBranch714.observe(bPlayer.canBend(this));
		if (liveBranch714.probe == 5) liveBranch714 = liveBranch714.observe(player.isSneaking());
		if (liveBranch714.probe == 6) liveBranch714 = liveBranch714.observe(player.getInventory().getHeldItemSlot() != startingSlot);
		if (liveBranch714.probe == 7) liveBranch714 = liveBranch714.observe(player.getWorld() != supply.getWorld());
		if (liveBranch714.probe == 8) liveBranch714 = liveBranch714.observe(getAbility(player, HealingWaters.class) != this);
		if (liveBranch714.accept()) return false;
		var decision1319 = BloodGate.HealingWaters_pay_decision1.observe(closing);
		if (decision1319.probe == 2) decision1319 = decision1319.observe(isRemoved());
		if (decision1319.probe == 3) decision1319 = decision1319.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
		return decision1319.accept();
	}

	@Override public boolean consumesSustainedStamina() { return BloodGate.HealingWaters_consumesSustainedStamina.observe(charged).accept(); }

	public static void slotChanged(Player player, int newSlot) {
		HealingWaters channel = getAbility(player, HealingWaters.class);
		var effectGate524 = BloodGate.HealingWaters_slotChanged_effect1.observe(channel != null);
		if (effectGate524.probe == 2) effectGate524 = effectGate524.observe(channel.charged);
		if (effectGate524.probe == 3) effectGate524 = effectGate524.observe(newSlot != channel.startingSlot);
		if (effectGate524.accept()) channel.remove();
	}

	public static void bindingChanged(Player player, int editedSlot) {
		HealingWaters channel = getAbility(player, HealingWaters.class);
		var effectGate525 = BloodGate.HealingWaters_bindingChanged_effect1.observe(channel != null);
		if (effectGate525.probe == 2) effectGate525 = effectGate525.observe(channel.startingSlot + 1 == editedSlot);
		if (effectGate525.accept()) channel.finish(channel.charged);
	}

	public void click() {
		var gate2743 = BloodGate.HealingWaters_click_gate1.observe(this.closing);
		if (gate2743.probe == 2) gate2743 = gate2743.observe(this.isRemoved());
		if (gate2743.probe == 3) gate2743 = gate2743.observe(player.isSneaking());
		if (gate2743.probe == 4) gate2743 = gate2743.observe(supply != null);
		if (gate2743.probe == 5) gate2743 = gate2743.observe(gathered);
		if (gate2743.accept()) return;
		if (target != null) updateRecipient(getRunningTicks());
		var gate2744 = BloodGate.HealingWaters_click_gate2.observe(closing);
		if (gate2744.probe == 2) gate2744 = gate2744.observe(isRemoved());
		if (gate2744.accept()) return;
		Location eye = GeneralMethods.getBendingEye(player);
		double limit = range * range;
		var nearby = player.getNearbyEntities(range, range, range);
		var candidates = new java.util.ArrayList<LivingEntity>(nearby.size());
		double[] deltas = new double[nearby.size() * 3];
		for (Entity entity : nearby) {
			if (!(entity instanceof LivingEntity candidate) || !eligible(candidate)) continue;
			Vector delta = candidate.getLocation().add(0, candidate.getHeight() / 2, 0).toVector().subtract(eye.toVector());
			int offset = 3 * candidates.size();
			deltas[offset] = delta.getX();
			deltas[offset + 1] = delta.getY();
			deltas[offset + 2] = delta.getZ();
			candidates.add(candidate);
		}
		if (candidates.isEmpty()) return;
		Vector aim = eye.getDirection();
		int winner = BloodRules.seed_pick(limit, aim.getX(), aim.getY(), aim.getZ(), deltas, candidates.size());
		LivingEntity selected = winner < 0 ? null : candidates.get(winner);
		var gate2745 = BloodGate.HealingWaters_click_gate3.observe(selected == null);
		if (gate2745.probe == 2) gate2745 = gate2745.observe(selected == target);
		if (gate2745.probe == 3) gate2745 = gate2745.observe(closing);
		if (gate2745.probe == 4) gate2745 = gate2745.observe(isRemoved());
		if (gate2745.accept()) return;
		target = selected;
		location = eye.clone();
		pausedAt = -1;
		reconnecting = false;
		hasReached = healing = healingSelf = false;
		releaseRecipient();
	}

	private void updateRecipient(long tick) {
		boolean valid = validRecipient(target);
		int state = BloodRules.seed_recipient(tick, pausedAt, RECIPIENT_GRACE, valid, charged);
		if (state < 0) {
			finish(charged);
			return;
		}
		boolean clear = withinReach(target);
		switch (BloodRules.heal_contact(pausedAt, charged, clear)) {
			case -1 -> {
				pausedAt = tick;
				hasReached = healing = healingSelf = false;
				releaseRecipient();
			}
			case 1, 2 -> {
				location = GeneralMethods.getBendingEye(player);
				reconnecting = charged;
				pausedAt = -1;
			}
		}
	}

	private void retract(long tick) {
		Location eye = player.getEyeLocation();
		Vector toward = location.toVector().subtract(eye.toVector());
		double distance = toward.length();
		double[] delta = {toward.getX(), toward.getY(), toward.getZ()};
		toward = BloodRules.seed_retract(tick - pausedAt, RECIPIENT_GRACE, distance, delta)
				? new Vector(delta[0], delta[1], delta[2]) : eye.getDirection().multiply(.45);
		location = eye.clone().add(toward);
		if (!clearPath(eye, location)) location = player.getLocation().add(0, .9, 0);
		location.getWorld().spawnParticle(Particle.FALLING_WATER, location, 2, .06, .06, .06, 0);
	}

	private boolean gatherWater() {
		Location eye = GeneralMethods.getBendingEye(player);
		Location end = eye.clone().add(eye.getDirection().multiply(.8));
		WaterIntake.Status status = WaterIntake.step(this, supply, end);
		var gate2746 = BloodGate.HealingWaters_gatherWater_gate1.observe(status == WaterIntake.Status.BLOCKED);
		if (gate2746.probe == 2) gate2746 = gate2746.observe(closing);
		if (gate2746.probe == 3) gate2746 = gate2746.observe(isRemoved());
		if (gate2746.accept()) {
			remove();
			return false;
		}
		gathered = status == WaterIntake.Status.ARRIVED;
		location = gathered ? end : WaterIntake.head(this);
		return gathered;
	}

	private boolean eligible(LivingEntity candidate) {
		var policy = BloodGate.HealingWaters_eligible;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> validRecipient(candidate);
		        case 2 -> withinReach(candidate);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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
		var decision1320 = BloodGate.HealingWaters_withinReach_decision1.observe(eye.distanceSquared(center) <= range * range);
		if (decision1320.probe == 2) decision1320 = decision1320.observe(clearPath(eye, center));
		return decision1320.accept();
	}

	private boolean clearPath(Location from, Location to) {
		if (!BlockSource.loaded(from) || from.getWorld() != player.getWorld() || from.getWorld() != to.getWorld()) return false;
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		double[] fractions = new double[101];
		int samples = BloodRules.seed_trace(distance, false, fractions);
		if (samples < 0) return false;
		for (int i = 0; i <= samples; ++i) {
			Location point = from.clone().add(delta.clone().multiply(fractions[i]));
			var gate2747 = BloodGate.HealingWaters_clearPath_gate1.observe(BlockSource.loaded(point));
			if (gate2747.probe == 2) gate2747 = gate2747.observe(RegionProtection.isRegionProtected(this, point));
			if (gate2747.accept()) return false;
		}
		var decision1321 = BloodGate.HealingWaters_clearPath_decision1.observe(distance < .001);
		if (decision1321.probe == 2) decision1321 = decision1321.observe(from.getWorld().rayTraceBlocks(from, delta.normalize(), distance, org.bukkit.FluidCollisionMode.NEVER, true) == null);
		return decision1321.accept();
	}

	private boolean validSupply(Block block) {
		var policy = BloodGate.HealingWaters_validSupply;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> accessible(block);
		        case 2 -> isSource(player, block);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

    private boolean accessible(Block block) {
        var gate2748 = BloodGate.HealingWaters_accessible_gate1.observe(BlockSource.loaded(block.getLocation()));
        if (gate2748.probe == 2) gate2748 = gate2748.observe(RegionProtection.isRegionProtected(this, block.getLocation()));
        if (gate2748.probe == 3) gate2748 = gate2748.observe(closing);
        if (gate2748.probe == 4) gate2748 = gate2748.observe(isRemoved());
        if (gate2748.accept()) return false;
		var feet = player.getLocation();
		int x = feet.getBlockX() - block.getX(), y = feet.getBlockY() - block.getY(), z = feet.getBlockZ() - block.getZ();
		return BloodRules.heal_supply(x, y, z);
	}

	private boolean reachableSupply(Block block) {
		var policy = BloodGate.HealingWaters_reachableSupply;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> validSupply(block);
		        case 2 -> clearPath(block.getLocation().add(.5, 1.1, .5), player.getEyeLocation());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private Block locateSupply(Block preferred) {
		Block source = WaterSourceVolume.followUp(this, preferred, 5, 2, this::reachableSupply);
		return source != null && reachableSupply(source) && WaterSourceVolume.canDraw(this, source, 2) ? source : null;
	}

	private void heal(Player caster) {
		LivingEntity recipient = target == null ? caster : target;
		var decision1322 = BloodGate.HealingWaters_heal_decision1.observe(target == null);
		if (decision1322.probe == 2) decision1322 = decision1322.observe(eligible(recipient));
		boolean reachable = decision1322.accept();
		var decision1323 = BloodGate.HealingWaters_heal_decision2.observe(reachable);
		if (decision1323.probe == 2) decision1323 = decision1323.observe(recipient.isDead());
		if (decision1323.probe == 3) decision1323 = decision1323.observe(recipient.isValid());
		if (decision1323.probe == 4) decision1323 = decision1323.observe(RegionProtection.isRegionProtected(this, recipient.getLocation()));
		boolean allowed = decision1323.accept();
		for (int plan = BloodRules.healingtide_pulse(reachable, allowed); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case HEALINGTIDE_OP_RECHECK -> updateRecipient(getRunningTicks());
				case HEALINGTIDE_OP_RELEASE -> releaseRecipient();
				case HEALINGTIDE_OP_STOP -> healing = false;
				case HEALINGTIDE_OP_APPLY -> applyHealing(recipient);
				case HEALINGTIDE_OP_CLEANSE -> cleanse(caster, recipient);
				default -> throw new IllegalStateException("Unknown healing pulse step");
			}
		}
	}

	private void cleanse(Player caster, LivingEntity recipient) {
		int plan = BloodRules.healingtide_cleanse(recipient != caster, recipient instanceof Player);
		effects: for (PotionEffect effect : recipient.getActivePotionEffects()) {
			for (int steps = plan; steps != 0; steps >>>= 4) {
				switch (steps & 15) {
					case HEALINGTIDE_OP_CURRENT -> {
						var liveBranch715 = BloodGate.HealingWaters_cleanse_branch1.observe(closing);
						if (liveBranch715.probe == 2) liveBranch715 = liveBranch715.observe(isRemoved());
						if (liveBranch715.probe == 3) liveBranch715 = liveBranch715.observe(recipient != (target == null ? caster : target));
						if (liveBranch715.accept()) return;
					}
					case HEALINGTIDE_OP_REACH -> { if (!eligible(recipient)) return; }
					case HEALINGTIDE_OP_NEGATIVE -> {
						if (!ElementalAbility.isNegativeEffect(effect.getType())) continue effects;
					}
					case HEALINGTIDE_OP_SMOKE -> {
						var gate2749 = BloodGate.HealingWaters_cleanse_gate1.observe(PotionEffectType.BLINDNESS.equals(effect.getType()));
						if (gate2749.probe == 2) gate2749 = gate2749.observe(Smokescreen.getBlindedTimes().containsKey(((Player) recipient).getName()));
						if (gate2749.accept()) continue effects;
					}
					case HEALINGTIDE_OP_STRIP -> recipient.removePotionEffect(effect.getType());
					default -> throw new IllegalStateException("Unknown healing cleanse step");
				}
			}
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
			int strength = BloodRules.seed_regeneration(current != null, current != null && current.equals(owned),
					current == null ? -1 : current.getAmplifier(), sources.values().stream().mapToInt(Integer::intValue).toArray());
			if (strength == -3) owned = null;
			if (strength < -1) return;
			applying = true;
			try {
				if (current != null) recipient.removePotionEffect(PotionEffectType.REGENERATION);
				owned = null;
				var gate2750 = BloodGate.HealingWaters_refreshOnce_gate1.observe(refreshPending);
				if (gate2750.probe == 2) gate2750 = gate2750.observe(strength >= 0);
				if (gate2750.probe == 3) gate2750 = gate2750.observe(recipient.isValid());
				if (gate2750.probe == 4) gate2750 = gate2750.observe(recipient.isDead());
				if (gate2750.probe == 5) gate2750 = gate2750.observe(recipient.hasPotionEffect(PotionEffectType.REGENERATION));
				if (gate2750.accept()) {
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
		var liveBranch716 = BloodGate.HealingWaters_potionChanged_branch1.observe(state != null);
		if (liveBranch716.probe == 2) liveBranch716 = liveBranch716.observe(state.applying);
		if (liveBranch716.accept()) state.owned = null;
	}

	private void releaseRecipient() {
		if (channel == null) return;
		Regeneration previous = channel;
		channel = null;
		previous.sources.remove(this);
		previous.refresh();
	}

	private void applyHealing(final LivingEntity livingEntity) {
		boolean blocked = RegionProtection.isRegionProtected(this, livingEntity.getLocation());
		int plan = BloodRules.healingtide_lease(blocked, channel != null && channel.recipient == livingEntity,
				livingEntity == player);
		for (; plan != 0; plan >>>= 4) {
			int step = plan & 15;
			switch (step) {
				case HEALINGTIDE_OP_RELEASE -> releaseRecipient();
				case HEALINGTIDE_OP_ACQUIRE -> {
					var gate2751 = BloodGate.HealingWaters_applyHealing_gate1.observe(closing);
					if (gate2751.probe == 2) gate2751 = gate2751.observe(isRemoved());
					if (gate2751.accept()) return;
					channel = channels.computeIfAbsent(livingEntity.getUniqueId(), id -> new Regeneration(livingEntity));
				}
				case HEALINGTIDE_OP_REFRESH -> {
					channel.sources.put(this, potionPotency);
					channel.refresh();
				}
				case HEALINGTIDE_OP_INTERRUPT -> {
					var gate2752 = BloodGate.HealingWaters_applyHealing_gate2.observe(closing);
					if (gate2752.probe == 2) gate2752 = gate2752.observe(isRemoved());
					if (gate2752.probe == 3) gate2752 = gate2752.observe(channel == null);
					if (gate2752.probe == 4) gate2752 = gate2752.observe(channel.recipient != livingEntity);
					if (gate2752.accept()) return;
					AirAbility.breakBreathbendingHold(livingEntity);
				}
				case HEALINGTIDE_OP_SELF, HEALINGTIDE_OP_OTHER -> {
					healing = true;
					healingSelf = step == HEALINGTIDE_OP_SELF;
				}
				default -> throw new IllegalStateException("Unknown regeneration lease step");
			}
		}
	}

	private boolean inWater(final Player player) {
		final Block block = player.getLocation().getBlock();
		var decision1324 = BloodGate.HealingWaters_inWater_decision1.observe(isWater(block));
		if (decision1324.probe == 2) decision1324 = decision1324.observe(isCauldron(block));
		if (decision1324.probe == 3) decision1324 = decision1324.observe(TempBlock.isTempBlock(block));
		return decision1324.accept();
	}

	private static Location orbit(Location center, int stage, boolean paired, int[] next, int index) {
		double angle = stage * ((2 * Math.PI) / 36);
		double[] position = {center.getX(), center.getY(), center.getZ()};
		next[index] = BloodRules.heal_orbit(stage, paired, Math.cos(angle), Math.sin(angle), position);
		return new Location(center.getWorld(), position[0], position[1], position[2]);
	}

	public void displayHealingParticlesSelf() {
		int[] next = new int[1];
		Location loc = orbit(player.getLocation().clone().add(0, 1, 0), pstage, false, next, 0);
		displayOrbitParticle(loc);
		emitLight(loc);
		pstage = next[0];
	}

	public void displayHealingParticlesOther() {
		if (target == null) return;
		Location center = target.getLocation().clone().add(0, 1, 0);
		int[] next = new int[2];
		Location point1 = orbit(center, tstage1, true, next, 0);
		Location point2 = orbit(center, tstage2, true, next, 1);
		displayOrbitParticle(point1);
		displayOrbitParticle(point2);
		emitLight(point1);
		emitLight(point2);
		tstage1 = next[0];
		tstage2 = next[1];
	}

	private void displayOrbitParticle(Location point) {
		double[] width = new double[1];
		int style = BloodRules.heal_drops(getRunningTicks(), charged, chargeTime, width);
		Particle particle = switch (style) {
			case -2 -> Particle.HAPPY_VILLAGER;
			case -1 -> Particle.SPLASH;
			default -> Particle.DRIPPING_WATER;
		};
		point.getWorld().spawnParticle(particle, point, style < 0 ? 1 : style, width[0], width[0], width[0], 0);
	}

	public void displayHealingWater(final LivingEntity target) {
		final Location targetLoc = target.getBoundingBox().getCenter().toLocation(target.getWorld());
		if (location.getWorld() != targetLoc.getWorld()) return;
		Vector delta = targetLoc.toVector().subtract(location.toVector());
		double distance = delta.length();
		var gate2753 = BloodGate.HealingWaters_displayHealingWater_gate1.observe(target != player);
		if (gate2753.probe == 2) gate2753 = gate2753.observe(clearPath(location, targetLoc));
		if (gate2753.accept()) {
			location = GeneralMethods.getBendingEye(player);
			hasReached = false;
			releaseRecipient();
			return;
		}
		double[] motion = {delta.getX(), delta.getY(), delta.getZ()};
		boolean release = BloodRules.heal_stream(distance, target != player, hasReached, motion);
		location.add(motion[0], motion[1], motion[2]);
		if (release) releaseRecipient();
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
			if ((BloodRules.heal_finish(paidFinite, charged, applyCooldown, bottle) & 1) != 0) this.bPlayer.addCooldown(this);
		} finally {
			try {
				WaterSourceVolume.releasePortable(this);
				releaseRecipient();
				if ((BloodRules.heal_finish(paidFinite, charged, applyCooldown, bottle) & 2) != 0) {
					this.bottle = false;
					var gate2754 = BloodGate.HealingWaters_finish_gate1.observe(player.isDead());
					if (gate2754.probe == 2) gate2754 = gate2754.observe(player.isOnline());
					if (gate2754.probe == 3) gate2754 = gate2754.observe(this.origin.getWorld().equals(player.getWorld()));
					if (gate2754.probe == 4) gate2754 = gate2754.observe(RegionProtection.isRegionProtected(this, player.getLocation()));
					if (gate2754.accept()) {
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
		return com.projectsevenhavens.util.BloodCatalog.HealingWaters.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.HealingWaters.isHarmlessAbility;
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
