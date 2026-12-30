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
import org.bukkit.block.data.Levelled;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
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
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.event.PlayerCooldownChangeEvent;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.object.HorizontalVelocityTracker;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.waterbending.OctopusForm;
import com.projectsevenhavens.waterbending.SurgeWall;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import com.projectsevenhavens.waterbending.blood.Bloodbending;
import com.projectsevenhavens.waterbending.combo.IceBullet;
import com.projectsevenhavens.waterbending.ice.FrostBreath;
import com.projectsevenhavens.waterbending.ice.IceBlast;
import com.projectsevenhavens.waterbending.ice.IceSpikeBlast;
import com.projectsevenhavens.waterbending.healing.HealingWaters;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.combo.IceWave;
import com.projectsevenhavens.waterbending.ice.PhaseChange;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsFreeze;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsSpear;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsWhip;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterReturn;
import com.projectsevenhavens.waterbending.util.WaterSourceVolume;

/** Disposable isolated Spigot only. Both real sessions must be idle local clients.
 * Input events below exercise plugin routing, not client packet generation. */
public final class WaterCheck extends JavaPlugin implements Listener {
    private static final Map<Integer,String> BINDINGS = Map.of(
            1, "WaterManipulation", 2, "PhaseChange", 3, "WaterSpout", 4, "WaterArms");
    private record Stage(String name, int timeout, BooleanSupplier done) {}
    private record IceCooldown(long time, long duration) {}
    private final ArrayDeque<Stage> stages = new ArrayDeque<>();
    private final Map<Block,BlockData> arena = new LinkedHashMap<>();
    private final List<Session> sessions = new ArrayList<>();
    private final List<IceCooldown> iceCooldowns = new ArrayList<>();
    private Player one, two;
    private World world;
    private int floor, elapsed, total, swingCount, vetoedShots, vetoedBindings, denied;
    private String current = "setup";
    private boolean started, vetoShot, vetoArms, protect, registered;
    private Block teleportOnEdit;
    private boolean interruptDraw;
    private IceBullet bullet;
    private double bulletBalance;
    private Location bulletArrivalPoint;
    private HealingWaters healing;
    private WaterReturn refill;
    private SurgeWave surge;
    private boolean sawWallPull;
    private final List<Block> bulletCells = new ArrayList<>();
    private BukkitTask task;
    private Block source;
    private WaterSourceVolume.Selection iceSupply;
    private TempBlock phaseThaw;
    private WaterManipulation shot, nextShot;
    private OctopusForm octopus;
    private Torrent torrent;
    private double beforePull;
    private WaterSpoutWave wave;
    private IceWave ice;
    private WaterArms arms;
    private WaterArmsWhip whip;
    private WaterArmsFreeze freeze;
    private WaterArmsSpear spear;
    private Block trail;
    private int pulls;
    private int uses, punches, blasts;
    private Bloodbending blood;
    private Team bloodTeam;
    private final List<Cow> bloodTargets = new ArrayList<>();
    private Runnable restoreBloodCooldown = () -> {};

    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void iceCooldownAdded(PlayerCooldownChangeEvent event) {
        if (event.getPlayer() == one && "IceWave".equals(event.getAbility())
                && event.getResult() == PlayerCooldownChangeEvent.Result.ADDED) {
            iceCooldowns.add(new IceCooldown(System.currentTimeMillis(), event.getCooldown()));
        }
    }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender != Bukkit.getConsoleSender() || !cmd.getName().equalsIgnoreCase("watercheck")
                || args.length != 1 || !args[0].equalsIgnoreCase("start") || started) return false;
        started = true;
        getLogger().info("WATERCHECK START");
        try {
            one = Bukkit.getPlayerExact("AuditOne");
            two = Bukkit.getPlayerExact("AuditTwo");
            checkPlayers();
            world = one.getWorld();
            require(world == two.getWorld() && world.getEnvironment() == World.Environment.NORMAL, "shared overworld");
            require(Stamina.enabled(), "stock stamina required");
            floor = world.getMaxHeight() - 64;
            // Keep the entire fixture and initial travel in a single loaded chunk.
            world.getChunkAt(0, 0);
            for (int x = 1; x <= 15; x++) for (int z = 1; z <= 15; z++) {
                for (int y = -1; y <= 7; y++) require(cell(x, y, z).getType().isAir(), "arena not empty");
            }
            for (Player p : List.of(one, two)) sessions.add(new Session(p));
            for (int x = 1; x <= 15; x++) for (int z = 1; z <= 15; z++) {
                put(cell(x, -1, z), Material.STONE);
                put(cell(x, 0, z), Material.STONE);
            }
            source = cell(7, 0, 7);
            for (Session session : sessions) session.prepare();
            RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
                if (p == two && teleportOnEdit != null && ability instanceof PhaseChange
                        && teleportOnEdit.equals(at.getBlock())) {
                    teleportOnEdit = null;
                    require(two.teleport(new Location(world, 2.5, floor + 1, 4.5)), "move caster during region check");
                    return false;
                }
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
            permissions = p.addAttachment(WaterCheck.this);
            permissions.setPermission("bending.stamina.bypass", false);
            p.setGameMode(GameMode.SURVIVAL);
            p.getInventory().clear();
            p.getInventory().setHeldItemSlot(p == one ? 0 : 1);
            bp.getElements().clear();
            bp.getElements().add(Element.WATER);
            bp.getSubElements().clear();
            bp.getSubElements().addAll(List.of(Element.ICE, Element.PLANT));
            bp.getAbilities().clear();
            bp.getAbilities().putAll(BINDINGS);
            ComboManager.forget(p);
            for (String key : List.of("WaterSpout", "WaterSpoutWave", "IceWave", "IceBullet", "IceBlast", "IceSpikeBlast", "HealingWaters", "SurgeWall", "SurgeWave", "PhaseChange",
                    "PhaseChangeFreeze", "PhaseChangeMelt", "WaterManipulation", "OctopusForm", "Torrent", "WaterArms", "WaterArms_LEFT", "WaterArms_RIGHT"))
                bp.removeCooldown(key);
            require(!p.hasPermission("bending.stamina.bypass") && bp.canIcebend(), "ice / stamina setup");
            face(p, null);
        }

        void restore() {
            if (permissions == null) return;
            for (var type : List.of(FrostBreath.class, Bloodbending.class, WaterArmsWhip.class, WaterArmsFreeze.class, WaterArmsSpear.class, WaterArms.class, IceWave.class, IceBullet.class,
                    IceBlast.class, IceSpikeBlast.class, HealingWaters.class, SurgeWave.class, SurgeWall.class,
                    WaterSpoutWave.class, WaterSpout.class, WaterManipulation.class, WaterReturn.class, OctopusForm.class, Torrent.class, PhaseChange.class, PlantRegrowth.class)) {
                for (CoreAbility a : List.copyOf(CoreAbility.getAbilities(p, type))) if (!a.isRemoved()) a.remove();
            }
            if (MultiAbilityManager.hasMultiAbilityBound(p, "WaterArms")) MultiAbilityManager.unbindMultiAbility(p);
            ComboManager.forget(p);
            WaterReturn.discardRecoveredWater(p);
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
            require(++total <= 1120, "overall timeout");
            if (!step.done().getAsBoolean()) {
                require(++elapsed < step.timeout(), "timeout " + elapsed + " ticks");
                return;
            }
            getLogger().info("WATERCHECK PASS " + current);
            stages.removeFirst();
            elapsed = 0;
            if (stages.isEmpty()) finish(null);
        } catch (Throwable problem) {
            finish(problem);
        }
    }

    private void finish(Throwable failure) {
        if (task != null) { task.cancel(); task = null; }
        vetoShot = vetoArms = protect = false;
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
        for (Cow target : bloodTargets) {
            HorizontalVelocityTracker.remove(target);
            target.remove();
        }
        if (bloodTeam != null) bloodTeam.unregister();
        restoreBloodCooldown.run();
        if (phaseThaw != null && !phaseThaw.isReverted()) phaseThaw.revertBlock();
        for (var entry : arena.entrySet()) entry.getKey().setBlockData(entry.getValue(), false);
        if (failure == null) getLogger().info("WATERCHECK COMPLETE");
        else getLogger().log(Level.SEVERE, "WATERCHECK FAILED " + current, failure);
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
        face(p, target, .82);
    }

    private void face(Player p, Block target, double height) {
        Location place = new Location(world, p == one ? 7.5 : 12.5, floor + 1, 4.5);
        if (target != null) {
            var eyes = place.clone().add(0, p.getEyeHeight(), 0);
            place.setDirection(target.getLocation().add(.5, height, .5).subtract(eyes).toVector());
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
        sneak(one, down);
    }

    private void sneak(Player player, boolean down) {
        require(player.isSneaking() != down, "unexpected sneak state before " + down);
        var event = new PlayerToggleSneakEvent(player, down);
        Bukkit.getPluginManager().callEvent(event);
        require(!event.isCancelled(), "sneak denied");
        player.setSneaking(down);
    }

    private void punch(Player p) {
        Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(p, Action.LEFT_CLICK_AIR, null, null,
                org.bukkit.block.BlockFace.SELF, EquipmentSlot.HAND));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void start(AbilityStartEvent event) {
        if (interruptDraw && event.getAbility() instanceof PlantRegrowth regrowth && regrowth.getPlayer() == one) {
            interruptDraw = false;
            IceBullet.slotChanged(one, -1);
        }
        if (vetoShot && event.getAbility() instanceof WaterManipulation wm && wm.getPlayer() == one) {
            vetoedShots++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void bind(PlayerBindChangeEvent event) {
        if (vetoArms && event.getPlayer() == one && event.isMultiAbility() && event.isBinding()
                && "WaterArms".equals(event.getAbility())) {
            vetoedBindings++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void swing(PlayerSwingEvent event) {
        if (event.getPlayer() == one) swingCount++;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void pull(AbilityVelocityAffectEntityEvent event) {
        if (arms != null && event.getAbility() == arms && event.getAffected() == one
                && event.getVelocity().getZ() > .1) pulls++;
    }

    private void bottles(boolean filled) {
        ItemStack expected = filled ? WaterReturn.waterBottleItem() : new ItemStack(Material.GLASS_BOTTLE);
        int count = 0;
        for (var item : one.getInventory().getContents()) {
            if (item != null && !item.getType().isAir()) count += item.getAmount();
        }
        require(count == 1 && expected.equals(one.getInventory().getItemInOffHand()),
                "expected exactly one offhand " + expected.getType());
    }

    private void castTurn() {
        Location from = one.getLocation();
        Location live = one.getEyeLocation();
        require(Math.abs(live.getYaw()) < .001 && Math.abs(live.getPitch()) < .001, "turn fixture needs a south-facing player");
        Location to = from.clone();
        to.setYaw(26.56505f);
        to.setPitch(15);
        var move = new org.bukkit.event.player.PlayerMoveEvent(one, from, to);
        Bukkit.getPluginManager().callEvent(move);
        Location aim = GeneralMethods.getBendingEye(one);
        require(!move.isCancelled() && aim.getYaw() == to.getYaw() && aim.getPitch() == live.getPitch()
                && aim.distanceSquared(live) < 1e-8 && GeneralMethods.getBendingPosition(one).getYaw() == to.getYaw()
                && one.getEyeLocation().getYaw() == live.getYaw(), "eye position, pitch or live player changed");
        Block marker = cell(5, 2, 8);
        put(marker, Material.STONE);
        require(marker.equals(BlockSource.aimed(one, 8)) && BlockSource.projectileAim(one, 8, 0, target -> false)
                .getBlock().equals(marker), "source and projectile rays disagree");
        put(marker, Material.AIR);
        move.setCancelled(true); // A later monitor vetoes this move.
        require(GeneralMethods.getBendingEye(one).getYaw() == live.getYaw(), "late movement veto ignored");
        move.setCancelled(false);
        Bukkit.getPluginManager().callEvent(move);
        var cancelled = new org.bukkit.event.player.PlayerMoveEvent(one, from, to);
        cancelled.setCancelled(true);
        Bukkit.getPluginManager().callEvent(cancelled);
        require(GeneralMethods.getBendingEye(one).getYaw() == live.getYaw(), "cancelled turn retained earlier aim");
        Bukkit.getPluginManager().callEvent(move);
        require(GeneralMethods.getBendingEye(one).getYaw() == to.getYaw(), "new turn not accepted");
        Bukkit.getPluginManager().callEvent(new org.bukkit.event.player.PlayerTeleportEvent(one, from, from.clone()));
        require(GeneralMethods.getBendingEye(one).getYaw() == live.getYaw(), "teleport retained turn");
        Bukkit.getPluginManager().callEvent(move);
        require(GeneralMethods.getBendingEye(one).getYaw() == to.getYaw(), "missing turn before expiry");
    }

    private void plan() {
        // Let join protection expire before the later PvP counter assertion.
        stages.add(new Stage("player warmup", 100, () -> two.getTicksLived() >= 80));
        once("position for turn checks", () -> face(one, null));
        once("accepted turns, matching rays, cancelled movement and teleport", this::castTurn);
        once("previous turn expires before the next cast", () -> require(
                GeneralMethods.getBendingEye(one).getYaw() == one.getEyeLocation().getYaw(), "stale aim"));
        phaseCycle(true);
        phaseCycle(false);
        // The PhaseChange fixtures have restored the dry arena. Test plants before adding other supplies.
        plantSource(Material.SHORT_GRASS, Material.AIR);
        plantSource(Material.OAK_LEAVES, Material.MANGROVE_ROOTS);
        torrentPatch(false);
        plantRing(false);
        torrentPatch(true);
        plantRing(true);
        plantSource(Material.GRASS_BLOCK, Material.DIRT);
        plantSource(Material.OAK_LOG, Material.STRIPPED_OAK_LOG);
        torrentIntake();
        once("source punches reserve only the selected cell", () -> {
            put(source, Material.ICE);
            face(one, source);
            var caster = profile(one);
            String move = "WaterManipulation";
            require(one.getInventory().getHeldItemSlot() == 0 && caster.getBoundAbility() instanceof WaterManipulation
                    && !caster.isOnCooldown(move) && !CoreAbility.hasAbility(one, WaterManipulation.class),
                    "expected an idle WaterManipulation in slot one");
            require(BlockSource.selectsOnPunch(one, source), "idle WaterManipulation selects ice by punch");
            Block stone = cell(8, 0, 7);
            require(stone.getType() == Material.STONE && !BlockSource.selectsOnPunch(one, stone),
                    "WaterManipulation reserved the ordinary stone floor");
            try {
                caster.addCooldown(move, 5000L, false);
                require(caster.isOnCooldown(move) && !BlockSource.selectsOnPunch(one, source),
                        "WaterManipulation must leave ice alone during cooldown");
            } finally {
                caster.removeCooldown(move);
            }
            require(!caster.isOnCooldown(move) && BlockSource.selectsOnPunch(one, source),
                    "ice selection did not recover after cooldown");
            select(2);
            require(com.projectsevenhavens.util.BlockSource.selectsOnPunch(one, source), "WaterSpout selects ice by punch");
            var contact = new PlayerInteractEvent(one, Action.LEFT_CLICK_BLOCK, null, source,
                    org.bukkit.block.BlockFace.UP, EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(contact);
            require(contact.useInteractedBlock() == org.bukkit.event.Event.Result.DENY, "selection allowed mining");
            var attempt = new org.bukkit.event.block.BlockBreakEvent(source, one);
            Bukkit.getPluginManager().callEvent(attempt);
            require(attempt.isCancelled(), "same-tick fast break not stopped");
            var ordinary = new org.bukkit.event.block.BlockBreakEvent(cell(8, 0, 7), one);
            Bukkit.getPluginManager().callEvent(ordinary);
            require(!ordinary.isCancelled(), "unrelated block was reserved");
            select(0);
            profile(one).removeCooldown("WaterSpout");
            profile(one).removeCooldown("WaterSpoutWave");
            ComboManager.forget(one);
        });
        once("mining reservation expires", () -> {
            var attempt = new org.bukkit.event.block.BlockBreakEvent(source, one);
            Bukkit.getPluginManager().callEvent(attempt);
            require(!attempt.isCancelled(), "stale reservation blocked mining");
        });
        reusableIce();
        once("terrain selection", () -> {
            put(source, Material.WATER);
            face(one, source);
            sneak(true);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isPrepared() && source.equals(shot.getSourceBlock())
                    && !shot.isProgressing() && !profile(one).isOnCooldown("WaterManipulation"), "source not prepared");
        });
        once("terrain launch", () -> {
            sneak(false);
            face(one, null);
            double balance = Stamina.remaining(one);
            punch(one);
            require(shot.isProgressing() && !shot.isPrepared() && !shot.isRemoved() && intakeGone(shot)
                    && profile(one).isOnCooldown("WaterManipulation")
                    && Math.abs(balance - Stamina.remaining(one) - 16) < 1e-6,
                    "WaterManipulation must fire directly from the source and pay on punch");
        });
        stages.add(new Stage("terrain travel", 16, () -> {
            require(!shot.isRemoved() && source.getType() == Material.WATER, "lost cast or full source");
            if (source.equals(shot.getSourceBlock())) return false;
            shot.remove();
            require(!CoreAbility.hasAbility(one, WaterManipulation.class), "terrain cast leaked");
            profile(one).removeCooldown("WaterManipulation");
            return true;
        }));
        once("stream through a plant", () -> {
            face(one, source);
            sneak(true);
            sneak(false);
            // Lock a horizontal path at the plant's height before adding vegetation.
            // Free aim at eye height uses a lower lift for this recessed source.
            Block backstop = cell(7, 2, 12);
            put(backstop, Material.STONE);
            face(one, backstop, .5);
            punch(one);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isProgressing(), "missing plant lane shot");
            require(shot.getFirstDestination().getBlockY() == floor + 2 && shot.getTargetDirection().getZ() > .999,
                    "incorrect lane origin=" + shot.getFirstDestination() + " direction=" + shot.getTargetDirection());
            put(cell(7, 1, 10), Material.DIRT);
            put(cell(7, 2, 10), Material.SHORT_GRASS);
        });
        stages.add(new Stage("crossed plant uses owned drying and regrowth", 25, () -> {
            if (!shot.isRemoved()) return false;
            Block plant = cell(7, 2, 10);
            var owners = List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class));
            require(plant.getType().isAir(), "plant=" + plant.getType() + " last head=" + shot.getLocation());
            require(owners.size() == 1 && owners.getFirst().getBlock().equals(plant), "regrowth owners=" + owners.size());
            require(world.getNearbyEntities(plant.getLocation(), 2, 2, 2).stream().noneMatch(org.bukkit.entity.Item.class::isInstance),
                    "crossed plant dropped an item");
            owners.getFirst().remove();
            require(plant.getType() == Material.SHORT_GRASS && source.getType() == Material.WATER,
                    "crossed plant was not restored or the reusable source was lost");
            put(plant, Material.AIR);
            put(cell(7, 1, 10), Material.AIR);
            put(cell(7, 2, 12), Material.AIR);
            profile(one).removeCooldown("WaterManipulation");
            return true;
        }));
        manipulationInputs();
        once("selection invalidation", this::sourceInvalidation);
        once("finite debit and rollback", this::finite);
        once("dry sponge replacement supersedes regrowth", this::replaceSponge);
        bulletChecks();
        healingChecks();
        once("portable veto", () -> {
            put(source, Material.STONE);
            one.getInventory().setItemInOffHand(WaterReturn.waterBottleItem());
            WaterManipulation probe = new WaterManipulation(one);
            require(probe.isStarted() && WaterSourceVolume.available(probe), "portable claim missing");
            boolean[] offered = {false};
            require(!WaterSourceVolume.usePortable(probe, () -> { offered[0] = true; return false; })
                    && offered[0] && !WaterSourceVolume.available(probe), "failed payment kept a live claim");
            probe.remove();
            bottles(true);
            double before = Stamina.remaining(one);
            vetoShot = true;
            punch(one);
            vetoShot = false;
            require(vetoedShots == 1 && !CoreAbility.hasAbility(one, WaterManipulation.class)
                    && Stamina.remaining(one) == before && !profile(one).isOnCooldown("WaterManipulation"),
                    "cancelled portable start charged or leaked");
            bottles(true);
        });
        once("prepare portable collision", this::preparePortable);
        once("ability collision consumes a portable draw", () -> {
            punch(one);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isProgressing(), "missing collision flight");
            shot.handleCollision(new com.projectsevenhavens.ability.util.Collision(shot,
                    CoreAbility.getAbility("EarthBlast"), true, true, shot.getLocation().clone(), shot.getLocation().clone()));
            require(shot.isRemoved() && !WaterSourceVolume.hasRecovered(shot), "collided water refunded twice");
            bottles(false);
            profile(one).removeCooldown("WaterManipulation");
            one.getInventory().setItemInOffHand(WaterReturn.waterBottleItem());
        });
        once("prepare portable launch", this::preparePortable);
        once("portable launch", () -> {
            punch(one);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isProgressing() && profile(one).isOnCooldown("WaterManipulation"),
                    "portable did not launch");
            bottles(false);
            // Put a backstop in the flight lane after launch. Let normal projectile progress recover the bottle.
            wall(Material.STONE);
        });
        stages.add(new Stage("portable impact recovery", 90, () -> {
            if (!shot.isRemoved()) return false;
            bottles(true);
            require(!WaterSourceVolume.hasRecovered(shot), "duplicate water credit");
            wall(Material.AIR);
            one.getInventory().setItemInOffHand(null);
            return true;
        }));
        returningTrail();
        once("IceBlast offset launch and steering", this::blastAim);
        once("IceSpike simultaneous ownership and paid interception", this::spikeControl);
        surgeInputs();
        once("repeated PhaseChange", this::phase);
        once("unpaid wave selection", () -> {
            selectWave();
            select(1);
        });
        stages.add(new Stage("unpaid wave slot change", 5, () -> {
            if (!wave.isRemoved()) return false;
            require(source.getType() == Material.WATER && !profile(one).isOnCooldown("WaterSpoutWave")
                    && !CoreAbility.hasAbility(one, WaterSpout.class), "unspent selection charged or fell back");
            return true;
        }));
        once("start a WaterSpoutWave draw for early release", this::startWave);
        stages.add(new Stage("WaterSpoutWave early release cancels without a ride", 12, () -> {
            require(!wave.isRemoved() && !wave.isCharging(), "wave charged without a travelling intake");
            unpaid(wave, "WaterSpoutWave");
            if (WaterIntake.head(wave) == null) return false;
            sneak(false);
            require(wave.isRemoved() && intakeGone(wave) && source.getType() == Material.WATER
                    && !TempBlock.owns(source) && !wave.isMoving() && !CoreAbility.hasAbility(one, WaterSpout.class)
                    && !profile(one).isOnCooldown("WaterSpoutWave") && Stamina.remaining(one) == beforePull,
                    "early wave release paid, launched or left water");
            return true;
        }));
        once("wave-first click", this::startWave);
        stages.add(new Stage("foreign punch reserved", 20, this::foreignPunch));
        stages.add(new Stage("WaterSpoutWave completes its hold before release", 20, () -> {
            require(!wave.isRemoved() && wave.isCharging() && !wave.isMoving(), "interrupted wave hold");
            return wave.getRunningTicks() >= WaterPace.UTILITY.ticks(Math.round(wave.getChargeTime() / 50.0)) + 3;
        }));
        once("IceWave reservation", this::reserve);
        stages.add(new Stage("IceWave attachment", 44, this::attach));
        terrainArms();
        once("WaterArms pending", () -> {
            select(3);
            face(one, null);
            put(cell(7, 0, 4), Material.STONE);
            put(source, Material.STONE);
            one.getInventory().setItemInOffHand(WaterReturn.waterBottleItem());
            vetoArms = true;
            armStart();
        });
        stages.add(new Stage("WaterArms loadout veto", 12, () -> {
            if (!arms.isRemoved()) return false;
            vetoArms = false;
            require(vetoedBindings == 2 && !profile(one).isOnCooldown("WaterArms"), "bottle veto not honored");
            checkBase();
            bottles(true);
            return true;
        }));
        once("WaterArms retry", this::armStart);
        stages.add(new Stage("WaterArms loadout", 12, this::formed));
        once("WaterArms punch accepted", this::armPunch);
        stages.add(new Stage("WaterArms punch counters", 32, this::armFinish));
        armModes();
        bloodControls();
        breathChecks();
    }

    private Cow bloodTarget(double z) {
        Cow cow = world.spawn(new Location(world, 7.5, floor + 1.5, z), Cow.class, mob -> {
            mob.setAdult();
            mob.setAI(false);
            mob.setGravity(false);
            mob.setSilent(true);
            mob.setPersistent(false);
        });
        bloodTargets.add(cow);
        require(cow.isValid(), "invalid Bloodbending target");
        return cow;
    }

    private void positionBloodTarget(Cow cow, double x, double z) {
        require(cow.teleport(new Location(world, x, floor + 1.5, z)), "position Bloodbending target");
        cow.setVelocity(new Vector());
    }

    private long bloodSent;
    private double bloodBalance;

    private void bloodPunch() {
        double before = Stamina.remaining(one);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.Bloodbending.AddTarget");
        require(cost == 120 && ConfigManager.staminaConfig.get().getDouble("Abilities.Bloodbending.PerSecond") == 80
                && before >= cost, "fivefold Bloodbending costs and sufficient stamina, balance=" + before);
        int swings = swingCount;
        punch(one);
        require(swingCount == swings + 1, "Bloodbending punch did not reach swing routing");
        bloodSent = CoreAbility.getCurrentTick();
        bloodBalance = Stamina.remaining(one);
        require(Math.abs(before - bloodBalance) < 1e-6, "Bloodbending charged on swing before pulse contact");
    }

    private boolean bloodArrival(int index) {
        long age = CoreAbility.getCurrentTick() - bloodSent;
        Cow target = bloodTargets.get(index);
        boolean arrived = Bloodbending.isBloodbent(target);
        double now = Stamina.remaining(one);
        double debit = bloodBalance - now;
        bloodBalance = now;
        require(!blood.isRemoved() && !Bloodbending.isBloodbent(two)
                && (index == 0 ? !Bloodbending.isBloodbent(bloodTargets.getLast())
                               : Bloodbending.getBloodbender(bloodTargets.getFirst()) == profile(one))
                && blood.consumesSustainedStamina() == (index > 0 || arrived),
                "Bloodbending unexpected ownership in flight, target=" + index + " age=" + age);
        // Sustained cost is assessed before progress, once for the already-held group.
        // Regeneration is still possible while the first pulse travels.
        double expected = (index == 0 ? 0 : 80.0 / 20) + (arrived ? 120 : 0);
        require(expected == 0 ? debit <= 1e-6 : Math.abs(debit - expected) < 1e-6,
                "Bloodbending target=" + index + " age=" + age + " arrived=" + arrived
                        + " debit=" + debit + " expected=" + expected);
        if (!arrived) return false;
        require(age >= (index == 0 ? 4 : 6) && Bloodbending.getBloodbender(target) == profile(one),
                "early or foreign Bloodbending pulse, target=" + index + " age=" + age);
        getLogger().info("WATERCHECK BLOOD target=" + index + " travel=" + age + " debit=" + debit);
        return true;
    }

    private void requireGroup() {
        require(!blood.isRemoved() && blood.consumesSustainedStamina() && !Bloodbending.isBloodbent(two)
                && bloodTargets.stream().allMatch(cow -> Bloodbending.getBloodbender(cow) == profile(one))
                && !profile(one).isOnCooldown("Bloodbending"), "group ownership or premature recovery");
    }

    private void bloodControls() {
        // Two new grabs now cost 240. Leave room to check a third, denied grab and the following frost burst.
        stages.add(new Stage("Bloodbending recover after WaterArms", 130, () -> Stamina.remaining(one) >= 500));
        once("Bloodbending free preparation and team protection", () -> {
            face(one, null);
            require(two.teleport(new Location(world, 7.5, floor + 1, 6.5)), "position allied player");
            var board = Bukkit.getScoreboardManager().getMainScoreboard();
            require(board.getEntryTeam(one.getName()) == null && board.getEntryTeam(two.getName()) == null
                    && board.getTeam("pshBloodQA") == null, "occupied scoreboard fixture");
            bloodTeam = board.registerNewTeam("pshBloodQA");
            bloodTeam.setAllowFriendlyFire(true);
            bloodTeam.addEntry(one.getName());
            bloodTeam.addEntry(two.getName());
            Cow first = bloodTarget(8.5);
            bloodTeam.addEntry(first.getUniqueId().toString());
            var caster = profile(one);
            var previous = caster.getCooldowns().get("Bloodbending");
            restoreBloodCooldown = () -> {
                caster.removeCooldown("Bloodbending");
                if (previous != null) caster.getCooldowns().put("Bloodbending", previous);
            };
            caster.removeCooldown("Bloodbending");
            caster.getSubElements().add(Element.BLOOD);
            caster.getAbilities().put(5, "Bloodbending");
            ComboManager.forget(one);
            select(4);
            require(caster.canBloodbendAtAnytime() && profile(two).canBeBloodbent(), "blood fixture permissions");
            double before = Stamina.remaining(one);
            sneak(true);
            blood = CoreAbility.getAbility(one, Bloodbending.class);
            require(blood != null && !blood.consumesSustainedStamina() && before == Stamina.remaining(one),
                    "preparation charged or auto-captured");
            bloodPunch();
            require(!Bloodbending.isBloodbent(two) && !Bloodbending.isBloodbent(first), "team member captured");
        });
        once("Bloodbending one pulse per tick", () -> {
            Cow first = bloodTargets.getFirst();
            bloodTeam.removeEntry(first.getUniqueId().toString());
            Cow second = bloodTarget(10.5);
            bloodPunch();
            positionBloodTarget(first, 4.5, 8.5);
            bloodPunch();
            positionBloodTarget(first, 7.5, 8.5);
            require(!Bloodbending.isBloodbent(first) && !Bloodbending.isBloodbent(second)
                    && !Bloodbending.isBloodbent(two) && !blood.consumesSustainedStamina(), "instant acquisition");
        });
        stages.add(new Stage("Bloodbending first pulse pays on contact", 12, () -> bloodArrival(0)));
        once("Bloodbending add behind held target", () -> {
            positionBloodTarget(bloodTargets.getFirst(), 7.5, 8.5);
            positionBloodTarget(bloodTargets.getLast(), 7.5, 10.5);
            bloodPunch();
            require(!Bloodbending.isBloodbent(bloodTargets.getLast()), "instant second acquisition");
        });
        stages.add(new Stage("Bloodbending second pulse pays on contact", 12, () -> {
            if (!bloodArrival(1)) return false;
            requireGroup();
            positionBloodTarget(bloodTargets.getFirst(), 4.5, 8.5);
            positionBloodTarget(bloodTargets.getLast(), 10.5, 8.5);
            face(two, null);
            return true;
        }));
        once("Bloodbending group guidance and empty punch", () -> {
            requireGroup();
            Vector left = Bloodbending.getBloodbendingVector(bloodTargets.getFirst());
            Vector right = Bloodbending.getBloodbendingVector(bloodTargets.getLast());
            require(left != null && right != null && left.getX() > 0 && right.getX() < 0
                    && left.getZ() > 0 && right.getZ() > 0, "group did not converge ahead of caster");
            bloodPunch();
            requireGroup();
        });
        once("Bloodbending add-only mode keeps held targets", () -> {
            positionBloodTarget(bloodTargets.getFirst(), 7.5, 8.5);
            String key = "Abilities.Water.Bloodbending.LaunchHeldTargets";
            var config = ConfigManager.getConfig();
            Object prior = config.get(key);
            try {
                config.set(key, false);
                bloodPunch();
                requireGroup();
            } finally {
                config.set(key, prior);
            }
            bloodTeam.addEntry(bloodTargets.getLast().getUniqueId().toString());
        });
        once("Bloodbending changed allegiance and scoped throw", () -> {
            Cow first = bloodTargets.getFirst(), second = bloodTargets.getLast();
            require(Bloodbending.getBloodbender(first) == profile(one) && !Bloodbending.isBloodbent(second),
                    "new teammate was not independently released");
            positionBloodTarget(first, 7.5, 8.5);
            second.setVelocity(new Vector());
            bloodPunch();
            require(blood.isRemoved() && !Bloodbending.isBloodbent(first) && !Bloodbending.isBloodbent(second)
                    && profile(one).isOnCooldown("Bloodbending") && first.getVelocity().getZ() > 0
                    && second.getVelocity().lengthSquared() == 0, "throw missed or affected a released teammate");
            sneak(false);
        });
    }

    private void wall(Material type) {
        for (int x = 6; x <= 8; x++) for (int y = 1; y <= 6; y++) put(cell(x, y, 13), type);
    }

    private void plantSource(Material plant, Material dried) {
        var patch = new ArrayList<Block>();
        once(plant + " dry source patch", () -> {
            source = cell(7, 1, 8);
            for (int x = 6; x <= 8; x++) for (int z = 8; z <= 10; z++) {
                put(cell(x, 0, z), Material.DIRT);
                Block block = cell(x, 1, z);
                put(block, plant);
                if (plant == Material.OAK_LOG) {
                    var wood = (org.bukkit.block.data.Orientable) block.getBlockData();
                    wood.setAxis(org.bukkit.Axis.X);
                    block.setBlockData(wood, false);
                }
                if (block.getBlockData() instanceof org.bukkit.block.data.type.Leaves leaves) {
                    leaves.setPersistent(true);
                    block.setBlockData(leaves, false);
                }
                patch.add(block);
            }
            require(profile(one).canPlantbend() && !WaterReturn.hasPortableWater(one), "plant access or portable fallback");
            BlockSource.forget(one);
            ComboManager.forget(one);
            // Aim below the top of the short grass outline. The front middle plant has a clear path up.
            face(one, source, .3);
        });
        if (plant == Material.SHORT_GRASS) {
            once("plant source requires access", () -> {
                var bp = profile(one);
                double before = Stamina.remaining(one);
                require(bp.getSubElements().remove(Element.PLANT), "missing plant grant");
                try {
                    require(!bp.canPlantbend(), "unexpected temporary plant access");
                    sneak(true);
                    sneak(false);
                    require(!CoreAbility.hasAbility(one, WaterManipulation.class)
                            && !bp.isOnCooldown("WaterManipulation") && before == Stamina.remaining(one)
                            && patch.stream().allMatch(b -> b.getType() == plant), "plant selected or spent without access");
                } finally {
                    bp.getSubElements().add(Element.PLANT);
                }
            });
            once("protected plant cannot be selected", () -> {
                int previous = denied;
                double before = Stamina.remaining(one);
                protect = true;
                RegionProtection.invalidate(one);
                try {
                    face(one, source, .3);
                    sneak(true);
                    sneak(false);
                    require(denied > previous && !CoreAbility.hasAbility(one, WaterManipulation.class)
                            && !profile(one).isOnCooldown("WaterManipulation") && before == Stamina.remaining(one)
                            && patch.stream().allMatch(b -> b.getType() == plant), "protected plant selection");
                } finally {
                    protect = false;
                    denied = previous;
                    RegionProtection.invalidate(one);
                }
            });
        }
        once(plant + " WaterManipulation sneak selection", () -> {
            BlockSource.forget(one);
            ComboManager.forget(one);
            face(one, source, .3);
            double before = Stamina.remaining(one);
            sneak(true);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isPrepared() && source.equals(shot.getSourceBlock())
                    && WaterSourceVolume.isFinite(shot, source) && !WaterReturn.hasPortableWater(one),
                    "aimed plant not prepared as a finite source");
            require(!shot.isProgressing() && !profile(one).isOnCooldown("WaterManipulation")
                    && before == Stamina.remaining(one) && patch.stream().allMatch(b -> b.getType() == plant),
                    "plant preparation charged or drained early");
        });
        once(plant + " WaterManipulation finite launch", () -> {
            sneak(false);
            face(one, null);
            double before = Stamina.remaining(one);
            double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.WaterManipulation.Activation");
            punch(one);
            require(shot.isProgressing() && !shot.isPrepared() && !shot.isRemoved()
                    && profile(one).isOnCooldown("WaterManipulation"), "plant shot did not launch");
            require(cost == 16 && Math.abs(before - Stamina.remaining(one) - cost) < 1e-6,
                    "expected one WaterManipulation activation");
            if (plant == Material.OAK_LOG) require(source.getBlockData() instanceof org.bukkit.block.data.Orientable wood
                    && wood.getAxis() == org.bukkit.Axis.X, "stripping changed the log axis");
            require(source.getType() == dried && PlantRegrowth.extracted(shot, source)
                    && patch.stream().filter(b -> b.getType() == plant).count() == patch.size() - 1
                    && CoreAbility.getAbilities(one, PlantRegrowth.class).size() == 1, "expected one finite plant debit");
        });
        stages.add(new Stage(plant + " WaterManipulation travel and restoration", 16, () -> {
            require(!shot.isRemoved() && source.getType() == dried, "shot blocked by its own dry source");
            if (source.equals(shot.getSourceBlock())) return false;
            require(shot.getSourceBlock().getType() == Material.WATER, "plant draw never produced moving water");
            shot.remove();
            for (var owner : List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class))) owner.remove();
            require(patch.stream().allMatch(b -> b.getType() == plant) && !WaterReturn.hasPortableWater(one),
                    "plant restoration or duplicate portable credit");
            for (Block block : patch) {
                put(block, Material.AIR);
                put(block.getRelative(0, -1, 0), Material.STONE);
            }
            source = cell(7, 0, 7);
            profile(one).removeCooldown("WaterManipulation");
            BlockSource.forget(one);
            ComboManager.forget(one);
            return true;
        }));
    }

    private void returningTrail() {
        once("an unloaded return cancels without refilling or leaving water", () -> {
            face(one, null);
            for (int z = 5; z <= 11; z++) put(cell(7, 2, z), Material.AIR);
            one.getInventory().setItemInOffHand(new ItemStack(Material.GLASS_BOTTLE));
            WaterReturn lost = new WaterReturn(one, cell(7, 2, 11));
            require(lost.isStarted() && !lost.isRemoved() && WaterIntake.head(lost) != null, "missing return head");
            // Model a cleared Bukkit world reference without unloading the fixture world.
            lost.setLocation(new Location(null, 7.5, floor + 2.5, 11.5) {
                @Override public World getWorld() { throw new IllegalArgumentException("World unloaded"); }
            });
            lost.progress();
            require(lost.isRemoved() && intakeGone(lost) && !CoreAbility.hasAbility(one, WaterReturn.class),
                    "unloaded return retained a cast or wake");
            bottles(false);
            require(!WaterReturn.hasPortableWater(one), "unloaded return granted water credit");
            clearLane();
            one.getInventory().setItemInOffHand(null);
        });
        var path = new IntakePath();
        once("spent water starts returning to an empty bottle", () -> {
            face(one, null);
            for (int z = 5; z <= 11; z++) put(cell(7, 2, z), Material.AIR);
            one.getInventory().setItemInOffHand(new ItemStack(Material.GLASS_BOTTLE));
            refill = new WaterReturn(one, cell(7, 2, 11));
            require(refill.isStarted() && !refill.isRemoved() && noIntakeDisplays(), "refill did not start cleanly");
            bottles(false);
        });
        stages.add(new Stage("refill travels with a full water head and two flowing blocks", 16, () -> {
            require(CoreAbility.getAbility(one, WaterReturn.class) == refill, "refill lost before its wake");
            bottles(false);
            path.sample(refill, cell(7, 2, 11));
            if (!path.advanced()) return false;
            require(refill.getBlock().isExposed() && refill.getBlock() == TempBlock.get(WaterIntake.head(refill).getBlock()),
                    "refill does not own its real water head");
            return true;
        }));
        stages.add(new Stage("one refill and no lingering wake", 32, () -> {
            if (CoreAbility.hasAbility(one, WaterReturn.class)) {
                bottles(false);
                return false;
            }
            bottles(true);
            require(refill.isRemoved() && intakeGone(refill), "refill left its wake behind");
            clearLane();
            one.getInventory().setItemInOffHand(null);
            return true;
        }));
    }

    private boolean noIntakeDisplays() {
        return world.getEntitiesByClass(BlockDisplay.class).stream()
                .noneMatch(d -> d.isValid() && d.getScoreboardTags().contains("psh_water_intake"));
    }

    private boolean intakeGone(CoreAbility cast) {
        return WaterIntake.head(cast) == null && noIntakeDisplays();
    }

    private void unpaid(CoreAbility cast, String key) {
        require(!cast.consumesSustainedStamina() && !profile(cast.getPlayer()).isOnCooldown(key)
                && Stamina.remaining(cast.getPlayer()) >= beforePull && noIntakeDisplays(),
                key + " paid, began sustaining or displayed a fake intake before arrival");
        // Natural regeneration can resume during a long pull. Always compare the next debit with the last balance.
        beforePull = Stamina.remaining(cast.getPlayer());
    }

    private void clearLane() {
        for (int z = 5; z <= 13; z++) for (int y = 1; y <= 3; y++) {
            Block b = cell(7, y, z);
            require(b.getType().isAir() && !TempBlock.owns(b) && !TempBlock.hasRecoveryRecord(b),
                    "intake residue y=" + y + " z=" + z + " " + b.getBlockData());
        }
    }

    // These lanes run due north through open air. Read the actual world cells on every tick.
    private final class IntakePath {
        private Location previous;
        private double first = Double.NaN, nearest = Double.POSITIVE_INFINITY;
        private int steps;
        private boolean flowing;

        void sample(CoreAbility cast, Block start) {
            require(noIntakeDisplays(), "unexpected intake display");
            Location head = WaterIntake.head(cast);
            if (head == null) return;
            require(head.getWorld() == world && head.getBlockX() == 7 && head.getY() > floor
                    && head.getY() < floor + 4, "intake escaped the lane " + head);
            if (previous != null) {
                double step = head.distance(previous);
                require(step <= .501, "intake skipped ahead by " + step);
                if (Math.abs(step - .5) < .001) steps++;
            }
            previous = head.clone();
            nearest = Math.min(nearest, head.getZ());
            if (Double.isNaN(first)) {
                first = nearest;
                require(Math.abs(first - (start.getZ() + .5)) < 1.6, "intake did not start at source z=" + first);
            }
            // The test lanes climb or stay level as z decreases, so this scans from head to tail.
            List<Integer> levels = new ArrayList<>();
            for (int z = 5; z <= 13; z++) for (int y = 3; y >= 1; y--) {
                Block b = cell(7, y, z);
                TempBlock layer = TempBlock.get(b);
                if (layer == null) {
                    require(b.getType().isAir() && !TempBlock.hasRecoveryRecord(b),
                            "unowned intake cell y=" + y + " z=" + z + " " + b.getBlockData());
                    continue;
                }
                require(b.getType() == Material.WATER && layer.isExposed() && layer.getAbility().orElse(null) == cast
                        && layer.surface() == ElementalPart.WATER_SCREEN && TempBlock.getAll(b).size() == 1
                        && !WaterAbility.isBendableWaterTempBlock(layer),
                        "invalid or reusable intake layer at " + b.getLocation());
                int level = ((Levelled)b.getBlockData()).getLevel();
                require((level == 0) == b.equals(head.getBlock()) && z >= head.getBlockZ(),
                        "head and flowing water disagree at " + b.getLocation() + " level=" + level);
                levels.add(level);
            }
            require(!levels.isEmpty() && levels.size() <= 3
                    && levels.equals(List.of(0, 7, 6).subList(0, levels.size())), "invalid wake " + levels);
            if (levels.size() == 3) flowing = true;
        }

        boolean advanced() { return flowing && steps >= 2 && first - nearest > 1.5; }
    }

    private void torrentIntake() {
        once("Torrent refuses a protected pool without starting a trail", () -> {
            source = cell(7, 0, 13);
            put(source, Material.WATER);
            profile(one).getAbilities().put(5, "Torrent");
            select(4);
            BlockSource.forget(one);
            ComboManager.forget(one);
            // At nine blocks, a lower ray hits the stone lip ahead of a full water cell.
            face(one, source, .94);
            require(source.equals(BlockSource.aimed(one, 16)), "missed distant Torrent reservoir");
            int previous = denied;
            double before = Stamina.remaining(one);
            protect = true;
            RegionProtection.invalidate(one);
            try {
                punch(one);
                require(denied > previous && !CoreAbility.hasAbility(one, Torrent.class)
                        && !profile(one).isOnCooldown("Torrent") && Stamina.remaining(one) == before
                        && noIntakeDisplays() && source.getType() == Material.WATER && !TempBlock.owns(source),
                        "protected Torrent draw produced a cast, trail, charge or terrain change");
            } finally {
                protect = false;
                denied = previous;
                RegionProtection.invalidate(one);
            }
        });
        for (String reason : List.of("released", "obstructed", "source replaced")) {
            var path = new IntakePath();
            once("Torrent selects distant water without animating it, " + reason, () -> {
                put(source, Material.WATER);
                BlockSource.forget(one);
                ComboManager.forget(one);
                beforePull = Stamina.remaining(one);
                punch(one);
                torrent = CoreAbility.getAbility(one, Torrent.class);
                require(torrent != null && torrent.isSourceSelected() && source.equals(torrent.getSourceBlock())
                        && intakeGone(torrent), "expected only a selected reservoir");
                clearLane();
            });
            once("hold Sneak to draw the selected water, " + reason, () -> {
                require(torrent.isSourceSelected() && intakeGone(torrent), "early Torrent intake");
                sneak(true);
                unpaid(torrent, "Torrent");
            });
            stages.add(new Stage("Torrent streams full and flowing water, " + reason, 16, () -> {
                require(!torrent.isRemoved() && !torrent.isForming() && !torrent.isFormed()
                        && source.getType() == Material.WATER && !TempBlock.owns(source),
                        "Torrent reached the ring without a visible travelling intake or took the pool");
                unpaid(torrent, "Torrent");
                path.sample(torrent, source);
                if (!path.advanced()) return false;
                require(torrent.isSettingUp() && WaterIntake.head(torrent) != null, "missing active intake");
                if (reason.equals("released")) {
                    sneak(false);
                    require(torrent.isRemoved() && intakeGone(torrent), "released Torrent left its moving trail");
                } else if (reason.equals("obstructed")) {
                    for (int y = 1; y <= 3; y++) put(cell(7, y, 9), Material.STONE);
                } else put(source, Material.PACKED_ICE);
                return true;
            }));
            stages.add(new Stage("unpaid Torrent cleanup, " + reason, 16, () -> {
                unpaid(torrent, "Torrent");
                require(!torrent.isForming() && !torrent.isFormed(), "interrupted draw formed a ring");
                if (!torrent.isRemoved()) return false;
                if (one.isSneaking()) sneak(false);
                Material expected = reason.equals("source replaced") ? Material.PACKED_ICE : Material.WATER;
                require(intakeGone(torrent) && source.getType() == expected && !TempBlock.owns(source)
                        && !TempBlock.hasRecoveryRecord(source) && !WaterReturn.hasPortableWater(one)
                        && !DynamicSources.armed(one, "Torrent"), "late intake, source replacement or free credit");
                if (reason.equals("obstructed")) for (int y = 1; y <= 3; y++) {
                    Block obstacle = cell(7, y, 9);
                    require(obstacle.getType() == Material.STONE && !TempBlock.owns(obstacle),
                            "intake replaced the obstruction");
                    put(obstacle, Material.AIR);
                }
                clearLane();
                return true;
            }));
        }
        once("restore Torrent lane", () -> {
            put(source, Material.STONE);
            source = cell(7, 0, 7);
            select(0);
            profile(one).getAbilities().remove(5);
            profile(one).removeCooldown("Torrent");
            BlockSource.forget(one);
            ComboManager.forget(one);
        });
    }

    private void torrentPatch(boolean turf) {
        Material plant = turf ? Material.GRASS_BLOCK : Material.OAK_LEAVES;
        Material dry = turf ? Material.DIRT : Material.MANGROVE_ROOTS;
        int level = turf ? 0 : 1;
        int front = turf ? 11 : 8;
        var path = new IntakePath();
        var patch = new ArrayList<Block>();
        for (int count : List.of(1, 15, 16)) {
            once("Torrent selects patch of " + count + " " + plant, () -> {
                if (count == 1) {
                    profile(one).getAbilities().put(5, "Torrent");
                    select(4);
                    source = cell(7, level, front);
                }
                for (int i = patch.size(); i < count; i++) {
                    Block block = cell(6 + (i + 1) % 4, level, front + i / 4);
                    put(block, plant);
                    if (block.getBlockData() instanceof org.bukkit.block.data.type.Leaves leaves) {
                        leaves.setPersistent(true);
                        block.setBlockData(leaves, false);
                    }
                    patch.add(block);
                }
                BlockSource.forget(one);
                ComboManager.forget(one);
                face(one, source, turf ? 1 : .45);
                beforePull = Stamina.remaining(one);
                var contact = new PlayerInteractEvent(one, Action.LEFT_CLICK_BLOCK, null, source,
                        org.bukkit.block.BlockFace.NORTH, EquipmentSlot.HAND);
                Bukkit.getPluginManager().callEvent(contact);
                require(contact.useInteractedBlock() == org.bukkit.event.Event.Result.DENY, "selection allowed harvesting");
                torrent = CoreAbility.getAbility(one, Torrent.class);
                require(torrent == null ? noIntakeDisplays() : intakeGone(torrent), "unpaid Torrent selection started a trail");
                require(beforePull == Stamina.remaining(one) && !profile(one).isOnCooldown("Torrent")
                        && patch.stream().allMatch(b -> b.getType() == plant), "selection charged or drained early");
                if (count < 16) {
                    require(torrent == null && !WaterReturn.hasPortableWater(one), "short patch started a Torrent");
                    return;
                }
                require(torrent != null && torrent.isSourceSelected() && source.equals(torrent.getSourceBlock()),
                        "full patch was not selected");
                sneak(true);
            });
        }
        stages.add(new Stage("Torrent paid plant pull", 32, () -> {
            require(!torrent.isRemoved(), "Torrent aborted before pulling the patch");
            if (torrent.isSourceSelected() || torrent.isSettingUp()) {
                unpaid(torrent, "Torrent");
                if (turf) path.sample(torrent, source);
                require(patch.stream().allMatch(b -> b.getType() == plant)
                        && !CoreAbility.hasAbility(one, PlantRegrowth.class), "Torrent drained plants en route");
                return false;
            }
            require(intakeGone(torrent) && (torrent.isForming() || torrent.isFormed())
                    && Math.abs(beforePull - Stamina.remaining(one) - 36) < 1e-6
                    && CoreAbility.getAbilities(one, PlantRegrowth.class).size() == 16
                    && patch.stream().allMatch(b -> b.getType() == dry && PlantRegrowth.extracted(torrent, b)),
                    "expected one activation and exactly 16 plant draws");
            return true;
        }));
        stages.add(new Stage("Torrent formed from " + plant, 64, () -> {
            require(!torrent.isRemoved(), "Torrent lost the paid patch");
            if (!torrent.isFormed()) return false;
            if (turf) require(path.advanced() && path.nearest <= one.getLocation().getZ() + 5,
                    "trail never reached the ring, z=" + path.first + " to " + path.nearest);
            require(intakeGone(torrent), "intake survived ring formation");
            require(!torrent.getBlocks().isEmpty(), "empty Torrent ring");
            face(one, null);
            punch(one);
            return true;
        }));
        stages.add(new Stage("Torrent launched from " + plant, 8, () -> {
            require(!torrent.isRemoved(), "removed before the plant Torrent launched");
            if (!torrent.isLaunching()) return false;
            require(!torrent.getLaunchedBlocks().isEmpty(), "empty Torrent launch");
            sneak(false);
            return true;
        }));
        stages.add(new Stage("Torrent release and restoration of " + plant, 5, () -> {
            if (!torrent.isRemoved()) return false;
            for (var owner : List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class))) owner.remove();
            require(patch.stream().allMatch(b -> b.getType() == plant) && !WaterReturn.hasPortableWater(one),
                    "Torrent restoration or duplicate portable credit");
            for (Block block : patch) put(block, turf ? Material.STONE : Material.AIR);
            select(0);
            profile(one).getAbilities().remove(5);
            profile(one).removeCooldown("Torrent");
            source = cell(7, 0, 7);
            BlockSource.forget(one);
            ComboManager.forget(one);
            return true;
        }));
    }

    private void plantRing(boolean turf) {
        // The second pass has one short grass plant and fifteen grass blocks within draw range.
        Material rest = turf ? Material.GRASS_BLOCK : Material.SHORT_GRASS;
        Material dry = turf ? Material.DIRT : Material.AIR;
        var patch = new ArrayList<Block>();
        Block footing = cell(6, 0, 4);
        for (int count : List.of(1, 16)) {
            once("OctopusForm punches short grass with " + (count - 1) + " nearby " + rest, () -> {
                if (count == 1) {
                    profile(one).getAbilities().put(5, "OctopusForm");
                    select(4);
                    source = cell(7, 1, 8);
                }
                patch.clear();
                for (int x = 6; x <= 9; x++) for (int z = 8; z <= 11; z++) {
                    Block block = cell(x, 1, z);
                    if (count == 1 && !block.equals(source)) continue;
                    put(cell(x, 0, z), Material.DIRT);
                    if (!block.equals(source) && turf) {
                        block = cell(x, 0, z);
                        put(block, rest);
                    } else put(block, Material.SHORT_GRASS);
                    patch.add(block);
                }
                require(patch.size() == count && !WaterReturn.hasPortableWater(one), "unexpected patch or portable fallback");
                BlockSource.forget(one);
                ComboManager.forget(one);
                face(one, source, .3);
                double before = Stamina.remaining(one);
                var contact = new PlayerInteractEvent(one, Action.LEFT_CLICK_BLOCK, null, source,
                        org.bukkit.block.BlockFace.NORTH, EquipmentSlot.HAND);
                Bukkit.getPluginManager().callEvent(contact);
                require(contact.useInteractedBlock() == org.bukkit.event.Event.Result.DENY, "selection allowed harvesting");
                octopus = CoreAbility.getAbility(one, OctopusForm.class);
                require(octopus != null && octopus.isSourceSelected() && source.equals(octopus.getSourceBlock())
                        && WaterSourceVolume.isFinite(octopus, source), "punch missed finite grass source");
                require(before == Stamina.remaining(one) && !profile(one).isOnCooldown("OctopusForm")
                        && patch.stream().allMatch(b -> b.getType() == (b.equals(source) ? Material.SHORT_GRASS : rest)), "selection charged or drained early");
            });
            once("OctopusForm sneak draw from " + count + " grass", () -> {
                beforePull = Stamina.remaining(one);
                sneak(true);
                if (count == 1) {
                    require(octopus.isRemoved() && !CoreAbility.hasAbility(one, OctopusForm.class)
                            && !profile(one).isOnCooldown("OctopusForm") && beforePull == Stamina.remaining(one)
                            && source.getType() == Material.SHORT_GRASS && !CoreAbility.hasAbility(one, PlantRegrowth.class)
                            && !WaterReturn.hasPortableWater(one), "short patch paid or partially consumed");
                    sneak(false);
                    return;
                }
                put(footing, Material.WATER);
                require(!octopus.isRemoved() && octopus.isSettingUp(), "OctopusForm missed the full patch");
                unpaid(octopus, "OctopusForm");
            });
        }
        stages.add(new Stage("OctopusForm pays for " + rest + " at the ring", 20, () -> {
            require(!octopus.isRemoved(), "OctopusForm lost the incoming water");
            if (octopus.isSettingUp()) {
                unpaid(octopus, "OctopusForm");
                require(!CoreAbility.hasAbility(one, PlantRegrowth.class)
                        && patch.stream().allMatch(b -> b.getType() == (b.equals(source) ? Material.SHORT_GRASS : rest)),
                        "OctopusForm extracted plants during travel");
                return false;
            }
            double cost = Stamina.activationCost(octopus);
            require(intakeGone(octopus) && (octopus.isForming() || octopus.isFormed()) && cost == 24
                    && Math.abs(beforePull - Stamina.remaining(one) - cost) < 1e-6, "expected one OctopusForm activation");
            require(CoreAbility.getAbilities(one, PlantRegrowth.class).size() == 16
                    && patch.stream().allMatch(b -> b.getType() == (b.equals(source) ? Material.AIR : dry) && PlantRegrowth.extracted(octopus, b)),
                    "expected all 16 plant cells to dry under this cast");
            return true;
        }));
        stages.add(new Stage("OctopusForm from " + rest + " finishes formation", 64, () -> {
            require(!octopus.isRemoved(), "plant ring aborted after draw");
            if (!octopus.isFormed()) return false;
            TempBlock ice = TempBlock.get(footing);
            require(ice != null && ice.getAbility().orElse(null) == octopus && footing.getType() == Material.ICE
                    && ice.getRevertTime() == 0, "footing thaw began before release");
            sneak(false);
            return true;
        }));
        stages.add(new Stage("OctopusForm plant release and restoration", 5, () -> {
            if (!octopus.isRemoved()) return false;
            TempBlock ice = TempBlock.get(footing);
            require(ice != null && ice.getRevertTime() - System.currentTimeMillis() > 49_000, "missing exit thaw");
            WaterSourceVolume.releaseLayer(ice);
            require(footing.getType() == Material.WATER, "footing water not restored");
            put(footing, Material.STONE);
            for (var owner : List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class))) owner.remove();
            require(patch.stream().allMatch(b -> b.getType() == (b.equals(source) ? Material.SHORT_GRASS : rest)) && !WaterReturn.hasPortableWater(one),
                    "plant ring restoration or duplicate portable credit");
            for (Block block : patch) {
                put(cell(block.getX(), 1, block.getZ()), Material.AIR);
                put(cell(block.getX(), 0, block.getZ()), Material.STONE);
            }
            select(0);
            profile(one).getAbilities().remove(5);
            profile(one).removeCooldown("OctopusForm");
            source = cell(7, 0, 7);
            BlockSource.forget(one);
            ComboManager.forget(one);
            return true;
        }));
    }

    private void checkIceSupply() {
        require(iceSupply.source().equals(source) && source.getBlockData().equals(iceSupply.data())
                && TempBlock.get(source) == iceSupply.layer() && iceSupply.matches(source)
                && !CoreAbility.hasAbility(one, PlantRegrowth.class) && !WaterReturn.hasPortableWater(one),
                "ice changed, gained a cover or produced a second supply at " + source.getLocation());
        if (iceSupply.layer() != null) {
            PhaseChange owner = CoreAbility.getAbility(two, PhaseChange.class);
            require(owner != null && !owner.isRemoved() && iceSupply.layer().isExposed()
                    && PhaseChange.getFrozenBlocksMap().get(iceSupply.layer()) == two
                    && iceSupply.layer().getAbility().orElse(null) == owner,
                    "the draw displaced the original PhaseChange owner");
        }
    }

    private void frostedIceBudget() {
        // Keep this synchronous so native random ticks cannot change the age between checks.
        put(source, Material.FROSTED_ICE);
        source.setBlockData(Bukkit.createBlockData("minecraft:frosted_ice[age=2]"), false);
        iceSupply = WaterSourceVolume.Selection.capture(source);
        WaterManipulation probe = prepareSource();
        int[] attempts = {0};
        try {
            require(WaterSourceVolume.isFinite(probe, source) && WaterSourceVolume.isFinite(probe, source, false)
                    && WaterSourceVolume.canDraw(probe, source, 1) && !WaterSourceVolume.canDraw(probe, source, 2),
                    "aged frosted ice must supply exactly one unit");
            require(!WaterSourceVolume.draw(probe, source, 2, () -> { attempts[0]++; return true; })
                    && attempts[0] == 0 && iceSupply.matches(source), "short ice draw charged or changed terrain");
            require(!WaterSourceVolume.draw(probe, source, 1, () -> { attempts[0]++; return false; })
                    && attempts[0] == 1 && iceSupply.matches(source), "rejected ice payment changed terrain or age");
            require(WaterSourceVolume.draw(probe, source, 1, false, () -> { attempts[0]++; return true; })
                    && attempts[0] == 2 && source.getType() == Material.AIR && WaterSourceVolume.spentIce(probe, source),
                    "paid frosted ice draw did not leave its own exposed air layer");
        } finally {
            TempBlock spent = TempBlock.get(source);
            if (spent != null && spent.getAbility().orElse(null) == probe) WaterSourceVolume.releaseLayer(spent);
            probe.remove();
        }
        checkIceSupply();
    }

    private void iceBudget() {
        for (Material type : List.of(Material.ICE, Material.PACKED_ICE, Material.BLUE_ICE)) {
            put(source, type);
            iceSupply = WaterSourceVolume.Selection.capture(source);
            WaterManipulation probe = prepareSource();
            int units = WaterSourceVolume.LARGE_DRAW_UNITS;
            int[] attempts = {0};
            require(!WaterSourceVolume.isFinite(probe, source)
                    && !WaterSourceVolume.isFinite(probe, source, false)
                    && WaterSourceVolume.canDraw(probe, source, units)
                    && !WaterSourceVolume.draw(probe, source, units, () -> { attempts[0]++; return false; })
                    && WaterSourceVolume.draw(probe, source, units, false, () -> { attempts[0]++; return true; })
                    && attempts[0] == 2, type + " must still require exactly one successful payment per draw");
            probe.remove();
            checkIceSupply();
        }
        Block neighbor = source.getRelative(1, 0, 0);
        put(neighbor, Material.PACKED_ICE);
        for (Material snow : List.of(Material.SNOW_BLOCK, Material.POWDER_SNOW_CAULDRON)) {
            put(source, snow);
            WaterManipulation probe = prepareSource();
            require(WaterSourceVolume.isFinite(probe, source) && WaterSourceVolume.canDraw(probe, source, 1)
                    && !WaterSourceVolume.canDraw(probe, source, 2) && neighbor.getType() == Material.PACKED_ICE,
                    snow + " used neighboring reusable ice to satisfy a finite draw");
            probe.remove();
        }
        put(neighbor, Material.STONE);
    }

    private void rejectedIce() {
        put(source, Material.ICE);
        iceSupply = WaterSourceVolume.Selection.capture(source);
        BlockSource.forget(one);
        ComboManager.forget(one);
        face(one, source);
        var bp = profile(one);
        double before = Stamina.remaining(one);
        require(bp.getSubElements().remove(Element.ICE), "missing Ice grant");
        try {
            sneak(true);
            sneak(false);
            require(!bp.canIcebend() && !CoreAbility.hasAbility(one, WaterManipulation.class),
                    "ice selected without Icebending");
        } finally {
            bp.getSubElements().add(Element.ICE);
        }
        face(one, null);
        WaterManipulation covered = prepareSource();
        TempBlock replacement = new TempBlock(source, source.getBlockData()).setBendableSource(true);
        try {
            require(replacement.isExposed() && !iceSupply.matches(source), "identical ice cover missing");
            covered.moveWater();
            require(covered.isRemoved() && !covered.isProgressing() && replacement.isExposed(),
                    "shot adopted or removed another layer of the same ice");
        } finally {
            WaterSourceVolume.releaseLayer(replacement);
        }
        WaterManipulation blocked = prepareSource();
        int previous = denied;
        protect = true;
        RegionProtection.invalidate(one);
        try {
            blocked.moveWater();
            require(denied > previous && blocked.isRemoved() && !blocked.isProgressing(), "protected ice launched");
        } finally {
            protect = false;
            denied = previous;
            RegionProtection.invalidate(one);
        }
        require(before == Stamina.remaining(one) && !bp.isOnCooldown("WaterManipulation"), "rejected ice charged");
        checkIceSupply();
    }

    private void checkIceDraw(WaterSourceVolume.Selection adjacent) {
        if (iceSupply.layer() == null) {
            checkIceSupply();
            return;
        }
        require(iceSupply.layer().isReverted() && !PhaseChange.getFrozenBlocksMap().containsKey(iceSupply.layer())
                && source.getType() == Material.WATER && !TempBlock.owns(source) && !TempBlock.hasRecoveryRecord(source)
                && !CoreAbility.hasAbility(one, PlantRegrowth.class) && !WaterReturn.hasPortableWater(one),
                "spent PhaseChange ice did not expose its original water or granted extra supply");
        require(adjacent.matches(adjacent.source()) && PhaseChange.getFrozenBlocksMap().get(adjacent.layer()) == two,
                "one-unit shot displaced the neighboring PhaseChange layer");
    }

    private void reusableIce() {
        once("natural ice remains reusable and snow stays finite", this::iceBudget);
        once("aged frosted ice is finite and recovers its exact age", this::frostedIceBudget);
        once("ice still requires permission, protection and matching ownership", this::rejectedIce);
        // Reuse the same natural block twice, then spend only one of the other player's two ice cells.
        Block neighbor = source.getRelative(-1, 0, 0);
        WaterSourceVolume.Selection[] adjacent = new WaterSourceVolume.Selection[1];
        for (String draw : List.of("first", "repeat", "PhaseChange")) {
            if (draw.equals("PhaseChange")) {
                once("aim a PhaseChange pulse at the pool", () -> {
                    put(source, Material.WATER);
                    put(neighbor, Material.WATER);
                    face(two, source, .90);
                    punch(two);
                    require(CoreAbility.hasAbility(two, PhaseChange.class) && source.getType() == Material.WATER,
                            "missing or instant PhaseChange pulse");
                });
                stages.add(new Stage("PhaseChange pulse reaches borrowed ice", 16, () -> {
                    if (source.getType() == Material.WATER || neighbor.getType() == Material.WATER) return false;
                    iceSupply = WaterSourceVolume.Selection.capture(source);
                    adjacent[0] = WaterSourceVolume.Selection.capture(neighbor);
                    require(source.getType() == Material.ICE && iceSupply.layer() != null
                            && neighbor.getType() == Material.ICE && adjacent[0].layer() != null, "phase ice missing");
                    return true;
                }));
            }
            once(draw + " ice WaterManipulation launch", () -> {
                checkIceSupply();
                BlockSource.forget(one);
                ComboManager.forget(one);
                face(one, source);
                double before = Stamina.remaining(one);
                sneak(true);
                sneak(false);
                shot = CoreAbility.getAbility(one, WaterManipulation.class);
                require(shot != null && shot.isPrepared() && source.equals(shot.getSourceBlock())
                        && before == Stamina.remaining(one), "fresh ice selection failed or charged");
                checkIceSupply();
                require(WaterSourceVolume.isFinite(shot, source) == draw.equals("PhaseChange"), "incorrect ice budget");
                face(one, null);
                punch(one);
                require(shot.isProgressing() && profile(one).isOnCooldown("WaterManipulation")
                        && Math.abs(before - Stamina.remaining(one) - 16) < 1e-6, "ice launch payment");
                checkIceDraw(adjacent[0]);
            });
            stages.add(new Stage(draw + " ice stream clears lift and moves forward", 12, () -> {
                checkIceDraw(adjacent[0]);
                require(!shot.isRemoved() && shot.isProgressing(), "ice draw obstructed its own lift");
                if (shot.isSettingUp() || shot.getSourceBlock().getZ() <= source.getZ()) return false;
                require(shot.getSourceBlock().getType() == Material.WATER, "no moving head past the lift");
                shot.remove();
                checkIceDraw(adjacent[0]);
                profile(one).removeCooldown("WaterManipulation");
                if (iceSupply.layer() != null) {
                    // Let the owning cast's normal range check release the layer on its next tick.
                    CoreAbility.getAbility(two, PhaseChange.class).setFreezeControlRadius(1);
                }
                return true;
            }));
        }
        stages.add(new Stage("unspent ice thaws when the owner loses control", 4, () -> {
            if (CoreAbility.hasAbility(two, PhaseChange.class)) return false;
            require(source.getType() == Material.WATER && TempBlock.get(source) == null
                    && !PhaseChange.getFrozenBlocksMap().containsKey(iceSupply.layer())
                    && neighbor.getType() == Material.WATER && !TempBlock.owns(neighbor)
                    && !PhaseChange.getFrozenBlocksMap().containsKey(adjacent[0].layer()), "phase cleanup lost");
            put(neighbor, Material.STONE);
            profile(two).removeCooldown("PhaseChangeFreeze");
            profile(two).removeCooldown("PhaseChange");
            BlockSource.forget(two);
            ComboManager.forget(two);
            face(two, null);
            return true;
        }));
        once("Torrent selects solitary blue ice", () -> {
            put(source, Material.BLUE_ICE);
            iceSupply = WaterSourceVolume.Selection.capture(source);
            profile(one).getAbilities().put(5, "Torrent");
            select(4);
            BlockSource.forget(one);
            ComboManager.forget(one);
            face(one, source);
            beforePull = Stamina.remaining(one);
            punch(one);
            torrent = CoreAbility.getAbility(one, Torrent.class);
            require(torrent != null && torrent.isSourceSelected() && source.equals(torrent.getSourceBlock())
                    && Stamina.remaining(one) == beforePull, "single ice Torrent selection");
            sneak(true);
        });
        stages.add(new Stage("Torrent forms from solitary blue ice", 40, () -> {
            checkIceSupply();
            require(!torrent.isRemoved(), "Torrent lost intact ice");
            if (torrent.isSourceSelected() || torrent.isSettingUp()) unpaid(torrent, "Torrent");
            if (!torrent.isFormed()) return false;
            require(intakeGone(torrent), "ice intake survived ring formation");
            require(!torrent.getBlocks().isEmpty() && Math.abs(beforePull - Stamina.remaining(one) - 36) < 1e-6,
                    "empty ring or incorrect Torrent debit");
            torrent.remove(); // End the ring before release so it cannot start a second wave.
            sneak(false);
            select(0);
            profile(one).removeCooldown("Torrent");
            checkIceSupply();
            return true;
        }));
        once("OctopusForm draws from the same blue ice", () -> {
            profile(one).getAbilities().put(5, "OctopusForm");
            select(4);
            BlockSource.forget(one);
            ComboManager.forget(one);
            face(one, source);
            beforePull = Stamina.remaining(one);
            punch(one);
            octopus = CoreAbility.getAbility(one, OctopusForm.class);
            require(octopus != null && octopus.isSourceSelected() && source.equals(octopus.getSourceBlock())
                    && beforePull == Stamina.remaining(one), "single ice OctopusForm selection");
            sneak(true);
            require(octopus.isSettingUp(), "single ice OctopusForm intake");
            unpaid(octopus, "OctopusForm");
            checkIceSupply();
        });
        stages.add(new Stage("OctopusForm pays for blue ice only on arrival", 16, () -> {
            checkIceSupply();
            require(!octopus.isRemoved(), "OctopusForm lost the incoming ice");
            if (octopus.isSettingUp()) {
                unpaid(octopus, "OctopusForm");
                return false;
            }
            require(intakeGone(octopus) && (octopus.isForming() || octopus.isFormed())
                    && Math.abs(beforePull - Stamina.remaining(one) - 24) < 1e-6, "single ice OctopusForm activation");
            return true;
        }));
        stages.add(new Stage("OctopusForm forms without covering the ice", 48, () -> {
            checkIceSupply();
            require(!octopus.isRemoved(), "OctopusForm lost intact ice");
            if (!octopus.isFormed()) return false;
            sneak(false);
            require(octopus.isRemoved(), "OctopusForm release failed");
            checkIceSupply();
            select(0);
            profile(one).getAbilities().remove(5);
            profile(one).removeCooldown("OctopusForm");
            return true;
        }));
        once("packed ice tag supports an intact WaterSpout base", () -> {
            Block support = cell(7, 0, 4);
            put(support, Material.PACKED_ICE);
            select(2);
            BlockSource.forget(one);
            ComboManager.forget(one);
            face(one, null);
            punch(one);
            WaterSpout column = CoreAbility.getAbility(one, WaterSpout.class);
            require(column != null && column.isCanBendOnPackedIce() && !CoreAbility.hasAbility(one, WaterSpoutWave.class)
                    && support.getType() == Material.PACKED_ICE && !TempBlock.isTempBlock(support), "packed ice column");
            column.remove();
            require(support.getType() == Material.PACKED_ICE, "column removed its support");
            put(support, Material.STONE);
            select(0);
            profile(one).removeCooldown("WaterSpout");
            BlockSource.forget(one);
            ComboManager.forget(one);
        });
    }

    private void withoutDynamicWater(Runnable operation) {
        String key = "Properties.Water.DynamicSourcing";
        var config = ConfigManager.getConfig();
        Object previous = config.get(key);
        try {
            config.set(key, false);
            operation.run();
        } finally {
            config.set(key, previous);
        }
    }

    private void preparePortable() {
        double before = Stamina.remaining(one);
        punch(one);
        shot = CoreAbility.getAbility(one, WaterManipulation.class);
        require(shot != null && shot.isPrepared() && !shot.isProgressing() && WaterSourceVolume.available(shot)
                && !profile(one).isOnCooldown("WaterManipulation") && Stamina.remaining(one) == before,
                "expected an unpaid portable preparation without flight or cooldown");
        bottles(true);
    }

    private void manipulationInputs() {
        String move = "WaterManipulation";
        once("idle punch prepares aimed water without firing", () -> {
            require(ConfigManager.getConfig().getBoolean("Properties.Water.DynamicSourcing")
                    && source.getType() == Material.WATER && !WaterReturn.hasPortableWater(one), "stock terrain fixture");
            BlockSource.forget(one);
            ComboManager.forget(one);
            face(one, source);
            double before = Stamina.remaining(one);
            punch(one);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isPrepared() && !shot.isProgressing() && source.equals(shot.getSourceBlock())
                    && before == Stamina.remaining(one) && !profile(one).isOnCooldown(move), "terrain punch skipped preparation");
        });
        once("fresh sneak discards a missed selection", () -> {
            face(one, null);
            withoutDynamicWater(() -> {
                sneak(true);
                sneak(false);
            });
            require(shot.isRemoved() && !CoreAbility.hasAbility(one, WaterManipulation.class), "stale preparation survived");
        });
        once("punch memory cannot act as a sneak selection", () -> {
            punch(one);
            require(!CoreAbility.hasAbility(one, WaterManipulation.class), "punch recalled a punch-only source");
        });
        once("slot change clears preparation and source", () -> {
            face(one, source);
            sneak(true);
            sneak(false);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isPrepared() && source.equals(shot.getSourceBlock()), "missing sneak preparation");
            select(1);
            select(0);
            require(shot.isRemoved(), "slot change retained preparation");
            face(one, null);
            ComboManager.forget(one);
        });
        once("slot return needs a new water mark", () -> {
            double before = Stamina.remaining(one);
            punch(one);
            require(!CoreAbility.hasAbility(one, WaterManipulation.class) && before == Stamina.remaining(one),
                    "slot return recalled another session");
            face(one, source);
            BlockSource.update(one, ClickType.SHIFT_DOWN);
            face(one, null);
        });
        once("disabled dynamic sourcing refuses remembered water", () -> {
            double before = Stamina.remaining(one);
            withoutDynamicWater(() -> punch(one));
            require(!CoreAbility.hasAbility(one, WaterManipulation.class) && before == Stamina.remaining(one)
                    && !profile(one).isOnCooldown(move), "disabled recall prepared or paid");
        });
        once("protected water cannot be recalled", () -> {
            int previous = denied;
            double before = Stamina.remaining(one);
            protect = true;
            RegionProtection.invalidate(one);
            try {
                punch(one);
                require(denied > previous && !CoreAbility.hasAbility(one, WaterManipulation.class)
                        && before == Stamina.remaining(one) && !profile(one).isOnCooldown(move), "protected recall");
            } finally {
                protect = false;
                denied = previous;
                RegionProtection.invalidate(one);
            }
        });
        once("recovery suppresses idle selection", () -> {
            double before = Stamina.remaining(one);
            profile(one).addCooldown(move, 30_000L);
            punch(one);
            require(!CoreAbility.hasAbility(one, WaterManipulation.class) && before == Stamina.remaining(one)
                    && profile(one).isOnCooldown(move), "idle punch bypassed recovery");
            profile(one).removeCooldown(move);
        });
        once("sneak selection wins over nearby water on punch", () -> {
            Block near = cell(7, 0, 5);
            put(near, Material.WATER);
            face(one, near);
            punch(one);
            WaterManipulation remembered = CoreAbility.getAbility(one, WaterManipulation.class);
            require(remembered != null && remembered.isPrepared() && source.equals(remembered.getSourceBlock()),
                    "incidental close water displaced the chosen source");
            remembered.remove();
            put(near, Material.STONE);
            face(one, null);
        });
        once("idle punch recalls the last valid sneak source while looking away", () -> {
            double before = Stamina.remaining(one);
            punch(one);
            shot = CoreAbility.getAbility(one, WaterManipulation.class);
            require(shot != null && shot.isPrepared() && !shot.isProgressing() && source.equals(shot.getSourceBlock())
                    && before == Stamina.remaining(one) && !profile(one).isOnCooldown(move), "sneak recall did not prepare");
        });
        once("next punch launches recalled water", () -> {
            double before = Stamina.remaining(one);
            punch(one);
            require(shot.isProgressing() && !shot.isPrepared() && profile(one).isOnCooldown(move)
                    && Math.abs(before - Stamina.remaining(one) - 16) < 1e-6, "recalled launch did not pay once");
            // Hold recovery across scheduler jitter. Release it explicitly once the first head can steer.
            profile(one).addCooldown(move, 30_000L);
        });
        once("sneak prepares another source during recovery", () -> {
            Block other = cell(11, 0, 8);
            put(other, Material.WATER);
            face(one, other);
            double before = Stamina.remaining(one);
            sneak(true);
            sneak(false);
            var casts = CoreAbility.getAbilities(one, WaterManipulation.class);
            nextShot = casts.stream().filter(WaterManipulation::isPrepared).findFirst().orElse(null);
            require(casts.size() == 2 && nextShot != null && other.equals(nextShot.getSourceBlock())
                    && shot.isProgressing() && !shot.isRemoved() && before == Stamina.remaining(one)
                    && profile(one).isOnCooldown(move), "recovery blocked selection or replaced flight");
        });
        stages.add(new Stage("cooldown punch steers a flight without launching the held source", 12, () -> {
            require(!shot.isRemoved() && shot.isProgressing() && !nextShot.isRemoved(), "lost flight or preparation");
            if (shot.isSettingUp()) return false;
            face(one, cell(14, 2, 8), .62);
            double before = Stamina.remaining(one);
            punch(one);
            require(shot.getTargetDirection().getX() > .2 && nextShot.isPrepared() && !nextShot.isProgressing()
                    && profile(one).isOnCooldown(move) && before == Stamina.remaining(one), "cooldown steering or payment");
            return true;
        }));
        once("ready punch redirects first stream and launches second", () -> {
            profile(one).removeCooldown(move);
            face(one, cell(1, 2, 10), .62);
            double before = Stamina.remaining(one);
            punch(one);
            require(shot.isProgressing() && shot.getTargetDirection().getX() < -.2 && nextShot.isProgressing()
                    && !nextShot.isPrepared() && profile(one).isOnCooldown(move)
                    && Math.abs(before - Stamina.remaining(one) - 16) < 1e-6, "steering and paid launch did not coexist");
        });
        stages.add(new Stage("one punch redirects both owned streams", 12, () -> {
            require(!shot.isRemoved() && !nextShot.isRemoved() && shot.isProgressing() && nextShot.isProgressing(),
                    "lost concurrent stream");
            if (nextShot.isSettingUp()) return false;
            face(one, cell(14, 2, 8), .62);
            double before = Stamina.remaining(one);
            punch(one);
            require(shot.getTargetDirection().getX() > .2 && nextShot.getTargetDirection().getX() > .2
                    && CoreAbility.getAbilities(one, WaterManipulation.class).size() == 2
                    && before == Stamina.remaining(one), "punch must steer both without a third cast");
            shot.remove();
            return true;
        }));
        once("hostile left click takes over one moving stream", () -> {
            require(world.getPVP() && !nextShot.isRemoved() && !WaterReturn.hasPortableWater(two), "hostile fixture");
            two.getInventory().setHeldItemSlot(0);
            BlockSource.forget(two);
            ComboManager.forget(two);
            Location head = nextShot.getLocation().clone();
            face(two, head.getBlock(), .5);
            double before = Stamina.remaining(two);
            punch(two);
            WaterManipulation taken = CoreAbility.getAbility(two, WaterManipulation.class);
            require(nextShot.isRemoved() && !CoreAbility.hasAbility(one, WaterManipulation.class)
                    && taken != null && taken.isProgressing() && !taken.isSettingUp() && head.equals(taken.getLocation())
                    && profile(two).isOnCooldown(move) && Math.abs(before - Stamina.remaining(two) - 16) < 1e-6,
                    "hostile punch did not transfer and pay for the moving head");
            taken.remove();
            two.getInventory().setHeldItemSlot(1);
            for (Player p : List.of(one, two)) {
                profile(p).removeCooldown(move);
                BlockSource.forget(p);
                ComboManager.forget(p);
                face(p, null);
            }
            require(source.getType() == Material.WATER && cell(11, 0, 8).getType() == Material.WATER, "lost reusable water");
            put(cell(11, 0, 8), Material.STONE);
        });
    }

    private WaterManipulation prepareSource() {
        WaterManipulation cast = new WaterManipulation(one, source);
        require(cast.isStarted() && !cast.isRemoved() && cast.isPrepared(), "preparation");
        return cast;
    }

    private void sourceInvalidation() {
        double before = Stamina.remaining(one);
        WaterManipulation blocked = prepareSource();
        protect = true;
        RegionProtection.invalidate(one);
        blocked.moveWater();
        protect = false;
        RegionProtection.invalidate(one);
        require(denied > 0 && blocked.isRemoved() && !blocked.isProgressing()
                && source.getType() == Material.WATER, "protected source launched");
        WaterManipulation changed = prepareSource();
        put(source, Material.WET_SPONGE);
        changed.moveWater();
        require(changed.isRemoved() && !changed.isProgressing() && source.getType() == Material.WET_SPONGE,
                "changed bendable source launched");
        require(before == Stamina.remaining(one) && !profile(one).isOnCooldown("WaterManipulation"),
                "invalidated draw charged");
    }

    private void breathChecks() {
        once("FrostBreath clean early cancel", () -> {
            var bp = profile(one);
            face(one, null);
            // Keep the previously thrown cow and teammate out of this cone.
            positionBloodTarget(bloodTargets.getFirst(), 2.5, 10.5);
            positionBloodTarget(bloodTargets.getLast(), 2.5, 12.5);
            bloodTeam.removeEntry(two.getName());
            require(two.teleport(new Location(world, 7.5, floor + 1, 6.5)), "position frost target");
            two.setFreezeTicks(0);
            frostCow = bloodTarget(7.5);
            frostBystander = bloodTarget(7.5);
            positionBloodTarget(frostBystander, 9.2, 7.5);
            bp.getAbilities().put(6, "FrostBreath");
            select(5);
            ComboManager.forget(one);
            frostStart = Stamina.remaining(one);
            var settings = ConfigManager.staminaConfig.get();
            require(settings.getDouble("Abilities.FrostBreath.BreathTick") == .4
                    && settings.getDouble("Abilities.FrostBreath.Activation") == 16 && frostStart >= 21,
                    "breath defaults or budget " + frostStart);
            sneak(true);
            var initial = CoreAbility.getAbility(one, FrostBreath.class);
            require(initial != null && initial.charging(), "no charge");
            sneak(false);
            require(initial.isRemoved() && !bp.isOnCooldown("FrostBreath") && frostStart == Stamina.remaining(one),
                    "early release drained or started cooldown");
            sneak(true);
            frost = CoreAbility.getAbility(one, FrostBreath.class);
            require(frost != null && frost.charging(), "cannot restart charge");
        });
        stages.add(new Stage("FrostBreath 30 ticks then automatic burst", 33, () -> {
            long tick = frostTick;
            require(!frost.isRemoved(), "removed before firing at " + tick);
            if (tick < 30) {
                require(frost.charging() && Stamina.remaining(one) == frostStart && !profile(one).isOnCooldown("FrostBreath")
                        && two.getFreezeTicks() == 0 && shards() == 0, "early cost, hit or display at " + tick);
                return false;
            }
            require(tick == 30 && !frost.charging() && profile(one).isOnCooldown("FrostBreath")
                    && Math.abs(frostStart - Stamina.remaining(one) - 16) < 1e-6,
                    "burst timing, cooldown or activation tick=" + tick + " cost=" + (frostStart - Stamina.remaining(one)));
            require(two.getFreezeTicks() == 0 && !held() && shards() == 0 && shards(frostCow) == 0
                    && !frostCow.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS),
                    "FrostBreath hit before the front advanced");
            sneak(false);
            require(!frost.isRemoved(), "release interrupted committed burst");
            return true;
        }));
        once("FrostBreath first cloud reaches player", () -> {
            require(frostTick == 31 && Math.abs(frostStart - Stamina.remaining(one) - 16.4) < 1e-6,
                    "first cloud tick=" + frostTick + " debit=" + (frostStart - Stamina.remaining(one)));
            require(two.getFreezeTicks() >= 130 && two.getFreezeTicks() < two.getMaxFreezeTicks()
                    && !frostCow.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS) && shards(frostCow) == 0,
                    "missing player frost cue or premature mob contact");
            require(!frostBystander.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS),
                    "frost reached beyond the visible snow");
            require(shards() == 6 && held() && cell(7, 2, 6).getType().isAir()
                    && cell(7, 3, 6).getType().isAir(), "expected six non-solid ankle displays, found " + shards());
        });
        once("FrostBreath next cloud reaches cow", () -> {
            require(frostTick == 32 && Math.abs(frostStart - Stamina.remaining(one) - 16.8) < 1e-6
                    && held() && shards() == 6 && shards(frostCow) == 6
                    && frostCow.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS) && frostCow.getFreezeTicks() == 0,
                    "second cloud tick=" + frostTick + " debit=" + (frostStart - Stamina.remaining(one))
                            + " cow shards=" + shards(frostCow));
        });
        stages.add(new Stage("FrostBreath one-second hold, payment and display cleanup", 23, () -> {
            long tick = frostTick;
            require(!frostBystander.hasPotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS)
                    && shards(frostBystander) == 0, "frost reached beyond the visible snow at " + tick);
            if (tick < 52) {
                require(held() == (tick < 51) && shards() == (tick < 51 ? 6 : 0) && shards(frostCow) == 6,
                        "independent hold timing at " + tick + " player=" + shards() + " cow=" + shards(frostCow));
                return false;
            }
            double debit = frostStart - Stamina.remaining(one);
            require(tick == 52 && !held() && shards() == 0 && shards(frostCow) == 0
                    && frost.isRemoved() && Math.abs(debit - 20.8) < 1e-6,
                    "residual hold / extra payment at " + tick + " cost=" + debit + " shards=" + shards());
            getLogger().info("WATERCHECK FROST charge=30 hold=20 shards=6->0 debit=" + debit
                    + " contact=31,32 release=51,52");
            profile(one).removeCooldown("FrostBreath");
            two.setFreezeTicks(0);
            two.removePotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS);
            return true;
        }));
    }

    private long frostTick = -1;
    @EventHandler(priority = EventPriority.MONITOR)
    public void observeFrost(com.projectsevenhavens.event.AbilityProgressEvent event) {
        // CoreAbility increments the global clock after progress, before the next harness callback.
        if (event.getAbility() == frost) frostTick = frost.getRunningTicks();
    }

    private Cow frostCow, frostBystander, armBystander;
    private double armSideHealth, armTargetHealth;
    private double frostStart;
    private FrostBreath frost;
    private long shards() {
        return shards(two);
    }

    private long shards(org.bukkit.entity.LivingEntity subject) {
        return world.getEntitiesByClass(org.bukkit.entity.BlockDisplay.class).stream()
                .filter(d -> d.isValid() && !d.isPersistent() && d.getLocation().distanceSquared(subject.getLocation()) < .25
                        && (d.getBlock().getMaterial() == Material.ICE || d.getBlock().getMaterial() == Material.PACKED_ICE)).count();
    }

    private boolean held() {
        Location from = two.getLocation();
        Location next = com.projectsevenhavens.util.FootRestraint.constrain(two, from, from.clone().add(.1, .2, 0));
        return next.distanceSquared(from) < 1e-8;
    }

    private void replaceSponge() {
        WaterManipulation cast = prepareSource();
        cast.moveWater();
        require(cast.isProgressing() && source.getType() == Material.SPONGE && PlantRegrowth.extracted(cast, source),
                "missing sponge claim");
        var owners = List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class));
        require(owners.size() == 1, "sponge claim count");
        var placement = new org.bukkit.event.block.BlockPlaceEvent(source, source.getState(),
                source.getRelative(0, -1, 0), new ItemStack(Material.SPONGE), one, true, EquipmentSlot.HAND);
        placement.setCancelled(true);
        Bukkit.getPluginManager().callEvent(placement);
        require(PlantRegrowth.extracted(cast, source), "cancelled edit retired a draw");
        placement.setCancelled(false);
        Bukkit.getPluginManager().callEvent(placement);
        require(!placement.isCancelled() && !PlantRegrowth.extracted(cast, source), "identical replacement still claimed");
        cast.remove();
        owners.getFirst().remove();
        require(source.getType() == Material.SPONGE, "regrowth rewrote replacement");
        profile(one).removeCooldown("WaterManipulation");
    }

    private void finite() {
        WaterManipulation cast = prepareSource();
        require(WaterSourceVolume.isFinite(cast, source), "wet sponge not finite");
        boolean[] staged = {false};
        require(!WaterSourceVolume.draw(cast, source, 1, () -> {
            staged[0] = source.getType() == Material.SPONGE;
            return false;
        }) && staged[0] && source.getType() == Material.WET_SPONGE, "payment rollback");
        require(CoreAbility.getAbilities(one, PlantRegrowth.class).isEmpty(), "rollback leaked regrowth");
        cast.moveWater();
        require(cast.isProgressing() && source.getType() == Material.SPONGE, "finite source not drained");
        cast.remove();
        var regrowth = List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class));
        require(regrowth.size() == 1, "expected one regrowth owner");
        regrowth.getFirst().remove();
        require(source.getType() == Material.WET_SPONGE, "regrowth cleanup");
        profile(one).removeCooldown("WaterManipulation");
    }

    // Start the combo directly, then let its intake advance on real server ticks.
    private IceBullet pullBullet() {
        return pullBullet(true);
    }

    private IceBullet pullBullet(boolean mark) {
        face(one, mark ? source : null);
        BlockSource.update(one, ClickType.SHIFT_DOWN);
        IceBullet cast = new IceBullet(one);
        require(cast.isStarted() && !cast.isRemoved(), "IceBullet did not start");
        cast.progress();
        return cast;
    }

    private void bulletChecks() {
        once("IceBullet requires a full selection and can cancel the first draw", this::bulletIntake);
        stages.add(new Stage("IceBullet interrupted finite draw rolls back at arrival", 20, () -> {
            if (!bullet.isRemoved()) {
                require(interruptDraw, "interrupted draw continued after a slot change");
                pendingBullet();
                return false;
            }
            require(!interruptDraw && intakeGone(bullet) && CoreAbility.getAbilities(one, PlantRegrowth.class).isEmpty()
                    && bulletCells.stream().allMatch(b -> b.getType() == Material.WET_SPONGE)
                    && !profile(one).isOnCooldown("IceBullet") && Stamina.remaining(one) >= beforePull,
                    "interrupted extraction leaked a debit, cooldown or regrowth owner");
            startBullet(true);
            return true;
        }));
        stages.add(new Stage("IceBullet first payment after the full pull", 20, () -> {
            if (!paidBullet()) return false;
            endPaidBullet();
            require(DynamicSources.armed(one,"IceBullet") && !DynamicSources.armed(one,"IceBlast"),
                    "paid chamber did not retain its own source");
            profile(one).getAbilities().put(6, "WaterBubble");
            select(5);
            require(!DynamicSources.armed(one,"WaterBubble"), "combo lent its source to a recipe step");
            select(4);
            profile(one).getAbilities().remove(6);
            require(DynamicSources.armed(one,"IceBullet"), "lost chamber draw across recipe slots");
            startBullet(false);
            require(!source.equals(bullet.getOrigin().getBlock()), "repeat reused the old center despite a full patch");
            return true;
        }));
        stages.add(new Stage("IceBullet repeat gathers before paying", 20, this::paidBullet));
        stages.add(new Stage("IceBullet dry wave and single-payment formation", 32, this::bulletArrival));
    }

    private void bulletIntake() {
        List<Block> cells = bulletCells;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (x != 2 || z != 2) cells.add(source.getRelative(x, 0, z));
        }
        require(cells.size() == WaterSourceVolume.LARGE_DRAW_UNITS, "fixture needs a full finite budget");
        profile(one).getAbilities().put(5, "IceBlast");
        select(4);
        one.setSneaking(true);
        double before = Stamina.remaining(one);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.IceBullet.Activation");
        require(cost > 0, "stock IceBullet activation required");
        put(source, Material.WATER);
        require(pullBullet(false).isRemoved() && !DynamicSources.armed(one,"IceBullet")
                && before==Stamina.remaining(one), "IceBullet guessed the initial source");
        IceBullet reusable = pullBullet();
        require(!reusable.isRemoved() && !reusable.consumesSustainedStamina() && WaterIntake.head(reusable) != null,
                "full water prepaid or skipped travel");
        reusable.remove();
        require(intakeGone(reusable) && source.getType() == Material.WATER && !TempBlock.owns(source)
                && Stamina.remaining(one) == before && !profile(one).isOnCooldown("IceBullet"),
                "interrupted reusable pull was charged or left water");
        put(source, Material.WET_SPONGE);
        require(pullBullet().isRemoved() && source.getType() == Material.WET_SPONGE, "short draw accepted");

        for (Block block : cells) put(block, Material.WET_SPONGE);
        interruptDraw = true;
        startBullet(true);
    }

    private void startBullet(boolean mark) {
        beforePull = Stamina.remaining(one);
        bullet = pullBullet(mark);
        pendingBullet();
    }

    private void pendingBullet() {
        require(!bullet.isRemoved() && WaterIntake.head(bullet) != null && bullet.getAffectedBlocks().isEmpty()
                && !PlantRegrowth.drying(bullet) && bulletCells.stream().allMatch(b -> b.getType() == Material.WET_SPONGE),
                "IceBullet skipped travel, formed or extracted water early");
        unpaid(bullet, "IceBullet");
    }

    private boolean paidBullet() {
        if (!bullet.consumesSustainedStamina()) {
            pendingBullet();
            return false;
        }
        bulletBalance = beforePull - Stamina.activationCost(bullet);
        bulletArrivalPoint = bullet.getLocation().clone();
        require(!bullet.isRemoved() && intakeGone(bullet) && bullet.getAffectedBlocks().isEmpty()
                && PlantRegrowth.drying(bullet) && bulletCells.stream().allMatch(b ->
                        b.getType() == Material.SPONGE && PlantRegrowth.extracted(bullet, b))
                && Math.abs(bulletBalance - Stamina.remaining(one)) < 1e-6,
                "IceBullet arrival did not commit exactly one finite draw");
        return true;
    }

    private void endPaidBullet() {
        var shell = List.copyOf(bullet.getAffectedBlocks().keySet());
        IceBullet.slotChanged(one, -1);
        var owners = List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class));
        require(bullet.isRemoved() && owners.size() == bulletCells.size() && profile(one).isOnCooldown("IceBullet")
                && Math.abs(bulletBalance - Stamina.remaining(one)) < 1e-6
                && bulletCells.stream().allMatch(b -> b.getType() == Material.SPONGE)
                && shell.stream().allMatch(b -> b.getType().isAir()) && !WaterSourceVolume.hasRecovered(bullet),
                "paid interruption duplicated a portion, charged twice or leaked ice");
        for (PlantRegrowth owner : owners) owner.remove();
        require(bulletCells.stream().allMatch(b -> b.getType() == Material.WET_SPONGE), "finite draw did not regrow");
        profile(one).removeCooldown("IceBullet");
    }

    private boolean bulletArrival() {
        require(!bullet.isRemoved(), "dry source aborted its own gather");
        if (PlantRegrowth.drying(bullet)) {
            require(bullet.getAffectedBlocks().isEmpty() && bullet.getLocation().equals(bulletArrivalPoint),
                    "IceBullet advanced during drying");
            return false;
        }
        if (bullet.getAffectedBlocks().isEmpty()) return false;
        endPaidBullet();
        for (Block block : bulletCells) put(block, Material.STONE);
        one.setSneaking(false);
        select(0);
        profile(one).getAbilities().remove(5);
        require(!DynamicSources.armed(one,"IceBullet"), "combo draw leaked outside its recipe");
        face(one, null);
        return true;
    }

    private void healingChecks() {
        once("HealingWaters needs an initial mark and releases a free draw", this::healingIntake);
        stages.add(new Stage("HealingWaters waits for arrival and charge before draining", 42, this::healingArrival));
    }

    private void healingIntake() {
        var caster = profile(one);
        caster.getSubElements().add(Element.HEALING);
        caster.getAbilities().put(5, "HealingWaters");
        select(4);
        BlockSource.forget(one);
        ComboManager.forget(one);
        Block next = source.getRelative(1, 0, 0);
        put(source, Material.WATER);
        face(one, null);
        double initial = Stamina.remaining(one);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.HealingWaters.Activation");
        sneak(true);
        require(!CoreAbility.hasAbility(one, HealingWaters.class) && Stamina.remaining(one) == initial
                && !caster.isOnCooldown("HealingWaters"), "healing guessed a first supply");
        sneak(false);
        face(one, source);
        sneak(true);
        var reusable = CoreAbility.getAbility(one, HealingWaters.class);
        require(reusable != null && cost > 0 && initial >= cost, "missing HealingWaters intake");
        reusable.progress();
        require(WaterIntake.head(reusable) != null, "healing skipped the reusable draw");
        sneak(false);
        require(reusable.isRemoved() && intakeGone(reusable) && !caster.isOnCooldown("HealingWaters")
                && Stamina.remaining(one) == initial, "reusable source paid before charging");
        put(source, Material.WET_SPONGE);
        put(next, Material.WET_SPONGE);
        face(one, source);
        sneak(true);
        healing = CoreAbility.getAbility(one, HealingWaters.class);
        require(healing != null && !healing.charged && Stamina.remaining(one) == initial, "early finite debit");
        beforePull = initial;
    }

    private long healingDryTick = -1;

    @EventHandler(priority = EventPriority.MONITOR)
    public void observeHealingDraw(com.projectsevenhavens.event.AbilityProgressEvent event) {
        // The entire two-cell draw dries for just one tick. Read it before the ability clock advances.
        if (healing != null && event.getAbility() == healing && PlantRegrowth.drying(healing)
                && PlantRegrowth.extracted(healing, source) && PlantRegrowth.extracted(healing, source.getRelative(1, 0, 0))
                && !healing.charged && WaterIntake.head(healing) == null) healingDryTick = CoreAbility.getCurrentTick();
    }

    private boolean healingArrival() {
        var caster = profile(one);
        Block next = source.getRelative(1, 0, 0);
        require(!healing.isRemoved() && !healing.charged, "healing began or ended before the dry wave");
        if (!PlantRegrowth.extracted(healing, source)) {
            unpaid(healing, "HealingWaters");
            require(source.getType() == Material.WET_SPONGE && next.getType() == Material.WET_SPONGE
                    && !PlantRegrowth.extracted(healing, next), "healing partly drained a supply");
            return false;
        }
        double expected = beforePull - Stamina.activationCost(healing);
        require(intakeGone(healing) && healingDryTick == CoreAbility.getCurrentTick() - 1 && PlantRegrowth.extracted(healing, next)
                && Math.abs(expected - Stamina.remaining(one)) < 1e-6,
                "healing draw tick=" + healingDryTick + " now=" + CoreAbility.getCurrentTick()
                        + " expected stamina=" + expected + " actual=" + Stamina.remaining(one));
        sneak(false);
        require(healing.isRemoved() && caster.isOnCooldown("HealingWaters")
                && Math.abs(expected - Stamina.remaining(one)) < 1e-6, "paid channel cancelled without recovery");
        for (var owner : List.copyOf(CoreAbility.getAbilities(one, PlantRegrowth.class))) owner.remove();
        require(source.getType() == Material.WET_SPONGE && next.getType() == Material.WET_SPONGE,
                "finite channel did not restore both sources");
        put(next, Material.STONE);
        put(source, Material.WATER);
        caster.removeCooldown("HealingWaters");
        face(one, null);
        sneak(true);
        var repeat = CoreAbility.getAbility(one, HealingWaters.class);
        require(repeat != null && !repeat.isRemoved() && !repeat.charged, "missing paid healing follow-up");
        sneak(false);
        put(source, Material.STONE);
        select(0);
        caster.getAbilities().remove(5);
        caster.getSubElements().remove(Element.HEALING);
        BlockSource.forget(one);
        ComboManager.forget(one);
        face(one, null);
        return true;
    }

    private void spikeControl() {
        // Intercept before the first lift step. Recessed water is screened by the floor.
        Block ours = cell(7, 1, 7), theirs = cell(12, 1, 7), cover = cell(9, 2, 5);
        put(ours, Material.WATER);
        put(theirs, Material.WATER);
        for (Player p : List.of(one, two)) {
            profile(p).getAbilities().put(7, "IceSpike");
            p.getInventory().setHeldItemSlot(6);
            BlockSource.forget(p);
            ComboManager.forget(p);
            face(p, p == one ? ours : theirs);
            BlockSource.update(p, ClickType.SHIFT_DOWN);
        }
        IceSpikeBlast mine = new IceSpikeBlast(one), other = new IceSpikeBlast(two);
        require(mine.isPrepared() && other.isPrepared(), "two IceSpike selections");
        face(one, null);
        face(two, null);
        IceSpikeBlast.activate(one);
        IceSpikeBlast.activate(two);
        require(mine.isProgressing() && other.isProgressing() && other.getPlayer() == two, "two IceSpike flights");
        double balance = Stamina.remaining(one);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.IceSpike.Activation");
        face(one, ours, .5);
        IceSpikeBlast.activate(one);
        require(!mine.isSettingUp() && balance == Stamina.remaining(one) && other.getPlayer() == two,
                "own steer failed or paid, or off-axis acquisition occurred");
        face(one, theirs, .5);
        put(cover, Material.STONE);
        IceSpikeBlast.activate(one);
        require(other.getPlayer() == two && other.isSettingUp() && balance == Stamina.remaining(one),
                "intercepted through stone or charged for a blocked target");
        put(cover, Material.AIR);
        IceSpikeBlast.activate(one);
        require(mine.getPlayer() == one, "lost original flight on interception");
        require(other.getPlayer() == one && !other.isSettingUp(), "visible opposing flight did not transfer");
        double debit = balance - Stamina.remaining(one);
        require(cost > 0 && Math.abs(debit - cost) < 1e-6,
                "interception cost=" + cost + " debit=" + debit + " previous=" + balance);
        mine.remove();
        other.remove();
        for (Player p : List.of(one, two)) {
            profile(p).removeCooldown("IceSpikeBlast");
            profile(p).getAbilities().remove(7);
            p.getInventory().setHeldItemSlot(p == one ? 0 : 1);
            face(p, null);
            BlockSource.forget(p);
            ComboManager.forget(p);
        }
        put(ours, Material.AIR);
        put(theirs, Material.AIR);
    }

    private void blastAim() {
        Block supply = cell(12, 0, 7), left = cell(8, 2, 10), right = cell(14, 2, 9);
        put(supply, Material.ICE);
        put(left, Material.STONE);
        put(right, Material.STONE);
        var bp = profile(two);
        bp.getAbilities().put(7, "IceBlast");
        two.getInventory().setHeldItemSlot(6);
        BlockSource.forget(two);
        ComboManager.forget(two);
        face(two, supply);
        BlockSource.update(two, ClickType.SHIFT_DOWN);
        IceBlast cast = new IceBlast(two);
        require(cast.isStarted() && cast.isPrepared(), "ice selection");
        face(two, left, .5);
        punch(two);
        require(cast.isProgressing() && !bp.isOnCooldown("IceBlast") && aimsAt(cast, left), "offset launch missed block");
        double balance = Stamina.remaining(two);
        face(two, right, .5);
        IceBlast.activate(two);
        require(!cast.isRemoved() && aimsAt(cast, right) && balance == Stamina.remaining(two)
                && CoreAbility.getAbilities(two, IceBlast.class).size() == 1, "steering missed, charged or duplicated");
        // Exercise both impact particle payloads even when this test removes the shot mid-flight.
        cast.breakParticles(1);
        cast.remove();
        require(bp.isOnCooldown("IceBlast"), "paid IceBlast ended without cooldown");
        bp.removeCooldown("IceBlast");
        bp.getAbilities().remove(7);
        two.getInventory().setHeldItemSlot(1);
        put(supply, Material.STONE);
        put(left, Material.AIR);
        put(right, Material.AIR);
    }

    private static boolean aimsAt(IceBlast cast, Block block) {
        Vector origin = cast.getFirstDestination().toVector();
        Vector actual = cast.getDestination().toVector().subtract(origin).normalize();
        Vector expected = block.getLocation().add(.5, .5, .5).toVector().subtract(origin).normalize();
        return actual.dot(expected) > .99999;
    }

    private void surgeInputs() {
        Block supply = cell(12, 0, 7);
        once("SurgeWave launches directly from the selected pool", () -> {
            put(supply, Material.WATER);
            profile(two).getAbilities().put(7, "Surge");
            two.getInventory().setHeldItemSlot(6);
            BlockSource.forget(two);
            ComboManager.forget(two);
            face(two, supply);
            BlockSource.update(two, ClickType.SHIFT_DOWN);
            double balance = Stamina.remaining(two);
            SurgeWall.form(two);
            surge = SurgeWave.active(two);
            require(surge != null && !surge.isProgressing() && balance == Stamina.remaining(two),
                    "SurgeWave selection failed or paid early");
            face(two, null);
            punch(two);
            require(surge.isProgressing() && intakeGone(surge) && profile(two).isOnCooldown("SurgeWave")
                    && Math.abs(balance - Stamina.remaining(two) - 28) < 1e-6, "SurgeWave did not pay on punch");
        });
        stages.add(new Stage("SurgeWave lifts real water over the source", 6, () -> {
            Block lift = supply.getRelative(0, 1, 0);
            TempBlock layer = TempBlock.get(lift);
            require(!surge.isRemoved() && intakeGone(surge) && supply.getType() == Material.WATER
                    && !TempBlock.owns(supply), "outbound wave replaced its pool or began an inward pull");
            if (layer == null) return false;
            require(layer.getAbility().orElse(null) == surge && layer.isExposed() && lift.getType() == Material.WATER
                    && !WaterAbility.isBendableWaterTempBlock(layer), "invalid direct wave lift");
            surge.remove();
            require(lift.getType().isAir() && !TempBlock.owns(lift) && !TempBlock.hasRecoveryRecord(lift),
                    "wave lift leaked after removal");
            profile(two).removeCooldown("SurgeWave");
            return true;
        }));
        once("frozen Surge residue allows fresh selections", () -> {
            put(supply, Material.WATER);
            profile(two).getAbilities().put(7, "Surge");
            two.getInventory().setHeldItemSlot(6);
            BlockSource.forget(two);
            ComboManager.forget(two);
            face(two, supply);
            BlockSource.update(two, ClickType.SHIFT_DOWN);
            SurgeWall.form(two);
            SurgeWave residue = SurgeWave.active(two);
            require(residue != null, "initial wave missing");
            // Isolate dispatch in the frozen phase without an actual victim or a timed terrain edit.
            residue.setProgressing(true);
            residue.setActivateFreeze(true);
            double balance = Stamina.remaining(two);
            SurgeWall.form(two);
            SurgeWave fresh = SurgeWave.active(two);
            require(fresh != null && fresh != residue && !fresh.isProgressing() && !residue.isRemoved()
                    && !residue.isCollidable() && !residue.consumesSustainedStamina(), "residue intercepted new wave");
            fresh.remove();
            two.setSneaking(true);
            face(two, supply);
            punch(two);
            SurgeWall wall = CoreAbility.getAbility(two, SurgeWall.class);
            require(wall != null && !wall.isProgressing() && !residue.isRemoved()
                    && balance == Stamina.remaining(two), "residue blocked wall or selection spent stamina");
            residue.remove();
            face(two, null);
            beforePull = Stamina.remaining(two);
        });
        stages.add(new Stage("Surge wall starts on existing sneak hold", 30, () -> {
            SurgeWall wall = CoreAbility.getAbility(two, SurgeWall.class);
            require(wall != null && two.isSneaking(), "lost wall or existing hold");
            if (!wall.isProgressing()) {
                unpaid(wall, "SurgeWall");
                require(!wall.isForming() && !wall.isCollidable(), "wall protects before delivery");
                if (WaterIntake.head(wall) != null) sawWallPull = true;
                return false;
            }
            require(sawWallPull && intakeGone(wall) && wall.isForming() && wall.consumesSustainedStamina()
                    && supply.getType() == Material.WATER && Math.abs(beforePull - Stamina.remaining(two) - 28) < 1e-6,
                    "wall did not activate and pay once on arrival");
            wall.remove();
            two.setSneaking(false);
            profile(two).getAbilities().remove(7);
            two.getInventory().setHeldItemSlot(1);
            BlockSource.forget(two);
            ComboManager.forget(two);
            put(supply, Material.STONE);
            return true;
        }));
    }

    private void phaseCycle(boolean flow) {
        String label = "PhaseChange AllowFlow=" + flow + " ";
        Block target = cell(12, 0, 7);
        Material original = flow ? Material.PACKED_ICE : Material.ICE;
        once(label + "aim and hold sneak on natural ice", () -> {
            put(target, original);
            require(WaterSourceVolume.reusableIce(target), "fixture ice not natural");
            BlockSource.forget(two);
            ComboManager.forget(two);
            face(two, target);
            // Both lanes snapshot this option at construction. Restore the in-memory setting immediately.
            var config = ConfigManager.getConfig();
            String key = "Abilities.Water.PhaseChange.Melt.AllowFlow";
            Object previous = config.get(key);
            double before = Stamina.remaining(two);
            try {
                config.set(key, flow);
                sneak(two, true);
            } finally {
                config.set(key, previous);
            }
            PhaseChange cast = CoreAbility.getAbility(two, PhaseChange.class);
            require(cast != null && cast.getActiveTypes().contains(PhaseChange.PhaseChangeType.MELT)
                    && target.getType() == original && Stamina.remaining(two) == before,
                    "missing thaw pulse or spent before contact");
        });
        stages.add(new Stage(label + "melt and release before recovery", 16, () -> {
            if (target.getType() == original) return false;
            phaseThaw = TempBlock.get(target);
            PhaseChange cast = CoreAbility.getAbility(two, PhaseChange.class);
            require(cast != null && cast.consumesSustainedStamina() && target.getType() == Material.WATER
                    && phaseThaw != null && phaseThaw.isExposedThaw() && phaseThaw.allowsOutflow() == flow
                    && phaseThaw.getRevertTime() > System.currentTimeMillis(), "missing or incorrect thaw lease");
            cast.setDepth(2);
            require(cast.getBlocksToFreeze(target.getLocation(), 1).equals(List.of(target)),
                    "radius one missed aimed meltwater at depth two");
            sneak(two, false);
            require(!cast.getActiveTypes().contains(PhaseChange.PhaseChangeType.MELT)
                    && phaseThaw.isExposedThaw() && cast.isRemoved() == flow, "release lost thaw or retained wrong owner");
            return true;
        }));
        once(label + "punch the same water", () -> {
            face(two, target);
            punch(two);
            PhaseChange cast = CoreAbility.getAbility(two, PhaseChange.class);
            require(cast != null && cast.getLocation() != null && phaseThaw.isExposedThaw(),
                    "missing frost pulse or instant refreeze");
        });
        stages.add(new Stage(label + "refreeze over the live thaw", 16, () -> {
            if (target.getType() == Material.WATER) return false;
            PhaseChange cast = CoreAbility.getAbility(two, PhaseChange.class);
            TempBlock ice = TempBlock.get(target);
            require(cast != null && target.getType() == Material.ICE && ice != null && ice.isExposed()
                    && PhaseChange.getFrozenBlocksMap().get(ice) == two && WaterSourceVolume.isFinite(cast, target)
                    && TempBlock.getAll(target).equals(List.of(phaseThaw, ice)) && !phaseThaw.isExposedThaw()
                    && phaseThaw.getRevertTime() > System.currentTimeMillis(), "refreeze displaced thaw or made infinite ice");
            if (flow) {
                cast.melt(target);
                require(ice.isReverted() && TempBlock.get(target) == phaseThaw && phaseThaw.allowsOutflow()
                        && target.getType() == Material.WATER, "thaw failed to recover the original flowing layer");
                phaseThaw.revertBlock();
            } else {
                // Exercise the opposite expiry order without waiting the full terrain timeout.
                phaseThaw.setRevertTime(100L);
            }
            return true;
        }));
        stages.add(new Stage(label + "restore original terrain and clear ownership", 16, () -> {
            if (!phaseThaw.isReverted()) return false;
            PhaseChange cast = CoreAbility.getAbility(two, PhaseChange.class);
            if (!flow) {
                TempBlock ice = TempBlock.get(target);
                require(cast != null && ice != null && ice.isExposed() && cast.getFrozenBlocks().contains(ice)
                        && target.getType() == Material.ICE, "covered thaw expired through live freeze");
            }
            if (cast != null) cast.remove();
            require(target.getType() == original && !TempBlock.isTempBlock(target)
                    && !TempBlock.hasRecoveryRecord(target) && !PhaseChange.getFrozenBlocksAsBlock().contains(target),
                    "original terrain or recovery cleanup lost");
            phaseThaw = null;
            put(target, Material.STONE);
            profile(two).removeCooldown("PhaseChangeFreeze");
            profile(two).removeCooldown("PhaseChangeMelt");
            ComboManager.forget(two);
            BlockSource.forget(two);
            face(two, null);
            return true;
        }));
    }

    private void outsideControl(PhaseChange cast, Block b, boolean freeze) {
        Material original = b.getType();
        Location home = two.getLocation();
        double balance = Stamina.remaining(two);
        // A hook can move a caster in the same world after the range check on an already paid cast.
        double radius = cast.getFreezeControlRadius();
        try {
            cast.setFreezeControlRadius(6);
            teleportOnEdit = b;
            RegionProtection.invalidate(two);
            if (freeze) cast.freeze(b);
            else cast.melt(b);
            require(teleportOnEdit == null && two.getLocation().getBlockX() == 2, "region hook did not move the caster");
            require(b.getType() == original && !TempBlock.isTempBlock(b) && !TempBlock.hasRecoveryRecord(b)
                    && balance == Stamina.remaining(two), "PhaseChange edited " + original + " after a same-world teleport beyond control range");
        } finally {
            teleportOnEdit = null;
            cast.setFreezeControlRadius(radius);
            require(two.teleport(home), "return after region check");
            RegionProtection.invalidate(two);
        }
    }

    private void phase() {
        Block a = cell(12, 0, 7), b = cell(14, 0, 7);
        put(a, Material.WATER);
        face(two, a);
        double initial = Stamina.remaining(two);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.PhaseChange.Activation");
        // Isolate payment on two terrain edits in one tick. Routed input travels in phaseCycle.
        PhaseChange cast = new PhaseChange(two, PhaseChange.PhaseChangeType.CUSTOM);
        TempBlock trailWater = new TempBlock(b, Material.WATER.createBlockData());
        try {
            require(trailWater.isExposed() && !trailWater.isExposedThaw()
                    && !cast.getBlocksToFreeze(b.getLocation(), 1).contains(b), "ordinary temporary water selected");
            cast.freeze(b);
            require(trailWater.isExposed() && !cast.consumesSustainedStamina()
                    && initial == Stamina.remaining(two), "ordinary temporary water frozen or charged");
        } finally {
            trailWater.revertBlock();
        }
        cast.freezeArea(a.getLocation());
        double first = Stamina.remaining(two);
        require(cast.consumesSustainedStamina() && a.getType() == Material.ICE
                && cost > 0 && Math.abs(initial - first - cost) < 1e-6, "first edit and activation");
        // New water cannot have been included in the first freeze. Same tick excludes regeneration.
        put(b, Material.WATER);
        face(two, b);
        profile(two).removeCooldown("PhaseChangeFreeze");
        outsideControl(cast, b, true);
        cast.freezeArea(b.getLocation());
        require(CoreAbility.getAbility(two, PhaseChange.class) == cast && a.getType() == Material.ICE
                && b.getType() == Material.ICE && first == Stamina.remaining(two), "repeat edit charged twice");
        Block ice = cell(12, 0, 8);
        put(ice, Material.PACKED_ICE);
        outsideControl(cast, ice, false);
        cast.melt(ice);
        TempBlock thaw = TempBlock.get(ice);
        require(thaw != null && thaw.allowsOutflow() && WaterAbility.isSource(two,ice)
                && thaw.getRevertTime()-System.currentTimeMillis() > 119900, "natural thaw timing or supply");
        var blocked = new org.bukkit.event.block.BlockFromToEvent(ice, org.bukkit.block.BlockFace.NORTH);
        Bukkit.getPluginManager().callEvent(blocked);
        require(blocked.isCancelled(), "thawed water flowed into a reserved cell");
        cast.remove();
        require(a.getType() == Material.WATER && b.getType() == Material.WATER, "freeze cleanup");
        require(ice.getType()==Material.WATER && thaw.isExposed(), "released thaw reverted early");
        thaw.revertBlock();
        require(ice.getType()==Material.PACKED_ICE && !TempBlock.hasRecoveryRecord(ice), "natural thaw lost original ice");
        put(ice,Material.STONE);
        put(a, Material.STONE);
        put(b, Material.STONE);
    }

    private void selectWave() {
        ComboManager.forget(one);
        select(2);
        // The player has valid column support and an independent wave source.
        put(cell(7, 0, 4), Material.ICE);
        put(source, Material.WATER);
        face(one, source);
        punch(one);
        wave = CoreAbility.getAbility(one, WaterSpoutWave.class);
        require(wave != null && wave.getType() == WaterSpoutWave.AbilityType.CLICK
                && source.equals(wave.getSourceBlock()) && !CoreAbility.hasAbility(one, WaterSpout.class),
                "column displaced selected wave");
    }

    private void startWave() {
        selectWave();
        face(one, null);
        beforePull = Stamina.remaining(one);
        sneak(true);
    }

    private boolean foreignPunch() {
        require(!wave.isRemoved(), "wave lost during charge");
        if (!wave.isCharging()) {
            unpaid(wave, "WaterSpoutWave");
            return false;
        }
        require(intakeGone(wave) && wave.getAnimation() == WaterSpoutWave.AnimateState.CIRCLE
                && wave.consumesSustainedStamina() && Math.abs(beforePull - Stamina.remaining(one) - 20) < 1e-6,
                "ride charge did not start with one activation on delivery");
        select(1);
        require(WaterSpoutWave.preparingForeignPunch(one, "PhaseChange") == wave, "foreign owner lost");
        int before = swingCount;
        punch(one);
        require(before == swingCount && !CoreAbility.hasAbility(one, PhaseChange.class)
                && !CoreAbility.hasAbility(one, IceWave.class) && !wave.isRemoved(), "premature punch escaped");
        select(2);
        return true;
    }

    private void reserve() {
        sneak(false);
        require(wave.acceptsIceWave(one) && wave.getAnimation() == WaterSpoutWave.AnimateState.SHRINK,
                "accepted release did not reserve a paid shrinking ride");
        select(1);
        int before = swingCount;
        iceCooldowns.clear();
        punch(one);
        ice = CoreAbility.getAbility(one, IceWave.class);
        require(ice != null && !ice.isRemoved() && ice.ownsRide(wave) && wave.isIceWave()
                && wave.getAnimation() == WaterSpoutWave.AnimateState.SHRINK
                && iceCooldowns.size() == 1 && iceCooldowns.getFirst().duration() == ice.getCooldown()
                && before == swingCount && !CoreAbility.hasAbility(one, PhaseChange.class),
                "IceWave did not attach and start cooldown during shrink");
    }

    private boolean attach() {
        require(!ice.isRemoved() && !wave.isRemoved(), "lost reserved ride");
        if (!wave.isMoving() || !ice.ownsRide(wave)) return false;
        long cooldown = ice.getCooldown();
        // Sample before reading the clock so expiry is unambiguous for short configured cooldowns.
        boolean onCooldown = profile(one).isOnCooldown("IceWave");
        long elapsed = iceCooldowns.isEmpty() ? -1 : System.currentTimeMillis() - iceCooldowns.getFirst().time();
        boolean foreign = CoreAbility.hasAbility(two, IceWave.class);
        String details = "waveFlag=" + wave.isIceWave() + ", cooldown=" + cooldown + ", hasCooldown="
                + onCooldown + ", foreignIceWave=" + foreign
                + ", additionDurations=" + iceCooldowns.stream().map(IceCooldown::duration).toList() + ", elapsedMs=" + elapsed;
        getLogger().info("WATERCHECK ICEWAVE_TIMING " + details);
        boolean correctDebit = cooldown > 0 && iceCooldowns.size() == 1 && iceCooldowns.getFirst().duration() == cooldown
                && elapsed >= 0 && (elapsed >= cooldown || onCooldown);
        require(wave.isIceWave() && correctDebit && !foreign,
                "wrong owner or no IceWave debit: " + details);
        ice.remove();
        require(!wave.isIceWave(), "IceWave flag leaked");
        wave.remove();
        require(!CoreAbility.hasAbility(one, WaterSpoutWave.class), "wave did not release");
        face(one, null);
        ComboManager.forget(one);
        return true;
    }

    private void checkBase() {
        require(!MultiAbilityManager.hasMultiAbilityBound(one) && profile(one).getAbilities().equals(BINDINGS)
                && one.getInventory().getHeldItemSlot() == 3 && !CoreAbility.hasAbility(one, WaterArms.class),
                "loadout or selected slot not restored");
    }

    private void terrainArms() {
        for (boolean veto : List.of(true, false)) {
            String draw = veto ? "finite veto" : "reusable pool";
            once("WaterArms terrain selection, " + draw, () -> {
                select(3);
                checkBase();
                put(cell(7, 0, 4), Material.STONE);
                if (veto) for (Block b : bulletCells) put(b, Material.WET_SPONGE);
                else put(source, Material.WATER);
                BlockSource.forget(one);
                ComboManager.forget(one);
                face(one, source);
                vetoArms = veto;
                beforePull = Stamina.remaining(one);
                punch(one);
                arms = CoreAbility.getAbility(one, WaterArms.class);
                require(arms != null && !arms.isRemoved() && !MultiAbilityManager.hasMultiAbilityBound(one),
                        "WaterArms did not wait for the terrain draw");
                unpaid(arms, "WaterArms");
            });
            stages.add(new Stage("WaterArms travels without taking the hotbar, " + draw, 12, () -> {
                require(!arms.isRemoved() && !MultiAbilityManager.hasMultiAbilityBound(one)
                        && profile(one).getAbilities().equals(BINDINGS), "early overlay or interrupted intake");
                unpaid(arms, "WaterArms");
                return WaterIntake.head(arms) != null;
            }));
            stages.add(new Stage("WaterArms receives terrain water, " + draw, 20, () -> {
                if (!arms.isRemoved() && !arms.consumesSustainedStamina()) {
                    unpaid(arms, "WaterArms");
                    require(!MultiAbilityManager.hasMultiAbilityBound(one)
                            && !CoreAbility.hasAbility(one, PlantRegrowth.class), "early loadout or finite drain");
                    return false;
                }
                require(intakeGone(arms), "lingering WaterArms intake");
                if (veto) {
                    vetoArms = false;
                    require(arms.isRemoved() && vetoedBindings == 1 && !profile(one).isOnCooldown("WaterArms")
                            && Stamina.remaining(one) >= beforePull && !CoreAbility.hasAbility(one, PlantRegrowth.class)
                            && bulletCells.stream().allMatch(b -> b.getType() == Material.WET_SPONGE),
                            "vetoed terrain loadout charged or drained the patch");
                    for (Block b : bulletCells) put(b, Material.STONE);
                } else {
                    require(!arms.isRemoved() && MultiAbilityManager.hasMultiAbilityBound(one, "WaterArms")
                            && BINDINGS.equals(MultiAbilityManager.playerAbilities.get(one))
                            && source.getType() == Material.WATER && !TempBlock.owns(source)
                            && Math.abs(beforePull - Stamina.remaining(one) - 40) < 1e-6,
                            "WaterArms must pay once and bind when water arrives");
                    arms.remove();
                    profile(one).removeCooldown("WaterArms");
                }
                checkBase();
                BlockSource.forget(one);
                ComboManager.forget(one);
                return true;
            }));
        }
    }

    private void armStart() {
        checkBase();
        punch(one);
        arms = CoreAbility.getAbility(one, WaterArms.class);
        require(arms != null && !arms.isRemoved() && !arms.consumesSustainedStamina(), "WaterArms not gathering");
        bottles(true);
    }

    private boolean formed() {
        require(!arms.isRemoved(), "valid arms rejected");
        if (!arms.consumesSustainedStamina()) return false;
        require(MultiAbilityManager.hasMultiAbilityBound(one, "WaterArms")
                && BINDINGS.equals(MultiAbilityManager.playerAbilities.get(one))
                && one.getInventory().getHeldItemSlot() == 0, "missing or corrupt WaterArms overlay");
        uses = arms.getMaxUses();
        punches = arms.getMaxPunches();
        blasts = arms.getMaxIceBlasts();
        require(uses > 1 && punches > 1 && blasts > 0, "stock counters");
        bottles(false);
        return true;
    }

    private void armPunch() {
        require(world.getPVP() && two.getHealth() > 5, "healthy PvP target");
        select(1);
        punch(one);
        whip = CoreAbility.getAbility(one, WaterArmsWhip.class);
        require(whip != null && whip.getWaterArms() == arms && whip.getAbility() == WaterArmsWhip.Whip.PUNCH,
                "punch mode routing");
        require(arms.getMaxUses() == uses - 1 && arms.getMaxPunches() == punches
                && arms.getMaxIceBlasts() == blasts, "wrong launch debit");
        Location hand = whip.getArm() == WaterArms.Arm.LEFT ? arms.getLeftArmEnd() : arms.getRightArmEnd();
        // The idle hand is two blocks to the side. The active tip converges on the crosshair.
        Location side = hand.clone().add(one.getLocation().getDirection().multiply(2));
        armBystander = bloodTarget(side.getZ());
        positionBloodTarget(armBystander, side.getX(), side.getZ());
        armSideHealth = armBystander.getHealth();
        armTargetHealth = two.getHealth();
        Location target = one.getLocation().add(one.getLocation().getDirection().multiply(arms.getInitLength()+2));
        require(two.teleport(target), "position punch recipient");
    }

    private boolean armFinish() {
        require(!arms.isRemoved(), "loadout removed before child finished");
        require(armBystander.isValid() && armBystander.getHealth()==armSideHealth, "punch hit outside the visible arm");
        if (!whip.isRemoved()) return false;
        require(whip.isHasDamaged() && arms.getMaxUses() == uses - 1 && arms.getMaxPunches() == punches - 1
                && arms.getMaxIceBlasts() == blasts, "expected one confirmed punch debit");
        require(two.getHealth() < armTargetHealth, "punch missed the target at the extended tip");
        getLogger().info("WATERCHECK ARM beside=" + armBystander.getHealth() + " direct=" + two.getHealth() + "/" + armTargetHealth);
        armBystander.remove();
        bloodTargets.remove(armBystander);
        uses = arms.getMaxUses();
        face(two, null);
        return true;
    }

    private void armTips(Material expected) {
        for (var point : List.of(arms.getLeftArmEnd(), arms.getRightArmEnd())) {
            Block tip = point.getBlock();
            require(tip.getType() == expected && TempBlock.isTempBlock(tip),
                    "expected " + expected + " tip, got " + tip.getType());
            require(tip.getRelative(0, 0, -1).getType() == Material.WATER, "arm behind tip changed");
        }
    }

    private void armModes() {
        once("WaterArms idle frame and close grapple", () -> {
            require(cell(7, 2, 4).isEmpty() && cell(6, 2, 4).getType() == Material.WATER
                    && cell(8, 2, 4).getType() == Material.WATER, "shoulders or caster exclusion");
            put(cell(7, 2, 6), Material.STONE);
            select(2);
            punch(one);
            whip = CoreAbility.getAbility(one, WaterArmsWhip.class);
            uses--;
            require(whip != null && whip.getAbility() == WaterArmsWhip.Whip.GRAPPLE
                    && arms.getMaxUses() == uses, "grapple reservation");
        });
        stages.add(new Stage("WaterArms final pull before detach", 10, () -> {
            if (!whip.isRemoved() || arms.isLeftArmCooldown() || arms.isRightArmCooldown()) return false;
            require(whip.isGrappled() && pulls == 1, "close grapple did not pull exactly once");
            put(cell(7, 2, 6), Material.AIR);
            face(one, null);
            return true;
        }));
        once("WaterArms grapple a distant wall", () -> {
            put(cell(7, 2, 10), Material.STONE);
            pulls = 0;
            punch(one);
            whip = CoreAbility.getAbility(one, WaterArmsWhip.class);
            uses--;
            require(whip != null && arms.getMaxUses() == uses, "distant grapple launch");
        });
        stages.add(new Stage("WaterArms stalled grapple releases the hand", 20, () -> {
            // The loopback client accepts velocity but deliberately does not walk forward.
            if (!whip.isRemoved()) return false;
            require(whip.isGrappled(), "distant wall never latched");
            require(pulls <= 10, "grapple still pulling a stationary player after " + pulls + " pulls");
            if (arms.isLeftArmCooldown() || arms.isRightArmCooldown()) return false;
            require(pulls >= 3, "grapple released without giving the player time to move");
            getLogger().info("WATERCHECK GRAPPLE stalled pulls=" + pulls);
            put(cell(7, 2, 10), Material.AIR);
            face(one, cell(7, 0, 9), 1);
            pulls = 0;
            punch(one);
            whip = CoreAbility.getAbility(one, WaterArmsWhip.class);
            uses--;
            require(whip != null && arms.getMaxUses() == uses, "could not grapple again");
            return true;
        }));
        stages.add(new Stage("WaterArms follow the pull to a low landing", 22, () -> {
            if (!whip.isRemoved() || pulls == 0) return false;
            require(whip.isGrappled(), "missed floor anchor");
            if (arms.isLeftArmCooldown() || arms.isRightArmCooldown()) {
                require(pulls < 12, "grapple held player near the floor");
                // Advance a little each tick, then stop within reach of the surface.
                Location next = one.getLocation();
                next.setZ(Math.min(8.5, next.getZ() + .4));
                require(one.teleport(next), "follow floor grapple");
                return false;
            }
            require(one.getLocation().getZ() >= 8 && pulls >= 9, "released an advancing grapple too early");
            getLogger().info("WATERCHECK GRAPPLE landing pulls=" + pulls);
            face(one, null);
            return true;
        }));
        once("WaterArms cling", () -> {
            put(cell(7, 2, 9), Material.STONE);
            select(6);
            punch(one);
            uses--;
            require(arms.isLeftArmCooldown() != arms.isRightArmCooldown() && arms.getMaxUses() == uses,
                    "cling did not own exactly one hand");
        });
        once("WaterArms cling release input", () -> {
            require(arms.isLeftArmCooldown() != arms.isRightArmCooldown(), "cling lost a valid anchor");
            sneak(true);
        });
        stages.add(new Stage("WaterArms cling released", 4, () -> {
            if (arms.isLeftArmCooldown() || arms.isRightArmCooldown()) return false;
            sneak(false);
            put(cell(7, 2, 9), Material.AIR);
            return true;
        }));
        once("WaterArms grab", () -> {
            require(two.teleport(new Location(world, 7.5, floor + 1, 8.5)), "grab recipient");
            select(3);
            punch(one);
            whip = CoreAbility.getAbility(one, WaterArmsWhip.class);
            uses--;
            require(whip != null && whip.getAbility() == WaterArmsWhip.Whip.GRAB
                    && arms.getMaxUses() == uses, "grab routing or debit");
        });
        stages.add(new Stage("WaterArms focused throw", 12, () -> {
            if (!whip.isGrabbed()) return false;
            require(WaterArmsWhip.getGrabbedEntities().get(two) == whip, "wrong grab owner");
            sneak(true);
            punch(one);
            sneak(false);
            require(whip.isRemoved() && !WaterArmsWhip.getGrabbedEntities().containsKey(two)
                    && !arms.isRemoved() && arms.getMaxUses() == uses, "throw leaked or recalled loadout");
            face(two, null);
            return true;
        }));
        once("WaterArms select Freeze", () -> select(4));
        once("WaterArms Freeze tips and water shafts", () -> {
            armTips(Material.ICE);
            select(0);
        });
        once("WaterArms thaw when switching away", () -> {
            armTips(Material.WATER);
            select(4);
        });
        once("WaterArms Freeze debit", () -> {
            armTips(Material.ICE);
            punch(one);
            freeze = CoreAbility.getAbility(one, WaterArmsFreeze.class);
            require(freeze != null && freeze.getWaterArms() == arms && arms.getMaxUses() == uses
                    && arms.getMaxIceBlasts() == blasts - 1, "Freeze did not debit just one ice shot");
        });
        stages.add(new Stage("WaterArms moving ice", 4, () -> {
            require(!freeze.isRemoved(), "Freeze stopped on its own arm");
            if (freeze.getRunningTicks() < 1) return false;
            trail = freeze.getLocation().getBlock();
            require(trail.getType() == Material.ICE, "missing Freeze tip");
            return true;
        }));
        once("WaterArms old ice retired", () -> {
            require(!freeze.isRemoved() && trail.isEmpty(), "Freeze collided with or retained its previous frame");
            trail = freeze.getLocation().getBlock();
            freeze.remove();
            require(trail.isEmpty(), "cancelled Freeze leaked ice");
        });
        stages.add(new Stage("WaterArms hand recovery", 8, () -> freeze.getRunningTicks() >= 4));
        once("WaterArms select Spear", () -> {
            require(profile(one).getSubElements().remove(Element.ICE), "missing Ice grant");
            select(5);
        });
        once("WaterArms Spear without icebending stays water", () -> {
            try {
                require(!profile(one).canIcebend(), "test player retained icebending");
                armTips(Material.WATER);
            } finally {
                profile(one).getSubElements().add(Element.ICE);
            }
        });
        once("WaterArms first spear", () -> {
            armTips(Material.ICE);
            punch(one);
            spear = CoreAbility.getAbility(one, WaterArmsSpear.class);
            uses--;
            require(spear != null && spear.getWaterArms() == arms && arms.getMaxUses() == uses
                    && arms.getLeftArmConsumed() != arms.getRightArmConsumed(), "first spear did not spend one hand");
        });
        once("WaterArms second spear", () -> {
            require(!spear.isRemoved() && spear.getLocation().getBlock().getType() == Material.ICE, "ice spear frame");
            Block remaining = (arms.getLeftArmConsumed() ? arms.getRightArmEnd() : arms.getLeftArmEnd()).getBlock();
            require(remaining.getType() == Material.ICE, "second arm lost its ice tip");
            punch(one);
            uses--;
            require(arms.getLeftArmConsumed() && arms.getRightArmConsumed() && arms.getMaxUses() == uses
                    && CoreAbility.getAbilities(one, WaterArmsSpear.class).size() == 2, "independent second spear");
        });
        stages.add(new Stage("WaterArms detached spear cleanup", 4, this::armCleanup));
    }

    private boolean armCleanup() {
        if (MultiAbilityManager.hasMultiAbilityBound(one)) return false;
        var shots = List.copyOf(CoreAbility.getAbilities(one, WaterArmsSpear.class));
        require(shots.size() == 2 && !arms.isRemoved() && !arms.consumesSustainedStamina()
                && profile(one).getAbilities().equals(BINDINGS), "final spear lost or overlay still active");
        require(WaterArms.active(one) == null && profile(one).isOnCooldown("WaterArms"),
                "spent hands retained active overlay or delayed recovery");
        var recovery = profile(one).getCooldowns().get("WaterArms");
        var tips = shots.stream().map(s -> s.getLocation().getBlock()).toList();
        arms.remove();
        checkBase();
        require(shots.stream().allMatch(CoreAbility::isRemoved) && tips.stream().allMatch(Block::isEmpty)
                && cell(6, 2, 4).isEmpty() && cell(8, 2, 4).isEmpty(), "orphaned shot or arm frame");
        require(profile(one).isOnCooldown("WaterArms") && profile(one).getCooldowns().get("WaterArms") == recovery
                && !CoreAbility.hasAbility(one, WaterArmsWhip.class),
                "WaterArms cooldown or cleanup");
        bottles(false);
        return true;
    }
}
