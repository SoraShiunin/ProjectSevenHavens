package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Enlightenment extends LightAbility {
	
	private static String path = "Abilities.Spirits.LightSpirit.Enlightenment.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double radius;
	private int potionPower;
	private int potionDuration;
	private float absorptionHealth;
	private double chargeTime;
	private long effectDuration;
	private double shieldRange;
	private double damage;
	private double repel;
	private boolean enableForcefield;
	
	private double size;
	private int rotation;
	private double y;
	private double time;
	private boolean charged;
    private org.bukkit.World castWorld;
    private final int castSlot;
	private double counter;
	private boolean advanced;
	private int currPoint;
	private double shieldSize;
	
	Random random = new Random();

	public Enlightenment(Player player) {
		super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		
		if (bPlayer == null || hasAbility(player, Enlightenment.class) || LightBarrier.isPreparing(player) || !bPlayer.canBend(this)) {
			return;
		}
		
		if (bPlayer.isOnCooldown(this)) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = Math.clamp(config.getDouble(path + "EnlightenRadius"), 0, 8);
		potionPower = config.getInt(path + "EffectAmplifier");
		effectDuration = config.getLong(path + "EffectDuration");
		absorptionHealth = config.getInt(path + "AbsorptionHealth");
		chargeTime = config.getDouble(path + "ChargeTime");
		enableForcefield = config.getBoolean(path + "Forcefield.Enabled");
		shieldRange = Math.clamp(config.getDouble(path + "Forcefield.ShieldRadius"), 0, 12);
		damage = config.getDouble(path + "Forcefield.Damage");
		repel = config.getDouble(path + "Forcefield.Repel");
		
		y = 0;
		
		player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.3F, 1F);
		
		potionDuration = (int) Math.clamp(effectDuration, 1, 6000) * 20;
        castWorld = player.getWorld();
		
		start(false);
	}

	@Override
	public long getCooldown() {
		return cooldown;
	}

	@Override
	public Location getLocation() {
		return player == null ? null : player.getLocation();
	}

	@Override
	public String getName() {
		return "Enlightenment";
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

    static boolean isPreparing(Player player) {
        final Enlightenment session = getAbility(player, Enlightenment.class);
        return session != null && session.isStarted() && !session.isRemoved() && !session.advanced;
    }

    private boolean ownsBlessing() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

	@Override
	public void progress() {
		
		if (player.isDead() || !player.isOnline() || player.getWorld() != castWorld
                || !ownsBlessing() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}
		
		if (player.isSneaking() && !advanced) {
			
			time += 0.05;
			
			if (time >= chargeTime) {
				charged = true;
				
				animate();
			}
			
			if (size >= radius) {
				size = 0;
			}
			
			if (size == 0) {
				player.getWorld().playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1F, 1F);
			}
			
			size += .1;
			makeCircle(player.getLocation(), size);
			for (LivingEntity recipient : recipients()) makeCircle(recipient.getLocation(), size);
		}
		if (!player.isSneaking() || advanced) {
			
			if (charged) {
				
                if (!advanced && !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) {
                    remove();
                    return;
                }
                advanced = true;
				
				if (enableForcefield) {
					shieldSize += 0.325;
					
					if (shieldSize <= shieldRange) {
						shieldBurst(player.getLocation(), shieldSize);
					}
				}
				
				counter += 0.05;
				if (counter <= 0.08) {
					enlighten();
					
					player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1F, 0.5F);
					
					Methods.spawnParticle(Particle.BLOCK, player.getLocation().add(0, 2, 0), 3, 0.2F, 0.2F, 0.2F, 0F, Material.GLOWSTONE.createBlockData());
					player.getWorld().playSound(player.getLocation().add(0, 2, 0), Sound.BLOCK_GLASS_BREAK, 1F, 1F);
				}
				
				bPlayer.addCooldown(this);
				
				if (counter >= effectDuration) {
					remove();
					return;
				}
			} else {
				remove();
				return;
			}
		}
	}
	
	private void shieldBurst(Location location, double size) {
		Location center = location.clone().add(0, size, 0);
		for (int i = 0; i < 48; i++) {
			double y = 1 - 2 * (i + .5) / 48, angle = i * 2.3999632297;
			double horizontal = Math.sqrt(1 - y * y);
			Location point = center.clone().add(size * horizontal * Math.cos(angle), size * y, size * horizontal * Math.sin(angle));
			if (!GeneralMethods.isRegionProtectedFromBuild(this, point)) Methods.displaySpellInstantParticle(point, 1, 0, 0, 0, 0);
		}
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(center, size + 2.85)) {
			if (!(entity instanceof LivingEntity living) || living.equals(player) || living.isDead()
					|| GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())) continue;
			boolean dark = living instanceof org.bukkit.entity.Monster;
			if (living instanceof Player p) {
				BendingPlayer profile = BendingPlayer.getBendingPlayer(p);
				dark = profile != null && profile.hasElement(SpiritElement.DARK)
						&& !com.projectsevenhavens.command.Commands.invincible.contains(p.getName());
			}
			double distance = living.getBoundingBox().getCenter().distance(center.toVector());
			if (!dark || Math.abs(distance - size) > 1.85 || !Methods.canTargetOpponent(player, living, this)) continue;
            Vector path = living.getBoundingBox().getCenter().subtract(center.toVector());
            if (path.lengthSquared() > .000001 && center.getWorld().rayTraceBlocks(center, path, path.length(),
                    org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
            double healthBefore = living.getHealth() + living.getAbsorptionAmount();
			if (damage > 0) DamageHandler.damageEntity(living, damage, this);
            if (living.isDead() || living.getHealth() + living.getAbsorptionAmount() >= healthBefore) continue;
			Vector push = living.getLocation().toVector().subtract(center.toVector()).add(new Vector(0, .5, 0));
			if (push.lengthSquared() > 0) GeneralMethods.setVelocity(this, living, push.normalize().multiply(Math.clamp(repel, 0, 3)));
		}
	}
	private void makeCircle(Location location, double size) {
		rotation++;
		for (int i = -180; i < 180; i += 20) {
	        double angle = i * 3.141592653589793D / 180.0D;
	        double x = size * Math.cos(angle + rotation);
	        double z = size * Math.sin(angle + rotation);
	        Location loc = location.clone();
	        loc.add(x, 0, z);
			if (!GeneralMethods.isRegionProtectedFromBuild(this, loc)) Methods.displaySpellInstantParticle(loc, 1, 0F, 0F, 0F, 0F);
    	}
	}
	
	private void animate() {
		y += 0.05;
		
		if (y >= 1.25) {
			y = 0;
		}
		
		for (int i = 0; i < 0.25; i++) {
			
			currPoint += 360 / 60;
			if (currPoint > 360) {
				currPoint = 0;
			}
			Location baseLoc = player.getLocation().clone();
			double angle = currPoint * 3.141592653589793D / 180.0D;
			double x = 1.15F * Math.cos(angle);
			double z = 1.15F * Math.sin(angle);
			Location loc = baseLoc.add(x, y, z);
			Location negLoc = baseLoc.add(-x, y, -z);

			if (!GeneralMethods.isRegionProtectedFromBuild(this, loc)) Methods.displaySpellInstantParticle(loc, 1, 0F, 0F, 0F, 0F);
			Methods.displaySpellInstantParticle(negLoc, 1, 0F, 0F, 0F, 0F);
		}
	}
	
	private List<LivingEntity> recipients() {
		List<LivingEntity> result = new ArrayList<>();
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(player.getLocation(), Math.clamp(radius, 0, 8))) {
			if (!(entity instanceof LivingEntity living) || living.equals(player) || !living.isValid() || !player.hasLineOfSight(living)
					|| GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())) continue;
			if (living instanceof Player p) {
                if (!p.isOnline() || p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE) continue;
				BendingPlayer profile = BendingPlayer.getBendingPlayer(p);
				if (profile == null || !(profile.hasElement(SpiritElement.LIGHT)
						|| profile.hasElement(SpiritElement.NEUTRAL) && !profile.hasElement(SpiritElement.DARK))) continue;
			} else if (!(living instanceof Sheep)) continue;
			result.add(living);
		}
        var center = player.getLocation();
        return result.stream().sorted(java.util.Comparator.comparingDouble(target -> center.distanceSquared(target.getLocation())))
                .limit(8).toList();
	}

	private void enlighten() {
		var nearby = recipients();
		int ticks = Math.clamp((long) potionDuration + Math.min(2, nearby.size()) * 50, 1, 120000);
		int level = Math.clamp(potionPower + (nearby.isEmpty() ? 0 : 1), 0, 255);
		addEffects(player, ticks, level);
		for (LivingEntity recipient : nearby) addEffects(recipient, ticks, Math.max(0, level - 2));
	}
	private void addEffects(LivingEntity entity, int potionDuration, int potionPower) {
		entity.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, potionDuration, potionPower));
		entity.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, potionDuration, potionPower));
		entity.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, potionDuration, potionPower));
		entity.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, potionDuration, potionPower));
		entity.addPotionEffect(new PotionEffect(PotionEffectType.CONDUIT_POWER, potionDuration, potionPower));
		entity.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, potionDuration, potionPower));
	}
	
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
    }

	@Override
	public String getAbilityType() {
		return SpiritAbility.UTILITY;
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
