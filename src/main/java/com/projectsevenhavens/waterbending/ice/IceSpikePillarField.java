package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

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
import com.projectsevenhavens.interaction.SurfaceMark;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume.Selection;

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

	private static final Set<UUID> OPENING = new HashSet<>();
	private final World castWorld;
	private final Location center;
	private final Location eye;
	// A body spanning adjacent pillars can take only one confirmed hit from this field.
	final Set<UUID> damaged = new HashSet<>();
	private boolean selecting;
	private boolean paid;
	private boolean failed;

	public IceSpikePillarField(final Player player) {
		super(player);

		this.center = player == null ? null : player.getLocation();
		this.castWorld = center == null ? null : center.getWorld();
		this.eye = center == null ? null : center.clone().add(0, player.getEyeHeight(), 0);
		var gate2860 = BloodGate.IceSpikePillarField_IceSpikePillarField_gate1.observe(this.bPlayer == null);
		if (gate2860.probe == 2) gate2860 = gate2860.observe(this.bPlayer.isOnCooldown("IceSpikePillarField"));
		if (gate2860.probe == 3) gate2860 = gate2860.observe(hasAbility(player, IceSpikePillarField.class));
		if (gate2860.probe == 4) gate2860 = gate2860.observe(OPENING.contains(player.getUniqueId()));
		if (gate2860.accept()) {
			return;
		}

		this.damage = getConfig().getDouble("Abilities.Water.IceSpike.Field.Damage");
		this.radius = getConfig().getDouble("Abilities.Water.IceSpike.Field.Radius");
		this.cooldown = getConfig().getLong("Abilities.Water.IceSpike.Field.Cooldown");
		this.knockup = getConfig().getDouble("Abilities.Water.IceSpike.Field.Knockup");

		this.numberOfSpikes = BloodRules.sleet_capacity(radius);

		if (!OPENING.add(player.getUniqueId())) return;
		try {
			if (bPlayer.canBend(this)) this.start(false);
		} finally {
			OPENING.remove(player.getUniqueId());
		}
		var gate2861 = BloodGate.IceSpikePillarField_IceSpikePillarField_gate2.observe(this.isStarted());
		if (gate2861.probe == 2) gate2861 = gate2861.observe(this.isRemoved());
		if (gate2861.accept()) return;
		this.numberOfSpikes = BloodRules.sleet_capacity(radius);
	}

	@Override
	public String getName() {
		return "IceSpike";
	}

	@Override
	public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.IceSpikePillarField.consumesSustainedStamina; }

	private boolean valid() {
		var policy = BloodGate.IceSpikePillarField_valid;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> failed;
		        case 2 -> isStarted();
		        case 3 -> isRemoved();
		        case 4 -> player.isOnline();
		        case 5 -> player.isDead();
		        case 6 -> player.getWorld() == castWorld;
		        case 7 -> bPlayer.isOnCooldown("IceSpikePillarField");
		        case 8 -> bPlayer.canBend(this);
		        case 9 -> isRemoved();
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/** Each pillar draws its own base. Only the first accepted child pays the field's stamina. */
	boolean commitPillar(IceSpikePillar pillar, Selection selected) {
		var decision1361 = BloodGate.IceSpikePillarField_commitPillar_decision1.observe(selecting);
		if (decision1361.probe == 2) decision1361 = decision1361.observe(valid());
		if (decision1361.probe == 3) decision1361 = decision1361.observe(pillar.isRemoved());
		if (decision1361.probe == 4) decision1361 = decision1361.observe(pillar.isStarted());
		if (decision1361.probe == 5) decision1361 = decision1361.observe(pillar.getPlayer() == player);
		if (decision1361.probe == 6) decision1361 = decision1361.observe(selected.matches(pillar.getBlock()));
		boolean accepted = decision1361.accept();
		int lease = BloodRules.sleet_lease(false, paid, accepted);
		if (lease != 1) return lease == 2;
		paid = Stamina.spend(this, false);
		failed = !paid;
		var decision1362 = BloodGate.IceSpikePillarField_commitPillar_decision2.observe(paid);
		if (decision1362.probe == 2) decision1362 = decision1362.observe(isRemoved());
		return decision1362.accept();
	}

	@Override
	public void progress() {
		if (selecting) return;
		selecting = true;
		try {
			if (!valid()) return;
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
		int[] levels = new int[5];
		int extent = BloodRules.sleet_field(radius, numberOfSpikes, center.getBlockY(), castWorld.getMinHeight(),
				castWorld.getMaxHeight(), levels);
		if (extent == 0) return;
		final Map<Long, Block> ice = new LinkedHashMap<>();
		int[] columns = new int[levels[4]];
		int end = BloodRules.frost_field(center.getX(), center.getZ(), center.getBlockX(), center.getBlockZ(),
				extent, radius, columns);
		for (int i = 0; i < end; i += 2) {
			int x = columns[i], z = columns[i + 1];
			if (!castWorld.isChunkLoaded(x >> 4, z >> 4)) continue;
			for (int j = 0; j < levels[3]; j++) {
				int level = levels[j];
				Block base = castWorld.getBlockAt(x, level, z);
				var gate2862 = BloodGate.IceSpikePillarField_placeField_gate1.observe(WaterAbility.isIcebendable(player, base.getType(), false));
				if (gate2862.probe == 2) gate2862 = gate2862.observe(ElementalAbility.isAir(base.getRelative(BlockFace.UP).getType()));
				if (gate2862.accept()) continue;
				if (!WaterAbility.isSource(player, base)) continue;
				ice.put(column(x, z), base);
				break;
			}
		}
		if (ice.isEmpty()) return;
		// Claim a column only for an eligible body standing on it. Forget the target after selection.
		final Map<Long, Block> standing = new LinkedHashMap<>();
		for (Entity entity : GeneralMethods.getEntitiesAroundPoint(this, center, Math.min(radius + .5, 64))) {
			if (!(entity instanceof LivingEntity target)) continue;
			Location feet = target.getLocation();
			long key = column(feet.getBlockX(), feet.getBlockZ());
			Block base = ice.get(key);
			var gate2863 = BloodGate.IceSpikePillarField_placeField_gate2.observe(base == null);
			if (gate2863.probe == 2) gate2863 = gate2863.observe(!castWorld.isChunkLoaded(base.getX() >> 4, base.getZ() >> 4));
			if (gate2863.probe == 3) gate2863 = gate2863.observe(Math.abs(feet.getY() - GeneralMethods.collisionTop(base, feet)) > .05);
			if (gate2863.probe == 4) gate2863 = gate2863.observe(target.isInvulnerable());
			if (gate2863.probe == 5) gate2863 = gate2863.observe(IceSpikePillar.canAimAt(this, target));
			if (gate2863.probe == 6) gate2863 = gate2863.observe(SurfaceMark.clear(this, eye, target.getBoundingBox().getCenter().toLocation(castWorld)));
			if (gate2863.accept()) continue;
			standing.put(key, ice.remove(key));
		}
		// Use the original x/z order for distance ties, independent of server entity enumeration.
		final List<Block> candidates = new ArrayList<>();
		if (!standing.isEmpty()) {
			List<Block> occupied = new ArrayList<>(standing.size());
			double[] coordinates = new double[standing.size() * 3];
			int[] order = new int[standing.size() * 2];
			int p = 0;
			for (int i = 0; i < end; i += 2) {
				Block base = standing.get(column(columns[i], columns[i + 1]));
				if (base == null) continue;
				occupied.add(base);
				coordinates[p++] = base.getX();
				coordinates[p++] = 0;
				coordinates[p++] = base.getZ();
			}
			int count = BloodRules.winter_order(center.getX(), .5, center.getZ(), occupied.size(), coordinates, order);
			for (int i = 0; i < count; i++) candidates.add(occupied.get(order[i]));
		}
		final List<Block> other = new ArrayList<>(ice.values());
		Collections.shuffle(other);
		candidates.addAll(other);
		int placed = 0;
		for (Block candidate : candidates) {
			var decision1363 = BloodGate.IceSpikePillarField_placeField_decision1.observe(placed >= numberOfSpikes);
			if (decision1363.probe == 2) decision1363 = decision1363.observe(valid());
			if (decision1363.probe == 3) decision1363 = decision1363.observe(BloodTuning.Quota_IceSpikePillarCasts.admit(getAbilities(IceSpikePillar.class).size()));
			if (decision1363.accept()) break;
			if (!SurfaceMark.clear(this, eye, candidate.getLocation().add(.5, 1.05, .5))) continue;
			var pillar = new IceSpikePillar(this, candidate.getLocation(), damage, knockup, cooldown);
			var liveBranch735 = BloodGate.IceSpikePillarField_placeField_branch1.observe(pillar.isStarted());
			if (liveBranch735.probe == 2) liveBranch735 = liveBranch735.observe(pillar.isRemoved());
			if (liveBranch735.accept()) placed++;
		}
	}

	@Override
	public Location getLocation() {
		return center == null ? null : center.clone();
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceSpikePillarField.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.IceSpikePillarField.isHarmlessAbility;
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
