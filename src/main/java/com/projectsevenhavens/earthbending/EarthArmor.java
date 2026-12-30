package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.configuration.ConfigManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.projectsevenhavens.region.RegionProtection;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;

public class EarthArmor extends EarthAbility {

	public static final Map<String, Integer> COLORS = new HashMap<>();

	private boolean formed;
	private Material headMaterial;
	private Material legsMaterial;
	@Attribute(Attribute.COOLDOWN)
	private long cooldown;
	final int castSlot;
	private long interval;
	@Attribute(Attribute.DURATION)
	private long maxDuration;
	@Attribute(Attribute.SELECT_RANGE)
	private double selectRange;
	private Block headBlock;
	private Block intake;
	private Block legsBlock;
	private Location headBlockLocation;
	private Location legsBlockLocation;
	private boolean active;
	private boolean installedShield;
	private boolean shieldReplaced;
	private int shieldAmplifier;
	private int shieldDuration;
	private final java.util.List<TempBlock> sources = new java.util.ArrayList<>(2);
	private TempBlock movingHead;
	private TempBlock movingLegs;
	private boolean formationPaintSuppressed;
	private double goldHearts;
	@Attribute("GoldHearts")
	private int maxGoldHearts;
	private TempArmor armor;
	private long nextWallTick;
	private org.bukkit.block.data.BlockData wallData;

	public EarthArmor(final Player player) {
		super(player);
		castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
		var decision361 = BloodGate.EarthArmor_EarthArmor_decision1.observe(bPlayer == null);
		if (decision361.probe == 2) decision361 = decision361.observe(hasAbility(player, EarthArmor.class));
		if (decision361.probe == 3) decision361 = decision361.observe(BloodTuning.Quota_EarthArmorCasts.admit(getAbilities(EarthArmor.class).size()));
		if (decision361.probe == 4) decision361 = decision361.observe(this.canBend());
		if (decision361.accept()) {
			return;
		}

		this.formed = false;
		this.active = true;
		this.interval = 2000;
		this.goldHearts = 0;
		this.cooldown = getConfig().getLong("Abilities.Earth.EarthArmor.Cooldown");
		this.maxDuration = getConfig().getLong("Abilities.Earth.EarthArmor.MaxDuration");
		this.selectRange = getConfig().getDouble("Abilities.Earth.EarthArmor.SelectRange");
		double[] setup = new double[1];
		this.maxGoldHearts = BloodRules.grip_equip(getConfig().getInt("Abilities.Earth.EarthArmor.GoldHearts"), selectRange, setup);

		if (COLORS.isEmpty()) defineColors();

		this.headBlock = EarthAim.resolve(this, setup[0], 32, this::armorPair);
		var gate573 = BloodGate.EarthArmor_EarthArmor_gate1.observe(this.headBlock != null);
		if (gate573.probe == 2) gate573 = gate573.observe(armorPair(headBlock));
		if (gate573.accept()) {
			this.intake = headBlock;
			this.legsBlock = this.headBlock.getRelative(BlockFace.DOWN);
			EarthLayers.SnowCover cover = EarthLayers.snowOver(this, headBlock);
			if (cover == null) return;
			var head = new EarthLayers.Source(headBlock);
			var legs = new EarthLayers.Source(legsBlock);
			wallData = head.data();
			this.headMaterial = this.headBlock.getType();
			this.legsMaterial = this.legsBlock.getType();
			this.headBlockLocation = this.headBlock.getLocation().add(.5, .5, .5);
			this.legsBlockLocation = this.legsBlock.getLocation().add(.5, .5, .5);

			this.start(false);
			var gate574 = BloodGate.EarthArmor_EarthArmor_gate2.observe(isStarted());
			if (gate574.probe == 2) gate574 = gate574.observe(isRemoved());
			if (gate574.accept()) return;
			var gate575 = BloodGate.EarthArmor_EarthArmor_gate3.observe(canBend());
			if (gate575.probe == 2) gate575 = gate575.observe(sourceReady(headBlock));
			if (gate575.probe == 3) gate575 = gate575.observe(sourceReady(legsBlock));
			if (gate575.probe == 4) gate575 = gate575.observe(head.matches(headBlock));
			if (gate575.probe == 5) gate575 = gate575.observe(legs.matches(legsBlock));
			if (gate575.accept()) {
				remove();
				return;
			}
			if (isEarthRevertOn()) {
				var gate576 = BloodGate.EarthArmor_EarthArmor_gate4.observe(cover.borrow(this, sources));
				if (gate576.probe == 2) gate576 = gate576.observe(head.take(this, headBlock, sources));
				if (gate576.probe == 3) gate576 = gate576.observe(legs.take(this, legsBlock, sources));
				if (gate576.accept()) {
					remove();
					return;
				}
			} else {
				if (!cover.clearPermanently(this)) { remove(); return; }
				GeneralMethods.removeBlock(headBlock);
				GeneralMethods.removeBlock(legsBlock);
			}
			playEarthbendingSound(headBlock.getLocation());
		}
	}

	private boolean armorPair(Block top) {
		var policy = BloodGate.EarthArmor_armorPair;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> top.getY() > top.getWorld().getMinHeight();
		        case 2 -> sourceReady(top);
		        case 3 -> sourceReady(top.getRelative(BlockFace.DOWN));
		        case 4 -> EarthLayers.snowOver(this, top) != null;
		        case 5 -> getEarthbendableBlocksLength(top, new Vector(0, -1, 0), 2) >= 2;
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean sourceReady(Block cell) {
		return cell.getWorld() == player.getWorld() && EarthAim.loaded(cell.getLocation())
				&& cell.getType().isSolid() && !cell.isLiquid()
				&& !(cell.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())
				&& !(cell.getState() instanceof org.bukkit.block.TileState)
				&& (EarthColumnGuard.unclaimed(cell) || isEarthRevertOn() && EarthLayers.settledSource(cell))
				&& isEarthbendable(cell) && !GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation());
	}

	private void formArmor() {
		releaseMovingBlocks();

		var gate577 = BloodGate.EarthArmor_formArmor_gate1.observe(isRemoved());
		if (gate577.probe == 2) gate577 = gate577.observe(canBend());
		if (gate577.probe == 3) gate577 = gate577.observe(TempArmor.hasTempArmor(player));
		if (gate577.accept()) { remove(); return; }
		final ItemStack[] armors = {piece(legsMaterial, "BOOTS"), piece(legsMaterial, "LEGGINGS"),
				piece(headMaterial, "CHESTPLATE"), piece(headMaterial, "HELMET")};
		this.armor = new TempArmor(this.player, 72000000L, this, armors); // Duration of 2 hours.
		int hearts = BloodRules.grip_form(!isRemoved() && TempArmor.getVisibleTempArmor(player) == armor, false, maxGoldHearts);
		var effectGate93 = BloodGate.EarthArmor_formArmor_effect1.observe(hearts == 0);
		if (effectGate93.probe == 2) effectGate93 = effectGate93.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
		if (effectGate93.accept())
			hearts = BloodRules.grip_form(!isRemoved() && TempArmor.getVisibleTempArmor(player) == armor, true, maxGoldHearts);
		if (hearts <= 0) {
			armor.revert();
			remove();
			return;
		}
		this.armor.setRemovesAbilityOnForceRevert(true);
		this.formed = true;
		if (isEarthRevertOn()) DynamicSources.remember(this, intake, headMaterial);

		goldHearts = hearts;
		installShield();
		if (!isRemoved()) player.getWorld().playSound(player.getLocation(), Sound.BLOCK_STONE_PLACE, 1, .8f);
	}

	private ItemStack piece(Material source, String slot) {
		boolean metal = isMetalbendable(source);
		String prefix = switch (BloodRules.tunnels_material(metal, source == Material.GOLD_BLOCK, false, false)) {
			case 2 -> "GOLDEN_";
			case 1 -> "IRON_";
			default -> "LEATHER_";
		};
		ItemStack item = new ItemStack(Material.valueOf(prefix + slot));
		if (item.getItemMeta() instanceof LeatherArmorMeta leather) {
			leather.setColor(Color.fromRGB(getColor(source)));
			item.setItemMeta(leather);
		}
		return item;
	}

	public double damageMultiplier() {
		boolean upper = isMetalbendable(headMaterial);
		boolean metal = BloodRules.tunnels_material(upper, false, true, upper && isMetalbendable(legsMaterial)) == 1;
		return BloodRules.grip_multiplier(getConfig().getDouble("Abilities.Earth.EarthArmor." + (metal ? "MetalReduction" : "EarthReduction")));
	}

	private record WardDebit(EarthArmor cast, double amount) {}
	private static final java.util.Map<org.bukkit.event.entity.EntityDamageEvent, WardDebit> reserved =
			new java.util.WeakHashMap<>();

	public double ward(org.bukkit.event.entity.EntityDamageEvent event) {
		double before = goldHearts;
		double applied = ward(event.getDamage());
		double debit = BloodRules.tunnels_reserve(before, goldHearts, 0, false, false);
		if (debit > 0) reserved.put(event, new WardDebit(this, debit));
		return applied;
	}

	public static void finishWard(org.bukkit.event.entity.EntityDamageEvent event) {
		WardDebit debit = reserved.remove(event);
		var liveBranch286 = BloodGate.EarthArmor_finishWard_branch1.observe(debit == null);
		if (liveBranch286.probe == 2) liveBranch286 = liveBranch286.observe(event.isCancelled());
		if (liveBranch286.accept()) return;
		EarthArmor cast = debit.cast();
		boolean removed = cast.isRemoved();
		cast.goldHearts = BloodRules.tunnels_reserve(0, cast.goldHearts, debit.amount(), true, removed);
	}

	/** Preserve foreign absorption. Only the fallback pool absorbs combat damage here. */
	public double ward(double damage) {
		var gate578 = BloodGate.EarthArmor_ward_gate1.observe(formed);
		if (gate578.probe == 2) gate578 = gate578.observe(isRemoved());
		if (gate578.probe == 3) gate578 = gate578.observe(canBend());
		if (gate578.accept()) return damage;
		boolean visible = TempArmor.getVisibleTempArmor(player) == armor;
		boolean installed = installedShield;
		var decision362 = BloodGate.EarthArmor_ward_decision1.observe(visible);
		if (decision362.probe == 2) decision362 = decision362.observe(installed);
		if (decision362.probe == 3) decision362 = decision362.observe(ownsShield());
		boolean owned = decision362.accept();
		if (!BloodRules.tunnels_ward(goldHearts, installed, owned, visible)) return damage;
		double multiplier = damageMultiplier();
		double[] pool = { goldHearts };
		double applied = BloodRules.rock_ward(damage, multiplier, installedShield, pool);
		goldHearts = pool[0];
		return applied;
	}

	private boolean inPosition() {
		var policy = BloodGate.EarthArmor_inPosition;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> this.headBlock.equals(this.player.getEyeLocation().getBlock());
		        case 2 -> this.legsBlock.equals(this.player.getLocation().getBlock());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean lowerCellWasPassable;

	private boolean moveBlocks() {
		final Location eye = player.getEyeLocation();
		final Location feet = player.getLocation();
		final Block eyeCell = loadedFormationBlock(eye);
		final Block feetCell = loadedFormationBlock(feet);
		if (headBlockLocation.getWorld() != player.getWorld() || eyeCell == null || feetCell == null) {
			remove();
			return false;
		}
		double[] point = new double[8];
		int samples = BloodRules.grip_formation(headBlockLocation.getX(), headBlockLocation.getY(),
				headBlockLocation.getZ(), eye.getX(), eye.getY(), eye.getZ(), selectRange,
				getConfig().getDouble("Abilities.Earth.EarthArmor.FormationSpeed", BloodTuning.Read_Earth_EarthArmor_FormationSpeed), point);
		if (samples <= 0) { remove(); return false; }
		Location nextHead = headBlockLocation.clone();
		Location nextLegs = nextHead.clone();
		Block top = headBlock;
		Block bottom = legsBlock;
		boolean fits = false;
		for (int i = 0; i < samples; i++) {
			final int y = (int) point[4];
			final Block vertical = y == 0 ? null : loadedFormationBlock(nextHead.clone().add(0, y, 0));
			// While descending, the next head cell can still display our own lower
			// piece. Use the original clearance only while that exact layer is live.
			boolean ownLower = y < 0 && movingLegs != null && movingLegs.getBlock().equals(vertical)
					&& movingLegs.isExposed();
			var decision363 = BloodGate.EarthArmor_moveBlocks_decision1.observe(vertical != null);
			if (decision363.probe == 2) decision363 = decision363.observe(ownLower);
			if (decision363.probe == 3) decision363 = decision363.observe(vertical.isPassable());
			if (decision363.probe == 4) decision363 = decision363.observe(vertical.isLiquid());
			boolean clear = decision363.accept();
			if (!BloodRules.tunnels_pair(eye.getX(), eye.getY(), eye.getZ(), ownLower, lowerCellWasPassable, clear, point)) { remove(); return false; }
			nextHead.setX(point[0]);
			nextHead.setY(point[1]);
			nextHead.setZ(point[2]);
			top = loadedFormationBlock(nextHead);
			nextLegs.setX(point[5]);
			nextLegs.setY(point[6]);
			nextLegs.setZ(point[7]);
			bottom = loadedFormationBlock(nextLegs);
			var decision364 = BloodGate.EarthArmor_moveBlocks_decision2.observe(eyeCell.equals(top));
			if (decision364.probe == 2) decision364 = decision364.observe(feetCell.equals(bottom));
			fits = decision364.accept();
			var gate579 = BloodGate.EarthArmor_moveBlocks_gate1.observe(canFormThrough(top, fits));
			if (gate579.probe == 2) gate579 = gate579.observe(canFormThrough(bottom, fits));
			if (gate579.accept()) {
				remove();
				return false;
			}
			if (fits) break;
		}

		var decision365 = BloodGate.EarthArmor_moveBlocks_decision3.observe(fits);
		if (decision365.probe == 2) decision365 = decision365.observe(overlapsCaster(top));
		if (decision365.probe == 3) decision365 = decision365.observe(overlapsCaster(bottom));
		boolean overlap = decision365.accept();
		int paint = BloodRules.grip_paint(fits, overlap, formationPaintSuppressed,
				!fits && !overlap && !formationPaintSuppressed && (!top.equals(headBlock) || !bottom.equals(legsBlock)));
		boolean suppressPaint = paint < 0;
		if (suppressPaint) {
			releaseMovingBlocks();
		} else if (paint > 0) {
			releaseMovingBlocks();
			var gate580 = BloodGate.EarthArmor_moveBlocks_gate2.observe(paintFormation(top, headMaterial, true));
			if (gate580.probe == 2) gate580 = gate580.observe(paintFormation(bottom, legsMaterial, false));
			if (gate580.accept()) {
				remove();
				return false;
			}
			var decision366 = BloodGate.EarthArmor_moveBlocks_decision4.observe(overlapsCaster(top));
			if (decision366.probe == 2) decision366 = decision366.observe(overlapsCaster(bottom));
			suppressPaint = decision366.accept();
			if (suppressPaint) releaseMovingBlocks();
		}
		formationPaintSuppressed = suppressPaint;
		headBlock = top;
		legsBlock = bottom;
		headBlockLocation = nextHead;
		legsBlockLocation = nextLegs;
		return true;
	}

	private Block loadedFormationBlock(final Location location) {
		final World world = location.getWorld();
		final int y = location.getBlockY();
		return world == player.getWorld() && y >= world.getMinHeight() && y < world.getMaxHeight()
				&& world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4) ? location.getBlock() : null;
	}

	private boolean canFormThrough(final Block cell, final boolean fits) {
		var gate581 = BloodGate.EarthArmor_canFormThrough_gate1.observe(cell == null);
		if (gate581.probe == 2) gate581 = gate581.observe(loadedFormationBlock(cell.getLocation()) == null);
		if (gate581.probe == 3) gate581 = gate581.observe(cell.isLiquid());
		if (gate581.probe == 4) gate581 = gate581.observe(GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation()));
		if (gate581.probe == 5) gate581 = gate581.observe(mayMoveThrough(cell));
		if (gate581.probe == 6) gate581 = gate581.observe(cell.getState() instanceof org.bukkit.block.TileState);
		if (gate581.probe == 7) gate581 = gate581.observe(isTransparent(cell));
		if (gate581.probe == 8) gate581 = gate581.observe(isEarthbendable(cell));
		if (gate581.accept()) return false;
		if (fits) return true; // The finishing pair never places terrain.
		return cell.getWorld().getNearbyEntities(formationBounds(cell), entity -> entity != player
				&& entity instanceof org.bukkit.entity.LivingEntity && entity.isValid() && !entity.isDead()
				&& (!(entity instanceof Player other) || other.getGameMode() != GameMode.SPECTATOR
						&& other.getGameMode() != GameMode.CREATIVE)).isEmpty();
	}

	private static org.bukkit.util.BoundingBox formationBounds(final Block cell) {
		return org.bukkit.util.BoundingBox.of(cell).expand(-1.0e-7);
	}

	private boolean overlapsCaster(final Block cell) {
		var policy = BloodGate.EarthArmor_overlapsCaster;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> cell.getWorld() == player.getWorld();
		        case 2 -> formationBounds(cell).overlaps(player.getBoundingBox());
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	private boolean paintFormation(final Block cell, final Material material, final boolean upper) {
		org.bukkit.block.data.BlockData data = null;
		TempBlock lease = null;
		for (int plan = BloodRules.earthform_paint(upper); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.EARTHFORM_OP_ROUTE -> {
					var gate582 = BloodGate.EarthArmor_paintFormation_gate1.observe(isRemoved());
					if (gate582.probe == 2) gate582 = gate582.observe(canFormThrough(cell, false));
					if (gate582.probe == 3) gate582 = gate582.observe(isRemoved());
					if (gate582.accept()) return false;
				}
				case BloodRules.EARTHFORM_OP_SKIP -> {
					var gate583 = BloodGate.EarthArmor_paintFormation_gate2.observe(overlapsCaster(cell));
					if (gate583.probe == 2) gate583 = gate583.observe(sources.contains(TempBlock.get(cell)));
					if (gate583.accept()) return true;
				}
				case BloodRules.EARTHFORM_OP_COMPARE -> {
					data = material.createBlockData();
					if (cell.getBlockData().equals(data)) return true;
				}
				case BloodRules.EARTHFORM_OP_CACHE -> lowerCellWasPassable = cell.isPassable() && !cell.isLiquid();
				case BloodRules.EARTHFORM_OP_INSTALL -> {
					lease = new TempBlock(cell, data, this);
					var gate584 = BloodGate.EarthArmor_paintFormation_gate3.observe(isRemoved());
					if (gate584.probe == 2) gate584 = gate584.observe(TempBlock.get(cell) != lease);
					if (gate584.probe == 3) gate584 = gate584.observe(cell.getBlockData().equals(data));
					if (gate584.accept()) {
						final var installed = TempBlock.getAll(cell);
						var liveBranch287 = BloodGate.EarthArmor_paintFormation_branch1.observe(installed != null);
						if (liveBranch287.probe == 2) liveBranch287 = liveBranch287.observe(installed.contains(lease));
						if (liveBranch287.accept()) lease.revertBlock();
						return false;
					}
				}
				case BloodRules.EARTHFORM_OP_HEAD -> movingHead = lease;
				case BloodRules.EARTHFORM_OP_LEGS -> movingLegs = lease;
				default -> { return false; }
			}
		}
		return true;
	}

	@Override
	public void progress() {
		if (!this.canBend()) {
			this.remove();
			return;
		}

		long tick = getRunningTicks();
		long duration = maxDuration;
		int phase = BloodRules.iron_armor(tick, duration, formed, false, active, goldHearts, false);
		if (phase == 3) {
			updateAbsorbtion();
			phase = BloodRules.iron_armor(tick, duration, true, true, active, goldHearts, TempArmor.getVisibleTempArmor(player) == armor);
		}
		switch (phase) {
			case 0 -> remove();
			case 1 -> { bPlayer.addCooldown(this); remove(); }
			case 2 -> { var liveBranch288 = BloodGate.EarthArmor_progress_branch1.observe(moveBlocks());
			if (liveBranch288.probe == 2) liveBranch288 = liveBranch288.observe(inPosition());
			if (liveBranch288.accept()) formArmor(); }
			case 4 -> player.setFireTicks(0);
		}
	}

	@Override
	public void remove() {
		if (isRemoved()) return;
		super.remove();
		releaseMovingBlocks();
		for (int plan = BloodRules.earthform_release(formed, false); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.EARTHFORM_OP_RECOVER -> EarthLayers.recoverSources(sources);
				case BloodRules.EARTHFORM_OP_ROLLBACK -> EarthLayers.rollback(sources);
				case BloodRules.EARTHFORM_OP_UNEQUIP -> {
					var effectGate94 = BloodGate.EarthArmor_remove_effect1.observe(armor != null);
					if (effectGate94.probe == 2) effectGate94 = effectGate94.observe(TempArmor.getTempArmorList(player).contains(armor));
					if (effectGate94.accept()) armor.revert();
				}
			}
		}
		for (int plan = BloodRules.earthform_release(formed, true); plan != 0; plan >>>= 4) {
			switch (plan & 15) {
				case BloodRules.EARTHFORM_OP_ABSORPTION -> {
					if (ownsShield()) player.removePotionEffect(PotionEffectType.ABSORPTION);
				}
				case BloodRules.EARTHFORM_OP_SHATTER -> {
					var gate585 = BloodGate.EarthArmor_remove_gate1.observe(player.isOnline());
					if (gate585.probe == 2) gate585 = gate585.observe(player.getWorld() != headBlockLocation.getWorld());
					if (gate585.accept()) return;
					player.getWorld().playSound(player.getLocation(), Sound.BLOCK_STONE_BREAK, 2, 1);
					player.getWorld().spawnParticle(Particle.BLOCK, player.getEyeLocation(), 8, .1, .1, .1, 0, headMaterial.createBlockData(), true);
					player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation(), 8, .1, .1, .1, 0, legsMaterial.createBlockData(), true);
				}
			}
		}
	}

	private boolean mayMoveThrough(Block block) {
		if (!TempBlock.isTempBlock(block)) return true;
		TempBlock temporary = TempBlock.get(block);
		var decision367 = BloodGate.EarthArmor_mayMoveThrough_decision1.observe(temporary == movingHead);
		if (decision367.probe == 2) decision367 = decision367.observe(temporary == movingLegs);
		if (decision367.probe == 3) decision367 = decision367.observe(sources.contains(temporary));
		return decision367.accept();
	}

	private void releaseMovingBlocks() {
		if (movingLegs != null) movingLegs.revertBlock();
		if (movingHead != null) movingHead.revertBlock();
		movingLegs = null;
		movingHead = null;
	}

	private void installShield() {
		var gate586 = BloodGate.EarthArmor_installShield_gate1.observe(player.hasPotionEffect(PotionEffectType.ABSORPTION));
		if (gate586.probe == 2) gate586 = gate586.observe(player.getAbsorptionAmount() > 0);
		if (gate586.accept()) return;
		int[] effect = new int[1];
		shieldDuration = BloodRules.grip_shield(goldHearts, maxDuration, getRunningTicks(), effect);
		shieldAmplifier = effect[0];
		// Spigot snapshots derive icon visibility from particle visibility.
		PotionEffect shield = new PotionEffect(PotionEffectType.ABSORPTION, shieldDuration, shieldAmplifier, false, false);
		var gate587 = BloodGate.EarthArmor_installShield_gate2.observe(player.addPotionEffect(shield));
		if (gate587.probe == 2) gate587 = gate587.observe(shield.equals(player.getPotionEffect(PotionEffectType.ABSORPTION)));
		if (gate587.accept()) return;
		if (isRemoved()) {
			player.removePotionEffect(PotionEffectType.ABSORPTION);
			return;
		}
		installedShield = true;
		player.setAbsorptionAmount(goldHearts);
	}

	public static void absorptionChanged(org.bukkit.event.entity.EntityPotionEffectEvent event) {
		if (!(event.getEntity() instanceof Player target) || !PotionEffectType.ABSORPTION.equals(event.getModifiedType())) return;
		EarthArmor cast = getAbility(target, EarthArmor.class);
		var gate588 = BloodGate.EarthArmor_absorptionChanged_gate1.observe(cast == null);
		if (gate588.probe == 2) gate588 = gate588.observe(cast.installedShield);
		if (gate588.probe == 3) gate588 = gate588.observe(cast.isRemoved());
		if (gate588.accept()) return;
		boolean added = event.getNewEffect() != null;
		var decision368 = BloodGate.EarthArmor_absorptionChanged_decision1.observe(added);
		if (decision368.probe == 2) decision368 = decision368.observe(event.getOldEffect() != null);
		boolean prior = decision368.accept();
		var decision369 = BloodGate.EarthArmor_absorptionChanged_decision2.observe(prior);
		if (decision369.probe == 2) decision369 = decision369.observe(event.isOverride());
		boolean override = decision369.accept();
		cast.shieldReplaced = BloodRules.tunnels_absorption(added, prior, override, cast.shieldReplaced);
	}

	private boolean ownsShield() {
		var gate589 = BloodGate.EarthArmor_ownsShield_gate1.observe(installedShield);
		if (gate589.probe == 2) gate589 = gate589.observe(shieldReplaced);
		if (gate589.accept()) return false;
		var current = player.getPotionEffect(PotionEffectType.ABSORPTION);
		var decision370 = BloodGate.EarthArmor_ownsShield_decision1.observe(current != null);
		if (decision370.probe == 2) decision370 = decision370.observe(BloodRules.iron_shield(current.getAmplifier(), shieldAmplifier, current.isAmbient(), current.hasParticles(), current.hasIcon(), current.isInfinite(), current.getDuration(), shieldDuration, player.getAbsorptionAmount(), goldHearts));
		return decision370.accept();
	}

	public void updateAbsorbtion() {
		var effectGate95 = BloodGate.EarthArmor_updateAbsorbtion_effect1.observe(formed);
		if (effectGate95.probe == 2) effectGate95 = effectGate95.observe(installedShield);
		if (effectGate95.probe == 3) effectGate95 = effectGate95.observe(isRemoved());
		if (effectGate95.accept()) goldHearts = ownsShield() ? player.getAbsorptionAmount() : 0;
	}

	/**
	 * Creates colors for the armor. These hex colors were the averages of the textures.
	 * https://github.com/StrangeOne101/TextureToRGB was used to generate these them
	 */
	public static void defineColors() {
		COLORS.put("amethyst_block", 0x8561bf);
		COLORS.put("ancient_debris", 0x5f3f37);
		COLORS.put("andesite", 0x888888);
		COLORS.put("anvil", 0x444444);
		COLORS.put("basalt", 0x49484d);
		COLORS.put("bedrock", 0x555555);
		COLORS.put("blackstone", 0x2a2328);
		COLORS.put("black_concrete", 0x080a0f);
		COLORS.put("black_concrete_powder", 0x191a1f);
		COLORS.put("black_glazed_terracotta", 0x431e20);
		COLORS.put("black_terracotta", 0x251610);
		COLORS.put("blue_concrete", 0x2c2e8f);
		COLORS.put("blue_concrete_powder", 0x4649a6);
		COLORS.put("blue_glazed_terracotta", 0x2f408b);
		COLORS.put("blue_terracotta", 0x4a3b5b);
		COLORS.put("bricks", 0x966153);
		COLORS.put("brown_concrete", 0x603b1f);
		COLORS.put("brown_concrete_powder", 0x7d5435);
		COLORS.put("brown_glazed_terracotta", 0x776a55);
		COLORS.put("brown_terracotta", 0x4d3323);
		COLORS.put("calcite", 0xdfe0dc);
		COLORS.put("cauldron", 0x4a494a);
		COLORS.put("chain", 0x0b0c10);
		COLORS.put("chiseled_copper", 0xb86449);
		COLORS.put("chiseled_deepslate", 0x363636);
		COLORS.put("chiseled_nether_bricks", 0x2f171c);
		COLORS.put("chiseled_polished_blackstone", 0x353038);
		COLORS.put("chiseled_quartz_block", 0xe7e2da);
		COLORS.put("chiseled_red_sandstone", 0xb7601b);
		COLORS.put("chiseled_sandstone", 0xd8ca9b);
		COLORS.put("chiseled_stone_bricks", 0x777677);
		COLORS.put("chiseled_tuff_bricks", 0x62675f);
		COLORS.put("clay", 0xa0a6b3);
		COLORS.put("coal_block", 0x100f0f);
		COLORS.put("coal_ore", 0x696969);
		COLORS.put("coarse_dirt", 0x77553b);
		COLORS.put("cobbled_deepslate", 0x4d4d50);
		COLORS.put("cobblestone", 0x7f7f7f);
		COLORS.put("copper_block", 0xc06b4f);
		COLORS.put("copper_grate", 0x864b37);
		COLORS.put("copper_ore", 0x7c7d78);
		COLORS.put("cracked_deepslate_bricks", 0x404041);
		COLORS.put("cracked_deepslate_tiles", 0x343434);
		COLORS.put("cracked_nether_bricks", 0x281417);
		COLORS.put("cracked_polished_blackstone_bricks", 0x2c252b);
		COLORS.put("cracked_stone_bricks", 0x767576);
		COLORS.put("crimson_nylium", 0x6b1a1a);
		COLORS.put("crying_obsidian", 0x200a3c);
		COLORS.put("cut_copper", 0xbf6a50);
		COLORS.put("cut_red_sandstone", 0xbd651f);
		COLORS.put("cut_sandstone", 0xd9ce9f);
		COLORS.put("cyan_concrete", 0x157788);
		COLORS.put("cyan_concrete_powder", 0x24939d);
		COLORS.put("cyan_glazed_terracotta", 0x34767d);
		COLORS.put("cyan_terracotta", 0x565b5b);
		COLORS.put("dark_prismarine", 0x335b4b);
		COLORS.put("deepslate", 0x505052);
		COLORS.put("deepslate_bricks", 0x464647);
		COLORS.put("deepslate_coal_ore", 0x4a4a4c);
		COLORS.put("deepslate_copper_ore", 0x5c5d59);
		COLORS.put("deepslate_diamond_ore", 0x536a6a);
		COLORS.put("deepslate_emerald_ore", 0x4e6857);
		COLORS.put("deepslate_gold_ore", 0x73664e);
		COLORS.put("deepslate_iron_ore", 0x6a635e);
		COLORS.put("deepslate_lapis_ore", 0x4f5a73);
		COLORS.put("deepslate_redstone_ore", 0x68494a);
		COLORS.put("deepslate_tiles", 0x363637);
		COLORS.put("diamond_block", 0x62ede4);
		COLORS.put("diamond_ore", 0x798d8c);
		COLORS.put("diorite", 0xbcbcbc);
		COLORS.put("dirt", 0x866043);
		COLORS.put("dirt_path", 0x805e3e);
		COLORS.put("dragon_egg", 0x0c090f);
		COLORS.put("dripstone_block", 0x866b5c);
		COLORS.put("emerald_block", 0x2acb57);
		COLORS.put("emerald_ore", 0x6c8873);
		COLORS.put("end_stone", 0xdbde9e);
		COLORS.put("end_stone_bricks", 0xdae0a2);
		COLORS.put("exposed_chiseled_copper", 0x9a7764);
		COLORS.put("exposed_copper", 0xa17d67);
		COLORS.put("exposed_cut_copper", 0x9a7965);
		COLORS.put("exposed_copper_grate", 0x715849);
		COLORS.put("farmland", 0x8f6646);
		COLORS.put("gilded_blackstone", 0x372a26);
		COLORS.put("glowstone", 0xab8354);
		COLORS.put("gold_block", 0xf6d03d);
		COLORS.put("gold_ore", 0x91856a);
		COLORS.put("granite", 0x956755);
		COLORS.put("grass_block", 0x738A4E);
		COLORS.put("gravel", 0x837f7e);
		COLORS.put("gray_concrete", 0x36393d);
		COLORS.put("gray_concrete_powder", 0x4c5154);
		COLORS.put("gray_glazed_terracotta", 0x535a5d);
		COLORS.put("gray_terracotta", 0x392a23);
		COLORS.put("green_concrete", 0x495b24);
		COLORS.put("green_concrete_powder", 0x61772c);
		COLORS.put("green_glazed_terracotta", 0x758e43);
		COLORS.put("green_terracotta", 0x4c532a);
		COLORS.put("hopper", 0x424144);
		COLORS.put("iron_bars", 0x3e3f3d);
		COLORS.put("iron_block", 0xdcdcdc);
		COLORS.put("iron_ore", 0x88817a);
		COLORS.put("lapis_block", 0x1e438c);
		COLORS.put("lapis_ore", 0x6b758d);
		COLORS.put("lava", 0xcf5b13);
		COLORS.put("lightning_rod", 0x1e110c);
		COLORS.put("light_blue_concrete", 0x2389c6);
		COLORS.put("light_blue_concrete_powder", 0x4ab4d5);
		COLORS.put("light_blue_glazed_terracotta", 0x5ea4d0);
		COLORS.put("light_blue_terracotta", 0x716c89);
		COLORS.put("light_gray_concrete", 0x7d7d73);
		COLORS.put("light_gray_concrete_powder", 0x9a9a94);
		COLORS.put("light_gray_glazed_terracotta", 0x90a6a7);
		COLORS.put("light_gray_terracotta", 0x876a61);
		COLORS.put("lime_concrete", 0x5ea818);
		COLORS.put("lime_concrete_powder", 0x7dbd29);
		COLORS.put("lime_glazed_terracotta", 0xa2c537);
		COLORS.put("lime_terracotta", 0x677534);
		COLORS.put("magenta_concrete", 0xa9309f);
		COLORS.put("magenta_concrete_powder", 0xc053b8);
		COLORS.put("magenta_glazed_terracotta", 0xd064bf);
		COLORS.put("magenta_terracotta", 0x95586c);
		COLORS.put("magma", 0x8e3f1f);
		COLORS.put("mossy_cobblestone", 0x6e765e);
		COLORS.put("mossy_stone_bricks", 0x737969);
		COLORS.put("moss_block", 0x596d2d);
		COLORS.put("mud", 0x3c393c);
		COLORS.put("muddy_mangrove_roots", 0x443a30);
		COLORS.put("mud_bricks", 0x89674f);
		COLORS.put("mushroom_stem", 0xcbc4b9);
		COLORS.put("mycelium", 0x6f6265);
		COLORS.put("netherite_block", 0x423d3f);
		COLORS.put("netherrack", 0x612626);
		COLORS.put("nether_bricks", 0x2c151a);
		COLORS.put("nether_gold_ore", 0x73362a);
		COLORS.put("nether_quartz_ore", 0x75413e);
		COLORS.put("nether_wart_block", 0x720202);
		COLORS.put("obsidian", 0x0f0a18);
		COLORS.put("orange_concrete", 0xe06100);
		COLORS.put("orange_concrete_powder", 0xe3831f);
		COLORS.put("orange_glazed_terracotta", 0x9a935b);
		COLORS.put("orange_terracotta", 0xa15325);
		COLORS.put("oxidized_copper", 0x52a284);
		COLORS.put("oxidized_copper_grate", 0x39705b);
		COLORS.put("oxidized_chiseled_copper", 0x53a184);
		COLORS.put("oxidized_cut_copper", 0x4f997e);
		COLORS.put("packed_mud", 0x8e6a4f);
		COLORS.put("pink_concrete", 0xd5658e);
		COLORS.put("pink_concrete_powder", 0xe499b5);
		COLORS.put("pink_glazed_terracotta", 0xeb9ab5);
		COLORS.put("pink_terracotta", 0xa14e4e);
		COLORS.put("podzol", 0x7a5739);
		COLORS.put("pointed_dripstone", 0x745c50);
		COLORS.put("polished_andesite", 0x848685);
		COLORS.put("polished_basalt", 0x58585b);
		COLORS.put("polished_blackstone", 0x353038);
		COLORS.put("polished_blackstone_bricks", 0x302a31);
		COLORS.put("polished_deepslate", 0x484849);
		COLORS.put("polished_diorite", 0xc0c1c2);
		COLORS.put("polished_granite", 0x9a6a59);
		COLORS.put("polished_tuff", 0x616863);
		COLORS.put("prismarine", 0x639c97);
		COLORS.put("prismarine_bricks", 0x63ab9e);
		COLORS.put("purple_concrete", 0x641f9c);
		COLORS.put("purple_concrete_powder", 0x8337b1);
		COLORS.put("purple_glazed_terracotta", 0x6d3098);
		COLORS.put("purple_terracotta", 0x764656);
		COLORS.put("purpur_block", 0xa97da9);
		COLORS.put("purpur_pillar", 0xab81ab);
		COLORS.put("quartz_block", 0xebe5de);
		COLORS.put("quartz_bricks", 0xeae5dd);
		COLORS.put("quartz_pillar", 0xebe6e0);
		COLORS.put("raw_copper_block", 0x9a694f);
		COLORS.put("raw_gold_block", 0xdda92e);
		COLORS.put("raw_iron_block", 0xa6876b);
		COLORS.put("redstone_block", 0xaf1805);
		COLORS.put("redstone_ore", 0x8c6d6d);
		COLORS.put("red_concrete", 0x8e2020);
		COLORS.put("red_concrete_powder", 0xa83632);
		COLORS.put("red_glazed_terracotta", 0xb53b35);
		COLORS.put("red_mushroom_block", 0xc82e2d);
		COLORS.put("red_nether_bricks", 0x450709);
		COLORS.put("red_sand", 0xbe6621);
		COLORS.put("red_sandstone", 0xba631d);
		COLORS.put("red_terracotta", 0x8f3d2e);
		COLORS.put("reinforced_deepslate", 0x666d64);
		COLORS.put("rooted_dirt", 0x90674c);
		COLORS.put("sand", 0xdbcfa3);
		COLORS.put("sandstone", 0xd8cb9b);
		COLORS.put("sculk", 0x0c1d24);
		COLORS.put("sculk_catalyst", 0x0f1f26);
		COLORS.put("sculk_sensor", 0x074654);
		COLORS.put("sculk_shrieker", 0x3f534e);
		COLORS.put("sculk_vein", 0x052128);
		COLORS.put("sea_lantern", 0xacc7be);
		COLORS.put("shroomlight", 0xf09246);
		COLORS.put("smooth_basalt", 0x48484e);
		COLORS.put("smooth_stone", 0x9e9e9e);
		COLORS.put("soul_sand", 0x513e32);
		COLORS.put("soul_soil", 0x4b392e);
		COLORS.put("stone", 0x7d7d7d);
		COLORS.put("stone_bricks", 0x7a797a);
		COLORS.put("terracotta", 0x985e43);
		COLORS.put("tuff", 0x6c6d66);
		COLORS.put("tuff_bricks", 0x62665f);
		COLORS.put("warped_nylium", 0x2b7265);
		COLORS.put("warped_wart_block", 0x167779);
		COLORS.put("weathered_chiseled_copper", 0x68966f);
		COLORS.put("weathered_copper", 0x6c996e);
		COLORS.put("weathered_cut_copper", 0x6d916b);
		COLORS.put("weathered_copper_grate", 0x4a6a4d);
		COLORS.put("white_concrete", 0xcfd5d6);
		COLORS.put("white_concrete_powder", 0xe1e3e3);
		COLORS.put("white_glazed_terracotta", 0xbcd4ca);
		COLORS.put("white_terracotta", 0xd1b2a1);
		COLORS.put("yellow_concrete", 0xf0af15);
		COLORS.put("yellow_concrete_powder", 0xe8c736);
		COLORS.put("yellow_glazed_terracotta", 0xeac058);
		COLORS.put("yellow_terracotta", 0xba8523);
	}

	/**
	 * Gets the color of the provided material
	 * @param material The material
	 * @return The color in RGB/int
	 */
	public static int getColor(Material material) {
		String mat = material.name().toLowerCase();
		int[] key = java.util.Arrays.copyOf(mat.chars().toArray(), mat.length() + 1);
		int size = BloodRules.tether_paint_key(key, mat.length());
		return COLORS.getOrDefault(new String(key, 0, size), 0x7d7d7d);
	}

	private boolean wallCellAvailable(Block cell) {
		return !isRemoved() && cell.getWorld() == player.getWorld() && EarthAim.loaded(cell.getLocation())
				&& cell.getType().isAir() && !TempBlock.isTempBlock(cell)
				&& !GeneralMethods.isRegionProtectedFromBuild(this, cell.getLocation())
				&& cell.getWorld().getNearbyEntities(formationBounds(cell),
					entity -> entity instanceof org.bukkit.entity.LivingEntity && entity.isValid() && !entity.isDead()).isEmpty();
	}

	private void raiseWall() {
		Vector forward = player.getLocation().getDirection();
		Location feet = player.getLocation();
		var world = feet.getWorld();
		int[] plan = new int[15];
		int end = BloodRules.grip_wall(forward.getX(), forward.getZ(), feet.getBlockX(), feet.getBlockY(), feet.getBlockZ(),
				world.getMinHeight(), world.getMaxHeight(), new int[6], plan);
		if (end == 0) return;
		var cells = new java.util.ArrayList<Block>(6);
		for (int p = 0; p < end; p += 5) {
			int x = plan[p], z = plan[p + 2];
			if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
			Block base = world.getBlockAt(x, plan[p + 1], z);
			if (!sourceReady(base)) return;
			for (int i = p + 3; i <= p + 4; i++) {
				Block cell = base.getRelative(0, plan[i], 0);
				if (!wallCellAvailable(cell)) return;
				cells.add(cell);
			}
		}
		if (!com.projectsevenhavens.ability.util.Stamina.spendForAction(this, "Wall")) return;
		long duration = BloodRules.grip_lease(getConfig().getLong("Abilities.Earth.EarthArmor.WallDuration", BloodTuning.Read_Earth_EarthArmor_WallDuration));
		var installed = new java.util.ArrayList<TempBlock>(cells.size());
        boolean complete = false;
        try {
            for (Block cell : cells) {
                var gate590 = BloodGate.EarthArmor_raiseWall_gate1.observe(wallCellAvailable(cell));
                if (gate590.probe == 2) gate590 = gate590.observe(isRemoved());
                if (gate590.accept()) return;
                TempBlock wall = new TempBlock(cell, wallData, duration, this);
                var layers = TempBlock.getAll(cell);
                var liveBranch289 = BloodGate.EarthArmor_raiseWall_branch1.observe(layers != null);
                if (liveBranch289.probe == 2) liveBranch289 = liveBranch289.observe(layers.contains(wall));
                if (liveBranch289.accept()) installed.add(wall);
                var gate591 = BloodGate.EarthArmor_raiseWall_gate2.observe(isRemoved());
                if (gate591.probe == 2) gate591 = gate591.observe(wall.isExposed());
                if (gate591.accept()) return;
            }
            if (installed.stream().anyMatch(wall -> !wall.isExposed())) return;
            installed.forEach(EarthLayers::settled);
            // Each paid wall expires independently of the wearable armor.
            complete = true;
        } finally {
            if (!complete) for (TempBlock wall : installed.reversed()) EarthLayers.retire(wall);
        }
        nextWallTick = BloodRules.tunnels_wall(getRunningTicks(), getConfig().getLong("Abilities.Earth.EarthArmor.WallCooldown", BloodTuning.Read_Earth_EarthArmor_WallCooldown));
		player.getWorld().playSound(player.getLocation(), Sound.BLOCK_STONE_PLACE, .8f, .7f);
	}

	public void click() {
		var decision371 = BloodGate.EarthArmor_click_decision1.observe(formed);
		if (decision371.probe == 2) decision371 = decision371.observe(isRemoved());
		if (decision371.probe == 3) decision371 = decision371.observe(canBend());
		if (decision371.probe == 4) decision371 = decision371.observe(TempArmor.getVisibleTempArmor(player) == armor);
		boolean equipped = decision371.accept();
		switch (BloodRules.grip_click(equipped, equipped && player.isSneaking(), getRunningTicks(), nextWallTick)) {
			case -1 -> { bPlayer.addCooldown(this); remove(); }
			case 1 -> raiseWall();
		}
	}

	private boolean canBend() {
		List<String> disabled = ConfigManager.ownerSettings().getStringList("Properties.DisabledWorlds");
		Location at = player.getLocation();
		var decision372 = BloodGate.EarthArmor_canBend_decision1.observe(player.isOnline());
		if (decision372.probe == 2) decision372 = decision372.observe(player.isDead());
		if (decision372.probe == 3) decision372 = decision372.observe(EarthInput.bound(player, castSlot, getName()));
		if (decision372.probe == 4) decision372 = decision372.observe(bPlayer.isOnCooldown("EarthArmor"));
		if (decision372.probe == 5) decision372 = decision372.observe(bPlayer.canBind(this));
		boolean live = decision372.accept();
		var decision373 = BloodGate.EarthArmor_canBend_decision2.observe(live);
		if (decision373.probe == 2) decision373 = decision373.observe(getPlayer() == null);
		if (decision373.probe == 3) decision373 = decision373.observe(getLocation() == null);
		if (decision373.probe == 4) decision373 = decision373.observe(getLocation().getWorld().equals(player.getWorld()));
		if (decision373.probe == 5) decision373 = decision373.observe(disabled == null);
		if (decision373.probe == 6) decision373 = decision373.observe(disabled.contains(player.getWorld().getName()));
		boolean world = decision373.accept();
		var decision374 = BloodGate.EarthArmor_canBend_decision3.observe(world);
		if (decision374.probe == 2) decision374 = decision374.observe(Commands.isToggledForAll);
		if (decision374.probe == 3) decision374 = decision374.observe(bPlayer.isToggled());
		if (decision374.probe == 4) decision374 = decision374.observe(bPlayer.isElementToggled(getElement()));
		boolean toggled = decision374.accept();
		var decision375 = BloodGate.EarthArmor_canBend_decision4.observe(BloodRules.grip_enabled(live, world, toggled, toggled && player.getGameMode() == GameMode.SPECTATOR));
		if (decision375.probe == 2) decision375 = decision375.observe(RegionProtection.isRegionProtected(player, at, getName()));
		return decision375.accept();
	}

	@Override
	public String getName() {
		return "EarthArmor";
	}

	@Override
	public Location getLocation() {
		return this.headBlockLocation;
	}

	@Override
	public long getCooldown() {
		return this.cooldown;
	}

	@Override
	public boolean isSneakAbility() {
		return this.player != null;
	}

	@Override
	public boolean isHarmlessAbility() {
		return com.projectsevenhavens.util.BloodCatalog.EarthArmor.isHarmlessAbility;
	}

	public boolean isFormed() {
		return this.formed;
	}

	public void setFormed(final boolean formed) {
		this.formed = formed;
	}

	public Material getHeadMaterial() {
		return this.headMaterial;
	}

	public void setHeadMaterial(final Material material) {
		this.headMaterial = material;
	}

	public Material getLegsMaterial() {
		return this.legsMaterial;
	}

	public void setLegsMaterial(final Material material) {
		this.legsMaterial = material;
	}

	public double getSelectRange() {
		return this.selectRange;
	}

	public void setSelectRange(final double selectRange) {
		this.selectRange = selectRange;
	}

	public long getInterval() {
		return this.interval;
	}

	public void setInterval(final long interval) {
		this.interval = interval;
	}

	@Override
	public Block getSourceBlock() { return getHeadBlock(); }

	public Block getHeadBlock() {
		return this.headBlock;
	}

	public void setHeadBlock(final Block headBlock) {
		this.headBlock = headBlock;
	}

	public Block getLegsBlock() {
		return this.legsBlock;
	}

	public void setLegsBlock(final Block legsBlock) {
		this.legsBlock = legsBlock;
	}

	public Location getHeadBlockLocation() {
		return this.headBlockLocation;
	}

	public void setHeadBlockLocation(final Location headBlockLocation) {
		this.headBlockLocation = headBlockLocation;
	}

	public Location getLegsBlockLocation() {
		return this.legsBlockLocation;
	}

	public void setLegsBlockLocation(final Location legsBlockLocation) {
		this.legsBlockLocation = legsBlockLocation;
	}

	public void setCooldown(final long cooldown) {
		this.cooldown = cooldown;
	}

	public double getGoldHearts() {
		return this.goldHearts;
	}

	public int getMaxGoldHearts() {
		return this.maxGoldHearts;
	}

	public void setGoldHearts(final double goldHearts) {
		this.goldHearts = goldHearts;
	}

	public void setMaxGoldHearts(final int maxGoldHearts) {
		this.maxGoldHearts = maxGoldHearts;
	}

}
