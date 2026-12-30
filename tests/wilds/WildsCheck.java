package checks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Manager;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.avatar.EnergyLocks;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.FlightHandler;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempArmor;
import com.projectsevenhavens.util.TempBlock;

/** One console-only run in an empty disposable world. Each group owns its own fixture. */
public final class WildsCheck extends JavaPlugin implements Listener {
    private static final String TAG = "WILDS_CHECK ";
    private record Stage(String name, int timeout, BooleanSupplier done, StackTraceElement source) {}
    private record Group(String name, ArrayDeque<Stage> stages) {}
    private record Hit(String name, Entity victim) {}
    private enum Phase { SETUP, RUN, CLEANUP, DRAIN }

    Player one, two;
    World world;
    int floor, elapsed;
    private final ArrayDeque<Group> groups = new ArrayDeque<>();
    private final List<String> failures = new ArrayList<>();
    private final List<Entity> spawned = new ArrayList<>();
    private final Map<Hit, Integer> hits = new HashMap<>();
    private final Map<Player, PermissionAttachment> permissions = new HashMap<>();
    private final Map<Block, BlockData> terrain = new LinkedHashMap<>();
    private final Map<String, Object> settings = new LinkedHashMap<>();
    private BukkitTask task;
    private boolean started, prepared, vetoVelocity, regeneration;
    private int ticks, passed, completed, planned;
    private long startTime;
    private String veto;
    private Block protectedCell;
    private Phase phase = Phase.SETUP;

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender != Bukkit.getConsoleSender() || !cmd.getName().equalsIgnoreCase("wildscheck")
                || args.length != 1 || !("start".equals(args[0]) || "extended".equals(args[0])) || started) return false;
        started = true;
        try {
            one = Bukkit.getPlayerExact("AuditOne");
            two = Bukkit.getPlayerExact("AuditTwo");
            require("127.0.0.1".equals(Bukkit.getIp()) && Bukkit.getOnlinePlayers().size() == 2
                    && "Disposable PSH validation".equals(Bukkit.getMotd()), "local test runner required");
            require(one != null && two != null && one != two, "both synthetic sessions required");
            for (Player p : List.of(one, two)) {
                require(p.isOnline() && p.isOp() && !p.isDead() && p.getAddress() != null
                        && p.getAddress().getAddress().isLoopbackAddress() && bp(p) != null, "local operators only");
            }
            world = one.getWorld();
            require(world == two.getWorld() && "audit".equals(world.getName()) && world.getPVP()
                    && world.getEnvironment() == World.Environment.NORMAL, "isolated overworld required");
            floor = world.getMaxHeight() - 96;
            world.getChunkAt(0, 0);
            world.getChunkAt(0, 1);
            for (int x = 1; x <= 14; x++) for (int z = 1; z <= 22; z++) for (int y = -4; y <= 10; y++) {
                require(b(x,y,z).getType().isAir(), "arena must start in empty sky");
            }
            require(displays() == 0, "disposable world already contains displays");
            startTime = world.getFullTime();
            regeneration = world.getGameRuleValue(GameRule.NATURAL_HEALTH_REGENERATION);
            prepared = true;
            require(world.setGameRule(GameRule.NATURAL_HEALTH_REGENERATION, false), "disable natural regeneration");
            Bukkit.getPluginManager().registerEvents(this, this);
            RegionProtection.registerRegionProtection(this, (p, at, ability) -> protectedCell != null
                    && p == one && protectedCell.equals(at.getBlock()));
            plan("extended".equals(args[0]));
            planned = groups.size();
            require(planned > 0 && groups.stream().noneMatch(g -> g.stages.isEmpty()), "empty test plan");
            log("ARENA floor=" + floor + " groups=" + planned);
            task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 3, 1);
        } catch (Throwable problem) {
            failure("setup", problem);
            finish();
        }
        return true;
    }

    private void plan(boolean extended) {
        if (extended) {
            TeamWaterChecks.plan(this);
            TeamGuardChecks.plan(this);
            TeamFlameChecks.plan(this);
            TeamEarthChecks.plan(this);
            UndertowChecks.plan(this);
            AirExtraChecks.plan(this);
            ChiExtraChecks.plan(this);
            EarthExtraChecks.plan(this);
            FireExtraChecks.plan(this);
            WaterExtraChecks.plan(this);
            DarkCastChecks.plan(this);
            DarkStateChecks.plan(this);
            LightCastChecks.plan(this);
            LightStateChecks.plan(this);
            PrimalChecks.plan(this);
            SpiritMotionChecks.plan(this);
            SpiritExtraChecks.plan(this);
            return;
        }
        RosterChecks.plan(this);
        AirChecks.plan(this);
        TideChecks.plan(this);
        IceChecks.plan(this);
        BloodChecks.plan(this);
        EarthChecks.plan(this);
        ShapeChecks.plan(this);
        MetalChecks.plan(this);
        FireChecks.plan(this);
        HeatChecks.plan(this);
        ChiChecks.plan(this);
        AvatarChecks.plan(this);
    }

    void group(String name) { groups.add(new Group(name, new ArrayDeque<>())); }
    void once(String name, Runnable test) { until(name, 1, () -> { test.run(); return true; }); }
    void until(String name, int timeout, BooleanSupplier done) {
        require(timeout > 0, "nonpositive timeout for " + name);
        var source = StackWalker.getInstance().walk(frames -> frames.filter(frame ->
                !frame.getClassName().equals(WildsCheck.class.getName())).findFirst().orElseThrow().toStackTraceElement());
        groups.getLast().stages.add(new Stage(name, timeout, done, source));
    }
    void waitTicks(int ticks) {
        if (ticks > 0) until("wait", ticks, () -> elapsed + 1 >= ticks);
    }
    void require(boolean value, String detail) { if (!value) throw new IllegalStateException(detail); }
    void log(String message) { getLogger().info(TAG + message); }

    Block b(int x, int y, int z) { return world.getBlockAt(x, floor + y, z); }
    Location at(double x, double y, double z) { return new Location(world, x, floor + y, z); }
    Location mid(Block block) { return block.getLocation().add(.5, .5, .5); }
    void put(Block block, Material type) {
        terrain.putIfAbsent(block, block.getBlockData());
        block.setType(type, false);
    }
    <T extends Entity> T remember(T entity) { spawned.add(entity); return entity; }
    <T extends Entity> T spawn(Location at, Class<T> type) {
        return remember(world.spawn(at, type, e -> { e.setGravity(false); e.setPersistent(false); }));
    }
    int displays() {
        return (int) world.getEntitiesByClass(Display.class).stream().filter(Entity::isValid).count();
    }
    void face(Player p, Location position, Location aim) {
        var to = position.clone();
        if (aim != null) to.setDirection(aim.toVector().subtract(to.toVector()).subtract(new Vector(0, p.getEyeHeight(), 0)));
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        require(p.teleport(to), "player position denied");
    }
    void aim(Player p, Location point) { face(p, p.getLocation(), point); }
    void top(Player p, Block block) {
        aim(p, block.getLocation().add(.5, .97, .5));
        require(block.equals(BlockSource.aimed(p, 20)), "wrong top-face aim " + block.getType());
    }
    void protect(Block cell) { protectedCell = cell; RegionProtection.invalidate(one); }
    void permission(Player p, String node, boolean granted) {
        permissions.computeIfAbsent(p, key -> key.addAttachment(this)).setPermission(node, granted);
    }
    void edit(String path, Object value) {
        FileConfiguration config = ConfigManager.getConfig();
        String key = path;
        if (path.startsWith("Spirits.")) {
            config = SpiritModule.getConfig();
            key = path.substring("Spirits.".length());
        } else if (path.startsWith("Stamina.")) {
            config = ConfigManager.staminaConfig.get();
            key = path.substring("Stamina.".length());
        }
        if (!settings.containsKey(path)) settings.put(path, config.get(key));
        config.set(key, value);
    }
    void veto(String abilityNameOrNull) { veto = abilityNameOrNull; }
    void vetoVelocity(boolean value) { vetoVelocity = value; }
    int hits(String name, Entity victim) { return hits.getOrDefault(new Hit(name, victim), 0); }
    @EventHandler(priority = EventPriority.HIGHEST) public void start(AbilityStartEvent event) {
        if (event.getAbility().getName().equals(veto)) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void velocity(AbilityVelocityAffectEntityEvent event) {
        if (vetoVelocity) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void damage(AbilityDamageEntityEvent event) {
        if (event.getDamage() > 0) hits.merge(new Hit(event.getAbility().getName(), event.getEntity()), 1, Integer::sum);
    }

    BendingPlayer bp(Player p) { return BendingPlayer.getBendingPlayer(p); }
    void bind(String name) { bind(one, name, 1); }
    void bind(Player p, String name, int slot) {
        ComboManager.forget(p);
        BlockSource.forget(p);
        bp(p).getAbilities().put(slot, name);
        slot(p, slot);
        require(bp(p).getBoundAbility() != null && bp(p).getBoundAbility().getName().equals(name), "unbound " + name);
    }
    void slot(Player p, int oneBasedSlot) {
        require(oneBasedSlot >= 1 && oneBasedSlot <= 9, "invalid slot " + oneBasedSlot);
        int old = p.getInventory().getHeldItemSlot(), selected = oneBasedSlot - 1;
        if (selected == old) return;
        var change = new PlayerItemHeldEvent(p, old, selected);
        Bukkit.getPluginManager().callEvent(change);
        require(!change.isCancelled(), "slot denied " + oneBasedSlot);
        p.getInventory().setHeldItemSlot(selected);
    }
    void punch(Player p) { interact(p, Action.LEFT_CLICK_AIR, null); }
    void use(Player p) { interact(p, Action.RIGHT_CLICK_AIR, null); }
    void use(Player p, Block block) { interact(p, block == null ? Action.RIGHT_CLICK_AIR : Action.RIGHT_CLICK_BLOCK, block); }
    private void interact(Player p, Action action, Block block) {
        var held = p.getInventory().getItemInMainHand();
        Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(p, action, held.getType().isAir() ? null : held,
                block, block == null ? BlockFace.SELF : BlockFace.UP, EquipmentSlot.HAND));
    }
    void use(Player p, Entity target) {
        Bukkit.getPluginManager().callEvent(new PlayerInteractEntityEvent(p, target, EquipmentSlot.HAND));
    }
    void sneak(Player p, boolean down) {
        require(p.isSneaking() != down, "duplicate sneak request " + down);
        var event = new PlayerToggleSneakEvent(p, down);
        Bukkit.getPluginManager().callEvent(event);
        require(!event.isCancelled(), "sneak denied");
        p.setSneaking(down);
    }
    void jump(Player p, boolean down) {
        Bukkit.getPluginManager().callEvent(new PlayerInputEvent(p, new Input() {
            public boolean isJump() { return down; }
            public boolean isSneak() { return p.isSneaking(); }
            public boolean isSprint() { return p.isSprinting(); }
            public boolean isLeft() { return false; }
            public boolean isRight() { return false; }
            public boolean isForward() { return false; }
            public boolean isBackward() { return false; }
        }));
    }
    private String missing(Player p, String name) {
        return "missing " + name + " selected=" + bp(p).getBoundAbilityName() + " cooldown="
                + bp(p).isOnCooldown(name) + " stamina=" + Stamina.remaining(p);
    }
    <T extends CoreAbility> T active(Player p, Class<T> type) {
        T cast = CoreAbility.getAbility(p, type);
        if (cast == null || !cast.isStarted() || cast.isRemoved()) throw new IllegalStateException(missing(p, type.getSimpleName()));
        return cast;
    }
    <T extends CoreAbility> T active(Class<T> type) { return active(one, type); }
    private CoreAbility find(Player p, String name) {
        for (var cast : CoreAbility.getAbilitiesByInstances()) {
            if (cast.getPlayer() == p && cast.isStarted() && !cast.isRemoved() && cast.getName().equalsIgnoreCase(name)) return cast;
        }
        return null;
    }
    CoreAbility active(Player p, String name) {
        var cast = find(p, name);
        if (cast == null) throw new IllegalStateException(missing(p, name));
        return cast;
    }
    CoreAbility active(String name) { return active(one, name); }
    boolean live(Player p, String name) { return find(p, name) != null; }
    boolean live(String name) { return live(one, name); }

    private void setup() {
        world.setFullTime(startTime);
        world.setStorm(false);
        world.setThundering(false);
        world.setPVP(true);
        for (int x = 1; x <= 14; x++) for (int z = 1; z <= 22; z++) for (int y = -4; y <= 10; y++) {
            Block cell = b(x,y,z);
            Material expected = y <= 0 ? Material.STONE : Material.AIR;
            if (cell.getType() != expected) cell.setType(expected, false);
        }
        for (Player p : List.of(one, two)) {
            require(!p.isDead() && p.isOp() && bp(p) != null, "session lost before group");
            permission(p, "bending.stamina.bypass", false);
            p.setGameMode(GameMode.SURVIVAL);
            p.setSneaking(false);
            p.setSprinting(false);
            p.setSwimming(false);
            p.setGliding(false);
            p.setFlying(false);
            p.setAllowFlight(false);
            p.setGravity(true);
            p.setInvulnerable(false);
            p.setInvisible(false);
            p.setWalkSpeed(.2f);
            p.setFlySpeed(.1f);
            p.getActivePotionEffects().forEach(effect -> p.removePotionEffect(effect.getType()));
            p.setAbsorptionAmount(0);
            p.setHealth(20);
            p.setFoodLevel(20);
            p.setSaturation(20);
            p.setExhaustion(0);
            p.setNoDamageTicks(0);
            p.setLastDamage(0);
            p.setFireTicks(0);
            p.setFreezeTicks(0);
            p.setRemainingAir(p.getMaximumAir());
            p.getInventory().clear();
            p.getInventory().setHeldItemSlot(0);
            var profile = bp(p);
            profile.unblockChi();
            if (profile.getStance() != null) profile.setStance(null);
            profile.getElements().clear();
            profile.getSubElements().clear();
            profile.getTempElements().clear();
            profile.getTempSubElements().clear();
            if (!profile.isToggled()) profile.toggleBending();
            if (!profile.isToggledPassives()) profile.toggleAllPassives();
            for (Element element : Element.getElements()) {
                if (!profile.isElementToggled(element)) profile.toggleElement(element);
                if (!profile.isPassiveToggled(element)) profile.togglePassive(element);
            }
            for (var passive : PassiveManager.getPassives().values()) {
                if (!profile.individualPassiveEnabled(passive)) profile.setIndividualPassive(passive, true);
            }
            profile.getElements().addAll(List.of(Element.getMainElements()));
            profile.getSubElements().addAll(List.of(Element.getSubElements()));
            profile.getAbilities().clear();
            profile.getCooldowns().clear();
            ComboManager.forget(p);
            BlockSource.forget(p);
            RegionProtection.invalidate(p);
            require(Stamina.enabled() && Stamina.remaining(p) == Stamina.maximum()
                    && !p.hasPermission("bending.stamina.bypass"), "normal stamina required");
        }
        face(one, at(7.5, 1, 4.5), null);
        face(two, at(12.5, 1, 13.5), null);
    }

    private void cleanup() {
        veto = null;
        vetoVelocity = false;
        protect(null);
        for (Player p : List.of(one, two)) {
            if (!p.isOnline()) continue;
            if (p.isDead()) p.spigot().respawn();
            if (!p.isOp()) p.setOp(true);
            if (EnergyLocks.isLocked(p.getUniqueId())) {
                require(EnergyLocks.restore(Bukkit.getConsoleSender(), p.getUniqueId()), "energy restore");
            }
            BendingListener.endBoundInputs(p);
            com.projectsevenhavens.ability.util.TeamComboManager.leave(p);
            com.projectsevenhavens.team.TeamLinks.leave(p);
            PrimalConnectionLease.cancelFor(p);
            if (bp(p) != null) bp(p).spiritSwitch().restore();
        }
        for (var cast : List.copyOf(CoreAbility.getAbilitiesByInstances())) {
            if (!cast.isRemoved() && (cast.getPlayer() == one || cast.getPlayer() == two)) cast.remove();
        }
        for (Player p : List.of(one, two)) {
            if (!p.isOnline()) continue;
            if (bp(p) != null) bp(p).getAbilities().clear();
            FootRestraint.release(p.getUniqueId());
            MovementHandler.release(p);
            Manager.getManager(FlightHandler.class).release(p);
            p.leaveVehicle();
            p.eject();
        }
        TempArmor.revertAll();
        for (Entity entity : spawned) if (entity.isValid()) entity.remove();
        spawned.clear();
        // Also remove drops, summons and projectiles created by the casts themselves.
        // Displays are left in place until the leak check at the end of this group.
        world.getNearbyEntities(at(7, 3, 11), 38, 48, 42,
                e -> !(e instanceof Player || e instanceof Display)).forEach(Entity::remove);
        TempBlock.removeAll();
        terrain.forEach((cell, data) -> cell.setBlockData(data, false));
        terrain.clear();
        settings.forEach(this::edit);
        settings.clear();
        permissions.forEach(Player::removeAttachment);
        permissions.clear();
        hits.clear();
        Stamina.clear();
    }

    private void tick() {
        ticks++;
        Group group = groups.getFirst();
        if (!one.isOnline() || !two.isOnline()) {
            failure(group.name, new IllegalStateException("loopback client disconnected, pending groups=" + groups.size()));
            finish();
            return;
        }
        Stage stage = group.stages.peekFirst();
        try {
            switch (phase) {
                case SETUP -> {
                    setup();
                    phase = Phase.RUN;
                }
                case RUN -> {
                    require(!one.isDead() && !two.isDead(), "synthetic player died");
                    if (!stage.done.getAsBoolean()) {
                        if (++elapsed >= stage.timeout) {
                            var timeout = new IllegalStateException("timeout after " + elapsed + " ticks");
                            timeout.setStackTrace(new StackTraceElement[] { stage.source });
                            throw timeout;
                        }
                        return;
                    }
                    if (!stage.name.equals("wait")) passed++;
                    group.stages.removeFirst();
                    if (group.stages.isEmpty()) phase = Phase.CLEANUP;
                }
                case CLEANUP -> {
                    cleanup();
                    phase = Phase.DRAIN;
                }
                case DRAIN -> {
                    // A brief, detached impact flash may finish naturally after its cast.
                    int remaining = displays();
                    if (remaining > 0 && ++elapsed < 24) return;
                    require(remaining == 0, "orphan displays after cleanup=" + remaining);
                    complete(group);
                }
            }
        } catch (Throwable problem) {
            failure(group.name + " / " + (phase == Phase.RUN && stage != null ? stage.name : phase), problem);
            // Drop this group's remaining stages only. Still run teardown and check for display leaks.
            if (phase == Phase.DRAIN) {
                world.getEntitiesByClass(Display.class).forEach(Entity::remove);
                complete(group);
            } else if (phase == Phase.CLEANUP) phase = Phase.DRAIN;
            else phase = Phase.CLEANUP;
        }
        elapsed = 0;
        if (groups.isEmpty()) finish();
    }
    private void complete(Group group) {
        groups.removeFirst();
        phase = Phase.SETUP;
        completed++;
        if (completed % 10 == 0) log("PROGRESS groups=" + completed + "/" + planned + " ticks=" + ticks
                + " failures=" + failures.size() + " last=" + group.name);
    }
    private void failure(String stage, Throwable error) {
        failures.add(stage);
        log("assertion " + stage + " | " + error);
        for (var frame : error.getStackTrace()) {
            if (frame.getClassName().startsWith("checks.") || frame.getClassName().startsWith("com.projectsevenhavens."))
                log("  " + frame);
        }
    }
    private void finish() {
        if (task != null) { task.cancel(); task = null; }
        RegionProtection.unloadPlugin(this);
        HandlerList.unregisterAll((Listener) this);
        if (prepared) {
            try {
                if (!groups.isEmpty()) cleanup();
                world.setGameRule(GameRule.NATURAL_HEALTH_REGENERATION, regeneration);
                for (int x = 1; x <= 14; x++) for (int z = 1; z <= 22; z++) for (int y = -4; y <= 10; y++) {
                    Block cell = b(x,y,z);
                    if (!cell.getType().isAir()) cell.setType(Material.AIR, false);
                }
            } catch (Throwable problem) { failure("cleanup", problem); }
            prepared = false;
        }
        log("MEASURE groups=" + completed + "/" + planned + " stages=" + passed + " ticks=" + ticks
                + " failures=" + failures.size());
        log(failures.isEmpty() && completed == planned && passed > 0 ? "PASS" : "FAILED " + failures);
    }
    @Override public void onDisable() {
        if (task == null) return;
        failure("shutdown", new IllegalStateException("server stopped before checks completed"));
        finish();
    }
}
