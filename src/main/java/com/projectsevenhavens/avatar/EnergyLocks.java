package com.projectsevenhavens.avatar;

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
        return current != null && id != null && current.deadline(id) > System.currentTimeMillis();
    }

    public static boolean isSevered(UUID id) {
        var current = store;
        return current != null && id != null && current.deadline(id) == EnergyLockStore.SEVERED;
    }

    static boolean accepts(Player target, boolean sever) {
        return store != null && store.writable()
                && !(sever ? isSevered(target.getUniqueId()) : isLocked(target.getUniqueId()));
    }

    static void apply(EnergyChannel cast, Player target, int durationTicks) {
        boolean sever = cast instanceof EnergySever;
        Player caster = cast.getPlayer();
        if (!Bukkit.isPrimaryThread() || !CastChecks.active(cast) || !accepts(target, sever)
                || sever && !caster.isOp() || !Stamina.spend(cast, false)) return;
        long until = sever ? EnergyLockStore.SEVERED : System.currentTimeMillis() + 50L * durationTicks;
        // Publish before ending old abilities. An end event must not be able to start a replacement.
        store.set(target.getUniqueId(), until);
        ChatUtil.castStarted(cast);
        cast.getBendingPlayer().addCooldown(cast);
        BendingListener.endBoundInputs(target);
        PrimalConnectionLease.cancelFor(target);
        for (CoreAbility active : List.copyOf(CoreAbility.getAbilitiesByInstances())) {
            if (active.getPlayer() == target && !active.isRemoved()) active.remove();
        }
        if (target.isOnline() && isLocked(target.getUniqueId())) {
            BendingBoardManager.updateAllSlots(target);
            ChatUtil.sendBrandingMessage(target, UiColors.WARNING + (sever
                    ? "Your bending is severed until an operator restores it."
                    : "Your bending is sealed for " + ((durationTicks + 19L) / 20) + "s."));
        }
        ChatUtil.sendActionBar(UiColors.hint(cast.getElement().getColor(), cast.getName(),
                UiColors.POSITIVE, sever ? "Bending severed" : "Bending sealed"), caster);
    }

    public static boolean canRestore(CommandSender sender) {
        return sender instanceof ConsoleCommandSender || sender instanceof Player p && p.isOp();
    }

    public static boolean restore(CommandSender sender, UUID id) {
        if (!Bukkit.isPrimaryThread() || !canRestore(sender) || !isLocked(id) || !store.writable()) return false;
        store.set(id, 0);
        resume(id);
        return true;
    }

    static void tick() {
        if (store != null) for (UUID id : store.tick()) resume(id);
    }

    private static void resume(UUID id) {
        Player player = Bukkit.getPlayer(id);
        if (player == null || !player.isOnline() || isLocked(id)) return;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(player);
        if (profile != null && profile.getPlayer() == player) {
            if (!profile.isPermaRemoved() && !player.isDead()) PassiveManager.registerPassives(player);
            BendingBoardManager.updateAllSlots(player);
        }
        ChatUtil.sendBrandingMessage(player, UiColors.POSITIVE + "Your Energy restriction has ended.");
    }
}
