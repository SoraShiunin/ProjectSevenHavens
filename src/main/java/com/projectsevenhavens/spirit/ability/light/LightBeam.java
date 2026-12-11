package com.projectsevenhavens.spirit.ability.light;

import org.bukkit.Particle;
import org.bukkit.Location;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.spirit.ability.api.SpiritBeam;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class LightBeam extends LightAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.LightBeam.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private long duration;
	private double range;
	private double damage;
	
	private final SpiritBeam beam;
	
	private Location location;
	private Vector direction;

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
		if (isStarted() && !isRemoved() && !bPlayer.isOnCooldown(this)) bPlayer.addCooldown(this);
		beam.close();
		super.remove();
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
