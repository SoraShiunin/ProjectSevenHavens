package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Boss;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.spirit.ability.dark.DarkInputs;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.util.ClickType;

/** Wilds Overtake combo using bounded, temporary leases for unowned native mobs in Spigot. */
public final class Overtake extends DarkAbility implements ComboAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String PATH = "Abilities.Spirits.DarkSpirit.Combo.Overtake.";
    private static final int MAX_LEASES = BloodTuning.Constant_Overtake_MAX_LEASES;
    private static final Map<UUID, Link> CONTROLLED = new HashMap<>();
    private final Map<UUID, Link> links = new LinkedHashMap<>();
    private final Map<Mob, EffectTravel.Flight> incoming = new LinkedHashMap<>();
    private double range, targetRange;
    private int age;
    private long durationMillis;
    private boolean closing;
    private org.bukkit.World castWorld;

    private final class Link {
        private final DisplayMotion.Path tendril = new DisplayMotion.Path(17);
        private final double[] path = new double[17 * 8];
        final Mob mob;
        final LivingEntity previous;
        final List<BlockDisplay> displays = new ArrayList<>();
        UUID last;

        Link(Mob mob) {
            this.mob = mob;
            previous = mob.getTarget();
        }

        boolean targetAllowed(LivingEntity victim) {
            return validMob(mob, range) && victim != null && victim.isValid() && !victim.isDead()
                    && victim != mob && victim != player && victim.getWorld() == mob.getWorld() && !victim.isInvulnerable() && !(victim instanceof ArmorStand)
                    && !(victim instanceof Player other && (other.getGameMode() == org.bukkit.GameMode.CREATIVE
                            || other.getGameMode() == org.bukkit.GameMode.SPECTATOR))
                    && !CONTROLLED.containsKey(victim.getUniqueId())
                    && DarkInputs.opponent(Overtake.this, victim)
                    && victim.getLocation().distanceSquared(mob.getLocation()) <= targetRange * targetRange;
        }

        void close() {
            if (!CONTROLLED.remove(mob.getUniqueId(), this)) return;
            try {
                var gate1762 = BloodGate.Overtake_close_gate1.observe(mob.isValid());
                if (gate1762.probe == 2) gate1762 = gate1762.observe(mob.isDead());
                if (gate1762.accept()) return;
                LivingEntity current = mob.getTarget();
                var liveBranch540 = BloodGate.Overtake_close_branch1.observe(current == null);
                if (liveBranch540.probe == 2) liveBranch540 = liveBranch540.observe(Objects.equals(current.getUniqueId(), last));
                if (liveBranch540.accept())
                    mob.setTarget(previous != null && previous.isValid() && !previous.isDead()
                            && previous.getWorld().equals(mob.getWorld()) ? previous : null);
            } finally {
                clearDisplays();
            }
        }

        private void clearDisplays() {
            // Removing a display can synchronously close the entire link.
            if (displays.isEmpty()) return;
            var owned = List.copyOf(displays);
            displays.clear();
            owned.forEach(BlockDisplay::remove);
        }

        void draw() {
            Location from = DisplayOrigin.body(player);
            Location to = mob.getBoundingBox().getCenter().toLocation(mob.getWorld());
            Vector delta = to.toVector().subtract(from.toVector());
            int count = BloodRules.haunt_tendril(delta.getX(), delta.getY(), delta.getZ(), age, Math.PI, path);
            for (int i = 0; i <= count; i++) {
                int p = i * 8;
                double envelope = Math.sin(path[p + 5]), phase = path[p + 6];
                double swing = Math.sin(phase) * .22 * envelope;
                tendril.put(i, from.clone().add(path[p], path[p + 1], path[p + 2])
                        .add(path[p + 3] * swing, 0, path[p + 4] * swing)
                        .add(0, Math.cos(phase) * .14 * envelope, 0));
            }
            var decision865 = BloodGate.Overtake_draw_decision1.observe(displayMotion.due());
            if (decision865.probe == 2) decision865 = decision865.observe(tendril.draw(count + 1));
            boolean draw = decision865.accept();
            while (displays.size() > count) displays.removeLast().remove();
            for (int i = 0; i < count; i++) {
                if (closing) return;
                Location at = tendril.at(i), next = tendril.at(i + 1);
                var gate1763 = BloodGate.Overtake_draw_gate1.observe(!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4));
                if (gate1763.probe == 2) gate1763 = gate1763.observe(GeneralMethods.isRegionProtectedFromBuild(Overtake.this, at));
                if (closing) return;
                if (gate1763.accept()) {
                    clearDisplays();
                    return;
                }
                at.setYaw(0);
                at.setPitch(0);
                BlockDisplay display;
                if (displays.size() <= i) {
                    display = DisplaySpawn.block(at, visual -> {
                        visual.setBlock(SpiritPalette.DARK.core.createBlockData());
                        visual.setPersistent(false);
                        visual.setInvulnerable(true);
                        visual.setGravity(false);
                        visual.setBrightness(SpiritPalette.DARK.brightness);
                        visual.setShadowRadius(0);
                        visual.setShadowStrength(0);
                        DisplayMotion.smooth(visual);
                        visual.addScoreboardTag("psh_overtake_tendril");
                    });
                    var gate1764 = BloodGate.Overtake_draw_gate2.observe(closing);
                    if (gate1764.probe == 2) gate1764 = gate1764.observe(CONTROLLED.get(mob.getUniqueId()) != this);
                    if (gate1764.accept()) { display.remove(); return; }
                    displays.add(display);
                } else {
                    display = displays.get(i);
                    if (!display.isValid()) {
                        clearDisplays();
                        return;
                    }
                    if (!draw) continue;
                    tendril.interpolate(display);
                    display.teleport(at);
                    var gate1765 = BloodGate.Overtake_draw_gate3.observe(closing);
                    if (gate1765.probe == 2) gate1765 = gate1765.observe(CONTROLLED.get(mob.getUniqueId()) != this);
                    if (gate1765.accept()) return;
                }
                Vector span = next.toVector().subtract(at.toVector());
                double length = span.length();
                if (length < 1e-6) continue;
                float width = (float) path[i * 8 + 7];
                var rotation = new Quaternionf().rotateTo(new Vector3f(0, 0, 1),
                        new Vector3f((float) span.getX(), (float) span.getY(), (float) span.getZ()).normalize());
                DisplayMotion.transform(display, new Transformation(new Vector3f(-width / 2, -width / 2, 0).rotate(rotation),
                        rotation, new Vector3f(width, width, (float) length), new Quaternionf()));
            }
        }

    }

    static <T extends LivingEntity> List<T> nearest(List<T> targets, Vector origin, int capacity) {
        if (targets.isEmpty()) return targets;
        double[] distances = new double[targets.size()];
        for (int i = 0; i < targets.size(); i++)
            distances[i] = targets.get(i).getBoundingBox().getCenter().distanceSquared(origin);
        int[] order = new int[targets.size()];
        int count = BloodRules.haunt_rank(distances, capacity, order);
        List<T> ranked = new ArrayList<>(count);
        for (int i = 0; i < count; i++) ranked.add(targets.get(order[i]));
        return ranked;
    }

    public Overtake(Player player) {
        super(player);
        if (player == null || bPlayer == null) return;
        Overtake active = CoreAbility.getAbility(player, Overtake.class);
        if (active != null) { active.remove(); return; }
        var gate1766 = BloodGate.Overtake_Overtake_gate1.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate1766.probe == 2) gate1766 = gate1766.observe(CONTROLLED.size() >= MAX_LEASES);
        if (gate1766.probe == 3) gate1766 = gate1766.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1766.accept()) return;
        var cfg = SpiritModule.getConfig();
        double[] bounds = {cfg.getDouble(PATH + "Range", BloodTuning.Read_Overtake_Range),
                cfg.getDouble(PATH + "SelectionRange", BloodTuning.Read_Overtake_SelectionRange),
                cfg.getDouble(PATH + "TargetRange", BloodTuning.Read_Overtake_TargetRange)};
        durationMillis = BloodRules.haunt_overtake(cfg.getLong(PATH + "Duration", BloodTuning.Read_Overtake_Duration), bounds);
        range = bounds[0];
        double selection = bounds[1];
        targetRange = bounds[2];
        castWorld = player.getWorld();
        Location origin = player.getLocation();
        Vector eye = player.getEyeLocation().toVector();
        var nearby = player.getWorld().getNearbyEntities(origin, selection, selection, selection).stream()
                .filter(Mob.class::isInstance).map(Mob.class::cast)
                .filter(mob -> validMob(mob, selection) && !CONTROLLED.containsKey(mob.getUniqueId()));
        int available = MAX_LEASES - CONTROLLED.size();
        List<Mob> candidates = nearest(nearby.toList(), eye, available);
        if (candidates.isEmpty()) return;
        if (!DarkInputs.begin(this, MAX_LEASES)) return;
        for (Mob mob : candidates) {
            if (isRemoved()) return;
            var gate1767 = BloodGate.Overtake_Overtake_gate2.observe(validMob(mob, selection));
            if (gate1767.probe == 2) gate1767 = gate1767.observe(closing);
            if (gate1767.probe == 3) gate1767 = gate1767.observe(CONTROLLED.size() >= MAX_LEASES);
            if (gate1767.accept()) continue;
            incoming.put(mob, new EffectTravel.Flight(DisplayOrigin.body(player), .85));
        }
        if (incoming.isEmpty()) remove();
    }

    private void extend() {
        flights: for (Mob mob : List.copyOf(incoming.keySet())) {
            var flight = incoming.get(mob);
            var gate1768 = BloodGate.Overtake_extend_gate1.observe(closing);
            if (gate1768.probe == 2) gate1768 = gate1768.observe(flight == null);
            if (gate1768.accept()) return;
            boolean valid = validMob(mob, range);
            long plan = BloodRules.darkdrive_extend(valid, valid ? CONTROLLED.size() : 0, MAX_LEASES);
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DARKDRIVE_OP_DISCARD -> { incoming.remove(mob); continue flights; }
                    case BloodRules.DARKDRIVE_OP_UNCLAIMED -> {
                        if (CONTROLLED.containsKey(mob.getUniqueId())) { incoming.remove(mob); continue flights; }
                    }
                    case BloodRules.DARKDRIVE_OP_ADVANCE -> {
                        if (!flight.advance(this, mob.getBoundingBox().getCenter().toLocation(castWorld))) {
                            incoming.remove(mob);
                            continue flights;
                        }
                    }
                    case BloodRules.DARKDRIVE_OP_TRAIL ->
                            castWorld.spawnParticle(org.bukkit.Particle.WITCH, flight.head(), 3, .04, .04, .04, .001);
                    case BloodRules.DARKDRIVE_OP_ARRIVAL -> {
                        var gate1769 = BloodGate.Overtake_extend_gate2.observe(flight.arrived());
                        if (gate1769.probe == 2) gate1769 = gate1769.observe(incoming.remove(mob) != flight);
                        if (gate1769.probe == 3) gate1769 = gate1769.observe(closing);
                        if (gate1769.accept()) continue flights;
                    }
                    case BloodRules.DARKDRIVE_OP_CLAIM -> {
                        Link link = new Link(mob);
                        if (CONTROLLED.putIfAbsent(mob.getUniqueId(), link) != null) continue flights;
                        links.put(mob.getUniqueId(), link);
                    }
                    case BloodRules.DARKDRIVE_OP_RELEASE_OWNER -> {
                        if (player.equals(mob.getTarget())) mob.setTarget(null);
                    }
                    default -> throw new IllegalStateException("Unknown Overtake action");
                }
            }
        }
    }

    private boolean validMob(Mob mob, double radius) {
        return !closing && player != null && player.getWorld() == castWorld && player.isOnline() && !player.isDead()
                && mob.isValid() && !mob.isDead() && !mob.isInvulnerable() && !SpiritSummons.marked(mob)
                && !(mob instanceof Boss) && !(mob instanceof Tameable pet && pet.isTamed())
                && !mob.hasMetadata("NPC") && !mob.hasMetadata("BendingImmunity") && !mob.hasMetadata("BendingMovementImmunity")
                && !mob.getScoreboardTags().contains("wilds:uncontrollable")
                && !mob.getScoreboardTags().contains("wilds:boss")
                && mob.getPersistentDataContainer().getKeys().stream().noneMatch(k -> switch (k.toString()) {
                    case "wildsmobs:mob_type", "wildsnpcs:npc-id" -> true;
                    default -> false;
                })
                && player.getWorld().equals(mob.getWorld())
                && player.getLocation().distanceSquared(mob.getLocation()) <= radius * radius
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, mob.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, mob.getBoundingBox().getCenter().toLocation(mob.getWorld()))
                && !closing;
    }

    public static boolean permits(Mob mob, LivingEntity target) {
        Link link = CONTROLLED.get(mob.getUniqueId());
        var decision866 = BloodGate.Overtake_permits_decision1.observe(link == null);
        if (decision866.probe == 2) decision866 = decision866.observe(link.targetAllowed(target));
        return decision866.accept();
    }

    private boolean clear(Mob mob, LivingEntity target) {
        Location from = mob.getBoundingBox().getCenter().toLocation(mob.getWorld());
        Vector direction = target.getBoundingBox().getCenter().subtract(from.toVector());
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, from, direction, .08);
    }

    @Override public void progress() {
        int flightPlan;
        if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || (flightPlan = BloodRules.haunt_flights(getRunningTicks(), durationMillis, incoming.size())) < 0) {
            remove();
            return;
        }
        // Debit every held lease before any mob can act or retarget this tick.
        if (flightPlan == 2) incoming.clear();
        else if (flightPlan == 1) extend();
        var gate1770 = BloodGate.Overtake_progress_gate1.observe(closing);
        if (gate1770.probe == 2) gate1770 = gate1770.observe(isRemoved());
        if (gate1770.accept()) return;
        int action = BloodRules.dark_overtake(getRunningTicks(), links.size(), incoming.size());
        if (action == 0) return;
        var gate1771 = BloodGate.Overtake_progress_gate2.observe(action < 0);
        if (gate1771.probe == 2) gate1771 = gate1771.observe(Stamina.spendForAction(this, "PerMobPerTick", links.size()));
        if (gate1771.accept()) { remove(); return; }
        for (Link link : new ArrayList<>(links.values())) {
            if (closing) return;
            var gate1772 = BloodGate.Overtake_progress_gate3.observe(CONTROLLED.get(link.mob.getUniqueId()) != link);
            if (gate1772.probe == 2) gate1772 = gate1772.observe(validMob(link.mob, range));
            if (gate1772.accept()) {
                link.close();
                links.remove(link.mob.getUniqueId());
                continue;
            }
            var current = link.mob.getTarget();
            var effectGate309 = BloodGate.Overtake_progress_effect1.observe(current != null);
            if (effectGate309.probe == 2) effectGate309 = effectGate309.observe(link.targetAllowed(current));
            if (effectGate309.accept()) link.mob.setTarget(null);
            var gate1773 = BloodGate.Overtake_progress_gate4.observe(closing);
            if (gate1773.probe == 2) gate1773 = gate1773.observe(CONTROLLED.get(link.mob.getUniqueId()) != link);
            if (gate1773.accept()) return;
            link.draw();
            if (closing) return;
            if (action == 2) {
                Location origin = link.mob.getBoundingBox().getCenter().toLocation(link.mob.getWorld());
                Vector center = origin.toVector();
                var candidates = nearest(origin.getWorld().getNearbyEntities(origin, targetRange, targetRange, targetRange).stream()
                        .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                        .filter(link::targetAllowed).filter(target -> clear(link.mob, target))
                        .toList(), center, -1);
                for (LivingEntity target : candidates) {
                    var gate1774 = BloodGate.Overtake_progress_gate5.observe(closing);
                    if (gate1774.probe == 2) gate1774 = gate1774.observe(CONTROLLED.get(link.mob.getUniqueId()) != link);
                    if (gate1774.accept()) return;
                    var gate1775 = BloodGate.Overtake_progress_gate6.observe(link.targetAllowed(target));
                    if (gate1775.probe == 2) gate1775 = gate1775.observe(clear(link.mob, target));
                    if (gate1775.accept()) continue;
                    link.mob.setTarget(target);
                    var gate1776 = BloodGate.Overtake_progress_gate7.observe(closing);
                    if (gate1776.probe == 2) gate1776 = gate1776.observe(CONTROLLED.get(link.mob.getUniqueId()) != link);
                    if (gate1776.accept()) return;
                    if (target.equals(link.mob.getTarget())) { link.last = target.getUniqueId(); break; }
                }
                var existing = link.mob.getTarget();
                var effectGate310 = BloodGate.Overtake_progress_effect2.observe(existing != null);
                if (effectGate310.probe == 2) effectGate310 = effectGate310.observe(link.targetAllowed(existing));
                if (effectGate310.accept()) link.mob.setTarget(null);
            }
        }
        if (links.isEmpty() && incoming.isEmpty()) remove();
        age++;
    }

    @Override public void remove() {
        var gate1777 = BloodGate.Overtake_remove_gate1.observe(closing);
        if (gate1777.probe == 2) gate1777 = gate1777.observe(isRemoved());
        if (gate1777.accept()) return;
        closing = true;
        incoming.clear();
        List.copyOf(links.values()).forEach(Link::close);
        links.clear();
        if (isStarted()) bPlayer.addCooldown(this);
        super.remove();
    }
    @Override public Object createNewComboInstance(Player player) { return new Overtake(player); }
    @Override public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_OVERTAKE);
    }
    @Override public String getName() { return "Overtake"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", BloodTuning.Read_Overtake_Cooldown)); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Overtake.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Overtake.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Overtake.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Overtake.isExplosiveAbility; }
}
