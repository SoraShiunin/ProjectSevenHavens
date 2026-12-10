package com.projectsevenhavens.spirit.ability.spirit;

import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Vortex extends SpiritAbility {
	
	private long cooldown;
	private double radius;
	private double pull;
	private long duration;
	private int slowPower;
	private int slowDuration;
	private long effectDuration;
	
	private long time;
	private double size;
	private int rotation;
	
	private Location origin;
	private Location location;
	private Vector pullDirection;
	Random rand = new Random();

	public Vortex(Player player) {
		super(player);

		if (!bPlayer.canBendIgnoreBinds(this)) {
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
        boolean enabled = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Vortex.Enabled");
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vortex.Cooldown");
        this.radius = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vortex.Radius"), 0, 24);
        this.pull = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Vortex.Pull");
        this.duration = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Vortex.Duration");
        this.slowPower = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Vortex.EffectAmplifier"), 0, 255);
        this.effectDuration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Vortex.EffectDuration");
		
		slowDuration = (int) Math.clamp(effectDuration * 20.0, 1, 12000);
		time = System.currentTimeMillis();
		origin = player.getLocation();
		size = radius;
		
		
		
		
		
		if (enabled) {
			if (player.isSneaking()) {
			player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BELL_RESONATE, 2F, 2F);
			player.getWorld().playSound(player.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 2F, 1.5F);
			start();
            if (isStarted()) bPlayer.addCooldown(this);
			}
		}
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return location;
	}

	@Override
	public String getName() {
		return "Vortex";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld() || GeneralMethods.isRegionProtectedFromBuild(this, origin)) {
			remove();
			return;
		}
		if (System.currentTimeMillis() > time + duration) {
			remove();
			return;
		} else {
			Vortex();
		}
	}
	
	private void Vortex() {
		rotation++;
		
		if (rotation % 3 == 0) {
            int checked = 0;
			for (Entity entity : origin.getWorld().getNearbyEntities(origin, radius, radius, radius)) {
                if (++checked > 128) break;
				if (entity instanceof LivingEntity living && (entity == player || Methods.canTargetOpponent(player, living, this))) {
					if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) /*|| ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))*/) {
						continue;
					}
					if (GeneralMethods.locationEqualsIgnoreDirection(origin, entity.getLocation())) {
						continue;
					}
					//PullDirection is the direction to pull in :)
					//pullDirection = GeneralMethods.getDirection(entity.getLocation(), origin);
					pullDirection = new Vector(0, -Math.clamp(pull * 2, 0, 96), 0);
                    var event = new com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent(this, entity, pullDirection);
                    player.getServer().getPluginManager().callEvent(event);
                    if (event.isCancelled() || event.getVelocity() == null || !Double.isFinite(event.getVelocity().lengthSquared())) continue;
                    Vector velocity = event.getVelocity();
                    if (velocity.lengthSquared() > 96 * 96) velocity = velocity.clone().normalize().multiply(96);
                    entity.setVelocity(velocity);
					
					((LivingEntity) entity).addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowDuration, slowPower));
				}
			}
		}
		
		if (size <= 0) {
			size = radius;
			
			player.getWorld().playSound(origin, Sound.BLOCK_BELL_RESONATE, 2F, 1.5F);
			
			if (rand.nextInt(2) == 0) {
				origin.getWorld().playSound(origin, Sound.BLOCK_BELL_RESONATE, 2F, 1.5F);
			}
		} else {
			size -= 0.3;
            java.util.Set<java.util.UUID> marked = new java.util.HashSet<>();
			for (int i = -180; i < 180; i += 90) {
				double angle = Math.toRadians(i + rotation * 1.5); // Increase the rotation speed for a more pronounced spiral
		        //double angle = i * 3.141592653589793D / 180.0D;
		        double x = size * Math.cos(angle /*+ rotation*/);
		        double z = size * Math.sin(angle /*+ rotation*/);
		        double y = radius - size;
		        //Location loc = origin.clone();
		        Location loc = origin.clone().add(x, -y, z);
                if (GeneralMethods.isRegionProtectedFromBuild(this, loc)) continue;
		        //loc.add(x, 0, z);
                if (GeneralMethods.isRegionProtectedFromBuild(this, loc)) continue;
		        Methods.spawnParticle(Particle.SMOKE, loc, 3, 0.2F, 2.2F, 0.2F, 0F);
		        Methods.spawnParticle(Particle.SMOKE, loc, 3, 0.8F, 2.3F, 0.8F, 0F);
		        Methods.spawnParticle(Particle.ENCHANTED_HIT, loc, 3, 0.1F, 2.1F, 0.1F, 0.1F);
		    
	    	}
			for (int jer = -180; jer < 180; jer += 20) {
	        	double angle = jer * 3.141592653589793D / 180.0D;
	        	double x = size * Math.cos(angle + rotation);
	        	double z = size * Math.sin(angle + rotation);
	        	Location loc = origin.clone();
	        	loc.add(x, 0, z);
                if (GeneralMethods.isRegionProtectedFromBuild(this, loc)) continue;
			Methods.spawnParticle(Particle.ENCHANTED_HIT, loc, 1, 0.1F, 0.1F, 0.1F, 0.1F);
			}
			
			for (int j = -180; j < 180; j += 20) {
	        	double angle = Math.toRadians(j + rotation * 5);
	        	double x = size * Math.cos(angle /*+ rotation*/);
	        	double z = size * Math.sin(angle /*+ rotation*/);
	        	double y = radius - size;
	        	//Location loc = origin.clone();
	        	//loc.add(x, 0, z);
	        	Location loc = origin.clone().add(x, -y, z);
                if (GeneralMethods.isRegionProtectedFromBuild(this, loc)) continue;
			Methods.spawnParticle(Particle.ENCHANTED_HIT, loc, 3, 0.1F, 2.1F, 0.1F, 0.1F);
			Methods.spawnParticle(Particle.CURRENT_DOWN, loc, 3, 0.2F, 2.4F, 0.2F, 0.1F);
	        	
	        	for (Entity entity : GeneralMethods.getEntitiesAroundPoint(loc, 1.5)) {
					if (entity instanceof LivingEntity && marked.size() < 128) {
						if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) {
							continue;
						}
                        if (!marked.add(entity.getUniqueId())) continue;
						Methods.spawnParticle(Particle.ENCHANTED_HIT, entity.getLocation(), 5, 0.3F, 0.3F, 0.3F, 0.05F);
					}
				}
	        }
		}
	}


    @Override
    public String getAbilityType() {
        return UTILITY;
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

}
