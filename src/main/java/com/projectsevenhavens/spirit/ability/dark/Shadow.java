package com.projectsevenhavens.spirit.ability.dark;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirSwipe;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterManipulation;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritConcealment;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Shadow extends DarkAbility {
    private final TemporarySpiritEffects effects = new TemporarySpiritEffects();
    private final SpiritConcealment concealment = new SpiritConcealment();

	
	private static String path = "Abilities.Spirits.DarkSpirit.Shadow.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private long time;
	private long duration;
	private double collisionRadius;
	private double range;
	
	public boolean isShadow;
	
	private Location location;
	
	public Shadow(Player player) {
		super(player);
		
		if (!bPlayer.canBend(this)) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		duration = config.getLong(path + "Duration");
		collisionRadius = config.getDouble(path + "CollisionRadius");
		range = config.getDouble(path + "TeleportRange");
		
		time = System.currentTimeMillis();
		
		start();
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
		return "Shadow";
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public void progress() {
		if (!bPlayer.canBendIgnoreBindsCooldowns(this)) {
			remove();
			return;
		}
		if (player.isSneaking()) {
			if (System.currentTimeMillis() > time + duration) {
				bPlayer.addCooldown(this);
				remove();
				return;
			} else {
				isShadow = true;
                concealment.maintain(player);

				player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, 0.5F);
				
				effects.maintain(player, PotionEffectType.RESISTANCE, 90);
				effects.maintain(player, PotionEffectType.INVISIBILITY, 2);
				effects.maintain(player, PotionEffectType.BLINDNESS, 5);
				effects.maintain(player, PotionEffectType.NIGHT_VISION, 5);
				
				Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 20, 0.2F, 0.8F, 0.2F, 0.05F);
			}
		} else {
			if (isShadow) {
				if (Methods.blink(player, this, range)) Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 20, 0.2F, 0.8F, 0.2F, 0.1F);
				bPlayer.addCooldown(this);
				remove();
				return;
			} else {
				bPlayer.addCooldown(this);
				remove();
				return;
			}
		}
	}
	
	public static void registerCollisions() {
		//Main Ability
		CoreAbility mainAbil = CoreAbility.getAbility(Shadow.class);
		
		// Small abilities
		CoreAbility fireBlast = CoreAbility.getAbility(FireBlast.class);
		CoreAbility earthBlast = CoreAbility.getAbility(EarthBlast.class);
		CoreAbility waterManip = CoreAbility.getAbility(WaterManipulation.class);
		CoreAbility torrent = CoreAbility.getAbility(Torrent.class);
		CoreAbility airSwipe = CoreAbility.getAbility(AirSwipe.class);
		CoreAbility airBlast = CoreAbility.getAbility(AirBlast.class);
		CoreAbility combustion = CoreAbility.getAbility(Combustion.class);
		CoreAbility lightning = CoreAbility.getAbility(Lightning.class);
		
		CoreAbility[] smallAbilities = { airSwipe, earthBlast, waterManip, torrent, fireBlast, airBlast, 
				combustion, lightning };
		
		for (CoreAbility smallAbil : smallAbilities) {
			ProjectSevenHavens.getCollisionManager().addCollision(new Collision(mainAbil, smallAbil, true, true));
		}
	}

    @Override
    public boolean isCollidable() {
        return protectsCaster();
    }

    public boolean protectsCaster() {
        return isStarted() && !isRemoved() && isShadow && player != null
                && player.isOnline() && !player.isDead() && player.isSneaking()
                && System.currentTimeMillis() <= time + duration;
    }

    @Override
    public void remove() {
        isShadow = false;
        concealment.release(player);
		super.remove();
		
		effects.release(player);
        Methods.spawnParticle(Particle.LARGE_SMOKE, player.getLocation(), 5, 0.2F, 0.8F, 0.2F, 0.08F);
	}
	
	@Override
	public double getCollisionRadius() {
		return collisionRadius;
	}
	
	@Override
	public void handleCollision(Collision collision) {
		if (collision.isRemovingFirst()) {
            Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 5, .2F, .8F, .2F, .08F);
            bPlayer.addCooldown(this);
        }
        super.handleCollision(collision);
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
