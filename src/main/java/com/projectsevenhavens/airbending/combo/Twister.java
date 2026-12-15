package com.projectsevenhavens.airbending.combo;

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

		

		if (this.bPlayer == null || !this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			return;
		}

		if (this.bPlayer.isOnCooldown(this) || hasAbility(player, Twister.class) || getAbilities(Twister.class).size() >= 256) {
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
		if (isStarted() && !isRemoved()) {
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
		if (this.player.isDead() || !this.player.isOnline() || getRunningTicks() > 2400
				|| player.getWorld() != currentLoc.getWorld() || !this.allowedCenter(this.currentLoc)) {
			this.remove();
			return;
		}
		long now = getCurrentTick();
		long linger = this.twisterRemoveDelay <= 0 ? 0 : (long) Math.ceil(this.twisterRemoveDelay / 50d);
		if ((this.state == AbilityState.TWISTER_STATIONARY && now - this.stationaryTick >= linger)
				|| (this.state == AbilityState.TWISTER_MOVING && !this.advanceCenter(now))) {
			this.remove();
			return;
		}
		if (AirShield.blocksAttack(this, this.currentLoc.clone().add(0, 1, 0))) {
			this.remove();
			return;
		}

		final double height = Math.max(.1, Math.min(32, this.twisterHeight));
		final double radius = Math.max(0, Math.min(16, this.twisterRadius));
		int particles = 0;
		for (double y = 0; y < height && particles < 1024; y += Math.max(.1, Math.min(8, this.twisterHeightParticles))) {
			final double animRadius = ((radius / height) * y);
			for (double i = -180; i <= 180 && particles < 1024; i += Math.max(1, Math.min(90, this.twisterDegreeParticles))) {
				final Vector animDir = GeneralMethods.rotateXZ(new Vector(1, 0, 1), i);
				final Location animLoc = this.currentLoc.clone().add(animDir.multiply(animRadius));
				animLoc.add(0, y, 0);
				particles++;
				if (this.allowedCenter(animLoc)) playAirbendingParticles(animLoc, 1, 0, 0, 0);
			}
		}
		if (getConfig().getBoolean("Properties.Air.PlaySound")) this.currentLoc.getWorld().playSound(this.currentLoc, org.bukkit.Sound.ENTITY_CREEPER_HURT, 1, 2);

		for (int i = 0; i < height; i += 3) {
			Location slice = this.currentLoc.clone().add(0, i, 0);
			if (!loaded(slice)) continue;
			if (this.allowedCenter(slice) && reactAt(slice)) { remove(); return; }
			int seen = 0;
			for (final Entity entity : slice.getWorld().getNearbyEntities(slice, radius * .75, radius * .75, radius * .75)) {
				if (++seen > 128 || affectedEntities.size() >= 64) break;
				if (exposed(entity, slice.clone().add(0, .1, 0))) {
					this.affectedEntities.add(entity);
				}
			}
		}

		Location top = currentLoc.clone().add(0, height, 0);
		affectedEntities.removeIf(entity -> !exposed(entity, top));
		for (Entity entity : java.util.List.copyOf(affectedEntities)) {
			Vector lift = top.toVector().subtract(entity.getLocation().toVector());
			if (lift.lengthSquared() < 1e-10) continue;
			GeneralMethods.trySetVelocity(this, entity, lift.normalize().multiply(.3), (affected, actual) ->
					affected == entity && !isRemoved() && exposed(entity, top)
							&& AirMovementRoute.permitsImpulse(this, entity, actual));
			if (isRemoved()) return;
		}
	}

	private boolean setTravelPath() {
		if (!Double.isFinite(this.range)) return false;
		Location feet = this.player.getLocation();
		double reach = Math.clamp(this.range, 0, 128);
		this.direction = GeneralMethods.getBendingEye(this.player).getDirection().normalize().setY(0);
		Location launch = feet.clone().add(this.direction.clone().multiply(Math.min(2, reach)));
		if (!this.allowedCenter(launch)) return false;
		this.currentLoc = this.aboveSupport(launch);
		if (!this.allowedCenter(this.currentLoc)) return false;
		this.origin = this.currentLoc.clone();
		this.destination = feet.clone().add(this.direction.clone().multiply(reach));
		this.state = AbilityState.TWISTER_MOVING;
		return true;
	}

	private boolean advanceCenter(long now) {
		if (!Double.isFinite(this.speed)) return false;
		double remaining = this.origin.toVector().setY(0).distance(this.destination.toVector().setY(0)) - this.travelDistance;
		double stride = Math.min(remaining, Math.clamp(this.speed, 0, 4) * this.direction.length());
		if (stride <= .0001) {
			this.beginLinger(now);
			return true;
		}
		Location at = this.currentLoc.clone().add(this.direction.clone().normalize().multiply(stride));
		if (!this.allowedCenter(at)) return false;
		Location next = this.aboveSupport(at);
		Vector delta = next.toVector().subtract(this.currentLoc.toVector());
		int samples = Math.max(1, (int) Math.ceil(delta.length() / .25));
		for (int i = 1; i <= samples; i++) {
            Location sample = this.currentLoc.clone().add(delta.clone().multiply((double) i / samples));
            if (!this.allowedCenter(sample) || AirShield.blocksAttack(this, sample.add(0, 1, 0))) return false;
		}
		this.currentLoc = next;
		this.travelDistance += stride;
		if (remaining - stride <= .0001) this.beginLinger(now);
		return true;
	}

	private void beginLinger(long now) {
		this.state = AbilityState.TWISTER_STATIONARY;
		this.stationaryTick = now;
	}

	private Location aboveSupport(final Location at) {
		for (int y = 3; y >= -3; y--) {
			Location feet = at.clone().add(0, y, 0);
			Location above = feet.clone().add(0, 1, 0);
			if (!loaded(feet) || !loaded(above)) continue;
			Block floor = feet.getBlock();
			if (floor.getType().isSolid() && !floor.isLiquid() && floor.getRelative(BlockFace.UP).isPassable()) {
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
		return loaded(at) && !GeneralMethods.isRegionProtectedFromBuild(this, at);
	}

	private boolean exposed(Entity entity, Location from) {
		if (!canLift(entity) || from.getWorld() != entity.getWorld()) return false;
		Location contact = entity.getBoundingBox().getCenter().toLocation(entity.getWorld());
		return !AirShield.blocksAttack(this, contact)
				&& AirMovementRoute.clear(this, from, contact.toVector().subtract(from.toVector()), .1);
	}

	private boolean canLift(Entity entity) {
		if (!entity.isValid() || entity.isDead() || entity.hasMetadata("BendingImmunity") || !entity.getPassengers().isEmpty()
				|| entity instanceof Player target && (target.getGameMode() == org.bukkit.GameMode.SPECTATOR || Commands.invincible.contains(target.getName()))
                || entity instanceof org.bukkit.entity.Projectile projectile && !AirWallImpact.opposingProjectile(this, projectile)
				|| entity.equals(player) || entity.isInsideVehicle() || !entity.getWorld().equals(player.getWorld())
				|| entity.getLocation().distanceSquared(player.getLocation()) > 128 * 128
				|| GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) return false;
		String type = entity.getType().name();
		return !type.endsWith("_DISPLAY") && !type.equals("INTERACTION")
				&& (!(entity instanceof org.bukkit.entity.LivingEntity living) || com.projectsevenhavens.airbending.AirWallImpact.allowed(this, living));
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
