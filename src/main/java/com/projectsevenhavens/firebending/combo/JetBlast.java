package com.projectsevenhavens.firebending.combo;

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
	public JetBlast(final Player player) {
		super(player);

		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreBinds(this)
				|| CoreAbility.hasAbility(player, JetBlast.class)) {
			return;
		}

		this.speed = getConfig().getDouble("Abilities.Fire.JetBlast.Speed");
		this.cooldown = getConfig().getLong("Abilities.Fire.JetBlast.Cooldown");
		this.duration = getConfig().getLong("Abilities.Fire.JetBlast.Duration");

		start(false);
		if (!isStarted() || isRemoved()) return;
		fireJet = FireJet.claimCombo(this, speed, duration, this::wakeAfterMovement);
		if (fireJet == null) {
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
		if (this.fireJet == null || !this.fireJet.hasCombo(this) || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			remove();
			return;
		}

	}

	private void wakeAfterMovement() {
		if (isRemoved() || fireJet == null || !fireJet.hasCombo(this)) return;
		final Location feet = this.player.getLocation();
		final Location tail = feet.clone().subtract(this.player.getEyeLocation().getDirection().multiply(0.5)).add(0, 0.5, 0);
		if (com.projectsevenhavens.airbending.AirMovementRoute.clear(this, feet,
		        tail.toVector().subtract(feet.toVector()), .05) && reactAt(tail)) return;
		playFirebendingParticles(tail, 8, 0.25, 0.25, 0.25);
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		if (fireJet != null) {
			fireJet.releaseCombo(this);
			bPlayer.addCooldown(getName(), cooldown);
		}
		super.remove();
	}

	@Override
	public boolean isSneakAbility() {
		return false;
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
		return false;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
