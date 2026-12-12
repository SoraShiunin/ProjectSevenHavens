package com.projectsevenhavens.spirit.ability.dark.combo;

import java.util.ArrayList;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class Nightmare extends DarkAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Combo.Nightmare.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	
	private PotionEffectType[] negativeEffects = new PotionEffectType[] {
			PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA,
			PotionEffectType.SLOWNESS, PotionEffectType.MINING_FATIGUE, PotionEffectType.WEAKNESS,
			PotionEffectType.UNLUCK };
	
	private long cooldown;
	private double radius;
	private long effectDuration;
	private int effectPower;
	private int potionDuration;
	private double damage;
	private boolean enabled;
	
	private int count;
	private int releaseAge = -1;
    private org.bukkit.World castWorld;
    private boolean released, closing;
    public boolean holding() { return !released && !closing && !isRemoved(); }
    public void release() { released = true; }
	private double size;
	private int rotation;
	private long time;
	private boolean charged;
	
	Random rand = new Random();

	public Nightmare(Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || hasAbility(player, Nightmare.class)
                || getAbilities(Nightmare.class).size() >= 256 || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = config.getDouble(path + "Radius");
		effectDuration = config.getInt(path + "EffectDuration");
		effectPower = Math.clamp(config.getInt(path + "EffectAmplifier"), 0, 10);
		damage = config.getDouble(path + "Damage");
		
		potionDuration = (int) Math.clamp(effectDuration / 50, 1L, 1200L);
		
        castWorld = player.getWorld();
        if (!Double.isFinite(radius)) return;
		start();
		if (!isStarted() || isRemoved()) return;
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 2F, .5F);
		double reach = Math.clamp(radius, 0, 16);
        for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), reach, reach, reach)) {
			if (isRemoved() || entities.size() == 64) break;
			if (entity instanceof LivingEntity living && eligible(living)) {
				double health = living.getHealth() + living.getAbsorptionAmount();
                if (damage > 0 && DamageHandler.damageEntityConfirmed(living, damage, this)
                        && living.getHealth() + living.getAbsorptionAmount() < health) entities.add(living);
			}
		}
	}

	private boolean eligible(LivingEntity victim) {
		return com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, victim) && player.hasLineOfSight(victim);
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
		return "Nightmare";
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			remove();
			return;
		}
		
		if (holding() && player.isSneaking()) {
			if (getRunningTicks() >= 200) { remove(); return; }
			animateNightmare();
			Methods.spawnParticle(Particle.WITCH, player.getLocation().add(0, 1, 0), 5, .2F, .2F, .2F, .1F);
			return;
		}
		release();
		releaseAge++;
		if (releaseAge >= Math.clamp(config.getLong(path + "CurseDuration", effectDuration) / 50, 1L, 1200L)) { remove(); return; }
		for (Entity entity : entities) {
			LivingEntity victim = (LivingEntity) entity;
			if (!eligible(victim) || victim.getLocation().distanceSquared(player.getLocation()) > 128 * 128) continue;
			Methods.spawnParticle(Particle.WITCH, victim.getEyeLocation(), 5, .2F, .2F, .2F, .1F);
			GeneralMethods.displayColoredParticle("48217A", victim.getEyeLocation(), 3, .2F, .2F, .2F);
			if (releaseAge % 2 == 0) {
				for (PotionEffectType effect : negativeEffects) victim.addPotionEffect(new PotionEffect(effect, potionDuration, effectPower));
			}
		}
	}
	@Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        if (isStarted()) bPlayer.addCooldown(this);
        super.remove();
    }
    private void animateNightmare() {
		rotation++;
	
		size = Math.min(Math.clamp(radius, 0, 16), size + .1);
		
		for (int i = -180; i < 180; i += 10) {
			Location playerLoc = player.getLocation();
			
	        double angle = i * 3.141592653589793D / 180.0D;
	        double x = size * Math.cos(angle + rotation);
	        double z = size * Math.sin(angle + rotation);
	        
	        Location loc = playerLoc.clone();
	        
	        loc.add(x, 0, z);
	        if (!GeneralMethods.isRegionProtectedFromBuild(this, loc)) GeneralMethods.displayColoredParticle("48217A", loc);
    	}
	}

	@Override
	public Object createNewComboInstance(Player player) {
		return new Nightmare(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		ArrayList<AbilityInformation> combo = new ArrayList<>();
		combo.add(new AbilityInformation("Intoxicate", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Onslaught", ClickType.SHIFT_UP));
		combo.add(new AbilityInformation("Onslaught", ClickType.LEFT_CLICK));
		combo.add(new AbilityInformation("Shackle", ClickType.SHIFT_DOWN));
		return combo;
	}
    @Override
    public boolean isEnabled() {
        return SpiritModule.getConfig().getBoolean(path + "Enabled", true);
    }

	@Override
	public String getAbilityType() {
		return OFFENSE;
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
