package checks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;

import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.util.TempBlock;

/** Disposable isolated Spigot only. Both real sessions must be idle local clients.
 * Input events below exercise plugin routing, not client packet generation. */
public final class EarthCheck extends JavaPlugin {
    private static final Map<Integer,String> BINDINGS = Map.of(
            1, "EarthBlast", 2, "Tremorsense");
    private record Stage(String name, int timeout, BooleanSupplier done) {}
    private final ArrayDeque<Stage> stages = new ArrayDeque<>();
    private final Map<Block,BlockData> arena = new LinkedHashMap<>();
    private final List<Session> sessions = new ArrayList<>();
    private Player one, two;
    private World world;
    private int floor, elapsed, total, denied;
    private String current = "setup";
    private boolean started, protect, registered;
    private BukkitTask task;
    private Block source;
    private EarthBlast shot;
    private TempBlock overlay;
    private double initial, health;
    private Location previous;
    private double distance;

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender != Bukkit.getConsoleSender() || !cmd.getName().equalsIgnoreCase("earthcheck")
                || args.length != 1 || !args[0].equalsIgnoreCase("start") || started) return false;
        started = true;
        getLogger().info("EARTH_CHECK START");
        try {
            one = Bukkit.getPlayerExact("AuditOne");
            two = Bukkit.getPlayerExact("AuditTwo");
            checkPlayers();
            world = one.getWorld();
            require(world == two.getWorld() && world.getEnvironment() == World.Environment.NORMAL, "shared overworld");
            require(Stamina.enabled(), "stock stamina required");
            floor = world.getMaxHeight() - 96;
            // Keep the entire fixture and initial travel in a single loaded chunk.
            world.getChunkAt(0, 0);
            for (int x = 1; x <= 15; x++) for (int z = 1; z <= 15; z++) {
                for (int y = -1; y <= 7; y++) require(cell(x, y, z).getType().isAir(), "arena not empty");
            }
            for (Player p : List.of(one, two)) sessions.add(new Session(p));
            for (int x = 1; x <= 15; x++) for (int z = 1; z <= 15; z++) {
                put(cell(x, -1, z), Material.GLASS);
                put(cell(x, 0, z), Material.GLASS);
            }
            source = cell(7, 1, 8);
            put(source, Material.STONE);
            put(cell(7, 0, 4), Material.STONE);
            put(cell(6, 1, 4), Material.GLOWSTONE);
            for (Session session : sessions) session.prepare();
            RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
                if (!protect || p != one || !source.equals(at.getBlock())) return false;
                denied++;
                return true;
            });
            registered = true;
            plan();
            task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 3L, 1L);
        } catch (Throwable problem) {
            finish(problem);
        }
        return true;
    }

    private void checkPlayers() {
        require(one != null && two != null && Bukkit.getOnlinePlayers().size() == 2, "only AuditOne and AuditTwo");
        for (Player p : List.of(one, two)) {
            var address = p.getAddress();
            require(address != null && address.getAddress() != null && address.getAddress().isLoopbackAddress()
                    && p.isOp() && p.isOnline() && !p.isDead() && p == Bukkit.getPlayer(p.getUniqueId()),
                    "expected live local operator " + p.getName());
        }
    }

    private final class Session {
        final Player p;
        final BendingPlayer bp;
        final Map<Integer,String> binds;
        final List<Element> elements;
        final List<Element.SubElement> subs;
        final Location location;
        final GameMode mode;
        final double health;
        final int slot;
        final ItemStack[] inventory;
        PermissionAttachment permissions;

        Session(Player player) {
            p = player;
            bp = profile(p);
            require(bp != null && bp.getPlayer() == p && !MultiAbilityManager.hasMultiAbilityBound(p)
                    && !p.isSneaking() && !p.isInsideVehicle(), "idle loaded profile " + p.getName());
            binds = new HashMap<>(bp.getAbilities());
            elements = List.copyOf(bp.getElements());
            subs = List.copyOf(bp.getSubElements());
            mode = p.getGameMode();
            health = p.getHealth();
            location = p.getLocation();
            slot = p.getInventory().getHeldItemSlot();
            inventory = p.getInventory().getContents();
            for (int i = 0; i < inventory.length; i++) if (inventory[i] != null) inventory[i] = inventory[i].clone();
        }

        void prepare() {
            permissions = p.addAttachment(EarthCheck.this);
            permissions.setPermission("bending.stamina.bypass", false);
            p.setGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            p.getInventory().setHeldItemSlot(p == one ? 0 : 1);
            bp.getElements().clear();
            bp.getElements().add(Element.EARTH);
            bp.getSubElements().clear();
            bp.getAbilities().clear();
            bp.getAbilities().putAll(BINDINGS);
            ComboManager.forget(p);
            for (String key : BINDINGS.values()) bp.removeCooldown(key);
            require(!p.hasPermission("bending.stamina.bypass"), "stamina bypass");
            face(p, null);
        }

        void restore() {
            if (permissions == null) return;
            for (var type : List.of(EarthBlast.class, Tremorsense.class)) {
                for (CoreAbility a : List.copyOf(CoreAbility.getAbilities(p, type))) if (!a.isRemoved()) a.remove();
            }
            ComboManager.forget(p);
            bp.getAbilities().clear();
            bp.getAbilities().putAll(binds);
            bp.getElements().clear();
            bp.getElements().addAll(elements);
            bp.getSubElements().clear();
            bp.getSubElements().addAll(subs);
            p.removeAttachment(permissions);
            if (!p.isOnline()) return;
            p.setSneaking(false);
            p.setVelocity(new Vector());
            p.setFallDistance(0);
            p.setGameMode(mode);
            if (!p.isDead()) p.setHealth(health);
            p.getInventory().setContents(inventory);
            p.getInventory().setHeldItemSlot(slot);
            require(p.teleport(location), "restore position");
        }
    }

    private void once(String name, Runnable operation) {
        stages.add(new Stage(name, 1, () -> { operation.run(); return true; }));
    }

    private void tick() {
        try {
            Stage step = stages.getFirst();
            current = step.name();
            checkPlayers();
            for (Session s : sessions) require(profile(s.p) == s.bp && s.p.getWorld() == world, "session changed");
            require(++total <= 520, "overall timeout");
            if (!step.done().getAsBoolean()) {
                require(++elapsed < step.timeout(), "timeout " + elapsed + " ticks");
                return;
            }
            getLogger().info("EARTH_CHECK stage " + current);
            stages.removeFirst();
            elapsed = 0;
            if (stages.isEmpty()) finish(null);
        } catch (Throwable problem) {
            finish(problem);
        }
    }

    private void finish(Throwable failure) {
        if (task != null) { task.cancel(); task = null; }
        protect = false;
        if (registered) {
            RegionProtection.unloadPlugin(this);
            RegionProtection.invalidate(one);
            RegionProtection.invalidate(two);
            registered = false;
        }
        for (Session session : sessions) {
            try { session.restore(); }
            catch (Throwable error) {
                if (failure == null) { current = "restore"; failure = error; }
                else failure.addSuppressed(error);
            }
        }
        try {
            if (overlay != null) overlay.revertBlock();
            for (var entry : arena.entrySet()) entry.getKey().setBlockData(entry.getValue(), false);
        } catch (Throwable error) {
            if (failure == null) { current = "arena restore"; failure = error; }
            else failure.addSuppressed(error);
        }
        if (failure == null) getLogger().info("EARTH_CHECK PASS");
        else getLogger().log(Level.SEVERE, "EARTH_CHECK FAILED " + current, failure);
    }

    @Override public void onDisable() {
        if (task != null) finish(new IllegalStateException("disabled during run"));
    }

    private static void require(boolean ok, String detail) {
        if (!ok) throw new IllegalStateException(detail);
    }

    private static BendingPlayer profile(Player p) { return BendingPlayer.getBendingPlayer(p); }
    private Block cell(int x, int dy, int z) { return world.getBlockAt(x, floor + dy, z); }
    private void put(Block b, Material type) {
        arena.putIfAbsent(b, b.getBlockData());
        b.setType(type, false);
    }

    private void face(Player p, Block target) {
        Location place = new Location(world, p == one ? 7.5 : 12.5, floor + 1, 4.5);
        if (target != null) {
            var eyes = place.clone().add(0, p.getEyeHeight(), 0);
            place.setDirection(target.getLocation().add(.5, .82, .5).subtract(eyes).toVector());
        }
        p.setVelocity(new Vector());
        require(p.teleport(place), "position " + p.getName());
    }

    private void select(int slot) {
        int previous = one.getInventory().getHeldItemSlot();
        if (slot == previous) return;
        var change = new PlayerItemHeldEvent(one, previous, slot);
        Bukkit.getPluginManager().callEvent(change);
        require(!change.isCancelled(), "slot denied " + slot);
        one.getInventory().setHeldItemSlot(slot);
    }

    private void sneak(boolean down) {
        require(one.isSneaking() != down, "unexpected sneak state before " + down);
        var event = new PlayerToggleSneakEvent(one, down);
        Bukkit.getPluginManager().callEvent(event);
        require(!event.isCancelled(), "sneak denied");
        one.setSneaking(down);
    }

    private void punch(Player p) {
        Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(p, Action.LEFT_CLICK_AIR, null, null,
                org.bukkit.block.BlockFace.SELF, EquipmentSlot.HAND));
    }

    private void prepare() {
        ComboManager.forget(one);
        select(0);
        require(!profile(one).isOnCooldown("EarthBlast"), "cooldown before preparation");
        initial = Stamina.remaining(one);
        face(one, source);
        sneak(true);
        sneak(false);
        shot = CoreAbility.getAbility(one, EarthBlast.class);
        require(shot != null && !shot.isProgressing() && source.equals(shot.getSourceBlock())
                && !TempBlock.isTempBlock(source) && source.getType() == Material.STONE,
                "expected selection before first progress tick");
        unpaid();
        face(one, null);
    }

    private void unpaid() {
        require(Stamina.remaining(one) == initial && !profile(one).isOnCooldown("EarthBlast"),
                "unexpected debit or cooldown");
    }

    private void borrowed() {
        TempBlock layer = TempBlock.get(source);
        require(!shot.isRemoved() && layer != null && layer.isExposed() && source.getType().isAir()
                && layer.getAbility().orElse(null) == shot, "source layer missing or wrong owner");
    }

    private void released(Material expected) {
        require(shot.isRemoved() && !CoreAbility.hasAbility(one, EarthBlast.class)
                && !TempBlock.isTempBlock(source) && source.getType() == expected,
                "cast leaked or wrong source after cleanup: " + source.getType());
    }

    private void queueLaunch() {
        prepare();
        punch(one);
        require(!shot.isProgressing() && !shot.isRemoved(), "launch bypassed gather phase");
        unpaid();
    }

    private boolean launching() {
        borrowed();
        if (!shot.isProgressing()) {
            unpaid();
            return false;
        }
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.EarthBlast.Activation");
        require(cost > 0 && Math.abs(initial - Stamina.remaining(one) - cost) < 1e-6
                && profile(one).isOnCooldown("EarthBlast"), "expected a single activation charge and cooldown");
        previous = shot.getLocation().clone();
        previous.checkFinite();
        shot.getDestination().checkFinite();
        distance = 0;
        return true;
    }

    private boolean travel() {
        Location here = shot.getLocation();
        here.checkFinite();
        double step = here.distance(previous);
        distance += step;
        require(step <= Math.clamp(shot.getSpeed() / 20, .05, 8) + 1e-6
                && distance <= shot.getRange() + 1e-6, "travel exceeded bounds at " + distance);
        previous = here.clone();
        if (!shot.isRemoved()) {
            borrowed();
            return false;
        }
        released(Material.STONE);
        return true;
    }

    private void plan() {
        stages.add(new Stage("warmup", 280, () -> two.getTicksLived() >= 80
                && Stamina.remaining(one) == Stamina.maximum() && one.getLocation().getBlock().getLightLevel() >= 7));
        once("bright Tremorsense denial", () -> {
            select(1);
            double before = Stamina.remaining(one);
            require(profile(one).getBoundAbility() instanceof Tremorsense, "Tremorsense not bound");
            punch(one);
            require(!CoreAbility.hasAbility(one, Tremorsense.class) && !profile(one).isOnCooldown("Tremorsense")
                    && before == Stamina.remaining(one), "bright support triggered scan");
        });
        once("protected borrow setup", () -> {
            prepare();
            protect = true;
            RegionProtection.invalidate(one);
        });
        once("protection changed before borrow", () -> {
            require(denied > 0, "source protection hook was not consulted");
            released(Material.STONE);
            unpaid();
            protect = false;
            RegionProtection.invalidate(one);
        });
        once("selection", this::prepare);
        once("intervening layer", () -> {
            borrowed();
            overlay = new TempBlock(source, Material.BRICKS.createBlockData());
            require(overlay.isExposed(), "overlay not exposed");
            shot.remove();
            require(overlay.isExposed() && TempBlock.getAll(source).size() == 1, "displaced owner corrupted overlay");
            overlay.revertBlock();
            released(Material.STONE);
            unpaid();
        });
        once("second selection", this::prepare);
        once("external replacement", () -> {
            borrowed();
            put(source, Material.OAK_PLANKS);
            shot.remove();
            released(Material.OAK_PLANKS);
            unpaid();
            put(source, Material.STONE);
        });
        once("prepare then switch", this::prepare);
        once("switch slot while gathering", () -> {
            borrowed();
            select(1);
        });
        once("slot cancellation", () -> {
            released(Material.STONE);
            unpaid();
        });
        once("queue open-lane shot", this::queueLaunch);
        stages.add(new Stage("launch debit", 24, this::launching));
        stages.add(new Stage("finite flight and restoration", 90, () -> {
            if (!travel()) return false;
            require(distance >= shot.getRange() - 2, "premature termination at " + distance);
            return true;
        }));
        stages.add(new Stage("recover before PvP", 80, () -> !profile(one).isOnCooldown("EarthBlast")
                && Stamina.remaining(one) == Stamina.maximum()));
        once("queue PvP shot", () -> {
            health = two.getHealth();
            require(world.getPVP() && health > 7 && two.teleport(new Location(world, 7.5, floor + 1, 12.5)),
                    "healthy PvP target required");
            queueLaunch();
        });
        stages.add(new Stage("PvP launch", 24, this::launching));
        stages.add(new Stage("hit and restoration", 36, () -> {
            if (!travel()) return false;
            require(distance > 2 && two.getHealth() < health, "expected target damage");
            return true;
        }));
    }
}
