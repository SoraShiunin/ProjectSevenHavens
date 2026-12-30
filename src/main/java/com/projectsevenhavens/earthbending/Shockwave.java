package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.command.Commands;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.BlockDisplay;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ChargeParticles;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.team.TeamContact;

public class Shockwave extends EarthAbility {

	private record Fall(BendingPlayer profile, int slot, Location at, long tick, double distance) {
		boolean continuous(Player player, BendingPlayer current) {
			var decision526 = BloodGate.Shockwave_continuous_decision1.observe(profile == current);
			if (decision526.probe == 2) decision526 = decision526.observe(at.getWorld() == player.getWorld());
			if (decision526.probe == 3) decision526 = decision526.observe(BloodRules.sand_continuous(slot == player.getInventory().getHeldItemSlot(), at.distanceSquared(player.getLocation()), getCurrentTick(), tick));
			return decision526.accept();
		}
	}
	private static final Map<UUID, Fall> FALLS = new HashMap<>();
	private static final Map<UUID, Long> IMPACTS = new HashMap<>();

	private boolean charged;
	private record Ray(Location position, Vector heading) {}
	private record Crest(BlockDisplay display, int born, Ray ray) {}
	private final List<Ray> rays = new ArrayList<>();
	private final List<Crest> crests = new ArrayList<>();
	private Set<Ripple> ripples;
	// Each ray can reuse only its own just-expired crest, and only on the same tick.
	// Ray.position is mutable, so key by identity.
	private final Map<Ray, BlockDisplay> expired = new java.util.IdentityHashMap<>();
	private final Set<UUID> hit = new HashSet<>();
	private boolean released;
	private final int[] crestSchedule = new int[10];
	private final int[] probe = new int[2];
	private final double[] trace = new double[8];
	private final double[] impulse = new double[3];
	private final double[] poses = new double[14];
	private double plannedRange;
	private double stride;
	private int waveTick;
	@Attribute(Attribute.CHARGE_DURATION)
	private long chargeTime;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private double angle;
	private double threshold;
	@Attribute(Attribute.RANGE)
	private double range;
	@Attribute(Attribute.DAMAGE)
	private double damage;
	@Attribute(Attribute.KNOCKBACK)
	private double knockback;
	final int castSlot;

	public boolean charging() { return !released; }

	public boolean movesTerrain() { return ripples != null; }

	// A terrain wave stays registered only to own its paid children and end them together.
	@Override public boolean consumesSustainedStamina() { return BloodGate.Shockwave_consumesSustainedStamina.observe(movesTerrain()).accept(); }
	@Override public boolean isCollidable() { return !movesTerrain(); }

	void rippleEnded(Ripple ripple) {
		var effectGate159 = BloodGate.Shockwave_rippleEnded_effect1.observe(ripples.remove(ripple));
		if (effectGate159.probe == 2) effectGate159 = effectGate159.observe(ripples.isEmpty());
		if (effectGate159.accept()) remove();
	}

	public Shockwave(final Player player, final boolean fall) {
		this(player, fall, fall ? player.getFallDistance() : 0);
	}

	private Shockwave(final Player player, final boolean fall, double distance) {
		super(player);

		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		damage = getConfig().getDouble("Abilities.Earth.Shockwave.Damage");
		knockback = getConfig().getDouble("Abilities.Earth.Shockwave.Knockback");
		this.angle = Math.toRadians(BloodRules.arcpressure_shape(
				getConfig().getDouble("Abilities.Earth.Shockwave.Angle"), Math.PI, poses));
		for (int i = 0; i < 8; i++) poses[i] = (float) Math.sin(poses[i]) * (float) poses[13];
		this.cooldown = getConfig().getLong("Abilities.Earth.Shockwave.Cooldown");
		this.chargeTime = getConfig().getLong("Abilities.Earth.Shockwave.ChargeTime");
		this.threshold = getConfig().getDouble("Abilities.Earth.Shockwave.FallThreshold");
		this.range = getConfig().getDouble("Abilities.Earth.Shockwave.Range");

		if (fall) {
			fallShockwave(distance);
			return;
		}
		var gate916 = BloodGate.Shockwave_Shockwave_gate1.observe(bPlayer == null);
		if (gate916.probe == 2) gate916 = gate916.observe(bPlayer.canBend(this));
		if (gate916.probe == 3) gate916 = gate916.observe(hasAbility(player, Shockwave.class));
		if (gate916.accept()) return;
		this.start(false);
	}

	public void fallShockwave() {
		fallShockwave(player.getFallDistance());
	}

	private void fallShockwave(double distance) {
		// Native damage and the sampled transition can describe the same landing.
		// Claim it before callbacks, including callbacks that veto or immediately remove the wave.
		UUID id = player.getUniqueId();
		Fall previous = FALLS.remove(id);
		var liveBranch378 = BloodGate.Shockwave_fallShockwave_branch1.observe(previous != null);
		if (liveBranch378.probe == 2) liveBranch378 = liveBranch378.observe(previous.continuous(player, bPlayer));
		if (liveBranch378.accept()) return;
		var liveBranch379 = BloodGate.Shockwave_fallShockwave_branch2.observe(BloodRules.sand_impact(previous != null, previous == null ? 0 : previous.distance(), distance, threshold));
		if (liveBranch379.probe == 2) liveBranch379 = liveBranch379.observe(canLand(player, bPlayer));
		if (liveBranch379.probe == 3) liveBranch379 = liveBranch379.observe(IMPACTS.putIfAbsent(id, getCurrentTick()) != null);
		if (liveBranch379.accept()) return;
		var gate917 = BloodGate.Shockwave_fallShockwave_gate1.observe(hasAbility(player, Shockwave.class));
		if (gate917.probe == 2) gate917 = gate917.observe(bPlayer.isOnCooldown(this));
		if (gate917.probe == 3) gate917 = gate917.observe(bPlayer.canBend(this));
		if (gate917.probe == 4) gate917 = gate917.observe(earthSupport(player.getLocation()) == null);
		if (gate917.accept()) return;
		this.start(false);
		var gate918 = BloodGate.Shockwave_fallShockwave_gate2.observe(isStarted());
		if (gate918.probe == 2) gate918 = gate918.observe(isRemoved());
		if (gate918.accept()) return;
		var gate919 = BloodGate.Shockwave_fallShockwave_gate3.observe(IMPACTS.containsKey(id));
		if (gate919.probe == 2) gate919 = gate919.observe(canLand(player, bPlayer));
		if (gate919.probe == 3) gate919 = gate919.observe(castSlot != player.getInventory().getHeldItemSlot() + 1);
		if (gate919.accept()) {
			remove();
			return;
		}
		areaShockwave();
	}

	@Override
	public void progress() {
		boolean fired = released;
		var decision527 = BloodGate.Shockwave_progress_decision1.observe(fired);
		if (decision527.probe == 2) decision527 = decision527.observe(EarthInput.bound(player, castSlot, getName()));
		if (decision527.probe == 3) decision527 = decision527.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		boolean eligible = decision527.accept();
		int phase = BloodRules.quake_progress(fired, movesTerrain(), eligible, eligible ? getRunningTicks() : 0,
				chargeTime, charged, eligible && player.isSneaking());
		if (phase == 4) return;
		if (phase == 3) { advance(); return; }
		if (phase < 0) { remove(); return; }
		charged = phase != 0;
		if (phase == 2) { areaShockwave(); return; }
		ChargeParticles.gather(player.getLocation().add(0, .3, 0), getRunningTicks(),
				CastTiming.ticksFromMillis(chargeTime), charged, 6,
				at -> at.getWorld().spawnParticle(Particle.SMOKE, at, 1, 0, 0, 0, 0, null, true));
	}

	public static void progressAll() {
		Ripple.progressAllCleanup();
		long now = getCurrentTick();
		IMPACTS.values().removeIf(tick -> BloodRules.arcpressure_landing(now, tick));
		FALLS.values().removeIf(sample -> BloodRules.arcpressure_landing(now, sample.tick()));
		for (Player player : Bukkit.getOnlinePlayers()) {
			observeLanding(player, player.isOnGround(), player.getFallDistance());
		}
	}

	private static boolean canLand(Player player, BendingPlayer profile) {
		var policy = BloodGate.Shockwave_canLand;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> profile != null;
		        case 2 -> profile.getPlayer() == player;
		        case 3 -> player.isOnline();
		        case 4 -> player.isDead();
		        case 5 -> "Shockwave".equalsIgnoreCase(profile.getBoundAbilityName());
		        case 6 -> Commands.isToggledForAll;
		        case 7 -> profile.isToggled();
		        case 8 -> profile.hasElement(Element.EARTH);
		        case 9 -> profile.isElementToggled(Element.EARTH);
		        case 10 -> profile.isPermaRemoved();
		        case 11 -> profile.canBendInWorld();
		        case 12 -> profile.canCurrentlyBendWithWeapons();
		        case 13 -> profile.isChiBlocked();
		        case 14 -> Stamina.exhausted(player);
		        case 15 -> MultiAbilityManager.hasMultiAbilityBound(player);
		        case 16 -> player.isFlying();
		        case 17 -> player.isGliding();
		        case 18 -> player.isInsideVehicle();
		        case 19 -> player.isInWater();
		        case 20 -> BendingListener.supportedByFlight(player);
		        case 21 -> BendingListener.spiritInputReserved(player, "Shockwave");
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private static void observeLanding(Player player, boolean grounded, double distance) {
		UUID id = player.getUniqueId();
		Fall previous = FALLS.remove(id);
		var gate920 = BloodGate.Shockwave_observeLanding_gate1.observe(grounded);
		if (gate920.probe == 2) gate920 = gate920.observe(previous == null);
		if (gate920.accept()) return;
		double peak = BloodRules.sand_observe(grounded, previous != null, previous == null ? 0 : previous.distance(),
				distance, IMPACTS.containsKey(id));
		if (peak < 0) return;
		var profile = BendingPlayer.getBendingPlayer(player);
		var gate921 = BloodGate.Shockwave_observeLanding_gate2.observe(canLand(player, profile));
		if (gate921.probe == 2) gate921 = gate921.observe(previous != null);
		if (gate921.probe == 3) gate921 = gate921.observe(previous.continuous(player, profile));
		if (gate921.accept()) return;
		if (grounded) new Shockwave(player, true, peak);
		else FALLS.put(id, new Fall(profile, player.getInventory().getHeldItemSlot(), player.getLocation(),
				getCurrentTick(), peak));
	}

	public static void forgetLanding(Player player) {
		FALLS.remove(player.getUniqueId());
		IMPACTS.remove(player.getUniqueId());
	}

	public static void clearLandings() {
		FALLS.clear();
		IMPACTS.clear();
	}

	public void areaShockwave() {
		launch(false);
	}

	void releaseInput() {
		var gate922 = BloodGate.Shockwave_releaseInput_gate1.observe(released);
		if (gate922.probe == 2) gate922 = gate922.observe(isRemoved());
		if (gate922.accept()) return;
		releaseCharge(false, EarthInput.bound(player, castSlot, getName()) && bPlayer.canBendIgnoreCooldowns(this));
	}

	public static void coneShockwave(final Player player) {
		Shockwave wave = getAbility(player, Shockwave.class);
		var liveBranch380 = BloodGate.Shockwave_coneShockwave_branch1.observe(wave != null);
		if (liveBranch380.probe == 2) liveBranch380 = liveBranch380.observe(wave.released);
		if (liveBranch380.accept()) wave.releaseCharge(true, true);
	}

	private boolean chargeReady() {
		return BloodRules.quake_progress(false, false, true, getRunningTicks(), chargeTime, false, false) == 2;
	}

	private void releaseCharge(boolean cone, boolean eligible) {
		switch (BloodRules.arcpressure_release(cone, eligible, eligible && (charged || chargeReady()))) {
			case BloodRules.ARCPRESSURE_OP_AREA -> areaShockwave();
			case BloodRules.ARCPRESSURE_OP_CONE -> launch(true);
			case BloodRules.ARCPRESSURE_OP_CANCEL -> remove();
			default -> throw new IllegalStateException("Unknown Shockwave release");
		}
	}

	private Block earthSupport(Location at) {
		var world = at.getWorld();
		int x = at.getBlockX(), z = at.getBlockZ();
		if (!world.isChunkLoaded(x >> 4, z >> 4)) return null;
		if (!BloodRules.quake_probe(at.getBlockY(), world.getMinHeight(), world.getMaxHeight(), probe)) return null;
		for (int y = probe[0], low = probe[1]; y >= low; y--) {
			Block floor = world.getBlockAt(x, y, z);
			if (floor.getType() == org.bukkit.Material.SNOW) {
				if (!EarthLayers.openSurface(this, floor)) return null;
				continue;
			}
			if (floor.isPassable()) {
				if (floor.isLiquid()) return null;
				continue;
			}
			Block above = world.getBlockAt(x, y + 1, z);
			return isEarthbendable(floor) && !floor.isLiquid() && EarthLayers.openSurface(this, above) && !above.isLiquid()
					&& !GeneralMethods.isRegionProtectedFromBuild(this, floor.getLocation().add(.5, .5, .5))
					? floor : null;
		}
		return null;
	}

	private static double surfaceY(Block ground) {
		double[] height = new double[1];
		supportHeight(ground, 0, true, height);
		return height[0];
	}

	private static boolean supportHeight(Block ground, double previous, boolean initial, double[] height) {
		Block above = ground.getRelative(org.bukkit.block.BlockFace.UP);
		if (above.getBlockData() instanceof org.bukkit.block.data.type.Snow snow)
			return BloodRules.quake_surface(above.getY(), snow.getLayers(), snow.getMaximumLayers(), previous, initial, height);
		return BloodRules.quake_surface(above.getY(), 0, 0, previous, initial, height);
	}

	private void launch(boolean cone) {
		if (released) return;
		Block source = earthSupport(player.getLocation());
		var decision528 = BloodGate.Shockwave_launch_decision1.observe(source != null);
		if (decision528.probe == 2) decision528 = decision528.observe(Stamina.spend(this, false));
		boolean paid = decision528.accept();
		if (BloodRules.quake_release(false, paid, false, -1) < 0) {
			remove();
			return;
		}
		released = true;
		bPlayer.addCooldown(this);
		boolean moveBlocks = getConfig().getBoolean("Abilities.Earth.Shockwave.MoveTerrain");
		if (moveBlocks) ripples = new HashSet<>();
		double facing = Math.toRadians(GeneralMethods.getBendingPosition(player).getYaw() + 90);
		double[] headings = new double[BloodRules.quake_release(true, true, moveBlocks, -1)];
		int offset = 0;
		double sampledAngle = angle;
		int count = com.projectsevenhavens.util.BloodRules.stone_headings(moveBlocks, cone, range, angle,
				Math.toDegrees(angle), facing, Math.PI, 0, offset, headings);
		Location origin = source.getLocation().add(.5, 1, .5);
		origin.setY(surfaceY(source));
		var material = source.getType();
		Set<Block> visited = new HashSet<>();
		var lastHit = new java.util.HashMap<UUID, Long>();
		for (int i = 0; i < count; i++) {
			// A callback may change the angle through the public setter. Keep the original ray count.
			var liveBranch381 = BloodGate.Shockwave_launch_branch1.observe(i - offset >= headings.length);
			if (liveBranch381.probe == 2) liveBranch381 = liveBranch381.observe(cone);
			if (liveBranch381.probe == 3) liveBranch381 = liveBranch381.observe(sampledAngle != angle);
			if (liveBranch381.accept()) {
				offset = i;
				sampledAngle = angle;
				com.projectsevenhavens.util.BloodRules.stone_headings(moveBlocks, cone, range, angle,
						Math.toDegrees(angle), facing, Math.PI, count, offset, headings);
			}
			double theta = headings[i - offset];
			Vector heading = new Vector(Math.cos(theta), 0, Math.sin(theta));
			if (moveBlocks) {
				Ripple ripple = new Ripple(player, heading, this, visited, lastHit);
				if (isRemoved()) {
					if (ripple.isStarted()) ripple.remove();
					return;
				}
				var effectGate160 = BloodGate.Shockwave_launch_effect1.observe(ripple.isStarted());
				if (effectGate160.probe == 2) effectGate160 = effectGate160.observe(ripple.isRemoved());
				if (effectGate160.accept()) ripples.add(ripple);
			} else rays.add(new Ray(origin.clone(), heading));
		}
		var liveBranch382 = BloodGate.Shockwave_launch_branch2.observe(isStarted());
		if (liveBranch382.probe == 2) liveBranch382 = liveBranch382.observe(isRemoved());
		if (liveBranch382.probe == 3) liveBranch382 = liveBranch382.observe(material.isSolid());
		if (liveBranch382.probe == 4) liveBranch382 = liveBranch382.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, origin));
		if (liveBranch382.accept())
			ExplosionDebris.burst(this, origin, material);
		if (BloodRules.quake_release(true, true, moveBlocks, moveBlocks ? ripples.size() : 0) < 0) remove();
	}

	// Hooks may edit the range between any two world operations.
	private void planWave() {
		plannedRange = range;
		stride = BloodRules.quake_frame(waveTick, true, range, DisplayMotion.TICKS, crestSchedule);
	}

	private void advance() {
		plannedRange = range;
		stride = BloodRules.quake_frame(waveTick + 1, rays.isEmpty() || rays.getFirst().position().getWorld() == player.getWorld(),
				range, DisplayMotion.TICKS, crestSchedule);
		if (stride < 0) { remove(); return; }
		waveTick++;
		crests.removeIf(crest -> {
			int age = waveTick - crest.born();
			if (range != plannedRange) planWave();
			int flags = crestSchedule[Math.min(8, age)];
			if ((flags & 4) != 0) {
				expired.put(crest.ray(), crest.display());
				return true;
			}
			// A new display starts as air. Match that one-frame gap before moving
			// the old one, so it never sweeps sideways between successive crests.
			var liveBranch383 = BloodGate.Shockwave_advance_branch1.observe((flags & 2) != 0);
			if (liveBranch383.probe == 2) liveBranch383 = liveBranch383.observe(crest.display().isValid());
			if (liveBranch383.accept()) {
				crest.display().setBlock(org.bukkit.Material.AIR.createBlockData());
			}
			// A crest lives eight ticks. Its only two updates move .46 and .11 blocks,
			// both above the quiet limit. No per-crest tracking allocation is needed.
			if ((flags & 1) == 0) return false;
			var transform = crest.display().getTransformation();
			transform.getTranslation().y = (float) poses[age];
			var effectGate161 = BloodGate.Shockwave_advance_effect1.observe((flags & 8) != 0);
			if (effectGate161.probe == 2) effectGate161 = effectGate161.observe(crest.display().getInterpolationDuration() == 0);
			if (effectGate161.accept())
				crest.display().setInterpolationDuration(DisplayMotion.TICKS);
			DisplayMotion.transform(crest.display(), transform);
			return false;
		});
		try {
			rays.removeIf(ray -> !advanceRay(ray));
		} finally {
			discardExpired();
		}
		if (rays.isEmpty() && crests.isEmpty()) remove();
	}

	private void discardExpired() {
		if (expired.isEmpty()) return;
		expired.values().forEach(BlockDisplay::remove);
		expired.clear();
	}

	private boolean emitCrest(Ray ray, Location at, Block ground) {
		Location base = at.clone().subtract(poses[8], 0, poses[8]);
		BlockDisplay display = expired.get(ray);
		var decision529 = BloodGate.Shockwave_emitCrest_decision1.observe(display != null);
		if (decision529.probe == 2) decision529 = decision529.observe(display.isValid());
		if (decision529.probe == 3) decision529 = decision529.observe(display.getWorld() == base.getWorld());
		if (decision529.probe == 4) decision529 = decision529.observe(display.getBlock().getMaterial().isAir());
		if (decision529.probe == 5) decision529 = decision529.observe(display.teleport(base));
		boolean reused = decision529.accept();
		long plan = BloodRules.starpush_crest(isRemoved(), reused);
		if (plan == 0) return false;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> display = DisplaySpawn.pending(base);
				case 2 -> { var liveBranch384 = BloodGate.Shockwave_emitCrest_branch1.observe(isRemoved());
				if (liveBranch384.probe == 2) liveBranch384 = liveBranch384.observe(display.isValid());
				if (liveBranch384.accept()) { display.remove(); return false; } }
				case 3 -> expired.remove(ray);
				case 4 -> display.setPersistent(false);
				case 5, 6 -> {
					crests.add(new Crest(display, waveTick, ray));
					display.setInterpolationDuration((plan & 15) == 5 ? 0 : DisplayMotion.TICKS);
				}
			}
		}
		var transform = display.getTransformation();
		transform.getTranslation().zero();
		transform.getScale().set((float) poses[9], (float) poses[10], (float) poses[9]);
		display.setTransformation(transform);
		display.setBlock(ground.getBlockData());
		return true;
	}

	private boolean advanceRay(Ray ray) {
		if (range != plannedRange) planWave();
		var decision530 = BloodGate.Shockwave_advanceRay_decision1.observe(isRemoved());
		if (decision530.probe == 2) decision530 = decision530.observe(BloodRules.arcpressure_step(stride, ray.heading().getX(), ray.heading().getY(), ray.heading().getZ(), trace));
		if (decision530.accept()) return false;
		Location at = ray.position();
		Location next = at.clone().add(trace[0], trace[1], trace[2]);
		Block ground = earthSupport(next);
		if (ground == null) return false;
		if (!supportHeight(ground, at.getY(), false, trace)) return false;
		next.setY(trace[0]);
		if (GeneralMethods.isRegionProtectedFromBuild(this, next)) return false;
		if (!BloodRules.quake_trace(at.getX(), at.getY(), at.getZ(), next.getX(), next.getY(), next.getZ(),
				at.getBlockY() == next.getBlockY(), trace)) return false;
		Location rayStart = at.clone();
		rayStart.setY(trace[3]);
		Vector path = new Vector(trace[4], trace[5], trace[6]);
		if (at.getWorld().rayTraceBlocks(rayStart, path, trace[7], org.bukkit.FluidCollisionMode.NEVER, true) != null) return false;
		at.add(trace[0], trace[1], trace[2]);
		if (crestSchedule[9] != 0) {
			if (getConfig().getBoolean("Abilities.Earth.Shockwave.BlockDisplays", BloodTuning.Read_Earth_Shockwave_BlockDisplays)) {
				if (!emitCrest(ray, at, ground)) return false;
			} else at.getWorld().spawnParticle(Particle.BLOCK, at, 4, .25, .15, .25, 0, ground.getBlockData());
			TeamContact.sample(this, next.add(0, poses[12], 0), ray.heading());
		}
		for (var entity : GeneralMethods.getEntitiesAroundPoint(this, at, poses[11])) {
			if (!(entity instanceof LivingEntity victim)) continue;
			var liveBranch385 = BloodGate.Shockwave_advanceRay_branch1.observe(entity.equals(player));
			if (liveBranch385.probe == 2) liveBranch385 = liveBranch385.observe(hit.contains(entity.getUniqueId()));
			if (liveBranch385.probe == 3) liveBranch385 = liveBranch385.observe(waveTarget(victim, at));
			if (liveBranch385.accept()) continue;
			Location target = victim.getLocation();
			if (BloodRules.quake_sight(at.getX(), at.getY(), at.getZ(), target.getX(), target.getY(), target.getZ(),
					victim.getHeight(), trace)) {
				Location eye = at.clone();
				eye.setY(trace[4]);
				if (at.getWorld().rayTraceBlocks(eye, new Vector(trace[0], trace[1], trace[2]), trace[3],
						org.bukkit.FluidCollisionMode.NEVER, true) != null) continue;
			}
			final Player caster = player;
			final Location struckAt = victim.getLocation();
			double health = victim.getHealth() + victim.getAbsorptionAmount();
			if (!DamageHandler.damageEntityConfirmed(victim, damage, this)) continue;
			var decision531 = BloodGate.Shockwave_advanceRay_decision2.observe(BloodRules.quake_hit(false, health, victim.getHealth() + victim.getAbsorptionAmount(), ray.heading().getX(), ray.heading().getZ(), knockback, impulse));
			if (decision531.probe == 2) decision531 = decision531.observe(isRemoved());
			if (decision531.accept()) continue;
			hit.add(victim.getUniqueId());
			applyHitImpulse(this, caster, at.getWorld(), victim, struckAt,
					new Vector(impulse[0], impulse[1], impulse[2]));
			com.projectsevenhavens.ability.AirAbility.breakBreathbendingHold(victim);
		}
		return true;
	}

	private boolean waveTarget(LivingEntity victim, Location at) {
		int plan = BloodRules.arcpressure_target(victim.getLocation().getY(), at.getY(), victim instanceof Player);
		while (plan != 0) {
			switch (plan & 15) {
				case BloodRules.ARCPRESSURE_OP_PROTECT -> {
					if (GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation())) return false;
				}
				case BloodRules.ARCPRESSURE_OP_SHIELD -> {
					if (com.projectsevenhavens.airbending.AirShield.blocksAttack(this, victim.getLocation())) return false;
				}
				case BloodRules.ARCPRESSURE_OP_VULNERABLE -> {
					var gate923 = BloodGate.Shockwave_waveTarget_gate1.observe(victim.isValid());
					if (gate923.probe == 2) gate923 = gate923.observe(victim.isDead());
					if (gate923.probe == 3) gate923 = gate923.observe(victim.isInvulnerable());
					if (gate923.probe == 4) gate923 = gate923.observe(victim.hasMetadata("BendingImmunity"));
					if (gate923.accept()) return false;
				}
				case BloodRules.ARCPRESSURE_OP_PVP -> {
					Player other = (Player) victim;
					var gate924 = BloodGate.Shockwave_waveTarget_gate2.observe(player.getWorld().getPVP());
					if (gate924.probe == 2) gate924 = gate924.observe(player.canSee(other));
					if (gate924.probe == 3) gate924 = gate924.observe(other.getGameMode() == org.bukkit.GameMode.CREATIVE);
					if (gate924.probe == 4) gate924 = gate924.observe(other.getGameMode() == org.bukkit.GameMode.SPECTATOR);
					if (gate924.probe == 5) gate924 = gate924.observe(Commands.invincible.contains(victim.getName()));
					if (gate924.accept()) return false;
				}
				case BloodRules.ARCPRESSURE_OP_TEAM -> { return !BendingBoardManager.isTeammate(player, victim); }
				default -> throw new IllegalStateException("Unknown wave contact");
			}
			plan >>>= 4;
		}
		return false;
	}

	static void applyHitImpulse(final EarthAbility source, final Player caster, final World world,
			final LivingEntity victim, final Location struckAt, final Vector impulse) {
		if (!permitsHitImpulse(source, caster, world, victim, struckAt, impulse)) return;
		GeneralMethods.trySetVelocity(source, victim, impulse, (affected, actual) ->
				affected == victim && permitsHitImpulse(source, caster, world, victim, struckAt, actual));
	}

	private static boolean permitsHitImpulse(final EarthAbility source, final Player caster, final World world,
			final LivingEntity victim, final Location struckAt, final Vector impulse) {
		var gate925 = BloodGate.Shockwave_permitsHitImpulse_gate1.observe(source.isRemoved());
		if (gate925.probe == 2) gate925 = gate925.observe(source.getPlayer() != caster);
		if (gate925.probe == 3) gate925 = gate925.observe(caster == null);
		if (gate925.probe == 4) gate925 = gate925.observe(caster.isOnline());
		if (gate925.probe == 5) gate925 = gate925.observe(caster.isDead());
		if (gate925.probe == 6) gate925 = gate925.observe(caster.getWorld() != world);
		if (gate925.probe == 7) gate925 = gate925.observe(struckAt.getWorld() != world);
		if (gate925.probe == 8) gate925 = gate925.observe(victim.getWorld() != world);
		if (gate925.probe == 9) gate925 = gate925.observe(victim.isValid());
		if (gate925.probe == 10) gate925 = gate925.observe(victim.isDead());
		if (gate925.probe == 11) gate925 = gate925.observe(victim.hasMetadata("BendingMovementImmunity"));
		if (gate925.accept()) return false;
		final double[] samples = new double[36 * 3];
		Location feet = victim.getLocation();
		if (feet.getWorld() == null || feet.getWorld() != struckAt.getWorld())
			throw new IllegalArgumentException("Cannot measure distance between worlds");
		final int used = BloodRules.arcpressure_sweep(feet.getX(), feet.getY(), feet.getZ(),
				struckAt.getX(), struckAt.getY(), struckAt.getZ(),
				impulse.getX(), impulse.getY(), impulse.getZ(), samples);
		if (used == 0) return false;
		for (int i = 0; i < used; i += 3) {
			final Location at = struckAt.clone().add(samples[i], samples[i + 1], samples[i + 2]);
			final int y = at.getBlockY();
			var gate926 = BloodGate.Shockwave_permitsHitImpulse_gate2.observe(y < world.getMinHeight());
			if (gate926.probe == 2) gate926 = gate926.observe(y >= world.getMaxHeight());
			if (gate926.probe == 3) gate926 = gate926.observe(!world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
			if (gate926.probe == 4) gate926 = gate926.observe(world.getWorldBorder().isInside(at));
			if (gate926.probe == 5) gate926 = gate926.observe(GeneralMethods.isRegionProtectedFromBuild(source, at));
			if (gate926.accept()) return false;
		}
		return true;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		discardExpired();
		for (Crest crest : crests) crest.display().remove();
		crests.clear();
		super.remove();
		if (movesTerrain()) for (Ripple ripple : List.copyOf(ripples)) ripple.remove();
	}

	@Override
	public String getName() {
		return "Shockwave";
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
		return com.projectsevenhavens.util.BloodCatalog.Shockwave.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Shockwave.isHarmlessAbility;
	}

	public boolean isCharged() {
		return this.charged;
	}

	public void setCharged(final boolean charged) {
		this.charged = charged;
	}

	public long getChargeTime() {
		return this.chargeTime;
	}

	public void setChargeTime(final long chargeTime) {
		this.chargeTime = chargeTime;
	}

	public double getAngle() {
		return this.angle;
	}

	public void setAngle(final double angle) {
		this.angle = angle;
	}

	public double getThreshold() {
		return this.threshold;
	}

	public void setThreshold(final double threshold) {
		this.threshold = threshold;
	}

	public double getRange() {
		return this.range;
	}

	public void setRange(final double range) {
		this.range = range;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
