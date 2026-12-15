package com.projectsevenhavens.firebending.combo;

import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.Material;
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
import com.projectsevenhavens.util.ClickType;

public class FireSpin extends FireAbility implements ComboAbility {

	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.SPEED) @DayNightFactor
	private double speed;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.KNOCKBACK) @DayNightFactor
	private double knockback;
	private Location destination;
	private int age;
	private int emitted;
	private Vector aim;
	private ArrayList<LivingEntity> affectedEntities;
	private ArrayList<BukkitRunnable> tasks;

	public FireSpin(final Player player) {
		super(player);

		if (bPlayer == null || !bPlayer.canBendIgnoreBindsCooldowns(this) || !FireComboStream.ribbonAvailable()
				|| bPlayer.isOnCooldown(this) && !bPlayer.isAvatarState()) {
			return;
		}

		if (player.getLocation().getBlock().getType() == Material.WATER) {
			return;
		}

		this.affectedEntities = new ArrayList<>();
		this.tasks = new ArrayList<>();

		this.damage = getConfig().getDouble("Abilities.Fire.FireSpin.Damage");
		this.range = getConfig().getDouble("Abilities.Fire.FireSpin.Range");
		this.cooldown = getConfig().getLong("Abilities.Fire.FireSpin.Cooldown");
		this.knockback = getConfig().getDouble("Abilities.Fire.FireSpin.Knockback");
		this.speed = getConfig().getDouble("Abilities.Fire.FireSpin.Speed");

		destination = player.getLocation().add(0, 1.0, 0);
		aim = GeneralMethods.getBendingEye(player).getDirection();
		if (!validOrigin()) return;
		this.start();
		if (isStarted() && !isRemoved()) bPlayer.addCooldown(this);
		if (isStarted() && !isRemoved()) player.getWorld().playSound(destination, Sound.ITEM_FIRECHARGE_USE, .55F, .85F);
	}

	private boolean validOrigin() {
		var world = destination.getWorld();
		return world == player.getWorld() && destination.getBlockY() >= world.getMinHeight()
				&& destination.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, destination);
	}

	@Override
	public void progress() {
		this.tasks.removeIf(task -> task instanceof FireComboStream stream && stream.isCancelled());
		age = (int) getRunningTicks();
		if (age > 180 || !bPlayer.canBendIgnoreBindsCooldowns(this) || !validOrigin()) { remove(); return; }
		if (age <= 2) { playFirebendingParticles(destination, 3, .08, .08, .08); return; }
		int due = Math.min(32, (int) Math.ceil(32 * (age - 2) / 12.0));
		while (emitted < due) {
			Vector flat = aim.clone().setY(0);
			if (flat.lengthSquared() < 1E-8) flat = new Vector(0, 0, 1);
			Vector heading = flat.normalize().rotateAroundY(2 * Math.PI * emitted / 32);
			FireComboStream stream = new FireComboStream(player, this, heading, destination, range, speed);
			stream.setKnockback(knockback);
			stream.setDamage(damage);
			stream.runTaskTimer(ProjectSevenHavens.plugin, 0, 1L);
			tasks.add(stream);
			emitted++;
		}
		if (emitted == 32 && tasks.isEmpty()) remove();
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
	public Object createNewComboInstance(final Player player) {
		return new FireSpin(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Fire.FireSpin.Combination"));
	}

	@Override
	public boolean isSneakAbility() {
		return false;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public String getName() {
		return "FireSpin";
	}

	@Override
	public Location getLocation() {
		return this.player.getLocation();
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
