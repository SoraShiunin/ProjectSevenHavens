package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Location;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.spirit.ability.api.SpiritBeam;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class DarkBeam extends DarkAbility implements SpiritBeam.Held {
	
	private static String path = "Abilities.Spirits.DarkSpirit.DarkBeam.";
	FileConfiguration config = SpiritModule.getConfig();
	
	@Attribute(Attribute.COOLDOWN) private long cooldown;
	@Attribute(Attribute.DURATION) private long duration;
	@Attribute(Attribute.RANGE) private double range;
	@Attribute(Attribute.DAMAGE) private double damage;
	
	private final SpiritBeam beam;
	private boolean closing;

	@Override
	public SpiritBeam.CastOrigin beamOrigin() { return beam == null ? null : beam.origin(); }


	public DarkBeam(Player player) {
		this(player, null);
	}

	DarkBeam(Player player, SpiritBeam.CastOrigin origin) {
		super(player);
		beam = new SpiritBeam(this, true, origin);
		
		cooldown = config.getLong(path + "Cooldown");
		duration = config.getLong(path + "Duration");
		range = config.getDouble(path + "Range");
		damage = config.getDouble(path + "Damage");
		
		if (player != null && player.isSneaking() && beam.retainsOrigin()
				&& !GeneralMethods.isRegionProtectedFromBuild(this, player.getEyeLocation())) {
			SpiritBeam.startIfAvailable(this, this::start);
		}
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
		return "DarkBeam";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public void progress() {
        if (!player.isOnline() || player.isDead() || !player.isSneaking() || !beam.retainsOrigin()
                || !bPlayer.canBendIgnoreBinds(this) || getRunningTicks() >= CastTiming.ticksFromMillis(duration)) {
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
			if (isStarted()) bPlayer.addCooldown(this);
		} finally {
			super.remove();
		}
	}

	@Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.DarkBeam.Enabled");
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
