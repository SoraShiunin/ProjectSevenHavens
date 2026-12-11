package com.projectsevenhavens.spirit.ability.primal;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.PrimalAbility;
import net.md_5.bungee.api.ChatColor;

public class CallingRift extends PrimalAbility {

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.DURATION)
	private long duration;
	@Attribute(Attribute.DAMAGE)
	private int spiritDamage;
	@Attribute(Attribute.RADIUS)
	private int attackRadius;
	private int attackYRadius;
	private int amount;
	private long selfDamage;
	private Entity target;
	public Entity SpiritSummon;
	private long time;
	Random rand = new Random();
	private Location origin;
	private ArrayList<Entity> entities = new ArrayList<Entity>();
	private boolean bigRift = false;
	
	private boolean spawned;
	private int targetTicks;
	
	public CallingRift(Player player) {
        this(player, player.isSneaking());
    }

    public CallingRift(Player player, boolean largeRift) {
        super(player);
		time = System.currentTimeMillis();
		if (this.bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		}
		this.target = player;
		origin = player.getLocation();
		if (!(this.target instanceof LivingEntity)) {
			return;
		}
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Primal.CallingRift.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Primal.CallingRift.Duration");
        this.amount = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.Amount");
        this.attackRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.AttackRadius");
        this.attackYRadius = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.AttackYRadius");
        this.spiritDamage = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.SpiritDamage");
        this.selfDamage = SpiritModule.getConfig().getInt("Abilities.Spirits.Primal.CallingRift.SelfDamage");
		if (!loaded(origin) || GeneralMethods.isRegionProtectedFromBuild(player, "CallingRift", origin)) {
			return;
		}

		amount = Math.clamp(amount, 0, 16);
		if (amount == 0 || selfDamage < 0) return;
        bigRift = largeRift;
        var maximum = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (maximum == null) return;
        double health = player.getHealth();
        if (bigRift ? health < Math.max(1, maximum.getValue() - selfDamage) : health < selfDamage + 1) return;
        start();
        if (!isStarted() || isRemoved()) return;
        var currentMaximum = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        double committedHealth = player.getHealth();
        if (!player.isOnline() || player.isDead() || currentMaximum == null
                || player.getWorld() != origin.getWorld() || !loaded(origin)
                || (bigRift ? committedHealth < Math.max(1, currentMaximum.getValue() - selfDamage)
                            : committedHealth < selfDamage + 1)) {
            remove();
            return;
        }
        player.setHealth(bigRift ? 1 : committedHealth - selfDamage);
        if (bigRift) origin.getWorld().playSound(origin, Sound.ENTITY_ELDER_GUARDIAN_DEATH, 1, 0);
        bPlayer.addCooldown(this);
    }
	@Override
	public void progress() {
		if (!bPlayer.canBendIgnoreBindsCooldowns(this)) {
			bPlayer.addCooldown(this);
			remove();
			return;
		}
		
		if (!player.isOnline() || player.isDead() || !origin.getWorld().equals(player.getWorld()) || !loaded(origin)) {
			remove();
			return;
		}
		
		if (System.currentTimeMillis() > time + duration + 500) {
			remove();
			return;
		} else {
			startCallingRiftloop();
		}
		
	}

    private static boolean loaded(Location at) {
        var world = at.getWorld();
        return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean summonSpace(Location at) {
        var world = at.getWorld();
        if (!loaded(at) || at.getBlockY() <= world.getMinHeight() || at.getBlockY() >= world.getMaxHeight() - 4
                || !world.getWorldBorder().isInside(at) || GeneralMethods.isRegionProtectedFromBuild(this, at)) return false;
        var above = at.clone().add(0, 1, 0);
        return loaded(above) && !GeneralMethods.isRegionProtectedFromBuild(this, above)
                && at.getBlock().isPassable() && above.getBlock().isPassable();
    }

	private void startCallingRiftloop() {
		if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
			remove();
			return;
		}
		if (!spawned) {
			spawned = true;
			for (int i = 0; i < amount; i++) {
				Location at = origin.clone().add(rand.nextDouble() * 3 - 1.5, 1, rand.nextDouble() * 3 - 1.5);
				if (!summonSpace(at)) continue;
				Mob spirit = (Mob) at.getWorld().spawnEntity(at, bigRift ? EntityType.WARDEN : EntityType.WITHER);
				entities.add(spirit);
				SpiritSummon = spirit;
				spirit.setPersistent(false);
				if (spiritDamage > 0) {
					spirit.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH,
							(int) Math.clamp(duration / 50 + 10, 1, Integer.MAX_VALUE), Math.min(255, spiritDamage)));
				}
				spirit.setCustomName(ChatColor.AQUA + "" + ChatColor.BOLD + (bigRift ? "Dark Terror" : "Light Terror"));
				player.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 15, 1));
				Methods.spawnParticle(Particle.PORTAL, at, 4, .2F, .2F, .2F, .2F);
				Methods.spawnParticle(Particle.NAUTILUS, at, 2, .2F, .2F, .2F, .2F);
				at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
			}
		}
		entities.removeIf(entity -> !entity.isValid());
		if (entities.isEmpty()) { remove(); return; }
		if (targetTicks++ % 20 != 0) return;
		List<Entity> nearby = player.getNearbyEntities(Math.clamp(attackRadius, 0, 48), Math.clamp(attackYRadius, 0, 32), Math.clamp(attackRadius, 0, 48));
		for (Entity entity : entities) {
			Mob spirit = (Mob) entity;
			LivingEntity nearest = null;
			double best = Double.POSITIVE_INFINITY;
			for (Entity candidate : nearby) {
				if (!(candidate instanceof LivingEntity living) || entities.contains(living)
                        || (living instanceof Player candidatePlayer && (!candidatePlayer.isOnline()
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.CREATIVE))
                        || !Methods.canTargetOpponent(player, living, this)) continue;
				double distance = spirit.getLocation().distanceSquared(living.getLocation());
				if (distance < best) { best = distance; nearest = living; }
			}
			spirit.setTarget(nearest);
		}
	}
	@Override
	public void remove() {
		super.remove();

		for (Entity entity : entities) {
			Methods.spawnParticle(Particle.ASH, entity.getLocation().add(0, 1, 0), 4, 0.2F, 0.2F, 0.2F, 0.2F);
			Methods.spawnParticle(Particle.PORTAL, entity.getLocation(), 3, 0.2F, 0.2F, 0.2F);
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, 0.2F);
			
			entity.remove();
		}
	}
	
	@Override
	public String getName() {
		return "CallingRift";
	}

	@Override
	public Location getLocation() {
		return this.target != null ? this.target.getLocation() : null;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	public static CallingRift forSummon(Entity entity) {
		if (entity.getType() != EntityType.WITHER && entity.getType() != EntityType.WARDEN) return null;
		for (CallingRift cast : getAbilities(CallingRift.class)) {
			if (cast.entities.contains(entity)) return cast;
		}
		return null;
	}

	public void strike(Entity victim, double damage) {
        if (!(victim instanceof LivingEntity living) || !player.isOnline() || player.isDead()
                || entities.contains(living) || (living instanceof Player candidatePlayer && (!candidatePlayer.isOnline()
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || candidatePlayer.getGameMode() == org.bukkit.GameMode.CREATIVE))
                        || !Methods.canTargetOpponent(player, living, this)) return;
		com.projectsevenhavens.util.DamageHandler.damageEntity(living, player, damage, this);
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setTarget(final Entity target) {
		this.target = target;
	}

	public long getDuration() {
		return this.duration;
	}

	@Override
	public boolean isExplosiveAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean isIgniteAbility() {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public String getAbilityType() {
		// TODO Auto-generated method stub
		return OFFENSE;
	}
}
