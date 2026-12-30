package com.projectsevenhavens.waterbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.TempBlock;

public class WaterBubble extends WaterAbility {

	@Attribute("Click" + Attribute.DURATION)
	private long clickDuration;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double maxRadius;
	@Attribute(Attribute.SPEED)
	private double speed;
	@Attribute("RequireAir")
	private boolean requireAir;

	private boolean isShift;
    private boolean committed;
	private double radius;
	private final double[] nextRadius = new double[3];
	private int[] spans = new int[0];
	private boolean removing;
	private boolean detached;
	private final Map<Block, TempBlock> waterOrigins = new ConcurrentHashMap<>();
	private Location location;
	private int preparedSlot;
	private long lastActivationTick; // Age of this cast at the last accepted input.

	public WaterBubble(final Player player, final boolean isShift) {
		super(player);

		this.setFields();

		var gate2555 = BloodGate.WaterBubble_WaterBubble_gate1.observe(this.bPlayer == null);
		if (gate2555.probe == 2) gate2555 = gate2555.observe(this.bPlayer.canBend(this));
		if (gate2555.accept()) {
			return;
		}

		// A paid, shrinking pocket finishes on its own. Only the live pocket accepts a refresh.
		WaterBubble bubble = active(player);
		int action = bubble == null ? BloodRules.SPOUT_OP_REPLACE :
				BloodRules.spout_pocket_open(true, true, bubble.location.getWorld() == player.getWorld(), 0, requireAir);
		if (action == BloodRules.SPOUT_OP_REFRESH) {
			bubble.removing = false;
			bubble.isShift = isShift;
			bubble.lastActivationTick = bubble.getRunningTicks();
			bubble.preparedSlot = player.getInventory().getHeldItemSlot() + 1;
			return;
		}
		var effectGate481 = BloodGate.WaterBubble_WaterBubble_effect1.observe(action == BloodRules.SPOUT_OP_REPLACE);
		if (effectGate481.probe == 2) effectGate481 = effectGate481.observe(bubble != null);
		if (effectGate481.accept()) bubble.remove();
		boolean opened = active(player) != null;
		action = BloodRules.spout_pocket_open(false, opened, false, opened ? 0 : getAbilities(player, WaterBubble.class).size(), requireAir);
		if (action == 0) return;
		if (action == BloodRules.SPOUT_OP_AIR) {
			final Location eyeLocation = player.getEyeLocation();
			final var world = player.getWorld();
			var gate2556 = BloodGate.WaterBubble_WaterBubble_gate2.observe(eyeLocation.getBlockY() < world.getMinHeight());
			if (gate2556.probe == 2) gate2556 = gate2556.observe(eyeLocation.getBlockY() >= world.getMaxHeight());
			if (gate2556.probe == 3) gate2556 = gate2556.observe(!world.isChunkLoaded(eyeLocation.getBlockX() >> 4, eyeLocation.getBlockZ() >> 4));
			if (gate2556.accept()) return;
			final Block eye = eyeLocation.getBlock();
			if (!eye.isPassable() || eye.isLiquid() || eye.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()) return;
		}

		this.radius = 0;
		this.isShift = isShift;
		this.location = player.getLocation();
		this.preparedSlot = player.getInventory().getHeldItemSlot() + 1;

		this.start(false);
		// AbilityStartEvent can have opened a pocket already.
		if (isStarted() && !isRemoved() && getAbilities(player, WaterBubble.class).stream()
				.anyMatch(other -> other != this && !other.isRemoved() && !other.detached)) remove();
	}

	private static WaterBubble active(Player player) {
		for (WaterBubble bubble : getAbilities(player, WaterBubble.class)) {
			var gate2557 = BloodGate.WaterBubble_active_gate1.observe(bubble.isRemoved());
			if (gate2557.probe == 2) gate2557 = gate2557.observe(bubble.detached);
			if (gate2557.accept()) return bubble;
		}
		return null;
	}

	static void release(Player player) {
		WaterBubble bubble = active(player);
		var liveBranch818 = BloodGate.WaterBubble_release_branch1.observe(bubble != null);
		if (liveBranch818.probe == 2) liveBranch818 = liveBranch818.observe(bubble.isShift);
		if (liveBranch818.accept()) bubble.closePocket();
	}

	private void closePocket() {
		if (pocketStep(true) == BloodRules.SPOUT_OP_CANCEL) { remove(); return; }
		detached = true;
		removing = true;
	}

	private int pocketStep(boolean release) {
		return BloodRules.finalnetting_step(release, removing, isShift, !release && player.isSneaking(), committed,
				(!release || committed) && waterOrigins.isEmpty(), getRunningTicks(), lastActivationTick,
				clickDuration, radius, maxRadius, speed, nextRadius);
	}

	private void ripple() {
		double[] angles = new double[10];
		int count = BloodRules.spout_arcs(false, 0, 0, true, Math.PI, angles);
		for (int i = 0; i < count; i++) {
			double angle = angles[i];
			double x = Math.cos(angle), z = Math.sin(angle);
			Location edge = location.clone().add(radius * x, 0, radius * z);
			if (com.projectsevenhavens.interaction.CastChecks.permitted(this, edge))
				edge.getWorld().spawnParticle(Particle.SPLASH, edge, 0, -x, .1, -z, .06);
		}
	}

	static void bindingChanged(Player player, int slot) {
		WaterBubble bubble = active(player);
		var effectGate482 = BloodGate.WaterBubble_bindingChanged_effect1.observe(bubble != null);
		if (effectGate482.probe == 2) effectGate482 = effectGate482.observe(bubble.preparedSlot == slot);
		if (effectGate482.accept()) bubble.remove();
	}

	public void setFields() {
		this.clickDuration = ConfigManager.defaultConfig.get().getLong("Abilities.Water.WaterBubble.ClickDuration");
		double[] settings = new double[2];
		BloodRules.finalnetting_pocket(ConfigManager.defaultConfig.get().getDouble("Abilities.Water.WaterBubble.Radius"),
				ConfigManager.defaultConfig.get().getDouble("Abilities.Water.WaterBubble.Speed"), settings);
		this.maxRadius = settings[0];
		this.speed = settings[1];
		this.requireAir = ConfigManager.defaultConfig.get().getBoolean("Abilities.Water.WaterBubble.MustStartAboveWater");
	}

	@Override
	public String getName() {
		return "WaterBubble";
	}

	@Override
	public void progress() {
		var decision1214 = BloodGate.WaterBubble_progress_decision1.observe(player.isOnline());
		if (decision1214.probe == 2) decision1214 = decision1214.observe(player.isDead());
		if (decision1214.probe == 3) decision1214 = decision1214.observe(location.getWorld() == player.getWorld());
		boolean valid = decision1214.accept();
		var decision1215 = BloodGate.WaterBubble_progress_decision2.observe(valid);
		if (decision1215.probe == 2) decision1215 = decision1215.observe(detached);
		if (decision1215.probe == 3) decision1215 = decision1215.observe(getName().equalsIgnoreCase(bPlayer.getAbilities().get(preparedSlot)));
		boolean bound = decision1215.accept();
		var decision1216 = BloodGate.WaterBubble_progress_decision3.observe(BloodRules.spout_pocket_ready(valid, detached, bound, committed, getRunningTicks()));
		if (decision1216.probe == 2) decision1216 = decision1216.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
		if (decision1216.probe == 3) decision1216 = decision1216.observe(isRemoved());
		if (decision1216.accept()) {
			remove();
			return;
		}
		int phase = pocketStep(false);
		if (phase == BloodRules.SPOUT_OP_CANCEL) { remove(); return; }
		if (nextRadius[2] != 0) {
			detached = true;
			removing = true;
			if (isRemoved()) return;
		}
		radius = nextRadius[0];
		if (phase == BloodRules.SPOUT_OP_FINISH) { remove(); return; }
		if (!detached) location = player.getLocation();
		final Location center = location;
		double squared = nextRadius[1];
		this.waterOrigins.entrySet().removeIf(entry -> {
			final Block block = entry.getKey();
			final TempBlock displacement = entry.getValue();
			var gate2558 = BloodGate.WaterBubble_progress_gate1.observe(ownsDisplacement(block, displacement));
			if (gate2558.probe == 2) gate2558 = gate2558.observe(displacement.forgetIfExternallyChanged());
			if (gate2558.accept()) return true;
			var gate2559 = BloodGate.WaterBubble_progress_gate2.observe(block.getLocation().add(.5, .5, .5).distanceSquared(center) <= squared);
			if (gate2559.probe == 2) gate2559 = gate2559.observe(com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, block.getLocation()));
			if (gate2559.accept()) return false;
			displacement.revertBlock();
			return true;
		});
		int capacity = BloodRules.spout_pocket_resume(detached, waterOrigins.isEmpty(), getRunningTicks(), radius);
		if (capacity <= 0) {
			if (capacity == -1) remove();
			else if (capacity == -2) ripple();
			return;
		}
		var world = center.getWorld();
		if (spans.length < capacity) spans = new int[capacity];
		int count = BloodRules.sea_pocket_spans(center.getX(), center.getY(), center.getZ(),
				center.getBlockX(), center.getBlockY(), center.getBlockZ(), radius, world.getMinHeight(), world.getMaxHeight(), spans);
		for (int i = 0; i < count; i += 4) {
			int x = spans[i], z = spans[i + 1];
			if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
			int bottom = spans[i + 2], top = spans[i + 3];
			for (int height = bottom; height <= top; height++) {
					var gate2560 = BloodGate.WaterBubble_progress_gate3.observe(isRemoved());
					if (gate2560.probe == 2) gate2560 = gate2560.observe(world != player.getWorld());
					if (gate2560.accept()) return;
					Block block = world.getBlockAt(x, height, z);
					var gate2561 = BloodGate.WaterBubble_progress_gate4.observe(waterOrigins.containsKey(block));
					if (gate2561.probe == 2) gate2561 = gate2561.observe(isWater(block));
					if (gate2561.probe == 3) gate2561 = gate2561.observe(TempBlock.isTempBlock(block));
					if (gate2561.probe == 4) gate2561 = gate2561.observe(block.getState() instanceof org.bukkit.block.TileState);
					if (gate2561.probe == 5) gate2561 = gate2561.observe(com.projectsevenhavens.region.RegionProtection.isRegionProtected(this, block.getLocation()));
					if (gate2561.accept()) continue;
					var data = block.getBlockData();
                    if (data instanceof Waterlogged wet && wet.isWaterlogged()) {
                        wet.setWaterlogged(false);
                    } else if (isWater(block.getType())) {
                        data = Material.AIR.createBlockData();
                    } else {
                        continue;
                    }
					if (!committed) {
						boolean paid = com.projectsevenhavens.ability.util.Stamina.spend(this, false);
						int outcome = BloodRules.spout_commit(paid, paid && !isRemoved() && center.getWorld() == player.getWorld(), true);
						if (outcome == BloodRules.SPOUT_OP_CANCEL) { remove(); return; }
						if (outcome == 0) return;
						committed = true;
					}
                    final TempBlock displacement = new TempBlock(block, data, this).setBendableSource(false);
					var gate2562 = BloodGate.WaterBubble_progress_gate5.observe(isRemoved());
					if (gate2562.probe == 2) gate2562 = gate2562.observe(center.getWorld() != player.getWorld());
					if (gate2562.accept()) {
						com.projectsevenhavens.waterbending.util.WaterSourceVolume.releaseLayer(displacement);
						return;
					}
					var gate2563 = BloodGate.WaterBubble_progress_gate6.observe(ownsDisplacement(block, displacement));
					if (gate2563.probe == 2) gate2563 = gate2563.observe(displacement.forgetIfExternallyChanged());
					if (gate2563.accept()) {
                        waterOrigins.put(block, displacement);
                    }
			}
		}
	}

	@Override
	public Location getLocation() {
		return location == null ? null : location.clone();
	}

	@Override
	public long getCooldown() {
		return com.projectsevenhavens.util.BloodCatalog.WaterBubble.getCooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterBubble.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.WaterBubble.isHarmlessAbility;
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();

		this.waterOrigins.forEach((block, displacement) -> {
			var gate2564 = BloodGate.WaterBubble_remove_gate1.observe(ownsDisplacement(block, displacement));
			if (gate2564.probe == 2) gate2564 = gate2564.observe(displacement.forgetIfExternallyChanged());
			if (gate2564.accept()) {
				displacement.revertBlock();
			}
		});
		this.waterOrigins.clear();
	}

    @Override
    public boolean consumesSustainedStamina() {
        var policy = BloodGate.WaterBubble_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> committed;
                case 2 -> removing;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

	private static boolean ownsDisplacement(final Block block, final TempBlock displacement) {
		final var leases = TempBlock.getAll(block);
		var decision1217 = BloodGate.WaterBubble_ownsDisplacement_decision1.observe(displacement.isReverted());
		if (decision1217.probe == 2) decision1217 = decision1217.observe(leases != null);
		if (decision1217.probe == 3) decision1217 = decision1217.observe(leases.contains(displacement));
		return decision1217.accept();
	}

	/**
	 * Returns whether a current WaterBubble displacement is still exposed in the world.
	 *
	 * @param block The block being tested
	 * @return True if it's in use
	 */
	public static boolean isAir(final Block block) {
		if (block == null) return false;
		for (final WaterBubble bubble : CoreAbility.getAbilities(WaterBubble.class)) {
			final TempBlock displacement = bubble.waterOrigins.get(block);
			var liveBranch819 = BloodGate.WaterBubble_isAir_branch1.observe(displacement != null);
			if (liveBranch819.probe == 2) liveBranch819 = liveBranch819.observe(displacement.isExposed());
			if (liveBranch819.accept()) {
				return true;
			}
		}
		return false;
	}

}
