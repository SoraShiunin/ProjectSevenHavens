package com.projectsevenhavens.airbending;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.ability.util.Stamina;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;

public class AirBurst extends AirAbility {

	private static final java.util.Set<java.util.UUID> FALLING = new java.util.HashSet<>();

	public static void automatic(Player player) {
		double distance = player.getFallDistance();
		if (player.isOnGround() || !Double.isFinite(distance) || distance < 1) {
			forgetFall(player);
			return;
		}
		double threshold = Math.clamp(com.projectsevenhavens.configuration.ConfigManager.getConfig()
				.getDouble("Abilities.Air.AirBurst.FallThreshold", 10), 1, 1024);
		if (distance < threshold) {
			forgetFall(player);
			return;
		}
		if (FALLING.contains(player.getUniqueId())) return;
		var profile = com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
		if (profile == null || !"AirBurst".equalsIgnoreCase(profile.getBoundAbilityName())
				|| !profile.canCurrentlyBendWithWeapons() || com.projectsevenhavens.BendingListener.spiritInputReserved(player, "AirBurst")) return;
		new AirBurst(player, true);
	}

	static void forgetFall(Player player) {
		FALLING.remove(player.getUniqueId());
	}

	public static void discardCharge(Player player) {
		for (AirBurst burst : List.copyOf(getAbilities(player, AirBurst.class))) {
			if (burst.pendingCharge()) burst.remove();
		}
	}

	private int preparedSlots;
	private boolean isCharged;
	private boolean chargeResolved;
	private boolean observedSneak;
	private World castWorld;
	private Location waveOrigin;
	private Vector waveAim;
	private boolean waveCone;
	private boolean burstShown;
	private double waveRadius;
	private final java.util.Set<java.util.UUID> waveHits = new java.util.HashSet<>();
	private final java.util.Set<org.bukkit.block.Block> waveCells = new java.util.HashSet<>();
	private boolean isFallBurst;
	private int sneakParticles;
	private float playerFallDistance;
	@Attribute(Attribute.CHARGE_DURATION)
	private long chargeTime;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private double fallThreshold;
	@Attribute(Attribute.KNOCKBACK)
	private double pushFactor;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	private double blastAngleTheta;
	private double blastAnglePhi;
	private double particlePercentage;
	private ArrayList<AirBlast> blasts;
	private ArrayList<Entity> affectedEntities;

	public AirBurst(final Player player, final boolean isFallBurst) {
		super(player);
		if (bPlayer == null || bPlayer.isOnCooldown(this) || !bPlayer.canBend(this)) return;
		if (!isFallBurst && getAbilities(player, AirBurst.class).stream().anyMatch(burst ->
				!burst.isFallBurst && burst.waveOrigin == null && !burst.isRemoved())) return;
		if (isFallBurst && (!FALLING.add(player.getUniqueId()) || com.projectsevenhavens.BendingListener.spiritInputReserved(player, getName())
				|| getAbilities(player, AirBurst.class).stream().anyMatch(AirBurst::pendingCharge))) return;
		if (getAbilities(AirBurst.class).size() >= 256) return;
		this.preparedSlots = AirInput.slots(this);

		this.isFallBurst = isFallBurst;
		this.isCharged = false;
		this.playerFallDistance = player.getFallDistance();
		this.chargeTime = getConfig().getLong("Abilities.Air.AirBurst.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Air.AirBurst.Cooldown");
		this.fallThreshold = Math.clamp(getConfig().getDouble("Abilities.Air.AirBurst.FallThreshold"), 1, 1024);
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirBurst.PushFactor");
		this.damage = getConfig().getDouble("Abilities.Air.AirBurst.Damage");
		this.blastAnglePhi = Math.max(1, getConfig().getDouble("Abilities.Air.AirBurst.AnglePhi"));
		this.blastAngleTheta = Math.max(1, getConfig().getDouble("Abilities.Air.AirBurst.AngleTheta"));
		this.sneakParticles = getConfig().getInt("Abilities.Air.AirBurst.SneakParticles");
		this.particlePercentage = getConfig().getDouble("Abilities.Air.AirBurst.ParticlePercentage");
		this.blasts = new ArrayList<>();
		this.affectedEntities = new ArrayList<>();
		this.castWorld = this.player.getWorld();
		this.observedSneak = !isFallBurst && this.player.isSneaking();

		this.start(false);
	}

	@Override
	public void progress() {
		if (waveOrigin != null) {
			progressWave();
			return;
		}
		if (this.player.getWorld() != this.castWorld || !this.bPlayer.canBendIgnoreBinds(this)
				|| !isFallBurst && (getRunningTicks() > 1200 || !AirInput.retains(this, preparedSlots))) {
			this.remove();
			return;
		}

		if (this.isFallBurst && useWave()) {
			if (playerFallDistance >= fallThreshold) launchWave(false);
			else remove();
			return;
		}
		if (this.isFallBurst) {
			if (this.playerFallDistance >= this.fallThreshold && Stamina.spend(this, false)) {
				this.fallBurst();
				this.bPlayer.addCooldown(this);
			}
			this.remove();
			return;
		}

		if (!this.player.isSneaking()) {
			if (this.observedSneak) this.resolveHeld(false);
			else this.remove();
			return;
		}

		this.observedSneak = true;
		boolean ready = this.chargeReady();
		ChargeParticles.gather(player.getLocation().add(0, .9, 0), getRunningTicks(),
				CastTiming.ticksFromMillis(chargeTime), ready, sneakParticles,
				at -> playAirbendingParticles(at, 1, .02, .02, .02));
	}

	boolean pendingCharge() {
		return this.isStarted() && !this.isRemoved() && !this.isFallBurst && this.waveOrigin == null && !this.chargeResolved;
	}

	private boolean chargeReady() {
		if (!this.isCharged && (this.chargeTime <= 0 || this.getRunningTicks() >= CastTiming.ticksFromMillis(this.chargeTime))) {
			this.isCharged = true;
		}
		return this.isCharged;
	}

	private void resolveHeld(final boolean cone) {
		if (!this.pendingCharge()) return;
		// Switching away keeps the charge, but only an AirBurst bind receives the release.
		if (this.player.getWorld() != this.castWorld || !getName().equalsIgnoreCase(this.bPlayer.getBoundAbilityName())
				|| !this.bPlayer.canBendIgnoreBinds(this) || getRunningTicks() > 1200 || !AirInput.retains(this, preparedSlots)) {
			this.chargeResolved = true;
			this.remove();
			return;
		}
		if (!this.chargeReady()) {
			if (!cone) {
				this.chargeResolved = true;
				this.remove();
			}
			return;
		}

		this.chargeResolved = true;
		if (this.useWave()) {
			this.launchWave(cone);
			return;
		}
		if (!Stamina.spend(this, false)) {
			this.remove();
			return;
		}
		this.bPlayer.addCooldown(this);
		if (cone) this.startConeBurst();
		else this.sphereBurst();
		this.remove();
	}

	public static void releaseCharge(final Player player) {
		for (final AirBurst burst : List.copyOf(getAbilities(player, AirBurst.class))) {
			if (burst.pendingCharge()) burst.resolveHeld(false);
		}
	}

	private boolean useWave() {
		return getConfig().getBoolean("Abilities.Air.AirBurst.ExpandingWave", true);
	}

	private void launchWave(boolean cone) {
		Location origin = player.getLocation().add(0, 1, 0);
		if (!AirMovementRoute.loaded(origin) || com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, origin)
				|| !Stamina.spend(this, false) || isRemoved() || player.getWorld() != castWorld) {
			remove();
			return;
		}
		waveOrigin = origin;
		waveAim = GeneralMethods.getBendingEye(player).getDirection();
		waveCone = cone;
		bPlayer.addCooldown(this);
		showBurst(origin, null);
		if (getConfig().getBoolean("Properties.Air.PlaySound"))
			origin.getWorld().playSound(origin, org.bukkit.Sound.ENTITY_BREEZE_SHOOT, .8f, .8f);
	}

	/** Legacy bursts emit many rays. Only the first accepted one establishes a burst. */
	private void showBurst(Location origin, AirBlast ray) {
		if (burstShown || isRemoved() || player.getWorld() != castWorld
				|| ray != null && (!ray.isStarted() || ray.isRemoved())) return;
		burstShown = true;
		ExplosionDebris.burst(this, origin, Material.WHITE_STAINED_GLASS);
	}

	private boolean reachable(Location point) {
		Vector offset = point.toVector().subtract(waveOrigin.toVector());
		double distance = offset.length();
		if (waveCone && (distance < .001 || offset.dot(waveAim) < .5 * distance)) return false;
		return AirMovementRoute.clear(this, waveOrigin, offset, .05);
	}

	private void progressWave() {
		if (!AirMovementRoute.loaded(waveOrigin) || player.getWorld() != waveOrigin.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this) || com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, waveOrigin)) {
			remove();
			return;
		}
		double maximum = Math.clamp(getConfig().getDouble("Abilities.Air.AirBurst.WaveRadius", 8), .5, 24);
		double previous = waveRadius;
		waveRadius = Math.min(maximum, previous + Math.clamp(getConfig().getDouble("Abilities.Air.AirBurst.ExpansionSpeed", .8), .1, 3));
		for (int i = 0; i < 96; i++) {
			double y = 1 - 2 * (i + .5) / 96;
			double horizontal = Math.sqrt(1 - y * y);
			double theta = i * Math.PI * (3 - Math.sqrt(5));
			Location at = waveOrigin.clone().add(waveRadius * horizontal * Math.cos(theta), waveRadius * y, waveRadius * horizontal * Math.sin(theta));
			if (!reachable(at)) continue;
			ContactFields.intercept(this, at);
			if (isRemoved()) return;
			if ((i & 1) == 0) at.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, at, 1, .06, .06, .06, 0);
			if (waveCells.size() >= 256) continue;
			var block = at.getBlock();
			if (waveCells.contains(block)) continue;
			if (com.projectsevenhavens.ability.FireAbility.isFire(block.getType())) {
				waveCells.add(block);
				AirMechanisms.extinguish(this, block);
			} else if (block.getType() == org.bukkit.Material.LAVA && block.getBlockData() instanceof org.bukkit.block.data.Levelled level) {
				waveCells.add(block);
				if (AirMechanisms.mayBreak(this, block)) {
					AirMechanisms.harden(this, block);
				}
			}
			if (isRemoved() || player.getWorld() != castWorld) return;
		}
		for (Entity entity : com.projectsevenhavens.GeneralMethods.getEntitiesAroundPoint(this, waveOrigin, waveRadius + 2)) {
			if (!(entity instanceof org.bukkit.entity.LivingEntity living) || entity == player || waveHits.contains(entity.getUniqueId())) continue;
			if (!AirWallImpact.allowed(this, living)) continue;
            if (entity instanceof Player other && (com.projectsevenhavens.command.Commands.invincible.contains(other.getName())
					|| !player.canSee(other))) continue;
			Location center = entity.getBoundingBox().getCenter().toLocation(waveOrigin.getWorld());
			double distance = center.distance(waveOrigin);
			if (distance > waveRadius + entity.getWidth() / 2 || distance < previous - 1.5 || AirShield.blocksAttack(this, center)
					|| !reachable(center) || !AirMovementRoute.clear(this, waveOrigin, center.toVector().subtract(waveOrigin.toVector()), .1)) continue;
			waveHits.add(entity.getUniqueId());
			if (damage > 0) {
				double before = living.getHealth() + living.getAbsorptionAmount();
				com.projectsevenhavens.util.DamageHandler.damageEntity(living, damage, this);
				if (isRemoved()) return;
				if (!AirWallImpact.allowed(this, living) || living.getBoundingBox().getCenter().distanceSquared(center.toVector()) > .000001 || living.getHealth() + living.getAbsorptionAmount() >= before) continue;
			}
			Vector push = center.toVector().subtract(waveOrigin.toVector());
            if (push.lengthSquared() < .000001) push.setY(1);
            push.normalize().multiply(Math.clamp(pushFactor, 0, 5));
			com.projectsevenhavens.GeneralMethods.trySetVelocity(this, entity, push, (affected, actual) ->
					affected == entity && !isRemoved() && living.isValid() && !living.hasMetadata("BendingImmunity")
					&& AirWallImpact.allowed(this, living) && living.getBoundingBox().getCenter().distanceSquared(center.toVector()) < .000001
					&& AirMovementRoute.permitsImpulse(this, entity, actual));
			if (isRemoved()) return;
			if (entity.getFireTicks() > 0 && AirWallImpact.allowed(this, living)) entity.setFireTicks(0);
		}
		if (waveRadius >= maximum) remove();
	}

	private void fallBurst() {
		if (this.bPlayer.isOnCooldown("AirBurst")) {
			return;
		}

		final Location location = this.player.getLocation();
		double x, y, z;
		final double r = 1;

		for (double theta = 75; theta < 105; theta += this.blastAngleTheta) {
			final double dphi = this.blastAnglePhi / Math.sin(Math.toRadians(theta));
			for (double phi = 0; phi < 360; phi += dphi) {
				final double rphi = Math.toRadians(phi);
				final double rtheta = Math.toRadians(theta);

				x = r * Math.cos(rphi) * Math.sin(rtheta);
				y = r * Math.sin(rphi) * Math.sin(rtheta);
				z = r * Math.cos(rtheta);

				final Vector direction = new Vector(x, z, y);
				final AirBlast blast = new AirBlast(this.player, location, direction.normalize(), this.pushFactor, this);
				blast.setDamage(this.damage);
				showBurst(location, blast);
			}
		}
	}

	public static void coneBurst(final Player player) {
		if (!player.isSneaking()) return;
		for (final AirBurst burst : List.copyOf(getAbilities(player, AirBurst.class))) {
			if (burst.pendingCharge()) {
				burst.resolveHeld(true);
				return;
			}
		}
	}

	private void startConeBurst() {
		if (this.isCharged) {
			final Location location = GeneralMethods.getBendingEye(this.player);
			final Vector vector = location.getDirection();
			final double angle = Math.toRadians(30);
			double x, y, z;
			final double r = 1;

			for (double theta = 0; theta <= 180; theta += this.blastAngleTheta) {
				final double dphi = this.blastAnglePhi / Math.sin(Math.toRadians(theta));
				for (double phi = 0; phi < 360; phi += dphi) {
					final double rphi = Math.toRadians(phi);
					final double rtheta = Math.toRadians(theta);

					x = r * Math.cos(rphi) * Math.sin(rtheta);
					y = r * Math.sin(rphi) * Math.sin(rtheta);
					z = r * Math.cos(rtheta);

					final Vector direction = new Vector(x, z, y);
					if (direction.angle(vector) <= angle) {
						final AirBlast blast = new AirBlast(this.player, location, direction.normalize(), this.pushFactor, this);
						blast.setDamage(this.damage);
						showBurst(location, blast);
					}
				}
			}
		}
	}

	public void handleSmoothParticles() {
		for (int i = 0; i < this.blasts.size(); i++) {
			final AirBlast blast = this.blasts.get(i);
			int toggleTime = 0;

			if (i % 4 != 0) {
				toggleTime = (int) (i % (100 / this.particlePercentage)) + 3;
			}
			new BukkitRunnable() {
				@Override
				public void run() {
					blast.setShowParticles(true);
				}
			}.runTaskLater(ProjectSevenHavens.plugin, toggleTime);
		}
	}

	private void sphereBurst() {
		if (this.isCharged) {
			final Location location = this.player.getEyeLocation();
			double x, y, z;
			final double r = 1;

			for (double theta = 0; theta <= 180; theta += this.blastAngleTheta) {
				final double dphi = this.blastAnglePhi / Math.sin(Math.toRadians(theta));

				for (double phi = 0; phi < 360; phi += dphi) {
					final double rphi = Math.toRadians(phi);
					final double rtheta = Math.toRadians(theta);

					x = r * Math.cos(rphi) * Math.sin(rtheta);
					y = r * Math.sin(rphi) * Math.sin(rtheta);
					z = r * Math.cos(rtheta);

					final Vector direction = new Vector(x, z, y);
					final AirBlast blast = new AirBlast(this.player, location, direction.normalize(), this.pushFactor, this);

					blast.setDamage(this.damage);
					blast.setShowParticles(false);
					this.blasts.add(blast);
					showBurst(location, blast);
				}
			}
		}
		this.handleSmoothParticles();
	}

	@Override
	public String getName() {
		return "AirBurst";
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

	@Override
	public List<Location> getLocations() {
		final ArrayList<Location> locations = new ArrayList<>();
		for (final AirBlast blast : this.blasts) {
			locations.add(blast.getLocation());
		}
		return locations;
	}

	public void addAffectedEntity(final Entity entity) {
		this.affectedEntities.add(entity);
	}

	public boolean isAffectedEntity(final Entity entity) {
		return this.affectedEntities.contains(entity);
	}

	public long getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final long chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getFallThreshold() {
		return this.fallThreshold;
	}

	public void setFallThreshold(final double fallThreshold) {
		this.fallThreshold = fallThreshold;
	}

	public double getPushFactor() {
		return this.pushFactor;
	}

	public void setPushFactor(final double pushFactor) {
		this.pushFactor = pushFactor;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getBlastAngleTheta() {
		return this.blastAngleTheta;
	}

	public void setBlastAngleTheta(final double blastAngleTheta) {
		this.blastAngleTheta = blastAngleTheta;
	}

	public double getBlastAnglePhi() {
		return this.blastAnglePhi;
	}

	public void setBlastAnglePhi(final double blastAnglePhi) {
		this.blastAnglePhi = blastAnglePhi;
	}

	public boolean isCharged() {
		return this.isCharged;
	}

	public void setCharged(final boolean isCharged) {
		this.isCharged = isCharged;
	}

	public boolean isFallBurst() {
		return this.isFallBurst;
	}

	public void setFallBurst(final boolean isFallBurst) {
		this.isFallBurst = isFallBurst;
	}

	public ArrayList<AirBlast> getBlasts() {
		return this.blasts;
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return waveOrigin == null ? ElementalPart.NONE : ElementalPart.WIND;
    }
}
