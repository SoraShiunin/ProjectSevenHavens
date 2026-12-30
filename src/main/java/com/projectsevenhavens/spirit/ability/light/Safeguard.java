package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import org.bukkit.potion.PotionEffectType;


import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Safeguard extends LightAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Safeguard.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private long duration;
    private final double[] ring = new double[19];
    private final int[] commands = new int[15];
	
	private org.bukkit.World castWorld;
	private static final java.util.List<PotionEffectType> GRANTS = java.util.List.of(PotionEffectType.FIRE_RESISTANCE,
            PotionEffectType.RESISTANCE, PotionEffectType.WATER_BREATHING, PotionEffectType.INVISIBILITY, PotionEffectType.GLOWING);
	private boolean closing;
	
	private PotionEffectType[] negativeEffects = new PotionEffectType[] {
			PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA, PotionEffectType.POISON,
			PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
			PotionEffectType.UNLUCK, PotionEffectType.WITHER };

    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    public Safeguard(Player player) {
		super(player);
		
		var decision906 = BloodGate.Safeguard_Safeguard_decision1.observe(bPlayer == null);
		if (decision906.probe == 2) decision906 = decision906.observe(bPlayer.canBend(this));
		if (decision906.probe == 3) decision906 = decision906.observe(hasAbility(player, Safeguard.class));
		if (decision906.probe == 4) decision906 = decision906.observe(BloodTuning.Quota_SafeguardCasts.admit(getAbilities(Safeguard.class).size()));
		if (decision906.accept()) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		duration = config.getLong(path + "Duration");
		
		castWorld = player.getWorld();
        var id = player.getUniqueId();
        var decision907 = BloodGate.Safeguard_Safeguard_decision2.observe(BloodTuning.Quota_SafeguardCasts.admit(getAbilities(Safeguard.class).size() + opening.size()));
        if (decision907.probe == 2) decision907 = decision907.observe(opening.add(id));
        if (decision907.accept()) return;
        try {
            start();
        } finally {
            opening.remove(id);
        }
        var gate1884 = BloodGate.Safeguard_Safeguard_gate1.observe(isStarted());
        if (gate1884.probe == 2) gate1884 = gate1884.observe(isRemoved());
        if (gate1884.accept()) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1F, 1F);
        }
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
		return "Safeguard";
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Safeguard.isSneakAbility;
	}

	@Override
	public void progress() {
		var decision908 = BloodGate.Safeguard_progress_decision1.observe(player.isOnline());
		if (decision908.probe == 2) decision908 = decision908.observe(player.isDead());
		if (decision908.probe == 3) decision908 = decision908.observe(castWorld != player.getWorld());
		if (decision908.probe == 4) decision908 = decision908.observe(BloodRules.day_guard(getRunningTicks(), duration, Math.PI, ring, commands));
		if (decision908.probe == 5) decision908 = decision908.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision908.probe == 6) decision908 = decision908.observe(com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
		if (decision908.accept()) {
            remove();
            return;
        }
        for (int i = 0; i < GRANTS.size(); i++) {
            if (closing) return;
            SpiritBuffs.maintain(player, this, GRANTS.get(i), commands[i]);
        }
        if (!closing) {
            animate(player);
			
			Methods.spawnParticle(Particle.ENCHANT, player.getLocation().add(0, 1, 0), commands[6], 0F, 0F, 0F, 0.1F);
			for (int i = 7; i < commands.length; i++) {
                var nEffects = negativeEffects[commands[i]];
				var gate1885 = BloodGate.Safeguard_progress_gate1.observe(closing);
				if (gate1885.probe == 2) gate1885 = gate1885.observe(player.hasPotionEffect(nEffects));
				if (gate1885.accept()) {
					player.removePotionEffect(nEffects);
				}
			}
		}
	}
	
	private void animate(Player player) {
        double y = ring[0];
        for (int i = 1; i <= commands[5]; i++) {
            Location playerLoc = player.getLocation();
            double x = 0.9 * Math.cos(ring[i]);
            double z = 0.9 * Math.sin(ring[i]);
	        Location loc = playerLoc.clone();
	        
	        loc.add(x, y, z);
	        if (!com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, loc)) {
                Methods.spawnParticle(Particle.ENCHANTED_HIT, loc, 1);
            }
    	}
	}
	
	@Override
	public void remove() {
		if (closing) return;
		closing = true;
		try {
			if (isStarted()) {
				for (var type : GRANTS) SpiritBuffs.release(player, this, type);
				bPlayer.addCooldown(this);
			}
		} finally {
			super.remove();
		}
	}


    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", BloodTuning.Read_Safeguard_Enabled);
    }
    
	@Override
	public String getAbilityType() {
		return SpiritAbility.DEFENSE;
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
