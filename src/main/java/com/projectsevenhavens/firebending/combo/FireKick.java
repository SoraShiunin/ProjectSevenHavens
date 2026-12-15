package com.projectsevenhavens.firebending.combo;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.util.ClickType;

public class FireKick extends FireAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	private Location location;
	private Location destination;
	private int age;
	private int emitted;
	private Vector aim;
	private ArrayList<LivingEntity> affectedEntities;
	private ArrayList<BukkitRunnable> tasks;

	public FireKick(final Player player) {
		super(player);

		if (this.bPlayer == null || !FireComboStream.ribbonAvailable() || !this.bPlayer.canBendIgnoreBindsCooldowns(this)
				|| (this.bPlayer.isOnCooldown(this) && !this.bPlayer.isAvatarState())) return;
		final Location start = player.getLocation().add(0, .75, 0);
		if (!this.allowedOrigin(start)) return;


		this.affectedEntities = new ArrayList<>();
		this.tasks = new ArrayList<>();

		this.damage = getConfig().getDouble("Abilities.Fire.FireKick.Damage");
		this.range = getConfig().getDouble("Abilities.Fire.FireKick.Range");
		this.cooldown = getConfig().getLong("Abilities.Fire.FireKick.Cooldown");
		this.speed = getConfig().getDouble("Abilities.Fire.FireKick.Speed");

		this.destination = start;
		this.aim = GeneralMethods.getBendingEye(player).getDirection();
		this.start();
		if (this.isStarted() && !this.isRemoved()) {
			bPlayer.addCooldown(this);
			if (isRemoved()) return;
			start.getWorld().playSound(start, Sound.ITEM_FIRECHARGE_USE, .55F, 1.15F);
		}
	}

	private boolean allowedOrigin(final Location start) {
		var world = start.getWorld();
		return world != null && world == player.getWorld()
				&& start.getBlockY() >= world.getMinHeight() && start.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(start.getBlockX() >> 4, start.getBlockZ() >> 4)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, start);
	}

	public static FireKick completeCombo(final Player player, final FireBlastCharged reservation) {
		boolean started = false;
		try {
			FireKick kick = new FireKick(player);
			started = kick.isStarted() && !kick.isRemoved();
			return kick;
		} finally {
			if (reservation != null) reservation.completeKickReservation(started);
		}
	}

	@Override
	public String getName() {
		return "FireKick";
	}

	@Override
	public double getCollisionRadius() {
        return .65;
    }

    @Override
    public boolean isCollidable() {
		return true;
	}

	@Override
	public void progress() {
		this.tasks.removeIf(task -> task instanceof FireComboStream stream && stream.isCancelled());
		age = (int) getRunningTicks();
		if (age > 180 || !this.bPlayer.canBendIgnoreBindsCooldowns(this) || !this.allowedOrigin(destination)) { remove(); return; }
		Vector desired = GeneralMethods.getBendingEye(player).getDirection();
		double angle = aim.angle(desired);
		if (angle <= Math.toRadians(8)) aim.copy(desired);
		else {
			Vector axis = aim.clone().crossProduct(desired);
			if (axis.lengthSquared() < 1E-8) axis = Math.abs(aim.getY()) < .9 ? aim.clone().crossProduct(new Vector(0,1,0)) : aim.clone().crossProduct(new Vector(1,0,0));
			aim.rotateAroundAxis(axis.normalize(), Math.toRadians(8)).normalize();
		}
		// All active branches follow the same bounded turn, retaining their individual angles.
		if (age <= 3) { playFirebendingParticles(destination, 3, .08, .08, .08); return; }
		int due = Math.min(17, (int) Math.ceil(17 * (age - 3) / 8.0));
		while (emitted < due) {
			FireComboStream stream = new FireComboStream(player, this, aim, destination, range, speed);
			stream.setKickHeading(aim, Math.toRadians(-32 + 4 * emitted));
			stream.setDamage(damage);
			stream.runTaskTimer(ProjectSevenHavens.plugin, 0, 1L);
			tasks.add(stream);
			emitted++;
		}
		if (emitted == 17 && tasks.isEmpty()) remove();
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		for (final BukkitRunnable task : this.tasks) {
			task.cancel();
		}
	}

	@Override
	public void handleCollision(final Collision collision) {
		if (collision.isRemovingFirst()) {
			final ArrayList<BukkitRunnable> newTasks = new ArrayList<>();
			final double collisionDistanceSquared = Math.pow(this.getCollisionRadius() + collision.getAbilitySecond().getCollisionRadius(), 2);
			// Remove all of the streams that are by this specific ourLocation.
			// Don't just do a single stream at a time or this algorithm becomes O(n^2) with Collision's detection algorithm.
			for (final BukkitRunnable task : this.getTasks()) {
				if (task instanceof FireComboStream) {
					final FireComboStream stream = (FireComboStream) task;
					if (stream.getLocation().distanceSquared(collision.getLocationSecond()) > collisionDistanceSquared) {
						newTasks.add(stream);
					} else {
						stream.cancel();
					}
				} else {
					newTasks.add(task);
				}
			}
			this.setTasks(newTasks);
		}
	}

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final BukkitRunnable task : this.getTasks()) {
			if (task instanceof FireComboStream) {
				final FireComboStream stream = (FireComboStream) task;
				locations.add(stream.getLocation());
			}
		}
		return locations;
	}

	@Override
	public boolean isSneakAbility() {
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public Location getLocation() {
		return this.destination;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return completeCombo(player, FireBlastCharged.reserveForKick(player));
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Fire.FireKick.Combination"));
	}

	public ArrayList<LivingEntity> getAffectedEntities() {
		return this.affectedEntities;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return this.tasks;
	}

	public void setTasks(final ArrayList<BukkitRunnable> tasks) {
		this.tasks = tasks;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FIRE_SHOT;
    }
}
