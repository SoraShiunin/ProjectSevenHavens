package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.List;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.UiColors;

/** An independent cast restriction. Never edit elements, slots, preferences or permaremoval here. */
public final class EnergyLocks {
    private static volatile EnergyLockStore store;
    private enum Step {
        PUBLISH, START, COOLDOWN, UNBIND, CUT_LINK, RETIRE, SEVER_NOTICE, SEAL_NOTICE, SEVER_ACK, SEAL_ACK
    }
    private static final Step[] STEPS = Step.values();

    private EnergyLocks() {}

    public static void open(JavaPlugin plugin) {
        if (store == null) store = new EnergyLockStore(
                plugin.getDataFolder().toPath().resolve("energy-locks.tsv"), plugin.getLogger());
    }

    public static void close() {
        if (store != null) store.close();
        store = null;
    }

    public static boolean isLocked(UUID id) {
        var current = store;
        var decision289 = BloodGate.EnergyLocks_isLocked_decision1.observe(current != null);
        if (decision289.probe == 2) decision289 = decision289.observe(id != null);
        if (decision289.probe == 3) decision289 = decision289.observe((BloodRules.force_status(current.deadline(id), System.currentTimeMillis()) & 1) != 0);
        return decision289.accept();
    }

    public static boolean isSevered(UUID id) {
        var current = store;
        var decision290 = BloodGate.EnergyLocks_isSevered_decision1.observe(current != null);
        if (decision290.probe == 2) decision290 = decision290.observe(id != null);
        if (decision290.probe == 3) decision290 = decision290.observe((BloodRules.force_status(current.deadline(id), 0) & 2) != 0);
        return decision290.accept();
    }

    static boolean accepts(Player target, boolean sever) {
        var current = store;
        var decision291 = BloodGate.EnergyLocks_accepts_decision1.observe(current != null);
        if (decision291.probe == 2) decision291 = decision291.observe(BloodRules.avatar_lock_accepts(current.writable(), sever, current.deadline(target.getUniqueId()), System.currentTimeMillis()));
        return decision291.accept();
    }

    static void apply(EnergyChannel cast, Player target, int durationTicks) {
        boolean sever = cast instanceof EnergySever;
        Player caster = cast.getPlayer();
        var decision292 = BloodGate.EnergyLocks_apply_decision1.observe(Bukkit.isPrimaryThread());
        if (decision292.probe == 2) decision292 = decision292.observe(CastChecks.active(cast));
        if (decision292.probe == 3) decision292 = decision292.observe(accepts(target, sever));
        if (decision292.probe == 4) decision292 = decision292.observe(sever);
        if (decision292.probe == 5) decision292 = decision292.observe(caster.isOp());
        if (decision292.probe == 6) decision292 = decision292.observe(Stamina.spend(cast, false));
        boolean paid = decision292.accept();
        long[] receipt = new long[2];
        int[] steps = new int[8];
        int count = BloodRules.force_lock(sever, paid, paid ? System.currentTimeMillis() : 0, durationTicks, receipt, steps);
        for (int i = 0; i < count; i++) {
            Step step = STEPS[steps[i]];
            switch (step) {
                case PUBLISH -> store.set(target.getUniqueId(), receipt[0]);
                case START -> ChatUtil.castStarted(cast);
                case COOLDOWN -> cast.getBendingPlayer().addCooldown(cast);
                case UNBIND -> BendingListener.endBoundInputs(target);
                case CUT_LINK -> PrimalConnectionLease.cancelFor(target);
                case RETIRE -> {
                    for (CoreAbility active : List.copyOf(CoreAbility.getAbilitiesByInstances())) {
                        var effectGate62 = BloodGate.EnergyLocks_apply_effect1.observe(active.getPlayer() == target);
                        if (effectGate62.probe == 2) effectGate62 = effectGate62.observe(active.isRemoved());
                        if (effectGate62.accept()) active.remove();
                    }
                }
                case SEVER_NOTICE, SEAL_NOTICE -> {
                    var gate407 = BloodGate.EnergyLocks_apply_gate1.observe(target.isOnline());
                    if (gate407.probe == 2) gate407 = gate407.observe(isLocked(target.getUniqueId()));
                    if (gate407.accept()) {
                        BendingBoardManager.updateAllSlots(target);
                        ChatUtil.sendBrandingMessage(target, UiColors.WARNING + (step == Step.SEVER_NOTICE
                                ? "Your bending is severed until an operator restores it."
                                : "Your bending is sealed for " + receipt[1] + "s."));
                    }
                }
                case SEVER_ACK, SEAL_ACK -> ChatUtil.sendActionBar(UiColors.hint(cast.getElement().getColor(), cast.getName(),
                        UiColors.POSITIVE, step == Step.SEVER_ACK ? "Bending severed" : "Bending sealed"), caster);
            }
        }
    }

    public static boolean canRestore(CommandSender sender) {
        boolean console = sender instanceof ConsoleCommandSender;
        return BloodRules.force_restore(console, sender instanceof Player, !console && sender instanceof Player p && p.isOp());
    }

    public static boolean restore(CommandSender sender, UUID id) {
        var gate408 = BloodGate.EnergyLocks_restore_gate1.observe(Bukkit.isPrimaryThread());
        if (gate408.probe == 2) gate408 = gate408.observe(canRestore(sender));
        if (gate408.probe == 3) gate408 = gate408.observe(isLocked(id));
        if (gate408.probe == 4) gate408 = gate408.observe(store.writable());
        if (gate408.accept()) return false;
        store.set(id, 0);
        resume(id);
        return true;
    }

    static void tick() {
        if (store != null) for (UUID id : store.tick()) resume(id);
    }

    private static void resume(UUID id) {
        Player player = Bukkit.getPlayer(id);
        var gate409 = BloodGate.EnergyLocks_resume_gate1.observe(player == null);
        if (gate409.probe == 2) gate409 = gate409.observe(player.isOnline());
        if (gate409.probe == 3) gate409 = gate409.observe(isLocked(id));
        if (gate409.accept()) return;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        boolean owned = profile != null && profile.getPlayer() == player;
        var decision293 = BloodGate.EnergyLocks_resume_decision1.observe(owned);
        if (decision293.probe == 2) decision293 = decision293.observe(profile.isPermaRemoved());
        boolean perma = decision293.accept();
        int actions = BloodRules.force_resume(owned, perma, owned && !perma && player.isDead());
        if ((actions & 2) != 0) PassiveManager.registerPassives(player);
        if ((actions & 1) != 0) BendingBoardManager.updateAllSlots(player);
        ChatUtil.sendBrandingMessage(player, UiColors.POSITIVE + "Your Energy restriction has ended.");
    }
}
