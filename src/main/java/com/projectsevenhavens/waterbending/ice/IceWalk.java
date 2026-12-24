package com.projectsevenhavens.waterbending.ice;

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
import com.projectsevenhavens.waterbending.WaterPace;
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
    private static final int MAX_POCKETS = 256;
    private static final int SEED_TIMEOUT = 20;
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
        if (bPlayer == null || hasAbility(player, IceWalk.class) || getAbilities(IceWalk.class).size() >= 128
                || !bPlayer.canBendIgnoreBinds(this) || !canMelt()) return;
        Block focus = focus();
        if (focus == null || !WaterSourceVolume.isIceMaterial(focus.getType())) return;
        seed = clicked == null ? WaterSourceVolume.Selection.capture(focus) : clicked;
        if (seed.layer() != null || !seed.matchesIce(focus)) return;
        radius = Math.clamp(Wilds.number(this, "radius", 2), 1, 3);
        delay = Math.clamp(Wilds.ticks(this, "refreeze-delay", 10), 0, 1200);
        cooldown = Wilds.cooldown(this, 2000);
        start(false);
        if (!CastChecks.active(this)) return;
        if (!bPlayer.canBendIgnoreBinds(this) || !canMelt() || !focus.equals(focus())
                || !seed.matchesIce(focus) || !Stamina.spend(this, false)) {
            remove();
            return;
        }
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
    }

    private boolean canMelt() {
        return world == player.getWorld() && !world.isUltraWarm() && bPlayer.canIcebend()
                && Reaction.HEAT_THAWS_ICE.enabled() && !isRemoved();
    }

    /** A vanilla ice click can originate underwater. openReach stops .001 before the first solid face. */
    private Block focus() {
        Location eye = GeneralMethods.getBendingEye(player);
        double reach = BlockSource.openReach(eye, eye.getDirection(), 6);
        if (reach >= 6) return null;
        Location at = eye.clone().add(eye.getDirection().multiply(Math.min(6, reach + .002)));
        if (!CastChecks.permitted(this, at)) return null;
        Block cell = at.getBlock();
        return !cell.isPassable() && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell)
                && (!Wilds.flag(this, "block-use-ice", true) || WaterSourceVolume.isIceMaterial(cell.getType()))
                ? cell : null;
    }

    private boolean within(Location at, Location feet, int overhead) {
        return at.distanceSquared(feet) <= radius * radius
                || at.getBlockX() == feet.getBlockX() && at.getBlockZ() == feet.getBlockZ()
                && at.getBlockY() >= feet.getBlockY() && at.getBlockY() <= overhead;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !canMelt()) { remove(); return; }
        Location feet = player.getLocation();
        int overhead = player.getEyeLocation().getBlockY() + 1;
        long tick = getRunningTicks();
        boolean sweep = tick > 0 && tick % WaterPace.UTILITY.ticks(4) == 0;
        if (seed != null) {
            Block first = seed.source();
            Location at = first.getLocation().add(.5, .5, .5);
            if (tick > SEED_TIMEOUT || !CastChecks.permitted(this, at) || !seed.matchesIce(first)
                    || TempBlock.ownsForEdit(first)) {
                remove();
            } else if (sweep && within(at, feet, overhead)) {
                if (!open(at, tick)) remove();
                else seed = null;
            } else if (tick >= SEED_TIMEOUT) remove();
            return;
        }
        // Keep the refreeze deadline independent of the rate at which new cells open.
        for (Block block : List.copyOf(passage.keySet())) {
            Melt melt = passage.get(block);
            if (melt == null) continue;
            if (melt.layer.isExposed() && CastChecks.permitted(this, block.getLocation())) {
                if (within(block.getLocation().add(.5, .5, .5), feet, overhead)) {
                    passage.put(block, new Melt(melt.layer, tick));
                    continue;
                }
                if (tick - melt.seen < delay) continue;
            }
            passage.remove(block);
            WaterSourceVolume.releaseLayer(melt.layer);
        }
        if (passage.isEmpty()) { remove(); return; }
        if (!sweep || passage.size() >= MAX_POCKETS) return;
        // Only pockets present at the beginning of the sweep can advance the passage.
        for (Melt pocket : List.copyOf(passage.values())) {
            Location center = pocket.layer.getLocation().add(.5, .5, .5);
            if (!CastChecks.permitted(this, center) || !pocket.layer.isExposed()) continue;
            for (BlockFace face : FACES) {
                if (passage.size() >= MAX_POCKETS || isRemoved()) return;
                Location at = center.clone().add(face.getModX(), face.getModY(), face.getModZ());
                if (!within(at, feet, overhead) || !BlockSource.loaded(at) || passage.containsKey(at.getBlock())) continue;
                if (!pocket.layer.isExposed()) break;
                open(at, tick);
            }
        }
    }

    private boolean open(Location at, long tick) {
        Block block = at.getBlock();
        Material original = block.getType();
        if (!WaterSourceVolume.isIceMaterial(original) || !CastChecks.permitted(this, at)
                || block.getType() != original || TempBlock.ownsForEdit(block)
                || TempBlock.isTempBlock(block) || TempBlock.hasRecoveryRecord(block)) return false;
        TempBlock layer = new TempBlock(block, Material.WATER.createBlockData(), this)
                .setBendableSource(false).setCanSuffocate(false)
                .surface(ElementalPart.HELD_WATER, WaterSourceVolume::releaseLayer);
        if (!layer.isExposed() || isRemoved()) {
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
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
