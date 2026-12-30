package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import org.bukkit.Location;
import com.projectsevenhavens.util.BloodRules;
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
		
		var gate1673 = BloodGate.DarkBeam_DarkBeam_gate1.observe(player != null);
		if (gate1673.probe == 2) gate1673 = gate1673.observe(player.isSneaking());
		if (gate1673.probe == 3) gate1673 = gate1673.observe(beam.retainsOrigin());
		if (gate1673.probe == 4) gate1673 = gate1673.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getEyeLocation()));
		if (gate1673.accept()) {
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
		return com.projectsevenhavens.util.BloodCatalog.DarkBeam.isSneakAbility;
	}

	@Override
	public void progress() {
        boolean online = player.isOnline();
        var decision840 = BloodGate.DarkBeam_progress_decision1.observe(online);
        if (decision840.probe == 2) decision840 = decision840.observe(player.isDead());
        boolean alive = decision840.accept();
        var decision841 = BloodGate.DarkBeam_progress_decision2.observe(alive);
        if (decision841.probe == 2) decision841 = decision841.observe(player.isSneaking());
        boolean held = decision841.accept();
        var decision842 = BloodGate.DarkBeam_progress_decision3.observe(held);
        if (decision842.probe == 2) decision842 = decision842.observe(beam.retainsOrigin());
        boolean anchored = decision842.accept();
        var decision843 = BloodGate.DarkBeam_progress_decision4.observe(anchored);
        if (decision843.probe == 2) decision843 = decision843.observe(bPlayer.canBendIgnoreBinds(this));
        boolean allowed = decision843.accept();
        if (!BloodRules.beam_channel(online, alive, held, anchored, allowed, allowed ? getRunningTicks() : 0L, duration)) {
            remove();
            return;
        }
        createBeam();
    }

	private void createBeam() {
		beam.advance(range, damage, SpiritModule.getConfig().getDouble(path + "Width", BloodTuning.Read_DarkBeam_Width));
	}

	@Override
	public void remove() {
		var gate1674 = BloodGate.DarkBeam_remove_gate1.observe(closing);
		if (gate1674.probe == 2) gate1674 = gate1674.observe(isRemoved());
		if (gate1674.accept()) return;
		closing = true;
		try {
			beam.close();
			if (BloodRules.beam_charge_exit(isStarted(), true, false)) bPlayer.addCooldown(this);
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
