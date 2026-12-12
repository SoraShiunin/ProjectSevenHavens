package checks;

import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.AcrobatStance;
import com.projectsevenhavens.chiblocking.WarriorStance;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.event.PlayerChangeElementEvent;
import com.projectsevenhavens.event.PlayerChangeElementEvent.Result;
import com.projectsevenhavens.event.PlayerStanceChangeEvent;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.util.ChatUtil;

/** Single-use fixture for a disposable Spigot server with two connected loopback clients. */
public final class ProfileCheck extends JavaPlugin implements Listener {
    private static final String ONE = "AuditOne", TWO = "AuditTwo", PRESET = "auditprofile";
    private static final Map<Integer,String> BINDINGS = Map.of(1, "WarriorStance", 2, "AcrobatStance",
            3, "AirBlast", 4, "WaterManipulation");
    private enum Phase { NEW, RUNNING, WAITING, FINISHED, FAILED }
    private enum BindAction { NONE, VETO_SLOT, VETO_MODE, NESTED_OPEN, REOPEN }
    private Phase phase = Phase.NEW;
    private BindAction action = BindAction.NONE;
    private Result veto;
    private Element vetoElement;
    private int hits;
    private boolean vetoStance, restoredAtCallback, leftOne, leftTwo;
    private Player one, two;
    private UUID idOne, idTwo;
    private long waterUntil, cooldownUntil;
    private BendingPlayer original, otherOriginal;
    private String step;

    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender != Bukkit.getConsoleSender()) {
            sender.sendMessage("Local console only.");
            return true;
        }
        boolean start = args.length == 1 && args[0].equalsIgnoreCase("start");
        boolean again = args.length == 1 && args[0].equalsIgnoreCase("reconnect");
        if (!(start && phase == Phase.NEW || again && phase == Phase.WAITING)) {
            sender.sendMessage("PROFILE_CHECK rejected in " + phase + ". Use start once, then reconnect after both logins.");
            return true;
        }
        phase = Phase.RUNNING;
        step = start ? "initial login" : "reconnect";
        await(() -> {
            Player a = Bukkit.getPlayerExact(ONE), b = Bukkit.getPlayerExact(TWO);
            if (a == null || b == null || again && !(leftOne && leftTwo)) return false;
            require(Bukkit.getOnlinePlayers().size() == 2 && loopback(a) && loopback(b), "isolated loopback players only");
            require(a.isOp() && !b.isOp(), "AuditOne must be op and AuditTwo non-op");
            if (!ready(a) || !ready(b) || !boardReady(a)) return false;
            if (again) {
                require(idOne.equals(a.getUniqueId()) && idTwo.equals(b.getUniqueId())
                        && a != one && b != two, "both clients must have new sessions and original UUIDs");
            }
            one = a;
            two = b;
            return true;
        }, () -> {
            if (start) begin();
            else {
                verifySaved("reconnect");
                require(ChatUtil.toggleFeedback(one), "session feedback reset on quit");
                ChatUtil.clearFeedback(one);
                phase = Phase.FINISHED;
                mark("RECONNECT_PASS");
            }
        }, 300);
        return true;
    }

    private static boolean loopback(Player p) {
        var address = p.getAddress();
        return address != null && !address.isUnresolved() && address.getAddress().isLoopbackAddress();
    }

    private static boolean ready(Player p) {
        BendingPlayer bp = BendingPlayer.getBendingPlayer(p);
        return p.isOnline() && !p.isDead() && bp != null && bp.getPlayer() == p && Preset.ready(p);
    }

    // postLoad schedules board attachment one tick after the profile enters the cache.
    private boolean boardReady(Player p) {
        return BendingBoardManager.getBoard(p).map(board -> board.isVisible()).orElse(false);
    }

    private void await(BooleanSupplier condition, Runnable next, int remaining) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (phase != Phase.RUNNING) return;
            try {
                if (condition.getAsBoolean()) next.run();
                else if (remaining > 0) await(condition, next, remaining - 1);
                else throw new AssertionError("timed out waiting for " + step);
            } catch (Throwable failure) {
                phase = Phase.FAILED;
                action = BindAction.NONE;
                veto = null;
                vetoStance = false;
                getLogger().log(Level.SEVERE, "PROFILE_CHECK FAILED at " + step, failure);
            }
        }, 1L);
    }

    private void begin() {
        idOne = one.getUniqueId();
        idTwo = two.getUniqueId();
        original = profile(one);
        otherOriginal = profile(two);
        for (Player p : new Player[]{one, two}) {
            var bp = profile(p);
            require(bp.getElements().isEmpty() && bp.getAbilities().isEmpty() && !bp.hasTempElements()
                    && !bp.isPermaRemoved() && !Preset.presetExists(p, PRESET), "fresh disposable profile required for " + p.getName());
        }
        require(ProjectSevenHavens.isDatabaseCooldownsEnabled(), "stock database cooldowns required");
        step = "non-op permissions";
        require(!two.hasPermission("bending.command.add") && !two.hasPermission("bending.command.temp.add"),
                "expected stock permission defaults");
        command(two, "add fire");
        command(two, "temp add AuditOne fire 30m");
        require(!otherOriginal.hasElement(Element.FIRE) && !original.hasElement(Element.FIRE), "unauthorized commands blocked");
        command(two, "choose earth");
        require(otherOriginal.getElements().contains(Element.EARTH), "ordinary player may choose earth");
        command(two, "bind EarthBlast 1");
        require("EarthBlast".equals(otherOriginal.getAbilities().get(1)), "independent second player bind");
        mark("NONOP_PASS");

        step = "permanent edits";
        veto(Result.CHOOSE, Element.CHI, "choose chi");
        require(original.getElements().isEmpty() && !original.isOnCooldown("ChooseElement"), "cancelled choice changed state");
        command(one, "choose chi");
        require(original.getElements().contains(Element.CHI), "allowed chi choice");
        veto(Result.ADD, Element.AIR, "add air");
        require(!original.hasElement(Element.AIR), "cancelled addition changed state");
        command(one, "add air");
        require(original.getElements().contains(Element.AIR), "allowed air addition");
        command(one, "add fire");
        require(original.getElements().contains(Element.FIRE), "fire setup");
        command(one, "bind FireBlast 5");
        veto(Result.REMOVE, Element.FIRE, "remove fire");
        require(original.getElements().contains(Element.FIRE) && "FireBlast".equals(original.getAbilities().get(5)),
                "vetoed removal preserves access and bind");
        command(one, "remove fire");
        require(!original.hasElement(Element.FIRE) && !original.getAbilities().containsKey(5), "revoked bind cleanup");
        mark("ELEMENTS_PASS");

        step = "temporary grants";
        veto(Result.TEMP_ADD, Element.WATER, "temp add AuditOne water 30m");
        require(!original.hasElement(Element.WATER), "cancelled temporary grant changed state");
        command(one, "temp add AuditOne water 30m");
        waterUntil = original.getTempElementTime(Element.WATER);
        require(waterUntil > System.currentTimeMillis() && original.hasElement(Element.WATER)
                && !original.getElements().contains(Element.WATER), "temporary water access only");
        command(one, "temp add AuditOne water 1m");
        require(original.getTempElementTime(Element.WATER) == waterUntil, "duplicate grant shortened water");
        command(one, "bind WaterManipulation 4");
        veto(Result.TEMP_REMOVE, Element.WATER, "temp remove AuditOne water");
        require(original.hasTempElement(Element.WATER) && "WaterManipulation".equals(original.getAbilities().get(4)),
                "temporary veto protects bind");
        command(one, "temp remove AuditOne water");
        require(!original.hasElement(Element.WATER) && !original.getAbilities().containsKey(4), "temporary bind cleanup");
        command(one, "temp add AuditOne water 30m");
        waterUntil = original.getTempElementTime(Element.WATER);
        mark("TEMP_PASS");

        step = "bind and hotbar";
        hits = 0;
        action = BindAction.VETO_SLOT;
        command(one, "bind AirBlast 3");
        action = BindAction.NONE;
        require(hits == 1 && !original.getAbilities().containsKey(3), "regular bind veto");
        BINDINGS.forEach((slot, name) -> command(one, "bind " + name + " " + slot));
        require(BINDINGS.equals(original.getAbilities()), "allowed permanent and temporary binds " + original.getAbilities());
        hotbar();
        mark("HOTBAR_PASS");
        step = "stance switch";
        stances();
        mark("STANCE_PASS");
        step = "help, feedback and board";
        command(one, "help");
        command(one, "help AirBlast");
        command(one, "status");
        ChatUtil.clearFeedback(one);
        command(one, "status feedback");
        require(!ChatUtil.toggleFeedback(one), "status feedback enabled");
        board();
        mark("UI_STATE_PASS (help and status dispatched, inspect client text separately)");

        presets();
        original.addCooldown("AirBlast", 60_000L, true);
        require(original.isOnCooldown("AirBlast"), "persistent cooldown initialized");
        command(one, "cooldown set AuditOne AirBlast 30m");
        await(() -> original.getCooldown("AirBlast") > System.currentTimeMillis() + 1_500_000L, this::reloadProfiles, 100);
    }

    private void presets() {
        step = "preset and cooldown";
        command(one, "preset save " + PRESET);
        require(Preset.presetExists(one, PRESET), "preset creation");
        command(one, "bind AirBlast 1");
        var before = original.savedBinds();
        require("AirBlast".equals(before.get(1)), "change before preset restore");
        var permissions = one.addAttachment(this);
        try {
            permissions.setPermission("bending.ability.WaterManipulation", false);
            command(one, "preset load " + PRESET);
            require(before.equals(original.savedBinds()), "unavailable slot replaced part of the hotbar");
        } finally {
            permissions.remove();
        }

        // A permission hook may edit the current binds or open a temporary overlay.
        var edited = new java.util.concurrent.atomic.AtomicBoolean();
        BendingPlayer.registerCanBindHook(this, (profile, ability) -> {
            if (profile == original && "WarriorStance".equals(ability.getName()) && edited.compareAndSet(false, true)) {
                profile.bindAbility("AirBlast", 7);
            }
            return java.util.Optional.empty();
        });
        command(one, "preset load " + PRESET);
        before.put(7, "AirBlast");
        require(edited.get() && before.equals(original.savedBinds()), "preset overwrote a nested bind edit");
        command(one, "preset bind " + PRESET);
        require(BINDINGS.equals(original.savedBinds()), "preset restores original bindings");
        mark("PRESET_ATOMIC_PASS");

        // Offhand exchanges are independent of the visible multi-ability labels.
        step = "offhand";
        one.getInventory().setHeldItemSlot(2);
        MultiAbilityManager.bindMultiAbility(one, "WaterArms");
        require(overlay(), "open swap overlay");
        swap(true);
        require(overlay() && BINDINGS.equals(original.savedBinds()), "canceled swap altered a binding");
        swap(false);
        var reserved = Preset.getPreset(one, Preset.OFFHAND_SWAP);
        require(!MultiAbilityManager.hasMultiAbilityBound(one) && original.savedBinds().isEmpty()
                && reserved != null && BINDINGS.equals(reserved.getAbilities()), "swap saved labels or lost ordinary binds");
        command(one, "bind AirBlast 6");
        permissions = one.addAttachment(this);
        try {
            permissions.setPermission("bending.ability.WaterManipulation", false);
            swap(false);
            require(Map.of(6, "AirBlast").equals(original.savedBinds()) && BINDINGS.equals(reserved.getAbilities()),
                    "forbidden offhand load changed either side");
        } finally {
            permissions.remove();
        }
        swap(false);
        require(BINDINGS.equals(original.savedBinds()) && Map.of(6, "AirBlast").equals(reserved.getAbilities()),
                "offhand round trip");
        mark("OFFHAND_PASS");

        step = "preset limit";
        var limit = two.addAttachment(this);
        try {
            limit.setPermission("bending.command.preset.create.5", false);
            limit.setPermission("bending.command.preset.create.2", true);
            command(two, "preset save first");
            command(two, "preset save second");
            require(Preset.presetExists(two, "first") && !Preset.presetExists(two, "second"),
                    "offhand did not count towards the preset limit");
            command(two, "bind EarthBlast 2");
            limit.setPermission("bending.command.preset.create.2", false);
            limit.setPermission("bending.command.preset.create.1", true);
            command(two, "preset load first");
            require("EarthBlast".equals(otherOriginal.getAbilities().get(2)), "loaded a preset beyond the current limit");
            limit.setPermission("bending.command.preset.create.2", true);
            command(two, "preset load first");
            require(Map.of(1, "EarthBlast").equals(otherOriginal.savedBinds()), "restored limit did not unlock preset");
        } finally {
            limit.remove();
        }
        mark("PRESET_LIMIT_PASS");

        step = "preset import and copying";
        command(one, "preset save shared");
        var share = Preset.getPreset(one, "shared");
        require(share != null, "shared preset was not saved");
        String code = share.exportToString();
        require(code != null && !code.isBlank(), "empty exported preset");
        command(two, "preset import " + code);
        var imported = Preset.getPreset(two, "shared");
        require(imported != null && BINDINGS.equals(imported.getAbilities()), "import lost bindings");
        command(two, "preset load shared");
        require(Map.of(1, "EarthBlast").equals(otherOriginal.savedBinds()), "import granted missing elements");
        command(one, "copy AuditTwo");
        require(BINDINGS.equals(original.savedBinds()), "empty eligible copy cleared the destination");
        command(one, "add air AuditTwo");
        command(two, "bind AirBlast 2");
        MultiAbilityManager.bindMultiAbility(two, "WaterArms");
        require(MultiAbilityManager.hasMultiAbilityBound(two, "WaterArms"), "source overlay not installed");
        command(one, "copy AuditTwo");
        require(Map.of(2, "AirBlast").equals(original.savedBinds()), "copy did not use source's ordinary slots");
        MultiAbilityManager.unbindMultiAbility(two);
        command(one, "remove AuditTwo air");
        command(one, "preset load " + PRESET);
        require(BINDINGS.equals(original.savedBinds()) && Map.of(1, "EarthBlast").equals(otherOriginal.savedBinds()),
                "failed to restore after copy");
        command(one, "preset list 2147483647");
        mark("PRESET_SHARING_PASS");
    }

    private void swap(boolean cancelled) {
        var item = new org.bukkit.inventory.ItemStack(org.bukkit.Material.STICK);
        var event = new org.bukkit.event.player.PlayerSwapHandItemsEvent(one, item, item.clone());
        event.setCancelled(cancelled);
        Bukkit.getPluginManager().callEvent(event);
        require(event.isCancelled() == cancelled, "swap changed vanilla cancellation");
    }

    private void hotbar() {
        one.getInventory().setHeldItemSlot(2);
        action = BindAction.VETO_MODE;
        hits = 0;
        MultiAbilityManager.bindMultiAbility(one, "WaterArms");
        require(hits == 1 && pristine(), "cancelled multi-bind altered hotbar or selection");
        hits = 0;
        action = BindAction.NESTED_OPEN;
        MultiAbilityManager.bindMultiAbility(one, "WaterArms");
        require(hits == 1 && overlay(), "nested opening must be ignored");
        var overlay = Map.copyOf(original.getAbilities());
        hits = 0;
        action = BindAction.VETO_MODE;
        MultiAbilityManager.bindMultiAbility(one, "WaterArms");
        require(hits == 1 && overlay.equals(original.getAbilities()) && overlay(), "cancelled replacement changed overlay");
        action = BindAction.REOPEN;
        hits = 0;
        MultiAbilityManager.unbindMultiAbility(one);
        require(hits == 1 && restoredAtCallback && overlay(), "unbind must restore before callback and preserve re-open");
        action = BindAction.NONE;
        MultiAbilityManager.unbindMultiAbility(one);
        require(pristine(), "original slot and saved bindings restored");
    }

    private boolean pristine() {
        return !MultiAbilityManager.hasMultiAbilityBound(one) && one.getInventory().getHeldItemSlot() == 2
                && original.getAbilities().equals(BINDINGS);
    }

    private boolean overlay() {
        return MultiAbilityManager.hasMultiAbilityBound(one, "WaterArms") && one.getInventory().getHeldItemSlot() == 0
                && !original.getAbilities().isEmpty() && !original.getAbilities().equals(BINDINGS);
    }

    private void stances() {
        require(Stamina.enabled() && !one.hasPermission("bending.stamina.bypass"), "normal stamina costs required");
        var costs = ConfigManager.staminaConfig.get();
        double first = costs.getDouble("Abilities.WarriorStance.Activation");
        double second = costs.getDouble("Abilities.AcrobatStance.Activation");
        double before = Stamina.remaining(one);
        require(first > 0 && second > 0 && before >= first + second, "expected positive and affordable stance costs");
        one.getInventory().setHeldItemSlot(0);
        var warrior = new WarriorStance(one);
        require(original.getStance() == warrior && !warrior.isRemoved(), "warrior selected");
        checkCost(before, first);
        one.getInventory().setHeldItemSlot(1);
        hits = 0;
        vetoStance = true;
        var cancelled = new AcrobatStance(one);
        vetoStance = false;
        require(hits == 1 && cancelled.isRemoved() && !warrior.isRemoved() && original.getStance() == warrior,
                "cancelled switch must preserve warrior");
        checkCost(before, first);
        var acrobat = new AcrobatStance(one);
        require(original.getStance() == acrobat && !acrobat.isRemoved() && warrior.isRemoved(), "accepted stance switch");
        checkCost(before, first + second);
        acrobat.remove();
        require(original.getStance() == null, "stance cleanup");
        one.getInventory().setHeldItemSlot(2);
    }

    private void checkCost(double before, double expected) {
        double actual = before - Stamina.remaining(one);
        require(Math.abs(actual - expected) < 0.000001, "stance cost expected " + expected + " actual " + actual);
    }

    private void board() {
        if (BendingBoardManager.isDisabled(one)) command(one, "board");
        var visible = BendingBoardManager.getBoard(one).orElseThrow();
        require(visible.isVisible(), "board visible");
        command(one, "board");
        require(BendingBoardManager.isDisabled(one) && !visible.isVisible()
                && BendingBoardManager.getBoard(one).isEmpty(), "board disabled and detached");
        command(one, "board");
        require(!BendingBoardManager.isDisabled(one) && BendingBoardManager.getBoard(one).orElseThrow().isVisible(),
                "board shown after toggle");
        // No tick passes between these operations. Even a short child timer must reach its bound slot.
        var slot = one.getScoreboard().getTeam("slot3");
        require(slot != null && slot.getSuffix().contains("AirBlast"), "missing slot 3");
        original.addCooldown("AirBlast:source", 500L);
        require(slot.getSuffix().contains("Source"), "short source timer was not drawn immediately");
        original.addCooldown("AirBlast", 10_000L);
        require(slot.getSuffix().contains("Source") && slot.getSuffix().contains("10s"), "overlapping timers");
        original.removeCooldown("AirBlast:source");
        require(!slot.getSuffix().contains("Source") && slot.getSuffix().contains("10s"), "ordinary cooldown lost");
        original.removeCooldown("AirBlast");
        require(!slot.getSuffix().contains("["), "stale slot timer");
        mark("IMMEDIATE_TIMER_PASS");
    }

    private void reloadProfiles() {
        cooldownUntil = original.getCooldown("AirBlast");
        mark("PRESET_COOLDOWN_PASS");
        step = "reload";
        require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "b reload"), "reload dispatch");
        await(() -> ready(one) && ready(two) && boardReady(one) && profile(one) != original && profile(two) != otherOriginal, () -> {
            verifySaved("reload");
            ChatUtil.clearFeedback(one);
            command(one, "status feedback");
            phase = Phase.WAITING;
            mark("START_PASS");
        }, 300);
    }

    private void verifySaved(String stage) {
        step = stage + " saved state";
        var a = profile(one);
        var b = profile(two);
        require(a.getElements().size() == 2 && a.getElements().contains(Element.AIR)
                && a.getElements().contains(Element.CHI) && !a.hasElement(Element.FIRE), stage + " permanent access");
        require(a.hasTempElement(Element.WATER) && a.getTempElementTime(Element.WATER) == waterUntil,
                stage + " exact temporary deadline");
        require(a.getAbilities().equals(BINDINGS) && !MultiAbilityManager.hasMultiAbilityBound(one),
                stage + " saved hotbar " + a.getAbilities());
        require(a.isOnCooldown("AirBlast") && a.getCooldown("AirBlast") == cooldownUntil, stage + " exact cooldown deadline");
        var saved = Preset.getPreset(one, PRESET);
        require(saved != null && BINDINGS.equals(saved.getAbilities()), stage + " saved preset");
        var imported = Preset.getPreset(two, "shared");
        require(imported != null && BINDINGS.equals(imported.getAbilities()), stage + " imported preset");
        var offhand = Preset.getPreset(one, Preset.OFFHAND_SWAP);
        require(offhand != null && Map.of(6, "AirBlast").equals(offhand.getAbilities()), stage + " offhand preset");
        require(b.getElements().size() == 1 && b.hasElement(Element.EARTH)
                && Map.of(1, "EarthBlast").equals(b.getAbilities()) && !Preset.presetExists(two, PRESET),
                stage + " second player independent");
        require(!BendingBoardManager.isDisabled(one) && BendingBoardManager.getBoard(one).orElseThrow().isVisible(),
                stage + " board restored");
        mark("SAVED_PASS " + stage);
    }

    private void veto(Result result, Element element, String text) {
        hits = 0;
        veto = result;
        vetoElement = element;
        command(one, text);
        veto = null;
        require(hits == 1, "expected one " + result + " veto for " + text + ", saw " + hits);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void edit(PlayerChangeElementEvent event) {
        if (phase == Phase.RUNNING && veto != null && event.getResult() == veto
                && event.getTarget().getUniqueId().equals(idOne) && event.getElement() == vetoElement) {
            hits++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void bind(PlayerBindChangeEvent event) {
        if (phase != Phase.RUNNING || action == BindAction.NONE || !event.getPlayer().getUniqueId().equals(idOne)) return;
        if (!event.isMultiAbility()) {
            if (action == BindAction.VETO_SLOT && event.isBinding() && event.getSlot() == 3 && "AirBlast".equals(event.getAbility())) {
                hits++;
                event.setCancelled(true);
            }
            return;
        }
        if (!"WaterArms".equals(event.getAbility())) return;
        if (event.isBinding() && action == BindAction.VETO_MODE) {
            hits++;
            event.setCancelled(true);
        } else if (event.isBinding() && action == BindAction.NESTED_OPEN) {
            if (++hits == 1) MultiAbilityManager.bindMultiAbility(one, "WaterArms");
        } else if (!event.isBinding() && action == BindAction.REOPEN) {
            restoredAtCallback = pristine();
            if (++hits == 1) MultiAbilityManager.bindMultiAbility(one, "WaterArms");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void stance(PlayerStanceChangeEvent event) {
        if (vetoStance && event.getPlayer() == one && "WarriorStance".equals(event.getOldStance())
                && "AcrobatStance".equals(event.getNewStance())) {
            hits++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent event) {
        if (phase != Phase.WAITING) return;
        if (event.getPlayer() == one) leftOne = true;
        if (event.getPlayer() == two) leftTwo = true;
    }

    private static void command(Player player, String text) {
        require(Bukkit.dispatchCommand(player, "b " + text), "command dispatch /b " + text);
    }

    private static BendingPlayer profile(Player player) {
        return BendingPlayer.getBendingPlayer(player);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }

    private void mark(String message) {
        getLogger().info("PROFILE_CHECK " + message);
    }
}
