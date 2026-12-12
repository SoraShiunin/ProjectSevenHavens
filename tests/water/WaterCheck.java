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
import com.projectsevenhavens.ability.CoreAbility;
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
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.WaterSpoutWave;
import com.projectsevenhavens.waterbending.blood.Bloodbending;
import com.projectsevenhavens.waterbending.combo.IceBullet;
import com.projectsevenhavens.waterbending.ice.FrostBreath;
import com.projectsevenhavens.waterbending.combo.IceWave;
import com.projectsevenhavens.waterbending.ice.PhaseChange;
import com.projectsevenhavens.waterbending.multiabilities.WaterArms;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsFreeze;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsSpear;
import com.projectsevenhavens.waterbending.multiabilities.WaterArmsWhip;
import com.projectsevenhavens.waterbending.plant.PlantRegrowth;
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
    private boolean interruptDraw;
    private IceBullet bullet;
    private double bulletBalance;
    private final List<Block> bulletCells = new ArrayList<>();
    private BukkitTask task;
    private Block source;
    private WaterManipulation shot;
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
            for (String key : List.of("WaterSpout", "WaterSpoutWave", "IceWave", "IceBullet", "PhaseChange",
                    "PhaseChangeFreeze", "WaterManipulation", "WaterArms", "WaterArms_LEFT", "WaterArms_RIGHT"))
                bp.removeCooldown(key);
            require(!p.hasPermission("bending.stamina.bypass") && bp.canIcebend(), "ice / stamina setup");
            face(p, null);
        }

        void restore() {
            if (permissions == null) return;
            for (var type : List.of(FrostBreath.class, Bloodbending.class, WaterArmsWhip.class, WaterArmsFreeze.class, WaterArmsSpear.class, WaterArms.class, IceWave.class, IceBullet.class,
                    WaterSpoutWave.class, WaterSpout.class, WaterManipulation.class, PhaseChange.class, PlantRegrowth.class)) {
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
            require(++total <= 360, "overall timeout");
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

    private void plan() {
        // Let join protection expire before the later PvP counter assertion.
        stages.add(new Stage("player warmup", 100, () -> two.getTicksLived() >= 80));
        once("source punches reserve only the selected cell", () -> {
            put(source, Material.ICE);
            face(one, source);
            require(!com.projectsevenhavens.util.BlockSource.selectsOnPunch(one, source),
                    "WaterManipulation uses sneak, leaving ordinary mining alone");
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
            punch(one);
            require(shot.isProgressing() && !shot.isPrepared() && !shot.isRemoved()
                    && profile(one).isOnCooldown("WaterManipulation"), "launch not committed");
        });
        stages.add(new Stage("terrain travel", 16, () -> {
            require(!shot.isRemoved() && source.getType() == Material.WATER, "lost cast or full source");
            if (source.equals(shot.getSourceBlock())) return false;
            shot.remove();
            require(!CoreAbility.hasAbility(one, WaterManipulation.class), "terrain cast leaked");
            profile(one).removeCooldown("WaterManipulation");
            return true;
        }));
        once("selection invalidation", this::sourceInvalidation);
        once("finite debit and rollback", this::finite);
        once("dry sponge replacement supersedes regrowth", this::replaceSponge);
        once("IceBullet finite pull, interruption and restoration", this::bulletIntake);
        stages.add(new Stage("IceBullet dry wave and single-payment formation", 32, this::bulletArrival));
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
        once("wave-first click", this::startWave);
        stages.add(new Stage("foreign punch reserved", 14, this::foreignPunch));
        once("IceWave reservation", this::reserve);
        stages.add(new Stage("IceWave attachment", 44, this::attach));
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
            require(vetoedBindings == 1 && !profile(one).isOnCooldown("WaterArms"), "veto not honored");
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
        once("FrostBreath active ticks and release", this::breathCost);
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

    private void bloodPunch(int acquired) {
        double before = Stamina.remaining(one);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.Bloodbending.AddTarget");
        require(cost > 0 && before >= cost, "stock target cost and sufficient stamina");
        int swings = swingCount;
        punch(one);
        require(swingCount == swings + 1, "Bloodbending punch did not reach swing routing");
        require(Math.abs(before - Stamina.remaining(one) - acquired * cost) < 1e-6,
                "expected " + acquired + " paid acquisitions");
    }

    private void requireGroup() {
        require(!blood.isRemoved() && blood.consumesSustainedStamina() && !Bloodbending.isBloodbent(two)
                && bloodTargets.stream().allMatch(cow -> Bloodbending.getBloodbender(cow) == profile(one))
                && !profile(one).isOnCooldown("Bloodbending"), "group ownership or premature recovery");
    }

    private void bloodControls() {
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
            bloodPunch(0);
            require(!Bloodbending.isBloodbent(two) && !Bloodbending.isBloodbent(first), "team member captured");
        });
        once("Bloodbending one paid target per tick", () -> {
            Cow first = bloodTargets.getFirst();
            bloodTeam.removeEntry(first.getUniqueId().toString());
            Cow second = bloodTarget(10.5);
            bloodPunch(1);
            bloodPunch(0);
            require(Bloodbending.getBloodbender(first) == profile(one) && !Bloodbending.isBloodbent(second)
                    && !Bloodbending.isBloodbent(two), "wrong target or duplicate acquisition");
        });
        once("Bloodbending add behind held target", () -> {
            bloodPunch(1);
            requireGroup();
            positionBloodTarget(bloodTargets.getFirst(), 4.5, 8.5);
            positionBloodTarget(bloodTargets.getLast(), 10.5, 8.5);
            face(two, null);
        });
        once("Bloodbending group guidance and empty punch", () -> {
            requireGroup();
            Vector left = Bloodbending.getBloodbendingVector(bloodTargets.getFirst());
            Vector right = Bloodbending.getBloodbendingVector(bloodTargets.getLast());
            require(left != null && right != null && left.getX() > 0 && right.getX() < 0
                    && left.getZ() > 0 && right.getZ() > 0, "group did not converge ahead of caster");
            bloodPunch(0);
            requireGroup();
        });
        once("Bloodbending add-only mode keeps held targets", () -> {
            positionBloodTarget(bloodTargets.getFirst(), 7.5, 8.5);
            String key = "Abilities.Water.Bloodbending.LaunchHeldTargets";
            var config = ConfigManager.getConfig();
            Object prior = config.get(key);
            try {
                config.set(key, false);
                bloodPunch(0);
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
            bloodPunch(0);
            require(blood.isRemoved() && !Bloodbending.isBloodbent(first) && !Bloodbending.isBloodbent(second)
                    && profile(one).isOnCooldown("Bloodbending") && first.getVelocity().getZ() > 0
                    && second.getVelocity().lengthSquared() == 0, "throw missed or affected a released teammate");
            sneak(false);
        });
    }

    private void wall(Material type) {
        for (int x = 6; x <= 8; x++) for (int y = 1; y <= 6; y++) put(cell(x, y, 13), type);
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

    private void breathCost() {
        var bp = profile(one);
        face(one, null);
        bp.getAbilities().put(6, "FrostBreath");
        select(5);
        ComboManager.forget(one);
        double start = Stamina.remaining(one);
        var settings = ConfigManager.staminaConfig.get();
        double activation = settings.getDouble("Abilities.FrostBreath.Activation");
        double tick = settings.getDouble("Abilities.FrostBreath.BreathTick");
        require(tick == .4 && activation == 16 && start >= activation + 2 * tick, "breath defaults or budget");
        sneak(true);
        var breath = CoreAbility.getAbility(one, FrostBreath.class);
        require(breath != null && !breath.isRemoved() && Math.abs(start - Stamina.remaining(one) - activation) < 1e-6,
                "FrostBreath activation charge");
        breath.progress();
        breath.progress();
        double balance = Stamina.remaining(one);
        require(!breath.isRemoved() && Math.abs(start - balance - activation - 2 * tick) < 1e-6,
                "FrostBreath held tick count");
        sneak(false);
        require(breath.isRemoved() && balance == Stamina.remaining(one) && bp.isOnCooldown("FrostBreath"),
                "release charged an extra tick or missed recovery");
        bp.removeCooldown("FrostBreath");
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

    // Invoke the existing session directly. Same-tick progress isolates activation from sustain and regeneration.
    private IceBullet pullBullet() {
        face(one, source);
        BlockSource.update(one, ClickType.SHIFT_DOWN);
        IceBullet cast = new IceBullet(one);
        require(cast.isStarted() && !cast.isRemoved(), "IceBullet did not start");
        cast.progress();
        return cast;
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
        IceBullet reusable = pullBullet();
        require(!reusable.isRemoved() && !reusable.consumesSustainedStamina(), "full water prepaid");
        reusable.remove();
        put(source, Material.WET_SPONGE);
        require(pullBullet().isRemoved() && source.getType() == Material.WET_SPONGE, "short draw accepted");

        for (Block block : cells) put(block, Material.WET_SPONGE);
        interruptDraw = true;
        IceBullet interrupted = pullBullet();
        require(!interruptDraw && interrupted.isRemoved() && CoreAbility.getAbilities(one, PlantRegrowth.class).isEmpty()
                && cells.stream().allMatch(b -> b.getType() == Material.WET_SPONGE)
                && !profile(one).isOnCooldown("IceBullet") && Stamina.remaining(one) == before,
                "interrupted extraction leaked a debit, cooldown or regrowth owner");

        startPaidBullet(cost);
        endPaidBullet();
        startPaidBullet(cost);
    }

    private void startPaidBullet(double cost) {
        bulletBalance = Stamina.remaining(one) - cost;
        bullet = pullBullet();
        require(!bullet.isRemoved() && bullet.consumesSustainedStamina() && bullet.getAffectedBlocks().isEmpty()
                && PlantRegrowth.drying(bullet) && bulletCells.stream().allMatch(b ->
                        b.getType() == Material.SPONGE && PlantRegrowth.extracted(bullet, b))
                && Math.abs(bulletBalance - Stamina.remaining(one)) < 1e-6,
                "finite draw must commit before gather");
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
            require(bullet.getAffectedBlocks().isEmpty() && bullet.getLocation().equals(bullet.getOrigin()),
                    "IceBullet advanced during drying");
            return false;
        }
        if (bullet.getAffectedBlocks().isEmpty()) return false;
        endPaidBullet();
        for (Block block : bulletCells) put(block, Material.STONE);
        one.setSneaking(false);
        select(0);
        profile(one).getAbilities().remove(5);
        face(one, null);
        return true;
    }

    private void phase() {
        Block a = cell(12, 0, 7), b = cell(14, 0, 7);
        put(a, Material.WATER);
        face(two, a);
        double initial = Stamina.remaining(two);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.PhaseChange.Activation");
        punch(two);
        PhaseChange cast = CoreAbility.getAbility(two, PhaseChange.class);
        double first = Stamina.remaining(two);
        require(cast != null && cast.consumesSustainedStamina() && a.getType() == Material.ICE
                && cost > 0 && Math.abs(initial - first - cost) < 1e-6, "first edit and activation");
        // New water cannot have been included in the first freeze. Same tick excludes regeneration.
        put(b, Material.WATER);
        face(two, b);
        profile(two).removeCooldown("PhaseChangeFreeze");
        cast.startNewType(PhaseChange.PhaseChangeType.FREEZE);
        require(CoreAbility.getAbility(two, PhaseChange.class) == cast && a.getType() == Material.ICE
                && b.getType() == Material.ICE && first == Stamina.remaining(two), "repeat edit charged twice");
        cast.remove();
        require(a.getType() == Material.WATER && b.getType() == Material.WATER, "freeze cleanup");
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
        sneak(true);
    }

    private boolean foreignPunch() {
        require(!wave.isRemoved(), "wave lost during charge");
        if (!wave.isCharging()) return false;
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
        require(ice != null && !ice.isRemoved() && !ice.ownsRide(wave) && !wave.isIceWave()
                && before == swingCount && !CoreAbility.hasAbility(one, PhaseChange.class),
                "IceWave not synchronously reserved");
    }

    private boolean attach() {
        require(!ice.isRemoved() && !wave.isRemoved(), "lost reserved ride");
        if (!wave.isMoving() || !ice.ownsRide(wave)) return false;
        long cooldown = ice.getCooldown();
        // The default cooldown lasts one tick. Sample before reading the clock so expiry is unambiguous.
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
        Location target = hand.clone().add(one.getLocation().getDirection().multiply(2));
        target.setY(floor + 1);
        require(two.teleport(target), "position punch recipient");
    }

    private boolean armFinish() {
        require(!arms.isRemoved(), "loadout removed before child finished");
        if (!whip.isRemoved()) return false;
        require(whip.isHasDamaged() && arms.getMaxUses() == uses - 1 && arms.getMaxPunches() == punches - 1
                && arms.getMaxIceBlasts() == blasts, "expected one confirmed punch debit");
        uses = arms.getMaxUses();
        face(two, null);
        return true;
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
        once("WaterArms Freeze debit", () -> {
            select(4);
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
        once("WaterArms first spear", () -> {
            select(5);
            punch(one);
            spear = CoreAbility.getAbility(one, WaterArmsSpear.class);
            uses--;
            require(spear != null && spear.getWaterArms() == arms && arms.getMaxUses() == uses
                    && arms.getLeftArmConsumed() != arms.getRightArmConsumed(), "first spear did not spend one hand");
        });
        once("WaterArms second spear", () -> {
            require(!spear.isRemoved() && spear.getLocation().getBlock().getType() == Material.ICE, "ice spear frame");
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
        var tips = shots.stream().map(s -> s.getLocation().getBlock()).toList();
        arms.remove();
        checkBase();
        require(shots.stream().allMatch(CoreAbility::isRemoved) && tips.stream().allMatch(Block::isEmpty)
                && cell(6, 2, 4).isEmpty() && cell(8, 2, 4).isEmpty(), "orphaned shot or arm frame");
        require(profile(one).isOnCooldown("WaterArms") && !CoreAbility.hasAbility(one, WaterArmsWhip.class),
                "WaterArms cooldown or cleanup");
        bottles(false);
        return true;
    }
}
