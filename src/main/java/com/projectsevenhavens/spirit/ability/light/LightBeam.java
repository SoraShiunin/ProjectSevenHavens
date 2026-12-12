package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Location;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.spirit.ability.api.SpiritBeam;
import org.bukkit.entity.Player;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class LightBeam extends LightAbility implements SpiritBeam.Held {
	
	private static String path = "Abilities.Spirits.LightSpirit.LightBeam.";
	
	private long cooldown;
	private long duration;
	private double range;
	private double damage;
	
	private final SpiritBeam beam;
	private boolean closing;

	@Override
	public SpiritBeam.CastOrigin beamOrigin() { return beam == null ? null : beam.origin(); }
	
	public LightBeam(Player player) {
		this(player, null);
	}

	LightBeam(Player player, SpiritBeam.CastOrigin origin) {
		super(player);
		beam = new SpiritBeam(this, false, origin);
		
		cooldown = SpiritModule.getConfig().getLong(path + "Cooldown");
		duration = SpiritModule.getConfig().getLong(path + "Duration");
		range = SpiritModule.getConfig().getDouble(path + "Range");
		damage = SpiritModule.getConfig().getDouble(path + "Damage");
		
		if (player != null && player.isSneaking() && beam.retainsOrigin()) {
			SpiritBeam.startIfAvailable(this, this::start);
		}
	}

	@Override
	public void progress() {
        if (!player.isOnline() || player.isDead() || !player.isSneaking() || !beam.retainsOrigin()
                || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || getRunningTicks() >= CastTiming.ticksFromMillis(duration)) {
            remove();
            return;
        }
        createBeam();
	}
	

	private void createBeam() {
		beam.advance(range, damage, SpiritModule.getConfig().getDouble(path + "Width", .65));
	}

	@Override
	public void remove() {
		if (closing || isRemoved()) return;
		closing = true;
		try {
			beam.close();
			if (isStarted() && !bPlayer.isOnCooldown(this)) bPlayer.addCooldown(this);
		} finally {
			super.remove();
		}
	}

	@Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.LightBeam.Enabled");
    }

	@Override
	public String getAbilityType() {
		return OFFENSE;
	}

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return beam == null ? null : beam.getLocation();
    }

    @Override
    public String getName() {
        return "LightBeam";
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
        return false;
    }
}
