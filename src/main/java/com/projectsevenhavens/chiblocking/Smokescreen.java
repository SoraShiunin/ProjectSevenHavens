package com.projectsevenhavens.chiblocking;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.attribute.Attribute;

public class Smokescreen extends ChiAbility {

	private static final Map<Integer, Smokescreen> SNOWBALLS = new ConcurrentHashMap<>();
	private static final Map<String, Long> BLINDED_TIMES = new ConcurrentHashMap<>();
	private static final Map<String, Smokescreen> BLINDED_TO_ABILITY = new ConcurrentHashMap<>();

	@Attribute(Attribute.DURATION)
	private int duration;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.RADIUS)
	private double radius;
	private Snowball projectile;
	private org.bukkit.World castWorld;
	private long impactTick;

	public Smokescreen(final Player player) {
		super(player);
		if (bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		}
		this.cooldown = getConfig().getLong("Abilities.Chi.Smokescreen.Cooldown");
		this.duration = getConfig().getInt("Abilities.Chi.Smokescreen.Duration");
		this.radius = getConfig().getDouble("Abilities.Chi.Smokescreen.Radius");
		this.castWorld = player.getWorld();
		this.start();
	}

	@Override
	public void progress() {
		try {
			if (isRemoved() || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
					|| !bPlayer.canBendIgnoreBinds(this) || !Double.isFinite(radius) || radius <= 0 || duration <= 0) return;
			projectile = player.launchProjectile(Snowball.class);
			// ProjectileLaunchEvent can synchronously stop the cast or change worlds.
			if (isRemoved() || !hasLiveProjectile()) {
				projectile.remove();
				return;
			}
			projectile.setPersistent(false);
			SNOWBALLS.put(projectile.getEntityId(), this);
			bPlayer.addCooldown(this);
		} finally {
			if (!isRemoved()) remove();
		}
	}

	public static void playEffect(final Location loc) {
		int z = -2;
		int x = -2;
		final int y = 0;

		for (int i = 0; i < 125; i++) {
			final Location newLoc = new Location(loc.getWorld(), loc.getX() + x, loc.getY() + y, loc.getZ() + z);
			for (int direction = 0; direction < 8; direction++) {
				newLoc.getWorld().spawnParticle(Particle.SMOKE, newLoc, 4, 0.5, 0.5, 0.5, 0, null, true);
			}
			if (z == 2) {
				z = -2;
			}
			if (x == 2) {
				x = -2;
				z++;
			}
			x++;
		}
	}

	public void applyBlindness(final Entity entity) {
		if (!(entity instanceof Player p) || !player.isOnline() || player.isDead() || player.getWorld() != castWorld
				|| !canAffectTarget(p)) return;
		int ticks = (int) Math.clamp((long) duration * 20, 1, Integer.MAX_VALUE);
		PotionEffect effect = new PotionEffect(PotionEffectType.BLINDNESS, ticks, 2);
		if (p.addPotionEffect(effect) && effect.equals(p.getPotionEffect(PotionEffectType.BLINDNESS))) {
			impactTick = getCurrentTick();
			BLINDED_TIMES.put(p.getName(), System.currentTimeMillis());
			BLINDED_TO_ABILITY.put(p.getName(), this);
		}
	}

	public static void removeFromHashMap(final Entity entity) {
		if (!(entity instanceof Player player)) return;
		Smokescreen cast = BLINDED_TO_ABILITY.get(player.getName());
		if (cast == null) return;
		PotionEffect effect = player.getPotionEffect(PotionEffectType.BLINDNESS);
		long remaining = (long) cast.duration * 20 - (getCurrentTick() - cast.impactTick);
		if (!player.isOnline() || player.isDead() || remaining <= 0 || effect == null
				|| effect.getAmplifier() != 2 || Math.abs(effect.getDuration() - remaining) > 1) forget(player.getName());
	}

	private static void forget(String name) {
		BLINDED_TIMES.remove(name);
		BLINDED_TO_ABILITY.remove(name);
	}

	private boolean hasLiveProjectile() {
		return projectile != null && projectile.isValid() && projectile.getWorld() == castWorld
				&& player.isOnline() && !player.isDead() && player.getWorld() == castWorld;
	}

	private static void retire(int id, Smokescreen cast) {
		if (SNOWBALLS.remove(id, cast) && cast.projectile != null && cast.projectile.isValid()) {
			cast.projectile.remove();
		}
	}

	public static void clearAll() {
		SNOWBALLS.forEach(Smokescreen::retire);
		BLINDED_TIMES.clear();
		BLINDED_TO_ABILITY.clear();
	}

	public static void cleanup() {
		SNOWBALLS.forEach((id, cast) -> {
			if (!cast.hasLiveProjectile()) retire(id, cast);
		});
		for (String name : BLINDED_TO_ABILITY.keySet()) {
			Player player = org.bukkit.Bukkit.getPlayerExact(name);
			if (player == null) forget(name);
			else removeFromHashMap(player);
		}
	}

	@Override
	public String getName() {
		return "Smokescreen";
	}

	@Override
	public Location getLocation() {
		return this.player != null ? this.player.getLocation() : null;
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

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public int getDuration() {
		return this.duration;
	}

	public void setDuration(final int duration) {
		this.duration = duration;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public static Map<Integer, Smokescreen> getSnowballs() {
		return SNOWBALLS;
	}

	public static Map<String, Long> getBlindedTimes() {
		return BLINDED_TIMES;
	}

	public static Map<String, Smokescreen> getBlindedToAbility() {
		return BLINDED_TO_ABILITY;
	}

}
