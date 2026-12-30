package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import org.bukkit.Location;
import com.projectsevenhavens.util.BloodRules;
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
		
		var gate1820 = BloodGate.LightBeam_LightBeam_gate1.observe(player != null);
		if (gate1820.probe == 2) gate1820 = gate1820.observe(player.isSneaking());
		if (gate1820.probe == 3) gate1820 = gate1820.observe(beam.retainsOrigin());
		if (gate1820.accept()) {
			SpiritBeam.startIfAvailable(this, this::start);
		}
	}

	@Override
	public void progress() {
        boolean online = player.isOnline();
        var decision881 = BloodGate.LightBeam_progress_decision1.observe(online);
        if (decision881.probe == 2) decision881 = decision881.observe(player.isDead());
        boolean alive = decision881.accept();
        var decision882 = BloodGate.LightBeam_progress_decision2.observe(alive);
        if (decision882.probe == 2) decision882 = decision882.observe(player.isSneaking());
        boolean held = decision882.accept();
        var decision883 = BloodGate.LightBeam_progress_decision3.observe(held);
        if (decision883.probe == 2) decision883 = decision883.observe(beam.retainsOrigin());
        boolean anchored = decision883.accept();
        var decision884 = BloodGate.LightBeam_progress_decision4.observe(anchored);
        if (decision884.probe == 2) decision884 = decision884.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        boolean allowed = decision884.accept();
        if (!BloodRules.beam_channel(online, alive, held, anchored, allowed, allowed ? getRunningTicks() : 0L, duration)) {
            remove();
            return;
        }
        createBeam();
	}
	

	private void createBeam() {
		beam.advance(range, damage, SpiritModule.getConfig().getDouble(path + "Width", BloodTuning.Read_LightBeam_Width));
	}

	@Override
	public void remove() {
		var gate1821 = BloodGate.LightBeam_remove_gate1.observe(closing);
		if (gate1821.probe == 2) gate1821 = gate1821.observe(isRemoved());
		if (gate1821.accept()) return;
		closing = true;
		try {
			beam.close();
			boolean started = isStarted();
			if (BloodRules.beam_charge_exit(started, false, started && bPlayer.isOnCooldown(this))) bPlayer.addCooldown(this);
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
        return com.projectsevenhavens.util.BloodCatalog.LightBeam.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightBeam.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightBeam.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.LightBeam.isSneakAbility;
    }
}
