package checks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Axis;
import org.bukkit.Bukkit;
import org.bukkit.ExplosionResult;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Orientable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.CollisionInitializer;
import com.projectsevenhavens.ability.util.CollisionManager;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirSwipe;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.airbending.combo.AirSweep;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.AttributeModification;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityEndEvent;
import com.projectsevenhavens.event.AbilityProgressEvent;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.firebending.FireBreath;
import com.projectsevenhavens.firebending.FireBurst;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.firebending.FireShots;
import com.projectsevenhavens.firebending.combo.FireKick;
import com.projectsevenhavens.firebending.combo.FireSpin;
import com.projectsevenhavens.firebending.combo.FireWheel;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.region.RegionProtection;

/** Disposable flat world only. Bukkit input events simulate gestures on idle loopback clients.
 * The run spends real stamina and clears the fixture's ability cooldowns. */
public final class ProjectileCheck extends JavaPlugin implements Listener {
    private record Stage(String label, int limit, BooleanSupplier done) {}
    private final ArrayDeque<Stage> stages = new ArrayDeque<>();
    private final List<Session> sessions = new ArrayList<>();
    private final Map<Block, BlockData> floor = new HashMap<>();
    private static final List<Class<? extends CoreAbility>> TYPES =
            List.of(AirSwipe.class, AirShield.class, Suffocate.class, FireBlast.class, AirBlast.class,
                    Lightning.class, FireKick.class, FireSpin.class, FireBreath.class, FireShots.class,
                    FireBurst.class, FireShield.class, FireWheel.class, FireBlastCharged.class, AirSweep.class);
    private Player one, two;
    private World world;
    private BukkitTask task;
    private int y, elapsed, denials, vetoes, hits;
    private boolean started, registered, protect, vetoStart, vetoDamage;
    private boolean probingContact;
    private int selfEvents, redirected;
    private String current = "setup";
    private AirSwipe swipe;
    private Suffocate channel;
    private int channelProgress, channelHits, channelEnds;
    private long paidAt, arrivedAt;
    private double channelBudget;
    private List<BukkitRunnable> spirals = List.of();
    private AirShield shield;
    private FireShield comboDisc;
    private FireBlast shot;
    private FireWheel wheel;
    private AirSweep sweep;
    private List<BukkitRunnable> sweepTasks = List.of();
    private Location hand;
    private int sweepHits, swipeHits;
    private boolean sawFirstStep, sawEnd;
    private Cow bystander;
    private BlockDisplay nativeFragment;
    private FireBlastCharged nativeOwner;
    private double bystanderHealth;
    private int bystanderHits;
    private Lightning charge;
    private double baseDamage, targetHealth;
    private CoreAbility left, right, survivor;
    private int clashes;
    private enum Decision { CANCEL, FIRST_ONLY, DEFAULT }
    private Decision decision;

    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (started || sender != Bukkit.getConsoleSender() || !cmd.getName().equalsIgnoreCase("projectilecheck")
                || args.length != 1 || !args[0].equalsIgnoreCase("start")) return false;
        started = true;
        try {
            one = Bukkit.getPlayerExact("AuditOne");
            two = Bukkit.getPlayerExact("AuditTwo");
            require(one != null && two != null, "missing AuditOne or AuditTwo");
            world = one.getWorld();
            require(world.getEnvironment() == World.Environment.NORMAL && world.getPVP() && Stamina.enabled(),
                    "stock overworld PvP and stamina required");
            checkPlayers();
            y = world.getMaxHeight() - 70;
            world.getChunkAt(0, 0);
            for (int x = 1; x <= 15; x++) for (int z = 1; z <= 15; z++) {
                for (int h = 0; h <= 5; h++) require(world.getBlockAt(x, y+h, z).getType().isAir(), "arena occupied");
                Block b = world.getBlockAt(x, y, z);
                floor.put(b, b.getBlockData());
            }
            for (Player p : List.of(one, two)) sessions.add(new Session(p));
            floor.keySet().forEach(b -> b.setType(Material.STONE, false));
            for (Session s : sessions) s.prepare();
            RegionProtection.registerRegionProtection(this, (player, at, ability) -> {
                if (!protect || player != one || at.getWorld() != world || at.getBlockZ() != 7) return false;
                denials++;
                return true;
            });
            registered = true;
            plan();
            task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 3L, 1L);
            getLogger().info("PROJECTILE_CHECK START");
        } catch (Throwable problem) { finish(problem); }
        return true;
    }

    private void checkPlayers() {
        require(Bukkit.getOnlinePlayers().size() == 2, "isolated pair required");
        for (Player p : List.of(one, two)) {
            var address = p.getAddress();
            require(address != null && address.getAddress() != null && address.getAddress().isLoopbackAddress()
                    && p.isOp() && p.isOnline() && !p.isDead() && p.getWorld() == world
                    && p == Bukkit.getPlayer(p.getUniqueId()) && p.getGameMode() == GameMode.SURVIVAL,
                    "expected live local survival operator " + p.getName());
        }
    }

    private final class Session {
        final Player p;
        final BendingPlayer bp;
        final Map<Integer,String> binds;
        final List<Element> elements;
        final List<Element.SubElement> subs;
        final Location location;
        final double health;
        final int slot;
        PermissionAttachment attachment;

        Session(Player p) {
            this.p = p;
            bp = profile(p);
            require(bp != null && bp.getPlayer() == p && !MultiAbilityManager.hasMultiAbilityBound(p)
                    && !p.isSneaking() && !p.isInsideVehicle()
                    && java.util.Arrays.stream(p.getInventory().getContents()).allMatch(i -> i == null || i.getType().isAir())
                    && p.getHealth() >= 15 && p.getAbsorptionAmount() == 0 && p.getFireTicks() <= 0,
                    "idle healthy profile with empty inventory required for " + p.getName());
            for (var type : TYPES) require(!CoreAbility.hasAbility(p, type), "active " + type.getSimpleName());
            binds = new HashMap<>(bp.getAbilities());
            elements = List.copyOf(bp.getElements());
            subs = List.copyOf(bp.getSubElements());
            slot = p.getInventory().getHeldItemSlot();
            location = p.getLocation();
            health = p.getHealth();
        }

        void prepare() {
            attachment = p.addAttachment(ProjectileCheck.this);
            attachment.setPermission("bending.stamina.bypass", false);
            require(!p.hasPermission("bending.stamina.bypass"), "stamina bypass");
            bp.getElements().clear();
            bp.getElements().add(Element.AIR);
            if (p == one) bp.getElements().add(Element.FIRE);
            bp.getSubElements().clear();
            bp.getAbilities().clear();
            bp.getAbilities().put(1, p == one ? "AirSwipe" : "AirShield");
            if (p == one) {
                attachment.setPermission("bending.ability.Suffocate", true);
                bp.getAbilities().put(2, "FireBlast");
                bp.getSubElements().add(Element.LIGHTNING);
                bp.getAbilities().put(3, "Lightning");
                bp.getAbilities().put(5, "FireShield");
            }
            p.getInventory().setHeldItemSlot(0);
            resetInputs();
            p.setHealth(20);
            place(p);
        }

        void resetInputs() {
            ComboManager.forget(p);
            for (var type : TYPES) bp.removeCooldown(type.getSimpleName());
        }

        void restore() {
            if (attachment == null) return;
            for (var type : TYPES) for (var cast : List.copyOf(CoreAbility.getAbilities(p, type)))
                if (!cast.isRemoved()) cast.remove();
            resetInputs();
            bp.getAbilities().clear();
            bp.getAbilities().putAll(binds);
            bp.getElements().clear();
            bp.getElements().addAll(elements);
            bp.getSubElements().clear();
            bp.getSubElements().addAll(subs);
            p.removeAttachment(attachment);
            if (!p.isOnline() || p.isDead()) return;
            p.setSneaking(false);
            p.setFireTicks(0);
            p.setHealth(health);
            p.getInventory().setHeldItemSlot(slot);
            p.setVelocity(new Vector());
            p.setFallDistance(0);
            require(p.teleport(location), "restore position");
        }
    }

    private void place(Player p) {
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        require(p.teleport(new Location(world, 8.5, y+1, p == one ? 2.5 : 12.5, p == one ? 0f : 180f, 0f)),
                "place " + p.getName());
    }

    private static BendingPlayer profile(Player p) { return BendingPlayer.getBendingPlayer(p); }
    private static void require(boolean ok, String detail) {
        if (!ok) throw new IllegalStateException(detail);
    }
    private void once(String name, Runnable operation) {
        stages.add(new Stage(name, 1, () -> { operation.run(); return true; }));
    }
    private void tick() {
        try {
            Stage stage = stages.getFirst();
            current = stage.label();
            checkPlayers();
            for (Session s : sessions) require(profile(s.p) == s.bp, "changed profile");
            if (!stage.done().getAsBoolean()) {
                require(++elapsed < stage.limit(), "timeout " + elapsed + " ticks");
                return;
            }
            getLogger().info("PROJECTILE_CHECK OK " + current);
            stages.removeFirst();
            elapsed = 0;
            if (stages.isEmpty()) finish(null);
        } catch (Throwable problem) { finish(problem); }
    }

    private void finish(Throwable failure) {
        if (task != null) { task.cancel(); task = null; }
        protect = vetoStart = vetoDamage = false;
        List<Runnable> cleanup = new ArrayList<>();
        if (bystander != null) cleanup.add(bystander::remove);
        if (registered) cleanup.add(() -> {
            RegionProtection.unloadPlugin(this);
            RegionProtection.invalidate(one);
            RegionProtection.invalidate(two);
        });
        for (Session s : sessions) cleanup.add(s::restore);
        cleanup.add(() -> floor.forEach((b, data) -> b.setBlockData(data, false)));
        for (Runnable action : cleanup) {
            try { action.run(); }
            catch (Throwable problem) {
                if (failure == null) { current = "restore"; failure = problem; }
                else failure.addSuppressed(problem);
            }
        }
        if (failure == null) getLogger().info("PROJECTILE_CHECK PASS");
        else getLogger().log(Level.SEVERE, "PROJECTILE_CHECK FAILED " + current, failure);
    }

    @Override public void onDisable() {
        if (task != null) finish(new IllegalStateException("disabled during run"));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void start(AbilityStartEvent e) {
        if (vetoStart && e.getAbility() instanceof FireBlast blast && blast.getPlayer() == one) {
            vetoes++;
            e.setCancelled(true);
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(AbilityDamageEntityEvent e) {
        if (channel != null && e.getAbility() == channel && e.getEntity() == two) channelHits++;
        if (probingContact && e.getAbility() == swipe && e.getEntity() == one) selfEvents++;
        if (sweep != null && e.getAbility() == sweep && e.getEntity() == two) sweepHits++;
        if (swipe != null && e.getAbility() == swipe && e.getEntity() == two) swipeHits++;
        if (bystander != null && e.getEntity() == bystander && e.getAbility() == shot) bystanderHits++;
        if (task != null && e.getEntity() == two && e.getAbility() == shot && shot != null) {
            hits++;
            if (vetoDamage) e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void channelProgress(AbilityProgressEvent e) {
        if (channel != null && e.getAbility() == channel && channel.isStarted()) channelProgress++;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void channelEnd(AbilityEndEvent e) {
        if (channel != null && e.getAbility() == channel) channelEnds++;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void clash(AbilityCollisionEvent event) {
        if (task == null || decision == null) return;
        Collision hit = event.getCollision();
        CoreAbility a = hit.getAbilityFirst(), b = hit.getAbilitySecond();
        if (!(a == left && b == right || a == right && b == left)) return;
        clashes++;
        if (decision == Decision.CANCEL) event.setCancelled(true);
        else if (decision == Decision.FIRST_ONLY) {
            survivor = b;
            event.setCollision(new Collision(a, b, true, false, hit.getLocationFirst(), hit.getLocationSecond()));
        }
    }

    private void checkOverrides() {
        // This manager never starts a task or changes the live registry.
        CollisionManager isolated = new CollisionManager();
        CoreAbility air = CoreAbility.getAbility(AirBlast.class), fire = CoreAbility.getAbility(FireBlast.class);
        require(air != null && fire != null, "missing clash families");
        Collision early = new Collision(fire, air, false, true);
        isolated.addCollision(early);
        new CollisionInitializer(isolated).initializeDefaultCollisions();
        require(pairRules(isolated, air, fire).equals(List.of(early)), "core defaults replaced addon override");
        Collision late = new Collision(air, fire, false, false);
        isolated.addCollision(late);
        require(pairRules(isolated, air, fire).equals(List.of(late)), "opposite-order override duplicated");
    }

    private static List<Collision> pairRules(CollisionManager manager, CoreAbility a, CoreAbility b) {
        return manager.getCollisions().stream().filter(rule ->
                rule.getAbilityFirst() == a && rule.getAbilitySecond() == b
                || rule.getAbilityFirst() == b && rule.getAbilitySecond() == a).toList();
    }

    private void startClash(boolean mixed) {
        // Spawn real projectiles side by side away from the clients. Matching speeds keep
        // them in contact through a cancelled tick regardless of scheduler registration order.
        Location point = new Location(world, 4.5, y + 4, 4.5);
        Vector direction = new Vector(0, 0, 1);
        if (mixed) {
            FireBlast child = new FireBlast(point, direction, one, 0, new ArrayList<>());
            child.setSpeed(5);
            left = child;
        } else {
            AirBlast gust = new AirBlast(one, point, direction, 0, null);
            gust.setSpeed(5);
            left = gust;
        }
        AirBlast gust = new AirBlast(two, point, direction, 0, null);
        gust.setSpeed(5);
        right = gust;
        require(left.isStarted() && !left.isRemoved() && right.isStarted() && !right.isRemoved(), "clash setup rejected");
        decision = mixed ? Decision.DEFAULT : Decision.CANCEL;
        clashes = 0;
    }
    private void punch() {
        Bukkit.getPluginManager().callEvent(new PlayerInteractEvent(one, Action.LEFT_CLICK_AIR, null, null,
                BlockFace.SELF, EquipmentSlot.HAND));
    }
    private void sneak(Player p, boolean down) {
        require(p.isSneaking() != down, "unexpected sneak state");
        var e = new PlayerToggleSneakEvent(p, down);
        Bukkit.getPluginManager().callEvent(e);
        require(!e.isCancelled(), "sneak cancelled");
        p.setSneaking(down);
    }
    private void paid(Player p, String name, double before) {
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities." + name + ".Activation");
        double spent = before - Stamina.remaining(p);
        require(cost > 0 && Math.abs(spent - cost) < 1e-6, name + " spent " + spent + " expected " + cost);
    }
    private void barrier(boolean enabled) {
        protect = enabled;
        denials = 0;
        RegionProtection.invalidate(one);
    }

    private List<BlockDisplay> debris() {
        return world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && d.getScoreboardTags().contains("psh.debris")).toList();
    }

    private void fragment(BlockDisplay part, boolean chip) {
        var scale = part.getTransformation().getScale();
        var light = part.getBrightness();
        require(chip ? light != null && light.getBlockLight() == 13 && light.getSkyLight() == 15 : light == null,
                "expected the original chip light or ambient terrain shading, got " + light);
        float min = chip ? .069f : .719f, max = chip ? .161f : .941f;
        require(!part.isPersistent() && !part.hasGravity()
                && scale.x >= min && scale.x <= max && Math.abs(scale.x - scale.y) < .001
                && Math.abs(scale.x - scale.z) < .001, "unexpected debris size or ownership " + scale);
    }

    private void explosionEvent(FireBlastCharged owner, Location center, List<Block> cells, boolean cancelled) {
        // An unspawned source exercises the normal listener without detonating anything in the fixture.
        var body = world.createEntity(center, TNTPrimed.class);
        var event = new EntityExplodeEvent(body, center, new ArrayList<>(cells), 0, ExplosionResult.DESTROY);
        event.setCancelled(cancelled);
        var owners = FireBlastCharged.getExplosions();
        if (owner != null) require(owners.putIfAbsent(body, owner) == null, "unexpected explosion owner");
        try {
            Bukkit.getPluginManager().callEvent(event);
            require(event.isCancelled() == cancelled && event.blockList().equals(cells), "event or block list changed");
        } finally {
            if (owner != null) owners.remove(body, owner);
        }
    }

    private void nativeBlastDebris() {
        Block cleared = world.getBlockAt(4, y, 4), retained = world.getBlockAt(5, y, 4);
        Location origin = cleared.getLocation().add(.5, .5, .5);
        Location center = cleared.getLocation().add(.5, 1.5, .5);
        var original = (Orientable) Material.STRIPPED_BIRCH_LOG.createBlockData();
        original.setAxis(Axis.X);
        stages.add(new Stage("charged splash chips expire", 16, () -> debris().isEmpty()));
        once("cancelled and unrelated explosions then one owned event", () -> {
            require(cleared.getType() == Material.STONE && retained.getType() == Material.STONE, "fixture floor");
            cleared.setBlockData(original, false);
            var blast = new FireBlastCharged(one);
            require(blast.isStarted() && !blast.isRemoved(), "missing charge for native event");
            blast.setLocation(center);
            blast.setCanDamageBlocks(true);
            blast.remove(); // The real cast ends before its native explosion event arrives.
            nativeOwner = blast;
            var cells = List.of(cleared, retained);
            explosionEvent(null, center, cells, false);
            explosionEvent(blast, center, cells, true);
            explosionEvent(blast, center, cells, false);
            require(debris().isEmpty() && cleared.getBlockData().equals(original)
                    && retained.getType() == Material.STONE, "listener emitted or edited before terrain resolution");
            cleared.setType(Material.AIR, false); // Only this event-listed block was actually removed.
        });
        stages.add(new Stage("only the emptied cell supplies its original oriented chunk", 3, () -> {
            var parts = debris();
            if (parts.isEmpty()) return false;
            require(parts.size() == 1, "duplicate, unrelated or unchanged debris " + parts.size());
            var part = parts.getFirst();
            fragment(part, false);
            require(part.getBlock().equals(original) && part.getLocation().distanceSquared(origin) < .001,
                    "wrong native debris material, axis or source");
            nativeFragment = part;
            return true;
        }));
        stages.add(new Stage("oriented chunk rises out of the crater and flies sideways", 6, () -> {
            require(nativeFragment.isValid() && nativeFragment.getBlock().equals(original), "lost the original chunk");
            if (elapsed < 5) return false;
            require(nativeFragment.getTrackedBy().containsAll(List.of(one, two)), "debris outside client tracking");
            Location at = nativeFragment.getLocation();
            Vector delta = at.toVector().subtract(origin.toVector());
            require(delta.getY() >= 1.4 && Math.hypot(delta.getX(), delta.getZ()) >= 1,
                    "insufficient native chunk displacement after six ticks " + delta);
            getLogger().info("PROJECTILE_CHECK DEBRIS id=" + nativeFragment.getEntityId()
                    + " origin=" + origin.toVector() + " tick6=" + at.toVector());
            return true;
        }));
        stages.add(new Stage("native chunk expires without placing terrain", 17, () -> {
            if (!debris().isEmpty()) return false;
            require(!nativeFragment.isValid() && floor.keySet().stream()
                    .allMatch(b -> b.equals(cleared) || b.getType() == Material.STONE), "fragment or floor damage remained");
            require(cleared.getType().isAir() && retained.getType() == Material.STONE, "debris changed the floor");
            cleared.setType(Material.STONE, false);
            return true;
        }));
    }

    private void craterDebris() {
        Location center = new Location(world, 8.5, y + 1.5, 8.5);
        List<Block> rim = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) rim.add(world.getBlockAt(8 + dx, y, 8 + dz));
        }
        Map<BlockDisplay, Location> starts = new HashMap<>();
        Map<BlockDisplay, Double> heights = new HashMap<>();
        once("sample an entire impact rim", () -> {
            require(debris().isEmpty() && rim.stream().allMatch(b -> b.getType() == Material.STONE), "unclear rim");
            explosionEvent(nativeOwner, center, rim, false);
            rim.forEach(b -> b.setType(Material.AIR, false));
        });
        stages.add(new Stage("each removed block yields one ambient-lit chunk", 3, () -> {
            var parts = debris();
            if (parts.isEmpty()) return false;
            List<Block> unmatched = new ArrayList<>(rim);
            for (var part : parts) {
                fragment(part, false);
                require(part.getBlock().getMaterial() == Material.STONE && unmatched.remove(part.getLocation().getBlock()),
                        "duplicate or misplaced chunk");
                starts.put(part, part.getLocation());
            }
            require(unmatched.isEmpty(), "missing rim chunks " + unmatched.size());
            return true;
        }));
        stages.add(new Stage("rim pieces launch outward and tumble independently", 6, () -> {
            if (elapsed < 5) return false;
            for (var part : starts.keySet()) {
                Location start = starts.get(part);
                Vector away = start.toVector().subtract(center.toVector()).setY(0).normalize();
                Vector travel = part.getLocation().toVector().subtract(start.toVector());
                heights.put(part, travel.getY());
                Vector sideways = travel.clone().setY(0);
                require(part.isValid() && part.getBrightness() == null && travel.getY() > 1.4
                        && Math.abs(part.getTransformation().getLeftRotation().w()) < .9
                        && sideways.length() > 1 && sideways.normalize().dot(away) > .9,
                        "rim fragment stayed put, glowed or went inward " + travel);
            }
            var range = heights.values().stream().mapToDouble(Double::doubleValue).summaryStatistics();
            require(range.getMax() - range.getMin() > .1, "uniform sheet of debris " + range);
            getLogger().info("PROJECTILE_CHECK RIM count=" + starts.size() + " minRise=" + range.getMin()
                    + " maxRise=" + range.getMax());
            return true;
        }));
        stages.add(new Stage("gravity brings the chunks down", 3, () -> {
            if (elapsed < 2) return false;
            for (var part : starts.keySet()) {
                require(part.isValid() && part.getLocation().getY() - starts.get(part).getY() < heights.get(part),
                        "chunk vanished early or never descended");
            }
            return true;
        }));
        stages.add(new Stage("rim disappears without placing blocks", 5, () -> {
            if (!debris().isEmpty()) return false;
            require(rim.stream().allMatch(b -> b.getType().isAir()), "chunk changed the floor");
            rim.forEach(b -> b.setType(Material.STONE, false));
            nativeOwner = null;
            return true;
        }));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void redirectContact(AbilityVelocityAffectEntityEvent e) {
        if (!probingContact || e.getAbility() != swipe) return;
        if (e.getAffected() == one) selfEvents++;
        if (e.getAffected() == two) {
            redirected++;
            e.setAffected(one);
        }
    }

    /** Trace along each face in both directions. The broad phase must still
     * see the body on a miss, so this also exercises the batch slab check. */
    private void parallelFaces() {
        BoundingBox body = two.getBoundingBox();
        int rays = 0;
        for (double extent : new double[] {0, .25}) {
            double pad = Math.max(0, extent - 1e-7);
            double[] low = {body.getMinX() - pad, body.getMinY() - pad, body.getMinZ() - pad};
            double[] high = {body.getMaxX() + pad, body.getMaxY() + pad, body.getMaxZ() + pad};
            for (int face = 0; face < 3; face++) {
                int travel = (face + 2) % 3;
                double[] edges = {Math.nextDown(low[face]), low[face], Math.nextDown(high[face]), high[face]};
                for (int edge = 0; edge < edges.length; edge++) {
                    boolean expected = edge == 1 || edge == 2;
                    double[] point = {body.getCenterX(), body.getCenterY(), body.getCenterZ()};
                    point[face] = edges[edge];
                    point[travel] = low[travel] - 1;
                    Location a = new Location(world, point[0], point[1], point[2]);
                    point[travel] = high[travel] + 1;
                    Location b = new Location(world, point[0], point[1], point[2]);
                    for (int pass = 0; pass < 2; pass++) {
                        Location from = pass == 0 ? a : b, to = pass == 0 ? b : a;
                        String detail = "axis=" + face + " edge=" + edge + " extent=" + extent + " pass=" + pass;
                        var search = BoundingBox.of(from, to).expand(Math.max(1e-7, extent));
                        require(world.getNearbyEntities(search, GeneralMethods.getContactFilter(null)).contains(two),
                                "parallel ray missing candidate " + detail);
                        double distance = ProjectileContact.entryDistanceSquared(from, to, extent, body);
                        require(expected ? Math.abs(distance - 1) < 1e-10 : distance == Double.POSITIVE_INFINITY,
                                "parallel entry squared=" + distance + " " + detail);
                        require(ProjectileContact.touches(from, to, extent, body) == expected
                                && ProjectileContact.between(from, to, extent).contains(two) == expected,
                                "parallel single/batch disagreement " + detail);
                        rays++;
                    }
                }
            }
        }
        getLogger().info("PROJECTILE_CHECK PARALLEL rays=" + rays + " single=batch");
    }

    /** A cast may begin inside two bodies. Only its owner is transparent to that cast. */
    private void originContacts() {
        Location start = one.getLocation().add(0, .8, 0);
        double health = one.getHealth(), stamina = Stamina.remaining(one);
        Vector before = one.getVelocity();
        BlockDisplay visual = world.spawn(start, BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(Material.STONE.createBlockData());
        });
        try {
            probingContact = true;
            require(one.getBoundingBox().contains(start.toVector())
                    && ProjectileContact.between(swipe, start, start, .2).isEmpty(), "cast triggered on its emitter or display");
            require(two.teleport(one.getLocation()) && two.getBoundingBox().contains(start.toVector()),
                    "overlapping player setup");
            Location along = start.clone();
            along.setX(one.getBoundingBox().getMinX());
            var tied = ProjectileContact.between(along.clone().subtract(0, 0, 1), along.clone().add(0, 0, 1), 0);
            require(tied.equals(one.getEntityId() < two.getEntityId() ? List.of(one, two) : List.of(two, one)),
                    "parallel equal-distance contacts lost entity ID ordering");
            require(ProjectileContact.between(swipe, start, start.clone().add(0, 0, .4), .2).equals(List.of(two))
                    && ProjectileContact.inBlock(swipe, start.getBlock(), .5).equals(List.of(two))
                    && GeneralMethods.getEntitiesAroundPoint(swipe, start, 1).equals(List.of(two)),
                    "point-blank target lost or caster counted");
            Vector kick = new Vector(0, .5, 0);
            require(!GeneralMethods.trySetVelocity(swipe, one, kick.clone(), null)
                    && !GeneralMethods.trySetVelocity(swipe, two, kick.clone(), null) && redirected == 1
                    && !GeneralMethods.tryLiftGroup(swipe, java.util.Set.of(one), kick,
                            (target, motion) -> true, () -> { throw new AssertionError("self lift committed"); })
                    && !DamageHandler.damageEntityConfirmed(one, 1, swipe), "self contact committed");
            require(selfEvents == 0 && one.getVelocity().equals(before) && one.getHealth() == health
                    && Stamina.remaining(one) == stamina && swipe.isCharging() && !swipe.isRemoved(),
                    "origin triggered damage, motion, callbacks or payment");
            getLogger().info("ORIGIN_CONTACT_PASS owner=0 display=0 overlappingTarget=1 redirectsBlocked=1");
        } finally {
            probingContact = false;
            visual.remove();
            place(two);
        }
    }

    private void prepareSwipe() {
        double before = Stamina.remaining(one);
        sneak(one, true);
        swipe = CoreAbility.getAbility(one, AirSwipe.class);
        require(swipe != null && swipe.isCharging() && swipe.getElements().isEmpty()
                && !profile(one).isOnCooldown("AirSwipe") && before == Stamina.remaining(one),
                "unpaid preparation missing or charged");
        baseDamage = swipe.getDamage();
    }
    private void fire() {
        ComboManager.forget(one);
        profile(one).removeCooldown("FireBlast");
        hits = 0;
        targetHealth = two.getHealth();
        double before = Stamina.remaining(one);
        punch();
        shot = CoreAbility.getAbility(one, FireBlast.class);
        require(shot != null && !shot.isFireBurst() && profile(one).isOnCooldown("FireBlast"), "launch or cooldown");
        paid(one, "FireBlast", before);
        double after = Stamina.remaining(one);
        punch();
        require(Stamina.remaining(one) == after && CoreAbility.getAbilities(one, FireBlast.class).size() == 1
                && !shot.isRemoved(), "rapid retry escaped cooldown or charged");
    }
    private void noHit(int expected) {
        require(hits == expected && two.getHealth() == targetHealth && two.getFireTicks() <= 0,
                "expected " + expected + " damage events without harm, got " + hits + ", health "
                        + two.getHealth() + ", fire " + two.getFireTicks());
    }

    private void prepareLightning() {
        ComboManager.forget(one);
        one.getInventory().setHeldItemSlot(2);
        double before = Stamina.remaining(one);
        sneak(one, true);
        charge = CoreAbility.getAbility(one, Lightning.class);
        require(charge != null && charge.getState() == Lightning.State.START
                && !profile(one).isOnCooldown("Lightning") && before == Stamina.remaining(one),
                "Lightning preparation failed or charged early");
    }

    private void ribbonRecovery(Supplier<CoreAbility> create) {
        double before = Stamina.remaining(one);
        CoreAbility cast = create.get();
        String name = cast.getName();
        require(cast.isStarted() && !cast.isRemoved() && profile(one).isOnCooldown(name),
                name + " missing recovery during windup");
        paid(one, name, before);
        double after = Stamina.remaining(one);
        require(!create.get().isStarted() && after == Stamina.remaining(one), name + " admitted an early repeat");
        profile(one).removeCooldown(name);
        cast.remove();
        require(!profile(one).isOnCooldown(name), name + " cleanup restarted recovery");
    }

    private void checkBlueFire(Class<? extends CoreAbility> type) {
        var permission = sessions.getFirst().attachment;
        permission.setPermission("bending.fire.bluefirefactor", false);
        profile(one).getAbilities().put(4, type.getSimpleName());
        one.getInventory().setHeldItemSlot(3);
        ComboManager.forget(one);
        sneak(one, true);
        var cast = CoreAbility.getAbility(one, type);
        require(cast != null && !cast.isRemoved(), "missing " + type.getSimpleName());
        var expected = new HashMap<>(Map.of(Attribute.RANGE, AttributeModification.BLUE_FIRE_RANGE,
                Attribute.DAMAGE, AttributeModification.BLUE_FIRE_DAMAGE,
                Attribute.COOLDOWN, AttributeModification.BLUE_FIRE_COOLDOWN));
        if (cast instanceof FireBreath) expected.put(FireBreath.MOB_DAMAGE, AttributeModification.BLUE_FIRE_DAMAGE);
        for (boolean allowed : List.of(false, true)) {
            permission.setPermission("bending.fire.bluefirefactor", allowed);
            cast.recalculateAttributes();
            expected.forEach((name, key) -> {
                var attribute = CoreAbility.getAttributeCache(cast).get(name);
                require(attribute != null && attribute.getCurrentModifications().get(cast).stream()
                        .filter(mod -> key.equals(mod.getModificationName())).count() == (allowed ? 1 : 0),
                        cast.getName() + " incorrect Blue Fire factor for " + name + " with permission " + allowed);
            });
        }
        sneak(one, false);
        if (!cast.isRemoved()) cast.remove();
    }

    private void burstScaling() {
        profile(one).getAbilities().put(4, "FireBurst");
        ComboManager.forget(one);
        sneak(one, true);
        var burst = CoreAbility.getAbility(one, FireBurst.class);
        require(burst != null && !burst.isRemoved(), "missing FireBurst preparation");
        burst.setCharged(true); // Only exercise the parent-to-child attribute transfer here.
        punch();
        sneak(one, false);
        var rays = List.copyOf(CoreAbility.getAbilities(one, FireBlast.class));
        require(burst.isRemoved() && !rays.isEmpty(), "empty burst cone");
        for (var ray : rays) {
            require(ray.inheritsBurstAttributes() && ray.getDamage() == burst.getDamage()
                    && ray.getRange() == burst.getRange(), "burst scaled twice at launch");
            ray.recalculateAttributes();
            require(ray.getDamage() == burst.getDamage() && ray.getRange() == burst.getRange(),
                    "burst changed after recalculation");
            ray.remove();
        }
    }

    private void shieldExclusion(boolean sphere) {
        ComboManager.forget(one);
        profile(one).removeCooldown("FireShield");
        profile(one).removeCooldown("FireBlast");
        one.getInventory().setHeldItemSlot(4);
        if (sphere) sneak(one, true);
        else punch();
        var active = CoreAbility.getAbility(one, FireShield.class);
        require(active != null && active.isShield() == sphere, "wrong or missing FireShield form");
        one.getInventory().setHeldItemSlot(1);
        require(!profile(one).isOnCooldown("FireBlast") && Stamina.canAffordActivation(one, CoreAbility.getAbility(FireBlast.class)),
                "FireBlast unavailable before shield guard");
        double before = Stamina.remaining(one);
        punch();
        require(!active.isRemoved() && !CoreAbility.hasAbility(one, FireBlast.class)
                && !profile(one).isOnCooldown("FireBlast") && before == Stamina.remaining(one),
                "FireBlast stacked with FireShield, charged, or dismissed it");
        if (sphere) sneak(one, false);
        else active.remove();
        require(active.isRemoved(), "FireShield cleanup failed");
    }

    /** Keep sneak down across real server ticks, including the front's travel time. */
    private void sustainedSuffocate() {
        once("Suffocate hold on a visible player", () -> {
            profile(one).getAbilities().put(9, "Suffocate");
            one.getInventory().setHeldItemSlot(8);
            require(two.teleport(new Location(world, 8.5, y+1, 7.5, 180f, 0f)), "place channel target");
            channelBudget = Stamina.remaining(one);
            sneak(one, true);
            channel = CoreAbility.getAbility(one, Suffocate.class);
            require(channel != null && channel.getTargets().equals(List.of(two)) && !channel.isStarted()
                    && !channel.isRemoved() && !Suffocate.isBreathbent(two), "missing unpaid channel");
        });
        stages.add(new Stage("Suffocate pays once and launches", 80, () -> {
            require(!channel.isRemoved() && !Suffocate.isBreathbent(two) && two.getHealth() == 20
                    && channelHits == 0 && !profile(one).isOnCooldown("Suffocate"), "premature channel effect");
            if (!channel.isStarted()) {
                require(Stamina.remaining(one) == channelBudget, "Suffocate billed preparation");
                return false;
            }
            paidAt = channel.getRunningTicks();
            require(paidAt >= (channel.getChargeTime()+49)/50 && channelProgress > 0, "missing charged progress");
            paid(one, "Suffocate", channelBudget);
            return true;
        }));
        stages.add(new Stage("Suffocate reaches the target after travel", 16, () -> {
            require(!channel.isRemoved() && channelHits == 0 && two.getHealth() == 20, "failed travelling front");
            if (!Suffocate.isBreathbent(two)) return false;
            arrivedAt = channel.getRunningTicks();
            // Five horizontal blocks plus the eye-to-body height difference at 1.25 blocks per tick.
            require(arrivedAt - paidAt == 5 && !Suffocate.isBreathbent(one) && !channel.getTasks().isEmpty(),
                    "wrong channel contact tick " + (arrivedAt - paidAt));
            return true;
        }));
        stages.add(new Stage("Suffocate first delayed damage pulse", 70, () -> {
            long age = channel.getRunningTicks() - arrivedAt;
            require(!channel.isRemoved() && Suffocate.isBreathbent(two) && !profile(one).isOnCooldown("Suffocate"),
                    "channel broke before release at " + age);
            if (age < (int) (channel.getDamageDelay()*20)) {
                require(channelHits == 0 && two.getHealth() == 20, "premature damage at " + age);
                return false;
            }
            require(channelHits == 1 && two.getHealth() < 20 && one.getHealth() == 20,
                    "missing or misdirected damage at " + age + " hits=" + channelHits);
            require(Stamina.remaining(one) < channelBudget - Stamina.activationCost(channel), "missing channel drain");
            spirals = channel.getTasks();
            require(!spirals.isEmpty() && channelEnds == 0, "channel stopped before release");
            getLogger().info("PROJECTILE_CHECK SUFFOCATE paid=" + paidAt + " arrival=" + arrivedAt
                    + " pulseDelay=" + age + " health=20->" + two.getHealth() + " progress=" + channelProgress);
            sneak(one, false);
            return true;
        }));
        once("Suffocate release ends the hold and cancels all spirals", () -> {
            require(channel.isRemoved() && channelEnds == 1 && !Suffocate.isChannelingSphere(one)
                    && !Suffocate.isBreathbent(two) && channelHits == 1 && profile(one).isOnCooldown("Suffocate")
                    && channel.getTasks().isEmpty() && spirals.stream().allMatch(BukkitRunnable::isCancelled),
                    "Suffocate leaked after release, ends=" + channelEnds);
            profile(one).removeCooldown("Suffocate");
            place(two);
            two.setHealth(20);
            two.setNoDamageTicks(0);
            one.getInventory().setHeldItemSlot(0);
            profile(one).getAbilities().remove(9);
            ComboManager.forget(one);
        });
    }

    private void plan() {
        stages.add(new Stage("join warmup", 100, () -> two.getTicksLived() >= 80 && two.getNoDamageTicks() <= 0));
        once("parallel faces match across direct and batched hits", this::parallelFaces);
        once("Suffocate selects a target before charging", () -> {
            double before = Stamina.remaining(one);
            profile(one).getAbilities().put(9, "Suffocate");
            one.getInventory().setHeldItemSlot(8);
            require(profile(one).getBoundAbility() instanceof Suffocate, "unexpected bind "+profile(one).getBoundAbilityName());
            require(profile(one).canBend(profile(one).getBoundAbility()), "Suffocate not available");
            // The stock range override is seven blocks. The ordinary projectile pair is ten apart.
            sneak(one, true);
            require(!CoreAbility.hasAbility(one, Suffocate.class) && before == Stamina.remaining(one),
                    "Suffocate accepted an out-of-range target");
            sneak(one, false);
            ComboManager.forget(one);
            require(two.teleport(new Location(world, 8.5, y+1, 7.5, 180f, 0f)), "move Suffocate target within range");
            sneak(one, true);
            var cast = CoreAbility.getAbility(one, Suffocate.class);
            require(cast != null && !cast.isRemoved(), "Suffocate did not enter preparation");
            require(cast.getTargets().equals(List.of(two))
                    && cast.getLocation().distanceSquared(two.getLocation()) == 0, "Suffocate lost its first target");
            // Suffocate.isStarted() reports the paid channel, not the initial charge.
            require(!cast.isStarted() && !Suffocate.isBreathbent(two), "Suffocate skipped its charge");
            sneak(one, false);
            if (!cast.isRemoved()) cast.progress();
            require(cast.isRemoved() && !profile(one).isOnCooldown("Suffocate")
                    && before == Stamina.remaining(one), "Suffocate charged on early release");
            place(two);
            one.getInventory().setHeldItemSlot(0);
            profile(one).getAbilities().remove(9);
            ComboManager.forget(one);
        });
        sustainedSuffocate();
        once("AirSwipe prepare", this::prepareSwipe);
        once("shared casting origin ignores owner and display only", this::originContacts);
        once("AirSwipe release cancels", () -> {
            double before = Stamina.remaining(one);
            sneak(one, false);
            require(swipe.isRemoved() && !profile(one).isOnCooldown("AirSwipe") && before == Stamina.remaining(one),
                    "cancelled charge leaked or charged");
            ComboManager.forget(one);
        });
        once("AirSwipe recharge", this::prepareSwipe);
        stages.add(new Stage("AirSwipe charged punch", 100, () -> {
            require(!swipe.isRemoved() && swipe.isCharging(), "lost charge");
            if (swipe.getRunningTicks() < Math.max(1, Math.round(swipe.getMaxChargeTime()/50.0))) return false;
            double before = Stamina.remaining(one);
            punch();
            require(!swipe.isCharging() && !swipe.getElements().isEmpty() && swipe.getDamage() > baseDamage
                    && profile(one).isOnCooldown("AirSwipe"), "charged launch or scaling");
            paid(one, "AirSwipe", before);
            sneak(one, false);
            require(!swipe.isRemoved(), "release cancelled launched swipe");
            barrier(true);
            return true;
        }));
        stages.add(new Stage("AirSwipe protected crossing", 32, () -> {
            if (!swipe.isRemoved()) return false;
            require(denials > 0 && two.getHealth() == 20, "swipe missed barrier or hurt target");
            barrier(false);
            one.getInventory().setHeldItemSlot(1);
            ComboManager.forget(one);
            return true;
        }));
        once("FireBlast start veto", () -> {
            double before = Stamina.remaining(one);
            vetoStart = true;
            punch();
            vetoStart = false;
            require(vetoes == 1 && !CoreAbility.hasAbility(one, FireBlast.class)
                    && !profile(one).isOnCooldown("FireBlast") && before == Stamina.remaining(one), "veto leaked or charged");
        });
        once("guide a FireBlast", () -> {
            fire();
            shot.setSpeed(5);
            require(one.teleport(one.getLocation().setDirection(new Vector(.6, 0, .8))), "turn after launch");
        });
        stages.add(new Stage("FireBlast small, bounded view correction", 20, () -> {
            require(!shot.isRemoved(), "lost guided shot");
            double turn = Math.toDegrees(Math.atan2(shot.getDirection().getX(),shot.getDirection().getZ()));
            require(turn >= -.001 && turn <= 8.001 && turn <= shot.getTicks() * .75 + .001
                    && Math.abs(shot.getDirection().length()-1)<1e-6, "excessive correction "+turn);
            if (shot.getTicks()<14) return false;
            require(turn > 7.9 && shot.getLocation().getX()>8.6, "no course correction "+turn);
            getLogger().info("FireBlast correction degrees="+turn);
            shot.remove();
            place(one);
            return true;
        }));
        once("FireBlast payment and cooldown", () -> { fire(); barrier(true); });
        stages.add(new Stage("FireBlast protected crossing", 32, () -> {
            if (!shot.isRemoved()) return false;
            require(denials > 0 && shot.getTicks() > 0, "missing in-flight denial");
            noHit(0);
            barrier(false);
            return true;
        }));
        once("AirShield activation", () -> {
            double before = Stamina.remaining(two);
            sneak(two, true);
            shield = CoreAbility.getAbility(two, AirShield.class);
            require(shield != null && shield.isCollidable(), "shield unavailable");
            paid(two, "AirShield", before);
        });
        once("FireBlast against AirShield", () -> {
            fire();
            require(AirShield.blocksAttack(shot, two.getEyeLocation())
                    && !AirShield.blocksAttack(shot, shot.getLocation()), "invalid shield geometry");
        });
        stages.add(new Stage("AirShield intercept", 32, () -> {
            require(!shield.isRemoved() && shield.isCollidable(), "shield expired early");
            if (!shot.isRemoved()) return false;
            require(shot.getTicks() > 0 && shot.getLocation().distance(two.getEyeLocation()) > 1.5,
                    "expected interception before contact");
            noHit(0);
            sneak(two, false);
            require(shield.isRemoved() && !AirShield.blocksAttack(shot, two.getEyeLocation()), "shield leaked");
            return true;
        }));
        once("FireBlast damage veto launch", () -> { vetoDamage = true; fire(); });
        stages.add(new Stage("FireBlast damage veto", 32, () -> {
            if (!shot.isRemoved()) return false;
            vetoDamage = false;
            noHit(1);
            return true;
        }));
        once("FireBlast unshielded launch", () -> {
            fire();
            // Spawn after aiming. The adult cow's near side is .625 blocks off the +Z line,
            // inside the old .8 search box but outside the visible flame.
            bystander = world.spawn(new Location(world, 9.575, y + 1, 7.5), Cow.class, cow -> {
                cow.setAdult();
                cow.setAI(false);
                cow.setSilent(true);
                cow.setPersistent(false);
            });
            bystanderHealth = bystander.getHealth();
            double gap = bystander.getBoundingBox().getMinX() - shot.getLocation().getX();
            require(bystander.isValid() && !bystander.isInvulnerable() && gap > .6 && gap < .65
                    && Math.abs(shot.getDirection().getX()) < 1e-5
                    && shot.getLocation().getY() - bystander.getBoundingBox().getMaxY() < .35,
                    "invalid FireBlast skim geometry, gap " + gap);
        });
        stages.add(new Stage("FireBlast unshielded impact", 32, () -> {
            if (!shot.isRemoved()) return false;
            require(bystander.isValid() && bystanderHits == 0 && bystander.getHealth() == bystanderHealth
                    && bystander.getFireTicks() <= 0, "FireBlast clipped a bystander, events " + bystanderHits
                            + ", health " + bystander.getHealth() + ", fire " + bystander.getFireTicks());
            bystander.remove();
            bystander = null;
            require(hits == 1 && two.getHealth() < targetHealth && (shot.getFireTicks() <= 0 || two.getFireTicks() > 0),
                    "expected one damaging impact and configured ignition, got " + hits + ", health "
                            + two.getHealth() + ", fire " + two.getFireTicks());
            return true;
        }));
        once("addon clash precedence", this::checkOverrides);
        once("AirBlast pair launch", () -> {
            two.setFireTicks(0);
            startClash(false);
        });
        stages.add(new Stage("same-family clash veto once", 8, () -> {
            if (clashes == 0) return false;
            require(clashes == 1 && !left.isRemoved() && !right.isRemoved(), "veto repeated or consumed a shot");
            decision = Decision.FIRST_ONLY;
            return true;
        }));
        stages.add(new Stage("collision replacement mirrored", 8, () -> {
            if (survivor == null) return false;
            require(clashes == 2 && !survivor.isRemoved() && (survivor == left ? right : left).isRemoved(),
                    "event removal flags not mirrored");
            decision = null;
            survivor.remove();
            return true;
        }));
        once("AirBlast and FireBurst child launch", () -> startClash(true));
        stages.add(new Stage("equal-tier projectile clash", 8, () -> {
            if (clashes == 0) return false;
            require(clashes == 1 && left.isRemoved() && right.isRemoved(), "default clash did not retire both shots");
            decision = null;
            return true;
        }));
        once("Lightning prepare", this::prepareLightning);
        stages.add(new Stage("Lightning ready and switch", 100, () -> {
            require(!charge.isRemoved(), "Lightning charge lost");
            if (!charge.isCharged()) return false;
            one.getInventory().setHeldItemSlot(1);
            return true;
        }));
        once("Lightning release on another bind", () -> {
            require(!charge.isRemoved(), "switch ended receiving before release");
            double before = Stamina.remaining(one);
            sneak(one, false);
            require(charge.isRemoved() && !profile(one).isOnCooldown("Lightning")
                    && before == Stamina.remaining(one), "off-bind Lightning launched or charged");
        });
        once("Lightning prepare again", this::prepareLightning);
        stages.add(new Stage("Lightning recovery at launch", 100, () -> {
            require(!charge.isRemoved(), "second Lightning charge lost");
            if (!charge.isCharged()) return false;
            double before = Stamina.remaining(one);
            sneak(one, false);
            require(!charge.isRemoved() && charge.getState() == Lightning.State.STRIKE
                    && profile(one).isOnCooldown("Lightning"), "missing recovery while bolt is in flight");
            paid(one, "Lightning", before);
            double after = Stamina.remaining(one);
            sneak(one, true);
            require(CoreAbility.getAbilities(one, Lightning.class).size() == 1
                    && !charge.isRemoved() && after == Stamina.remaining(one), "Lightning admitted an early repeat");
            sneak(one, false);
            profile(one).removeCooldown("Lightning");
            charge.remove();
            require(!profile(one).isOnCooldown("Lightning"), "Lightning cleanup restarted recovery");
            return true;
        }));
        once("FireKick recovery at admission", () -> ribbonRecovery(() -> new FireKick(one)));
        once("FireSpin recovery at admission", () -> ribbonRecovery(() -> new FireSpin(one)));
        once("Blue Fire permission and scaling", () -> {
            profile(one).getSubElements().add(Element.BLUE_FIRE);
            checkBlueFire(FireShots.class);
            checkBlueFire(FireBreath.class);
            burstScaling();
        });
        once("FireShield disc blocks FireBlast", () -> shieldExclusion(false));
        once("FireShield sphere blocks FireBlast", () -> shieldExclusion(true));
        once("FireSpin gestures through FireShield", () -> {
            profile(one).removeCooldown("FireSpin");
            profile(one).removeCooldown("FireShield");
            one.getInventory().setHeldItemSlot(1);
            fire(); // Two FireBlast punches, including a retry during recovery.
            shot.remove();
            one.getInventory().setHeldItemSlot(4);
            punch();
            comboDisc = CoreAbility.getAbility(one, FireShield.class);
            require(comboDisc != null && !comboDisc.isShield(), "FireSpin missing opening disc");
            sneak(one, true);
            require(!comboDisc.isRemoved(), "disc ended before the combo completed");
            sneak(one, false);
            require(comboDisc.isRemoved() && CoreAbility.hasAbility(one, FireSpin.class),
                    "shield combo did not consume the release");
        });
        stages.add(new Stage("FireSpin consumes disc", 8, () -> {
            var spin = CoreAbility.getAbility(one, FireSpin.class);
            if (spin == null) return false;
            require(comboDisc.isRemoved() && !CoreAbility.hasAbility(one, FireShield.class)
                    && profile(one).isOnCooldown("FireSpin"), "FireSpin failed to replace the disc or start recovery");
            spin.remove();
            return true;
        }));
        once("round burst excludes the corners of its search box", () -> {
            Location center = new Location(world, 7.5, y+2, 7.5);
            var side = org.bukkit.util.BoundingBox.of(center.clone().add(1.2,0,0), .3,.9,.3);
            var corner = side.clone().shift(0,0,1.2);
            require(ProjectileContact.overlapsSphere(center,1,side)
                    && !ProjectileContact.overlapsSphere(center,1,corner), "burst body geometry");
        });
        stages.add(new Stage("clear prior impact effects", 17, () -> debris().isEmpty()));
        once("charged FireBlast splashes inside the radius only", () -> {
            place(one);
            place(two);
            two.setHealth(20);
            two.setNoDamageTicks(0);
            two.setFireTicks(0);
            one.getInventory().setHeldItemSlot(1);
            profile(one).removeCooldown("FireBlast");
            var blast = new FireBlastCharged(one);
            require(blast.isStarted() && !blast.isRemoved(), "charge not admitted");
            Location center = new Location(world, 8.5, y+2.25, 10.5);
            blast.setLocation(center);
            blast.setCanDamageBlocks(false);
            blast.setDamageRadius(3);
            blast.setInnerRadius(1.5);
            blast.setCollisionRadius(.25);
            bystander = stationaryCow(center.clone().add(2.7,-1.25,2.7));
            bystanderHealth = bystander.getHealth();
            require(bystander.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(center,3,3,3))
                    && !ProjectileContact.overlapsSphere(center,3,bystander.getBoundingBox()), "invalid corner");
            blast.explode();
            require(blast.isRemoved() && two.getHealth()<20, "splash missed nearby player");
            require(bystander.isValid() && bystander.getHealth()==bystanderHealth, "splash reached corner");
            var chips = debris();
            require(chips.size() == 14 && chips.stream().allMatch(d -> d.getLocation().distanceSquared(center) < .001)
                    && world.getBlockAt(8, y, 10).getType() == Material.STONE, "non-breaking splash chips " + chips.size());
            for (var chip : chips) fragment(chip, true);
            bystander.remove();
            bystander = null;
        });
        nativeBlastDebris();
        craterDebris();
        once("roll FireWheel alongside a bystander", () -> {
            place(one);
            place(two);
            two.setHealth(20);
            two.setFireTicks(0);
            two.setNoDamageTicks(0);
            profile(one).removeCooldown("FireWheel");
            wheel = new FireWheel(one);
            require(wheel.isStarted() && !wheel.isRemoved(), "wheel failed to launch");
            bystander = stationaryCow(new Location(world, 9.65, y+1, 7.5));
            bystanderHealth = bystander.getHealth();
        });
        stages.add(new Stage("FireWheel hits in its upright plane only", 50, () -> {
            require(bystander.isValid() && bystander.getHealth()==bystanderHealth && bystander.getFireTicks()<=0
                    && !wheel.getAffectedEntities().contains(bystander), "wheel reached sideways");
            if (!wheel.getAffectedEntities().contains(two)) return false;
            require(two.getHealth()<20, "wheel missed head-on");
            wheel.remove();
            bystander.remove();
            bystander=null;
            two.setFireTicks(0);
            return true;
        }));
        once("launch AirSweep down the lane", () -> {
            place(one);
            place(two);
            two.setHealth(20);
            two.setNoDamageTicks(0);
            two.setFireTicks(0);
            profile(one).removeCooldown("AirSweep");
            hand = GeneralMethods.getMainHandLocation(one);
            bystander = stationaryCow(hand.clone().add(0,-1.2,11.5));
            bystanderHealth = bystander.getHealth();
            sweep = new AirSweep(one);
            require(sweep.isStarted() && !sweep.isRemoved() && sweep.getRange()==10 && sweep.getSpeed()==6,
                    "stock AirSweep needed");
            sweep.setKnockback(0); // Keep the intended target in the final segment for all 30 streams.
        });
        stages.add(new Stage("AirSweep travels six then four blocks", 45, () -> {
            // The cast prunes cancelled streams. Keep the actual tasks to check after removal.
            if (sweepTasks.isEmpty() && !sweep.getTasks().isEmpty()) {
                sweepTasks = List.copyOf(sweep.getTasks());
                require(sweepTasks.size() == 30, "incomplete sweep fan");
                // Simulate cancellation outside the stream's own remove() path.
                Bukkit.getScheduler().cancelTask(sweepTasks.get(27).getTaskId());
            }
            for (Location head : sweep.getLocations()) {
                double d = head.distance(hand);
                require(d <= 10.00001, "exceeded sweep range " + d);
                if (Math.abs(d-6)<.00001) sawFirstStep = true;
                if (Math.abs(d-10)<.00001) sawEnd = true;
            }
            require(bystander.isValid() && bystander.getHealth()==bystanderHealth
                    && !sweep.getAffectedEntities().contains(bystander), "reached past sweep endpoint");
            if (!sweep.isRemoved()) return false;
            require(sawFirstStep && sawEnd && sweepHits==1 && two.getHealth()<20,
                    "six=" + sawFirstStep + " ten=" + sawEnd + " hits=" + sweepHits);
            require(sweepTasks.size() == 30 && sweepTasks.stream().allMatch(BukkitRunnable::isCancelled)
                    && sweep.getLocations().isEmpty() && !CoreAbility.hasAbility(one, AirSweep.class),
                    "sweep cleanup failed, tracked streams=" + sweepTasks.size());
            bystander.remove();
            bystander = null;
            return true;
        }));
        once("AirSwipe fan with a stalled side ray", () -> {
            place(one);
            place(two);
            // Only the last half-block of the forward swipe can reach this target.
            require(two.teleport(one.getLocation().add(0, 0, 3.45)), "place swipe target");
            two.setHealth(20);
            two.setNoDamageTicks(0);
            one.getInventory().setHeldItemSlot(0);
            profile(one).removeCooldown("AirSwipe");
            swipeHits = 0;
            swipe = new AirSwipe(one);
            require(swipe.isStarted() && swipe.isCollidable() && swipe.getElements().size() > 1, "missing swipe fan");
            swipe.setPushFactor(0);
            swipe.setSpeed(1.25);
            swipe.setRange(Math.nextUp(3.0));
            // Remaining distance is positive but too small to change X at 11.5.
            swipe.getElements().put(new Vector(1, 0, 0), swipe.getOrigin().clone().add(3, 0, 0));
        });
        stages.add(new Stage("AirSwipe hits at the endpoint and retires every ray", 6, () -> {
            if (!swipe.isRemoved()) {
                require(elapsed < 4, "stalled swipe heads " + swipe.getLocations());
                return false;
            }
            require(swipeHits == 1 && two.getHealth() < 20, "final segment hits=" + swipeHits);
            require(swipe.getLocations().isEmpty() && !swipe.isCollidable()
                    && !CoreAbility.hasAbility(one, AirSwipe.class), "lingering swipe");
            return true;
        }));
    }

    private Cow stationaryCow(Location at) {
        return world.spawn(at, Cow.class, cow -> {
            cow.setAdult();
            cow.setAI(false);
            cow.setSilent(true);
            cow.setPersistent(false);
        });
    }
}
