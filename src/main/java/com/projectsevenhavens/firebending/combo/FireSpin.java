package com.projectsevenhavens.firebending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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

		var gate1409 = BloodGate.FireSpin_FireSpin_gate1.observe(bPlayer == null);
		if (gate1409.probe == 2) gate1409 = gate1409.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate1409.probe == 3) gate1409 = gate1409.observe(FireComboStream.ribbonAvailable());
		if (gate1409.probe == 4) gate1409 = gate1409.observe(bPlayer.isOnCooldown(this));
		if (gate1409.probe == 5) gate1409 = gate1409.observe(bPlayer.isAvatarState());
		if (gate1409.accept()) {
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
		var effectGate242 = BloodGate.FireSpin_FireSpin_effect1.observe(isStarted());
		if (effectGate242.probe == 2) effectGate242 = effectGate242.observe(isRemoved());
		if (effectGate242.accept()) bPlayer.addCooldown(this);
		var effectGate243 = BloodGate.FireSpin_FireSpin_effect2.observe(isStarted());
		if (effectGate243.probe == 2) effectGate243 = effectGate243.observe(isRemoved());
		if (effectGate243.accept()) player.getWorld().playSound(destination, Sound.ITEM_FIRECHARGE_USE, .55F, .85F);
	}

	private boolean validOrigin() {
		var world = destination.getWorld();
		var decision750 = BloodGate.FireSpin_validOrigin_decision1.observe(world == player.getWorld());
		if (decision750.probe == 2) decision750 = decision750.observe(destination.getBlockY() >= world.getMinHeight());
		if (decision750.probe == 3) decision750 = decision750.observe(destination.getBlockY() < world.getMaxHeight());
		if (decision750.probe == 4) decision750 = decision750.observe(world.isChunkLoaded(destination.getBlockX() >> 4, destination.getBlockZ() >> 4));
		if (decision750.probe == 5) decision750 = decision750.observe(GeneralMethods.isRegionProtectedFromBuild(this, destination));
		return decision750.accept();
	}

	private final double[] emissionAngles = new double[35];

	@Override
	public void progress() {
		this.tasks.removeIf(task -> task instanceof FireComboStream stream && stream.isCancelled());
		age = (int) getRunningTicks();
		int due = BloodRules.combojet_fan(age, false, emitted, aim.getX(), aim.getZ(), emissionAngles);
		long actions = BloodRules.speed_fan(false, due, emitted, emissionAngles[34]);
		for (; actions != 0; actions >>>= 4) {
			switch ((int) (actions & 15)) {
				case BloodRules.SPEED_OP_REMOVE -> { remove(); return; }
				case BloodRules.SPEED_OP_VALIDATE -> {
					var gate1410 = BloodGate.FireSpin_progress_gate1.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
					if (gate1410.probe == 2) gate1410 = gate1410.observe(validOrigin());
					if (gate1410.accept()) { remove(); return; }
				}
				case BloodRules.SPEED_OP_WINDUP -> playFirebendingParticles(destination, 3, .08, .08, .08);
				case BloodRules.SPEED_OP_EMIT -> {
					while (emitted < due) {
						Vector heading = new Vector(emissionAngles[32], 0, emissionAngles[33]).rotateAroundY(emissionAngles[emitted]);
						FireComboStream stream = new FireComboStream(player, this, heading, destination, range, speed);
						stream.setKnockback(knockback);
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
	public Object createNewComboInstance(final Player player) {
		return new FireSpin(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Fire.FireSpin.Combination"));
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireSpin.isSneakAbility;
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
		return com.projectsevenhavens.util.BloodCatalog.FireSpin.isHarmlessAbility;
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
