package com.projectsevenhavens.spirit.ability.dark;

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
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class DarkBeamCharge extends DarkAbility implements SpiritBeam.Held {
	
	private static String path = "Abilities.Spirits.DarkSpirit.DarkBeam.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private final long chargeTicks;
	private final SpiritBeam.CastOrigin origin;
	private final SpiritShards shards = new SpiritShards(6, SpiritPalette.DARK);
	private boolean launching;
    private int phase;
	private long cooldown;
	
	public boolean charged;
	
	private boolean closing;

	@Override
	public SpiritBeam.CastOrigin beamOrigin() { return origin; }

	@Override
	public void remove() {
		var gate1675 = BloodGate.DarkBeamCharge_remove_gate1.observe(closing);
		if (gate1675.probe == 2) gate1675 = gate1675.observe(isRemoved());
		if (gate1675.accept()) return;
		closing = true;
		shards.close();
		super.remove();
	}

	public DarkBeamCharge(Player player) {
		super(player);
		
		long configuredCharge = config.getLong(path + "ChargeTime");
		chargeTicks = configuredCharge <= 0 ? 0 : CastTiming.ticksFromMillis(configuredCharge);
		cooldown = config.getLong(path + "Cooldown");
		origin = SpiritBeam.CastOrigin.take(player);
		var liveBranch543 = BloodGate.DarkBeamCharge_open_branch1.observe(origin != null);
		if (liveBranch543.probe == 2) liveBranch543 = liveBranch543.observe(origin.owns(this, "DarkBeam"));
		if (liveBranch543.accept()) {
			SpiritBeam.startIfAvailable(this, () -> start(false));
		}
	}
	
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.DarkBeam.Enabled");
    }
    
	@Override
	public boolean isHiddenAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DarkBeamCharge.isHiddenAbility;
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
		return "DarkBeamCharge";
	}

	@Override
	public boolean isExplosiveAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DarkBeamCharge.isExplosiveAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DarkBeamCharge.isHarmlessAbility;
	}

	@Override
	public boolean isIgniteAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DarkBeamCharge.isIgniteAbility;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.DarkBeamCharge.isSneakAbility;
	}

	private boolean canContinue() {
		phase = BloodRules.shade_charge(getRunningTicks(), chargeTicks, isStarted(), isRemoved(), launching);
        var decision844 = BloodGate.DarkBeamCharge_canContinue_decision1.observe(phase >= 0);
        if (decision844.probe == 2) decision844 = decision844.observe(origin != null);
        if (decision844.probe == 3) decision844 = decision844.observe(origin.owns(this, "DarkBeam"));
        if (decision844.probe == 4) decision844 = decision844.observe(player.isOnline());
        if (decision844.probe == 5) decision844 = decision844.observe(player.isDead());
        if (decision844.probe == 6) decision844 = decision844.observe(player.isSneaking());
        if (decision844.probe == 7) decision844 = decision844.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision844.probe == 8) decision844 = decision844.observe(bPlayer.canBendIgnoreBinds(CoreAbility.getAbility("DarkBeam")));
        return decision844.accept();
	}

	/** Recheck the owning slot and charge age at the actual punch, not one tick earlier. */
	public boolean launch() {
		var gate1676 = BloodGate.DarkBeamCharge_launch_gate1.observe(canContinue());
		if (gate1676.probe == 2) gate1676 = gate1676.observe(phase == 0);
		if (gate1676.probe == 3) gate1676 = gate1676.observe("DarkBeam".equalsIgnoreCase(bPlayer.getBoundAbilityName()));
		if (gate1676.accept()) return false;
		launching = true;
		remove();
		final DarkBeam beam = new DarkBeam(player, origin);
		var decision845 = BloodGate.DarkBeamCharge_launch_decision1.observe(beam.isStarted());
		if (decision845.probe == 2) decision845 = decision845.observe(beam.isRemoved());
		return decision845.accept();
	}

	@Override
	public void progress() {
		if (!canContinue()) {
			remove();
			return;
		}
		charged = phase > 0;
		ChargeParticles.gather(player.getLocation().add(0, .95, 0), getRunningTicks(), chargeTicks,
				charged, 5, at -> Methods.spawnParticle(charged ? Particle.WITCH : Particle.PORTAL,
						at, 1, .02, .02, .02, .05));
		shards.beamCharge(this, chargeTicks);
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.OFFENSE;
	}
}
