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
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Manager;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.passive.WallRun;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirBurst;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.airbending.AirSuction;
import com.projectsevenhavens.airbending.flight.FlightMultiAbility;
import com.projectsevenhavens.board.BendingBoardManager;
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
import com.projectsevenhavens.firebending.combo.JetBlast;
import com.projectsevenhavens.firebending.combo.JetBlaze;
import com.projectsevenhavens.util.Cooldown;
import com.projectsevenhavens.util.FlightHandler;
import com.projectsevenhavens.util.TempArmorStand;
import com.projectsevenhavens.util.TempPotionEffect;

/** Disposable server only. The client reports ground state. One temporary wall cell is restored on cleanup. */
public final class MobilityCheck extends JavaPlugin implements Listener {
    private static final Map<Integer,String> SLOTS = Map.of(1, "AirBlast", 2, "AirSuction", 3, "WarriorStance",
            4, "AcrobatStance", 5, "HighJump", 6, "FireJet", 7, "FireShots", 8, "Flight", 9, "AirSpout");
    private static final List<Class<? extends CoreAbility>> TYPES = List.of(AirBlast.class, AirSuction.class,
            AirSpout.class, AirBurst.class,
            WarriorStance.class, AcrobatStance.class, HighJump.class, FireJet.class, JetBlast.class, JetBlaze.class,
            FireShots.class, FlightMultiAbility.class, WallRun.class);
    private final List<Element> granted = new ArrayList<>();
    private final Map<String,Cooldown> previous = new HashMap<>();
    private final List<String> skips = new ArrayList<>();
    private Player player;
    private BendingPlayer bp;
    private PermissionAttachment permissions;
    private HashMap<Integer,String> saved;
    private Location home, floor;
    private BlockState beforeWall;
    private int originalSlot, jumps, vetoes;
    private float flySpeed;
    private boolean allowFlight, flying, moved, running, used, vetoJet, vetoStance, vetoFlight;
    private boolean addedSlowness;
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
        remember("AirBurst");
        remember("HighJump.Jump");
        remember("HighJump.AirJump");
        remember("JetBlast");
        remember("JetBlaze");
        remember("WallRun");
        permissions = player.addAttachment(this);
        for (String key : List.of("command.add", "command.remove", "command.bind", "command.board", "command.add.air",
                "command.add.chi", "command.add.fire", "command.add.flight", "air.flight", "ability.JetBlast", "ability.JetBlaze",
                "ability.Flight.Soar", "ability.Flight.Glide", "ability.Flight.Levitate", "ability.Flight.Ending",
                "ability.AirBurst")) {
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
            if (air && world.isChunkLoaded((x + 1) >> 4, z >> 4)
                    && world.getBlockAt(x + 1, y + 1, z).getType().isAir()) return at;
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
        airControls();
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

    private void airControls() {
        phase = "AirSuction on AirSpout";
        select(9);
        double before = stamina();
        swing();
        var spout = active(AirSpout.class);
        cost(before, "AirSpout", "Activation");
        select(2);
        bp.removeCooldown("AirSuction");
        before = stamina();
        swing();
        var pull = active(AirSuction.class);
        check(pull.isProgressing() && active(AirSpout.class) == spout, "direct pull interrupted hover");
        cost(before, "AirSuction", "Activation");
        pull.remove();
        spout.remove();

        phase = "AirBurst release slot";
        command("bind AirBurst 9");
        for (boolean returnToBurst : List.of(false, true)) {
            player.getInventory().setHeldItemSlot(8);
            check("AirBurst".equals(bp.getBoundAbilityName()), "AirBurst bind");
            before = stamina();
            var down = new PlayerToggleSneakEvent(player, true);
            Bukkit.getPluginManager().callEvent(down);
            check(!down.isCancelled(), "AirBurst preparation cancelled");
            var burst = active(AirBurst.class);
            burst.setCharged(true); // Exercise release routing without waiting through the charge.
            select(2);
            if (returnToBurst) player.getInventory().setHeldItemSlot(8);
            var up = new PlayerToggleSneakEvent(player, false);
            Bukkit.getPluginManager().callEvent(up);
            check(!up.isCancelled(), "AirBurst release cancelled");
            if (returnToBurst) {
                cost(before, "AirBurst", "Activation");
                check(active(AirBurst.class) == burst, "returning to AirBurst lost the wave");
                burst.remove();
            } else {
                unchanged(before, "off-slot AirBurst release");
                check(burst.isRemoved() && !bp.isOnCooldown("AirBurst"), "off-slot AirBurst launched");
            }
        }
        command("bind AirSpout 9");
        mark("AIR_CONTROLS_PASS");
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
        before = stamina();
        var blast = new JetBlast(player);
        check(active(JetBlast.class) == blast && active(FireJet.class) == jet && jet.hasCombo(blast),
                "JetBlast did not upgrade the existing carrier");
        cost(before, "JetBlast", "Activation");
        before = stamina();
        vetoJet = true;
        vetoes = 0;
        var refused = new JetBlaze(player);
        vetoJet = false;
        check(vetoes == 1 && refused.isRemoved() && active(FireJet.class) == jet
                && jet.hasCombo(blast) && !bp.isOnCooldown("JetBlaze"), "vetoed boost displaced JetBlast");
        unchanged(before, "vetoed JetBlaze");
        var blaze = new JetBlaze(player);
        check(blast.isRemoved() && active(FireJet.class) == jet && jet.hasCombo(blaze),
                "JetBlaze did not replace JetBlast on the same carrier");
        cost(before, "JetBlaze", "Activation");
        jet.remove();
        check(blaze.isRemoved(), "jet left an orphaned wake");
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
        Location firstHand = volley.getLocations().getFirst();
        before = stamina();
        sneak();
        unchanged(before, "FireShots hand swap");
        swing();
        cost(before, "FireShots", "AdditionalShot");
        check(volley.getLocations().size() == 2 && Math.abs(firstHand.distance(volley.getLocations().getLast()) - 1.1) < .001,
                "FireShots did not launch from opposite hands");
        FireShots.slotChanged(player, 4);
        check(!volley.isRemoved() && volley.getLocations().size() == 2 && bp.isOnCooldown("FireShots"),
                "dismissing unused ammo removed launched shots");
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
        BendingBoardManager.changeWorld(player);
        check(BendingBoardManager.getBoard(player).orElseThrow().isVisible(), "Flight fixture needs visible board");
        var original = Map.copyOf(bp.getAbilities());
        double before = stamina();
        vetoFlight = true;
        vetoes = 0;
        swing();
        vetoFlight = false;
        check(vetoes == 1 && CoreAbility.getAbility(player, FlightMultiAbility.class) == null
                && !bp.isOnCooldown("Flight") && restored(original), "Flight overlay veto and cleanup");
        check(boardLabel(8).contains("Flight") && boardLabel(1).contains("AirBlast"), "veto left Flight controls");
        unchanged(before, "vetoed flight");
        swing();
        var flight = active(FlightMultiAbility.class);
        check(MultiAbilityManager.hasMultiAbilityBound(player, "Flight")
                && FlightMultiAbility.getFlyingPlayers().contains(player.getUniqueId())
                && player.getInventory().getHeldItemSlot() == 0, "Flight opened from slot eight");
        cost(before, "Flight", "Activation");
        double afterOpening = stamina();
        int speed = flight.getSpeedLevel();
        swing();
        check(flight.getSpeedLevel() == speed % Math.clamp(ConfigManager.getConfig()
                .getInt("Abilities.Air.Flight.SpeedLevels", 3), 1, 5) + 1, "Soar speed input");
        unchanged(afterOpening, "Soar speed input");
        player.getInventory().setHeldItemSlot(2);
        // The player has selected Levitate, but Flight has not yet accepted the switch.
        checkFlightBoard(1);
        // Progress the real mode once before any automatic tick can bill sustained costs.
        flight.progress();
        check(FlightMultiAbility.isLevitating(player) && player.getAllowFlight() && player.isFlying(), "levitation mode");
        checkFlightBoard(3);
        player.getInventory().setHeldItemSlot(3);
        // The Flight parent in the setup attachment also grants Ending. Apply the
        // denial in a later attachment so recalculating the parent cannot undo it.
        String ending = "bending.ability.Flight.Ending";
        PermissionAttachment denial = player.addAttachment(this);
        try {
            denial.setPermission(ending, false);
            check(!player.hasPermission(ending) && player.hasPermission("bending.ability.Flight.Levitate"),
                    "fixture must deny Ending while retaining Levitate");
            swing();
            check(!flight.isRemoved() && FlightMultiAbility.isLevitating(player), "denied Ending punch closed Flight");
            flight.progress();
            check(active(FlightMultiAbility.class) == flight && FlightMultiAbility.isLevitating(player),
                    "denied Ending mode switch closed Flight");
        } finally {
            denial.remove();
        }
        check(player.hasPermission(ending), "fixture failed to restore Ending");
        swing();
        check(flight.isRemoved() && restored(original), "Ending failed to restore slot, binds or flight flags");
        check(boardLabel(8).contains("Flight") && boardLabel(1).contains("AirBlast"), "Ending left Flight controls");
        cost(before, "Flight", "Activation");
        mark("FLIGHT_PASS");
        phase = "WallRun climb";
        var wall = floor.clone().add(1, 1, 0).getBlock();
        check(wall.getType().isAir(), "expected clear wall cell");
        beforeWall = wall.getState();
        wall.setBlockData(Bukkit.createBlockData("minecraft:oak_log[axis=x]"), false);
        wallRun(true);
    }

    private void wallRun(boolean climb) {
        player.setSprinting(true);
        WallRun.punch(player);
        var run = active(WallRun.class);
        await(() -> run.getRunningTicks() >= 2 || run.isRemoved(), () -> {
            check(!run.isRemoved(), "WallRun ended before first push");
            var chips = player.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                    .filter(d -> d.getScoreboardTags().contains("psh_wallrun")).toList();
            var wall = beforeWall.getBlock();
            check(chips.size() == 3 && chips.stream().allMatch(d -> !d.isPersistent() && !d.hasGravity()
                    && d.getBlock().equals(wall.getBlockData()) && d.getTransformation().getScale().x() >= .22f
                    && d.getTransformation().getScale().x() <= .34f
                    && d.getLocation().getX() < wall.getX() - .2 && d.getLocation().getX() > wall.getX() - .4)
                    && chips.stream().filter(d -> d.getLocation().getBlockZ() == wall.getZ()
                        && d.getLocation().getBlockY() == wall.getY()).count() >= 2,
                    "expected matching wall chips on the exposed face");
            var eye = player.getEyeLocation();
            check(chips.stream().anyMatch(d -> {
                Vector to = d.getLocation().toVector().subtract(eye.toVector());
                return to.length() >= .65 && to.normalize().dot(eye.getDirection()) > .82;
            }), "no chip in the runner's forward view");
            if (climb) {
                WallRun.punch(player);
                check(run.isRemoved() && chips.stream().noneMatch(BlockDisplay::isValid), "chips survived cancellation");
                phase = "WallRun sideways";
                Location side = floor.clone().add(0, 1.25, 0);
                side.setPitch(0);
                move("WALL", side);
                await(() -> near(side) && !player.isOnGround(), () -> wallRun(false), 20, null);
            } else {
                var starts = chips.stream().map(BlockDisplay::getLocation).toList();
                await(run::isRemoved, () -> {
                    check(run.getRunningTicks() <= 4 && chips.stream().allMatch(BlockDisplay::isValid),
                            "kick must outlive the two-tick boost");
                    long released = CoreAbility.getCurrentTick();
                    await(() -> chips.stream().allMatch(d -> d.isValid()
                            && d.getLocation().getY() > starts.get(chips.indexOf(d)).getY() + .4
                            && d.getLocation().getX() < starts.get(chips.indexOf(d)).getX() - .08), () ->
                        await(() -> CoreAbility.getCurrentTick() - released >= 17, () -> {
                            check(chips.stream().allMatch(d -> d.isValid() && d.getTransformation().getScale().x() >= .22f),
                                    "WallRun chips vanished or shrank before the end of the arc");
                            await(() -> chips.stream().noneMatch(BlockDisplay::isValid), () -> {
                                long lifetime = CoreAbility.getCurrentTick() - released;
                                check(lifetime >= 22 && lifetime <= 25, "wall chip lifetime " + lifetime);
                                check(wall.getBlockData().equals(Bukkit.createBlockData("minecraft:oak_log[axis=x]")),
                                        "WallRun changed terrain");
                                mark("WALL_CHIPS_PASS");
                                flightModeChange();
                                temporaryEffects();
                            }, 9, null);
                        }, 18, null), 6, null);
                }, 8, null);
            }
        }, 8, null);
    }

    private void flightModeChange() {
        phase = "Flight grant across game modes";
        var handler = Manager.getManager(FlightHandler.class);
        String id = "MobilityCheck";
        check(handler.getInstance(player) == null && player.getGameMode() == GameMode.SURVIVAL,
                "expected idle survival flight state");
        try {
            player.setGameMode(GameMode.CREATIVE);
            check(player.getGameMode() == GameMode.CREATIVE && player.getAllowFlight(), "creative flight unavailable");
            player.setFlying(true);
            handler.createInstance(player, id);
            player.setGameMode(GameMode.SURVIVAL);
            check(player.getGameMode() == GameMode.SURVIVAL && handler.getInstance(player) != null,
                    "mode change did not retain the active grant");
            handler.removeInstance(player, id);
            check(handler.getInstance(player) == null && !player.getAllowFlight() && !player.isFlying(),
                    "ending a grant restored creative flight in survival");

            // Flight already granted independently in survival must still be restored.
            player.setAllowFlight(true);
            player.setFlying(true);
            handler.createInstance(player, id);
            player.setFlying(false);
            player.setAllowFlight(false);
            handler.removeInstance(player, id);
            check(player.getAllowFlight() && player.isFlying() && handler.getInstance(player) == null,
                    "ending a grant lost independent survival flight");
        } finally {
            handler.removeInstance(player, id);
            if (player.getGameMode() != GameMode.SURVIVAL) player.setGameMode(GameMode.SURVIVAL);
            player.setAllowFlight(allowFlight);
            player.setFlying(flying);
        }
        mark("FLIGHT_MODE_CHANGE_PASS");
    }

    private void temporaryEffects() {
        phase = "temporary stand cleanup";
        var trap = new TempArmorStand(floor.clone().add(0, 3, 0));
        try {
            check(trap.getArmorStand().isValid() && !trap.getArmorStand().isPersistent()
                    && TempArmorStand.getTempStands().contains(trap), "missing or persistent temporary stand");
        } finally {
            trap.getArmorStand().remove();
        }
        await(() -> !TempArmorStand.getTempStands().contains(trap), () -> {
            phase = "temporary slowness over infinite effect";
            var slow = PotionEffectType.SLOWNESS;
            check(!player.hasPotionEffect(slow), "fixture requires an unslowed player");
            addedSlowness = true;
            check(player.addPotionEffect(new PotionEffect(slow, PotionEffect.INFINITE_DURATION, 0)),
                    "infinite slowness rejected");
            new TempPotionEffect(player, new PotionEffect(slow, 5, 2), 0L);
            await(() -> {
                var effect = player.getPotionEffect(slow);
                return effect != null && effect.getAmplifier() == 2 && !effect.isInfinite();
            }, () -> await(() -> {
                var effect = player.getPotionEffect(slow);
                return effect != null && effect.isInfinite() && effect.getAmplifier() == 0;
            }, this::weakerSlowness, 8, null), 3, null);
        }, 3, null);
    }

    private void weakerSlowness() {
        phase = "weaker slowness outlasts stronger effect";
        var slow = PotionEffectType.SLOWNESS;
        player.removePotionEffect(slow);
        check(player.addPotionEffect(new PotionEffect(slow, 8, 2)), "initial slowness rejected");
        long start = CoreAbility.getCurrentTick();
        new TempPotionEffect(player, new PotionEffect(slow, 32, 0, true, false, false), 0L);
        await(() -> {
            var effect = player.getPotionEffect(slow);
            if (effect == null || effect.getAmplifier() != 0) return false;
            long elapsed = CoreAbility.getCurrentTick() - start;
            // The queue first observes the stronger effect on the next server tick.
            check(elapsed >= 8 && elapsed <= 9 && effect.getDuration() >= 24 && effect.getDuration() <= 25
                    && effect.isAmbient() && !effect.hasParticles() && !effect.hasIcon(),
                    "wrong slowness tail at tick " + elapsed + " duration " + effect.getDuration());
            return true;
        }, () -> {
            mark("TEMP_EFFECTS_PASS");
            finish();
        }, 10, null);
    }

    private String boardLabel(int slot) {
        return player.getScoreboard().getTeam("slot" + slot).getSuffix();
    }

    private void checkFlightBoard(int activeSlot) {
        BendingBoardManager.updateModeSlots(player);
        var names = List.of("Soar", "Glide", "Levitate", "Ending");
        for (int slot = 1; slot <= names.size(); slot++) {
            String label = boardLabel(slot);
            check(names.get(slot - 1).equals(org.bukkit.ChatColor.stripColor(label)), "Flight label " + slot + ": " + label);
            check(label.contains(org.bukkit.ChatColor.BOLD.toString()) == (slot == activeSlot)
                    && label.contains(org.bukkit.ChatColor.UNDERLINE.toString()) == (slot == activeSlot),
                    "Flight toggle followed selection instead of owned mode " + slot);
        }
        check(player.getScoreboard().getTeam("slot3").getPrefix().contains(">")
                && !player.getScoreboard().getTeam("slot1").getPrefix().contains(">"), "Flight selection marker");
        check(boardLabel(8).contains("Slot 8"), "saved Flight bind leaked into overlay");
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
        if (beforeWall != null) {
            beforeWall.update(true, false);
            beforeWall = null;
            if (player.isOnline()) player.setSprinting(false);
        }
        if (saved == null) return;
        try {
            if (!player.isOnline() || BendingPlayer.getBendingPlayer(player) != bp) return;
            if (addedSlowness) player.removePotionEffect(PotionEffectType.SLOWNESS);
            for (var type : TYPES) for (var active : List.copyOf(CoreAbility.getAbilities(player, type))) {
                if (!active.isRemoved()) active.remove();
            }
            if (MultiAbilityManager.hasMultiAbilityBound(player, "Flight")) MultiAbilityManager.unbindMultiAbility(player);
            for (var element : granted.reversed()) command("remove " + element.getName());
            bp.setAbilities(saved);
            for (String name : SLOTS.values()) bp.removeCooldown(name);
            bp.removeCooldown("AirBurst");
            bp.removeCooldown("HighJump.Jump");
            bp.removeCooldown("HighJump.AirJump");
            bp.removeCooldown("JetBlast");
            bp.removeCooldown("JetBlaze");
            bp.removeCooldown("WallRun");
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
