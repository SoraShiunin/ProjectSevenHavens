package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.board.BendingBoardManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.util.DamageHandler;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** A protective shell forms when its light reaches the selected recipient. */
public final class Shelter extends LightAbility {
    private static final String CONFIG = "Abilities.Spirits.LightSpirit.Shelter.";
    private static final int CAP = BloodTuning.Constant_Shelter_CAP;
    public enum ShelterType { CLICK, SHIFT }

    private final Map<UUID,Long> lifted = new HashMap<>(), struck = new HashMap<>();
    private final java.util.Set<UUID> intercepted = new java.util.HashSet<>();
    private final SpiritShards shell = new SpiritShards(12);
    private final World castWorld;
    private final int castSlot;
    private boolean self, committed, knockedOut, blockArrows, removeIfFar, removeOnDamage, retargeting;
    private UUID recipient;
    private Location center;
    private EffectTravel.Flight light;
    private long formed;
    private double push, removeRangeSquared, hostileDamage, darkDamage, allDamage;
    private double feetLimitSquared, selfHeight, clearance;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DURATION) private long duration;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private long retargetAt, retargetDelay;
    private int retargets;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Shelter cast = getAbility(player, Shelter.class);
        var effectGate346 = BloodGate.Shelter_bindingChanged_effect1.observe(cast != null);
        if (effectGate346.probe == 2) effectGate346 = effectGate346.observe(cast.isRemoved());
        if (effectGate346.probe == 3) effectGate346 = effectGate346.observe(cast.castSlot == slotOneBased);
        if (effectGate346.probe == 4) effectGate346 = effectGate346.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate346.accept()) cast.remove();
    }

    public static void release(Player player) {
        Shelter cast = getAbility(player, Shelter.class);
        var effectGate347 = BloodGate.Shelter_release_effect1.observe(cast != null);
        if (effectGate347.probe == 2) effectGate347 = effectGate347.observe(cast.isRemoved());
        if (effectGate347.probe == 3) effectGate347 = effectGate347.observe(cast.self);
        if (effectGate347.accept()) cast.remove();
    }

    public static void punch(Player player) {
        Shelter active = getAbility(player, Shelter.class);
        if (active == null) new Shelter(player, ShelterType.CLICK);
        else active.retarget();
    }

    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    public Shelter(Player player, ShelterType type) {
        super(player);
        castWorld = player == null ? null : player.getWorld();
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        self = type == ShelterType.SHIFT;
        var decision909 = BloodGate.Shelter_Shelter_decision1.observe(bPlayer == null);
        if (decision909.probe == 2) decision909 = decision909.observe(bPlayer.canBend(this));
        if (decision909.probe == 3) decision909 = decision909.observe(bPlayer.isOnCooldown(recovery()));
        if (decision909.probe == 4) decision909 = decision909.observe(hasAbility(player, Shelter.class));
        if (decision909.probe == 5) decision909 = decision909.observe(BloodTuning.Quota_ShelterCasts.admit(getAbilities(Shelter.class).size()));
        if (decision909.accept()) return;
        var cfg = SpiritModule.getConfig();
        String mode = self ? "Self." : "Others.";
        long[] times = {cfg.getLong(CONFIG + "Duration", BloodTuning.Read_Shelter_Duration), cfg.getLong(CONFIG + mode + "Cooldown", self ? 5200 : 10000),
                cfg.getLong(CONFIG + "Others.ClickDelay", BloodTuning.Read_Shelter_Others_ClickDelay)};
        double[] values = {cfg.getDouble(CONFIG + "Others.Range", BloodTuning.Read_Shelter_Others_Range), cfg.getDouble(CONFIG + mode + "Radius", 3),
                cfg.getDouble(CONFIG + mode + "KnockbackPower", 1), cfg.getDouble(CONFIG + "RemoveIfFarAway.Range", BloodTuning.Read_Shelter_RemoveIfFarAway_Range),
                cfg.getDouble(CONFIG + "HostileMobDamage", BloodTuning.Read_Shelter_HostileMobDamage), cfg.getDouble(CONFIG + "DarkSpiritDamage", BloodTuning.Read_Shelter_DarkSpiritDamage),
                cfg.getDouble(CONFIG + "DamageAll", BloodTuning.Read_Shelter_DamageAll), 0, 0, 0, 0};
        BloodRules.finalcoronas_ward(times, values);
        duration = times[0];
        cooldown = times[1];
        retargetDelay = times[2];
        range = values[0];
        radius = values[1];
        push = values[2];
        removeRangeSquared = values[7];
        feetLimitSquared = values[8];
        selfHeight = values[9];
        clearance = values[10];
        hostileDamage = values[4];
        darkDamage = values[5];
        allDamage = values[6];
        removeIfFar = cfg.getBoolean(CONFIG + "RemoveIfFarAway.Enabled", BloodTuning.Read_Shelter_RemoveIfFarAway_Enabled);
        removeOnDamage = cfg.getBoolean(CONFIG + "RemoveOnDamage", BloodTuning.Read_Shelter_RemoveOnDamage);
        blockArrows = cfg.getBoolean(CONFIG + mode + "BlockArrows", true);
        LivingEntity selected = self ? player : aim();
        var liveBranch575 = BloodGate.Shelter_open_branch1.observe(selected == null);
        if (liveBranch575.probe == 2) liveBranch575 = liveBranch575.observe(locate(selected));
        if (liveBranch575.accept()) return;
        recipient = selected.getUniqueId();
        var id = player.getUniqueId();
        var decision910 = BloodGate.Shelter_Shelter_decision2.observe(BloodTuning.Quota_ShelterCasts.admit(getAbilities(Shelter.class).size() + opening.size()));
        if (decision910.probe == 2) decision910 = decision910.observe(opening.add(id));
        if (decision910.accept()) return;
        try {
            start();
        } finally {
            opening.remove(id);
        }
        var gate1886 = BloodGate.Shelter_Shelter_gate1.observe(isStarted());
        if (gate1886.probe == 2) gate1886 = gate1886.observe(isRemoved());
        if (gate1886.accept()) return;
        var gate1887 = BloodGate.Shelter_Shelter_gate2.observe(ownsCast());
        if (gate1887.probe == 2) gate1887 = gate1887.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1887.probe == 3) gate1887 = gate1887.observe(locate(selected));
        if (gate1887.accept()) {
            remove();
            return;
        }
        if (!self) light = new EffectTravel.Flight(player.getEyeLocation(), 1);
        committed = true;
        retargetAt = retargetDelay;
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, .1f, 2f);
    }

    private String recovery() { return self ? "ShelterSelf" : "ShelterOthers"; }

    private boolean ownsCast() {
        var gate1888 = BloodGate.Shelter_ownsCast_gate1.observe(isRemoved());
        if (gate1888.probe == 2) gate1888 = gate1888.observe(player.isOnline());
        if (gate1888.probe == 3) gate1888 = gate1888.observe(player.isDead());
        if (gate1888.probe == 4) gate1888 = gate1888.observe(bPlayer == null);
        if (gate1888.probe == 5) gate1888 = gate1888.observe(castWorld == null);
        if (gate1888.probe == 6) gate1888 = gate1888.observe(player.getWorld() != castWorld);
        if (gate1888.accept()) return false;
        // A temporary multi-ability overlay is not a change to the remembered underlying hotbar bind.
        final Map<Integer, String> saved = MultiAbilityManager.playerAbilities.get(player);
        final Map<Integer, String> binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    private boolean allowed(Location at) {
        var policy = BloodGate.Shelter_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> at.getWorld() == castWorld;
                case 2 -> player.getWorld() == castWorld;
                case 3 -> at.getBlockY() >= castWorld.getMinHeight();
                case 4 -> at.getBlockY() < castWorld.getMaxHeight();
                case 5 -> castWorld.getWorldBorder().isInside(at);
                case 6 -> castWorld.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
                case 7 -> GeneralMethods.isRegionProtectedFromBuild(this, at);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean npc(Entity entity) {
        var policy = BloodGate.Shelter_npc;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> entity.hasMetadata("NPC");
                case 2 -> entity.hasMetadata("citizens_npc");
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Location centerOf(LivingEntity target) {
        return self ? player.getLocation().add(0, selfHeight, 0)
                : target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    private boolean locate(LivingEntity target) {
        var gate1889 = BloodGate.Shelter_locate_gate1.observe(LightRecipients.eligible(player, target));
        if (gate1889.probe == 2) {
            gate1889 = gate1889.observe(allowed(target.getLocation()));
            // Region callbacks can end the cast or teleport either participant.
            if (isRemoved() || player.getWorld() != castWorld || target.getWorld() != castWorld) return false;
        }
        if (gate1889.probe == 3) gate1889 = gate1889.observe(target.getLocation().distanceSquared(player.getLocation()) > feetLimitSquared);
        if (gate1889.accept()) return false;
        Location at = centerOf(target);
        var gate1890 = BloodGate.Shelter_locate_gate2.observe(allowed(at));
        if (isRemoved() || player.getWorld() != castWorld || target.getWorld() != castWorld || at.getWorld() != castWorld) return false;
        if (gate1890.probe == 2) gate1890 = gate1890.observe(self);
        if (gate1890.probe == 3) gate1890 = gate1890.observe(removeIfFar);
        if (gate1890.probe == 4) gate1890 = gate1890.observe(at.distanceSquared(player.getLocation()) > removeRangeSquared);
        if (gate1890.accept()) return false;
        center = at;
        return true;
    }

    /** Resolve contact before a spell can hit and disappear between scheduled collision passes. */
    public static boolean blocksAttack(SpiritAbility attack, Location point) {
        return blocksAttack(attack, point, true);
    }

    public static boolean blocksAttack(SpiritAbility attack, Location point, boolean impact) {
        for (Shelter shelter : getAbilities(Shelter.class)) {
            Player defender = shelter.getPlayer();
            var gate1891 = BloodGate.Shelter_blocksAttack_gate1.observe(defender == attack.getPlayer());
            if (gate1891.probe == 2) gate1891 = gate1891.observe(defender.getWorld() != point.getWorld());
            if (gate1891.probe == 3) gate1891 = gate1891.observe(shelter.isRemoved());
            if (gate1891.accept()) continue;
            // The recipient may have moved into the path since the last progress tick.
            if (shelter.recipient == null || shelter.light != null) continue;
            Entity current = shelter.self ? defender : Bukkit.getEntity(shelter.recipient);
            if (!(current instanceof LivingEntity living) || living.getWorld() != point.getWorld()) continue;
            Location center = shelter.centerOf(living);
            int decision = BloodRules.lightdrive_block(shelter.light != null, shelter.getRunningTicks(), shelter.formed,
                    shelter.radius, center.distanceSquared(point), impact);
            var gate1892 = BloodGate.Shelter_blocksAttack_gate2.observe(decision == 0);
            if (gate1892.probe == 2) gate1892 = gate1892.observe(GeneralMethods.isRegionProtectedFromBuild(shelter, defender.getLocation()));
            if (gate1892.probe == 3) gate1892 = gate1892.observe(shelter.protects(point));
            if (gate1892.accept()) continue;
            var gate1893 = BloodGate.Shelter_blocksAttack_gate3.observe(decision == 2);
            if (gate1893.probe == 2) gate1893 = gate1893.observe(attack.isRemoved());
            if (gate1893.probe == 3) gate1893 = gate1893.observe(GeneralMethods.isRegionProtectedFromBuild(attack, point));
            if (gate1893.accept()) {
                point.getWorld().spawnParticle(Particle.FIREWORK, point, 8, .1, .1, .1, 0);
            }
            return true;
        }
        return attack.isRemoved();
    }

    /** Read the live recipient position for a barrier contact between ordinary progress calls. */
    public boolean protects(Location at) {
        var decision911 = BloodGate.Shelter_protects_decision1.observe(at == null);
        if (decision911.probe == 2) decision911 = decision911.observe(light != null);
        if (decision911.probe == 3) decision911 = decision911.observe(committed);
        if (decision911.probe == 4) decision911 = decision911.observe(knockedOut);
        if (decision911.probe == 5) decision911 = decision911.observe(recipient == null);
        if (decision911.probe == 6) decision911 = decision911.observe(ownsCast());
        if (decision911.probe == 7) decision911 = decision911.observe(BloodRules.lumen_ward(getRunningTicks(), duration, self, !self || player.isSneaking()));
        if (decision911.probe == 8) decision911 = decision911.observe(allowed(at));
        if (decision911.probe == 9) decision911 = decision911.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (decision911.accept()) return false;
        Entity current = Bukkit.getEntity(recipient);
        if (!(current instanceof LivingEntity living) || !locate(living)) return false;
        double sizeSquared = shellSquared();
        var decision912 = BloodGate.Shelter_protects_decision2.observe(committed);
        if (decision912.probe == 2) decision912 = decision912.observe(isRemoved());
        if (decision912.probe == 3) decision912 = decision912.observe(knockedOut);
        if (decision912.probe == 4) decision912 = decision912.observe(center.distanceSquared(at) <= sizeSquared);
        return decision912.accept();
    }

    private LivingEntity aim() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector start = eye.toVector(), direction = eye.getDirection();
        double[] delta = {direction.getX(), direction.getY(), direction.getZ()};
        double closest = BloodRules.lumen_aim(range, delta);
        LivingEntity best = null;
        int scanned = 0;
        for (var candidate : player.getWorld().getNearbyEntities(eye, range, range, range, e -> e instanceof LivingEntity)) {
            if (++scanned > CAP) break;
            if (!(candidate instanceof LivingEntity living)) continue;
            var liveBranch576 = BloodGate.Shelter_aim_branch1.observe(living == player);
            if (liveBranch576.probe == 2) liveBranch576 = liveBranch576.observe(LightRecipients.eligible(player, living));
            if (liveBranch576.probe == 3) liveBranch576 = liveBranch576.observe(allowed(living.getLocation()));
            if (liveBranch576.accept()) continue;
            Vector spot = living.getBoundingBox().getCenter();
            double d = BloodRules.halo_aim(2, start.getX(), start.getY(), start.getZ(), spot.getX(), spot.getY(),
                    spot.getZ(), delta[0], delta[1], delta[2], range, living.getBoundingBox().getWidthX(), closest);
            if (d < 0) continue;
            var at = spot.toLocation(eye.getWorld());
            var gate1894 = BloodGate.Shelter_aim_gate1.observe(allowed(at));
            if (gate1894.probe == 2) gate1894 = gate1894.observe(clear(eye, at));
            if (gate1894.accept()) continue;
            best = living;
            closest = d;
        }
        return best;
    }

    static double segmentDistanceSquared(Vector start, Vector step, Vector point) {
        return BloodRules.light_segment(point.getX() - start.getX(), point.getY() - start.getY(),
                point.getZ() - start.getZ(), step.getX(), step.getY(), step.getZ());
    }

    static boolean approaching(Vector start, Vector velocity, Vector center, double radius) {
        return BloodRules.light_incoming(center.getX() - start.getX(), center.getY() - start.getY(),
                center.getZ() - start.getZ(), velocity.getX(), velocity.getY(), velocity.getZ(), radius);
    }

    private void retarget() {
        if (!BloodRules.light_shelter_target(getRunningTicks(), retargetAt, retargets, duration,
                retargeting || light != null, self, committed, knockedOut)) return;
        retargeting = true;
        try {
            var gate1895 = BloodGate.Shelter_retarget_gate1.observe(ownsCast());
            if (gate1895.probe == 2) gate1895 = gate1895.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
            if (gate1895.accept()) return;
            var target = aim();
            var gate1896 = BloodGate.Shelter_retarget_gate2.observe(target == null);
            if (gate1896.probe == 2) gate1896 = gate1896.observe(target.getUniqueId().equals(recipient));
            if (gate1896.probe == 3) gate1896 = gate1896.observe(locate(target));
            if (gate1896.probe == 4) gate1896 = gate1896.observe(committed);
            if (gate1896.probe == 5) gate1896 = gate1896.observe(knockedOut);
            if (gate1896.probe == 6) gate1896 = gate1896.observe(ownsCast());
            if (gate1896.accept()) return;
            recipient = target.getUniqueId();
            light = new EffectTravel.Flight(player.getEyeLocation(), 1);
            long[] clock = new long[1];
            retargets = BloodRules.lumen_retarget(getRunningTicks(), retargetDelay, retargets, clock);
            retargetAt = clock[0];
            shell.clear();
        } finally {
            retargeting = false;
        }
    }

    @Override public void progress() {
        long age = getRunningTicks();
        Entity target = recipient == null ? null : Bukkit.getEntity(recipient);
        if (!committed || knockedOut || !player.isOnline() || player.isDead() || !BloodRules.lumen_ward(age, duration, self, !self || player.isSneaking())
                || !ownsCast() || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || !(target instanceof LivingEntity living) || !locate(living)) {
            remove();
            return;
        }
        if (light != null) {
            if (!BloodRules.lumen_delivery(center.distanceSquared(player.getEyeLocation()), range)) { remove(); return; }
            if (!light.deliver(this, center, Particle.END_ROD)) return;
            light = null;
            formed = age;
        }
        double[] frame = new double[3];
        int phase = BloodRules.finalcoronas_frame(age, getRunningTicks(), formed, radius, light != null, blockArrows, frame);
        if (phase == 0) return;
        if ((phase & 2) != 0) draw(frame[0], age);
        var gate1897 = BloodGate.Shelter_progress_gate1.observe(isRemoved());
        if (gate1897.probe == 2) gate1897 = gate1897.observe(committed);
        if (gate1897.accept()) return;
        if ((phase & 4) != 0) catchArrows(target, frame[0]);
        int scanned = 0;
        for (Entity near : center.getWorld().getNearbyEntities(center, frame[1], frame[1], frame[1],
                entity -> entity instanceof LivingEntity)) {
            if (++scanned > CAP) break;
            var gate1898 = BloodGate.Shelter_progress_gate2.observe(isRemoved());
            if (gate1898.probe == 2) gate1898 = gate1898.observe(committed);
            if (gate1898.accept()) return;
            var gate1899 = BloodGate.Shelter_progress_gate3.observe(near == player);
            if (gate1899.probe == 2) gate1899 = gate1899.observe(near.getUniqueId().equals(recipient));
            if (gate1899.accept()) continue;
            if (near instanceof LivingEntity inside) affect(inside, frame[2], age);
        }
    }

    private void draw(double radius, long age) {
        // Thin facets follow the surface of the ward. The gold crown turns the other way.
        double[] facets = new double[24], motes = new double[48];
        float scale = (float) BloodRules.lumen_facets(radius, age, Math.PI, facets, motes);
        for (int i = 0; i < 12 && !isRemoved(); i++) {
            boolean crown = i >= 8;
            double angle = facets[i];
            double elevation = crown ? facets[12 + i] : .12 * Math.sin(facets[12 + i]);
            double ring = radius * Math.cos(elevation);
            var point = center.clone().add(ring * Math.cos(angle), radius * Math.sin(elevation), ring * Math.sin(angle));
            if (!allowed(point)) shell.hide(i);
            else shell.place(i, point, crown ? SpiritPalette.LIGHT.accent : SpiritPalette.LIGHT.core,
                    .055f * scale, (crown ? .65f : .85f) * scale, .22f * scale, -angle, elevation);
        }
        for (int i = 0; i < 16 && !isRemoved(); i++) {
            double ring = motes[3 * i], angle = motes[3 * i + 2];
            var point = center.clone().add(ring * Math.cos(angle), motes[3 * i + 1], ring * Math.sin(angle));
            if (allowed(point)) Methods.displaySpellInstantParticle(point, 1, 0, 0, 0, 0);
        }
    }

    private final int[] arrowChecks = new int[17];

    private void catchArrows(Entity target, double size) {
        double extent = BloodRules.lightdrive_arrows(size, CAP, arrowChecks);
        int scanned = 0;
        for (Entity near : center.getWorld().getNearbyEntities(center, extent, extent, extent,
                entity -> entity instanceof AbstractArrow
                        && (entity.getType() == EntityType.ARROW || entity.getType() == EntityType.SPECTRAL_ARROW))) {
            var liveBranch577 = BloodGate.Shelter_catchArrows_branch1.observe(++scanned > arrowChecks[0]);
            if (liveBranch577.probe == 2) liveBranch577 = liveBranch577.observe(isRemoved());
            if (liveBranch577.accept()) break;
            if (near instanceof AbstractArrow arrow) intercept(arrow, target, size);
        }
    }

    private void intercept(AbstractArrow arrow, Entity target, double size) {
        if (intercepted.size() >= arrowChecks[1]) return;
        Location at = null;
        Player shooter = null;
        for (int i = 2; i < 16; i++) {
            int check = arrowChecks[i];
            boolean result = switch (Math.abs(check)) {
                case 1 -> intercepted.contains(arrow.getUniqueId());
                case 2 -> arrow.isValid();
                case 3 -> arrow.isDead();
                case 4 -> arrow.isInBlock();
                case 5 -> {
                    at = arrow.getLocation();
                    yield allowed(at);
                }
                case 6 -> arrow.getShooter() == player;
                case 7 -> arrow.getShooter() == target;
                case 8 -> approaching(at.toVector(), arrow.getVelocity(), center.toVector(), size);
                case 9 -> {
                    shooter = arrow.getShooter() instanceof Player p ? p : null;
                    yield true;
                }
                case 10 -> shooter == null || player.getWorld().getPVP();
                case 11 -> shooter != null && BendingBoardManager.isTeammate(player, shooter);
                case 12 -> committed;
                case 13 -> ownsCast();
                case 14 -> intercepted.add(arrow.getUniqueId());
                default -> throw new IllegalStateException("Unknown Shelter arrow check");
            };
            if (result != (check > 0)) return;
        }
        at.getWorld().spawnParticle(Particle.FIREWORK, at, arrowChecks[16], .1, .1, .1, .1);
        arrow.remove();
    }

    private void affect(LivingEntity target, double sizeSquared, long tick) {
        var at = target.getBoundingBox().getCenter().toLocation(center.getWorld());
        if (target instanceof Player other) {
            var liveBranch578 = BloodGate.Shelter_affect_branch1.observe(other.isOnline());
            if (liveBranch578.probe == 2) liveBranch578 = liveBranch578.observe(player.canSee(other));
            if (liveBranch578.probe == 3) liveBranch578 = liveBranch578.observe(other.getGameMode() == org.bukkit.GameMode.SPECTATOR);
            if (liveBranch578.probe == 4) liveBranch578 = liveBranch578.observe(other.getGameMode() == org.bukkit.GameMode.CREATIVE);
            if (liveBranch578.accept()) return;
        }
        var gate1900 = BloodGate.Shelter_affect_gate1.observe(target instanceof ArmorStand);
        if (gate1900.probe == 2) gate1900 = gate1900.observe(npc(target));
        if (gate1900.probe == 3) gate1900 = gate1900.observe(target.isInvulnerable());
        if (gate1900.probe == 4) gate1900 = gate1900.observe(target.hasMetadata("BendingImmunity"));
        if (gate1900.probe == 5) gate1900 = gate1900.observe(at.distanceSquared(center) > sizeSquared);
        if (gate1900.probe == 6) gate1900 = gate1900.observe(allowed(at));
        if (gate1900.probe == 7) gate1900 = gate1900.observe(Methods.canTargetOpponent(player, target, this));
        if (gate1900.probe == 8) gate1900 = gate1900.observe(clear(center, at));
        if (gate1900.accept()) return;
        Vector outward = at.toVector().subtract(center.toVector());
        if (!target.hasMetadata("BendingMovementImmunity")) {
            double[] force = new double[3];
            BloodRules.halo_repel(false, push, outward.getX(), outward.getY(), outward.getZ(), force);
            Vector velocity = new Vector(force[0], force[1], force[2]);
            boolean moved = GeneralMethods.trySetVelocity(this, target, velocity, (affected, actual) ->
                    affected == target && committed && ownsCast() && !target.hasMetadata("BendingMovementImmunity")
                    && Methods.canTargetOpponent(player, target, this)
                    && com.projectsevenhavens.airbending.AirMovementRoute.permitted(this, target.getLocation(), actual));
            if (moved) {
                UUID key = target.getUniqueId();
                long[] effect = new long[3];
                if (BloodRules.lumen_lift(tick, lifted.getOrDefault(key, 0L), lifted.containsKey(key), lifted.size() >= CAP, effect)) {
                    lifted.put(key, effect[0]);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, (int) effect[1], (int) effect[2]));
                }
            }
        }
        var gate1901 = BloodGate.Shelter_affect_gate2.observe(committed);
        if (gate1901.probe == 2) gate1901 = gate1901.observe(ownsCast());
        if (gate1901.probe == 3) gate1901 = gate1901.observe(Methods.canTargetOpponent(player, target, this));
        if (gate1901.accept()) return;
        boolean monster = SpiritFieldTargets.monster(target);
        var profile = target instanceof Player other ? BendingPlayer.getBendingPlayer(other) : null;
        UUID id = target.getUniqueId();
        long[] next = new long[1];
        double damage = BloodRules.halo_shelter_hit(tick, struck.getOrDefault(id, 0L), struck.containsKey(id),
                struck.size() >= CAP, allDamage, monster, hostileDamage,
                profile != null && profile.hasElement(SpiritElement.DARK), darkDamage, next);
        if (damage > 0) {
            struck.put(id, next[0]);
            DamageHandler.damageEntity(target, damage, this);
        }
    }

    private boolean clear(Location begin, Location end) {
        Vector step = end.toVector().subtract(begin.toVector());
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, begin, step, clearance);
    }

    @Override public void remove() {
        shell.close();
        if (committed) { committed = false; bPlayer.addCooldown(recovery(), cooldown, false); }
        super.remove();
    }
    @Override public long getCooldown() { return cooldown; }
    private double shellSize() {
        return BloodRules.finalcoronas_shell(light != null, getRunningTicks(), formed, radius, false);
    }
    private double shellSquared() {
        return BloodRules.finalcoronas_shell(light != null, getRunningTicks(), formed, radius, true);
    }

    @Override public Location getLocation() { return light != null ? light.head() : center == null ? null : center.clone(); }
    @Override public double getCollisionRadius() { return shellSize(); }
    @Override public boolean isCollidable() {
        var policy = BloodGate.Shelter_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> light == null;
                case 2 -> committed;
                case 3 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public String getName() { return "Shelter"; }
    @Override public String getAbilityType() { return DEFENSE; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Shelter.isExplosiveAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Shelter.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Shelter.isIgniteAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Shelter.isSneakAbility; }

    public static final class DamageWatch implements Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDamage(EntityDamageEvent event) {
            if (event.getFinalDamage() <= 0) return;
            for (Shelter shelter : getAbilities(Shelter.class)) {
                var effectGate348 = BloodGate.Shelter_onDamage_effect1.observe(shelter.committed);
                if (effectGate348.probe == 2) effectGate348 = effectGate348.observe(shelter.light == null);
                if (effectGate348.probe == 3) effectGate348 = effectGate348.observe(shelter.removeOnDamage);
                if (effectGate348.probe == 4) effectGate348 = effectGate348.observe(event.getEntity().getUniqueId().equals(shelter.recipient));
                if (effectGate348.accept()) shelter.knockedOut = true;
            }
        }
    }
}
