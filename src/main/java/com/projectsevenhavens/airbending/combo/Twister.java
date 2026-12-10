package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.airbending.AirShield;

import java.util.ArrayList;

import com.projectsevenhavens.ability.util.ComboUtil;
import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ClickType;

public class Twister extends AirAbility implements ComboAbility {

	public static enum AbilityState {
		TWISTER_MOVING, TWISTER_STATIONARY
	}

	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private long time;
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

		

		if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			return;
		}

		if (this.bPlayer.isOnCooldown(this)) {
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

		this.bPlayer.addCooldown(this);
		this.start();
	}

	@Override
	public String getName() {
		return "Twister";
	}

	@Override
	public void progress() {
		if (this.player.isDead() || !this.player.isOnline() || System.currentTimeMillis() - getStartTime() > 120000
				|| currentLoc != null && !player.getWorld().equals(currentLoc.getWorld())) {
			this.remove();
			return;
		} else if (this.currentLoc != null && GeneralMethods.isRegionProtectedFromBuild(this, this.currentLoc)) {
			this.remove();
			return;
		}

		if (this.destination == null) {
			this.state = AbilityState.TWISTER_MOVING;
			this.direction = this.player.getEyeLocation().getDirection().clone().normalize();
			this.direction.setY(0);
			this.origin = this.player.getLocation().add(this.direction.clone().multiply(2));
			this.destination = this.player.getLocation().add(this.direction.clone().multiply(this.range));
			this.currentLoc = this.origin.clone();
		}
		if (this.travelDistance < this.origin.toVector().setY(0).distance(this.destination.toVector().setY(0)) && this.state == AbilityState.TWISTER_MOVING) {
			Vector step = this.direction.clone().multiply(Math.clamp(this.speed, 0, 4));
            this.currentLoc.add(step);
            this.travelDistance += step.length();
		} else if (this.state == AbilityState.TWISTER_MOVING) {
			this.state = AbilityState.TWISTER_STATIONARY;
			this.time = System.currentTimeMillis();
		} else if (System.currentTimeMillis() - this.time >= this.twisterRemoveDelay) {
			this.remove();
			return;
		} else if (GeneralMethods.isRegionProtectedFromBuild(this, this.currentLoc)) {
			this.remove();
			return;
		}

		final Block topBlock = GeneralMethods.getTopBlock(this.currentLoc, 3, -3);
		if (topBlock == null) {
			this.remove();
			return;
		}
		this.currentLoc.setY(topBlock.getLocation().getY());

		if (GeneralMethods.isRegionProtectedFromBuild(this, currentLoc) || AirShield.blocksAttack(this, currentLoc.clone().add(0, 1, 0))) { remove(); return; }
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
				if (!GeneralMethods.isRegionProtectedFromBuild(this, animLoc)) playAirbendingParticles(animLoc, 1, 0, 0, 0);
			}
		}
		if (getConfig().getBoolean("Properties.Air.PlaySound")) this.currentLoc.getWorld().playSound(this.currentLoc, org.bukkit.Sound.ENTITY_CREEPER_HURT, 1, 2);

		for (int i = 0; i < height; i += 3) {
			for (final Entity entity : this.currentLoc.getWorld().getNearbyEntities(this.currentLoc.clone().add(0, i, 0), radius * .75, radius * .75, radius * .75)) {
				if (affectedEntities.size() >= 64) break;
				if (canLift(entity)) {
					this.affectedEntities.add(entity);
				}
			}
		}

		affectedEntities.removeIf(entity -> !canLift(entity));
		for (final Entity entity : this.affectedEntities) {
			if (GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation()) || ((entity instanceof Player) && Commands.invincible.contains(((Player) entity).getName()))) {
				continue;
			}
			final Vector forceDir = GeneralMethods.getDirection(entity.getLocation(), this.currentLoc.clone().add(0, height, 0));
			GeneralMethods.setVelocity(this, entity, forceDir.clone().normalize().multiply(0.3));
		}
	}

	private boolean canLift(Entity entity) {
		if (!entity.isValid() || entity.equals(player) || entity.isInsideVehicle() || !entity.getWorld().equals(player.getWorld())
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
}
