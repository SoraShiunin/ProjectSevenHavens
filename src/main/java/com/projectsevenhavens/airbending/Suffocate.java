package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.List;

import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

/**
 * Suffocate
 *
 * Suffocate is an air ability that causes entities to be surrounded by a sphere
 * air that causes constant damage after a configurable delay. Suffocate also
 * causes Blinding and Slowing affects to entities depending on how the ability
 * is configured. While in AvatarState this ability can be used on multiple
 * entities within a large radius. If the user is damaged while performing this
 * ability then the ability is removed.
 */
public class Suffocate extends AirAbility {

	public static enum SpiralType {
		HORIZONTAL1, HORIZONTAL2, VERTICAL1, VERTICAL2, DIAGONAL1, DIAGONAL2
	};

	private final World castWorld;
	private final int castSlot;
	private boolean ending;
	private boolean started;
	private int channelTick;
	private final java.util.Map<LivingEntity, Integer> arrivals = new java.util.IdentityHashMap<>();
	private boolean requireConstantAim;
	private boolean canSuffocateUndead;
	private int particleCount;
	@Attribute(Attribute.CHARGE_DURATION)
	private long chargeTime;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.RADIUS)
	private double radius;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	private double damageDelay;
	private double damageRepeat;
	private double slow;
	private double slowRepeat;
	private double slowDelay;
	private double constantAimRadius;
	private double blind;
	private double blindDelay;
	private double blindRepeat;
	private double animationSpeed;
	private Suffocate ability;
	private ArrayList<SuffocateSpiral> tasks;
    private boolean interrupted;
	private ArrayList<LivingEntity> targets;

	public Suffocate(final Player player) {
		super(player);
		this.castWorld = player == null ? null : player.getWorld();
		this.castSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
		this.ability = this;
		if (this.bPlayer == null || !this.bPlayer.canBend(this)) {
			return;
		} else if (hasAbility(player, Suffocate.class) || getAbilities(Suffocate.class).size() >= 256) {
			return;
		}

		this.started = false;
		this.requireConstantAim = getConfig().getBoolean("Abilities.Air.Suffocate.RequireConstantAim");
		this.canSuffocateUndead = getConfig().getBoolean("Abilities.Air.Suffocate.CanBeUsedOnUndeadMobs");
		this.particleCount = getConfig().getInt("Abilities.Air.Suffocate.AnimationParticleAmount");
		this.animationSpeed = Math.clamp(getConfig().getDouble("Abilities.Air.Suffocate.AnimationSpeed"), 0, 20);
		this.chargeTime = Math.clamp(getConfig().getLong("Abilities.Air.Suffocate.ChargeTime"), 0, 600000);
		this.cooldown = getConfig().getLong("Abilities.Air.Suffocate.Cooldown");
		this.range = Math.clamp(getConfig().getDouble("Abilities.Air.Suffocate.Range"), 0, 128);
		this.radius = Math.clamp(getConfig().getDouble("Abilities.Air.Suffocate.AnimationRadius"), .05, 8);
		this.constantAimRadius = getConfig().getDouble("Abilities.Air.Suffocate.RequireConstantAimRadius");
		this.damage = getConfig().getDouble("Abilities.Air.Suffocate.Damage");
		this.damageDelay = getConfig().getDouble("Abilities.Air.Suffocate.DamageInitialDelay");
		this.damageRepeat = getConfig().getDouble("Abilities.Air.Suffocate.DamageInterval");
		this.slow = Math.clamp(getConfig().getInt("Abilities.Air.Suffocate.SlowPotency"), 0, 255);
		this.slowRepeat = getConfig().getDouble("Abilities.Air.Suffocate.SlowInterval");
		this.slowDelay = getConfig().getDouble("Abilities.Air.Suffocate.SlowDelay");
		this.blind = getConfig().getInt("Abilities.Air.Suffocate.BlindPotentcy");
		this.blindDelay = getConfig().getDouble("Abilities.Air.Suffocate.BlindDelay");
		this.blindRepeat = getConfig().getDouble("Abilities.Air.Suffocate.BlindInterval");
		this.targets = new ArrayList<>();
		this.tasks = new ArrayList<>();

		if (this.particleCount < 1) {
			this.particleCount = 1;
		} else if (this.particleCount > 2) {
			this.particleCount = 2;
		}

		if (this.bPlayer.isAvatarState()) {
			for (final Entity ent : GeneralMethods.getEntitiesAroundPoint(this, player.getLocation(), this.range)) {
				if (ent instanceof LivingEntity living && this.targets.size() < 16 && validTarget(living)) {
					this.targets.add((LivingEntity) ent);
				}
			}
		} else {
			Location eye = GeneralMethods.getBendingEye(player);
			var direction = eye.getDirection();
			for (int step = 0; step < range && targets.isEmpty(); step++) {
				var offset = direction.clone().multiply(step);
				if (!AirMovementRoute.clear(this, eye, offset, .01)) break;
				var point = eye.clone().add(offset);
				for (Entity body : castWorld.getNearbyEntities(point, .5, .5, .5)) {
					if (body instanceof LivingEntity living && validTarget(living)) {
						targets.add(living);
						break;
					}
				}
			}
        }
		if (!targets.isEmpty()) this.start(false);
	}

	private boolean validTarget(LivingEntity target) {
		return target != player && target.isValid() && !target.isDead() && !(target instanceof ArmorStand)
				&& target.getWorld() == castWorld && player.getWorld() == castWorld && AirWallImpact.allowed(this, target)
                && target.getLocation().distanceSquared(player.getEyeLocation()) <= range * range
                && !target.hasMetadata("BendingImmunity")
                && !(target instanceof Player other && (!other.isOnline()
                || other.getGameMode() == org.bukkit.GameMode.CREATIVE || other.getGameMode() == org.bukkit.GameMode.SPECTATOR))
				&& !(target instanceof Player other && com.projectsevenhavens.command.Commands.invincible.contains(other.getName()))
				&& (canSuffocateUndead || !GeneralMethods.isUndead(target))
				&& AirMovementRoute.clear(this, player.getEyeLocation(),
						target.getBoundingBox().getCenter().subtract(player.getEyeLocation().toVector()), .05);
	}

	private boolean pulse(int contactTick, double delay, double repeat, int factor) {
		int elapsed = contactTick - Math.clamp((int)(delay * 20), 0, 12000);
		return elapsed >= 0 && elapsed % Math.clamp((int)(repeat * 20 * factor), 1, 12000) == 0;
	}

	public static void interrupt(Player player) {
		Suffocate active = getAbility(player, Suffocate.class);
		if (active != null && !active.ending) {
			active.interrupted = true;
            active.cooldown = Math.max(active.cooldown, getConfig().getLong("Abilities.Air.Suffocate.InterruptedCooldown", 12000));
			active.remove();
		}
	}
	public static void slotChanged(final Player player, final int nextSlot) {
		final Suffocate active = getAbility(player, Suffocate.class);
		if (active != null && active.castSlot != nextSlot) active.remove();
	}

	public static void worldChanged(final Player player) {
		final Suffocate active = getAbility(player, Suffocate.class);
		if (active != null && active.castWorld != player.getWorld()) active.remove();
	}

	private boolean holdsChannel() {
		return !this.ending && !this.isRemoved() && player.isOnline() && !player.isDead()
				&& player.getWorld() == this.castWorld && player.getInventory().getHeldItemSlot() == this.castSlot
				&& player.isSneaking() && getRunningTicks() <= 12000;
	}

    @Override
    public boolean consumesSustainedStamina() {
        return started && holdsChannel();
    }

    @Override
    public void progress() {
		if (!holdsChannel()) { remove(); return; }
        for (LivingEntity target : List.copyOf(targets)) {
            if (!validTarget(target)) breakSuffocateLocal(target);
        }
		if (this.targets.size() == 0 || !this.bPlayer.canBendIgnoreCooldowns(this)) {
			this.remove();
			return;
		}

		if (this.requireConstantAim) {
			double dist = 0;
			if (this.player.getWorld().equals(this.targets.get(0).getWorld())) {
				LivingEntity first = this.targets.get(0);
				dist = this.player.getEyeLocation().distance(first.getLocation().add(0, first.getHeight() * .9, 0));
			}
			final Location eye = GeneralMethods.getBendingEye(player);
            final Location targetLoc = eye.clone().add(eye.getDirection().multiply(dist));
			double aimRadius = Math.clamp(this.constantAimRadius, .05, 16);
            final var aim = org.bukkit.util.BoundingBox.of(targetLoc.toVector(), aimRadius, aimRadius, aimRadius);

			for (LivingEntity target : List.copyOf(targets)) {
				if (!aim.overlaps(target.getBoundingBox())) {
					this.breakSuffocateLocal(target);
				}
			}
			if (this.targets.size() == 0) {
				this.remove();
				return;
			}
		}

		if (getRunningTicks() < (this.chargeTime + 49L) / 50L) {
			ChargeParticles.gather(player.getLocation().add(0, .95, 0), getRunningTicks(),
					(chargeTime + 49L) / 50L, false, particleCount, at -> playAirbendingParticles(at, 1, 0, 0, 0));
			return;
		} else if (!this.started) {
			if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false) || !holdsChannel()) { remove(); return; }
			this.started = true;
		}

		for (LivingEntity target : List.copyOf(targets)) {
			if (!holdsChannel()) { remove(); return; }
			if (!targets.contains(target)) continue;
			if (!validTarget(target)) {
				breakSuffocateLocal(target);
				continue;
			}
			Integer arrived = arrivals.get(target);
			if (arrived == null) {
				Location eye = GeneralMethods.getBendingEye(player);
				Location at = target.getBoundingBox().getCenter().toLocation(castWorld);
				double distance = EffectTravel.reach(channelTick, 1.25, range + 2);
				Location tip = EffectTravel.tip(eye, at, distance);
				playAirbendingParticles(tip, 2, .06, .06, .06);
				if (channelTick == 0 || eye.distanceSquared(at) > distance * distance) continue;
				arrived = channelTick;
				arrivals.put(target, arrived);
			}
			int contactTick = channelTick - arrived;
			if (damage > 0 && pulse(contactTick, damageDelay, damageRepeat, 1)) {
				double oldHealth = target.getHealth() + target.getAbsorptionAmount();
				DamageHandler.damageEntity(target, damage, this);
				if (!holdsChannel()) { remove(); return; }
				if (!targets.contains(target)) continue;
				if (!validTarget(target) || target.getHealth() + target.getAbsorptionAmount() >= oldHealth) {
					breakSuffocateLocal(target);
					continue;
				}
			}
			if (slow > 0 && pulse(contactTick, slowDelay, slowRepeat, 4)) {
				target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, Math.clamp((int)(slowRepeat * 20), 1, 12000), Math.clamp((int)slow, 0, 255)));
				if (!holdsChannel()) { remove(); return; }
				if (!targets.contains(target)) continue;
				if (!validTarget(target)) {
					breakSuffocateLocal(target);
					continue;
				}
			}
			if (blind > 0 && pulse(contactTick, blindDelay, blindRepeat, 1)) {
				target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Math.clamp((int)(blindRepeat * 20), 1, 12000), Math.clamp((int)blind, 0, 255)));
				if (!holdsChannel()) { remove(); return; }
				if (!targets.contains(target)) continue;
				if (!validTarget(target)) {
					breakSuffocateLocal(target);
					continue;
				}
			}
			this.animate(target);
		}
		channelTick++;
		if (this.targets.isEmpty()) this.remove();
	}

	/** Stops an entity from being suffocated **/
	public static void breakSuffocate(final Entity entity) {
		for (final Suffocate suffocate : getAbilities(Suffocate.class)) {
			if (suffocate.started && !suffocate.ending && !suffocate.isRemoved() && suffocate.targets.contains(entity)) {
				suffocate.breakSuffocateLocal(entity);
			}
		}
	}

	/** Checks if an entity is being suffocated **/
	public static boolean isBreathbent(final Entity entity) {
		for (final Suffocate suffocate : getAbilities(Suffocate.class)) {
			if (suffocate.arrivals.containsKey(entity)) {
				if (suffocate.started && !suffocate.ending && !suffocate.isRemoved()) return true;
			}
		}
		return false;
	}

	/** Determines if a player is Suffocating entities **/
	public static boolean isChannelingSphere(final Player player) {
		return hasAbility(player, Suffocate.class);
	}

	/**
	 * Removes an instance of Suffocate if player is the one suffocating
	 * entities
	 **/
	public static void remove(final Player player) {
		final Suffocate suff = getAbility(player, Suffocate.class);
		if (suff != null) {
			suff.remove();
		}
	}

	/**
	 * Removes all instances of Suffocate at loc within the radius threshold.
	 * The location of a Suffocate is defined at the benders location, not the
	 * location of the entities being suffocated.
	 *
	 * @param causer The player causing this instance to be removed
	 **/
	public static boolean removeAtLocation(final Player causer, final Location loc, final double radius) {
		if (causer == null) {
			return false;
		}
		for (final Suffocate suff : getAbilities(Suffocate.class)) {
			if (!suff.player.equals(causer)) {
				final Location playerLoc = suff.getPlayer().getLocation();
				if (playerLoc.getWorld().equals(loc.getWorld()) && playerLoc.distanceSquared(loc) <= radius * radius) {
					suff.remove();
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Animates this instance of the Suffocate ability. Depending on the
	 * specific time (dt) the ability will create a different set of
	 * SuffocationSpirals.
	 */
	public void animate(final LivingEntity target) {
		if (tasks.size() >= 2040) return;
        final int steps = 8 * this.particleCount;

		final long dt = (channelTick - arrivals.getOrDefault(target, channelTick)) * 50L;
		final long delay = Math.max(1, 2 / this.particleCount);
		final long t1 = (long) (1500 * this.animationSpeed);
		final long t2 = (long) (2500 * this.animationSpeed);
		final long t3 = (long) (5000 * this.animationSpeed);
		final long t4 = (long) (6000 * this.animationSpeed);
		if (dt < t1) {
			new SuffocateSpiral(target, steps, this.radius, delay, 0, 0.25 - (0.25 * dt / t1), 0, SpiralType.HORIZONTAL1);
			new SuffocateSpiral(target, steps, this.radius, delay, 0, 0.25 - (0.25 * dt / t1), 0, SpiralType.HORIZONTAL2);
		} else if (dt < t2) {
			new SuffocateSpiral(target, steps, this.radius, delay, 0, 0, 0, SpiralType.HORIZONTAL1);
			new SuffocateSpiral(target, steps * 2, this.radius, delay, 0, 0, 0, SpiralType.VERTICAL1);
			new SuffocateSpiral(target, steps * 2, this.radius, delay, 0, 0, 0, SpiralType.VERTICAL2);
		} else if (dt < t3) {
			new SuffocateSpiral(target, steps, this.radius, delay, 0, 0, 0, SpiralType.HORIZONTAL1);
			new SuffocateSpiral(target, steps, this.radius, delay, 0, 0, 0, SpiralType.VERTICAL1);
			new SuffocateSpiral(target, steps, this.radius, delay, 0, 0, 0, SpiralType.VERTICAL2);
		} else if (dt < t4) {
			new SuffocateSpiral(target, steps, this.radius - Math.min(this.radius * 3 / 4, (this.radius * 3.0 / 4 * ((double) (dt - t3) / (double) (t4 - t3)))), delay, 0, 0, 0, SpiralType.HORIZONTAL1);
			new SuffocateSpiral(target, steps, this.radius - Math.min(this.radius * 3 / 4, (this.radius * 3.0 / 4 * ((double) (dt - t3) / (double) (t4 - t3)))), delay, 0, 0, 0, SpiralType.VERTICAL1);
			new SuffocateSpiral(target, steps, this.radius - Math.min(this.radius * 3 / 4, (this.radius * 3.0 / 4 * ((double) (dt - t3) / (double) (t4 - t3)))), delay, 0, 0, 0, SpiralType.VERTICAL2);
		} else {
			new SuffocateSpiral(target, steps, this.radius - (this.radius * 3.0 / 4.0), delay, 0, 0, 0, SpiralType.HORIZONTAL1);
			new SuffocateSpiral(target, steps, this.radius - (this.radius * 3.0 / 4.0), delay, 0, 0, 0, SpiralType.VERTICAL1);
			new SuffocateSpiral(target, steps, this.radius - (this.radius * 3.0 / 4.0), delay, 0, 0, 0, SpiralType.VERTICAL2);
		}
	}

	/** Stops an entity from being suffocated **/
	public void breakSuffocateLocal(final Entity entity) {
        if (!targets.remove(entity)) return;
		arrivals.remove(entity);
        tasks.removeIf(spiral -> {
            if (spiral.target != entity) return false;
            spiral.cancel();
            return true;
        });
    }
	/** Removes this instance of the ability **/
	@Override
	public void remove() {
		if (this.ending || this.isRemoved()) return;
		this.ending = true;
		arrivals.clear();
		super.remove();
		if (this.tasks != null) {
			for (SuffocateSpiral spiral : List.copyOf(this.tasks)) spiral.cancel();
			this.tasks.clear();
		}
		if (started || interrupted) this.bPlayer.addCooldown(this);
	}

	/**
	 * Animates a Spiral of air particles around a location or a targetted
	 * entity. The direction of the spiral is determined by SpiralType, and each
	 * type is calculated independently from one another.
	 */
	public class SuffocateSpiral extends BukkitRunnable {
		private Location startLoc;
		private final Location loc;
		private LivingEntity target;
		private final int totalSteps;
		private final double radius;
		private final double dx, dy, dz;
		private final SpiralType type;
		private int i;

		/**
		 * @param lent The entity to animate the spiral around
		 * @param totalSteps Amount of times it will be animated
		 * @param radius The radius of the spiral
		 * @param interval The speed of the animation
		 * @param dx x offset
		 * @param dy y offset
		 * @param dz z offset
		 * @param type Spiral animation direction
		 */
		public SuffocateSpiral(final LivingEntity lent, final int totalSteps, final double radius, final long interval, final double dx, final double dy, final double dz, final SpiralType type) {
			this.target = lent;
			this.totalSteps = totalSteps;
			this.radius = radius;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.type = type;
			this.loc = this.target.getEyeLocation();
			this.i = 0;
			this.runTaskTimer(ProjectSevenHavens.plugin, 0L, interval);
			Suffocate.this.tasks.add(this);
		}

		/**
		 * @param startLoc Initial location
		 * @param totalSteps Amount of times it will be animated
		 * @param radius The radius of the spiral
		 * @param interval The speed of the animation
		 * @param dx x offset
		 * @param dy y offset
		 * @param dz z offset
		 * @param type Spiral animation direction
		 */
		public SuffocateSpiral(final Location startLoc, final int totalSteps, final double radius, final long interval, final double dx, final double dy, final double dz, final SpiralType type) {
			this.startLoc = startLoc;
			this.totalSteps = totalSteps;
			this.radius = radius;
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			this.type = type;
			this.loc = startLoc.clone();
			this.i = 0;
			this.runTaskTimer(ProjectSevenHavens.plugin, 0L, interval);
			Suffocate.this.tasks.add(this);
		}

		/**
		 * Starts the initial animation, and removes itself when it is finished.
		 */
		@Override
		public void run() {
			Location tempLoc;
			if (this.target != null) {
				if (ending || !targets.contains(target) || !target.isValid() || target.getWorld() != castWorld) {
					cancel();
					tasks.remove(this);
					return;
				}
				tempLoc = this.target.getLocation().add(0, this.target.getHeight() * .9 - .5, 0);
			} else {
				tempLoc = this.startLoc.clone();
			}

			if (this.type == SpiralType.HORIZONTAL1) {
				this.loc.setX(tempLoc.getX() + this.radius * Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setY(tempLoc.getY() + this.dy * this.i);
				this.loc.setZ(tempLoc.getZ() + this.radius * Math.sin(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
			} else if (this.type == SpiralType.HORIZONTAL2) {
				this.loc.setX(tempLoc.getX() + this.radius * -Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setY(tempLoc.getY() + this.dy * this.i);
				this.loc.setZ(tempLoc.getZ() + this.radius * -Math.sin(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
			} else if (this.type == SpiralType.VERTICAL1) {
				this.loc.setX(tempLoc.getX() + this.radius * Math.sin(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setY(tempLoc.getY() + this.radius * Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setZ(tempLoc.getZ() + this.dz * this.i);
			} else if (this.type == SpiralType.VERTICAL2) {
				this.loc.setX(tempLoc.getX() + this.dx * this.i);
				this.loc.setY(tempLoc.getY() + this.radius * Math.sin(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setZ(tempLoc.getZ() + this.radius * Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
			} else if (this.type == SpiralType.DIAGONAL1) {
				this.loc.setX(tempLoc.getX() + this.radius * Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setY(tempLoc.getY() + this.radius * Math.sin(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setZ(tempLoc.getZ() + this.radius * -Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
			} else if (this.type == SpiralType.DIAGONAL2) {
				this.loc.setX(tempLoc.getX() + this.radius * Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setY(tempLoc.getY() + this.radius * Math.sin(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
				this.loc.setZ(tempLoc.getZ() + this.radius * Math.cos(Math.toRadians((double) this.i / (double) this.totalSteps * 360)));
			}

			if (this.loc.getWorld() != castWorld || !AirMovementRoute.loaded(this.loc)) {
				cancel();
				tasks.remove(this);
				return;
			}
			if (!GeneralMethods.isRegionProtectedFromBuild(Suffocate.this, this.loc))
				playAirbendingParticles(this.loc, 0, 0, 0, 0, 1);

			if (this.i == this.totalSteps + 1) {
				this.cancel();
                tasks.remove(this);
			}
			this.i++;
		}
	}

	@Override
	public String getName() {
		return "Suffocate";
	}

	@Override
	public Location getLocation() {
		// canBend checks the cast world before the constructor selects any targets.
		if (this.targets != null && !this.targets.isEmpty()) {
			return this.targets.get(0).getLocation();
		} else if (this.player != null) {
			return this.player.getLocation();
		}
		return null;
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
		locations.add(this.player.getLocation());
		return locations;
	}

	@Override
	public boolean isStarted() {
		return this.started;
	}

	public void setStarted(final boolean started) {
		this.started = started;
	}

	public boolean isRequireConstantAim() {
		return this.requireConstantAim;
	}

	public void setRequireConstantAim(final boolean requireConstantAim) {
		this.requireConstantAim = requireConstantAim;
	}

	public boolean isCanSuffocateUndead() {
		return this.canSuffocateUndead;
	}

	public void setCanSuffocateUndead(final boolean canSuffocateUndead) {
		this.canSuffocateUndead = canSuffocateUndead;
	}

	public int getParticleCount() {
		return this.particleCount;
	}

	public void setParticleCount(final int particleCount) {
		this.particleCount = particleCount;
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

	public void setRange(final double range) {
		this.range = range;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getDamageDelay() {
		return this.damageDelay;
	}

	public void setDamageDelay(final double damageDelay) {
		this.damageDelay = damageDelay;
	}

	public double getDamageRepeat() {
		return this.damageRepeat;
	}

	public void setDamageRepeat(final double damageRepeat) {
		this.damageRepeat = damageRepeat;
	}

	public double getSlow() {
		return this.slow;
	}

	public void setSlow(final double slow) {
		this.slow = slow;
	}

	public double getSlowRepeat() {
		return this.slowRepeat;
	}

	public void setSlowRepeat(final double slowRepeat) {
		this.slowRepeat = slowRepeat;
	}

	public double getSlowDelay() {
		return this.slowDelay;
	}

	public void setSlowDelay(final double slowDelay) {
		this.slowDelay = slowDelay;
	}

	public double getConstantAimRadius() {
		return this.constantAimRadius;
	}

	public void setConstantAimRadius(final double constantAimRadius) {
		this.constantAimRadius = constantAimRadius;
	}

	public double getBlind() {
		return this.blind;
	}

	public void setBlind(final double blind) {
		this.blind = blind;
	}

	public double getBlindDelay() {
		return this.blindDelay;
	}

	public void setBlindDelay(final double blindDelay) {
		this.blindDelay = blindDelay;
	}

	public double getBlindRepeat() {
		return this.blindRepeat;
	}

	public void setBlindRepeat(final double blindRepeat) {
		this.blindRepeat = blindRepeat;
	}

	public double getAnimationSpeed() {
		return this.animationSpeed;
	}

	public void setAnimationSpeed(final double animationSpeed) {
		this.animationSpeed = animationSpeed;
	}

	public ArrayList<BukkitRunnable> getTasks() {
		return new ArrayList<>(this.tasks);
	}

	public ArrayList<LivingEntity> getTargets() {
		return this.targets;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}
}
