package checks;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.event.PlayerCooldownChangeEvent;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.SpiritBeam;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.dark.DarkBeam;
import com.projectsevenhavens.spirit.ability.dark.DarkBeamCharge;
import com.projectsevenhavens.spirit.ability.dark.Intoxicate;
import com.projectsevenhavens.spirit.ability.dark.Sap;
import com.projectsevenhavens.spirit.ability.dark.Shadow;
import com.projectsevenhavens.spirit.ability.dark.Shackle;
import com.projectsevenhavens.spirit.ability.dark.Strike;
import com.projectsevenhavens.spirit.ability.light.Alleviate;
import com.projectsevenhavens.spirit.ability.light.EnergyTransfer;
import com.projectsevenhavens.spirit.ability.light.Enlightenment;
import com.projectsevenhavens.spirit.ability.light.LightBeam;
import com.projectsevenhavens.spirit.ability.light.LightBeamCharge;
import com.projectsevenhavens.spirit.ability.light.LightForm;
import com.projectsevenhavens.spirit.ability.light.LightBarrier;
import com.projectsevenhavens.object.Preset;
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
import com.projectsevenhavens.spirit.utilities.SpiritConcealment;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.util.ClickType;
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
import org.bukkit.util.Vector;
import org.joml.Vector3f;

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
    private int pursuitTicks, secondHits;
    private String phase = "setup";
    private boolean started, restorePvp;
    private org.bukkit.scoreboard.Team party;
    private double protectedHealth;
    private boolean trackingTether;
    private Player vetoFollow;
    private Player preparingTriple;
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
            check(++clock <= 1730 && local(one) && local(two) && Bukkit.getOnlinePlayers().size() == 2, "timeout or player change");
            if (clock - pursuitTicks < steps.element().at()) return;
            if ("Calling hit".equals(steps.element().name())) {
                phase = "Calling hit";
                // Validate both portals at the original deadline, even when native Vex pursuit takes longer.
                var active = vexes();
                check(active.size() == 6 && displays(Material.WARPED_STEM) == 32, "overlap lost a portal");
                boolean hit = hits > 0 && original.getHealth() < 10;
                if (pursuitTicks % 5 == 0 || hit) {
                    long focused = active.stream().filter(e -> Calling.forSummon(e) == calling
                            && e instanceof Mob mob && mob.getTarget() == original).count();
                    getLogger().info("SPIRIT_PURSUIT tick=" + clock + " extra=" + pursuitTicks
                            + " firstHits=" + hits + " secondHits=" + secondHits
                            + " hp=" + original.getHealth() + " focused=" + focused);
                }
                if (!hit && pursuitTicks < 60 && original.isValid() && !original.isDead()) {
                    pursuitTicks++;
                    return;
                }
            }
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
            for (String name : List.of("Purify","Corrupt","LightBarrier","Strike","Shadow","DarkAgility","Lumen","SpiritTether","LightTether","DarkTether","PrimalLink","PrimalLink2",
                    "Calling","EnergyTransfer","Sap","EnergyScreech","Shelter","Shackle","Intoxicate",
                    "Alleviate","Enlightenment","LightBeam","LightBeamCharge","DarkBeam","DarkBeamCharge"))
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
        if (event.getAbility() == secondCalling && event.getEntity() == original) secondHits++;
        if (event.getAbility() == activeBeam && event.getEntity() == original) beamHits++;
    }

    private void radiantRecipe() {
        var combo = ComboManager.getComboAbilities().get("RadiantCorruption");
        check(CoreAbility.getAbility("LuminousCorruption") == null, "retired LuminousCorruption still registered");
        check(combo != null && combo.getAbilities().stream().allMatch(step -> "Lumen".equals(step.getAbilityName()))
                && combo.getAbilities().stream().map(step -> step.getClickType()).toList()
                .equals(List.of(ClickType.LEFT_CLICK, ClickType.LEFT_CLICK, ClickType.SHIFT_DOWN, ClickType.SHIFT_UP)),
                "RadiantCorruption should use two Lumen punches and a Lumen sneak tap");
    }

    private List<BlockDisplay> renderParts(CoreAbility cast, SpiritPalette palette) {
        var world = home.getWorld();
        var existing = new HashSet<>(world.getEntitiesByClass(BlockDisplay.class));
        cast.progress();
        var parts = world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && !existing.contains(d)).toList();
        var materials = Set.of(palette.core, palette.body, palette.accent);
        check(!cast.isRemoved() && parts.size() >= 2 && parts.stream().allMatch(d -> !d.isPersistent()
                && materials.contains(d.getBlock().getMaterial()) && d.getBrightness() != null
                && d.getBrightness().getBlockLight() == palette.brightness.getBlockLight()),
                cast.getName() + " missing, persistent or wrong-palette displays, count=" + parts.size());
        return parts;
    }

    private void cancelCharge(String name, Class<? extends CoreAbility> type, SpiritPalette palette) {
        var bp = bind(one, name, 8);
        double health = one.getHealth();
        try {
            if (type == Alleviate.class) one.setHealth(health - 2);
            one.setSneaking(true);
            Abilities.sneak(one, bp);
            var cast = CoreAbility.getAbility(one, type);
            check(cast != null && cast.isStarted(), name + " did not start");
            var parts = renderParts(cast, palette);
            one.setSneaking(false);
            cast.progress();
            check(cast.isRemoved() && parts.stream().noneMatch(Entity::isValid), name + " leaked on early release");
        } finally {
            var active = CoreAbility.getAbility(one, type);
            if (active != null) active.remove();
            one.setSneaking(false);
            if (type == Alleviate.class) one.setHealth(health);
        }
    }

    private void immediateShelter() {
        Location outside = two.getLocation();
        try {
            bind(one, "Shelter", 5);
            one.setSneaking(true);
            var shield = new Shelter(one, Shelter.ShelterType.SHIFT);
            check(shield.isStarted() && !shield.isRemoved() && !Shelter.blocksAttack(shield, one.getEyeLocation(), false),
                    "Shelter blocked its own caster or failed to start");
            var shell = renderParts(shield, SpiritPalette.LIGHT);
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
            if (!shield.isRemoved()) shield.progress();
            check(shield.isRemoved() && shell.stream().noneMatch(Entity::isValid), "Shelter leaked after release");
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
            if (fallback && !purify) check(original.addScoreboardTag("audit-preserve"), "failed to tag chicken");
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
        after(purify ? 145 : 154, name + (fallback ? " fallback " : " replacement ") + slot, () -> {
            var bp = BendingPlayer.getBendingPlayer(one);
            double before = Stamina.remaining(one), health = original.getHealth();
            check(original.isValid() && !bp.isOnCooldown(name), "premature commit");
            converted = null;
            expecting = purify ? EntityType.CHICKEN : EntityType.HUSK;
            if (fallback && !purify) {
                check(original.getScoreboardTags().contains("audit-preserve"), "chicken lost tag before release");
                veto = original;
            }
            try { up(one); } finally { expecting = null; veto = null; }
            double paid = before - Stamina.remaining(one);
            check(bp.isOnCooldown(name) && Math.abs(paid - (purify ? 24 : 32)) < 1e-6,
                    "wrong commit payment " + paid + " or missing cooldown");
            check(!CoreAbility.hasAbility(one, CoreAbility.getAbility(name).getClass()), "gesture still active");
            if (fallback) {
                getLogger().info("SPIRIT_FALLBACK " + name + " converted=" + (converted != null)
                        + " valid=" + original.isValid() + " dead=" + original.isDead()
                        + " before=" + health + " after=" + original.getHealth() + " vetoes=" + vetoes
                        + " tagged=" + original.getScoreboardTags().contains("audit-preserve"));
                check(converted == null, "unexpected replacement of protected original");
                check(original.isValid(), "lost protected original");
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
        int[] lastResistance = {0};
        after(18, mode + " positioning", () -> {
            check(caster.teleport(home) && host.teleport(site), "position participants");
            preparingTriple = caster;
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
                // Payment at age 30 starts a new tip at the caster. It travels .45 blocks/tick.
                check(CoreAbility.hasAbility(caster, CoreAbility.getAbility(name).getClass())
                        && !TetherAbility.reserves(caster, "AirBlast") && TetherAbility.sourceOf(name, host) == null,
                        "expected paid tether still in flight " + name);
            });
            after(5, mode + " contact " + name, () -> {
                var ability = TetherAbility.sourceOf(name, host);
                check(ability != null && ability.getPlayer() == caster, "expected connected " + name);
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
        // DarkTether grants resistance on its fifth connected tick, counted from arrival.
        after(5, mode + " triple", () -> {
            getLogger().info("SPIRIT_TRIPLE tick=" + clock + " follow=" + CoreAbility.hasAbility(caster, PrimalLink.class)
                    + " controls=" + PrimalConnectionLease.controlsCaster(caster)
                    + " received=" + PrimalConnectionLease.received(host) + " mode=" + caster.getGameMode()
                    + " triple=" + TetherAbility.tripleTargets(caster).contains(host)
                    + " cords=" + java.util.Arrays.stream(CORDS).filter(n -> TetherAbility.sourceOf(n, host) != null).toList());
            check(TetherAbility.tripleTargets(caster).contains(host), "triple missing");
            verifyLoan(host);
            check(TrueConnections.awakened(host), "missing awakened presentation");
            var resistance = host.getPotionEffect(PotionEffectType.RESISTANCE);
            check(resistance != null && resistance.getAmplifier() == 0 && resistance.getDuration() > 20
                    && resistance.getDuration() <= 60, "missing tether resistance lease");
            lastResistance[0] = resistance.getDuration();
            check(displays(Material.OCHRE_FROGLIGHT) > 0 && displays(Material.CRYING_OBSIDIAN) > 0
                    && displays(Material.WARPED_STEM) > 0, "missing gold LightTether, dark or neutral cord");
            for (var cord : cords()) {
                Material material = cord.getBlock().getMaterial();
                int expectedColor = switch (material) {
                    case OCHRE_FROGLIGHT, PEARLESCENT_FROGLIGHT -> 0xffdf8a;
                    case CRYING_OBSIDIAN, OBSIDIAN, AMETHYST_BLOCK -> 0x7d4bd2;
                    case WARPED_STEM, PRISMARINE_BRICKS, DIAMOND_BLOCK -> 0x4bafff;
                    default -> throw new AssertionError("unexpected tether material " + material);
                };
                check(cord.getGlowColorOverride()!=null && cord.getGlowColorOverride().asRGB()==expectedColor,
                        "wrong glow for " + material);
            }
            preparingTriple = null;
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
            var remaining = host.getPotionEffect(PotionEffectType.RESISTANCE);
            check(remaining == null || remaining.getAmplifier() == 0 && remaining.getDuration() > 0
                    && remaining.getDuration() < lastResistance[0], mode + " refreshed tether resistance");
            lastResistance[0] = remaining == null ? 0 : remaining.getDuration();
            check(!TrueConnections.lendsElement(host, CoreAbility.getAbility("AirBlast")), "loan leaked into a Primal link");
            check(!TrueConnections.awakened(host), "ordinary glow remained during merge");
            if (passenger) {
                check(CoreAbility.hasAbility(caster,PrimalLink2.class) && caster.getVehicle() == host
                        && host.getPassengers().contains(caster) && !PrimalLink2.awaiting(host), "missing accepted ride");
                check(!BendingPlayer.getBendingPlayer(caster).isOnCooldown(mode), "passenger cooldown before exit");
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
            if (passenger) check(BendingPlayer.getBendingPlayer(caster).isOnCooldown(mode), "no cooldown after exit");
            var remaining = host.getPotionEffect(PotionEffectType.RESISTANCE);
            check(remaining == null || remaining.getAmplifier() == 0 && remaining.getDuration() > 0
                    && remaining.getDuration() < lastResistance[0], "detached tether refreshed resistance");
            check(cords().isEmpty() && displays(Material.OCHRE_FROGLIGHT) == 0 && displays(Material.CRYING_OBSIDIAN) == 0,
                    "tether displays survived detach");
            check(!BendingPlayer.getBendingPlayer(host).canBind(CoreAbility.getAbility("AirBlast")), "borrowed air survived detach");
        });
        after(55, mode + " resistance expiry", () ->
                check(!host.hasPotionEffect(PotionEffectType.RESISTANCE), "resistance survived 60 ticks after link"));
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
        after(5, "initial charge and release during travel", () -> {
            up(one);
            check(CoreAbility.hasAbility(one, SpiritTether.class) && tetherCharges.equals(List.of(30L)),
                    "initial charge tick " + tetherCharges);
            check(TetherAbility.sourceOf("SpiritTether", two) == null && TetherAbility.healthPartners(one).isEmpty(),
                    "health linked before the first tip arrived");
            check(Math.abs(tetherBefore - tetherAfter - 60) < 1e-6, "first activation did not debit 60");
        });
        after(5, "initial contact and retarget lock", () -> {
            var formed = TetherAbility.sourceOf("SpiritTether", two);
            check(formed != null && formed.healthPartner(one) == two, "first tip did not connect");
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
        after(5, "charged retarget in flight", () -> {
            up(one);
            // The manager spends upkeep before progress and advances the tick counter afterward.
            // Inside progress at age 30 the charge has seen ages 0..30. This step is outside
            // progress at age 33 and must account for exactly 33 debits including that one.
            double atCharge = tetherBefore - tetherAfter;
            double afterRelease = tetherBefore - Stamina.remaining(one);
            getLogger().info("SPIRIT_CHECK retarget debit at charge=" + atCharge + " after release=" + afterRelease
                    + " charge ticks=" + tetherCharges);
            check(tetherCharges.equals(List.of(30L, 30L)) && CoreAbility.hasAbility(one, SpiritTether.class)
                    && TetherAbility.healthPartners(one).isEmpty() && TetherAbility.healthPartners(original).isEmpty(),
                    "retarget tick or premature link " + tetherCharges);
            check(Math.abs(atCharge - 60 - 31 * 3.0 / 20) < 1e-6
                    && Math.abs(afterRelease - 60 - 33 * 3.0 / 20) < 1e-6,
                    "retarget payment and upkeep: " + atCharge + " then " + afterRelease);
        });
        after(5, "retarget contact and bind removal", () -> {
            check(TetherAbility.healthPartners(one).equals(Set.of(original))
                    && TetherAbility.healthPartners(original).equals(Set.of(one)), "wrong retarget recipient");
            check(BendingPlayer.getBendingPlayer(one).clearBinding(3) && !CoreAbility.hasAbility(one, SpiritTether.class)
                    && TetherAbility.healthPartners(one).isEmpty() && TetherAbility.healthPartners(original).isEmpty(),
                    "removed bind left a health cord");
            trackingTether = false;
            original.remove();
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interruptStart(AbilityStartEvent event) {
        // Isolate only automatic follow while the fixture inspects the three original tethers.
        if (preparingTriple != null && event.getAbility().getClass() == PrimalLink.class
                && event.getAbility().getPlayer() == preparingTriple) {
            event.setCancelled(true);
            return;
        }
        if (event.getAbility() instanceof PrimalLink link)
            getLogger().info("SPIRIT_LINK_START tick=" + clock + " mode=" + link.getName()
                    + " tripleCount=" + TetherAbility.tripleTargets(link.getPlayer()).size());
        if (interruptCalling && event.getAbility() instanceof Calling cast && cast.getPlayer() == one) one.setHealth(3);
        if (!interruptChannels) return;
        if (event.getAbility() instanceof Sap sap && sap.getPlayer() == two) two.setFoodLevel(12);
        if (event.getAbility() instanceof EnergyScreech cry && cry.getPlayer() == two) two.getInventory().setHeldItemSlot(2);
    }

    private void interruptedShadow() {
        var bp = bind(two, "Shadow", 4);
        check(one.canSee(two) && !two.hasPotionEffect(PotionEffectType.INVISIBILITY), "Shadow needs a visible caster");
        boolean[] interrupted = {false};
        var other = new SpiritConcealment();
        two.setSneaking(true);
        var shadow = new Shadow(two);
        try {
            shadow.progress();
            check(shadow.isShadow && !one.canSee(two) && two.hasPotionEffect(PotionEffectType.INVISIBILITY),
                    "Shadow did not conceal its caster");
            other.maintain(two);
            other.release(two);
            check(!one.canSee(two), "overlapping hide released Shadow's claim");
            // End the exact cast inside its live check, without vetoing the region.
            RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
                if (p == two && ability == shadow && !interrupted[0]) {
                    interrupted[0] = true;
                    shadow.remove();
                }
                return false;
            });
            shadow.progress();
            check(interrupted[0] && shadow.isRemoved() && !shadow.isShadow && bp.isOnCooldown("Shadow")
                    && !CoreAbility.hasAbility(two, Shadow.class), "interrupted Shadow resumed or skipped recovery");
            check(one.canSee(two) && !two.hasPotionEffect(PotionEffectType.INVISIBILITY),
                    "interrupted Shadow left its caster hidden");
            other.maintain(two);
            check(one.canSee(two), "a released concealment hid its caster again");
        } finally {
            RegionProtection.unloadPlugin(this);
            other.release(two);
            shadow.remove();
            two.setSneaking(false);
        }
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

    private List<BlockDisplay> strikeLinks() {
        return home.getWorld().getEntitiesByClass(BlockDisplay.class).stream().filter(BlockDisplay::isValid)
                .sorted(Comparator.comparingInt(Entity::getEntityId)).toList();
    }

    private Vector strikeTip(List<BlockDisplay> links) {
        check(!links.isEmpty() && two.getBoundingBox().contains(face(links.getFirst(), 0)), "Strike base detached");
        Vector tip = null;
        for (int i = 0; i < links.size(); i++) {
            var link = links.get(i);
            check(link.getBlock().getMaterial() == SpiritPalette.DARK.segment(i) && !link.isPersistent()
                    && link.getInterpolationDuration() == 3 && link.getTeleportDuration() == 3,
                    "changed Strike appearance or timing");
            if (link.getTransformation().getScale().z() == 0) {
                check(tip != null && link.getLocation().toVector().distance(tip) < .02, "unfolded away from tip");
                continue;
            }
            if (tip != null) check(face(link, 0).distance(tip) < .035, "Strike gap before link " + i);
            tip = face(link, 1);
        }
        check(tip != null, "invisible Strike");
        return tip;
    }

    private void extendingStrike() {
        after(1, "Strike free reach", () -> {
            check(two.teleport(home.clone().add(4, 0, 0)), "clear Strike lane");
            bind(two, "Strike", 4);
            var shot = new Strike(two);
            check(shot.isStarted() && !shot.isCollidable(), "Strike committed before acquiring a target");
        });
        var opening = new ArrayList<BlockDisplay>();
        var starts = new ArrayList<Vector>();
        after(4, "Strike folds its next links at the tip", () -> {
            opening.addAll(strikeLinks());
            var tip = strikeTip(opening);
            long folded = opening.stream().filter(d -> d.getTransformation().getScale().z() == 0).count();
            check(folded == 3 && opening.size() > folded + 1, "Strike expected three folded links, got " + folded);
            for (var link : opening) starts.add(link.getLocation().toVector());
            check(tip.getZ() > home.getZ() + 2, "short Strike");
        });
        after(2, "Strike stays connected between samples", () -> {
            check(strikeLinks().equals(opening) && opening.getLast().getTransformation().getScale().z() == 0,
                    "Strike spawned in front of the extending tip");
        });
        after(1, "Strike extends from the tip without sliding the base", () -> {
            var links = strikeLinks();
            var tip = strikeTip(links);
            check(links.containsAll(opening) && opening.getLast().getTransformation().getScale().z() > 0
                    && tip.getZ() > home.getZ() + 3.8, "Strike replaced its tip instead of extending it");
            for (int i = 0; i < 3; i++)
                check(starts.get(i).distance(opening.get(i).getLocation().toVector()) < .001, "base moved " + i);
        });
        after(2, "Strike turn", () -> {
            var at = two.getLocation();
            at.setYaw(-90);
            check(two.teleport(at), "Strike turn refused");
        });
        after(1, "Strike bends through a turn", () -> {
            var tip = strikeTip(strikeLinks()).subtract(two.getLocation().toVector());
            check(tip.getX() > .25 && tip.getZ() > 1, "Strike snapped straight or ignored the turn " + tip);
        });
        after(6, "Strike straightens and clears the whole cord", () -> {
            var links = strikeLinks();
            var tip = strikeTip(links).subtract(two.getLocation().toVector());
            var shot = CoreAbility.getAbility(two, Strike.class);
            check(shot != null && !shot.isCollidable() && tip.getX() > 8 && Math.abs(tip.getZ()) < .05,
                    "Strike did not settle on the new heading " + tip);
            shot.remove();
            check(links.stream().noneMatch(Entity::isValid) && !BendingPlayer.getBendingPlayer(two).isOnCooldown("Strike"),
                    "missed Strike left links or charged cooldown");
            check(two.teleport(home.clone().add(4, 0, 0)), "restore Strike lane");
        });
    }

    private void plan() {
        after(20, "fixture", this::setup);
        after(1, "Lumen-only RadiantCorruption recipe", this::radiantRecipe);
        after(1, "Shadow interruption and overlapping concealment cleanup", this::interruptedShadow);
        after(1, "Spirit charge displays and cancellation", () -> {
            cancelCharge("LightBeam", LightBeamCharge.class, SpiritPalette.LIGHT);
            cancelCharge("DarkBeam", DarkBeamCharge.class, SpiritPalette.DARK);
            cancelCharge("Enlightenment", Enlightenment.class, SpiritPalette.LIGHT);
            cancelCharge("Alleviate", Alleviate.class, SpiritPalette.LIGHT);
        });
        after(1, "immediate Shelter contact and release", this::immediateShelter);
        after(1, "Shackle display reaches its moving tip", () -> {
            var bp = BendingPlayer.getBendingPlayer(two);
            bp.removeCooldown("Shackle");
            bind(two, "Shackle", 4);
            aim(two, one);
            var shot = new Shackle(two);
            check(shot.isStarted() && !shot.isRemoved(), "open Shackle refused");
            shot.progress();
            var links = home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                    .filter(d -> d.isValid() && d.getTransformation().getScale().x() == .12f).toList();
            check(links.stream().anyMatch(d -> two.getBoundingBox().contains(d.getLocation().toVector()))
                    && links.stream().anyMatch(d -> d.getLocation().add(d.getLocation().getDirection()
                            .multiply(d.getTransformation().getScale().z())).distance(shot.getLocation()) < .04),
                    "Shackle rope detached at launch or tip");
        });
        after(7, "Shackle captures with coils and clears both strands", () -> {
            var shot = CoreAbility.getAbility(two, Shackle.class);
            var parts = home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                    .filter(BlockDisplay::isValid).toList();
            check(shot != null && parts.stream().anyMatch(d -> d.getTransformation().getScale().x() == .12f)
                    && parts.stream().filter(d -> d.getTransformation().getScale().x() == .075f
                            && d.getLocation().distance(one.getLocation()) < 1).count() >= 3, "missing Shackle coils");
            shot.remove();
            check(parts.stream().noneMatch(Entity::isValid), "Shackle displays survived release");
        });
        extendingStrike();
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
            check(original.teleport(home.clone().add(0, 0, 6)), "position Calling target for native pursuit");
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
        after(3, "form board labels, toggles and timers", this::boardForms);
        after(4, "LightForm cannot reuse returning Shower clusters", () -> {
            var bp = BendingPlayer.getBendingPlayer(two);
            clusters(2, 2);
            formPunch(1);
            toggled(1, false);
            check(bp.isOnCooldown("LightFormFragment0") && !boardSlot(1).contains("Fragment"),
                    "fragment recovery confused with a mode cooldown");
            formPunch(2);
            toggled(2, true);
            formPunch(3);
            toggled(3, false);
        });
        after(5, "LightForm reuses both returned clusters before the old timer", () -> {
            var bp = BendingPlayer.getBendingPlayer(two);
            clusters(2, 2);
            check(!bp.isOnCooldown("LightFormFragment0") && !bp.isOnCooldown("LightFormFragment1"),
                    "returned Shower clusters still cooling down");
            Location forward = site.clone();
            forward.setYaw(0);
            forward.setPitch(0);
            check(two.teleport(forward), "aim past the platform");
            formPunch(6);
            Location down = forward.clone();
            down.setPitch(90);
            check(two.teleport(down), "aim at the floor");
            formPunch(6);
            check(bp.isOnCooldown("LightFormFragment0") && bp.isOnCooldown("LightFormFragment1"), "failed to launch both shots");
            // Expiring a timer alone cannot recall the distant shot.
            bp.removeCooldown("LightFormFragment0");
            formPunch(3);
            toggled(3, false);
        });
        after(8, "LightForm close hit returns before distant shot and restores the board", this::clusterReturn);
        after(2, "translucent light boundary and cleanup", this::lightBoundary);
        barrierAndSwitch();
        wallBeam(LightBeam.class, SpiritPalette.LIGHT, 22);
        wallBeam(DarkBeam.class, SpiritPalette.DARK, 42);
        beamClash();
    }

    private List<BlockDisplay> tagged(String tag) {
        return home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && d.getScoreboardTags().contains(tag)).toList();
    }

    // Sample the rendered faces, not just the entity anchors. Separate straight rods can have
    // spiralling anchors and still leave a gap between every pair of consecutive spans.
    private static Vector face(BlockDisplay part, int z) {
        var transform = part.getTransformation();
        var offset = new Vector3f(.5f, .5f, z).rotate(transform.getRightRotation()).mul(transform.getScale())
                .rotate(transform.getLeftRotation()).add(transform.getTranslation());
        return part.getLocation().toVector().add(new Vector(offset.x(), offset.y(), offset.z()));
    }

    private List<BlockDisplay> strand(List<BlockDisplay> parts, Material color) {
        // The entire south-to-east arc advances along this diagonal, including its end spans.
        return parts.stream().filter(d -> d.getBlock().getMaterial() == color)
                .sorted(Comparator.comparingDouble(d -> face(d, 0).dot(new Vector(1, 0, 1)))).toList();
    }

    private Vector wovenBeam(CoreAbility cast, SpiritPalette palette, Vector aim, boolean straight) {
        var origin = one.getEyeLocation().toVector();
        var end = cast.getLocation().toVector();
        var parts = tagged("psh.beam");
        var colors = List.of(palette.core, palette.body, palette.accent);
        check(!cast.isRemoved() && parts.stream().allMatch(d -> !d.isPersistent()
                && d.getTeleportDuration() == 3 && d.getInterpolationDuration() == 3
                && colors.contains(d.getBlock().getMaterial()) && d.getBrightness() != null
                && d.getBrightness().getSkyLight() == palette.brightness.getSkyLight()
                && d.getBrightness().getBlockLight() == palette.brightness.getBlockLight()),
                "wrong beam materials, lighting, interpolation or lifetime");
        var core = strand(parts, palette.core);
        Vector body = null;
        for (var color : colors) {
            var strand = color == palette.core ? core : strand(parts, color);
            check(strand.size() >= 3 && strand.size() == core.size(),
                    "missing " + color + " spans, count=" + strand.size());
            Vector previous = null, first = null, lastOffset = null;
            double winding = 0;
            for (int i = 0; i < strand.size(); i++) {
                var span = strand.get(i);
                var start = face(span, 0);
                var tip = face(span, 1);
                var head = face(core.get(i), 1);
                var axis = head.clone().subtract(face(core.get(i), 0)).normalize();
                if (i == 0) check(one.getBoundingBox().contains(start), color + " starts outside caster " + start);
                check((previous == null ? start.distance(origin) < 1 : start.distance(previous) < .08)
                        && tip.dot(axis) > start.dot(axis), color + " detached span at " + start + " after " + previous);
                if (color == palette.core) {
                    if (i == 0) {
                        var torso = one.getLocation().add(0, Math.min(1, one.getHeight() * .6), 0).toVector();
                        check(start.distance(torso) < .03, "detached core at " + start + " expected " + torso);
                    }
                    if (straight || i == 0) {
                        var offset = tip.clone().subtract(origin);
                        check((i == 0 ? offset.dot(aim) > .45 : axis.dot(aim) > .999) && offset.getCrossProduct(aim).length() < .05,
                                "stale core after turn " + offset);
                    }
                } else {
                    var radial = tip.clone().subtract(head);
                    check(radial.length() > .025 && radial.length() < .33, color + " loose or flat coil " + radial);
                    if (first == null) first = radial;
                    else winding += Math.atan2(lastOffset.getCrossProduct(radial).dot(axis), lastOffset.dot(radial));
                    lastOffset = radial;
                }
                previous = tip;
            }
            double minTurn = origin.distance(end) > 7 ? 2 * Math.PI : Math.PI;
            check(previous.distance(end) < (color == palette.core ? .03 : .36)
                    && (color == palette.core || Math.abs(winding) > minTurn),
                    color + " stopped short or failed to wind around the core, radians=" + winding);
            if (color == palette.body) body = first;
            else if (color == palette.accent) check(first.dot(body) < 0, "overlapping beam ribbons");
        }
        return body;
    }

    private void beamImpact(Location at, Material... materials) {
        // The earlier victim's spray can still be in the air after the turn to the wall.
        var debris = tagged("psh.debris").stream().filter(d -> d.getLocation().distanceSquared(at) < 4).toList();
        var allowed = Set.of(materials);
        check(debris.size() >= 6 && debris.stream().allMatch(d -> {
            var size = d.getTransformation().getScale();
            return allowed.contains(d.getBlock().getMaterial()) && !d.isPersistent() && !d.hasGravity() && d.isInvulnerable()
                    && d.getBrightness() != null && d.getBrightness().getBlockLight() > 0
                    && size.x() > 0 && size.y() > 0 && size.z() > 0
                    && Math.max(size.x(), Math.max(size.y(), size.z())) < .35;
        }), "impact chips, count=" + debris.size() + " expected materials=" + allowed);
    }

    private void chargeBeam(Player caster, String name) {
        var bp = bind(caster, name, 6);
        caster.setSneaking(true);
        Abilities.sneak(caster, bp);
        check(SpiritBeam.hasCast(caster), name + " failed to charge");
    }

    private CoreAbility launchBeam(Player caster, Class<? extends CoreAbility> type) {
        Bukkit.getPluginManager().callEvent(new com.projectsevenhavens.event.PlayerSwingEvent(caster));
        var beam = CoreAbility.getAbility(caster, type);
        check(beam != null && !beam.isRemoved(), "failed to launch " + type.getSimpleName());
        return beam;
    }

    private CoreAbility activeBeam;
    private Vector firstKnot, oldTip;
    private List<BeamPose> heldBeam;
    private record BeamPose(int id, Material color, Vector start, Vector tip) {}

    private List<BeamPose> beamPose() {
        return tagged("psh.beam").stream()
                .map(p -> new BeamPose(p.getEntityId(), p.getBlock().getMaterial(), face(p, 0), face(p, 1)))
                .sorted(Comparator.comparingInt(BeamPose::id)).toList();
    }
    private int beamHits;
    private double hitHealth;
    private Cow oldLane;

    private void cover(int x, int z, boolean present) {
        for (int y = 0; y <= 1; y++) {
            var cell = home.clone().add(x, y, z).getBlock();
            check(present ? cell.getType().isAir() : cell.getType() == Material.SEA_LANTERN, "changed corner cover");
            if (present) pad.add(cell);
            cell.setType(present ? Material.SEA_LANTERN : Material.AIR, false);
        }
    }

    private void cornerTarget(double x, double z, Vector heading, boolean directBlocked) {
        original = mob(Cow.class);
        beamHits = 0;
        check(original.teleport(home.clone().add(x, 0, z)), "corner target");
        var eye = one.getEyeLocation();
        var emitter = eye.clone().add(heading.clone().multiply(.45));
        for (var from : List.of(eye, emitter)) {
            var sight = original.getBoundingBox().getCenter().subtract(from.toVector());
            var hit = from.getWorld().rayTraceBlocks(from, sight.clone().normalize(), sight.length());
            check((hit != null) == directBlocked, "corner target (" + x + ", " + z + ") from "
                    + from.toVector().subtract(home.toVector()) + " expected blocked=" + directBlocked
                    + " hit=" + (hit == null ? "none" : hit.getHitPosition().subtract(home.toVector())));
        }
    }

    private void wallBeam(Class<? extends CoreAbility> type, SpiritPalette palette, int chargeTicks) {
        String name = type.getSimpleName();
        boolean light = palette == SpiritPalette.LIGHT;
        Vector south = new Vector(0, 0, 1), east = new Vector(1, 0, 0);
        after(1, name + " charge in clear lane", () -> {
            check(one.teleport(home) && two.teleport(home.clone().add(-4, 0, 0)), "beam positions");
            chargeBeam(one, name);
        });
        after(chargeTicks, name + " punch releases paid beam", () -> {
            original = mob(Cow.class);
            beamHits = 0;
            original.getAttribute(org.bukkit.attribute.Attribute.KNOCKBACK_RESISTANCE).setBaseValue(1);
            original.addPotionEffect(PotionEffectType.SPEED.createEffect(100, 0));
            double before = Stamina.remaining(one);
            activeBeam = launchBeam(one, type);
            check(Stamina.remaining(one) < before, "no beam activation cost");
        });
        after(2, name + " paid contact and chips", () -> {
            check(original.getHealth() < 10
                    && original.hasPotionEffect(PotionEffectType.SPEED) == (palette == SpiritPalette.LIGHT),
                    "missing damage or wrong dispel, health=" + original.getHealth());
            beamImpact(site.clone().add(0, .7, 0), palette.accent);
            hitHealth = original.getHealth();
            original.setNoDamageTicks(0); // A held beam must enforce its own rehit window.
        });
        after(3, name + " continuous lit braid", () -> {
            check(beamHits == 1 && original.getHealth() == hitHealth, "early repeat hit count=" + beamHits);
            original.remove();
            check(activeBeam.getLocation().getZ() > home.getZ() + 7, "open beam stopped short");
            firstKnot = wovenBeam(activeBeam, palette, south, true);
        });
        after(4, name + " animated winding", () -> {
            check(firstKnot.distance(wovenBeam(activeBeam, palette, south, true)) > .0001,
                    "stationary beam texture across frames");
            oldTip = activeBeam.getLocation().toVector();
            oldLane = mob(Cow.class);
            cover(light ? 1 : 3, 2, true);
            cornerTarget(light ? 2.8 : 6, light ? 5 : 3.1, east, true);
            var turn = home.clone();
            turn.setYaw(-90);
            check(one.teleport(turn), "beam turn");
        });
        for (int frame = 1; frame <= 4; frame++) {
            int turnTick = frame;
            after(1, name + " connected bend frame " + frame, () -> {
                if (turnTick == 1 || turnTick == 4) {
                    var knot = wovenBeam(activeBeam, palette, east, false);
                    if (turnTick == 4) check(firstKnot.distance(knot) > .0001, "frozen winding during turn");
                    firstKnot = knot;
                    heldBeam = beamPose();
                } else check(heldBeam.equals(beamPose()), "partial display update on turn tick " + turnTick);
                var core = strand(tagged("psh.beam"), palette.core);
                var tip = activeBeam.getLocation().toVector();
                var last = core.getLast();
                check(core.size() == (light ? 8 : 30) && face(last, 1).subtract(face(last, 0)).getZ() > .99
                        && tip.getX() > oldTip.getX() + .5 && tip.getZ() < oldTip.getZ() - .5
                        && core.stream().map(p -> face(p, 1).subtract(face(p, 0)))
                            .anyMatch(v -> v.getX() > .2 && v.getZ() > .2),
                        "stale or snapped curve " + oldTip + " -> " + tip);
                if (turnTick == 1) {
                    check(beamHits == 1 && original.getHealth() < 10, "missed target around cover, hits=" + beamHits);
                    original.remove();
                    cover(light ? 1 : 3, 2, false);
                }
                oldTip = tip;
                if (turnTick == 4) {
                    var wall = home.clone().add(6, 1, 0).getBlock();
                    check(wall.getType().isAir(), "occupied wall cell");
                    wall.setType(Material.SEA_LANTERN, false);
                    pad.add(wall);
                }
            });
        }
        after(1, name + " fifth frame aligns against wall", () -> {
            var impact = one.getEyeLocation().add(5.5, 0, 0);
            check(activeBeam.getLocation().distance(impact) < .5, "turned beam missed wall");
            wovenBeam(activeBeam, palette, east, true);
            beamImpact(impact, palette.accent, Material.SEA_LANTERN);
            check(oldLane.getHealth() == 10, "detached damage on abandoned lane");
            oldLane.remove();
            heldBeam = beamPose();
        });
        after(1, name + " hold the clipped frame until the next sample", () -> {
            check(heldBeam.equals(beamPose()), "static wall moved the clipped display early");
            // Reverse the bend. Now only the arc crosses the obstacle, the direct sightline is clear.
            cover(light ? 5 : 2, light ? 3 : 5, true);
            // Light's open arc passes (6.2, 2.83). Offset the cow within its half-width so both
            // direct rays pass below Z 2.30 at the far corner of the cover (5.5, 2.5).
            cornerTarget(light ? 6.2 : 4.2, light ? 2.52 : 6.7, south, false);
            check(one.teleport(home), "reverse beam turn");
        });
        after(1, name + " cover on the bend stops damage and clips the braid", () -> {
            var stop = home.clone().add(light ? 5 : 2, 0, light ? 3 : 5);
            stop.setY(one.getEyeLocation().getY());
            check(beamHits == 0 && original.getHealth() == 10 && activeBeam.getLocation().distance(stop) < 1.1,
                    "curve crossed cover, hits=" + beamHits + " tip=" + activeBeam.getLocation().toVector());
            wovenBeam(activeBeam, palette, south, false);
            original.remove();
            cover(light ? 5 : 2, light ? 3 : 5, false);
            var visible = tagged("psh.beam");
            up(one);
            check(activeBeam.isRemoved() && visible.stream().noneMatch(Entity::isValid) && tagged("psh.beam").isEmpty()
                    && BendingPlayer.getBendingPlayer(one).isOnCooldown(name), "beam survived release or missed recovery");
        });
        after(14, name + " impact cleanup", () -> {
            var wall = home.clone().add(6, 1, 0).getBlock();
            check(tagged("psh.debris").isEmpty() && tagged("psh.beam").isEmpty()
                    && wall.getType() == Material.SEA_LANTERN, "persistent beam, debris or damaged wall");
            wall.setType(Material.AIR, false);
        });
    }

    private void beamClash() {
        List<BlockDisplay> incoming = new ArrayList<>();
        after(1, "perpendicular LightBeam and DarkBeam charges", () -> {
            var east = home.clone().add(-4, 0, 4);
            east.setYaw(-90);
            check(one.teleport(home) && two.teleport(east), "clash positions");
            chargeBeam(one, "LightBeam");
            chargeBeam(two, "DarkBeam");
        });
        after(42, "opposing beam launches", () -> {
            launchBeam(one, LightBeam.class);
            launchBeam(two, DarkBeam.class);
        });
        after(1, "before beam intersection", () -> {
            incoming.addAll(tagged("psh.beam"));
            check(SpiritBeam.hasCast(one) && SpiritBeam.hasCast(two) && tagged("psh.debris").isEmpty()
                    && incoming.stream().anyMatch(d -> d.getBlock().getMaterial() == SpiritPalette.LIGHT.core)
                    && incoming.stream().anyMatch(d -> d.getBlock().getMaterial() == SpiritPalette.DARK.core),
                    "missing incoming beam or premature clash");
        });
        after(1, "clash retires both braids at contact", () -> {
            check(!SpiritBeam.hasCast(one) && !SpiritBeam.hasCast(two) && tagged("psh.beam").isEmpty()
                    && incoming.stream().noneMatch(Entity::isValid)
                    && BendingPlayer.getBendingPlayer(one).isOnCooldown("LightBeam")
                    && BendingPlayer.getBendingPlayer(two).isOnCooldown("DarkBeam"), "missing clash cleanup or cooldown");
            beamImpact(one.getEyeLocation().add(0, 0, 4), SpiritPalette.LIGHT.accent, SpiritPalette.DARK.accent);
            up(one);
            up(two);
        });
        after(14, "clash debris expiry", () -> check(tagged("psh.debris").isEmpty()
                && tagged("psh.beam").isEmpty(), "clash left persistent visuals"));
    }

    private LightBarrier firstBarrier, secondBarrier;
    private void barrierAndSwitch() {
        List<BlockDisplay> charges = new ArrayList<>();
        after(3, "two concurrent barrier charges", () -> {
            check(one.teleport(home) && two.teleport(home.clone().add(1,0,0)), "barrier positions");
            for (var p : List.of(one,two)) {
                p.setSneaking(true);
                bind(p, "LightBarrier", 3);
            }
            firstBarrier = new LightBarrier(one);
            secondBarrier = new LightBarrier(two);
            check(LightBarrier.isPreparing(one) && LightBarrier.isPreparing(two), "charges not concurrent");
            charges.addAll(renderParts(firstBarrier, SpiritPalette.LIGHT));
            charges.addAll(renderParts(secondBarrier, SpiritPalette.LIGHT));
        });
        after(42, "first release wins and shares cooldown", () -> {
            var a = BendingPlayer.getBendingPlayer(one);
            var b = BendingPlayer.getBendingPlayer(two);
            double before = Stamina.remaining(two);
            check(charges.stream().allMatch(Entity::isValid), "LightBarrier replaced or lost its charging displays");
            up(one);
            check(charges.stream().noneMatch(Entity::isValid), "LightBarrier charge survived commit or lockout");
            long end = a.getCooldown("LightBarrier"), other = b.getCooldown("LightBarrier");
            check(!firstBarrier.isRemoved() && secondBarrier.isRemoved() && end - System.currentTimeMillis() > 14000
                    && Math.abs(other - end) < 100 && before == Stamina.remaining(two),
                    "lost charge, payment or expiry " + (end - System.currentTimeMillis()) + "/" + (other-end));
            up(two);
            check(!new LightBarrier(two).isStarted() && !firstBarrier.isRemoved(), "second barrier slipped through");
            firstBarrier.remove();
            check(end == a.getCooldown("LightBarrier") && other == b.getCooldown("LightBarrier"), "removal restarted cooldown");
        });
        after(2, "personal Corrupt preset, acquire player", () -> {
            var recipient = BendingPlayer.getBendingPlayer(two);
            recipient.getElements().remove(SpiritElement.DARK);
            recipient.applySavedBinds(Map.of(1, "Lumen", 7, "LightBarrier"));
            check(Preset.ready(two), "presets not ready");
            new Preset(two.getUniqueId(), "DarkSpiritCorrupt", new HashMap<>(Map.of(4, "Strike", 9, "DarkAgility")));
            check(two.teleport(site) && one.teleport(home), "target positions");
            var bp = bind(one, "Corrupt", 5);
            one.setSneaking(true);
            aim(one, two);
            var config = com.projectsevenhavens.spirit.SpiritModule.getConfig();
            String key = "Abilities.Spirits.Water.Corrupt.Charge";
            Object prior = config.get(key);
            try {
                config.set(key, 100);
                Abilities.sneak(one, bp);
                check(CoreAbility.hasAbility(one, CoreAbility.getAbility("Corrupt").getClass()), "player acquisition");
            } finally { config.set(key, prior); }
        });
        after(5, "Corrupt personal slots, reversal and Purify default", () -> {
            up(one);
            var b = BendingPlayer.getBendingPlayer(two);
            check(b.spiritSwitch().active() && b.hasElement(SpiritElement.DARK) && !b.hasElement(SpiritElement.LIGHT)
                    && b.hasElement(Element.WATER) && b.savedBinds().equals(Map.of(4, "Strike", 9, "DarkAgility")),
                    "failed personal loadout " + b.savedBinds());
            check(b.spiritSwitch().apply(true) && !b.spiritSwitch().active() && b.hasElement(SpiritElement.LIGHT)
                    && b.savedBinds().equals(Map.of(1, "Lumen", 7, "LightBarrier")), "lost original on reversal");
            b.getElements().remove(SpiritElement.LIGHT);
            b.addElement(SpiritElement.DARK);
            b.applySavedBinds(Map.of(8, "Strike"));
            new Preset(two.getUniqueId(), "lightspiritpurify", new HashMap<>());
            check(b.spiritSwitch().apply(true) && b.hasElement(SpiritElement.LIGHT) && !b.hasElement(SpiritElement.DARK)
                    && b.savedBinds().size() == 9 && "Lumen".equals(b.savedBinds().get(1)) && "LightBarrier".equals(b.savedBinds().get(4)),
                    "Purify server fallback " + b.savedBinds());
            b.spiritSwitch().restore();
            check(b.savedBinds().equals(Map.of(8,"Strike")) && b.hasElement(SpiritElement.DARK), "original Dark bar");
        });
    }

    private void lightBoundary() {
        var permissions = saved.stream().filter(s -> s.player() == two).findFirst().orElseThrow().permissions();
        permissions.setPermission("bending.ability.LightDome", true);
        bind(two, "LightDome", 6);
        two.setSneaking(true);
        var dome = new com.projectsevenhavens.spirit.ability.light.LightDome(two);
        var faces = two.getWorld().getEntitiesByClass(org.bukkit.entity.TextDisplay.class).stream()
                .filter(f -> f.getLocation().distanceSquared(two.getLocation().add(0,.9,0)) < .01).toList();
        try {
            check(dome.isStarted() && !dome.isRemoved() && faces.size()==6, "dome face count "+faces.size());
            check(faces.stream().allMatch(f -> f.getText().isBlank() && f.getBackgroundColor()!=null
                    && f.getBackgroundColor().getAlpha()==36 && !f.isPersistent()
                    && f.getBrightness().getBlockLight()==15), "opaque, persistent or unlit dome");
            var normals = new java.util.HashSet<String>();
            for (var face : faces) {
                var point = face.getTransformation().getLeftRotation().transform(new org.joml.Vector3f(0,0,1));
                normals.add(Math.round(point.x)+"/"+Math.round(point.y)+"/"+Math.round(point.z));
            }
            check(normals.size()==6,"duplicate dome face");
        } finally {
            dome.remove();
            two.setSneaking(false);
        }
        check(faces.stream().noneMatch(org.bukkit.entity.Entity::isValid), "dome outlived its caster");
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

    private Map<Integer, String> ordinaryBinds;

    private void formPunch(int slot) {
        two.getInventory().setHeldItemSlot(slot - 1);
        Bukkit.getPluginManager().callEvent(new PlayerAnimationEvent(two, PlayerAnimationType.ARM_SWING));
    }

    private void clusters(int ready, int busy) {
        long ivory = displays(Material.PEARLESCENT_FROGLIGHT), gold = displays(Material.OCHRE_FROGLIGHT);
        check(ivory == ready && gold == busy, "LightForm expected " + ready + " ready and " + busy
                + " busy, saw " + ivory + " and " + gold);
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
        ordinaryBinds = ordinary;
        new LightForm(two);
        check(LightForm.ownsModeInput(two) && ordinary.equals(bp.getAbilities()) && !bp.isOnCooldown("LightForm"),
                "LightForm changed binds, failed, or started recovery before exit");
        check(com.projectsevenhavens.BendingListener.spiritInputReserved(two, "WaterSpout"),
                "LightForm allowed an underlying recipe or selection");
        formRows("Shower", "Armor", "Attack", "Hover", "Float", "Shoot", "Exit");
        toggled(1, false);
        formPunch(1);
        toggled(1, true);
        two.getInventory().setHeldItemSlot(1);
        BendingBoardManager.updateModeSlots(two);
        toggled(1, true);
        toggled(2, false);
        formPunch(1);
        toggled(1, false);
        check(!bp.isOnCooldown("LightFormFragment0"), "toggle locked a cluster that never left orbit");
        formPunch(1);
        toggled(1, true);
    }

    private void clusterReturn() {
        var bp = BendingPlayer.getBendingPlayer(two);
        clusters(1, 3);
        check(!bp.isOnCooldown("LightFormFragment1"), "near shot returned with a stale cooldown");
        formPunch(1);
        toggled(1, false);
        formPunch(3);
        toggled(3, true);
        formPunch(3);
        toggled(3, false);
        formPunch(7);
        clusters(0, 0);
        check(two.getInventory().getHeldItemSlot() == 7 && ordinaryBinds.equals(bp.getAbilities()) && bp.isOnCooldown("LightForm")
                && boardSlot(8).contains("LightForm") && boardSlot(8).contains("Fragment 1")
                && boardSlot(9).contains("SelfScale"), "LightForm did not restore the board and fragment timer");

        bp.removeCooldown("LightForm");
        var reopened = new LightForm(two);
        try {
            check(LightForm.ownsModeInput(two), "could not reopen LightForm");
            reopened.progress();
            clusters(1, 0);
            bp.removeCooldown("LightFormFragment0");
            reopened.progress();
            clusters(2, 0);
            formPunch(1);
            toggled(1, true);
        } finally {
            reopened.remove();
        }
        clusters(0, 0);
    }

    private List<BlockDisplay> cords() {
        return home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && d.getScoreboardTags().contains("psh_spirit_tether")).toList();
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
        for (var strike : List.copyOf(CoreAbility.getAbilities(two, Strike.class))) strike.remove();
        if (calling != null && !calling.isRemoved()) calling.remove();
        if (secondCalling != null && !secondCalling.isRemoved()) secondCalling.remove();
        var light = CoreAbility.getAbility(two, LightForm.class);
        if (light != null) light.remove();
        var transfer = CoreAbility.getAbility(two, EnergyTransfer.class);
        if (transfer != null) transfer.remove();
        for (Entity e : fixtures) if (e.isValid()) e.remove();
        boolean returned = true;
        for (Saved state : saved) {
            var p = state.player();
            SpiritBeam.release(p);
            state.profile().spiritSwitch().restore();
            SpiritConversion.leave(p);
            for (var barrier : List.copyOf(CoreAbility.getAbilities(p, LightBarrier.class))) barrier.remove();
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
