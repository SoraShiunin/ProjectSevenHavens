package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.PermanentTerrain;
import com.projectsevenhavens.interaction.PermanentTerrain.Cell;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.util.IceOrigin;
import com.projectsevenhavens.wilds.Wilds;

/** A single nine-slot construction session. ControlBlock never lifts the real source until placement. */
public final class ShapeTerrain {
    private static final List<String> MODES = List.of("Block", "Wall", "Platform", "Pillar", "Ramp",
            "PushPull", "ControlBlock", "Undo", "Exit");
    private static final int CONTROL = 6, UNDO = 7, EXIT = 8;
    private static final int SESSION_TICKS = 2400;
    private final CoreAbility cast;
    private record Edit(List<Cell> plan, Set<Block> naturalIce) {}
    private final ArrayDeque<Edit> history = new ArrayDeque<>();
    private Player player;
    private World world;
    private Object overlay;
    private int originalSlot;
    private double range;
    private long nextChange;
    private boolean committed, handling, closing;
    private Block source;
    private BlockData selected;
    private double depth;
    private SpiritDisplayParts preview;

    public ShapeTerrain(CoreAbility cast) {
        this.cast = cast;
    }

    public static ArrayList<MultiAbilityInfoSub> modes(Element element) {
        var labels = new ArrayList<MultiAbilityInfoSub>(MODES.size());
        for (String mode : MODES) labels.add(new MultiAbilityInfoSub(mode, element));
        return labels;
    }

    public void open(Runnable start) {
        CastChecks.open(cast, () -> {
            player = cast.getPlayer();
            if (MultiAbilityManager.hasMultiAbilityBound(player) || !permitted(0) || !permitted(EXIT)) return;
            originalSlot = player.getInventory().getHeldItemSlot() + 1;
            world = player.getWorld();
            range = Math.clamp(Wilds.number(cast, "range", 8), 2, 16);
            start.run();
            if (!CastChecks.active(cast)) return;
            if (world != player.getWorld() || player.getInventory().getHeldItemSlot() + 1 != originalSlot
                    || !cast.getBendingPlayer().canBend(cast) || MultiAbilityManager.hasMultiAbilityBound(player)) {
                cast.remove();
                return;
            }
            MultiAbilityManager.bindMultiAbility(player, cast.getName());
            if (MultiAbilityManager.hasMultiAbilityBound(player, cast.getName()))
                overlay = MultiAbilityManager.getSessionToken(player);
            if (!active()) {
                // A bind listener may have removed the cast while the overlay was opening.
                if (ownsBar()) MultiAbilityManager.unbindMultiAbility(player);
                cast.remove();
                return;
            }
            ChatUtil.castStarted(cast);
        });
    }

    private boolean permitted(int mode) {
        return mode >= 0 && mode < MODES.size()
                && player.hasPermission("bending.ability." + cast.getName() + "." + MODES.get(mode));
    }

    private boolean ownsBar() {
        return overlay != null && overlay == MultiAbilityManager.getSessionToken(player);
    }

    private boolean active() {
        return !closing && ownsBar() && world == player.getWorld() && cast.getRunningTicks() < SESSION_TICKS
                && CastChecks.bound(cast, originalSlot) && cast.getBendingPlayer().canBendIgnoreBinds(cast)
                && CastChecks.active(cast) && ownsBar() && world == player.getWorld();
    }

    private boolean current(int mode) {
        return active() && permitted(mode) && player.getInventory().getHeldItemSlot() == mode;
    }

    public void progress() {
        if (handling || closing) return;
        handling = true;
        try {
            if (!active()) {
                cast.remove();
                return;
            }
            if (source == null) return;
            if (player.getInventory().getHeldItemSlot() != CONTROL || !permitted(CONTROL) || !held()) {
                cancelPreview();
                return;
            }
            Block at = destination();
            if (at == null || !show(at) || !current(CONTROL)
                    || !Stamina.spendAmount(cast, .75 / 20)) cancelPreview();
        } finally {
            handling = false;
        }
    }

    void input(boolean punch, Block clicked) {
        if (handling || closing) return;
        handling = true;
        try {
            if (!active()) {
                cast.remove();
                return;
            }
            int mode = player.getInventory().getHeldItemSlot();
            if (!permitted(mode)) return;
            if (mode != CONTROL) cancelPreview();
            if (mode == EXIT) {
                cast.remove();
                return;
            }
            if (mode == CONTROL && !punch) {
                cancelPreview();
                return;
            }
            if (CoreAbility.getCurrentTick() < nextChange) return;
            if (mode == UNDO) {
                undo();
                return;
            }
            if (mode == CONTROL && source != null) {
                place();
                return;
            }
            var target = ShapePlan.aimed(cast, range, true);
            if (target == null || !ShapePlan.selectable(cast, target.block(), range)) return;
            if (punch && clicked == null) clicked = target.block();
            if (mode == CONTROL) {
                select(target);
                return;
            }
            var plan = ShapePlan.select(cast, target, mode, punch, range);
            if (plan.isEmpty()) hint("No room to move these blocks.");
            else if (!apply(plan, mode, () -> target.equals(ShapePlan.aimed(cast, range, true))))
                hint("Check for occupied, protected or borrowed blocks.");
        } finally {
            // Reserve after the permission probes, which must not veto their own gesture.
            if (punch && clicked != null && player.getWorld() == world) BlockSource.reserveMiningClick(player, clicked);
            handling = false;
        }
    }

    private void select(ShapePlan.Target target) {
        source = target.block();
        selected = source.getBlockData();
        depth = Math.clamp(player.getEyeLocation().distance(source.getLocation().add(.5, .5, .5)), 2, range);
        preview = new SpiritDisplayParts(1);
        if (!show(source) || !current(CONTROL) || !held() || !target.equals(ShapePlan.aimed(cast, range, true))
                || !pay(false)) {
            cancelPreview();
            return;
        }
        nextChange = CoreAbility.getCurrentTick() + 4;
    }

    private boolean held() {
        var block = source;
        return block != null && ShapePlan.selectable(cast, block, range)
                && block == source && selected.equals(block.getBlockData());
    }

    private boolean show(Block at) {
        var model = preview;
        if (model == null || !CastChecks.permitted(cast, at.getLocation().add(.5, .5, .5)) || preview != model)
            return false;
        try {
            if (!model.due(0) || !model.pose(0, at.getLocation(), selected.getMaterial(), 1, 1, 1, null)) return true;
            var part = model.place(0, at.getLocation(), selected.getMaterial());
            if (part == null || preview != model || cast.isRemoved()) return false;
            part.setBlock(selected.clone());
            part.setGravity(false);
            part.setInvulnerable(true);
            part.setBrightness(new Display.Brightness(12, 14));
            if (part.getTeleportDuration() == 0) part.setTeleportDuration(DisplayMotion.TICKS);
            part.setShadowRadius(0);
            return true;
        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException unavailable) {
            return false;
        }
    }

    private Block destination() {
        var surface = ShapePlan.aimed(cast, range, false);
        if (surface != null) {
            if (surface.face() == null) return null;
            var at = surface.block().getRelative(surface.face());
            return TempBlock.loaded(at) ? at : null;
        }
        Location eye = GeneralMethods.getBendingEye(player);
        if (BlockSource.openReach(eye, eye.getDirection(), depth) < depth - 1e-6) return null;
        var point = eye.clone().add(eye.getDirection().multiply(depth));
        return BlockSource.loaded(point) ? point.getBlock() : null;
    }

    private void place() {
        if (!held()) {
            cancelPreview();
            return;
        }
        var from = source;
        var to = destination();
        if (to == null || source != from) return;
        var plan = ShapePlan.plan(Map.of(from, to));
        if (apply(plan, CONTROL, () -> source == from && held() && to.equals(destination()))) cancelPreview();
        else hint("Keep the full path clear or sneak to cancel.");
    }

    private void undo() {
        var last = history.peekLast();
        if (last == null) {
            hint("No unchanged edit to undo.");
            return;
        }
        var reversed = last.plan().stream().map(Cell::reversed).toList();
        if (!apply(reversed, UNDO, () -> last == history.peekLast())) hint("Undo needs the original blocks and a clear path.");
    }

    private boolean apply(List<Cell> plan, int mode, BooleanSupplier valid) {
        if (plan.isEmpty()) return false;
        Set<Block> natural = mode == UNDO ? history.getLast().naturalIce() : cast instanceof IceAbility
                ? plan.stream().map(Cell::block).filter(IceOrigin::isNatural).collect(Collectors.toSet()) : Set.of();
        boolean done = PermanentTerrain.commit(cast, plan, () -> current(mode) && valid.getAsBoolean()
                && plan.stream().allMatch(this::permittedMaterials), () -> pay(true));
        if (!done) return false;
        if (cast instanceof IceAbility) {
            for (Cell cell : plan) IceOrigin.shaped(cell, mode == UNDO && natural.contains(cell.block()));
        }
        nextChange = CoreAbility.getCurrentTick() + 4;
        if (mode == UNDO) history.removeLast();
        else {
            history.addLast(new Edit(plan, natural));
            if (history.size() > 8) history.removeFirst();
        }
        int emitted = 0;
        for (Cell cell : plan) {
            if (!cell.before().getMaterial().isAir() && emitted++ < 16)
                world.spawnParticle(Particle.BLOCK, cell.block().getLocation().add(.5, .5, .5),
                        3, .2, .2, .2, 0, cell.before());
        }
        world.playSound(plan.getFirst().block().getLocation().add(.5, .5, .5),
                cast instanceof IceAbility ? Sound.BLOCK_GLASS_PLACE : Sound.BLOCK_STONE_PLACE, .7f, .8f);
        return true;
    }

    private boolean permittedMaterials(Cell cell) {
        return (cell.before().getMaterial().isAir() || ShapePlan.material(cast, cell.before().getMaterial()))
                && (cell.after().getMaterial().isAir() || ShapePlan.material(cast, cell.after().getMaterial()));
    }

    private boolean pay(boolean edit) {
        // Activation and the first move are one debit. A preview has no move cost until placement.
        double cost = edit ? 1.5 : 0;
        if (!committed) cost += Math.max(0, ConfigManager.staminaConfig.get().getDouble(
                "Abilities." + cast.getName() + ".Activation", 1.5));
        if (!Stamina.spendAmount(cast, cost)) return false;
        committed = true;
        return true;
    }

    private void hint(String detail) {
        if (ownsBar()) ChatUtil.sendActionBar(UiColors.hint(cast.getElement().getColor(), cast.getName(),
                UiColors.WARNING, detail), player);
    }

    /** Even a same-material replacement ends the right to undo through that cell. */
    void edited(Block block) {
        if (block.equals(source)) cancelPreview();
        boolean discard = false;
        var it = history.descendingIterator();
        while (it.hasNext()) {
            var edit = it.next();
            if (!discard) discard = edit.plan().stream().anyMatch(cell -> cell.block().equals(block));
            if (discard) it.remove();
        }
    }

    void cancelPreview() {
        var model = preview;
        preview = null;
        source = null;
        selected = null;
        if (model != null) model.close();
    }

    public void close() {
        if (closing) return;
        closing = true;
        cancelPreview();
        history.clear();
        try {
            if (committed && cast.getBendingPlayer() != null) cast.getBendingPlayer().addCooldown(cast, true);
        } finally {
            if (ownsBar()) MultiAbilityManager.unbindMultiAbility(player);
            overlay = null;
        }
    }
}
