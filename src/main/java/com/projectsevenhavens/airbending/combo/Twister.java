package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirWallImpact;

import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.ClickType;

public class Twister extends AirAbility implements ComboAbility {

	public static enum AbilityState {
		TWISTER_MOVING, TWISTER_STATIONARY
	}

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private long stationaryTick = -1;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.HEIGHT)
	private double twisterHeight;
	@Attribute(Attribute.RADIUS)
	private double twisterRadius;
	private double travelDistance;
    private double twisterDegreeParticles;
	private double twisterHeightParticles;
	private double twisterRemoveDelay;
	private AbilityState state;
	private Location origin;
	private Location currentLoc;
	private Location destination;
	private Vector direction;
	private final java.util.Set<Entity> affectedEntities = new java.util.LinkedHashSet<>();

	public Twister(final Player player) {
		super(player);

		

		var gate336 = BloodGate.Twister_Twister_gate1.observe(this.bPlayer == null);
		if (gate336.probe == 2) gate336 = gate336.observe(this.bPlayer.canBendIgnoreBindsCooldowns(this));
		if (gate336.accept()) {
			return;
		}

		var decision236 = BloodGate.Twister_Twister_decision1.observe(this.bPlayer.isOnCooldown(this));
		if (decision236.probe == 2) decision236 = decision236.observe(hasAbility(player, Twister.class));
		if (decision236.probe == 3) decision236 = decision236.observe(BloodTuning.Quota_TwisterCasts.admit(getAbilities(Twister.class).size()));
		if (decision236.accept()) {
			return;
		}

		this.range = getConfig().getDouble("Abilities.Air.Twister.Range");
		this.speed = getConfig().getDouble("Abilities.Air.Twister.Speed");
		this.cooldown = getConfig().getLong("Abilities.Air.Twister.Cooldown");
		this.twisterHeight = getConfig().getDouble("Abilities.Air.Twister.Height");
		this.twisterRadius = getConfig().getDouble("Abilities.Air.Twister.Radius");
		this.twisterDegreeParticles = getConfig().getDouble("Abilities.Air.Twister.DegreesPerParticle");
		this.twisterHeightParticles = getConfig().getDouble("Abilities.Air.Twister.HeightPerParticle");
		this.twisterRemoveDelay = getConfig().getLong("Abilities.Air.Twister.RemoveDelay");

		this.recalculateAttributes();
		if (!this.setTravelPath()) return;
		this.start();
		var gate337 = BloodGate.Twister_Twister_gate2.observe(isStarted());
		if (gate337.probe == 2) gate337 = gate337.observe(isRemoved());
		if (gate337.accept()) {
			com.projectsevenhavens.airbending.Tornado.release(player);
			this.bPlayer.addCooldown(this);
		}
	}

	@Override
	public String getName() {
		return "Twister";
	}

	@Override
	public void progress() {
		var decision237 = BloodGate.Twister_progress_decision1.observe(!BloodRules.currents_twister_active(player.isDead(), player.isOnline(), getRunningTicks(), player.getWorld() == currentLoc.getWorld()));
		if (decision237.probe == 2) decision237 = decision237.observe(allowedCenter(currentLoc));
		if (decision237.accept()) {
			this.remove();
			return;
		}
		long now = getCurrentTick();
		int phase = BloodRules.currents_twister_phase(state == AbilityState.TWISTER_MOVING,
				now, stationaryTick, twisterRemoveDelay);
		var gate338 = BloodGate.Twister_progress_gate1.observe(phase < 0);
		if (gate338.probe == 2) gate338 = gate338.observe(phase > 0);
		if (gate338.probe == 3) gate338 = gate338.observe(advanceCenter(now));
		if (gate338.accept()) {
			this.remove();
			return;
		}
		if (AirShield.blocksAttack(this, this.currentLoc.clone().add(0, 1, 0))) {
			this.remove();
			return;
		}

		double[] angles = new double[722];
		int end = BloodRules.currents_twister_angles(twisterDegreeParticles, angles);
		for (int i = 0; i < end; i += 2) {
			double angle = Math.toRadians(angles[i]);
			angles[i] = Math.cos(angle);
			angles[i + 1] = Math.sin(angle);
		}
		double[] column = new double[2 + 3 * 1024];
		int[] slices = new int[3 + 11];
		int limit = BloodRules.vortexes_column(twisterHeight, twisterRadius, twisterHeightParticles, angles, end, column, slices);
		final double height = column[0], radius = column[1];
		for (int i = 2; i < limit; i += 3) {
			Location animLoc = currentLoc.clone().add(column[i], column[i + 1], column[i + 2]);
			if (allowedCenter(animLoc)) playAirbendingParticles(animLoc, 1, 0, 0, 0);
		}
		if (getConfig().getBoolean("Properties.Air.PlaySound")) this.currentLoc.getWorld().playSound(this.currentLoc, org.bukkit.Sound.ENTITY_CREEPER_HURT, 1, 2);

		for (int i = 3; i < slices[2]; i++) {
			Location slice = this.currentLoc.clone().add(0, slices[i], 0);
			if (!loaded(slice)) continue;
			var gate339 = BloodGate.Twister_progress_gate2.observe(this.allowedCenter(slice));
			if (gate339.probe == 2) gate339 = gate339.observe(reactAt(slice));
			if (gate339.accept()) { remove(); return; }
			int seen = 0;
			for (final Entity entity : slice.getWorld().getNearbyEntities(slice, radius, radius, radius)) {
				var liveBranch48 = BloodGate.Twister_progress_branch1.observe(++seen > slices[0]);
				if (liveBranch48.probe == 2) liveBranch48 = liveBranch48.observe(affectedEntities.size() >= slices[1]);
				if (liveBranch48.accept()) break;
				if (exposed(entity, slice.clone().add(0, .1, 0))) {
					this.affectedEntities.add(entity);
				}
			}
		}

		Location top = currentLoc.clone().add(0, height, 0);
		affectedEntities.removeIf(entity -> !exposed(entity, top));
		double[] columnImpulse = new double[3];
		for (Entity entity : java.util.List.copyOf(affectedEntities)) {
			Location feet = entity.getLocation();
			if (!BloodRules.airstream_transport(feet.getX(), feet.getY(), feet.getZ(),
					top.getX(), top.getY(), top.getZ(), 0, true, columnImpulse)) continue;
			Vector lift = new Vector(columnImpulse[0], columnImpulse[1], columnImpulse[2]);
			GeneralMethods.trySetVelocity(this, entity, lift, (affected, actual) ->
					affected == entity && !isRemoved() && exposed(entity, top)
							&& AirMovementRoute.permitsImpulse(this, entity, actual));
			if (isRemoved()) return;
		}
	}

	private boolean setTravelPath() {
		if (!Double.isFinite(this.range)) return false;
		Location feet = this.player.getLocation();
		Vector look = GeneralMethods.getBendingEye(this.player).getDirection();
		double[] path = new double[6];
		BloodRules.currents_twister_path(range, look.getX(), look.getY(), look.getZ(), path);
		this.direction = new Vector(path[0], 0, path[1]);
		Location launch = feet.clone().add(path[2], 0, path[3]);
		if (!this.allowedCenter(launch)) return false;
		this.currentLoc = this.aboveSupport(launch);
		if (!this.allowedCenter(this.currentLoc)) return false;
		this.origin = this.currentLoc.clone();
		this.destination = feet.clone().add(path[4], 0, path[5]);
		this.state = AbilityState.TWISTER_MOVING;
		return true;
	}

	private boolean advanceCenter(long now) {
		double[] deltaXZ = {direction.getX(), direction.getY(), direction.getZ(), 0, 0, 0, 0};
		int action = BloodRules.airstream_stride(origin.getX(), origin.getZ(), destination.getX(), destination.getZ(),
				travelDistance, speed, deltaXZ);
		if (action < 0) return false;
		if (action == 0) {
			this.beginLinger(now);
			return true;
		}
		Location at = this.currentLoc.clone().add(new Vector(deltaXZ[0], deltaXZ[1], deltaXZ[2]));
		if (!this.allowedCenter(at)) return false;
		Location next = this.aboveSupport(at);
		double[] delta = new double[3];
		int samples = BloodRules.airstream_support_path(currentLoc.getX(), currentLoc.getY(), currentLoc.getZ(),
				next.getX(), next.getY(), next.getZ(), delta);
		double[] path = new double[4 + 3 * Math.min(samples, 32)];
		for (long first = 1; first <= samples; first += 32) {
			int end = BloodRules.vortexes_route(2, samples, (int) first, delta[0], delta[1], delta[2], path);
			for (int i = 4; i < end; i += 3) {
				Location sample = currentLoc.clone().add(path[i], path[i+1], path[i+2]);
				var gate340 = BloodGate.Twister_advanceCenter_gate1.observe(allowedCenter(sample));
				if (gate340.probe == 2) gate340 = gate340.observe(AirShield.blocksAttack(this, sample.add(0, deltaXZ[6], 0)));
				if (gate340.accept()) return false;
			}
		}
		this.currentLoc = next;
		boolean linger = BloodRules.airstream_commit(travelDistance, action, deltaXZ);
		this.travelDistance = deltaXZ[5];
		if (linger) this.beginLinger(now);
		return true;
	}

	private void beginLinger(long now) {
		this.state = AbilityState.TWISTER_STATIONARY;
		this.stationaryTick = now;
	}

	private Location aboveSupport(final Location at) {
		double[] scan = new double[14];
		int end = BloodRules.vortexes_support(at.getY(), scan);
		for (int i = 0; i < end; i += 2) {
			Location feet = at.clone();
			feet.setY(scan[i]);
			Location above = feet.clone();
			above.setY(scan[i+1]);
			if (!loaded(feet) || !loaded(above)) continue;
			Block floor = feet.getBlock();
			var gate341 = BloodGate.Twister_aboveSupport_gate1.observe(floor.getType().isSolid());
			if (gate341.probe == 2) gate341 = gate341.observe(floor.isLiquid());
			if (gate341.probe == 3) gate341 = gate341.observe(floor.getRelative(BlockFace.UP).isPassable());
			if (gate341.accept()) {
				Location center = at.clone();
				center.setY(floor.getY() + 1);
				return center;
			}
		}
		// Tall Twister keeps its current altitude over gaps; it is not the ground-only low variant.
		return at;
	}

	private boolean loaded(final Location at) {
		World world = at == null ? null : at.getWorld();
		return world != null && world == this.player.getWorld() && world.getWorldBorder().isInside(at)
				&& at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean allowedCenter(final Location at) {
		var policy = BloodGate.Twister_allowedCenter;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> loaded(at);
		        case 2 -> GeneralMethods.isRegionProtectedFromBuild(this, at);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean exposed(Entity entity, Location from) {
		var gate342 = BloodGate.Twister_exposed_gate1.observe(canLift(entity));
		if (gate342.probe == 2) gate342 = gate342.observe(from.getWorld() != entity.getWorld());
		if (gate342.accept()) return false;
		Location contact = entity.getBoundingBox().getCenter().toLocation(entity.getWorld());
		var decision238 = BloodGate.Twister_exposed_decision1.observe(AirShield.blocksAttack(this, contact));
		if (decision238.probe == 2) decision238 = decision238.observe(AirMovementRoute.clear(this, from, contact.toVector().subtract(from.toVector()), .1));
		return decision238.accept();
	}

	private boolean withinLiftRange(Entity entity) {
		boolean self = entity.equals(player);
		var decision239 = BloodGate.Twister_withinLiftRange_decision1.observe(self);
		if (decision239.probe == 2) decision239 = decision239.observe(entity.isInsideVehicle());
		boolean mounted = decision239.accept();
		var decision240 = BloodGate.Twister_withinLiftRange_decision2.observe(self);
		if (decision240.probe == 2) decision240 = decision240.observe(mounted);
		if (decision240.probe == 3) decision240 = decision240.observe(entity.getWorld().equals(player.getWorld()));
		boolean same = decision240.accept();
		return BloodRules.vortexes_lift_target(self, mounted, same,
				same ? entity.getLocation().distanceSquared(player.getLocation()) : 0);
	}

	private boolean canLift(Entity entity) {
		if (!entity.isValid() || entity.isDead() || entity.hasMetadata("BendingImmunity") || !entity.getPassengers().isEmpty()
				|| entity instanceof Player target && (target.getGameMode() == org.bukkit.GameMode.SPECTATOR || Commands.invincible.contains(target.getName()))
                || entity instanceof org.bukkit.entity.Projectile projectile && !AirWallImpact.opposingProjectile(this, projectile)
				|| !withinLiftRange(entity)
				|| GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) return false;
		String type = entity.getType().name();
		int kind = BloodRules.airstream_kind(entity instanceof org.bukkit.entity.LivingEntity,
				false, false, type.endsWith("_DISPLAY"), type.equals("INTERACTION"));
		if (kind == BloodRules.AIRSTREAM_OP_LIVING)
			return AirWallImpact.allowed(this, (org.bukkit.entity.LivingEntity) entity);
		return kind == BloodRules.AIRSTREAM_OP_LOOSE;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Twister.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Twister.isHarmlessAbility;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	@Override
	public Location getLocation() {
		return this.origin;
	}

	public void setLocation(final Location location) {
		this.origin = location;
	}

	@Override
	public Object createNewComboInstance(final Player player) {
		return new Twister(player);
	}

	@Override
	public ArrayList<AbilityInformation> getCombination() {
		return ComboUtil.generateCombinationFromList(this, ConfigManager.defaultConfig.get().getStringList("Abilities.Air.Twister.Combination"));
	}

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.WIND;
    }
}
