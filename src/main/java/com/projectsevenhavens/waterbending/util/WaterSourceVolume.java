package com.projectsevenhavens.waterbending.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.util.SourceFocus;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;

/** Plans one physical draw and commits every required finite cell together. */
public final class WaterSourceVolume {
    private static final Set<String> RECOVERED_CONSUMERS = Set.of("HealingWaters", "Surge", "Torrent",
            "OctopusForm", "WaterArms", "IceBullet", "IceSpike", "IceSpikeBlast", "WaterManipulation",
            "IceBlast", "IceShelf", "Stream", "Whip", "WaterControl");
    private record Recovered(Player owner, UUID world, long until) {}
    private static final Map<UUID, Recovered> RECOVERED = new HashMap<>();
    private record Portable(Player owner, UUID world, Recovered portion) {}
    private static final Map<WaterAbility, Portable> CLAIMS = new java.util.WeakHashMap<>();
    private static final Set<UUID> TRANSFERRING = new HashSet<>();
    private record Shortfall(String ability, int available, int required, long tick) {}
    private static final Map<Player, Shortfall> SHORT_DRAWS = new java.util.WeakHashMap<>();

    /** Translate a catalog budget once. Actual draw and canDraw arguments are already physical cells. */
    public static int finiteUnits(int base) {
        int cells = BloodRules.vine_units(base);
        if (cells < 0) throw new IllegalArgumentException("Invalid finite water budget");
        return cells;
    }

    public static final int RING_UNITS = finiteUnits(8);
    public static final int LARGE_DRAW_UNITS = finiteUnits(12);

	private WaterSourceVolume() {}

	/** A held selection cannot be replaced by a different cast's identical-looking layer. */
	public record Selection(Block source, org.bukkit.block.data.BlockData data, TempBlock layer) {
		public static Selection capture(Block source) {
			return new Selection(source, source.getBlockData(), TempBlock.get(source));
		}

		/** Only the original, still-exposed ice cell may be crossed while lifting a paid draw. */
		public boolean matchesIce(Block block) {
			var policy = BloodGate.WaterSourceVolume_matchesIce;
			while (policy.probe > 0) {
			    policy = policy.observe(switch (policy.probe) {
			        case 1 -> isIceMaterial(data.getMaterial());
			        case 2 -> matches(block);
			        default -> throw new IllegalStateException("Unknown cast observation");
			    });
			}
			return policy.accept();
		}

		public boolean matches(Block block) {
			return source.equals(block) && source.getWorld().isChunkLoaded(source.getX() >> 4, source.getZ() >> 4)
					&& TempBlock.get(source) == layer && (layer == null ? !TempBlock.hasRecoveryRecord(source) : layer.isExposed())
					&& data.equals(source.getBlockData());
		}
	}

    /** Retire one owned layer, even if another cast has since covered it. */
    public static void releaseLayer(TempBlock lease) {
        var gate3083 = BloodGate.WaterSourceVolume_releaseLayer_gate1.observe(lease == null);
        if (gate3083.probe == 2) gate3083 = gate3083.observe(lease.isReverted());
        if (gate3083.probe == 3) gate3083 = gate3083.observe(lease.forgetIfExternallyChanged());
        if (gate3083.accept()) return;
        var layers = TempBlock.getAll(lease.getBlock());
        var liveBranch814 = BloodGate.WaterSourceVolume_releaseLayer_branch1.observe(layers != null);
        if (liveBranch814.probe == 2) liveBranch814 = liveBranch814.observe(layers.contains(lease));
        if (liveBranch814.accept()) lease.revertBlock();
    }

    public static boolean canDraw(WaterAbility ability, Block source, int units) {
        return canDraw(ability, source, units, true);
    }

    public static boolean canDraw(WaterAbility ability, Block source, int units, boolean preserveMatching) {
        return checkDraw(ability, source, units, preserveMatching, false);
    }

    /** A fresh selection may change material. A held selection keeps its exact snapshot. */
    public static Block followUp(WaterAbility owner, Block selected, double range, int units) {
        return followUp(owner, selected, range, units, cell -> true);
    }

    public static Block followUp(WaterAbility owner, Block selected, double range, int units,
            java.util.function.Predicate<Block> accepts) {
        Player player = owner.getPlayer();
        if (!DynamicSources.armed(player, owner.getName())) return selected;
        // A fresh mark takes priority. A cached mark must still cover the whole draw.
        if (selected != null) {
            boolean previous = DynamicSources.lastSource(player, selected);
            boolean aimed = selected.equals(BlockSource.aimed(player, range));
            int action = BloodRules.aqua_follow(aimed, previous);
            var gate3084 = BloodGate.WaterSourceVolume_followUp_gate1.observe(action == 2);
            if (gate3084.probe == 2) gate3084 = gate3084.observe(action == 1);
            if (gate3084.probe == 3) gate3084 = gate3084.observe(accepts.test(selected));
            if (gate3084.probe == 4) gate3084 = gate3084.observe(canDraw(owner, selected, units));
            if (gate3084.accept()) return selected;
        }
        // Try other eligible materials without combining unrelated partial draws.
        Block next = DynamicSources.next(owner, range, 12, cell -> accepts.test(cell) && canDraw(owner, cell, units));
        return next != null ? next : selected;
    }

    /** Give feedback only for the player's selection, never for a background validity check. */
    public static boolean canSelect(WaterAbility ability, Block source, int units) {
        return checkDraw(ability, source, units, true, true);
    }

    public static boolean canFeed(CoreAbility ability, Block source) {
        return checkDraw(ability, source, 1, false, false);
    }

    private static boolean checkDraw(CoreAbility ability, Block source, int units, boolean preserveMatching, boolean notify) {
        var decision1462 = BloodGate.WaterSourceVolume_checkDraw_decision1.observe(BloodRules.liquid_units(units));
        if (decision1462.probe == 2) decision1462 = decision1462.observe(usable(ability, source));
        if (decision1462.accept()) return false;
        int kind = drawKind(ability, source, source.getType(), preserveMatching);
        int request = BloodRules.liquid_volume(units, kind, -1, notify);
        if (request == BloodRules.LIQUID_OP_KEEP) return true;
        int available = request == BloodRules.LIQUID_OP_RELEASE
                ? IceDraw.plan(ability, source, units).size() : plan(ability, source, units).size();
        int result = BloodRules.liquid_volume(units, kind, available, notify);
        if (result == BloodRules.LIQUID_OP_SHORT) shortDraw(ability, source, available, units);
        return result == BloodRules.LIQUID_OP_PAYMENT;
    }

    /** Appearance only. The block's origin determines its supply. */
    public static boolean isIceMaterial(Material type) {
        var policy = BloodGate.WaterSourceVolume_isIceMaterial;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> type == Material.ICE;
                case 2 -> type == Material.PACKED_ICE;
                case 3 -> type == Material.BLUE_ICE;
                case 4 -> type == Material.FROSTED_ICE;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean reusableIce(Block block) {
        var policy = BloodGate.WaterSourceVolume_reusableIce;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> block != null;
                case 2 -> IceOrigin.isNatural(block);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** A cast may leave or build over its own extracted cell, never a foreign air layer. */
    public static boolean spentIce(WaterAbility ability, Block block) {
        TempBlock layer = TempBlock.get(block);
        var decision1463 = BloodGate.WaterSourceVolume_spentIce_decision1.observe(layer != null);
        if (decision1463.probe == 2) decision1463 = decision1463.observe(layer.getAbility().orElse(null) == ability);
        if (decision1463.probe == 3) decision1463 = decision1463.observe(layer.isExposed());
        if (decision1463.probe == 4) decision1463 = decision1463.observe(block.getType().isAir());
        if (decision1463.probe == 5) decision1463 = decision1463.observe(isIceMaterial(layer.getState().getType()));
        return decision1463.accept();
    }

    public static boolean isFinite(WaterAbility ability, Block source) {
        return isFinite(ability, source, true);
    }

    public static boolean isFinite(WaterAbility ability, Block source, boolean preserveMatching) {
        return finite(ability, source, preserveMatching);
    }

    private static boolean finite(CoreAbility ability, Block source, boolean preserveMatching) {
        if (source == null) return false;
        int kind = drawKind(ability, source, source.getType(), preserveMatching);
        var decision1464 = BloodGate.WaterSourceVolume_finite_decision1.observe(kind == 1);
        if (decision1464.probe == 2) decision1464 = decision1464.observe(kind == 3);
        return decision1464.accept();
    }

    /** 0 renewable, 1 finite ice, 2 natural ice, 3 finite draining patch. */
    private static int drawKind(CoreAbility ability, Block source, Material type, boolean preserveMatching) {
        boolean solidIce = isIceMaterial(type);
        var decision1465 = BloodGate.WaterSourceVolume_drawKind_decision1.observe(solidIce);
        if (decision1465.probe == 2) decision1465 = decision1465.observe(TempBlock.isTempBlock(source));
        boolean temporary = decision1465.accept();
        var decision1466 = BloodGate.WaterSourceVolume_drawKind_decision2.observe(solidIce);
        if (decision1466.probe == 2) decision1466 = decision1466.observe(temporary);
        if (decision1466.probe == 3) decision1466 = decision1466.observe(reusableWater(source));
        boolean reusable = decision1466.accept();
        var decision1467 = BloodGate.WaterSourceVolume_drawKind_decision3.observe(preserveMatching);
        if (decision1467.probe == 2) decision1467 = decision1467.observe(solidIce);
        if (decision1467.probe == 3) decision1467 = decision1467.observe(temporary);
        if (decision1467.probe == 4) decision1467 = decision1467.observe(reusable);
        boolean matching = decision1467.accept();
        var decision1468 = BloodGate.WaterSourceVolume_drawKind_decision4.observe(matching);
        if (decision1468.probe == 2) decision1468 = decision1468.observe(ability.getElement() == Element.ICE);
        boolean frozen = decision1468.accept();
        var decision1469 = BloodGate.WaterSourceVolume_drawKind_decision5.observe(matching);
        if (decision1469.probe == 2) decision1469 = decision1469.observe(ability.getElement() == Element.PLANT);
        boolean organic = decision1469.accept();
        return BloodRules.draw_volume(solidIce, solidIce && reusableIce(source), temporary, reusable, preserveMatching,
                frozen && ice(source), organic && plant(source), frozen, organic);
    }

    public static boolean reusableWater(Block source) {
        return source.getType() == Material.BUBBLE_COLUMN || source.getType() == Material.WATER
                && source.getBlockData() instanceof Levelled water && water.getLevel() == 0;
    }

    public static boolean draw(WaterAbility ability, Block source, int units, BooleanSupplier commit) {
        return draw(ability, source, units, true, commit);
    }

    public static boolean draw(WaterAbility ability, Block source, int units, boolean preserveMatching,
            BooleanSupplier commit) {
        return drawVolume(ability, source, units, preserveMatching, commit);
    }

    /** Team casts pay for one physical cell with the ordinary Water rules. */
    public static boolean feed(CoreAbility ability, Block source, BooleanSupplier commit) {
        return drawVolume(ability, source, 1, false, commit);
    }

    private static boolean drawVolume(CoreAbility ability, Block source, int units, boolean preserveMatching,
            BooleanSupplier commit) {
        var decision1470 = BloodGate.WaterSourceVolume_drawVolume_decision1.observe(Bukkit.isPrimaryThread());
        if (decision1470.probe == 2) decision1470 = decision1470.observe(BloodRules.liquid_units(units));
        if (decision1470.probe == 3) decision1470 = decision1470.observe(usable(ability, source));
        if (decision1470.accept()) return false;
        Material original = source.getType();
        boolean drawn;
        boolean dryingPatch = false;
        int kind = drawKind(ability, source, original, preserveMatching);
        if (kind == 1) {
            var cells = IceDraw.plan(ability, source, units);
            if (BloodRules.liquid_volume(units, kind, cells.size(), true) != BloodRules.LIQUID_OP_PAYMENT) {
                shortDraw(ability, source, cells.size(), units);
                return false;
            }
            drawn = IceDraw.consume(ability, cells, commit);
        } else if (kind == 2 || kind == 0) {
            // Even a renewable draw must still own its selection after payment callbacks.
            Selection selected = Selection.capture(source);
            var decision1471 = BloodGate.WaterSourceVolume_drawVolume_decision2.observe(kind == 0 || allowed(ability, ability.getPlayer()));
            if (decision1471.probe == 2) decision1471 = decision1471.observe(ability.isRemoved());
            if (decision1471.probe == 3) decision1471 = decision1471.observe(selected.matches(source));
            if (decision1471.probe == 4) decision1471 = decision1471.observe(kind == 0 || reusableIce(source));
            if (decision1471.probe == 5) decision1471 = decision1471.observe(commit.getAsBoolean());
            if (decision1471.probe == 6) decision1471 = decision1471.observe(ability.isRemoved());
            if (decision1471.probe == 7) decision1471 = decision1471.observe(selected.matches(source));
            if (decision1471.probe == 8) decision1471 = decision1471.observe(usable(ability, source));
            if (decision1471.probe == 9) decision1471 = decision1471.observe(selected.matches(source));
            if (decision1471.probe == 10) decision1471 = decision1471.observe(drawKind(ability, source, original, preserveMatching) == kind);
            drawn = decision1471.accept();
        } else {
            List<Block> cells = plan(ability, source, units);
            if (BloodRules.liquid_volume(units, kind, cells.size(), true) != BloodRules.LIQUID_OP_PAYMENT) {
                shortDraw(ability, source, cells.size(), units);
                return false;
            }
            dryingPatch = true;
            drawn = PlantRegrowth.drainAll(ability, cells, false, commit);
        }
        int outcome = BloodRules.liquid_drawn(drawn, dryingPatch, ability instanceof WaterAbility, units);
        var effectGate579 = BloodGate.WaterSourceVolume_drawVolume_effect1.observe(outcome == BloodRules.LIQUID_OP_RELEASE);
        if (effectGate579.probe == 2) effectGate579 = effectGate579.observe(outcome == BloodRules.LIQUID_OP_BOTH);
        if (effectGate579.accept())
            SourceFocus.release(ability.getPlayer(), source);
        var effectGate580 = BloodGate.WaterSourceVolume_drawVolume_effect2.observe(outcome == BloodRules.LIQUID_OP_REMEMBER);
        if (effectGate580.probe == 2) effectGate580 = effectGate580.observe(outcome == BloodRules.LIQUID_OP_BOTH);
        if (effectGate580.accept())
            DynamicSources.remember(ability, source, original);
        return outcome != 0;
    }

    /** Notify once on a failed player gesture, after all permitted source fallbacks have failed. */
    public static void missingSource(WaterAbility ability, double range) {
        explainPlantAccess(ability, range);
        shortDraw(ability, null);
    }

    /** Explain a failed source gesture without granting a subelement or overriding a successful fallback. */
    public static void explainPlantAccess(WaterAbility ability, double range) {
        Player player = ability.getPlayer();
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        var gate3085 = BloodGate.WaterSourceVolume_explainPlantAccess_gate1.observe(profile == null);
        if (gate3085.probe == 2) gate3085 = gate3085.observe(profile.canPlantbend());
        if (gate3085.probe == 3) gate3085 = gate3085.observe(allowed(ability, player));
        if (gate3085.probe == 4) gate3085 = gate3085.observe(ability.getName().equals(profile.getBoundAbilityName()));
        if (gate3085.probe == 5) gate3085 = gate3085.observe(ability instanceof com.projectsevenhavens.ability.ComboAbility);
        if (gate3085.probe == 6) gate3085 = gate3085.observe(ability.isStarted());
        if (gate3085.probe == 7) gate3085 = gate3085.observe(ability.isRemoved());
        if (gate3085.accept()) return;
        Block hit = BlockSource.aimed(player, range);
        var gate3086 = BloodGate.WaterSourceVolume_explainPlantAccess_gate2.observe(hit != null);
        if (gate3086.probe == 2) gate3086 = gate3086.observe(plant(hit));
        if (gate3086.probe == 3) gate3086 = gate3086.observe(BlockSource.permitted(player, hit));
        if (gate3086.probe == 4) gate3086 = gate3086.observe(TempBlock.isTempBlock(hit));
        if (gate3086.probe == 5) gate3086 = gate3086.observe(TempBlock.hasRecoveryRecord(hit));
        if (gate3086.probe == 6) gate3086 = gate3086.observe(RegionProtection.isRegionProtected(ability, hit.getLocation()));
        if (gate3086.probe == 7) gate3086 = gate3086.observe(WaterAbility.isSource(player, hit));
        if (gate3086.accept()) {
            ChatUtil.sendActionBar(UiColors.hint(ability.getElement().getColor(), ability.getName(), UiColors.WARNING, "Plantbending required for this source"), player);
        }
    }

    public static void shortDraw(WaterAbility ability, Block source) {
        shortDraw(ability, source, 0, 0);
    }

    private static void shortDraw(CoreAbility ability, Block source, int available, int required) {
        Player player = ability.getPlayer();
        var gate3087 = BloodGate.WaterSourceVolume_shortDraw_gate1.observe(player == null);
        if (gate3087.probe == 2) gate3087 = gate3087.observe(allowed(ability, player));
        if (gate3087.accept()) return;
        var rim = source == null ? player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(.8))
                : source.getLocation().add(.5, 1.15, .5);
        var gate3088 = BloodGate.WaterSourceVolume_shortDraw_gate2.observe(rim.getWorld() != player.getWorld());
        if (gate3088.probe == 2) gate3088 = gate3088.observe(rim.getBlockY() < player.getWorld().getMinHeight());
        if (gate3088.probe == 3) gate3088 = gate3088.observe(rim.getBlockY() >= player.getWorld().getMaxHeight());
        if (gate3088.probe == 4) gate3088 = gate3088.observe(!player.getWorld().isChunkLoaded(rim.getBlockX() >> 4, rim.getBlockZ() >> 4));
        if (gate3088.probe == 5) gate3088 = gate3088.observe(RegionProtection.isRegionProtected(ability, rim));
        if (gate3088.accept()) return;
        long now = CoreAbility.getCurrentTick();
        Shortfall last = SHORT_DRAWS.get(player);
        var decision1472 = BloodGate.WaterSourceVolume_shortDraw_decision1.observe(source != null);
        if (decision1472.probe == 2) decision1472 = decision1472.observe(required > 0);
        boolean selected = decision1472.accept();
        var decision1473 = BloodGate.WaterSourceVolume_shortDraw_decision2.observe(selected);
        if (decision1473.probe == 2) decision1473 = decision1473.observe(isIceMaterial(source.getType()));
        boolean frozen = decision1473.accept();
        int hint = BloodRules.draw_feedback(now, last == null ? 0 : last.tick(),
                last != null && last.ability().equals(ability.getName()), last == null ? 0 : last.available(),
                last == null ? 0 : last.required(), available, required, selected, frozen, selected && !frozen && plant(source));
        if (hint < 0) return;
        SHORT_DRAWS.put(player, new Shortfall(ability.getName(), available, required, now));
        if (hint == 1) {
            ChatUtil.sendActionBar(ability.getElement().getColor() + ability.getName() + UiColors.DOT
                    + UiColors.WARNING + available + "/" + required + " nearby ice blocks" + UiColors.DOT
                    + UiColors.TEXT + "Try a larger patch or natural ice", player);
        } else if (hint == 2) {
            ChatUtil.sendActionBar(ability.getElement().getColor() + ability.getName() + UiColors.DOT
                    + UiColors.WARNING + available + "/" + required + " nearby plant blocks" + UiColors.DOT
                    + UiColors.TEXT + "Try a denser patch or water", player);
        }
        if (source != null) SourceFocus.water(player, source, source.getType(), 6);
    }

    static boolean usable(CoreAbility ability, Block source) {
        Player player = ability.getPlayer();
        var gate3089 = BloodGate.WaterSourceVolume_usable_gate1.observe(player == null);
        if (gate3089.probe == 2) gate3089 = gate3089.observe(WaterAbility.isSource(player, source));
        if (gate3089.accept()) return false;
        Selection selected = Selection.capture(source);
        var decision1474 = BloodGate.WaterSourceVolume_usable_decision1.observe(RegionProtection.isRegionProtected(ability, source.getLocation()));
        if (decision1474.probe == 2) decision1474 = decision1474.observe(ability.isRemoved());
        if (decision1474.probe == 3) decision1474 = decision1474.observe(player.getWorld() == source.getWorld());
        if (decision1474.probe == 4) decision1474 = decision1474.observe(selected.matches(source));
        return decision1474.accept();
    }

    record Offset(int x, int y, int z) {}

    private static final int[] DRAW_ROWS = new int[7 * 5 * 7 * 4];
    static final List<Offset> DRAW_OFFSETS = offsets();

    static int[] drawCells(Block origin) {
        var world = origin.getWorld();
        int[] rows = DRAW_ROWS.clone();
        int end = BloodRules.liquid_cells(origin.getX(), origin.getY(), origin.getZ(), world.getMinHeight(),
                world.getMaxHeight(), new int[1], rows, rows.length);
        return end == rows.length ? rows : java.util.Arrays.copyOf(rows, end);
    }

    private static List<Offset> offsets() {
        int[] rows = DRAW_ROWS;
        int n = BloodRules.vine_offsets(false, rows);
        if (n != rows.length / 4) throw new IllegalStateException("Incomplete draw offsets");
        var result = new ArrayList<Offset>(n);
        for (int i = 0; i < n * 4; i += 4) result.add(new Offset(rows[i], rows[i+1], rows[i+2]));
        return List.copyOf(result);
    }

    private static List<Block> plan(CoreAbility ability, Block selected, int units) {
        Block source = PlantRegrowth.rootOf(selected);
        var cells = new ArrayList<Block>(units);
        var seen = new HashSet<Block>();
        Selection anchor = Selection.capture(selected);
        if (!PlantRegrowth.canDrain(ability, source) || !anchor.matches(selected)) return cells;
        Selection[] checked = new Selection[units];
        var world = source.getWorld();
        var bounds = source.getWorld();
        int[] rows = DRAW_ROWS.clone();
        int end = BloodRules.feeding_patch(source.getX(), source.getY(), source.getZ(), bounds.getMinHeight(),
                bounds.getMaxHeight(), units, new int[1], rows);
        candidates: for (int i = 0; i < end; i += 4) {
            if (!world.isChunkLoaded(rows[i] >> 4, rows[i+2] >> 4)) continue;
            Block cell = PlantRegrowth.rootOf(world.getBlockAt(rows[i], rows[i+1], rows[i+2]));
            for (int ops = rows[cells.size()*4+3]; ops != 0; ops >>>= 4) {
                switch (ops & 15) {
                    case BloodRules.FEEDING_OP_UNIQUE -> { if (!seen.add(cell)) continue candidates; }
                    case BloodRules.FEEDING_OP_KIND -> { if (!sameKind(source, cell)) continue candidates; }
                    case BloodRules.FEEDING_OP_FINITE -> { if (!finite(ability, cell, false)) continue candidates; }
                    case BloodRules.FEEDING_OP_USABLE -> { if (!usable(ability, cell)) continue candidates; }
                    case BloodRules.FEEDING_OP_DRAIN -> {
                        checked[cells.size()] = Selection.capture(cell);
                        if (!PlantRegrowth.canDrain(ability, cell)) continue candidates;
                    }
                    case BloodRules.FEEDING_OP_TAKE -> cells.add(cell);
                    case BloodRules.FEEDING_OP_FINISH -> {
                        cells.add(cell);
                        // Later protection callbacks may have swapped a previously accepted root.
                        // Never let drainAll snapshot the replacement as if we had selected it.
                        if (!cells.getFirst().equals(source) || !anchor.matches(selected)) return List.of();
                        for (Selection claim : checked) if (!claim.matches(claim.source())) return List.of();
                        return cells;
                    }
                    default -> throw new IllegalStateException("Unknown source check");
                }
            }
        }
        return cells;
    }

    private static boolean sameKind(Block source, Block cell) {
        if (plant(source)) return plant(cell);
        if (ice(source)) return ice(cell);
        return source.getType() == cell.getType();
    }

    private static boolean plant(Block block) {
        return WaterAbility.isPlantSource(block.getType());
    }

    private static boolean ice(Block block) {
        var policy = BloodGate.WaterSourceVolume_ice;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> WaterAbility.isIce(block.getType());
                case 2 -> WaterAbility.isSnow(block.getType());
                case 3 -> block.getType() == Material.POWDER_SNOW_CAULDRON;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean hasRecovered(WaterAbility ability) {
        if (!RECOVERED_CONSUMERS.contains(ability.getName())) return false;
        Player player = ability.getPlayer();
        var decision1475 = BloodGate.WaterSourceVolume_hasRecovered_decision1.observe(allowed(ability, player));
        if (decision1475.probe == 2) decision1475 = decision1475.observe(hasRecovered(player));
        return decision1475.accept();
    }

    /** Selection consumes the recovered claim, never a bottle. Cancellation cannot reissue a claim. */
    public static boolean selectPortable(WaterAbility ability) {
        if (!Bukkit.isPrimaryThread()) return false;
        boolean permitted = RECOVERED_CONSUMERS.contains(ability.getName());
        var decision1476 = BloodGate.WaterSourceVolume_selectPortable_decision1.observe(permitted);
        if (decision1476.probe == 2) decision1476 = decision1476.observe(ability.isRemoved());
        boolean removed = decision1476.accept();
        if (!BloodRules.liquid_reserve(permitted, removed, permitted && !removed && CLAIMS.containsKey(ability))) return false;
        Player player = ability.getPlayer();
        var liveBranch815 = BloodGate.WaterSourceVolume_selectPortable_branch1.observe(player == null);
        if (liveBranch815.probe == 2) liveBranch815 = liveBranch815.observe(TRANSFERRING.add(player.getUniqueId()));
        if (liveBranch815.accept()) return false;
        try {
            var gate3090 = BloodGate.WaterSourceVolume_selectPortable_gate1.observe(allowed(ability, player));
            if (gate3090.probe == 2) gate3090 = gate3090.observe(ability.isRemoved());
            if (gate3090.accept()) return false;
            Recovered portion = hasRecovered(player) ? RECOVERED.remove(player.getUniqueId()) : null;
            if (BloodRules.liquid_claim(portion != null,
                    portion == null && WaterReturn.firstWaterBottle(player.getInventory()) >= 0, false) == 0) return false;
            CLAIMS.put(ability, new Portable(player, player.getWorld().getUID(), portion));
            return true;
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    /** Immediate-use compatibility entry point. Held casts select and spend in separate phases. */
    public static boolean useRecovered(WaterAbility ability, BooleanSupplier commit) {
        var policy = BloodGate.WaterSourceVolume_useRecovered;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> hasRecovered(ability);
                case 2 -> selectPortable(ability);
                case 3 -> usePortable(ability, commit);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean owns(WaterAbility ability, Portable claim) {
        var policy = BloodGate.WaterSourceVolume_owns;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> claim != null;
                case 2 -> ability.getPlayer() == claim.owner();
                case 3 -> ability.isRemoved();
                case 4 -> claim.world().equals(claim.owner().getWorld().getUID());
                case 5 -> allowed(ability, claim.owner());
                case 6 -> claim.portion() == null;
                case 7 -> valid(claim.owner(), claim.portion());
                // A region hook can redirect or retire a cast before the bottle is spent.
                case 8 -> CLAIMS.get(ability) == claim && !ability.isRemoved()
                        && ability.getPlayer() == claim.owner() && claim.owner().isOnline() && !claim.owner().isDead()
                        && claim.world().equals(claim.owner().getWorld().getUID());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean available(WaterAbility ability) {
        Portable claim = CLAIMS.get(ability);
        if (!owns(ability, claim)) return false;
        boolean recovered = claim.portion() != null;
        return BloodRules.liquid_claim(recovered,
                !recovered && WaterReturn.firstWaterBottle(claim.owner().getInventory()) >= 0, false) != 0;
    }

    public static void releasePortable(WaterAbility ability) {
        CLAIMS.remove(ability);
    }

    public static boolean usePortable(WaterAbility ability, BooleanSupplier payment) {
        if (!Bukkit.isPrimaryThread()) return false;
        Portable claim = CLAIMS.get(ability);
        var liveBranch816 = BloodGate.WaterSourceVolume_usePortable_branch1.observe(claim == null);
        if (liveBranch816.probe == 2) liveBranch816 = liveBranch816.observe(TRANSFERRING.add(claim.owner().getUniqueId()));
        if (liveBranch816.accept()) return false;
        try {
            if (!owns(ability, claim)) return false;
            BooleanSupplier commit = () -> payment.getAsBoolean() && owns(ability, claim);
            int route = BloodRules.liquid_claim(claim.portion() != null, false, true);
            return route == BloodRules.LIQUID_OP_PORTION ? commit.getAsBoolean() : WaterReturn.drawBottle(claim.owner(), commit);
        } finally {
            CLAIMS.remove(ability, claim);
            TRANSFERRING.remove(claim.owner().getUniqueId());
        }
    }

    /** The caller surrenders one surviving draw. Prefer a plain container, then a short-lived portion. */
    public static boolean recover(WaterAbility ability, BooleanSupplier surviving) {
        return recover(ability, ability.getPlayer(), surviving);
    }

    /** Redirected IceSpike still owes the surviving draw to its original owner. */
    public static boolean recover(WaterAbility ability, Player player, BooleanSupplier surviving) {
        return recover(ability, player, surviving, true);
    }

    /**
     * Surge finishes before its terrain is released. Only an actual water draw can fill a bottle
     * from the exposed endpoint. It can never create a stored portion from terrain.
     */
    public static boolean recallSurge(WaterAbility ability, Selection source, boolean portable, Location point) {
        var gate3091 = BloodGate.WaterSourceVolume_recallSurge_gate1.observe(Bukkit.isPrimaryThread());
        if (gate3091.probe == 2) gate3091 = gate3091.observe(source == null);
        if (gate3091.probe == 3) gate3091 = gate3091.observe(ability.isStarted());
        if (gate3091.probe == 4) gate3091 = gate3091.observe(ability.isRemoved());
        if (gate3091.probe == 5) gate3091 = gate3091.observe(BlockSource.loaded(point));
        if (gate3091.probe == 6) gate3091 = gate3091.observe(point.getWorld() != ability.getPlayer().getWorld());
        if (gate3091.probe == 7) gate3091 = gate3091.observe(point.getWorld() != source.source().getWorld());
        if (gate3091.accept()) return false;
        Location end = point.clone();
        var decision1477 = BloodGate.WaterSourceVolume_recallSurge_decision1.observe(portable);
        if (decision1477.probe == 2) decision1477 = decision1477.observe(source.data().getMaterial() == Material.WATER);
        boolean water = decision1477.accept();
        var decision1478 = BloodGate.WaterSourceVolume_recallSurge_decision2.observe(water);
        if (decision1478.probe == 2) decision1478 = decision1478.observe(source.layer() != null);
        boolean layered = decision1478.accept();
        Selection endpoint = water && !layered ? Selection.capture(end.getBlock()) : null;
        boolean wet = endpoint != null && endpoint.data().getMaterial() == Material.WATER;
        int route = BloodRules.liquid_recall(portable, water, layered, wet,
                wet && (endpoint.layer() == null || endpoint.layer().getAbility().orElse(null) == ability));
        if (route == 0) return false;
        return recover(ability, ability.getPlayer(), () -> !ability.isRemoved()
                && !RegionProtection.isRegionProtected(ability, end) && !ability.isRemoved()
                && end.getWorld() == ability.getPlayer().getWorld() && BlockSource.loaded(end)
                && (route == BloodRules.LIQUID_OP_PORTION || endpoint.matches(end.getBlock())),
                route == BloodRules.LIQUID_OP_PORTION);
    }

    private static boolean recover(WaterAbility ability, Player player, BooleanSupplier surviving, boolean allowStored) {
        var gate3092 = BloodGate.WaterSourceVolume_recover_gate1.observe(Bukkit.isPrimaryThread());
        if (gate3092.probe == 2) gate3092 = gate3092.observe(player == null);
        if (gate3092.probe == 3) gate3092 = gate3092.observe(TRANSFERRING.add(player.getUniqueId()));
        if (gate3092.accept()) return false;
        var world = player.getWorld();
        try {
            boolean permitted = allowed(ability, player);
            int route = BloodRules.liquid_recover(allowStored,
                    permitted && allowStored && WaterReturn.hasContainer(player), permitted);
            if (route == 0) return false;
            BooleanSupplier surrender = () -> player.getWorld() == world && allowed(ability, player)
                    && surviving.getAsBoolean() && player.getWorld() == world && player.isOnline() && !player.isDead();
            if (route == BloodRules.LIQUID_OP_BOTTLE) return WaterReturn.refill(player, surrender);
            if (!hold(player, surrender)) return false;
            player.sendMessage(UiColors.POSITIVE + "Water recovered for your next water ability " + UiColors.WARNING + "(10 seconds).");
            return true;
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    static boolean offerRecovered(Player player, BooleanSupplier surviving) {
        var gate3093 = BloodGate.WaterSourceVolume_offerRecovered_gate1.observe(Bukkit.isPrimaryThread());
        if (gate3093.probe == 2) gate3093 = gate3093.observe(TRANSFERRING.add(player.getUniqueId()));
        if (gate3093.accept()) return false;
        try {
            return hold(player, surviving);
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    private static boolean hold(Player player, BooleanSupplier surviving) {
        var gate3094 = BloodGate.WaterSourceVolume_hold_gate1.observe(player.isDead());
        if (gate3094.probe == 2) gate3094 = gate3094.observe(player.isOnline());
        if (gate3094.accept()) return false;
        var candidates = List.copyOf(RECOVERED.entrySet());
        long[] entries = new long[Math.max(1, candidates.size() * 5)];
        int i = 0;
        for (var entry : candidates) {
            Recovered unit = entry.getValue();
            Player owner = unit.owner();
            boolean online = owner.isOnline();
            var decision1479 = BloodGate.WaterSourceVolume_hold_decision1.observe(online);
            if (decision1479.probe == 2) decision1479 = decision1479.observe(owner.isDead());
            boolean dead = decision1479.accept();
            entries[i++] = online ? 1 : 0;
            entries[i++] = dead ? 1 : 0;
            entries[i++] = online && !dead && unit.world().equals(owner.getWorld().getUID()) ? 1 : 0;
            entries[i++] = unit.until();
            entries[i++] = entry.getKey().equals(player.getUniqueId()) ? 1 : 0;
        }
        boolean room = BloodRules.draw_prune(CoreAbility.getCurrentTick(), entries);
        i = 0;
        for (var entry : candidates) {
            if (entries[i] == 0) RECOVERED.remove(entry.getKey(), entry.getValue());
            i += 5;
        }
        var gate3095 = BloodGate.WaterSourceVolume_hold_gate2.observe(room);
        if (gate3095.probe == 2) gate3095 = gate3095.observe(surviving.getAsBoolean());
        if (gate3095.accept()) return false;
        RECOVERED.put(player.getUniqueId(), new Recovered(player, player.getWorld().getUID(),
                BloodRules.liquid_lease(CoreAbility.getCurrentTick())));
        return true;
    }

    static boolean hasRecovered(Player player) {
        Recovered volume = RECOVERED.get(player.getUniqueId());
        if (valid(player, volume)) return true;
        if (volume != null) RECOVERED.remove(player.getUniqueId(), volume);
        return false;
    }

    static boolean consumeImmediate(Player player) {
        var gate3096 = BloodGate.WaterSourceVolume_consumeImmediate_gate1.observe(Bukkit.isPrimaryThread());
        if (gate3096.probe == 2) gate3096 = gate3096.observe(TRANSFERRING.add(player.getUniqueId()));
        if (gate3096.accept()) return false;
        try {
            var gate3097 = BloodGate.WaterSourceVolume_consumeImmediate_gate2.observe(player.isOnline());
            if (gate3097.probe == 2) gate3097 = gate3097.observe(player.isDead());
            if (gate3097.accept()) return false;
            if (hasRecovered(player)) return RECOVERED.remove(player.getUniqueId()) != null;
            return WaterReturn.drawBottle(player, () -> true);
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    public static void discardRecovered(Player player) {
        Recovered old = RECOVERED.get(player.getUniqueId());
        var liveBranch817 = BloodGate.WaterSourceVolume_discardRecovered_branch1.observe(old != null);
        if (liveBranch817.probe == 2) liveBranch817 = liveBranch817.observe(old.owner() == player);
        if (liveBranch817.accept()) RECOVERED.remove(player.getUniqueId(), old);
        CLAIMS.values().removeIf(claim -> claim.owner() == player);
        SHORT_DRAWS.remove(player);
    }

    public static void clearRecovered() {
        PlantRegrowth.clearDrying();
        CLAIMS.clear();
        TRANSFERRING.clear();
        RECOVERED.clear();
        SHORT_DRAWS.clear();
    }
    static boolean allowed(CoreAbility ability, Player player) {
        var policy = BloodGate.WaterSourceVolume_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player != null;
                case 2 -> player.isOnline();
                case 3 -> player.isDead();
                case 4 -> RegionProtection.isRegionProtected(player, player.getLocation(), ability);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean valid(Player player, Recovered volume) {
        if (volume == null) return false;
        boolean owner = volume.owner() == player;
        var decision1480 = BloodGate.WaterSourceVolume_valid_decision1.observe(owner);
        if (decision1480.probe == 2) decision1480 = decision1480.observe(player.isOnline());
        boolean online = decision1480.accept();
        var decision1481 = BloodGate.WaterSourceVolume_valid_decision2.observe(online);
        if (decision1481.probe == 2) decision1481 = decision1481.observe(player.isDead());
        boolean dead = decision1481.accept();
        return BloodRules.draw_recovered(owner, online, dead,
                online && !dead && volume.world().equals(player.getWorld().getUID()), volume.until(), CoreAbility.getCurrentTick());
    }
}
