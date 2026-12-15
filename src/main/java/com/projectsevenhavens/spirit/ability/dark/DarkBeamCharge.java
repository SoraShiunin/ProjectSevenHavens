package com.projectsevenhavens.spirit.ability.dark;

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

	public DarkBeamCharge(Player player) {
		super(player);
		
		long configuredCharge = config.getLong(path + "ChargeTime");
		chargeTicks = configuredCharge <= 0 ? 0 : CastTiming.ticksFromMillis(configuredCharge);
		cooldown = config.getLong(path + "Cooldown");
		origin = SpiritBeam.CastOrigin.take(player);
		if (origin != null && origin.owns(this, "DarkBeam")) {
			SpiritBeam.startIfAvailable(this, () -> start(false));
		}
	}
	
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.DarkBeam.Enabled");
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
		return "DarkBeamCharge";
	}

	@Override
	public boolean isExplosiveAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		return false;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	private boolean canContinue() {
		return isStarted() && !isRemoved() && !launching
				&& !SpiritBeam.preparationExpired(getRunningTicks(), chargeTicks)
				&& origin != null && origin.owns(this, "DarkBeam")
				&& player.isOnline() && !player.isDead() && player.isSneaking()
				&& bPlayer.canBendIgnoreBinds(this)
				&& bPlayer.canBendIgnoreBinds(CoreAbility.getAbility("DarkBeam"));
	}

	/** Recheck the owning slot and charge age at the actual punch, not one tick earlier. */
	public boolean launch() {
		if (!canContinue() || getRunningTicks() < chargeTicks
				|| !"DarkBeam".equalsIgnoreCase(bPlayer.getBoundAbilityName())) return false;
		launching = true;
		remove();
		final DarkBeam beam = new DarkBeam(player, origin);
		return beam.isStarted() && !beam.isRemoved();
	}

	@Override
	public void progress() {
		if (!canContinue()) {
			remove();
			return;
		}
		charged = getRunningTicks() >= chargeTicks;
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
