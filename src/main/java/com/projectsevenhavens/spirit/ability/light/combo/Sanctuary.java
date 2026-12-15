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
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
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
	private long durationTicks;
	
	private Location origin;
	Random rand = new Random();

	private final Set<java.util.UUID> repelled = new HashSet<>();

	public Sanctuary(Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)) {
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
		
		if (!Double.isFinite(radius) || !Double.isFinite(repel) || !Double.isFinite(damage)) return;
        durationTicks = Math.clamp(Math.round(duration / 50.0), 0, 1200);
		origin = player.getLocation();
		
		resistanceDuration = (int) Math.clamp(Math.round(effectDuration * 20), 1, 12000);
		
        if (SpiritFieldTargets.begin(this)) bPlayer.addCooldown(this);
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
		if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld()
                || !bPlayer.canBendIgnoreBindsCooldowns(this) || !SpiritFieldTargets.allowed(this, origin)) {
			remove();
			return;
		}
		if (getRunningTicks() > durationTicks) {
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
			size = Math.min(radius, size + .3);
			for (int i = -180; i < 180; i += 90) {
		        double angle = i * 3.141592653589793D / 180.0D;
		        double x = size * Math.cos(angle + rotation);
		        double z = size * Math.sin(angle + rotation);
		        Location loc = origin.clone();
		        loc.add(x, 0, z);
		        if (!SpiritFieldTargets.allowed(this, loc)) continue;
                Methods.displaySpellInstantParticle(loc, 3, 0F, 0F, 0F, 0F);
		        Methods.spawnParticle(Particle.ENCHANT, loc, 3);
	    	}
			expandBarriers(size);
		}		
	}
	
	private void expandBarriers(double size) {
        var contacts = new ArrayList<Location>(54);
        for (int degrees = -180; degrees < 180; degrees += 20) {
            double angle = Math.toRadians(degrees) + rotation;
            for (int layer = 1; layer <= 3; layer++) {
                Location at = origin.clone().add(size * Math.cos(angle), layer, size * Math.sin(angle));
                if (!SpiritFieldTargets.allowed(this, at)) continue;
                contacts.add(at);
                Methods.spawnParticle(Particle.ENCHANTED_HIT, at, 3, .1F, .1F, .1F, 0F);
            }
        }
        int applied = 0;
        var center = origin.clone().add(0, 2, 0);
        for (Entity entity : origin.getWorld().getNearbyEntities(center, size, 3.5, size)) {
            if (isRemoved() || applied >= 128) return;
            if (!(entity instanceof LivingEntity living) || !eligible(living)) continue;
            var body = living.getBoundingBox();
            // The samples overlap to cover the gaps between spokes. Never reach ahead of the visible wave.
            if (!SpiritFieldTargets.overlapsCircle(origin, size, body)) continue;
            for (var at : contacts) {
                if (!body.overlaps(org.bukkit.util.BoundingBox.of(at, 2.5, 2.5, 2.5))) continue;
                Vector ray = body.getCenter().subtract(at.toVector());
                if (!com.projectsevenhavens.airbending.AirMovementRoute.clear(this, at, ray, .05)) continue;
                applyWave(living, at);
                applied++;
                break;
            }
        }
    }

    private boolean eligible(LivingEntity target) {
        return target != player && !isRemoved() && target.isValid() && !target.isDead()
                && player.getWorld() == origin.getWorld() && target.getWorld() == origin.getWorld()
                && !(target instanceof org.bukkit.entity.ArmorStand)
                && (!(target instanceof Player p) || p.isOnline() && player.canSee(p)
                    && p.getGameMode() != org.bukkit.GameMode.SPECTATOR && p.getGameMode() != org.bukkit.GameMode.CREATIVE)
                && SpiritFieldTargets.allowed(this, target.getLocation())
                && SpiritFieldTargets.allowed(this, target.getBoundingBox().getCenter().toLocation(target.getWorld()));
    }

    private void applyWave(LivingEntity target, Location contact) {
        boolean harmful = SpiritFieldTargets.monster(target);
        if (target instanceof Player recipient) {
            BendingPlayer bender = BendingPlayer.getBendingPlayer(recipient);
            if (bender != null && bender.hasElement(SpiritElement.LIGHT)) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, resistanceDuration, resistancePower));
                for (PotionEffectType effect : negativeEffects) {
                    if (!eligible(target)) return;
                    if (target.hasPotionEffect(effect)) target.removePotionEffect(effect);
                }
                return;
            }
            harmful = bender != null && bender.hasElement(SpiritElement.DARK);
        } else if (!harmful) return;
        if (!SpiritFieldTargets.hostile(this, target)) return;
        if (!target.hasMetadata("BendingMovementImmunity") && !com.projectsevenhavens.util.MovementHandler.isStopped(target)
                && repelled.add(target.getUniqueId())) {
            Vector push = target.getLocation().toVector().subtract(contact.toVector()).setY(.5).normalize().multiply(repel);
            Vector motion = target.getVelocity().add(push);
            GeneralMethods.trySetVelocity(this, target, motion, (affected, actual) ->
                    affected == target && eligible(target) && SpiritFieldTargets.hostile(this, target)
                            && !target.hasMetadata("BendingMovementImmunity")
                            && !com.projectsevenhavens.util.MovementHandler.isStopped(target)
                            && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this, target.getLocation(), actual));
        }
        if (harmful && damage > 0 && eligible(target) && SpiritFieldTargets.hostile(this, target))
            DamageHandler.damageEntity(target, damage, this);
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
