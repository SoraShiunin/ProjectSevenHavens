package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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

		var gate1406 = BloodGate.FireKick_FireKick_gate1.observe(this.bPlayer == null);
		if (gate1406.probe == 2) gate1406 = gate1406.observe(FireComboStream.ribbonAvailable());
		if (gate1406.probe == 3) gate1406 = gate1406.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1406.probe == 4) gate1406 = gate1406.observe(this.bPlayer.isOnCooldown(this));
		if (gate1406.probe == 5) gate1406 = gate1406.observe(this.bPlayer.isAvatarState());
		if (gate1406.accept()) return;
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
		var gate1407 = BloodGate.FireKick_FireKick_gate2.observe(this.isStarted());
		if (gate1407.probe == 2) gate1407 = gate1407.observe(this.isRemoved());
		if (gate1407.accept()) {
			bPlayer.addCooldown(this);
			if (isRemoved()) return;
			start.getWorld().playSound(start, Sound.ITEM_FIRECHARGE_USE, .55F, 1.15F);
		}
	}

	private boolean allowedOrigin(final Location start) {
		var world = start.getWorld();
		var decision748 = BloodGate.FireKick_allowedOrigin_decision1.observe(world != null);
		if (decision748.probe == 2) decision748 = decision748.observe(world == player.getWorld());
		if (decision748.probe == 3) decision748 = decision748.observe(start.getBlockY() >= world.getMinHeight());
		if (decision748.probe == 4) decision748 = decision748.observe(start.getBlockY() < world.getMaxHeight());
		if (decision748.probe == 5) decision748 = decision748.observe(world.isChunkLoaded(start.getBlockX() >> 4, start.getBlockZ() >> 4));
		if (decision748.probe == 6) decision748 = decision748.observe(GeneralMethods.isRegionProtectedFromBuild(this, start));
		return decision748.accept();
	}

	public static FireKick completeCombo(final Player player, final FireBlastCharged reservation) {
		boolean started = false;
		try {
			FireKick kick = new FireKick(player);
			var decision749 = BloodGate.FireKick_completeCombo_decision1.observe(kick.isStarted());
			if (decision749.probe == 2) decision749 = decision749.observe(kick.isRemoved());
			started = decision749.accept();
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
        return com.projectsevenhavens.util.BloodCatalog.FireKick.getCollisionRadius;
    }

    @Override
    public boolean isCollidable() {
		return com.projectsevenhavens.util.BloodCatalog.FireKick.isCollidable;
	}

	private final double[] emissionAngles = new double[35];

	@Override
	public void progress() {
		this.tasks.removeIf(task -> task instanceof FireComboStream stream && stream.isCancelled());
		age = (int) getRunningTicks();
		int due = BloodRules.combojet_fan(age, true, emitted, aim.getX(), aim.getZ(), emissionAngles);
		long actions = BloodRules.speed_fan(true, due, emitted, emissionAngles[34]);
		for (; actions != 0; actions >>>= 4) {
			switch ((int) (actions & 15)) {
				case BloodRules.SPEED_OP_REMOVE -> { remove(); return; }
				case BloodRules.SPEED_OP_VALIDATE -> {
					var gate1408 = BloodGate.FireKick_progress_gate1.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
					if (gate1408.probe == 2) gate1408 = gate1408.observe(this.allowedOrigin(destination));
					if (gate1408.accept()) { remove(); return; }
				}
				case BloodRules.SPEED_OP_STEER -> {
					Vector desired = GeneralMethods.getBendingEye(player).getDirection();
					double budget = Math.toRadians(8);
					double[] axis = new double[3];
					if (BloodRules.combojet_steer(aim.angle(desired), budget, aim.getX(), aim.getY(), aim.getZ(),
							desired.getX(), desired.getY(), desired.getZ(), axis)) {
						aim.rotateAroundAxis(new Vector(axis[0], axis[1], axis[2]), budget).normalize();
					} else aim.copy(desired);
				}
				case BloodRules.SPEED_OP_WINDUP -> playFirebendingParticles(destination, 3, .08, .08, .08);
				case BloodRules.SPEED_OP_EMIT -> {
					while (emitted < due) {
						FireComboStream stream = new FireComboStream(player, this, aim, destination, range, speed);
						stream.setKickHeading(aim, Math.toRadians(emissionAngles[emitted]));
						stream.setDamage(damage);
						stream.runTaskTimer(ProjectSevenHavens.plugin, 0, 1L);
						tasks.add(stream);
						emitted++;
					}
				}
				case BloodRules.SPEED_OP_DRAIN -> { if (tasks.isEmpty()) remove(); }
				default -> throw new IllegalStateException("Unknown fan action");
			}
		}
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
			setTasks(FireComboStream.survivors(getTasks(), getCollisionRadius(),
					collision.getAbilitySecond().getCollisionRadius(), collision.getLocationSecond()));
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
		return com.projectsevenhavens.util.BloodCatalog.FireKick.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireKick.isHarmlessAbility;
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
