package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.ProjectileContact;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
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
		var gate510 = BloodGate.Smokescreen_Smokescreen_gate1.observe(bPlayer == null);
		if (gate510.probe == 2) gate510 = gate510.observe(this.bPlayer.canBend(this));
		if (gate510.accept()) {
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
			var gate511 = BloodGate.Smokescreen_progress_gate1.observe(isRemoved());
			if (gate511.probe == 2) gate511 = gate511.observe(player.isOnline());
			if (gate511.probe == 3) gate511 = gate511.observe(player.isDead());
			if (gate511.probe == 4) gate511 = gate511.observe(player.getWorld() != castWorld);
			if (gate511.probe == 5) gate511 = gate511.observe(bPlayer.canBendIgnoreBinds(this));
			if (gate511.accept()) return;
			for (long plan = BloodRules.finaltraumas_smoke(radius, duration, false); plan != 0; plan >>>= 4) {
				switch ((int) (plan & 15)) {
					case BloodRules.FINALTRAUMAS_OP_LAUNCH -> projectile = player.launchProjectile(Snowball.class);
					case BloodRules.FINALTRAUMAS_OP_CHECK -> {
						var gate512 = BloodGate.Smokescreen_progress_gate2.observe(isRemoved());
						if (gate512.probe == 2) gate512 = gate512.observe(hasLiveProjectile());
						if (gate512.accept()) { projectile.remove(); return; }
					}
					case BloodRules.FINALTRAUMAS_OP_TRACK -> {
						projectile.setPersistent(false);
						SNOWBALLS.put(projectile.getEntityId(), this);
					}
					case BloodRules.FINALTRAUMAS_OP_COOLDOWN -> bPlayer.addCooldown(this);
					default -> { return; }
				}
			}
		} finally {
			if (!isRemoved()) remove();
		}
	}

	public void impact(Location center) {
		if (center.getWorld() != castWorld) return;
		for (long plan = BloodRules.finaltraumas_smoke(radius, duration, true); plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.FINALTRAUMAS_OP_SMOKE -> playEffect(center, radius);
				case BloodRules.FINALTRAUMAS_OP_DEBRIS -> com.projectsevenhavens.interaction.ExplosionDebris.burst(this, center, org.bukkit.Material.TINTED_GLASS);
				case BloodRules.FINALTRAUMAS_OP_BLIND -> {
					for (Entity hit : GeneralMethods.getEntitiesAroundPoint(this, center, radius)) {
						var gate513 = BloodGate.Smokescreen_impact_gate1.observe(hit instanceof Player);
						if (gate513.probe == 2) gate513 = gate513.observe(hit.getWorld() != castWorld);
						if (gate513.accept()) continue;
						if (ProjectileContact.overlapsSphere(center, radius, hit.getBoundingBox())) applyBlindness(hit);
					}
				}
				default -> { return; }
			}
		}
	}

	public static void playEffect(final Location loc) {
		playEffect(loc, getConfig().getDouble("Abilities.Chi.Smokescreen.Radius", BloodTuning.Read_Chi_Smokescreen_Radius));
	}

	private static final double[] SMOKE_ANGLES = smokeAngles();

	private static double[] smokeAngles() {
		double[] table = new double[72 * 2];
		for (int i = 0; i < 72; i++) {
			double angle = i * 2.399963229728653;
			table[2*i] = Math.cos(angle);
			table[2*i+1] = Math.sin(angle);
		}
		return table;
	}

	private static void playEffect(Location center, double radius) {
		double[] cloud = new double[2 + 72*3];
		int points = BloodRules.martial_smoke(radius, SMOKE_ANGLES, cloud);
		if (points == 0) return;
		double spread = cloud[0], puff = cloud[1];
		center.getWorld().spawnParticle(Particle.SMOKE, center, points * 5, spread, spread, spread, 0, null, true);
		for (int i = 0; i < points; i++) {
			int pos = 2 + i*3;
			var at = center.clone().add(cloud[pos], cloud[pos+1], cloud[pos+2]);
			center.getWorld().spawnParticle(Particle.SMOKE, at, 4, puff, puff, puff, 0, null, true);
		}
	}

	public void applyBlindness(final Entity entity) {
		if (!(entity instanceof Player p)) return;
		var liveBranch125 = BloodGate.Smokescreen_applyBlindness_branch1.observe(player.isOnline());
		if (liveBranch125.probe == 2) liveBranch125 = liveBranch125.observe(player.isDead());
		if (liveBranch125.probe == 3) liveBranch125 = liveBranch125.observe(player.getWorld() != castWorld);
		if (liveBranch125.probe == 4) liveBranch125 = liveBranch125.observe(canAffectTarget(p));
		if (liveBranch125.accept()) return;
		int ticks = BloodRules.martial_blind_ticks(duration);
		PotionEffect effect = new PotionEffect(PotionEffectType.BLINDNESS, ticks, 2);
		var gate514 = BloodGate.Smokescreen_applyBlindness_gate1.observe(p.addPotionEffect(effect));
		if (gate514.probe == 2) gate514 = gate514.observe(effect.equals(p.getPotionEffect(PotionEffectType.BLINDNESS)));
		if (gate514.accept()) {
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
		if (!BloodRules.finaltraumas_blindness(cast.duration, getCurrentTick(), cast.impactTick,
				effect == null ? -1 : effect.getAmplifier(), effect == null ? 0 : effect.getDuration(),
				player.isOnline() && !player.isDead())) forget(player.getName());
	}

	private static void forget(String name) {
		BLINDED_TIMES.remove(name);
		BLINDED_TO_ABILITY.remove(name);
	}

	private boolean hasLiveProjectile() {
		var policy = BloodGate.Smokescreen_hasLiveProjectile;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> projectile != null;
		        case 2 -> projectile.isValid();
		        case 3 -> projectile.getWorld() == castWorld;
		        case 4 -> player.isOnline();
		        case 5 -> player.isDead();
		        case 6 -> player.getWorld() == castWorld;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static void retire(int id, Smokescreen cast) {
		var gate515 = BloodGate.Smokescreen_retire_gate1.observe(SNOWBALLS.remove(id, cast));
		if (gate515.probe == 2) gate515 = gate515.observe(cast.projectile != null);
		if (gate515.probe == 3) gate515 = gate515.observe(cast.projectile.isValid());
		if (gate515.accept()) {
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
		return com.projectsevenhavens.util.BloodCatalog.Smokescreen.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Smokescreen.isHarmlessAbility;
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
