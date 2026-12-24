package com.projectsevenhavens.earthbending.metal;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.MetalAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.earthbending.OrePull;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

public class Extraction extends MetalAbility {

	private static ExtractionJournal journal;

	public static void initializeRecovery() {
		try {
			journal = new ExtractionJournal(ProjectSevenHavens.plugin);
		} catch (java.io.IOException failure) {
			journal = null;
			ProjectSevenHavens.plugin.getLogger().severe("Extraction disabled until its journal can be read: " + failure.getMessage());
		}
	}

	/** Reattach the existing journal after a bending reload removes plugin tasks and listeners. */
	public static void restartRecovery() {
		if (journal != null) journal.restartRecovery();
	}

	/** Query the inventory fence without loading chunks or attempting recovery. */
	public static boolean hasPending(java.util.UUID player) {
		return journal != null && journal.hasPending(player);
	}

	public static java.util.List<String> recovery(org.bukkit.command.CommandSender sender, java.util.List<String> args)
			throws java.io.IOException {
		if (journal == null) throw new java.io.IOException("The Extraction journal is unavailable.");
		return journal.review(sender, args);
	}

	public static boolean isSourceFenced(Location location) {
		return journal != null && journal.hasSources() && location != null
				&& location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)
				&& journal.fenced(location.getBlock());
	}

	@Attribute("DoubleChance")
	private double doubleChance;
	@Attribute("TripleChance")
	private double tripleChance;
	@Attribute(Attribute.SELECT_RANGE)
	private int selectRange;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	private int ironGolemDrops;
	private double ironGolemDamage;
	private Block originBlock;
	private org.bukkit.block.data.BlockData oreData;
	private IronGolem donor;
	private EffectTravel.Flight returning;

	public Extraction(final Player player) {
		super(player);

		this.doubleChance = getConfig().getDouble("Abilities.Earth.Extraction.DoubleLootChance");
		this.tripleChance = getConfig().getDouble("Abilities.Earth.Extraction.TripleLootChance");
		this.cooldown = getConfig().getLong("Abilities.Earth.Extraction.Cooldown");
		this.selectRange = getConfig().getInt("Abilities.Earth.Extraction.SelectRange");
		this.ironGolemDrops = getConfig().getInt("Abilities.Earth.Extraction.IronGolem.Drops");
		this.ironGolemDamage = getConfig().getDouble("Abilities.Earth.Extraction.IronGolem.Damage");

		if (this.bPlayer == null || !this.bPlayer.canBend(this) || hasAbility(player, Extraction.class)) {
			return;
		}

		if (journal == null || !journal.ready(player)) return;
		Location eye = GeneralMethods.getBendingEye(player);
		double range = loadedAimRange(eye, Math.clamp(selectRange, 1, 24));
		if (range <= 0) return;
		donor = aimedGolem(eye, range);
		Location start;
		if (donor != null) {
			start = donor.getBoundingBox().getCenter().toLocation(player.getWorld());
		} else {
			originBlock = com.projectsevenhavens.util.BlockSource.aimed(player, range);
			if (!canExtractOre(originBlock, eye, range)) return;
			oreData = originBlock.getBlockData();
			switch (oreData.getMaterial()) {
				case IRON_ORE, DEEPSLATE_IRON_ORE, GOLD_ORE, DEEPSLATE_GOLD_ORE, NETHER_QUARTZ_ORE,
						NETHER_GOLD_ORE, GILDED_BLACKSTONE, COPPER_ORE, DEEPSLATE_COPPER_ORE -> { }
				default -> { return; }
			}
			start = com.projectsevenhavens.interaction.SourceExit.toward(this, originBlock, eye, 0);
			if (start == null) return;
		}
		returning = new EffectTravel.Flight(start, .9);
		start(false);
		if (originBlock != null && isStarted() && !isRemoved())
			com.projectsevenhavens.util.BlockSource.reserveMiningClick(player, originBlock);
	}

	/** OrePull shares the same crash-safe debit and inventory fence as Extraction. */
	public static boolean pullOre(OrePull cast, PermanentTerrain.Cell edit,
			ItemStack reward, java.util.function.BooleanSupplier valid) {
		Player player = cast.getPlayer();
		if (journal == null || !journal.ready(player) || !journal.available(edit.block())
				|| planReward(player, reward) == null) return false;
		return PermanentTerrain.authorizeOre(cast, edit, valid, () -> {
			// A protection listener may have filled the last free slot.
			ItemStack[] contents = planReward(player, reward);
			return contents != null && journal.ore(player, edit.block(), edit.after().getMaterial(), contents,
					() -> Stamina.spend(cast, false));
		});
	}

	private ItemStack[] planReward(ItemStack reward) {
		return planReward(player, reward);
	}

	private static ItemStack[] planReward(Player player, ItemStack reward) {
        var inventory = player.getInventory();
        ItemStack[] contents = inventory.getStorageContents();
        int remaining = reward.getAmount();
        int max = Math.min(inventory.getMaxStackSize(), reward.getMaxStackSize());
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack slot = contents[i];
            if (slot == null || !slot.isSimilar(reward)) continue;
            int add = Math.min(remaining, Math.max(0, max - slot.getAmount()));
            if (add == 0) continue;
            contents[i] = slot.clone();
            contents[i].setAmount(slot.getAmount() + add);
            remaining -= add;
        }
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            if (contents[i] != null && !contents[i].getType().isAir()) continue;
            int add = Math.min(remaining, max);
            contents[i] = reward.clone();
            contents[i].setAmount(add);
            remaining -= add;
        }
        return remaining == 0 ? contents : null;
    }

    private int getAmount() {
		return getAmount(1);
	}

	private int getAmount(int max) {
		final ThreadLocalRandom rand = ThreadLocalRandom.current();
		int chanceMultiplier = rand.nextDouble() * 100 <= Math.clamp(this.tripleChance, 0, 100) ? 2 : (rand.nextDouble() * 100 <= Math.clamp(this.doubleChance, 0, 100) ? 1 : 0);
		int min = chanceMultiplier * max + 1;
		return rand.nextInt(max) + min;
	}

	@Override
	public String getName() {
		return "Extraction";
	}

	@Override
	public void progress() {
		if (!player.isOnline() || player.isDead() || getRunningTicks() > 60 || !bPlayer.canBend(this)) { remove(); return; }
		Location eye = GeneralMethods.getBendingEye(player);
		if (!returning.deliver(this, eye, org.bukkit.Particle.CRIT)) return;
		try {
			extract();
		} finally {
			remove();
		}
	}

	private void extract() {
		if (journal == null || !player.isOnline() || player.isDead() || !bPlayer.canBend(this) || !journal.ready(player)) return;
		Material type;
		ItemStack item;

		final Location eye = GeneralMethods.getBendingEye(player);
		final double range = Math.clamp(selectRange, 1, 24);
		final double loadedRange = loadedAimRange(eye, range);
		if (loadedRange <= 0) return;
		var golem = donor;
		if (golem != null) {
			if (!eligibleGolem(golem, eye, loadedRange)) return;
			double damage = Math.clamp(ironGolemDamage, 0, 1_000_000);
			if (!Double.isFinite(damage) || damage <= 0) return;
			ItemStack reward = new ItemStack(Material.IRON_NUGGET, Math.clamp(ironGolemDrops, 1, 64));
			ItemStack[] rewardSlots = planReward(reward);
			if (rewardSlots == null || !journal.golem(player, golem, rewardSlots,
					() -> !isRemoved() && player.isOnline() && !player.isDead() && bPlayer.canBend(this)
							&& eligibleGolem(golem, GeneralMethods.getBendingEye(player), range) && Stamina.spend(this, false),
					() -> DamageHandler.damageEntityConfirmed(golem, damage, this))) return;
			golem.getWorld().playSound(golem.getLocation(), org.bukkit.Sound.ENTITY_IRON_GOLEM_HURT, 1, 1);
			bPlayer.addCooldown(this);
			return;
		}
		final Block selected = com.projectsevenhavens.util.BlockSource.aimed(player, loadedRange);
		if (!originBlock.equals(selected) || !canExtractOre(selected, eye, range) || !oreData.equals(selected.getBlockData())) return;
		final var original = selected.getBlockData();
		switch (original.getMaterial()) {
		case IRON_ORE:
			type = Material.STONE;
			item = new ItemStack(Material.RAW_IRON, this.getAmount(2));
			break;
		case DEEPSLATE_IRON_ORE:
			type = Material.DEEPSLATE;
			item = new ItemStack(Material.RAW_IRON, this.getAmount(2));
			break;
		case GOLD_ORE:
			type = Material.STONE;
			item = new ItemStack(Material.RAW_GOLD, this.getAmount(2));
			break;
		case DEEPSLATE_GOLD_ORE:
			type = Material.DEEPSLATE;
			item = new ItemStack(Material.RAW_GOLD, this.getAmount(2));
			break;
		case NETHER_QUARTZ_ORE:
			type = Material.NETHERRACK;
			item = new ItemStack(Material.QUARTZ, this.getAmount());
			break;
		case NETHER_GOLD_ORE:
			type = Material.NETHERRACK;
			item = new ItemStack(Material.GOLD_NUGGET, this.getAmount(6));
			break;
		case GILDED_BLACKSTONE:
			type = Material.BLACKSTONE;
			item = new ItemStack(Material.GOLD_NUGGET, this.getAmount(5));
			break;
		case COPPER_ORE:
			type = Material.STONE;
			item = new ItemStack(Material.RAW_COPPER, this.getAmount(2));
			break;
		case DEEPSLATE_COPPER_ORE:
			type = Material.DEEPSLATE;
			item = new ItemStack(Material.RAW_COPPER, this.getAmount(2));
			break;
		default:
			return;
		}

		if (planReward(item) == null) return;
		var permission = new org.bukkit.event.block.BlockBreakEvent(selected, player);
		permission.setDropItems(false);
		permission.setExpToDrop(0);
		org.bukkit.Bukkit.getPluginManager().callEvent(permission);
		ItemStack[] contents = planReward(item);
		if (permission.isCancelled() || isRemoved() || !player.isOnline() || player.isDead() || !bPlayer.canBend(this)
				|| selected.getWorld() != eye.getWorld() || !canExtractOre(selected, player.getEyeLocation(), range)
				|| !selected.equals(com.projectsevenhavens.util.BlockSource.aimed(player, range))
				|| !selected.getBlockData().equals(original) || contents == null
				|| !journal.ore(player, selected, type, contents, () -> Stamina.spend(this, false))) return;

		selected.getWorld().playSound(selected.getLocation(), org.bukkit.Sound.ENTITY_IRON_GOLEM_HURT, 1, 1);
		this.bPlayer.addCooldown(this);
	}

	private IronGolem aimedGolem(Location eye, double range) {
		IronGolem closest = null;
		double nearest = Double.POSITIVE_INFINITY;
		for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range)) {
			if (!(entity instanceof IronGolem golem) || !eligibleGolem(golem, eye, range)) continue;
			double distance = golem.getBoundingBox().getCenter().distanceSquared(eye.toVector());
			if (distance < nearest) {
				closest = golem;
				nearest = distance;
			}
		}
		return closest;
	}

	private boolean eligibleGolem(IronGolem golem, Location eye, double range) {
		if (golem.getWorld() != eye.getWorld() || !golem.isValid() || golem.isDead() || golem.isInvulnerable()
				|| golem.hasMetadata("BendingImmunity") || BendingBoardManager.isTeammate(player, golem)) return false;
		Location center = golem.getBoundingBox().getCenter().toLocation(eye.getWorld());
		var delta = center.toVector().subtract(eye.toVector());
		double along = delta.dot(eye.getDirection());
		double distance = delta.length();
		double radius = golem.getWidth() / 2 + .2;
		if (along <= 0 || distance > range || delta.lengthSquared() - along * along > radius * radius
				|| RegionProtection.isRegionProtected(this, center)) return false;
		Location sight = eye.clone().setDirection(delta);
		return loadedAimRange(sight, distance) >= distance && eye.getWorld().rayTraceBlocks(eye, delta, distance,
				org.bukkit.FluidCollisionMode.NEVER, true) == null;
	}

	private boolean canExtractOre(final Block source, final Location eye, final double range) {
		if (source == null || source.getWorld() != eye.getWorld()) return false;
		final var world = source.getWorld();
		return world == player.getWorld() && source.getY() >= world.getMinHeight() && source.getY() < world.getMaxHeight()
				&& world.isChunkLoaded(source.getX() >> 4, source.getZ() >> 4)
				&& source.getLocation().add(.5, .5, .5).distanceSquared(eye) <= range * range
				&& journal.available(source) && !TempBlock.isTempBlock(source) && !getMovedEarth().containsKey(source)
				&& !RegionProtection.isRegionProtected(this, source.getLocation());
	}

	private static double loadedAimRange(final Location eye, final double range) {
		final var world = eye.getWorld();
		final var direction = eye.getDirection();
		final int steps = Math.max(1, (int) Math.ceil(range / .2));
		final double margin = .2;
		Location previous = eye;
		for (int step = 1; step <= steps; step++) {
			final Location next = eye.clone().add(direction.clone().multiply(range * step / steps));
			final double safe = range * (step - 1) / steps;
			if (Math.min(previous.getY(), next.getY()) - margin < world.getMinHeight()
					|| Math.max(previous.getY(), next.getY()) + margin >= world.getMaxHeight()) return safe;
			final int minX = Location.locToBlock(Math.min(previous.getX(), next.getX()) - margin) >> 4;
			final int maxX = Location.locToBlock(Math.max(previous.getX(), next.getX()) + margin) >> 4;
			final int minZ = Location.locToBlock(Math.min(previous.getZ(), next.getZ()) - margin) >> 4;
			final int maxZ = Location.locToBlock(Math.max(previous.getZ(), next.getZ()) + margin) >> 4;
			for (int x = minX; x <= maxX; x++) {
				for (int z = minZ; z <= maxZ; z++) if (!world.isChunkLoaded(x, z)) return safe;
			}
			previous = next;
		}
		return range;
	}

	@Override
	public Location getLocation() {
		if (returning != null && !returning.arrived()) return returning.head();
		if (originBlock != null) {
			return this.originBlock.getLocation();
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

	public double getDoubleChance() {
		return this.doubleChance;
	}

	public void setDoubleChance(final int doubleChance) {
		this.doubleChance = doubleChance;
	}

	public double getTripleChance() {
		return this.tripleChance;
	}

	public void setTripleChance(final int tripleChance) {
		this.tripleChance = tripleChance;
	}

	public int getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final int selectRange) {
		this.selectRange = selectRange;
	}

	public Block getOriginBlock() {
		return this.originBlock;
	}

	public void setOriginBlock(final Block originBlock) {
		this.originBlock = originBlock;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

}
