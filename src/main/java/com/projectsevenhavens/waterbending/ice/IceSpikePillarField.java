package com.projectsevenhavens.waterbending.ice;

import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.projectsevenhavens.attribute.markers.DayNightFactor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import com.projectsevenhavens.ability.util.Stamina;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ElementalAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.TempBlock;

public class IceSpikePillarField extends IceAbility {

	@Attribute(Attribute.DAMAGE) @DayNightFactor
	private double damage;
	@Attribute(Attribute.RADIUS) @DayNightFactor
	private double radius;
	@Attribute("NumberOfSpikes")
	private int numberOfSpikes;
	@Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
	private long cooldown;
	@Attribute(Attribute.KNOCKUP) @DayNightFactor
	private double knockup;

	private static final java.util.Set<java.util.UUID> OPENING = new java.util.HashSet<>();
	private final World castWorld;
	private boolean selecting;
	private boolean paid;
	private boolean failed;

	public IceSpikePillarField(final Player player) {
		super(player);

		this.castWorld = player == null ? null : player.getWorld();
		if (this.bPlayer == null || this.bPlayer.isOnCooldown("IceSpikePillarField")
				|| hasAbility(player, IceSpikePillarField.class) || OPENING.contains(player.getUniqueId())) {
			return;
		}

		this.damage = getConfig().getDouble("Abilities.Water.IceSpike.Field.Damage");
		this.radius = getConfig().getDouble("Abilities.Water.IceSpike.Field.Radius");
		this.cooldown = getConfig().getLong("Abilities.Water.IceSpike.Field.Cooldown");
		this.knockup = getConfig().getDouble("Abilities.Water.IceSpike.Field.Knockup");

		this.numberOfSpikes = (int) (((this.radius) * (this.radius)) / 4);

		if (!OPENING.add(player.getUniqueId())) return;
		try {
			if (bPlayer.canBend(this)) this.start(false);
		} finally {
			OPENING.remove(player.getUniqueId());
		}
		if (!this.isStarted() || this.isRemoved()) return;
		this.numberOfSpikes = (int) (this.radius * this.radius / 4);
	}

	@Override
	public String getName() {
		return "IceSpike";
	}

	@Override
	public boolean consumesSustainedStamina() { return false; }

	private boolean valid() {
		return !failed && isStarted() && !isRemoved() && player.isOnline() && !player.isDead()
				&& player.getWorld() == castWorld && !bPlayer.isOnCooldown("IceSpikePillarField")
				&& bPlayer.canBend(this) && !isRemoved();
	}

	/** The first accepted, fully validated child pays for this entire field. */
	boolean commitPillar(IceSpikePillar pillar) {
		if (!selecting || !valid() || pillar.isRemoved() || !pillar.isStarted() || pillar.getPlayer() != player) return false;
		if (paid) return true;
		paid = Stamina.spend(this, false);
		failed = !paid;
		return paid && !isRemoved();
	}

	@Override
	public void progress() {
		if (selecting) return;
		selecting = true;
		try {
			if (!valid() || !Double.isFinite(radius) || radius < 1 || numberOfSpikes <= 0) return;
			placeField();
		} finally {
			try {
				if (paid) bPlayer.addCooldown("IceSpikePillarField", cooldown);
			} finally {
				remove();
			}
		}
	}

	private static long column(int x, int z) {
		return ((long) x << 32) ^ (z & 0xffffffffL);
	}

	private void placeField() {
		final Location center = player.getLocation();
		final int extent = (int) Math.min(radius - 1, 63);
		final Map<Long, Block> ice = new LinkedHashMap<>();
		for (int x = center.getBlockX() - extent; x <= center.getBlockX() + extent; x++) {
			for (int z = center.getBlockZ() - extent; z <= center.getBlockZ() + extent; z++) {
				if (!castWorld.isChunkLoaded(x >> 4, z >> 4)) continue;
				for (int y = -1; y <= 1; y++) {
					int level = center.getBlockY() + y;
					if (level < castWorld.getMinHeight() || level + 1 >= castWorld.getMaxHeight()) continue;
					Block base = castWorld.getBlockAt(x, level, z);
					if (!WaterAbility.isIcebendable(player, base.getType(), false)
							|| !ElementalAbility.isAir(base.getRelative(BlockFace.UP).getType())
							|| center.clone().add(0, y, 0).distanceSquared(base.getLocation()) <= 2.25) continue;
					TempBlock layer = TempBlock.get(base);
					if (layer != null && (!layer.isExposed() || !(layer.isBendableSource() || WaterAbility.isBendableWaterTempBlock(layer)))) continue;
					ice.put(column(x, z), base);
					break;
				}
			}
		}
		if (ice.isEmpty()) return;
		// Prefer a column under a living target, then try the rest once each in random order.
		final List<Block> candidates = new ArrayList<>();
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, center, Math.min(radius, 64))) {
			if (!(entity instanceof LivingEntity) || entity == player) continue;
			var at = entity.getLocation();
			Block base = ice.remove(column(at.getBlockX(), at.getBlockZ()));
			if (base != null) candidates.add(base);
		}
		final List<Block> other = new ArrayList<>(ice.values());
		Collections.shuffle(other);
		candidates.addAll(other);
		int placed = 0;
		for (Block candidate : candidates) {
			if (placed >= numberOfSpikes || !valid() || getAbilities(IceSpikePillar.class).size() >= 128) break;
			var pillar = new IceSpikePillar(this, candidate.getLocation(), damage, knockup, cooldown);
			if (pillar.isStarted() && !pillar.isRemoved()) placed++;
		}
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

	public double getDamage() {
		return this.damage;
	}

	public void setDamage(final double damage) {
		this.damage = damage;
	}

	public double getRadius() {
		return this.radius;
	}

	public void setRadius(final double radius) {
		this.radius = radius;
	}

	public int getNumberOfSpikes() {
		return this.numberOfSpikes;
	}

	public void setNumberOfSpikes(final int numberOfSpikes) {
		this.numberOfSpikes = numberOfSpikes;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
