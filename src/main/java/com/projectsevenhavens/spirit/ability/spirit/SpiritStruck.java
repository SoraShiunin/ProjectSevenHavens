package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.chiblocking.ChiContact;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class SpiritStruck extends SpiritAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.DAMAGE)
	private long mobDamage;
	private int effectTicks;
	private Entity target;
	private final org.bukkit.World castWorld;
	private FootRestraint hold;
	private long expires;
	private boolean committed;
	private boolean closing;

	public SpiritStruck(final Player sourceplayer, final Entity targetentity) {
		super(sourceplayer);
		castWorld = player == null ? null : player.getWorld();
		target = targetentity;
		var config = SpiritModule.getConfig();
		double range = BloodRules.statechange_reach(config.getDouble("Abilities.Spirits.Neutral.SpiritStruck.Range", BloodTuning.Read_Spirits_Neutral_SpiritStruck_Range), true);
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, SpiritStruck.class)
				|| !(target instanceof LivingEntity living) || !permitted(living)
				|| MovementHandler.isStopped(living) || !ChiContact.reachable(player, living, range, false)) return;
		effectTicks = config.getInt("Abilities.Spirits.Neutral.SpiritStruck.EffectDurationTicks", BloodTuning.Read_Spirits_Neutral_SpiritStruck_EffectDurationTicks);
		cooldown = config.getLong("Abilities.Spirits.Neutral.SpiritStruck.Cooldown");
		duration = config.getLong("Abilities.Spirits.Neutral.SpiritStruck.Duration");
		mobDamage = config.getLong("Abilities.Spirits.Neutral.SpiritStruck.MobDamage");
		beginSelection();
	}

	private boolean permitted(LivingEntity victim) {
		var gate2041 = BloodGate.SpiritStruck_permitted_gate1.observe(isRemoved());
		if (gate2041.probe == 2) gate2041 = gate2041.observe(closing);
		if (gate2041.probe == 3) gate2041 = gate2041.observe(player.isOnline());
		if (gate2041.probe == 4) gate2041 = gate2041.observe(player.isDead());
		if (gate2041.probe == 5) gate2041 = gate2041.observe(player.getWorld() != castWorld);
		if (gate2041.probe == 6) gate2041 = gate2041.observe(victim.getWorld() != castWorld);
		if (gate2041.probe == 7) gate2041 = gate2041.observe(victim.isInsideVehicle());
		if (gate2041.probe == 8) gate2041 = gate2041.observe(victim.hasMetadata("BendingMovementImmunity"));
		if (gate2041.probe == 9) gate2041 = gate2041.observe(Methods.canHarm(this, victim));
		if (gate2041.accept()) return false;
		var decision962 = BloodGate.SpiritStruck_permitted_decision1.observe(player.getLocation().distanceSquared(victim.getLocation()) <= BloodTuning.Rule_SpiritStruck_ReachSquared);
		if (decision962.probe == 2) decision962 = decision962.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		return decision962.accept();
	}

	@Override
	public void progress() {
		if (!(target instanceof LivingEntity living) || !bPlayer.canBendIgnoreBindsCooldowns(this) || !permitted(living)) {
			remove();
			return;
		}
		int phase = BloodRules.statechange_strike(hold != null, committed, getRunningTicks(), expires);
		if (phase < 0) { remove(); return; }
		if (phase == 0) {
			if (!hold.progress()) remove();
			return;
		}
		// The confirmed punch already checked melee reach. Follow the same entity after knockback.
		Location eye = player.getEyeLocation();
		var gate2042 = BloodGate.SpiritStruck_progress_gate1.observe(phase == 2);
		if (gate2042.probe == 2) gate2042 = gate2042.observe(MovementHandler.isStopped(living));
		if (gate2042.probe == 3) gate2042 = gate2042.observe(AirMovementRoute.clear(this, eye, living.getBoundingBox().getCenter().subtract(eye.toVector()), .05));
		if (gate2042.probe == 4) gate2042 = gate2042.observe(ChiContact.reachable(player, living, 128, true));
		if (gate2042.probe == 5) gate2042 = gate2042.observe(Stamina.spend(this, false));
		if (gate2042.accept()) {
			remove();
			return;
		}
		int[] effects = new int[24];
        int particles = BloodRules.ghosts_struck(player.getHealth(),
                player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue(), effects);
		committed = true;
		if (!permitted(living)) { remove(); return; }
		hold = FootRestraint.apply(living, this, () -> {});
		if (hold == null) { remove(); return; }
		if (!permitted(living)) {
			hold.close();
			remove();
			return;
		}
		expires = BloodRules.statechange_struck(getRunningTicks(), duration, !(living instanceof Player), mobDamage,
				effectTicks, effects);
		var gate2043 = BloodGate.SpiritStruck_progress_gate2.observe(effects[3] < 0);
		if (gate2043.probe == 2) gate2043 = gate2043.observe(effects[3] > 0);
		if (gate2043.probe == 3) gate2043 = gate2043.observe(DamageHandler.damageEntityConfirmed(living, mobDamage, this));
		if (gate2043.probe == 4) gate2043 = gate2043.observe(permitted(living));
		if (gate2043.accept()) { remove(); return; }
		if (living instanceof Mob mob) mob.setTarget(null);
		if (living instanceof Player victim && Suffocate.isChannelingSphere(victim)) Suffocate.remove(victim);
		if (!permitted(living)) { remove(); return; }
		boolean high = effects[2] != 0;
		for (int i = 4; effects[i] != 0; ++i) {
			int id = effects[i], ticks = effects[i + 7], level = effects[i + 14];
			PotionEffectType type = switch (Math.abs(id)) {
				case 1 -> PotionEffectType.DARKNESS;
				case 2 -> PotionEffectType.SLOWNESS;
				case 3 -> PotionEffectType.MINING_FATIGUE;
				case 4 -> PotionEffectType.WEAKNESS;
				case 5 -> PotionEffectType.WITHER;
				default -> throw new IllegalStateException("Unknown SpiritStruck effect");
			};
			if (id < 0) {
				player.addPotionEffect(new PotionEffect(type, ticks, level));
				if (!permitted(living)) { remove(); return; }
			} else {
				var liveBranch604 = BloodGate.SpiritStruck_progress_branch1.observe(affect(living, type, ticks, level));
				if (liveBranch604.probe == 2) liveBranch604 = liveBranch604.observe(id != 5);
				if (liveBranch604.accept()) return;
			}
		}
		var gate2044 = BloodGate.SpiritStruck_progress_gate3.observe(effects[1] != 0);
		if (gate2044.probe == 2) gate2044 = gate2044.observe(permitted(living));
		if (gate2044.accept()) { remove(); return; }
		Location center = living.getBoundingBox().getCenter().toLocation(castWorld);
		castWorld.playSound(center, Sound.ENTITY_ALLAY_HURT, 2, 0);
		castWorld.spawnParticle(Particle.SONIC_BOOM, center, 2, .2, .2, .2, 0);
		if (particles > 0) castWorld.spawnParticle(Particle.PORTAL, center, particles, .3, .3, .3, 0);
		if (high) castWorld.spawnParticle(Particle.ENCHANTED_HIT, center, 10, .3, .3, .3, 0);
	}

	private boolean affect(LivingEntity victim, PotionEffectType type, int ticks, int level) {
		victim.addPotionEffect(new PotionEffect(type, ticks, level));
		if (permitted(victim)) return true;
		remove();
		return false;
	}

	@Override
	public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.SpiritStruck.consumesSustainedStamina; }

	@Override
	public void remove() {
		var gate2045 = BloodGate.SpiritStruck_remove_gate1.observe(isRemoved());
		if (gate2045.probe == 2) gate2045 = gate2045.observe(closing);
		if (gate2045.accept()) return;
		closing = true;
		try {
			if (hold != null) hold.close();
		} finally {
			super.remove();
			if (committed) bPlayer.addCooldown(this);
		}
	}

	@Override
	public String getName() {
		return "SpiritStruck";
	}

	@Override
	public Location getLocation() {
		return this.target != null ? this.target.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SpiritStruck.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SpiritStruck.isHarmlessAbility;
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setTarget(final Entity target) {
		if (!isStarted()) this.target = target;
	}

	public long getDuration() {
		return this.duration;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.OFFENSE;
	}
}
