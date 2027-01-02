package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.BlockSource;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** LightForm hotbar modes without changing saved binds. */
public final class LightForm extends LightAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightForm.";
    private static final int FREE = -1, RETURN = -2, ABSENT = -3, SHOT = 5, EXIT = 6;
    private static final String[] NAMES = {"Shower", "Armor", "Attack", "Hover", "Float", "Shoot", "Exit"};
    private static final Map<UUID, Long> HINDERED = new HashMap<>();
    private static final java.util.Set<UUID> OPENING = new java.util.HashSet<>();
    private final Cluster[] clusters = new Cluster[4];
    private final World world;
    private final int oldSlot;
    private final long cooldown;
    private final long[] recoveryTimes = new long[2];
    private double floatStart;
    private final double[] orbitAngles = new double[4];
    private final double[] pose = new double[21];
    private final int[] assignments = new int[16];
    private int activeMask = -1;
    private int motes;
    private long orbitTick = Long.MIN_VALUE;
    private int cadence;
    private boolean committed;
    private boolean closed;

    private static final class Cluster {
        BlockDisplay fragment;
        boolean hidden;
        Location point;
        Vector direction;
        double travel;
        int job = FREE;
        Cluster(Location point) { this.point = point; }
    }

    public LightForm(Player player) {
        super(player);
        world = player == null ? null : player.getWorld();
        oldSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        cooldown = BloodRules.lumen_recovery(SpiritModule.getConfig().getInt(PATH + "Cooldown", BloodTuning.Read_LightForm_Cooldown),
                SpiritModule.getConfig().getInt(PATH + "ReturnTicks", BloodTuning.Read_LightForm_ReturnTicks), recoveryTimes);
        var gate1841 = BloodGate.LightForm_LightForm_gate1.observe(bPlayer == null);
        if (gate1841.probe == 2) gate1841 = gate1841.observe(bPlayer.canCurrentlyBendWithWeapons());
        if (gate1841.probe == 3) gate1841 = gate1841.observe(bPlayer.canBend(this));
        if (gate1841.probe == 4) gate1841 = gate1841.observe(hasAbility(player, LightForm.class));
        if (gate1841.probe == 5) gate1841 = gate1841.observe(hasAbility(player, SelfScale.class));
        if (gate1841.probe == 6) gate1841 = gate1841.observe(MultiAbilityManager.hasMultiAbilityBound(player));
        if (gate1841.probe == 7) gate1841 = gate1841.observe(allowed(player.getLocation()));
        if (gate1841.accept()) return;
        for (int i = 0; i < clusters.length; i++) {
            Cluster c = clusters[i] = new Cluster(orbit(i));
            // An unfinished cluster from a previous form has no display to fly back.
            if (bPlayer.isOnCooldown(key(i))) c.job = ABSENT;
        }
        UUID id = player.getUniqueId();
        if (!OPENING.add(id)) return;
        try {
            start();
        } finally {
            OPENING.remove(id);
        }
        var gate1842 = BloodGate.LightForm_LightForm_gate2.observe(isStarted());
        if (gate1842.probe == 2) gate1842 = gate1842.observe(isRemoved());
        if (gate1842.accept()) return;
        var gate1843 = BloodGate.LightForm_LightForm_gate3.observe(player.getWorld() != world);
        if (gate1843.probe == 2) gate1843 = gate1843.observe(bPlayer.canBend(this));
        if (gate1843.probe == 3) gate1843 = gate1843.observe(allowed(player.getLocation()));
        if (gate1843.probe == 4) gate1843 = gate1843.observe(player.getInventory().getHeldItemSlot() != oldSlot);
        if (gate1843.probe == 5) gate1843 = gate1843.observe(hasAbility(player, SelfScale.class));
        if (gate1843.probe == 6) gate1843 = gate1843.observe(MultiAbilityManager.hasMultiAbilityBound(player));
        if (gate1843.accept()) { remove(); return; }
        committed = true;
        if (!live()) { remove(); return; }
        player.getInventory().setHeldItemSlot(0);
        show();
    }

    private static String key(int i) { return "LightFormFragment" + i; }
    private int mode() { return player.getInventory().getHeldItemSlot(); }
    private boolean live() {
        var policy = BloodGate.LightForm_live;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> committed;
                case 2 -> closed;
                case 3 -> player.isOnline();
                case 4 -> player.isDead();
                case 5 -> player.getWorld() == world;
                case 6 -> MultiAbilityManager.hasMultiAbilityBound(player);
                case 7 -> getName().equalsIgnoreCase(bPlayer.getAbilities().get(oldSlot + 1));
                case 8 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 9 -> allowed(player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    private boolean allowed(Location at) {
        var policy = BloodGate.LightForm_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> at.getWorld() == world;
                case 2 -> at.getBlockY() >= world.getMinHeight();
                case 3 -> at.getBlockY() < world.getMaxHeight();
                case 4 -> world.getWorldBorder().isInside(at);
                case 5 -> world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
                case 6 -> GeneralMethods.isRegionProtectedFromBuild(this, at);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    public static boolean ownsModeInput(Player player) {
        var form = getAbility(player, LightForm.class);
        var decision895 = BloodGate.LightForm_ownsModeInput_decision1.observe(form != null);
        if (decision895.probe == 2) decision895 = decision895.observe(form.committed);
        if (decision895.probe == 3) decision895 = decision895.observe(form.closed);
        return decision895.accept();
    }
    public static String modeName(int slot) {
        return slot >= 0 && slot < NAMES.length ? NAMES[slot] : "";
    }
    public boolean modeToggled(int slot) {
        var policy = BloodGate.LightForm_modeToggled;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> committed;
                case 2 -> closed;
                case 3 -> slot >= 0;
                case 4 -> slot < SHOT;
                case 5 -> active(slot);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    public static boolean modeSlot(Player player, int slot) {
        return ownsModeInput(player);
    }
    private void updateOrbit(long tick) {
        if (orbitTick == tick) return;
        cadence = BloodRules.glow_form(tick, Math.PI, orbitAngles);
        for (int i = 0; i < orbitAngles.length; i++) {
            double angle = orbitAngles[i];
            pose[3 * i] = Math.cos(angle);
            pose[3 * i + 1] = Math.sin(angle * .5);
            pose[3 * i + 2] = Math.sin(angle);
        }
        pose[13] = Math.atan(.3);
        motes = BloodRules.shine_orbits(tick, cadence, pose);
        orbitTick = tick;
    }
    private Location orbit(int i) {
        updateOrbit(isStarted() ? getRunningTicks() : 0);
        return player.getLocation().add(pose[3 * i], pose[3 * i + 1], pose[3 * i + 2]);
    }
    private void refreshAssignments() {
        var gate1844 = BloodGate.LightForm_refreshAssignments_gate1.observe(activeMask < 0);
        if (gate1844.probe == 2) gate1844 = gate1844.observe(assignments[0] != clusters[0].job);
        if (gate1844.probe == 3) gate1844 = gate1844.observe(assignments[1] != clusters[1].job);
        if (gate1844.probe == 4) gate1844 = gate1844.observe(assignments[2] != clusters[2].job);
        if (gate1844.probe == 5) gate1844 = gate1844.observe(assignments[3] != clusters[3].job);
        if (gate1844.accept()) {
            activeMask = BloodRules.lightdrive_visuals(clusters[0].job, clusters[1].job, clusters[2].job, clusters[3].job, assignments);
        }
    }
    private boolean active(int mode) {
        refreshAssignments();
        return (activeMask & (1 << mode)) != 0;
    }
    private void show() {
        if (closed) return;
        BendingBoardManager.updateModeSlots(player);
    }
    // Keep a per-slot recovery for leaving the form. In a live form only the
    // cluster's own return to its moving orbit decides when it can be spent.
    private void recover(int index) {
        bPlayer.addCooldown(key(index), recoveryTimes[1], false);
    }
    private void arrive(int index, Location target) {
        Cluster c = clusters[index];
        c.point = target;
        c.job = FREE;
        if (bPlayer.isOnCooldown(key(index))) bPlayer.removeCooldown(key(index));
    }
    private void release(int job) {
        double[] release = new double[2];
        int effect = BloodRules.lumen_release(job, release);
        for (int i = 0; i < clusters.length; i++) if (clusters[i].job == job) {
            Location target = orbit(i);
            int action = BloodRules.shine_release(job, clusters[i].job, clusters[i].point.distanceSquared(target), release[0]);
            if (action == 1) arrive(i, target);
            else if (action == 2) {
                clusters[i].job = RETURN;
                recover(i);
            }
        }
        if (effect == 1) clearBuff(PotionEffectType.RESISTANCE);
        if (effect == 2) clearBuff(PotionEffectType.SLOW_FALLING);
        var effectGate330 = BloodGate.LightForm_release_effect1.observe(closed);
        if (effectGate330.probe == 2) effectGate330 = effectGate330.observe(effect == 3);
        if (effectGate330.probe == 3) effectGate330 = effectGate330.observe(allowed(player.getLocation()));
        if (effectGate330.accept())
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, (int) release[1], 0, true, false, false));
    }
    private void punch() {
        int mode = mode();
        if (!live()) return;
        int[] plan = new int[20];
        for (int i = 0; i < clusters.length; i++) plan[i] = clusters[i].job;
        int end = BloodRules.lightdrive_punch(mode, plan);
        for (int cursor = 7; cursor < end; cursor++) {
            int action = plan[cursor];
            switch (action) {
                case 1 -> remove();
                case 2, 5 -> release(plan[cursor + 5]);
                case 3, 4 -> {
                    int i = plan[cursor + 5];
                    Cluster c = clusters[i];
                    c.job = plan[17];
                    if (plan[19] != 0) {
                        c.point = GeneralMethods.getBendingEye(player);
                        c.direction = c.point.getDirection().normalize();
                        c.travel = plan[18];
                        recover(i);
                    }
                }
                case 6 -> show();
                case 7 -> floatStart = player.getLocation().getY();
            }
        }
    }

    private void selfBuff(PotionEffectType type, int amplifier) {
        if (!closed) SpiritBuffs.maintain(player, this, type, amplifier);
    }
    private void clearBuff(PotionEffectType type) {
        SpiritBuffs.release(player, this, type);
    }
    private Location center(LivingEntity e) { return e.getBoundingBox().getCenter().toLocation(world); }
    private boolean clear(Location a, Location b) {
        Vector d = b.toVector().subtract(a.toVector());
        return AirMovementRoute.clear(this, a, d, pose[18]);
    }
    private boolean hostile(LivingEntity target) {
        return !closed && target != player && target.isValid() && target.getWorld() == world
                && !target.isDead() && !target.isInvulnerable() && player.canSee(target)
                && !(target instanceof org.bukkit.entity.ArmorStand) && !target.hasMetadata("BendingImmunity")
                && (!(target instanceof Player other) || other.getGameMode() != org.bukkit.GameMode.CREATIVE
                    && other.getGameMode() != org.bukkit.GameMode.SPECTATOR)
                && Methods.canTargetOpponent(player, target, this);
    }
    private void shower() {
        double[] gifts = new double[2];
        double r = BloodRules.lumen_shower(SpiritModule.getConfig().getDouble(PATH + "ShowerRadius", BloodTuning.Read_LightForm_ShowerRadius), gifts);
        Location feet = player.getLocation();
        for (var entity : world.getNearbyEntities(feet, r, r, r)) {
            var gate1845 = BloodGate.LightForm_shower_gate1.observe(closed);
            if (gate1845.probe == 2) gate1845 = gate1845.observe(active(0));
            if (gate1845.accept()) return;
            if (!(entity instanceof LivingEntity living)) continue;
            var liveBranch567 = BloodGate.LightForm_shower_branch1.observe(living == player);
            if (liveBranch567.probe == 2) liveBranch567 = liveBranch567.observe(LightRecipients.eligible(player, living));
            if (liveBranch567.accept()) continue;
            Location at = center(living);
            var effectGate331 = BloodGate.LightForm_shower_effect1.observe(allowed(living.getLocation()));
            if (effectGate331.probe == 2) effectGate331 = effectGate331.observe(allowed(at));
            if (effectGate331.probe == 3) effectGate331 = effectGate331.observe(clear(player.getEyeLocation(), at));
            if (effectGate331.probe == 4) effectGate331 = effectGate331.observe(closed);
            if (effectGate331.accept())
                living.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, (int) gifts[0], (int) gifts[1]));
        }
        var effectGate332 = BloodGate.LightForm_shower_effect2.observe(live());
        if (effectGate332.probe == 2) effectGate332 = effectGate332.observe(active(0));
        if (effectGate332.accept()) player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, (int) gifts[0], (int) gifts[1]));
    }
    private void hinder(long now) {
        if (!HINDERED.isEmpty()) {
            UUID[] ids = HINDERED.keySet().toArray(UUID[]::new);
            long[] times = new long[ids.length];
            for (int i = 0; i < ids.length; i++) times[i] = HINDERED.get(ids[i]);
            int expired = BloodRules.shine_expired(now, times);
            for (int i = 0; i < expired; i++) HINDERED.remove(ids[(int) times[i]]);
        }
        double r = BloodRules.lumen_attack_radius(SpiritModule.getConfig().getDouble(PATH + "AttackRange", BloodTuning.Read_LightForm_AttackRange));
        Location eye = player.getEyeLocation();
        LivingEntity chosen = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var entity : world.getNearbyEntities(eye, r, r, r)) {
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch568 = BloodGate.LightForm_hinder_branch1.observe(HINDERED.containsKey(target.getUniqueId()));
            if (liveBranch568.probe == 2) liveBranch568 = liveBranch568.observe(hostile(target));
            if (liveBranch568.accept()) continue;
            Location at = center(target);
            if (at.getWorld() == null || at.getWorld() != eye.getWorld()) at.distanceSquared(eye);
            double distance = BloodRules.shine_candidate(at.getX(), at.getY(), at.getZ(),
                    eye.getX(), eye.getY(), eye.getZ(), nearest);
            var gate1846 = BloodGate.LightForm_hinder_gate1.observe(distance < 0);
            if (gate1846.probe == 2) gate1846 = gate1846.observe(allowed(at));
            if (gate1846.probe == 3) gate1846 = gate1846.observe(clear(eye, at));
            if (gate1846.probe == 4) gate1846 = gate1846.observe(AirShield.blocksAttack(this, eye, at));
            if (gate1846.accept()) continue;
            nearest = distance;
            chosen = target;
        }
        var gate1847 = BloodGate.LightForm_hinder_gate2.observe(chosen != null);
        if (gate1847.probe == 2) gate1847 = gate1847.observe(closed);
        if (gate1847.probe == 3) gate1847 = gate1847.observe(hostile(chosen));
        if (gate1847.accept()) {
            int[] effects = new int[4];
            HINDERED.put(chosen.getUniqueId(), BloodRules.lumen_hinder(now,
                    SpiritModule.getConfig().getInt(PATH + "AttackRecoveryTicks", BloodTuning.Read_LightForm_AttackRecoveryTicks), effects));
            chosen.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, effects[0], effects[1]));
            var effectGate333 = BloodGate.LightForm_hinder_effect1.observe(closed);
            if (effectGate333.probe == 2) effectGate333 = effectGate333.observe(hostile(chosen));
            if (effectGate333.accept()) chosen.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, effects[2], effects[3]));
        }
    }
    private static boolean harmsUndead(LivingEntity target) {
        return BloodRules.shine_undead(target.getType().name().chars().toArray());
    }

    private record ShardContact(LivingEntity target, Location point) {}

    // Keep the blessing recipient filter. The ordinary attack sweep excludes
    // immune bodies even when this shard would heal them.
    private ShardContact firstRecipient(Location from, Location end, Vector direction, double width) {
        ShardContact nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        double[] offset = new double[3];
        for (var candidate : world.getNearbyEntities(BoundingBox.of(from, end).expand(width))) {
            if (candidate == player || !(candidate instanceof LivingEntity living)
                    || !LightRecipients.eligible(player, living)) continue;
            var box = living.getBoundingBox();
            double entry = BloodRules.flare_candidate(from.getX(), from.getY(), from.getZ(),
                    end.getX(), end.getY(), end.getZ(), width, box.getMinX(), box.getMinY(), box.getMinZ(),
                    box.getMaxX(), box.getMaxY(), box.getMaxZ(), Double.POSITIVE_INFINITY, distance,
                    living.getEntityId(), nearest == null ? 0 : nearest.target().getEntityId());
            if (entry < 0) continue;
            if (!BloodRules.constellations_contact(entry, direction.getX(), direction.getY(), direction.getZ(), offset)) continue;
            Location point = from.clone().add(offset[0], offset[1], offset[2]);
            if (!BloodRules.halo_lumen_ray(point.getX(), point.getY(), point.getZ(), box.getMinX(),
                    box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(),
                    Double.POSITIVE_INFINITY, offset)) continue;
            Vector gap = new Vector(offset[0], offset[1], offset[2]);
            double length = gap.length();
            if (!BlockSource.clearAim(point, length == 0 ? gap : gap.normalize(), length, null)) continue;
            distance = entry;
            nearest = new ShardContact(living, point);
        }
        return nearest;
    }

    private void advanceShot(Cluster c) {
        var config = SpiritModule.getConfig();
        double[] flight = new double[13];
        int[] actions = new int[4];
        if (!BloodRules.finalcoronas_shard(config.getDouble(PATH + "ShotRange", BloodTuning.Read_LightForm_ShotRange),
                config.getDouble(PATH + "ShotSpeed", BloodTuning.Read_LightForm_ShotSpeed), c.travel,
                c.direction.getX(), c.direction.getY(), c.direction.getZ(),
                c.point.getX(), c.point.getY(), c.point.getZ(), flight, actions)) { c.job = actions[0]; return; }
        Location end = c.point.clone();
        end.setX(flight[10]); end.setY(flight[11]); end.setZ(flight[12]);
        var gate1848 = BloodGate.LightForm_advanceShot_gate1.observe(allowed(c.point));
        if (gate1848.probe == 2) gate1848 = gate1848.observe(allowed(end));
        ShardContact hit = null;
        if (gate1848.probe == 3) {
            hit = firstRecipient(c.point, end, c.direction, flight[6]);
            Location stop = hit == null ? end : hit.point();
            Vector motion = stop.toVector().subtract(c.point.toVector());
            gate1848 = gate1848.observe(AirMovementRoute.clear(this, c.point, motion, flight[5])
                    && BlockSource.clearAim(c.point, c.direction, motion.length(), null));
        }
        if (gate1848.probe == 4) gate1848 = gate1848.observe(AirShield.blocksAttack(this, c.point, end));
        if (gate1848.probe == 5) gate1848 = gate1848.observe(closed);
        if (gate1848.accept()) { c.job = actions[1]; return; }
        if (hit != null) {
            c.point = hit.point();
            LivingEntity target = hit.target();
            if (!LightRecipients.eligible(player, target)) { c.job = actions[3]; return; }
            var liveBranch569 = BloodGate.LightForm_advanceShot_branch1.observe(allowed(c.point));
            if (liveBranch569.probe == 2) liveBranch569 = liveBranch569.observe(allowed(target.getLocation()));
            if (liveBranch569.probe == 3) liveBranch569 = liveBranch569.observe(allowed(center(target)));
            if (liveBranch569.probe == 4) liveBranch569 = liveBranch569.observe(harmsUndead(target));
            if (liveBranch569.probe == 5) liveBranch569 = liveBranch569.observe(hostile(target));
            if (liveBranch569.accept()) {
                if (harmsUndead(target)) com.projectsevenhavens.util.DamageHandler.damageEntity(target, flight[8], this);
                else {
                    var max = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
                    var gate1849 = BloodGate.LightForm_advanceShot_gate2.observe(max != null);
                    if (gate1849.probe == 2) gate1849 = gate1849.observe(target.getHealth() < max.getValue());
                    if (gate1849.accept()) {
                        var event = new org.bukkit.event.entity.EntityRegainHealthEvent(target, flight[9],
                                org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.MAGIC);
                        org.bukkit.Bukkit.getPluginManager().callEvent(event);
                        var liveBranch570 = BloodGate.LightForm_advanceShot_branch2.observe(event.isCancelled());
                        if (liveBranch570.probe == 2) liveBranch570 = liveBranch570.observe(Double.isFinite(event.getAmount()));
                        if (liveBranch570.probe == 3) liveBranch570 = liveBranch570.observe(event.getAmount() > 0);
                        if (liveBranch570.probe == 4) liveBranch570 = liveBranch570.observe(live());
                        if (liveBranch570.probe == 5) liveBranch570 = liveBranch570.observe(LightRecipients.eligible(player, target));
                        if (liveBranch570.probe == 6) liveBranch570 = liveBranch570.observe(allowed(target.getLocation()));
                        if (liveBranch570.probe == 7) liveBranch570 = liveBranch570.observe(allowed(center(target)));
                        if (liveBranch570.probe == 8) liveBranch570 = liveBranch570.observe(target.getBoundingBox().expand(flight[7]).contains(c.point.toVector()));
                        if (liveBranch570.accept())
                            target.setHealth(BloodRules.day_regain(max.getValue(), target.getHealth(), event.getAmount()));
                    }
                }
            }
            c.job = actions[3];
        } else {
            c.point = end;
            c.travel = flight[4];
            if (actions[2] != 0) c.job = actions[2];
        }
    }

    // Each job owns a single visual throughout launch, travel and recovery.
    // A denied spawn or teleport leaves gameplay intact without retrying every tick.
    private void draw(int index, Cluster c, long tick) {
        var gate1850 = BloodGate.LightForm_draw_gate1.observe(allowed(c.point));
        if (gate1850.probe == 2) gate1850 = gate1850.observe(closed);
        if (gate1850.accept()) {
            if (c.fragment != null) { c.fragment.remove(); c.fragment = null; }
            return;
        }
        Location point = c.point.clone();
        point.setYaw(0);
        point.setPitch(0);
        refreshAssignments();
        var material = assignments[index + 4] != 0 ? SpiritPalette.LIGHT.core : SpiritPalette.LIGHT.accent;
        int state = (displayMotion.due() ? 1 : 0) | (c.fragment == null ? 2 : 0) | (c.hidden ? 4 : 0);
        int displayPlan = assignments[8 + state];
        boolean draw = (displayPlan & 1) != 0;
        if ((displayPlan & 2) != 0) {
            BlockDisplay fragment = DisplaySpawn.block(point, display -> {
                display.setBlock(material.createBlockData());
                display.setBrightness(SpiritPalette.LIGHT.brightness);
                display.setPersistent(false);
                DisplayMotion.smooth(display);
            });
            var gate1851 = BloodGate.LightForm_draw_gate2.observe(closed);
            if (gate1851.probe == 2) gate1851 = gate1851.observe(fragment.isValid());
            if (gate1851.accept()) {
                fragment.remove();
                c.hidden = true;
                return;
            }
            c.fragment = fragment;
        }
        BlockDisplay fragment = c.fragment;
        if (fragment != null) {
            var rotation = draw ? new org.joml.Quaternionf().rotationYXZ((float) pose[12], (float) pose[13], 0) : null;
            var decision896 = BloodGate.LightForm_draw_decision1.observe(draw);
            if (decision896.probe == 2) decision896 = decision896.observe(displayMotion.pose(index, fragment, point, (float) pose[14], (float) pose[14], (float) pose[14], rotation));
            draw = decision896.accept();
            var gate1852 = BloodGate.LightForm_draw_gate3.observe(fragment.isValid());
            if (gate1852.probe == 2) gate1852 = gate1852.observe(draw);
            if (gate1852.probe == 3) gate1852 = gate1852.observe(fragment.teleport(point));
            if (gate1852.probe == 4) gate1852 = gate1852.observe(closed);
            if (gate1852.accept()) {
                fragment.remove();
                c.fragment = null;
                c.hidden = true;
                return;
            }
            // Readiness is gameplay feedback. Keep it current between movement samples.
            if (fragment.getBlock().getMaterial() != material) fragment.setBlock(material.createBlockData());
            if (draw) {
                var transform = fragment.getTransformation();
                transform.getScale().set((float) pose[14]);
                transform.getLeftRotation().set(rotation);
                transform.getLeftRotation().transform(transform.getTranslation().set((float) pose[15]));
                DisplayMotion.transform(fragment, transform);
            }
        }
        if (motes != 0) LightMotes.glow(point, tick, motes, pose[19]);
    }

    @Override public void progress() {
        if (!live()) { remove(); return; }
        long tick = getRunningTicks();
        updateOrbit(tick);
        // Bukkit callbacks may change another job. Refresh just the pending
        // instructions, never replay a buff, stamina debit or completed movement.
        int[] plan = new int[14];
        for (int cursor = 0; cursor < 10; cursor++) {
            if (closed) return;
            var effectGate334 = BloodGate.LightForm_progress_effect1.observe(cursor == 0);
            if (effectGate334.probe == 2) effectGate334 = effectGate334.observe(clusters[0].job != plan[10]);
            if (effectGate334.probe == 3) effectGate334 = effectGate334.observe(clusters[1].job != plan[11]);
            if (effectGate334.probe == 4) effectGate334 = effectGate334.observe(clusters[2].job != plan[12]);
            if (effectGate334.probe == 5) effectGate334 = effectGate334.observe(clusters[3].job != plan[13]);
            if (effectGate334.accept())
                BloodRules.lumen_form(cadence, clusters[0].job, clusters[1].job, clusters[2].job, clusters[3].job, plan);
            int action = plan[cursor];
            switch (action) {
                case 0 -> { }
                case 1 -> show();
                case 2 -> shower();
                case 3 -> selfBuff(PotionEffectType.RESISTANCE, 1);
                case 4 -> selfBuff(PotionEffectType.SLOW_FALLING, 0);
                case 5 -> hinder(getCurrentTick());
                case 6, 7 -> {
                    var gate1853 = BloodGate.LightForm_progress_gate1.observe(action == 7);
                    if (gate1853.probe == 2) gate1853 = gate1853.observe(Stamina.spendForAction(this, "Float"));
                    if (gate1853.accept()) {
                        if (!closed) { release(4); show(); }
                    } else {
                        Location eye = player.getEyeLocation(), above = eye.clone().add(0, pose[16], 0);
                        var gate1854 = BloodGate.LightForm_progress_gate2.observe(allowed(above));
                        if (gate1854.probe == 2) gate1854 = gate1854.observe(AirMovementRoute.clear(this, eye, new Vector(0, pose[16], 0), pose[17]));
                        if (gate1854.accept()) {
                            var v = player.getVelocity();
                            v.setY(BloodRules.halo_float(player.getLocation().getY(), floatStart,
                                    SpiritModule.getConfig().getDouble(PATH + "FloatHeight", BloodTuning.Read_LightForm_FloatHeight)));
                            if (GeneralMethods.tryDirectMotion(this, player, v, (affected, velocity) -> affected == player && live()
                                    && active(4) && AirMovementRoute.permitted(this, player.getLocation(), velocity)
                                    && AirMovementRoute.clear(this, player.getEyeLocation(), velocity, pose[17])))
                                player.setFallDistance((float) pose[20]);
                        }
                    }
                }
                default -> {
                    int i = cursor - 6;
                    Cluster c = clusters[i];
                    if (action == 8) {
                        if (bPlayer.isOnCooldown(key(i))) continue;
                        arrive(i, orbit(i));
                    } else if (action == 9) c.point = orbit(i);
                    else if (action == 10) advanceShot(c);
                    else {
                        Location target = orbit(i);
                        Location feet = action == 13 ? player.getLocation() : target;
                        double[] next = {c.point.getX(), c.point.getY(), c.point.getZ()};
                        boolean reached = BloodRules.light_follow(c.job, i, feet.getX(), feet.getY(), feet.getZ(),
                                target.getX(), target.getY(), target.getZ(), next);
                        Location point = reached ? feet : c.point;
                        point.setX(next[0]);
                        point.setY(next[1]);
                        point.setZ(next[2]);
                        var effectGate335 = BloodGate.LightForm_progress_effect2.observe(reached);
                        if (effectGate335.probe == 2) effectGate335 = effectGate335.observe(action == 12);
                        if (effectGate335.accept()) arrive(i, point);
                        else c.point = point;
                    }
                    if (!closed) draw(i, c, tick);
                }
            }
        }
    }
    @Override public void remove() {
        var gate1855 = BloodGate.LightForm_remove_gate1.observe(closed);
        if (gate1855.probe == 2) gate1855 = gate1855.observe(isRemoved());
        if (gate1855.accept()) return;
        try {
            if (!committed) return;
            closed = true;
            for (Cluster cluster : clusters) if (cluster.fragment != null) cluster.fragment.remove();
            clearBuff(PotionEffectType.RESISTANCE);
            clearBuff(PotionEffectType.SLOW_FALLING);
            bPlayer.addCooldown(this);
            int[] jobs = {clusters[0].job, clusters[1].job, clusters[2].job, clusters[3].job};
            int count = BloodRules.lumen_depart(jobs);
            for (int j = 0; j < count; j++) if (!bPlayer.isOnCooldown(key(jobs[j]))) recover(jobs[j]);
            var gate1856 = BloodGate.LightForm_remove_gate2.observe(player.isOnline());
            if (gate1856.probe == 2) gate1856 = gate1856.observe(MultiAbilityManager.hasMultiAbilityBound(player));
            if (gate1856.accept()) {
                player.getInventory().setHeldItemSlot(oldSlot);
                BendingBoardManager.updateModeSlots(player);
            }
        } finally {
            super.remove();
        }
    }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public String getName() { return "LightForm"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_LightForm_Enabled); }
    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.LightForm_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> committed;
                case 2 -> closed;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LightForm.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LightForm.isSneakAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.LightForm.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.LightForm.isExplosiveAbility; }

    public static final class Controls implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void punch(PlayerAnimationEvent event) {
            if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
            Player player = event.getPlayer();
            if (SelfScale.ownsModeInput(player)) return;
            var active = getAbility(player, LightForm.class);
            if (active != null) { active.punch(); return; }
            var bender = BendingPlayer.getBendingPlayer(player);
            var liveBranch571 = BloodGate.LightForm_punch_branch1.observe(bender != null);
            if (liveBranch571.probe == 2) liveBranch571 = liveBranch571.observe("LightForm".equalsIgnoreCase(bender.getBoundAbilityName()));
            if (liveBranch571.probe == 3) liveBranch571 = liveBranch571.observe(com.projectsevenhavens.BendingListener.spiritInputReserved(player, bender.getBoundAbilityName()));
            if (liveBranch571.accept()) new LightForm(player);
        }
    }
}
