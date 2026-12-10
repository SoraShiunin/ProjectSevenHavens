package com.projectsevenhavens.spirit.ability.light.combo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class Sanctuary extends LightAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Combo.Sanctuary.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private PotionEffectType[] negativeEffects = new PotionEffectType[] {
			PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA, PotionEffectType.POISON,
			PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
			PotionEffectType.UNLUCK, PotionEffectType.WITHER};
	
	private long cooldown;
	private double radius;
	private long duration;
	private double damage;
	private double repel;
	private int resistanceDuration;
	private int resistancePower;
	private double effectDuration;
	
	private double size;
	private int rotation;
	private long time;
	
	private Location origin;
	private Location location;
	private Vector direction;
	Random rand = new Random();

	private Set<Entity> repelled = new HashSet<>();

	public Sanctuary(Player player) {
		super(player);

		if (!bPlayer.canBendIgnoreBinds(this)) {
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = Math.clamp(config.getDouble(path + "Radius"), 0, 24);
		duration = config.getLong(path + "Duration");
		effectDuration = config.getDouble(path + "EffectDuration");
		resistancePower = Math.clamp(config.getInt(path + "EffectAmplifier"), 0, 10);
		damage = config.getDouble(path + "Damage");
		repel = Math.clamp(config.getDouble(path + "Repel"), 0, 3);
		
		time = System.currentTimeMillis();
		origin = player.getLocation();
		
		resistanceDuration = (int) Math.clamp(Math.round(effectDuration * 20), 1, 12000);
		
		bPlayer.addCooldown(this);
		
		boolean enabled = config.getBoolean("Abilities.Spirits.LightSpirit.Combo.Sanctuary.Enabled");
		
		if (enabled) {
			start();
		}
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return origin;
	}

	@Override
	public String getName() {
		return "Sanctuary";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || GeneralMethods.isRegionProtectedFromBuild(this, origin)) {
			remove();
			return;
		}
		if (System.currentTimeMillis() > time + Math.min(60000, duration)) {
			remove();
			return;
		} else {
			sanctuary();
		}
	}
	
	private void sanctuary() {
		rotation++;
		if (size >= radius) {
			size = 0;
			origin.getWorld().playSound(origin, Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 1F, 1F);
			if (rand.nextInt(2) == 0) {
				origin.getWorld().playSound(origin, Sound.BLOCK_PORTAL_AMBIENT, 1F, 1F);
			}
			repelled.clear();
		} else {
			size += 0.3;
			for (int i = -180; i < 180; i += 90) {
		        double angle = i * 3.141592653589793D / 180.0D;
		        double x = size * Math.cos(angle + rotation);
		        double z = size * Math.sin(angle + rotation);
		        Location loc = origin.clone();
		        loc.add(x, 0, z);
		        if (GeneralMethods.isRegionProtectedFromBuild(this, loc)) continue;
                Methods.displaySpellInstantParticle(loc, 3, 0F, 0F, 0F, 0F);
		        Methods.spawnParticle(Particle.ENCHANT, loc, 3);
	    	}
			expandBarriers(size);
		}		
	}
	
	private void expandBarriers(double size) {
        Set<Entity> touched = new HashSet<>();
        for (int degrees = -180; degrees < 180; degrees += 20) {
            double angle = Math.toRadians(degrees) + rotation;
            for (int layer = 1; layer <= 3; layer++) {
                Location at = origin.clone().add(size * Math.cos(angle), layer, size * Math.sin(angle));
                if (GeneralMethods.isRegionProtectedFromBuild(this, at)) continue;
                Methods.spawnParticle(Particle.ENCHANTED_HIT, at, 3, .1F, .1F, .1F, 0F);
                if (touched.size() >= 128) continue;
                for (Entity entity : at.getWorld().getNearbyEntities(at, 2.5, 2.5, 2.5)) {
                    if (touched.size() >= 128) break;
                    if (!(entity instanceof LivingEntity living) || living == player || living.isDead()
                            || touched.contains(living) || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())) continue;
                    Vector ray = living.getBoundingBox().getCenter().subtract(at.toVector());
                    if (ray.lengthSquared() > .000001 && at.getWorld().rayTraceBlocks(at, ray, ray.length(),
                            org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
                    touched.add(living);
                    applyWave(living, at);
                }
            }
        }
    }

    private void applyWave(LivingEntity target, Location contact) {
        boolean harmful = target instanceof org.bukkit.entity.Enemy;
        if (target instanceof Player recipient) {
            BendingPlayer bender = BendingPlayer.getBendingPlayer(recipient);
            if (bender != null && bender.hasElement(SpiritElement.LIGHT)) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, resistanceDuration, resistancePower));
                for (PotionEffectType effect : negativeEffects) target.removePotionEffect(effect);
                return;
            }
            var team = player.getScoreboard().getEntryTeam(player.getName());
            if (!recipient.getWorld().getPVP() || (team != null && team.hasEntry(recipient.getName()))
                    || com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName())) return;
            harmful = bender != null && bender.hasElement(SpiritElement.DARK);
        } else if (!harmful) return;
        if (!target.hasMetadata("BendingImmunity") && !com.projectsevenhavens.util.MovementHandler.isStopped(target) && repelled.add(target)) {
            Vector push = target.getLocation().toVector().subtract(contact.toVector()).setY(.5).normalize().multiply(repel);
            GeneralMethods.setVelocity(target, target.getVelocity().add(push));
        }
        if (harmful) DamageHandler.damageEntity(target, damage, this);
    }

    @Override
	public Object createNewComboInstance(Player player) {
		return new Sanctuary(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		ArrayList<AbilityInformation> combo = new ArrayList<>();
		combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_UP));
		combo.add(new AbilityInformation("Alleviate", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Shelter", ClickType.SHIFT_UP));
		return combo;
	}

    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
    }
	@Override
	public String getAbilityType() {
		return DEFENSE;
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
