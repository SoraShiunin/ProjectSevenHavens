package checks;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.DisplaySlot;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoard;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.AcrobatStance;
import com.projectsevenhavens.chiblocking.WarriorStance;
import com.projectsevenhavens.command.ElementMenu;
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
    private static final NamespacedKey HIDE_STAMINA = new NamespacedKey("projectsevenhavens", "hide_stamina_bar");
    private static final Map<Integer,String> BINDINGS = Map.of(1, "WarriorStance", 2, "AcrobatStance",
            3, "AirBlast", 4, "WaterManipulation");
    private enum Phase { NEW, RUNNING, WAITING, FINISHED, FAILED }
    private enum BindAction { NONE, VETO_SLOT, VETO_CLEAR, VETO_MODE, NESTED_OPEN, REOPEN }
    private Phase phase = Phase.NEW;
    private BindAction action = BindAction.NONE;
    private Result veto;
    private Element vetoElement;
    private int hits;
    private int ordinaryChoices;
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
        menus();
    }

    private static boolean closed(Player p) {
        return p.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING;
    }

    private static boolean showing(Player p, int slot, Material icon) {
        var top = p.getOpenInventory().getTopInventory();
        return top.getSize() == 54 && top.getItem(slot) != null && top.getItem(slot).getType() == icon;
    }

    // Exercise the listeners on the connected player's real server view. No packet or rendering claims.
    private static void click(Player p, int slot, ClickType type, boolean denied) {
        var view = p.getOpenInventory();
        var event = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER, slot, type,
                type == ClickType.SHIFT_LEFT ? InventoryAction.MOVE_TO_OTHER_INVENTORY : InventoryAction.PICKUP_ALL);
        event.setCancelled(denied);
        Bukkit.getPluginManager().callEvent(event);
        require(event.isCancelled(), "menu allowed inventory mutation at " + slot);
    }

    private static void click(Player p, int slot) {
        click(p, slot, ClickType.LEFT, false);
    }

    private void menus() {
        step = "element menu access";
        var access = two.addAttachment(this);
        try {
            access.setPermission("bending.command.choose", false);
            command(two, "choose");
            require(closed(two), "denied /b choose opened a menu");
            Bukkit.dispatchCommand(two, "elements");
            require(closed(two), "denied /elements opened a menu");
            access.setPermission("bending.command.choose", true);
            access.setPermission("bending.command.choose.fire", false);
            require(Bukkit.dispatchCommand(two, "elements fire") && closed(two), "denied element opened confirmation");
            var choices = ProjectSevenHavens.plugin.getCommand("elements").tabComplete(two, "elements", new String[]{""});
            require(choices.contains("Earth") && !choices.contains("Fire") && !choices.contains("Primal")
                    && !choices.contains("Avatar"), "unfiltered element suggestions " + choices);
            require(Bukkit.dispatchCommand(two, "elements") && showing(two, 14, Material.GRASS_BLOCK)
                    && two.getOpenInventory().getTopInventory().getItem(16) == null, "permission-filtered menu");
            click(two, 16);
            click(two, 14, ClickType.SHIFT_LEFT, false);
            click(two, 54);
            click(two, 14, ClickType.LEFT, true);
            var drag = new InventoryDragEvent(two.getOpenInventory(), new ItemStack(Material.AIR), new ItemStack(Material.STONE), false,
                    Map.of(14, new ItemStack(Material.STONE)));
            Bukkit.getPluginManager().callEvent(drag);
            require(drag.isCancelled(), "menu allowed drag");
        } finally {
            access.remove();
        }
        await(() -> true, this::reviewMenu, 0);
    }

    private void reviewMenu() {
        require(showing(two, 14, Material.GRASS_BLOCK) && otherOriginal.getElements().isEmpty(),
                "denied, bottom or shifted click reached confirmation");
        reminders();
        command(two, "ch");
        require(showing(two, 14, Material.GRASS_BLOCK), "choose alias did not open menu");
        click(two, 14);
        click(two, 10);
        step = "review and cancel";
        await(() -> showing(two, 38, Material.LIME_DYE), () -> {
            require(showing(two, 22, Material.GRASS_BLOCK) && otherOriginal.getElements().isEmpty(),
                    "selection committed without review or duplicate click replaced the choice");
            click(two, 53);
            await(() -> closed(two), this::cancelMenu, 10);
        }, 10);
    }

    // Advance only this disposable login's due time. Keep real permission, profile and inventory checks.
    static java.lang.reflect.Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        var result = owner.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private void reminders() {
        step = "element reminder gates and bounds";
        try {
            var menu = field(ElementMenu.class, "active").get(null);
            var reminders = field(ElementMenu.class, "reminders").get(menu);
            var type = reminders.getClass();
            var sessions = (Map<?, ?>) field(type, "sessions").get(reminders);
            var session = sessions.get(idTwo);
            require(session != null && sessions.size() == 2, "one reminder budget per connected player");
            var due = field(session.getClass(), "due");
            var sent = field(session.getClass(), "sent");
            var clock = field(type, "seconds");
            var sweep = type.getDeclaredMethod("sweep");
            sweep.setAccessible(true);
            require(field(type, "delay").getInt(reminders) == 30 && field(type, "interval").getInt(reminders) == 300
                    && field(type, "maximum").getInt(reminders) == 3, "stock reminder settings");
            int before = sent.getInt(session);
            due.setLong(session, 0L);
            sweep.invoke(reminders);
            require(sent.getInt(session) == before && due.getLong(session) == clock.getLong(reminders) + 300,
                    "open inventory consumed reminder budget or failed to defer");
            two.closeInventory();
            var access = two.addAttachment(this);
            try {
                access.setPermission("bending.command.choose", false);
                due.setLong(session, 0L);
                sweep.invoke(reminders);
                require(sent.getInt(session) == before, "permission denial consumed a reminder");
            } finally {
                access.remove();
            }
            for (int expected = before + 1; expected <= 4; expected++) {
                due.setLong(session, 0L);
                sweep.invoke(reminders);
                require(sent.getInt(session) == Math.min(expected, 3), "eligible reminder count or cap " + expected);
                sweep.invoke(reminders);
                require(sent.getInt(session) == Math.min(expected, 3), "reminder repeated before its deadline");
            }
            mark("ELEMENT_REMINDER_BUDGET_PASS");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("reminder fixture no longer matches implementation", error);
        }
    }

    private void cancelMenu() {
        require(otherOriginal.getElements().isEmpty() && ordinaryChoices == 0, "cancel committed an element");
        require(Bukkit.dispatchCommand(two, "elements earth") && showing(two, 38, Material.LIME_DYE),
                "typed /elements did not request confirmation");
        click(two, 38);
        two.closeInventory();
        await(() -> true, this::staleMenu, 0);
    }

    private void staleMenu() {
        step = "menu close, stale profile and event veto";
        require(otherOriginal.getElements().isEmpty() && ordinaryChoices == 0, "closed view committed queued choice");
        require(Bukkit.dispatchCommand(two, "elements earth") && showing(two, 38, Material.LIME_DYE), "stale view setup");
        click(two, 38);
        command(one, "temp add AuditTwo water 30m");
        require(otherOriginal.hasTempElement(Element.WATER), "late temporary grant setup");
        require(Bukkit.dispatchCommand(one, "elements chi") && showing(one, 38, Material.LIME_DYE), "veto setup");
        hits = 0;
        veto = Result.CHOOSE;
        vetoElement = Element.CHI;
        click(one, 38);
        await(() -> closed(one) && closed(two), () -> {
            veto = null;
            require(hits == 1 && original.getElements().isEmpty() && !original.isOnCooldown("ChooseElement"), "menu veto");
            require(ordinaryChoices == 0 && otherOriginal.getElements().isEmpty() && otherOriginal.hasTempElement(Element.WATER),
                    "stale confirmation changed access");
            command(one, "temp remove AuditTwo water");
            require(!otherOriginal.hasTempElements(), "temporary setup cleanup");
            deniedMenu();
        }, 10);
    }

    private void deniedMenu() {
        step = "permission revoked after click";
        require(Bukkit.dispatchCommand(two, "elements earth") && showing(two, 38, Material.LIME_DYE), "revocation setup");
        click(two, 38);
        var access = two.addAttachment(this);
        access.setPermission("bending.command.choose.earth", false);
        await(() -> true, () -> {
            access.remove();
            require(closed(two) && ordinaryChoices == 0 && otherOriginal.getElements().isEmpty(), "lost permission was ignored");
            step = "ordinary menu confirmation";
            command(two, "choose");
            require(showing(two, 14, Material.GRASS_BLOCK), "no-argument /b choose");
            click(two, 14);
            await(() -> showing(two, 38, Material.LIME_DYE), () -> {
                click(two, 38);
                click(two, 38);
                await(() -> closed(two), this::confirmedMenu, 10);
            }, 10);
        }, 0);
    }

    private void confirmedMenu() {
        require(ordinaryChoices == 1 && otherOriginal.getElements().equals(java.util.List.of(Element.EARTH)),
                "ordinary confirmation did not apply exactly once");
        Bukkit.dispatchCommand(two, "elements air");
        require(closed(two) && !otherOriginal.hasElement(Element.AIR), "menu bypassed rechoose permission");
        command(one, "remove AuditTwo earth");
        require(otherOriginal.getElements().isEmpty(), "restore ordinary fresh choice");
        mark("ELEMENT_MENU_PASS");
        step = "non-op permissions";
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
        commandHelp();
        step = "help, feedback and board";
        command(one, "help");
        command(one, "help AirBlast");
        command(one, "status");
        ChatUtil.clearFeedback(one);
        command(one, "status feedback");
        require(!ChatUtil.toggleFeedback(one), "status feedback enabled");
        board();
        // Simulate provisional held-slot notifications that never commit to the inventory.
        BendingBoardManager.changeActiveSlot(one, 2);
        BendingBoardManager.changeActiveSlot(one, 4);
        require(one.getScoreboard().getTeam("slot4").getPrefix().contains(">"), "provisional held slot missing");
        await(() -> true, this::afterBoard, 1);
    }

    private void afterBoard() {
        require(one.getInventory().getHeldItemSlot() == 2 && one.getScoreboard().getTeam("slot3").getPrefix().contains(">")
                && !one.getScoreboard().getTeam("slot4").getPrefix().contains(">"), "uncommitted slot survived next tick");
        mark("UI_STATE_PASS (help and status dispatched, inspect client text separately)");
        step = "cast feedback and input ownership";
        await(new FeedbackChecks(this, one, two)::advance, this::afterFeedback, 100);
    }

    private void afterFeedback() {
        require(pristine() && otherOriginal.savedBinds().equals(Map.of(1, "EarthBlast")), "feedback fixture leaked bindings");
        mark("FEEDBACK_PASS");
        presets();
        togglePreferences();
        original.addCooldown("AirBlast", 60_000L, true);
        require(original.isOnCooldown("AirBlast"), "persistent cooldown initialized");
        command(one, "cooldown set AuditOne AirBlast 30m");
        await(() -> original.getCooldown("AirBlast") > System.currentTimeMillis() + 1_500_000L, this::reloadProfiles, 100);
    }

    private void presets() {
        step = "preset and cooldown";
        command(one, "preset save mist-kit");
        require(Preset.presetExists(one, "mist-kit"), "hyphenated preset creation");
        hits = 0;
        action = BindAction.VETO_CLEAR;
        command(one, "clear");
        action = BindAction.NONE;
        require(hits == 1 && BINDINGS.equals(original.savedBinds()), "clear all applied a partial vetoed edit");
        command(one, "clear");
        require(original.savedBinds().isEmpty(), "clear all left occupied slots");
        command(one, "preset load mist-kit");
        require(BINDINGS.equals(original.savedBinds()), "hyphenated preset restore");
        command(one, "preset remove mist-kit");
        mark("CLEAR_PRESET_PASS");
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

    // Capture server output without intercepting network packets. Both command senders
    // use their connected players' real profiles, inventory, permissions and view data.
    static final class Reply extends Player.Spigot {
        final List<String> lines = new ArrayList<>();
        final List<ClickEvent> clicks = new ArrayList<>();

        @Override public void sendMessage(BaseComponent message) {
            lines.add(org.bukkit.ChatColor.stripColor(message.toPlainText()));
            collect(message);
        }

        @Override public void sendMessage(BaseComponent... messages) {
            for (var message : messages) sendMessage(message);
        }

        private void collect(BaseComponent part) {
            if (part.getClickEvent() != null) clicks.add(part.getClickEvent());
            if (part.getExtra() != null) part.getExtra().forEach(this::collect);
        }

        boolean link(ClickEvent.Action action, String command) {
            return clicks.stream().anyMatch(click -> click.getAction() == action && command.equals(click.getValue()));
        }

        boolean runs(String command) { return link(ClickEvent.Action.RUN_COMMAND, command); }
    }

    static Player capture(Player player, Reply result) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, values) -> {
                    if (method.getName().equals("spigot")) return result;
                    if (method.getName().equals("sendMessage")) {
                        for (Object value : values) {
                            if (value instanceof String text) result.lines.add(org.bukkit.ChatColor.stripColor(text));
                            if (value instanceof String[] lines) for (String line : lines)
                                result.lines.add(org.bukkit.ChatColor.stripColor(line));
                        }
                        return null;
                    }
                    return method.invoke(player, values);
                });
    }

    private static Reply reply(Player player, String... args) {
        var result = new Reply();
        var sender = capture(player, result);
        require(ProjectSevenHavens.plugin.getCommand("projectsevenhavens").execute(sender, "b", args),
                "help dispatch " + String.join(" ", args));
        return result;
    }

    private static void modes(Player player, String ability, String... names) {
        var card = reply(player, "h", ability);
        var numbered = card.lines.stream().filter(line -> line.matches("[1-9]\\. .*")).toList();
        require(numbered.size() == names.length, ability + " mode count " + numbered);
        for (int i = 0; i < names.length; i++) {
            String prefix = (i + 1) + ". " + names[i] + " · ";
            require(numbered.get(i).startsWith(prefix) && numbered.get(i).length() > prefix.length(),
                    ability + " slot " + (i + 1) + " missing control or in wrong order: " + numbered.get(i));
        }
        require(card.runs("/b display"), ability + " missing return to saved page");
        if (ability.equals("WaterArms")) require(numbered.get(3).contains("sneak and punch once"),
                "Grab help no longer describes the throw input");
    }

    private void commandHelp() {
        step = "help shortcuts, mode controls and browser";
        var root = ProjectSevenHavens.plugin.getCommand("projectsevenhavens");
        var aliases = root.tabComplete(one, "b", new String[]{""});
        require(aliases.containsAll(List.of("h", "b", "c", "d", "t", "p", "pa", "s", "cr", "w", "rm"))
                && aliases.size() == aliases.stream().distinct().count(), "missing or duplicate shortcuts");
        require(root.tabComplete(two, "b", new String[]{"h", "waterar"}).contains("WaterArms")
                && root.tabComplete(two, "b", new String[]{"d", "water", ""})
                    .containsAll(List.of("Combat", "Utility", "Movement", "Combos", "Passives", "catalog", "learned")),
                "shortcut completion does not expose abilities or categories");

        var denied = two.addAttachment(this);
        try {
            denied.setPermission("bending.command.bind", false);
            denied.setPermission("bending.command.remove", false);
            denied.setPermission("bending.ability.WaterArms.Grab", false);
            var hints = root.tabComplete(two, "b", new String[]{""});
            require(java.util.Collections.disjoint(hints, List.of("b", "bind", "rm", "remove")), "denied shortcuts visible");
            var menu = reply(two, "help");
            require(menu.runs("/b display") && menu.runs("/b help 1")
                    && menu.link(ClickEvent.Action.SUGGEST_COMMAND, "/b help ")
                    && !menu.link(ClickEvent.Action.SUGGEST_COMMAND, "/b bind ")
                    && !menu.link(ClickEvent.Action.SUGGEST_COMMAND, "/b remove "), "permission-filtered help links");
            require(!reply(two, "h", "EarthBlast").runs("/b bind EarthBlast"), "denied selected-slot bind");
            require(reply(two, "h", "WaterArms").lines.stream().anyMatch(s -> s.startsWith("4. Grab (unavailable)")),
                    "restricted mode missing its lock or shifted slots");
        } finally {
            denied.remove();
        }
        var air = reply(one, "help", "AirBlast");
        require(air.runs("/b bind AirBlast") && air.runs("/b bind AirBlast 1") && air.runs("/b bind AirBlast 9"),
                "selected or numbered quick binds missing");
        var extraction = reply(two, "h", "Extraction");
        require(extraction.runs("/b display") && extraction.lines.stream().noneMatch(s -> s.contains("/b extraction ")),
                "ordinary ability help confused with privileged receipt commands");
        var dome = reply(one, "h", "EarthDome");
        require(dome.lines.stream().anyMatch(s -> s.startsWith("Recipe: "))
                && dome.lines.stream().anyMatch(s -> s.startsWith("Projected recipe: "))
                && !dome.runs("/b bind EarthDome"), "combo recipes or bind exclusion lost");
        require(original.canIcebend() && !otherOriginal.canIcebend(), "ice access fixture");
        var withoutIce = reply(two, "h", "WaterArms").lines;
        require(withoutIce.stream().anyMatch(line -> line.startsWith("5. Freeze (unavailable) · "))
                && withoutIce.stream().anyMatch(line -> line.startsWith("6. Spear · ")),
                "only Freeze requires icebending: " + withoutIce);
        modes(one, "WaterArms", "Pull", "Punch", "Grapple", "Grab", "Freeze", "Spear", "Cling", "Ending");
        modes(one, "Flight", "Soar", "Glide", "Levitate", "Ending");
        modes(one, "SelfScale", "Huge", "Jump", "Break", "Synergize", "EnergyRelease", "Tiny", "Exit");
        modes(one, "LightForm", "Shower", "Armor", "Attack", "Hover", "Float", "Shoot", "Exit");

        var key = new NamespacedKey("projectsevenhavens", "ability_list");
        var data = one.getPersistentDataContainer();
        String old = data.get(key, PersistentDataType.STRING);
        try {
            command(one, "d wc catalog");
            require("Water Combos 1 catalog".equals(data.get(key, PersistentDataType.STRING)), "compound display alias");
            var saved = reply(one, "display");
            require(saved.runs("/b list Water Combos 1 learned") && saved.runs("/b list Water Combat 1 catalog"),
                    "saved filter or tab links lost");
            var global = reply(one, "d", "global", "passive", "learned");
            require(global.runs("/b help WallRun") && global.runs("/b display binds"), "global passive or bind navigation missing");
            require(reply(one, "d", "binds").runs("/b help AirBlast"), "bound ability missing its help link");
            reply(one, "list", "all", "Combat", "2", "catalog");
            require("all Combat 2 catalog".equals(data.get(key, PersistentDataType.STRING)), "catalog page not saved");
            reply(one, "h", "AirBlast");
            require(reply(one, "d").runs("/b list all Combat 1 catalog"), "return lost page or previous link");
            command(one, "d all Combat 0 learned");
            require("all Combat 2 catalog".equals(data.get(key, PersistentDataType.STRING)), "invalid page replaced saved view");
        } finally {
            if (old == null) data.remove(key);
            else data.set(key, PersistentDataType.STRING, old);
        }
        require(BINDINGS.equals(original.getAbilities()) && "EarthBlast".equals(otherOriginal.getAbilities().get(1)),
                "help or browsing changed a bind");
        mark("HELP_BROWSER_PASS");
    }

    private void togglePreferences() {
        step = "parent and subelement preferences";
        require(original.hasSubElement(Element.ICE) && original.isElementToggled(Element.ICE)
                && original.isPassiveToggled(Element.ICE), "temporary water lacked default ice access");
        command(one, "toggle water");
        command(one, "toggle passives water");
        require(!original.isElementToggled(Element.ICE) && !original.isPassiveToggled(Element.ICE), "parent mask");
        command(one, "toggle water");
        command(one, "toggle passives water");
        require(original.isElementToggled(Element.ICE) && original.isPassiveToggled(Element.ICE), "parent mask restoration");
        command(one, "toggle ice");
        command(one, "toggle passives ice");
        require(!original.isElementToggled(Element.ICE) && !original.isPassiveToggled(Element.ICE), "child opt-out");
        command(one, "toggle icepassives");
        require(original.isPassiveToggled(Element.ICE), "passive suffix alias");
        command(one, "toggle icepassives");
        command(one, "toggle water");
        command(one, "toggle passives water");
        command(one, "toggle water");
        command(one, "toggle passives water");
        command(two, "toggle passives");
        command(two, "toggle");
        verifyToggles("initial");
        mark("TOGGLES_PASS");
    }

    private void verifyToggles(String stage) {
        var a = profile(one);
        var b = profile(two);
        require(a.isToggled() && a.isToggledPassives() && a.isElementToggled(Element.WATER)
                && a.isPassiveToggled(Element.WATER) && !a.isElementToggled(Element.ICE)
                && !a.isPassiveToggled(Element.ICE), stage + " independent subelement opt-out");
        require(!b.isToggled() && !b.isToggledPassives(), stage + " independent ordinary player global opt-out");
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
        var binds = reply(one, "display", "binds");
        require(binds.runs("/b help AirBlast"), "wrapped display lost the ordinary WaterArms loadout");
        var help = reply(one, "help", "AirBlast");
        require(help.runs("/b display") && !help.runs("/b bind AirBlast")
                && !help.runs("/b bind AirBlast 1") && !help.runs("/b bind AirBlast 9"),
                "wrapped help offered quick binds over an active WaterArms bar");
        var permission = one.addAttachment(this);
        try {
            var grab = one.getScoreboard().getTeam("slot4");
            permission.setPermission("bending.ability.WaterArms.Grab", false);
            BendingBoardManager.updateModeSlots(one);
            require(grab.getSuffix().contains("Grab") && grab.getSuffix().contains(org.bukkit.ChatColor.STRIKETHROUGH.toString()),
                    "lost mode permission not reflected on active overlay");
            one.getInventory().setHeldItemSlot(3);
            require(ChatUtil.selectedStatus(one, original).contains("WaterArms · Grab · mode permission missing"),
                    "status omitted revoked mode permission");
            require(reply(one, "status").lines.stream().anyMatch(line ->
                    line.equals("Slot 4 · WaterArms · Grab · mode permission missing")),
                    "wrapped status lost the selected WaterArms mode or its permission");
            permission.setPermission("bending.ability.WaterArms.Grab", true);
            BendingBoardManager.updateModeSlots(one);
            require(ChatUtil.selectedStatus(one, original).endsWith("WaterArms · Grab"), "mode permission hint did not clear");
            one.getInventory().setHeldItemSlot(8);
            require(ChatUtil.selectedStatus(one, original).contains("WaterArms · no action"), "empty overlay leaked a normal binding");
            require(!grab.getSuffix().contains(org.bukkit.ChatColor.STRIKETHROUGH.toString())
                    && overlay.equals(original.getAbilities()) && BINDINGS.equals(original.savedBinds()),
                    "restored mode permission left stale strike or changed hotbars");
        } finally {
            one.getInventory().setHeldItemSlot(0);
            permission.remove();
        }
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
        visible.hide();
        BendingBoardManager.refreshStatus();
        require(!visible.isVisible() && !BendingBoardManager.isDisabled(one), "temporary hide changed preference or auto-resumed");
        visible.show();
        command(one, "board");
        require(BendingBoardManager.isDisabled(one) && !visible.isVisible()
                && BendingBoardManager.getBoard(one).isEmpty(), "board disabled and detached");
        var detached = one.getScoreboard();
        BendingBoardManager.updateModeSlots(one);
        require(one.getScoreboard() == detached && BendingBoardManager.getBoard(one).isEmpty(),
                "mode refresh bypassed board opt-out");
        var foreign = Bukkit.getScoreboardManager().getNewScoreboard();
        var sentinel = foreign.registerNewTeam("slot3");
        sentinel.setSuffix("unrelated");
        try {
            one.setScoreboard(foreign);
            command(one, "board");
            BendingBoardManager.refreshStatus();
            require(!BendingBoardManager.isDisabled(one) && !boardReady(one) && one.getScoreboard() == foreign
                    && "unrelated".equals(sentinel.getSuffix()), "initial attachment replaced a personal scoreboard");
        } finally {
            one.setScoreboard(detached);
        }
        BendingBoardManager.refreshStatus();
        require(!BendingBoardManager.isDisabled(one) && BendingBoardManager.getBoard(one).orElseThrow().isVisible(),
                "board not shown after toggle and release");
        var own = one.getScoreboard();
        try {
            one.setScoreboard(foreign);
            BendingBoardManager.updateModeSlots(one);
            BendingBoardManager.refreshStatus();
            require(one.getScoreboard() == foreign && "unrelated".equals(sentinel.getSuffix())
                    && foreign.getTeams().size() == 1 && foreign.getObjectives().isEmpty(),
                    "mode or periodic refresh took over another plugin's board");
        } finally {
            one.setScoreboard(own);
        }
        require(detached == Bukkit.getScoreboardManager().getMainScoreboard()
                && detached.getObjective(DisplaySlot.SIDEBAR) == null, "expected a free vanilla sidebar");
        var vanilla = detached.registerNewObjective("psh_fixture", "dummy", "Fixture");
        try {
            vanilla.setDisplaySlot(DisplaySlot.SIDEBAR);
            BendingBoardManager.refreshStatus();
            require(one.getScoreboard() == detached && !boardReady(one)
                    && vanilla.getDisplaySlot() == DisplaySlot.SIDEBAR, "did not yield to vanilla sidebar");
        } finally {
            vanilla.unregister();
            BendingBoardManager.refreshStatus();
        }
        require(one.getScoreboard() == own && boardReady(one), "did not resume after vanilla sidebar closed");
        // No tick passes between these operations. Even a short child timer must reach its bound slot.
        var slot = one.getScoreboard().getTeam("slot3");
        require(slot != null && slot.getSuffix().contains("AirBlast"), "missing slot 3");
        original.addCooldown("AirBlast:source", 500L);
        require(slot.getSuffix().contains("Source"), "short source timer was not drawn immediately");
        require(slot.getSuffix().contains(org.bukkit.ChatColor.STRIKETHROUGH.toString()), "source recovery strike missing");
        original.addCooldown("AirBlast", 10_000L);
        require(slot.getSuffix().contains("Source") && slot.getSuffix().contains("10s"), "overlapping timers");
        original.removeCooldown("AirBlast:source");
        require(!slot.getSuffix().contains("Source") && slot.getSuffix().contains("10s"), "ordinary cooldown lost");
        original.removeCooldown("AirBlast");
        require(!slot.getSuffix().contains("["), "stale slot timer");
        require(!slot.getSuffix().contains(org.bukkit.ChatColor.STRIKETHROUGH.toString()), "stale recovery strike");
        original.addCooldown("AirBlast:arc", 30_000L);
        original.addCooldown("AirBlast:burst", 30_000L);
        require(!slot.getSuffix().contains(org.bukkit.ChatColor.STRIKETHROUGH.toString()), "child timer blocked whole move");
        original.addCooldown("AirBlast:source", 30_000L);
        require(slot.getSuffix().contains("Source") && slot.getSuffix().contains("+1"), "child timers crowded out source");
        var status = reply(one, "status").lines;
        require(status.stream().filter(line -> line.startsWith("AirBlast · ")).count() == 3
                && status.stream().anyMatch(line -> line.startsWith("AirBlast · Source: "))
                && "0.1".equals(ChatUtil.cooldownSeconds(1)), "status missed or rounded down a live recovery " + status);
        original.removeCooldown("AirBlast:arc");
        original.removeCooldown("AirBlast:burst");
        original.removeCooldown("AirBlast:source");
        require("1s".equals(BendingBoard.remainingTime(1)) && "1m".equals(BendingBoard.remainingTime(59_001))
                && "1m1s".equals(BendingBoard.remainingTime(60_001)) && "1h1m".equals(BendingBoard.remainingTime(3_660_000))
                && "1d+".equals(BendingBoard.remainingTime(86_400_001)), "sidebar time rounding");
        command(one, "board stamina");
        command(two, "board");
        verifyBoardPreferences("initial");
        require(own.getTeams().stream().noneMatch(team -> team.getSuffix().contains("Stamina")),
                "boss bar stamina was duplicated on sidebar");
        mark("IMMEDIATE_TIMER_PASS");
    }

    private void verifyBoardPreferences(String stage) {
        require(boardReady(one) && one.getPersistentDataContainer().has(HIDE_STAMINA, PersistentDataType.BYTE)
                && BendingBoardManager.isDisabled(two) && BendingBoardManager.getBoard(two).isEmpty()
                && !two.getPersistentDataContainer().has(HIDE_STAMINA, PersistentDataType.BYTE),
                stage + " independent sidebar and boss bar preferences");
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
        verifyToggles(stage);
        require(!Preset.presetExists(one, "mist-kit"), stage + " deleted hyphenated preset returned");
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
        verifyBoardPreferences(stage);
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
        if (phase == Phase.RUNNING && event.getResult() == Result.CHOOSE && event.getTarget().getUniqueId().equals(idTwo)) {
            ordinaryChoices++;
        }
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
            if (action == BindAction.VETO_CLEAR && !event.isBinding() && event.getSlot() == 3) {
                hits++;
                event.setCancelled(true);
            }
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
