package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;

public class JetBlast extends FireAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;

	private FireJet fireJet;
	private final double[] wakePosition = new double[3];
	public JetBlast(final Player player) {
		super(player);

		var gate1422 = BloodGate.JetBlast_JetBlast_gate1.observe(this.bPlayer == null);
		if (gate1422.probe == 2) gate1422 = gate1422.observe(this.bPlayer.canBendIgnoreBinds(this));
		if (gate1422.probe == 3) gate1422 = gate1422.observe(CoreAbility.hasAbility(player, JetBlast.class));
		if (gate1422.accept()) {
			return;
		}

		this.speed = getConfig().getDouble("Abilities.Fire.JetBlast.Speed");
		this.cooldown = getConfig().getLong("Abilities.Fire.JetBlast.Cooldown");
		this.duration = getConfig().getLong("Abilities.Fire.JetBlast.Duration");

		start(false);
		if (BloodRules.combojet_owner(0, isStarted() && !isRemoved(), false) != BloodRules.COMBOJET_OP_CLAIM) return;
		fireJet = FireJet.claimCombo(this, speed, duration, this::wakeAfterMovement);
		if (BloodRules.combojet_owner(BloodRules.COMBOJET_OP_CLAIM, true, fireJet != null) == BloodRules.COMBOJET_OP_REMOVE) {
			remove();
			return;
		}
		this.playExplosion();
	}

	private void playExplosion() {
		final float spread = 0F;
		final Location center = this.player.getLocation().add(0, .4, 0);
		this.player.getWorld().spawnParticle(Particle.EXPLOSION, center, 1, spread, spread, spread, 0, null, true);
		this.player.getWorld().playSound(this.player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1, 0.5F);
		ExplosionDebris.burst(this, center, getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.OCHRE_FROGLIGHT);
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new JetBlast(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Fire.JetBlast.Combination"));
	}

	@Override
	public void progress() {
		var decision754 = BloodGate.JetBlast_progress_decision1.observe(fireJet != null);
		if (decision754.probe == 2) decision754 = decision754.observe(fireJet.hasCombo(this));
		boolean linked = decision754.accept();
		var decision755 = BloodGate.JetBlast_progress_decision2.observe(linked);
		if (decision755.probe == 2) decision755 = decision755.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		boolean clear = decision755.accept();
		if (BloodRules.combojet_owner(BloodRules.COMBOJET_OP_WATCH, clear, linked) == BloodRules.COMBOJET_OP_REMOVE) remove();
	}

	private void wakeAfterMovement() {
		var gate1423 = BloodGate.JetBlast_wakeAfterMovement_gate1.observe(isRemoved());
		if (gate1423.probe == 2) gate1423 = gate1423.observe(fireJet == null);
		if (gate1423.probe == 3) gate1423 = gate1423.observe(fireJet.hasCombo(this));
		if (gate1423.accept()) return;
		final Location feet = this.player.getLocation();
		final var look = this.player.getEyeLocation().getDirection();
		BloodRules.fire_wake(feet.getX(), feet.getY(), feet.getZ(), look.getX(), look.getY(), look.getZ(), wakePosition);
		final Location tail = feet.clone();
		tail.setX(wakePosition[0]);
		tail.setY(wakePosition[1]);
		tail.setZ(wakePosition[2]);
		var gate1424 = BloodGate.JetBlast_wakeAfterMovement_gate2.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, feet, tail.toVector().subtract(feet.toVector()), .05));
		if (gate1424.probe == 2) gate1424 = gate1424.observe(reactAt(tail));
		if (gate1424.accept()) return;
		playFirebendingParticles(tail, 8, 0.25, 0.25, 0.25);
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
		return com.projectsevenhavens.util.BloodCatalog.JetBlast.isSneakAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "JetBlast";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.JetBlast.isHarmlessAbility;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
