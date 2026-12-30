package com.projectsevenhavens.earthbending.metal;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
	private static final java.util.List<Material> DEPOSITS = java.util.List.of(
			Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE, Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
			Material.NETHER_QUARTZ_ORE, Material.NETHER_GOLD_ORE, Material.GILDED_BLACKSTONE,
			Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE);
	private static final Material[] SUBSTRATES = {Material.STONE, Material.DEEPSLATE, Material.NETHERRACK, Material.BLACKSTONE};
	private static final Material[] DROPS = {Material.RAW_IRON, Material.RAW_GOLD, Material.QUARTZ, Material.GOLD_NUGGET, Material.RAW_COPPER};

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
		var policy = BloodGate.Extraction_hasPending;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> journal != null;
		        case 2 -> journal.hasPending(player);
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	public static java.util.List<String> recovery(org.bukkit.command.CommandSender sender, java.util.List<String> args)
			throws java.io.IOException {
		if (journal == null) throw new java.io.IOException("The Extraction journal is unavailable.");
		return journal.review(sender, args);
	}

	public static boolean isSourceFenced(Location location) {
		var policy = BloodGate.Extraction_isSourceFenced;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> journal != null;
		        case 2 -> journal.hasSources();
		        case 3 -> location != null;
		        case 4 -> location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
		        case 5 -> journal.fenced(location.getBlock());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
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

		var gate1085 = BloodGate.Extraction_Extraction_gate1.observe(this.bPlayer == null);
		if (gate1085.probe == 2) gate1085 = gate1085.observe(this.bPlayer.canBend(this));
		if (gate1085.probe == 3) gate1085 = gate1085.observe(hasAbility(player, Extraction.class));
		if (gate1085.accept()) {
			return;
		}

		var liveBranch341 = BloodGate.Extraction_open_branch1.observe(journal == null);
		if (liveBranch341.probe == 2) liveBranch341 = liveBranch341.observe(journal.ready(player));
		if (liveBranch341.accept()) return;
		Location eye = GeneralMethods.getBendingEye(player);
		double range = loadedAimRange(eye, BloodRules.ore_extract(true, false, 0, selectRange));
		if (range <= 0) return;
		donor = aimedGolem(eye, range);
		Location start;
		if (donor != null) {
			start = donor.getBoundingBox().getCenter().toLocation(player.getWorld());
		} else {
			originBlock = com.projectsevenhavens.util.BlockSource.aimed(player, range);
			if (!canExtractOre(originBlock, eye, range)) return;
			oreData = originBlock.getBlockData();
			if (!DEPOSITS.contains(oreData.getMaterial())) return;
			start = com.projectsevenhavens.interaction.SourceExit.toward(this, originBlock, eye, 0);
			if (start == null) return;
		}
		returning = new EffectTravel.Flight(start, .9);
		start(false);
		var effectGate186 = BloodGate.Extraction_Extraction_effect1.observe(originBlock != null);
		if (effectGate186.probe == 2) effectGate186 = effectGate186.observe(isStarted());
		if (effectGate186.probe == 3) effectGate186 = effectGate186.observe(isRemoved());
		if (effectGate186.accept())
			com.projectsevenhavens.util.BlockSource.reserveMiningClick(player, originBlock);
	}

	/** OrePull shares the same crash-safe debit and inventory fence as Extraction. */
	public static boolean pullOre(OrePull cast, PermanentTerrain.Cell edit,
			ItemStack reward, java.util.function.BooleanSupplier valid) {
		Player player = cast.getPlayer();
		var gate1086 = BloodGate.Extraction_pullOre_gate1.observe(journal == null);
		if (gate1086.probe == 2) gate1086 = gate1086.observe(journal.ready(player));
		if (gate1086.probe == 3) gate1086 = gate1086.observe(journal.available(edit.block()));
		if (gate1086.probe == 4) gate1086 = gate1086.observe(planReward(player, reward) == null);
		if (gate1086.accept()) return false;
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
        int inventoryMax = inventory.getMaxStackSize();
        int itemMax = reward.getMaxStackSize();
        int[] slots = new int[contents.length];
        int[] credit = new int[contents.length];
        for (int i = 0; i < contents.length; i++) {
            ItemStack slot = contents[i];
            slots[i] = slot == null || slot.getType().isAir() ? -1 : slot.isSimilar(reward) ? slot.getAmount() : -2;
        }
        if (!BloodRules.ore_reward(reward.getAmount(), inventoryMax, itemMax, slots, credit)) return null;
        for (int i = 0; i < contents.length; i++) {
            if (credit[i] == 0) continue;
            contents[i] = slots[i] == -1 ? reward.clone() : contents[i].clone();
            contents[i].setAmount(credit[i]);
        }
        return contents;
    }

    private int getAmount() {
		return getAmount(1);
	}

	private int getAmount(int max) {
		final ThreadLocalRandom rand = ThreadLocalRandom.current();
		int min = BloodRules.melt_loot(max, true, tripleChance, rand.nextDouble());
		if (min == 0) min = BloodRules.melt_loot(max, false, doubleChance, rand.nextDouble());
		return BloodRules.melt_yield(min, rand.nextInt(max));
	}

	@Override
	public String getName() {
		return "Extraction";
	}

	@Override
	public void progress() {
		var decision603 = BloodGate.Extraction_progress_decision1.observe(BloodRules.ore_extract(player.isOnline(), player.isDead(), getRunningTicks(), selectRange) == 0);
		if (decision603.probe == 2) decision603 = decision603.observe(bPlayer.canBend(this));
		if (decision603.accept()) { remove(); return; }
		Location eye = GeneralMethods.getBendingEye(player);
		if (!returning.deliver(this, eye, org.bukkit.Particle.CRIT)) return;
		try {
			extract();
		} finally {
			remove();
		}
	}

	private void extract() {
		var gate1087 = BloodGate.Extraction_extract_gate1.observe(journal == null);
		if (gate1087.probe == 2) gate1087 = gate1087.observe(player.isOnline());
		if (gate1087.probe == 3) gate1087 = gate1087.observe(player.isDead());
		if (gate1087.probe == 4) gate1087 = gate1087.observe(bPlayer.canBend(this));
		if (gate1087.probe == 5) gate1087 = gate1087.observe(journal.ready(player));
		if (gate1087.accept()) return;
		Material type;
		ItemStack item;

		final Location eye = GeneralMethods.getBendingEye(player);
		final double range = BloodRules.ore_extract(true, false, 0, selectRange);
		final double loadedRange = loadedAimRange(eye, range);
		if (loadedRange <= 0) return;
		var golem = donor;
		if (golem != null) {
			if (!eligibleGolem(golem, eye, loadedRange)) return;
			double[] hit = new double[1];
			int drops = BloodRules.melt_golem(ironGolemDamage, ironGolemDrops, hit);
			if (drops == 0) return;
			double damage = hit[0];
			ItemStack reward = new ItemStack(Material.IRON_NUGGET, drops);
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
		var gate1088 = BloodGate.Extraction_extract_gate2.observe(originBlock.equals(selected));
		if (gate1088.probe == 2) gate1088 = gate1088.observe(canExtractOre(selected, eye, range));
		if (gate1088.probe == 3) gate1088 = gate1088.observe(oreData.equals(selected.getBlockData()));
		if (gate1088.accept()) return;
		final var original = selected.getBlockData();
		int[] recipe = new int[2];
		int max = BloodRules.melt_deposit(DEPOSITS.indexOf(original.getMaterial()), recipe);
		if (max == 0) return;
		type = SUBSTRATES[recipe[0]];
		item = new ItemStack(DROPS[recipe[1]], max == 1 ? getAmount() : getAmount(max));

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
		var nearby = eye.getWorld().getNearbyEntities(eye, range, range, range);
		IronGolem[] donors = new IronGolem[nearby.size()];
		double[] distances = new double[donors.length];
		int count = 0;
		for (var entity : nearby) {
			if (!(entity instanceof IronGolem golem) || !eligibleGolem(golem, eye, range)) continue;
			distances[count] = golem.getBoundingBox().getCenter().distanceSquared(eye.toVector());
			donors[count++] = golem;
		}
		if (count == 0) return null;
		int selected = BloodRules.finalgauntlet_donor(distances, count, Double.POSITIVE_INFINITY);
		return selected < 0 ? null : donors[selected];
	}

	private boolean eligibleGolem(IronGolem golem, Location eye, double range) {
		var gate1089 = BloodGate.Extraction_eligibleGolem_gate1.observe(golem.getWorld() != eye.getWorld());
		if (gate1089.probe == 2) gate1089 = gate1089.observe(golem.isValid());
		if (gate1089.probe == 3) gate1089 = gate1089.observe(golem.isDead());
		if (gate1089.probe == 4) gate1089 = gate1089.observe(golem.isInvulnerable());
		if (gate1089.probe == 5) gate1089 = gate1089.observe(golem.hasMetadata("BendingImmunity"));
		if (gate1089.probe == 6) gate1089 = gate1089.observe(BendingBoardManager.isTeammate(player, golem));
		if (gate1089.accept()) return false;
		Location center = golem.getBoundingBox().getCenter().toLocation(eye.getWorld());
		var delta = center.toVector().subtract(eye.toVector());
		var aim = eye.getDirection();
		double[] distances = new double[2];
		var decision604 = BloodGate.Extraction_eligibleGolem_decision1.observe(BloodRules.finalgauntlet_target(true, delta.getX(), delta.getY(), delta.getZ(), aim.getX(), aim.getY(), aim.getZ(), range, golem.getWidth(), distances));
		if (decision604.probe == 2) decision604 = decision604.observe(RegionProtection.isRegionProtected(this, center));
		if (decision604.accept()) return false;
		double distance = distances[1];
		Location sight = eye.clone().setDirection(delta);
		var decision605 = BloodGate.Extraction_eligibleGolem_decision2.observe(loadedAimRange(sight, distance) >= distance);
		if (decision605.probe == 2) decision605 = decision605.observe(eye.getWorld().rayTraceBlocks(eye, delta, distance, org.bukkit.FluidCollisionMode.NEVER, true) == null);
		return decision605.accept();
	}

	private boolean canExtractOre(final Block source, final Location eye, final double range) {
		if (source == null || source.getWorld() != eye.getWorld()) return false;
		final var world = source.getWorld();
		var decision606 = BloodGate.Extraction_canExtractOre_decision1.observe(world == player.getWorld());
		if (decision606.probe == 2) decision606 = decision606.observe(BloodRules.ore_source(source.getY(), world.getMinHeight(), world.getMaxHeight(), source.getX(), source.getZ(), eye.getX(), eye.getY(), eye.getZ(), range));
		if (decision606.probe == 3) decision606 = decision606.observe(world.isChunkLoaded(source.getX() >> 4, source.getZ() >> 4));
		if (decision606.probe == 4) decision606 = decision606.observe(journal.available(source));
		if (decision606.probe == 5) decision606 = decision606.observe(TempBlock.isTempBlock(source));
		if (decision606.probe == 6) decision606 = decision606.observe(getMovedEarth().containsKey(source));
		if (decision606.probe == 7) decision606 = decision606.observe(RegionProtection.isRegionProtected(this, source.getLocation()));
		return decision606.accept();
	}

	private static double loadedAimRange(final Location eye, final double range) {
		final var world = eye.getWorld();
		final var direction = eye.getDirection();
		// Both selection paths are capped at 24 blocks, or 120 segments.
		int[] chunks = new int[120 * 4];
		double[] safe = new double[121];
		int count = BloodRules.melt_ore_ray(eye.getX(), eye.getY(), eye.getZ(), direction.getX(), direction.getY(),
				direction.getZ(), range, world.getMinHeight(), world.getMaxHeight(), chunks, safe);
		if (count < 0) return 0;
		for (int i = 0; i < count; i++) {
			int n = i * 4;
			for (int x = chunks[n]; x <= chunks[n+1]; x++) {
				for (int z = chunks[n+2]; z <= chunks[n+3]; z++) if (!world.isChunkLoaded(x, z)) return safe[i];
			}
		}
		return safe[count];
	}

	@Override
	public Location getLocation() {
		var liveBranch342 = BloodGate.Extraction_getLocation_branch1.observe(returning != null);
		if (liveBranch342.probe == 2) liveBranch342 = liveBranch342.observe(returning.arrived());
		if (liveBranch342.accept()) return returning.head();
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
		return com.projectsevenhavens.util.BloodCatalog.Extraction.isSneakAbility;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.Extraction.isHarmlessAbility;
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
