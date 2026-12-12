package checks;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.event.PlayerCooldownChangeEvent;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.dark.Intoxicate;
import com.projectsevenhavens.spirit.ability.dark.Sap;
import com.projectsevenhavens.spirit.ability.dark.Shackle;
import com.projectsevenhavens.spirit.ability.light.EnergyTransfer;
import com.projectsevenhavens.spirit.ability.light.LightForm;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink2;
import com.projectsevenhavens.spirit.ability.spirit.Calling;
import com.projectsevenhavens.spirit.ability.spirit.EnergyScreech;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;
import com.projectsevenhavens.spirit.ability.spirit.SpiritTether;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import com.projectsevenhavens.spirit.ability.water.SpiritConversion;
import com.projectsevenhavens.spirit.listeners.Abilities;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/** Run once on a disposable two-client loopback world with stock PSH and PvP enabled. */
public final class SpiritCheck extends JavaPlugin implements Listener {
    private static final String[] CORDS = {"SpiritTether", "LightTether", "DarkTether"};
    private record Step(int at, String name, Runnable action) {}
    private record Saved(Player player, BendingPlayer profile, Location at, int slot, double health,
                         List<Element> elements, HashMap<Integer,String> binds, boolean sneak, PermissionAttachment permissions) {}
    private final List<Saved> saved = new ArrayList<>();
    private final List<Block> pad = new ArrayList<>();
    private final List<Entity> fixtures = new ArrayList<>();
    private final Deque<Step> steps = new ArrayDeque<>();
    private final List<Entity> summons = new ArrayList<>();
    private BukkitTask task;
    private Player one, two;
    private Location home, site;
    private LivingEntity original, converted, veto;
    private EntityType expecting;
    private Calling calling, secondCalling;
    private boolean interruptCalling, interruptChannels;
    private double donorBefore, recipientBefore;
    private int clock, end, denials, vetoes, hits;
    private String phase = "setup";
    private boolean started, restorePvp;
    private org.bukkit.scoreboard.Team party;
    private double protectedHealth;
    private boolean trackingTether;
    private Player vetoFollow;
    private double tetherBefore, tetherAfter, tetherHeld;
    private final List<Long> tetherCharges = new ArrayList<>();

    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    private boolean local(Player p) {
        return p != null && p.isOnline() && p.getAddress() != null && p.getAddress().getAddress() != null
                && p.getAddress().getAddress().isLoopbackAddress();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        if (sender != Bukkit.getConsoleSender() || args.length != 1 || !"start".equalsIgnoreCase(args[0])) return false;
        if (started) { getLogger().warning("SPIRIT_CHECK already started"); return true; }
        one = Bukkit.getPlayerExact("AuditOne");
        two = Bukkit.getPlayerExact("AuditTwo");
        if (!"127.0.0.1".equals(Bukkit.getIp()) || Bukkit.getOnlineMode() || !local(one) || !local(two)
                || Bukkit.getOnlinePlayers().size() != 2 || one.getWorld() != two.getWorld()) {
            getLogger().warning("SPIRIT_CHECK FAIL requires AuditOne and AuditTwo only, both local and in same world");
            return true;
        }
        started = true;
        getLogger().info("SPIRIT_CHECK START");
        plan();
        task = Bukkit.getScheduler().runTaskTimer(this, this::tick, 1, 1);
        return true;
    }

    private void after(int delay, String name, Runnable action) {
        steps.add(new Step(end += delay, name, action));
    }

    private void tick() {
        try {
            check(++clock <= 1400 && local(one) && local(two) && Bukkit.getOnlinePlayers().size() == 2, "timeout or player change");
            if (clock < steps.element().at()) return;
            Step step = steps.remove();
            phase = step.name();
            step.action().run();
            getLogger().info("SPIRIT_CHECK OK tick=" + clock + " " + phase);
            if (steps.isEmpty()) {
                cleanup();
                getLogger().info("SPIRIT_CHECK PASS");
            }
        } catch (Throwable failure) {
            getLogger().log(Level.SEVERE, "SPIRIT_CHECK FAIL tick=" + clock + " " + phase, failure);
            if (task != null) cleanup();
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void setup() {
        World world = one.getWorld();
        check(world.getPVP() && world.getDifficulty() != Difficulty.PEACEFUL, "enable PvP and non-peaceful difficulty");
        check(Stamina.enabled(), "stock stamina required");
        for (Player p : List.of(one, two)) {
            var bp = BendingPlayer.getBendingPlayer(p);
            check(bp != null && p.getGameMode() == GameMode.SURVIVAL && !p.isDead() && !p.isInsideVehicle()
                    && p.getPassengers().isEmpty() && !p.isInvulnerable(), p.getName() + " needs loaded survival profile");
            var permissions = p.addAttachment(this);
            saved.add(new Saved(p, bp, p.getLocation(), p.getInventory().getHeldItemSlot(), p.getHealth(),
                    List.copyOf(bp.getElements()), new HashMap<>(bp.getAbilities()), p.isSneaking(), permissions));
            permissions.setPermission("bending.stamina.bypass", false);
            for (String name : List.of("Purify","Corrupt","SpiritTether","LightTether","DarkTether","PrimalLink","PrimalLink2",
                    "Calling","EnergyTransfer","Sap","EnergyScreech","Shelter","Shackle","Intoxicate"))
                permissions.setPermission("bending.ability." + name, true);
            for (Element e : List.of(Element.WATER, SpiritElement.NEUTRAL, SpiritElement.LIGHT, SpiritElement.DARK, SpiritElement.PRIMAL))
                bp.addElement(e);
            check(!p.hasPermission("bending.stamina.bypass"), "stamina bypass");
            p.setSneaking(false);
            p.setHealth(20);
        }
        home = new Location(world, one.getLocation().getBlockX() + .5, world.getMaxHeight() - 12, one.getLocation().getBlockZ() + .5);
        site = home.clone().add(0, 0, 3);
        for (int x = -6; x <= 6; x++) for (int z = -4; z <= 7; z++) for (int y = -1; y <= 4; y++)
            check(home.clone().add(x,y,z).getBlock().getType() == Material.AIR, "test space must be air");
        for (int x = -6; x <= 6; x++) for (int z = -4; z <= 7; z++) {
            Block block = home.clone().add(x,-1,z).getBlock();
            block.setType(Material.SEA_LANTERN, false);
            pad.add(block);
        }
        check(one.teleport(home) && two.teleport(home.clone().add(4,0,0)), "test positioning");
    }

    private BendingPlayer bind(Player p, String name, int slot) {
        var bp = BendingPlayer.getBendingPlayer(p);
        p.getInventory().setHeldItemSlot(slot - 1);
        bp.bindAbility(name, slot);
        check(name.equals(bp.getBoundAbilityName()) && bp.canBend(CoreAbility.getAbility(name)),
                "bind or gate " + name + " slot " + slot + " cooldown=" + bp.isOnCooldown(name));
        return bp;
    }

    private void aim(Player p, LivingEntity target) {
        var direction = target.getBoundingBox().getCenter().subtract(p.getEyeLocation().toVector());
        check(p.teleport(p.getLocation().setDirection(direction)), "aim");
    }

    private void up(Player p) {
        var event = new PlayerToggleSneakEvent(p,false);
        Bukkit.getPluginManager().callEvent(event);
        p.setSneaking(false);
        check(!event.isCancelled(), "release vetoed");
    }

    private <T extends Mob> T mob(Class<T> type) {
        T mob = site.getWorld().spawn(site, type, m -> {
            m.setAI(false);
            m.setPersistent(false);
            m.setSilent(true);
            m.setCanPickupItems(false);
            if (m instanceof Ageable adult) adult.setAdult();
            if (m.getEquipment() != null) m.getEquipment().clear();
        });
        fixtures.add(mob);
        check(mob.isValid(), "fixture spawn " + type);
        return mob;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void replacement(CreatureSpawnEvent event) {
        if (expecting != null && event.getEntityType() == expecting && event.getLocation().getWorld() == site.getWorld()
                && event.getLocation().distanceSquared(site) < .1) {
            converted = event.getEntity();
            fixtures.add(converted);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(AbilityDamageEntityEvent event) {
        if (event.getEntity() == veto && event.getAbility().getName().equals("Corrupt")) {
            event.setCancelled(true);
            vetoes++;
        }
        if (event.getAbility() == calling && event.getEntity() == original) hits++;
    }

    private void immediateShelter() {
        Location outside = two.getLocation();
        try {
            bind(one, "Shelter", 5);
            one.setSneaking(true);
            var shield = new Shelter(one, Shelter.ShelterType.SHIFT);
            check(shield.isStarted() && !shield.isRemoved() && !Shelter.blocksAttack(shield, one.getEyeLocation(), false),
                    "Shelter blocked its own caster or failed to start");
            check(two.teleport(home.clone().add(.8, 0, 0)), "nearby caster positioning");
            aim(two, one);
            var bp = bind(two, "Shackle", 4);
            var shackle = new Shackle(two);
            check(shackle.isStarted() && !shackle.isRemoved() && !Shelter.blocksAttack(shackle, outside, false),
                    "Shackle refused or Shelter reached outside its radius");
            // Progress synchronously, before the next generic collision pass can intervene.
            shackle.progress();
            check(shackle.isRemoved() && bp.isOnCooldown("Shackle"), "Shelter missed the first paid Shackle step");

            bind(two, "Intoxicate", 5);
            two.setSneaking(true);
            aim(two, one);
            double health = two.getHealth(), stamina = Stamina.remaining(two);
            var pulse = new Intoxicate(two);
            check(pulse.isStarted() && !pulse.isRemoved(), "Intoxicate refused");
            pulse.progress();
            check(!pulse.isRemoved() && !pulse.isCollidable() && two.getHealth() == health && Stamina.remaining(two) == stamina
                    && !one.hasPotionEffect(PotionEffectType.WITHER), "blocked pulse charged, hit or closed the channel");
            one.setSneaking(false);
            check(!Shelter.blocksAttack(pulse, one.getEyeLocation(), false), "released Shelter still intercepted");
            pulse.remove();
            check(!bp.isOnCooldown("Intoxicate"), "blocked first pulse started recovery");
        } finally {
            for (var pulse : List.copyOf(CoreAbility.getAbilities(two, Intoxicate.class))) pulse.remove();
            for (var shackle : List.copyOf(CoreAbility.getAbilities(two, Shackle.class))) shackle.remove();
            for (var shield : List.copyOf(CoreAbility.getAbilities(one, Shelter.class))) shield.remove();
            one.setSneaking(false);
            two.setSneaking(false);
            check(two.teleport(outside), "restore caster position");
        }
    }

    private void conversion(boolean purify, int slot, boolean fallback) {
        String name = purify ? "Purify" : "Corrupt";
        after(12, name + " acquire slot " + slot, () -> {
            original = purify ? mob(Husk.class) : mob(Chicken.class);
            if (fallback && purify) original.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
            if (fallback && !purify) original.addScoreboardTag("audit-preserve");
            var bp = bind(one, name, slot);
            one.setSneaking(true);
            aim(one, original);
            if (purify && !fallback) {
                try {
                    RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
                        if (p != one || at.getBlockZ() != site.getBlockZ()) return false;
                        denials++;
                        return true;
                    });
                    Abilities.sneak(one, bp);
                    check(denials > 0 && !CoreAbility.hasAbility(one, CoreAbility.getAbility(name).getClass())
                            && !bp.isOnCooldown(name), "protected acquisition");
                } finally { RegionProtection.unloadPlugin(this); }
            }
            Abilities.sneak(one, bp);
            check(CoreAbility.hasAbility(one, CoreAbility.getAbility(name).getClass()), "no active " + name);
        });
        after(124, name + (fallback ? " fallback " : " replacement ") + slot, () -> {
            var bp = BendingPlayer.getBendingPlayer(one);
            double before = Stamina.remaining(one), health = original.getHealth();
            check(original.isValid() && !bp.isOnCooldown(name), "premature commit");
            converted = null;
            expecting = purify ? EntityType.CHICKEN : EntityType.HUSK;
            if (fallback && !purify) veto = original;
            try { up(one); } finally { expecting = null; veto = null; }
            double paid = before - Stamina.remaining(one);
            check(bp.isOnCooldown(name) && Math.abs(paid - (purify ? 24 : 32)) < 1e-6,
                    "wrong commit payment " + paid + " or missing cooldown");
            check(!CoreAbility.hasAbility(one, CoreAbility.getAbility(name).getClass()), "gesture still active");
            if (fallback) {
                check(converted == null && original.isValid(), "lost protected original");
                if (purify) check(original.getEquipment().getHelmet() != null
                        && original.getEquipment().getHelmet().getType() == Material.IRON_HELMET
                        && original.hasPotionEffect(PotionEffectType.SPEED), "lost armor or missing Purify buff");
                else check(vetoes == 1 && original.getHealth() == health && !original.hasPotionEffect(PotionEffectType.SLOWNESS),
                        "canceled damage or slowness leaked");
                original.remove();
            } else {
                check(!original.isValid() && converted != null && converted.isValid(), "missing replacement");
                converted.remove();
            }
        });
    }

    private void supportChecks(Player caster, Player host) {
        after(3, "PvP disabled at contact", () -> {
            check(caster.getHealth() == 20, "a friendly hit was mirrored after PvP was re-enabled");
            party = Bukkit.getScoreboardManager().getMainScoreboard().registerNewTeam("pshTestParty");
            party.setAllowFriendlyFire(false);
            party.addEntry(host.getName());
            party.addEntry(caster.getName());
            protectedHealth = host.getHealth();
            caster.setNoDamageTicks(0);
            caster.damage(4);
            check(caster.getHealth() < 20, "reverse source hit was denied");
        });
        after(3, "team damage and friendly healing", () -> {
            check(host.getHealth() >= protectedHealth, "damage crossed a friendly tether");
            var cord = TetherAbility.sourceOf("SpiritTether", host);
            check(cord != null && cord.healthPartner(caster) == host, "teammate lost the support cord");
            caster.setHealth(12);
            host.setHealth(12);
            var heal = new EntityRegainHealthEvent(host, 3, EntityRegainHealthEvent.RegainReason.CUSTOM);
            Bukkit.getPluginManager().callEvent(heal);
            check(!heal.isCancelled(), "fixture heal denied");
            host.setHealth(host.getHealth() + heal.getAmount());
        });
        after(3, "team mirror settlement", () -> {
            check(caster.getHealth() >= 15 && host.getHealth() >= 15, "friendly healing did not reach both players");
            party.unregister();
            party = null;
        });
    }

    private void verifyLoan(Player host) {
        var bp = BendingPlayer.getBendingPlayer(host);
        var air = CoreAbility.getAbility("AirBlast");
        check(air != null && !bp.hasElement(Element.AIR), "borrower already owns air");
        TrueConnections.clearConnections();
        check(!bp.canBindPreview(air) && !TrueConnections.lendsElement(host, air, false),
                "a preview admitted a new connection");
        check(bp.canBind(air) && bp.canBindPreview(air) && !bp.hasElement(Element.AIR),
                "temporary access to a basic ability was missing or became permanent");
        var permissions = saved.stream().filter(s -> s.player() == host).findFirst().orElseThrow().permissions();
        permissions.setPermission("bending.ability.AirBlast", false);
        try {
            check(!bp.canBind(air), "borrowed access bypassed ability permission");
        } finally {
            permissions.unsetPermission("bending.ability.AirBlast");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void rejectFirstFollow(PlayerTeleportEvent event) {
        if (event.getPlayer() != vetoFollow || event.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN
                || !PrimalConnectionLease.controlsCaster(vetoFollow)) return;
        event.setCancelled(true);
        vetoFollow = null;
    }

    private void links(Player caster, Player host, boolean passenger) {
        String mode = passenger ? "PrimalLink2" : "PrimalLink";
        after(18, mode + " positioning", () -> {
            check(caster.teleport(home) && host.teleport(site), "position participants");
            caster.setHealth(20);
            host.setHealth(20);
            caster.setSneaking(false);
            host.setSneaking(false);
            if (passenger) {
                restorePvp = true;
                home.getWorld().setPVP(false);
                check(!home.getWorld().getPVP(), "could not disable PvP inside the fixture");
            }
        });
        for (int i = 0; i < CORDS.length; i++) {
            String name = CORDS[i];
            int slot = i+3;
            after(5, mode + " prepare " + name, () -> {
                var bp = bind(caster, name, slot);
                caster.setSneaking(true);
                aim(caster, host);
                Abilities.sneak(caster, bp);
                check(CoreAbility.hasAbility(caster, CoreAbility.getAbility(name).getClass()), "no " + name);
                check(TetherAbility.sourceOf(name, host) == null, "premature tether");
            });
            after(33, mode + " charge " + name, () -> {
                var ability = TetherAbility.sourceOf(name, host);
                check(ability != null && ability.getPlayer() == caster, "expected charged " + name);
                up(caster);
                check(TetherAbility.sourceOf(name, host) == ability, "release ended charged tether");
                if (name.equals("SpiritTether")) {
                    check(ability.healthPartner(host) == caster, "no health cord");
                    host.setNoDamageTicks(0);
                    host.damage(4);
                    check(host.getHealth() < 20, "source hit was denied");
                    if (passenger) {
                        // A deferred payout must honor the original PvP state.
                        home.getWorld().setPVP(true);
                        restorePvp = false;
                    }
                }
            });
            if (passenger && i == 0) supportChecks(caster, host);
            if (!passenger && i == 0) after(3, "SpiritTether health mirror", () -> {
                check(caster.getHealth() < 20 && host.getHealth() < 20, "missing mirror");
                getLogger().info("SPIRIT_CHECK health " + caster.getHealth() + " " + host.getHealth());
            });
        }
        after(3, mode + " triple", () -> {
            check(TetherAbility.tripleTargets(caster).contains(host), "triple missing");
            verifyLoan(host);
            check(TrueConnections.awakened(host), "missing awakened presentation");
            var resistance = host.getPotionEffect(PotionEffectType.RESISTANCE);
            check(resistance != null && resistance.getAmplifier() == 0 && resistance.getDuration() > 20
                    && resistance.getDuration() <= 60, "missing tether resistance lease");
            check(displays(Material.ORANGE_CONCRETE) > 0 && displays(Material.CRYING_OBSIDIAN) > 0,
                    "missing joined LightTether or dark cord palette");
            if (passenger) {
                var ceiling = site.clone().add(0, 3, 0).getBlock();
                check(ceiling.getType().isAir(), "expected clear passenger space");
                double before = Stamina.remaining(caster);
                ceiling.setType(Material.STONE, false);
                try {
                    check(!new PrimalLink2(caster).offer(caster) && !PrimalLink2.awaiting(host)
                            && !PrimalLink2.awaiting(caster) && !PrimalConnectionLease.occupied(caster)
                            && Stamina.remaining(caster) == before, "blocked passenger route reserved or charged a link");
                } finally {
                    if (ceiling.getType() == Material.STONE) ceiling.setType(Material.AIR, false);
                }
                check(new PrimalLink2(caster).offer(caster) && PrimalLink2.awaiting(host), "offer rejected");
                check(!PrimalConnectionLease.occupied(caster) && caster.getVehicle() == null, "opened without consent");
                check(!PrimalLink2.reservesAcceptance(host,caster,EquipmentSlot.OFF_HAND), "offhand accepted");
                var vetoed = new PlayerInteractEntityEvent(host,caster,EquipmentSlot.HAND);
                vetoed.setCancelled(true);
                Bukkit.getPluginManager().callEvent(vetoed);
                Bukkit.getPluginManager().callEvent(new PlayerInteractEntityEvent(host, caster, EquipmentSlot.OFF_HAND));
            } else {
                // Refuse the first follow. The scheduled pulse can retry with the same three tethers.
                caster.getInventory().setHeldItemSlot(6);
                vetoFollow = caster;
                try {
                    PrimalLink.pulse();
                    check(vetoFollow == null && !PrimalConnectionLease.occupied(caster)
                            && !PrimalConnectionLease.occupied(host) && TetherAbility.tripleTargets(caster).contains(host),
                            "refused follow lost its tethers or retained the connection");
                } finally {
                    vetoFollow = null;
                }
            }
        });
        if (passenger) after(3, mode + " consent", () -> {
            check(PrimalLink2.awaiting(host) && !PrimalConnectionLease.occupied(caster)
                    && caster.getVehicle() == null, "cancelled consent mounted the caster");
            check(TetherAbility.tripleTargets(caster).contains(host), "cancelled consent lost the tethers");
            var event = new PlayerInteractEntityEvent(host,caster,EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(event);
            check(event.isCancelled() && caster.getVehicle() == null && PrimalLink2.awaiting(host)
                    && !PrimalConnectionLease.occupied(caster), "consent must be consumed and deferred");
        });
        after(8, mode + " active", () -> {
            check(PrimalConnectionLease.controlsCaster(caster) && PrimalConnectionLease.received(host), "missing connection");
            for (String name : CORDS) check(!CoreAbility.hasAbility(caster, CoreAbility.getAbility(name).getClass()),
                    mode + " kept an active " + name);
            check(!host.hasPotionEffect(PotionEffectType.RESISTANCE), mode + " retained tether resistance");
            check(!TrueConnections.lendsElement(host, CoreAbility.getAbility("AirBlast")), "loan leaked into a Primal link");
            check(!TrueConnections.awakened(host), "ordinary glow remained during merge");
            if (passenger) {
                check(CoreAbility.hasAbility(caster,PrimalLink2.class) && caster.getVehicle() == host
                        && host.getPassengers().contains(caster) && !PrimalLink2.awaiting(host), "missing accepted ride");
                check(BendingPlayer.getBendingPlayer(caster).isOnCooldown(mode), "link cooldown");
                var swap = new org.bukkit.event.player.PlayerSwapHandItemsEvent(caster,
                        caster.getInventory().getItemInOffHand(), caster.getInventory().getItemInMainHand());
                Bukkit.getPluginManager().callEvent(swap);
                check(swap.isCancelled() && PrimalConnectionLease.received(host), "concealed caster swapped equipment or presets");
            } else {
                check(CoreAbility.hasAbility(caster,PrimalLink.class) && caster.getVehicle() == null, "unexpected link mode");
            }
            Bukkit.getPluginManager().callEvent(new PlayerToggleSneakEvent(host,true));
        });
        after(5, mode + " detached", () -> {
            check(!PrimalConnectionLease.occupied(caster) && !PrimalConnectionLease.occupied(host)
                    && caster.getVehicle() == null && !host.getPassengers().contains(caster), "stuck lease");
            check(!PrimalLink2.awaiting(host) && !PrimalLink2.awaiting(caster), "stale offer");
            for (String name : CORDS) check(TetherAbility.sourceOf(name,host) == null, "leftover " + name);
            check(!host.hasPotionEffect(PotionEffectType.RESISTANCE), "resistance survived the last link");
            check(displays(Material.ORANGE_CONCRETE) == 0 && displays(Material.CRYING_OBSIDIAN) == 0,
                    "tether displays survived detach");
            check(!BendingPlayer.getBendingPlayer(host).canBind(CoreAbility.getAbility("AirBlast")), "borrowed air survived detach");
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void tetherRecovery(PlayerCooldownChangeEvent event) {
        if (!trackingTether || event.getPlayer() != one || !"SpiritTether".equals(event.getAbility())
                || event.getResult() != PlayerCooldownChangeEvent.Result.ADDED) return;
        var cord = CoreAbility.getAbility(one, SpiritTether.class);
        tetherCharges.add(cord == null ? -1L : cord.getRunningTicks());
        tetherAfter = Stamina.remaining(one);
    }

    private void downAt(LivingEntity target) {
        aim(one, target);
        var event = new PlayerToggleSneakEvent(one, true);
        Bukkit.getPluginManager().callEvent(event);
        check(!event.isCancelled(), "tether input rejected");
        one.setSneaking(true);
    }

    private void retarget() {
        after(45, "tether fresh selection", () -> {
            check(one.teleport(home) && two.teleport(site), "reset partners");
            original = mob(Cow.class);
            check(original.teleport(home.clone().add(3, 0, 0)), "move second target");
            one.setSneaking(false);
            bind(one, "SpiritTether", 3);
            trackingTether = true;
            tetherBefore = Stamina.remaining(one);
            downAt(two);
            check(TetherAbility.reserves(one, "AirBlast"), "windup did not reserve foreign input");
        });
        after(8, "tether early release", () -> {
            up(one);
            check(Stamina.remaining(one) >= tetherBefore, "interrupted tether debited stamina");
            check(!CoreAbility.hasAbility(one, SpiritTether.class) && !TetherAbility.reserves(one, "AirBlast")
                    && tetherCharges.isEmpty() && TetherAbility.healthPartners(one).isEmpty(), "free selection leaked");
        });
        after(4, "tether retry", () -> downAt(two));
        after(28, "initial charge pending", () -> {
            check(TetherAbility.sourceOf("SpiritTether", two) == null && tetherCharges.isEmpty(), "early first charge");
            tetherBefore = Stamina.remaining(one);
            check(tetherBefore == Stamina.maximum(), "expected fully regenerated tether fixture");
        });
        after(5, "initial charge and retarget lock", () -> {
            up(one);
            var formed = TetherAbility.sourceOf("SpiritTether", two);
            check(formed != null && tetherCharges.equals(List.of(30L)), "initial charge tick " + tetherCharges);
            check(Math.abs(tetherBefore - tetherAfter - 60) < 1e-6, "first activation did not debit 60");
            tetherHeld = Stamina.remaining(one);
            downAt(original);
            up(one);
            check(TetherAbility.sourceOf("SpiritTether", two) == formed, "retarget lock lost the existing cord");
        });
        after(11, "same target", () -> {
            check(Math.abs(tetherHeld - Stamina.remaining(one) - 11 * 3.0 / 20) < 1e-6, "held tether upkeep");
            var formed = TetherAbility.sourceOf("SpiritTether", two);
            downAt(two);
            up(one);
            check(formed != null && TetherAbility.sourceOf("SpiritTether", two) == formed
                    && tetherCharges.size() == 1, "same target replaced or recharged");
        });
        after(11, "retarget windup", () -> {
            tetherBefore = Stamina.remaining(one);
            downAt(original);
            check(TetherAbility.sourceOf("SpiritTether", two) == null && TetherAbility.healthPartners(one).isEmpty()
                    && TetherAbility.healthPartners(two).isEmpty() && TetherAbility.reserves(one, "AirBlast"),
                    "old health cord outlived target change");
        });
        after(28, "second charge pending", () -> {
            check(tetherCharges.size() == 1 && TetherAbility.healthPartners(original).isEmpty(), "retarget charged early");
            var pending = CoreAbility.getAbility(one, SpiritTether.class);
            check(pending != null && pending.getRunningTicks() == 28
                    && Math.abs(tetherBefore - Stamina.remaining(one) - 28 * 3.0 / 20) < 1e-6, "retarget windup upkeep");
        });
        after(5, "charged retarget and bind removal", () -> {
            up(one);
            // The manager spends upkeep before progress and advances the tick counter afterward.
            // Inside progress at age 30 the charge has seen ages 0..30. This step is outside
            // progress at age 33 and must account for exactly 33 debits including that one.
            double atCharge = tetherBefore - tetherAfter;
            double afterRelease = tetherBefore - Stamina.remaining(one);
            getLogger().info("SPIRIT_CHECK retarget debit at charge=" + atCharge + " after release=" + afterRelease
                    + " charge ticks=" + tetherCharges);
            check(tetherCharges.equals(List.of(30L, 30L)) && TetherAbility.healthPartners(one).equals(Set.of(original))
                    && TetherAbility.healthPartners(original).equals(Set.of(one)), "retarget tick or recipient " + tetherCharges);
            check(Math.abs(atCharge - 60 - 31 * 3.0 / 20) < 1e-6
                    && Math.abs(afterRelease - 60 - 33 * 3.0 / 20) < 1e-6,
                    "retarget payment and upkeep: " + atCharge + " then " + afterRelease);
            check(BendingPlayer.getBendingPlayer(one).clearBinding(3) && !CoreAbility.hasAbility(one, SpiritTether.class)
                    && TetherAbility.healthPartners(one).isEmpty() && TetherAbility.healthPartners(original).isEmpty(),
                    "removed bind left a health cord");
            trackingTether = false;
            original.remove();
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interruptStart(AbilityStartEvent event) {
        if (interruptCalling && event.getAbility() instanceof Calling cast && cast.getPlayer() == one) one.setHealth(3);
        if (!interruptChannels) return;
        if (event.getAbility() instanceof Sap sap && sap.getPlayer() == two) two.setFoodLevel(12);
        if (event.getAbility() instanceof EnergyScreech cry && cry.getPlayer() == two) two.getInventory().setHeldItemSlot(2);
    }

    private void interruptedChannels() {
        int food = two.getFoodLevel();
        float saturation = two.getSaturation();
        double stamina = Stamina.remaining(two);
        interruptChannels = true;
        two.setSneaking(true);
        try {
            two.setFoodLevel(18);
            var bp = bind(two, "Sap", 4);
            new Sap(two);
            check(two.getFoodLevel() == 12 && !CoreAbility.hasAbility(two, Sap.class)
                    && !bp.isOnCooldown("Sap") && stamina == Stamina.remaining(two), "invalidated Sap charged");
            bind(two, "EnergyScreech", 5);
            new EnergyScreech(two);
            check(two.getInventory().getHeldItemSlot() == 2 && !CoreAbility.hasAbility(two, EnergyScreech.class)
                    && !bp.isOnCooldown("EnergyScreech") && stamina == Stamina.remaining(two), "switched screech charged");
        } finally {
            interruptChannels = false;
            two.setFoodLevel(food);
            two.setSaturation(saturation);
            two.setSneaking(false);
            for (var sap : List.copyOf(CoreAbility.getAbilities(two, Sap.class))) sap.remove();
            for (var cry : List.copyOf(CoreAbility.getAbilities(two, EnergyScreech.class))) cry.remove();
        }
    }

    private void plan() {
        after(20, "fixture", this::setup);
        after(1, "immediate Shelter contact and release", this::immediateShelter);
        conversion(true,1,false);
        conversion(false,9,false);
        conversion(true,9,true);
        conversion(false,1,true);
        after(1, "interrupted Sap and EnergyScreech", this::interruptedChannels);
        after(1, "EnergyTransfer selection", () -> {
            var bp = bind(two, "EnergyTransfer", 6);
            two.setSneaking(true);
            aim(two, one);
            donorBefore = Stamina.remaining(two);
            recipientBefore = Stamina.remaining(one);
            Abilities.sneak(two, bp);
            check(CoreAbility.hasAbility(two, EnergyTransfer.class) && Stamina.remaining(two) == donorBefore
                    && !bp.isOnCooldown("EnergyTransfer"), "premature transfer payment");
        });
        after(6, "EnergyTransfer payment and release", () -> {
            var bp = BendingPlayer.getBendingPlayer(two);
            check(CoreAbility.hasAbility(two, EnergyTransfer.class) && Stamina.remaining(two) < donorBefore
                    && Stamina.remaining(one) > recipientBefore && !bp.isOnCooldown("EnergyTransfer"), "transfer tick");
            up(two);
            check(!CoreAbility.hasAbility(two, EnergyTransfer.class) && bp.isOnCooldown("EnergyTransfer"), "transfer recovery");
        });
        after(4,"Calling accepted swing", () -> {
            original = mob(Cow.class);
            var bp = bind(one,"Calling",2);
            one.setSneaking(true);
            aim(one, original);
            double health = one.getHealth(), stamina = Stamina.remaining(one);
            interruptCalling = true;
            try {
                new Calling(one);
                check(one.getHealth() == 3 && !CoreAbility.hasAbility(one, Calling.class)
                        && !bp.isOnCooldown("Calling") && Stamina.remaining(one) == stamina, "invalidated rift charged");
            } finally {
                interruptCalling = false;
                one.setHealth(health);
            }
            Bukkit.getPluginManager().callEvent(new com.projectsevenhavens.event.PlayerSwingEvent(one));
            calling = CoreAbility.getAbility(one, Calling.class);
            check(calling != null && bp.isOnCooldown("Calling"), "Calling did not open");
            check(one.getHealth() == health - 4 && Math.abs(stamina - Stamina.remaining(one) - 32) < 1e-6, "Calling payment");
            up(one);
        });
        after(8,"Calling windup", () -> {
            check(vexes().isEmpty(), "opened early");
            check(displays(Material.WARPED_STEM) == 16, "portal did not charge after release");
            var bp = BendingPlayer.getBendingPlayer(one);
            bp.removeCooldown("Calling");
            one.setSneaking(true);
            double health = one.getHealth(), stamina = Stamina.remaining(one);
            secondCalling = new Calling(one);
            check(!calling.isRemoved() && secondCalling.isStarted() && !secondCalling.isRemoved()
                    && bp.isOnCooldown("Calling"), "overlapping portal refused after recovery");
            bp.removeCooldown("Calling");
            new Calling(one);
            check(CoreAbility.getAbilities(one, Calling.class).size() == 2 && one.getHealth() == health - 4
                    && Math.abs(stamina - Stamina.remaining(one) - 32) < 1e-6, "duplicate portal in one tick");
            up(one);
        });
        after(6,"Calling last preparation tick", () -> {
            check(calling.getRunningTicks() == 14 && vexes().isEmpty(), "opened before tick 15");
        });
        after(3,"Calling bodies", () -> {
            summons.addAll(vexes());
            check(summons.size() == 3 && summons.stream().allMatch(e -> e.isGlowing() && e.isSilent()
                    && SpiritSummons.marked(e) && Calling.forSummon(e) == calling), "wrong summon lease");
        });
        after(8,"Calling hit", () -> {
            check(hits > 0 && original.getHealth() < 10, "missing attributed hit");
            check(vexes().size() == 6 && displays(Material.WARPED_STEM) == 32, "overlap lost a portal");
            calling.remove();
            var remaining = vexes();
            check(remaining.size() == 3 && displays(Material.WARPED_STEM) == 16
                    && remaining.stream().allMatch(e -> SpiritSummons.marked(e) && Calling.forSummon(e) == secondCalling),
                    "closing one portal removed another's summons");
            summons.addAll(remaining);
            secondCalling.remove();
        });
        after(2,"Calling cleanup", () -> {
            check(displays(Material.WARPED_STEM) == 0, "portal survived removal");
            check(!CoreAbility.hasAbility(one, Calling.class) && vexes().isEmpty()
                    && summons.stream().noneMatch(e -> e.isValid() || SpiritSummons.marked(e)), "summon leaked");
            original.remove();
        });
        links(one,two,false);
        links(two,one,true);
        retarget();
        after(3, "form board labels, toggles, timers and restoration", this::boardForms);
    }

    private String boardSlot(int slot) {
        return two.getScoreboard().getTeam("slot" + slot).getSuffix();
    }

    private void formRows(String... names) {
        for (int slot = 1; slot <= names.length; slot++) {
            String text = ChatColor.stripColor(boardSlot(slot));
            check(names[slot - 1].equals(text.split(" \\[", 2)[0]), "wrong form label " + slot + ": " + text);
        }
        check(boardSlot(8).contains("Slot 8") && boardSlot(9).contains("Slot 9"),
                "ordinary binds leaked into inactive form slots");
    }

    private void toggled(int slot, boolean expected) {
        String label = boardSlot(slot);
        check(label.contains(ChatColor.BOLD.toString()) == expected && label.contains(ChatColor.UNDERLINE.toString()) == expected,
                "form toggle slot " + slot + " expected " + expected + ": " + label);
    }

    private void boardForms() {
        var permissions = saved.stream().filter(s -> s.player() == two).findFirst().orElseThrow().permissions();
        permissions.setPermission("bending.command.board", true);
        permissions.setPermission("bending.ability.LightForm", true);
        permissions.setPermission("bending.ability.SelfScale", true);
        BendingBoardManager.changeWorld(two);
        check(BendingBoardManager.getBoard(two).orElseThrow().isVisible(), "missing form board");
        two.setSneaking(false);
        bind(two, "LightForm", 8);
        var bp = bind(two, "SelfScale", 9);
        var ordinary = Map.copyOf(bp.getAbilities());
        var scale = new SelfScale(two);
        try {
            check(SelfScale.ownsModeInput(two) && ordinary.equals(bp.getAbilities()), "SelfScale changed binds or failed");
            check(com.projectsevenhavens.BendingListener.spiritInputReserved(two, "RaiseEarth"),
                    "SelfScale allowed an underlying recipe or selection");
            formRows("Huge", "Jump", "Break", "Synergize", "EnergyRelease", "Tiny", "Exit");
            toggled(4, false);
            bp.addCooldown("SelfScaleJump", 5_000L);
            bp.addCooldown("SelfScaleRelease", 7_000L);
            check(boardSlot(2).contains("[Jump ") && boardSlot(5).contains("[Energy Release ")
                    && !boardSlot(3).contains("[") && !boardSlot(2).contains(ChatColor.STRIKETHROUGH.toString()),
                    "child timer struck through or spilled onto another mode");
            bp.removeCooldown("SelfScaleJump");
            check(!boardSlot(2).contains("[") && boardSlot(5).contains("[Energy Release "), "lost independent form timer");
        } finally {
            bp.removeCooldown("SelfScaleJump");
            bp.removeCooldown("SelfScaleRelease");
            scale.remove();
        }
        check(two.getInventory().getHeldItemSlot() == 8 && ordinary.equals(bp.getAbilities())
                && boardSlot(9).contains("SelfScale"), "SelfScale did not restore the board");
        two.getInventory().setHeldItemSlot(7);
        var light = new LightForm(two);
        try {
            check(LightForm.ownsModeInput(two) && ordinary.equals(bp.getAbilities()) && !bp.isOnCooldown("LightForm"),
                    "LightForm changed binds, failed, or started recovery before exit");
            check(com.projectsevenhavens.BendingListener.spiritInputReserved(two, "WaterSpout"),
                    "LightForm allowed an underlying recipe or selection");
            formRows("Shower", "Armor", "Attack", "Hover", "Float", "Shoot", "Exit");
            toggled(1, false);
            Bukkit.getPluginManager().callEvent(new PlayerAnimationEvent(two, PlayerAnimationType.ARM_SWING));
            toggled(1, true);
            two.getInventory().setHeldItemSlot(1);
            BendingBoardManager.updateModeSlots(two);
            toggled(1, true);
            toggled(2, false);
            two.getInventory().setHeldItemSlot(0);
            Bukkit.getPluginManager().callEvent(new PlayerAnimationEvent(two, PlayerAnimationType.ARM_SWING));
            toggled(1, false);
            check(bp.isOnCooldown("LightFormFragment0") && !boardSlot(1).contains("Fragment"),
                    "fragment recovery confused with a mode cooldown");
        } finally {
            light.remove();
        }
        check(two.getInventory().getHeldItemSlot() == 7 && ordinary.equals(bp.getAbilities()) && bp.isOnCooldown("LightForm")
                && boardSlot(8).contains("LightForm") && boardSlot(8).contains("Fragment 1")
                && boardSlot(9).contains("SelfScale"), "LightForm did not restore the board and fragment timer");
    }

    private long displays(Material material) {
        return home.getWorld().getNearbyEntities(home,10,8,10).stream()
                .filter(entity -> entity instanceof BlockDisplay display && display.isValid()
                        && display.getBlock().getMaterial() == material).count();
    }

    private List<Entity> vexes() {
        return home.getWorld().getNearbyEntities(home,10,8,10).stream().filter(Vex.class::isInstance).toList();
    }

    private void cleanup() {
        if (task != null) { task.cancel(); task = null; }
        if (restorePvp) home.getWorld().setPVP(true);
        if (party != null) { party.unregister(); party = null; }
        RegionProtection.unloadPlugin(this);
        if (calling != null && !calling.isRemoved()) calling.remove();
        if (secondCalling != null && !secondCalling.isRemoved()) secondCalling.remove();
        var transfer = CoreAbility.getAbility(two, EnergyTransfer.class);
        if (transfer != null) transfer.remove();
        for (Entity e : fixtures) if (e.isValid()) e.remove();
        boolean returned = true;
        for (Saved state : saved) {
            var p = state.player();
            SpiritConversion.leave(p);
            PrimalConnectionLease.cancelFor(p);
            TetherAbility.endOwned(p);
            state.profile().setAbilities(state.binds());
            state.profile().getElements().retainAll(state.elements());
            state.permissions().remove();
            if (!p.isOnline() || p.isDead()) { returned = false; continue; }
            p.setSneaking(state.sneak());
            p.getInventory().setHeldItemSlot(state.slot());
            p.setHealth(state.health());
            returned &= p.teleport(state.at());
        }
        check(returned, "could not return both clients, leaving disposable platform in place");
        for (Block block : pad) if (block.getType() == Material.SEA_LANTERN) block.setType(Material.AIR, false);
        saved.clear();
        pad.clear();
    }

    @Override public void onDisable() {
        if (task != null) cleanup();
    }
}
