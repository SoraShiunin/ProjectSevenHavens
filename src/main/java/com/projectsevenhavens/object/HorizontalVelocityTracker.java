package com.projectsevenhavens.object;

import com.projectsevenhavens.util.BloodRules;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.Ability;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.HorizontalVelocityChangeEvent;

/**
 * Created by Carbogen on 2/2/2015.
 */
public class HorizontalVelocityTracker {

	public static Map<Entity, HorizontalVelocityTracker> instances = new ConcurrentHashMap<Entity, HorizontalVelocityTracker>();
	public boolean hasBeenDamaged = false;
	public boolean barrier = ConfigManager.defaultConfig.get().getBoolean("Properties.HorizontalCollisionPhysics.DamageOnBarrierBlock");
	private long delay;
	private long fireTime;
	private Entity entity;
	private Player instigator;
	private Vector lastVelocity;
	private Vector thisVelocity;
	private Location launchLocation;
	private Location impactLocation;
	private Ability abil;

	public static String[] abils = { "AirBlast", "AirBurst", "AirSuction", "Bloodbending" };

	public HorizontalVelocityTracker(final Entity e, final Player instigator, final long delay, final Ability ability) {
		if (!ProjectSevenHavens.plugin.getConfig().getBoolean("Properties.HorizontalCollisionPhysics.Enabled")) {
			return;
		}

		if (!(e instanceof LivingEntity)) {
			return;
		}

		remove(e);
		this.entity = e;
		this.instigator = instigator;
		this.fireTime = System.currentTimeMillis();
		this.delay = delay;
		this.thisVelocity = e.getVelocity().clone();
		this.launchLocation = e.getLocation().clone();
		this.impactLocation = this.launchLocation.clone();
		this.abil = ability;
		this.update();
		instances.put(this.entity, this);
	}

	public void update() {
		if (!BloodRules.shared_tracking(this.fireTime, this.delay, System.currentTimeMillis())) {
			return;
		}

		boolean grounded = this.entity.isOnGround();
		int state = BloodRules.shared_track_state(this.fireTime, grounded ? 0 : System.currentTimeMillis(), grounded);
		if (state == 1) {
			this.remove();
			return;
		}

		if (state == 2) {
			ProjectSevenHavens.log.info("removed HorizontalVelocityTracker lasting over 30 seconds: " + this.instigator.getName() + " using " + this.abil.getName() + " on " + this.entity);
			this.remove();
			return;
		}

		this.lastVelocity = this.thisVelocity.clone();
		this.thisVelocity = this.entity.getVelocity().clone();

		double[] v = {this.thisVelocity.getX(), this.thisVelocity.getY(), this.thisVelocity.getZ()};
		boolean impact = BloodRules.shared_impact(this.lastVelocity.getX(), this.lastVelocity.getY(), this.lastVelocity.getZ(), v);
		// Keep the sampled velocity for the next tick and the event's getTo().
		final Vector diff = new Vector(v[0], v[1], v[2]);

		final List<Block> blocks = GeneralMethods.getBlocksAroundPoint(this.entity.getLocation(), 1.5);

		for (final Block b : blocks) {
			if (ElementalAbility.isWater(b)) {
				this.remove();
				return;
			}
		}

		if (impact) {
			this.impactLocation = this.entity.getLocation();
			for (final Block b : blocks) {
				boolean barrierBlock = b.getType() == Material.BARRIER;
				boolean solid = (!barrierBlock || this.barrier) && GeneralMethods.isSolid(b);
				if (!solid && !barrierBlock) continue;
				Block origin = solid ? this.entity.getLocation().getBlock() : b;
				int action = BloodRules.shared_wall_contact((long)b.getX() - origin.getX(),
						(long)b.getY() - origin.getY(), (long)b.getZ() - origin.getZ(), barrierBlock,
						this.barrier, solid && b.getWorld().equals(origin.getWorld()));
				if (action < 0) return;
				if (action > 0) {
					if (!ElementalAbility.isTransparent(this.instigator, b)) {
						this.hasBeenDamaged = true;
						ProjectSevenHavens.plugin.getServer().getPluginManager().callEvent(new HorizontalVelocityChangeEvent(this.entity, this.instigator, this.lastVelocity, this.thisVelocity, diff, this.launchLocation, this.impactLocation, this.abil));
						this.remove();
						return;
					}
				}
			}
		}
	}

	public static void updateAll() {
		for (final Entity e : instances.keySet()) {
			if (e != null && !e.isDead() && instances.get(e) != null) {
				instances.get(e).update();
			} else {
				instances.remove(e);
			}
		}
	}

	public void remove() {
		// A synchronous impact listener may already have registered a new launch.
		instances.remove(this.entity, this);
	}

	public static void remove(final Entity e) {
		instances.remove(e);
	}

	public static boolean hasBeenDamagedByHorizontalVelocity(final Entity e) {
		if (instances.containsKey(e)) {
			return instances.get(e).hasBeenDamaged;
		}
		return false;
	}

	@Override
	public String toString() {
		return ToStringBuilder.reflectionToString(this, ToStringStyle.MULTI_LINE_STYLE);
	}
}
