package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;
import com.projectsevenhavens.wilds.Wilds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

/** Swimming passage. Each temporary pocket retains the exact ice it displaced. */
public final class IceWalk extends IceAbility implements ComboAbility {
    private static final List<BlockFace> FACES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH,
            BlockFace.WEST, BlockFace.UP, BlockFace.DOWN);
    private static final int MAX_POCKETS = BloodTuning.Constant_IceWalk_MAX_POCKETS;
    private record Melt(TempBlock layer, long seen) {}
    private final Map<Block, Melt> passage = new HashMap<>();
    private final World world;
    private WaterSourceVolume.Selection seed;
    private double radius;
    private int delay;
    private long cooldown;

    public IceWalk(Player player) {
        this(player, null);
    }

    public IceWalk(Player player, WaterSourceVolume.Selection clicked) {
        super(player);
        world = player.getWorld();
        var decision1364 = BloodGate.IceWalk_IceWalk_decision1.observe(bPlayer == null);
        if (decision1364.probe == 2) decision1364 = decision1364.observe(hasAbility(player, IceWalk.class));
        if (decision1364.probe == 3) decision1364 = decision1364.observe(BloodTuning.Quota_IceWalkCasts.admit(getAbilities(IceWalk.class).size()));
        if (decision1364.probe == 4) decision1364 = decision1364.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision1364.probe == 5) decision1364 = decision1364.observe(canMelt());
        if (decision1364.accept()) return;
        Block focus = focus();
        var gate2864 = BloodGate.IceWalk_IceWalk_gate1.observe(focus == null);
        if (gate2864.probe == 2) gate2864 = gate2864.observe(WaterSourceVolume.isIceMaterial(focus.getType()));
        if (gate2864.accept()) return;
        seed = clicked == null ? WaterSourceVolume.Selection.capture(focus) : clicked;
        var gate2865 = BloodGate.IceWalk_IceWalk_gate2.observe(seed.layer() != null);
        if (gate2865.probe == 2) gate2865 = gate2865.observe(seed.matchesIce(focus));
        if (gate2865.accept()) return;
        int[] settings = new int[1];
        radius = BloodRules.skate_limits(Wilds.number(this, "radius", BloodTuning.Wilds_IceWalk_Radius),
                Wilds.ticks(this, "refreeze-delay", BloodTuning.Wilds_IceWalk_RefreezeDelay), settings);
        delay = settings[0];
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_IceWalk_Cooldown);
        start(false);
        if (!CastChecks.active(this)) return;
        var gate2866 = BloodGate.IceWalk_IceWalk_gate3.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate2866.probe == 2) gate2866 = gate2866.observe(canMelt());
        if (gate2866.probe == 3) gate2866 = gate2866.observe(focus.equals(focus()));
        if (gate2866.probe == 4) gate2866 = gate2866.observe(seed.matchesIce(focus));
        if (gate2866.probe == 5) gate2866 = gate2866.observe(Stamina.spend(this, false));
        if (gate2866.accept()) {
            remove();
            return;
        }
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
    }

    private boolean canMelt() {
        var policy = BloodGate.IceWalk_canMelt;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> world == player.getWorld();
                case 2 -> world.isUltraWarm();
                case 3 -> bPlayer.canIcebend();
                case 4 -> Reaction.HEAT_THAWS_ICE.enabled();
                case 5 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** A vanilla ice click can originate underwater. openReach stops .001 before the first solid face. */
    private Block focus() {
        Location eye = GeneralMethods.getBendingEye(player);
        double reach = BlockSource.openReach(eye, eye.getDirection(), 6);
        var look = eye.getDirection();
        double[] offset = new double[3];
        if (!BloodRules.skating_focus(reach, look.getX(), look.getY(), look.getZ(), offset)) return null;
        Location at = eye.clone().add(offset[0], offset[1], offset[2]);
        if (!CastChecks.permitted(this, at)) return null;
        Block cell = at.getBlock();
        return !cell.isPassable() && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell)
                && (!Wilds.flag(this, "block-use-ice", BloodTuning.Wilds_IceWalk_BlockUseIce) || WaterSourceVolume.isIceMaterial(cell.getType()))
                ? cell : null;
    }

    @Override public void progress() {
        var gate2867 = BloodGate.IceWalk_progress_gate1.observe(CastChecks.maintain(this, false));
        if (gate2867.probe == 2) gate2867 = gate2867.observe(canMelt());
        if (gate2867.accept()) { remove(); return; }
        Location feet = player.getLocation();
        int eye = player.getEyeLocation().getBlockY();
        long tick = getRunningTicks();
        List<Block> cells = seed == null ? List.copyOf(passage.keySet()) : List.of(seed.source());
        int[] coordinates = new int[cells.size() * 3], actions = new int[cells.size()];
        long[] stamps = new long[cells.size() + 2];
        for (int i = 0; i < cells.size(); i++) {
            Block cell = cells.get(i);
            coordinates[3 * i] = cell.getX();
            coordinates[3 * i + 1] = cell.getY();
            coordinates[3 * i + 2] = cell.getZ();
            if (seed == null) stamps[i + 2] = passage.get(cell).seen;
        }
        int phase = BloodRules.skate_passage(tick, seed != null, delay,
                feet.getX(), feet.getY(), feet.getZ(), feet.getBlockX(), feet.getBlockY(), feet.getBlockZ(),
                eye, radius, coordinates, stamps, actions);
        if (phase < 0) { remove(); return; }
        if (phase == 1) {
            Block first = seed.source();
            Location at = first.getLocation().add(.5, .5, .5);
            var gate2868 = BloodGate.IceWalk_progress_gate2.observe(CastChecks.permitted(this, at));
            if (gate2868.probe == 2) gate2868 = gate2868.observe(seed.matchesIce(first));
            if (gate2868.probe == 3) gate2868 = gate2868.observe(TempBlock.ownsForEdit(first));
            if (gate2868.accept()) {
                remove();
            } else if (actions[0] == 1) {
                if (!open(at, tick)) remove();
                else seed = null;
            } else if (actions[0] < 0) remove();
            return;
        }
        // Keep the refreeze deadline independent of the rate at which new cells open.
        for (int i = 0; i < cells.size(); i++) {
            Block block = cells.get(i);
            Melt melt = passage.get(block);
            if (melt == null) continue;
            var gate2869 = BloodGate.IceWalk_progress_gate3.observe(melt.layer.isExposed());
            if (gate2869.probe == 2) gate2869 = gate2869.observe(CastChecks.permitted(this, block.getLocation()));
            if (gate2869.accept()) {
                if (actions[i] == 1) {
                    passage.put(block, new Melt(melt.layer, tick));
                    continue;
                }
                // A hook on an earlier cell may have renewed or replaced this lease.
                // Keep the handle read before the current permission check.
                if (melt.seen != stamps[i + 2]) {
                    stamps[i + 2] = melt.seen;
                    for (int j = i + 1; j < cells.size(); j++) {
                        Melt later = passage.get(cells.get(j));
                        if (later != null) stamps[j + 2] = later.seen;
                    }
                    BloodRules.skate_leases(i, stamps, actions);
                }
                if (actions[i] == 0) continue;
            }
            passage.remove(block);
            WaterSourceVolume.releaseLayer(melt.layer);
        }
        if (passage.isEmpty()) { remove(); return; }
        var gate2870 = BloodGate.IceWalk_progress_gate4.observe(phase != 2);
        if (gate2870.probe == 2) gate2870 = gate2870.observe(passage.size() >= MAX_POCKETS);
        if (gate2870.accept()) return;
        // Only pockets present at the beginning of the sweep can advance the passage.
        var pockets = List.copyOf(passage.values());
        int[] sources = new int[pockets.size() * 3], rows = new int[pockets.size() * 7];
        int p = 0;
        for (Melt pocket : pockets) {
            Block cell = pocket.layer.getBlock();
            sources[p++] = cell.getX();
            sources[p++] = cell.getY();
            sources[p++] = cell.getZ();
        }
        int count = BloodRules.skating_neighbors(feet.getX(), feet.getY(), feet.getZ(), feet.getBlockX(),
                feet.getBlockY(), feet.getBlockZ(), (int) stamps[1], radius, sources, rows);
        for (int j = 0; j < count; j++) {
            Melt pocket = pockets.get(j);
            Location center = pocket.layer.getLocation().add(.5, .5, .5);
            var gate2871 = BloodGate.IceWalk_progress_gate5.observe(CastChecks.permitted(this, center));
            if (gate2871.probe == 2) gate2871 = gate2871.observe(pocket.layer.isExposed());
            if (gate2871.accept()) continue;
            int start = 7 * j;
            for (int i = 1; i <= rows[start]; i++) {
                BlockFace face = FACES.get(rows[start + i]);
                var gate2872 = BloodGate.IceWalk_progress_gate6.observe(passage.size() >= MAX_POCKETS);
                if (gate2872.probe == 2) gate2872 = gate2872.observe(isRemoved());
                if (gate2872.accept()) return;
                Location at = center.clone().add(face.getModX(), face.getModY(), face.getModZ());
                if (!BlockSource.loaded(at) || passage.containsKey(at.getBlock())) continue;
                if (!pocket.layer.isExposed()) break;
                open(at, tick);
            }
        }
    }

    private boolean open(Location at, long tick) {
        Block block = at.getBlock();
        Material original = block.getType();
        var gate2873 = BloodGate.IceWalk_open_gate1.observe(WaterSourceVolume.isIceMaterial(original));
        if (gate2873.probe == 2) gate2873 = gate2873.observe(CastChecks.permitted(this, at));
        if (gate2873.probe == 3) gate2873 = gate2873.observe(block.getType() != original);
        if (gate2873.probe == 4) gate2873 = gate2873.observe(TempBlock.ownsForEdit(block));
        if (gate2873.probe == 5) gate2873 = gate2873.observe(TempBlock.isTempBlock(block));
        if (gate2873.probe == 6) gate2873 = gate2873.observe(TempBlock.hasRecoveryRecord(block));
        if (gate2873.accept()) return false;
        TempBlock layer = new TempBlock(block, Material.WATER.createBlockData(), this)
                .setBendableSource(false).setCanSuffocate(false)
                .surface(ElementalPart.HELD_WATER, WaterSourceVolume::releaseLayer);
        var gate2874 = BloodGate.IceWalk_open_gate2.observe(layer.isExposed());
        if (gate2874.probe == 2) gate2874 = gate2874.observe(isRemoved());
        if (gate2874.accept()) {
            WaterSourceVolume.releaseLayer(layer);
            return false;
        }
        passage.put(block, new Melt(layer, tick));
        world.spawnParticle(Particle.SNOWFLAKE, at, 2, .25, .25, .25, .01);
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        passage.values().forEach(melt -> WaterSourceVolume.releaseLayer(melt.layer));
        passage.clear();
    }

    @Override public IceWalk createNewComboInstance(Player player) {
        IceWalk cast = new IceWalk(player);
        return CastChecks.active(cast) ? cast : null;
    }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "IceWalk"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.IceWalk.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.IceWalk.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.IceWalk.isHarmlessAbility; }
}
