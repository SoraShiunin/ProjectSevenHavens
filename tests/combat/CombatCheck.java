package checks;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.AttributeCache;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.chiblocking.Paralyze;
import com.projectsevenhavens.chiblocking.RapidPunch;
import com.projectsevenhavens.chiblocking.combo.Immobilize;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.EarthArmor;
import com.projectsevenhavens.earthbending.EarthGrab;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityProgressEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.event.AbilityVelocityAffectEntityEvent;
import com.projectsevenhavens.event.EntityBendingDeathEvent;
import com.projectsevenhavens.event.PlayerCooldownChangeEvent;
import com.projectsevenhavens.event.PlayerSwingEvent;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.TempArmor;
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
import org.bukkit.attribute.Attribute;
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
    private final List<Item> clipDrops = new ArrayList<>();
    private final List<CoreAbility> casts = new ArrayList<>();
    private BukkitTask task;
    private boolean started, failed, vetoJet, vetoDrop, vetoAbility;
    private int tick, jetEvents, abilityEvents, nativeEvents, deaths, callbacks;
    private Player one, two;
    private Fixture first, second;
    private Location origin;
    private Cow cow;
    private Cow sparring;
    private int rapidHits, rapidStarts;
    private enum Burst { STILL, MOBILE, EXIT, VETO }
    private Burst burst;
    private record RapidSample(int serverTick, long abilityTick, long elapsedMs, int hits, int nativeHits,
                               double health, double stamina, double lastDamage, int noDamageTicks, double distance) {}
    private final List<RapidSample> rapidSamples = new ArrayList<>();
    private RapidPunch scheduledPunch;
    private Location rapidOrigin;
    private long rapidStartNanos;
    private double rapidStamina;
    private int rapidNativeHits, rapidNativeVetoes;
    private int paralyzeRecoveries;
    private boolean blockMelee, observedMelee;
    private Cow probe;
    private int probeEvents;
    private Cow fireTarget;
    private int fireVetoes, firePushes;
    private boolean grantImmunity, watchProbe, nestedAccepted, replaceWindow;
    private LivingEntity vetoDamage;
    private MetalClips clips;
    private static final int CONTROL_WINDUP = 6;
    private record ClipTrial(MetalClips cast, Item missed, ItemStack[] kit) {}
    private ClipTrial clipTrial;
    private boolean watchingClips, vetoClipStart, vetoThrow;
    private int clipStarts, clipVetoes, throwAttempts;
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
                check("fireblast-veto-and-confirmed-contact", this::fireContact);
                check("fire-ignition-during-thaw", this::overlappingBurns);
                check("sidebar-main-personal-and-hostile", this::teams);
                if (check("metalclips-cast", this::metal)) {
                    check("stacked-terrain", this::terrain);
                    check("restraint-owners-and-teleport", this::restraints);
                    check("damage-window-ownership", this::scopedDamage);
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
                check("eartharmor-paid-gaps", () -> {
                    for (int y = 0; y <= 1; y++) {
                        Block cell = at(0, y, 5).getBlock();
                        TempBlock gap = TempBlock.get(cell);
                        long left = gap == null ? 0 : gap.getRevertTime() - System.currentTimeMillis();
                        require(cell.getType().isAir() && gap != null && gap.getAbility().orElse(null) == armor
                                && gap.isExposed() && left > 119000 && left <= 120000,
                                "Armor source y=" + y + " state=" + cell.getType() + " recovery=" + left);
                        // Keep the entire cleanup assertion. Shorten only these two verified deadlines.
                        gap.setRevertTime(150L);
                    }
                });
            }
            if (tick == 170) {
                check("no-duplicate-death", () -> require(deaths == 1 && callbacks == 1 && callbackCorrect,
                        "native=" + deaths + " bending=" + callbacks));
                check("no-duplicate-iron", this::retry);
                check("eartharmor-recovered-sources", () -> {
                    for (int y = 0; y <= 1; y++) {
                        Block cell = at(0, y, 5).getBlock();
                        require(cell.getType() == Material.STONE && !TempBlock.owns(cell) && !TempBlock.hasRecoveryRecord(cell),
                                "Armor failed to restore source y=" + y + " state=" + cell.getType());
                    }
                });
                check("avatar-benefits-and-costs", this::avatarFactors);
                check("metalclips-veto-marks-and-windup", this::metalControl);
            }
            if (tick > 170 && tick < 170 + CONTROL_WINDUP && clipTrial != null
                    && !check("metalclips-warning-" + (tick - 170), () -> {
                var cast = clipTrial.cast();
                require(!cast.isRemoved() && cast.fullyWrapped() && !cast.isControlling()
                        && !second.profile.isControlledByMetalClips()
                        && second.profile.canBend(CoreAbility.getAbility(EarthGrab.class)),
                        "Unexpected control or lost wraps during warning at " + cast.getRunningTicks());
            })) cleanupMetalControl();
            // Preserve the spacing between all Chi inputs after the six real warning ticks.
            int chiTick = tick - CONTROL_WINDUP;
            if (chiTick == 170) {
                if (clipTrial != null) check("metalclips-veto-marks-control-and-restore", this::finishMetalControl);
                if (!check("chi-aim-and-hurt-window", this::chiContact)) { finish(); return; }
            }
            if (chiTick == 171 && !check("chi-swing-before-veto", this::swingBeforeVeto)) { finish(); return; }
            if (chiTick == 173 && !check("chi-veto-cleared-aim", this::unclaimedSwing)) { finish(); return; }
            if (chiTick == 175) {
                check("chi-deferred-aim", () -> {
                    RapidPunch cast = CoreAbility.getAbility(two, RapidPunch.class);
                    require(rapidStarts == 1 && cast != null && cast.getTarget() == sparring,
                            "Unclaimed native swing did not start exactly once on its original target");
                });
            }
            if (chiTick == 176 || chiTick == 183 || chiTick == 190) {
                burst = chiTick == 176 ? Burst.STILL : chiTick == 183 ? Burst.MOBILE : Burst.EXIT;
                if (!check("chi-rapid-melee-admission-" + burst, this::startScheduledPunch)) { finish(); return; }
            }
            if (chiTick == 191) check("chi-rapid-leave-reach", () -> {
                require(rapidNativeHits == 1 && sparring.teleport(at(-2, 0, 6)),
                        "Could not move target out of reach immediately after strike one");
            });
            if (chiTick == 182 || chiTick == 189 || chiTick == 196)
                check("chi-rapid-scheduled-hits-" + burst, this::finishScheduledPunch);
            if (chiTick == 197 && !check("chi-rapid-native-veto-setup", () -> {
                burst = Burst.VETO;
                startScheduledPunch();
                // Install a real prior damage threshold between admission and the scheduled strike.
                sparring.damage(3);
                require(sparring.getHealth() == 37 && sparring.getLastDamage() == 3, "Missing prior damage");
            })) { finish(); return; }
            if (chiTick == 199) check("chi-rapid-native-veto", this::checkVetoedPunch);
            if (chiTick == 210) {
                check("chi-rapid-normal-hit-after-recovery", () -> {
                    require(rapidNativeVetoes == 1 && rapidHits == 1 && rapidNativeHits == 0
                            && sparring.getHealth() == 37, "Vetoed strike retried or dealt delayed damage");
                    sparring.damage(3);
                    require(sparring.getHealth() == 34, "Ordinary damage remained blocked after recovery");
                });
                if (!check("chi-immobilize-acquire-before-cost", this::immobilizeBudget)
                        || !check("chi-paralyze-melee", this::admitParalyze)) { finish(); return; }
            }
            if (chiTick == 212) {
                check("chi-paralyze-recovery-during-hold", () -> {
                    Paralyze cast = CoreAbility.getAbility(two, Paralyze.class);
                    require(cast != null && !cast.isRemoved() && cast.getTarget() == sparring
                            && paralyzeRecoveries == 1 && second.profile.isOnCooldown("Paralyze"),
                            "Recovery did not start while the target was restrained");
                    long until = second.profile.getCooldown("Paralyze");
                    cast.remove();
                    require(paralyzeRecoveries == 1 && second.profile.getCooldown("Paralyze") == until,
                            "Release restarted Paralyze recovery");
                });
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
            for (String name : List.of("FireJet", "FireBurst", "EarthGrab", "MetalClips", "EarthArmor"))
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

    private void fireContact() {
        first.select("FireBurst");
        fireTarget = one.getWorld().spawn(at(-3, 0, 2), Cow.class, c -> {
            c.setAI(false);
            c.setPersistent(false);
        });
        try {
            double full = fireTarget.getHealth();
            vetoDamage = fireTarget;
            fireRay();
            require(fireVetoes == 1 && fireTarget.getHealth() == full - 1
                    && firePushes == 0 && fireTarget.getFireTicks() <= 0
                    && !FireDamageTimer.getInstances().containsKey(fireTarget)
                    && !DamageHandler.isReceivingDamage(fireTarget),
                    "Vetoed blast credited unrelated loss: vetoes=" + fireVetoes + ", pushes=" + firePushes
                            + ", fire=" + fireTarget.getFireTicks() + ", health=" + fireTarget.getHealth());
            vetoDamage = null;
            fireRay();
            require(fireTarget.getHealth() < full - 1 && firePushes == 1 && fireTarget.getFireTicks() > 0
                    && one.equals(FireDamageTimer.getInstances().get(fireTarget)),
                    "Accepted blast missed damage, push or ignition credit");
        } finally {
            vetoDamage = null;
            fireTarget.remove();
            FireDamageTimer.handleFlames();
            fireTarget = null;
        }
    }

    private FireBlast rayAt(Player caster, Cow target) {
        Location center = target.getBoundingBox().getCenter().toLocation(caster.getWorld());
        FireBlast ray = track(new FireBlast(center, new Vector(0, 0, 1), caster, 2, new ArrayList<>()));
        require(ray.isStarted() && !ray.isRemoved(), "FireBurst ray refused");
        return ray;
    }

    private void fireRay() {
        // A single FireBurst ray starts in contact without spending a second activation.
        FireBlast ray = rayAt(one, fireTarget);
        try {
            ray.setPushFactor(.4);
            ray.setFireTicks(3);
            ray.progress();
            require(ray.isRemoved(), "FireBurst ray did not retire on contact");
        } finally {
            if (!ray.isRemoved()) ray.remove();
        }
    }

    private void overlappingBurns() {
        Cow target = one.getWorld().spawn(at(-3, 0, 2), Cow.class, c -> {
            c.setAI(false);
            c.setPersistent(false);
        });
        boolean hadFire = second.profile.getElements().contains(Element.FIRE);
        FireBlast shortRay = null, longRay = null;
        try {
            if (!hadFire) second.profile.addElement(Element.FIRE);
            shortRay = rayAt(one, target);
            longRay = rayAt(two, target);
            // Model a frozen restraint whose thaw callback lands a second caster's burn
            // between the first ignition's duration check and its write to the target.
            FireBlast nested = longRay;
            ContactFields.attach(longRay, new ContactFields.Receiver() {
                public ElementalPart material(CoreAbility cast, Location point) { return ElementalPart.ICE; }
                public boolean accepts(Reaction rule, CoreAbility source, Location where) {
                    return rule == Reaction.HEAT_THAWS_ICE;
                }
                public boolean receive(Reaction rule, CoreAbility source, Location where) {
                    FireDamageTimer.ignite(nested, target, 120);
                    return true;
                }
            }, List.of(longRay.getLocation()), .5);
            FireDamageTimer.ignite(shortRay, target, 40);
            require(target.getFireTicks() == 120 && two.equals(FireDamageTimer.getInstances().get(target)),
                    "Thaw ignition lost its duration or owner, ticks=" + target.getFireTicks());
            ContactFields.forget(longRay);
            FireDamageTimer.ignite(shortRay, target, 160);
            require(target.getFireTicks() == 160 && one.equals(FireDamageTimer.getInstances().get(target)),
                    "A longer burn did not extend and claim the existing ignition");
        } finally {
            if (longRay != null) longRay.remove();
            if (shortRay != null) shortRay.remove();
            if (!hadFire) second.profile.getElements().remove(Element.FIRE);
            target.remove();
            FireDamageTimer.handleFlames();
        }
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
                require(!DamageHandler.rapidDamage(two, 1, pulse), "Direct damage bypassed team " + team.getName());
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
        victim.setLastDamage(0);
        boolean result = DamageHandler.damageEntityConfirmed(victim, amount, clips);
        require(!DamageHandler.isReceivingDamage(victim), "Hit context leaked");
        return result;
    }

    private void restraints() {
        Location from = two.getLocation();
        Location attempted = from.clone().add(1, -.25, 1);
        attempted.setYaw(75);
        attempted.setPitch(20);
        int[] released = {0};
        MovementHandler full = new MovementHandler(two, clips);
        MovementHandler trap = new MovementHandler(two, CoreAbility.getAbility(EarthGrab.class));
        try {
            FootRestraint a = FootRestraint.apply(two, clips, () -> released[0]++);
            FootRestraint b = FootRestraint.apply(two, clips, () -> released[0]++);
            require(a != null && b != null, "Could not acquire independent foot restraints");
            a.close();
            a.close();
            Location limited = FootRestraint.constrain(two, from, attempted);
            require(released[0] == 1 && b.progress() && limited.getX() == from.getX()
                    && limited.getZ() == from.getZ() && limited.getY() == attempted.getY()
                    && limited.getYaw() == 75 && limited.getPitch() == 20,
                    "Lost gravity, aim or second restraint");
            full.stopWithDuration(40, "fixture");
            trap.stop("fixture");
            require(MovementHandler.blocksAttacks(two), "EarthGrab masked a full stop");
            full.reset();
            require(MovementHandler.isStopped(two) && !MovementHandler.blocksAttacks(two),
                    "Remaining trap no longer owns the movement stop");
            require(two.teleport(from.clone().add(.125, 0, 0)), "Administrative teleport vetoed");
            require(released[0] == 2 && !b.progress() && !MovementHandler.isStopped(two)
                    && FootRestraint.constrain(two, from, attempted) == attempted, "Teleport retained a restraint");
        } finally {
            full.reset();
            trap.reset();
            FootRestraint.release(two.getUniqueId());
            require(two.teleport(from), "Could not restore defender position");
        }
    }

    private void scopedDamage() {
        probe = one.getWorld().spawn(at(-3, 0, 2), Cow.class, c -> {
            c.setAI(false);
            c.setPersistent(false);
        });
        try {
            probe.damage(3);
            double previous = probe.getLastDamage();
            require(previous == 3 && probe.getNoDamageTicks() == 0, "Missing baseline native damage threshold");
            watchProbe = true;
            // In Spigot 26.3 this API sets independent temporary invulnerability, not the last-hit threshold.
            probe.setNoDamageTicks(14);
            require(!DamageHandler.rapidDamage(probe, 2, clips) && probeEvents == 0
                    && probe.getNoDamageTicks() == 14 && probe.getLastDamage() == previous,
                    "Rapid damage bypassed explicit invulnerability");
            probe.setNoDamageTicks(0);
            grantImmunity = true;
            require(!DamageHandler.rapidDamage(probe, 2, clips) && probe.hasMetadata("BendingImmunity")
                    && probe.getLastDamage() == previous && probeEvents == 0, "Late immunity was bypassed");
            grantImmunity = false;
            DamageHandler.setImmunity(probe, false);
            double before = probe.getHealth();
            boolean accepted = DamageHandler.rapidDamage(probe, 2, clips);
            require(!accepted && probeEvents == 1 && !nestedAccepted
                    && probe.getHealth() == before - 1 && probe.getLastDamage() == previous,
                    "Veto accepted=" + accepted + ", nested=" + nestedAccepted + ", events=" + probeEvents
                            + ", loss=" + (before - probe.getHealth()) + ", threshold=" + probe.getLastDamage());
            replaceWindow = true;
            require(!DamageHandler.rapidDamage(probe, 2, clips) && probeEvents == 2 && !nestedAccepted
                    && probe.getNoDamageTicks() == 7 && probe.getLastDamage() == 7 && !DamageHandler.isReceivingDamage(probe),
                    "Veto overwrote an independently changed window or leaked context");
        } finally {
            watchProbe = grantImmunity = false;
            DamageHandler.setImmunity(probe, false);
            probe.remove();
            probe = null;
        }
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

    private void metalControl() {
        require(!TempArmor.hasTempArmor(two) && !MetalClips.isControlled(two)
                && one.teleport(at(1, 0, 0)) && two.teleport(at(1, 0, 2)), "Metal control setup");
        first.grant.setPermission("bending.ability.MetalClips.4clips", true);
        first.grant.setPermission("bending.ability.MetalClips.throw", true);
        one.getInventory().clear();
        one.getInventory().setItem(0, new ItemStack(Material.IRON_INGOT, 5));
        first.select("MetalClips");
        second.select("EarthGrab");
        var bend = CoreAbility.getAbility(EarthGrab.class);
        ItemStack[] kit = {new ItemStack(Material.LEATHER_BOOTS), new ItemStack(Material.LEATHER_LEGGINGS),
                new ItemStack(Material.LEATHER_CHESTPLATE), new ItemStack(Material.LEATHER_HELMET)};
        for (ItemStack piece : kit) {
            var meta = piece.getItemMeta();
            meta.setUnbreakable(true);
            piece.setItemMeta(meta);
        }
        two.getInventory().setArmorContents(kit);
        double before = Stamina.remaining(one);
        watchingClips = true;
        try {
            vetoClipStart = true;
            MetalClips denied = track(new MetalClips(one, 0));
            vetoClipStart = false;
            require(clipStarts == 1 && denied.isRemoved() && !CoreAbility.hasAbility(one, MetalClips.class)
                    && ironCount() == 5 && clipDrops.isEmpty() && Stamina.remaining(one) == before
                    && !first.profile.isOnCooldown("MetalClips Shoot") && !first.profile.isOnCooldown("MetalClips"),
                    "Start veto spent resources, shot an ingot or retained the cast");

            MetalClips cast = track(new MetalClips(one, 0));
            require(cast.isStarted() && !cast.isRemoved() && cast.isCanUse4Clips() && cast.isCanThrow(),
                    "Missing four-clip or throw permission");
            vetoDamage = two;
            Item missed = contact(cast);
            vetoDamage = null;
            require(clipVetoes == 1 && missed.isValid() && ironCount() == 4 && !MetalClips.isControlled(two)
                    && !TempArmor.hasTempArmor(two) && Arrays.equals(kit, two.getInventory().getArmorContents()),
                    "Damage veto attached armor or lost the paid ingot");

            TempArmor lease = null;
            for (int count = 1; count <= 4; count++) {
                // Isolate successive contacts from elapsed cooldowns and vanilla hurt immunity.
                first.profile.removeCooldown("MetalClips Shoot");
                cast.shootMetal();
                Item paid = contact(cast);
                if (count == 1) lease = TempArmor.getVisibleTempArmor(two);
                long borrowed = Arrays.stream(two.getInventory().getArmorContents()).filter(TempArmor::isBorrowed).count();
                require(!paid.isValid() && ironCount() == 4 - count && lease != null
                        && TempArmor.getVisibleTempArmor(two) == lease && TempArmor.getTempArmorList(two).size() == 1
                        && MetalClips.getTargetToAbility().get(two) == cast && cast.getMetalClipsCount() == count
                        && borrowed == count && cast.fullyWrapped() == (count == 4)
                        && !second.profile.isControlledByMetalClips() && second.profile.canBend(bend),
                        "Unexpected mark ownership or premature control at " + count);
                one.setSneaking(true);
                cast.selectForControl();
                require(!cast.isControlling() && !second.profile.isControlledByMetalClips()
                        && second.profile.canBend(bend), "Control before the aimed warning ended at " + count);
                if (count < 4) one.setSneaking(false);
            }
            require(ConfigManager.getConfig().getInt("Abilities.Earth.MetalClips.ControlWindupTicks") == CONTROL_WINDUP,
                    "Expected the stock six-tick warning");
            two.setVelocity(new Vector());
            clipTrial = new ClipTrial(cast, missed, kit);
        } finally {
            if (clipTrial == null) cleanupMetalControl();
        }
    }

    private void finishMetalControl() {
        var cast = clipTrial.cast();
        var kit = clipTrial.kit();
        var missed = clipTrial.missed();
        var bend = CoreAbility.getAbility(EarthGrab.class);
        try {
            // CoreAbility increments the clock after progress. Run the due frame once at its deadline.
            require(cast.getRunningTicks() == CONTROL_WINDUP && !cast.isControlling(), "Wrong warning duration");
            two.setVelocity(new Vector());
            cast.progress();
            require(cast.isControlling() && second.profile.isControlledByMetalClips() && !second.profile.canBend(bend),
                    "Four aimed clips did not acquire control at the end of the warning");
            require(two.getVelocity().getZ() > 0 && MetalClips.isActivelyControlled(two),
                    "Full aimed control did not move the defender toward the aim point");
            two.setVelocity(new Vector());
            vetoThrow = true;
            one.setSneaking(false);
            cast.releaseControl();
            vetoThrow = false;
            require(throwAttempts == 1 && two.getVelocity().lengthSquared() < .000001
                    && !cast.isControlling() && MetalClips.isControlled(two) && !MetalClips.isActivelyControlled(two)
                    && second.profile.canBend(bend), "Throw veto retained control, moved the target or cleared the marks");

            DamageHandler.setImmunity(two, true);
            cast.progress();
            require(!MetalClips.isControlled(two) && !TempArmor.hasTempArmor(two)
                    && Arrays.equals(kit, two.getInventory().getArmorContents()),
                    "Immunity did not release the mark and original equipment immediately");
            DamageHandler.setImmunity(two, false);
            cast.remove();
            require(!MetalClips.isControlled(two) && !MetalClips.getEntityClipsCount().containsKey(two)
                    && !TempArmor.hasTempArmor(two) && Arrays.equals(kit, two.getInventory().getArmorContents())
                    && missed.isValid() && clipDrops.stream().filter(Item::isValid).count() == 2
                    && clipDrops.stream().filter(Item::isValid).mapToInt(i -> i.getItemStack().getAmount()).sum() == 5
                    && ironCount() == 0 && !one.getPersistentDataContainer().getKeys().contains(DUE),
                    "Original kit or exact paid iron return lost after immunity and removal");
        } finally {
            cleanupMetalControl();
        }
    }

    private void cleanupMetalControl() {
        clipTrial = null;
        vetoClipStart = vetoThrow = false;
        vetoDamage = null;
        DamageHandler.setImmunity(two, false);
        one.setSneaking(false);
        for (MetalClips active : List.copyOf(CoreAbility.getAbilities(one, MetalClips.class))) active.remove();
        watchingClips = false;
        for (Item item : clipDrops) if (item.isValid()) item.remove();
        two.getInventory().setArmorContents(new ItemStack[4]);
        two.setVelocity(new Vector());
    }

    /** Move the real paid item across the defender in one sweep. Natural flight timing is a separate check. */
    private Item contact(MetalClips cast) {
        require(cast.getTrackedIngots().size() == 1, "Expected exactly one paid shot");
        Item item = cast.getTrackedIngots().getFirst();
        require(item.teleport(item.getLocation().add(0, 0, 2.25)), "Could not stage ingot sweep");
        two.setNoDamageTicks(0);
        two.setLastDamage(0);
        cast.progress();
        require(cast.getTrackedIngots().isEmpty() && !cast.isRemoved(), "Sweep missed the intended target");
        return item;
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

    private void avatarFactors() {
        CoreAbility punch = CoreAbility.getAbility(RapidPunch.class);
        require(punch != null && AvatarState.getValue(4, punch, "Hits") == 10
                && AvatarState.getValue(2.0, punch, "Damage") == 3.0
                && AvatarState.getValue(2500, punch, "Cooldown") == 1000,
                "RapidPunch cached Avatar modifiers");
        require(AttributeCache.referenceAvatarFactor("grapple-range") == 2.5
                && AttributeCache.referenceAvatarFactor("SelfDamage") == 1
                && AttributeCache.referenceAvatarFactor("StaminaCost") == 1
                && AttributeCache.referenceAvatarFactor("MaxShots") == 1
                && AttributeCache.referenceAvatarFactor("DamageEnabled") == 1,
                "Fixed range, resource, budget or switch scaling");
    }

    private void chiContact() {
        second.grant.setPermission("bending.ability.RapidPunch", true);
        second.profile.addElement(Element.CHI);
        second.select("RapidPunch");
        try {
            aimedPunches();
        } finally {
            for (RapidPunch cast : List.copyOf(CoreAbility.getAbilities(two, RapidPunch.class))) cast.remove();
            if (second.profile.isOnCooldown("RapidPunch")) second.profile.removeCooldown("RapidPunch");
        }
    }

    private void placeSparringTarget() {
        placeSparringTarget(false);
    }

    private void placeSparringTarget(boolean mobile) {
        if (sparring != null && sparring.isValid()) sparring.remove();
        sparring = two.getWorld().spawn(at(-2, 0, 2), Cow.class, c -> {
            if (!mobile) c.setAI(false);
            c.setPersistent(false);
        });
        Location stance = at(-2, 0, 0);
        if (mobile) stance.add(0, 0, .75);
        stance.setDirection(sparring.getBoundingBox().getCenter().subtract(stance.toVector().add(new Vector(0, two.getEyeHeight(), 0))));
        require(sparring.isValid() && two.teleport(stance), "Sparring setup");
    }

    private void nativeSwing() {
        Bukkit.getPluginManager().callEvent(new org.bukkit.event.player.PlayerInteractEvent(two,
                org.bukkit.event.block.Action.LEFT_CLICK_AIR, null, null, org.bukkit.block.BlockFace.SELF,
                org.bukkit.inventory.EquipmentSlot.HAND));
    }

    private void swingBeforeVeto() {
        placeSparringTarget();
        rapidStarts = 0;
        observedMelee = false;
        double before = Stamina.remaining(two);
        nativeSwing();
        require(rapidStarts == 0 && before == Stamina.remaining(two), "Provisional swing started before contact");
        blockMelee = true;
        try { sparring.damage(1, two); } finally { blockMelee = false; }
        require(observedMelee && rapidStarts == 0 && before == Stamina.remaining(two),
                "Later vetoed contact started a strike or spent stamina");
    }

    private void unclaimedSwing() {
        require(rapidStarts == 0 && !CoreAbility.hasAbility(two, RapidPunch.class)
                && !second.profile.isOnCooldown("RapidPunch"), "Vetoed swing fired on a later tick");
        double before = Stamina.remaining(two);
        nativeSwing();
        require(rapidStarts == 0 && before == Stamina.remaining(two), "Unclaimed swing fired synchronously");
    }

    private void startScheduledPunch() {
        for (RapidPunch cast : List.copyOf(CoreAbility.getAbilities(two, RapidPunch.class))) cast.remove();
        if (second.profile.isOnCooldown("RapidPunch")) second.profile.removeCooldown("RapidPunch");
        scheduledPunch = null;
        rapidSamples.clear();
        placeSparringTarget(burst == Burst.MOBILE);
        var maximum = sparring.getAttribute(Attribute.MAX_HEALTH);
        var resistance = sparring.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        require(maximum != null && resistance != null, "Missing sparring attributes");
        maximum.setBaseValue(40);
        sparring.setHealth(40);
        if (burst != Burst.MOBILE) resistance.setBaseValue(1);
        rapidOrigin = sparring.getLocation();
        rapidStarts = rapidHits = rapidNativeHits = rapidNativeVetoes = 0;
        rapidStamina = Stamina.remaining(two);
        rapidStartNanos = System.nanoTime();
        // One real Bukkit contact. PSH must consume the vanilla hit and schedule the entire burst.
        sparring.damage(1, two);
        scheduledPunch = CoreAbility.getAbility(two, RapidPunch.class);
        getLogger().info("COMBATCHECK RAPID " + burst + " admission tick=" + tick + " abilityTick=" + CoreAbility.getCurrentTick()
                + " health=" + sparring.getHealth() + " stamina=" + rapidStamina + "->" + Stamina.remaining(two)
                + " expected=" + switch (burst) {
                    case EXIT -> "1x2 then lost reach";
                    case VETO -> "zero confirmed hits after native veto";
                    default -> "4x2 over 4 ticks";
                } + ", 80 stamina once");
        require(rapidStarts == 1 && scheduledPunch != null && scheduledPunch.getTarget() == sparring
                && scheduledPunch.getNumPunches() == 0 && rapidHits == 0 && sparring.getHealth() == 40
                && Math.abs(Stamina.remaining(two) - (rapidStamina - 80)) < .001,
                "Melee did not admit exactly one paid burst without vanilla damage");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void rapidNativeDamage(EntityDamageEvent event) {
        if (scheduledPunch != null && event.getEntity() == sparring && DamageHandler.isReceivingDamage(sparring)
                && event.getFinalDamage() > 0) rapidNativeHits++;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void rapidProgress(AbilityProgressEvent event) {
        if (scheduledPunch == null || event.getAbility() != scheduledPunch) return;
        // CoreAbility fires this after progress, including the final strike that removes the cast.
        RapidSample sample = new RapidSample(tick, CoreAbility.getCurrentTick(), (System.nanoTime() - rapidStartNanos) / 1_000_000,
                scheduledPunch.getNumPunches(), rapidNativeHits, sparring.getHealth(), Stamina.remaining(two),
                sparring.getLastDamage(), sparring.getNoDamageTicks(), sparring.getLocation().distance(two.getLocation()));
        rapidSamples.add(sample);
        getLogger().info("COMBATCHECK RAPID " + burst + " " + sample);
    }

    private void finishScheduledPunch() {
        long elapsed = CoreAbility.getCurrentTick() - scheduledPunch.getStartTick();
        int expectedHits = burst == Burst.EXIT ? 1 : 4;
        getLogger().info("COMBATCHECK RAPID " + burst + " elapsedTicks=" + elapsed + " starts=" + rapidStarts
                + " attempts=" + rapidHits + " native=" + rapidNativeHits + " health=" + sparring.getHealth()
                + " stamina=" + Stamina.remaining(two) + " frames=" + rapidSamples.size());
        require(elapsed == 6 && rapidStarts == 1 && rapidHits == expectedHits && rapidNativeHits == expectedHits
                && (burst == Burst.EXIT ? !rapidSamples.isEmpty() : rapidSamples.size() == 4),
                "Expected " + expectedHits + " scheduled native hits during six ticks");
        for (int i = 0; i < rapidSamples.size(); i++) {
            RapidSample sample = rapidSamples.get(i);
            int hits = Math.min(expectedHits, i + 1);
            require(sample.serverTick() == rapidSamples.getFirst().serverTick() + i
                    && sample.abilityTick() == scheduledPunch.getStartTick() + i
                    && sample.hits() == hits && sample.nativeHits() == hits
                    && Math.abs(sample.health() - (40 - 2 * hits)) < .001
                    && Math.abs(sample.stamina() - (rapidStamina - 80)) < .001,
                    "Wrong cadence, damage or stamina on scheduled strike " + (i + 1) + " " + sample);
        }
        require(scheduledPunch.isRemoved() && !CoreAbility.hasAbility(two, RapidPunch.class)
                && !DamageHandler.isReceivingDamage(sparring)
                && (burst != Burst.STILL || sparring.getLocation().distanceSquared(rapidOrigin) < .001)
                && Math.abs(sparring.getHealth() - (40 - 2 * expectedHits)) < .001
                && Math.abs(Stamina.remaining(two) - (rapidStamina - 80)) < .001,
                "Expected " + (2 * expectedHits) + " total damage, one activation cost and a finished burst");
    }

    private void checkVetoedPunch() {
        require(rapidStarts == 1 && rapidHits == 1 && rapidNativeVetoes == 1 && rapidNativeHits == 0
                && rapidSamples.size() == 1 && rapidSamples.getFirst().abilityTick() == scheduledPunch.getStartTick()
                && scheduledPunch.getNumPunches() == 0 && scheduledPunch.isRemoved()
                && !CoreAbility.hasAbility(two, RapidPunch.class) && !DamageHandler.isReceivingDamage(sparring)
                && Math.abs(Stamina.remaining(two) - (rapidStamina - 80)) < .001,
                "Veto must end the paid burst without confirming a hit");
        require(sparring.getHealth() == 37 && sparring.getLastDamage() == 3, "Veto lost prior damage threshold");
        sparring.damage(3);
        require(sparring.getHealth() == 37, "Ordinary hit bypassed the preserved damage window");
    }

    private void immobilizeBudget() {
        scheduledPunch = null;
        burst = null;
        placeSparringTarget();
        second.grant.setPermission("bending.ability.Immobilize", true);
        double before = Stamina.remaining(two);
        List<FootRestraint> holds = new ArrayList<>();
        try {
            for (int i = 0; i < 16; i++) {
                FootRestraint hold = FootRestraint.apply(sparring, () -> {});
                require(hold != null, "Could not fill restraint slots");
                holds.add(hold);
            }
            Immobilize denied = new Immobilize(two, sparring);
            require(denied.isStarted() && denied.isRemoved() && before == Stamina.remaining(two)
                    && !second.profile.isOnCooldown("Immobilize"), "Refused hold charged stamina or recovery");
        } finally {
            for (FootRestraint hold : holds) hold.close();
        }
        Immobilize accepted = new Immobilize(two, sparring);
        require(accepted.isStarted() && !accepted.isRemoved() && !second.profile.isOnCooldown("Immobilize")
                && Math.abs(Stamina.remaining(two) - (before - 60)) < .001, "Successful hold did not pay exactly once");
        accepted.remove();
        require(second.profile.isOnCooldown("Immobilize"), "Missing Immobilize release recovery");
    }

    private void admitParalyze() {
        placeSparringTarget();
        second.grant.setPermission("bending.ability.Paralyze", true);
        second.select("Paralyze");
        double before = Stamina.remaining(two);
        double health = sparring.getHealth();
        sparring.damage(1, two);
        require(CoreAbility.hasAbility(two, Paralyze.class) && sparring.getHealth() == health - 1
                && paralyzeRecoveries == 0 && !second.profile.isOnCooldown("Paralyze")
                && Math.abs(Stamina.remaining(two) - (before - 80)) < .001,
                "Paralyze must retain ordinary contact and wait for the first scheduled hold before recovery");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void paralyzeRecovery(PlayerCooldownChangeEvent event) {
        if (event.getPlayer() == two && event.getAbility().equals("Paralyze")
                && event.getResult() == PlayerCooldownChangeEvent.Result.ADDED) paralyzeRecoveries++;
    }

    private void aimedPunches() {
        placeSparringTarget();
        double before = Stamina.remaining(two);
        // A vetoed native attack still claims its matching swing. It must not be reinterpreted as a new aimed punch.
        blockMelee = true;
        try { sparring.damage(1, two); } finally { blockMelee = false; }
        nativeSwing();
        require(observedMelee && !CoreAbility.hasAbility(two, RapidPunch.class) && before == Stamina.remaining(two),
                "Vetoed melee re-entered as an aimed punch");
        // A direct contact belongs to the damage handler. The swing cannot select a second victim.
        Bukkit.getPluginManager().callEvent(new PlayerSwingEvent(two, one));
        require(!CoreAbility.hasAbility(two, RapidPunch.class), "Direct contact retargeted");
        build(-2, 1, 1);
        Bukkit.getPluginManager().callEvent(new PlayerSwingEvent(two));
        require(!CoreAbility.hasAbility(two, RapidPunch.class) && before == Stamina.remaining(two),
                "Obstructed punch spent stamina or started");
        at(-2, 1, 1).getBlock().setType(Material.AIR, false);

        sparring.setNoDamageTicks(7);
        Bukkit.getPluginManager().callEvent(new PlayerSwingEvent(two));
        require(!CoreAbility.hasAbility(two, RapidPunch.class) && before == Stamina.remaining(two)
                && sparring.getNoDamageTicks() == 7, "Aimed strike bypassed explicit invulnerability");
        sparring.setNoDamageTicks(0);
        // A real hit installs the independent vanilla damage cooldown. Both strikes below run in this tick.
        sparring.damage(3);
        double health = sparring.getHealth();
        double previous = sparring.getLastDamage();
        require(previous == 3 && sparring.getNoDamageTicks() == 0, "Missing sparring damage threshold");
        Bukkit.getPluginManager().callEvent(new PlayerSwingEvent(two));
        RapidPunch denied = CoreAbility.getAbility(two, RapidPunch.class);
        require(denied != null && sparring.equals(denied.getTarget()), "Clear aimed swing missed");
        vetoAbility = true;
        try { denied.progress(); } finally { vetoAbility = false; }
        require(rapidHits == 1 && denied.isRemoved() && sparring.getHealth() == health
                && sparring.getLastDamage() == previous, "Veto lost prior damage threshold");
        second.profile.removeCooldown("RapidPunch");
        Bukkit.getPluginManager().callEvent(new PlayerSwingEvent(two));
        RapidPunch accepted = CoreAbility.getAbility(two, RapidPunch.class);
        require(accepted != null && sparring.equals(accepted.getTarget()), "Second aimed swing missed");
        accepted.progress();
        require(rapidHits == 2 && accepted.getNumPunches() == 1
                && Math.abs(health - sparring.getHealth() - accepted.getDamage()) < .001
                && Math.abs(sparring.getLastDamage() - accepted.getDamage()) < .001
                && !DamageHandler.isReceivingDamage(sparring), "Rapid strike did not apply full damage");
        double after = sparring.getHealth();
        sparring.damage(accepted.getDamage());
        require(sparring.getHealth() == after, "Rapid strike removed ordinary damage protection");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void start(AbilityStartEvent event) {
        if (event.getAbility() instanceof RapidPunch punch && punch.getPlayer() == two) rapidStarts++;
        if (vetoClipStart && event.getAbility() instanceof MetalClips cast && one.equals(cast.getPlayer())) {
            clipStarts++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void velocity(AbilityVelocityAffectEntityEvent event) {
        if (fireTarget != null && fireTarget.equals(event.getAffected()) && event.getAbility() instanceof FireBlast)
            firePushes++;
        if (vetoThrow && event.getAbility() instanceof MetalClips && two.equals(event.getAffected())) {
            throwAttempts++;
            event.setCancelled(true);
        }
        if (vetoJet && event.getAbility() instanceof FireJet && one.equals(event.getAffected())) {
            jetEvents++;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void item(ItemSpawnEvent event) {
        Item drop = event.getEntity();
        if (watchingClips && drop.getItemStack().getType() == Material.IRON_INGOT
                && drop.getWorld() == one.getWorld() && drop.getLocation().distanceSquared(one.getLocation()) < 16)
            clipDrops.add(drop);
        if (vetoDrop && drop.getItemStack().getType() == Material.IRON_INGOT
                && drop.getWorld() == one.getWorld() && (drop.getLocation().distanceSquared(one.getLocation()) < .000001
                    || drop.getLocation().distanceSquared(one.getEyeLocation()) < .000001)) {
            refused.add(drop);
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void ability(AbilityDamageEntityEvent event) {
        if (grantImmunity && probe != null && probe.equals(event.getEntity())) DamageHandler.setImmunity(probe, true);
        if (sparring != null && sparring.equals(event.getEntity()) && event.getAbility() instanceof RapidPunch) {
            rapidHits++;
            if (vetoAbility) event.setCancelled(true);
        }
        if (cow != null && cow.equals(event.getEntity()) && event.getAbility() == clips) {
            abilityEvents++;
            if (vetoAbility) event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void meleeGuard(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
        if (blockMelee && event.getDamager() == two && event.getEntity() == sparring
                && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
            observedMelee = true;
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damageEvent(EntityDamageEvent event) {
        if (burst == Burst.VETO && event.getEntity() == sparring && DamageHandler.isReceivingDamage(sparring)) {
            rapidNativeVetoes++;
            event.setCancelled(true);
        }
        if (watchProbe && probe != null && probe.equals(event.getEntity())) {
            event.setCancelled(true);
            if (++probeEvents <= 2) {
                nestedAccepted |= DamageHandler.rapidDamage(probe, 2, clips);
                if (replaceWindow) {
                    probe.setLastDamage(7);
                    probe.setNoDamageTicks(7);
                }
                else probe.setHealth(probe.getHealth() - 1);
            }
        }
        if (cow != null && cow.equals(event.getEntity())) nativeEvents++;
        if (vetoDamage != null && vetoDamage.equals(event.getEntity())) {
            event.setCancelled(true);
            if (vetoDamage == fireTarget && DamageHandler.isReceivingDamage(fireTarget)) {
                // A separate effect changes health before the cancelled Bukkit hit returns.
                fireVetoes++;
                fireTarget.setHealth(fireTarget.getHealth() - 1);
            }
            if (watchingClips && vetoDamage == two) clipVetoes++;
            else if (vetoDamage == two && armor != null) wardDuring = armor.getGoldHearts();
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
        if (clipTrial != null) check("cleanup-metal-control", this::cleanupMetalControl);
        HandlerList.unregisterAll((Listener) this);
        check("cleanup-casts", () -> {
            if (second != null) {
                com.projectsevenhavens.chiblocking.ChiContact.discardAim(two);
                for (Paralyze cast : List.copyOf(CoreAbility.getAbilities(two, Paralyze.class))) cast.remove();
                for (Immobilize cast : List.copyOf(CoreAbility.getAbilities(two, Immobilize.class))) cast.remove();
                if (second.profile.isOnCooldown("Paralyze")) second.profile.removeCooldown("Paralyze");
                if (second.profile.isOnCooldown("Immobilize")) second.profile.removeCooldown("Immobilize");
                for (RapidPunch cast : List.copyOf(CoreAbility.getAbilities(two, RapidPunch.class))) cast.remove();
                if (second.profile.isOnCooldown("RapidPunch")) second.profile.removeCooldown("RapidPunch");
            }
            for (CoreAbility cast : casts.reversed()) if (cast.isStarted() && !cast.isRemoved()) cast.remove();
            for (TempBlock layer : layers.reversed()) layer.revertBlock();
            if (cow != null && cow.isValid()) cow.remove();
            if (sparring != null && sparring.isValid()) sparring.remove();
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
