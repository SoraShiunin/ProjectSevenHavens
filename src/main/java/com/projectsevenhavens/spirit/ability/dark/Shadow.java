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
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Shadow extends DarkAbility {
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private boolean closing, blinking;
    private final SpiritConcealment concealment = new SpiritConcealment();

	
	private static String path = "Abilities.Spirits.DarkSpirit.Shadow.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private long durationTicks;
	private long duration;
	private double collisionRadius;
	private double range;
	
	public boolean isShadow;
	
	private Location location;
	
	public Shadow(Player player) {
		super(player);
		
		if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Shadow.class) || getAbilities(Shadow.class).size() >= 256) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		duration = config.getLong(path + "Duration");
		collisionRadius = config.getDouble(path + "CollisionRadius");
		range = config.getDouble(path + "TeleportRange");
		
		durationTicks = Math.clamp(Math.round(duration / 50.0), 1, 1200);
		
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

    private boolean live() {
        return !closing && isStarted() && !isRemoved() && player.isOnline() && !player.isDead()
                && binding.valid(this) && getRunningTicks() <= durationTicks && bPlayer.canBendIgnoreBindsCooldowns(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    // Also handle a tap that finishes before the first progress tick.
    void release() {
        if (closing || blinking || isRemoved()) return;
        blinking = true;
        try {
            if (live() && !isRemoved() && Methods.blink(player, this, range))
                Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 20, .2F, .8F, .2F, .1F);
        } finally {
            remove();
        }
    }

    @Override public void progress() {
        if (!live()) { remove(); return; }
        if (!player.isSneaking()) { release(); return; }
        isShadow = true;
        concealment.maintain(player);
        if (!closing) SpiritBuffs.maintain(player, this, PotionEffectType.RESISTANCE, 90);
        if (!closing) SpiritBuffs.maintain(player, this, PotionEffectType.INVISIBILITY, 2);
        if (!closing) SpiritBuffs.maintain(player, this, PotionEffectType.BLINDNESS, 0);
        if (!closing) SpiritBuffs.maintain(player, this, PotionEffectType.NIGHT_VISION, 5);
        if (closing) return;
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1F, .5F);
        Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 20, .2F, .8F, .2F, .05F);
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
                && binding.valid(this) && getRunningTicks() <= durationTicks;
    }

    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        isShadow = false;
        if (isStarted()) bPlayer.addCooldown(this);
        concealment.release(player);
        for (var type : java.util.List.of(PotionEffectType.RESISTANCE, PotionEffectType.INVISIBILITY,
                PotionEffectType.BLINDNESS, PotionEffectType.NIGHT_VISION)) SpiritBuffs.release(player, this, type);
        super.remove();
        if (player != null && player.isOnline()) Methods.spawnParticle(Particle.LARGE_SMOKE, player.getLocation(), 5, 0.2F, 0.8F, 0.2F, 0.08F);
	}
	
	@Override
	public double getCollisionRadius() {
		return collisionRadius;
	}
	
	@Override
	public void handleCollision(Collision collision) {
		if (collision.isRemovingFirst()) {
            Methods.spawnParticle(Particle.SMOKE, player.getLocation(), 5, .2F, .8F, .2F, .08F);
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
