package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;

import com.projectsevenhavens.ability.util.MultiAbilityManager;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;

public class Float extends SpiritAbility {
	
	private static String path = "Abilities.Spirits.Neutral.Float.";
	FileConfiguration config = SpiritModule.getConfig();
	
    private final int castSlot;
    private final World castWorld;
	private long cooldown;
	private int floatPower;
	private int durationTicks;
	
	private boolean committed;

	public Float(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
		
		var gate1988 = BloodGate.Float_Float_gate1.observe(bPlayer == null);
		if (gate1988.probe == 2) gate1988 = gate1988.observe(bPlayer.canBend(this));
		if (gate1988.probe == 3) gate1988 = gate1988.observe(hasAbility(player, Float.class));
		if (gate1988.accept()) {
			return;
		}
		
		long recovery = SpiritModule.getConfig().getLong(path + "Cooldown");
        int[] settings = new int[2];
        cooldown = BloodRules.shade_float_settings(false, config.getLong(path + "FloatDuration", BloodTuning.Read_Float_FloatDuration),
                config.getInt(path + "FloatPower", BloodTuning.Read_Float_FloatPower), recovery, settings);
        durationTicks = settings[0];
        floatPower = settings[1];
		committed = Methods.startFloat(this);
	}


    private boolean ownsCast() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

	@Override
	public void progress() {
        int[] options = new int[2];
        int order = !committed ? 0 : BloodRules.statechange_float(false, committed, ownsCast(), player.isOnline(),
                player.isDead(), getRunningTicks(), durationTicks, options);
        var gate1989 = BloodGate.Float_progress_gate1.observe(order == 0);
        if (gate1989.probe == 2) gate1989 = gate1989.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1989.accept()) { remove(); return; }
        for (; order != 0; order >>>= 4) {
            switch (order & 15) {
                case BloodRules.STATECHANGE_OP_RENDER -> {
                    SpiritElement palette = Methods.getSpiritType(player);
                    if (palette == SpiritElement.DARK)
                        Methods.spawnParticle(Particle.WITCH, player.getLocation(), options[0], .2F, .2F, .2F, .2F);
                    else if (palette == SpiritElement.LIGHT)
                        Methods.displaySpellInstantParticle(player.getLocation(), options[0], .2F, .2F, .2F, .2F);
                    else Methods.spawnParticle(Particle.ENCHANTED_HIT, player.getLocation(), options[0], .2F, .2F, .2F, .2F);
                }
                case BloodRules.STATECHANGE_OP_BUFF -> {
                    var effectGate367 = BloodGate.Float_progress_effect1.observe(committed);
                    if (effectGate367.probe == 2) effectGate367 = effectGate367.observe(isRemoved());
                    if (effectGate367.accept()) SpiritBuffs.maintain(player, this, PotionEffectType.LEVITATION, floatPower);
                }
            }
        }
    }

    @Override public void remove() {
        int order = committed ? BloodRules.statechange_stop_float(false, true) : 0;
        committed = false;
        for (; order != 0; order >>>= 4) {
            switch (order & 15) {
                case BloodRules.STATECHANGE_OP_RELEASE -> SpiritBuffs.release(player, this, PotionEffectType.LEVITATION);
                case BloodRules.STATECHANGE_OP_COOL -> bPlayer.addCooldown(this);
            }
        }
        super.remove();
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Float_Enabled);
    }
    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Float.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Float.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Float.isIgniteAbility;
    }
    
	@Override
	public String getAbilityType() {
		return UTILITY;
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return player.getLocation();
	}

	@Override
	public String getName() {
		return "Float";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Float.isSneakAbility;
	}
}
