package checks;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.event.AbilityStartEvent;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.dark.Sap;
import com.projectsevenhavens.spirit.ability.dark.combo.Infest;
import com.projectsevenhavens.spirit.ability.light.LightShot;
import com.projectsevenhavens.spirit.ability.light.Wish;
import com.projectsevenhavens.spirit.ability.light.Wish2;
import com.projectsevenhavens.spirit.ability.light.combo.Awakening;
import com.projectsevenhavens.spirit.listeners.Abilities;
import com.projectsevenhavens.spirit.utilities.WishShield;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.util.ProjectileVisual;
import com.projectsevenhavens.util.TempBlock;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/** Disposable stock server only. Combo constructors exercise the payload, not gesture recognition. */
public final class FieldsCheck extends JavaPlugin implements Listener {
    private record Saved(Player player, BendingPlayer bp, Location at, int slot, double health,
                         int food, float saturation, float exhaustion, boolean sneak, List<Element> elements,
                         HashMap<Integer,String> binds, PermissionAttachment permissions) {}
    private final List<Saved> saved = new ArrayList<>();
    private final List<Block> pad = new ArrayList<>();
    private final List<Entity> fixtures = new ArrayList<>();
    private final List<Entity> bodies = new ArrayList<>();
    private final List<BlockDisplay> roots = new ArrayList<>();
    private final SpiritShards motion = new SpiritShards(4);
    private final DisplayMotion.Path strand = new DisplayMotion.Path(3);
    private final DisplayMotion.Path shortRod = new DisplayMotion.Path(2);
    private final DisplayMotion.Path resized = new DisplayMotion.Path(2);
    private final DisplayMotion pillar = new DisplayMotion();
    private Player one, two;
    private Location home;
    private Block flower, guarded;
    private Cow victim, safe;
    private Sap sap;
    private Infest infest;
    private Awakening awakening;
    private Creeper hostile;
    private LightShot shot;
    private List<BlockDisplay> shotParts = List.of();
    private Location firstShotFrame;
    private List<BlockDisplay> flashParts = List.of();
    private List<BlockDisplay> shotDebris = List.of();
    private int impactTick;
    private Wish original;
    private Wish2 alternate;
    private List<BlockDisplay> releaseBeams = List.of();
    private double sapBalance, wishHealing;
    private int beamContacts, wishGrants;
    private boolean healedBeforeBuffs;
    private BukkitTask task;
    private String stage = "setup";
    private int tick, foodCalls, vetoes, hits, denials, heals, starts;
    private boolean started, challengeFood, challengeField, nested;

    @Override public void onEnable() { Bukkit.getPluginManager().registerEvents(this, this); }

    private boolean local(Player p) {
        return p != null && p.isOnline() && p.getAddress() != null && p.getAddress().getAddress() != null
                && p.getAddress().getAddress().isLoopbackAddress();
    }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String alias, String[] args) {
        if (sender != Bukkit.getConsoleSender() || args.length != 1 || !"start".equalsIgnoreCase(args[0])) return false;
        if (started) { getLogger().warning("FIELDS_CHECK already started"); return true; }
        one = Bukkit.getPlayerExact("AuditOne");
        two = Bukkit.getPlayerExact("AuditTwo");
        if (!local(one) || !local(two) || Bukkit.getOnlinePlayers().size() != 2 || one.getWorld() != two.getWorld()) {
            getLogger().warning("FIELDS_CHECK FAILED setup requires only two local audit players in the same world");
            return true;
        }
        started = true;
        task = Bukkit.getScheduler().runTaskTimer(this, this::advance, 1, 1);
        getLogger().info("FIELDS_CHECK START");
        return true;
    }

    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    private void advance() {
        try {
            check(local(one) && local(two) && Bukkit.getOnlinePlayers().size() == 2, "players changed");
            ++tick;
            if (tick >= 21 && tick <= 42) checkMotion(tick - 21);
            if (shot != null && shot.isRemoved() && (impactTick == 0 || tick == impactTick + 14)) checkShotDebris();
            switch (tick) {
                case 20 -> setup();
                case 28 -> openSap();
                case 53 -> sapBalance = Stamina.remaining(one);
                case 73 -> {
                    stage = "Sap pulse and hunger";
                    check(Math.abs(sapBalance - Stamina.remaining(one) - 16) < 1e-6, "Sap one-second drain");
                    check(!sap.isRemoved() && one.getFoodLevel() == 12, "expected two hunger charges");
                    check(vetoes == 1 && victim.getHealth() == 10 && heals == 0 && one.getHealth() == 12,
                            "vetoed damage paid healing or missed pulse");
                }
                case 94 -> {
                    stage = "Sap confirmed damage and capped heal";
                    check(hits == 1 && heals == 1 && victim.getHealth() < 10 && one.getHealth() > 12
                            && one.getHealth() <= 12 + (10 - victim.getHealth()), "damage/healing mismatch");
                    check(denials > 0 && safe.getHealth() == 10, "protected cow");
                    one.getInventory().setHeldItemSlot(2);
                }
                case 98 -> {
                    stage = "Sap slot exit";
                    check(sap.isRemoved() && !CoreAbility.hasAbility(one, Sap.class)
                            && saved.get(0).bp().isOnCooldown("Sap"), "channel leaked or no cooldown");
                    RegionProtection.unloadPlugin(this);
                    one.setSneaking(false);
                    victim.remove();
                    safe.remove();
                    openInfest();
                }
                case 104 -> {
                    stage = "Infest visual roots";
                    roots.addAll(home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                            .filter(e -> e.getLocation().distanceSquared(home) < .1).toList());
                    check(!infest.isRemoved() && roots.size() == 32 && roots.stream().noneMatch(Entity::isPersistent),
                            "expected 32 temporary roots, got " + roots.size());
                    protectOwner(two);
                }
                case 108 -> {
                    stage = "Infest region revocation";
                    check(denials > 0 && infest.isRemoved() && !CoreAbility.hasAbility(two, Infest.class)
                            && roots.stream().noneMatch(Entity::isValid), "field or roots survived protection");
                    RegionProtection.unloadPlugin(this);
                    openAwakening();
                }
                case 123 -> {
                    stage = "Awakening summons and plants";
                    check(saved.get(0).bp().isOnCooldown("Awakening"), "no cooldown after summoning");
                    check(!awakening.isRemoved() && bodies.size() >= 3 && bodies.size() <= 4, "summons=" + bodies.size());
                    check(bodies.stream().allMatch(e -> e instanceof Mob m && m.isValid() && !m.hasAI()
                            && !m.hasGravity() && !m.isCollidable() && m.isSilent() && m.isInvulnerable()
                            && !m.isPersistent() && m.isGlowing()), "unsafe summon flags");
                    check(denials > 0 && guarded.getType() == Material.POPPY && !TempBlock.isTempBlock(guarded),
                            "protected flower changed");
                    check(flower.getType().isAir() && TempBlock.isTempBlock(flower), "flower not leased");
                    check(beamContacts == 1, "expected one early beam, got " + beamContacts);
                }
                case 127 -> {
                    stage = "Awakening shared attack interval";
                    check(beamContacts == 1, "another companion fired during the first twenty ticks");
                }
                case 144 -> {
                    check(beamContacts == 2, "second shooter did not land a single beam, contacts=" + beamContacts);
                    protectOwner(one);
                }
                case 149 -> {
                    stage = "Awakening cleanup";
                    check(denials > 0 && awakening.isRemoved() && !CoreAbility.hasAbility(one, Awakening.class)
                            && saved.get(0).bp().isOnCooldown("Awakening"), "no exit or cooldown");
                    check(bodies.stream().noneMatch(Entity::isValid) && flower.getType() == Material.DANDELION
                            && guarded.getType() == Material.POPPY && !TempBlock.isTempBlock(flower), "body or plant leak");
                    RegionProtection.unloadPlugin(this);
                    hostile.remove();
                }
                case 158 -> {
                    for (var shape : ProjectileVisual.Shape.values()) checkProjectile(shape);
                }
                case 170 -> openShot();
                case 171 -> {
                    stage = "LightShot holds the launch pose for its spawn tick";
                    check(shotParts.stream().allMatch(d -> d.isValid()
                            && one.getBoundingBox().contains(d.getLocation().toVector())),
                            "crystal skipped its launch pose");
                }
                case 172 -> {
                    stage = "LightShot leaves the caster on its first flight sample";
                    firstShotFrame = shot.getLocation().clone();
                    check(shotParts.containsAll(checkParts(ProjectileVisual.Shape.LIGHT, firstShotFrame))
                            && !one.getBoundingBox().contains(firstShotFrame.toVector()),
                            "crystal did not take off or replaced its parts");
                }
                case 173 -> {
                    stage = "Detached LightShot in flight";
                    check(!shot.isRemoved(), "shot ended before reaching the target");
                    check(shot.getLocation().distance(firstShotFrame) > .79
                            && shotParts.stream().allMatch(piece -> piece.isValid()
                            && piece.getLocation().distanceSquared(firstShotFrame) < .000001),
                            "crystal updated early or shot simulation stalled");
                }
                case 177 -> {
                    stage = "LightShot expanding flash";
                    check(shot.isRemoved() && shotParts.stream().noneMatch(Entity::isValid),
                            "shot or crystal still active during impact");
                    flashParts = shotDisplays().stream().filter(d -> !shotDebris.contains(d)).toList();
                    fixtures.addAll(flashParts);
                    check(flashParts.size() >= 6 && flashParts.size() <= 12, "flash count=" + flashParts.size());
                    check(flashParts.stream().allMatch(d -> !d.isPersistent() && !d.hasGravity() && d.isInvulnerable()
                            && d.getBrightness() != null && d.getBrightness().getBlockLight() == 15
                            && List.of(Material.PEARLESCENT_FROGLIGHT, Material.QUARTZ_BLOCK, Material.OCHRE_FROGLIGHT)
                                .contains(d.getBlock().getMaterial())), "flash materials or flags");
                }
                case 181 -> {
                    stage = "Detached LightShot burst";
                    check(shot.isRemoved() && denials > 0, "shot did not burst or consult protection");
                    check(shotParts.stream().noneMatch(Entity::isValid), "LightShot crystal survived burst");
                    for (var effect : List.of(PotionEffectType.REGENERATION, PotionEffectType.HEALTH_BOOST, PotionEffectType.RESISTANCE)) {
                        check(victim.hasPotionEffect(effect) && !safe.hasPotionEffect(effect), "shot recipients for " + effect);
                    }
                    RegionProtection.unloadPlugin(this);
                    victim.remove();
                    safe.remove();
                }
                case 188 -> {
                    stage = "LightShot flash cleanup";
                    check(flashParts.stream().noneMatch(Entity::isValid)
                            && shotDisplays().stream().allMatch(d -> shotDebris.contains(d)
                                    && d.getScoreboardTags().contains("psh.debris")),
                            "LightShot flash survived its last frame");
                }
                case 195 -> openWishes();
                case 225 -> releaseWishes();
                case 233 -> {
                    stage = "Wish2 detached wait";
                    check(releaseBeams.stream().noneMatch(Entity::isValid) && !alternate.isRemoved()
                            && saved.get(1).bp().isOnCooldown("Wish2"), "release must clean beams and start the cooldown");
                }
                case 343 -> {
                    check(wishGrants == 0 && !alternate.isRemoved() && two.getHealth() == 12,
                            "Wish2 paid before the 120-tick wait");
                }
                case 349 -> {
                    stage = "Wish2 delayed healing and fractional shield";
                    check(alternate.isRemoved() && saved.get(1).bp().isOnCooldown("Wish2")
                            && wishGrants == 1 && wishHealing == 4 && healedBeforeBuffs && two.getHealth() >= 16,
                            "Wish2 did not pay exactly once before its buffs");
                    double maximum = two.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
                    var regeneration = two.getPotionEffect(PotionEffectType.REGENERATION);
                    var boost = two.getPotionEffect(PotionEffectType.HEALTH_BOOST);
                    var shield = two.getPotionEffect(PotionEffectType.ABSORPTION);
                    check(regeneration != null && regeneration.getAmplifier() == 5 && Math.abs(regeneration.getDuration() - 46) <= 1
                            && boost != null && boost.getAmplifier() == 9 && Math.abs(boost.getDuration() - 596) <= 1,
                            "Wish2 buffs at tick 349, regeneration=" + regeneration + ", health boost=" + boost + ", max=" + maximum);
                    double expected = maximum * .325;
                    check(shield != null && shield.getAmplifier() == (int) Math.ceil(expected / 4) - 1
                            && Math.abs(shield.getDuration() - 596) <= 1 && Math.abs(two.getAbsorptionAmount() - expected) < .001,
                            "Wish2 absorption=" + two.getAbsorptionAmount() + ", expected=" + expected
                                    + ", max=" + maximum + ", effect=" + shield);
                    WishShield.release(two);
                    check(two.getAbsorptionAmount() == 0 && !two.hasPotionEffect(PotionEffectType.ABSORPTION),
                            "Wish2 shield survived release, absorption=" + two.getAbsorptionAmount());
                    stage = "restore";
                    cleanup();
                    getLogger().info("FIELDS_CHECK PASS");
                    return;
                }
                default -> { return; }
            }
            getLogger().info("FIELDS_CHECK OK tick=" + tick + " " + stage);
        } catch (Throwable failure) {
            getLogger().log(Level.SEVERE, "FIELDS_CHECK FAILED tick=" + tick + " " + stage, failure);
            if (task != null) cleanup();
        }
    }

    private void setup() {
        World world = one.getWorld();
        check(world.getPVP() && world.getDifficulty() != Difficulty.PEACEFUL && Stamina.enabled(), "stock settings");
        for (Player p : List.of(one, two)) {
            var bp = BendingPlayer.getBendingPlayer(p);
            check(bp != null && !p.isDead() && !p.isInsideVehicle() && p.getGameMode() == GameMode.SURVIVAL,
                    "loaded survival player required");
            check(p.getAbsorptionAmount() == 0 && !p.hasPotionEffect(PotionEffectType.ABSORPTION)
                    && !p.hasPotionEffect(PotionEffectType.REGENERATION) && !p.hasPotionEffect(PotionEffectType.RESISTANCE)
                    && !p.hasPotionEffect(PotionEffectType.HEALTH_BOOST), "unmodified light-effect fixture required");
            var perms = p.addAttachment(this);
            saved.add(new Saved(p, bp, p.getLocation(), p.getInventory().getHeldItemSlot(), p.getHealth(),
                    p.getFoodLevel(), p.getSaturation(), p.getExhaustion(), p.isSneaking(),
                    List.copyOf(bp.getElements()), new HashMap<>(bp.getAbilities()), perms));
            perms.setPermission("bending.stamina.bypass", false);
            for (String name : List.of("Sap", "Awakening", "Infest", "Wish", "Wish2", "LightShot"))
                perms.setPermission("bending.ability." + name, true);
            bp.addElement(SpiritElement.DARK);
            if (p == one) bp.addElement(SpiritElement.LIGHT);
            p.setSneaking(false);
        }
        home = new Location(world, one.getLocation().getBlockX() + .5, world.getMaxHeight() - 14,
                one.getLocation().getBlockZ() + .5);
        for (int x = -6; x <= 14; ++x) for (int z = -6; z <= 6; ++z) for (int y = -1; y <= 4; ++y)
            check(home.clone().add(x,y,z).getBlock().getType() == Material.AIR, "test space occupied");
        for (int x = -6; x <= 14; ++x) for (int z = -6; z <= 6; ++z) {
            var block = home.clone().add(x,-1,z).getBlock();
            block.setType(Material.SEA_LANTERN, false);
            pad.add(block);
        }
        check(one.teleport(home) && two.teleport(home.clone().add(12,0,0)), "position");
    }

    private Cow cow(double z) {
        Cow cow = home.getWorld().spawn(home.clone().add(0,0,z), Cow.class, m -> {
            m.setAI(false);
            m.setAdult();
            m.setPersistent(false);
            m.setSilent(true);
        });
        fixtures.add(cow);
        check(cow.isValid() && cow.getHealth() == 10, "cow fixture");
        return cow;
    }

    private void openSap() {
        stage = "Sap canceled hunger and nested start";
        victim = cow(1.3);
        safe = cow(-1.3);
        one.setFoodLevel(14);
        one.setSaturation(8);
        one.setExhaustion(0);
        one.setHealth(12);
        one.getInventory().setHeldItemSlot(0);
        var bp = saved.get(0).bp();
        bp.bindAbility("Sap", 1);
        one.setSneaking(true);
        RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
            if (p != one || at.getBlockZ() != safe.getLocation().getBlockZ()) return false;
            denials++;
            return true;
        });
        double before = Stamina.remaining(one);
        challengeFood = true;
        try { Abilities.sneak(one, bp); } finally { challengeFood = false; }
        check(foodCalls == 1 && !nested && !CoreAbility.hasAbility(one, Sap.class) && !bp.isOnCooldown("Sap")
                && one.getFoodLevel() == 14 && before == Stamina.remaining(one), "opening veto leaked");
        stage = "Sap accepted";
        Abilities.sneak(one, bp);
        sap = CoreAbility.getAbility(one, Sap.class);
        check(sap != null && one.getFoodLevel() == 13 && Math.abs(before - Stamina.remaining(one) - 16) < 1e-6, "Sap cost");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void food(FoodLevelChangeEvent event) {
        if (!challengeFood || event.getEntity() != one) return;
        event.setCancelled(true);
        if (++foodCalls == 1) nested = new Sap(one).isStarted();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(AbilityDamageEntityEvent event) {
        if (awakening != null && event.getAbility() == awakening && event.getEntity() == hostile) {
            // Count contacts while keeping the stationary target alive and unmoved for the next shooter.
            beamContacts++;
            event.setCancelled(true);
            return;
        }
        if (sap == null || event.getAbility() != sap || event.getEntity() != victim) return;
        if (vetoes == 0) { vetoes++; event.setCancelled(true); }
        else hits++;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void heal(EntityRegainHealthEvent event) {
        if (alternate != null && !alternate.isRemoved() && event.getEntity() == two
                && event.getRegainReason() == EntityRegainHealthEvent.RegainReason.CUSTOM) {
            wishGrants++;
            wishHealing = event.getAmount();
            healedBeforeBuffs = !two.hasPotionEffect(PotionEffectType.HEALTH_BOOST) && two.getAbsorptionAmount() == 0;
        }
        if (sap != null && !sap.isRemoved() && event.getEntity() == one
                && event.getRegainReason() == EntityRegainHealthEvent.RegainReason.CUSTOM) {
            heals++;
            event.setAmount(100);
        }
    }

    private void protectOwner(Player owner) {
        denials = 0;
        RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
            if (p != owner) return false;
            denials++;
            return true;
        });
    }

    private void openInfest() {
        stage = "Infest denied and canceled";
        check(one.teleport(home.clone().add(12,0,0)) && two.teleport(home), "swap");
        var bp = saved.get(1).bp();
        double before = Stamina.remaining(two);
        protectOwner(two);
        check(!new Infest(two).isStarted() && denials > 0, "protected start");
        RegionProtection.unloadPlugin(this);
        challengeField = true;
        try { check(!new Infest(two).isStarted(), "veto failed"); } finally { challengeField = false; }
        check(starts == 1 && !nested && !bp.isOnCooldown("Infest") && Stamina.remaining(two) == before,
                "nested field or lost cost");
        stage = "Infest accepted";
        infest = new Infest(two);
        check(infest.isStarted() && bp.isOnCooldown("Infest") && Math.abs(before - Stamina.remaining(two) - 60) < 1e-6, "Infest cost");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void field(AbilityStartEvent event) {
        if (!challengeField || !(event.getAbility() instanceof Infest cast) || cast.getPlayer() != two) return;
        event.setCancelled(true);
        if (++starts == 1) nested = new Infest(two).isStarted();
    }

    private void openAwakening() {
        stage = "Awakening accepted";
        check(SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Awakening.AttackInterval") == 20,
                "expected stock twenty-tick Awakening attack interval");
        check(two.teleport(home.clone().add(12,0,0)) && one.teleport(home), "swap back");
        // The first two summons can both see this target. The second beam travels farther.
        hostile = home.getWorld().spawn(home.clone().add(2.7,0,2.5), Creeper.class, mob -> {
            mob.setAI(false);
            mob.setSilent(true);
            mob.setPersistent(false);
        });
        fixtures.add(hostile);
        check(hostile.isValid(), "Awakening target");
        // Stock radius 6 samples these two offsets in the first eight ticks.
        flower = home.clone().add(-3,0,1).getBlock();
        guarded = home.clone().add(0,0,-3).getBlock();
        for (Block b : List.of(flower, guarded)) b.getRelative(0,-1,0).setType(Material.DIRT, false);
        flower.setType(Material.DANDELION, false);
        guarded.setType(Material.POPPY, false);
        denials = 0;
        RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
            if (p != one || !at.getBlock().equals(guarded)) return false;
            denials++;
            return true;
        });
        double before = Stamina.remaining(one);
        awakening = new Awakening(one);
        check(awakening.isStarted() && saved.get(0).bp().isOnCooldown("Awakening")
                && Math.abs(before - Stamina.remaining(one) - 36) < 1e-6, "Awakening activation");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void spawn(CreatureSpawnEvent event) {
        if (awakening != null && !awakening.isRemoved() && event.getLocation().getWorld() == home.getWorld()
                && event.getLocation().distanceSquared(home) < 36
                && event.getEntity().getScoreboardTags().contains("psh_awakening_spirit")) bodies.add(event.getEntity());
    }

    // Four pieces share a cast clock. A slow drift must never delay a visible turn or expansion.
    private void checkMotion(int age) {
        String previousStage = stage;
        stage = "adaptive display tick " + age;
        Location base = home.clone().add(0, 5, 0);
        double x = age <= 12 ? age / 300d : 1 + .1 * (age - 13);
        motion.place(0, base.clone().add(x, 0, 0), Material.QUARTZ_BLOCK, .2f, .2f, .2f, 0, 0);
        motion.place(1, base.clone().add(0, 1, 0), Material.GOLD_BLOCK, .2f, .2f, .2f, age * .1, 0);
        motion.place(2, base.clone().add(0, 2, 0), Material.DIAMOND_BLOCK, .1f + age * .04f, .2f, .2f, 0, 0);
        if (age == 10) motion.hide(3);
        motion.place(3, base.clone().add(0, 3, 0), Material.IRON_BLOCK, .2f, .2f, .2f, 0, 0);
        var parts = home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                .filter(p -> p.isValid() && p.getLocation().distanceSquared(base) <= 10).toList();
        check(parts.size() == 4, "expected four pieces including the immediately replaced one");
        int sample = age / 3 * 3;
        for (var part : parts) {
            var transform = part.getTransformation();
            var material = part.getBlock().getMaterial();
            int period = 3;
            switch (material) {
                case QUARTZ_BLOCK -> {
                    double expected = sample < 15 ? (sample == 9 ? 6 : sample) / 300d : 1 + .1 * (sample - 13);
                    check(Math.abs(part.getLocation().getX() - base.getX() - expected) < .00001,
                            "drift or restart at " + age + " expected x=" + expected);
                    if (sample == 12) period = 6;
                }
                case GOLD_BLOCK -> check(Math.abs(transform.getLeftRotation().y - Math.sin(sample * .05)) < .00001,
                        "spin with a stationary center was delayed");
                case DIAMOND_BLOCK -> check(Math.abs(transform.getScale().x - .1 - sample * .04) < .00001,
                        "growth with a stationary center was delayed");
                case IRON_BLOCK -> {
                    if (age >= 21) period = 6;
                }
                default -> throw new AssertionError("unexpected fixture piece " + material);
            }
            check(part.getTeleportDuration() == period && part.getInterpolationDuration() == period,
                    "mismatched interpolation for " + material + " at " + age + ", expected " + period);
        }
        if (age % 3 == 0) {
            strand.put(0, base);
            strand.put(1, base.clone().add(1, age < 15 ? .01 * age / 3 : .5, 0));
            strand.put(2, base.clone().add(2, 0, 0));
            check(strand.draw(3) == (age != 6 && age != 12 && age != 21),
                    "a moving middle joint did not wake the strand at " + age);
            shortRod.put(0, base);
            shortRod.put(1, base.clone().add(.04, age < 6 ? 0 : .02, 0));
            check(shortRod.draw(2) == (age != 12 && age != 18),
                    "a short pivot was mistaken for a stationary rod at " + age);
            resized.put(0, base);
            resized.put(1, base.clone().add(1, 0, 0));
            check(resized.draw(2, age == 6) == (age != 12 && age != 18),
                    "resizing a resting strand was delayed at " + age);
            var block = parts.stream().filter(p -> p.getBlock().getMaterial() == Material.DIAMOND_BLOCK)
                    .findFirst().orElseThrow();
            check(pillar.pose(0, block, base, .5f, age * .1f, .5f, null),
                    "growth without rotation was delayed at " + age);
            if (age <= 6) {
                var orientation = age == 6 ? null : new org.joml.Quaternionf().rotationZ(1);
                check(pillar.pose(1, block, base, .5f, .5f, .5f, orientation),
                        "return to upright was delayed at " + age);
            }
            var shape = block.getTransformation();
            shape.getScale().set(.2f, .4f, .6f);
            shape.getTranslation().set(0, 1, 0);
            shape.getLeftRotation().rotationY((float) Math.PI / 2);
            shape.getRightRotation().identity();
            check(DisplayMotion.center(base, shape).distanceSquared(base.clone().add(.3, 1.2, -.1)) < .000001,
                    "an offset piece was measured at its anchor");
        }
        if (age == 21) {
            motion.close();
            check(parts.stream().noneMatch(Entity::isValid), "quiet pieces survived immediate cleanup");
            getLogger().info("FIELDS_CHECK ADAPTIVE_DISPLAY_PASS quiet=6 moving=3 rotation growth restart replace cleanup pivot resize offset");
        }
        stage = previousStage;
    }

    private List<BlockDisplay> checkParts(ProjectileVisual.Shape shape, Location at) {
        List<Material> expected = switch (shape) {
            case ICE -> List.of(Material.PACKED_ICE, Material.BLUE_ICE);
            case LIGHT -> List.of(Material.PEARLESCENT_FROGLIGHT, Material.QUARTZ_BLOCK, Material.OCHRE_FROGLIGHT);
            case DARK -> List.of(Material.CRYING_OBSIDIAN, Material.AMETHYST_BLOCK, Material.AMETHYST_BLOCK);
        };
        var parts = at.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && d.getLocation().distanceSquared(at) < .01).toList();
        fixtures.addAll(parts);
        var actual = parts.stream().map(d -> d.getBlock().getMaterial()).sorted().toList();
        check(actual.equals(expected.stream().sorted().toList()), shape + " display materials=" + actual);
        check(parts.stream().allMatch(d -> !d.isPersistent() && !d.hasGravity() && d.isInvulnerable()
                && d.getTeleportDuration() == 3 && d.getInterpolationDuration() == 3), shape + " display flags");
        return parts;
    }

    private void checkProjectile(ProjectileVisual.Shape shape) {
        stage = shape + " projectile displays";
        try (var disabled = ProjectileVisual.create(shape, false)) {
            check(disabled == null, shape + " allocated a disabled visual");
        }
        Location start = home.clone().add(0, 3, 0);
        Location end = start.clone().add(0, .5, .5);
        List<BlockDisplay> parts;
        try (var visual = ProjectileVisual.create(shape, true)) {
            check(visual != null && visual.move(start, new Vector(0, 0, 1)), shape + " spawn");
            parts = checkParts(shape, start);
            check(visual.move(end, new Vector(0, 1, 1)), shape + " move");
            check(parts.containsAll(checkParts(shape, end)), shape + " replaced parts in flight");
        }
        check(parts.stream().noneMatch(Entity::isValid), shape + " display survived close");
    }

    private List<BlockDisplay> shotDisplays() {
        return home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && d.getLocation().distanceSquared(shot.getLocation()) <= 36.01).toList();
    }

    // Measure from the actual burst. The flash and its much smaller chips have separate lifetimes.
    private void checkShotDebris() {
        if (impactTick == 0) {
            stage = "LightShot impact debris";
            impactTick = tick;
            shotDebris = shotDisplays().stream().filter(d -> d.getScoreboardTags().contains("psh.debris")).toList();
            fixtures.addAll(shotDebris);
            check(shotDebris.size() >= 6 && shotDebris.stream().allMatch(d -> {
                var size = d.getTransformation().getScale();
                return d.getBlock().getMaterial() == Material.PEARLESCENT_FROGLIGHT
                        && d.getLocation().distanceSquared(shot.getLocation()) < 1
                        && !d.isPersistent() && !d.hasGravity() && d.isInvulnerable()
                        && d.getBrightness() != null && d.getBrightness().getBlockLight() > 0
                        && size.x() > 0 && size.y() > 0 && size.z() > 0
                        && Math.max(size.x(), Math.max(size.y(), size.z())) < .35;
            }), "LightShot chip palette, size or flags, count=" + shotDebris.size());
        } else {
            stage = "LightShot debris cleanup";
            check(shotDebris.stream().noneMatch(Entity::isValid) && shotDisplays().isEmpty(),
                    "LightShot displays survived 14 ticks past impact");
        }
    }

    private void openShot() {
        stage = "LightShot health reserve and detached shot";
        check(one.teleport(home), "face the shot target");
        victim = cow(4);
        safe = cow(-2);
        denials = 0;
        RegionProtection.registerRegionProtection(this, (p, at, ability) -> {
            if (p != one || at.getBlockZ() != safe.getLocation().getBlockZ()) return false;
            denials++;
            return true;
        });
        BendingPlayer bp = saved.get(0).bp();
        bp.bindAbility("LightShot", 4);
        one.getInventory().setHeldItemSlot(3);
        one.setSneaking(true);
        one.setHealth(9);
        double before = Stamina.remaining(one);
        check(!new LightShot(one).isStarted() && one.getHealth() == 9 && Stamina.remaining(one) == before
                && !bp.isOnCooldown("LightShot"), "failed shot charged the caster");
        one.setHealth(10);
        shot = new LightShot(one);
        check(shot.isStarted() && !shot.isRemoved() && one.getHealth() == 2 && bp.isOnCooldown("LightShot")
                && Math.abs(before - Stamina.remaining(one) - 24) < 1e-6, "accepted shot cost or reserve");
        var launch = one.getLocation().add(0, Math.min(1, one.getHeight() * .6), 0);
        shotParts = checkParts(ProjectileVisual.Shape.LIGHT, launch);
        check(shotParts.stream().allMatch(d -> one.getBoundingBox().contains(d.getLocation().toVector())),
                "LightShot did not start inside caster");
        one.setSneaking(false);
        one.getInventory().setHeldItemSlot(7);
    }

    private void openWishes() {
        stage = "Free Wish and Wish2 preparation";
        saved.get(1).bp().addElement(SpiritElement.LIGHT);
        two.setFoodLevel(14);
        two.setHealth(12);
        check(two.getAbsorptionAmount() == 0 && !two.hasPotionEffect(PotionEffectType.HEALTH_BOOST), "wish fixture");
        for (Saved s : saved) {
            Player caster = s.player();
            s.bp().bindAbility(caster == one ? "Wish" : "Wish2", 5);
            caster.getInventory().setHeldItemSlot(4);
            caster.setSneaking(true);
            double before = Stamina.remaining(caster);
            Abilities.sneak(caster, s.bp());
            check(before == Stamina.remaining(caster), "preparation charged stamina");
        }
        original = CoreAbility.getAbility(one, Wish.class);
        alternate = CoreAbility.getAbility(two, Wish2.class);
        check(Wish.isPreparing(one) && Wish2.isPreparing(two), "missing wish preparation");
    }

    private void releaseWishes() {
        stage = "Distinct thirty-tick release thresholds";
        check(original.getRunningTicks() == 30 && alternate.getRunningTicks() == 30, "charge clock");
        double first = Stamina.remaining(one), second = Stamina.remaining(two);
        Wish.release(one);
        Wish2.release(two);
        one.setSneaking(false);
        two.setSneaking(false);
        check(original.isRemoved() && !saved.get(0).bp().isOnCooldown("Wish") && Stamina.remaining(one) == first,
                "Wish should reject an exact-threshold release");
        check(!alternate.isRemoved() && !Wish2.isPreparing(two) && Math.abs(second - Stamina.remaining(two) - 24) < 1e-6,
                "Wish2 exact-threshold release cost");
        releaseBeams = home.getWorld().getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.getLocation().distanceSquared(two.getLocation()) < 25
                        && d.getBlock().getMaterial() == Material.PEARLESCENT_FROGLIGHT).toList();
        check(releaseBeams.size() == 8 && releaseBeams.stream().allMatch(d -> !d.isPersistent()
                && d.getTransformation().getScale().y() == 6f), "eight vertical Wish2 beams");
        saved.get(1).bp().bindAbility("LightShot", 5);
        check("LightShot".equalsIgnoreCase(saved.get(1).bp().getAbilities().get(5)) && !alternate.isRemoved(),
                "rebind canceled a released wish");
    }

    private void cleanup() {
        motion.close();
        task.cancel();
        task = null;
        RegionProtection.unloadPlugin(this);
        if (sap != null && !sap.isRemoved()) sap.remove();
        if (infest != null && !infest.isRemoved()) infest.remove();
        if (awakening != null && !awakening.isRemoved()) awakening.remove();
        if (shot != null && !shot.isRemoved()) shot.remove();
        if (original != null && !original.isRemoved()) original.remove();
        if (alternate != null && !alternate.isRemoved()) alternate.remove();
        if (alternate != null) WishShield.release(two);
        for (Saved s : saved) {
            Player p = s.player();
            if (p == one ? shot == null : alternate == null) continue;
            for (var effect : List.of(PotionEffectType.HEALTH_BOOST, PotionEffectType.REGENERATION, PotionEffectType.RESISTANCE))
                p.removePotionEffect(effect);
        }
        for (Entity e : fixtures) if (e.isValid()) e.remove();
        for (Entity e : bodies) if (e.isValid()) e.remove();
        if (flower != null && flower.getType() == Material.DANDELION) flower.setType(Material.AIR, false);
        if (guarded != null && guarded.getType() == Material.POPPY) guarded.setType(Material.AIR, false);
        boolean returned = true;
        for (Saved s : saved) {
            Player p = s.player();
            s.bp().setAbilities(s.binds());
            s.bp().getElements().retainAll(s.elements());
            s.permissions().remove();
            if (!p.isOnline() || p.isDead()) { returned = false; continue; }
            p.setSneaking(s.sneak());
            p.getInventory().setHeldItemSlot(s.slot());
            p.setFoodLevel(s.food());
            p.setSaturation(s.saturation());
            p.setExhaustion(s.exhaustion());
            p.setHealth(s.health());
            returned &= p.teleport(s.at());
        }
        check(returned, "could not return both players, leaving platform");
        for (Block b : pad) if (b.getType() == Material.SEA_LANTERN || b.getType() == Material.DIRT)
            b.setType(Material.AIR, false);
    }

    @Override public void onDisable() { if (task != null) cleanup(); }
}
