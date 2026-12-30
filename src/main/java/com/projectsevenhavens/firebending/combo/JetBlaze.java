package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;

public class JetBlaze extends FireAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.FIRE_TICK)
	private double fireTicks;
	private ArrayList<LivingEntity> affectedEntities;
	private final java.util.Map<java.util.UUID, Integer> lastHit = new java.util.HashMap<>();
	private int age;
	@Attribute(Attribute.DURATION)
	private long duration;

	private FireJet fireJet;
	private final double[] wakePosition = new double[3];
	public JetBlaze(final Player player) {
		super(player);

		var gate1425 = BloodGate.JetBlaze_JetBlaze_gate1.observe(this.bPlayer == null);
		if (gate1425.probe == 2) gate1425 = gate1425.observe(this.bPlayer.canBendIgnoreBinds(this));
		if (gate1425.probe == 3) gate1425 = gate1425.observe(CoreAbility.hasAbility(player, JetBlaze.class));
		if (gate1425.accept()) {
			return;
		}

		this.affectedEntities = new ArrayList<>();

		this.damage = getConfig().getDouble("Abilities.Fire.JetBlaze.Damage");
		this.duration = getConfig().getLong("Abilities.Fire.JetBlaze.Duration");
		this.speed = getConfig().getDouble("Abilities.Fire.JetBlaze.Speed");
		this.cooldown = getConfig().getLong("Abilities.Fire.JetBlaze.Cooldown");
		this.fireTicks = getConfig().getDouble("Abilities.Fire.JetBlaze.FireTicks");

		start(false);
		if (BloodRules.combojet_owner(0, isStarted() && !isRemoved(), false) != BloodRules.COMBOJET_OP_CLAIM) return;
		fireJet = FireJet.claimCombo(this, speed, duration, this::wakeAfterMovement);
		if (BloodRules.combojet_owner(BloodRules.COMBOJET_OP_CLAIM, true, fireJet != null) == BloodRules.COMBOJET_OP_REMOVE) {
			remove();
			return;
		}
		final Location center = player.getLocation().add(0, .4, 0);
		player.getWorld().spawnParticle(Particle.EXPLOSION, center, 1);
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_CREEPER_PRIMED, 1, 0.5F);
		ExplosionDebris.burst(this, center, getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK);
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new JetBlaze(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Fire.JetBlaze.Combination"));
	}

	@Override
	public void progress() {
		var decision756 = BloodGate.JetBlaze_progress_decision1.observe(fireJet != null);
		if (decision756.probe == 2) decision756 = decision756.observe(fireJet.hasCombo(this));
		boolean linked = decision756.accept();
		var decision757 = BloodGate.JetBlaze_progress_decision2.observe(linked);
		if (decision757.probe == 2) decision757 = decision757.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		boolean clear = decision757.accept();
		if (BloodRules.combojet_owner(BloodRules.COMBOJET_OP_WATCH, clear, linked) == BloodRules.COMBOJET_OP_REMOVE) remove();
	}

	private void wakeAfterMovement() {
		var gate1426 = BloodGate.JetBlaze_wakeAfterMovement_gate1.observe(isRemoved());
		if (gate1426.probe == 2) gate1426 = gate1426.observe(fireJet == null);
		if (gate1426.probe == 3) gate1426 = gate1426.observe(fireJet.hasCombo(this));
		if (gate1426.accept()) return;
		final Location feet = this.player.getLocation();
		final var look = this.player.getEyeLocation().getDirection();
		BloodRules.fire_wake(feet.getX(), feet.getY(), feet.getZ(), look.getX(), look.getY(), look.getZ(), wakePosition);
		final Location tail = feet.clone();
		tail.setX(wakePosition[0]);
		tail.setY(wakePosition[1]);
		tail.setZ(wakePosition[2]);
		var gate1427 = BloodGate.JetBlaze_wakeAfterMovement_gate2.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, feet, tail.toVector().subtract(feet.toVector()), .05));
		if (gate1427.probe == 2) gate1427 = gate1427.observe(reactAt(tail));
		if (gate1427.accept()) return;
		playFirebendingParticles(tail, 8, 0.25, 0.25, 0.25);
		int[] history = new int[lastHit.size()];
		int index = 0;
		for (int tick : lastHit.values()) history[index++] = tick;
		age = BloodRules.combojet_hits(age, history);
		var hits = lastHit.values().iterator();
		for (int expire : history) {
			hits.next();
			if (expire != 0) hits.remove();
		}
		feet.getWorld().spawnParticle(Particle.LARGE_SMOKE, tail, 3, 0.25, 0.25, 0.25, 0);
		for (var entity : feet.getWorld().getNearbyEntities(feet, 2, 2, 2)) {
			if (!fireJet.hasCombo(this)) return;
			if (!(entity instanceof LivingEntity target)) continue;
			var liveBranch414 = BloodGate.JetBlaze_wakeAfterMovement_branch1.observe(canAffectTarget(this, target));
			if (liveBranch414.probe == 2) liveBranch414 = liveBranch414.observe(BloodRules.combojet_blaze(age, lastHit.getOrDefault(target.getUniqueId(), -10)));
			if (liveBranch414.probe == 3) liveBranch414 = liveBranch414.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
			if (liveBranch414.probe == 4) liveBranch414 = liveBranch414.observe(player.hasLineOfSight(target));
			if (liveBranch414.probe == 5) liveBranch414 = liveBranch414.observe(com.projectsevenhavens.firebending.FireShield.isWithinShield(target.getLocation(), player));
			if (liveBranch414.probe == 6) liveBranch414 = liveBranch414.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, target.getLocation()));
			if (liveBranch414.accept()) continue;
			var center = target.getBoundingBox().getCenter().toLocation(feet.getWorld());
			var gate1428 = BloodGate.JetBlaze_wakeAfterMovement_gate3.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, player.getEyeLocation(), center.toVector().subtract(player.getEyeLocation().toVector()), .1));
			if (gate1428.probe == 2) gate1428 = gate1428.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, center));
			if (gate1428.probe == 3) gate1428 = gate1428.observe(com.projectsevenhavens.firebending.FireShield.isWithinShield(center, player));
			if (gate1428.probe == 4) gate1428 = gate1428.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center));
			if (gate1428.accept()) continue;
			var gate1429 = BloodGate.JetBlaze_wakeAfterMovement_gate4.observe(target instanceof Player);
			if (gate1429.probe == 2) gate1429 = gate1429.observe(player.getWorld().getPVP());
			if (gate1429.probe == 3) gate1429 = gate1429.observe(com.projectsevenhavens.command.Commands.invincible.contains(target.getName()));
			if (gate1429.accept()) continue;
			if (BendingBoardManager.isTeammate(player, target)) continue;
			double healthBefore = target.getHealth() + target.getAbsorptionAmount();
			if (!com.projectsevenhavens.util.DamageHandler.damageEntityConfirmed(target, damage, this)) continue;
			if (!fireJet.hasCombo(this)) return;
			var decision758 = BloodGate.JetBlaze_wakeAfterMovement_decision1.observe(canAffectTarget(this, target));
			if (decision758.probe == 2) decision758 = decision758.observe(target.getWorld() != feet.getWorld());
			if (decision758.probe == 3) decision758 = decision758.observe(BloodRules.combojet_confirm(target.getBoundingBox().getCenter().distanceSquared(center.toVector()), healthBefore, target.getHealth() + target.getAbsorptionAmount()));
			if (decision758.probe == 4) decision758 = decision758.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
			if (decision758.accept()) continue;
			lastHit.put(target.getUniqueId(), age);
			if (!affectedEntities.contains(target)) affectedEntities.add(target);
			if (fireTicks > 0) {
				com.projectsevenhavens.firebending.util.FireDamageTimer.ignite(this, target,
						BloodRules.fire_burn_ticks(fireTicks));
			}
		}
	}

	@Override
	public void remove() {
		int action = BloodRules.combojet_owner(BloodRules.COMBOJET_OP_END, !isRemoved(), fireJet != null);
		if (action == 0) return;
		if (action == BloodRules.COMBOJET_OP_RELEASE) {
			fireJet.releaseCombo(this);
			bPlayer.addCooldown(getName(), cooldown);
		}
		super.remove();
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.JetBlaze.isSneakAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "JetBlaze";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.JetBlaze.isHarmlessAbility;
	}

	public ArrayList<LivingEntity> getAffectedEntities() {
		return this.affectedEntities;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
