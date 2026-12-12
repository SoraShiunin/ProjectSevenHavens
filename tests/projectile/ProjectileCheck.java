package checks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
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
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.AttributeModification;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireBreath;
import com.projectsevenhavens.firebending.FireBurst;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.firebending.FireShots;
import com.projectsevenhavens.firebending.combo.FireKick;
import com.projectsevenhavens.firebending.combo.FireSpin;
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
            List.of(AirSwipe.class, AirShield.class, FireBlast.class, AirBlast.class,
                    Lightning.class, FireKick.class, FireSpin.class, FireBreath.class, FireShots.class,
                    FireBurst.class, FireShield.class);
    private Player one, two;
    private World world;
    private BukkitTask task;
    private int y, elapsed, denials, vetoes, hits;
    private boolean started, registered, protect, vetoStart, vetoDamage;
    private String current = "setup";
    private AirSwipe swipe;
    private AirShield shield;
    private FireShield comboDisc;
    private FireBlast shot;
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
        if (task != null && e.getEntity() == two && e.getAbility() == shot && shot != null) {
            hits++;
            if (vetoDamage) e.setCancelled(true);
        }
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

    private void plan() {
        stages.add(new Stage("join warmup", 100, () -> two.getTicksLived() >= 80 && two.getNoDamageTicks() <= 0));
        once("AirSwipe prepare", this::prepareSwipe);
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
        once("FireBlast unshielded launch", this::fire);
        stages.add(new Stage("FireBlast unshielded impact", 32, () -> {
            if (!shot.isRemoved()) return false;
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
    }
}
