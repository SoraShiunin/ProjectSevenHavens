package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.chiblocking.Smokescreen;
import com.projectsevenhavens.configuration.ConfigManager;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.Effect;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Server;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.util.BlockSource;

public class Tremorsense extends EarthAbility {

	private static final BlockData FOOTSTEP = Material.SANDSTONE.createBlockData();
	private long senseUntil = -1;
	private long sneakSince = -1;
	private int senseDuration;
	private int senseDelay;
	private double senseRange;
	private double blindMultiplier;
	private double sandMultiplier;
	private boolean earthOnly;
	private boolean senseWaves;
	private boolean senseEarthbending;
	private boolean improvedWaves;
	private double shockwaveRange;
	private double currentRange;
	private double contactRadiusSquared, originRadiusSquared;
	private final double[] footprintPlan = new double[4];
	private int remainingSamples;
	private final int[] limits = new int[8];
	private static final double[] RAY_TRIG = new double[144];
	static {
		for (int i = 0; i < 72; i++) {
			double angle = Math.toRadians(5 * i);
			RAY_TRIG[2 * i] = Math.cos(angle);
			RAY_TRIG[2 * i + 1] = Math.sin(angle);
		}
	}
	private final org.bukkit.World castWorld;
	private final List<TerrainPulse> pulses = new ArrayList<>(4);
	private final java.util.Map<java.util.UUID, Long> contacts = new java.util.HashMap<>();
	private byte lightThreshold;
	@Attribute("Depth")
	private int maxDepth;
	@Attribute(Attribute.RADIUS)
	private int radius;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private Block block;
	@Attribute(Attribute.RANGE)
	private int stickyRange;

	private boolean canBreak = false;
	private Block breakBlock;
	private boolean glowing;
	private GroundListening listening;

	private Tremorsense(final Player player) {
		super(player);
		castWorld = player.getWorld();
	}

	public Tremorsense(final Player player, final boolean clicked) {
		this(player);

		var liveBranch391 = BloodGate.Tremorsense_open_branch1.observe(this.bPlayer == null);
		if (liveBranch391.probe == 2) liveBranch391 = liveBranch391.observe(clicked ? !this.bPlayer.canBendIgnoreBinds(this) : !this.canGlow());
		if (liveBranch391.accept()) return;

		this.setFields();
		final Location feet = player.getLocation();
		var gate949 = BloodGate.Tremorsense_Tremorsense_gate1.observe(loaded(feet));
		if (gate949.probe == 2) gate949 = gate949.observe(player.isOnGround());
		if (gate949.accept()) return;
		var decision542 = BloodGate.Tremorsense_Tremorsense_decision1.observe(feet.getBlock().getLightLevel() < lightThreshold);
		if (decision542.probe == 2) decision542 = decision542.observe(validSupport(feet.clone().subtract(0, 1, 0).getBlock()));
		boolean glow = decision542.accept();
		var decision543 = BloodGate.Tremorsense_Tremorsense_decision2.observe(glow);
		if (decision543.probe == 2) decision543 = decision543.observe(clicked);
		if (decision543.probe == 3) decision543 = decision543.observe(wantsSense());
		boolean wants = decision543.accept();
		if (!BloodRules.sense_start(clicked, glow, wants, wants && grounded(player, feet))) return;

		final boolean alreadySensing = hasAbility(player, Tremorsense.class);
		this.start(clicked);
		var gate950 = BloodGate.Tremorsense_Tremorsense_gate2.observe(clicked);
		if (gate950.probe == 2) gate950 = gate950.observe(this.isStarted());
		if (gate950.probe == 3) gate950 = gate950.observe(this.isRemoved());
		if (gate950.accept()) {
			try {
				this.bPlayer.addCooldown(this);
				this.activate();
			} finally {
				if (alreadySensing) this.remove();
			}
		}
	}

	/** Looking down at the support reserves Sneak for the listening stance. */
	public static boolean listeningAim(Player player) {
		return GroundListening.aim(player) != null;
	}

	public static boolean tryListen(Player player) {
		Tremorsense sense = getAbility(player, Tremorsense.class);
		boolean active = sense != null && sense.listening != null;
		int plan = BloodRules.deepcave_listen(sense != null, active, !active && player.isSneaking());
		Block floor = null;
		for (; plan != 0; plan >>>= 4) switch (plan & 15) {
			case 1 -> { return true; }
			case 2 -> {
				floor = GroundListening.aim(player);
				if (floor == null) return false;
			}
			case 3 -> BlockSource.reserveMiningClick(player, floor);
			case 4 -> sense = new Tremorsense(player);
			case 5 -> sense.beginListening(floor);
		}
		return false;
	}

	private void beginListening(Block floor) {
		var gate951 = BloodGate.Tremorsense_beginListening_gate1.observe(bPlayer == null);
		if (gate951.probe == 2) gate951 = gate951.observe(bPlayer.isOnCooldown(GroundListening.COOLDOWN));
		if (gate951.probe == 3) gate951 = gate951.observe(bPlayer.canBend(this));
		if (gate951.accept()) return;
		if (!isStarted()) {
			setFields();
			start(false);
		}
		long[] timers = {sneakSince, senseUntil, 0};
		boolean started = isStarted();
		if (BloodRules.sense_begin(started, started && isRemoved(), listening != null, false, false, timers) != 1) return;
		GroundListening attempt = new GroundListening(this, floor);
		var gate952 = BloodGate.Tremorsense_beginListening_gate2.observe(attempt.valid());
		if (gate952.probe == 2) gate952 = gate952.observe(floor.equals(GroundListening.aim(player)));
		if (gate952.accept()) return;
		listening = attempt;
		boolean paid = Stamina.spendForAction(this, "Listen");
		if (paid) timers[2] = getConfig().getLong(GroundListening.CONFIG + "Cooldown", 6000);
		if (BloodRules.sense_begin(started, false, true, true, paid, timers) < 0) { listening = null; return; }
		contacts.clear();
		pulses.clear();
		sneakSince = timers[0];
		senseUntil = timers[1];
		bPlayer.addCooldown(GroundListening.COOLDOWN, timers[2]);
		var effectGate167 = BloodGate.Tremorsense_beginListening_effect1.observe(listening == attempt);
		if (effectGate167.probe == 2) effectGate167 = effectGate167.observe(attempt.valid());
		if (effectGate167.accept()) attempt.dust();
	}

	public static void interruptListen(Player player) {
		Tremorsense sense = getAbility(player, Tremorsense.class);
		if (sense != null) sense.listening = null;
	}

	void footstep(Player actor, Location from, Location to) {
		var liveBranch392 = BloodGate.Tremorsense_footstep_branch1.observe(listening != null);
		if (liveBranch392.probe == 2) liveBranch392 = liveBranch392.observe(actor != player);
		if (liveBranch392.accept()) listening.step(actor, from, to);
	}

	private void setFields() {
		this.maxDepth = getConfig().getInt("Abilities.Earth.Tremorsense.MaxDepth");
		this.radius = getConfig().getInt("Abilities.Earth.Tremorsense.Radius");
		this.lightThreshold = (byte) getConfig().getInt("Abilities.Earth.Tremorsense.LightThreshold");
		this.cooldown = getConfig().getLong("Abilities.Earth.Tremorsense.Cooldown");
		this.stickyRange = getConfig().getInt("Abilities.Earth.Tremorsense.StickyRange");
		BloodRules.hover_limits(getConfig().getInt("Abilities.Earth.Tremorsense.SenseDurationTicks", BloodTuning.Read_Earth_Tremorsense_SenseDurationTicks),
				getConfig().getInt("Abilities.Earth.Tremorsense.SenseDelayTicks", BloodTuning.Read_Earth_Tremorsense_SenseDelayTicks), limits, footprintPlan);
		senseDuration = limits[0];
		senseDelay = limits[1];
		senseRange = getConfig().getDouble("Abilities.Earth.Tremorsense.SenseRange", BloodTuning.Read_Earth_Tremorsense_SenseRange);
		blindMultiplier = getConfig().getDouble("Abilities.Earth.Tremorsense.BlindMultiplier", BloodTuning.Read_Earth_Tremorsense_BlindMultiplier);
		sandMultiplier = getConfig().getDouble("Abilities.Earth.Tremorsense.SandMultiplier", BloodTuning.Read_Earth_Tremorsense_SandMultiplier);
		earthOnly = getConfig().getBoolean("Abilities.Earth.Tremorsense.EarthOnly", BloodTuning.Read_Earth_Tremorsense_EarthOnly);
		senseWaves = getConfig().getBoolean("Abilities.Earth.Tremorsense.SenseWaves", BloodTuning.Read_Earth_Tremorsense_SenseWaves);
		senseEarthbending = getConfig().getBoolean("Abilities.Earth.Tremorsense.SenseEarthbending", BloodTuning.Read_Earth_Tremorsense_SenseEarthbending);
		improvedWaves = getConfig().getBoolean("Abilities.Earth.Tremorsense.ImprovedWaves", BloodTuning.Read_Earth_Tremorsense_ImprovedWaves);
		shockwaveRange = getConfig().getDouble("Abilities.Earth.Tremorsense.ShockwaveRange", BloodTuning.Read_Earth_Tremorsense_ShockwaveRange);
	}

	private void activate() {
		final Block block = this.player.getLocation().subtract(0, 1, 0).getBlock();
		var gate953 = BloodGate.Tremorsense_activate_gate1.observe(this.player.isOnGround());
		if (gate953.probe == 2) gate953 = gate953.observe(this.validSupport(block));
		if (gate953.accept()) return;
		int[] cursor = new int[5];
		Block cell = null;
		boolean answer = false;
		while (true) {
			switch (BloodRules.sense_column(radius, maxDepth, answer, cursor)) {
				case 1 -> {
					cell = block.getRelative(BlockFace.EAST, cursor[0]).getRelative(BlockFace.NORTH, cursor[1])
							.getRelative(BlockFace.DOWN, cursor[2]);
					var decision544 = BloodGate.Tremorsense_activate_decision1.observe(loaded(cell.getLocation()));
					if (decision544.probe == 2) decision544 = decision544.observe(RegionProtection.isRegionProtected(this, cell.getLocation()));
					answer = decision544.accept();
				}
				case 2 -> answer = isEarthbendable(cell);
				case 3 -> answer = ElementalAbility.isAir(cell.getType());
				case 4 -> {
					Location marker = block.getRelative(BlockFace.EAST, cursor[0]).getRelative(BlockFace.NORTH, cursor[1])
							.getRelative(BlockFace.DOWN, cursor[3]).getLocation().add(0, 1, 0);
					var effectGate168 = BloodGate.Tremorsense_activate_effect1.observe(loaded(marker));
					if (effectGate168.probe == 2) effectGate168 = effectGate168.observe(RegionProtection.isRegionProtected(this, marker));
					if (effectGate168.accept())
						player.playEffect(marker, Effect.SMOKE, 4);
				}
				default -> { return; }
			}
		}
	}

	private static boolean loaded(final Location at) {
		var world = at.getWorld();
		return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
				&& world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
	}

	private boolean validSupport(final Block support) {
		final Location at = support.getLocation();
		var decision545 = BloodGate.Tremorsense_validSupport_decision1.observe(loaded(at));
		if (decision545.probe == 2) decision545 = decision545.observe(support.getWorld().equals(this.player.getWorld()));
		if (decision545.probe == 3) decision545 = decision545.observe(support.getType().isSolid());
		if (decision545.probe == 4) decision545 = decision545.observe(support.isLiquid());
		if (decision545.probe == 5) decision545 = decision545.observe(this.isEarthbendable(support));
		if (decision545.probe == 6) decision545 = decision545.observe(RegionProtection.isRegionProtected(this, at));
		return decision545.accept();
	}

	private boolean canGlow() {
		var decision546 = BloodGate.Tremorsense_canGlow_decision1.observe(this.player.isOnline());
		if (decision546.probe == 2) decision546 = decision546.observe(this.player.isValid());
		if (decision546.probe == 3) decision546 = decision546.observe(this.player.isDead());
		if (decision546.probe == 4) decision546 = decision546.observe(this.player.getGameMode() != GameMode.SPECTATOR);
		if (decision546.probe == 5) decision546 = decision546.observe(this.isEnabled());
		if (decision546.probe == 6) decision546 = decision546.observe(this.bPlayer != null);
		if (decision546.probe == 7) decision546 = decision546.observe(this.bPlayer.isTremorSensing());
		if (decision546.probe == 8) decision546 = decision546.observe(this.bPlayer.canBendPassive(this));
		if (decision546.probe == 9) decision546 = decision546.observe(this.bPlayer.canBind(this));
		if (decision546.probe == 10) decision546 = decision546.observe(this.bPlayer.isElementToggled(this.getElement()));
		if (decision546.probe == 11) decision546 = decision546.observe(this.bPlayer.isToggled());
		if (decision546.probe == 12) decision546 = decision546.observe(ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"));
		if (decision546.probe == 13) decision546 = decision546.observe(this.bPlayer.isChiBlocked());
		if (decision546.probe == 14) decision546 = decision546.observe(this.bPlayer.isParalyzed());
		if (decision546.probe == 15) decision546 = decision546.observe(this.bPlayer.isBloodbent());
		if (decision546.probe == 16) decision546 = decision546.observe(this.bPlayer.isControlledByMetalClips());
		return decision546.accept();
	}

	private void tryToSetGlowBlock() {
		if (this.block != null && !this.player.getWorld().equals(this.block.getWorld())) {
			this.remove();
			return;
		}
		if (!this.player.isOnGround()) {
			this.discardGlowBlock();
			return;
		}
		final Location at = this.player.getLocation().subtract(0, 1, 0);
		var gate954 = BloodGate.Tremorsense_tryToSetGlowBlock_gate1.observe(loaded(at));
		if (gate954.probe == 2) gate954 = gate954.observe(RegionProtection.isRegionProtected(this, at));
		if (gate954.accept()) {
			this.discardGlowBlock();
			return;
		}
		final Block standBlock = at.getBlock();
		boolean support = validSupport(standBlock);
		var decision547 = BloodGate.Tremorsense_tryToSetGlowBlock_decision1.observe(support);
		if (decision547.probe == 2) decision547 = decision547.observe(standBlock.getBlockData() instanceof Slab);
		boolean slab = decision547.accept();
		boolean prior = block != null;
		var decision548 = BloodGate.Tremorsense_tryToSetGlowBlock_decision2.observe(support);
		if (decision548.probe == 2) decision548 = decision548.observe(slab);
		if (decision548.probe == 3) decision548 = decision548.observe(prior);
		if (decision548.probe == 4) decision548 = decision548.observe(validSupport(block));
		boolean retained = decision548.accept();
		double squared = retained && stickyRange > 0 ? at.distanceSquared(block.getLocation()) : 0;
		int action = BloodRules.sense_glow(support, slab, standBlock.equals(block), glowing,
				prior, retained, stickyRange, squared);
		if (action < 0) discardGlowBlock();
		if (action == 2) {
			revertGlowBlock();
			block = standBlock;
		}
		var effectGate169 = BloodGate.Tremorsense_tryToSetGlowBlock_effect1.observe(action > 0);
		if (effectGate169.probe == 2) effectGate169 = effectGate169.observe(glowing);
		if (effectGate169.accept()) showGlowBlock();
	}

	private void discardGlowBlock() {
		this.revertGlowBlock();
		this.block = null;
	}

	private boolean wantsSense() {
		var policy = BloodGate.Tremorsense_wantsSense;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> player.isSneaking();
		        case 2 -> player.hasPotionEffect(PotionEffectType.BLINDNESS);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	// Contact memory stores only expiry. Each private marker requires a current, visible, permitted target.
	private void sense(final Location feet) {
		var decision549 = BloodGate.Tremorsense_sense_decision1.observe(player.hasPotionEffect(PotionEffectType.DARKNESS));
		if (decision549.probe == 2) decision549 = decision549.observe(Smokescreen.getBlindedToAbility().containsKey(player.getName()));
		boolean blocked = decision549.accept();
		final long now = blocked ? 0 : getRunningTicks();
		var decision550 = BloodGate.Tremorsense_sense_decision2.observe(blocked);
		if (decision550.probe == 2) decision550 = decision550.observe(player.hasPotionEffect(PotionEffectType.BLINDNESS));
		final boolean blind = decision550.accept();
		var decision551 = BloodGate.Tremorsense_sense_decision3.observe(blocked);
		if (decision551.probe == 2) decision551 = decision551.observe(wantsSense());
		if (decision551.probe == 3) decision551 = decision551.observe(grounded(player, feet));
		boolean contact = decision551.accept();
		long[] clock = {sneakSince, senseUntil};
		boolean sensing = BloodRules.sense_scan(blocked, now, blind, contact, senseDelay, senseDuration, senseRange, clock);
		sneakSince = clock[0];
		senseUntil = clock[1];
		if (!sensing) { contacts.clear(); pulses.clear(); return; }
		pruneHistory(contacts, now, false);
		Block support = feet.clone().subtract(0, footprintPlan[0], 0).getBlock();
		var effectGate170 = BloodGate.Tremorsense_sense_effect1.observe(support.getType() == Material.SNOW);
		if (effectGate170.probe == 2) effectGate170 = effectGate170.observe(support.getY() > support.getWorld().getMinHeight());
		if (effectGate170.accept()) support = support.getRelative(BlockFace.DOWN);
		double[] scan = new double[3];
		int phase = BloodRules.hover_perception(now, player.getEntityId(), blind, isSand(support), senseEarthbending,
				senseRange, blindMultiplier, sandMultiplier, scan);
		if (phase < 0) { pulses.clear(); return; }
		double range = scan[0];
		currentRange = range;
		contactRadiusSquared = scan[1];
		originRadiusSquared = scan[2];
		if (!pulses.isEmpty()) {
			remainingSamples = limits[6];
			Set<Block> drawn = new HashSet<>();
			for (TerrainPulse pulse : List.copyOf(pulses)) {
				if (isRemoved()) return;
				if (!pulse.advance(drawn)) pulses.remove(pulse);
			}
		}
		if (phase == 0) return;
		if (phase == 2) activity(feet, scan[1]);
		var gate955 = BloodGate.Tremorsense_sense_gate1.observe(isRemoved());
		if (gate955.probe == 2) gate955 = gate955.observe(player.getWorld() != castWorld);
		if (gate955.accept()) return;
		final var filter = GeneralMethods.getEntityFilter();
		final var candidates = new ArrayList<LivingEntity>();
		double[] distances = new double[limits[2]];
		int inspected = 0;
		for (var entity : feet.getWorld().getNearbyEntities(feet, range, range, range)) {
			if (++inspected > limits[2]) break;
			if (!(entity instanceof LivingEntity target) || target == this.player || target instanceof ArmorStand
					|| !filter.test(target) || target.isDead() || target.isInvisible() || target.hasMetadata("NPC")
					|| target instanceof Player other && (other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR)) continue;
			distances[candidates.size()] = target.getLocation().distanceSquared(feet);
			candidates.add(target);
		}
		if (candidates.isEmpty()) return;
		int[] order = new int[candidates.size()];
		int count = BloodRules.iron_contacts(distances, candidates.size(), scan[1], order);
		long deadline = BloodRules.hover_deadline(now, senseDuration);
		int shown = 0;
		for (int i = 0; i < count && shown < limits[3]; i++) {
			final var target = candidates.get(order[i]);
			final Location at = target.getLocation();
			var gate956 = BloodGate.Tremorsense_sense_gate2.observe(this.isRemoved());
			if (gate956.probe == 2) gate956 = gate956.observe(feet.getWorld() != this.player.getWorld());
			if (gate956.accept()) return;
			var gate957 = BloodGate.Tremorsense_sense_gate3.observe(at.getWorld() != feet.getWorld());
			if (gate957.probe == 2) gate957 = gate957.observe(this.player.canSee(target));
			if (gate957.probe == 3) gate957 = gate957.observe(target.getTrackedBy().contains(this.player));
			if (gate957.probe == 4) gate957 = gate957.observe(EarthAim.loaded(at));
			if (gate957.probe == 5) gate957 = gate957.observe(RegionProtection.isRegionProtected(this, at));
			if (gate957.accept()) continue;
			var id = target.getUniqueId();
			boolean onGround = grounded(target, at);
			if (!BloodRules.hover_contact(contacts.size(), limits[3], onGround && contacts.containsKey(id), onGround)) continue;
			final Location marker = at.clone().add(0, footprintPlan[1], 0);
			var gate958 = BloodGate.Tremorsense_sense_gate4.observe(clearSight(marker));
			if (gate958.probe == 2) gate958 = gate958.observe(this.player.hasLineOfSight(target));
			if (gate958.probe == 3) gate958 = gate958.observe(this.isRemoved());
			if (gate958.accept()) continue;
			contacts.put(id, deadline);
			this.player.spawnParticle(Particle.BLOCK, marker, 1, .08, .02, .08, 0, FOOTSTEP);
			shown++;
		}
	}

	static void pruneHistory(java.util.Map<java.util.UUID, Long> history, long now, boolean falls) {
		if (history.isEmpty()) return;
		long[] times = new long[history.size()];
		int i = 0;
		for (long value : history.values()) times[i++] = value;
		if (BloodRules.sense_prune(falls, now, times) == 0) return;
		var entries = history.values().iterator();
		for (long expired : times) {
			entries.next();
			if (expired != 0) entries.remove();
		}
	}

	// A stationary caster can have a moving effect. Do not retain these locations in contact memory.
	private void activity(Location feet, double rangeSquared) {
		Set<Block> shown = new HashSet<>();
		int inspected = 0, candidates = 0;
		double[] point = new double[3];
		for (var active : getAbilitiesByInstances()) {
			var liveBranch393 = BloodGate.Tremorsense_activity_branch1.observe(++inspected > limits[4]);
			if (liveBranch393.probe == 2) liveBranch393 = liveBranch393.observe(shown.size() >= limits[5]);
			if (liveBranch393.probe == 3) liveBranch393 = liveBranch393.observe(isRemoved());
			if (liveBranch393.probe == 4) liveBranch393 = liveBranch393.observe(player.getWorld() != castWorld);
			if (liveBranch393.accept()) break;
			if (!(active instanceof EarthAbility cast)) continue;
			var liveBranch394 = BloodGate.Tremorsense_activity_branch2.observe(cast instanceof PassiveAbility);
			if (liveBranch394.probe == 2) liveBranch394 = liveBranch394.observe(cast instanceof Tremorsense);
			if (liveBranch394.probe == 3) liveBranch394 = liveBranch394.observe(cast instanceof AddonAbility);
			if (liveBranch394.probe == 4) liveBranch394 = liveBranch394.observe(cast.isStarted());
			if (liveBranch394.probe == 5) liveBranch394 = liveBranch394.observe(cast.isRemoved());
			if (liveBranch394.accept()) continue;
			Player owner = cast.getPlayer();
			var gate959 = BloodGate.Tremorsense_activity_gate1.observe(owner == null);
			if (gate959.probe == 2) gate959 = gate959.observe(owner == player);
			if (gate959.probe == 3) gate959 = gate959.observe(owner.isOnline());
			if (gate959.probe == 4) gate959 = gate959.observe(owner.getWorld() != castWorld);
			if (gate959.accept()) continue;
			Location at = cast.getLocation();
			if (at == null || at.getWorld() != castWorld) continue;
			int probe = BloodRules.hover_activity(at.distanceSquared(feet), rangeSquared, candidates, limits[3]);
			var gate960 = BloodGate.Tremorsense_activity_gate2.observe(probe == 0);
			if (gate960.probe == 2) gate960 = gate960.observe(EarthAim.loaded(at));
			if (gate960.accept()) continue;
			if (probe < 0) break;
			candidates++;
			at = at.clone();
			Block cell = at.getBlock();
			var gate961 = BloodGate.Tremorsense_activity_gate3.observe(shown.contains(cell));
			if (gate961.probe == 2) gate961 = gate961.observe(visibleActor(owner, feet, rangeSquared));
			if (gate961.probe == 3) gate961 = gate961.observe(RegionProtection.isRegionProtected(this, at));
			if (gate961.probe == 4) gate961 = gate961.observe(EarthAim.loaded(at));
			if (gate961.accept()) continue;
			// These two locations may be a restrained entity's feet, independent of caster visibility.
			LivingEntity held = cast instanceof MetalClips clips ? clips.getTargetEntity()
					: cast instanceof EarthGrab grab ? grab.getTarget() : null;
			var gate962 = BloodGate.Tremorsense_activity_gate4.observe(held != null);
			if (gate962.probe == 2) gate962 = gate962.observe(visibleActor(held, feet, rangeSquared));
			if (gate962.probe == 3) gate962 = gate962.observe(EarthAim.loaded(at));
			if (gate962.accept()) continue;
			boolean passable = cell.isPassable();
			if (!BloodRules.sense_activity(passable, at.getX(), at.getY(), at.getZ(),
					feet.getX(), feet.getY(), feet.getZ(), rangeSquared, point)) continue;
			Location marker = passable ? at.clone() : cell.getLocation();
			marker.setX(point[0]); marker.setY(point[1]); marker.setZ(point[2]);
			var gate963 = BloodGate.Tremorsense_activity_gate5.observe(clearSight(marker));
			if (gate963.probe == 2) gate963 = gate963.observe(cast.isRemoved());
			if (gate963.probe == 3) gate963 = gate963.observe(cast.getPlayer() != owner);
			if (gate963.probe == 4) gate963 = gate963.observe(isRemoved());
			if (gate963.probe == 5) gate963 = gate963.observe(player.getWorld() != castWorld);
			if (gate963.probe == 6) gate963 = gate963.observe(observable(owner));
			if (gate963.probe == 7) gate963 = gate963.observe(held != null);
			if (gate963.probe == 8) gate963 = gate963.observe(observable(held));
			if (gate963.probe == 9) gate963 = gate963.observe(player.hasPotionEffect(PotionEffectType.BLINDNESS));
			if (gate963.accept()) continue;
			player.spawnParticle(Particle.DUST_PLUME, marker, 1, .07, .06, .07, 0);
			shown.add(cell);
		}
	}

	private boolean visibleActor(LivingEntity actor, Location feet, double rangeSquared) {
		Location at = actor.getLocation();
		var decision552 = BloodGate.Tremorsense_visibleActor_decision1.observe(observable(actor));
		if (decision552.probe == 2) decision552 = decision552.observe(at.distanceSquared(feet) <= rangeSquared);
		if (decision552.probe == 3) decision552 = decision552.observe(EarthAim.loaded(at));
		if (decision552.probe == 4) decision552 = decision552.observe(RegionProtection.isRegionProtected(this, at));
		if (decision552.probe == 5) decision552 = decision552.observe(clearSight(at.add(0, footprintPlan[1], 0)));
		if (decision552.probe == 6) decision552 = decision552.observe(player.getWorld() == castWorld);
		if (decision552.probe == 7) decision552 = decision552.observe(actor.getWorld() == castWorld);
		if (decision552.probe == 8) decision552 = decision552.observe(player.hasLineOfSight(actor));
		return decision552.accept();
	}

	boolean observable(LivingEntity actor) {
		return actor.getWorld() == castWorld && !(actor instanceof ArmorStand) && !actor.isInvisible()
				&& !actor.isDead() && !actor.hasMetadata("NPC")
				&& (!(actor instanceof Player other) || other.getGameMode() != GameMode.CREATIVE && other.getGameMode() != GameMode.SPECTATOR)
				&& GeneralMethods.getEntityFilter().test(actor) && player.canSee(actor) && actor.getTrackedBy().contains(player);
	}

	void receive(Player actor, Location origin, TremorEvents.Kind kind) {
		int actions = BloodRules.finalseismic_pulse(senseWaves, !isRemoved() && isStarted(), pulses.size(), getRunningTicks(),
				senseUntil, currentRange, kind == TremorEvents.Kind.MOVE, kind == TremorEvents.Kind.FALL, actor != player);
		var gate964 = BloodGate.Tremorsense_receive_gate1.observe(actions == 0);
		if (gate964.probe == 2) gate964 = gate964.observe(origin.getWorld() != castWorld);
		if (gate964.probe == 3) gate964 = gate964.observe(castWorld != player.getWorld());
		if (gate964.accept()) return;
		for (; actions != 0; actions >>>= 4) {
			switch (actions & 15) {
				case 1 -> { if (!grounded(actor, actor.getLocation())) return; }
				case 2 -> {
					var id = actor.getUniqueId();
					var decision553 = BloodGate.Tremorsense_receive_decision1.observe(BloodRules.hover_contact(contacts.size(), limits[3], contacts.containsKey(id), true));
					if (decision553.probe == 2) decision553 = decision553.observe(visibleActor(actor, player.getLocation(), contactRadiusSquared));
					if (decision553.accept()) return;
					contacts.put(id, BloodRules.hover_deadline(getRunningTicks(), senseDuration));
				}
				case 3 -> {
					origin = origin.clone();
					origin.setY(origin.getBlockY());
				}
				case 4 -> { var liveBranch395 = BloodGate.Tremorsense_receive_branch1.observe(actor != player);
				if (liveBranch395.probe == 2) liveBranch395 = liveBranch395.observe(contacts.containsKey(actor.getUniqueId()));
				if (liveBranch395.accept()) return; }
				case 5 -> {
					var gate965 = BloodGate.Tremorsense_receive_gate2.observe(canObserve(actor, origin, kind));
					if (gate965.probe == 2) gate965 = gate965.observe(isRemoved());
					if (gate965.probe == 3) gate965 = gate965.observe(pulses.size() >= limits[7]);
					if (gate965.accept()) return;
					pulses.add(new TerrainPulse(actor, origin, kind));
				}
			}
		}
	}

	private boolean canObserve(Player actor, Location origin, TremorEvents.Kind kind) {
		var gate966 = BloodGate.Tremorsense_canObserve_gate1.observe(actor.isOnline());
		if (gate966.probe == 2) gate966 = gate966.observe(actor.isValid());
		if (gate966.probe == 3) gate966 = gate966.observe(actor.isDead());
		if (gate966.probe == 4) gate966 = gate966.observe(actor.getWorld() != player.getWorld());
		if (gate966.probe == 5) gate966 = gate966.observe(origin.getWorld() != player.getWorld());
		if (gate966.probe == 6) gate966 = gate966.observe(EarthAim.loaded(origin));
		if (gate966.accept()) return false;
		int plan = BloodRules.deepcave_observe(origin.distanceSquared(player.getLocation()), originRadiusSquared,
				kind == TremorEvents.Kind.BREAK);
		Location at = null;
		for (; plan != 0; plan >>>= 4) switch (plan & 15) {
			case 1 -> { if (RegionProtection.isRegionProtected(this, origin)) return false; }
			case 2 -> {
				Location broken = origin.clone().add(0, 1, 0);
				var gate967 = BloodGate.Tremorsense_canObserve_gate2.observe(EarthAim.loaded(broken));
				if (gate967.probe == 2) gate967 = gate967.observe(RegionProtection.isRegionProtected(this, broken));
				if (gate967.accept()) return false;
			}
			case 3 -> { if (actor == player) return true; }
			case 4 -> {
				at = actor.getLocation();
				var gate968 = BloodGate.Tremorsense_canObserve_gate3.observe(contacts.getOrDefault(actor.getUniqueId(), -1L) < getRunningTicks());
				if (gate968.probe == 2) gate968 = gate968.observe(at.distanceSquared(player.getLocation()) <= contactRadiusSquared);
				if (gate968.accept()) return false;
			}
			case 5 -> {
				var gate969 = BloodGate.Tremorsense_canObserve_gate4.observe(actor.isInvisible());
				if (gate969.probe == 2) gate969 = gate969.observe(actor.hasMetadata("NPC"));
				if (gate969.probe == 3) gate969 = gate969.observe(player.canSee(actor));
				if (gate969.probe == 4) gate969 = gate969.observe(actor.getGameMode() == GameMode.CREATIVE);
				if (gate969.probe == 5) gate969 = gate969.observe(actor.getGameMode() == GameMode.SPECTATOR);
				if (gate969.probe == 6) gate969 = gate969.observe(GeneralMethods.getEntityFilter().test(actor));
				if (gate969.probe == 7) gate969 = gate969.observe(actor.getTrackedBy().contains(player));
				if (gate969.accept()) return false;
			}
			case 6 -> { var liveBranch396 = BloodGate.Tremorsense_canObserve_branch1.observe(clearSight(at.add(0, footprintPlan[1], 0)));
			if (liveBranch396.probe == 2) liveBranch396 = liveBranch396.observe(player.hasLineOfSight(actor));
			if (liveBranch396.accept()) return false; }
			case 7 -> { return true; }
		}
		return false;
	}

	private enum Surface { BLOCKED, OPEN, SOLID }

	private Surface surface(Location at) {
		var liveBranch397 = BloodGate.Tremorsense_surface_branch1.observe(--remainingSamples < 0);
		if (liveBranch397.probe == 2) liveBranch397 = liveBranch397.observe(isRemoved());
		if (liveBranch397.probe == 3) liveBranch397 = liveBranch397.observe(at.getWorld() != player.getWorld());
		if (liveBranch397.probe == 4) liveBranch397 = liveBranch397.observe(EarthAim.loaded(at));
		if (liveBranch397.probe == 5) liveBranch397 = liveBranch397.observe(RegionProtection.isRegionProtected(this, at));
		if (liveBranch397.accept()) return Surface.BLOCKED;
		Block cell = at.getBlock();
		boolean temporary = com.projectsevenhavens.util.TempBlock.isTempBlock(cell);
		var decision554 = BloodGate.Tremorsense_surface_decision1.observe(temporary);
		if (decision554.probe == 2) decision554 = decision554.observe(cell.getType().isAir());
		boolean air = decision554.accept();
		var decision555 = BloodGate.Tremorsense_surface_decision2.observe(temporary);
		if (decision555.probe == 2) decision555 = decision555.observe(air);
		if (decision555.probe == 3) decision555 = decision555.observe(cell.getType() == Material.SNOW);
		boolean snow = decision555.accept();
		var decision556 = BloodGate.Tremorsense_surface_decision3.observe(snow);
		if (decision556.probe == 2) decision556 = decision556.observe(EarthLayers.openSurface(this, cell));
		boolean opened = decision556.accept();
		var decision557 = BloodGate.Tremorsense_surface_decision4.observe(temporary);
		if (decision557.probe == 2) decision557 = decision557.observe(air);
		if (decision557.probe == 3) decision557 = decision557.observe(snow);
		boolean probe = decision557.accept();
		var decision558 = BloodGate.Tremorsense_surface_decision5.observe(probe);
		if (decision558.probe == 2) decision558 = decision558.observe(cell.isLiquid());
		if (decision558.probe == 3) decision558 = decision558.observe(isWater(cell.getBlockData()));
		boolean wet = decision558.accept();
		var decision559 = BloodGate.Tremorsense_surface_decision6.observe(probe);
		if (decision559.probe == 2) decision559 = decision559.observe(wet);
		if (decision559.probe == 3) decision559 = decision559.observe(cell.getState() instanceof org.bukkit.block.TileState);
		boolean tile = decision559.accept();
		return switch (BloodRules.sense_surface(temporary, air, snow, opened, wet, tile,
				probe && !wet && !tile && cell.getType().isSolid(), earthOnly)) {
			case 1 -> Surface.OPEN;
			case 2 -> Surface.SOLID;
			case 3 -> isEarthbendable(cell) ? Surface.SOLID : Surface.BLOCKED;
			default -> Surface.BLOCKED;
		};
	}

	// Each cast owns its rays and advances them on the ability clock. No entity or global render task is needed.
	private final class TerrainPulse {
		private record Ray(Location point, double dx, double dz) {}
		private final Player source;
		private final Location origin;
		private final TremorEvents.Kind kind;
		private final List<Ray> rays = new ArrayList<>();
		private final boolean contour;
		// The last six slots hold the response to each type of terrain.
		private final double[] path = new double[108];
		private final int duration;
		private final int[] age = new int[1];

		TerrainPulse(Player source, Location origin, TremorEvents.Kind kind) {
			this.source = source;
			this.origin = origin.clone();
			this.kind = kind;
			boolean movement = kind == TremorEvents.Kind.MOVE;
			boolean fall = kind == TremorEvents.Kind.FALL;
			int length = BloodRules.hover_wave(movement, fall, improvedWaves, shockwaveRange, RAY_TRIG, path);
			duration = (int) path[0];
			contour = path[1] != 0;
			for (int i = 2; i < 2 + length; i += 2)
				rays.add(new Ray(origin.clone(), path[i], path[i+1]));
		}

		boolean advance(Set<Block> drawn) {
			int stage = BloodRules.sense_advance(duration, age);
			var gate970 = BloodGate.Tremorsense_advance_gate1.observe(stage == 0);
			if (gate970.probe == 2) gate970 = gate970.observe(canObserve(source, origin, kind));
			if (gate970.probe == 3) gate970 = gate970.observe(isRemoved());
			if (gate970.accept()) return false;
			var gate971 = BloodGate.Tremorsense_advance_gate2.observe(source != player);
			if (gate971.probe == 2) gate971 = gate971.observe(clearSight(origin.clone().add(0, footprintPlan[2], 0)));
			if (gate971.accept()) return false;
			rays.removeIf(ray -> !advanceRay(ray, drawn));
			var decision560 = BloodGate.Tremorsense_advance_decision1.observe(stage == 2);
			if (decision560.probe == 2) decision560 = decision560.observe(rays.isEmpty());
			return decision560.accept();
		}

		private boolean advanceRay(Ray ray, Set<Block> drawn) {
			Location point = ray.point();
			int size = BloodRules.iron_contour(point.getX(), point.getY(), point.getZ(), ray.dx(), ray.dz(), contour, path);
			for (int i = 0; i < size; i += 3) {
				point.setX(path[i]);
				point.setY(path[i + 1]);
				point.setZ(path[i + 2]);
				int action = (int) path[(i == 0 ? 102 : 105) + surface(point).ordinal()];
				if (action == 0) return false;
				var gate972 = BloodGate.Tremorsense_advanceRay_gate1.observe(action >= 3);
				if (gate972.probe == 2) gate972 = gate972.observe(drawn.size() < limits[3]);
				if (gate972.probe == 3) gate972 = gate972.observe(drawn.add(point.getBlock()));
				if (gate972.accept()) {
					Location marker = point.getBlock().getLocation().add(.5, footprintPlan[2], .5);
					var effectGate171 = BloodGate.Tremorsense_advanceRay_effect1.observe(clearSight(marker));
					if (effectGate171.probe == 2) effectGate171 = effectGate171.observe(isRemoved());
					if (effectGate171.accept()) player.spawnParticle(Particle.BLOCK, marker, 1, 0, 0, 0, 0, FOOTSTEP);
				}
				var gate973 = BloodGate.Tremorsense_advanceRay_gate2.observe(action == 2);
				if (gate973.probe == 2) gate973 = gate973.observe(action == 3);
				if (gate973.accept()) return true;
			}
			return false;
		}
	}

	private boolean grounded(LivingEntity body, Location at) {
		var gate974 = BloodGate.Tremorsense_grounded_gate1.observe(body.isOnGround());
		if (gate974.probe == 2) gate974 = gate974.observe(EarthAim.loaded(at));
		if (gate974.probe == 3) gate974 = gate974.observe(RegionProtection.isRegionProtected(this, at));
		if (gate974.accept()) return false;
		final Location below = at.clone().subtract(0, footprintPlan[0], 0);
		if (!EarthAim.loaded(below)) return false;
		final Block footprint = below.getBlock();
		int plan = BloodRules.deepcave_ground(footprint.getType() == Material.SNOW, earthOnly);
		Block floor = footprint;
		for (; plan != 0; plan >>>= 4) switch (plan & 15) {
			case 1 -> {
				var gate975 = BloodGate.Tremorsense_grounded_gate2.observe(footprint.getY() <= at.getWorld().getMinHeight());
				if (gate975.probe == 2) gate975 = gate975.observe(EarthLayers.openSurface(this, footprint));
				if (gate975.accept()) return false;
			}
			case 2 -> {
				if (footprint.getType() == Material.SNOW) floor = footprint.getRelative(BlockFace.DOWN);
				var gate976 = BloodGate.Tremorsense_grounded_gate3.observe(floor.getType().isSolid());
				if (gate976.probe == 2) gate976 = gate976.observe(floor.isLiquid());
				if (gate976.probe == 3) gate976 = gate976.observe(isWater(floor.getBlockData()));
				if (gate976.probe == 4) gate976 = gate976.observe(floor.getState() instanceof org.bukkit.block.TileState);
				if (gate976.probe == 5) gate976 = gate976.observe(com.projectsevenhavens.util.TempBlock.isTempBlock(floor));
				if (gate976.accept()) return false;
			}
			case 3 -> { if (!isEarthbendable(floor)) return false; }
			case 4 -> {
				var gate977 = BloodGate.Tremorsense_grounded_gate4.observe(RegionProtection.isRegionProtected(this, below));
				if (gate977.probe == 2) gate977 = gate977.observe(footprint != floor);
				if (gate977.probe == 3) gate977 = gate977.observe(RegionProtection.isRegionProtected(this, floor.getLocation()));
				if (gate977.accept()) return false;
			}
			case 5 -> {
				final var bounds = body.getBoundingBox().expand(footprintPlan[3]);
				for (var shape : footprint.getCollisionShape().getBoundingBoxes()) {
					if (shape.clone().shift(footprint.getX(), footprint.getY(), footprint.getZ()).overlaps(bounds)) return true;
				}
			}
		}
		return false;
	}

	private boolean clearSight(Location marker) {
		final Location eye = this.player.getEyeLocation();
		var gate978 = BloodGate.Tremorsense_clearSight_gate1.observe(eye.getWorld() != marker.getWorld());
		if (gate978.probe == 2) gate978 = gate978.observe(EarthAim.loaded(eye));
		if (gate978.probe == 3) gate978 = gate978.observe(EarthAim.loaded(marker));
		if (gate978.probe == 4) gate978 = gate978.observe(RegionProtection.isRegionProtected(this, marker));
		if (gate978.accept()) return false;
		final var direction = marker.toVector().subtract(eye.toVector());
		final double distance = direction.length();
		int[] bounds = new int[4];
		if (!BloodRules.iron_sight(distance, eye.getBlockX() >> 4, eye.getBlockZ() >> 4,
				marker.getBlockX() >> 4, marker.getBlockZ() >> 4, bounds)) return false;
		for (int x = bounds[0]; x <= bounds[1]; x++) {
			for (int z = bounds[2]; z <= bounds[3]; z++) {
				if (!eye.getWorld().isChunkLoaded(x, z)) return false;
			}
		}
		return eye.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.ALWAYS, false) == null;
	}

	public boolean canBreak() {
		return canBreak;
	}

	public void setUpBreaking() {
		this.canBreak = true;
		this.breakBlock = this.block;
		revertGlowBlock();
	}

	public void revertGlowBlock() {
		var gate979 = BloodGate.Tremorsense_revertGlowBlock_gate1.observe(this.glowing);
		if (gate979.probe == 2) gate979 = gate979.observe(this.block != null);
		if (gate979.probe == 3) gate979 = gate979.observe(this.player.isOnline());
		if (gate979.probe == 4) gate979 = gate979.observe(this.player.getWorld().equals(this.block.getWorld()));
		if (gate979.probe == 5) gate979 = gate979.observe(loaded(this.block.getLocation()));
		if (gate979.accept()) {
			this.player.sendBlockChange(this.block.getLocation(), this.block.getBlockData());
		}
		this.glowing = false;
	}

	public void showGlowBlock() {
		var gate980 = BloodGate.Tremorsense_showGlowBlock_gate1.observe(this.block != null);
		if (gate980.probe == 2) gate980 = gate980.observe(this.player.isOnGround());
		if (gate980.probe == 3) gate980 = gate980.observe(this.validSupport(this.block));
		if (gate980.accept()) {
			if (!BloodRules.sense_reveal(canBreak, block.getX(), block.getZ(),
					canBreak ? breakBlock.getX() : 0, canBreak ? breakBlock.getZ() : 0)) {
				return;
			}
			this.canBreak = false;
			this.player.sendBlockChange(this.block.getLocation(), Material.GLOWSTONE.createBlockData());
			this.glowing = true;
		}
	}

	/**
	 * @return True if Tremorsense has a light right now
	 */
	public boolean isGlowing() {
		return this.glowing;
	}

	@Override
	public void remove() {
		listening = null;
		super.remove();
		contacts.clear();
		pulses.clear();
		this.revertGlowBlock();
	}

	@Override
	public void progress() {
		if (listening != null) {
			GroundListening attempt = listening;
			int stage = attempt.progress();
			if (stage < 0) listening = null;
			else if (stage > 0) {
				String cue = attempt.cue();
				var effectGate172 = BloodGate.Tremorsense_progress_effect1.observe(listening == attempt);
				if (effectGate172.probe == 2) effectGate172 = effectGate172.observe(isRemoved());
				if (effectGate172.accept()) player.sendMessage(com.projectsevenhavens.Element.EARTH.getColor() + cue);
				listening = null;
			}
			return;
		}
		final Location feet = this.player.getLocation();
		var gate981 = BloodGate.Tremorsense_progress_gate1.observe(player.getWorld() != castWorld);
		if (gate981.probe == 2) gate981 = gate981.observe(this.canGlow());
		if (gate981.probe == 3) gate981 = gate981.observe(EarthAim.loaded(feet));
		if (gate981.probe == 4) gate981 = gate981.observe(RegionProtection.isRegionProtected(this, feet));
		if (gate981.accept()) {
			this.remove();
		} else {
			int glow = BloodRules.sand_glow(feet.getBlock().getLightLevel(), lightThreshold, wantsSense(),
					getRunningTicks(), senseUntil);
			if (glow > 0) tryToSetGlowBlock();
			else {
				discardGlowBlock();
				if (glow < 0) { remove(); return; }
			}
			if (!this.isRemoved()) this.sense(feet);
		}
	}

	public static void manage(final Server server) {
		for (final Player player : server.getOnlinePlayers()) {
			// Check the cheap physical conditions before resolving passive permissions.
			var liveBranch398 = BloodGate.Tremorsense_manage_branch1.observe(player.isOnGround());
			if (liveBranch398.probe == 2) liveBranch398 = liveBranch398.observe(hasAbility(player, Tremorsense.class));
			if (liveBranch398.accept()) continue;
			Location feet = player.getLocation();
			if (!loaded(feet)) continue;
			boolean crouching = player.isSneaking();
			var decision561 = BloodGate.Tremorsense_manage_decision1.observe(crouching);
			if (decision561.probe == 2) decision561 = decision561.observe(player.hasPotionEffect(PotionEffectType.BLINDNESS));
			boolean blind = decision561.accept();
			var decision562 = BloodGate.Tremorsense_manage_decision2.observe(crouching);
			if (decision562.probe == 2) decision562 = decision562.observe(blind);
			boolean sample = decision562.accept();
			var liveBranch399 = BloodGate.Tremorsense_manage_branch2.observe(BloodRules.deepcave_manage(crouching, blind, sample ? feet.getBlock().getLightLevel() : 0,
					sample ? (byte) getConfig().getInt("Abilities.Earth.Tremorsense.LightThreshold") : 0));
			if (liveBranch399.probe == 2) liveBranch399 = liveBranch399.observe(canTremorSense(player));
			if (liveBranch399.accept()) new Tremorsense(player, false);
		}
	}

	public static boolean canTremorSense(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);

		final Tremorsense this_ = (Tremorsense) getAbility(Tremorsense.class);

		var gate982 = BloodGate.Tremorsense_canTremorSense_gate1.observe(this_ != null);
		if (gate982.probe == 2) gate982 = gate982.observe(bPlayer != null);
		if (gate982.probe == 3) gate982 = gate982.observe(this_.isEnabled());
		if (gate982.probe == 4) gate982 = gate982.observe(bPlayer.canBendPassive(this_));
		if (gate982.probe == 5) gate982 = gate982.observe(bPlayer.canUsePassive(this_));
		if (gate982.accept()) {
			return true;
		}

		return false;
	}

	@Override
	public String getName() {
		return "Tremorsense";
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
		return com.projectsevenhavens.util.BloodCatalog.Tremorsense.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Tremorsense.isHarmlessAbility;
	}

	public byte getLightThreshold() {
		return this.lightThreshold;
	}

	public void setLightThreshold(final byte lightThreshold) {
		this.lightThreshold = lightThreshold;
	}

	public int getMaxDepth() {
		return this.maxDepth;
	}

	public void setMaxDepth(final int maxDepth) {
		this.maxDepth = maxDepth;
	}

	public int getRadius() {
		return this.radius;
	}

	public void setRadius(final int radius) {
		this.radius = radius;
	}

	public Block getBlock() {
		return this.block;
	}

	public void setBlock(final Block block) {
		this.block = block;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
