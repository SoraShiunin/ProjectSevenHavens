package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.waterbending.WaterPace;

import com.projectsevenhavens.board.BendingBoardManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ChatUtil;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creature;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.object.HorizontalVelocityTracker;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempPotionEffect;

public class Bloodbending extends BloodAbility {

	private static final Map<Entity, Player> TARGETED_ENTITIES = new ConcurrentHashMap<Entity, Player>();
	private static final Set<EntityType> BLOODLESS_ENTITIES = bloodless();

	private boolean canOnlyBeUsedAtNight;
	@Attribute("CanBeUsedOnUndeadMobs")
	private boolean canBeUsedOnUndeadMobs;
	private boolean onlyUsableDuringMoon;
	@Attribute("CanBloodbendOtherBloodbenders")
	private boolean canBloodbendOtherBloodbenders;
	@Attribute(Attribute.RANGE) @DayNightFactor
	private double range;
	@Attribute(Attribute.DURATION) @DayNightFactor
	private long duration;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.KNOCKBACK) @DayNightFactor
	private double knockback;
	private Entity target;
	private Vector vector;
	private final Map<LivingEntity, BloodTargets.Pulse> incoming = new IdentityHashMap<>();
	private final java.util.Map<Entity, Vector> movement = new java.util.HashMap<>();
	private final Map<Creature, PriorTarget> suppressedTargets = new IdentityHashMap<>();
	private boolean closing;
	private final int startingSlot;
	private final org.bukkit.World castWorld;
	private static final Set<java.util.UUID> STARTING = new HashSet<>();
	private long lastPunch = Long.MIN_VALUE;
	private String actionBarMessage;

	private record PriorTarget(LivingEntity previous, boolean cleared) {}

	public Bloodbending(final Player player) {
		super(player);
		startingSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
		castWorld = player == null ? null : player.getWorld();
		if (bPlayer == null) return;

		final Bloodbending ability = getAbility(player, Bloodbending.class);
		if (ability != null) {
			ability.remove();
			return;
		}

		this.canOnlyBeUsedAtNight = getConfig().getBoolean("Abilities.Water.Bloodbending.CanOnlyBeUsedAtNight");
		this.canBeUsedOnUndeadMobs = getConfig().getBoolean("Abilities.Water.Bloodbending.CanBeUsedOnUndeadMobs");
		this.onlyUsableDuringMoon = getConfig().getBoolean("Abilities.Water.Bloodbending.CanOnlyBeUsedDuringFullMoon");
		this.canBloodbendOtherBloodbenders = getConfig().getBoolean("Abilities.Water.Bloodbending.CanBloodbendOtherBloodbenders");
		this.range = getConfig().getDouble("Abilities.Water.Bloodbending.Range");
		this.duration = getConfig().getInt("Abilities.Water.Bloodbending.Duration");
		this.cooldown = getConfig().getLong("Abilities.Water.Bloodbending.Cooldown");
		this.knockback = getConfig().getDouble("Abilities.Water.Bloodbending.Knockback");
		this.actionBarMessage = ChatUtil.color(ConfigManager.languageConfig.get().getString("Abilities.Water.Bloodbending.ActionBarMessage", "* Bloodbent *"));
		this.vector = new Vector(0, 0, 0);

		if (this.canOnlyBeUsedAtNight && !isNight(player.getWorld()) && !this.bPlayer.canBloodbendAtAnytime()) {
			return;
		} else if (this.onlyUsableDuringMoon && !isFullMoon(player.getWorld()) && !this.bPlayer.canBloodbendAtAnytime()) {
			return;
		} else if (!this.bPlayer.canBend(this) && !this.bPlayer.isAvatarState()) {
			return;
		}

		this.recalculateAttributes(); //We call this so the range is updated based on the modifiers

		// No hold may escape a cancelled or reentrant start. Avatar capture begins on progress.
		if (!STARTING.add(player.getUniqueId())) return;
		try {
			start();
		} finally {
			STARTING.remove(player.getUniqueId());
		}
	}

	@Override
	public double applyModifiers(double value) {
		return canOnlyBeUsedAtNight ? value : super.applyModifiers(value);
	}

	@Override
	public long applyInverseModifiers(long value) {
		return canOnlyBeUsedAtNight ? value : super.applyInverseModifiers(value);
	}

	public static void launch(final Player player) {
		final Bloodbending bloodbending = getAbility(player, Bloodbending.class);
		if (bloodbending == null || bloodbending.closing || bloodbending.lastPunch == getCurrentTick()
				|| !player.isSneaking() || !bloodbending.bPlayer.canBendIgnoreCooldowns(bloodbending)) return;
		bloodbending.lastPunch = getCurrentTick();
		// Prefer a new target even when the controlled group is between it and the caster.
		Entity aimed = bloodbending.aimed(false);
		if (aimed != null && !bloodbending.bPlayer.isAvatarState()) bloodbending.reachFor((LivingEntity) aimed);
		else if (getConfig().getBoolean("Abilities.Water.Bloodbending.LaunchHeldTargets", true)
				&& bloodbending.aimed(true) != null) bloodbending.launch();
	}

	private Entity aimed(boolean held) {
		Location eye = GeneralMethods.getBendingEye(player);
		double reach = Math.clamp(range, 0, 64);
		if (!(reach > 0) || isRemoved() || closing || player.getWorld() != castWorld) return null;
		var hit = castWorld.rayTraceEntities(eye, eye.getDirection(), reach, .45, entity ->
				(held ? TARGETED_ENTITIES.get(entity) == player : !TARGETED_ENTITIES.containsKey(entity))
						&& eligible(entity) && entity.getLocation().distanceSquared(player.getLocation()) <= reach * reach);
		if (hit == null) return null;
		double distance = hit.getHitPosition().distance(eye.toVector());
		if (distance > .001 && castWorld.rayTraceBlocks(eye, eye.getDirection(), distance,
				org.bukkit.FluidCollisionMode.NEVER, true) != null) return null;
		return hit.getHitEntity();
	}

	public static void bindingChanged(Player player, int editedSlot) {
		Bloodbending held = getAbility(player, Bloodbending.class);
		if (held != null && editedSlot == held.startingSlot + 1) held.remove();
	}

	private boolean eligible(Entity entity) {
		if (closing || isRemoved() || player.getWorld() != castWorld || BloodControl.held(entity)
				|| !(entity instanceof LivingEntity) || entity == player || entity instanceof ArmorStand || entity.hasMetadata("BendingImmunity")
				|| BLOODLESS_ENTITIES.contains(entity.getType()) || entity.isDead() || !entity.isValid() || entity.isInvulnerable()
				|| BendingBoardManager.isTeammate(player, entity)
				|| entity.getWorld() != player.getWorld() || RegionProtection.isRegionProtected(this, entity.getLocation())
				|| RegionProtection.isRegionProtected(this, entity.getBoundingBox().getCenter().toLocation(castWorld))
				|| (!canBeUsedOnUndeadMobs && GeneralMethods.isUndead(entity))) return false;
		if (entity instanceof Player other) {
			BendingPlayer bp = BendingPlayer.getBendingPlayer(other);
            return other.isOnline() && player.getWorld().getPVP() && player.canSee(other)
					&& other.getGameMode() != org.bukkit.GameMode.CREATIVE && other.getGameMode() != org.bukkit.GameMode.SPECTATOR
                    && !com.projectsevenhavens.command.Commands.invincible.contains(other.getName())
                    && bp != null && bp.canBeBloodbent() && !bp.isAvatarState()
					&& (canBloodbendOtherBloodbenders || !bp.canBloodbend() && !bp.canBloodbendAtAnytime());
		}
		return true;
	}

	private void reachFor(LivingEntity entity) {
		if (incoming.size() >= 8 || incoming.containsKey(entity)) return;
		incoming.put(entity, new BloodTargets.Pulse(this));
	}

	private void advancePulses() {
		for (LivingEntity entity : List.copyOf(incoming.keySet())) {
			var pulse = incoming.get(entity);
			if (pulse == null || closing || isRemoved()) return;
			if (!eligible(entity) || TARGETED_ENTITIES.containsKey(entity)
					|| !pulse.advance(this, entity, range)) incoming.remove(entity);
			else if (pulse.arrived() && incoming.remove(entity, pulse)) addTarget(entity);
		}
	}

	private void addTarget(Entity entity) {
		if (!player.isSneaking() || !bPlayer.canBendIgnoreCooldowns(this) || !eligible(entity)
				|| entity.getWorld() != castWorld || player.getWorld() != castWorld
				|| player.getLocation().distanceSquared(entity.getLocation()) > range * range
                || TARGETED_ENTITIES.containsKey(entity) || TARGETED_ENTITIES.values().stream().filter(player::equals).count()
						>= Math.clamp(getConfig().getInt("Abilities.Water.Bloodbending.MaxTargets", 8), 1, 8)) return;
		if (closing || isRemoved() || TARGETED_ENTITIES.size() >= 1024
				|| !com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "AddTarget")
				|| closing || isRemoved() || TARGETED_ENTITIES.putIfAbsent(entity, player) != null) return;
		HorizontalVelocityTracker.remove(entity);
		this.target = entity;
		AirAbility.breakBreathbendingHold(entity);
	}

	private void launch() {
		final Location location = this.player.getLocation();
		for (final Entity entity : TARGETED_ENTITIES.keySet()) {
			if (TARGETED_ENTITIES.get(entity) != player || !eligible(entity)) continue;
			final Location target = entity.getLocation().clone();
			Vector vector = new Vector(0, 0, 0);
			if (location.getWorld().equals(target.getWorld())) {
				vector = GeneralMethods.getDirection(location, GeneralMethods.getTargetedLocation(this.player, location.distance(target)));
			}
			if (vector.lengthSquared() < .0001) continue;
			if (GeneralMethods.trySetVelocity(this, entity, vector.normalize().multiply(WaterPace.ATTACK.scale(this.knockback)),
					(affected, actual) -> affected == entity && TARGETED_ENTITIES.get(entity) == player
							&& eligible(entity) && permittedMotion(entity, actual))) {
				new HorizontalVelocityTracker(entity, this.player, 200, this);
			}
		}
		this.remove();
	}

	@Override
	public void progress() {
		final PotionEffect effect = new PotionEffect(PotionEffectType.SLOWNESS, 60, 1);

		if (!this.player.isSneaking() || player.getWorld() != castWorld
				|| !getName().equalsIgnoreCase(bPlayer.getAbilities().get(startingSlot + 1))) {
			this.remove();
			return;
		} else if (this.duration > 0 && getRunningTicks() > Math.round(this.duration / 50.0)) {
			this.remove();
			return;
		}

		if (!this.canBeUsedOnUndeadMobs) {
			for (final Entity entity : TARGETED_ENTITIES.keySet()) {
				if (TARGETED_ENTITIES.get(entity) == player && GeneralMethods.isUndead(entity)) {
					releaseTarget(entity);
				}
			}
		}

		if (this.onlyUsableDuringMoon && !isFullMoon(this.player.getWorld()) && !this.bPlayer.canBloodbendAtAnytime()) {
			this.remove();
			return;
		} else if (this.canOnlyBeUsedAtNight && !isNight(this.player.getWorld()) && !this.bPlayer.canBloodbendAtAnytime()) {
			this.remove();
			return;
		} else if (!this.bPlayer.canBendIgnoreBindsCooldowns(this)) {
			this.remove();
			return;
		}

		if (!this.bPlayer.isAvatarState()) advancePulses();
		else incoming.clear();
		if (closing || isRemoved()) return;
		if (this.bPlayer.isAvatarState()) {
			final ArrayList<Entity> entities = new ArrayList<>();

			for (final Entity entity : GeneralMethods.getEntitiesAroundPoint(this, this.player.getLocation(), this.range)) {
				if (!eligible(entity)) continue;
				if (!TARGETED_ENTITIES.containsKey(entity)) {
					Location start = GeneralMethods.getBendingEye(player);
					Location end = BloodTargets.center((LivingEntity) entity);
					double front = com.projectsevenhavens.interaction.EffectTravel.reach(getRunningTicks(), 1, range + 2);
					if (start.distanceSquared(end) > front * front) {
						Location tip = com.projectsevenhavens.interaction.EffectTravel.tip(start, end, front);
						if (BloodTargets.clear(this, start, tip)) BloodTargets.pulse(tip);
						continue;
					}
					if (front <= 0 || !BloodTargets.clear(this, start, end)) continue;
					if (TARGETED_ENTITIES.size() >= 1024 || TARGETED_ENTITIES.putIfAbsent(entity, player) != null) continue;
					target = entity;
					DamageHandler.damageEntity(entity, 0, this);
				}
				if (TARGETED_ENTITIES.get(entity) != player || !eligible(entity)) continue;
				if (!GeneralMethods.trySetVelocity(this, entity, new Vector(), (affected, actual) ->
						affected == entity && TARGETED_ENTITIES.get(entity) == player
								&& eligible(entity) && permittedMotion(entity, actual))) continue;
				entities.add(entity);
				movement.put(entity, entity.getVelocity().clone());
                new TempPotionEffect((LivingEntity) entity, effect);
                entity.setFallDistance(0);
                if (entity instanceof Creature creature) suppressCreatureTarget(creature);
                if (entity instanceof Player) {
                    ChatUtil.sendActionBar(Element.BLOOD.getColor() + this.actionBarMessage, (Player) entity);
                }
                AirAbility.breakBreathbendingHold(entity);
            }

			for (final Entity entity : TARGETED_ENTITIES.keySet()) {
				if (!entities.contains(entity) && TARGETED_ENTITIES.get(entity) == this.player) {
					releaseTarget(entity);
				}
			}
		} else {
			var group = new ArrayList<Entity>();
            for (Entity entity : TARGETED_ENTITIES.keySet()) {
                if (TARGETED_ENTITIES.get(entity) != player) continue;
                if (!eligible(entity) || player.getLocation().distanceSquared(entity.getLocation()) > range * range) {
                    releaseTarget(entity);
                    continue;
                }
                group.add(entity);
            }
            if (group.isEmpty()) return;
            group.sort(java.util.Comparator.comparing(Entity::getUniqueId));
            double spacing = group.stream().mapToDouble(entity -> entity.getWidth() + .25).reduce(1.25, Math::max);
            Vector aim = GeneralMethods.getBendingEye(player).getDirection();
            var offsets = formation(group.size(), spacing, aim);
            double spread = offsets.stream().mapToDouble(Vector::length).max().orElse(0);
            double distance = Math.min(6, Math.max(1, range - spread - 1.7));
            Location center = player.getEyeLocation();
            for (double step = .2; step <= distance; step += .2) {
                Location next = player.getEyeLocation().add(aim.clone().multiply(step));
                if (next.getBlockY() < castWorld.getMinHeight() || next.getBlockY() >= castWorld.getMaxHeight()
						|| !castWorld.isChunkLoaded(next.getBlockX() >> 4, next.getBlockZ() >> 4)
						|| !next.getBlock().isPassable() || RegionProtection.isRegionProtected(this, next)) break;
                center = next;
            }
            for (int i = 0; i < group.size(); i++) {
                Entity entity = group.get(i);
                Location desired = center.clone().add(offsets.get(i));
                if (!com.projectsevenhavens.util.BlockSource.loaded(desired)
						|| RegionProtection.isRegionProtected(this, desired)) {
                    releaseTarget(entity);
                    continue;
                }
                Vector delta = desired.toVector().subtract(entity.getLocation().toVector());
                double error = delta.length();
                vector = error > .12 ? delta.multiply(WaterPace.ATTACK.scale(Math.min(.5, error * .35)) / error) : new Vector();
                if (entity.hasGravity()) vector.setY(vector.getY() + .0784);
                if (!GeneralMethods.trySetVelocity(this, entity, vector, (affected, actual) ->
                        affected == entity && !closing && TARGETED_ENTITIES.get(entity) == player
                                && eligible(entity) && permittedMotion(entity, actual))) {
                    releaseTarget(entity);
                    continue;
                }
                movement.put(entity, entity.getVelocity().clone());
                new TempPotionEffect((LivingEntity) entity, effect);
                entity.setFallDistance(0);
                if (entity instanceof Creature creature) suppressCreatureTarget(creature);
                if (entity instanceof Player held) ChatUtil.sendActionBar(Element.BLOOD.getColor() + actionBarMessage, held);
                AirAbility.breakBreathbendingHold(entity);
            }
		}
	}
	
    private boolean permittedMotion(Entity entity, Vector actual) {
        if (!Double.isFinite(actual.lengthSquared()) || actual.lengthSquared() > 49) return false;
        int samples = Math.max(1, (int) Math.ceil(actual.length() * 4));
        for (int step = 0; step <= samples; step++) {
            Location point = entity.getLocation().add(actual.clone().multiply(step / (double) samples));
            if (point.getBlockY() < point.getWorld().getMinHeight() || point.getBlockY() >= point.getWorld().getMaxHeight()
                    || !point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                    || RegionProtection.isRegionProtected(this, point)) return false;
        }
        return true;
    }

    @Override
    public boolean consumesSustainedStamina() {
        return TARGETED_ENTITIES.containsValue(player);
    }

    private static List<Vector> formation(int count, double spacing, Vector aim) {
        int columns = (int) Math.ceil(Math.sqrt(count));
        int rows = count / columns;
        int remaining = count % columns;
        double meanColumn = (rows * columns * (columns - 1) / 2d + remaining * (remaining - 1) / 2d) / count;
        double meanRow = (columns * rows * (rows - 1) / 2d + rows * remaining) / count;
        Vector forward = aim.clone().setY(0);
        if (forward.lengthSquared() < 1e-8) forward.setZ(1);
        forward.normalize();
        Vector side = new Vector(forward.getZ(), 0, -forward.getX());
        var offsets = new ArrayList<Vector>(count);
        for (int index = 0; index < count; index++) {
            offsets.add(side.clone().multiply((index % columns - meanColumn) * spacing)
                    .add(forward.clone().multiply((index / columns - meanRow) * spacing)));
        }
        return offsets;
    }

	private static void loadFromConfig(Set<EntityType> set) {
		for (String s : getConfig().getStringList("Abilities.Water.Bloodbending.Bloodless")) {
			try {
				EntityType type = EntityType.valueOf(s);
				if (type != null) {
					set.add(type);
				}
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
	}
	
	private static Set<EntityType> bloodless() {
		Set<EntityType> set = new HashSet<>();
		loadFromConfig(set);
		return set;
	}
	
	public static void loadBloodlessFromConfig() {
		BLOODLESS_ENTITIES.clear();
		loadFromConfig(BLOODLESS_ENTITIES);
	}

	private void suppressCreatureTarget(final Creature creature) {
		if (closing || TARGETED_ENTITIES.get(creature) != this.player) return;
		final PriorTarget before = suppressedTargets.computeIfAbsent(creature,
				mob -> new PriorTarget(mob.getTarget(), false));
		if (creature.getTarget() == null) return;
		creature.setTarget(null);
		if (!before.cleared() && suppressedTargets.get(creature) == before
				&& TARGETED_ENTITIES.get(creature) == this.player && creature.getTarget() == null) {
			suppressedTargets.put(creature, new PriorTarget(before.previous(), true));
		}
	}

	private void releaseTarget(final Entity entity) {
		final boolean released = TARGETED_ENTITIES.get(entity) == this.player
				&& TARGETED_ENTITIES.remove(entity, this.player);
		movement.remove(entity);
		if (!(entity instanceof Creature creature)) return;
		final PriorTarget saved = suppressedTargets.remove(creature);
		if (!released || saved == null || !saved.cleared() || !creature.isValid() || creature.isDead()
				|| creature.getTarget() != null || TARGETED_ENTITIES.containsKey(creature)) return;
		final LivingEntity prior = saved.previous();
		if (prior == null || !prior.isValid() || prior.isDead() || prior.getWorld() != creature.getWorld()) return;
		try {
			creature.setTarget(prior);
		} catch (RuntimeException failure) {
			org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.WARNING,
					"Could not restore a released Bloodbending creature target", failure);
		}
	}

	@Override
	public void remove() {
		if (isRemoved() || closing) return;
		closing = true;
		try {
			if (isStarted() && target != null) bPlayer.addCooldown(this);
		} finally {
			for (final Entity entity : TARGETED_ENTITIES.keySet()) {
				if (TARGETED_ENTITIES.get(entity) == this.player) releaseTarget(entity);
			}
			incoming.clear();
			suppressedTargets.clear();
			movement.clear();
			super.remove();
		}
	}

	public static boolean isBloodbent(final Entity entity) {
		return entity != null && TARGETED_ENTITIES.containsKey(entity);
	}

	public static Location getBloodbendingLocation(final Entity entity) {
		Player owner = entity == null ? null : TARGETED_ENTITIES.get(entity);
		return owner == null ? null : owner.getLocation();
	}

	public static Vector getBloodbendingVector(final Entity entity) {
		if (!TARGETED_ENTITIES.containsKey(entity)) {
			return null;
		}

		final Bloodbending bb = getAbility(TARGETED_ENTITIES.get(entity), Bloodbending.class);
		return bb == null ? null : bb.movement.getOrDefault(entity, bb.vector);
	}

	public static BendingPlayer getBloodbender(final Entity entity) {
		if (!TARGETED_ENTITIES.containsKey(entity)) {
			return null;
		}

		final Bloodbending bb = getAbility(TARGETED_ENTITIES.get(entity), Bloodbending.class);
		return bb == null ? null : bb.getBendingPlayer();
	}
	
	public static Iterable<EntityType> getBloodlessEntities() {
		return BLOODLESS_ENTITIES;
	}

	@Override
	public String getName() {
		return "Bloodbending";
	}

	@Override
	public Location getLocation() {
		if (this.target != null) {
			return this.target.getLocation();
		}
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
		// for collision purposes we only care about the player's location.
		final ArrayList<Location> locations = new ArrayList<>();
		if (this.player != null) {
			locations.add(this.player.getLocation());
		}
		return locations;
	}

	public boolean isCanOnlyBeUsedAtNight() {
		return this.canOnlyBeUsedAtNight;
	}

	public void setCanOnlyBeUsedAtNight(final boolean canOnlyBeUsedAtNight) {
		this.canOnlyBeUsedAtNight = canOnlyBeUsedAtNight;
	}

	public boolean isCanBeUsedOnUndeadMobs() {
		return this.canBeUsedOnUndeadMobs;
	}

	public void setCanBeUsedOnUndeadMobs(final boolean canBeUsedOnUndeadMobs) {
		this.canBeUsedOnUndeadMobs = canBeUsedOnUndeadMobs;
	}

	public boolean isOnlyUsableDuringMoon() {
		return this.onlyUsableDuringMoon;
	}

	public void setOnlyUsableDuringMoon(final boolean onlyUsableDuringMoon) {
		this.onlyUsableDuringMoon = onlyUsableDuringMoon;
	}

	public boolean isCanBloodbendOtherBloodbenders() {
		return this.canBloodbendOtherBloodbenders;
	}

	public void setCanBloodbendOtherBloodbenders(final boolean canBloodbendOtherBloodbenders) {
		this.canBloodbendOtherBloodbenders = canBloodbendOtherBloodbenders;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public long getDuration() {
		return this.duration;
	}

	public void setDuration(final long duration) {
		this.duration = duration;
	}

	public double getKnockback() {
		return this.knockback;
	}

	public void setKnockback(final double knockback) {
		this.knockback = knockback;
	}

	public Entity getTarget() {
		return this.target;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
