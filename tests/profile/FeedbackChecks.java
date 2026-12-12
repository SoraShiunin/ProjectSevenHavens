package checks;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.permissions.PermissionAttachment;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirInput;
import com.projectsevenhavens.airbending.combo.AirSweep;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.RaiseEarthWall;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ChatUtil;

/** Drive real admission, cooldown and listener paths. Only the deferred chat receiver is wrapped. */
final class FeedbackChecks implements Listener {
    private final ProfileCheck plugin;
    private final Player one, two, firstReceiver, secondReceiver;
    private final BendingPlayer air, earth;
    private final int otherSlot;
    private final ProfileCheck.Reply messages = new ProfileCheck.Reply();
    private final List<Supplier<Runnable>> trials = List.of(this::protectedArea, this::access, this::cancelled,
            this::recovery, () -> column(false), () -> column(true), this::replaced, this::changedSlot, this::revoked,
            this::changedSession, this::selection, this::blockedRecipe, this::combo);
    private int index, pause;
    private Runnable verify;
    private PermissionAttachment permission;
    private boolean protection, cancelBlast, pendingAtCombo;

    FeedbackChecks(ProfileCheck plugin, Player one, Player two) {
        this.plugin = plugin;
        this.one = one;
        this.two = two;
        air = BendingPlayer.getBendingPlayer(one);
        earth = BendingPlayer.getBendingPlayer(two);
        firstReceiver = ProfileCheck.capture(one, messages);
        secondReceiver = ProfileCheck.capture(two, messages);
        otherSlot = two.getInventory().getHeldItemSlot();
        check("AirBlast".equals(air.getBoundAbilityName()) && !air.getAbilities().containsKey(5)
                && !air.getAbilities().containsKey(6) && !earth.getAbilities().containsKey(5), "unexpected fixture slots");
    }

    // ProfileCheck polls once per server tick. Leave both deferred hint ticks, then inspect the result.
    boolean advance() {
        if (pause > 0) { pause--; return false; }
        try {
            if (verify != null) {
                verify.run();
                check(!pending(one) && !pending(two), "input did not expire in trial " + index);
                reset();
            }
            if (index == trials.size()) return true;
            check(ChatUtil.toggleFeedback(one), "feedback already enabled");
            verify = trials.get(index++).get();
            pause = 2;
            return false;
        } catch (RuntimeException | Error failure) {
            reset();
            throw failure;
        }
    }

    private void reset() {
        ChatUtil.clearFeedback(one);
        ChatUtil.clearFeedback(two);
        messages.lines.clear();
        if (protection) { RegionProtection.unloadPlugin(plugin); protection = false; }
        if (permission != null) { permission.remove(); permission = null; }
        if (AirInput.active(one, "AirBlast")) AirInput.slotChanged(one, 4);
        one.getInventory().setHeldItemSlot(2);
        two.getInventory().setHeldItemSlot(otherSlot);
        earth.getAbilities().remove(5, "RaiseEarth");
        if (air.getCooldowns().containsKey("AirBlast")) air.removeCooldown("AirBlast");
        if (earth.getCooldowns().containsKey("RaiseEarthPillar")) earth.removeCooldown("RaiseEarthPillar");
        if (earth.getCooldowns().containsKey("RaiseEarthWall")) earth.removeCooldown("RaiseEarthWall");
    }

    private Runnable protectedArea() {
        int[] calls = {0};
        boolean[] deny = {false};
        check(!RegionProtection.getActiveProtections().containsKey(plugin), "fixture protection already registered");
        RegionProtection.registerRegionProtection(plugin, (player, location, ability) -> {
            if (!player.getUniqueId().equals(one.getUniqueId()) || !(ability instanceof AirBlast)) return false;
            calls[0]++;
            return deny[0];
        });
        protection = true;
        check(!RegionProtection.isRegionProtected(one, one.getLocation(), air.getBoundAbility()) && calls[0] == 1,
                "same-location allow hook ran twice");
        RegionProtection.invalidate(one);
        check(!RegionProtection.isRegionProtected(one, one.getLocation().add(2, 0, 0), air.getBoundAbility()) && calls[0] == 3,
                "distinct caster and destination were not both checked");
        RegionProtection.invalidate(one);
        calls[0] = 0;
        deny[0] = true;
        ChatUtil.castInput(firstReceiver);
        check(calls[0] == 0, "input preview called a region hook");
        check(!air.canBend(air.getBoundAbility()) && calls[0] == 1, "protected cast admitted or hook replayed");
        RegionProtection.invalidate(one); // A second probe must not be hidden by the block cache.
        return () -> {
            check(calls[0] == 1, "deferred feedback replayed a protection hook");
            only("AirBlast · protected here");
        };
    }

    private Runnable access() {
        permission = one.addAttachment(plugin);
        permission.setPermission("bending.ability.AirBlast", false);
        ChatUtil.castInput(firstReceiver);
        check(!air.canBend(air.getBoundAbility()), "missing permission did not deny input");
        return () -> only("AirBlast · ability permission missing");
    }

    @EventHandler public void start(AbilityStartEvent event) {
        if (cancelBlast && event.getAbility() instanceof AirBlast blast && blast.getPlayer() == one)
            event.setCancelled(true);
        if (event.getAbility() instanceof AirSweep sweep && sweep.getPlayer() == one)
            pendingAtCombo = pending(one);
    }

    private Runnable cancelled() {
        cancelBlast = true;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        try {
            double before = Stamina.remaining(one);
            ChatUtil.castInput(firstReceiver);
            var cast = new AirBlast(one);
            check(cast.isRemoved() && !cast.isStarted() && !air.isOnCooldown("AirBlast")
                    && before == Stamina.remaining(one), "cancelled AirBlast started or charged");
        } finally {
            cancelBlast = false;
            HandlerList.unregisterAll(this);
        }
        return () -> only("AirBlast · cast cancelled");
    }

    private void blocked() {
        air.addCooldown("AirBlast", 30_000L);
        ChatUtil.castInput(firstReceiver);
        check(pending(one) && !air.canBend(air.getBoundAbility()), "AirBlast recovery was not exercised");
    }

    private Runnable recovery() {
        blocked();
        ChatUtil.castInput(secondReceiver);
        check(!pending(two), "opt-in leaked to the other player");
        return () -> {
            only("AirBlast on cooldown (");
            ChatUtil.castInput(firstReceiver);
            check(!pending(one), "feedback rate limit bypassed");
        };
    }

    private Runnable column(boolean sneak) {
        check(ChatUtil.toggleFeedback(two), "second player was already opted in");
        earth.getAbilities().put(5, "RaiseEarth");
        two.getInventory().setHeldItemSlot(4);
        earth.addCooldown("RaiseEarthPillar", 30_000L);
        earth.addCooldown("RaiseEarthWall", 30_000L);
        ChatUtil.castInput(secondReceiver, sneak);
        CoreAbility cast = sneak ? new RaiseEarthWall(two) : new RaiseEarth(two);
        check(!cast.isStarted() && !earth.isOnCooldown("RaiseEarth"), "child recovery blocked the whole move");
        return () -> only("RaiseEarth · " + (sneak ? "Wall" : "Pillar") + " on cooldown (");
    }

    private Runnable replaced() {
        blocked();
        air.addCooldown("AirBlast", 60_000L);
        return this::silent;
    }

    private Runnable changedSlot() {
        blocked();
        one.getInventory().setHeldItemSlot(3);
        return this::silent;
    }

    private Runnable revoked() {
        blocked();
        permission = one.addAttachment(plugin);
        permission.setPermission("bending.command.status", false);
        return this::silent;
    }

    private Runnable changedSession() {
        blocked();
        ChatUtil.clearFeedback(one);
        check(ChatUtil.toggleFeedback(one), "could not re-enable feedback");
        return this::silent;
    }

    private Runnable selection() {
        double before = Stamina.remaining(one);
        ChatUtil.castInput(firstReceiver, true);
        AirBlast.setOrigin(one);
        check(pending(one) && AirInput.active(one, "AirBlast") && before == Stamina.remaining(one)
                && !air.isOnCooldown("AirBlast"), "free AirBlast selection failed or charged");
        return this::silent;
    }

    private Runnable blockedRecipe() {
        ComboManager.forget(one);
        boolean previous = Commands.isToggledForAll;
        try {
            double before = Stamina.remaining(one);
            air.addCooldown("AirBlast", 30_000L);
            ComboManager.punch(one, false);
            check(air.isOnCooldown("AirBlast") && ComboManager.getRecentlyUsedAbilities(one, 32).size() == 1,
                    "a cooling move must still contribute to a recipe");
            check(!RegionProtection.getActiveProtections().containsKey(plugin), "fixture protection already registered");
            RegionProtection.registerRegionProtection(plugin, (player, location, ability) ->
                    player == one && ability instanceof AirBlast);
            protection = true;
            RegionProtection.invalidate(one);
            check(!ComboManager.sneak(one, true) && ComboManager.getRecentlyUsedAbilities(one, 32).isEmpty(),
                    "protected release consumed input or retained the recipe prefix");
            RegionProtection.unloadPlugin(plugin);
            protection = false;
            ComboManager.punch(one, false);
            check(ComboManager.getRecentlyUsedAbilities(one, 32).size() == 1, "fresh recipe after protection");
            Commands.isToggledForAll = true;
            check(!ComboManager.punch(one, false) && ComboManager.getRecentlyUsedAbilities(one, 32).isEmpty(),
                    "disabled punch retained a recipe");
            check(before == Stamina.remaining(one), "recording a gesture spent stamina");
        } finally {
            Commands.isToggledForAll = previous;
            ComboManager.forget(one);
            air.removeCooldown("AirBlast");
        }
        return this::silent;
    }

    private Runnable combo() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        ComboManager.forget(one);
        air.getAbilities().put(5, "AirSwipe");
        air.getAbilities().put(6, "AirBurst");
        try {
            one.getInventory().setHeldItemSlot(4);
            ComboManager.punch(one, false);
            ComboManager.punch(one, false);
            one.getInventory().setHeldItemSlot(5);
            ComboManager.sneak(one, false);
            Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(one, Action.LEFT_CLICK_AIR,
                    one.getInventory().getItemInMainHand(), null, BlockFace.SELF, EquipmentSlot.HAND));
            check(CoreAbility.hasAbility(one, AirSweep.class) && air.isOnCooldown("AirSweep"), "AirSweep did not consume punch");
            check(pendingAtCombo && !pending(one), "AirSweep did not discard the ordinary AirBurst input");
        } finally {
            HandlerList.unregisterAll(this);
            var sweep = CoreAbility.getAbility(one, AirSweep.class);
            if (sweep != null) sweep.remove();
            if (air.isOnCooldown("AirSweep")) air.removeCooldown("AirSweep");
            ComboManager.forget(one);
            one.getInventory().setHeldItemSlot(2);
            air.getAbilities().remove(5, "AirSwipe");
            air.getAbilities().remove(6, "AirBurst");
        }
        return this::silent;
    }

    // Observe the outstanding request without changing its deadline or bypassing the real scheduler.
    private static boolean pending(Player player) {
        try {
            var sessions = (Map<?, ?>) ProfileCheck.field(ChatUtil.class, "FEEDBACK").get(null);
            Object state = sessions.get(player.getUniqueId());
            return state != null && ProfileCheck.field(state.getClass(), "pending").get(state) != null;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("feedback fixture no longer matches implementation", error);
        }
    }

    private void only(String expected) {
        check(messages.lines.size() == 1 && messages.lines.getFirst().startsWith(expected),
                "expected one " + expected + " hint, got " + messages.lines);
    }

    private void silent() {
        check(messages.lines.isEmpty(), "stale or spurious feedback in trial " + index + " " + messages.lines);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
