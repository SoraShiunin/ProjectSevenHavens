package com.projectsevenhavens.spirit.ability.darkspirit.passive;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.dark.DarkInputs;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class SinisterAura extends DarkAbility implements PassiveAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Passive.SinisterAura.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private ArrayList<Location> locations = new ArrayList<Location>();
	
	private long cooldown;
	private int power;
	private int duration;
	private double range;
	private Location origin;
	
	private double size;
	private int rotation;
    private final double[] frame = new double[14], contact = new double[5];
    private double[] points = new double[54];
    private final int[] settings = new int[8];

	public SinisterAura(Player player) {
		super(player);
		
		var gate1783 = BloodGate.SinisterAura_SinisterAura_gate1.observe(bPlayer == null);
		if (gate1783.probe == 2) gate1783 = gate1783.observe(bPlayer.hasElement(SpiritElement.DARK));
		if (gate1783.accept()) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		int level = config.getInt(path + "EffectAmplifier");
        origin = player.getLocation();
        range = BloodRules.finalmalady_aura_setup(config.getDouble(path + "Range"), config.getDouble(path + "EffectDuration"), level, settings);
        power = settings[0];
        duration = settings[1];

		var gate1784 = BloodGate.SinisterAura_SinisterAura_gate2.observe(isEnabled());
		if (gate1784.probe == 2) gate1784 = gate1784.observe(Double.isFinite(range));
		if (gate1784.accept()) {
			start(false);
		}
	}
    
	@Override
	public boolean isEnabled() {
		return SpiritModule.getConfig().getBoolean(path + "Enabled");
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
		return "SinisterAura";
	}

	@Override
	public boolean isExplosiveAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SinisterAura.isExplosiveAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SinisterAura.isHarmlessAbility;
	}

	@Override
	public boolean isIgniteAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SinisterAura.isIgniteAbility;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.SinisterAura.isSneakAbility;
	}

	@Override
	public void progress() {
        Location center = player.getLocation();
        var gate1785 = BloodGate.SinisterAura_progress_gate1.observe(center.getWorld() != origin.getWorld());
        if (gate1785.probe == 2) gate1785 = gate1785.observe(center.distanceSquared(origin) > settings[2]);
        if (gate1785.probe == 3) gate1785 = gate1785.observe(player.isOnline());
        if (gate1785.probe == 4) gate1785 = gate1785.observe(player.isDead());
        if (gate1785.probe == 5) gate1785 = gate1785.observe(bPlayer.canBendPassive(this));
        if (gate1785.probe == 6) gate1785 = gate1785.observe(bPlayer.canUsePassive(this));
        if (gate1785.accept()) {
            remove();
            return;
        }
        double speed = config.getDouble(path + "ExpansionSpeed", BloodTuning.Read_SinisterAura_ExpansionSpeed);
        boolean finished = BloodRules.finalmalady_aura(size, range, speed, center.distance(origin), rotation,
                Math.toRadians(1), frame);
        size = frame[0];
        rotation = (int) frame[13];
        for (int i = 2; i < 11; i++) {
            double theta = frame[i];
            Location point = center.clone().add(size * Math.cos(theta), 0, size * Math.sin(theta));
            if (!com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, point)) continue;
            if (locations.size() < (int) frame[11]) {
                // Keep coordinates packed for native contact scans. Keep the
                // original Location too, including its world and orientation.
                int offset = locations.size() * 3;
                if (offset == points.length) points = java.util.Arrays.copyOf(points, offset * 2);
                points[offset] = point.getX();
                points[offset + 1] = point.getY();
                points[offset + 2] = point.getZ();
                locations.add(point);
            }
            Methods.spawnParticle(Particle.SMOKE, point, 1, .16F, .16F, .16F, 0);
            Methods.spawnParticle(Particle.WITCH, point, 1, .16F, .16F, .16F, 0);
        }

        if (locations.isEmpty()) {
            remove();
            return;
        }

        double extent = frame[1];
        int checked = 0;
        for (Entity entity : origin.getWorld().getNearbyEntities(origin, extent, extent, extent)) {
            if (isRemoved()) return;
            if (!(entity instanceof LivingEntity target) || !DarkInputs.opponent(this, target)) continue;
            if (++checked > (int) frame[12]) break;
            Location targetCenter = target.getBoundingBox().getCenter().toLocation(target.getWorld());
            if (GeneralMethods.isRegionProtectedFromBuild(this, targetCenter)) continue;
            int index = BloodRules.haunt_contact(points, locations.size(), targetCenter.getX(), targetCenter.getY(), targetCenter.getZ(), contact);
            if (index < 0) continue;
            Location rayOrigin = locations.get(index).clone().add(0, contact[0], 0);
            var ray = new org.bukkit.util.Vector(contact[1], contact[2], contact[3]);
            if (!com.projectsevenhavens.airbending.AirMovementRoute.clear(this, rayOrigin, ray, contact[4])) continue;
            for (int i = 3; i < settings.length; i++) {
                PotionEffectType effect = switch (settings[i]) {
                    case BloodRules.GLOOM_OP_SLOWNESS -> PotionEffectType.SLOWNESS;
                    case BloodRules.GLOOM_OP_FATIGUE -> PotionEffectType.MINING_FATIGUE;
                    case BloodRules.GLOOM_OP_WEAKNESS -> PotionEffectType.WEAKNESS;
                    case BloodRules.GLOOM_OP_BLINDNESS -> PotionEffectType.BLINDNESS;
                    case BloodRules.GLOOM_OP_NAUSEA -> PotionEffectType.NAUSEA;
                    default -> throw new IllegalStateException("Unknown SinisterAura effect");
                };
                var gate1786 = BloodGate.SinisterAura_progress_gate2.observe(player.getWorld() != origin.getWorld());
                if (gate1786.probe == 2) gate1786 = gate1786.observe(DarkInputs.opponent(this, target));
                if (gate1786.accept()) break;
                target.addPotionEffect(new PotionEffect(effect, duration, power));
            }
        }
        if (finished) {
            remove();
        }
    }
	@Override
	public boolean isInstantiable() {
		return com.projectsevenhavens.util.BloodCatalog.SinisterAura.isInstantiable;
	}

	@Override
	public boolean isProgressable() {
		return com.projectsevenhavens.util.BloodCatalog.SinisterAura.isProgressable;
	}

	@Override
	public String getAbilityType() {
		return SpiritAbility.PASSIVE;
	}
}
