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
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;

import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.EarthSmash;
import com.projectsevenhavens.earthbending.EarthDome;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;

/** Disposable isolated Spigot only. Both real sessions must be idle local clients.
 * Input events below exercise plugin routing, not client packet generation. */
public final class EarthCheck extends JavaPlugin {
    private static final Map<Integer,String> BINDINGS = Map.of(
            1, "EarthBlast", 2, "Tremorsense", 3, "EarthSmash");
    private record Stage(String name, int timeout, BooleanSupplier done) {}
    private final ArrayDeque<Stage> stages = new ArrayDeque<>();
    private final Map<Block,BlockData> arena = new LinkedHashMap<>();
    private final List<Block> recoveryCells = new ArrayList<>();
    private final List<Session> sessions = new ArrayList<>();
    private Player one, two;
    private World world;
    private int floor, elapsed, total, denied;
    private String current = "setup";
    private boolean started, protect, registered;
    private BukkitTask task;
    private Block source;
    private EarthBlast shot;
    private EarthSmash boulder;
    private TempBlock overlay;
    private long scheduledAt;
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
            for (var type : List.of(EarthBlast.class, Tremorsense.class, EarthSmash.class, EarthDome.class, RaiseEarth.class)) {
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
            require(++total <= 1600, "overall timeout");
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
            clearTerrainProofs();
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
        require(shot != null && !shot.isProgressing() && source.equals(shot.getSourceBlock()),
                "expected immediate source extraction");
        borrowed();
        paid();
        face(one, null);
    }

    private void paid() {
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.EarthBlast.Activation");
        require(cost > 0 && Math.abs(initial - Stamina.remaining(one) - cost) < 1e-6,
                "selection should cost one activation");
        require(profile(one).isOnCooldown("EarthBlast"), "missing selection cooldown");
    }

    private void recover(String stage) {
        stages.add(new Stage(stage, 180, () -> !profile(one).isOnCooldown("EarthBlast")
                && Stamina.remaining(one) == Stamina.maximum()));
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
        paid();
    }

    private boolean launching() {
        borrowed();
        if (!shot.isProgressing()) return false;
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.EarthBlast.Activation");
        require(initial - Stamina.remaining(one) <= cost + 1e-6, "launch charged a second activation");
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

    private NamespacedKey terrainKey(Block block) {
        return new NamespacedKey("projectsevenhavens", "terrain_" + (block.getX() & 15)
                + "_" + block.getY() + "_" + (block.getZ() & 15));
    }

    private void clearTerrainProofs() {
        if (recoveryCells.isEmpty()) return;
        var chunk = recoveryCells.getFirst().getChunk();
        for (Block block : recoveryCells) {
            chunk.getPersistentDataContainer().remove(terrainKey(block));
            put(block, Material.AIR);
        }
        recoveryCells.clear();
        TempBlock.retryInChunk(chunk);
    }

    /** Reconstruct the native data pair with no live handle, without restarting a test server mid-session. */
    private void stageTerrainProofs() {
        String firstProof = null;
        for (int i = 0; i < 6; i++) {
            Block spot = cell(2, 1, i + 1);
            var data = spot.getChunk().getPersistentDataContainer();
            var key = terrainKey(spot);
            require(!data.has(key) && !TempBlock.isTempBlock(spot), "nonempty recovery fixture");
            recoveryCells.add(spot);
            put(spot, Material.STONE);
            TempBlock lower = new TempBlock(spot, Material.DIRT);
            TempBlock upper = new TempBlock(spot, Material.GLASS);
            String proof;
            try {
                upper.setType(i == 5 ? Material.WATER : Material.ICE);
                lower.revertBlock();
                proof = data.get(key, PersistentDataType.STRING);
                require(upper.isExposed() && proof != null, "missing native terrain proof");
            } finally {
                upper.revertBlock();
                lower.revertBlock();
            }
            require(!data.has(key) && spot.getType() == Material.STONE, "normal release left terrain proof");
            put(spot, i == 1 ? Material.GOLD_BLOCK : i == 5 ? Material.WATER : Material.ICE);
            if (i == 0) firstProof = proof;
            if (i == 2) proof = "damaged";
            if (i == 3) proof = firstProof;
            data.set(key, PersistentDataType.STRING, proof);
        }
        TempBlock.queueLoadedChunk(recoveryCells.getFirst().getChunk());
        require(TempBlock.ownsForEdit(recoveryCells.getFirst()) && !TempBlock.ownsForEdit(recoveryCells.get(1)),
                "queued recovery lost ownership or fenced a later replacement");
        // Exercise the final guard without the normal bending handler, as on a loading profile.
        var harvest = new org.bukkit.event.block.BlockBreakEvent(recoveryCells.getFirst(), one);
        harvest.setExpToDrop(3);
        var guard = java.util.Arrays.stream(harvest.getHandlers().getRegisteredListeners())
                .map(org.bukkit.plugin.RegisteredListener::getListener)
                .filter(com.projectsevenhavens.BendingListener.class::isInstance)
                .map(com.projectsevenhavens.BendingListener.class::cast).findFirst().orElseThrow();
        guard.preventTemporaryHarvest(harvest);
        require(harvest.isCancelled() && !harvest.isDropItems() && harvest.getExpToDrop() == 0,
                "saved block could be harvested while a profile loads");
        var replacement = new org.bukkit.event.block.BlockBreakEvent(recoveryCells.get(1), one);
        guard.preventTemporaryHarvest(replacement);
        require(!replacement.isCancelled(), "saved marker fenced a subsequent player edit");
        TempBlock.retryInChunk(recoveryCells.getFirst().getChunk());
        Block valid = recoveryCells.getFirst();
        require(TempBlock.owns(valid) && new TempBlock(valid, Material.DIRT).isReverted(),
                "pending proof was not fenced");
        Block water = recoveryCells.get(5);
        require(TempBlock.owns(water) && !TempBlock.isTempBlock(water), "no pending fluid proof");
        var lowered = (org.bukkit.block.data.Levelled) Material.WATER.createBlockData();
        lowered.setLevel(1);
        var level = new org.bukkit.event.block.FluidLevelChangeEvent(water, lowered);
        Bukkit.getPluginManager().callEvent(level);
        require(level.isCancelled() && TempBlock.owns(water), "fluid physics displaced a queued restore");
        TempBlock.removeBlock(recoveryCells.get(4));
    }

    private boolean inspectTerrainProofs() {
        if (recoveryCells.getFirst().getType() != Material.STONE) return false;
        for (int i = 0; i < recoveryCells.size(); i++) {
            Block spot = recoveryCells.get(i);
            var data = spot.getChunk().getPersistentDataContainer();
            Material expected = i == 0 || i == 5 ? Material.STONE : i == 1 ? Material.GOLD_BLOCK : Material.ICE;
            require(spot.getType() == expected && data.has(terrainKey(spot)) == (i == 2 || i == 3)
                    && !TempBlock.isTempBlock(spot), "wrong recovery disposition " + i);
        }
        clearTerrainProofs();
        return true;
    }

    private void fluidOwnership() {
        Block spot = cell(3, 1, 3), machine = cell(3, 1, 2);
        var face = org.bukkit.block.BlockFace.SOUTH;
        put(machine, Material.DISPENSER);
        var dispenser = (org.bukkit.block.data.Directional) machine.getBlockData();
        dispenser.setFacing(face);
        machine.setBlockData(dispenser, false);
        put(spot, Material.STONE);
        TempBlock pool = new TempBlock(spot, Material.WATER);
        try {
            require(pool.isExposed(), "no temporary fluid");
            var fill = new org.bukkit.event.player.PlayerBucketFillEvent(one, spot, spot, face,
                    Material.BUCKET, new ItemStack(Material.WATER_BUCKET), EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(fill);
            require(fill.isCancelled() && pool.isExposed(), "bucket collected temporary fluid");
            var dispense = new org.bukkit.event.block.BlockDispenseEvent(machine, new ItemStack(Material.BUCKET),
                    spot.getLocation().toVector());
            Bukkit.getPluginManager().callEvent(dispense);
            require(dispense.isCancelled() && pool.isExposed(), "dispenser took temporary fluid");
            put(machine, Material.PISTON);
            var piston = (org.bukkit.block.data.Directional) machine.getBlockData();
            piston.setFacing(face);
            machine.setBlockData(piston, false);
            var extend = new org.bukkit.event.block.BlockPistonExtendEvent(machine, List.of(), face);
            Bukkit.getPluginManager().callEvent(extend);
            require(extend.isCancelled(), "head-only extension displaced temporary fluid");
            pool.revertBlock();
            require(spot.getType() == Material.STONE, "temporary fluid lost its original terrain");
            put(spot, Material.WATER);
            var natural = new org.bukkit.event.player.PlayerBucketFillEvent(one, spot, spot, face,
                    Material.BUCKET, new ItemStack(Material.WATER_BUCKET), EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(natural);
            require(!natural.isCancelled(), "ordinary bucket fill was blocked");
        } finally {
            pool.revertBlock();
            put(machine, Material.AIR);
            put(spot, Material.AIR);
        }
    }

    private void terrainChecks() {
        once("temporary fluid, bucket, dispenser and head-only piston", this::fluidOwnership);
        once("recover saved terrain without live handles", this::stageTerrainProofs);
        stages.add(new Stage("preserve foreign and invalid terrain records", 20, this::inspectTerrainProofs));
        once("confirmed placement supersedes identical layers", () -> {
            Block spot = cell(3, 1, 3);
            put(spot, Material.STONE);
            TempBlock lower = new TempBlock(spot, Material.DIRT);
            TempBlock upper = new TempBlock(spot, Material.DIRT);
            int[] retirements = {0};
            lower.setRevertTask((Runnable) () -> {
                retirements[0] += upper.isReverted() ? 1 : 100;
            });
            upper.setRevertTask((Runnable) () -> retirements[0]++);
            try {
                var placed = new BlockPlaceEvent(spot, spot.getState(), cell(3, 0, 3),
                        new ItemStack(Material.DIRT), one, true, EquipmentSlot.HAND);
                placed.setCancelled(true);
                Bukkit.getPluginManager().callEvent(placed);
                require(upper.isExposed() && !lower.isReverted(), "cancelled placement stole terrain");
                placed.setCancelled(false);
                Bukkit.getPluginManager().callEvent(placed);
                require(!placed.isCancelled() && !TempBlock.owns(spot) && TempBlock.owns(spot, spot.getBlockData()),
                        "accepted placement left an active owner or lost the old drop guard");
                lower.revertBlock();
                upper.revertBlock();
                TempBlock.revertBlock(spot, Material.AIR);
                require(retirements[0] == 2 && spot.getType() == Material.DIRT && !TempBlock.isTempBlock(spot),
                        "stale rollback changed a placed block");
            } finally {
                upper.revertBlock();
                lower.revertBlock();
                put(spot, Material.AIR);
            }
        });
        once("moved earth preserves an accepted replacement", () -> {
            Block from = cell(3, 1, 3), to = cell(3, 2, 3);
            put(from, Material.STONE);
            put(to, Material.AIR);
            try {
                EarthAbility.moveEarthBlock(from, to);
                var moved = EarthAbility.getMovedEarth().get(to);
                require(moved != null && from.getType().isAir() && to.getType() == Material.STONE, "earth shift");
                EarthAbility.placedBlock(to);
                EarthAbility.revertBlock(to);
                EarthAbility.revertAirBlock(moved.getID());
                require(to.getType() == Material.STONE && from.getType() == Material.STONE
                        && !EarthAbility.getMovedEarth().containsKey(to)
                        && !EarthAbility.getTempAirLocations().containsKey(moved.getID()), "displaced earth restoration");
            } finally {
                EarthAbility.placedBlock(from);
                EarthAbility.placedBlock(to);
                put(from, Material.AIR);
                put(to, Material.AIR);
            }
        });
        once("defer occupied terrain", () -> {
            Block spot = cell(12, 1, 9);
            put(spot, Material.STONE);
            overlay = new TempBlock(spot, Material.AIR);
            require(overlay.isExposed() && two.teleport(spot.getLocation().add(.5, 0, .5)), "occupy vacancy");
            overlay.revertBlock();
            require(spot.getType().isAir() && TempBlock.owns(spot) && !overlay.isExposed()
                    && !overlay.isReverted(), "solid restored inside player");
            TempBlock replacement = new TempBlock(spot, Material.GLASS);
            require(replacement.isReverted() && TempBlock.get(spot) == overlay, "pending vacancy adopted");
        });
        once("leave occupied terrain", () -> {
            require(!overlay.isReverted() && overlay.getBlock().getType().isAir(), "early occupied retry");
            Block spot = overlay.getBlock();
            TempBlock.removeAllInChunk(spot.getChunk());
            require(overlay.isReverted() && !TempBlock.isTempBlock(spot)
                    && spot.getChunk().getPersistentDataContainer().has(terrainKey(spot)), "unload lost occupied vacancy");
            TempBlock.retryInChunk(spot.getChunk());
            require(TempBlock.owns(spot), "occupied native proof not recovered");
            face(two, null);
        });
        stages.add(new Stage("restore after departure", 16, () -> {
            Block spot = overlay.getBlock();
            if (spot.getType().isAir()) return false;
            require(spot.getType() == Material.STONE && !TempBlock.isTempBlock(spot)
                    && !spot.getChunk().getPersistentDataContainer().has(terrainKey(spot)), "vacancy not restored");
            put(spot, Material.AIR);
            return true;
        }));
        once("reschedule by game ticks", () -> {
            scheduledAt = CoreAbility.getCurrentTick();
            overlay = new TempBlock(source, Material.AIR.createBlockData(), 60_000L);
            overlay.setRevertTime(150);
        });
        stages.add(new Stage("exact three tick expiry", 8, () -> {
            long age = CoreAbility.getCurrentTick() - scheduledAt;
            if (age < 3) {
                require(overlay.isExposed(), "terrain aged during a hitch");
                return false;
            }
            require(overlay.isReverted() && source.getType() == Material.STONE, "rescheduled terrain leaked");
            return true;
        }));
        once("partial armor ownership and drops", () -> {
            var gear = one.getInventory();
            var original = new ItemStack(Material.GOLDEN_BOOTS);
            var real = new ItemStack(Material.IRON_BOOTS);
            var leggings = new ItemStack(Material.DIAMOND_LEGGINGS);
            gear.setBoots(original);
            TempArmor first = new TempArmor(one, 1000L, null,
                    new ItemStack[] {new ItemStack(Material.LEATHER_BOOTS), null, null, null});
            TempArmor second = new TempArmor(one, 4000L, null, new ItemStack[] {real, null, null, null});
            try {
                gear.setLeggings(leggings);
                first.revert();
                require(TempArmor.getVisibleTempArmor(one) == second && TempArmor.isBorrowed(gear.getBoots())
                        && !TempArmor.isBorrowed(real) && gear.getBoots().getType() == Material.IRON_BOOTS,
                        "out of order armor release");
                var drops = new ArrayList<>(List.of(gear.getBoots().clone(), real.clone(), leggings.clone()));
                second.revert(drops, false);
                require(!TempArmor.hasTempArmor(one) && drops.size() == 3 && drops.contains(original)
                        && drops.contains(real) && drops.contains(leggings) && leggings.equals(gear.getLeggings()),
                        "partial armor duplicated or removed real equipment");
            } finally {
                second.revert();
                first.revert();
                gear.setBoots(null);
                gear.setLeggings(null);
            }
        });
    }

    private void plan() {
        stages.add(new Stage("warmup", 280, () -> two.getTicksLived() >= 80
                && Stamina.remaining(one) == Stamina.maximum() && one.getLocation().getBlock().getLightLevel() >= 7));
        terrainChecks();
        once("temporary armor recovery", () -> EquipmentRecoveryChecks.run(one));
        once("bright Tremorsense denial", () -> {
            select(1);
            double before = Stamina.remaining(one);
            require(profile(one).getBoundAbility() instanceof Tremorsense, "Tremorsense not bound");
            punch(one);
            require(!CoreAbility.hasAbility(one, Tremorsense.class) && !profile(one).isOnCooldown("Tremorsense")
                    && before == Stamina.remaining(one), "bright support triggered scan");
        });
        once("protected source denial", () -> {
            select(0);
            face(one, source);
            double before = Stamina.remaining(one);
            protect = true;
            RegionProtection.invalidate(one);
            sneak(true);
            sneak(false);
            require(denied > 0 && !CoreAbility.hasAbility(one, EarthBlast.class)
                    && source.getType() == Material.STONE && !TempBlock.isTempBlock(source)
                    && before == Stamina.remaining(one) && !profile(one).isOnCooldown("EarthBlast"),
                    "protected selection extracted or charged");
            protect = false;
            RegionProtection.invalidate(one);
        });
        once("protected borrow setup", () -> {
            prepare();
            denied = 0;
            protect = true;
            RegionProtection.invalidate(one);
        });
        once("protection changed after borrow", () -> {
            require(denied > 0, "borrowed source was not rechecked");
            released(Material.STONE);
            paid();
            protect = false;
            RegionProtection.invalidate(one);
        });
        recover("recover before overlay");
        once("selection", this::prepare);
        once("intervening layer", () -> {
            borrowed();
            overlay = new TempBlock(source, Material.BRICKS.createBlockData());
            require(overlay.isExposed(), "overlay not exposed");
            shot.remove();
            require(overlay.isExposed() && TempBlock.getAll(source).size() == 1, "displaced owner corrupted overlay");
            overlay.revertBlock();
            released(Material.STONE);
            paid();
        });
        recover("recover before replacement");
        once("second selection", this::prepare);
        once("external replacement", () -> {
            borrowed();
            put(source, Material.OAK_PLANKS);
            shot.remove();
            released(Material.OAK_PLANKS);
            paid();
            put(source, Material.STONE);
        });
        recover("recover before switch");
        once("prepare then switch", this::prepare);
        once("switch slot while gathering", () -> {
            borrowed();
            select(1);
        });
        once("slot cancellation", () -> {
            released(Material.STONE);
            paid();
        });
        recover("recover before lava");
        once("immediate lava extraction and fixed display", () -> {
            profile(one).getSubElements().add(Element.LAVA);
            put(source, Material.LAVA);
            prepare();
            var visuals = world.getNearbyEntities(source.getLocation().add(.5, .5, .5), 1, 1, 1).stream()
                    .filter(org.bukkit.entity.BlockDisplay.class::isInstance)
                    .map(org.bukkit.entity.BlockDisplay.class::cast)
                    .filter(display -> display.getBlock().getMaterial() == Material.MAGMA_BLOCK).toList();
            require(visuals.size() == 1 && visuals.getFirst().getBillboard() == org.bukkit.entity.Display.Billboard.FIXED,
                    "missing fixed magma visual");
            shot.remove();
            released(Material.LAVA);
            require(!visuals.getFirst().isValid(), "lava display leaked");
            put(source, Material.STONE);
            profile(one).getSubElements().remove(Element.LAVA);
        });
        recover("recover before open lane");
        once("queue open-lane shot", this::queueLaunch);
        stages.add(new Stage("launch without second debit", 24, this::launching));
        stages.add(new Stage("finite flight and restoration", 90, () -> {
            if (!travel()) return false;
            require(distance >= shot.getRange() - 2, "premature termination at " + distance);
            return true;
        }));
        recover("recover before PvP");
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
        recover("recover before boulder");
        once("start boulder", () -> {
            face(two, null);
            select(2);
            ComboManager.forget(one);
            for (int x = 6; x <= 8; x++) for (int z = 7; z <= 9; z++) {
                put(cell(x, 0, z), Material.STONE);
                // Leave the near edge open so the ray reaches the center of the fixture.
                if (z >= 8) put(cell(x, 1, z), Material.STONE);
            }
            face(one, source);
            sneak(true);
            boulder = CoreAbility.getAbility(one, EarthSmash.class);
            require(boulder != null && boulder.getState() == EarthSmash.State.START, "no boulder charge");
        });
        stages.add(new Stage("charged release", 32, () -> {
            if (boulder.getRunningTicks() * 50L < boulder.getChargeTime()) return false;
            sneak(false);
            return true;
        }));
        stages.add(new Stage("grab and board", 24, () -> {
            require(!boulder.isRemoved(), "lift cancelled");
            if (boulder.getState() != EarthSmash.State.LIFTED) return false;
            Block center = boulder.getLocation().getBlock();
            face(one, center);
            sneak(true);
            require(boulder.getState() == EarthSmash.State.GRABBED, "unable to grab");
            Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(one, Action.RIGHT_CLICK_BLOCK, null,
                    center, org.bukkit.block.BlockFace.UP, EquipmentSlot.HAND));
            require(boulder.getState() == EarthSmash.State.FLYING, "unable to board");
            previous = boulder.getLocation().clone();
            return true;
        }));
        stages.add(new Stage("settle over excavation and move", 32, () -> {
            require(boulder.getState() == EarthSmash.State.FLYING, "lost boulder control");
            Location at = boulder.getLocation();
            require(at.getY() >= floor + 1 - .01, "boulder sank into pit floor");
            if (at.getY() >= previous.getY() || at.getZ() <= previous.getZ() + .2) return false;
            sneak(false);
            require(boulder.getState() == EarthSmash.State.LIFTED, "release did not dismount");
            face(one, null);
            boulder.remove();
            for (int x = 6; x <= 8; x++) for (int z = 7; z <= 9; z++)
                for (int y = 0; y <= 1; y++) {
                    Block block = cell(x, y, z);
                    require((y == 1 && z == 7 ? block.getType().isAir() : block.getType() == Material.STONE)
                            && !TempBlock.isTempBlock(block), "excavation not restored");
                }
            return true;
        }));
        recover("recover before column shifts");
        once("earth columns", () -> ColumnChecks.run(one, cell(4, 2, 12)));
        recover("recover before grouped dome");
        // Both rings always sample the positive X axis. Place only these two independent
        // seeds at the top of the arena so the second one has an extra step to travel.
        once("open dome with two source depths", () -> {
            initial = Stamina.remaining(one);
            put(cell(6, 6, 12), Material.STONE);
            put(cell(7, 6, 12), Material.STONE);
            put(cell(7, 5, 12), Material.DIRT);
            var dome = new EarthDome(one, cell(4, 6, 12).getLocation().add(.5, 0, .5));
            require(dome.isStarted() && !dome.isRemoved() && Stamina.remaining(one) == initial, "dome charged before movement");
        });
        stages.add(new Stage("short dome column waits for sibling", 12, () -> {
            TempBlock shortColumn = TempBlock.get(cell(6, 7, 12));
            if (shortColumn == null) return false;
            double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.EarthDome.Activation");
            require(shortColumn.getRevertTime() == 0 && profile(one).isOnCooldown("EarthDome")
                    && cost > 0 && Math.abs(initial - Stamina.remaining(one) - cost) < 1e-6,
                    "omitted or duplicate payment or early expiration");
            return true;
        }));
        stages.add(new Stage("both dome columns share one deadline", 12, () -> {
            TempBlock taller = TempBlock.get(cell(7, 8, 12));
            if (taller == null) return false;
            TempBlock shorter = TempBlock.get(cell(6, 7, 12));
            require(shorter != null && shorter.getRevertTime() > 0
                    && Math.abs(taller.getRevertTime() - shorter.getRevertTime()) < 50, "different dome deadlines");
            scheduledAt = CoreAbility.getCurrentTick();
            return true;
        }));
        stages.add(new Stage("dome expiry restores both sources", 130, () -> {
            boolean first = TempBlock.isTempBlock(cell(6, 7, 12));
            boolean second = TempBlock.isTempBlock(cell(7, 8, 12));
            require(first == second, "partial dome expiration");
            if (first) return false;
            require(CoreAbility.getCurrentTick() - scheduledAt >= 119
                    && cell(6, 6, 12).getType() == Material.STONE && cell(6, 7, 12).getType().isAir()
                    && cell(7, 5, 12).getType() == Material.DIRT && cell(7, 6, 12).getType() == Material.STONE
                    && cell(7, 7, 12).getType().isAir() && cell(7, 8, 12).getType().isAir(), "dome cleanup or duration");
            return true;
        }));
    }
}
