package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.interaction.EffectTravel;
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
import com.projectsevenhavens.spirit.ability.dark.DarkInputs;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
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
	private long releasedAt = -1;
    private org.bukkit.World castWorld;
    private boolean closing;
    private static final int SPIKES = 6;
    private final SpiritShards spikes = new SpiritShards(SPIKES, SpiritPalette.DARK);
    public boolean holding() { return isStarted() && releasedAt < 0 && !closing && !isRemoved(); }
    public void release() {
        if (!holding()) return;
        releasedAt = getRunningTicks();
        spikes.close();
        bPlayer.addCooldown(this);
    }
	private double size;
    private final java.util.Set<java.util.UUID> contacted = new java.util.HashSet<>();
	private int rotation;

	public Nightmare(Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || !com.projectsevenhavens.spirit.ability.dark.DarkInputs.canHoldField(player)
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
		if (!com.projectsevenhavens.spirit.ability.dark.DarkInputs.begin(this, 256)) return;
		player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_AMBIENT, 2F, .5F);
    }

    private void expand() {
        double previous = size;
        size = EffectTravel.reach(getRunningTicks(), .8, Math.clamp(radius, 0, 16));
        if (size <= previous || entities.size() >= 64) return;
        double reach = size;
        Location center = player.getLocation();
        var candidates = castWorld.getNearbyEntities(center, reach, reach, reach).stream()
                .filter(LivingEntity.class::isInstance)
                .sorted(java.util.Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(center.toVector())))
                .toList();
        for (Entity entity : candidates) {
			if (isRemoved() || entities.size() == 64) break;
			if (entity instanceof LivingEntity living && SpiritFieldTargets.overlapsCircle(center, reach, living.getBoundingBox())
					&& (previous <= 0 || !SpiritFieldTargets.overlapsCircle(center, previous, living.getBoundingBox()))
                    && eligible(living) && contacted.add(living.getUniqueId())) {
				double health = living.getHealth() + living.getAbsorptionAmount();
                if (damage > 0 && DamageHandler.damageEntityConfirmed(living, damage, this)
                        && living.getHealth() + living.getAbsorptionAmount() < health) entities.add(living);
			}
		}
	}

	private boolean eligible(LivingEntity victim) {
		return victim.getWorld() == castWorld && player.getWorld() == castWorld
				&& DarkInputs.visibleOpponent(this, victim, player.getEyeLocation());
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
		
        boolean expanding = size < Math.clamp(radius, 0, 16);
        if (expanding) expand();
        if (closing) return;
        if (expanding || holding() && player.isSneaking()) animateNightmare();
		if (holding() && player.isSneaking()) {
			if (getRunningTicks() >= 200) { remove(); return; }
			Methods.spawnParticle(Particle.WITCH, player.getLocation().add(0, 1, 0), 5, .2F, .2F, .2F, .1F);
			return;
		}
		release();
		if (closing) return;
		long releaseAge = getRunningTicks() - releasedAt;
		if (releaseAge >= Math.clamp(config.getLong(path + "CurseDuration", effectDuration) / 50, 1L, 1200L)) { remove(); return; }
		for (Entity entity : entities) {
			LivingEntity victim = (LivingEntity) entity;
			if (closing) return;
			if (victim.getWorld() != castWorld || player.getWorld() != castWorld
					|| victim.getLocation().distanceSquared(player.getLocation()) > 128 * 128
					|| !DarkInputs.visibleOpponent(this, victim, player.getLocation().add(0, 1, 0))) continue;
			Methods.spawnParticle(Particle.WITCH, victim.getEyeLocation(), 5, .2F, .2F, .2F, .1F);
			GeneralMethods.displayColoredParticle("48217A", victim.getEyeLocation(), 3, .2F, .2F, .2F);
			if (releaseAge % 2 == 0) {
				for (PotionEffectType effect : negativeEffects) {
					if (closing || player.getWorld() != castWorld
							|| !DarkInputs.opponent(this, victim)) break;
					victim.addPotionEffect(new PotionEffect(effect, potionDuration, effectPower));
				}
			}
		}
	}
	@Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        spikes.close();
        if (isStarted() && releasedAt < 0) bPlayer.addCooldown(this);
        super.remove();
    }
    private void animateNightmare() {
		rotation++;
		
		for (int i = -180; i < 180; i += 10) {
			Location playerLoc = player.getLocation();
			
	        double angle = i * 3.141592653589793D / 180.0D;
	        double x = size * Math.cos(angle + rotation);
	        double z = size * Math.sin(angle + rotation);
	        
	        Location loc = playerLoc.clone();
	        
	        loc.add(x, 0, z);
	        if (!GeneralMethods.isRegionProtectedFromBuild(this, loc)) GeneralMethods.displayColoredParticle("48217A", loc);
    	}
        // Keep the taller points moving slowly around the expanding particle ring.
        Location center = player.getLocation();
        for (int i = 0; i < SPIKES && holding(); i++) {
            double angle = i * Math.TAU / SPIKES - rotation * .035;
            float height = (float) (.18 + .12 * Math.min(1, size) + .08 * Math.sin(rotation * .18 + i * Math.PI));
            Location at = center.clone().add(size * Math.cos(angle), height * .5, size * Math.sin(angle));
            if (at.getWorld() != castWorld || at.getBlockY() < castWorld.getMinHeight() || at.getBlockY() >= castWorld.getMaxHeight()
                    || !castWorld.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                    || !castWorld.getWorldBorder().isInside(at) || GeneralMethods.isRegionProtectedFromBuild(this, at)) {
                spikes.hide(i);
                continue;
            }
            spikes.place(i, at, SpiritPalette.DARK.segment(i), .095F, height, .14F, -angle, .35);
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
