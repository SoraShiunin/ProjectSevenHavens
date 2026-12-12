package checks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirSuction;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;
import com.projectsevenhavens.chiblocking.AcrobatStance;
import com.projectsevenhavens.chiblocking.HighJump;
import com.projectsevenhavens.chiblocking.WarriorStance;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.event.PlayerStanceChangeEvent;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.FireShots;
import com.projectsevenhavens.util.Cooldown;

/** Disposable server only. No block edits. The client must acknowledge the two positions and report ground state. */
public final class MobilityCheck extends JavaPlugin implements Listener {
    private static final Map<Integer,String> SLOTS = Map.of(1, "AirBlast", 2, "AirSuction", 3, "WarriorStance",
            4, "AcrobatStance", 5, "HighJump", 6, "FireJet", 7, "FireShots", 8, "Flight");
    private static final List<Class<? extends CoreAbility>> TYPES = List.of(AirBlast.class, AirSuction.class,
            WarriorStance.class, AcrobatStance.class, HighJump.class, FireJet.class, FireShots.class, FlightMultiAbility.class);
    private final List<Element> granted = new ArrayList<>();
    private final Map<String,Cooldown> previous = new HashMap<>();
    private final List<String> skips = new ArrayList<>();
    private Player player;
    private BendingPlayer bp;
    private PermissionAttachment permissions;
    private HashMap<Integer,String> saved;
    private Location home, floor;
    private int originalSlot, jumps, vetoes;
    private float flySpeed;
    private boolean allowFlight, flying, moved, running, used, vetoJet, vetoStance, vetoFlight;
    private String phase = "login";
    private long launch;

    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender != Bukkit.getConsoleSender() || used || args.length != 1 || !"start".equalsIgnoreCase(args[0])) {
            sender.sendMessage("Local console only. Use mobilitycheck start once on the disposable server.");
            return true;
        }
        used = running = true;
        await(() -> {
            Player a = Bukkit.getPlayerExact("AuditOne"), b = Bukkit.getPlayerExact("AuditTwo");
            if (a == null || b == null) return false;
            check(Bukkit.getOnlinePlayers().size() == 2 && local(a) && local(b), "isolated loopback players required");
            if (BendingPlayer.getBendingPlayer(a) == null || BendingPlayer.getBendingPlayer(b) == null) return false;
            player = a;
            bp = BendingPlayer.getBendingPlayer(a);
            return bp.getPlayer() == player;
        }, this::setup, 200, null);
        return true;
    }

    private static boolean local(Player p) {
        var address = p.getAddress();
        return address != null && !address.isUnresolved() && address.getAddress().isLoopbackAddress();
    }

    private void await(BooleanSupplier condition, Runnable next, int remaining, Runnable timeout) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!running) return;
            try {
                if (permissions != null) check(player.isOnline() && !player.isDead()
                        && BendingPlayer.getBendingPlayer(player) == bp, "session changed");
                if (condition.getAsBoolean()) next.run();
                else if (remaining > 0) await(condition, next, remaining - 1, timeout);
                else if (timeout != null) timeout.run();
                else throw new AssertionError("timeout during " + phase);
            } catch (Throwable failure) {
                running = false;
                try { cleanup(); } catch (Throwable other) { failure.addSuppressed(other); }
                getLogger().log(Level.SEVERE, "MOBILITY_CHECK FAILED at " + phase, failure);
            }
        }, 1L);
    }

    private void setup() {
        phase = "setup";
        check(player.getGameMode() == GameMode.SURVIVAL && player.isOnline() && !player.isDead()
                && player.getInventory().getItemInMainHand().getType().isAir()
                && !player.isGliding() && !player.isInsideVehicle() && !player.isSneaking()
                && !player.isSprinting() && player.getPassengers().isEmpty(), "idle survival player with empty hand required");
        check(bp.getStance() == null && !MultiAbilityManager.hasMultiAbilityBound(player), "busy player");
        for (var type : TYPES) check(CoreAbility.getAbility(player, type) == null, "active " + type.getSimpleName());
        home = player.getLocation();
        floor = site();
        if (floor == null) {
            skip("no clear full-block column in loaded area");
            finish();
            return;
        }
        flySpeed = player.getFlySpeed();
        allowFlight = player.getAllowFlight();
        flying = player.isFlying();
        originalSlot = player.getInventory().getHeldItemSlot();
        saved = new HashMap<>(bp.getAbilities());
        for (var name : SLOTS.values()) remember(name);
        remember("HighJump.Jump");
        remember("HighJump.AirJump");
        permissions = player.addAttachment(this);
        for (String key : List.of("command.add", "command.remove", "command.bind", "command.add.air",
                "command.add.chi", "command.add.fire", "command.add.flight", "air.flight",
                "ability.Flight.Soar", "ability.Flight.Glide", "ability.Flight.Levitate", "ability.Flight.Ending")) {
            permissions.setPermission("bending." + key, true);
        }
        for (var name : SLOTS.values()) permissions.setPermission("bending.ability." + name, true);
        permissions.setPermission("bending.stamina.bypass", false);
        check(Stamina.enabled() && !player.hasPermission("bending.stamina.bypass"), "normal stamina enabled");
        for (var element : List.of(Element.AIR, Element.CHI, Element.FIRE, Element.FLIGHT)) {
            if (bp.hasElement(element)) continue;
            command("add " + element.getName());
            check(bp.hasElement(element), "grant " + element.getName());
            granted.add(element);
        }
        SLOTS.forEach((slot, name) -> command("bind " + name + " " + slot));
        SLOTS.forEach((slot, name) -> check(name.equals(bp.getAbilities().get(slot)), "bind " + name + " slot " + slot));
        phase = "ground position";
        move("GROUND", floor);
        await(() -> player.isOnGround() && near(floor), () -> exercise(true), 45, () -> {
            skip("no ground report for HighJump");
            exercise(false);
        });
    }

    private void remember(String key) {
        if (bp.isOnCooldown(key)) {
            previous.put(key, bp.getCooldowns().get(key));
            bp.removeCooldown(key);
        }
    }

    private Location site() {
        var world = home.getWorld();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            int x = home.getBlockX() + dx, z = home.getBlockZ() + dz;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            int y = world.getHighestBlockYAt(x, z) + 1;
            if (y <= world.getMinHeight() || y + 8 >= world.getMaxHeight() || Math.abs(y - home.getY()) > 10) continue;
            var base = world.getBlockAt(x, y - 1, z);
            if (!base.getType().isOccluding() || !base.getType().isSolid() || base.getType() == org.bukkit.Material.MAGMA_BLOCK) continue;
            Location at = new Location(world, x + .5, y, z + .5, 0, -90);
            if (!world.getWorldBorder().isInside(at) || !world.getNearbyEntities(at, 2, 4, 2,
                    e -> e != player && e instanceof org.bukkit.entity.LivingEntity).isEmpty()) continue;
            boolean air = true;
            for (int i = 0; i < 8; i++) air &= world.getBlockAt(x, y + i, z).getType().isAir();
            if (air) return at;
        }
        return null;
    }

    private boolean near(Location at) {
        return player.getWorld() == at.getWorld() && player.getLocation().distanceSquared(at) < .01;
    }

    private void move(String marker, Location to) {
        mark(marker + " x=" + to.getX() + " y=" + to.getY() + " z=" + to.getZ());
        player.setVelocity(new Vector());
        check(player.teleport(to), "teleport " + marker);
        moved = true;
        player.setFallDistance(0);
    }

    private void exercise(boolean ground) {
        check(near(floor), "client moved away from clear column");
        phase = "air";
        select(1);
        double before = stamina();
        swing();
        var blast = active(AirBlast.class);
        cost(before, "AirBlast", "Activation");
        check(bp.isOnCooldown("AirBlast"), "blast cooldown");
        blast.remove();
        select(2);
        before = stamina();
        swing();
        var suction = active(AirSuction.class);
        check(suction.isProgressing() && bp.isOnCooldown("AirSuction"), "direct suction launched");
        cost(before, "AirSuction", "Activation");
        suction.remove();
        mark("AIR_CASTS_PASS");
        phase = "stances";
        select(3);
        before = stamina();
        swing();
        var warrior = active(WarriorStance.class);
        cost(before, "WarriorStance", "Activation");
        select(4);
        vetoStance = true;
        vetoes = 0;
        before = stamina();
        swing();
        vetoStance = false;
        check(vetoes == 1 && bp.getStance() == warrior && !warrior.isRemoved()
                && CoreAbility.getAbility(player, AcrobatStance.class) == null, "stance veto");
        unchanged(before, "vetoed stance");
        swing();
        var acrobat = active(AcrobatStance.class);
        check(bp.getStance() == acrobat && warrior.isRemoved(), "accepted stance switch");
        cost(before, "AcrobatStance", "Activation");
        acrobat.remove();
        check(bp.getStance() == null, "stance cleanup");
        mark("STANCES_PASS");
        phase = "fire";
        fire();
        phase = "HighJump";
        select(5);
        if (ground) {
            before = stamina();
            swing();
            active(HighJump.class);
            launch = CoreAbility.getCurrentTick();
            check(jumps == 1 && player.getVelocity().getY() > 0, "ground jump motion");
            cost(before, "HighJump", "Activation");
            mark("GROUND_JUMP_PASS");
        }
        Location elevated = floor.clone().add(0, 1.25, 0);
        move("AIR", elevated);
        await(() -> near(elevated) && !player.isOnGround() && CoreAbility.getCurrentTick() >= launch + 4,
                () -> {
                    if (ground && CoreAbility.getAbility(player, HighJump.class) != null) followUp();
                    else {
                        if (ground) skip("airborne report arrived after HighJump session ended");
                        flight();
                    }
                }, 35, () -> {
                    skip("missing stable airborne report for HighJump follow-up and Flight");
                    finish();
                });
    }

    private void fire() {
        select(6);
        vetoJet = true;
        vetoes = 0;
        double before = stamina();
        swing();
        vetoJet = false;
        check(vetoes == 1 && CoreAbility.getAbility(player, FireJet.class) == null
                && player.getAllowFlight() == allowFlight && !bp.isOnCooldown("FireJet"), "vetoed jet motion");
        unchanged(before, "vetoed jet");
        swing();
        var jet = active(FireJet.class);
        check(player.getVelocity().lengthSquared() > 0 && player.getAllowFlight(), "jet launch");
        cost(before, "FireJet", "Activation");
        swing();
        check(active(FireJet.class) == jet, "duplicate jet input changed carrier");
        cost(before, "FireJet", "Activation");
        jet.remove();
        player.setVelocity(new Vector());
        check(player.getAllowFlight() == allowFlight && player.isFlying() == flying, "jet flight state cleanup");
        mark("JET_PASS");
        select(7);
        before = stamina();
        sneak();
        var volley = active(FireShots.class);
        unchanged(before, "preparation");
        swing();
        cost(before, "FireShots", "Activation");
        before = stamina();
        swing();
        cost(before, "FireShots", "AdditionalShot");
        // Remove before progression. No entity is used for impact or damage checks.
        volley.remove();
        check(bp.isOnCooldown("FireShots"), "committed volley cooldown");
        mark("FIRE_SHOTS_PASS");
    }

    private void followUp() {
        var jump = active(HighJump.class);
        double before = stamina();
        sneak();
        check(jumps == 2 && player.getVelocity().getY() > 0 && active(HighJump.class) == jump, "single airborne motion");
        cost(before, "HighJump", "FollowUp");
        player.setVelocity(new Vector());
        long second = CoreAbility.getCurrentTick();
        await(() -> CoreAbility.getCurrentTick() >= second + 4, () -> {
            if (player.isOnGround() || jump.isRemoved()) {
                skip("airborne state lost before repeated jump check");
            } else {
                // Rule out both the four-tick input guard and an independent maneuver cooldown.
                bp.removeCooldown("HighJump.AirJump");
                double amount = stamina();
                sneak();
                unchanged(amount, "second airborne input");
                check(jumps == 2 && active(HighJump.class) == jump, "airborne jump repeated");
                mark("HIGH_JUMP_PASS");
            }
            if (!jump.isRemoved()) jump.remove();
            flight();
        }, 12, null);
    }

    private void flight() {
        phase = "Flight";
        if (player.isOnGround()) {
            skip("Flight requires an airborne player");
            finish();
            return;
        }
        select(8);
        var original = Map.copyOf(bp.getAbilities());
        double before = stamina();
        vetoFlight = true;
        vetoes = 0;
        swing();
        vetoFlight = false;
        check(vetoes == 1 && CoreAbility.getAbility(player, FlightMultiAbility.class) == null
                && !bp.isOnCooldown("Flight") && restored(original), "Flight overlay veto and cleanup");
        unchanged(before, "vetoed flight");
        swing();
        var flight = active(FlightMultiAbility.class);
        check(MultiAbilityManager.hasMultiAbilityBound(player, "Flight")
                && FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId())
                && player.getInventory().getHeldItemSlot() == 0, "Flight opened from slot eight");
        cost(before, "Flight", "Activation");
        player.getInventory().setHeldItemSlot(2);
        // Progress the real mode once before any automatic tick can bill sustained costs.
        flight.progress();
        check(FlightMultiAbility.isLevitating(player) && player.getAllowFlight() && player.isFlying(), "levitation mode");
        player.getInventory().setHeldItemSlot(3);
        swing();
        check(flight.isRemoved() && restored(original), "Ending failed to restore slot, binds or flight flags");
        cost(before, "Flight", "Activation");
        mark("FLIGHT_PASS");
        finish();
    }

    private boolean restored(Map<Integer,String> original) {
        return !MultiAbilityManager.hasMultiAbilityBound(player)
                && !FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId())
                && original.equals(bp.getAbilities()) && player.getInventory().getHeldItemSlot() == 7
                && player.getAllowFlight() == allowFlight && player.isFlying() == flying
                && Float.compare(player.getFlySpeed(), flySpeed) == 0;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void velocity(AbilityVelocityAffectEntityEvent event) {
        if (!running || event.getAffected() != player) return;
        if (vetoJet && event.getAbility() instanceof FireJet) {
            vetoes++;
            event.setCancelled(true);
        }
        if (event.getAbility() instanceof HighJump && event.getVelocity().getY() > 0) jumps++;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void overlay(PlayerBindChangeEvent event) {
        if (running && vetoFlight && event.getPlayer().getUniqueId().equals(player.getUniqueId())
                && event.isMultiAbility() && event.isBinding() && "Flight".equals(event.getAbility())) {
            vetoes++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void stance(PlayerStanceChangeEvent event) {
        if (running && vetoStance && event.getPlayer() == player && "WarriorStance".equals(event.getOldStance())
                && "AcrobatStance".equals(event.getNewStance())) {
            vetoes++;
            event.setCancelled(true);
        }
    }

    private void finish() {
        running = false;
        phase = "cleanup";
        cleanup();
        mark(skips.isEmpty() ? "PASS" : "PARTIAL " + String.join(", ", skips));
    }

    @Override public void onDisable() {
        if (running) {
            running = false;
            cleanup();
        }
    }

    private void cleanup() {
        if (saved == null) return;
        try {
            if (!player.isOnline() || BendingPlayer.getBendingPlayer(player) != bp) return;
            for (var type : TYPES) for (var active : List.copyOf(CoreAbility.getAbilities(player, type))) {
                if (!active.isRemoved()) active.remove();
            }
            if (MultiAbilityManager.hasMultiAbilityBound(player, "Flight")) MultiAbilityManager.unbindMultiAbility(player);
            for (var element : granted.reversed()) command("remove " + element.getName());
            bp.setAbilities(saved);
            for (String name : SLOTS.values()) bp.removeCooldown(name);
            bp.removeCooldown("HighJump.Jump");
            bp.removeCooldown("HighJump.AirJump");
            previous.forEach((key, cooldown) -> {
                if (cooldown.getCooldown() > System.currentTimeMillis()) bp.getCooldowns().put(key, cooldown);
            });
            player.getInventory().setHeldItemSlot(originalSlot);
            if (moved) move("RETURN", home);
        } finally {
            saved = null;
            if (permissions != null) permissions.remove();
        }
    }

    private void command(String text) {
        check(Bukkit.dispatchCommand(player, "b " + text), "/b " + text);
    }

    private void select(int slot) {
        player.getInventory().setHeldItemSlot(slot - 1);
        check(SLOTS.get(slot).equals(bp.getBoundAbilityName()), "selected slot " + slot);
    }

    private void swing() {
        var event = new PlayerSwingEvent(player);
        Bukkit.getPluginManager().callEvent(event);
        check(!event.isCancelled(), "swing cancelled");
    }

    private void sneak() {
        var down = new PlayerToggleSneakEvent(player, true);
        Bukkit.getPluginManager().callEvent(down);
        check(!down.isCancelled(), "sneak cancelled");
        Bukkit.getPluginManager().callEvent(new PlayerToggleSneakEvent(player, false));
    }

    private <T extends CoreAbility> T active(Class<T> type) {
        T ability = CoreAbility.getAbility(player, type);
        check(ability != null && ability.isStarted() && !ability.isRemoved(), "expected active " + type.getSimpleName());
        return ability;
    }

    private double stamina() { return Stamina.remaining(player); }

    private void cost(double before, String ability, String action) {
        double expected = ConfigManager.staminaConfig.get().getDouble("Abilities." + ability + "." + action);
        double actual = before - stamina();
        check(expected > 0 && Math.abs(actual - expected) < .000001,
                ability + "." + action + " expected cost " + expected + ", got " + actual);
    }

    private void unchanged(double before, String name) {
        check(Math.abs(before - stamina()) < .000001, name + " charged stamina");
    }

    private void skip(String reason) {
        skips.add(reason);
        mark("SKIP " + reason);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }

    private void mark(String message) { getLogger().info("MOBILITY_CHECK " + message); }
}
