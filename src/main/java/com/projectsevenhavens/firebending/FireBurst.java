package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.ChargeParticles;
import java.util.ArrayList;
import java.util.List;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.BlueFireAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ExplosionDebris;

public class FireBurst extends FireAbility {

	@Attribute("Charged")
	private boolean charged;
	private boolean chargeResolved;
	private World castWorld;
	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.CHARGE_DURATION) @DayNightFactor(invert = true)
	private long chargeTime;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	private double angleTheta;
	private double anglePhi;
	private double particlesPercentage;
	private ArrayList<FireBlast> blasts;
	private int rayLimit;

	public FireBurst(final Player player) {
		super(player);

		this.charged = false;
		this.damage = getConfig().getDouble("Abilities.Fire.FireBurst.Damage");
		this.chargeTime = (long) getConfig().getLong("Abilities.Fire.FireBurst.ChargeTime");
		this.range = getConfig().getDouble("Abilities.Fire.FireBurst.Range");
		this.cooldown = getConfig().getLong("Abilities.Fire.FireBurst.Cooldown");
		this.angleTheta = getConfig().getDouble("Abilities.Fire.FireBurst.AngleTheta");
		this.anglePhi = getConfig().getDouble("Abilities.Fire.FireBurst.AnglePhi");
		this.particlesPercentage = getConfig().getDouble("Abilities.Fire.FireBurst.ParticlesPercentage");
		this.blasts = new ArrayList<>();

		var gate1207 = BloodGate.FireBurst_FireBurst_gate1.observe(this.bPlayer == null);
		if (gate1207.probe == 2) gate1207 = gate1207.observe(this.bPlayer.canBend(this));
		if (gate1207.probe == 3) gate1207 = gate1207.observe(hasAbility(player, FireBurst.class));
		if (gate1207.accept()) return;
		rayLimit = BloodRules.firestorm_capacity(getAbilities(FireBurst.class).size(), FireBlast.activeBursts());
		if (rayLimit <= 0) return;

		this.castWorld = player.getWorld();
		this.start(false);
	}

	public static void coneBurst(final Player player) {
		if (BloodGate.FireBurst_sneakEdge.observe(player.isSneaking()).accept()) return;
		final FireBurst burst = getAbility(player, FireBurst.class);
		if (burst != null) burst.resolveCharge(true);
	}

	public static void releaseCharge(final Player player) {
		final FireBurst burst = getAbility(player, FireBurst.class);
		if (burst != null) burst.resolveCharge(false);
	}

	public boolean isPreparing() {
		var policy = BloodGate.FireBurst_isPreparing;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> isStarted();
		        case 2 -> isRemoved();
		        case 3 -> chargeResolved;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean ownsCharge() {
		var decision666 = BloodGate.FireBurst_ownsCharge_decision1.observe(isPreparing());
		if (decision666.probe == 2) decision666 = decision666.observe(BloodRules.fire_charge_valid(getRunningTicks(), chargeTime));
		if (decision666.probe == 3) decision666 = decision666.observe(player.isOnline());
		if (decision666.probe == 4) decision666 = decision666.observe(player.isDead());
		if (decision666.probe == 5) decision666 = decision666.observe(player.getWorld() == castWorld);
		if (decision666.probe == 6) decision666 = decision666.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision666.probe == 7) decision666 = decision666.observe(isRemoved());
		return decision666.accept();
	}

	private void resolveCharge(final boolean cone) {
		var gate1208 = BloodGate.FireBurst_resolveCharge_gate1.observe(chargeResolved);
		if (gate1208.probe == 2) gate1208 = gate1208.observe(isRemoved());
		if (gate1208.accept()) return;
		var decision667 = BloodGate.FireBurst_resolveCharge_decision1.observe(ownsCharge());
		if (decision667.probe == 2) decision667 = decision667.observe(getName().equalsIgnoreCase(bPlayer.getBoundAbilityName()));
		boolean owned = decision667.accept();
		int action = BloodRules.embers_burst(owned, cone ? 2 : 1, charged, getRunningTicks(), chargeTime);
		if (action == 0) return;
		chargeResolved = true;
		if (action < 0) {
			remove();
			return;
		}
		charged = true;
		launch(action == 3);
	}

	private boolean loadedPoint(final Location point) {
		final World world = point.getWorld();
		var decision668 = BloodGate.FireBurst_loadedPoint_decision1.observe(world != null);
		if (decision668.probe == 2) decision668 = decision668.observe(world == castWorld);
		if (decision668.probe == 3) decision668 = decision668.observe(world == player.getWorld());
		if (decision668.probe == 4) decision668 = decision668.observe(point.getBlockY() >= world.getMinHeight());
		if (decision668.probe == 5) decision668 = decision668.observe(point.getBlockY() < world.getMaxHeight());
		if (decision668.probe == 6) decision668 = decision668.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
		return decision668.accept();
	}

	private void launch(final boolean cone) {
		final Location eye = GeneralMethods.getBendingEye(player);
		var gate1209 = BloodGate.FireBurst_launch_gate1.observe(loadedPoint(eye));
		if (gate1209.probe == 2) gate1209 = gate1209.observe(GeneralMethods.isRegionProtectedFromBuild(this, eye));
		if (gate1209.probe == 3) gate1209 = gate1209.observe(isRemoved());
		if (gate1209.probe == 4) gate1209 = gate1209.observe(loadedPoint(eye));
		if (gate1209.accept()) {
			remove();
			return;
		}
		final Block cell = eye.getBlock();
		if (cell.isLiquid() || cell.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged()
				|| !Stamina.spend(this, false) || isRemoved() || !loadedPoint(eye)) {
			remove();
			return;
		}
		Vector forward = eye.getDirection();
		final var group = new FireBlast.BurstGroup();
		final List<Block> safeBlocks = List.of(); // Burst ignition follows the owner's current position.
		double[] angles = new double[92];
		int rows = BloodRules.torch_rows(angleTheta, anglePhi, Math.PI, angles);
		// Native plans keep original ray order. Only trig and live Spigot
		// callbacks remain here, including each successful child's group join.
		int[] ends = new int[Math.max(0, rows - 1)];
		double[] latitude = new double[ends.length * 2];
		for (int i = 0; i < ends.length; i++) {
			double angle = Math.toRadians(angles[i+1]);
			latitude[2*i] = Math.sin(angle);
			latitude[2*i+1] = Math.cos(angle);
		}
		double[] row = new double[181 * 3];
		double[] rays = new double[ends.length * row.length];
		int inputs = BloodRules.firestorm_spokes(angles[0], latitude, ends, row, rays);
		if (inputs < 0) throw new IllegalStateException("Incomplete FireBurst longitude sweep");
		for (int k = 0; k < inputs; k += 3) {
			double azimuth = Math.toRadians(rays[k]);
			rays[k] = Math.cos(azimuth);
			rays[k+2] = Math.sin(azimuth);
		}
		int end = BloodRules.firestorm_rays(cone, forward.getX(), forward.getY(), forward.getZ(),
				Math.cos(Math.toRadians(30)), latitude, ends, row, rays);
		if (end < 0) throw new IllegalStateException("Incomplete FireBurst projection");
		for (int k = 0; k < end && blasts.size() < rayLimit; k += 3) {
			Vector direction = new Vector(rays[k], rays[k+1], rays[k+2]);
			if (isRemoved()) return;
			var gate1210 = BloodGate.FireBurst_launch_gate2.observe(loadedPoint(eye));
			if (gate1210.probe == 2) gate1210 = gate1210.observe(player.isOnline());
			if (gate1210.probe == 3) gate1210 = gate1210.observe(player.isDead());
			if (gate1210.accept()) {
				remove();
				return;
			}
			FireBlast blast = new FireBlast(eye, direction, player, damage, safeBlocks, this);
			var gate1211 = BloodGate.FireBurst_launch_gate3.observe(blast.isStarted());
			if (gate1211.probe == 2) gate1211 = gate1211.observe(blast.isRemoved());
			if (gate1211.accept()) continue;
			blast.joinBurst(group);
			blast.setShowParticles(cone);
			blasts.add(blast);
		}
		boolean removed = isRemoved();
		int effects = BloodRules.firestorm_finish(removed,
				!removed && blasts.stream().anyMatch(blast -> !blast.isRemoved()), cone);
		if ((effects & 1) != 0) {
			ExplosionDebris.burst(this, eye, getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.OCHRE_FROGLIGHT);
		}
		bPlayer.addCooldown(this);
		remove();
		if ((effects & 2) != 0) handleSmoothParticles();
	}

	/** Visibility belongs to the individual ray; no delayed tasks outlive a burst. */
	public void handleSmoothParticles() {
		long[] delays = new long[blasts.size()];
		if (!BloodRules.torch_show(particlesPercentage, delays)) return;
		for (int i = 0; i < delays.length; i++) blasts.get(i).showAfter(delays[i]);
	}

	@Override
	public boolean consumesSustainedStamina() {
		return com.projectsevenhavens.util.BloodCatalog.FireBurst.consumesSustainedStamina;
	}

	@Override
	public void progress() {
		if (chargeResolved) return;
		// Only the accepted release event launches a sphere; an unobserved posture change cancels the charge.
		int state = BloodRules.embers_burst(ownsCharge() && player.isSneaking(), 0, charged, getRunningTicks(), chargeTime);
		if (state < 0) {
			chargeResolved = true;
			remove();
			return;
		}
		boolean ready = charged = state == 1;
		final Location location = GeneralMethods.pointAhead(player, 1);
		if (loadedPoint(location)) {
			ChargeParticles.gather(location.clone().subtract(0, .4, 0), getRunningTicks(),
					BloodRules.fire_charge_tick(chargeTime), ready, 6,
					at -> playFirebendingParticles(at, 1, .01, .01, .01));
			if (ready) emitFirebendingLight(location);
		}
	}

	@Override
	public String getName() {
		return "FireBurst";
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
		return com.projectsevenhavens.util.BloodCatalog.FireBurst.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.FireBurst.isHarmlessAbility;
	}

	public boolean isCharged() {
		return this.charged;
	}

	public void setCharged(final boolean charged) {
		this.charged = charged;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final int damage) {
		this.damage = damage;
	}

	public long getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final long chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final long range) {
		this.range = range;
	}

	public double getAngleTheta() {
		return this.angleTheta;
	}

	public void setAngleTheta(final double angleTheta) {
		this.angleTheta = angleTheta;
	}

	public double getAnglePhi() {
		return this.anglePhi;
	}

	public void setAnglePhi(final double anglePhi) {
		this.anglePhi = anglePhi;
	}

	public double getParticlesPercentage() {
		return this.particlesPercentage;
	}

	public void setParticlesPercentage(final double particlesPercentage) {
		this.particlesPercentage = particlesPercentage;
	}

	public ArrayList<FireBlast> getBlasts() {
		return this.blasts;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
