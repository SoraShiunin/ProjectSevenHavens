package com.projectsevenhavens.waterbending.util;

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
        if (base < 1 || base > 64) throw new IllegalArgumentException("Invalid finite water budget");
        return base <= 3 ? base : base * 2;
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
			return isIceMaterial(data.getMaterial()) && matches(block);
		}

		public boolean matches(Block block) {
			return source.equals(block) && source.getWorld().isChunkLoaded(source.getX() >> 4, source.getZ() >> 4)
					&& TempBlock.get(source) == layer && (layer == null ? !TempBlock.hasRecoveryRecord(source) : layer.isExposed())
					&& data.equals(source.getBlockData());
		}
	}

    /** Retire one owned layer, even if another cast has since covered it. */
    public static void releaseLayer(TempBlock lease) {
        if (lease == null || lease.isReverted() || lease.forgetIfExternallyChanged()) return;
        var layers = TempBlock.getAll(lease.getBlock());
        if (layers != null && layers.contains(lease)) lease.revertBlock();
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
            if (aimed && !previous) return selected;
            if ((aimed || !previous) && accepts.test(selected) && canDraw(owner, selected, units)) return selected;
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
        if (units < 1 || units > 128 || !usable(ability, source)) return false;
        if (!finite(ability, source, preserveMatching)) return true;
        int available = isIceMaterial(source.getType()) ? IceDraw.plan(ability, source, units).size()
                : plan(ability, source, units).size();
        if (notify && available < units) shortDraw(ability, source, available, units);
        return available == units;
    }

    /** Appearance only. The block's origin determines its supply. */
    public static boolean isIceMaterial(Material type) {
        return type == Material.ICE || type == Material.PACKED_ICE || type == Material.BLUE_ICE
                || type == Material.FROSTED_ICE;
    }

    public static boolean reusableIce(Block block) {
        return block != null && IceOrigin.isNatural(block);
    }

    /** A cast may leave or build over its own extracted cell, never a foreign air layer. */
    public static boolean spentIce(WaterAbility ability, Block block) {
        TempBlock layer = TempBlock.get(block);
        return layer != null && layer.getAbility().orElse(null) == ability && layer.isExposed()
                && block.getType().isAir() && isIceMaterial(layer.getState().getType());
    }

    public static boolean isFinite(WaterAbility ability, Block source) {
        return isFinite(ability, source, true);
    }

    public static boolean isFinite(WaterAbility ability, Block source, boolean preserveMatching) {
        return finite(ability, source, preserveMatching);
    }

    private static boolean finite(CoreAbility ability, Block source, boolean preserveMatching) {
        if (source == null) return false;
        Material type = source.getType();
        // Even an icebender must spend artificial ice. Check before both blanket exemptions.
        if (isIceMaterial(type)) return !reusableIce(source);
        if (TempBlock.isTempBlock(source) || reusableWater(source)) return false;
        return !preserveMatching || !(ability.getElement() == Element.ICE && ice(source)
                || ability.getElement() == Element.PLANT && plant(source));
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
        if (!Bukkit.isPrimaryThread() || units < 1 || units > 128 || !usable(ability, source)) return false;
        Material original = source.getType();
        boolean drawn;
        boolean dryingPatch = false;
        if (isIceMaterial(original) && !reusableIce(source)) {
            var cells = IceDraw.plan(ability, source, units);
            if (cells.size() != units) {
                shortDraw(ability, source, cells.size(), units);
                return false;
            }
            drawn = IceDraw.consume(ability, cells, commit);
        } else if (isIceMaterial(original)) {
            Selection selected = Selection.capture(source);
            drawn = allowed(ability, ability.getPlayer()) && !ability.isRemoved() && selected.matches(source)
                    && reusableIce(source) && commit.getAsBoolean() && !ability.isRemoved()
                    && selected.matches(source) && usable(ability, source) && selected.matches(source) && reusableIce(source);
        } else if (!finite(ability, source, preserveMatching)) {
            drawn = commit.getAsBoolean();
        } else {
            List<Block> cells = plan(ability, source, units);
            if (cells.size() != units) {
                shortDraw(ability, source, cells.size(), units);
                return false;
            }
            dryingPatch = true;
            drawn = PlantRegrowth.drainAll(ability, cells, false, commit);
        }
        if (drawn && !dryingPatch && ability instanceof WaterAbility) SourceFocus.release(ability.getPlayer(), source);
        if (drawn && units > 1) DynamicSources.remember(ability, source, original);
        return drawn;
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
        if (profile == null || profile.canPlantbend() || !allowed(ability, player)
                || !ability.getName().equals(profile.getBoundAbilityName())
                && !(ability instanceof com.projectsevenhavens.ability.ComboAbility && ability.isStarted() && !ability.isRemoved())) return;
        Block hit = BlockSource.aimed(player, range);
        if (hit != null && plant(hit) && BlockSource.permitted(player, hit)
                && !TempBlock.isTempBlock(hit) && !TempBlock.hasRecoveryRecord(hit)
                && !RegionProtection.isRegionProtected(ability, hit.getLocation()) && !WaterAbility.isSource(player, hit)) {
            ChatUtil.sendActionBar(UiColors.hint(ability.getElement().getColor(), ability.getName(), UiColors.WARNING, "Plantbending required for this source"), player);
        }
    }

    public static void shortDraw(WaterAbility ability, Block source) {
        shortDraw(ability, source, 0, 0);
    }

    private static void shortDraw(CoreAbility ability, Block source, int available, int required) {
        Player player = ability.getPlayer();
        if (player == null || !allowed(ability, player)) return;
        var rim = source == null ? player.getEyeLocation().add(player.getEyeLocation().getDirection().multiply(.8))
                : source.getLocation().add(.5, 1.15, .5);
        if (rim.getWorld() != player.getWorld() || rim.getBlockY() < player.getWorld().getMinHeight()
                || rim.getBlockY() >= player.getWorld().getMaxHeight()
                || !player.getWorld().isChunkLoaded(rim.getBlockX() >> 4, rim.getBlockZ() >> 4)
                || RegionProtection.isRegionProtected(ability, rim)) return;
        long now = CoreAbility.getCurrentTick();
        Shortfall last = SHORT_DRAWS.get(player);
        if (last != null && now >= last.tick() && now - last.tick() < 10 && last.available() == available
                && last.required() == required && last.ability().equals(ability.getName())) return;
        SHORT_DRAWS.put(player, new Shortfall(ability.getName(), available, required, now));
        if (required > 0 && source != null && isIceMaterial(source.getType())) {
            ChatUtil.sendActionBar(ability.getElement().getColor() + ability.getName() + UiColors.DOT
                    + UiColors.WARNING + available + "/" + required + " nearby ice blocks" + UiColors.DOT
                    + UiColors.TEXT + "Try a larger patch or natural ice", player);
        } else if (required > 0 && source != null && plant(source)) {
            ChatUtil.sendActionBar(ability.getElement().getColor() + ability.getName() + UiColors.DOT
                    + UiColors.WARNING + available + "/" + required + " nearby plant blocks" + UiColors.DOT
                    + UiColors.TEXT + "Try a denser patch or water", player);
        }
        if (source != null) SourceFocus.water(player, source, source.getType(), 6);
    }

    static boolean usable(CoreAbility ability, Block source) {
        Player player = ability.getPlayer();
        if (player == null || !WaterAbility.isSource(player, source)) return false;
        Selection selected = Selection.capture(source);
        return !RegionProtection.isRegionProtected(ability, source.getLocation())
                && !ability.isRemoved() && player.getWorld() == source.getWorld() && selected.matches(source);
    }

    private static List<Block> plan(CoreAbility ability, Block selected, int units) {
        Block source = PlantRegrowth.rootOf(selected);
        var cells = new ArrayList<Block>(units);
        var seen = new HashSet<Block>();
        if (!PlantRegrowth.canDrain(ability, source)) return cells;
        var world = source.getWorld();
        for (int distance = 0; distance <= 8 && cells.size() < units; distance++) {
            for (int x = -3; x <= 3 && cells.size() < units; x++) {
                for (int y = -2; y <= 2 && cells.size() < units; y++) {
                    int height = source.getY() + y;
                    if (height < world.getMinHeight() || height >= world.getMaxHeight()) continue;
                    for (int z = -3; z <= 3 && cells.size() < units; z++) {
                        if (Math.abs(x) + Math.abs(y) + Math.abs(z) != distance
                                || !world.isChunkLoaded((source.getX() + x) >> 4, (source.getZ() + z) >> 4)) continue;
                        Block cell = PlantRegrowth.rootOf(source.getRelative(x, y, z));
                        if (!seen.add(cell) || !sameKind(source, cell) || !finite(ability, cell, false)
                                || !usable(ability, cell) || !PlantRegrowth.canDrain(ability, cell)) continue;
                        cells.add(cell);
                    }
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
        return WaterAbility.isIce(block.getType()) || WaterAbility.isSnow(block.getType()) || block.getType() == Material.POWDER_SNOW_CAULDRON;
    }

    public static boolean hasRecovered(WaterAbility ability) {
        if (!RECOVERED_CONSUMERS.contains(ability.getName())) return false;
        Player player = ability.getPlayer();
        return allowed(ability, player) && hasRecovered(player);
    }

    /** Selection consumes the recovered claim, never a bottle. Cancellation cannot reissue a claim. */
    public static boolean selectPortable(WaterAbility ability) {
        if (!Bukkit.isPrimaryThread() || !RECOVERED_CONSUMERS.contains(ability.getName())
                || ability.isRemoved() || CLAIMS.containsKey(ability)) return false;
        Player player = ability.getPlayer();
        if (player == null || !TRANSFERRING.add(player.getUniqueId())) return false;
        try {
            if (!allowed(ability, player) || ability.isRemoved()) return false;
            Recovered portion = hasRecovered(player) ? RECOVERED.remove(player.getUniqueId()) : null;
            if (portion == null && WaterReturn.firstWaterBottle(player.getInventory()) < 0) return false;
            CLAIMS.put(ability, new Portable(player, player.getWorld().getUID(), portion));
            return true;
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    /** Immediate-use compatibility entry point. Held casts select and spend in separate phases. */
    public static boolean useRecovered(WaterAbility ability, BooleanSupplier commit) {
        return hasRecovered(ability) && selectPortable(ability) && usePortable(ability, commit);
    }

    private static boolean owns(WaterAbility ability, Portable claim) {
        return claim != null && ability.getPlayer() == claim.owner() && !ability.isRemoved()
                && claim.world().equals(claim.owner().getWorld().getUID()) && allowed(ability, claim.owner())
                && (claim.portion() == null || valid(claim.owner(), claim.portion()))
                && CLAIMS.get(ability) == claim;
    }

    public static boolean available(WaterAbility ability) {
        Portable claim = CLAIMS.get(ability);
        return owns(ability, claim) && (claim.portion() != null
                || WaterReturn.firstWaterBottle(claim.owner().getInventory()) >= 0);
    }

    public static void releasePortable(WaterAbility ability) {
        CLAIMS.remove(ability);
    }

    public static boolean usePortable(WaterAbility ability, BooleanSupplier payment) {
        if (!Bukkit.isPrimaryThread()) return false;
        Portable claim = CLAIMS.get(ability);
        if (claim == null || !TRANSFERRING.add(claim.owner().getUniqueId())) return false;
        try {
            if (!owns(ability, claim)) return false;
            BooleanSupplier commit = () -> payment.getAsBoolean() && owns(ability, claim);
            return claim.portion() != null ? commit.getAsBoolean() : WaterReturn.drawBottle(claim.owner(), commit);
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
        if (!Bukkit.isPrimaryThread() || source == null || !ability.isStarted() || ability.isRemoved()
                || !BlockSource.loaded(point) || point.getWorld() != ability.getPlayer().getWorld()
                || point.getWorld() != source.source().getWorld()) return false;
        Location end = point.clone();
        Selection water = null;
        if (!portable) {
            if (source.data().getMaterial() != Material.WATER || source.layer() != null) return false;
            water = Selection.capture(end.getBlock());
            if (water.data().getMaterial() != Material.WATER
                    || water.layer() != null && water.layer().getAbility().orElse(null) != ability) return false;
        }
        Selection endpoint = water;
        return recover(ability, ability.getPlayer(), () -> !ability.isRemoved()
                && !RegionProtection.isRegionProtected(ability, end) && !ability.isRemoved()
                && end.getWorld() == ability.getPlayer().getWorld() && BlockSource.loaded(end)
                && (portable || endpoint.matches(end.getBlock())), portable);
    }

    private static boolean recover(WaterAbility ability, Player player, BooleanSupplier surviving, boolean allowStored) {
        if (!Bukkit.isPrimaryThread() || player == null || !TRANSFERRING.add(player.getUniqueId())) return false;
        var world = player.getWorld();
        try {
            if (!allowed(ability, player)) return false;
            BooleanSupplier surrender = () -> player.getWorld() == world && allowed(ability, player)
                    && surviving.getAsBoolean() && player.getWorld() == world && player.isOnline() && !player.isDead();
            if (!allowStored || WaterReturn.hasContainer(player)) return WaterReturn.refill(player, surrender);
            if (!hold(player, surrender)) return false;
            player.sendMessage(UiColors.POSITIVE + "Water recovered for your next water ability " + UiColors.WARNING + "(10 seconds).");
            return true;
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    static boolean offerRecovered(Player player, BooleanSupplier surviving) {
        if (!Bukkit.isPrimaryThread() || !TRANSFERRING.add(player.getUniqueId())) return false;
        try {
            return hold(player, surviving);
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    private static boolean hold(Player player, BooleanSupplier surviving) {
        if (player.isDead() || !player.isOnline()) return false;
        RECOVERED.entrySet().removeIf(entry -> !valid(entry.getValue().owner(), entry.getValue()));
        if (RECOVERED.size() >= 512 || RECOVERED.containsKey(player.getUniqueId()) || !surviving.getAsBoolean()) return false;
        RECOVERED.put(player.getUniqueId(), new Recovered(player, player.getWorld().getUID(),
                CoreAbility.getCurrentTick() + 200));
        return true;
    }

    static boolean hasRecovered(Player player) {
        Recovered volume = RECOVERED.get(player.getUniqueId());
        if (valid(player, volume)) return true;
        if (volume != null) RECOVERED.remove(player.getUniqueId(), volume);
        return false;
    }

    static boolean consumeImmediate(Player player) {
        if (!Bukkit.isPrimaryThread() || !TRANSFERRING.add(player.getUniqueId())) return false;
        try {
            if (!player.isOnline() || player.isDead()) return false;
            if (hasRecovered(player)) return RECOVERED.remove(player.getUniqueId()) != null;
            return WaterReturn.drawBottle(player, () -> true);
        } finally {
            TRANSFERRING.remove(player.getUniqueId());
        }
    }

    public static void discardRecovered(Player player) {
        Recovered old = RECOVERED.get(player.getUniqueId());
        if (old != null && old.owner() == player) RECOVERED.remove(player.getUniqueId(), old);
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
        return player != null && player.isOnline() && !player.isDead()
                && !RegionProtection.isRegionProtected(player, player.getLocation(), ability);
    }

    private static boolean valid(Player player, Recovered volume) {
        return volume != null && volume.owner() == player && player.isOnline() && !player.isDead()
                && volume.world().equals(player.getWorld().getUID()) && volume.until() > CoreAbility.getCurrentTick();
    }
}
