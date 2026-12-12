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
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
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
		if (this.bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, CallingRift.class)) {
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
                || player.getWorld() != origin.getWorld() || !loaded(origin) || !bPlayer.canBend(this) || isRemoved()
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
		if (!player.isOnline() || player.isDead() || player.getWorld() != origin.getWorld() || !loaded(origin)
                || !bPlayer.canBendIgnoreBindsCooldowns(this) || GeneralMethods.isRegionProtectedFromBuild(this, origin)
                || getRunningTicks() > Math.clamp(duration / 50, 1, 1200) + 10) {
            remove();
            return;
        }
        startCallingRiftloop();
    }

    private boolean eligible(LivingEntity victim) {
        if (!SpiritSummons.canHunt(this, victim)) return false;
        int range = Math.clamp(attackRadius, 0, 48);
        var center = player.getLocation();
        return Math.abs(victim.getLocation().getY() - center.getY()) <= Math.clamp(attackYRadius, 0, 32)
                && victim.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(center, range, range, range));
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
				int ticks = Math.clamp(duration / 50, 1, 1200) + 10;
                Mob spirit = bigRift
                        ? SpiritSummons.spawn(this, at, org.bukkit.entity.Warden.class, ticks, this::eligible, mob -> {
                            // Vanilla darkness and sonic displacement bypass the summon damage event.
                            mob.setAI(false);
                            mob.setCollidable(false);
                        })
                        : SpiritSummons.spawn(this, at, org.bukkit.entity.Wither.class, ticks, this::eligible, mob -> {});
                if (isRemoved()) return;
                if (spirit == null) continue;
				entities.add(spirit);
				SpiritSummon = spirit;
                spirit.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, ticks, Math.clamp(spiritDamage, 0, 255)));
                if (isRemoved()) return;
				spirit.setCustomName(ChatColor.AQUA + "" + ChatColor.BOLD + (bigRift ? "Dark Terror" : "Light Terror"));
				Methods.spawnParticle(Particle.PORTAL, at, 4, .2F, .2F, .2F, .2F);
				Methods.spawnParticle(Particle.NAUTILUS, at, 2, .2F, .2F, .2F, .2F);
				at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, .5F);
			}
		}
		entities.removeIf(entity -> !entity.isValid());
		if (entities.isEmpty()) { remove(); return; }
		boolean acquire = targetTicks++ % 20 == 0;
		int range = Math.clamp(attackRadius, 0, 48);
        List<LivingEntity> nearby = acquire ? player.getWorld().getNearbyEntities(player.getLocation(), range, range, range).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(this::eligible).limit(128).toList() : List.of();
		for (Entity entity : List.copyOf(entities)) {
            if (isRemoved()) return;
			Mob spirit = (Mob) entity;
			LivingEntity nearest = null;
			double best = Double.POSITIVE_INFINITY;
			for (LivingEntity living : nearby) {
                if (spirit.getWorld() != living.getWorld()) continue;
				double distance = spirit.getLocation().distanceSquared(living.getLocation());
				if (distance < best) { best = distance; nearest = living; }
			}
			if (acquire) SpiritSummons.direct(spirit, nearest);
			else nearest = SpiritSummons.maintainFocus(this, spirit);
			if (bigRift && nearest != null && !isRemoved() && SpiritSummons.focused(this, spirit, nearest))
				pursue(spirit, nearest);
		}
	}

	/** Keep the named Warden mortal, with attacks confined to its authorized focus. */
	private void pursue(Mob spirit, LivingEntity victim) {
		Location from = spirit.getLocation();
		Location eye = spirit.getEyeLocation();
		Location at = victim.getBoundingBox().getCenter().toLocation(from.getWorld());
		var ray = at.toVector().subtract(eye.toVector());
		double square = ray.lengthSquared();
		if (!Double.isFinite(square) || square < .0001) return;
		boolean melee = square <= 9;
		if (!melee && targetTicks % 2 == 0) {
			var step = victim.getLocation().toVector().subtract(from.toVector()).setY(0);
			if (step.lengthSquared() > .25) {
				step.normalize().multiply(.36);
				Location next = from.clone().add(step);
				next.setDirection(ray);
				if (SpiritRelocation.canOccupy(this, spirit, next) && !isRemoved()) {
					if (!spirit.teleport(next)) return;
					if (isRemoved() || !spirit.isValid()) return;
					if (spirit.getWorld() != next.getWorld() || !SpiritRelocation.canOccupy(this, spirit, spirit.getLocation())
							|| spirit.getLocation().distanceSquared(next) > .25) {
						SpiritSummons.release(spirit);
						return;
					}
				}
			}
		}
		if (targetTicks % (melee ? 20 : 60) != 0 || square > 15 * 15 || !SpiritSummons.focused(this, spirit, victim)) return;
		eye = spirit.getEyeLocation();
		at = victim.getBoundingBox().getCenter().toLocation(eye.getWorld());
		if (eye.distanceSquared(at) > (melee ? 9 : 15 * 15)
				|| !AirMovementRoute.clear(this, eye, at.toVector().subtract(eye.toVector()), .08)
				|| AirShield.blocksAttack(this, eye, at)) return;
		var attack = spirit.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE);
		double damage = melee && attack != null ? attack.getValue() : 10;
		if (!melee) eye.getWorld().spawnParticle(Particle.SONIC_BOOM, eye, 1, 0, 0, 0, 0);
		if (Double.isFinite(damage) && damage > 0 && SpiritSummons.focused(this, spirit, victim))
			strike(victim, Math.min(20, damage));
	}
	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();

		for (Entity entity : entities) {
			Methods.spawnParticle(Particle.ASH, entity.getLocation().add(0, 1, 0), 4, 0.2F, 0.2F, 0.2F, 0.2F);
			Methods.spawnParticle(Particle.PORTAL, entity.getLocation(), 3, 0.2F, 0.2F, 0.2F);
			entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5F, 0.2F);
			
			SpiritSummons.release(entity);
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
                || isRemoved() || !eligible(living)) return;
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
