package com.projectsevenhavens.firebending;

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

		if (this.bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, FireBurst.class)
				|| getAbilities(FireBurst.class).size() + FireBlast.activeBursts() >= 128) {
			return;
		}

		this.castWorld = player.getWorld();
		this.start(false);
	}

	public static void coneBurst(final Player player) {
		if (!player.isSneaking()) return;
		final FireBurst burst = getAbility(player, FireBurst.class);
		if (burst != null) burst.resolveCharge(true);
	}

	public static void releaseCharge(final Player player) {
		final FireBurst burst = getAbility(player, FireBurst.class);
		if (burst != null) burst.resolveCharge(false);
	}

	public boolean isPreparing() {
		return isStarted() && !isRemoved() && !chargeResolved;
	}

	private boolean ownsCharge() {
		return isPreparing() && getRunningTicks() <= Math.max(1200L, chargeTime / 50 + 20L)
				&& player.isOnline() && !player.isDead()
				&& player.getWorld() == castWorld && bPlayer.canBendIgnoreBindsCooldowns(this) && !isRemoved();
	}

	private boolean chargeReady() {
		// The existing millisecond setting is still a strict boundary, evaluated in game ticks.
		if (!charged && getRunningTicks() > Math.max(0, chargeTime) / 50) charged = true;
		return charged;
	}

	private void resolveCharge(final boolean cone) {
		if (chargeResolved || isRemoved()) return;
		if (!ownsCharge() || !getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())) {
			chargeResolved = true;
			remove();
			return;
		}
		if (!chargeReady()) {
			if (!cone) {
				chargeResolved = true;
				remove();
			}
			return;
		}
		chargeResolved = true; // Claim the input before spending or invoking child ability callbacks.
		launch(cone);
	}

	private boolean loadedPoint(final Location point) {
		final World world = point.getWorld();
		return world != null && world == castWorld && world == player.getWorld()
				&& point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
	}

	private void launch(final boolean cone) {
		final Location eye = GeneralMethods.getBendingEye(player);
		if (!loadedPoint(eye) || GeneralMethods.isRegionProtectedFromBuild(this, eye) || isRemoved() || !loadedPoint(eye)) {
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
		double thetaStep = Math.clamp(angleTheta, 2, 180);
		double phiStep = Math.clamp(anglePhi, 2, 180);
		while (180 / thetaStep * (360 / phiStep) * 2 / Math.PI > 1536) {
			thetaStep *= 1.1;
			phiStep *= 1.1;
		}
		for (double theta = 0; theta <= 180 && blasts.size() < 2048; theta += thetaStep) {
			double latitude = Math.toRadians(theta);
			double sin = Math.sin(latitude);
			double step = phiStep / Math.max(1e-8, sin);
			for (double phi = 0; phi < 360 && blasts.size() < 2048; phi += step) {
				double azimuth = Math.toRadians(phi);
				Vector direction = new Vector(Math.cos(azimuth) * sin, Math.cos(latitude), Math.sin(azimuth) * sin);
				if (cone && direction.dot(forward) < Math.cos(Math.toRadians(30)) - 1e-12) continue;
				if (isRemoved()) return;
				if (!loadedPoint(eye) || !player.isOnline() || player.isDead()) {
					remove();
					return;
				}
				FireBlast blast = new FireBlast(eye, direction, player, damage, safeBlocks, this);
				if (!blast.isStarted() || blast.isRemoved()) continue;
				blast.joinBurst(group);
				blast.setShowParticles(cone);
				blasts.add(blast);
			}
		}
		if (!isRemoved() && blasts.stream().anyMatch(blast -> !blast.isRemoved())) {
			ExplosionDebris.burst(this, eye, getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.OCHRE_FROGLIGHT);
		}
		bPlayer.addCooldown(this);
		remove();
		if (!cone) handleSmoothParticles();
	}

	/** Visibility belongs to the individual ray; no delayed tasks outlive a burst. */
	public void handleSmoothParticles() {
		double visible = Math.clamp(particlesPercentage, 0, 100);
		if (visible <= 0) return;
		for (int i = 0; i < blasts.size(); i++) {
			blasts.get(i).showAfter((long) (i % (100.0 / visible)));
		}
	}

	@Override
	public boolean consumesSustainedStamina() {
		return false;
	}

	@Override
	public void progress() {
		if (chargeResolved) return;
		// Only the accepted release event launches a sphere; an unobserved posture change cancels the charge.
		if (!ownsCharge() || !player.isSneaking()) {
			chargeResolved = true;
			remove();
			return;
		}
		boolean ready = chargeReady();
		final Location location = GeneralMethods.pointAhead(player, 1);
		if (loadedPoint(location)) {
			ChargeParticles.gather(location.clone().subtract(0, .4, 0), getRunningTicks(),
					Math.max(0, chargeTime) / 50 + 1, ready, 6,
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
		return true;
	}

	@Override
	public boolean isHarmlessAbility() {
		return false;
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
