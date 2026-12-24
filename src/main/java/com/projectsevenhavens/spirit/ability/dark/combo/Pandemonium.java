package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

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
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ClickType;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class Pandemonium extends DarkAbility implements ComboAbility {
	
	private static String path = "Abilities.Spirits.DarkSpirit.Combo.Pandemonium.";
	FileConfiguration config = SpiritModule.getConfig();
	
	private long cooldown;
	private double radius, fullRadius;
	private double pull;
	private long duration;
	private int slowPower;
	private int slowDuration;
	private long effectDuration;
	
	private long durationTicks;
	private double size;
	private int rotation;
	
	private Location origin;
	private boolean closing;
	
	private final SpiritDisplayParts shards = new SpiritDisplayParts(8);
	Random rand = new Random();

	public Pandemonium(Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this)) {
			return;
		}

		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			return;
		}
		
		cooldown = config.getLong(path + "Cooldown");
		radius = Math.clamp(config.getDouble(path + "Radius"), 0, 24);
		pull = config.getDouble(path + "Pull");
		duration = config.getLong(path + "Duration");
		slowPower = Math.clamp(config.getInt(path + "EffectAmplifier"), 0, 10);
		effectDuration = config.getLong(path + "EffectDuration");
		
		if (!Double.isFinite(radius) || radius <= 0 || !Double.isFinite(pull)) return;
        slowDuration = Math.clamp(effectDuration, 1, 600) * 20;
        durationTicks = Math.clamp(Math.round(duration / 50.0), 1, 1200);
		origin = player.getLocation();
		fullRadius = radius;
		size = 0;
		
        if (!SpiritFieldTargets.begin(this)) return;
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 2F, .5F);
        bPlayer.addCooldown(this);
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
		return "Pandemonium";
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this) || !SpiritFieldTargets.allowed(this, origin)) {
			remove();
			return;
		}
		if (getRunningTicks() > durationTicks) {
			remove();
			return;
		} else {
			pandemonium();
		}
	}
	
	private void pandemonium() {
        radius = EffectTravel.reach(getRunningTicks(), .85, fullRadius);
        if (radius <= 0) return;
        rotation++;
        if (rotation % 3 == 0) {
            for (LivingEntity living : SpiritFieldTargets.candidates(origin, radius, player)) {
                if (isRemoved()) return;
                if (!com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living)
                        || !SpiritFieldTargets.within(this, origin, radius, living, false)
                        || com.projectsevenhavens.util.MovementHandler.isStopped(living)) continue;
                Vector inward = origin.toVector().subtract(living.getLocation().toVector());
                if (inward.lengthSquared() < 1e-14) continue;
                Vector velocity = inward.multiply(Math.clamp(pull, 0, 1));
                GeneralMethods.trySetVelocity(this, living, velocity, (affected, actual) ->
                        affected == living && !closing && player.getWorld() == origin.getWorld()
                                && com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living)
                                && !com.projectsevenhavens.util.MovementHandler.isStopped(living)
                                && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this,
                                        living instanceof Player rider ? rider : null, living.getLocation(), actual) && !closing);
                if (closing) return;
                if (!com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living)) continue;
                living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowDuration, slowPower));
            }
        }
        int cycle = (int) Math.ceil(fullRadius / .3) + 1;
        if (rotation % cycle == 0) {
            size = radius;
            origin.getWorld().playSound(origin, Sound.BLOCK_BEACON_AMBIENT, 2F, .5F);
            if (rand.nextBoolean()) origin.getWorld().playSound(origin, Sound.BLOCK_PORTAL_TRAVEL, 1F, 1F);
            return;
        }
        size = Math.min(radius, Math.max(0, fullRadius - .3 * (rotation % cycle)));
        drawShards();
        if (isRemoved() || rotation % 2 != 0) return;
        for (int degrees = -180; degrees < 180; degrees += 90) {
            double angle = Math.toRadians(degrees) + rotation;
            Location at = origin.clone().add(size * Math.cos(angle), 0, size * Math.sin(angle));
            if (SpiritFieldTargets.allowed(this, at))
                Methods.spawnParticle(Particle.SMOKE, at, 3, .2F, .2F, .2F, 0);
        }
        var marked = new java.util.HashSet<java.util.UUID>();
        for (int degrees = -180; degrees < 180; degrees += 20) {
            double angle = Math.toRadians(degrees) + rotation;
            Location at = origin.clone().add(size * Math.cos(angle), 0, size * Math.sin(angle));
            if (!SpiritFieldTargets.allowed(this, at)) continue;

            Methods.spawnParticle(Particle.WITCH, at, 1, .1F, .1F, .1F, .1F);
            if (marked.size() >= 128) continue;
            for (Entity entity : at.getWorld().getNearbyEntities(at, 1.5, 1.5, 1.5)) {
                if (marked.size() >= 128) break;
                if (entity instanceof LivingEntity living && com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living)
                        && marked.add(entity.getUniqueId())) {
                    Methods.spawnParticle(Particle.WITCH, entity.getLocation(), 1, .3F, .3F, .3F, .05F);
                }
            }
        }
    }

    private void drawShards() {
        for (int i = 0; !closing && i < 8; i++) {
            double angle = i * Math.PI / 4 + rotation * .075;
            Vector radial = new Vector(Math.cos(angle), 0, Math.sin(angle));
            Location at = origin.clone().add(radial.clone().multiply(Math.max(0, size))).add(0, .28, 0);
            if (!SpiritFieldTargets.allowed(this, at)) {
                shards.hide(i);
                continue;
            }
            at.setDirection(radial);
            if (!shards.due(i)) continue;
            float length = (float) Math.clamp(size * .28, .12, .7);
            var rotation = new org.joml.Quaternionf().rotateZ((float) (angle * .3));
            var material = SpiritPalette.DARK.segment(i);
            if (!shards.pose(i, at, material, .14f, .26f, length, rotation)) continue;
            var shard = shards.place(i, at, material);
            if (shard == null) continue;
            if (shard.getTeleportDuration() == 0) DisplayMotion.smooth(shard);
            DisplayMotion.transform(shard, new org.bukkit.util.Transformation(
                    rotation.transform(new org.joml.Vector3f(-.07f, -.13f, -length / 2)), rotation,
                    new org.joml.Vector3f(.14f, .26f, length), new org.joml.Quaternionf()));
        }
    }

    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        shards.close();
        super.remove();
    }

    @Override
	public Object createNewComboInstance(Player player) {
		return new Pandemonium(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		ArrayList<AbilityInformation> combo = new ArrayList<>();
		combo.add(new AbilityInformation("Intoxicate", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Intoxicate", ClickType.SHIFT_UP));
		combo.add(new AbilityInformation("Intoxicate", ClickType.SHIFT_DOWN));
		combo.add(new AbilityInformation("Shackle", ClickType.SHIFT_UP));
		return combo;
	}
	

	@Override
	public String getAbilityType() {
		return UTILITY;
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
