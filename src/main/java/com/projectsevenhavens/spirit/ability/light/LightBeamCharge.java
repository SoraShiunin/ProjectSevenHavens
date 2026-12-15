package com.projectsevenhavens.spirit.ability.light;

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
	private long cooldown;
	
	public boolean charged;
	
	private boolean closing;

	@Override
	public SpiritBeam.CastOrigin beamOrigin() { return origin; }

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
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
		if (origin != null && origin.owns(this, "LightBeam")) {
			SpiritBeam.startIfAvailable(this, () -> start(false));
		}
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.LightBeam.Enabled");
    }
	@Override
	public boolean isHiddenAbility() {
		return true;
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
		return true;
	}

	private boolean canContinue() {
		return isStarted() && !isRemoved() && !launching
				&& !SpiritBeam.preparationExpired(getRunningTicks(), chargeTicks)
				&& origin != null && origin.owns(this, "LightBeam")
				&& player.isOnline() && !player.isDead() && player.isSneaking()
				&& bPlayer.canBendIgnoreBinds(this)
				&& bPlayer.canBendIgnoreBinds(CoreAbility.getAbility("LightBeam"));
	}

	/** Recheck the owning slot and charge age at the actual punch, not one tick earlier. */
	public boolean launch() {
		if (!canContinue() || getRunningTicks() < chargeTicks
				|| !"LightBeam".equalsIgnoreCase(bPlayer.getBoundAbilityName())) return false;
		launching = true;
		remove();
		final LightBeam beam = new LightBeam(player, origin);
		return beam.isStarted() && !beam.isRemoved();
	}

	@Override
	public void progress() {
		if (!canContinue()) {
			remove();
			return;
		}
		boolean ready = getRunningTicks() >= chargeTicks;
		if (ready && !charged) {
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
