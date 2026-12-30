package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;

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
		int action = BloodRules.squall_fall(player.isOnGround(), distance,
				com.projectsevenhavens.configuration.ConfigManager.getConfig()
						.getDouble("Abilities.Air.AirBurst.FallThreshold", BloodTuning.Read_Air_AirBurst_FallThreshold), FALLING.contains(player.getUniqueId()));
		if (action < 0) forgetFall(player);
		if (action <= 0) return;
		var profile = com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
		var gate156 = BloodGate.AirBurst_automatic_gate1.observe(profile == null);
		if (gate156.probe == 2) gate156 = gate156.observe("AirBurst".equalsIgnoreCase(profile.getBoundAbilityName()));
		if (gate156.probe == 3) gate156 = gate156.observe(profile.canCurrentlyBendWithWeapons());
		if (gate156.probe == 4) gate156 = gate156.observe(com.projectsevenhavens.BendingListener.spiritInputReserved(player, "AirBurst"));
		if (gate156.accept()) return;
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
		var gate157 = BloodGate.AirBurst_AirBurst_gate1.observe(bPlayer == null);
		if (gate157.probe == 2) gate157 = gate157.observe(bPlayer.isOnCooldown(this));
		if (gate157.probe == 3) gate157 = gate157.observe(bPlayer.canBend(this));
		if (gate157.accept()) return;
		var decision97 = BloodGate.AirBurst_AirBurst_decision1.observe(isFallBurst);
		if (decision97.probe == 2) decision97 = decision97.observe(FALLING.add(player.getUniqueId()));
		if (decision97.probe == 3) decision97 = decision97.observe(com.projectsevenhavens.BendingListener.spiritInputReserved(player, getName()));
		boolean reserved = decision97.accept();
		boolean pending = reserved && getAbilities(player, AirBurst.class).stream().anyMatch(burst ->
				isFallBurst ? burst.pendingCharge() : !burst.isFallBurst && burst.waveOrigin == null && !burst.isRemoved());
		if (!BloodRules.trace_open(isFallBurst, reserved, pending,
				reserved && !pending ? getAbilities(AirBurst.class).size() : 0)) return;
		this.preparedSlots = AirInput.slots(this);

		this.isFallBurst = isFallBurst;
		this.isCharged = false;
		this.playerFallDistance = player.getFallDistance();
		this.chargeTime = getConfig().getLong("Abilities.Air.AirBurst.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Air.AirBurst.Cooldown");
		double threshold = getConfig().getDouble("Abilities.Air.AirBurst.FallThreshold");
		this.pushFactor = getConfig().getDouble("Abilities.Air.AirBurst.PushFactor");
		this.damage = getConfig().getDouble("Abilities.Air.AirBurst.Damage");
		double[] angles = {getConfig().getDouble("Abilities.Air.AirBurst.AnglePhi"),
				getConfig().getDouble("Abilities.Air.AirBurst.AngleTheta")};
		this.fallThreshold = BloodRules.squall_burst_settings(threshold, angles);
		this.blastAnglePhi = angles[0];
		this.blastAngleTheta = angles[1];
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
		var decision98 = BloodGate.AirBurst_progress_decision1.observe(player.getWorld() == castWorld);
		if (decision98.probe == 2) decision98 = decision98.observe(bPlayer.canBendIgnoreBinds(this));
		boolean eligible = decision98.accept();
		int preparation = BloodRules.trace_prepare(isFallBurst, eligible && !isFallBurst ? getRunningTicks() : 0, eligible);
		var gate158 = BloodGate.AirBurst_progress_gate1.observe(preparation == TRACE_OP_STOP);
		if (gate158.probe == 2) gate158 = gate158.observe(preparation == TRACE_OP_CHECK_BIND);
		if (gate158.probe == 3) gate158 = gate158.observe(AirInput.retains(this, preparedSlots));
		if (gate158.accept()) {
			this.remove();
			return;
		}

        int phase = BloodRules.squall_phase(isFallBurst, playerFallDistance, fallThreshold,
                isFallBurst && useWave(), !isFallBurst && player.isSneaking(), observedSneak, getRunningTicks(),
                chargeTime, isCharged);
        switch (phase) {
            case 0 -> { remove(); return; }
            case 1 -> { launchWave(false); return; }
            case 2 -> {
                if (Stamina.spend(this, false)) {
                    fallBurst();
                    bPlayer.addCooldown(this);
                }
                remove();
                return;
            }
            case 3 -> { resolveHeld(false); return; }
        }
        observedSneak = true;
        boolean ready = isCharged = phase == 5;
		ChargeParticles.gather(player.getLocation().add(0, .9, 0), getRunningTicks(),
				CastTiming.ticksFromMillis(chargeTime), ready, sneakParticles,
				at -> playAirbendingParticles(at, 1, .02, .02, .02));
	}

	boolean pendingCharge() {
		return BloodRules.squall_pending(isStarted(), isRemoved(), isFallBurst, waveOrigin != null, chargeResolved);
	}

	private boolean chargeReady() {
		this.isCharged = BloodRules.squall_release(getRunningTicks(),
                chargeTime, isCharged, false) == 2;
        return this.isCharged;
	}

	private void resolveHeld(final boolean cone) {
		if (!this.pendingCharge()) return;
		// Switching away keeps the charge, but only an AirBurst bind receives the release.
		boolean eligible = player.getWorld() == castWorld && getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())
				&& bPlayer.canBendIgnoreBinds(this);
		var liveBranch23 = BloodGate.AirBurst_resolveHeld_branch1.observe(BloodRules.trace_prepare(false, eligible ? getRunningTicks() : 0, eligible) == TRACE_OP_STOP);
		if (liveBranch23.probe == 2) liveBranch23 = liveBranch23.observe(AirInput.retains(this, preparedSlots));
		if (liveBranch23.accept()) {
			this.chargeResolved = true;
			this.remove();
			return;
		}
		int action = BloodRules.squall_release(getRunningTicks(),
                chargeTime, isCharged, cone);
        if (action == 1) return;
        this.chargeResolved = true;
        if (action == 0) { remove(); return; }
        this.isCharged = true;
        if (this.useWave()) {
			this.launchWave(cone);
			return;
		}
		int release = BloodRules.squall_commit(false, Stamina.spend(this, false), false, true, cone);
		if (release == 0) { remove(); return; }
		this.bPlayer.addCooldown(this);
		if (release == 1) this.startConeBurst();
		else this.sphereBurst();
		this.remove();
	}

	public static void releaseCharge(final Player player) {
		for (final AirBurst burst : List.copyOf(getAbilities(player, AirBurst.class))) {
			if (burst.pendingCharge()) burst.resolveHeld(false);
		}
	}

	private boolean useWave() {
		return getConfig().getBoolean("Abilities.Air.AirBurst.ExpandingWave", BloodTuning.Read_Air_AirBurst_ExpandingWave);
	}

	private void launchWave(boolean cone) {
		Location origin = player.getLocation().add(0, 1, 0);
		var decision99 = BloodGate.AirBurst_launchWave_decision1.observe(AirMovementRoute.loaded(origin));
		if (decision99.probe == 2) decision99 = decision99.observe(com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, origin));
		if (decision99.probe == 3) decision99 = decision99.observe(Stamina.spend(this, false));
		boolean paid = decision99.accept();
		var decision100 = BloodGate.AirBurst_launchWave_decision2.observe(paid);
		if (decision100.probe == 2) decision100 = decision100.observe(isRemoved());
		boolean removed = decision100.accept();
		if (BloodRules.squall_commit(true, paid, removed, paid && !removed && player.getWorld() == castWorld, cone) != 3) {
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
		var decision101 = BloodGate.AirBurst_showBurst_decision1.observe(burstShown);
		if (decision101.probe == 2) decision101 = decision101.observe(!BloodRules.squall_show(isRemoved(), player.getWorld() == castWorld, ray == null || ray.isStarted(), ray != null && ray.isRemoved()));
		if (decision101.accept()) return;
		burstShown = true;
		ExplosionDebris.burst(this, origin, Material.WHITE_STAINED_GLASS);
	}

	private boolean reachable(Location point) {
		double[] p = new double[3];
		if (!BloodRules.trace_route(waveCone, waveOrigin.getX(), waveOrigin.getY(), waveOrigin.getZ(),
				point.getX(), point.getY(), point.getZ(), waveAim.getX(), waveAim.getY(), waveAim.getZ(), p)) return false;
		return AirMovementRoute.clear(this, waveOrigin, new Vector(p[0], p[1], p[2]), .05);
	}

    private static final double[] WAVE_TRIG = new double[96 * 2];
    static {
        for (int i = 0; i < 96; i++) {
            double theta = i * Math.PI * (3 - Math.sqrt(5));
            WAVE_TRIG[2*i] = Math.cos(theta);
            WAVE_TRIG[2*i+1] = Math.sin(theta);
        }
    }

	private void progressWave() {
		var gate159 = BloodGate.AirBurst_progressWave_gate1.observe(AirMovementRoute.loaded(waveOrigin));
		if (gate159.probe == 2) gate159 = gate159.observe(player.getWorld() != waveOrigin.getWorld());
		if (gate159.probe == 3) gate159 = gate159.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate159.probe == 4) gate159 = gate159.observe(com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, waveOrigin));
		if (gate159.accept()) {
			remove();
			return;
		}
		double previous = waveRadius;
        double[] front = new double[2 + 96 * 3];
        int[] commands = new int[97];
        boolean finished = BloodRules.trace_wave(previous,
                getConfig().getDouble("Abilities.Air.AirBurst.WaveRadius", BloodTuning.Read_Air_AirBurst_WaveRadius),
                getConfig().getDouble("Abilities.Air.AirBurst.ExpansionSpeed", BloodTuning.Read_Air_AirBurst_ExpansionSpeed), waveCone,
                waveOrigin.getX(), waveOrigin.getY(), waveOrigin.getZ(), waveAim.getX(), waveAim.getY(), waveAim.getZ(),
                WAVE_TRIG, front, commands);
        waveRadius = front[0];
        final int cellLimit = commands[96];
        final double searchPadding = front[1 + 96 * 3];
        for (int i = 0; i < 96; i++) {
            if (commands[i] == 0) continue;
            Location at = waveOrigin.clone().add(front[3*i+1], front[3*i+2], front[3*i+3]);
            if (!AirMovementRoute.clear(this, waveOrigin, at.toVector().subtract(waveOrigin.toVector()), .05)) continue;
			ContactFields.intercept(this, at);
			if (isRemoved()) return;
			if (commands[i] == 2) at.getWorld().spawnParticle(org.bukkit.Particle.CLOUD, at, 1, .06, .06, .06, 0);
			if (waveCells.size() >= cellLimit) continue;
			var block = at.getBlock();
			if (waveCells.contains(block)) continue;
			boolean fire = com.projectsevenhavens.ability.FireAbility.isFire(block.getType());
			int effect = BloodRules.trace_wave_cell(fire, !fire && block.getType() == Material.LAVA
					&& block.getBlockData() instanceof org.bukkit.block.data.Levelled);
			if (effect != TRACE_OP_SKIP) {
				waveCells.add(block);
				if (effect == TRACE_OP_EXTINGUISH) AirMechanisms.extinguish(this, block);
				else {
					var liveBranch24 = BloodGate.AirBurst_progressWave_branch1.observe(effect == TRACE_OP_HARDEN);
					if (liveBranch24.probe == 2) liveBranch24 = liveBranch24.observe(AirMechanisms.mayBreak(this, block));
					if (liveBranch24.accept()) AirMechanisms.harden(this, block);
				}
			}
			var gate160 = BloodGate.AirBurst_progressWave_gate2.observe(isRemoved());
			if (gate160.probe == 2) gate160 = gate160.observe(player.getWorld() != castWorld);
			if (gate160.accept()) return;
		}
		for (Entity entity : com.projectsevenhavens.GeneralMethods.getEntitiesAroundPoint(this, waveOrigin, waveRadius + searchPadding)) {
			if (!(entity instanceof org.bukkit.entity.LivingEntity living)) continue;
			var liveBranch25 = BloodGate.AirBurst_progressWave_branch2.observe(entity == player);
			if (liveBranch25.probe == 2) liveBranch25 = liveBranch25.observe(waveHits.contains(entity.getUniqueId()));
			if (liveBranch25.accept()) continue;
			if (!AirWallImpact.allowed(this, living)) continue;
            if (entity instanceof Player other) {
                var liveBranch26 = BloodGate.AirBurst_progressWave_branch3.observe(com.projectsevenhavens.command.Commands.invincible.contains(other.getName()));
                if (liveBranch26.probe == 2) liveBranch26 = liveBranch26.observe(player.canSee(other));
                if (liveBranch26.accept()) continue;
            }
			Location center = entity.getBoundingBox().getCenter().toLocation(waveOrigin.getWorld());
			double distance = center.distance(waveOrigin);
			var decision102 = BloodGate.AirBurst_progressWave_decision1.observe(BloodRules.gust_burst_hit(distance, waveRadius, entity.getWidth(), previous));
			if (decision102.probe == 2) decision102 = decision102.observe(AirShield.blocksAttack(this, center));
			if (decision102.probe == 3) decision102 = decision102.observe(reachable(center));
			if (decision102.probe == 4) decision102 = decision102.observe(AirMovementRoute.clear(this, waveOrigin, center.toVector().subtract(waveOrigin.toVector()), .1));
			if (decision102.accept()) continue;
			waveHits.add(entity.getUniqueId());
			double[] v = new double[3];
			int contact = BloodRules.finalfunnel_burst(damage, false, 0, 0, 0, 0,
                    waveOrigin.getX(), waveOrigin.getY(), waveOrigin.getZ(),
                    center.getX(), center.getY(), center.getZ(), pushFactor, v);
			if (contact == TRACE_OP_DAMAGE) {
				double before = living.getHealth() + living.getAbsorptionAmount();
				com.projectsevenhavens.util.DamageHandler.damageEntity(living, damage, this);
				if (isRemoved()) return;
				if (!AirWallImpact.allowed(this, living)) continue;
				contact = BloodRules.finalfunnel_burst(damage, true,
						living.getBoundingBox().getCenter().distanceSquared(center.toVector()), before,
						living.getHealth(), living.getAbsorptionAmount(),
                        waveOrigin.getX(), waveOrigin.getY(), waveOrigin.getZ(),
                        center.getX(), center.getY(), center.getZ(), pushFactor, v);
			}
			if (contact != TRACE_OP_PUSH) continue;
            Vector push = new Vector(v[0], v[1], v[2]);
			com.projectsevenhavens.GeneralMethods.trySetVelocity(this, entity, push, (affected, actual) ->
					affected == entity && !isRemoved() && living.isValid() && !living.hasMetadata("BendingImmunity")
					&& AirWallImpact.allowed(this, living) && BloodRules.trace_push_contact(
							living.getBoundingBox().getCenter().distanceSquared(center.toVector()), true)
					&& AirMovementRoute.permitsImpulse(this, entity, actual));
			if (isRemoved()) return;
			var effectGate19 = BloodGate.AirBurst_progressWave_effect1.observe(entity.getFireTicks() > 0);
			if (effectGate19.probe == 2) effectGate19 = effectGate19.observe(AirWallImpact.allowed(this, living));
			if (effectGate19.accept()) entity.setFireTicks(0);
		}
		if (finished) remove();
	}

	private void fallBurst() {
		if (!bPlayer.isOnCooldown("AirBurst")) emitRays(player.getLocation(), true, false);
	}

	// Re-read latitude spacing after each row. A child cast may edit the parent
	// while it starts. Azimuth spacing is fixed only for that particular row.
	private void emitRays(Location origin, boolean falling, boolean cone) {
		Vector aim = cone ? origin.getDirection() : new Vector();
		double[] row = new double[1 + 4 * 96];
		double[] cursor = new double[2];
		boolean first = true;
		while (BloodRules.finalfunnel_latitude(first, falling, blastAngleTheta, cursor)) {
			double cutoff = Math.toRadians(cursor[1]);
			first = false;
			double latitude = Math.toRadians(cursor[0]);
			double sine = Math.sin(latitude), cosine = Math.cos(latitude);
			double spacing = blastAnglePhi;
			row[0] = 0;
			boolean more;
			do {
				int end = BloodRules.squall_azimuth(spacing, sine, row);
				for (int i = 1; i < end; i += 4) {
					double angle = Math.toRadians(row[i]);
					row[i] = Math.cos(angle);
					row[i + 1] = Math.sin(angle);
				}
				BloodRules.squall_rays(sine, cosine, cone, aim.getX(), aim.getY(), aim.getZ(), end, row);
				if (cone) {
					for (int i = 4; i < end; i += 4) row[i] = (float) Math.acos(row[i]);
				}
				more = BloodRules.trace_fan(falling, cone, end, cutoff, row);
				for (int i = 1; i < end; i += 4) {
					int action = (int) row[i + 3];
					if (action == TRACE_OP_SKIP) continue;
					Vector direction = new Vector(row[i], row[i + 1], row[i + 2]);
					AirBlast blast = new AirBlast(player, origin, direction, pushFactor, this);
					blast.setDamage(damage);
					if (action == TRACE_OP_STAGGER) {
						blast.setShowParticles(false);
						blasts.add(blast);
					}
					showBurst(origin, blast);
				}
			} while (more);
		}
	}

	public static void coneBurst(final Player player) {
		if (BloodGate.AirBurst_sneakEdge.observe(player.isSneaking()).accept()) return;
		for (final AirBurst burst : List.copyOf(getAbilities(player, AirBurst.class))) {
			if (burst.pendingCharge()) {
				burst.resolveHeld(true);
				return;
			}
		}
	}

	private void startConeBurst() {
		if (isCharged) emitRays(GeneralMethods.getBendingEye(player), false, true);
	}

	public void handleSmoothParticles() {
		int[] delays = new int[96];
		int next = 0;
		for (int i = 0; i < this.blasts.size(); i++) {
			final AirBlast blast = this.blasts.get(i);
			if (i == next) next += BloodRules.trace_delays(i, particlePercentage, delays);
			int toggleTime = delays[i % delays.length];
			new BukkitRunnable() {
				@Override
				public void run() {
					blast.setShowParticles(true);
				}
			}.runTaskLater(ProjectSevenHavens.plugin, toggleTime);
		}
	}

	private void sphereBurst() {
		if (isCharged) emitRays(player.getEyeLocation(), false, false);
		handleSmoothParticles();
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
		return com.projectsevenhavens.util.BloodCatalog.AirBurst.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.AirBurst.isHarmlessAbility;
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
