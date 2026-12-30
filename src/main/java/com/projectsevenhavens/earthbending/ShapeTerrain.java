package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private static final int SESSION_TICKS = BloodTuning.Constant_ShapeTerrain_SESSION_TICKS;
    private final CoreAbility cast;
    private record Edit(List<Cell> plan, Set<Block> naturalIce) {}
    private final ArrayDeque<Edit> history = new ArrayDeque<>();
    private Player player;
    private World world;
    private Object overlay;
    private int originalSlot;
    private double range;
    private long nextChange;
    private final long[] journal = new long[2];
    private final double[] upkeep = new double[1];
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
            var gate896 = BloodGate.ShapeTerrain_open_gate1.observe(MultiAbilityManager.hasMultiAbilityBound(player));
            if (gate896.probe == 2) gate896 = gate896.observe(permitted(0));
            if (gate896.probe == 3) gate896 = gate896.observe(permitted(EXIT));
            if (gate896.accept()) return;
            originalSlot = player.getInventory().getHeldItemSlot() + 1;
            world = player.getWorld();
            range = BloodRules.finallandscape_open(Wilds.number(cast, "range", BloodTuning.Wilds_ShapeTerrain_Range));
            start.run();
            if (!CastChecks.active(cast)) return;
            var gate897 = BloodGate.ShapeTerrain_open_gate2.observe(world != player.getWorld());
            if (gate897.probe == 2) gate897 = gate897.observe(player.getInventory().getHeldItemSlot() + 1 != originalSlot);
            if (gate897.probe == 3) gate897 = gate897.observe(cast.getBendingPlayer().canBend(cast));
            if (gate897.probe == 4) gate897 = gate897.observe(MultiAbilityManager.hasMultiAbilityBound(player));
            if (gate897.accept()) {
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
        var policy = BloodGate.ShapeTerrain_permitted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> mode >= 0;
                case 2 -> mode < MODES.size();
                case 3 -> player.hasPermission("bending.ability." + cast.getName() + "." + MODES.get(mode));
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean ownsBar() {
        var policy = BloodGate.ShapeTerrain_ownsBar;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> overlay != null;
                case 2 -> overlay == MultiAbilityManager.getSessionToken(player);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean active() {
        var gate898 = BloodGate.ShapeTerrain_active_gate1.observe(closing);
        if (gate898.probe == 2) gate898 = gate898.observe(ownsBar());
        if (gate898.probe == 3) gate898 = gate898.observe(world != player.getWorld());
        if (gate898.accept()) return false;
        int[] checks = new int[5];
        int count = BloodRules.finallandscape_session(cast.getRunningTicks(), SESSION_TICKS, checks);
        if (count < 0) return false;
        for (int i = 0; i < count; i++) {
            boolean valid = switch (checks[i]) {
                case BloodRules.FINALLANDSCAPE_OP_BOUND -> CastChecks.bound(cast, originalSlot);
                case BloodRules.FINALLANDSCAPE_OP_BEND -> cast.getBendingPlayer().canBendIgnoreBinds(cast);
                case BloodRules.FINALLANDSCAPE_OP_LIVE -> CastChecks.active(cast);
                case BloodRules.FINALLANDSCAPE_OP_TOKEN -> ownsBar();
                case BloodRules.FINALLANDSCAPE_OP_WORLD -> world == player.getWorld();
                default -> throw new IllegalStateException("Unknown shape session check");
            };
            if (!valid) return false;
        }
        return true;
    }

    private boolean current(int mode) {
        var policy = BloodGate.ShapeTerrain_current;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> active();
                case 2 -> permitted(mode);
                case 3 -> player.getInventory().getHeldItemSlot() == mode;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public void progress() {
        var gate899 = BloodGate.ShapeTerrain_progress_gate1.observe(handling);
        if (gate899.probe == 2) gate899 = gate899.observe(closing);
        if (gate899.accept()) return;
        handling = true;
        try {
            boolean valid = active();
            int action = BloodRules.shape_preview(valid, source != null,
                    !valid || source == null ? -1 : player.getInventory().getHeldItemSlot(), upkeep);
            if (action < 0) { cast.remove(); return; }
            if (action == 0) return;
            var gate900 = BloodGate.ShapeTerrain_progress_gate2.observe(action == 1);
            if (gate900.probe == 2) gate900 = gate900.observe(permitted(CONTROL));
            if (gate900.probe == 3) gate900 = gate900.observe(held());
            if (gate900.accept()) {
                cancelPreview();
                return;
            }
            Block at = destination();
            var liveBranch374 = BloodGate.ShapeTerrain_progress_branch1.observe(at == null);
            if (liveBranch374.probe == 2) liveBranch374 = liveBranch374.observe(show(at));
            if (liveBranch374.probe == 3) liveBranch374 = liveBranch374.observe(current(CONTROL));
            if (liveBranch374.probe == 4) liveBranch374 = liveBranch374.observe(Stamina.spendAmount(cast, upkeep[0]));
            if (liveBranch374.accept()) cancelPreview();
        } finally {
            handling = false;
        }
    }

    void input(boolean punch, Block clicked) {
        var gate901 = BloodGate.ShapeTerrain_input_gate1.observe(handling);
        if (gate901.probe == 2) gate901 = gate901.observe(closing);
        if (gate901.accept()) return;
        handling = true;
        try {
            if (!active()) {
                cast.remove();
                return;
            }
            int mode = player.getInventory().getHeldItemSlot();
            if (!permitted(mode)) return;
            if (mode != CONTROL) cancelPreview();
            int action = com.projectsevenhavens.util.BloodRules.stone_gesture(mode, punch, source != null, CoreAbility.getCurrentTick(), nextChange);
            switch (action) {
                case 0 -> { return; }
                case 1 -> { cast.remove(); return; }
                case 2 -> { cancelPreview(); return; }
                case 3 -> { undo(); return; }
                case 4 -> { place(); return; }
            }
            var target = ShapePlan.aimed(cast, range, true);
            var gate902 = BloodGate.ShapeTerrain_input_gate2.observe(target == null);
            if (gate902.probe == 2) gate902 = gate902.observe(ShapePlan.selectable(cast, target.block(), range));
            if (gate902.accept()) return;
            var effectGate154 = BloodGate.ShapeTerrain_input_effect1.observe(punch);
            if (effectGate154.probe == 2) effectGate154 = effectGate154.observe(clicked == null);
            if (effectGate154.accept()) clicked = target.block();
            if (action == 5) {
                select(target);
                return;
            }
            var plan = ShapePlan.select(cast, target, mode, punch, range);
            if (plan.isEmpty()) hint("No room to move these blocks.");
            else if (!apply(plan, mode, () -> target.equals(ShapePlan.aimed(cast, range, true))))
                hint("Check for occupied, protected or borrowed blocks.");
        } finally {
            // Reserve after the permission probes, which must not veto their own gesture.
            var liveBranch375 = BloodGate.ShapeTerrain_input_branch1.observe(punch);
            if (liveBranch375.probe == 2) liveBranch375 = liveBranch375.observe(clicked != null);
            if (liveBranch375.probe == 3) liveBranch375 = liveBranch375.observe(player.getWorld() == world);
            if (liveBranch375.accept()) BlockSource.reserveMiningClick(player, clicked);
            handling = false;
        }
    }

    private void select(ShapePlan.Target target) {
        source = target.block();
        selected = source.getBlockData();
        Location eye = player.getEyeLocation();
        depth = BloodRules.shape_distance(eye.getX(), eye.getY(), eye.getZ(), source.getX(), source.getY(), source.getZ(), range, true);
        preview = new SpiritDisplayParts(1);
        var gate903 = BloodGate.ShapeTerrain_select_gate1.observe(show(source));
        if (gate903.probe == 2) gate903 = gate903.observe(current(CONTROL));
        if (gate903.probe == 3) gate903 = gate903.observe(held());
        if (gate903.probe == 4) gate903 = gate903.observe(target.equals(ShapePlan.aimed(cast, range, true)));
        if (gate903.probe == 5) gate903 = gate903.observe(pay(false));
        if (gate903.accept()) {
            cancelPreview();
            return;
        }
        nextChange = BloodRules.cliffs_journal(CoreAbility.getCurrentTick(), CONTROL, history.size(), journal);
    }

    private boolean held() {
        var block = source;
        var decision523 = BloodGate.ShapeTerrain_held_decision1.observe(block != null);
        if (decision523.probe == 2) decision523 = decision523.observe(ShapePlan.selectable(cast, block, range));
        if (decision523.probe == 3) decision523 = decision523.observe(block == source);
        if (decision523.probe == 4) decision523 = decision523.observe(selected.equals(block.getBlockData()));
        return decision523.accept();
    }

    private boolean show(Block at) {
        var model = preview;
        var effectGate155 = BloodGate.ShapeTerrain_show_effect1.observe(model == null);
        if (effectGate155.probe == 2) effectGate155 = effectGate155.observe(CastChecks.permitted(cast, at.getLocation().add(.5, .5, .5)));
        if (effectGate155.probe == 3) effectGate155 = effectGate155.observe(preview != model);
        if (effectGate155.accept())
            return false;
        try {
            var gate904 = BloodGate.ShapeTerrain_show_gate1.observe(model.due(0));
            if (gate904.probe == 2) gate904 = gate904.observe(model.pose(0, at.getLocation(), selected.getMaterial(), 1, 1, 1, null));
            if (gate904.accept()) return true;
            var part = model.place(0, at.getLocation(), selected.getMaterial());
            var gate905 = BloodGate.ShapeTerrain_show_gate2.observe(part == null);
            if (gate905.probe == 2) gate905 = gate905.observe(preview != model);
            if (gate905.probe == 3) gate905 = gate905.observe(cast.isRemoved());
            if (gate905.accept()) return false;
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

    private final double[] offset = new double[3];

    private Block destination() {
        var surface = ShapePlan.aimed(cast, range, false);
        if (surface != null) {
            if (surface.face() == null) return null;
            var at = surface.block().getRelative(surface.face());
            return TempBlock.loaded(at) ? at : null;
        }
        Location eye = GeneralMethods.getBendingEye(player);
        var look = eye.getDirection();
        double reach = BlockSource.openReach(eye, look, depth);
        if (!BloodRules.cliffs_shape_aim(depth, reach, look.getX(), look.getY(), look.getZ(), offset)) return null;
        var point = eye.clone().add(offset[0], offset[1], offset[2]);
        return BlockSource.loaded(point) ? point.getBlock() : null;
    }

    private void place() {
        if (!held()) {
            cancelPreview();
            return;
        }
        var from = source;
        var to = destination();
        var gate906 = BloodGate.ShapeTerrain_place_gate1.observe(to == null);
        if (gate906.probe == 2) gate906 = gate906.observe(source != from);
        if (gate906.accept()) return;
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
        int[] debris = new int[plan.size()];
        for (int i = 0; i < debris.length; i++) debris[i] = plan.get(i).before().getMaterial().isAir() ? 0 : 1;
        nextChange = BloodRules.shape_commit(CoreAbility.getCurrentTick(), mode, history.size(), journal, debris);
        if (journal[0] == -1) history.removeLast();
        else {
            history.addLast(new Edit(plan, natural));
            if (journal[0] == 2) history.removeFirst();
        }
        for (int i = 0; i < journal[1]; i++) {
            Cell cell = plan.get(debris[i]);
            world.spawnParticle(Particle.BLOCK, cell.block().getLocation().add(.5, .5, .5),
                    3, .2, .2, .2, 0, cell.before());
        }
        world.playSound(plan.getFirst().block().getLocation().add(.5, .5, .5),
                cast instanceof IceAbility ? Sound.BLOCK_GLASS_PLACE : Sound.BLOCK_STONE_PLACE, .7f, .8f);
        return true;
    }

    private boolean permittedMaterials(Cell cell) {
        var policy = BloodGate.ShapeTerrain_permittedMaterials;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cell.before().getMaterial().isAir();
                case 2 -> ShapePlan.material(cast, cell.before().getMaterial());
                case 3 -> cell.after().getMaterial().isAir();
                case 4 -> ShapePlan.material(cast, cell.after().getMaterial());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean pay(boolean edit) {
        // Activation and the first move are one debit. A preview has no move cost until placement.
        double activation = committed ? 0 : ConfigManager.staminaConfig.get().getDouble(
                "Abilities." + cast.getName() + ".Activation", 1.5);
        double cost = BloodRules.cliffs_shape_cost(edit, committed, activation);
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
        if (history.isEmpty()) return;
        int[] matches = new int[history.size()];
        int index = 0;
        for (Edit edit : history)
            matches[index++] = edit.plan().stream().anyMatch(cell -> cell.block().equals(block)) ? 1 : 0;
        int discard = BloodRules.shape_discard(matches);
        for (int i = 0; i < discard; i++) history.removeFirst();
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
            var effectGate156 = BloodGate.ShapeTerrain_close_effect1.observe(committed);
            if (effectGate156.probe == 2) effectGate156 = effectGate156.observe(cast.getBendingPlayer() != null);
            if (effectGate156.accept()) cast.getBendingPlayer().addCooldown(cast, true);
        } finally {
            if (ownsBar()) MultiAbilityManager.unbindMultiAbility(player);
            overlay = null;
        }
    }
}
