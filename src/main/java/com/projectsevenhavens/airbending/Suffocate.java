package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
		var gate293 = BloodGate.Suffocate_Suffocate_gate1.observe(this.bPlayer == null);
		if (gate293.probe == 2) gate293 = gate293.observe(this.bPlayer.canBend(this));
		if (gate293.accept()) {
			return;
		} else {
			var liveBranch62 = BloodGate.Suffocate_open_branch1.observe(hasAbility(player, Suffocate.class));
			if (liveBranch62.probe == 2) liveBranch62 = liveBranch62.observe(BloodTuning.Quota_SuffocateCasts.admit(getAbilities(Suffocate.class).size()));
			if (liveBranch62.accept()) {
			return;
		}
		}

		this.started = false;
		this.requireConstantAim = getConfig().getBoolean("Abilities.Air.Suffocate.RequireConstantAim");
		this.canSuffocateUndead = getConfig().getBoolean("Abilities.Air.Suffocate.CanBeUsedOnUndeadMobs");
		this.particleCount = getConfig().getInt("Abilities.Air.Suffocate.AnimationParticleAmount");
		this.animationSpeed = getConfig().getDouble("Abilities.Air.Suffocate.AnimationSpeed");
		this.chargeTime = getConfig().getLong("Abilities.Air.Suffocate.ChargeTime");
		this.cooldown = getConfig().getLong("Abilities.Air.Suffocate.Cooldown");
		this.range = getConfig().getDouble("Abilities.Air.Suffocate.Range");
		this.radius = getConfig().getDouble("Abilities.Air.Suffocate.AnimationRadius");
		this.constantAimRadius = getConfig().getDouble("Abilities.Air.Suffocate.RequireConstantAimRadius");
		this.damage = getConfig().getDouble("Abilities.Air.Suffocate.Damage");
		this.damageDelay = getConfig().getDouble("Abilities.Air.Suffocate.DamageInitialDelay");
		this.damageRepeat = getConfig().getDouble("Abilities.Air.Suffocate.DamageInterval");
		this.slow = getConfig().getInt("Abilities.Air.Suffocate.SlowPotency");
		this.slowRepeat = getConfig().getDouble("Abilities.Air.Suffocate.SlowInterval");
		this.slowDelay = getConfig().getDouble("Abilities.Air.Suffocate.SlowDelay");
		this.blind = getConfig().getInt("Abilities.Air.Suffocate.BlindPotentcy");
		this.blindDelay = getConfig().getDouble("Abilities.Air.Suffocate.BlindDelay");
		this.blindRepeat = getConfig().getDouble("Abilities.Air.Suffocate.BlindInterval");
		this.targets = new ArrayList<>();
		this.tasks = new ArrayList<>();

		double[] setup = {animationSpeed, range, radius, slow, particleCount, 0};
		chargeTime = BloodRules.gasp_cast(bPlayer.isAvatarState(), chargeTime, setup);
		animationSpeed = setup[0];
		range = setup[1];
		radius = setup[2];
		slow = setup[3];
		particleCount = (int) setup[4];
		int limit = (int) setup[5];

		if (limit > 1) {
			for (final Entity ent : GeneralMethods.getEntitiesAroundPoint(this, player.getLocation(), this.range)) {
				if (ent instanceof LivingEntity living) {
					var liveBranch63 = BloodGate.Suffocate_open_branch2.observe(this.targets.size() < limit);
					if (liveBranch63.probe == 2) liveBranch63 = liveBranch63.observe(validTarget(living));
					if (liveBranch63.accept()) {
					this.targets.add((LivingEntity) ent);
				}
				}
			}
		} else {
			Location eye = GeneralMethods.getBendingEye(player);
			var direction = eye.getDirection();
			double[] samples = new double[128 * 3];
			int steps = BloodRules.gusts_aim_line(direction.getX(), direction.getY(), direction.getZ(), range, samples);
			for (int step = 0; step < steps && targets.isEmpty(); step++) {
				var offset = new org.bukkit.util.Vector(samples[step*3], samples[step*3+1], samples[step*3+2]);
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
		var gate294 = BloodGate.Suffocate_validTarget_gate1.observe(target == player);
		if (gate294.probe == 2) gate294 = gate294.observe(target.isValid());
		if (gate294.probe == 3) gate294 = gate294.observe(target.isDead());
		if (gate294.probe == 4) gate294 = gate294.observe(target instanceof ArmorStand);
		if (gate294.probe == 5) gate294 = gate294.observe(target.getWorld() != castWorld);
		if (gate294.probe == 6) gate294 = gate294.observe(player.getWorld() != castWorld);
		if (gate294.probe == 7) gate294 = gate294.observe(AirWallImpact.allowed(this, target));
		if (gate294.accept()) return false;
		Player other = target instanceof Player p ? p : null;
		GameMode mode = other == null ? null : other.getGameMode();
		var decision185 = BloodGate.Suffocate_validTarget_decision1.observe(BloodRules.flight_target(target.getLocation().distanceSquared(player.getEyeLocation()), range, target.hasMetadata("BendingImmunity"), other == null || other.isOnline(), mode == GameMode.CREATIVE, mode == GameMode.SPECTATOR, other != null && com.projectsevenhavens.command.Commands.invincible.contains(other.getName()), !canSuffocateUndead && GeneralMethods.isUndead(target), canSuffocateUndead));
		if (decision185.probe == 2) decision185 = decision185.observe(AirMovementRoute.clear(this, player.getEyeLocation(), target.getBoundingBox().getCenter().subtract(player.getEyeLocation().toVector()), .05));
		return decision185.accept();
	}

	public static void interrupt(Player player) {
		Suffocate active = getAbility(player, Suffocate.class);
		var liveBranch64 = BloodGate.Suffocate_interrupt_branch1.observe(active != null);
		if (liveBranch64.probe == 2) liveBranch64 = liveBranch64.observe(active.ending);
		if (liveBranch64.accept()) {
			active.interrupted = true;
            active.cooldown = BloodRules.gasp_interrupt(active.cooldown, getConfig().getLong("Abilities.Air.Suffocate.InterruptedCooldown", BloodTuning.Read_Air_Suffocate_InterruptedCooldown));
			active.remove();
		}
	}
	public static void slotChanged(final Player player, final int nextSlot) {
		final Suffocate active = getAbility(player, Suffocate.class);
		var effectGate45 = BloodGate.Suffocate_slotChanged_effect1.observe(active != null);
		if (effectGate45.probe == 2) effectGate45 = effectGate45.observe(active.castSlot != nextSlot);
		if (effectGate45.accept()) active.remove();
	}

	public static void worldChanged(final Player player) {
		final Suffocate active = getAbility(player, Suffocate.class);
		if (active != null && active.castWorld != player.getWorld()) active.remove();
	}

	private boolean holdsChannel() {
		var decision186 = BloodGate.Suffocate_holdsChannel_decision1.observe(ending);
		if (decision186.probe == 2) decision186 = decision186.observe(isRemoved());
		if (decision186.probe == 3) decision186 = decision186.observe(player.isOnline());
		if (decision186.probe == 4) decision186 = decision186.observe(BloodRules.flight_channel( player.isDead(), player.getWorld() == castWorld, player.getInventory().getHeldItemSlot(), castSlot, player.isSneaking(), getRunningTicks()));
		return decision186.accept();
	}

    @Override
    public boolean consumesSustainedStamina() {
        var policy = BloodGate.Suffocate_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> started;
                case 2 -> holdsChannel();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override
    public void progress() {
        long[] clock = new long[2];
        int[] plan = new int[28];
        int op = BloodRules.windwalk_suffocate(holdsChannel(), targets == null ? 0 : targets.size(),
                requireConstantAim, getRunningTicks(), chargeTime, started, clock, plan);
        java.util.Iterator<LivingEntity> snapshot = null;
        LivingEntity target = null;
        while (op != 0 && op != 7) {
            boolean result = switch (op) {
                case 1 -> { snapshot = List.copyOf(targets).iterator(); yield true; }
                case 2 -> { checkAim(); yield true; }
                case 3 -> {
                    ChargeParticles.gather(player.getLocation().add(0, .95, 0), getRunningTicks(),
                            clock[0], false, particleCount, at -> playAirbendingParticles(at, 1, 0, 0, 0));
                    yield true;
                }
                case 4 -> com.projectsevenhavens.ability.util.Stamina.spend(this, false);
                case 5 -> { started = true; yield true; }
                case 6 -> applyChannel();
                case 8 -> snapshot.hasNext();
                case 9 -> validTarget(target = snapshot.next());
                case 10 -> { breakSuffocateLocal(target); yield true; }
                case 11 -> !targets.isEmpty();
                case 12 -> bPlayer.canBendIgnoreCooldowns(this);
                case 13 -> holdsChannel();
                default -> throw new IllegalStateException("Unknown Suffocate phase");
            };
            op = plan[op * 2 + (result ? 1 : 0)];
            if (op < 0) {
                int after = -op;
                if (after == 6) clock[1] = channelTick;
                op = channelAction(after, result, clock);
                if (after == 6) channelTick = (int) clock[1];
            }
        }
        if (op == 0) remove();
    }

    private int channelAction(int after, boolean ok, long[] clock) {
        return BloodRules.vacuum_channel(after, ok, targets == null ? 0 : targets.size(),
                requireConstantAim, getRunningTicks(), chargeTime, started, clock);
    }

    private void checkAim() {
        LivingEntity first = targets.get(0);
        boolean same = player.getWorld().equals(first.getWorld());
        Location view = same ? player.getEyeLocation() : null;
        Location at = same ? first.getLocation() : null;
        double height = same ? first.getHeight() : 0;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!same) view = at = eye;
        var direction = eye.getDirection();
		var bodies = List.copyOf(targets);
		double[] boxes = new double[6 * bodies.size()];
		int[] keep = new int[bodies.size()];
		for (int i = 0; i < bodies.size(); i++) {
			var box = bodies.get(i).getBoundingBox();
			int n = 6 * i;
			boxes[n] = box.getMinX();
			boxes[n + 1] = box.getMinY();
			boxes[n + 2] = box.getMinZ();
			boxes[n + 3] = box.getMaxX();
			boxes[n + 4] = box.getMaxY();
			boxes[n + 5] = box.getMaxZ();
		}
		int kept = BloodRules.vacuum_aim(same, view.getX(), view.getY(), view.getZ(),
                    at.getX(), at.getY(), at.getZ(), height, eye.getX(), eye.getY(), eye.getZ(),
                    direction.getX(), direction.getY(), direction.getZ(), constantAimRadius, boxes, keep);
		if (kept < bodies.size()) {
			for (int i = 0; i < bodies.size(); i++) if (keep[i] == 0) breakSuffocateLocal(bodies.get(i));
		}
    }

    private boolean applyChannel() {
        int[] effect = new int[2];
        double[] front = new double[3];
        perTarget: for (LivingEntity target : List.copyOf(targets)) {
            if (!holdsChannel()) return false;
            if (!targets.contains(target)) continue;
            if (!validTarget(target)) { breakSuffocateLocal(target); continue; }
			Integer arrived = arrivals.get(target);
			if (arrived == null) {
				Location eye = GeneralMethods.getBendingEye(player);
				Location at = target.getBoundingBox().getCenter().toLocation(castWorld);
				int arrival = BloodRules.gasp_front(channelTick, range,
                        eye.getX(), eye.getY(), eye.getZ(), at.getX(), at.getY(), at.getZ(), front);
				Location tip = (arrival & 1) != 0 ? at.clone() : eye.clone();
                if ((arrival & 1) == 0) {
                    tip.setX(front[0]);
                    tip.setY(front[1]);
                    tip.setZ(front[2]);
                }
				playAirbendingParticles(tip, 2, .06, .06, .06);
				if (arrival < 2) continue;
				arrived = channelTick;
				arrivals.put(target, arrived);
			}
            int tick = channelTick;
            int phase = 0;
            boolean held = true, tracked = true, valid = true;
            double before = 0, after = 0;
            while (true) {
                phase = BloodRules.vacuum_contact(held, tracked, valid, before, after, phase, tick,
                        arrived, damage, damageDelay, damageRepeat, slow, slowDelay, slowRepeat,
                        blind, blindDelay, blindRepeat, effect);
                switch (phase) {
                    case -3 -> { return false; }
                    case -2 -> { continue perTarget; }
                    case -1 -> { breakSuffocateLocal(target); continue perTarget; }
                    case 0 -> { animate(target); continue perTarget; }
                    case 1 -> {
                        before = target.getHealth() + target.getAbsorptionAmount();
                        DamageHandler.damageEntity(target, damage, this);
                    }
                    case 2, 3 -> {
                        var type = phase == 2 ? PotionEffectType.SLOWNESS : PotionEffectType.BLINDNESS;
                        target.addPotionEffect(new PotionEffect(type, effect[0], effect[1]));
                    }
                    default -> throw new IllegalStateException("Unknown Suffocate contact");
                }
                held = holdsChannel();
                var decision187 = BloodGate.Suffocate_applyChannel_decision1.observe(held);
                if (decision187.probe == 2) decision187 = decision187.observe(targets.contains(target));
                tracked = decision187.accept();
                var decision188 = BloodGate.Suffocate_applyChannel_decision2.observe(tracked);
                if (decision188.probe == 2) decision188 = decision188.observe(validTarget(target));
                valid = decision188.accept();
                var effectGate46 = BloodGate.Suffocate_applyChannel_effect1.observe(valid);
                if (effectGate46.probe == 2) effectGate46 = effectGate46.observe(phase == 1);
                if (effectGate46.accept()) after = target.getHealth() + target.getAbsorptionAmount();
            }
        }
        return true;
    }

    /** Stops an entity from being suffocated **/
	public static void breakSuffocate(final Entity entity) {
		for (final Suffocate suffocate : getAbilities(Suffocate.class)) {
			var gate295 = BloodGate.Suffocate_breakSuffocate_gate1.observe(suffocate.started);
			if (gate295.probe == 2) gate295 = gate295.observe(suffocate.ending);
			if (gate295.probe == 3) gate295 = gate295.observe(suffocate.isRemoved());
			if (gate295.probe == 4) gate295 = gate295.observe(suffocate.targets.contains(entity));
			if (gate295.accept()) {
				suffocate.breakSuffocateLocal(entity);
			}
		}
	}

	/** Checks if an entity is being suffocated **/
	public static boolean isBreathbent(final Entity entity) {
		for (final Suffocate suffocate : getAbilities(Suffocate.class)) {
			if (suffocate.arrivals.containsKey(entity)) {
				var gate296 = BloodGate.Suffocate_isBreathbent_gate1.observe(suffocate.started);
				if (gate296.probe == 2) gate296 = gate296.observe(suffocate.ending);
				if (gate296.probe == 3) gate296 = gate296.observe(suffocate.isRemoved());
				if (gate296.accept()) return true;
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
				var decision189 = BloodGate.Suffocate_removeAtLocation_decision1.observe(playerLoc.getWorld().equals(loc.getWorld()));
				if (decision189.probe == 2) decision189 = decision189.observe(BloodRules.gasp_volume(playerLoc.distanceSquared(loc), radius));
				if (decision189.accept()) {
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
		int[] schedule = new int[7];
        double[] shape = new double[7];
        int end = BloodRules.gasp_spirals(tasks.size(), particleCount, channelTick,
                arrivals.getOrDefault(target, channelTick), animationSpeed, radius, shape, schedule);
        for (int p = 1; p < end; p += 2) {
            int kind = schedule[p];
            new SuffocateSpiral(target, schedule[p+1], shape[0], schedule[0], 0,
                    shape[p+1], 0, SPIRALS[kind]);
        }
    }

    private static final SpiralType[] SPIRALS = SpiralType.values();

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
		var gate297 = BloodGate.Suffocate_remove_gate1.observe(this.ending);
		if (gate297.probe == 2) gate297 = gate297.observe(this.isRemoved());
		if (gate297.accept()) return;
		this.ending = true;
		arrivals.clear();
		super.remove();
		if (this.tasks != null) {
			for (SuffocateSpiral spiral : List.copyOf(this.tasks)) spiral.cancel();
			this.tasks.clear();
		}
		if (BloodRules.gasp_finish(started, interrupted)) this.bPlayer.addCooldown(this);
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
				var gate298 = BloodGate.Suffocate_run_gate1.observe(ending);
				if (gate298.probe == 2) gate298 = gate298.observe(targets.contains(target));
				if (gate298.probe == 3) gate298 = gate298.observe(target.isValid());
				if (gate298.probe == 4) gate298 = gate298.observe(target.getWorld() != castWorld);
				if (gate298.accept()) {
					cancel();
					tasks.remove(this);
					return;
				}
				tempLoc = this.target.getLocation();
			} else {
				tempLoc = this.startLoc.clone();
			}

			double angle = Math.toRadians((double) i / totalSteps * 360);
			double[] point = {tempLoc.getX(), tempLoc.getY(), tempLoc.getZ()};
			boolean finished = BloodRules.vacuum_spiral_tick(type == null ? -1 : type.ordinal(), i, totalSteps,
                    target != null, target == null ? 0 : target.getHeight(),
					radius, dx, dy, dz, Math.sin(angle), Math.cos(angle), point);
			if (type != null) {
				loc.setX(point[0]);
				loc.setY(point[1]);
				loc.setZ(point[2]);
			}

			if (this.loc.getWorld() != castWorld || !AirMovementRoute.loaded(this.loc)) {
				cancel();
				tasks.remove(this);
				return;
			}
			if (!GeneralMethods.isRegionProtectedFromBuild(Suffocate.this, this.loc))
				playAirbendingParticles(this.loc, 0, 0, 0, 0, 1);

			if (finished) {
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
		return com.projectsevenhavens.util.BloodCatalog.Suffocate.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Suffocate.isHarmlessAbility;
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
