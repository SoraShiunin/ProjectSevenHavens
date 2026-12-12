package checks;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.EarthArmor;
import com.projectsevenhavens.earthbending.EarthGrab;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.event.EntityBendingDeathEvent;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.TempBlock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

/** Destructive fixtures for a disposable local world and two fresh, idle client accounts only. */
public final class CombatCheck extends JavaPlugin implements Listener {
    private static final NamespacedKey DUE = NamespacedKey.fromString("projectsevenhavens:pending_clips");
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");
    private final List<BlockState> pad = new ArrayList<>();
    private final List<TempBlock> layers = new ArrayList<>();
    private final List<Item> refused = new ArrayList<>();
    private final List<CoreAbility> casts = new ArrayList<>();
    private BukkitTask task;
    private boolean started, failed, vetoJet, vetoDrop, vetoAbility;
    private int tick, jetEvents, abilityEvents, nativeEvents, deaths, callbacks;
    private Player one, two;
    private Fixture first, second;
    private Location origin;
    private Cow cow;
    private LivingEntity vetoDamage;
    private MetalClips clips;
    private EarthArmor armor;
    private double wardDuring;
    private boolean callbackCorrect, refundStarted;

    @Override public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        if (sender != Bukkit.getConsoleSender() || args.length != 1 || !"start".equals(args[0])) return false;
        if (started) {
            sender.sendMessage("Combat check is single use.");
            return true;
        }
        started = true;
        getLogger().info("COMBATCHECK START");
        task = Bukkit.getScheduler().runTaskTimer(this, this::advance, 1, 1);
        return true;
    }

    private static void require(boolean ok, String detail) {
        if (!ok) throw new IllegalStateException(detail);
    }

    private boolean check(String label, Runnable action) {
        try {
            action.run();
            getLogger().info("COMBATCHECK PASS " + label);
            return true;
        } catch (RuntimeException | LinkageError | AssertionError error) {
            failed = true;
            getLogger().log(Level.SEVERE, "COMBATCHECK FAIL " + label, error);
            return false;
        }
    }

    private static Player client(String name) {
        Player p = Bukkit.getPlayerExact(name);
        require(p != null && p.isOnline() && !p.isDead() && p.getAddress() != null
                && p.getAddress().getAddress().isLoopbackAddress(), "Missing local client " + name);
        return p;
    }

    private void advance() {
        try {
            require(++tick <= 220, "Timeout");
            require(LOOPBACK.contains(Bukkit.getIp()) && Bukkit.getOnlinePlayers().size() == 2,
                    "Require explicit loopback server-ip and exactly two clients");
            Player a = client("AuditOne"), b = client("AuditTwo");
            if (tick == 1) { one = a; two = b; }
            require(one == a && two == b && a.getWorld() == b.getWorld() && a.getWorld().getPVP(),
                    "Need two stable connections in one PvP world");

            // Allow vanilla join immunity and profile loading to expire before any combat probe.
            if (tick == 105 && !check("prepare", this::prepare)) { finish(); return; }
            if (tick == 115) {
                check("firejet-velocity-veto", this::jet);
                check("sidebar-main-personal-and-hostile", this::teams);
                if (check("metalclips-cast", this::metal)) {
                    check("stacked-terrain", this::terrain);
                    check("damage-and-death", this::damage);
                    check("iron-shot-veto", this::shot);
                    check("iron-refund-full", this::refund);
                    clips.remove();
                }
                check("eartharmor-start", this::startWard);
            }
            if (tick == 145) {
                check("iron-scheduled-retry", this::retry);
                // The ward test generates a melee swing. It must not spend the newly refunded ingots.
                first.profile.applySavedBinds(Map.of());
                check("eartharmor-late-veto", this::ward);
                check("iron-after-ward", this::retry);
            }
            if (tick == 170) {
                check("no-duplicate-death", () -> require(deaths == 1 && callbacks == 1 && callbackCorrect,
                        "native=" + deaths + " bending=" + callbacks));
                check("no-duplicate-iron", this::retry);
                finish();
            }
        } catch (RuntimeException | LinkageError | AssertionError error) {
            failed = true;
            getLogger().log(Level.SEVERE, "COMBATCHECK FAIL scheduler", error);
            finish();
        }
    }

    private final class Fixture {
        final Player player;
        final BendingPlayer profile;
        final Location start;
        final GameMode mode;
        final double health;
        final Map<Integer, String> binds;
        final List<Element> elements;
        final List<Element.SubElement> subs;
        PermissionAttachment grant;

        Fixture(Player p) {
            player = p;
            profile = BendingPlayer.getBendingPlayer(p);
            require(profile != null && p.getHealth() >= 10 && p.getActivePotionEffects().isEmpty()
                    && p.getAbsorptionAmount() == 0 && !p.isInsideVehicle()
                    && Arrays.stream(p.getInventory().getContents()).allMatch(i -> i == null || i.getType().isAir())
                    && !p.getPersistentDataContainer().getKeys().contains(DUE), "Require fresh loaded " + p.getName());
            start = p.getLocation();
            mode = p.getGameMode();
            health = p.getHealth();
            binds = profile.savedBinds();
            elements = List.copyOf(profile.getElements());
            subs = List.copyOf(profile.getSubElements());
        }

        void place(Location at) {
            grant = player.addAttachment(CombatCheck.this);
            for (String name : List.of("FireJet", "EarthGrab", "MetalClips", "EarthArmor"))
                grant.setPermission("bending.ability." + name, true);
            grant.setPermission("bending.command.board", true);
            grant.setPermission("bending.stamina.bypass", false);
            player.setGameMode(GameMode.SURVIVAL);
            player.setVelocity(new Vector());
            player.setFallDistance(0);
            require(player.teleport(at), "Teleport veto");
            profile.addElement(Element.EARTH);
            if (player == one) {
                profile.addElement(Element.FIRE);
                profile.addSubElement(Element.METAL);
            }
        }

        void select(String name) {
            profile.applySavedBinds(Map.of(profile.getCurrentSlot() + 1, name));
            require(profile.canBend(CoreAbility.getAbility(name)), "Cannot bend " + name);
        }

        void restore() {
            if (grant == null) return;
            player.setVelocity(new Vector());
            player.setFallDistance(0);
            player.getInventory().clear();
            player.removePotionEffect(PotionEffectType.SLOWNESS);
            player.removePotionEffect(PotionEffectType.ABSORPTION);
            profile.getElements().clear();
            profile.getElements().addAll(elements);
            profile.getSubElements().clear();
            profile.getSubElements().addAll(subs);
            profile.applySavedBinds(binds);
            player.removeAttachment(grant);
            player.setGameMode(mode);
            require(player.isOnline() && !player.isDead() && player.teleport(start), "Client recovery failed");
            player.setHealth(health);
            BendingBoardManager.updateAllSlots(player);
        }
    }

    private void prepare() {
        first = new Fixture(one);
        second = new Fixture(two);
        var world = one.getWorld();
        int x = (one.getLocation().getBlockX() & ~15) + 8;
        int z = (one.getLocation().getBlockZ() & ~15) + 5;
        origin = new Location(world, x + .5, world.getMaxHeight() - 24, z + .5, 0, 0);
        for (int dx = -4; dx <= 4; dx++) for (int dz = -3; dz <= 7; dz++) {
            for (int dy = -1; dy <= 3; dy++) {
                Block cell = at(dx, dy, dz).getBlock();
                require(cell.getType() == Material.AIR && !TempBlock.isTempBlock(cell), "Occupied pad");
            }
        }
        for (int dx = -4; dx <= 4; dx++) for (int dz = -3; dz <= 7; dz++) build(dx, -1, dz);
        first.place(origin.clone());
        second.place(at(0, 0, 2));
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    private Location at(int x, int y, int z) { return origin.clone().add(x, y, z); }

    private void build(int x, int y, int z) {
        Block block = at(x, y, z).getBlock();
        require(block.getType() == Material.AIR, "Expected empty build cell");
        pad.add(block.getState());
        block.setType(Material.STONE, false);
    }

    private <T extends CoreAbility> T track(T cast) {
        casts.add(cast);
        return cast;
    }

    private void jet() {
        first.select("FireJet");
        double before = Stamina.remaining(one);
        double cost = ConfigManager.staminaConfig.get().getDouble("Abilities.FireJet.Activation");
        require(Stamina.enabled() && !one.hasPermission("bending.stamina.bypass") && before >= cost && cost > 0,
                "Require a payable FireJet activation");
        var motion = one.getVelocity();
        vetoJet = true;
        FireJet jet;
        try { jet = track(new FireJet(one)); } finally { vetoJet = false; }
        require(jetEvents == 1 && jet.isRemoved() && !CoreAbility.hasAbility(one, FireJet.class)
                && !first.profile.isOnCooldown("FireJet") && Stamina.remaining(one) == before
                && one.getVelocity().equals(motion), "velocity events=" + jetEvents + ", stamina=" + Stamina.remaining(one));
    }

    private void teams() {
        first.select("EarthGrab");
        var board = BendingBoardManager.getBoard(one).orElseThrow();
        var main = Bukkit.getScoreboardManager().getMainScoreboard();
        var personal = Bukkit.getScoreboardManager().getNewScoreboard();
        require(main.getEntryTeam(one.getName()) == null && main.getEntryTeam(two.getName()) == null,
                "Require fresh scoreboard");
        boolean showing = board.isVisible();
        board.hide();
        var previous = one.getScoreboard();
        Team shared = main.registerNewTeam("pshCheckTeam");
        Team privateTeam = personal.registerNewTeam("pshCheckSolo");
        EarthGrab pulse = null;
        try {
            one.setScoreboard(personal);
            board.show();
            require(board.isVisible() && one.getScoreboard().getObjective(DisplaySlot.SIDEBAR) != null,
                    "PSH sidebar hidden");
            pulse = track(new EarthGrab(one, EarthGrab.GrabMode.PROJECTING));
            require(pulse.isStarted() && !pulse.isRemoved(), "EarthGrab did not start");
            // Stand two blocks in front of the caster. Each successive pulse overlaps the same hitbox.
            for (Team team : List.of(shared, privateTeam)) {
                team.setAllowFriendlyFire(false);
                team.addEntry(one.getName());
                team.addEntry(two.getName());
                require(board.isVisible() && BendingBoardManager.isTeammate(one, two)
                        && BendingBoardManager.blocksFriendlyFire(one, two), "Team missing " + team.getName());
                pulse.project();
                require(!pulse.isRemoved() && pulse.getTarget() == null, "Protected contact " + team.getName());
                team.removeEntry(two.getName());
                team.removeEntry(one.getName());
            }
            require(board.isVisible() && !BendingBoardManager.isTeammate(one, two)
                    && !BendingBoardManager.blocksFriendlyFire(one, two), "Stale team protection");
            pulse.project();
            require(two.equals(pulse.getTarget()), "Hostile EarthGrab contact missed");
        } finally {
            shared.unregister();
            privateTeam.unregister();
            board.hide();
            one.setScoreboard(previous);
            if (showing) board.show();
            if (pulse != null && !pulse.isRemoved()) pulse.remove();
            two.removePotionEffect(PotionEffectType.SLOWNESS);
        }
    }

    private void metal() {
        first.select("MetalClips");
        clips = track(new MetalClips(one, 1));
        require(clips.isStarted() && !clips.isRemoved(), "No source ability");
    }

    private TempBlock layer(Block cell, Material material) {
        TempBlock lease = new TempBlock(cell, material.createBlockData(), 60_000L, clips);
        layers.add(lease);
        require(lease.isExposed() && cell.getType() == material, "Layer installation failed");
        return lease;
    }

    private void terrain() {
        Block block = at(3, -1, 0).getBlock();
        TempBlock lower = layer(block, Material.DIRT);
        TempBlock top = layer(block, Material.COBBLESTONE);
        lower.revertBlock();
        require(lower.isReverted() && top.isExposed() && block.getType() == Material.COBBLESTONE,
                "Hidden layer retirement changed top");
        top.revertBlock();
        require(!TempBlock.isTempBlock(block) && block.getType() == Material.STONE, "Original was lost");

        for (boolean hiddenFirst : List.of(true, false)) {
            Block cell = at(3, -1, hiddenFirst ? 1 : 2).getBlock();
            TempBlock bottom = layer(cell, Material.DIRT);
            TempBlock over = layer(cell, Material.COBBLESTONE);
            int[] done = {0, 0};
            bottom.setRevertTask((Runnable) () -> done[0]++);
            over.setRevertTask((Runnable) () -> done[1]++);
            cell.setType(Material.GOLD_BLOCK, false);
            if (hiddenFirst) bottom.revertBlock();
            require(cell.getType() == Material.GOLD_BLOCK, "Hidden layer overwrote replacement");
            over.revertBlock();
            bottom.revertBlock();
            over.revertBlock();
            require(bottom.isReverted() && over.isReverted() && done[0] == 1 && done[1] == 1
                    && !TempBlock.isTempBlock(cell) && cell.getType() == Material.GOLD_BLOCK,
                    "Replacement or callbacks lost, hiddenFirst=" + hiddenFirst);
        }
    }

    private boolean hit(LivingEntity victim, double amount) {
        victim.setNoDamageTicks(0);
        boolean result = DamageHandler.damageEntityConfirmed(victim, amount, clips);
        require(!DamageHandler.isReceivingDamage(victim), "Hit context leaked");
        return result;
    }

    private void damage() {
        double hp = two.getHealth();
        require(hit(two, 2) && two.getHealth() < hp, "Hostile PvP damage failed");
        cow = one.getWorld().spawn(at(-3, 0, 1), Cow.class, c -> {
            c.setAI(false);
            c.setPersistent(false);
        });
        require(cow.isValid(), "Cow spawn failed");
        double full = cow.getHealth();
        vetoAbility = true;
        try {
            require(!hit(cow, 80) && abilityEvents == 1 && nativeEvents == 0 && cow.getHealth() == full
                    && callbacks == 0 && deaths == 0, "Ability-vetoed lethal committed");
        } finally { vetoAbility = false; }
        vetoDamage = cow;
        try {
            require(!hit(cow, 80) && nativeEvents == 1 && cow.getHealth() == full
                    && !cow.isDead() && callbacks == 0 && deaths == 0, "Bukkit-vetoed lethal committed");
        } finally { vetoDamage = null; }
        require(hit(cow, 2) && cow.getHealth() < full && cow.getHealth() > 0
                && callbacks == 0 && deaths == 0, "Nonlethal confirmation failed");
        require(hit(cow, 80) && cow.isDead() && deaths == 1 && callbacks == 1 && callbackCorrect
                && nativeEvents == 3 && abilityEvents == 4, "Lethal events native=" + deaths
                + " bending=" + callbacks + " hits=" + nativeEvents + "/" + abilityEvents);
    }

    private void shot() {
        var inv = one.getInventory();
        inv.setItem(0, new ItemStack(Material.IRON_INGOT, 2));
        double before = Stamina.remaining(one);
        vetoDrop = true;
        try { clips.shootMetal(); } finally { vetoDrop = false; }
        require(refused.size() == 1 && !refused.getFirst().isValid()
                && new ItemStack(Material.IRON_INGOT, 2).equals(inv.getItem(0))
                && !first.profile.isOnCooldown("MetalClips Shoot") && Stamina.remaining(one) == before,
                "Shot veto lost stock or payment, drop events=" + refused.size());
    }

    private void refund() {
        var inv = one.getInventory();
        for (int i = 0; i < inv.getStorageContents().length; i++) inv.setItem(i, new ItemStack(Material.STONE, 64));
        int before = refused.size();
        vetoDrop = true;
        try { clips.dropIngots(one.getLocation(), 3); } finally { vetoDrop = false; }
        require(refused.size() == before + 1 && !refused.getLast().isValid()
                && one.getPersistentDataContainer().getOrDefault(DUE, PersistentDataType.LONG, 0L) == 3L
                && Arrays.stream(inv.getStorageContents()).allMatch(new ItemStack(Material.STONE, 64)::equals),
                "Full inventory must retain exactly three pending iron");
        inv.setItem(0, null);
        refundStarted = true;
    }

    private int ironCount() {
        return one.getInventory().all(Material.IRON_INGOT).values().stream().mapToInt(ItemStack::getAmount).sum();
    }

    private void retry() {
        int ingots = ironCount();
        require(refundStarted && ingots == 3 && !one.getPersistentDataContainer().getKeys().contains(DUE)
                && refused.stream().noneMatch(Item::isValid), "Expected one refund, iron=" + ingots
                + ", pending=" + one.getPersistentDataContainer().getOrDefault(DUE, PersistentDataType.LONG, 0L)
                + ", validDrops=" + refused.stream().filter(Item::isValid).count());
    }

    private void startWard() {
        second.select("EarthArmor");
        require(two.teleport(at(0, 0, 2)), "Defender teleport veto");
        build(0, 0, 5);
        build(0, 1, 5);
        // Existing absorption forces the private fallback shield, which debits during the damage event.
        require(two.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 400, 0)),
                "Could not install external absorption");
        armor = track(new EarthArmor(two));
        require(armor.isStarted() && !armor.isRemoved(), "EarthArmor failed to select stone");
    }

    private void ward() {
        require(armor != null && armor.isFormed() && !armor.isRemoved(), "Formation deadline missed");
        double before = armor.getGoldHearts();
        double hp = two.getHealth();
        double absorption = two.getAbsorptionAmount();
        require(before > 0 && absorption > 0, "Expected active ward and foreign absorption");
        wardDuring = Double.NaN;
        two.setNoDamageTicks(0);
        vetoDamage = two;
        try { two.damage(3, one); } finally { vetoDamage = null; }
        require(wardDuring < before && armor.getGoldHearts() == before && two.getHealth() == hp
                && two.getAbsorptionAmount() == absorption, "Ward before/during/after="
                + before + "/" + wardDuring + "/" + armor.getGoldHearts());
        armor.remove();
        require(two.hasPotionEffect(PotionEffectType.ABSORPTION) && two.getAbsorptionAmount() == absorption,
                "Foreign shield lost during armor cleanup");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void velocity(AbilityVelocityAffectEntityEvent event) {
        if (vetoJet && event.getAbility() instanceof FireJet && one.equals(event.getAffected())) {
            jetEvents++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void item(ItemSpawnEvent event) {
        Item drop = event.getEntity();
        if (vetoDrop && drop.getItemStack().getType() == Material.IRON_INGOT
                && drop.getWorld() == one.getWorld() && drop.getLocation().distanceSquared(one.getLocation()) <= 2) {
            refused.add(drop);
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void ability(AbilityDamageEntityEvent event) {
        if (cow != null && cow.equals(event.getEntity()) && event.getAbility() == clips) {
            abilityEvents++;
            if (vetoAbility) event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damageEvent(EntityDamageEvent event) {
        if (cow != null && cow.equals(event.getEntity())) nativeEvents++;
        if (vetoDamage != null && vetoDamage.equals(event.getEntity())) {
            event.setCancelled(true);
            if (vetoDamage == two && armor != null) wardDuring = armor.getGoldHearts();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void bendingDeath(EntityBendingDeathEvent event) {
        if (cow != null && cow.equals(event.getEntity())) {
            callbacks++;
            callbackCorrect = one.equals(event.getAttacker()) && event.getAbility() == clips && event.getDamage() == 80;
        }
    }

    @EventHandler
    public void death(EntityDeathEvent event) {
        if (cow != null && cow.equals(event.getEntity())) {
            deaths++;
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    private void finish() {
        if (task == null) return;
        task.cancel();
        task = null;
        HandlerList.unregisterAll((Listener) this);
        check("cleanup-casts", () -> {
            for (CoreAbility cast : casts.reversed()) if (cast.isStarted() && !cast.isRemoved()) cast.remove();
            for (TempBlock layer : layers.reversed()) layer.revertBlock();
            if (cow != null && cow.isValid()) cow.remove();
            for (Item item : refused) if (item.isValid()) item.remove();
        });
        if (first != null) check("cleanup-one", first::restore);
        if (second != null) check("cleanup-two", second::restore);
        check("cleanup-pad", () -> {
            boolean clean = true;
            for (BlockState original : pad.reversed()) {
                Block cell = original.getBlock();
                if (TempBlock.isTempBlock(cell)) clean = false;
                else clean &= original.update(true, false);
            }
            require(clean, "Unreverted layers or restore refused");
        });
        getLogger().info(failed ? "COMBATCHECK FAILED" : "COMBATCHECK ALL_PASS");
    }

    @Override public void onDisable() {
        if (task != null) {
            failed = true;
            getLogger().severe("COMBATCHECK FAIL interrupted");
            finish();
        }
    }
}
