package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;


import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.spirit.ability.api.SpiritBeam;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class LightBeamCharge extends LightAbility implements SpiritBeam.Held {
	
	private static String path = "Abilities.Spirits.LightSpirit.LightBeam.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private final long chargeTicks;
	private final SpiritBeam.CastOrigin origin;
	private final SpiritShards shards = new SpiritShards(6, SpiritPalette.LIGHT);
	private boolean launching;
    private int chargePhase;
	private long cooldown;
	
	public boolean charged;
	
	private boolean closing;

	@Override
	public SpiritBeam.CastOrigin beamOrigin() { return origin; }

	@Override
	public void remove() {
		var gate1822 = BloodGate.LightBeamCharge_remove_gate1.observe(closing);
		if (gate1822.probe == 2) gate1822 = gate1822.observe(isRemoved());
		if (gate1822.accept()) return;
		closing = true;
		shards.close();
		super.remove();
	}

	public LightBeamCharge(Player player) {
		super(player);

		long configuredCharge = config.getLong(path + "ChargeTime");
		chargeTicks = configuredCharge <= 0 ? 0 : CastTiming.ticksFromMillis(configuredCharge);
		cooldown = config.getLong(path + "Cooldown");
		origin = SpiritBeam.CastOrigin.take(player);
		var liveBranch563 = BloodGate.LightBeamCharge_open_branch1.observe(origin != null);
		if (liveBranch563.probe == 2) liveBranch563 = liveBranch563.observe(origin.owns(this, "LightBeam"));
		if (liveBranch563.accept()) {
			SpiritBeam.startIfAvailable(this, () -> start(false));
		}
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.LightBeam.Enabled");
    }
	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LightBeamCharge.isHiddenAbility;
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return null;
	}

	@Override
	public String getName() {
		return "LightBeamCharge";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.LightBeamCharge.isSneakAbility;
	}

	private boolean canContinue() {
        var gate1823 = BloodGate.LightBeamCharge_canContinue_gate1.observe(isStarted());
        if (gate1823.probe == 2) gate1823 = gate1823.observe(isRemoved());
        if (gate1823.probe == 3) gate1823 = gate1823.observe(launching);
        if (gate1823.accept()) return false;
        chargePhase = BloodRules.ray_charge(getRunningTicks(), chargeTicks, charged);
        var decision885 = BloodGate.LightBeamCharge_canContinue_decision1.observe(chargePhase >= 0);
        if (decision885.probe == 2) decision885 = decision885.observe(origin != null);
        if (decision885.probe == 3) decision885 = decision885.observe(origin.owns(this, "LightBeam"));
        if (decision885.probe == 4) decision885 = decision885.observe(player.isOnline());
        if (decision885.probe == 5) decision885 = decision885.observe(player.isDead());
        if (decision885.probe == 6) decision885 = decision885.observe(player.isSneaking());
        if (decision885.probe == 7) decision885 = decision885.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision885.probe == 8) decision885 = decision885.observe(bPlayer.canBendIgnoreBinds(CoreAbility.getAbility("LightBeam")));
        return decision885.accept();
	}

	/** Recheck the owning slot and charge age at the actual punch, not one tick earlier. */
	public boolean launch() {
		var gate1824 = BloodGate.LightBeamCharge_launch_gate1.observe(canContinue());
		if (gate1824.probe == 2) gate1824 = gate1824.observe(chargePhase == 0);
		if (gate1824.probe == 3) gate1824 = gate1824.observe("LightBeam".equalsIgnoreCase(bPlayer.getBoundAbilityName()));
		if (gate1824.accept()) return false;
		launching = true;
		remove();
		final LightBeam beam = new LightBeam(player, origin);
		var decision886 = BloodGate.LightBeamCharge_launch_decision1.observe(beam.isStarted());
		if (decision886.probe == 2) decision886 = decision886.observe(beam.isRemoved());
		return decision886.accept();
	}

	@Override
	public void progress() {
		if (!canContinue()) {
			remove();
			return;
		}
		boolean ready = chargePhase > 0;
		if (chargePhase == 1) {
			Methods.displaySpellInstantParticle(player.getLocation(), 5, 0F, 0.2F, 0F, 0.05F);
		}
		charged = ready;
		ChargeParticles.gather(player.getLocation().add(0, .95, 0), getRunningTicks(), chargeTicks,
				ready, 5, at -> Methods.spawnParticle(Particle.END_ROD, at, 1));
		shards.beamCharge(this, chargeTicks);
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.OFFENSE;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}
}
