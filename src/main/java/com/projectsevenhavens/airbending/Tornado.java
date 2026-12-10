package com.projectsevenhavens.airbending;

import org.bukkit.block.Block;
import java.util.Map;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;

public class Tornado extends AirAbility {

	@Attribute(Attribute.COOLDOWN)
	private final long cooldown;
	@Attribute(Attribute.DURATION)
	private final long duration;
	private int numberOfStreams;
	private int particleCount;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute(Attribute.HEIGHT)
	private double maxHeight;
	@Attribute(Attribute.KNOCKBACK)
	private double playerPushFactor;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.RANGE)
	private double range;
	private double npcPushFactor;
	private double currentHeight;
	private double currentRadius;
	private Location origin;
	private int age;
	private final Map<Integer, Integer> angles;

	public Tornado(final Player player) {
		super(player);

		this.cooldown = getConfig().getLong("Abilities.Air.Tornado.Cooldown");
		this.duration = getConfig().getLong("Abilities.Air.Tornado.Duration");
		this.range = getConfig().getDouble("Abilities.Air.Tornado.Range");
		this.maxHeight = getConfig().getDouble("Abilities.Air.Tornado.Height");
		this.playerPushFactor = getConfig().getDouble("Abilities.Air.Tornado.PlayerPushFactor");
		this.radius = getConfig().getDouble("Abilities.Air.Tornado.Radius");
		this.npcPushFactor = getConfig().getDouble("Abilities.Air.Tornado.NpcPushFactor");
		this.speed = getConfig().getDouble("Abilities.Air.Tornado.Speed");
		this.numberOfStreams = 3;
		this.particleCount = 1;
		this.angles = new ConcurrentHashMap<>();
		for (int i = 0; i < this.numberOfStreams; i++) {
			this.angles.put(i, 120 * i);
		}
		this.origin = ground();
		if (this.origin == null || !this.bPlayer.canBend(this) || GeneralMethods.isRegionProtectedFromBuild(this, this.origin)) {
			return;
		}

		this.start();
        if (!isStarted()) return;
        this.flightHandler.createInstance(player, this.getName());
		player.setAllowFlight(true);
	}

	@Override
	public void progress() {
		if (this.player.getEyeLocation().getBlock().isLiquid() || !this.player.isSneaking() || !this.bPlayer.canBend(this)) {
			this.bPlayer.addCooldown(this);
			this.remove();
			return;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, this.origin)) {
			this.remove();
			return;
		} else if (this.duration != 0) {
			if (this.getStartTime() + this.duration <= System.currentTimeMillis()) {
				this.bPlayer.addCooldown(this);
				this.remove();
				return;
			}
		}
		this.rotateTornado();
	}

	@Override
	public void remove() {
        if (!isStarted()) { super.remove(); return; }
		super.remove();
		this.flightHandler.removeInstance(this.player, this.getName());
	}

	private Location ground() {
		int reach = Math.max(1, Math.min(64, (int) range));
		Block block = player.getTargetBlockExact(reach);
		if (block == null) {
			Location aim = player.getEyeLocation();
			block = aim.add(aim.getDirection().multiply(Math.min(24, reach))).getBlock();
			for (int i = 0; i <= Math.min(24, maxHeight) + 4; i++) {
				if (block.getType().isSolid() || block.isLiquid()) break;
				if (block.getY() <= block.getWorld().getMinHeight()) return null;
				block = block.getRelative(0, -1, 0);
			}
		}
		return block.getType().isSolid() && block.getType() != Material.BARRIER && !block.isLiquid()
				? block.getLocation().add(.5, 1, .5) : null;
	}

	private boolean clear(Location from, Location to) {
		Vector delta = to.toVector().subtract(from.toVector());
		double distance = delta.length();
		return distance < .001 || from.getWorld().rayTraceBlocks(from, delta.normalize(), distance,
				org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private void rotateTornado() {
		Location target = ground();
		if (target == null) {
			remove();
			return;
		}
		Vector step = target.toVector().subtract(origin.toVector());
		double limit = Math.max(0, Math.min(3, speed));
		if (step.length() > limit) step.normalize().multiply(limit);
		Location next = origin.clone().add(step);
		if (GeneralMethods.isRegionProtectedFromBuild(this, next)
				|| !clear(origin.clone().add(0, 1, 0), next.clone().add(0, 1, 0))) {
			remove();
			return;
		}
		origin = next;
		double maximum = Math.clamp(maxHeight, 3, 64);
        currentHeight = Math.min(maximum, 2 + age++);
        double scale = currentHeight / maximum;
        currentRadius = Math.clamp(radius, 0, 32) * scale;
        int bands = Math.max(1, (int) (.3 * maximum));
        int stepHeight = Math.max(1, (int) maximum / bands);
        double rotation = age * 25.0 * (int) Math.clamp(speed, 0, 3);
        for (int layer = 0, band = 0; layer <= maximum && band < 32; layer += stepHeight, band++) {
            double angle = Math.toRadians(band * 90 + rotation);
            double visualRadius = currentRadius * layer / maximum;
            Location point = origin.clone().add(visualRadius * Math.cos(angle), scale * layer, visualRadius * Math.sin(angle));
            if (GeneralMethods.isRegionProtectedFromBuild(this, point)) continue;
            playAirbendingParticles(point, Math.clamp(particleCount, 1, 16));
            if (getConfig().getBoolean("Properties.Air.PlaySound")
                    && java.util.concurrent.ThreadLocalRandom.current().nextInt(20) == 0) {
                point.getWorld().playSound(point, org.bukkit.Sound.ENTITY_CREEPER_HURT, 1, 2);
            }
        }

        int considered = 0;
        Location center = origin.clone().add(0, currentHeight / 2, 0);
        for (Entity entity : origin.getWorld().getNearbyEntities(center, currentRadius, currentHeight / 2 + 1, currentRadius)) {
            if (++considered > 128) break;
            if (!(entity instanceof LivingEntity || entity instanceof Projectile)
                    || entity.isDead() || entity.isInsideVehicle()
                    || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())
                    || entity instanceof LivingEntity living && !AirWallImpact.allowed(this, living)) continue;
            Vector offset = entity.getLocation().add(0, entity.getHeight() / 2, 0).toVector().subtract(origin.toVector());
            double y = offset.getY();
            double horizontal = Math.hypot(offset.getX(), offset.getZ());
            if (y <= 0 || y >= currentHeight || horizontal >= currentRadius * y / currentHeight
                    || !clear(origin.clone().add(0, Math.max(.2, y), 0), origin.clone().add(offset))) continue;

            Vector motion;
            if (entity == player) {
                motion = player.getEyeLocation().getDirection();
                double heightFraction = y / currentHeight;
                motion.setY(heightFraction >= .95 ? 0 : heightFraction >= .85 ? 6 * (.95 - heightFraction) : .6);
            } else {
                double angle = Math.toRadians(100);
                double lift = entity instanceof Player ? .05 * playerPushFactor : .7 * npcPushFactor;
                motion = horizontal > .00001
                        ? new Vector((offset.getX() * Math.cos(angle) - offset.getZ() * Math.sin(angle)) / horizontal,
                            lift, (offset.getX() * Math.sin(angle) + offset.getZ() * Math.cos(angle)) / horizontal)
                        : new Vector(0, lift, 0);
            }
            GeneralMethods.setVelocity(this, entity, motion.multiply(scale));
            entity.setFallDistance(0);
            breakBreathbendingHold(entity);
		}
	}

	@Override
	public String getName() {
		return "Tornado";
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
	public double getCollisionRadius() {
		return this.getRadius();
	}

	public Location getOrigin() {
		return this.origin;
	}

	public void setOrigin(final Location origin) {
		this.origin = origin;
	}

	public int getNumberOfStreams() {
		return this.numberOfStreams;
	}

	public void setNumberOfStreams(final int numberOfStreams) {
		this.numberOfStreams = numberOfStreams;
	}

	public int getParticleCount() {
		return this.particleCount;
	}

	public void setParticleCount(final int particleCount) {
		this.particleCount = particleCount;
	}

	public double getSpeed() {
		return this.speed;
	}

	public void setSpeed(final double speed) {
		this.speed = speed;
	}

	public double getMaxHeight() {
		return this.maxHeight;
	}

	public void setMaxHeight(final double maxHeight) {
		this.maxHeight = maxHeight;
	}

	public double getPlayerPushFactor() {
		return this.playerPushFactor;
	}

	public void setPlayerPushFactor(final double playerPushFactor) {
		this.playerPushFactor = playerPushFactor;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public double getNpcPushFactor() {
		return this.npcPushFactor;
	}

	public void setNpcPushFactor(final double npcPushFactor) {
		this.npcPushFactor = npcPushFactor;
	}

	public double getCurrentHeight() {
		return this.currentHeight;
	}

	public void setCurrentHeight(final double currentHeight) {
		this.currentHeight = currentHeight;
	}

	public double getCurrentRadius() {
		return this.currentRadius;
	}

	public void setCurrentRadius(final double currentRadius) {
		this.currentRadius = currentRadius;
	}

	public Map<Integer, Integer> getAngles() {
		return this.angles;
	}
}
