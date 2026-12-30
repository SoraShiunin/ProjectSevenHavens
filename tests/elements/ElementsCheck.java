package checks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.LightningRod;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.*;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.chiblocking.RopeArrow;
import com.projectsevenhavens.earthbending.*;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.firebending.*;
import com.projectsevenhavens.firebending.lightning.*;
import com.projectsevenhavens.interaction.*;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.waterbending.*;
import com.projectsevenhavens.waterbending.ice.*;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsWhip;
import com.projectsevenhavens.waterbending.plant.PlantControl;
import com.projectsevenhavens.waterbending.util.WaterIntake;

/** Console-only integration checks for the disposable two-client Spigot fixture. */
public final class ElementsCheck extends JavaPlugin implements Listener {
    private static final String TAG = "ELEMENTS_CHECK ";
    private static final List<String> NAMES = List.of("Pull","EarthSurf","EarthFold","Shatter","WaterRing",
            "IceBridge","PlantControl","Backdraft","LightningStream","AirStep","Crosswind","RopeArrow");
    private record Stage(String group, String title, int timeout, BooleanSupplier done) {}
    private final ArrayDeque<Stage> stages = new ArrayDeque<>();
    private final List<String> failures = new ArrayList<>();
    private final List<Entity> spawned = new ArrayList<>();
    private final Map<Block,BlockData> arena = new HashMap<>();
    private final Map<Player,PermissionAttachment> permissions = new HashMap<>();
    private final Map<String,Object> original = new HashMap<>();
    private final Set<UUID> carried = new HashSet<>();
    private World world;
    private Player one, two;
    private int floor, total, elapsed, passed, impacts;
    private String group, veto;
    private Block protectedCell;
    private boolean started, vetoVelocity, vetoClash;
    private int vetoedContacts;
    private BukkitTask task;
    private Location previous;
    private Vector motion;
    private double before;
    private int count, stopOnLaunch;
    private TempBlock layer;
    private Pull pull;
    private Push push;
    private EarthFold fold;
    private EarthSurf surf;
    private WaterRing ring;
    private IceBridge bridge;
    private PlantControl vine;
    private Backdraft draft;
    private LightningStream stream;
    private Crosswind current;
    private LivingEntity standing;

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender != Bukkit.getConsoleSender() || !cmd.getName().equalsIgnoreCase("elementscheck")
                || args.length != 1) return false;
        if ("reconnect".equals(args[0]) && disconnecting && !reconnected && task != null) {
            var a = Bukkit.getPlayerExact("AuditOne");
            var b = Bukkit.getPlayerExact("AuditTwo");
            if (a == null || b == null || a == one || b == two || !a.isOnline() || !b.isOnline()
                    || a.getWorld()!=world || b.getWorld()!=world || bp(a)==null || bp(b)==null) return false;
            one=a;
            two=b;
            reconnected=true;
            return true;
        }
        if (!"start".equals(args[0]) || started) return false;
        started = true;
        try {
            one = Bukkit.getPlayerExact("AuditOne");
            two = Bukkit.getPlayerExact("AuditTwo");
            require("127.0.0.1".equals(Bukkit.getIp()) && Bukkit.getOnlinePlayers().size() == 2
                    && "Disposable PSH validation".equals(Bukkit.getMotd()), "requires the local test runner");
            for (Player p : List.of(one, two)) {
                require(p.isOnline() && p.isOp() && !p.isDead() && p.getAddress() != null
                        && p.getAddress().getAddress().isLoopbackAddress() && bp(p) != null, "local players only");
                PermissionAttachment permission = p.addAttachment(this);
                permission.setPermission("bending.stamina.bypass", false);
                // These contact tests assert LightningStream's base 60-tick charge at full health.
                permission.setPermission("bending.ability.FieryCalm", false);
                permissions.put(p, permission);
            }
            world = one.getWorld();
            require(world == two.getWorld() && "audit".equals(world.getName()), "isolated world required");
            floor = world.getMaxHeight() - 96;
            world.getChunkAt(0,0);
            world.getChunkAt(0,1);
            for (int x = 1; x <= 14; x++) for (int z = 1; z <= 22; z++) {
                for (int y = -2; y <= 8; y++) require(b(x,y,z).getType().isAir(), "arena must be empty");
                for (int y = -2; y <= 0; y++) put(b(x,y,z), Material.STONE);
            }
            Bukkit.getPluginManager().registerEvents(this, this);
            RegionProtection.registerRegionProtection(this, (p, at, ability) -> protectedCell != null
                    && p == one && protectedCell.equals(at.getBlock()));
            plan();
            task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 3, 1);
        } catch (Throwable problem) { failure("setup", problem); finish(); }
        return true;
    }

    private static BendingPlayer bp(Player p) { return BendingPlayer.getBendingPlayer(p); }
    private static void require(boolean value, String detail) { if (!value) throw new IllegalStateException(detail); }
    private void log(String message) { getLogger().info(TAG + message); }
    private Block b(int x, int y, int z) { return world.getBlockAt(x, floor + y, z); }
    private Location at(double x, double y, double z) { return new Location(world, x, floor + y, z); }
    private static Location mid(Block block) { return block.getLocation().add(.5,.5,.5); }
    private void put(Block b, Material type) { arena.putIfAbsent(b, b.getBlockData()); b.setType(type, false); }
    private <T extends Entity> T remember(T entity) { spawned.add(entity); return entity; }
    private <T extends Entity> T spawn(Class<T> type, Location point) {
        return remember(world.spawn(point, type, e -> { e.setGravity(false); e.setPersistent(false); }));
    }
    private int displays() {
        return world.getNearbyEntities(at(7,3,11), 9, 8, 14, e -> e instanceof BlockDisplay && e.isValid()).size();
    }
    private void face(Player p, Location position, Location aim) {
        var to = position.clone();
        if (aim != null) to.setDirection(aim.toVector().subtract(to.toVector()).subtract(new Vector(0,p.getEyeHeight(),0)));
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        require(p.teleport(to), "player position");
    }
    private void aim(Player p, Location point) { face(p, p.getLocation(), point); }
    private void top(Player p, Block block) {
        aim(p, block.getLocation().add(.5,.97,.5));
        require(block.equals(BlockSource.aimed(p, 20)), "wrong top-face aim " + block.getType());
    }
    private void bind(Player p, String name, int slot) {
        ComboManager.forget(p);
        BlockSource.forget(p);
        bp(p).getAbilities().put(slot, name);
        int old = p.getInventory().getHeldItemSlot();
        if (old != slot - 1) {
            var change = new PlayerItemHeldEvent(p, old, slot - 1);
            Bukkit.getPluginManager().callEvent(change);
            require(!change.isCancelled(), "slot denied " + name);
            p.getInventory().setHeldItemSlot(slot - 1);
        }
        require(bp(p).getBoundAbility() != null && bp(p).getBoundAbility().getName().equals(name), "unbound " + name);
    }
    private void bind(String name) { bind(one, name, 1); }
    private void punch(Player p) {
        Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(p, Action.LEFT_CLICK_AIR, null, null, BlockFace.SELF, EquipmentSlot.HAND));
    }
    private void sneak(Player p, boolean down) {
        require(p.isSneaking() != down, "duplicate sneak request " + down);
        var event = new PlayerToggleSneakEvent(p, down);
        Bukkit.getPluginManager().callEvent(event);
        require(!event.isCancelled(), "sneak denied");
        p.setSneaking(down);
    }
    private <T extends CoreAbility> T active(Player p, Class<T> type) {
        T a = CoreAbility.getAbility(p, type);
        require(a != null && a.isStarted() && !a.isRemoved(), "missing " + type.getSimpleName() + " selected="
                + bp(p).getBoundAbilityName() + " stamina=" + Stamina.remaining(p));
        return a;
    }
    private <T extends CoreAbility> T active(Class<T> type) { return active(one, type); }
    private void protect(Block cell) { protectedCell = cell; RegionProtection.invalidate(one); }
    private void edit(String path, Object value) {
        var config = ConfigManager.getConfig();
        if (!original.containsKey(path)) original.put(path, config.get(path));
        config.set(path, value);
    }
    private void rule(Reaction rule, boolean on) {
        ConfigManager.ownerSettings().set(rule.path(), on);
        require(rule.enabled() == on, "rule failed " + rule);
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void start(AbilityStartEvent event) {
        if (event.getAbility().getName().equals(veto)) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void collide(AbilityCollisionEvent event) {
        if (vetoClash) { vetoedContacts++; event.setCancelled(true); }
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void velocity(AbilityVelocityAffectEntityEvent event) {
        if (event.getAbility() instanceof Crosswind) carried.add(event.getAffected().getUniqueId());
        if (event.getAffected() == one) motion = event.getVelocity().clone();
        if (event.getAbility() instanceof EarthFold && stopOnLaunch > 0 && --stopOnLaunch == 0)
            event.setCancelled(true);
        if (vetoVelocity) event.setCancelled(true);
    }
    private void group(String name) {
        group = name;
        once("setup", () -> {
            reset();
            for (Player p : List.of(one,two)) BlockSource.forget(p);
            int remaining = displays();
            if (remaining != 0) throw new IllegalStateException("orphan display before " + name + " total=" + remaining
                    + " debris=" + parts("psh.debris").size() + " intake=" + parts("psh_water_intake").size());
            for (Player p : List.of(one,two)) {
                p.setGameMode(GameMode.SURVIVAL);
                p.setSneaking(false);
                p.setHealth(20);
                p.setFoodLevel(13);
                p.setNoDamageTicks(0);
                p.setFireTicks(0);
                p.getInventory().clear();
                var profile = bp(p);
                profile.getElements().clear();
                profile.getElements().addAll(List.of(Element.EARTH, Element.FIRE, Element.WATER, Element.AIR));
                profile.getSubElements().clear();
                profile.getSubElements().addAll(List.of(Element.ICE, Element.PLANT, Element.LIGHTNING, Element.METAL, Element.SAND, Element.LAVA));
                profile.getAbilities().clear();
                profile.getCooldowns().clear();
                ComboManager.forget(p);
                RegionProtection.invalidate(p);
            }
            face(one, at(7.5,1,4.5), null);
            face(two, at(12.5,1,13.5), null);
            before = Stamina.remaining(one);
            require(Stamina.enabled() && before > 0 && !one.hasPermission("bending.stamina.bypass"), "normal stamina");
        });
    }
    private void reset() {
        veto = null;
        protect(null);
        vetoClash = vetoVelocity = false;
        stopOnLaunch = 0;
        motion = null;
        carried.clear();
        for (var a : List.copyOf(CoreAbility.getAbilitiesByInstances())) {
            if (!(a instanceof PassiveAbility) && (a.getPlayer() == one || a.getPlayer() == two)) a.remove();
        }
        for (Entity e : spawned) if (e.isValid()) e.remove();
        spawned.clear();
        for (Reaction r : Reaction.values()) ConfigManager.ownerSettings().set(r.path(), null);
        for (var entry : original.entrySet()) ConfigManager.getConfig().set(entry.getKey(),entry.getValue());
        original.clear();
        for (int x = 1; x <= 14; x++) for (int z = 1; z <= 22; z++) for (int y = -2; y <= 8; y++) {
            Block cell = b(x,y,z);
            for (int i = 0; i < 12 && TempBlock.isTempBlock(cell); i++) TempBlock.get(cell).revertBlock();
            Material expected = y <= 0 ? Material.STONE : Material.AIR;
            if (cell.getType() != expected) put(cell, expected);
        }
        Stamina.clear();
    }
    private void once(String name, Runnable run) { stages.add(new Stage(group, name, 1, () -> { run.run(); return true; })); }
    private void until(String name, int timeout, BooleanSupplier test) { stages.add(new Stage(group, name, timeout, test)); }
    private void waitTicks(int ticks) { until("wait", ticks + 1, () -> elapsed + 1 >= ticks); }
    private void tick() {
        Stage step = stages.getFirst();
        try {
            watchRepair();
            require(++total <= 3750 && (disconnecting || one.isOnline() && two.isOnline() && !one.isDead() && !two.isDead()), "client or overall timeout");
            if (!step.done.getAsBoolean()) {
                require(++elapsed < step.timeout, "timeout " + elapsed + " ticks");
                return;
            }
            if (!step.title.equals("wait") && !step.title.equals("setup")) {
                log("stage " + step.group + " / " + step.title);
                passed++;
            }
            stages.removeFirst();
        } catch (Throwable problem) {
            failure(step.group + " / " + step.title, problem);
            stages.removeIf(item -> item.group.equals(step.group));
        }
        elapsed = 0;
        if (stages.isEmpty()) finish();
    }
    private void failure(String stage, Throwable error) {
        failures.add(stage);
        log("assertion " + stage + " " + error);
        for (var frame : error.getStackTrace()) {
            if (frame.getClassName().startsWith("checks.") || frame.getClassName().startsWith("com.projectsevenhavens"))
                log("  " + frame);
        }
    }
    private void finish() {
        if (task != null) { task.cancel(); task = null; }
        RegionProtection.unloadPlugin(this);
        HandlerList.unregisterAll((Listener) this);
        try {
            if (world != null && floor != 0 && !arena.isEmpty()) {
                if (repairSample != null && TempBlock.owns(repairSample)) TempBlock.get(repairSample).revertBlock();
                reset();
                for (var e : arena.entrySet()) e.getKey().setBlockData(e.getValue(),false);
            }
            permissions.forEach(Player::removeAttachment);
        } catch (Throwable problem) { failure("cleanup", problem); }
        log("MEASURE passed=" + passed + " ticks=" + total + " failures=" + failures.size());
        log(failures.isEmpty() ? "PASS" : "FAILED " + failures);
    }

    private void plan() {
        group("registry");
        once("public ability metadata and session-free queries", () -> log(RegistrySimulation.run()));
        group("team combos");
        once("AirNation fusion, balance and release", () -> TeamSimulation.run(one, two));
        group("stock repair");
        once("leave an ordinary thrown stone missing beyond the arena", () -> {
            Block stone = b(2,2,24);
            require(stone.getType().isAir(), "repair sample must start in empty sky");
            put(stone, Material.ANDESITE);
            face(one,at(2.5,1,20.5),mid(stone));
            bind("Push");
            punch(one);
            var paid = active(Push.class);
            require(paid.getSourceBlocks().equals(List.of(stone)), "wrong repair sample");
            paid.remove();
            requireGap(stone);
            repairSample = stone;
            repairStart = CoreAbility.getCurrentTick();
        });
        hitGeometry();
        controls();
        ropeArrows();
        nativeRope();
        physicalBlast();
        climb();
        stableRing();
        channelWater();
        sourceExits();
        repeatCasts();
        airSelections();
        nearbyTerrain();
        multiBlockDraws();
        earth();
        water();
        fire();
        terrainContact();
        air();
        nativeInputs();
        group("repair deadline");
        until("natural recovery after 2400 ticks", 2450, () -> {
            if (repairSample != null) return false;
            require(repairObserved, "missing repair sample");
            return true;
        });
        lifecycle();
    }
    private void hitGeometry() {
        group("direct contact geometry");
        once("diagonal swept body, initial overlap and corner miss", () -> {
            Location start = at(4,2,6), end = at(8,2,10);
            BoundingBox torso = BoundingBox.of(at(6,1.4,8), .3, .9, .3);
            BoundingBox outside = BoundingBox.of(at(4,2,10), .3, .9, .3);
            require(ProjectileContact.touches(start, end, .325, torso), "missed intermediate torso");
            require(!ProjectileContact.touches(start, end, .325, outside), "diagonal broad-phase corner hit");
            require(ProjectileContact.touches(at(6,2,8), end, .325, torso), "lost initial overlap");
            require(ProjectileContact.radius(.2,.5) == .2 && ProjectileContact.radius(2,.5) == .5, "visual cap");
            require(!ProjectileContact.touches(start, start, .5, BoundingBox.of(b(4,3,6))), "empty cell above");
        });
        for (String name : List.of("EarthBlast", "WaterManipulation", "IceBlast")) {
            group("visible " + name);
            once("launch along the center of the lane", () -> {
                if (name.equals("IceBlast")) {
                    bind(name);
                    put(b(7,0,8),Material.ICE);
                    put(b(7,2,18),Material.GLASS);
                    top(one,b(7,0,8));
                    sneak(one,true);
                    sneak(one,false);
                    aim(one,mid(b(7,2,18)));
                    punch(one);
                    require(active(IceBlast.class).isProgressing(), "ice not launched");
                } else {
                    Material source = name.equals("EarthBlast") ? Material.ANDESITE : Material.WATER;
                    markFromFloor(source);
                    fireFromFloor(source);
                }
                // Place both after release. Targeting assistance must not change this trajectory.
                bystander = spawn(Cow.class, at(8.65,1.6,11.5));
                bystander.setAI(false);
                onPath = spawn(Cow.class, at(7.5,1.6,14.5));
                onPath.setAI(false);
                require(bystander.getBoundingBox().getMinX()>8.15 && bystander.getBoundingBox().getMinX()<8.4,
                        "expected clear gap beside x=7 block");
                sideHealth = bystander.getHealth();
                directHealth = onPath.getHealth();
            });
            until("miss the adjacent body and strike the next one",55,() -> {
                require(bystander.getHealth()==sideHealth && !bystander.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS),
                        "hit an off-path body with " + name);
                if (onPath.getHealth()>=directHealth) return false;
                log("MEASURE contact " + name + " beside=" + bystander.getHealth() + "/" + sideHealth
                        + " direct=" + onPath.getHealth() + "/" + directHealth);
                return true;
            });
        }
    }

    private Cow bystander, onPath;
    private double sideHealth, directHealth;

    private void markFromFloor(Material source) {
        boolean water = source == Material.WATER;
        bind(water ? "WaterManipulation" : "EarthBlast");
        put(b(7,0,8),source);
        put(b(7,2,18),Material.GLASS);
        top(one,b(7,0,8));
        sneak(one,true);
        sneak(one,false);
        aim(one,mid(b(7,2,18)));
    }

    private void fireFromFloor(Material source) {
        boolean water = source == Material.WATER;
        punch(one);
        require(water ? active(WaterManipulation.class).isProgressing()
                : active(EarthBlast.class).isProgressing(), "no launch for " + source);
    }

    private void stoneCell(EarthBlast shot, Block cell, Material expected) {
        var current = TempBlock.get(cell);
        require(cell.equals(shot.getLocation().getBlock()) && cell.getType()==expected && current!=null
                && current.getAbility().orElse(null)==shot && current.isExposed() && !current.isBendableSource()
                && displays()==0, "flight cell " + cell.getType() + " at " + shot.getLocation().toVector()
                + " leased=" + (current!=null) + " displays=" + displays());
        var bounds=cell.getBoundingBox();
        require(bounds.getHeight()==1 && bounds.getWidthX()==1 && bounds.getWidthZ()==1,"partial stone");
    }

    private void restoredAir(Block cell) {
        require(cell.getType().isAir() && !TempBlock.owns(cell) && !TempBlock.hasRecoveryRecord(cell),
                "left a trail at "+cell.getLocation().toVector()+" type="+cell.getType());
    }

    private Block repairSample;
    private long repairStart;
    private boolean repairObserved;

    private void watchRepair() {
        if (repairSample == null) return;
        long age = CoreAbility.getCurrentTick() - repairStart;
        Block cell = repairSample;
        if (cell.getType().isAir() && TempBlock.owns(cell) && age <= 2401) return;
        repairSample = null;
        require(age >= 2400 && age <= 2402 && cell.getType()==Material.ANDESITE
                && !TempBlock.owns(cell) && !TempBlock.hasRecoveryRecord(cell), "natural repair age="+age+" state="+cell.getType());
        repairObserved = true;
        log("MEASURE Push natural repair ticks="+age);
    }

    private TempBlock requireGap(Block cell) {
        TempBlock gap = TempBlock.get(cell);
        long left = gap == null ? 0 : gap.getRevertTime() - System.currentTimeMillis();
        require(cell.getType().isAir() && gap!=null && gap.isExposed() && left>115000 && left<=120000
                && !Push.canSelect(one,cell),"gap "+cell.getType()+" remaining="+left);
        return gap;
    }
    private void settleGap(Block cell) {
        requireGap(cell).revertBlock();
    }
    private void physicalBlast() {
        var frames=new ArrayList<Block>();
        group("water flight reference");
        once("variant speed and whole-block timing", () -> {
            for (var pace : com.projectsevenhavens.waterbending.WaterPace.values()) {
                int expected = pace == com.projectsevenhavens.waterbending.WaterPace.ATTACK ? 16 : 17;
                var clock = new com.projectsevenhavens.waterbending.WaterPace.Cadence();
                var slower = new com.projectsevenhavens.waterbending.WaterPace.Cadence();
                var cells = new com.projectsevenhavens.waterbending.WaterPace.Cadence();
                int normal = 0, slow = 0, total = 0;
                for (int tick=1;tick<=40;tick++) {
                    if (clock.due(tick, 50, pace)) normal++;
                    if (slower.due(tick, 100, pace)) slow++;
                    require(!clock.due(tick, 50, pace), "duplicate motion");
                    total += cells.budget(3,pace);
                }
                require(normal==2*expected && slow==expected && total==6*expected && pace.scale(20)==expected,
                        "water pace "+pace+" "+normal+"/"+slow+"/"+total);
                log("MEASURE water "+pace+" frames="+normal+"/40 double interval="+slow+"/40 budget="+total);
            }
        });
        once("mark water",() -> markFromFloor(Material.WATER));
        once("release water at level glass",() -> fireFromFloor(Material.WATER));
        until("seven actual water frames in eight ticks",8,() -> {
            var water=active(WaterManipulation.class);
            Block cell=water.getLocation().getBlock();
            require(cell.getType()==Material.WATER && water.getInterval()==50,
                    "water "+cell.getType()+" interval="+water.getInterval());
            if (elapsed==4) {
                require(frames.getLast().equals(cell), "water moved on its fifth tick "+cell.getZ());
                return false;
            }
            frames.add(cell);
            if(frames.size()!=7) return false;
            log("MEASURE water frames="+frames.stream().map(c -> (c.getY()-floor)+"/"+c.getZ()).toList());
            water.remove();
            return true;
        });

        group("stone flight");
        // Allow the previous fixture to flush its final section updates before the observation window.
        waitTicks(4);
        once("start block packet trace",() -> log("STONE_START floor="+floor));
        waitTicks(4);
        once("mark andesite",() -> {
            // Trace a single projectile over 25 ticks, including two steering inputs.
            // Ready punches with the normal 10-tick cooldown are exercised by the client sequence.
            edit("Abilities.Earth.EarthBlast.Cooldown",2500L);
            markFromFloor(Material.ANDESITE);
        });
        once("extract a single unscaled block",() -> {
            fireFromFloor(Material.ANDESITE);
            var shot=active(EarthBlast.class);
            require(shot.getInterval()==200 && shot.getSpeed()==5 && displays()==0
                    && b(7,0,8).getType().isAir() && TempBlock.owns(b(7,0,8)),
                    "interval="+shot.getInterval()+" speed="+shot.getSpeed()+" displays="+displays());
        });
        until("follow the same path at five cells per second",26,() -> {
            var shot=active(EarthBlast.class);
            int frame=elapsed/4;
            Block cell=frames.get(frame);
            stoneCell(shot,cell,Material.ANDESITE);
            if(elapsed%4!=0) {
                require(TempBlock.get(cell)==layer,"rebuilt stone before next frame");
                return false;
            }
            if(frame!=0) {
                Block last=frames.get(frame-1);
                if(last.equals(cell)) require(TempBlock.get(cell)==layer,"rebuilt stationary stone");
                else restoredAir(last);
            }
            layer=TempBlock.get(cell);
            if(frame==2) {
                require(BlockSource.selectsOnPunch(one,cell) && !BlockSource.selectsOnPunch(one,b(7,0,6)),
                        "steering competes with mining");
                var tap=new PlayerInteractEvent(one,Action.LEFT_CLICK_BLOCK,null,cell,BlockFace.NORTH,EquipmentSlot.HAND);
                Bukkit.getPluginManager().callEvent(tap);
                require(BlockSource.reservedMiningClick(one,cell) && tap.useInteractedBlock()==org.bukkit.event.Event.Result.DENY,
                        "the stone could be mined while steering");
            }
            if(frame==3) {
                double stamina=Stamina.remaining(one);
                punch(one);
                require(shot.getDestination().getBlock().equals(b(7,2,18)) && stamina==Stamina.remaining(one)
                        && CoreAbility.getAbilities(one,EarthBlast.class).size()==1,"steered into own head");
            }
            if(frame!=6) return false;
            log("MEASURE stone path frames="+(frame+1)+" ticks="+(elapsed+1)+" interval="+shot.getInterval()+" final="+cell.getZ());
            previous=shot.getLocation().clone();
            aim(one,at(31.5,2.5,4.5));
            punch(one);
            return true;
        });
        waitTicks(3);
        once("steer the live block on cooldown",() -> {
            var shot=active(EarthBlast.class);
            Block head=shot.getLocation().getBlock();
            require(shot.getLocation().getX()>previous.getX()+.75 && head.getX()==8,
                    "ignored turn "+shot.getLocation().toVector());
            stoneCell(shot,head,Material.ANDESITE);
            restoredAir(previous.getBlock());
            shot.remove();
            restoredAir(head);
            settleGap(b(7,0,8));
            require(b(7,0,8).getType()==Material.ANDESITE && !TempBlock.owns(b(7,0,8))
                    && !TempBlock.hasRecoveryRecord(b(7,0,8)), "source not returned");
        });

        waitTicks(4);
        once("end block packet trace",() -> log("STONE_END"));

        group("stone outside edit");
        once("mark",() -> markFromFloor(Material.GRAVEL));
        once("launch",() -> fireFromFloor(Material.GRAVEL));
        once("observe full gravel and replace externally",() -> {
            stoneCell(active(EarthBlast.class),b(7,1,8),Material.GRAVEL);
            put(b(7,1,8),Material.GOLD_BLOCK);
        });
        once("outside replacement wins",() -> {
            settleGap(b(7,0,8));
            require(!CoreAbility.hasAbility(one,EarthBlast.class)
                && b(7,1,8).getType()==Material.GOLD_BLOCK && !TempBlock.owns(b(7,1,8))
                && !TempBlock.hasRecoveryRecord(b(7,1,8)) && b(7,0,8).getType()==Material.GRAVEL,
                "continued or erased outside edit");
        });

        group("stone denied step");
        once("mark",() -> markFromFloor(Material.STONE));
        once("launch",() -> fireFromFloor(Material.STONE));
        once("deny a future cell",() -> {
            stoneCell(active(EarthBlast.class),b(7,1,8),Material.STONE);
            protect(b(7,2,9));
        });
        until("stop before protected cell",22,() -> {
            restoredAir(b(7,2,9));
            if(CoreAbility.hasAbility(one,EarthBlast.class)) return false;
            restoredAir(b(7,1,8));
            restoredAir(b(7,2,8));
            settleGap(b(7,0,8));
            require(b(7,0,8).getType()==Material.STONE,"missing source");
            return true;
        });

        group("stone denied contact");
        once("launch toward open air", () -> {
            markFromFloor(Material.ANDESITE);
            fireFromFloor(Material.ANDESITE);
        });
        until("put a cow inside a web ahead of the stone", 24, () -> {
            var shot = active(EarthBlast.class);
            if (shot.getLocation().getBlockZ() < 10) return false;
            stoneCell(shot, b(7,2,10), Material.ANDESITE);
            Block denied = b(7,2,11);
            put(denied, Material.COBWEB);
            onPath = spawn(Cow.class, at(7.5,1.6,11.5));
            onPath.setAI(false);
            directHealth = onPath.getHealth();
            require(denied.isPassable() && onPath.getBoundingBox().overlaps(BoundingBox.of(denied))
                    && !onPath.getBoundingBox().overlaps(BoundingBox.of(b(7,2,10))), "invalid web fixture");
            return true;
        });
        until("stone stops at web without hitting its occupant", 8, () -> {
            require(onPath.isValid() && onPath.getHealth() == directHealth && b(7,2,11).getType() == Material.COBWEB,
                    "hit an occupant or replaced a web the stone cannot enter");
            if (CoreAbility.hasAbility(one, EarthBlast.class)) return false;
            restoredAir(b(7,2,10));
            return true;
        });

        group("stone protects occupants");
        once("mark",() -> markFromFloor(Material.STONE));
        once("launch",() -> fireFromFloor(Material.STONE));
        once("move a bystander into the lane",() -> {
            two.setGameMode(GameMode.CREATIVE);
            face(two,at(7.5,1,10.5),one.getEyeLocation());
        });
        until("no stone placed in a bystander",32,() -> {
            restoredAir(b(7,2,10));
            require(two.getHealth()==20, "hit protected bystander");
            if(CoreAbility.hasAbility(one,EarthBlast.class)) return false;
            restoredAir(b(7,2,9));
            settleGap(b(7,0,8));
            require(b(7,0,8).getType()==Material.STONE, "lost source near bystander");
            return true;
        });

        group("stone slab");
        once("mark lower slab",() -> {
            bind("EarthBlast");
            bottomSlab(b(7,0,8));
            aim(one,at(7.5,.4,8.5));
            require(b(7,0,7).equals(BlockSource.aimed(one,10)), "nearer floor must occlude a recessed slab");
            put(b(7,0,8),Material.STONE);
            bottomSlab(b(7,1,8));
            aim(one,at(7.5,1.48,8.5));
            require(b(7,1,8).equals(BlockSource.aimed(one,10)), "slab top not visible");
            sneak(one,true);
            sneak(one,false);
            var shot=active(EarthBlast.class);
            require(shot.getSourceBlock().equals(b(7,1,8)) && shot.getSourcetype()==Material.STONE_SLAB,"slab not marked");
            face(one,at(7.5,1,4.5),null);
        });
        once("lift slab",() -> punch(one));
        once("full flight cell and exact half slab restored",() -> {
            var shot=active(EarthBlast.class);
            stoneCell(shot,b(7,2,8),Material.STONE_SLAB);
            shot.remove();
            restoredAir(b(7,2,8));
            settleGap(b(7,1,8));
            require(b(7,1,8).getBlockData() instanceof org.bukkit.block.data.type.Slab slab
                    && slab.getType()==org.bukkit.block.data.type.Slab.Type.BOTTOM,"source slab changed");
        });

        group("stone narrow lift");
        once("mark between glass walls",() -> {
            for(int y=1;y<=3;y++) for(int z=8;z<=12;z++) {
                put(b(6,y,z),Material.GLASS);
                put(b(8,y,z),Material.GLASS);
            }
            markFromFloor(Material.ANDESITE);
        });
        once("launch through a one-block opening",() -> fireFromFloor(Material.ANDESITE));
        until("clear adjacent walls with no terrain changes",34,() -> {
            var shot=active(EarthBlast.class);
            stoneCell(shot,shot.getLocation().getBlock(),Material.ANDESITE);
            if(shot.getLocation().getBlockZ()<12) return false;
            shot.remove();
            for(int y=1;y<=3;y++) for(int z=8;z<=12;z++)
                require(b(6,y,z).getType()==Material.GLASS && b(8,y,z).getType()==Material.GLASS,"wall changed");
            return true;
        });

        group("stone invalid speed");
        once("zero speed never borrows a stone",() -> {
            edit("Abilities.Earth.EarthBlast.Speed",0);
            markFromFloor(Material.STONE);
            punch(one);
            require(!CoreAbility.hasAbility(one,EarthBlast.class) && before==Stamina.remaining(one)
                    && b(7,0,8).getType()==Material.STONE && !TempBlock.owns(b(7,0,8))
                    && !bp(one).isOnCooldown("EarthBlast"), "invalid speed took a stone or payment");
        });

        group("stone speed setting");
        once("slower water speed",() -> {
            edit("Abilities.Earth.EarthBlast.MatchWaterSpeed",true);
            edit("Abilities.Water.WaterManipulation.Speed",10);
            markFromFloor(Material.STONE);
        });
        once("launch slower stone",() -> fireFromFloor(Material.STONE));
        until("custom shared cadence",9,() -> {
            var shot=active(EarthBlast.class);
            require(shot.getSpeed()==10 && shot.getInterval()==100, "ignored water speed");
            stoneCell(shot,b(7,elapsed<2 ? 1 : 2,elapsed<7 ? 8 : 9),Material.STONE);
            if(elapsed!=7) return false;
            shot.remove();
            return true;
        });

        group("stone passage");
        once("mark before a passable build",() -> {
            put(b(7,1,8),Material.TORCH);
            bind("EarthBlast");
            // Aim at the exposed corner beside the torch.
            aim(one,at(7.85,.99,8.12));
            sneak(one,true);
            sneak(one,false);
            require(!active(EarthBlast.class).isProgressing(),"could not mark the floor");
            face(one,at(7.5,1,4.5),null);
        });
        once("no charge or replacement through a torch",() -> {
            punch(one);
            require(!CoreAbility.hasAbility(one,EarthBlast.class) && before==Stamina.remaining(one)
                    && b(7,1,8).getType()==Material.TORCH && b(7,0,8).getType()==Material.STONE
                    && !bp(one).isOnCooldown("EarthBlast"), "torch replaced or paid into an obstructed lift");
        });

        group("stone interception");
        once("mark",() -> markFromFloor(Material.ANDESITE));
        once("launch",() -> fireFromFloor(Material.ANDESITE));
        until("take visible passing block",32,() -> {
            var shot=active(EarthBlast.class);
            if(shot.getLocation().getBlockZ()<10) return false;
            Block current=shot.getLocation().getBlock();
            stoneCell(shot,current,Material.ANDESITE);
            bind(two,"EarthBlast",1);
            face(two,at(7.5,1,15.5),mid(current));
            sneak(two,true);
            sneak(two,false);
            var taken=active(two,EarthBlast.class);
            settleGap(b(7,0,8));
            require(taken.isProgressing() && shot.isRemoved() && b(7,0,8).getType()==Material.ANDESITE
                    && !TempBlock.owns(b(7,0,8)) && bp(two).isOnCooldown("EarthBlast"),"failed transfer");
            stoneCell(taken,current,Material.ANDESITE);
            previous=mid(current);
            return true;
        });
        until("intercepted stone moves on its next frame",5,() -> active(two,EarthBlast.class).getLocation().getZ()<previous.getZ()-.8);
        once("return toward original owner without self-collision",() -> {
            var taken=active(two,EarthBlast.class);
            require(taken.getLocation().getZ()<previous.getZ()-.8, "wrong return path");
            restoredAir(previous.getBlock());
            Block current=taken.getLocation().getBlock();
            stoneCell(taken,current,Material.ANDESITE);
            taken.remove();
            restoredAir(current);
        });
    }

    private void bottomSlab(Block block) {
        put(block,Material.STONE_SLAB);
        var slab=(org.bukkit.block.data.type.Slab)block.getBlockData();
        slab.setType(org.bukkit.block.data.type.Slab.Type.BOTTOM);
        block.setBlockData(slab,false);
    }

    private void mountSurf() {
        one.setSprinting(true);
        try { punch(one); } finally { one.setSprinting(false); }
    }

    private void climb() {
        group("surf ledge");
        once("approach a stone ledge capped with slabs", () -> {
            for (int z=5;z<=8;z++) {
                put(b(7,1,z),Material.STONE);
                bottomSlab(b(7,2,z));
            }
            bind("EarthSurf");
            mountSurf();
            surf=active(EarthSurf.class);
        });
        // The protocol client does not integrate velocity. Apply the actual cast impulses to
        // the synthetic rider so the test cannot jump straight to the top of a ledge.
        until("climb one and a half before advancing",12,() -> {
            var feet=one.getLocation();
            require(!surf.isRemoved() && motion!=null && displays()==6,
                    "lost ride at height "+(feet.getY()-floor)+" impulse="+motion);
            require(motion.getY()<=.61 && motion.getY()>=-.05, "abrupt rise "+motion);
            if (feet.getY()<floor+2.499)
                require(motion.getY()>.001 && Math.abs(motion.getZ())<.01,"drove into riser "+motion);
            var next=feet.add(motion);
            require(next.getY()<=floor+2.55, "rise exceeded the slab "+next.getY());
            face(one,next,null);
            motion=null;
            return next.getZ()>5.12;
        });
        waitTicks(2);
        once("ride the slab at its collision height", () -> {
            require(!surf.isRemoved() && motion!=null && Math.abs(motion.getY())<.03 && motion.getZ()>.4
                    && b(7,2,5).getType()==Material.STONE_SLAB, "snag above slab "+motion);
            sneak(one,true);
            sneak(one,false);
            require(displays()==0, "orphan crest");
        });
        group("surf slab start");
        once("mount directly on an earth slab", () -> {
            bottomSlab(b(7,1,4));
            for(int z=5;z<8;z++) {
                put(b(7,1,z),Material.STONE);
                put(b(7,2,z),Material.STONE);
            }
            face(one,at(7.5,1.5,4.5),null);
            bind("EarthSurf");
            mountSurf();
            surf=active(EarthSurf.class);
        });
        until("climb from a slab to a full ledge",4,() -> !surf.isRemoved() && motion!=null && motion.getY()>.3);
        for (String obstacle : List.of("two blocks", "glass", "forbidden cap", "ceiling", "waterlogged slab")) {
            group("surf stop "+obstacle);
            once("set up the blocked ledge", () -> {
                put(b(7,1,5),obstacle.equals("glass") ? Material.GLASS : Material.STONE);
                bottomSlab(b(7,2,5));
                switch(obstacle) {
                    case "two blocks" -> put(b(7,2,5),Material.STONE);
                    case "forbidden cap" -> protect(b(7,2,5));
                    case "ceiling" -> put(b(7,3,4),Material.STONE);
                    case "waterlogged slab" -> {
                        var slab=(org.bukkit.block.data.Waterlogged)b(7,2,5).getBlockData();
                        slab.setWaterlogged(true);
                        b(7,2,5).setBlockData(slab,false);
                    }
                }
                bind("EarthSurf");
                mountSurf();
                surf=active(EarthSurf.class);
            });
            until("refuse an unsafe rise without pushing the rider",4,() -> {
                require(motion==null,"impulse "+motion);
                return surf.isRemoved() && displays()==0;
            });
        }
    }

    private Map<Block,TempBlock> ringCells() {
        var owned=new HashMap<Block,TempBlock>();
        for (int x=3;x<=12;x++) for (int z=1;z<=10;z++) for (int y=1;y<=3;y++) {
            Block cell=b(x,y,z);
            var layer=TempBlock.get(cell);
            if (layer==null || layer.getAbility().orElse(null)!=ring) continue;
            require(layer.isExposed() && !layer.isBendableSource() && cell.getType()==Material.WATER
                    && layer.surface()==ElementalPart.LIQUID_GUARD, "invalid reserve "+cell.getType());
            var box=org.bukkit.util.BoundingBox.of(cell);
            require(!one.getBoundingBox().overlaps(box) && !two.getBoundingBox().overlaps(box),"water in a player");
            owned.put(cell,layer);
        }
        return owned;
    }

    private void stableRing() {
        var initial=new HashMap<Block,TempBlock>();
        group("steady ring");
        waitTicks(4);
        once("start water packet trace",() -> log("RING_STILL_START"));
        waitTicks(4);
        // The last advancing head should still be outside the four guard cells.
        // This trace checks the steady reserve, not the change from head to guard depth.
        formRing(b(9,0,11));
        once("four lasting cells", () -> {
            initial.putAll(ringCells());
            require(initial.keySet().equals(Set.of(b(7,2,6),b(7,2,2),b(9,2,4),b(5,2,4))), "incorrect ring padding");
        });
        until("no blinking for two revolutions",96,() -> {
            var now=ringCells();
            require(now.size()==4 && now.equals(initial), "changed liquid at tick "+elapsed+" cells="+now.size());
            return elapsed==92;
        });
        until("turn and shuffle across a cell boundary",16,() -> {
            require(initial.equals(ringCells()),"guard flickered near a boundary at "+elapsed);
            var view=at(elapsed==11 ? 7.5 : elapsed%2==0 ? 7.67 : 7.69,1,4.5);
            view.setYaw(30*elapsed);
            face(one,view,null);
            return elapsed==11;
        });
        once("end water packet trace",() -> log("RING_STILL_END"));
        waitTicks(4);
        once("move a bystander into the front position", () -> {
            require(initial.containsKey(b(7,2,6)), "front cell missing");
            face(two,at(7.5,1,6.5),null);
        });
        waitTicks(2);
        once("reserve stays visible beside a bystander", () -> {
            require(ringCells().size()==4 && b(7,2,6).getType().isAir(), "lost or submerged a bystander");
            face(two,at(12.5,1,13.5),null);
            put(b(7,2,6),Material.GLASS);
        });
        waitTicks(2);
        once("solid obstacle remains intact", () -> {
            require(b(7,2,6).getType()==Material.GLASS,"overwrote a wall");
            require(ringCells().size()==4,"lost water beside a wall: "+ringCells().size());
            ring.dismiss();
            require(ringCells().isEmpty(),"ring lingered after release");
        });
        group("moving ring");
        once("start near a block corner", () -> face(one,at(7.05,1,4.05),null));
        formRing();
        until("keep four cells while crossing corners",44,() -> {
            var now=ringCells();
            require(now.size()==4 && ring.remaining()==4,"missing water at tick "+elapsed+" count="+now.size());
            if (elapsed==39) return true;
            double offset=elapsed*.05;
            face(one,at(7.05+offset,1,4.05+offset),null);
            return false;
        });
        once("cleanup after walking", () -> {
            ring.remove();
            require(ringCells().isEmpty(), "walking left water");
        });
    }

    // Only count live, luminous lightning strokes over the far half of the pool.
    // The main beam ends at z=7. Unused pooled displays have a zero transform.
    private int waterArcs() {
        int count=0;
        for (var entity : world.getNearbyEntities(at(7.5,1.5,11),.8,.7,1.75)) {
            if (!(entity instanceof BlockDisplay stroke) || stroke.getBlock().getMaterial()!=Material.LIGHT_BLUE_CONCRETE_POWDER
                    || stroke.getTransformation().getScale().z()<.01) continue;
            require(stroke.getBrightness()!=null && stroke.getBrightness().getSkyLight()==15
                    && stroke.getBrightness().getBlockLight()==15 && !stroke.isPersistent(),"unlit or persistent arc");
            count++;
        }
        return count;
    }

    private int chargeArcs(Location focus) {
        int count=0;
        for (var entity : world.getNearbyEntities(focus,.8,.8,.8)) {
            if (entity instanceof BlockDisplay stroke && stroke.isValid()
                    && stroke.getBlock().getMaterial()==Material.LIGHT_BLUE_CONCRETE_POWDER
                    && stroke.getTransformation().getScale().z()>.01 && !stroke.isPersistent()
                    && stroke.getBrightness()!=null && stroke.getBrightness().getSkyLight()==15
                    && stroke.getBrightness().getBlockLight()==15) count++;
        }
        return count;
    }

    private void channelWater() {
        group("stream water visuals");
        once("aim into the near end", () -> {
            for(int z=7;z<=12;z++) {
                put(b(6,1,z),Material.GLASS);
                put(b(8,1,z),Material.GLASS);
                put(b(7,1,z),Material.WATER);
            }
            put(b(7,1,6),Material.GLASS);
            put(b(7,1,13),Material.GLASS);
            bind("LightningStream");
            sneak(one,true);
            var view=one.getLocation();
            view.setPitch(6);
            face(one,view,null);
            stream=active(LightningStream.class);
        });
        activateBeam();
        until("first pulse travels to the pool",4,() -> {
            require(stream.pulses()<=1 && waterArcs()==0,"instant branch or extra pulse");
            return stream.pulses()==1 && stream.getLocation().getBlock().equals(b(7,1,7));
        });
        // Conduction starts at depth zero on contact and spreads 2.5 cells per tick.
        until("first pulse reaches the far water",4,() -> {
            require(stream.pulses()==1,"missed first pulse");
            return waterArcs()>=4;
        });
        once("same luminous branches as Lightning", () -> {
            var chest = one.getLocation().add(0, Math.min(1, one.getHeight() * .6), 0);
            long roots = world.getEntitiesByClass(BlockDisplay.class).stream()
                    .filter(d -> d.isValid() && d.getBlock().getMaterial() == Material.LIGHT_BLUE_CONCRETE_POWDER
                            && d.getTransformation().getScale().z() > .01)
                    .map(d -> d.getLocation().add(d.getLocation().getDirection()
                            .multiply(d.getTransformation().getTranslation().z())))
                    .filter(p -> one.getBoundingBox().contains(p.toVector()) && p.distance(chest) < .07).count();
            require(roots >= 2, "lightning strands detached from caster, roots=" + roots);
            int arcs=waterArcs();
            log("MEASURE water arc strokes="+arcs+" contact="+stream.getLocation().getBlockZ());
            require(arcs>=4 && stream.getLocation().getBlockZ()==7,"water strokes="+arcs);
        });
        waitTicks(2);
        once("stay visible between pulses", () -> {
            require(stream.pulses()==1 && waterArcs()>=4,"flashed or extra pulse");
            put(b(7,1,9),Material.GLASS);
        });
        until("a dry break hides downstream branches",3,() -> waterArcs()==0 && stream.pulses()==1);
        once("reconnect pool", () -> put(b(7,1,9),Material.WATER));
        until("water recovers",12,() -> stream.pulses()==2 && waterArcs()>=4);
        once("protect an intermediate cell", () -> protect(b(7,1,9)));
        until("never draw across denied water",3,() -> waterArcs()==0);
        once("disable the water interaction", () -> {
            protect(null);
            rule(Reaction.ELECTRICITY_CONDUCTS_WATER,false);
        });
        until("disabled pulse",12,() -> stream.pulses()==3);
        once("no branch when disabled", () -> {
            require(waterArcs()==0,"rule ignored");
            sneak(one,false);
        });
        until("remove every stroke on release",4,() -> stream.isRemoved() && displays()==0);
    }

    private Arrow head;
    private RopeArrow rope;
    private boolean vetoArrow, changeArrow;
    private ItemStack special;
    private Block caught;
    private List<BlockDisplay> attachedLine;

    @EventHandler(priority = EventPriority.HIGHEST)
    public void launch(org.bukkit.event.entity.ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Arrow a && a.getShooter() == one && a.getScoreboardTags().contains("psh_rope_head")) {
            if (vetoArrow) event.setCancelled(true);
            if (changeArrow) one.getInventory().setItemInOffHand(new ItemStack(Material.APPLE));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void observeRopeAnchor(org.bukkit.event.entity.ProjectileHitEvent event) {
        // Spigot may report the adjacent air cell via getAttachedBlock() after the head backs out slightly.
        if (event.getEntity() == head && event.getHitBlock() != null) caught = event.getHitBlock();
    }

    private List<BlockDisplay> parts(String tag) {
        return world.getEntitiesByClass(BlockDisplay.class).stream().filter(e -> e.isValid()
                && e.getScoreboardTags().contains(tag)).toList();
    }

    private void checkDebris(int limit, boolean excavated, Material... expected) {
        var pieces = parts("psh.debris");
        var materials = List.of(expected);
        require(!pieces.isEmpty() && pieces.size() <= limit && pieces.size() == displays(),
                "unexpected impact fragments=" + pieces.size() + " displays=" + displays());
        for (var piece : pieces) {
            var size = piece.getTransformation().getScale();
            var material = piece.getBlock().getMaterial();
            require(materials.contains(material) && !piece.isPersistent() && !piece.hasGravity() && piece.isInvulnerable()
                    && (excavated ? piece.getBrightness() == null
                            : piece.getBrightness() != null && piece.getBrightness().getBlockLight() == 13),
                    "invalid fragment material or flags " + material);
            if (excavated) {
                require(piece.getLocation().getBlock().getType().isAir()
                        && Math.min(size.x(), Math.min(size.y(), size.z())) >= .7
                        && Math.max(size.x(), Math.max(size.y(), size.z())) <= .95,
                        "fragment did not match the removed stone " + material + " size=" + size);
            } else {
                require(Math.min(size.x(), Math.min(size.y(), size.z())) > 0
                        && Math.max(size.x(), Math.max(size.y(), size.z())) <= .17,
                        "expected only tiny chips " + material + " size=" + size);
            }
        }
    }

    // Impacts may outlive their cast. Keep the unfiltered orphan check at every group boundary.
    private void waitForDebris() {
        until("impact fragments expire", 14, () -> {
            var pieces = parts("psh.debris");
            if (pieces.isEmpty()) return true;
            require(elapsed < 13, "fragments after 14 ticks=" + pieces.size()
                    + " first=" + pieces.getFirst().getBlock() + " at " + pieces.getFirst().getLocation().toVector());
            return false;
        });
    }

    private void equipRope() {
        bp(one).getElements().add(Element.CHI);
        bind("RopeArrow");
        one.getInventory().setItem(12, new ItemStack(Material.ARROW, 3));
    }

    private void captureArrow() {
        rope = active(RopeArrow.class);
        var list = world.getEntitiesByClass(Arrow.class).stream().filter(a -> a.isValid()
                && a.getShooter() == one && a.getScoreboardTags().contains("psh_rope_head")).toList();
        require(list.size() == 1, "expected one native head, got " + list.size());
        caught = null;
        head = remember(list.getFirst());
        require(head.getDamage() == 0 && head.hasGravity() && !head.isPersistent()
                && head.getPickupStatus() == AbstractArrow.PickupStatus.DISALLOWED && !PhysicalObjects.missile(head)
                && !bp(one).isOnCooldown("RopeArrow"), "head ownership or premature cooldown");
    }

    private void checkReleased(ItemStack expected) {
        require(rope.isRemoved() && parts("psh_rope_arrow").isEmpty(), "rope still attached");
        require(head.isValid() && head.isPersistent() && head.getShooter() == null && head.getDamage() == 0
                && head.getPickupStatus() == AbstractArrow.PickupStatus.ALLOWED && expected.equals(head.getItem()),
                "pickup mismatch " + head.getItem() + " expected " + expected);
        require(bp(one).isOnCooldown("RopeArrow") && rope.getCooldown() == 1000, "missing exit recovery");
    }

    private void ropeArrows() {
        group("rope cost");
        once("Chi only, empty inventory and rejected launch", () -> {
            var move = CoreAbility.getAbility("RopeArrow");
            require(move != null && !bp(one).canBind(move), "missing Chi gate");
            equipRope();
            var items = one.getInventory();
            items.clear();
            punch(one);
            require(!CoreAbility.hasAbility(one,RopeArrow.class) && before == Stamina.remaining(one), "free arrow");
            items.setItemInOffHand(new ItemStack(Material.ARROW, 3));
            veto="RopeArrow";
            punch(one);
            veto=null;
            require(items.getItemInOffHand().getAmount()==3 && before == Stamina.remaining(one), "start veto spent ammo");
            vetoArrow=true;
            try { punch(one); } finally { vetoArrow=false; }
            require(items.getItemInOffHand().getAmount()==3 && before == Stamina.remaining(one)
                    && !CoreAbility.hasAbility(one,RopeArrow.class), "projectile veto spent ammo or stamina");
            changeArrow=true;
            try { punch(one); } finally { changeArrow=false; }
            require(items.getItemInOffHand().getType()==Material.APPLE && before == Stamina.remaining(one)
                    && !bp(one).isOnCooldown("RopeArrow") && !CoreAbility.hasAbility(one,RopeArrow.class),
                    "launch callback inventory overwrite");
            require(world.getEntitiesByClass(Arrow.class).stream().noneMatch(a -> a.isValid()
                    && a.getScoreboardTags().contains("psh_rope_head")), "unpaid head left behind");
        });

        group("rope airborne");
        once("single offhand arrow, no bow", () -> {
            equipRope();
            one.getInventory().setItem(0, new ItemStack(Material.SPECTRAL_ARROW, 2));
            special = new ItemStack(Material.TIPPED_ARROW, 2);
            var meta = (org.bukkit.inventory.meta.PotionMeta)special.getItemMeta();
            meta.setBasePotionType(org.bukkit.potion.PotionType.POISON);
            meta.setDisplayName("Meadow");
            special.setItemMeta(meta);
            one.getInventory().setItemInOffHand(special.clone());
            aim(one, at(7.5, 7, 13));
            punch(one);
            captureArrow();
            special.setAmount(1);
            require(special.equals(one.getInventory().getItemInOffHand()) && one.getInventory().getItem(0).getAmount()==2
                    && one.getInventory().getItem(12).getAmount()==3, "offhand priority");
            require(Math.abs(before-Stamina.remaining(one)-20)<.00001
                    && Math.abs(head.getVelocity().length()-1.2)<.01, "initial payment or launch speed");
        });
        until("moving, sagging native line", 9, () -> head.getLocation().getZ()>8 && parts("psh_rope_arrow").size() >= 3);
        once("uniform brown cord and upkeep", () -> {
            var pieces = parts("psh_rope_arrow");
            // TetherDisplay uses stripped bamboo. Brown wool is only the fallback particle.
            require(pieces.size()>=3 && pieces.size()<=24, "rope links " + pieces.size());
            for (var piece : pieces) {
                var scale = piece.getTransformation().getScale();
                require(!piece.isPersistent() && piece.getBlock().getMaterial()==Material.STRIPPED_BAMBOO_BLOCK
                        && Math.abs(scale.x-.055)<.0001 && Math.abs(scale.y-.055)<.0001,
                        "rope appearance " + piece.getBlock() + " scale=" + scale + " persistent=" + piece.isPersistent());
            }
            double debit=before-Stamina.remaining(one);
            require(debit>20 && Math.abs(debit-20-.25*rope.getRunningTicks())<.251,"upkeep " + debit);
            log("MEASURE RopeArrow links=" + pieces.size() + " debit="+debit+" age="+rope.getRunningTicks());
            sneak(one,true);
        });
        until("reel during flight", 4, () -> !head.isInBlock() && motion!=null && motion.getY()>0
                && motion.getZ()>.2 && Math.abs(motion.length()-.65)<.001);
        once("pause", () -> { sneak(one,false); motion=null; });
        waitTicks(2);
        once("second punch detaches and recovery gates another shot", () -> {
            require(!rope.isRemoved() && motion==null, "pause lost line or kept pulling");
            punch(one);
            checkReleased(special);
            double balance=Stamina.remaining(one);
            punch(one);
            require(!CoreAbility.hasAbility(one,RopeArrow.class) && balance==Stamina.remaining(one)
                    && special.equals(one.getInventory().getItemInOffHand()), "paid twice");
        });

        group("rope entity");
        once("aim at live target with selected spectral arrow", () -> {
            equipRope();
            one.getInventory().setItem(0,new ItemStack(Material.SPECTRAL_ARROW));
            face(two, at(7.5,1,8.5), null);
            aim(one,two.getLocation().add(0,1.15,0));
            punch(one);
            captureArrow();
            require(one.getInventory().getItemInMainHand().getType().isAir()
                    && one.getInventory().getItem(12).getAmount()==3,"selected slot priority");
        });
        until("entity releases instead of hooking", 12, () -> rope.isRemoved());
        once("zero damage, no glow and no pull", () -> {
            checkReleased(new ItemStack(Material.SPECTRAL_ARROW));
            require(two.getHealth()==20 && !two.hasPotionEffect(org.bukkit.potion.PotionEffectType.GLOWING)
                    && two.getLocation().distanceSquared(at(7.5,1,8.5))<.01,"damaging contact");
        });

        group("rope range");
        once("long arc without sneak", () -> {
            equipRope();
            aim(one,at(7.5,9,14));
            punch(one);
            captureArrow();
        });
        until("flight continues beyond twenty blocks", 37, () -> !rope.isRemoved()
                && head.getLocation().distance(one.getEyeLocation())>20.2);
        once("outside pull reach", () -> {
            require(parts("psh_rope_arrow").size()<=24,"oversized cord");
            sneak(one,true);
        });
        until("range checked only on sneak", 4, () -> rope.isRemoved());
        once("no distant impulse", () -> { require(motion==null,"pulled outside range"); checkReleased(new ItemStack(Material.ARROW)); });

        group("rope anchor");
        once("throw to stone", () -> {
            equipRope();
            for(int y=1;y<=6;y++) put(b(7,y,12),Material.STONE);
            aim(one,mid(b(7,4,12)));
            punch(one);
            captureArrow();
        });
        until("native anchor", 14, () -> head.isInBlock() && !rope.isRemoved());
        waitTicks(2);
        once("block path", () -> {
            attachedLine = parts("psh_rope_arrow");
            var body=one.getLocation().add(0,1,0);
            var shot=head.getLocation();
            require(attachedLine.stream().anyMatch(link -> {
                var point=link.getLocation();
                double t=(point.getZ()-body.getZ())/(shot.getZ()-body.getZ());
                return t>.25 && t<.75 && point.getY()<body.getY()+(shot.getY()-body.getY())*t-.28;
            }),"no slack between body and wall");
            require(caught!=null && caught.getX()==7 && caught.getZ()==12 && caught.getType()==Material.STONE,
                    "expected impact on the stone wall, got " + caught);
            put(b(7,1,5),Material.STONE);
            put(b(7,2,5),Material.STONE);
            sneak(one,true);
        });
        waitTicks(2);
        once("solid obstacle pauses without cutting", () -> {
            require(!rope.isRemoved() && (motion==null || motion.lengthSquared()<.0001), "wall bypass");
            require(attachedLine.size()>=6 && attachedLine.stream().allMatch(Entity::isValid),
                    "stationary rope rebuilt instead of reusing links");
            put(b(7,1,5),Material.AIR);
            put(b(7,2,5),Material.AIR);
        });
        until("clear path resumes",5,() -> motion!=null && motion.getZ()>.2);
        once("change anchor material", () -> put(caught,Material.ANDESITE));
        until("changed anchor detaches", 4, () -> rope.isRemoved() && parts("psh_rope_arrow").isEmpty());

        group("rope rebind");
        once("throw then replace a different slot", () -> {
            equipRope();
            punch(one);
            captureArrow();
            bp(one).applySavedBinds(Map.of(1,"RopeArrow",2,"AirBlast"));
            require(!rope.isRemoved(),"unrelated edit broke the rope");
        });
        until("line visible", 5, () -> parts("psh_rope_arrow").size()>=2);
        once("clear original bind", () -> {
            bp(one).applySavedBinds(Map.of(2,"AirBlast"));
            checkReleased(new ItemStack(Material.ARROW));
        });

        group("rope expiry");
        once("owner duration and creative payment", () -> {
            equipRope();
            one.setGameMode(GameMode.CREATIVE);
            edit("Abilities.Chi.RopeArrow.Duration",1000);
            for (int y=1;y<=6;y++) put(b(7,y,12),Material.STONE);
            aim(one,mid(b(7,4,12)));
            punch(one);
            captureArrow();
            require(one.getInventory().getItem(12).getAmount()==2,"creative arrow not charged");
        });
        until("one second life", 25, () -> rope.isRemoved());
        once("finite life keeps pickup", () -> {
            require(rope.getRunningTicks()>=20,"ended early");
            checkReleased(new ItemStack(Material.ARROW));
        });

        group("rope protection");
        once("protected cell on the flight path", () -> {
            equipRope();
            protect(b(7,2,7));
            punch(one);
            captureArrow();
        });
        until("cut at region boundary", 7, () -> rope.isRemoved() && displays()==0);
        once("protected end releases paid arrow", () -> checkReleased(new ItemStack(Material.ARROW)));
    }

    private void nativeRope() {
        group("client rope");
        once("arrow and wall", () -> {
            bp(one).getElements().add(Element.CHI);
            one.getInventory().setItem(12, new ItemStack(Material.ARROW, 2));
            for(int y=1;y<=6;y++) put(b(7,y,12),Material.STONE);
            aim(one,mid(b(7,4,12)));
        });
        commandBind("RopeArrow",1);
        key("HELP RopeArrow", () -> true);
        select(1);
        key("PUNCH", () -> CoreAbility.hasAbility(one,RopeArrow.class));
        once("native launch", this::captureArrow);
        until("anchor ready", 15, () -> head.isInBlock() && parts("psh_rope_arrow").size()>=6);
        key("SNEAK", () -> one.isSneaking() && motion!=null && motion.getZ()>.25);
        key("RELEASE", () -> !one.isSneaking() && !rope.isRemoved());
        select(2);
        once("slot change returns a pickup", () -> {
            checkReleased(new ItemStack(Material.ARROW));
            require(one.getInventory().getItem(12).getAmount()==1,"direct grant before pickup");
            Location pos=head.getLocation();
            face(one,at(7.5,pos.getY()-floor-1,11.6),null);
        });
        until("vanilla pickup of exactly one paid arrow", 25, () -> !head.isValid()
                && one.getInventory().getItem(12).getAmount()==2);
    }

    private void controls() {
        group("settings");
        once("12 independent bindings and instructions", () -> {
            bp(one).getElements().add(Element.CHI);
            for (String name : NAMES) {
                var a = CoreAbility.getAbility(name);
                require(a != null && a.isEnabled() && !a.isHiddenAbility() && bp(one).canBind(a), "registry " + name);
                require(a.getDescription().length() > 25 && a.getInstructions().length() > 15, "missing card " + name);
                require(ConfigManager.staminaConfig.get().getDouble("Abilities." + name + ".Activation") > 0, "activation " + name);
            }
            for (Reaction r : Reaction.values()) {
                require(ConfigManager.getConfig().isBoolean(r.path()) && r.enabled(), "missing default " + r);
                rule(r, false);
                for (Reaction other : Reaction.values()) require(other.enabled() == (other != r), "coupled switches");
                rule(r, true);
            }
            require(ElementalPart.LIQUID_GUARD.reactionTo(ElementalPart.of(ElementalPart.Matter.SAND,
                    ElementalPart.State.LAUNCHED)) == Reaction.WATER_INTERCEPTION, "foreign component");
            require(ElementalPart.FRACTURE.reactionTo(ElementalPart.of(ElementalPart.Matter.METAL,
                    ElementalPart.State.LAUNCHED)) == Reaction.EARTH_FRACTURE, "material resolution");
            require(ElementalPart.FRACTURE.reactionTo(ElementalPart.earth(Material.STONE, ElementalPart.State.HELD)) == null,
                    "held material must remain private");
            require(ElementalPart.ABSORB.reactionTo(ElementalPart.ELECTRIC) == null, "lightning is not flame");
            require(ElementalPart.ABSORB.reactionTo(ElementalPart.LAVA) == null, "lava is not flame");
        });
        once("subelement denials and event cancellation", () -> {
            for (Element.SubElement sub : List.of(Element.ICE,Element.PLANT,Element.LIGHTNING)) {
                bp(one).getSubElements().remove(sub);
                String ability = sub == Element.ICE ? "IceBridge" : sub == Element.PLANT ? "PlantControl" : "LightningStream";
                require(!bp(one).canBind(CoreAbility.getAbility(ability)), "subelement bypass " + ability);
                bp(one).getSubElements().add(sub);
            }
            bind("Pull");
            top(one, b(7,0,8));
            veto = "Pull";
            punch(one);
            require(!CoreAbility.hasAbility(one, Pull.class) && before == Stamina.remaining(one)
                    && displays() == 0 && b(7,0,8).getType() == Material.STONE, "cancelled draw");
            veto = null;
            protect(b(7,0,8));
            punch(one);
            require(!CoreAbility.hasAbility(one, Pull.class) && before == Stamina.remaining(one), "protected draw");
        });
    }

    /** Regression cases from manual play. Aim just off the normal to a single layer of stone. */
    private void sourceExits() {
        for (boolean pullMode : List.of(true, false)) {
            group(pullMode ? "pull oblique" : "push oblique");
            once("punch the middle of a thin wall", () -> {
                for (int x=4;x<=11;x++) for (int y=1;y<=4;y++) put(b(x,y,8),Material.STONE);
                face(one,at(5.4,1,4.5),mid(b(7,2,8)));
                bind(pullMode ? "Pull" : "Push");
                require(b(7,2,8).equals(BlockSource.aimed(one,6)), "incorrect wall aim");
                punch(one);
                if (pullMode) {
                    pull=active(Pull.class);
                    require(pull.getLocations().size()==3, "missing at acquisition " + pull.getSourceBlocks());
                }
                else push=active(Push.class);
            });
            until("clear the neighboring stones",10,() -> {
                if (pullMode) {
                    require(!pull.isRemoved(),"side block canceled retrieval");
                    require(pull.getLocations().size()==3,"lost during approach tick " + elapsed + " " + pull.getLocations());
                    return pull.isReady();
                }
                require(!push.isRemoved(),"volley clipped its own wall");
                return push.getLocations().stream().allMatch(at -> at.getZ()>9.5);
            });
            once("side blocks intact and holes restored", () -> {
                if (pullMode) {
                    require(pull.getLocations().size()==3,"missing held stone");
                    pull.remove();
                } else {
                    require(push.getLocations().size()==3 && push.getDirection().getX()>.4,"lost original aim");
                var sources = List.copyOf(push.getSourceBlocks());
                    push.remove();
                sources.forEach(this::settleGap);
                }
                for (int x=4;x<=11;x++) for (int y=1;y<=4;y++)
                    require(b(x,y,8).getType()==Material.STONE && !TempBlock.hasRecoveryRecord(b(x,y,8)), "lost wall");
            });
        }
        group("plant soil");
        once("select living grass block, then bind across solid ground", () -> {
            put(b(5,0,8),Material.GRASS_BLOCK);
            face(two,at(7.5,1,11.5),one.getEyeLocation());
            bind("PlantControl");
            top(one,b(5,0,8));
            punch(one);
            vine=active(PlantControl.class);
            aim(one,two.getEyeLocation());
            punch(one);
            require(!vine.selecting(),"vine hit its own floor");
        });
        until("restrained from the exposed top",12,() -> vine.restraining());
        once("new intervening wall", () -> {
            for(int x=5;x<=8;x++) put(b(x,1,10),Material.GLASS);
        });
        until("wall breaks restraint",3,() -> vine.isRemoved());
        group("grapple soil");
        once("sneak toward a flush anchor", () -> {
            put(b(7,0,10),Material.GRASS_BLOCK);
            bind("PlantControl");
            top(one,b(7,0,10));
            punch(one);
            vine=active(PlantControl.class);
            sneak(one,true);
            require(vine.grappling(),"underground origin");
        });
        until("pull along the ground",10,() -> motion!=null && motion.getZ()>.3 && motion.getY()>=-.001);
        group("fold gesture");
        once("ordinary punch leaves floor and stamina alone", () -> {
            bind("EarthFold");
            top(one,b(7,0,7));
            require(!BlockSource.selectsOnPunch(one,b(7,0,7)),"reserved without sneak");
            punch(one);
            require(!CoreAbility.hasAbility(one,EarthFold.class) && before==Stamina.remaining(one)
                    && b(7,0,7).getType()==Material.STONE,"fold without sneak");
        });
        group("expanding intake");
        once("distant flames remain until contact", () -> {
            for(int x:List.of(4,11)) {
                put(b(x,0,4),Material.NETHERRACK);
                put(b(x,1,4),Material.FIRE);
            }
            bind("Backdraft");
            sneak(one,true);
            draft=active(Backdraft.class);
            require(b(4,1,4).getType()==Material.FIRE && b(11,1,4).getType()==Material.FIRE
                    && draft.getCharges()==0,"instant intake, charges="+draft.getCharges());
        });
        // At 1.25 blocks per tick the near faces are reached on ticks two and three.
        until("take each flame on contact and release before heat has gathered",4,() -> {
            // CoreAbility increments its clock after progressing the frame.
            long age=draft.getRunningTicks()-1;
            int expected=age<2 ? 0 : age==2 ? 1 : 2;
            require(draft.getCharges()==expected
                    && b(4,1,4).getType()==(expected>=1 ? Material.AIR : Material.FIRE)
                    && b(11,1,4).getType()==(expected==2 ? Material.AIR : Material.FIRE),
                    "intake at tick "+age+" charges="+draft.getCharges());
            if (expected<2) return false;
            sneak(one,false);
            require(!draft.isRemoved() && !draft.absorbing() && !draft.isCollidable(),"no intake delay");
            return true;
        });
        waitTicks(2);
        once("not launched inside 200 ms", () -> require(!draft.isCollidable() && displays()==0, "instant release"));
        until("early release completes",5,() -> {
            if (!draft.isCollidable()) return false;
            checkDebris(14, false, Material.MAGMA_BLOCK, Material.SEA_LANTERN);
            return true;
        });
        waitForDebris();
        group("channel charge only");
        once("begin charging", () -> {
            bind("LightningStream");
            sneak(one,true);
            stream=active(LightningStream.class);
        });
        until("orbiting lightning while charging",5,() -> {
            if (stream.getRunningTicks()<1 || displays()==0) return false;
            require(!stream.ready(), "missed charging orbit");
            Location at=stream.getLocation();
            var offset=at.toVector().subtract(one.getLocation().toVector()).setY(0);
            require(Math.abs(offset.length()-1)<.01 && chargeArcs(at)>=3,"missing orbiting strokes");
            return true;
        });
        until("three-second charge with no early release", 65, () -> {
            require(stream.ready()==(stream.getRunningTicks()>=60), "ready at "+stream.getRunningTicks());
            return stream.ready() && stream.getRunningTicks()>60;
        });
        once("holding alone does not fire or spend", () -> {
            Location focus=com.projectsevenhavens.GeneralMethods.pointAhead(one,1.2).add(0,.3,0);
            require(stream.ready() && stream.getLocation().distanceSquared(focus)<.01 && chargeArcs(focus)>=3,
                    "no luminous charge at the aimed point");
            require(stream.pulses()==0 && before==Stamina.remaining(one) && !bp(one).isOnCooldown("LightningStream"),
                    "no-click pulses="+stream.pulses()+" debit="+(before-Stamina.remaining(one)));
            sneak(one,false);
            require(stream.isRemoved() && displays()==0,"charge did not cancel or clear its strokes");
        });
    }

    private void foldPunch() {
        sneak(one,true);
        require(BlockSource.selectsOnPunch(one,b(7,0,7)), "sneak punch failed to reserve terrain");
        punch(one);
        sneak(one,false);
    }

    private void requireSourceFocus(Block cell) {
        requireSourceFocus(cell, cell.getType());
    }

    private void requireSourceFocus(Block cell, Material model) {
        var center = mid(cell);
        var cues = world.getNearbyEntities(center, .01, .01, .01, e -> e instanceof BlockDisplay && e.isValid());
        require(cues.size()==2 && displays()==2, "expected only a source pair at " + center.toVector()
                + " nearby=" + cues.size() + " displays=" + displays());
        for (var cue : cues) {
            var dot = (BlockDisplay) cue;
            require(dot.getLocation().distanceSquared(center)<.000001 && dot.getBlock().getMaterial()==model
                    && !dot.isPersistent() && !dot.hasGravity() && dot.isInvulnerable()
                    && !dot.isVisibleByDefault() && one.canSee(dot) && !two.canSee(dot),
                    "invalid private source cue " + dot.getBlock() + " at " + dot.getLocation().toVector());
        }
    }

    private void earth() {
        group("retrieve");
        once("raise a column", () -> {
            bind("RaiseEarth");
            top(one, b(7,0,8));
            punch(one);
            active(RaiseEarth.class);
        });
        until("settle before borrowing", 40, () -> !CoreAbility.hasAbility(one, RaiseEarth.class));
        once("shared settled eligibility and toggle", () -> {
            Block center = b(7,2,8);
            require(TempBlock.get(center) != null && TempBlock.get(center).surface().solidEarth(), "unmarked pillar " + center.getType());
            rule(Reaction.EARTH_REUSE, false);
            require(!Pull.canSelect(two, center) && !Push.canSelect(one, center), "disabled borrow");
            rule(Reaction.EARTH_REUSE, true);
            require(Pull.canSelect(two, center) && Push.canSelect(one, center), "other bender ownership");
            bind("Pull");
            aim(one,mid(center));
            punch(one);
            pull = active(Pull.class);
            require(pull.getSourceBlocks().size() == 3 && displays() == 3, "three raised pieces " + pull.getSourceBlocks().size());
            bind(one, "Push", 2);
            punch(one);
            require(!CoreAbility.hasAbility(one, Push.class) && !pull.isRemoved(), "premature handoff");
        });
        until("three arrive on different bind", 20, () -> pull.isReady());
        until("all three stones finish the approach even after Pull stops moving", 3, () ->
                pull.getLocations().size() == 3 && pull.getLocations().stream().allMatch(at ->
                    world.getEntitiesByClass(BlockDisplay.class).stream().anyMatch(display ->
                        display.isValid() && display.getLocation().distanceSquared(at) < .000001)));
        once("blocked throw preserves reserve", () -> {
            require(displays() == 3 && pull.getLocations().size() == 3, "held display count");
            before = Stamina.remaining(one);
            veto = "Push";
            punch(one);
            veto = null;
            require(pull.isReady() && before == Stamina.remaining(one) && !bp(one).isOnCooldown("Push"), "handoff veto");
        });
        once("redirect with no second excavation", () -> {
            var sources = List.copyOf(pull.getSourceBlocks());
            aim(one, at(14.5,2.62,4.5));
            punch(one);
            push = active(Push.class);
            require(pull.isRemoved() && push.getSourceBlocks().equals(sources) && displays() == 3, "ownership transfer");
            require(push.getDirection().getX() > .99 && bp(one).isOnCooldown("Push"), "new heading");
        });
        until("volley retired", 45, () -> push.isRemoved());
        once("thrown pillar stays open after Pull to Push", () -> {
            require(displays() == 0, "volley visuals");
            for (int y=1; y<=3; y++) requireGap(b(7,y,8));
        });

        group("hold");
        once("draw and wait", () -> {
            bind("Pull");
            top(one, b(7,0,8));
            punch(one);
            pull = active(Pull.class);
        });
        until("ready", 20, () -> pull.isReady());
        once("start timer", () -> count = (int) pull.getRunningTicks());
        until("expiry", 105, () -> pull.isRemoved());
        once("five-second ownership and clean return", () -> {
            long age = pull.getRunningTicks() - count;
            require(age >= 99 && age <= 102 && displays() == 0 && b(7,0,8).getType() == Material.STONE, "hold ticks=" + age);
        });

        group("fold");
        once("animate strip and lift occupant", () -> {
            standing = remember(world.spawn(at(7.5,1,7.5), Cow.class, cow -> cow.setAI(false)));
            bind("EarthFold");
            top(one, b(7,0,7));
            foldPunch();
            fold = active(EarthFold.class);
            require(standing.getVelocity().getY() > .2 && displays() == 9 && b(7,0,7).getType().isAir(),
                    "rotation launch " + standing.getVelocity() + " displays=" + displays());
        });
        until("settled", 20, () -> fold.isSettled());
        once("cover only and no fragment damage", () -> {
            for (int x=6; x<=8; x++) for (int y=1; y<=3; y++)
                require(b(x,y,9).getType() == Material.STONE && Push.canSelect(one,b(x,y,9)), "wall " + x + " " + y);
            require(displays() == 0, "rotation leaked");
            bind("Shatter");
            aim(one, mid(b(7,2,9)));
            before = standing.getHealth();
            rule(Reaction.EARTH_FRACTURE, false);
            punch(one);
            require(!CoreAbility.hasAbility(one, Shatter.class) && b(7,2,9).getType().isSolid()
                    && displays()==0, "disabled fracture");
            rule(Reaction.EARTH_FRACTURE, true);
            punch(one);
            active(Shatter.class);
            require(b(7,2,9).getType()==Material.STONE && displays()==0, "fractured before front arrived");
        });
        until("fracture reaches the fold", 6, () -> {
            require(standing.getHealth()==before, "fracture damaged occupant");
            return b(7,2,9).getType().isAir();
        });
        once("no-damage opening", () -> {
            require(b(7,2,9).getType().isAir() && standing.getHealth()==before, "no-damage opening");
            checkDebris(9, true, Material.STONE);
            fold.remove();
            for (int x=6; x<=8; x++) for (int z=7; z<=9; z++)
                require(b(x,0,z).getType() == Material.STONE && !TempBlock.isTempBlock(b(x,0,z)), "strip restoration");
        });
        waitForDebris();
        group("fold-veto");
        once("cancel second launch without moving the first", () -> {
            var first = remember(world.spawn(at(6.5,1,7.5), Cow.class, cow -> cow.setAI(false)));
            var second = remember(world.spawn(at(8.5,1,8.5), Cow.class, cow -> cow.setAI(false)));
            first.setVelocity(new Vector());
            second.setVelocity(new Vector());
            bind("EarthFold");
            top(one, b(7,0,7));
            stopOnLaunch = 2;
            foldPunch();
            require(stopOnLaunch == 0, "missing lift events");
            require(first.getVelocity().lengthSquared() < .000001 && second.getVelocity().lengthSquared() < .000001
                    && Stamina.remaining(one) == before && !bp(one).isOnCooldown("EarthFold"),
                    "partial launch " + first.getVelocity() + " / " + second.getVelocity()
                    + " cost=" + (before - Stamina.remaining(one)));
            require(!CoreAbility.hasAbility(one, EarthFold.class) && displays() == 0, "cancelled rotation");
            for (int x=6; x<=8; x++) for (int z=7; z<=9; z++)
                require(b(x,0,z).getType() == Material.STONE && !TempBlock.owns(b(x,0,z)), "cancelled ground");
            foldPunch();
            require(active(EarthFold.class) != null && first.getVelocity().getY() > .2
                    && second.getVelocity().getY() > .2 && Stamina.remaining(one) == before - 32, "paid group retry");
        });

        group("fold-push");
        once("temporarily fold", () -> {
            bind("EarthFold");
            top(one, b(7,0,7));
            foldPunch();
            fold = active(EarthFold.class);
        });
        until("settled", 20, () -> fold.isSettled());
        once("push raised surface", () -> {
            bind(one,"Push",2);
            aim(one,mid(b(7,2,9)));
            punch(one);
            push = active(Push.class);
            require(push.getSourceBlocks().size() == 3, "cover selection");
            fold.remove();
            require(!push.isRemoved(), "producer lifetime leaked into consumer");
        });
        until("release after producer ended", 32, () -> push.isRemoved());
        once("never resurrect expired wall", () -> {
            for (int y=1; y<=3; y++) require(b(7,y,9).getType().isAir() && !TempBlock.isTempBlock(b(7,y,9)), "expired wall " + y);
        });
        group("shared-column");
        once("first cast creates temporary cover", () -> {
            bind("EarthFold");
            top(one, b(7,0,7));
            foldPunch();
            fold = active(EarthFold.class);
        });
        until("producer settled", 20, () -> fold.isSettled());
        once("a second earthbender raises the fold", () -> {
            face(two,at(7.5,4,12.5),null);
            bind(two,"RaiseEarth",1);
            top(two,b(7,3,9));
            rule(Reaction.EARTH_REUSE,false);
            punch(two);
            require(!CoreAbility.hasAbility(two,RaiseEarth.class),"disabled shared column");
            rule(Reaction.EARTH_REUSE,true);
            punch(two);
            active(two,RaiseEarth.class);
        });
        until("raised into new cells", 40, () -> !CoreAbility.hasAbility(two, RaiseEarth.class));
        once("release original, then new mass", () -> {
            for (int y=4; y<=6; y++) require(Push.canSelect(one,b(7,y,9)), "no second column at " + y);
            fold.remove();
            for (int y=1; y<=3; y++) require(b(7,y,9).getType().isAir(), "expired donor at " + y);
            for (int y=4; y<=6; y++) require(Push.canSelect(one,b(7,y,9)), "orphan or missing mass at " + y);
            for (int y=1; y<=6; y++) {
                TempBlock lease = TempBlock.get(b(7,y,9));
                if (lease != null) lease.revertBlock();
                require(!TempBlock.isTempBlock(b(7,y,9)) && b(7,y,9).getType().isAir(), "resurrected cover " + y);
            }
            require(b(7,0,9).getType()==Material.STONE, "lost original floor");
        });
        group("borrow-tunnel");
        once("fold a section", () -> {
            bind("EarthFold");
            top(one, b(7,0,7));
            foldPunch();
            fold = active(EarthFold.class);
        });
        until("borrowable wall", 20, () -> fold.isSettled());
        once("only reversible excavation may borrow cover", () -> {
            Block target = b(7,2,9);
            layer = TempBlock.get(target);
            face(two, at(7.5,1,13.5), mid(target));
            bind(two, "EarthTunnel", 1);
            before = Stamina.remaining(two);
            edit("Abilities.Earth.EarthTunnel.Revert", false);
            punch(two);
            require(before == Stamina.remaining(two) && layer.isExposed() && displays()==0, "permanent mining of temporary wall");
            edit("Abilities.Earth.EarthTunnel.Revert", true);
            rule(Reaction.EARTH_REUSE, false);
            punch(two);
            require(before == Stamina.remaining(two) && layer.isExposed() && displays()==0, "borrow with reuse disabled");
            rule(Reaction.EARTH_REUSE, true);
            edit("Abilities.Earth.EarthTunnel.RevertCheckTime", 500);
            punch(two);
            require(before > Stamina.remaining(two) && target.getType().isAir()
                    && TempBlock.get(target) != layer && !layer.isExposed(), "temporary opening");
            checkDebris(4, true, Material.STONE);
        });
        until("return exact donor", 32, () -> layer.isExposed() && b(7,2,9).getType() == Material.STONE);
        once("retire tunnel producer", () -> {
            fold.remove();
            require(!TempBlock.isTempBlock(b(7,2,9)) && b(7,2,9).getType().isAir()
                    && b(7,0,7).getType() == Material.STONE, "tunnel orphaned an expired wall");
        });
        waitForDebris();

        group("borrow-armor");
        once("another earthbender raises a pillar", () -> {
            bind("RaiseEarth");
            top(one,b(7,0,8));
            punch(one);
            active(RaiseEarth.class);
        });
        until("pillar complete", 40, () -> !CoreAbility.hasAbility(one,RaiseEarth.class));
        once("borrow two pieces without stealing the pillar", () -> {
            face(two,at(7.5,1,11.5),mid(b(7,2,8)));
            bind(two,"EarthArmor",1);
            sneak(two,true);
            var armor = active(two,EarthArmor.class);
            require(b(7,2,8).getType().isAir() && b(7,1,8).getType().isAir(),"no armor pickup");
            armor.remove();
            require(Push.canSelect(one,b(7,1,8)) && Push.canSelect(one,b(7,2,8)),"pillar not returned");
        });
        group("parry");
        once("cast across ordinary stone", () -> {
            put(b(7,2,3),Material.STONE);
            face(two,at(7.5,1,14.5),at(7.5,2.62,4.5));
            bind(two,"Shatter",1);
            punch(two);
            active(two,Shatter.class);
            require(displays()==0, "parry emitted chips before contact");
            for (int x=6; x<=8; x++) put(b(x,2,7),Material.STONE);
            bind("Push");
            punch(one);
            push = active(Push.class);
            before = two.getHealth();
        });
        until("all incoming pieces intercepted", 8, () -> push.isRemoved());
        once("unharmed and natural stone retained", () -> {
            require(two.getHealth() == before && b(7,2,3).getType()==Material.STONE, "fragment damage");
            checkDebris(3 * 14, false, Material.STONE);
            for (int x=6; x<=8; x++) {
                settleGap(b(x,2,7));
                require(b(x,2,7).getType()==Material.STONE, "parry recovery");
            }
        });
        waitForDebris();
        group("outgoing earth");
        once("defense faces an outgoing volley", () -> {
            face(two, at(7.5,1,2.5), null);
            bind(two, "Shatter", 1);
            punch(two);
            active(two, Shatter.class);
            for (int x=6; x<=8; x++) put(b(x,2,7), Material.STONE);
            bind("Push");
            punch(one);
            push = active(Push.class);
        });
        waitTicks(2);
        once("do not intercept receding blocks", () -> {
            require(!push.isRemoved() && push.getLocations().size() == 3
                    && push.getLocations().stream().allMatch(at -> at.getZ() > 8)
                    && parts("psh.debris").isEmpty(), "outgoing earth destroyed or fractured");
            push.remove();
        });
        group("surf");
        once("sprint and punch to ride", () -> {
            bind("EarthSurf");
            sneak(one,true);
            sneak(one,false);
            punch(one);
            require(!CoreAbility.hasAbility(one,EarthSurf.class) && before==Stamina.remaining(one)
                    && !bp(one).isOnCooldown("EarthSurf"), "sneak or standing punch started the ride");
            mountSurf();
            surf = active(EarthSurf.class);
        });
        waitTicks(2);
        once("forward motion and steering", () -> {
            require(motion != null && motion.getZ() > .4 && displays()==6, "ride " + motion);
            for (Entity piece : world.getNearbyEntities(one.getLocation(), 2, 1, 2)) {
                if (piece instanceof BlockDisplay slab) {
                    var light = slab.getBrightness();
                    require(slab.getLocation().getY() > floor+1 && light != null && light.getBlockLight()>=8,
                            "unlit or buried crest");
                }
            }
            face(one,at(7.5,1,5.25),at(14.5,2.62,5.25));
            motion = null;
        });
        waitTicks(2);
        once("brake and carry", () -> {
            require(motion != null && motion.getX() > .4, "steering " + motion);
            sneak(one,true);
            sneak(one,false);
            require(surf.isRemoved() && displays()==0, "surf cleanup");
            rule(Reaction.CARRY_MOMENTUM,true);
            Vector carried = Momentum.launch(one, new Vector(0,1,0));
            require(carried.getX() > .4 && carried.getY() == 1, "lost momentum " + carried);
            require(Momentum.launch(one, new Vector(0,1,0)).getX()==0, "double carry");
            Momentum.carry(one,new Vector(1,0,0));
            rule(Reaction.CARRY_MOMENTUM,false);
            require(Momentum.launch(one,new Vector(0,1,0)).getX()==0, "carry disabled");
        });
        group("surf cadence");
        once("start a measured ride", () -> {
            bind("EarthSurf");
            log("SURF_START");
            mountSurf();
            surf=active(EarthSurf.class);
        });
        until("travel twelve blocks",60,() -> {
            require(!surf.isRemoved() && displays()==6, "lost crest while moving");
            double blocks=Math.min(12,(elapsed+1)*.25);
            face(one,at(7.5,1,4.5+blocks),null);
            return blocks==12;
        });
        waitTicks(50);
        once("hold position over a full sound interval", () -> {
            require(!surf.isRemoved() && displays()==6 && Math.abs(one.getLocation().getZ()-16.5)<.01,
                    "ride moved during idle interval");
            log("SURF_END");
            sneak(one,true);
            sneak(one,false);
            require(surf.isRemoved() && displays()==0,"measured ride cleanup");
        });

        group("descent");
        once("approach a lower step", () -> {
            put(b(7,1,5),Material.STONE);
            face(one,at(7.5,2,5.5),null);
            bind("EarthSurf");
            mountSurf();
            surf = active(EarthSurf.class);
        });
        waitTicks(2);
        once("front foot crosses the lip", () -> {
            face(one,at(7.5,2,6.1),null);
            motion = null;
        });
        waitTicks(2);
        once("keep moving while the rear foot clears", () -> {
            require(!surf.isRemoved() && motion!=null && motion.getZ()>.4 && motion.getY()>=0,"lip snag " + motion);
            face(one,at(7.5,2,6.85),null);
            motion = null;
        });
        waitTicks(2);
        once("descend towards continuous ground", () -> {
            require(!surf.isRemoved() && motion!=null && motion.getZ()>.4 && motion.getY()<0,"no descent " + motion);
            face(one,at(7.5,1,7.5),null);
        });
        waitTicks(2);
        once("dismount and use a vertical Catapult", () -> {
            require(!surf.isRemoved(),"lost ride descending");
            sneak(one,true);
            sneak(one,false);
            bind(one,"Catapult",2);
            aim(one,at(7.5,8,7.5));
            motion = null;
            punch(one);
            active(Catapult.class);
        });
        until("Catapult pays and carries the forward ride", 5, () -> motion != null && motion.getY() > .5
                && motion.getZ() > .4 && bp(one).isOnCooldown("Catapult"));
        group("slope");
        once("one-block rise", () -> {
            put(b(7,1,5),Material.STONE);
            bind("EarthSurf");
            mountSurf();
            surf = active(EarthSurf.class);
        });
        waitTicks(2);
        once("lift before advancing", () -> {
            require(motion != null && motion.getY() > .3 && !surf.isRemoved(), "no climb " + motion);
            face(one,at(7.5,2,5.5),null);
            for (int y = -2; y <= 0; y++) put(b(7,y,6),Material.AIR);
        });
        until("unsupported gap ends ride", 4, () -> surf.isRemoved() && displays()==0);
    }
    private void multiBlockDraws() {
        group("attack pace");
        var flight = new ArrayList<BlockDisplay>();
        once("launch a level Push", () -> {
            put(b(7,2,8),Material.STONE);
            bind("Push");
            punch(one);
            push=active(Push.class);
        });
        once("sample launched block", () -> {
            require(!push.isRemoved() && push.getLocations().size()==1,"lost test stone");
            before=push.getLocations().getFirst().getZ();
            count=(int)push.getRunningTicks();
            flight.addAll(world.getEntitiesByClass(BlockDisplay.class));
            require(flight.size()==1 && Math.abs(flight.getFirst().getLocation().getZ()-before)<.001,
                    "first Push display sample");
        });
        for (int step=1; step<=3; step++) {
            int age=step;
            once("Push physics and visual sample " + age, () -> {
                double z=push.getLocations().getFirst().getZ();
                double drawn=flight.getFirst().getLocation().getZ();
                require(flight.getFirst().isValid() && Math.abs(z-before-.9*age)<.001
                        && Math.abs(drawn-(age==3 ? z : before))<.001,
                        "Push step "+age+" visual="+drawn+" simulation="+z);
            });
        }
        once("measure Push travel", () -> {
            require(!push.isRemoved() && push.getLocations().size()==1,"lost test stone");
            long ticks=push.getRunningTicks()-count;
            double distance=push.getLocations().getFirst().getZ()-before;
            log("MEASURE push distance="+distance+" elapsed="+ticks);
            require(ticks==4 && Math.abs(distance - .9*ticks)<.001, "unexpected rate "+distance+" over "+ticks);
        });
        group("armor pair");
        once("empty first armor gesture", () -> {
            bind("EarthArmor");
            sneak(one,true);
            sneak(one,false);
            require(!CoreAbility.hasAbility(one,EarthArmor.class) && Stamina.remaining(one)==before,
                    "armor skipped first selection");
            top(one,b(5,0,8));
            sneak(one,true);
            sneak(one,false);
            require(!DynamicSources.armed(one,"EarthArmor"),"armor armed before payment");
        });
        until("form the marked pair",35,() -> active(EarthArmor.class).isFormed());
        once("resolve another pair after formation", () -> {
            active(EarthArmor.class).remove();
            bp(one).removeCooldown("EarthArmor");
            face(one,at(7.5,1,4.5),null);
            // The nearest top is exposed, but the second block cannot supply armor.
            put(b(7,-1,5),Material.GLASS);
            sneak(one,true);
            sneak(one,false);
            var pair=active(EarthArmor.class);
            require(!pair.getHeadBlock().equals(b(5,0,8)) && !pair.getHeadBlock().equals(b(7,0,5))
                    && pair.getLegsBlock().getY()==pair.getHeadBlock().getY()-1, "bad pair");
        });
        until("form the automatic pair",35,() -> active(EarthArmor.class).isFormed());

        group("smash quarry");
        once("charge with no mark", () -> {
            bind("EarthSmash");
            sneak(one,true);
        });
        waitTicks(11);
        once("release into empty air", () -> sneak(one,false));
        until("no free first boulder",6,() -> !CoreAbility.hasAbility(one,EarthSmash.class));
        once("point at a full patch", () -> {
            require(!bp(one).isOnCooldown("EarthSmash") && before==Stamina.remaining(one),"miss spent");
            top(one,b(7,0,10));
            sneak(one,true);
        });
        waitTicks(11);
        once("lift selected boulder", () -> sneak(one,false));
        until("selected boulder lifted",16,() -> active(EarthSmash.class).getState()==EarthSmash.State.LIFTED);
        once("aim away for a new boulder", () -> {
            var smash=active(EarthSmash.class);
            require(smash.getOrigin().equals(b(7,0,10)) && DynamicSources.armed(one,"EarthSmash"),"lost marked quarry");
            smash.remove();
            bp(one).removeCooldown("EarthSmash");
            face(one,at(7.5,1,4.5),null);
            protect(b(7,0,6));
            sneak(one,true);
        });
        waitTicks(11);
        once("lift by paid follow-up", () -> sneak(one,false));
        until("automatic boulder lifted",16,() -> active(EarthSmash.class).getState()==EarthSmash.State.LIFTED);
        once("entire footprint respected", () -> {
            Block center=active(EarthSmash.class).getOrigin();
            require(!center.equals(b(7,0,10)) && b(7,0,6).getType()==Material.STONE
                    && b(7,0,4).getType()==Material.STONE && bp(one).isOnCooldown("EarthSmash"),
                    "unsafe or stale quarry");
        });
    }

    private void nearbyTerrain() {
        group("direct collision");
        once("mark off-axis block", () -> {
            bind("EarthBlast");
            put(b(5,0,8),Material.ANDESITE);
            face(two,at(7.5,1,14.5),one.getEyeLocation());
            top(one,b(5,0,8));
            sneak(one,true);
            sneak(one,false);
            aim(one,two.getEyeLocation());
            punch(one);
            require(active(EarthBlast.class).isProgressing(), "no direct projectile");
        });
        until("direct projectile reaches the crosshair",55,() -> two.getHealth()<20);
        once("impact retires leased stone",  () -> {
            settleGap(b(5,0,8));
            require(!CoreAbility.hasAbility(one,EarthBlast.class)
                && displays()==0 && b(5,0,8).getType()==Material.ANDESITE
                && !TempBlock.hasRecoveryRecord(b(5,0,8)), "entity contact source=" + b(5,0,8).getType()
                + " recovery=" + TempBlock.hasRecoveryRecord(b(5,0,8)) + " active=" + CoreAbility.hasAbility(one,EarthBlast.class)
                + " displays=" + displays() + " debris=" + parts("psh.debris").size());
        });

        group("direct exit refused");
        once("blocked lift never borrows or spends", () -> {
            bind("EarthBlast");
            top(one,b(7,0,8));
            sneak(one,true);
            sneak(one,false);
            var shot = active(EarthBlast.class);
            put(b(7,1,8),Material.GLASS);
            face(one,at(7.5,1,4.5),null);
            punch(one);
            require(shot.isRemoved() && b(7,0,8).getType()==Material.STONE && !TempBlock.owns(b(7,0,8))
                    && !bp(one).isOnCooldown("EarthBlast") && before==Stamina.remaining(one),
                    "blocked emergence debit=" + (before-Stamina.remaining(one)) + " displays=" + displays()
                    + " source=" + b(7,0,8).getType() + " owned=" + TempBlock.owns(b(7,0,8)));
            requireSourceFocus(b(7,0,8));
        });
        until("blocked mark expires", 9, () -> displays()==0);

        for (String action : List.of("Pull","Push")) {
            group("repeated " + action);
            once("prime from exposed earth", () -> {
                bind(action);
                punch(one);
                require(!CoreAbility.hasAbility(one, Pull.class) && !CoreAbility.hasAbility(one, Push.class)
                        && before==Stamina.remaining(one) && !bp(one).isOnCooldown(action), "floor chosen on first punch");
                put(b(7,0,6),Material.GLASS);
                top(one,b(5,0,8));
                punch(one);
                if (action.equals("Pull")) active(Pull.class).remove(); else active(Push.class).remove();
                require(bp(one).isOnCooldown(action), "did not pay for first " + action);
                face(one,at(7.5,1,4.5),null);
            });
            once("obstruction is not an implicit retarget", () -> {
                bp(one).removeCooldown(action);
                top(one,b(7,0,6));
                before=Stamina.remaining(one);
                punch(one);
                require(!bp(one).isOnCooldown(action) && before==Stamina.remaining(one)
                        && parts("psh.debris").isEmpty(), action + " ignored explicit glass, debit="
                        + (before-Stamina.remaining(one)) + " debris=" + parts("psh.debris").size());
                face(one,at(7.5,1,4.5),null);
            });
            once("empty punch takes an exposed patch", () -> {
                punch(one);
                List<Block> blocks = action.equals("Pull") ? active(Pull.class).getSourceBlocks() : active(Push.class).getSourceBlocks();
                require(!blocks.isEmpty() && bp(one).isOnCooldown(action) && blocks.stream().noneMatch(b ->
                        b.equals(b(7,0,6)) || b.equals(b(7,0,4))), "wrong second patch");
            });
            until("new patch clears the origin",12,() -> action.equals("Pull") ? active(Pull.class).isReady()
                    : active(Push.class).getLocations().stream().allMatch(at -> at.getZ()>7));
        }

        for (String action : List.of("Push", "Pull")) {
            group("raised follow-up " + action);
            once("pick an upright source over a non-bendable floor", () -> {
                for (int x=1;x<=14;x++) for (int z=1;z<=13;z++) put(b(x,0,z),Material.GLASS);
                put(b(7,2,8),Material.STONE);
                bind(action);
                punch(one);
                if (action.equals("Push")) active(Push.class).remove();
                else {
                    active(Pull.class).remove();
                    put(b(7,2,8),Material.AIR); // An unthrown retrieval restores its source immediately.
                }
                bp(one).removeCooldown(action);
                put(b(5,2,7),Material.ANDESITE);
                if (action.equals("Push")) {
                    put(b(8,2,6),Material.STONE);
                    put(b(8,2,7),Material.GLASS);
                }
            });
            once("empty punch selects the exposed side stone", () -> {
                require(BlockSource.aimed(one,14)==null, "expected open aim for the automatic draw");
                punch(one);
                var cells=action.equals("Push") ? active(Push.class).getSourceBlocks() : active(Pull.class).getSourceBlocks();
                require(cells.equals(List.of(b(5,2,7))) && bp(one).isOnCooldown(action), "wrong upright source " + cells);
            });
        }

        group("spent wall source");
        once("an unusable first neighbor cannot mask the rest of the patch", () -> {
            bind("RaiseEarth");
            for (int x=4;x<=10;x++) for (int z=5;z<=11;z++)
                for (int y=-1;y<=0;y++) put(b(x,y,z),Material.GLASS);
            for (int x=6;x<=8;x++) put(b(x,0,8),Material.STONE);
            Block center=b(7,0,8);
            top(one,center);
            BlockSource.update(one,ClickType.SHIFT_DOWN);
            require(center.equals(BlockSource.getEarthSourceBlock(one,14,ClickType.SHIFT_DOWN)), "missing original gesture");
            put(center,Material.AIR);
            face(one,at(7.5,1,4.5),null);
            require(BlockSource.getEarthSourceBlock(one,14,ClickType.SHIFT_DOWN,false)==null, "substitute despite opt-out");
            for (int blocked : new int[]{8,6}) {
                protect(b(blocked,0,8));
                Block expected=b(14-blocked,0,8);
                Block next=BlockSource.getEarthSourceBlock(one,14,ClickType.SHIFT_DOWN);
                require(expected.equals(next),"did not skip denied x="+blocked+" found="+(next==null?"none":next.getX()));
            }
            protect(null);
            for (int x=5;x<=9;x++) for (int y=1;y<=3;y++) put(b(x,y,6),Material.GLASS);
            require(BlockSource.getEarthSourceBlock(one,14,ClickType.SHIFT_DOWN)==null,"substitute behind glass");
        });

        group("follow-up pillar");
        once("select one column", () -> {
            bind("RaiseEarth");
            top(one,b(5,0,8));
            punch(one);
            active(RaiseEarth.class);
        });
        until("settle first column",40,() -> !CoreAbility.hasAbility(one,RaiseEarth.class));
        once("do not guess on a protected selection", () -> {
            bp(one).removeCooldown("RaiseEarthPillar");
            bp(one).removeCooldown("RaiseEarth");
            protect(b(7,0,7));
            top(one,b(7,0,7));
            before=Stamina.remaining(one);
            punch(one);
            require(!CoreAbility.hasAbility(one,RaiseEarth.class) && before==Stamina.remaining(one), "denied retarget");
            face(one,at(7.5,1,4.5),null);
        });
        once("find next bendable column", () -> {
            punch(one);
            Block base = active(RaiseEarth.class).getBlock();
            require(!base.equals(b(7,0,7)) && !base.equals(b(7,0,4)) && !base.equals(b(5,0,8)), "wrong pillar");
        });
        until("second column paid",10,() -> bp(one).isOnCooldown("RaiseEarthPillar"));

        group("follow-up wall");
        once("empty sneak before the first wall", () -> {
            bind("RaiseEarth");
            sneak(one,true);
            sneak(one,false);
        });
        waitTicks(3);
        once("mark the first wall", () -> {
            require(!DynamicSources.armed(one,"RaiseEarth") && !bp(one).isOnCooldown("RaiseEarthWall")
                    && !CoreAbility.hasAbility(one,RaiseEarth.class) && before==Stamina.remaining(one),
                    "unmarked wall consumed earth");
            top(one,b(7,0,10));
            sneak(one,true);
            sneak(one,false);
        });
        until("first wall committed",15,() -> bp(one).isOnCooldown("RaiseEarthWall")
                && DynamicSources.armed(one,"RaiseEarth"));
        until("first wall settled",30,() -> !CoreAbility.hasAbility(one,RaiseEarth.class));
        once("turn away from the first wall", () -> {
            bp(one).removeCooldown("RaiseEarthWall");
            bp(one).removeCooldown("RaiseEarth");
            for (int x=4;x<=9;x++) for (int z=1;z<=7;z++) put(b(x,0,z),Material.GLASS);
            face(one,at(7.5,1,4.5),at(13.5,2.62,4.5));
            require(BlockSource.aimed(one,20)==null, "wall still under crosshair");
            sneak(one,true);
            sneak(one,false);
        });
        until("raise a second wall without a fresh mark",16,() -> bp(one).isOnCooldown("RaiseEarthWall")
                && CoreAbility.hasAbility(one,RaiseEarth.class));

        group("follow-up collapse");
        once("select a suspended block", () -> {
            for (int x : List.of(5,9)) {
                put(b(x,0,8),Material.AIR);
                put(b(x,1,8),Material.STONE);
            }
            bind("Collapse");
            top(one,b(5,1,8));
            punch(one);
            active(Collapse.class);
        });
        until("first collapse finished",20,() -> !CoreAbility.hasAbility(one,Collapse.class) && b(5,1,8).getType().isAir());
        once("find the other suspended block", () -> {
            bp(one).removeCooldown("CollapsePillar");
            bp(one).removeCooldown("Collapse");
            face(one,at(7.5,1,4.5),null);
            punch(one);
            active(Collapse.class);
        });
        until("only usable second block moved",15,() -> b(9,1,8).getType().isAir() && b(9,0,8).getType()==Material.STONE);

        group("fresh vine");
        once("pay for an aimed plant", () -> {
            put(b(5,0,8),Material.GRASS_BLOCK);
            face(two,at(7.5,1,11.5),one.getEyeLocation());
            bind("PlantControl");
            top(one,b(5,0,8));
            punch(one);
            aim(one,two.getEyeLocation());
            punch(one);
            vine=active(PlantControl.class);
            require(!vine.selecting(),"initial vine");
        });
        until("first vine holds",12,() -> vine.restraining());
        once("one punch roots in a new plant", () -> {
            vine.remove();
            bp(one).removeCooldown("PlantControl");
            put(b(5,0,8),Material.DIRT);
            put(b(9,0,6),Material.GRASS_BLOCK);
            aim(one,two.getEyeLocation());
            punch(one);
            vine=active(PlantControl.class);
            require(!vine.selecting() && bp(one).isOnCooldown("PlantControl"),"did not draw another vine");
        });
        until("second vine holds",14,() -> vine.restraining());

        group("short plant reserve");
        once("fifteen plants cannot supply a ring", () -> {
            for (int z=6;z<10;z++) for (int x=2;x<=5;x++) if (x!=2 || z!=9) put(b(x,0,z),Material.GRASS_BLOCK);
            bind("WaterRing");
            top(one,b(5,0,6));
            sneak(one,true);
            sneak(one,false);
            require(!CoreAbility.hasAbility(one,WaterRing.class) && before==Stamina.remaining(one)
                    && !bp(one).isOnCooldown("WaterRing"),"short draw charged or formed a ring");
            requireSourceFocus(b(5,0,6), Material.MOSS_BLOCK);
            for (int z=6;z<10;z++) for (int x=2;x<=5;x++) if (x!=2 || z!=9)
                require(b(x,0,z).getType()==Material.GRASS_BLOCK, "short draw dried terrain");
        });
        until("short draw cue expires", 7, () -> displays()==0);

        group("plant reserve");
        once("select a patch large enough for a ring", () -> {
            for (int z=6;z<10;z++) for (int x=2;x<=5;x++) {
                put(b(x,0,z),Material.GRASS_BLOCK);
                put(b(x+7,0,z),Material.GRASS_BLOCK);
            }
            bind("WaterRing");
            top(one,b(5,0,6));
            sneak(one,true);
            sneak(one,false);
            ring=active(WaterRing.class);
            pendingRing();
            require(b(5,0,6).getType()==Material.GRASS_BLOCK, "dried first patch before arrival");
        });
        until("first patch supplies four portions",32,() -> ring.remaining()==4 && b(5,0,6).getType()==Material.DIRT);
        once("repeat from a different full patch", () -> {
            ring.remove();
            face(one,at(7.5,1,4.5),null);
            bp(one).removeCooldown("WaterRing");
            before=Stamina.remaining(one);
            sneak(one,true);
            sneak(one,false);
            ring=active(WaterRing.class);
            pendingRing();
            require(b(9,0,6).getType()==Material.GRASS_BLOCK, "dried second patch before arrival");
        });
        until("second patch supplies four portions",32,() -> ring.remaining()==4 && b(9,0,6).getType()==Material.DIRT);
        once("two independent plant costs and restoration", () -> {
            ring.remove();
            for (int z=6;z<10;z++) for (int x=2;x<=5;x++)
                require(b(x,0,z).getType()==Material.DIRT && b(x+7,0,z).getType()==Material.DIRT, "unpaid reserve");
            var draws=List.copyOf(CoreAbility.getAbilities(one,com.projectsevenhavens.waterbending.plant.PlantRegrowth.class));
            require(draws.size()==32,"expected two full draws, saw "+draws.size());
            for (var draw:draws) draw.remove();
            for (int z=6;z<10;z++) for (int x=2;x<=5;x++)
                require(b(x,0,z).getType()==Material.GRASS_BLOCK && b(x+7,0,z).getType()==Material.GRASS_BLOCK,
                        "ring did not restore patch");
        });
    }

    private void repeatCasts() {
        group("direct EarthBlast");
        once("punch before any mark does nothing", () -> {
            bind("EarthBlast");
            punch(one);
            require(!CoreAbility.hasAbility(one, EarthBlast.class) && before==Stamina.remaining(one), "unprimed earth");
        });
        once("sneak marks intact earth", () -> {
            put(b(5,0,8),Material.ANDESITE);
            top(one,b(5,0,8));
            sneak(one,true);
            sneak(one,false);
            var shot = active(EarthBlast.class);
            require(!shot.isProgressing() && b(5,0,8).equals(shot.getSourceBlock())
                    && b(5,0,8).getType()==Material.ANDESITE && !TempBlock.owns(b(5,0,8))
                    && before==Stamina.remaining(one) && !bp(one).isOnCooldown("EarthBlast"),
                    "mark lifted or charged before punch");
            requireSourceFocus(b(5,0,8));
            face(one,at(7.5,1,4.5),null);
        });
        waitTicks(6);
        once("punch launches at the marked cell", () -> {
            var shot = active(EarthBlast.class);
            require(shot.getLocation().distanceSquared(mid(b(5,0,8)))<.01, "source came to hand");
            requireSourceFocus(b(5,0,8));
            punch(one);
            require(shot.isProgressing() && b(5,0,8).getType().isAir() && TempBlock.owns(b(5,0,8))
                    && before>Stamina.remaining(one) && bp(one).isOnCooldown("EarthBlast") && displays()==0,
                    "no direct paid shot");
            before = Stamina.remaining(one);
            punch(one);
            require(CoreAbility.getAbilities(one,EarthBlast.class).size()==1 && before==Stamina.remaining(one),
                    "cooldown produced two activations");
        });
        until("rise from the source then travel forward",25,() -> {
            var at=active(EarthBlast.class).getLocation();
            require(at.getZ()>=8.49 && at.getX()<6.4, "returned to caster " + at.toVector());
            return at.getY()>floor+1.5 && at.getZ()>9;
        });
        once("repeat without retargeting the ground", () -> {
            bp(one).removeCooldown("EarthBlast");
            before = Stamina.remaining(one);
            protect(b(7,0,5));
            punch(one);
            var shots = List.copyOf(CoreAbility.getAbilities(one,EarthBlast.class));
            require(shots.size()==2 && shots.stream().allMatch(EarthBlast::isProgressing)
                    && bp(one).isOnCooldown("EarthBlast") && Stamina.remaining(one)<before && displays()==0
                    && shots.stream().allMatch(s -> s.getSourceBlock().getType().isAir()
                            && TempBlock.owns(s.getSourceBlock())),
                    "ready punch failed to lift second stone");
            require(b(7,0,5).getType()==Material.STONE && b(7,0,4).getType()==Material.STONE,
                    "took protected or supporting floor");
        });
        until("both stones occupy full cells",8,() -> {
            var shots = List.copyOf(CoreAbility.getAbilities(one,EarthBlast.class));
            require(shots.size()==2, "lost a concurrent stone");
            if (shots.stream().anyMatch(s -> s.getLocation().getBlock().equals(s.getSourceBlock()))) return false;
            for (var shot : shots) stoneCell(shot,shot.getLocation().getBlock(),shot.getSourcetype());
            for (var shot : shots) shot.remove();
            settleGap(b(5,0,8));
            require(b(5,0,8).getType()==Material.ANDESITE && displays()==0, "direct shot cleanup");
            return true;
        });
        once("off switch disables follow-up", () -> {
            edit("Properties.Earth.DynamicSourcing",false);
            bp(one).removeCooldown("EarthBlast");
            before = Stamina.remaining(one);
            punch(one);
            require(!CoreAbility.hasAbility(one,EarthBlast.class) && before==Stamina.remaining(one), "disabled auto earth");
        });

        group("direct stale source");
        once("changed mark stays untouched", () -> {
            bind("EarthBlast");
            top(one,b(7,0,8));
            sneak(one,true);
            sneak(one,false);
            var shot = active(EarthBlast.class);
            put(b(7,0,8),Material.GLASS);
            face(one,at(7.5,1,4.5),null);
            punch(one);
            require(shot.isRemoved() && b(7,0,8).getType()==Material.GLASS && before==Stamina.remaining(one)
                    && !bp(one).isOnCooldown("EarthBlast"), "changed source spent or overwritten");
            punch(one);
            require(!CoreAbility.hasAbility(one,EarthBlast.class), "failed launch armed earth");
        });

        group("direct lost line of sight");
        once("a wall between the mark and player prevents a paid launch behind it", () -> {
            bind("EarthBlast");
            top(one,b(7,0,8));
            sneak(one,true);
            sneak(one,false);
            var shot=active(EarthBlast.class);
            for (int y=1;y<=4;y++) put(b(7,y,6),Material.GLASS);
            face(one,at(7.5,1,4.5),null);
            punch(one);
            require(shot.isRemoved() && !TempBlock.owns(b(7,0,8)) && b(7,0,8).getType()==Material.STONE
                    && !bp(one).isOnCooldown("EarthBlast") && Stamina.remaining(one)==before, "spent through glass");
        });

        group("snow over direct mark");
        once("legitimate cover lifts and restores with the ground", () -> {
            bind("EarthBlast");
            put(b(7,1,8),Material.SNOW);
            var snow=(org.bukkit.block.data.type.Snow)b(7,1,8).getBlockData();
            snow.setLayers(8);
            b(7,1,8).setBlockData(snow,false);
            top(one,b(7,1,8));
            sneak(one,true);
            sneak(one,false);
            face(one,at(7.5,1,4.5),null);
            punch(one);
            var shot=active(EarthBlast.class);
            require(shot.isProgressing() && b(7,1,8).getType().isAir(),"could not lift under snow");
            shot.remove();
            settleGap(b(7,0,8));
            settleGap(b(7,1,8));
            require(b(7,0,8).getType()==Material.STONE && snow.equals(b(7,1,8).getBlockData()), "snow lost");
        });

        for (Material other : List.of(Material.GRASS_BLOCK, Material.OAK_LEAVES, Material.OAK_LOG,
                Material.ICE, Material.SNOW_BLOCK, Material.WET_SPONGE, Material.MUD, Material.WATER_CAULDRON)) {
            group("water to " + other);
            once("water stays available while a different material supplies the follow-up", () -> {
                bind("WaterManipulation");
                var original = b(5,0,8);
                var next = b(9,0,6);
                put(original,Material.WATER);
                if (other == Material.OAK_LEAVES) oakLeaves(next);
                else put(next,other);
                top(one,original);
                sneak(one,true);
                sneak(one,false);
                face(one,at(7.5,1,4.5),null);
                punch(one);
                require(active(WaterManipulation.class).isProgressing() && original.getType()==Material.WATER,
                        "first draw did not leave the water available");
                bp(one).removeCooldown("WaterManipulation");
                before=Stamina.remaining(one);
                sneak(one,true);
                sneak(one,false);
                var selected = CoreAbility.getAbilities(one,WaterManipulation.class).stream()
                        .filter(WaterManipulation::isPrepared).findFirst().orElseThrow();
                require(next.equals(selected.getSourceBlock()), "picked "+selected.getSourceBlock().getType()+" instead of "+other);
                punch(one);
                require(selected.isProgressing() && bp(one).isOnCooldown("WaterManipulation")
                        && original.getType()==Material.WATER && Math.abs(before-Stamina.remaining(one)-16)<.00001
                        && (other==Material.ICE ? next.getType()==other : next.getType()!=other),
                        "mixed draw state="+next.getType()+" debit="+(before-Stamina.remaining(one)));
                if (other == Material.GRASS_BLOCK) {
                    var regrowth = CoreAbility.getAbilities(one,com.projectsevenhavens.waterbending.plant.PlantRegrowth.class)
                            .stream().filter(draw -> next.equals(draw.getBlock())).findFirst().orElseThrow();
                    long left = regrowth.getTime()-System.currentTimeMillis();
                    var grass = next.getRelative(BlockFace.EAST);
                    put(grass,Material.GRASS_BLOCK);
                    var state = next.getState();
                    state.setType(Material.GRASS_BLOCK);
                    var spread = new org.bukkit.event.block.BlockSpreadEvent(next,grass,state);
                    Bukkit.getPluginManager().callEvent(spread);
                    require(spread.isCancelled() && next.getType()==Material.DIRT && left>119000 && left<=120000,
                            "spent turf timer="+left+" guarded="+spread.isCancelled());
                }
            });
        }

        group("plant follow-up");
        once("arm WaterManipulation with a single turf selection", () -> {
            bind("WaterManipulation");
            put(b(7,0,8),Material.GRASS_BLOCK);
            put(b(8,0,5),Material.GRASS_BLOCK);
            put(b(5,0,6),Material.GRASS_BLOCK);
            put(b(7,0,5),Material.STONE);
            put(b(5,0,4),Material.STONE);
            top(one,b(7,0,8));
            sneak(one,true);
            sneak(one,false);
            var shot = active(WaterManipulation.class);
            require(shot.isPrepared() && before==Stamina.remaining(one),"first plant unprepared");
            face(one,at(7.5,1,4.5),null);
            punch(one);
            require(shot.isProgressing() && b(7,0,8).getType()==Material.DIRT && bp(one).isOnCooldown("WaterManipulation"),
                    "no finite first draw");
            protect(b(8,0,5));
        });
        until("first plant head flying",15,() -> {
            var shot=active(WaterManipulation.class);
            return shot.isProgressing() && !shot.isSettingUp();
        });
        once("cooldown only steers", () -> {
            before=Stamina.remaining(one);
            punch(one);
            require(CoreAbility.getAbilities(one,WaterManipulation.class).size()==1
                    && b(5,0,6).getType()==Material.GRASS_BLOCK && Stamina.remaining(one)==before, "extra early draw");
        });
        once("single punch finds another permitted plant", () -> {
            bp(one).removeCooldown("WaterManipulation");
            before = Stamina.remaining(one);
            punch(one);
            var shots = List.copyOf(CoreAbility.getAbilities(one,WaterManipulation.class));
            require(shots.size()==2 && shots.stream().allMatch(WaterManipulation::isProgressing)
                    && b(5,0,6).getType()==Material.DIRT && b(8,0,5).getType()==Material.GRASS_BLOCK
                    && b(7,0,5).getType()==Material.STONE && b(5,0,4).getType()==Material.STONE
                    && bp(one).isOnCooldown("WaterManipulation") && Math.abs(before-Stamina.remaining(one)-16)<.00001,
                    "draws="+shots.size()+" plant="+b(5,0,6).getType()+" debit="+(before-Stamina.remaining(one)));
        });
        until("second draw also clears the ground",16,() -> CoreAbility.getAbilities(one,WaterManipulation.class).stream()
                .anyMatch(shot -> !shot.isSettingUp() && shot.getLocation().getBlockX()<=6 && shot.getLocation().getBlockZ()>6));
        once("no eligible supplies never charges", () -> {
            bp(one).removeCooldown("WaterManipulation");
            before=Stamina.remaining(one);
            punch(one);
            require(!bp(one).isOnCooldown("WaterManipulation") && Stamina.remaining(one)==before
                    && b(8,0,5).getType()==Material.GRASS_BLOCK, "exhausted chain spent");
            protect(null);
            bp(one).getSubElements().remove(Element.PLANT);
        });
        once("lost access blocks substitution", () -> {
            before=Stamina.remaining(one);
            punch(one);
            require(!bp(one).isOnCooldown("WaterManipulation") && Stamina.remaining(one)==before
                    && b(8,0,5).getType()==Material.GRASS_BLOCK,"ignores plant permission");
            bp(one).getSubElements().add(Element.PLANT);
            edit("Properties.Water.DynamicSourcing",false);
        });
        once("water toggle blocks substitution", () -> {
            before=Stamina.remaining(one);
            punch(one);
            require(!bp(one).isOnCooldown("WaterManipulation") && Stamina.remaining(one)==before
                    && b(8,0,5).getType()==Material.GRASS_BLOCK, "water toggle ignored");
        });

        group("direct covered ground");
        once("mark soil through both halves of a plant", () -> {
            bind("EarthBlast");
            put(b(7,0,8),Material.GRASS_BLOCK);
            tallGrass(7,8);
            aim(one,mid(b(7,2,8)));
            sneak(one,true);
            sneak(one,false);
            var shot=active(EarthBlast.class);
            require(b(7,0,8).equals(shot.getSourceBlock()) && !shot.isProgressing() && before==Stamina.remaining(one),
                    "wrong ground under tall grass");
            face(one,at(7.5,1,4.5),null);
            put(b(7,2,12),Material.GLASS);
            Block outline=BlockSource.aimed(one,12);
            Location target=BlockSource.projectileAim(one,12,.65,entity -> false);
            punch(one);
            require(shot.isProgressing() && bp(one).isOnCooldown("EarthBlast")
                    && b(7,2,8).equals(outline) && target!=null && b(7,2,12).equals(target.getBlock()),
                    "covered launch active="+shot.isProgressing()+" removed="+shot.isRemoved()
                    +" outline="+(outline==null ? "none" : outline.getType())
                    +" aim="+(target==null ? "none" : target.getBlock().getType()));
        });
        until("direct shot clears the tall plant",26,() -> active(EarthBlast.class).getLocation().getZ()>9);
        until("the glass behind the plant ends the flight",24,() -> {
            if (CoreAbility.hasAbility(one,EarthBlast.class)) return false;
            checkDebris(14, false, Material.GRASS_BLOCK, Material.GLASS);
            var impact = mid(b(7,2,12));
            for (var chip : parts("psh.debris"))
                require(chip.getLocation().distanceSquared(impact) < 4,
                        "chips away from the glass " + chip.getLocation().toVector());
            return true;
        });
        once("restore original soil and both halves", () -> {
            settleGap(b(7,0,8));
            require(b(7,0,8).getType()==Material.GRASS_BLOCK && b(7,1,8).getType()==Material.TALL_GRASS
                    && b(7,2,8).getType()==Material.TALL_GRASS && !TempBlock.owns(b(7,0,8))
                    && b(7,2,12).getType()==Material.GLASS, "soil=" + b(7,0,8).getBlockData()
                    + " owned=" + TempBlock.owns(b(7,0,8)) + " lower=" + b(7,1,8).getBlockData()
                    + " upper=" + b(7,2,8).getBlockData() + " barrier=" + b(7,2,12).getBlockData());
            require(displays()==parts("psh.debris").size(), "EarthBlast model survived obstruction, displays="
                    + displays() + " chips=" + parts("psh.debris").size());
            put(b(7,2,11),Material.WATER);
            Location target=BlockSource.projectileBlockAim(one,12,null);
            require(target!=null && b(7,2,11).equals(target.getBlock()), "ignored water behind the plant");
            put(b(7,2,11),Material.AIR);
        });
        // The restoration check used the first tick of the impact's 14-tick cleanup window.
        until("no model or chips remain at the glass", 13, () -> {
            int chips = parts("psh.debris").size(), totalDisplays = displays();
            require(totalDisplays == chips && (chips == 0 || elapsed < 12),
                    "after impact ticks=" + (elapsed+2) + " displays=" + totalDisplays + " chips=" + chips);
            return totalDisplays == 0;
        });

        group("mixed plant repeat");
        once("fire from turf with a tall plant nearby", () -> {
            bind("WaterManipulation");
            put(b(7,0,8),Material.GRASS_BLOCK);
            put(b(5,0,5),Material.DIRT);
            tallGrass(5,5);
            top(one,b(7,0,8));
            sneak(one,true);
            sneak(one,false);
            face(one,at(7.5,1,4.5),null);
            punch(one);
            require(active(WaterManipulation.class).isProgressing() && b(7,0,8).getType()==Material.DIRT, "first draw");
            protect(b(5,2,5));
        });
        once("do not draw a protected upper half", () -> {
            bp(one).removeCooldown("WaterManipulation");
            before=Stamina.remaining(one);
            punch(one);
            require(b(5,1,5).getType()==Material.TALL_GRASS && b(5,2,5).getType()==Material.TALL_GRASS
                    && !bp(one).isOnCooldown("WaterManipulation") && before==Stamina.remaining(one), "partial plant payment");
            protect(null);
        });
        once("take both halves for one activation", () -> {
            before=Stamina.remaining(one);
            punch(one);
            require(Math.abs(before-Stamina.remaining(one)-16)<.00001 && b(5,1,5).getType().isAir()
                    && b(5,2,5).getType().isAir() && CoreAbility.getAbilities(one,WaterManipulation.class).size()==2
                    && bp(one).isOnCooldown("WaterManipulation"), "double plant debit="+(before-Stamina.remaining(one)));
        });
        until("tall plant head reaches open air",16,() -> CoreAbility.getAbilities(one,WaterManipulation.class).stream()
                .anyMatch(shot -> !shot.isSettingUp() && shot.getLocation().getX()<6.5 && shot.getLocation().getZ()>6));
        once("one regrowth record per plant", () -> {
            for (var shot : List.copyOf(CoreAbility.getAbilities(one,WaterManipulation.class))) shot.remove();
            var draws=List.copyOf(CoreAbility.getAbilities(one,com.projectsevenhavens.waterbending.plant.PlantRegrowth.class));
            require(draws.size()==2, "mixed plants counted "+draws.size());
            for (var draw : draws) draw.remove();
            require(b(7,0,8).getType()==Material.GRASS_BLOCK && b(5,1,5).getType()==Material.TALL_GRASS
                    && b(5,2,5).getType()==Material.TALL_GRASS && b(5,0,5).getType()==Material.DIRT, "lost mixed plants");
        });

        group("plant follow-up lifetime");
        once("use a plant, retire flight and leave the crosshair level", () -> {
            bind("WaterManipulation");
            put(b(7,0,8),Material.GRASS_BLOCK);
            put(b(4,0,4),Material.GRASS_BLOCK);
            top(one,b(7,0,8));
            sneak(one,true);
            sneak(one,false);
            face(one,at(7.5,1,4.5),null);
            punch(one);
            require(active(WaterManipulation.class).isProgressing(), "no first flight");
        });
        until("first flight ended",90,() -> !CoreAbility.hasAbility(one,WaterManipulation.class));
        once("no blind draw through glass", () -> {
            bp(one).removeCooldown("WaterManipulation");
            for (int y=1;y<=3;y++) put(b(6,y,4),Material.GLASS);
            before=Stamina.remaining(one);
            sneak(one,true);
            sneak(one,false);
            punch(one);
            require(b(4,0,4).getType()==Material.GRASS_BLOCK && Stamina.remaining(one)==before
                    && !bp(one).isOnCooldown("WaterManipulation"),"drew through barrier");
        });
        once("cleared path allows a fresh shot without a flying head", () -> {
            for (int y=1;y<=3;y++) put(b(6,y,4),Material.AIR);
            punch(one);
            require(active(WaterManipulation.class).isProgressing() && b(4,0,4).getType()==Material.DIRT
                    && bp(one).isOnCooldown("WaterManipulation"), "lost remembered plant after flight");
        });
        once("away and back clears automatic draws", () -> {
            put(b(9,0,4),Material.GRASS_BLOCK);
            bp(one).removeCooldown("WaterManipulation");
            for (int next : new int[]{1,0}) {
                int old=one.getInventory().getHeldItemSlot();
                var change=new PlayerItemHeldEvent(one,old,next);
                Bukkit.getPluginManager().callEvent(change);
                require(!change.isCancelled(),"slot denied");
                one.getInventory().setHeldItemSlot(next);
            }
            before=Stamina.remaining(one);
            punch(one);
            require(b(9,0,4).getType()==Material.GRASS_BLOCK && before==Stamina.remaining(one)
                    && !bp(one).isOnCooldown("WaterManipulation"),"slot change retained draw");
        });
    }

    private void airSelections() {
        for (boolean water : new boolean[]{true,false}) {
            String name = water ? "WaterManipulation" : "EarthBlast";
            int cost = water ? 16 : 24;
            group(name + " air selection");
            once("prime, then shift and punch without looking down", () -> {
                bind(name);
                put(b(7,0,8), water ? Material.GRASS_BLOCK : Material.ANDESITE);
                if (water) put(b(9,0,6),Material.GRASS_BLOCK);
                top(one,b(7,0,8));
                sneak(one,true);
                sneak(one,false);
                face(one,at(7.5,1,4.5),null);
                punch(one);
                require(bp(one).isOnCooldown(name), "no initial launch");
                before=Stamina.remaining(one);
                sneak(one,true);
                if (water) sneak(one,false);
            });
            // A follow-up request lasts 12 simulation ticks, but cooldowns use wall time.
            // Keep both punches early even when Spigot is catching up on delayed ticks.
            until("buffer two punches during natural cooldown",18,() -> {
                var timer=bp(one).getCooldowns().get(name);
                long left=timer==null ? 0 : timer.getCooldown()-System.currentTimeMillis();
                require(left>0,"cooldown expired before early punches");
                if (left>250) return false;
                punch(one);
                punch(one);
                if (!water) sneak(one,false);
                require(before==Stamina.remaining(one) && bp(one).isOnCooldown(name),
                        "early punches bypassed cooldown");
                require(water ? b(9,0,6).getType()==Material.GRASS_BLOCK
                        && CoreAbility.getAbilities(one,WaterManipulation.class).stream().anyMatch(WaterManipulation::isPrepared)
                        : CoreAbility.getAbilities(one,EarthBlast.class).stream().anyMatch(s -> !s.isProgressing()
                        && !s.getSourceBlock().equals(b(7,0,8)) && !TempBlock.owns(s.getSourceBlock())),
                        "no free follow-up mark");
                log("MEASURE " + name + " buffered with " + left + " ms remaining at tick " + CoreAbility.getCurrentTick());
                return true;
            });
            until("early input releases exactly once at natural recovery",18,() -> {
                if (Stamina.remaining(one) == before) {
                    if (elapsed==17) {
                        var timer=bp(one).getCooldowns().get(name);
                        throw new IllegalStateException("no debit, cooldown ms="
                                + (timer==null ? "retired" : timer.getCooldown()-System.currentTimeMillis())
                                + " armed="+DynamicSources.armed(one,name)+" displays="+displays());
                    }
                    return false;
                }
                long flying = water ? CoreAbility.getAbilities(one,WaterManipulation.class).stream()
                        .filter(WaterManipulation::isProgressing).count() : CoreAbility.getAbilities(one,EarthBlast.class)
                        .stream().filter(EarthBlast::isProgressing).count();
                require(flying==2 && bp(one).isOnCooldown(name) && Math.abs(before-Stamina.remaining(one)-cost)<.00001
                        && (!water || b(9,0,6).getType()==Material.DIRT), "flying="+flying+" debit="+(before-Stamina.remaining(one)));
                log("MEASURE " + name + " air follow-up flying=" + flying + " debit=" + (before-Stamina.remaining(one)));
                return true;
            });
            once("cancel another request before it can fire", () -> {
                if (water) put(b(5,0,6),Material.GRASS_BLOCK);
                before=Stamina.remaining(one);
                sneak(one,true);
                punch(one);
                sneak(one,false);
                edit("Properties."+(water ? "Water" : "Earth")+".DynamicSourcing",false);
                bp(one).removeCooldown(name);
            });
            waitTicks(2);
            once("disabled sourcing cancels pending punch", () -> {
                require(Stamina.remaining(one)==before && !bp(one).isOnCooldown(name)
                        && (!water || b(5,0,6).getType()==Material.GRASS_BLOCK), "disabled draw fired");
            });
            until("cancelled selection cue expires",9,() -> displays()==0);
        }
    }

    private void oakLeaves(Block cell) {
        // A single unsupported leaf otherwise decays on a random tick during the input sequence.
        put(cell,Material.OAK_LEAVES);
        var leaves=(org.bukkit.block.data.type.Leaves)cell.getBlockData();
        leaves.setPersistent(true);
        cell.setBlockData(leaves,false);
    }

    private void tallGrass(int x, int z) {
        for (int y=1;y<=2;y++) {
            Block block = b(x,y,z);
            put(block,Material.TALL_GRASS);
            var grass = (org.bukkit.block.data.Bisected) block.getBlockData();
            grass.setHalf(y==1 ? org.bukkit.block.data.Bisected.Half.BOTTOM : org.bukkit.block.data.Bisected.Half.TOP);
            block.setBlockData(grass,false);
        }
    }

    private void markBridge(Block source) {
        top(one,source);
        sneak(one,true);
        sneak(one,false);
        face(one,at(7.5,1,4.5),null);
    }

    private void awaitBridge() {
        until("intake delivers the first supply",24,() -> {
            require(!bridge.isRemoved() && displays()==0,"bridge lost its supply or used displays");
            if (!bp(one).isOnCooldown("IceBridge")) {
                require(Stamina.remaining(one)==before && bridge.activeSections()==0,"bridge spent or built in transit");
                return false;
            }
            require(before-Stamina.remaining(one)+.001>=Stamina.activationCost(bridge),
                    "cooldown without arrival or activation cost");
            return true;
        });
    }

    private void bridgeLimits() {
        group("cancel bridge intake");
        once("start a long draw", () -> {
            put(b(7,0,13),Material.WATER);
            put(b(7,0,5),Material.AIR);
            bind("IceBridge");
            top(one,b(7,0,13));
            punch(one);
            bridge=active(IceBridge.class);
        });
        until("cancel before any construction",12,() -> {
            Location head=WaterIntake.head(bridge);
            require(!bridge.isRemoved() && bridge.activeSections()==0 && b(7,0,5).getType().isAir()
                    && Stamina.remaining(one)==before && !bp(one).isOnCooldown("IceBridge"), "early bridge payment");
            if (head==null || head.getZ()>11.5) return false;
            Block cell=head.getBlock();
            requireIntake(cell,bridge,0);
            punch(one);
            require(bridge.isRemoved() && WaterIntake.head(bridge)==null && bridge.activeSections()==0
                    && b(7,0,13).getType()==Material.WATER && Stamina.remaining(one)==before
                    && !bp(one).isOnCooldown("IceBridge"),"interrupted bridge charged or stayed live");
            clearedLane();
            return true;
        });

        group("bridge footing");
        once("no ice or debit while submerged", () -> {
            put(b(5,0,4),Material.ICE);
            for (int y=0;y<=2;y++) put(b(7,y,4),Material.WATER);
            bind("IceBridge");
            one.setSwimming(true);
            punch(one);
            require(!CoreAbility.hasAbility(one,IceBridge.class) && before==Stamina.remaining(one)
                    && !bp(one).isOnCooldown("IceBridge") && b(7,1,4).getType()==Material.WATER
                    && b(7,2,4).getType()==Material.WATER, "iced or charged swimmer");
            one.setSwimming(false);
        });

        group("bridge from bank");
        once("freeze both lanes when the facing tile was the selected supply", () -> {
            for (int x=6;x<=7;x++) for (int z=5;z<=8;z++) put(b(x,0,z),Material.WATER);
            bind("IceBridge");
            punch(one);
            require(!CoreAbility.hasAbility(one,IceBridge.class) && before==Stamina.remaining(one)
                    && !bp(one).isOnCooldown("IceBridge"), "bridge guessed a nearby lake");
            top(one,b(7,0,5));
            punch(one);
            bridge=active(IceBridge.class);
        });
        awaitBridge();
        until("both first lanes freeze",14,() -> b(7,0,5).getType()==Material.ICE && b(6,0,5).getType()==Material.ICE);
        once("step onto the bank", () -> {
            Block source=bridge.getSourceBlock();
            require(b(7,0,5).getType()==Material.ICE && b(6,0,5).getType()==Material.ICE
                    && source!=null && source.getType()==Material.WATER && !TempBlock.owns(source),
                    "hole at first step "+b(7,0,5).getType()+" "+b(6,0,5).getType());
            face(one,at(7.5,1,5.55),null);
        });
        until("renew from open water while advancing",16,() -> !bridge.isRemoved()
                && b(7,0,6).getType()==Material.ICE && b(6,0,6).getType()==Material.ICE
                && bridge.getSourceBlock().getType()==Material.WATER);
        once("restore the shore", () -> {
            face(one,at(7.5,1,4.5),null);
            bridge.remove();
            for (int x=6;x<=7;x++) for (int z=5;z<=6;z++) {
                Block cell=b(x,0,z);
                TempBlock.get(cell).revertBlock();
                require(cell.getType()==Material.WATER && ((Levelled)cell.getBlockData()).getLevel()==0
                        && !TempBlock.hasRecoveryRecord(cell),"lost bank water");
            }
            bp(one).removeCooldown("IceBridge");
            punch(one);
            require(active(IceBridge.class).getSourceBlock().getType()==Material.WATER, "no repeat bridge");
        });

        group("bridge at water surface");
        once("freeze at surface level and leave the lone supply intact", () -> {
            put(b(7,0,4),Material.WATER);
            for (int x=6;x<=7;x++) put(b(x,0,5),Material.AIR);
            bind("IceBridge");
            markBridge(b(7,0,4));
            punch(one);
            bridge=active(IceBridge.class);
        });
        awaitBridge();
        once("keep the surface supply", () -> {
            require(b(7,0,4).equals(bridge.getSourceBlock()) && b(7,0,4).getType()==Material.WATER
                    && b(7,0,5).getType()==Material.ICE && b(6,0,5).getType()==Material.ICE
                    && b(7,1,5).getType().isAir(), "surface height or lost supply");
        });

        group("bridge swimmer below");
        once("leave an opening over a second swimmer", () -> {
            put(b(5,0,4),Material.ICE);
            for (int y=-2;y<=0;y++) put(b(7,y,5),Material.WATER);
            put(b(6,0,5),Material.WATER);
            face(two,at(7.5,-1.9,5.5),null);
            two.setSwimming(true);
            bind("IceBridge");
            markBridge(b(5,0,4));
            punch(one);
            bridge=active(IceBridge.class);
        });
        awaitBridge();
        once("keep the swimming lane open", () -> {
            require(b(7,0,5).getType()==Material.WATER && !TempBlock.owns(b(7,0,5))
                    && b(6,0,5).getType()==Material.ICE,"roof over second swimmer or missing safe lane");
            two.setSwimming(false);
            face(two,at(12.5,1,13.5),null);
        });

        group("bridge sky");
        once("no midair reset", () -> {
            put(b(5,0,4),Material.ICE);
            face(one,at(7.5,4,4.5),null);
            bind("IceBridge");
            punch(one);
            require(!CoreAbility.hasAbility(one,IceBridge.class) && before==Stamina.remaining(one)
                    && b(7,3,4).getType().isAir(), "airborne launch");
        });

        group("bridge ceiling");
        once("open a ravine", () -> {
            for (int x=6;x<=7;x++) for (int z=5;z<=11;z++) for (int y=-2;y<=0;y++) put(b(x,y,z),Material.AIR);
            put(b(5,0,4),Material.PACKED_ICE);
            bind("IceBridge");
            markBridge(b(5,0,4));
            punch(one);
            bridge=active(IceBridge.class);
        });
        awaitBridge();
        once("jump at the edge", () -> face(one,at(7.5,2.1,4.7),null));
        until("first jump allowed",5,() -> b(7,1,5).getType()==Material.ICE);
        once("land on the first step", () -> face(one,at(7.5,2,5.5),null));
        until("continue above the gap",4,() -> b(7,1,6).getType()==Material.ICE);
        once("jump again above ice", () -> face(one,at(7.5,3.1,5.6),null));
        waitTicks(2);
        once("no second preview", () -> {
            require(b(7,2,6).getType().isAir() && b(6,2,6).getType().isAir(), "second staircase preview");
            face(one,at(7.5,3.1,6.6),null);
        });
        waitTicks(2);
        once("repeated jump stays level", () -> {
            require(!bridge.isRemoved() && b(7,1,7).getType()==Material.ICE && b(7,2,7).getType().isAir()
                    && b(7,2,6).getType().isAir(),"deck used itself as ground");
            face(one,at(7.5,2,7.5),null);
            put(b(7,1,8),Material.STONE);
        });
        waitTicks(2);
        once("reach real stone", () -> face(one,at(7.5,2,8.5),null));
        waitTicks(2);
        once("jump from new ground", () -> face(one,at(7.5,3.1,8.6),null));
        until("next step uses real ground",5,() -> b(7,2,9).getType()==Material.ICE);
        once("fall in while building", () -> {
            put(b(7,1,10),Material.WATER);
            face(one,at(7.5,1,10.5),null);
        });
        until("stop before trapping swimmer",4,() -> bridge.isRemoved() && b(7,1,10).getType()==Material.WATER
                && b(7,2,10).getType().isAir());

        group("bridge cover");
        once("leave protected tall grass alone", () -> {
            put(b(5,0,4),Material.ICE);
            put(b(7,1,5),Material.SHORT_GRASS);
            tallGrass(6,5);
            protect(b(6,2,5));
            bind("IceBridge");
            markBridge(b(5,0,4));
            punch(one);
            bridge=active(IceBridge.class);
        });
        awaitBridge();
        once("jump over cover", () -> face(one,at(7.5,2.15,4.7),null));
        until("overwrite grass on the step",4,() -> b(7,1,5).getType()==Material.ICE);
        once("respect the protected half", () -> {
            require(b(6,1,5).getType()==Material.TALL_GRASS && b(6,2,5).getType()==Material.TALL_GRASS,"cut protected half");
            protect(null);
            tallGrass(7,6);
            put(b(6,1,6),Material.WHEAT);
            face(one,at(7.5,2,5.5),null);
        });
        until("both plant halves borrowed",4,() -> b(7,1,6).getType()==Material.ICE && b(7,2,6).getType().isAir());
        once("restore cover without harvesting", () -> {
            require(b(6,1,6).getType()==Material.WHEAT,"crop overwritten");
            face(one,at(7.5,1,4.5),null);
            bridge.remove();
            for (int z=5;z<=6;z++) TempBlock.get(b(7,1,z)).revertBlock();
            require(b(7,1,5).getType()==Material.SHORT_GRASS && b(7,1,6).getType()==Material.TALL_GRASS
                    && b(7,2,6).getType()==Material.TALL_GRASS && !TempBlock.hasRecoveryRecord(b(7,2,6))
                    && ((org.bukkit.block.data.Bisected)b(7,2,6).getBlockData()).getHalf()==org.bukkit.block.data.Bisected.Half.TOP,
                    "short or tall cover recovery");
        });
    }

    private int ringWater(int x, int z) { return ringWater(x, z, x); }

    // Scan the union once. With the wider orbit, neighbors share two search columns.
    private int ringWater(int x, int z, int endX) {
        int count = 0;
        for (int i=x-3;i<=endX+3;i++) for (int k=z-3;k<=z+3;k++) for (int y=1;y<=2;y++) {
            Block cell = b(i,y,k);
            if (cell.getType()!=Material.WATER) continue;
            var layer = TempBlock.get(cell);
            require(layer!=null && layer.isExposed() && !layer.isBendableSource()
                    && layer.getAbility().orElse(null) instanceof WaterRing && !WaterAbility.isSource(one,cell)
                    && !WaterAbility.isSource(two,cell), "unowned or reusable ring water " + cell);
            count++;
        }
        return count;
    }

    private void pendingRing() {
        require(!ring.isRemoved() && ring.remaining()==0 && ring.getLocations().isEmpty() && !ring.isCollidable()
                && displays()==0 && Stamina.remaining(one)==before && !bp(one).isOnCooldown("WaterRing"),
                "early ring guard, shot, display or payment");
    }

    private void beginRing(Block source) {
        bind("WaterRing");
        top(one,source);
        sneak(one,true);
        ring=active(WaterRing.class);
        sneak(one,false);
        pendingRing();
    }

    private void awaitRing(Block source) {
        until("draw four portions",24,() -> {
            if (ring.remaining()==0) { pendingRing(); return false; }
            require(ring.remaining()==4 && displays()==0 && !ring.isFrozen() && ringWater(7,4)==4
                    && WaterIntake.head(ring)==null, "initial water reserve " + ring.remaining() + " water=" + ringWater(7,4));
            require(source.getType()==Material.WATER && Stamina.remaining(one)<before
                    && bp(one).isOnCooldown("WaterRing"), "source payment");
            return true;
        });
    }

    private void formRing() { formRing(b(7,0,8)); }

    private void formRing(Block source) {
        once("draw from the pool", () -> {
            put(source,Material.WATER);
            beginRing(source);
        });
        awaitRing(source);
    }

    private void requireIntake(Block cell, CoreAbility owner, int level) {
        TempBlock water=TempBlock.get(cell);
        require(cell.getType()==Material.WATER && water!=null && water.isExposed() && !water.isBendableSource()
                && water.getAbility().orElse(null)==owner && water.surface()==ElementalPart.WATER_SCREEN
                && ((Levelled)cell.getBlockData()).getLevel()==level
                && !WaterAbility.isSource(one,cell) && !WaterAbility.isSource(two,cell) && displays()==0,
                "invalid intake at "+cell.getY()+"/"+cell.getZ()+": "+cell.getBlockData()+" expected level "+level);
    }

    private void clearedLane() {
        for (int z=5;z<=13;z++) for (int y=1;y<=3;y++) {
            Block cell=b(7,y,z);
            require(cell.getType().isAir() && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell),
                    "intake left a block or recovery entry at "+y+"/"+z);
        }
    }

    // Draw along -Z. Inspect the actual water, including the two shallower trailing cells.
    private List<Block> intakeLane() {
        pendingRing();
        Location head=WaterIntake.head(ring);
        require(head!=null && Math.abs(head.getX()-7.5)<.01 && head.getZ()>6 && head.getZ()<=13.5,
                "missing or off-course intake head "+head);
        List<Block> wet=new ArrayList<>();
        for (int z=5;z<=13;z++) for (int y=3;y>=1;y--) {
            Block cell=b(7,y,z);
            if (!cell.getType().isAir()) wet.add(cell);
        }
        require(!wet.isEmpty() && wet.getFirst().equals(head.getBlock()),"missing real water head "+head);
        require(wet.size()<=3,"unbounded intake "+wet.size());
        requireIntake(wet.getFirst(),ring,0);
        if (wet.size()>=2) requireIntake(wet.get(1),ring,7);
        if (wet.size()==3) requireIntake(wet.getLast(),ring,6);
        return wet;
    }

    private void requireEastFace(Block cell) {
        Location eye=two.getEyeLocation();
        var hit=world.rayTraceBlocks(eye,eye.getDirection(),1,org.bukkit.FluidCollisionMode.ALWAYS,false);
        require(hit!=null && cell.equals(hit.getHitBlock()) && hit.getHitBlockFace()==BlockFace.EAST,
                "expected a first-tick east face contact on "+cell.getLocation().toVector()+", got "+hit);
    }

    private void interruptIntake(boolean fire) {
        group(fire ? "fire against the intake tail" : "cold against the intake head");
        double[] prior = new double[1];
        once("draw from sixteen plants", () -> {
            for (int x=6;x<=9;x++) for (int z=13;z<=16;z++) put(b(x,0,z),Material.GRASS_BLOCK);
            beginRing(b(7,0,13));
            punch(one);
            pendingRing();
        });
        until("reach the middle of the lane",12,() -> {
            List<Block> wet=intakeLane();
            return wet.size()==3 && wet.getFirst().getZ()<=10;
        });
        until("intercept before the plants are spent", 4, () -> {
            List<Block> wet=intakeLane();
            require(wet.size()==3,"missing tail before interception");
            // At half a block per tick this head will still occupy its cell on the next pulse step.
            if (!fire && WaterIntake.head(ring).getZ()-wet.getFirst().getZ()<.5) return false;
            Block contact=fire ? wet.getLast() : wet.getFirst();
            Location hit=mid(contact);
            bind(two,fire ? "FireBlast" : "PhaseChange",1);
            if (fire) {
                face(two,at(11.5,1,hit.getZ()),hit);
                punch(two);
                FireBlast shot=active(two,FireBlast.class);
                rule(Reaction.WATER_EXTINGUISHES_FIRE,false);
                require(!ContactFields.intercept(shot,hit) && wet.equals(intakeLane()),"disabled fire cut the draw");
                rule(Reaction.WATER_EXTINGUISHES_FIRE,true);
                protect(contact);
                require(!ContactFields.intercept(shot,hit) && wet.equals(intakeLane()),"fire crossed protection");
                protect(null);
                vetoedContacts=0;
                vetoClash=true;
                require(!ContactFields.intercept(shot,hit) && vetoedContacts==1 && wet.equals(intakeLane()),
                        "canceled contact changed the draw");
                vetoClash=false;
                shot.setCollisionRadius(.2);
                shot.setSpeed(140);
                shot.progress();
                require(shot.isRemoved(),"incoming fire survived the tail");
                require(ring.isRemoved(),"incoming fire did not interrupt the tail");
            } else {
                // Aim below the fluid surface on the east face. The hit's floored X is in air.
                face(two,at(8.45,1,hit.getZ()),hit.clone().add(.41,.12,0));
                requireEastFace(contact);
                prior[0]=Stamina.remaining(two);
                rule(Reaction.COLD_FREEZES_WATER,false);
                punch(two);
                require(wet.equals(intakeLane()) && Stamina.remaining(two)==prior[0]
                        && !CoreAbility.hasAbility(two,PhaseChange.class),"disabled cold cut the draw");
                rule(Reaction.COLD_FREEZES_WATER,true);
                punch(two);
                active(two,PhaseChange.class);
                require(wet.equals(intakeLane()) && Stamina.remaining(two)==prior[0],"cold skipped travel");
            }
            return true;
        });
        until("verify interruption and unpaid draw",4,() -> {
            if (!fire && CoreAbility.hasAbility(two,PhaseChange.class)) {
                pendingRing();
                return false;
            }
            if (!fire) require(Stamina.remaining(two)<prior[0] && bp(two).isOnCooldown("PhaseChangeFreeze"),
                    "cold did not commit");
            require(ring.isRemoved() && WaterIntake.head(ring)==null && ring.remaining()==0
                    && !bp(one).isOnCooldown("WaterRing") && Stamina.remaining(one)==before && displays()==0,
                    "interrupted draw formed or spent a reserve");
            clearedLane();
            for (int x=6;x<=9;x++) for (int z=13;z<=16;z++)
                require(b(x,0,z).getType()==Material.GRASS_BLOCK,"interrupted draw dried a plant");
            require(CoreAbility.getAbilities(one,com.projectsevenhavens.waterbending.plant.PlantRegrowth.class).isEmpty(),
                    "interrupted draw scheduled regrowth");
            return true;
        });
    }

    private void water() {
        group("held water");
        once("raise a wall from the river", () -> {
            edit("Abilities.Water.Surge.Wall.Range",4);
            put(b(7,0,7),Material.WATER);
            bind("Surge");
            one.setSneaking(true);
            top(one,b(7,0,7));
            punch(one);
            active(SurgeWall.class);
            face(one,at(7.5,1,4.5),null);
        });
        until("wall water is held",40,() -> {
            active(SurgeWall.class);
            if (SurgeWall.getWallBlocks().size()<4) return false;
            Block target=SurgeWall.getWallBlocks().keySet().stream()
                    .filter(cell -> cell.getY()==floor+2 && cell.getX()==7 && cell.getType()==Material.WATER)
                    .findFirst().orElseThrow();
            layer=TempBlock.get(target);
            return layer!=null && layer.surface()==ElementalPart.HELD_WATER;
        });
        double[] prior = new double[1];
        boolean[] pvp = new boolean[1];
        // A remote freeze only commits when its pulse arrives. Hold PvP off through impact.
        until("honor PvP through wall contact", 8, () -> {
            if (elapsed==0) pvp[0]=world.getPVP();
            boolean waiting=false;
            try {
                if (elapsed==0) {
                    bind(two,"PhaseChange",1);
                    var point=mid(layer.getBlock());
                    face(two,point.clone().add(0,-1.5,2.4),point);
                    prior[0]=Stamina.remaining(two);
                    world.setPVP(false);
                    punch(two);
                    active(two,PhaseChange.class);
                }
                require(!world.getPVP() && layer.surface()==ElementalPart.HELD_WATER && Stamina.remaining(two)==prior[0]
                        && !bp(two).isOnCooldown("PhaseChangeFreeze")
                        && b(7,0,7).getType()==Material.WATER,"enemy phase while PvP off, wall="+layer.surface()
                        +" river="+b(7,0,7).getType()+" prior="+prior[0]+" after="+Stamina.remaining(two)+" pvp="+world.getPVP());
                if (!CoreAbility.hasAbility(two,PhaseChange.class)) return true;
                require(elapsed<7,"denied pulse did not retire");
                waiting=true;
                return false;
            } finally { if (!waiting) world.setPVP(pvp[0]); }
        });
        once("honor PvP and cold options", () -> {
            rule(Reaction.COLD_FREEZES_WATER,false);
            punch(two);
            require(layer.surface()==ElementalPart.HELD_WATER && Stamina.remaining(two)==prior[0]
                    && !CoreAbility.hasAbility(two,PhaseChange.class),"disabled held cold");
            rule(Reaction.COLD_FREEZES_WATER,true);
            punch(two);
            active(two,PhaseChange.class);
            require(layer.surface()==ElementalPart.HELD_WATER && Stamina.remaining(two)==prior[0],"instant wall freeze");
        });
        until("paid cold pulse reaches wall", 6, () -> {
            if (CoreAbility.hasAbility(two,PhaseChange.class)) return false;
            require(layer.surface()==ElementalPart.HELD_ICE && Stamina.remaining(two)<prior[0]
                    && bp(two).isOnCooldown("PhaseChangeFreeze"),
                    "wall phase " + layer.surface() + " cooldown=" + bp(two).isOnCooldown("PhaseChangeFreeze"));
            return true;
        });
        waitTicks(3);
        once("melt only the frozen cell", () -> {
            var point=mid(layer.getBlock());
            require(layer.isExposed() && layer.getBlock().getType()==Material.ICE,"phase lost at refresh");
            require(SurgeWall.getWallBlocks().keySet().stream().filter(c->c.getType()==Material.ICE).count()==1,"phase spread");
            bind(two,"HeatControl",2);
            face(two,point.clone().add(0,-1.5,1.55),point);
            punch(two);
            active(two,HeatControl.class);
            require(layer.surface()==ElementalPart.HELD_ICE,"instant wall thaw");
        });
        until("heat reaches the held ice", 6, () -> {
            if (CoreAbility.hasAbility(two,HeatControl.class)) return false;
            require(layer.isExposed() && layer.getBlock().getType()==Material.WATER
                    && layer.surface()==ElementalPart.HELD_WATER,"lost wall after thaw " + layer.surface());
            return true;
        });
        waitTicks(3);
        once("remove and verify original cell", () -> {
            active(SurgeWall.class).remove();
            require(!TempBlock.isTempBlock(layer.getBlock()) && layer.getBlock().getType().isAir()
                    && SurgeWall.getWallBlocks().isEmpty(),"old wall persisted");
        });
        interruptIntake(true);
        interruptIntake(false);
        group("liquid trail");
        once("start a draw at the pool", () -> {
            put(b(7,0,13),Material.WATER);
            beginRing(b(7,0,13));
            previous=WaterIntake.head(ring);
            require(previous!=null && previous.getZ()>=13,"intake skipped the source");
        });
        until("three real water cells travel half a block per tick",12,() -> {
            List<Block> wet=intakeLane();
            Location head=WaterIntake.head(ring);
            require(head.getZ()<previous.getZ() && Math.abs(head.distance(previous)-.5)<.001,
                    "intake step "+head.distance(previous));
            previous=head;
            return wet.size()==3 && head.getZ()<10;
        });
        awaitRing(b(7,0,13));
        waitTicks(6);
        once("real water stays contained", () -> {
            require(ringWater(7,4)==4 && displays()==0, "intake lingered or reserve water changed");
            for (int z=7;z<=13;z++) for (int y=1;y<=3;y++)
                require(b(7,y,z).getType().isAir() && !TempBlock.hasRecoveryRecord(b(7,y,z)),"trailing water remained");
            face(one,at(7.5,1,11.5),null);
        });
        waitTicks(2);
        once("no water left behind", () -> {
            require(ringWater(7,4)==0 && ringWater(7,11)==4, "moving reserve left water");
            Block changed=null;
            for(int x=5;x<=9;x++) for(int z=9;z<=13;z++) for (int y=1;y<=2;y++)
                if(b(x,y,z).getType()==Material.WATER) changed=b(x,y,z);
            require(changed!=null,"missing liquid");
            put(changed,Material.GLASS);
            ring.remove();
            require(changed.getType()==Material.GLASS && !TempBlock.hasRecoveryRecord(changed)
                    && ringWater(7,11)==0, "replacement or cleanup");
        });
        group("orbit");
        formRing();
        once("slot persistence and disabled frost", () -> {
            bind(one,"PhaseChange",2);
            aim(one, at(7.5,2.62,13.5));
            rule(Reaction.COLD_FREEZES_WATER,false);
            punch(one);
            require(!ring.isFrozen() && ring.remaining()==4 && !bp(one).isOnCooldown("PhaseChangeFreeze"), "disabled frost");
        });
        once("freeze orbit", () -> {
            rule(Reaction.COLD_FREEZES_WATER,true);
            punch(one);
            require(ring.isFrozen() && bp(one).isOnCooldown("PhaseChangeFreeze") && ring.remaining()==4
                    && ringWater(7,4)==0 && displays()==4, "freeze failed");
            face(two,at(7.5,1,13.5),null);
        });
        once("shoot exactly one shard", () -> {
            bind("WaterRing");
            aim(one,two.getEyeLocation());
            punch(one);
            require(ring.remaining()==3 && ring.getLocations().size()==1
                    && ring.elementAt(ring.getLocations().getFirst())==ElementalPart.ICE_SHOT, "shot state and accounting");
        });
        until("shard reached target",18,() -> two.getHealth() < 20 && ring.getLocations().isEmpty());
        once("dismiss and restore", () -> {
            require(displays()==3 && ring.remaining()==3, "shot retained an orbit");
            sneak(one,true);
            sneak(one,false);
            require(ring.isRemoved() && displays()==0,"dismissal");
        });
        group("independent portions");
        once("slow the shot for inspection", () -> {
            edit("Abilities.Water.WaterRing.Speed", .4);
            // Use a short configured reach so both sides of the limit fit in the arena.
            edit("Abilities.Fire.HeatControl.Melt.Range", 2);
        });
        formRing();
        once("launch unfrozen", () -> {
            face(two,at(10.5,1,9.5),null);
            aim(one, at(7.5,2.4,18.5));
            punch(one);
            require(ring.getLocations().size()==1 && ring.remaining()==3,"liquid launch");
        });
        until("in flight",18,() -> {
            previous=ring.getLocations().getFirst();
            // At 0.32 blocks per tick the next three samples share the next cell.
            // Hit the east face while it still contains this moving portion.
            return previous.getZ()>7 && previous.getZ()-previous.getBlockZ()>=.68;
        });
        once("second bender freezes moving portion", () -> {
            Location shot=ring.getLocations().getFirst();
            require(ring.elementAt(shot)==ElementalPart.WATER_SHOT && shot.getBlock().getType()==Material.WATER
                    && TempBlock.get(shot.getBlock()).getAbility().orElse(null)==ring, "not moving water");
            bind(two,"PhaseChange",1);
            // ThermalPulse never travels on its creation tick. Aim between the
            // two possible arrival positions, independent of cast ordering.
            motion=shot.toVector().subtract(previous.toVector());
            require(motion.getZ()>0 && Math.abs(shot.getX()-7.5)<.001,
                    "expected moving portion centered on its water cell, got "+shot.toVector());
            face(two,shot.clone().add(1,-1,0),shot.clone().add(motion.clone().multiply(1.5)));
            requireEastFace(shot.getBlock());
            log("RING_FROST initial shot="+shot.toVector()+" delta="+motion+" eye="+two.getEyeLocation().toVector()
                    +" aim="+two.getEyeLocation().getDirection());
            previous=shot;
            prior[0]=Stamina.remaining(two);
            punch(two);
            active(two,PhaseChange.class);
            require(ring.elementAt(shot)==ElementalPart.WATER_SHOT && prior[0]==Stamina.remaining(two),
                    "instant or prepaid freeze");
        });
        until("freeze only the moving portion",4,() -> {
            Location shot=ring.getLocations().getFirst();
            require(!ring.isFrozen() && ring.remaining()==3,"freeze changed reserve");
            var origin = CoreAbility.getAbility(two,PhaseChange.class);
            log("RING_FROST tick="+elapsed+" shot="+shot.toVector()+" kind="+ring.elementAt(shot)
                    +" cost="+(prior[0]-Stamina.remaining(two))+" cooldown="+bp(two).isOnCooldown("PhaseChangeFreeze")
                    +" pulse="+(origin==null ? "ended" : origin.getLocation()==null ? "idle" : origin.getLocation().toVector())
                    +" blocks="+(origin==null ? 0 : origin.getFrozenBlocks().size()));
            if (origin != null) return false;
            require(shot.getZ()>previous.getZ() && ring.elementAt(shot)==ElementalPart.ICE_SHOT
                    && Stamina.remaining(two)<prior[0] && bp(two).isOnCooldown("PhaseChangeFreeze"),
                    "freezing wrong group " + ring.elementAt(shot) + " at " + shot.toVector());
            return true;
        });
        once("attempt thaw from beyond reach", () -> {
            Location shot=ring.getLocations().getFirst();
            bind(two,"HeatControl",2);
            face(two,shot.clone().add(3.5,-1,0),shot.clone().add(motion.clone().multiply(3)));
            double range = ConfigManager.getConfig().getDouble("Abilities.Fire.HeatControl.Melt.Range");
            require(two.getEyeLocation().distance(shot) > range+.5, "expected out-of-range approach");
            prior[0]=Stamina.remaining(two);
            punch(two);
            active(two,HeatControl.class);
        });
        until("heat expires beyond reach",6,() -> {
            Location shot=ring.getLocations().getFirst();
            require(prior[0]==Stamina.remaining(two) && ring.elementAt(shot)==ElementalPart.ICE_SHOT,
                    "thawed beyond reach");
            return !CoreAbility.hasAbility(two,HeatControl.class);
        });
        once("thaw that portion in flight", () -> {
            Location shot=ring.getLocations().getFirst();
            double range = ConfigManager.getConfig().getDouble("Abilities.Fire.HeatControl.Melt.Range");
            face(two,shot.clone().add(1,-1,0),shot.clone().add(motion.clone().multiply(1.5)));
            require(two.getEyeLocation().distance(shot)<range,"inside heat range");
            previous=shot;
            prior[0]=Stamina.remaining(two);
            punch(two);
            active(two,HeatControl.class);
            require(prior[0]==Stamina.remaining(two) && ring.elementAt(shot)==ElementalPart.ICE_SHOT,
                    "instant or prepaid thaw");
        });
        until("paid heat pulse thaws only the moving portion",4,() -> {
            Location shot=ring.getLocations().getFirst();
            if (CoreAbility.hasAbility(two,HeatControl.class)) return false;
            require(prior[0]>Stamina.remaining(two),"heat interaction without cost");
            require(shot.getZ()>previous.getZ() && ring.elementAt(shot)==ElementalPart.WATER_SHOT
                    && !ring.isFrozen() && ring.remaining()==3,
                    "thaw failed " + ring.elementAt(shot));
            return true;
        });
        group("reserve thaw");
        formRing();
        once("thaw whole reserve", () -> {
            bind(one,"PhaseChange",2);
            punch(one);
            require(ring.isFrozen(), "no frozen orbit");
            bind(one,"HeatControl",3);
            punch(one);
            require(!ring.isFrozen() && ring.remaining()==4 && displays()==0 && ringWater(7,4)==4,"thawed wrong reserve");
            ring.dismiss();
            require(ring.isRemoved() && displays()==0 && ringWater(7,4)==0, "early dismissal left intake or water");
        });

        for (String mode : List.of("intercept", "disabled", "veto", "natural")) {
            group("ring fire contact " + mode);
            // Separate successive equal hits by more than vanilla's damage cooldown.
            if (mode.equals("veto")) waitTicks(12);
            // Align a liquid portion with the shot. Its outer voxel face is just
            // beyond the guard radius, so a plain isLiquid() check would win.
            once("align the front portion", () -> face(one,at(7.5,1,4.1),null));
            formRing();
            once("a block on the ray must still use the guard rule", () -> {
                require(b(7,2,6).getType()==Material.WATER, "ray missed the initial reserve");
                if (mode.equals("natural")) put(b(7,2,7),Material.WATER);
                rule(Reaction.WATER_INTERCEPTION,!mode.equals("disabled"));
                vetoedContacts=0;
                vetoClash=mode.equals("veto");
                bind(two,"FireBlast",1);
                face(two,at(7.5,1,11.5),one.getEyeLocation());
                punch(two);
                var fire=active(two,FireBlast.class);
                fire.setCollisionRadius(.2);
                fire.setSpeed(140);
                fire.progress();
                boolean block=mode.equals("intercept");
                boolean hit=!block && !mode.equals("natural");
                log("MEASURE guard="+mode+" remaining="+ring.remaining()+" health="+one.getHealth()+" vetoes="+vetoedContacts);
                require((vetoedContacts>0)==vetoClash && fire.isRemoved() && ring.remaining()==(block?3:4) && (one.getHealth()<20)==hit,
                        "remaining="+ring.remaining()+" health="+one.getHealth()+" fire="+fire.getLocation().toVector());
            });
        }

        group("guard");
        formRing();
        once("canceled collision", () -> {
            bind(one,"PhaseChange",2);
            bind(two,"FireBlast",1);
            face(two,at(7.5,1,11.5),one.getEyeLocation());
            vetoClash = true;
            punch(two);
            active(two,FireBlast.class);
        });
        until("veto leaves reserve",30,() -> !CoreAbility.hasAbility(two,FireBlast.class));
        once("disable interception", () -> {
            require(ring.remaining()==4, "canceled projectile spent a portion");
            vetoClash=false;
            rule(Reaction.WATER_INTERCEPTION,false);
            bp(two).getCooldowns().clear();
            one.setFireTicks(0);
            punch(two);
            active(two,FireBlast.class);
        });
        until("disabled guard",30,() -> !CoreAbility.hasAbility(two,FireBlast.class));
        once("interception enabled", () -> {
            require(ring.remaining()==4,"disabled guard spent a portion");
            rule(Reaction.WATER_INTERCEPTION,true);
            bp(two).getCooldowns().clear();
            one.setFireTicks(0);
            one.setHealth(20);
            one.setNoDamageTicks(0);
            punch(two);
            active(two,FireBlast.class);
        });
        until("one blocked shot",30,() -> !CoreAbility.hasAbility(two,FireBlast.class));
        once("opposed projectile and health", () -> {
            require(ring.remaining()==3 && one.getHealth()==20, "guard remaining=" + ring.remaining() + " health=" + one.getHealth());
            var arrow = spawn(Arrow.class,one.getLocation().add(0,1.05,1.2));
            arrow.setShooter(two);
            arrow.setVelocity(new Vector(0,0,-.16));
        });
        until("one physical deflection",8,() -> ring.remaining()==2);
        once("no repeated use for same projectile", () -> {
            require(ring.remaining()==2 && spawned.getFirst().isValid() && ((Arrow)spawned.getFirst()).getShooter()==two,
                    "arrow ownership");
            bp(one).getAbilities().remove(1);
        });
        until("lost original bind",4,() -> ring.isRemoved() && displays()==0);

        group("fast guard");
        formRing();
        once("an arrow can reach the player before the next sampled position", () -> {
            var incoming=spawn(Arrow.class,one.getLocation().add(0,1.05,6.6));
            incoming.setShooter(two);
            incoming.setVelocity(new Vector(0,0,-3.6));
            object = incoming;
        });
        until("fast threat redirected exactly once",6,() -> ring.remaining()==3);
        once("kept health and original shooter", () -> {
            require(one.getHealth()==20 && object.isValid() && ((Arrow)object).getShooter()==two
                    && object.getVelocity().getZ()>0 && ring.remaining()==3,"missed fast guard");
        });

        bridgeLimits();
        group("bridge");
        once("selected over nearer source", () -> {
            edit("Abilities.Water.IceBridge.SectionLifetime",5000L); // accelerate expiry in this case
            for (int x=6;x<=7;x++) for (int z=5;z<=8;z++) put(b(x,0,z),Material.AIR);
            put(b(5,0,4),Material.ICE);
            put(b(7,0,10),Material.WATER);
            bind("IceBridge");
            top(one,b(7,0,10));
            punch(one);
            bridge=active(IceBridge.class);
            require(b(7,0,10).equals(bridge.getSourceBlock()),"source priority");
            require(before==Stamina.remaining(one) && !bp(one).isOnCooldown("IceBridge")
                    && bridge.activeSections()==0,"instant bridge");
        });
        awaitBridge();
        once("walk onto the first section and disconnect the supply", () -> {
            require(b(7,0,5).getType()==Material.ICE && b(6,0,5).getType()==Material.ICE && bridge.activeSections()==1,
                    "two walkable tiles " + bridge.activeSections());
            require(!WaterAbility.isSource(one,b(7,0,5)) && !WaterAbility.isSource(two,b(6,0,5)), "ice supplied itself");
            before=Stamina.remaining(one);
            count=(int)bridge.getRunningTicks();
            layer=TempBlock.get(b(7,0,5));
            put(b(7,0,10),Material.STONE);
            face(one,at(7.5,1,5.5),null);
        });
        until("old treads hold while the next source travels",6,() -> {
            require(!bridge.isRemoved() && layer.isExposed() && b(6,0,5).getType()==Material.ICE
                    && b(7,0,6).getType().isAir() && b(6,0,6).getType().isAir(),"deck lost or built before resupply");
            return b(5,0,4).equals(bridge.getSourceBlock()) && WaterIntake.head(bridge)!=null;
        });
        until("automatic ice reconnection",14,() -> {
            require(!bridge.isRemoved() && layer.isExposed() && b(6,0,5).getType()==Material.ICE
                    && before-Stamina.remaining(one)<=(bridge.getRunningTicks()-count)*Stamina.sustainCost(bridge)/20+.001,
                    "old tread lost or duplicate payment");
            if (WaterIntake.head(bridge)!=null) {
                require(b(7,0,6).getType().isAir() && b(6,0,6).getType().isAir(),"extended during resupply");
                return false;
            }
            return b(5,0,4).equals(bridge.getSourceBlock()) && b(7,0,6).getType()==Material.ICE;
        });
        once("jump", () -> face(one,at(7.5,2.1,5.73),null));
        until("ascending one step",5,() -> b(7,1,6).getType()==Material.ICE && b(6,1,6).getType()==Material.ICE);
        once("walk onto step", () -> face(one,at(7.5,2,6.5),null));
        until("advance elevated deck",4,() -> b(7,1,7).getType()==Material.ICE);
        once("crouch forward", () -> {
            sneak(one,true);
            face(one,at(7.5,2,7.5),null);
        });
        until("descend one step",4,() -> b(7,1,7).getType().isAir() && b(7,0,7).getType()==Material.ICE);
        once("thaw one tile", () -> {
            sneak(one,false);
            face(one,at(7.5,1,7.5),null);
            face(two,at(6.5,1,5.5),null);
            require(b(6,0,5).getType().isSolid(),"shared tread");
            rule(Reaction.HEAT_THAWS_ICE,false);
            HeatControl.melt(two,b(7,0,5));
            require(b(7,0,5).getType()==Material.ICE,"thaw disabled");
            rule(Reaction.HEAT_THAWS_ICE,true);
            HeatControl.melt(two,b(7,0,5));
            require(b(7,0,5).getType().isAir() && b(6,0,5).getType()==Material.ICE,"thaw exact tile");
            require(!bridge.isRemoved(), "whole bridge melted");
            put(b(5,0,4),Material.STONE);
        });
        until("source loss",5,() -> bridge.isRemoved());
        once("existing treads survive loss", () -> {
            require(b(6,0,5).getType()==Material.ICE && bridge.activeSections()>0, "source lost immediate melt");
            face(two,at(12.5,1,13.5),null);
            face(one,at(7.5,1,4.5),null);
        });
        until("scheduled melt",107,() -> bridge.activeSections()==0);
        once("complete trail recovery", () -> {
            for (int x=6;x<=7;x++) for (int z=5;z<=8;z++) for (int y=0;y<=1;y++)
                require(b(x,y,z).getType().isAir() && !TempBlock.hasRecoveryRecord(b(x,y,z)), "tile " + x + " " + y + " " + z);
        });
        group("section-cap");
        once("marked source and build", () -> {
            edit("Abilities.Water.IceBridge.MaxSections", 2);
            put(b(5,0,4),Material.PACKED_ICE);
            for (int x=6;x<=7;x++) for (int z=5;z<=9;z++) put(b(x,0,z),Material.AIR);
            bind("IceBridge");
            markBridge(b(5,0,4));
            punch(one);
            bridge=active(IceBridge.class);
        });
        awaitBridge();
        once("advance to the next section", () -> face(one,at(7.5,1,5.5),null));
        waitTicks(2);
        once("advance again", () -> face(one,at(7.5,1,6.5),null));
        waitTicks(2);
        once("oldest section leaves first", () -> {
            require(bridge.activeSections()==2 && b(7,0,5).getType().isAir()
                    && b(7,0,7).getType()==Material.ICE, "cap " + bridge.activeSections());
            punch(one);
            require(bridge.isRemoved(),"toggle");
        });

        group("vine");
        once("vegetation, then bind", () -> {
            oakLeaves(b(5,1,8));
            face(two,at(7.5,1,11.5),one.getEyeLocation());
            bind("PlantControl");
            aim(one,mid(b(5,1,8)));
            punch(one);
            vine=active(PlantControl.class);
            require(vine.selecting() && before == Stamina.remaining(one),"paid before commit");
            aim(one,two.getEyeLocation());
            punch(one);
            require(!vine.selecting() && b(5,1,8).getType()==Material.OAK_LEAVES && Stamina.remaining(one)<before,"commit");
        });
        until("restrain", 12, () -> vine.restraining());
        once("leaf nodes and visible ankle wrap", () -> {
            var stem=parts("psh_vine");
            var blades=parts("psh_vine_leaf");
            var coils=parts("psh_vine_wrap");
            require(stem.size()>=4 && stem.size()<=24 && stem.stream().allMatch(p -> !p.isPersistent()
                    && p.getBlock().getMaterial()==Material.MOSS_BLOCK), "missing green stem");
            var widths=stem.stream().mapToDouble(p -> p.getTransformation().getScale().x).summaryStatistics();
            require(widths.getMax()-widths.getMin()>.03 && blades.size()>=2
                    && blades.stream().allMatch(p -> !p.isPersistent() && p.getBlock().getMaterial()!=Material.VINE
                    && p.getTransformation().getScale().y < p.getTransformation().getScale().x*.4),"no tapered stem or leaves");
            require(coils.size()==13 && coils.stream().allMatch(p -> p.getLocation().distance(two.getLocation())<1.1),
                    "wrap away from feet");
            log("MEASURE PlantControl stem="+stem.size()+" leaves="+blades.size()+" ankle="+coils.size());
        });
        once("disabled burn", () -> {
            rule(Reaction.HEAT_BURNS_PLANTS,false);
            bind(one,"FireBlast",2);
            aim(one,two.getLocation().add(0,.84,0));
            punch(one);
            active(FireBlast.class);
        });
        until("fire arrived",25,() -> !CoreAbility.hasAbility(one,FireBlast.class));
        once("burn restored", () -> {
            require(vine.restraining(),"disabled burn broke vine");
            rule(Reaction.HEAT_BURNS_PLANTS,true);
            bp(one).removeCooldown("FireBlast");
            punch(one);
            active(FireBlast.class);
        });
        until("burn through restraint",25,() -> vine.isRemoved());
        once("plant remains", () -> require(b(5,1,8).getType()==Material.OAK_LEAVES && !vine.restraining() && displays()==0,"root changed or vine leaked"));
        group("grapple");
        once("aim then hold", () -> {
            put(b(7,3,10),Material.OAK_LOG);
            bind("PlantControl");
            aim(one,mid(b(7,3,10)));
            punch(one);
            vine=active(PlantControl.class);
            sneak(one,true);
            require(vine.grappling(),"not pulling");
        });
        until("motion toward trunk",12,() -> motion != null && motion.getZ()>.25 && motion.getY()>0);
        once("root replaced", () -> {
            require(!parts("psh_vine").isEmpty() && !parts("psh_vine_leaf").isEmpty()
                    && parts("psh_vine_wrap").isEmpty(),"grapple needs a free stem");
            put(b(7,3,10),Material.STONE);
        });
        until("grapple stopped",4,() -> vine.isRemoved() && displays()==0);
    }
    private void activateBeam() {
        until("three-second charge",65,() -> {
            require(stream.ready()==(stream.getRunningTicks()>=60), "wrong charge at "+stream.getRunningTicks());
            return stream.ready();
        });
        once("commit on click", () -> {
            require(!stream.channeling() && stream.pulses()==0 && !bp(one).isOnCooldown("LightningStream"),
                    "automatic channel");
            double balance=Stamina.remaining(one);
            punch(one);
            punch(one);
            require(stream.channeling() && bp(one).isOnCooldown("LightningStream") &&
                    Math.abs(balance-Stamina.remaining(one)-35)<.01, "channel paid more than once");
        });
    }

    private List<BlockDisplay> receiverSparks() {
        Location eye = two.getEyeLocation();
        return world.getEntitiesByClass(BlockDisplay.class).stream().filter(part -> {
            if (!part.isValid() || part.getBlock().getMaterial() != Material.LIGHT_BLUE_CONCRETE_POWDER
                    || part.getLocation().distanceSquared(eye) > 9) return false;
            var scale = part.getTransformation().getScale();
            return scale.x() > 0 && scale.y() > 0 && scale.z() > 0
                    && part.getBrightness() != null && part.getBrightness().getBlockLight() == 15;
        }).toList();
    }

    private void fire() {
        group("absorb");
        once("disabled absorption neither consumes nor charges", () -> {
            put(b(5,0,4),Material.NETHERRACK);
            put(b(5,1,4),Material.FIRE);
            put(b(9,0,4),Material.SOUL_SOIL);
            put(b(9,1,4),Material.SOUL_FIRE);
            put(b(8,1,3),Material.CAMPFIRE);
            put(b(7,0,2),Material.LAVA);
            bind("Backdraft");
            rule(Reaction.FIRE_ABSORPTION,false);
            sneak(one,true);
            require(!CoreAbility.hasAbility(one, Backdraft.class) && before==Stamina.remaining(one)
                    && b(5,1,4).getType()==Material.FIRE, "disabled absorb");
            sneak(one,false);
            rule(Reaction.FIRE_ABSORPTION,true);
            sneak(one,true);
            draft=active(Backdraft.class);
        });
        until("two kinds of exposed flame",16,() -> draft.getCharges()==2);
        once("ignore lava, campfire, catch an incoming fireball", () -> {
            require(b(5,1,4).getType().isAir() && b(9,1,4).getType().isAir()
                    && b(8,1,3).getType()==Material.CAMPFIRE && b(7,0,2).getType()==Material.LAVA,
                    "wrong flame source");
            face(two,at(7.5,1,12.5),one.getEyeLocation());
            bind(two,"FireBlast",1);
            punch(two);
            active(two,FireBlast.class);
        });
        until("absorb incoming projectile",16,() -> draft.getCharges()==3 && !CoreAbility.hasAbility(two,FireBlast.class));
        once("release toward aim", () -> {
            require(one.getHealth()==20 && draft.absorbing(),"deflection damage " + one.getHealth());
            aim(one,two.getEyeLocation().subtract(0,.6,0));
            sneak(one,false);
            require(!draft.isRemoved() && !draft.absorbing(),"release ended early");
        });
        until("burst finishes",18,() -> draft.isRemoved());
        once("one hit from three charges", () -> {
            log("MEASURE burst health="+two.getHealth());
            require(Math.abs(two.getHealth()-15.6)<.02 && bp(one).isOnCooldown("Backdraft"), "unexpected burst health " + two.getHealth());
        });
        waitForDebris();

        group("walls");
        once("exposed wall", () -> {
            edit("Abilities.Fire.WallOfFire.Range", 3);
            edit("Abilities.Fire.Backdraft.MaxCharges", 2);
            bind("WallOfFire");
            punch(one);
            var wall = active(WallOfFire.class);
            require(wall.getBlocks().isEmpty(),"wall opened before spark arrival");
            // The unobstructed, axis-aligned wall opens radially after flight.
            count = (2*(int)wall.getWidth()+1)*(2*(int)wall.getHeight()+1);
            require(count>2, "wall size " + count);
        });
        until("wall fully opens",10,() -> active(WallOfFire.class).getBlocks().size()==count);
        once("draw from the open wall", () -> {
            bind(one,"Backdraft",2);
            sneak(one,true);
            draft=active(Backdraft.class);
        });
        until("pull wall energy",18,() -> draft.getCharges()==2);
        waitTicks(6);
        once("charge cap and exact wall cost", () -> {
            var wall = active(WallOfFire.class);
            require(draft.getCharges()==2 && wall.getBlocks().size()==count-2,
                    "uncharged or double spent " + draft.getCharges() + " wall="+wall.getBlocks().size()+"/"+count);
            sneak(one,false);
        });
        waitForDebris();

        group("properties");
        once("a cast can expose several materials", () -> {
            bind("Backdraft");
            sneak(one,true);
            draft=active(Backdraft.class);
            Block flame=b(7,1,9);
            put(b(7,0,9),Material.NETHERRACK);
            put(flame,Material.FIRE);
            rule(Reaction.AIR_EXTINGUISHES_FIRE,false);
            require(!TerrainReactions.touch(draft,mid(flame),ElementalPart.WIND) && flame.getType()==Material.FIRE,"air off");
            rule(Reaction.AIR_EXTINGUISHES_FIRE,true);
            require(TerrainReactions.touch(draft,mid(flame),ElementalPart.WIND) && flame.getType().isAir(),"air gust");
            put(flame,Material.FIRE);
            rule(Reaction.WATER_EXTINGUISHES_FIRE,false);
            require(!TerrainReactions.touch(draft,mid(flame),ElementalPart.WATER) && flame.getType()==Material.FIRE,"wet off");
            rule(Reaction.WATER_EXTINGUISHES_FIRE,true);
            protect(flame);
            require(!TerrainReactions.touch(draft,mid(flame),ElementalPart.WATER) && flame.getType()==Material.FIRE,"protected fire");
            protect(null);
            var part=ElementalPart.of(ElementalPart.Matter.WATER, ElementalPart.State.HELD, ElementalPart.Effect.WET);
            require(TerrainReactions.touch(draft,mid(flame),part) && flame.getType().isAir(),"new wet material");
            Block lava=b(7,0,11);
            put(lava,Material.LAVA);
            rule(Reaction.WATER_COOLS_LAVA,false);
            require(!TerrainReactions.touch(draft,mid(lava),part) && lava.getType()==Material.LAVA,"cool off");
            rule(Reaction.WATER_COOLS_LAVA,true);
            require(TerrainReactions.touch(draft,mid(lava),part) && lava.getType()==Material.OBSIDIAN,"source cooled");
            layer=TempBlock.get(lava);
            Block snow=b(6,1,7);
            put(snow,Material.SNOW);
            HeatControl.melt(one,snow);
            settleGap(snow);
            require(snow.getType()==Material.SNOW && !TempBlock.hasRecoveryRecord(snow),"natural snow melt recovery");
            require(layer.surface().canSupplyEarth() && layer.getRevertTime()-System.currentTimeMillis()>119900,
                    "cooled rock unavailable or short-lived");
            rule(Reaction.WATER_COOLS_LAVA,false);
            layer.revertBlock();
            require(lava.getType()==Material.LAVA && !TempBlock.hasRecoveryRecord(lava),"recovery with disabled switch");
            Block water=b(7,0,13);
            put(water,Material.WATER);
            require(TerrainReactions.touch(draft,mid(water),ElementalPart.FROST) && water.getType()==Material.ICE,"contact freeze");
            require(TerrainReactions.touch(draft,mid(water),ElementalPart.FLAME) && water.getType()==Material.WATER
                    && !TempBlock.hasRecoveryRecord(water),"exact thaw");
            sneak(one,false);
            require(draft.isRemoved(),"empty release");
        });

        group("channel");
        once("aim across two connected paths", () -> {
            for (int z=7;z<=12;z++) {
                put(b(6,1,z),Material.GLASS);
                put(b(8,1,z),Material.GLASS);
                put(b(7,1,z),Material.WATER);
            }
            put(b(7,1,6),Material.GLASS);
            put(b(7,1,13),Material.GLASS);
            face(two,at(7.5,1,11),one.getEyeLocation());
            rule(Reaction.ELECTRICITY_CONDUCTS_WATER,false);
            bind("LightningStream");
            sneak(one,true);
            // The server updates the crouched eye height on its next pose tick.
            var aim=one.getLocation();
            aim.setPitch(6);
            require(one.teleport(aim), "channel aim");
            stream=active(LightningStream.class);
        });
        once("premature click", () -> {
            punch(one);
            require(!stream.channeling() && stream.pulses()==0 && before==Stamina.remaining(one),
                    "early channel");
        });
        activateBeam();
        until("first pulse", 4, () -> stream.pulses()==1);
        once("a pool must connect", () -> {
            require(stream.getLocation().getBlock().getType()==Material.WATER, "wrong beam contact " + stream.getLocation());
            require(two.getHealth()==20, "disabled branch damage "+two.getHealth());
            rule(Reaction.ELECTRICITY_CONDUCTS_WATER,true);
            put(b(7,1,9),Material.GLASS);
        });
        // The first pulse spans the 18-block launch (8 ticks). Its 8-tick
        // repeat interval starts at full reach, even when the beam strikes water.
        until("second pulse",16,() -> stream.pulses()==2);
        once("gap blocks current", () -> {
            require(two.getHealth()==20,"crossed dry cell");
            put(b(7,1,9),Material.WATER);
        });
        until("third pulse",12,() -> stream.pulses()==3);
        once("one hit across overlapping cells", () -> {
            log("MEASURE conduction pulse="+stream.pulses()+" health="+two.getHealth()+" front="+stream.getLocation().getBlockZ());
            require(Math.abs(two.getHealth()-18.5)<.02 && Stamina.remaining(one)<before-35,"wet damage " + two.getHealth());
        });
        until("fourth pulse",12,() -> stream.pulses()==4);
        once("repeat pulse, release", () -> {
            require(Math.abs(two.getHealth()-17)<.02, "second wet hit " + two.getHealth());
            sneak(one,false);
        });
        until("channel stopped",3,() -> stream.isRemoved());

        group("ground");
        once("unpowered rod", () -> {
            put(b(7,1,9),Material.STONE);
            put(b(7,2,9),Material.LIGHTNING_ROD);
            rule(Reaction.ELECTRICITY_CONDUCTS_METAL,false);
            bind("LightningStream");
            aim(one,mid(b(7,2,9)));
            sneak(one,true);
            stream=active(LightningStream.class);
        });
        activateBeam();
        until("metal disabled",4,() -> stream.pulses()==1);
        once("allow conduction", () -> {
            require(!((LightningRod)b(7,2,9).getBlockData()).isPowered(),"rod disabled");
            rule(Reaction.ELECTRICITY_CONDUCTS_METAL,true);
        });
        until("grounded rod powers",13,() -> ((LightningRod)b(7,2,9).getBlockData()).isPowered());
        once("cancel at bind loss", () -> bind(one,"FireBlast",2));
        until("rod restored",4,() -> stream.isRemoved() && !((LightningRod)b(7,2,9).getBlockData()).isPowered());

        group("redirect");
        List<BlockDisplay> chargePieces = new ArrayList<>(), catchPieces = new ArrayList<>();
        once("catch lightning", () -> {
            face(two,at(7.5,1,11.5),one.getEyeLocation());
            bind(two,"Lightning",1);
            bind("LightningStream");
            aim(one,two.getEyeLocation());
            sneak(one,true);
            stream=active(LightningStream.class);
        });
        until("charge before catch", 63, () -> stream.getRunningTicks() >= 55);
        once("catch shortly before discharge", () -> {
            sneak(two,true);
            require(!active(two,Lightning.class).isCharged(),"initially charged");
        });
        until("receiver has an orbit before the catch", 3, () -> {
            var orbit = receiverSparks();
            if (orbit.isEmpty()) return false;
            require(orbit.size() == 6, "unexpected charging strokes " + orbit.size());
            chargePieces.addAll(orbit);
            return true;
        });
        activateBeam();
        until("redirected before hit",4,() -> stream.isRemoved() && active(two,Lightning.class).isCharged());
        once("no redirected damage",() -> {
            require(two.getHealth()==20,"redirect hit");
            // Sample after another charge update, not inside the catch callback.
            var visible = receiverSparks();
            require(active(two, Lightning.class).isCharged() && visible.containsAll(chargePieces),
                    "catch displaced the held charge");
            for (var part : visible) if (!chargePieces.contains(part)) catchPieces.add(part);
            require(catchPieces.size() == 6, "visible extra catch strokes " + catchPieces.size());
        });
        until("catch flash retires but the charged spark remains", DisplayMotion.TICKS, () -> {
            var visible = receiverSparks();
            require(active(two, Lightning.class).isCharged() && visible.containsAll(chargePieces),
                    "charge vanished with the catch flash");
            return catchPieces.stream().noneMatch(Entity::isValid) && visible.size() == chargePieces.size();
        });
    }
    /** Contact through actual moving casts, in addition to the custom-component checks above. */
    private void terrainContact() {
        for (boolean enabled : new boolean[] {false, true}) {
            group("gust contact " + enabled);
            once("send a gust over flame", () -> {
                put(b(7,1,9), Material.NETHERRACK);
                put(b(7,2,9), Material.FIRE);
                put(b(7,2,13), Material.GLASS);
                rule(Reaction.AIR_EXTINGUISHES_FIRE, enabled);
                bind("AirBlast");
                punch(one);
                active(AirBlast.class);
            });
            until("gust reached stop", 34, () -> !CoreAbility.hasAbility(one, AirBlast.class));
            once("extinguish on contact only", () -> {
                require(b(7,2,9).getType() == (enabled ? Material.AIR : Material.FIRE),
                        "gust left " + b(7,2,9).getType());
                require(b(7,2,13).getType() == Material.GLASS, "gust broke stop");
            });

            group("wet contact " + enabled);
            formRing();
            once("launch water through fire toward lava", () -> {
                face(one, at(7.5,1,4.5), null);
                for (int x = 6; x <= 8; x++) {
                    put(b(x,1,9), Material.NETHERRACK);
                    put(b(x,2,9), Material.FIRE);
                    put(b(x,1,12), Material.GLASS);
                    put(b(x,2,12), Material.LAVA);
                    put(b(x,2,14), Material.GLASS);
                }
                rule(Reaction.WATER_EXTINGUISHES_FIRE, enabled);
                rule(Reaction.WATER_COOLS_LAVA, enabled);
                punch(one);
                require(ring.remaining() == 3 && ring.getLocations().size() == 1, "no liquid shot");
            });
            until("shot retired", 24, () -> ring.getLocations().isEmpty());
            once("limit steam and rock to the flight path", () -> {
                int extinguished = 0, cooled = 0;
                for (int x = 6; x <= 8; x++) {
                    var lava = b(x,2,12);
                    if (b(x,2,9).getType().isAir()) extinguished++;
                    if (lava.getType() == Material.OBSIDIAN) {
                        cooled++;
                        var rock = TempBlock.get(lava);
                        require(rock != null && rock.surface().solidEarth(), "missing cooled material");
                        rock.revertBlock();
                    }
                    require(lava.getType() == Material.LAVA && !TempBlock.hasRecoveryRecord(lava), "lava did not recover");
                }
                require(extinguished == (enabled ? 1 : 0) && cooled == (enabled ? 1 : 0),
                        "wet path flames=" + extinguished + " rock=" + cooled);
            });

            group("fire contact " + enabled);
            once("send heat toward natural ice", () -> {
                put(b(7,2,9), Material.ICE);
                rule(Reaction.HEAT_THAWS_ICE, enabled);
                bind("FireBlast");
                punch(one);
                active(FireBlast.class);
            });
            until("fire reached ice", 30, () -> !CoreAbility.hasAbility(one, FireBlast.class));
            once("restore exact contacted ice", () -> {
                Block cell = b(7,2,9);
                require(cell.getType() == (enabled ? Material.WATER : Material.ICE), "thaw left " + cell.getType());
                if (enabled) {
                    var water = TempBlock.get(cell);
                    require(water != null && water.surface().matter() == ElementalPart.Matter.WATER, "unowned melt");
                    water.revertBlock();
                }
                require(cell.getType() == Material.ICE && !TempBlock.hasRecoveryRecord(cell), "ice recovery");
            });
        }
    }

    private void placeCurrent() {
        put(b(3,2,8),Material.GLASS);
        put(b(12,2,8),Material.GLASS);
        bind("Crosswind");
        aim(one,mid(b(3,2,8)));
        punch(one);
        current=active(Crosswind.class);
        require(current.selecting() && Stamina.remaining(one)==before, "charged first point");
        aim(one,mid(b(12,2,8)));
        punch(one);
        require(!current.selecting() && current.getEnd().getX() - current.getLocation().getX() > 7
                && current.getEnd().distance(current.getLocation())<=12.001 && Stamina.remaining(one)<before,
                "axis " + current.getLocation() + " -> " + current.getEnd());
    }
    private Entity object;
    private void drift(String name, java.util.function.Supplier<Entity> factory) {
        once("introduce " + name, () -> {
            object=factory.get();
            object.setGravity(false);
            object.setVelocity(new Vector());
            require(PhysicalObjects.loose(object), "not eligible " + object.getType());
        });
        until("direct " + name, 3, () -> {
            require(!current.isRemoved(),"field vanished");
            if (!carried.contains(object.getUniqueId())) return false;
            require(object.isValid() && object.getVelocity().getX()>.02, "no +X travel " + object.getVelocity());
            object.remove();
            return true;
        });
    }
    private void air() {
        group("step");
        once("on ground", () -> {
            bind("AirStep");
            punch(one);
            require(before==Stamina.remaining(one) && !CoreAbility.hasAbility(one,AirStep.class),"land cast");
            log("AIR_STEP_START y="+(floor+1));
            face(one,at(7.5,4,4.5),null);
        });
        until("in air",15,() -> !one.isOnGround());
        once("veto impulse", () -> {
            vetoVelocity=true;
            punch(one);
            require(motion!=null && motion.getY()>.5 && before==Stamina.remaining(one)
                    && !CoreAbility.hasAbility(one,AirStep.class) && !bp(one).isOnCooldown("AirStep"),"veto debit " + motion);
            vetoVelocity=false;
            motion=null;
            punch(one);
            active(AirStep.class);
            require(motion!=null && motion.getY()>.5 && before>Stamina.remaining(one),"vertical lift");
            before=Stamina.remaining(one);
        });
        waitTicks(7);
        once("cannot take a second step", () -> {
            bp(one).removeCooldown("AirStep");
            motion=null;
            punch(one);
            require(!CoreAbility.hasAbility(one,AirStep.class) && motion==null && Stamina.remaining(one)==before,"double jump");
            face(one,at(7.5,1,4.5),null);
        });
        until("touchdown",15,one::isOnGround);
        waitTicks(2);
        once("leave again", () -> face(one,at(7.5,4,4.5),null));
        until("next jump",15,() -> !one.isOnGround());
        once("renewed step", () -> {
            punch(one);
            active(AirStep.class);
            log("AIR_STEP_END");
        });

        group("current");
        once("select and place",this::placeCurrent);
        once("selection persists as field", () -> {
            bind(one,"AirBlast",2);
            put(b(7,0,8),Material.NETHERRACK);
            put(b(7,1,8),Material.FIRE);
            require(current.elementAt(current.getLocation())==ElementalPart.NONE && !current.isCollidable(),"gust collision");
        });
        drift("arrow",() -> spawn(Arrow.class,at(7,2.4,8)));
        drift("trident",() -> spawn(Trident.class,at(7,2.4,8)));
        drift("egg",() -> spawn(Egg.class,at(7,2.4,8)));
        drift("snowball",() -> spawn(Snowball.class,at(7,2.4,8)));
        drift("potion",() -> spawn(SplashPotion.class,at(7,2.4,8)));
        drift("primed TNT",() -> {
            var t=spawn(TNTPrimed.class,at(7,2,8));
            t.setFuseTicks(10000);
            t.setYield(0);
            t.setIsIncendiary(false);
            return t;
        });
        drift("falling block", () -> {
            var sand=remember(world.spawnFallingBlock(at(7,2,8),Material.SAND.createBlockData()));
            sand.setDropItem(false);
            sand.setHurtEntities(false);
            return sand;
        });
        drift("dropped item",() -> remember(world.dropItem(at(7,2.4,8),new ItemStack(Material.FEATHER))));
        drift("empty boat",() -> spawn(org.bukkit.entity.boat.OakBoat.class,at(7,2,8)));
        drift("empty minecart",() -> spawn(org.bukkit.entity.minecart.RideableMinecart.class,at(7,2,8)));
        once("high speed crossing", () -> {
            object=spawn(Arrow.class,at(7,2.4,2.1));
            object.setVelocity(new Vector(0,0,3.8));
        });
        until("crosses whole current between ticks",4,() -> carried.contains(object.getUniqueId()));
        once("directed a crossing projectile", () -> {
            require(object.isValid() && object.getVelocity().getX()>.02, "no fast sweep " + object.getVelocity());
            object.remove();
            object=remember(world.dropItem(at(7,2.4,8),new ItemStack(Material.IRON_INGOT)));
            object.setGravity(false);
            object.setVelocity(new Vector());
            PhysicalObjects.manage(object);
            require(!PhysicalObjects.loose(object),"controlled item eligibility");
        });
        waitTicks(2);
        once("cast-managed item stays fixed until released", () -> {
            require(!carried.contains(object.getUniqueId()) && object.getVelocity().lengthSquared()<.0001,"managed projectile redirected");
            PhysicalObjects.release(object);
            require(PhysicalObjects.loose(object),"released object still claimed");
        });
        until("free item carried",3,() -> carried.contains(object.getUniqueId()));
        once("no synthetic pickup",() -> object.remove());
        once("vetoed motion", () -> {
            vetoVelocity=true;
            object=spawn(Arrow.class,at(7,2.4,8));
            object.setVelocity(new Vector());
        });
        waitTicks(2);
        once("veto leaves arrow stationary", () -> {
            require(carried.contains(object.getUniqueId()) && object.getVelocity().lengthSquared()<.001,"veto ignored");
            object.remove();
            vetoVelocity=false;
            require(b(7,1,8).getType()==Material.FIRE,"extinguished terrain");
            put(b(7,1,8),Material.AIR);
            face(two,at(5.5,1,8.05),null);
            spawn(Cow.class,at(6.6,2,8));
            var display=spawn(BlockDisplay.class,at(7,2,8));
            display.setBlock(Material.STONE.createBlockData());
            var ridden=spawn(org.bukkit.entity.boat.OakBoat.class,at(9.5,2,8));
            var rider=spawn(Pig.class,at(9.5,2,8));
            require(ridden.addPassenger(rider) && !PhysicalObjects.loose(ridden),"mount");
            carried.clear();
        });
        waitTicks(3);
        once("ignore living, ridden and display", () -> {
            require(!current.isRemoved() && carried.isEmpty() && two.getLocation().distanceSquared(at(5.5,1,8.05))<.001,
                    "invalid motion target "+carried.size());
            for (var e:spawned) if(e.isValid()) e.remove();
            face(two,at(12.5,1,13.5),null);
            put(b(8,1,8),Material.STONE);
            var arrow=spawn(Arrow.class,at(8.5,1.98,7.75));
            arrow.setVelocity(new Vector(0,0,1.1));
            object=arrow;
        });
        until("arrow lodges",4,() -> ((Arrow)object).isInBlock());
        once("ignore embedded arrow", () -> {
            require(!PhysicalObjects.loose(object),"embedded eligibility");
            carried.clear();
        });
        waitTicks(2);
        once("embedded never redirected",() -> require(carried.isEmpty() && !current.isRemoved(),"embedded carried"));
        until("six second timeout",125,() -> current.isRemoved());
        once("duration",() -> require(current.getRunningTicks()>=120,"early removal "+current.getRunningTicks()));

        group("current barrier");
        once("prepare current",this::placeCurrent);
        once("block centerline", () -> put(current.getLocation().add(current.getEnd()).multiply(.5).getBlock(),Material.GLASS));
        until("barrier cancels",4,() -> current.isRemoved());
    }
    private boolean disconnecting, reconnected;
    private TempBlock remote;
    private int remoteX, remoteZ;
    private long startSample, lastSample;
    private final long[] intervals = new long[60];

    // Emit constrained requests to the local protocol clients. Acknowledgement comes from
    // observed gameplay, never from the client that just sent a packet.
    private int sequence;
    private void key(String name, BooleanSupplier observed) {
        once("request " + name, () -> log("INPUT " + (++sequence) + " " + name));
        until("client " + name, name.equals("SNEAK") && group.equals("client heat") ? 80 : 40, observed);
        waitTicks(2);
    }
    private void commandBind(String name, int slot) {
        key("BIND " + name + " " + slot, () -> name.equalsIgnoreCase(bp(one).getAbilities().get(slot)));
    }
    private void select(int slot) {
        key("SLOT " + slot, () -> one.getInventory().getHeldItemSlot() == slot - 1);
    }
    private void clientRefreeze(boolean close) {
        group(close ? "client refreeze on bank" : "client refreeze in open reach");
        commandBind("PhaseChange", 1);
        select(1);
        Block blue = b(7,0,close ? 7 : 10);
        once("look at natural blue ice", () -> {
            put(blue, Material.BLUE_ICE);
            // Both the standing and crouched ray enter the top face, even before a pose update.
            aim(one, blue.getLocation().add(.5,.99,.85));
            require(blue.equals(BlockSource.aimed(one, 7)), "wrong ice target");
        });
        key("SNEAK", () -> one.isSneaking() && blue.getType()==Material.WATER);
        key("RELEASE", () -> !one.isSneaking());
        once("retain exposed melt", () -> {
            layer = TempBlock.get(blue);
            require(layer!=null && layer.isExposedThaw() && layer.allowsOutflow(), "missing normal flowing melt");
            aim(one,mid(blue).add(0,.47,0));
            var eye = one.getEyeLocation();
            var fluid = world.rayTraceBlocks(eye,eye.getDirection(),7,org.bukkit.FluidCollisionMode.ALWAYS,false);
            require(fluid != null && blue.equals(fluid.getHitBlock()),"standing ray missed the same water");
            var backing = world.rayTraceBlocks(eye,eye.getDirection(),4.5,org.bukkit.FluidCollisionMode.NEVER,false);
            require(close ? backing!=null && b(7,0,8).equals(backing.getHitBlock()) : backing==null,
                    "wrong vanilla swing target " + backing);
        });
        // A vanilla client sends a digging action when the solid bank behind the water is in reach.
        key(close ? "BANK" : "PUNCH", () -> {
            if (blue.getType()==Material.ICE) return true;
            if (elapsed==16) require(false,"still " + blue.getType() + " exposed=" + layer.isExposedThaw() +
                    " active=" + CoreAbility.hasAbility(one,PhaseChange.class) + " freeze=" +
                    bp(one).isOnCooldown("PhaseChangeFreeze") + " melt=" + bp(one).isOnCooldown("PhaseChangeMelt"));
            return false;
        });
        once("confirm frozen layer over the same flowing melt", () -> {
            var ice=TempBlock.get(blue);
            require(ice!=null && PhaseChange.getFrozenBlocksMap().get(ice)==one && !layer.isReverted()
                    && TempBlock.getAll(blue).equals(List.of(layer,ice)),"freeze lost the original thaw");
            require(com.projectsevenhavens.waterbending.util.WaterSourceVolume.isFinite(
                    active(PhaseChange.class),blue),"bent ice became an infinite source");
            log("MEASURE client PhaseChange BLUE_ICE -> WATER -> ICE, melt retained, bent ice finite, input=" + (close ? "bank" : "air"));
        });
    }

    private void nativeInputs() {
        clientRefreeze(true);
        clientRefreeze(false);

        group("client retrieve");
        commandBind("Pull", 1);
        commandBind("Push", 2);
        select(1);
        once("aim at earth", () -> {
            face(two, at(7.5,1,13.5), null);
            top(one, b(7,0,7));
        });
        key("GROUNDSTONE", () -> (pull = CoreAbility.getAbility(one, Pull.class)) != null && pull.isReady());
        select(2);
        once("forward", () -> aim(one, two.getEyeLocation().subtract(0,.5,0)));
        key("PUNCH", () -> pull.isRemoved() && CoreAbility.hasAbility(one, Push.class));
        until("volley damage", 25, () -> two.getHealth() < 20);

        group("client blast");
        commandBind("EarthBlast", 1);
        key("HELP EarthBlast", () -> true);
        select(1);
        once("mark target cell", () -> top(one,b(5,0,8)));
        key("SNEAK", () -> one.isSneaking() && CoreAbility.hasAbility(one,EarthBlast.class));
        key("RELEASE", () -> !one.isSneaking() && !TempBlock.owns(b(5,0,8)) && !bp(one).isOnCooldown("EarthBlast"));
        once("look ahead", () -> face(one,at(7.5,1,4.5),null));
        key("PUNCH", () -> TempBlock.owns(b(5,0,8)) && bp(one).isOnCooldown("EarthBlast"));
        until("first launch recovered",40,() -> !bp(one).isOnCooldown("EarthBlast"));
        key("PUNCH", () -> CoreAbility.getAbilities(one,EarthBlast.class).stream().filter(EarthBlast::isProgressing).count()==2);
        once("same view fired twice", () -> require(one.getLocation().getDirection().getZ()>.99,"earth aim changed"));
        key("SNEAK", () -> one.isSneaking() && CoreAbility.getAbilities(one,EarthBlast.class).stream()
                .anyMatch(shot -> !shot.isProgressing()));
        key("RELEASE", () -> !one.isSneaking());
        until("third stone ready",40,() -> !bp(one).isOnCooldown("EarthBlast"));
        key("PUNCH", () -> bp(one).isOnCooldown("EarthBlast") && CoreAbility.getAbilities(one,EarthBlast.class)
                .stream().filter(EarthBlast::isProgressing).count()>=2);

        group("client plants");
        commandBind("WaterManipulation", 1);
        key("HELP WaterManipulation", () -> true);
        select(1);
        once("choose a water block", () -> {
            put(b(5,0,8),Material.WATER);
            put(b(9,0,7),Material.GRASS_BLOCK);
            top(one,b(5,0,8));
        });
        key("SNEAK", () -> one.isSneaking() && CoreAbility.hasAbility(one,WaterManipulation.class));
        key("RELEASE", () -> !one.isSneaking() && b(5,0,8).getType()==Material.WATER
                && !bp(one).isOnCooldown("WaterManipulation"));
        once("face the target", () -> face(one,at(7.5,1,4.5),null));
        key("PUNCH", () -> b(5,0,8).getType()==Material.WATER && bp(one).isOnCooldown("WaterManipulation"));
        until("natural water recovery timer",50,() -> !bp(one).isOnCooldown("WaterManipulation"));
        key("PUNCH", () -> b(9,0,7).getType()==Material.DIRT && bp(one).isOnCooldown("WaterManipulation"));
        once("same view fired from water and then grass", () -> require(one.getLocation().getDirection().getZ()>.99
                && b(5,0,8).getType()==Material.WATER,"source or aim changed"));
        once("new grass near the player", () -> put(b(5,0,6),Material.GRASS_BLOCK));
        key("SNEAK", () -> one.isSneaking() && CoreAbility.getAbilities(one,WaterManipulation.class).stream()
                .anyMatch(shot -> shot.isPrepared() && shot.getSourceBlock().equals(b(5,0,6))));
        until("third draw ready",50,() -> !bp(one).isOnCooldown("WaterManipulation"));
        key("PUNCH", () -> one.isSneaking() && b(5,0,6).getType()==Material.DIRT && bp(one).isOnCooldown("WaterManipulation"));
        key("RELEASE", () -> !one.isSneaking());

        group("client cover");
        commandBind("EarthFold", 1);
        key("HELP EarthFold", () -> true);
        commandBind("Shatter", 2);
        commandBind("EarthSurf", 3);
        select(1);
        key("SNEAK", () -> one.isSneaking() && !CoreAbility.hasAbility(one, EarthFold.class));
        once("choose strip", () -> top(one, b(7,0,7)));
        key("GROUNDSTONE", () -> b(7,2,9).getType() == Material.STONE && active(EarthFold.class).isSettled());
        key("RELEASE", () -> !one.isSneaking());
        select(2);
        once("aim at cover", () -> face(one, at(7.5,1,5.5), mid(b(7,2,9))));
        key("WALL", () -> b(7,2,9).getType().isAir() && CoreAbility.hasAbility(one, Shatter.class));
        select(3);
        once("open route", () -> face(one, at(7.5,1,12.5), null));
        key("HELP EarthSurf", () -> true);
        key("SPRINT", () -> one.isSprinting() && !CoreAbility.hasAbility(one, EarthSurf.class));
        key("PUNCH", () -> CoreAbility.hasAbility(one, EarthSurf.class));
        key("WALK", () -> !one.isSprinting() && CoreAbility.hasAbility(one, EarthSurf.class));
        key("SNEAK", () -> one.isSneaking() && !CoreAbility.hasAbility(one, EarthSurf.class));
        key("RELEASE", () -> !one.isSneaking() && !CoreAbility.hasAbility(one, EarthSurf.class));
        waitForDebris();

        group("client water");
        commandBind("WaterRing", 1);
        commandBind("PhaseChange", 2);
        commandBind("IceBridge", 3);
        key("HELP IceBridge", () -> true); // Runner checks the client-side text.
        select(1);
        once("choose water", () -> {
            put(b(7,0,8), Material.WATER);
            top(one, b(7,0,8));
        });
        key("SNEAK", () -> (ring = CoreAbility.getAbility(one, WaterRing.class)) != null && ring.remaining() == 4);
        key("RELEASE", () -> !one.isSneaking() && !ring.isRemoved());
        select(2);
        once("aim past orbit", () -> face(one, at(7.5,1,4.5), null));
        key("PUNCH", () -> ring.isFrozen() && ring.remaining() == 4);
        select(1);
        key("PUNCH", () -> ring.remaining() == 3 && !ring.getLocations().isEmpty());
        select(3);
        once("cross a gap", () -> {
            for (int x = 6; x <= 7; x++) put(b(x,0,5), Material.AIR);
            top(one, b(7,0,8));
        });
        key("PUNCH", () -> CoreAbility.hasAbility(one, IceBridge.class) && b(7,0,5).getType() == Material.ICE);
        key("PUNCH", () -> !CoreAbility.hasAbility(one, IceBridge.class));

        group("client vines");
        commandBind("PlantControl", 1);
        select(1);
        once("choose plant", () -> {
            oakLeaves(b(5,1,8));
            face(two, at(7.5,1,11.5), one.getEyeLocation());
            aim(one, mid(b(5,1,8)));
        });
        key("LEAVES", () -> (vine = CoreAbility.getAbility(one, PlantControl.class)) != null && vine.selecting());
        once("aim at opponent", () -> aim(one,two.getEyeLocation()));
        key("PUNCH", () -> {
            require(!vine.isRemoved() && b(5,1,8).getType()==Material.OAK_LEAVES,
                    "vine removed="+vine.isRemoved()+" anchor="+b(5,1,8).getBlockData().getAsString()
                    +" paid="+bp(one).isOnCooldown("PlantControl")+" yaw="+one.getLocation().getYaw()
                    +" target range="+one.getLocation().distance(two.getLocation()));
            return vine.restraining();
        });
        once("paid restraint lasts with a valid anchor", () -> {
            require(vine.restraining() && bp(one).isOnCooldown("PlantControl") && Stamina.remaining(one)<before,
                    "no committed restraint");
            put(b(5,1,8),Material.AIR);
        });
        until("remove restraint on real anchor loss",4,() -> vine.isRemoved() && !vine.restraining());

        group("client heat");
        commandBind("Backdraft", 1);
        commandBind("LightningStream", 2);
        key("HELP LightningStream", () -> true);
        select(1);
        once("exposed fire", () -> {
            put(b(5,0,4), Material.NETHERRACK);
            put(b(5,1,4), Material.FIRE);
        });
        key("SNEAK", () -> (draft = CoreAbility.getAbility(one, Backdraft.class)) != null && draft.getCharges() == 1);
        key("RELEASE", () -> !draft.isRemoved() && !draft.absorbing() && !one.isSneaking());
        select(2);
        key("SNEAK", () -> (stream = CoreAbility.getAbility(one, LightningStream.class)) != null
                && stream.ready() && stream.pulses()==0);
        key("PUNCH", () -> stream.channeling() && stream.pulses() > 0);
        key("RELEASE", () -> stream.isRemoved() && !one.isSneaking());
        waitForDebris();

        group("client current");
        commandBind("Crosswind", 1);
        commandBind("AirStep", 2);
        key("HELP Crosswind", () -> true);
        select(1);
        once("first point", () -> {
            put(b(3,2,8), Material.GLASS);
            put(b(12,2,8), Material.GLASS);
            aim(one, mid(b(3,2,8)));
        });
        key("PUNCH", () -> (current = CoreAbility.getAbility(one, Crosswind.class)) != null && current.selecting());
        once("last point", () -> aim(one, mid(b(12,2,8))));
        key("PUNCH", () -> !current.isRemoved() && !current.selecting());
        select(2);
        key("GROUND", one::isOnGround);
        once("leave ground", () -> {
            motion = null;
            face(one, at(7.5,4,4.5), null);
        });
        key("AIR", () -> !one.isOnGround());
        key("PUNCH", () -> motion != null && motion.getY() > .5 && bp(one).isOnCooldown("AirStep"));
        once("return", () -> face(one, at(7.5,1,4.5), null));
        key("GROUND", one::isOnGround);

        group("client overlay");
        commandBind("Pull", 1);
        commandBind("WaterArms", 2);
        select(2);
        once("gather", () -> {
            put(b(7,0,8), Material.WATER);
            top(one, b(7,0,8));
        });
        key("PUNCH", () -> MultiAbilityManager.hasMultiAbilityBound(one, "WaterArms")
                && one.getInventory().getHeldItemSlot() == 0);
        once("look at ordinary stone", () -> top(one, b(7,0,12)));
        key("PUNCH", () -> {
            var whip = CoreAbility.getAbility(one, WaterArmsWhip.class);
            return whip != null && whip.getAbility() == WaterArmsWhip.Whip.PULL;
        });
        once("overlay owns the gesture", () -> {
            require(!CoreAbility.hasAbility(one, Pull.class) && !bp(one).isOnCooldown("Pull"), "earth stole water pull");
            active(WaterArms.class).remove();
            require(!MultiAbilityManager.hasMultiAbilityBound(one) && one.getInventory().getHeldItemSlot() == 1
                    && "Pull".equals(bp(one).getAbilities().get(1)) && "WaterArms".equals(bp(one).getBoundAbilityName()),
                    "lost original pull bind");
            require(DynamicSources.armed(one, "WaterArms"), "paid draw lost when overlay closed");
            bp(one).removeCooldown("WaterArms");
            put(b(7,0,8), Material.STONE);
            put(b(5,0,6), Material.WATER);
            face(one,at(7.5,1,4.5),null);
        });
        key("PUNCH", () -> MultiAbilityManager.hasMultiAbilityBound(one, "WaterArms"));
        once("use another intake after restoring the overlay", () -> {
            require(active(WaterArms.class).consumesSustainedStamina(), "repeat arms did not form");
            active(WaterArms.class).remove();
            require(one.getInventory().getHeldItemSlot()==1 && !MultiAbilityManager.hasMultiAbilityBound(one),
                    "lost original slot after second arms");
            log("MEASURE client inputs=" + sequence);
        });
    }

    private void lifecycle() {
        group("ownership");
        once("foreign replacement during fold", () -> {
            bind("EarthFold");
            top(one,b(7,0,7));
            foldPunch();
            fold=active(EarthFold.class);
            put(b(7,0,7),Material.GOLD_BLOCK);
        });
        until("displaced strip stops",18,() -> fold.isRemoved());
        once("foreign change survives interruption", () -> {
            require(displays()==0 && b(7,0,7).getType()==Material.GOLD_BLOCK && b(6,0,7).getType()==Material.STONE,
                    "restored over builder or leaked terrain");
            require(!TempBlock.isTempBlock(b(7,0,7)) && !TempBlock.hasRecoveryRecord(b(7,0,7)),"abandoned claim");
        });

        group("fatigue");
        formRing();
        once("exhausted", () -> {
            int budget=(int)Math.ceil(Stamina.maximum()/32)+1;
            for (int n=0;n<budget && !Stamina.exhausted(one);n++) Stamina.spend(ring,false);
            require(Stamina.exhausted(one) && Stamina.remaining(one)==0,"normal exhaustion");
        });
        until("reserve and displays retired", 5, () -> ring.isRemoved() && displays()==0);
        once("no cast while exhausted", () -> {
            bind("EarthSurf");
            mountSurf();
            require(!CoreAbility.hasAbility(one,EarthSurf.class),"exhausted ride");

            one.removePotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS);
            one.removePotionEffect(org.bukkit.potion.PotionEffectType.MINING_FATIGUE);
        });

        group("unload");
        once("ice layer outside player tickets", () -> {
            remoteX=(one.getLocation().getBlockX()>>4)+48;
            remoteZ=(one.getLocation().getBlockZ()>>4)+48;
            Block cell=world.getChunkAt(remoteX,remoteZ).getBlock(7,floor,7);
            require(cell.getType().isAir() && !TempBlock.hasRecoveryRecord(cell),"expected fresh distant chunk");
            remote=new TempBlock(cell,Material.ICE).surface(ElementalPart.ICE,null);
            require(remote.isExposed() && TempBlock.hasRecoveryRecord(cell),"untracked ice");
            world.unloadChunkRequest(remoteX,remoteZ);
        });
        until("chunk left memory", 180, () -> !world.isChunkLoaded(remoteX,remoteZ));
        once("reload eligible ice", () -> {
            require(remote.isReverted() && remote.surface()==ElementalPart.NONE,"unloaded layer still reactive");
            world.getChunkAt(remoteX,remoteZ);
        });
        until("no old surface or journal", 80, () -> {
            Block cell=world.getChunkAt(remoteX,remoteZ).getBlock(7,floor,7);
            return cell.getType().isAir() && !TempBlock.hasRecoveryRecord(cell) && !TempBlock.isTempBlock(cell);
        });

        group("parallel");
        once("two players place currents and keep orbits and stones", () -> {
            put(b(3,2,8),Material.GLASS);
            put(b(12,2,8),Material.GLASS);
            for (Player p : List.of(one,two)) {
                int x=p==one ? 5 : 10;
                face(p,at(x+.5,1,3.5),null);
                bind(p,"Crosswind",1);
                aim(p,mid(b(p==one ? 3 : 12,2,8)));
                punch(p);
                aim(p,mid(b(p==one ? 12 : 3,2,8)));
                punch(p);
                require(!active(p,Crosswind.class).selecting(),"current incomplete");
                put(b(x,0,11),Material.WATER);
                bind(p,"WaterRing",2);
                top(p,b(x,0,11));
                sneak(p,true);
                sneak(p,false);
                require(active(p,WaterRing.class).remaining()==0,"instant concurrent guard");
            }
        });
        until("both intakes arrive",24,() -> active(one,WaterRing.class).remaining()==4
                && active(two,WaterRing.class).remaining()==4 && displays()==0 && ringWater(5,3,10)==8);
        once("retrieve stones behind the guards", () -> {
            for (Player p : List.of(one,two)) {
                int x=p==one ? 5 : 10;
                bind(p,"Pull",3);
                top(p,b(x,0,7));
                punch(p);
                require(active(p,Pull.class).getSourceBlocks().size()==3,"parallel retrieval "+x+" count="+active(p,Pull.class).getSourceBlocks().size());
            }
        });
        until("six stones and eight real water blocks",16,() -> active(one,Pull.class).isReady()
                && active(two,Pull.class).isReady() && displays()==6 && ringWater(5,3,10)==8);
        once("begin six-cast sample",() -> startSample=lastSample=System.nanoTime());
        until("sample sixty consecutive ticks",61,() -> {
            long now=System.nanoTime();
            intervals[elapsed]=now-lastSample;
            lastSample=now;
            for (Player p : List.of(one,two)) {
                require(active(p,WaterRing.class).remaining()==4 && active(p,Pull.class).isReady()
                        && !active(p,Crosswind.class).selecting(),"lost concurrent cast");
            }
            if (elapsed+1<intervals.length) return false;
            java.util.Arrays.sort(intervals);
            log("MEASURE simultaneous=6 displays="+displays()+" water="+(ringWater(5,3,10))+" ticks="+intervals.length
                    +" elapsedMs="+(now-startSample)/1000000.0+" p95IntervalMs="+intervals[56]/1000000.0
                    +" maxIntervalMs="+intervals[59]/1000000.0);
            require(displays()==6 && ringWater(5,3,10)==8,"missing models or water");
            return true;
        });
        once("disconnect with six casts", () -> {
            for (var entry : permissions.entrySet()) entry.getKey().removeAttachment(entry.getValue());
            permissions.clear();
            disconnecting=true;
            log("DISCONNECT_READY");
        });
        until("both disconnected", 55, () -> !one.isOnline() && !two.isOnline());
        once("no retained effects after quit", () -> {
            for (CoreAbility effect:CoreAbility.getAbilitiesByInstances())
                require(!NAMES.contains(effect.getName()), "active after quit " + effect.getName());
            require(displays()==0 && ringWater(5,3,10)==0,"disconnected models or water");
            for (int x : new int[]{5,10}) for (int k=x-1;k<=x+1;k++) {
                Block source=b(k,0,7);
                require(source.getType()==Material.STONE && !TempBlock.isTempBlock(source)
                        && !TempBlock.hasRecoveryRecord(source),"source after quit " + k);
            }
            log("DISCONNECT_PASS");
        });
        until("fresh connections",145,() -> reconnected && displays()==0);
    }
}
