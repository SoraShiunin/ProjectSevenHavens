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
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Snowable;
import org.bukkit.block.data.type.Snow;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.region.RegionProtection;

import com.projectsevenhavens.earthbending.Collapse;
import com.projectsevenhavens.earthbending.EarthArmor;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.EarthSmash;
import com.projectsevenhavens.earthbending.EarthDome;
import com.projectsevenhavens.earthbending.Push;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.earthbending.combo.EarthPillars;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.util.BlockSource;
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
    private Boolean directLaunch;
    private final Map<String,Object> recoverySettings = new HashMap<>();
    private EarthSmash boulder;
    private GrassTarget grass;
    private PushChecks pushes;
    private Observers observers;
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
            // Keep the light for the bright Tremorsense denial outside the launched rock's one-block radius.
        put(cell(4, 1, 4), Material.GLOWSTONE);
            for (Session session : sessions) session.prepare();
            RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
                if (p == one && observers != null && observers.deny(at, ability)) return true;
                if (!protect || p != one) return false;
                Block guarded = grass != null && grass.cover.veto() == Veto.SUPPORT ? grass.ground : source;
                if (!guarded.equals(at.getBlock())) return false;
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
            Shockwave.forgetLanding(p);
            for (var type : List.of(EarthBlast.class, Tremorsense.class, EarthSmash.class, EarthDome.class, Shockwave.class,
                    RaiseEarth.class, Collapse.class, EarthArmor.class, EarthPillars.class, Push.class)) {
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
            require(++total <= 3600, "overall timeout");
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
        if (directLaunch != null) ConfigManager.getConfig().set("Abilities.Earth.EarthBlast.DirectLaunch",directLaunch);
        recoverySettings.forEach((key,value) -> ConfigManager.getConfig().set(key,value));
        if (task != null) { task.cancel(); task = null; }
        protect = false;
        if (registered) {
            RegionProtection.unloadPlugin(this);
            RegionProtection.invalidate(one);
            RegionProtection.invalidate(two);
            registered = false;
        }
        if (observers != null) {
            HandlerList.unregisterAll(observers);
            if (observers.blinded && one.isOnline()) one.removePotionEffect(PotionEffectType.BLINDNESS);
            observers = null;
        }
        if (pushes != null) HandlerList.unregisterAll(pushes);
        for (Session session : sessions) {
            try { session.restore(); }
            catch (Throwable error) {
                if (failure == null) { current = "restore"; failure = error; }
                else failure.addSuppressed(error);
            }
        }
        try {
            if (grass != null) grass.close();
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
        borrowed(source);
    }

    private void borrowed(Block selected) {
        TempBlock layer = TempBlock.get(selected);
        require(!shot.isRemoved() && layer != null && layer.isExposed() && selected.getType().isAir()
                && layer.getAbility().orElse(null) == shot, "source layer missing or wrong owner");
    }

    private void released(Material expected) {
        require(shot.isRemoved() && !CoreAbility.hasAbility(one, EarthBlast.class)
                && !TempBlock.isTempBlock(source) && source.getType() == expected,
                "cast leaked or wrong source after cleanup: " + source.getType());
    }

    private void legacyRejection() {
        var config = ConfigManager.getConfig();
        String key = "Abilities.Earth.EarthBlast.HoveringSource";
        boolean hovering = config.getBoolean(key);
        Block cover = source.getRelative(BlockFace.UP);
        BlockData original = source.getBlockData(), above = cover.getBlockData();
        var snow = (Snow) Material.SNOW.createBlockData();
        snow.setLayers(4);
        boolean addedMetal = profile(one).getSubElements().add(Element.METAL);
        try {
            config.set(key, false);
            put(source, Material.IRON_BLOCK);
            cover.setBlockData(snow, false);
            select(0);
            face(one, source);
            sneak(true);
            sneak(false);
            shot = CoreAbility.getAbility(one, EarthBlast.class);
            require(shot != null && shot.isStarted() && source.equals(shot.getSourceBlock())
                    && shot.getSourcetype() == Material.IRON_BLOCK && source.getType() == Material.STONE,
                    "legacy iron focus missing");
            double base = config.getDouble("Abilities.Earth.EarthBlast.Damage");
            double factor = config.getDouble("Properties.Earth.MetalPowerFactor");
            require(base > 0 && factor != 1 && Math.abs(shot.getDamage() - base * factor) < 1e-6,
                    "legacy focus lost metal power, damage=" + shot.getDamage());

            // Legacy release aims at the entity's feet. Keep both attempts on the same
            // mark in one tick so neither movement nor the input cooldown masks a failure.
            for (double gap : new double[] {1.0, .5}) {
                require(two.teleport(source.getLocation().subtract(0, 0, gap))
                        && two.getLocation().distanceSquared(source.getLocation()) == gap * gap
                        && GeneralMethods.getTargetedEntity(one, shot.getRange()) == two,
                        "wrong point-blank target at " + gap);
                shot.throwEarth();
                require(!shot.isRemoved() && !shot.isProgressing() && source.getType() == Material.STONE
                        && snow.equals(cover.getBlockData()), "rejected legacy launch consumed mark or snow at " + gap);
            }
            shot.remove();
            released(Material.IRON_BLOCK);
            require(shot.getDestination() == null && snow.equals(cover.getBlockData())
                    && !TempBlock.isTempBlock(cover) && !TempBlock.hasRecoveryRecord(cover)
                    && !TempBlock.hasRecoveryRecord(source), "rejected legacy launch leaked target or terrain");
        } finally {
            config.set(key, hovering);
            if (addedMetal) profile(one).getSubElements().remove(Element.METAL);
            if (shot != null && !shot.isRemoved()) shot.remove();
            source.setBlockData(original, false);
            cover.setBlockData(above, false);
            BlockSource.forget(one);
            ComboManager.forget(one);
            face(one, null);
            face(two, null);
        }
    }

    private void queueLaunch() {
        prepare();
        punch(one);
        require(!shot.isProgressing() && !shot.isRemoved(), "launch bypassed gather phase");
        paid();
    }

    private boolean launching() {
        return launching(source);
    }

    private boolean launching(Block selected) {
        borrowed(selected);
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

    private enum Veto { NONE, COVER, SUPPORT }

    private record Cover(Material type, int layers, boolean snowy, boolean dynamic, boolean side, Veto veto) {
        Cover(Material type, boolean veto) {
            this(type, 0, false, type != Material.TALL_GRASS, false, veto ? Veto.COVER : Veto.NONE);
        }

        boolean blocked() {
            return veto != Veto.NONE || type == Material.GLASS || type == Material.SNOW_BLOCK || type == Material.POWDER_SNOW;
        }

        String label() {
            if (type != Material.SNOW) return (veto == Veto.NONE ? "" : "protected ") + type;
            return "SNOW layers=" + layers + " snowy=" + snowy + " dynamic=" + dynamic
                    + (side ? " side" : " top") + (veto == Veto.NONE ? "" : " protected " + veto);
        }
    }

    /** Aim at an actual outline and use the normal input routers. Only the server advances these casts. */
    private final class GrassTarget implements Listener {
        private static final int HEIGHT = 8;
        private final Cover cover;
        private final Block ground = source.getRelative(BlockFace.DOWN);
        private final Map<Block, BlockData> baseline = new LinkedHashMap<>();
        private final Map<Block, BlockData> planted = new LinkedHashMap<>();
        private EarthAbility cast;
        private int steps, drops;
        private double before;
        private long raised;

        GrassTarget(Cover cover) { this.cover = cover; }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void spawned(ItemSpawnEvent event) {
            var at = event.getLocation();
            if (world == at.getWorld() && Math.abs(at.getX() - ground.getX() - .5) < 1.5
                    && Math.abs(at.getZ() - ground.getZ() - .5) < 1.5
                    && Math.abs(at.getY() - ground.getY()) <= HEIGHT + 1) drops++;
        }

        private void bind(int slot, String ability) {
            ComboManager.forget(one);
            BlockSource.forget(one);
            profile(one).getAbilities().put(slot, ability);
            select(slot - 1);
            require(ability.equals(profile(one).getBoundAbilityName()) && !one.isSneaking()
                    && EarthAbility.isEarthRevertOn(), ability + " input not ready");
        }

        private void remember(Block cell) {
            require(!TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell), "stale grass fixture " + cell);
            baseline.putIfAbsent(cell, cell.getBlockData());
        }

        // A floating block can hide a pickup path that clips the first neighbor on level terrain.
        private void floor(Material below) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -4; dz <= 1; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    Block cell = ground.getRelative(dx, dy, dz);
                    remember(cell);
                    cell.setType(dy == 0 ? Material.GRASS_BLOCK : Material.AIR, false);
                }
            }
            Block lower = ground.getRelative(BlockFace.DOWN);
            remember(lower);
            lower.setType(below, false);
        }

        private PlayerInteractEvent aim(int height) {
            Material type = cover.type();
            for (int dy = 1 - height; dy <= Math.max(2, height); dy++) {
                Block cell = ground.getRelative(0, dy, 0);
                remember(cell);
                if (dy < 0) cell.setType(dy % 2 == 0 ? Material.STONE : Material.DIRT, false);
                else if (dy == 0) {
                    var turf = (Snowable) Material.GRASS_BLOCK.createBlockData();
                    turf.setSnowy(cover.snowy());
                    cell.setBlockData(turf, false);
                } else if (dy == 1 && type == Material.SNOW) {
                    var snow = (Snow) type.createBlockData();
                    snow.setLayers(cover.layers());
                    cell.setBlockData(snow, false);
                } else if (type == Material.TALL_GRASS && dy <= 2) {
                    var half = (Bisected) type.createBlockData();
                    half.setHalf(dy == 1 ? Bisected.Half.BOTTOM : Bisected.Half.TOP);
                    cell.setBlockData(half, false);
                } else cell.setType(dy == 1 ? type : Material.AIR, false);
            }
            baseline.keySet().forEach(cell -> planted.put(cell, cell.getBlockData()));
            if (type == Material.SNOW) {
                require(planted.get(source) instanceof Snow snow && snow.getLayers() == cover.layers()
                        && planted.get(ground) instanceof Snowable turf && turf.isSnowy() == cover.snowy(),
                        "wrong initial snow or grass data for " + cover);
            }
            Location feet = new Location(world, 7.5, floor + 1, 4.5);
            boolean upper = type == Material.TALL_GRASS;
            boolean snowTarget = type == Material.SNOW || type == Material.SNOW_BLOCK || type == Material.POWDER_SNOW;
            double top = type == Material.SNOW ? 1 + cover.layers() / 8.0 : snowTarget ? 2 : upper ? 2.35 : 1;
            Location target = cover.side() ? ground.getLocation().add(.5, 1 + cover.layers() / 16.0, 0)
                    : ground.getLocation().add(.5, top, .5);
            feet.setDirection(target.subtract(feet.clone().add(0, one.getEyeHeight(), 0)).toVector());
            require(one.teleport(feet), "grass aim");
            var eyes = one.getEyeLocation();
            var hit = world.rayTraceBlocks(eyes, eyes.getDirection(), 4.5, org.bukkit.FluidCollisionMode.ALWAYS, false);
            Block clicked = type.isAir() ? ground : upper ? source.getRelative(BlockFace.UP) : source;
            require(hit != null && clicked.equals(hit.getHitBlock()), "wrong first-person outline for " + cover);
            if (snowTarget) require(hit.getHitBlockFace() == (cover.side() ? BlockFace.NORTH : BlockFace.UP),
                    "wrong snow face for " + cover + " reached " + hit.getHitBlockFace());
            Bukkit.getPluginManager().registerEvents(this, EarthCheck.this);
            protect = cover.veto() != Veto.NONE;
            denied = 0;
            RegionProtection.invalidate(one);
            before = Stamina.remaining(one);
            return new PlayerInteractEvent(one, Action.LEFT_CLICK_BLOCK, null, clicked, hit.getHitBlockFace(), EquipmentSlot.HAND);
        }

        private void route(Runnable input) {
            String dynamic = "Properties.Earth.DynamicSourcing";
            boolean previous = ConfigManager.getConfig().getBoolean(dynamic);
            if (previous != cover.dynamic()) ConfigManager.getConfig().set(dynamic, cover.dynamic());
            try {
                input.run();
            } finally {
                if (previous != cover.dynamic()) ConfigManager.getConfig().set(dynamic, previous);
            }
        }

        void click() {
            bind(4, "RaiseEarth");
            require(profile(one).getBoundAbility() instanceof RaiseEarth && !profile(one).isOnCooldown("RaiseEarthPillar"),
                    "pillar input not ready");
            var input = aim(HEIGHT);
            route(() -> Bukkit.getPluginManager().callEvent(input));
            cast = CoreAbility.getAbility(one, RaiseEarth.class);
            require(before == Stamina.remaining(one) && !profile(one).isOnCooldown("RaiseEarthPillar"),
                    "paid before the first shift");
            if (cover.blocked()) {
                require(cast == null && (!protect || denied > 0), "ignored covered source obstruction");
                return;
            }
            require(cast instanceof RaiseEarth raise && cast.isStarted() && ground.equals(raise.getBlock()) && raise.getDistance() == HEIGHT,
                    "did not select the full grass-block column under " + cover);
            if (!cover.type().isAir()) checkMining(input);
        }

        private void checkMining(PlayerInteractEvent input) {
            if (input.useInteractedBlock() != Event.Result.DENY) {
                var mining = new BlockBreakEvent(input.getClickedBlock(), one);
                Bukkit.getPluginManager().callEvent(mining);
                require(mining.isCancelled(), "selection allowed instant cover mining");
            }
        }

        void blast() {
            bind(1, "EarthBlast");
            require(!profile(one).isOnCooldown("EarthBlast"), "blast input not ready");
            floor(Material.DIRT);
            aim(1);
            initial = before;
            route(() -> { sneak(true); sneak(false); });
            cast = shot = CoreAbility.getAbility(one, EarthBlast.class);
            if (cover.blocked()) {
                require(shot == null && (!protect || denied > 0) && before == Stamina.remaining(one)
                        && !profile(one).isOnCooldown("EarthBlast"), "blocked blast admitted or charged");
                return;
            }
            require(shot != null && !shot.isProgressing() && ground.equals(shot.getSourceBlock()),
                    "blast missed grass block under " + cover);
            borrowed(ground);
            if (cover.type() == Material.SNOW) borrowed(source);
            paid();
            face(one, null);
            punch(one);
            require(!shot.isProgressing() && !shot.isRemoved(), "blast skipped covered pickup");
            paid();
        }

        boolean gathering() {
            if (cover.type() == Material.SNOW && !shot.isProgressing()) borrowed(source);
            return launching(ground);
        }

        void blastDenied() {
            require(!CoreAbility.hasAbility(one, EarthBlast.class) && before == Stamina.remaining(one)
                    && !profile(one).isOnCooldown("EarthBlast"), "blocked blast admitted or charged");
            restored();
        }

        void blastFlight() {
            borrowed(ground);
            var here = shot.getLocation();
            here.checkFinite();
            require(shot.isProgressing() && here.getZ() > previous.getZ() && here.getY() >= floor + 1,
                    "blast failed to clear level turf");
            shot.remove();
            restored();
        }

        void armor() {
            bind(5, "EarthArmor");
            require(!TempArmor.hasTempArmor(one) && !profile(one).isOnCooldown("EarthArmor"), "armor input not ready");
            floor(Material.DIRT);
            aim(1);
            sneak(true);
            sneak(false);
            cast = CoreAbility.getAbility(one, EarthArmor.class);
            require(cast instanceof EarthArmor armor && !armor.isFormed() && ground.equals(armor.getHeadBlock())
                    && ground.getRelative(BlockFace.DOWN).equals(armor.getLegsBlock())
                    && before == Stamina.remaining(one), "armor missed two covered sources or prepaid");
        }

        boolean formed() {
            require(!cast.isRemoved() && drops == 0, "armor failed to gather through grass");
            if (!((EarthArmor) cast).isFormed()) return false;
            require(TempArmor.hasTempArmor(one), "armor formed without equipment");
            ColumnChecks.paidOnce(one, before, "EarthArmor");
            cast.remove();
            require(!TempArmor.hasTempArmor(one), "equipment remained after armor removal");
            restored();
            return true;
        }

        void collapse() {
            bind(6, "Collapse");
            require(!profile(one).isOnCooldown("CollapsePillar"), "collapse input not ready");
            floor(Material.AIR);
            var input = aim(1);
            route(() -> Bukkit.getPluginManager().callEvent(input));
            cast = CoreAbility.getAbility(one, Collapse.class);
            require(cast instanceof Collapse down && cast.isStarted() && ground.equals(cast.getLocation().getBlock())
                    && down.getDistance() == 1 && before == Stamina.remaining(one)
                    && !profile(one).isOnCooldown("CollapsePillar"), "collapse missed covered block or prepaid");
            checkMining(input);
        }

        boolean lowered() {
            if (!cast.isRemoved()) return false;
            ColumnChecks.checkCoveredCollapse(one, (Collapse) cast, ground, planted.get(ground), before);
            raised = CoreAbility.getCurrentTick();
            return true;
        }

        boolean shifted() {
            int now = cast.getLocation().getBlockY() - ground.getY();
            require(now == steps || now == steps + 1, "skipped or reversed shift " + steps + " -> " + now);
            require(now > 0 && now <= HEIGHT && drops == 0, "missing shift or grass loot");
            steps = now;
            for (int dy = 1 - HEIGHT; dy <= steps; dy++) {
                Block cell = ground.getRelative(0, dy, 0);
                var expected = planted.get(cell.getRelative(0, -steps, 0));
                // While the turf is away from its cover only the grass material matters. Expiry must restore both exactly.
                boolean movingTurf = cover.type() == Material.SNOW && dy == steps;
                require(movingTurf ? cell.getType() == Material.GRASS_BLOCK
                                : expected == null ? cell.getType().isAir() : expected.equals(cell.getBlockData()),
                        "wrong terrain at step " + steps + " offset " + dy + ": " + cell.getBlockData());
            }
            double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.RaiseEarth.Activation");
            require(cost > 0 && Math.abs(before - Stamina.remaining(one) - cost) < 1e-6,
                    "expected one pillar activation at shift " + steps);
            if (steps == 1) require(profile(one).isOnCooldown("RaiseEarthPillar"), "missing pillar cooldown");
            require(cast.isRemoved() == (steps == HEIGHT), "pillar ended at the wrong height");
            if (steps < HEIGHT) return false;
            raised = CoreAbility.getCurrentTick();
            return true;
        }

        boolean settled() {
            require(drops == 0, "pillar spawned loot");
            if (cast == null) {
                require(!CoreAbility.hasAbility(one, RaiseEarth.class) && before == Stamina.remaining(one)
                        && !profile(one).isOnCooldown("RaiseEarthPillar"), "obstruction admitted a deferred pillar");
            } else if (planted.keySet().stream().anyMatch(TempBlock::isTempBlock)) return false;
            else require(CoreAbility.getCurrentTick() - raised >= 119, "pillar expired early");
            restored();
            return true;
        }

        private void restored() {
            require(drops == 0, "grass or source spawned loot");
            planted.forEach((cell, data) -> require(data.equals(cell.getBlockData()) && !TempBlock.isTempBlock(cell)
                    && !TempBlock.hasRecoveryRecord(cell), "did not restore " + data + " at " + cell.getLocation()));
            close();
        }

        void close() {
            HandlerList.unregisterAll(this);
            protect = false;
            RegionProtection.invalidate(one);
            BlockSource.forget(one);
            ComboManager.forget(one);
            if (cast != null && !cast.isRemoved()) cast.remove();
            baseline.forEach((cell, data) -> {
                TempBlock layer = TempBlock.get(cell);
                if (cast != null && layer != null && layer.getAbility().orElse(null) == cast) layer.revertBlock();
                if (!TempBlock.isTempBlock(cell)) cell.setBlockData(data, false);
            });
            grass = null;
        }
    }

    private final class PushChecks implements Listener {
        private final Map<Block,BlockData> selected = new LinkedHashMap<>();
        private List<org.bukkit.entity.BlockDisplay> displays = List.of();
        private Push volley;
        private Vector aim;
        private boolean lifted;
        private int drops;
        private double paidBalance, targetHealth;

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDrop(ItemSpawnEvent event) {
            var at = event.getLocation();
            if (at.getWorld() == world && at.getY() >= floor - 1 && at.getY() <= floor + 10) drops++;
        }

        private void bind() {
            ComboManager.forget(one);
            BlockSource.forget(one);
            profile(one).getAbilities().put(7, "Push");
            select(6);
            require(profile(one).getBoundAbility() instanceof Push && !profile(one).isOnCooldown("Push"),
                    "Push unavailable in slot seven");
        }

        private void click(Block block) {
            var eye = one.getEyeLocation();
            var hit = world.rayTraceBlocks(eye, eye.getDirection(), 4.5, org.bukkit.FluidCollisionMode.NEVER, false);
            require(hit != null && block.equals(hit.getHitBlock()), "wrong first-person Push target");
            Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(one, Action.LEFT_CLICK_BLOCK, null,
                    block, hit.getHitBlockFace(), EquipmentSlot.HAND));
        }

        void denials() {
            Bukkit.getPluginManager().registerEvents(this, EarthCheck.this);
            bind();
            face(one, source);
            double before = Stamina.remaining(one);
            Block behind = source.getRelative(BlockFace.SOUTH);
            for (Material type : List.of(Material.GLASS, Material.STONE)) {
                put(source, type);
                put(behind, type == Material.GLASS ? Material.STONE : Material.AIR);
                protect = type == Material.STONE;
                denied = 0;
                RegionProtection.invalidate(one);
                click(source);
                require((!protect || denied > 0) && !CoreAbility.hasAbility(one, Push.class)
                        && source.getType() == type && !TempBlock.isTempBlock(source) && !TempBlock.hasRecoveryRecord(source)
                        && (type != Material.GLASS || behind.getType() == Material.STONE)
                        && Stamina.remaining(one) == before && !profile(one).isOnCooldown("Push"),
                        "Push extracted or charged a denied source " + type + " protection calls=" + denied);
            }
            protect = false;
            denied = 0;
            RegionProtection.invalidate(one);

            Block blocked = cell(7, 2, 8), backing = cell(7, 2, 9);
            put(source, Material.AIR);
            put(blocked, Material.STONE);
            put(backing, Material.GLASS);
            try {
                bind();
                face(one, null);
                click(blocked);
                require(!CoreAbility.hasAbility(one, Push.class) && blocked.getType() == Material.STONE
                        && backing.getType() == Material.GLASS && !TempBlock.isTempBlock(blocked)
                        && !TempBlock.hasRecoveryRecord(blocked) && Stamina.remaining(one) == before
                        && !profile(one).isOnCooldown("Push"), "Push extracted or charged a blocked launch");
            } finally {
                put(blocked, Material.AIR);
                put(backing, Material.AIR);
                put(source, Material.STONE);
            }
        }

        private TempBlock gap(Block cell) {
            TempBlock layer = TempBlock.get(cell);
            long remaining = layer == null ? 0 : layer.getRevertTime()-System.currentTimeMillis();
            require(cell.getType().isAir() && layer != null && layer.isExposed() && !Push.canSelect(one,cell)
                    && remaining>115000 && remaining<=120000, "Push gap " + cell.getType() + " timer=" + remaining);
            return layer;
        }

        void single() {
            bind();
            face(one, null);
            Block lone = cell(7, 2, 8);
            put(source, Material.AIR);
            put(lone, Material.STONE);
            click(lone);
            Push cast = CoreAbility.getAbility(one, Push.class);
            require(cast != null && cast.getSourceBlocks().equals(List.of(lone)) && lone.getType().isAir()
                    && BlockSource.reservedMiningClick(one, lone), "single stone was not reserved and launched");
            cast.remove();
            gap(lone).revertBlock();
            require(lone.getType() == Material.STONE && !TempBlock.isTempBlock(lone)
                    && !TempBlock.hasRecoveryRecord(lone), "expired Push left a gap");
            double balance = Stamina.remaining(one);
            click(lone);
            require(!CoreAbility.hasAbility(one, Push.class) && lone.getType() == Material.STONE
                    && Stamina.remaining(one) == balance, "second punch bypassed cooldown");
            profile(one).removeCooldown("Push");
            put(lone, Material.AIR);
            put(source, Material.STONE);
        }

        void row(boolean ground) {
            put(source, Material.AIR);
            Block center = ground ? cell(7, 0, 6) : cell(7, 2, 8);
            Block left = center.getRelative(BlockFace.WEST), right = center.getRelative(BlockFace.EAST);
            put(left, Material.DIRT);
            put(center, Material.STONE);
            put(right, Material.COBBLESTONE);
            if (!ground) {
                targetHealth = two.getHealth();
                require(world.getPVP() && two.teleport(new Location(world, 7.5, floor + 1, 12.5)), "Push target");
            }
            launch(center, left, right, ground);
        }

        void pillar() {
            Block center = source.getRelative(BlockFace.UP);
            launch(center, source, center.getRelative(BlockFace.UP), false);
        }

        private void launch(Block center, Block a, Block b, boolean ground) {
            bind();
            face(one, null);
            if (ground) {
                double initial = Stamina.remaining(one);
                punch(one);
                require(!CoreAbility.hasAbility(one, Push.class) && initial == Stamina.remaining(one)
                        && !profile(one).isOnCooldown("Push"), "first punch guessed a floor source");
                face(one, center);
                sneak(true);
                sneak(false);
                face(one, null);
            }
            if (grass != null) {
                var angled = one.getLocation();
                angled.setYaw(5);
                require(one.teleport(angled), "angled pillar shot");
            }
            aim = one.getEyeLocation().getDirection();
            lifted = ground;
            selected.clear();
            for (Block block : List.of(center, a, b)) {
                require(!block.getType().isAir() && TempBlock.isTempBlock(block) == (grass != null),
                        "unexpected source before Push " + block.getBlockData());
                selected.put(block, block.getBlockData());
            }
            double before = Stamina.remaining(one);
            if (ground) punch(one); else click(center);
            volley = CoreAbility.getAbility(one, Push.class);
            require(volley != null, "Push did not start");
            require(volley.getSourceBlocks().size() == 3 && volley.getSourceBlocks().containsAll(selected.keySet()),
                    "Push missed adjacent sources, selected=" + volley.getSourceBlocks());
            require(volley.getLocations().size() == 3 && volley.getDirection().dot(aim) > .99999
                    && selected.keySet().stream().allMatch(block -> block.getType().isAir()), "Push launch or holes");
            displays = world.getEntitiesByClass(org.bukkit.entity.BlockDisplay.class).stream()
                    .filter(display -> selected.containsKey(display.getLocation().getBlock())).toList();
            require(displays.size() == 3, "Push display count " + displays.size());
            selected.forEach((block, data) -> require(displays.stream().anyMatch(display -> display.isValid()
                    && display.getLocation().getBlock().equals(block) && display.getBlock().equals(data)),
                    "Push missing display for " + data));
            paidBalance = Stamina.remaining(one);
            require(Math.abs(before - paidBalance - 30) < 1e-6 && profile(one).isOnCooldown("Push"),
                    "Push should debit once for three blocks, actual=" + (before - paidBalance));
        }

        boolean moving() {
            require(!volley.isRemoved() && volley.getLocations().size() == 3, "Push stopped before flight");
            for (var origin : selected.keySet()) {
                var start = origin.getLocation().add(.5, .5, .5);
                boolean moved = volley.getLocations().stream().anyMatch(at -> {
                    var delta = at.toVector().subtract(start.toVector());
                    if (lifted) {
                        if (at.getY() <= floor + 1) return false;
                        delta.setY(0);
                    }
                    return delta.lengthSquared() > .01 && delta.normalize().dot(aim) > .99999;
                });
                if (!moved) return false;
            }
            return true;
        }

        boolean restored() {
            require(drops == 0 && Stamina.remaining(one) >= paidBalance - 1e-6, "Push dropped loot or charged again");
            if (!volley.isRemoved()) return false;
            require(!CoreAbility.hasAbility(one, Push.class), "Push still active");
            require(displays.stream().noneMatch(display -> display.isValid()), "Push leaked a block display");
            if (grass != null) {
                // Check the production timer first, then expire it just after the accelerated donor pillar.
                for (Block block : selected.keySet()) gap(block).setRevertTime(6300);
                getLogger().info("EARTH_CHECK RaiseEarth -> Push gaps=3 timer=120s, displays retired");
            } else {
                selected.forEach((block, data) -> {
                    gap(block).revertBlock();
                    require(block.getBlockData().equals(data) && !TempBlock.isTempBlock(block)
                            && !TempBlock.hasRecoveryRecord(block), "Push restoration " + block.getBlockData());
                });
                if (!lifted) {
                    require(two.getHealth() < targetHealth, "Push missed the target");
                    getLogger().info("EARTH_CHECK Push impact health " + targetHealth + " -> " + two.getHealth());
                    two.setHealth(targetHealth);
                    face(two, null);
                }
                for (Block block : selected.keySet()) put(block, lifted ? Material.GLASS : Material.AIR);
                put(source, Material.STONE);
            }
            profile(one).removeCooldown("Push");
            return true;
        }
    }

    private void pushChecks() {
        pushes = new PushChecks();
        once("Push refuses glass, protected stone and blocked launches", pushes::denials);
        once("Push single block, interruption and cooldown", pushes::single);
        recover("recover after single Push");
        for (boolean ground : List.of(false, true)) {
            String label = ground ? "Push level ground" : "Push ordinary wall";
            once(label + " single debit", () -> pushes.row(ground));
            stages.add(new Stage(label + " forward flight", 10, pushes::moving));
            stages.add(new Stage(label + " impact and restoration", 35, pushes::restored));
        }
        once("Push RaiseEarth setup", () -> {
            grass = new GrassTarget(new Cover(Material.AIR, false));
            grass.click();
        });
        stages.add(new Stage("Push RaiseEarth shifts", 28, () -> grass.shifted()));
        once("Push three raised blocks", pushes::pillar);
        stages.add(new Stage("Push raised blocks along gaze", 10, pushes::moving));
        stages.add(new Stage("Push keeps raised sources missing", 35, pushes::restored));
        stages.add(new Stage("Push pillar expires to original terrain", 155, () -> {
            require(pushes.selected.keySet().stream().allMatch(cell -> cell.getType().isAir()),
                    "thrown blocks reappeared in raised pillar");
            return grass.settled();
        }));
        once("Push cleanup", () -> {
            // The remaining optional hover and armor tests exercise instant recovery explicitly.
            ConfigManager.getConfig().set("Properties.Terrain.RecoveryTime",0L);
            HandlerList.unregisterAll(pushes);
            require(pushes.drops == 0, "Push leaked loot");
            pushes = null;
            select(0);
            profile(one).getAbilities().remove(4);
            profile(one).getAbilities().remove(7);
            ComboManager.forget(one);
            BlockSource.forget(one);
            face(one, null);
        });
    }

    private void grassPillar(Material cover, boolean veto) {
        grassPillar(new Cover(cover, veto));
    }

    private void grassPillar(Cover cover) {
        String label = "RaiseEarth " + cover.label();
        once(label + " aim", () -> {
            grass = new GrassTarget(cover);
            grass.click();
        });
        if (!cover.blocked()) stages.add(new Stage(label + " shifts", 28, () -> grass.shifted()));
        stages.add(new Stage(label + " restoration", 135, () -> grass.settled()));
    }

    private void grassBlast(Material cover, boolean veto) {
        grassBlast(new Cover(cover, veto));
    }

    private void grassBlast(Cover cover) {
        String label = "EarthBlast " + cover.label();
        recover("recover before " + label);
        once(label + " aim", () -> {
            grass = new GrassTarget(cover);
            grass.blast();
        });
        if (cover.blocked()) {
            once(label + " denial", () -> grass.blastDenied());
        } else {
            stages.add(new Stage(label + " gather", 30, () -> grass.gathering()));
            once(label + " forward flight", () -> grass.blastFlight());
        }
    }

    private void snowChecks() {
        var covers = List.of(
                new Cover(Material.SNOW, 1, true, true, false, Veto.NONE),
                new Cover(Material.SNOW, 2, true, false, false, Veto.NONE),
                new Cover(Material.SNOW, 4, true, true, false, Veto.NONE),
                new Cover(Material.SNOW, 8, true, false, false, Veto.NONE),
                // Preserve a manually placed, non-snowy grass state even after a side hit on the layer.
                new Cover(Material.SNOW, 4, false, true, true, Veto.NONE),
                new Cover(Material.SNOW, 4, true, false, false, Veto.COVER),
                new Cover(Material.SNOW, 8, true, true, false, Veto.SUPPORT),
                new Cover(Material.SNOW_BLOCK, false),
                new Cover(Material.POWDER_SNOW, false));
        recover("recover before aimed snow columns");
        covers.forEach(this::grassPillar);
        covers.forEach(this::grassBlast);
        recover("recover before snow Collapse");
        once("Collapse eight-layer snow aim", () -> {
            grass = new GrassTarget(new Cover(Material.SNOW, 8, true, true, false, Veto.NONE));
            grass.collapse();
        });
        stages.add(new Stage("Collapse snow shift", 8, () -> grass.lowered()));
        stages.add(new Stage("Collapse snow restoration", 135, () -> grass.settled()));
    }

    // Both clients are idle. Feed only the two observations normally read from Spigot.
    // The real player's binding, protection, support, activation and payment paths remain live.
    private void observeFall(boolean grounded, double distance) {
        try {
            var sample = Shockwave.class.getDeclaredMethod("observeLanding", Player.class, boolean.class, double.class);
            sample.setAccessible(true);
            sample.invoke(null, one, grounded, distance);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Shockwave landing sample", error);
        }
    }

    private void landingChecks() {
        var caster = profile(one);
        Block prior = source;
        int previousDenials = denied;
        var cooldown = caster.getCooldowns().get("Shockwave");
        boolean allowFlight = one.getAllowFlight(), flying = one.isFlying();
        double before = Stamina.remaining(one);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.Shockwave.Activation");
        require(cost == 40 && !caster.getAbilities().containsKey(9) && !flying, "stock Shockwave fixture");
        try {
            caster.removeCooldown("Shockwave");
            caster.getAbilities().put(9, "Shockwave");
            select(8);
            source = cell(7, 0, 4);
            require(source.getType() == Material.STONE, "missing Shockwave floor");
            observeFall(false, 5);
            observeFall(true, 0);
            observeFall(false, 8);
            select(0);
            observeFall(false, 9);
            select(8);
            observeFall(true, 0);
            observeFall(false, 8);
            require(one.teleport(one.getLocation().add(.1, 0, 0)), "short teleport interrupted");
            observeFall(true, 0);
            one.setAllowFlight(true);
            one.setFlying(true);
            observeFall(false, 8);
            one.setFlying(false);
            one.setAllowFlight(allowFlight);
            observeFall(true, 0);
            require(!CoreAbility.hasAbility(one, Shockwave.class) && before == Stamina.remaining(one)
                    && !caster.isOnCooldown("Shockwave"), "short, interrupted, teleported or flying cast");

            protect = true;
            RegionProtection.invalidate(one);
            observeFall(false, 8);
            observeFall(true, 0);
            require(denied > previousDenials && !CoreAbility.hasAbility(one, Shockwave.class)
                    && before == Stamina.remaining(one) && !caster.isOnCooldown("Shockwave"), "protected landing charged");
            protect = false;
            RegionProtection.invalidate(one);
            Shockwave.forgetLanding(one);
            observeFall(false, 8);
            require(!CoreAbility.hasAbility(one, Shockwave.class), "airborne Shockwave");
            observeFall(true, 0);
            Shockwave landed = CoreAbility.getAbility(one, Shockwave.class);
            require(landed != null && landed.isStarted() && !landed.isRemoved() && caster.isOnCooldown("Shockwave")
                    && Math.abs(before - Stamina.remaining(one) - cost) < 1e-6, "damage-free landing did not launch once");

            // A second signal must be harmless even if an addon removed the cast and its cooldown.
            landed.remove();
            caster.removeCooldown("Shockwave");
            one.setFallDistance(8);
            new Shockwave(one, true);
            require(!CoreAbility.hasAbility(one, Shockwave.class) && !caster.isOnCooldown("Shockwave")
                    && Math.abs(before - Stamina.remaining(one) - cost) < 1e-6, "landing charged a second time");
            Shockwave.forgetLanding(one);
            observeFall(false, 8);
            Shockwave nativeFall = new Shockwave(one, true);
            require(nativeFall.isStarted() && !nativeFall.isRemoved() && caster.isOnCooldown("Shockwave")
                    && Math.abs(before - Stamina.remaining(one) - 2 * cost) < 1e-6, "native fall fallback lost");
            nativeFall.remove();
            caster.removeCooldown("Shockwave");
            observeFall(true, 0);
            require(!CoreAbility.hasAbility(one, Shockwave.class) && !caster.isOnCooldown("Shockwave")
                    && Math.abs(before - Stamina.remaining(one) - 2 * cost) < 1e-6, "native fallback left a second landing");
        } finally {
            protect = false;
            denied = previousDenials;
            RegionProtection.invalidate(one);
            source = prior;
            one.setFallDistance(0);
            if (one.isFlying() != flying) one.setFlying(flying);
            one.setAllowFlight(allowFlight);
            Shockwave.forgetLanding(one);
            caster.removeCooldown("Shockwave");
            if (cooldown != null) caster.getCooldowns().put("Shockwave", cooldown);
            select(0);
            caster.getAbilities().remove(9, "Shockwave");
            face(one, null);
        }
    }

    // The release tick starts at zero reach. The five-block gap then needs six 0.95-block steps.
    private static final int PILLAR_LAUNCH_TIMEOUT = 9;

    /** The protocol harness acknowledges these two stationary players and checks private DUST_PLUME receipts. */
    private final class Observers implements Listener {
        private final Block floorOne = cell(7, 0, 4), floorTwo = cell(12, 0, 4), rock = cell(12, 1, 8);
        private EarthBlast held;
        private EarthPillars pillars;
        private Block forbidden;
        private boolean blinded, hideEffect;
        private int hidden, visible, vetoes, lifts;
        private double before, targetHealth;

        void position() {
            require(!one.hasPotionEffect(PotionEffectType.BLINDNESS) && profile(one).isTremorSensing(),
                    "expected an unblinded observer with sensing enabled");
            put(floorOne, Material.STONE);
            put(floorTwo, Material.STONE);
            put(rock, Material.STONE);
            ComboManager.forget(one);
            ComboManager.forget(two);
            BlockSource.forget(two);
            select(1);
            two.getInventory().setHeldItemSlot(0);
            face(one, null);
            face(two, rock);
        }

        boolean deny(Location at, CoreAbility ability) {
            if (ability instanceof Tremorsense && held != null && !held.isRemoved()
                    && at.getBlock().equals(held.getLocation().getBlock())) {
                if (hideEffect) hidden++;
                else visible++;
                return hideEffect;
            }
            if (ability instanceof EarthPillars && at.getBlock().equals(forbidden)) {
                vetoes++;
                return true;
            }
            return false;
        }

        boolean beginSight() {
            if (!one.isOnGround() || !two.isOnGround() || !two.getTrackedBy().contains(one)) return false;
            require(one.hasLineOfSight(two) && one.canSee(two) && profile(two).getBoundAbility() instanceof EarthBlast,
                    "observer and caster must be visible");
            hideEffect = true;
            RegionProtection.invalidate(one);
            blinded = one.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 160, 0, false, false, false));
            require(blinded, "blindness denied");
            for (boolean down : List.of(true, false)) {
                var input = new PlayerToggleSneakEvent(two, down);
                Bukkit.getPluginManager().callEvent(input);
                require(!input.isCancelled(), "second player's earth pickup denied");
                two.setSneaking(down);
            }
            held = CoreAbility.getAbility(two, EarthBlast.class);
            require(held != null && rock.equals(held.getSourceBlock()), "missing second player's real earth effect");
            scheduledAt = CoreAbility.getCurrentTick();
            return true;
        }

        boolean allowSight() {
            require(!held.isRemoved(), "earth effect ended during protected observation");
            if (CoreAbility.getCurrentTick() - scheduledAt < 16 || hidden == 0) return false;
            require(visible == 0 && CoreAbility.hasAbility(one, Tremorsense.class), "missing blind protected sensing");
            hideEffect = false;
            RegionProtection.invalidate(one);
            scheduledAt = CoreAbility.getCurrentTick();
            return true;
        }

        boolean endSight() {
            require(!held.isRemoved() && !held.isProgressing() && one.hasPotionEffect(PotionEffectType.BLINDNESS),
                    "caster or viewer ended early");
            if (CoreAbility.getCurrentTick() - scheduledAt < 12 || visible == 0) return false;
            held.remove();
            held = null;
            one.removePotionEffect(PotionEffectType.BLINDNESS);
            blinded = false;
            RegionProtection.invalidate(one);
            require(rock.getType() == Material.STONE && !TempBlock.isTempBlock(rock), "observer shot leaked terrain");
            return true;
        }

        void admit() { admit(false); }

        void admit(boolean useRecipe) {
            require(two.isOnGround() && two.getLocation().getBlock().getRelative(BlockFace.DOWN).equals(floorTwo)
                    && !profile(one).isOnCooldown("EarthPillars") && !CoreAbility.hasAbility(one, EarthPillars.class),
                    "expected one grounded target and a free EarthPillars slot");
            before = Stamina.remaining(one);
            targetHealth = two.getHealth();
            require(world.getPVP() && targetHealth > 6, "healthy EarthPillars target required");
            if (useRecipe) {
                var binds = profile(one).getAbilities();
                require(!binds.containsKey(8) && !binds.containsKey(9), "occupied recipe slots");
                binds.put(8, "Shockwave");
                binds.put(9, "Catapult");
                ComboManager.forget(one);
                select(7);
                sneak(true);
                sneak(false);
                sneak(true);
                select(8);
                sneak(false);
                pillars = CoreAbility.getAbility(one, EarthPillars.class);
                require(pillars != null && !CoreAbility.hasAbility(one, Shockwave.class)
                        && ComboManager.getRecentlyUsedAbilities(one, 4).isEmpty(), "release did not consume accepted combo");
                select(1);
                binds.remove(8);
                binds.remove(9);
            } else {
                pillars = new EarthPillars(one, false);
            }
            require(pillars.isStarted() && !pillars.isRemoved() && before == Stamina.remaining(one),
                    "EarthPillars rejected valid admission or charged before progress");
        }

        boolean rejected() {
            if (!pillars.isRemoved()) return false;
            require(before == Stamina.remaining(one) && !profile(one).isOnCooldown("EarthPillars")
                    && two.getHealth() >= targetHealth && !TempBlock.isTempBlock(floorTwo),
                    "invalidated EarthPillars paid or acted");
            return true;
        }

        void protect(Block block) {
            forbidden = block;
            vetoes = 0;
            RegionProtection.invalidate(one);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void lift(AbilityVelocityAffectEntityEvent event) {
            if (event.getAbility() == pillars && event.getAffected() == two) {
                lifts++;
                // Deny the headroom only after damage and the original movement check.
                protect(floorTwo.getRelative(0, 3, 0));
            }
        }

        boolean paidLaunch() {
            if (lifts == 0) {
                if (pillars.isRemoved() || elapsed + 1 >= PILLAR_LAUNCH_TIMEOUT) {
                    throw new IllegalStateException("EarthPillars missing lift, ticks=" + pillars.getRunningTicks()
                            + ", removed=" + pillars.isRemoved() + ", grounded=" + two.isOnGround()
                            + ", health=" + targetHealth + "->" + two.getHealth()
                            + ", cost=" + (before - Stamina.remaining(one))
                            + ", cooldown=" + profile(one).isOnCooldown("EarthPillars") + ", vetoes=" + vetoes);
                }
                return false;
            }
            require(lifts == 1 && vetoes > 0 && two.getHealth() < targetHealth
                    && profile(one).isOnCooldown("EarthPillars"), "missing paid hit or late headroom recheck");
            ColumnChecks.paidOnce(one, before, "EarthPillars");
            require(world.getNearbyEntities(floorTwo.getLocation().add(.5, 1, .5), 1, 2, 1).stream()
                    .noneMatch(org.bukkit.entity.BlockDisplay.class::isInstance), "vetoed lift still animated");
            return true;
        }
    }

    private void observerChecks() {
        recover("recover before earth observers");
        once("grounded earth observers", () -> {
            observers = new Observers();
            observers.position();
        });
        stages.add(new Stage("blind activity protected", 60, () -> observers.beginSight()));
        stages.add(new Stage("blind activity permitted", 40, () -> observers.allowSight()));
        stages.add(new Stage("blind activity finished", 32, () -> observers.endSight()));
        once("EarthPillars changed support", () -> {
            observers.admit();
            put(observers.floorOne, Material.DIRT);
        });
        stages.add(new Stage("EarthPillars rejects new bendable support", 6, () -> {
            if (!observers.rejected()) return false;
            put(observers.floorOne, Material.STONE);
            return true;
        }));
        once("EarthPillars protect after admission", () -> {
            observers.admit();
            observers.protect(observers.floorOne);
        });
        stages.add(new Stage("EarthPillars rechecks protected support", 6, () -> {
            if (!observers.rejected()) return false;
            require(observers.vetoes > 0, "EarthPillars never consulted changed protection");
            observers.protect(null);
            return true;
        }));
        once("EarthPillars move after admission", () -> {
            observers.admit();
            put(cell(8, 0, 4), Material.STONE);
            require(one.teleport(one.getLocation().add(1, 0, 0)), "move to adjacent stone");
        });
        stages.add(new Stage("EarthPillars rejects changed origin", 6, () -> {
            if (!observers.rejected()) return false;
            face(one, null);
            return true;
        }));
        once("EarthPillars valid grounded pair", () -> {
            Bukkit.getPluginManager().registerEvents(observers, this);
            observers.admit(true);
        });
        stages.add(new Stage("EarthPillars one payment and late movement veto", PILLAR_LAUNCH_TIMEOUT,
                () -> observers.paidLaunch()));
    }

    private void plan() {
        // This suite exercises the optional hovering route, including queued punches, deflection and recovery.
        // ElementsCheck exercises the default mark-and-launch controls on an unmodified server.
        directLaunch = ConfigManager.getConfig().getBoolean("Abilities.Earth.EarthBlast.DirectLaunch");
        ConfigManager.getConfig().set("Abilities.Earth.EarthBlast.DirectLaunch",false);
        var config = ConfigManager.getConfig();
        for (String key : List.of("Properties.Terrain.RecoveryTime","Abilities.Earth.EarthBlast.Speed",
                "Abilities.Earth.RaiseEarth.Duration","Abilities.Earth.Collapse.Duration","Abilities.Earth.EarthDome.Duration")) {
            recoverySettings.put(key,config.get(key));
            if (key.endsWith(".Duration")) {
                require(config.getLong(key)==120000, "stock lifetime "+key);
                config.set(key,6000L); // accelerate the many complete column cycles here
            }
        }
        config.set("Abilities.Earth.EarthBlast.Speed",10);
        stages.add(new Stage("warmup", 280, () -> two.getTicksLived() >= 80
                && Stamina.remaining(one) == Stamina.maximum() && one.getLocation().getBlock().getLightLevel() >= 7));
        once("legacy EarthBlast metal power and point-blank source and snow retention", this::legacyRejection);
        recover("recover after legacy EarthBlast");
        pushChecks();
        recover("recover after Push");
        once("Shockwave damage-free landing and native duplicate suppression", this::landingChecks);
        recover("recover after Shockwave landings");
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
            // Both private SourceFocus markers also use magma. Only the public projectile
            // belongs to the cast and must disappear immediately when the cast is removed.
            var visuals = world.getNearbyEntities(source.getLocation().add(.5, .5, .5), 1, 1, 1).stream()
                    .filter(org.bukkit.entity.BlockDisplay.class::isInstance)
                    .map(org.bukkit.entity.BlockDisplay.class::cast)
                    .filter(display -> display.isValid() && display.isVisibleByDefault()
                            && display.getBlock().getMaterial() == Material.MAGMA_BLOCK).toList();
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
        recover("recover before narrow slit");
        once("queue shot through one-block slit", () -> {
            health = two.getHealth();
            require(two.teleport(new Location(world, 7.5, floor + 1, 12.5)), "position protected target");
            for (int x : List.of(6, 8)) for (int dy = 1; dy <= 4; dy++) put(cell(x, dy, 9), Material.STONE);
            queueLaunch();
        });
        stages.add(new Stage("slit launch", 24, this::launching));
        stages.add(new Stage("terrain clips expanded hit volume", 36, () -> {
            if (!travel()) return false;
            require(distance > 1 && distance < 3 && two.getHealth() == health,
                    "EarthBlast crossed slit or stopped early at " + distance);
            for (int x : List.of(6, 8)) for (int dy = 1; dy <= 4; dy++) put(cell(x, dy, 9), Material.AIR);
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
        recover("recover before snow columns");
        once("snow columns", () -> ColumnChecks.snow(this, one, cell(4, 2, 12)));
        recover("recover before grouped dome");
        // Both rings sample the positive X axis. Keep the two depths separate from the caster's support.
        once("EarthDome self opener on RaiseEarth", () -> {
            initial = Stamina.remaining(one);
            Block support = cell(4, 6, 12);
            put(support, Material.STONE);
            put(cell(6, 6, 12), Material.STONE);
            put(cell(7, 6, 12), Material.STONE);
            put(cell(7, 5, 12), Material.DIRT);
            require(one.teleport(new Location(world, 4.5, floor + 7, 12.5, 0, 90)), "stand on dome center");
            var binds = profile(one).getAbilities();
            require(!binds.containsKey(8) && !binds.containsKey(9), "occupied dome recipe slots");
            binds.put(8, "RaiseEarth");
            binds.put(9, "Shockwave");
            ComboManager.forget(one);
            select(7);
            Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(one, Action.RIGHT_CLICK_BLOCK, null,
                    support, BlockFace.UP, EquipmentSlot.HAND));
            require(!CoreAbility.hasAbility(one, EarthDome.class) && !CoreAbility.hasAbility(one, RaiseEarth.class)
                    && Stamina.remaining(one) == initial, "dome activated on opening gesture");
        });
        once("EarthDome self Shockwave use opens one dome with two source depths", () -> {
            select(8);
            Block support = cell(4, 6, 12);
            Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(one, Action.RIGHT_CLICK_BLOCK, null,
                    support, BlockFace.UP, EquipmentSlot.HAND));
            // EarthDomeSelf forwards the combo to EarthDomeHidden, the registered terrain cast.
            EarthDome dome = CoreAbility.getAbility(one, EarthDome.class);
            require(dome != null && dome.isStarted() && !dome.isRemoved()
                    && CoreAbility.getAbilities(one, EarthDome.class).size() == 1
                    && support.equals(dome.getLocation().getBlock()) && !CoreAbility.hasAbility(one, Shockwave.class)
                    && ComboManager.getRecentlyUsedAbilities(one, 2).isEmpty(), "self dome recipe or center lost");
            require(Stamina.remaining(one) == initial, "dome charged before movement");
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
            require(!CoreAbility.hasAbility(one, EarthDome.class) && !CoreAbility.hasAbility(one, RaiseEarth.class)
                    && cell(4, 6, 12).getType() == Material.STONE, "self dome leaked a cast or moved its center");
            for (Block block : List.of(cell(4, 6, 12), cell(6, 6, 12), cell(6, 7, 12), cell(7, 5, 12),
                    cell(7, 6, 12), cell(7, 7, 12), cell(7, 8, 12))) {
                require(!TempBlock.isTempBlock(block) && !TempBlock.hasRecoveryRecord(block), "dome retained " + block);
            }
            select(2);
            profile(one).getAbilities().remove(8, "RaiseEarth");
            profile(one).getAbilities().remove(9, "Shockwave");
            face(one, null);
            put(cell(4, 6, 12), Material.AIR);
            return true;
        }));
        recover("recover before aimed grass columns");
        grassPillar(Material.AIR, false);
        grassPillar(Material.SHORT_GRASS, false);
        grassPillar(Material.TALL_GRASS, false);
        grassPillar(Material.GLASS, false);
        grassPillar(Material.SHORT_GRASS, true);
        grassPillar(Material.TALL_GRASS, true);
        grassBlast(Material.SHORT_GRASS, false);
        grassBlast(Material.TALL_GRASS, false);
        grassBlast(Material.GLASS, false);
        grassBlast(Material.TALL_GRASS, true);
        once("EarthArmor tall grass aim", () -> {
            grass = new GrassTarget(new Cover(Material.TALL_GRASS, false));
            grass.armor();
        });
        stages.add(new Stage("EarthArmor covered formation", 36, () -> grass.formed()));
        recover("recover before covered Collapse");
        once("Collapse short grass aim", () -> {
            grass = new GrassTarget(new Cover(Material.SHORT_GRASS, false));
            grass.collapse();
        });
        stages.add(new Stage("Collapse covered shift", 8, () -> grass.lowered()));
        stages.add(new Stage("Collapse covered restoration", 135, () -> grass.settled()));
        snowChecks();
        observerChecks();
    }
}
