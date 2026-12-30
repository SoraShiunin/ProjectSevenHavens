package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.interaction.BeamBend;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.ExplosionDebris;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.spirit.ability.dark.DarkBeam;
import com.projectsevenhavens.spirit.ability.dark.DarkBeamCharge;
import com.projectsevenhavens.spirit.ability.light.LightBeam;
import com.projectsevenhavens.spirit.ability.light.LightBeamCharge;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.waterbending.SurgeWall;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import com.projectsevenhavens.GeneralMethods;

public final class SpiritBeam {
    private static final int MAX_OWNERS = BloodTuning.Constant_SpiritBeam_MAX_OWNERS;
    private static final int MAX_RECENT_HITS = BloodTuning.Constant_SpiritBeam_MAX_RECENT_HITS;
    private final int[] hitClock = new int[1];
    private static final double CLASH_DISTANCE = BloodTuning.Constant_SpiritBeam_CLASH_DISTANCE;
    private static final List<Class<? extends SpiritAbility>> STAGES =
            List.of(LightBeamCharge.class, DarkBeamCharge.class, LightBeam.class, DarkBeam.class);
    private static final Map<UUID, SpiritAbility> starting = new HashMap<>();
    private static final Set<SpiritBeam> pending = new LinkedHashSet<>();
    private final SpiritAbility ability;
    private final CastOrigin castOrigin;
    private final boolean dark;
    private final SpiritPalette palette;
    private final BeamRope rope;
    private final BeamBend bend = new BeamBend();
    private List<Span> path = List.of();
    private int firstTip;
    private double[] packed = new double[0];
    private final int[] tip = new int[5];
    private final double[] limits = new double[12];
    private boolean drawable;
    private boolean impactDue;
    private BoundingBox bounds, clashBounds;
    private boolean struckWall;
    private int nextChips;
    private Location previousImpact;
    private final Map<UUID, Integer> hits = new HashMap<>();
    private Location start, end;
    private Vector aim;
    private double damage;
    private final double[] profile = new double[79];
    private int quarters;
    private int age;

    private record Span(Location from, Location to, double length) {}

    public interface Held {
        CastOrigin beamOrigin();
    }

    /** One original slot and world survive the handoff from charge to beam. */
    public static final class CastOrigin {
        private final World world;
        private final int slot;
        private boolean cancelled;

        public CastOrigin(World world, int slot) {
            this.world = world;
            this.slot = slot;
        }

        public World world() { return world; }
        public int slot() { return slot; }

        public static CastOrigin take(Player player) {
            return player == null ? null : new CastOrigin(player.getWorld(), player.getInventory().getHeldItemSlot() + 1);
        }

        public boolean owns(SpiritAbility cast, String abilityName) {
            final Player owner = cast.getPlayer();
            final var bending = cast.getBendingPlayer();
            var gate1611 = BloodGate.SpiritBeam_owns_gate1.observe(cancelled);
            if (gate1611.probe == 2) gate1611 = gate1611.observe(owner == null);
            if (gate1611.probe == 3) gate1611 = gate1611.observe(bending == null);
            if (gate1611.probe == 4) gate1611 = gate1611.observe(owner.getWorld() != world);
            if (gate1611.accept()) return false;
            Map<Integer, String> saved = MultiAbilityManager.playerAbilities.get(owner);
            return abilityName.equalsIgnoreCase((saved == null ? bending.getAbilities() : saved).get(slot));
        }
    }

    /** Light and dark preparations and their released beams share the same held-input lane. */
    public static boolean hasCast(Player player) {
        return heldBeam(player) != null;
    }

    public static boolean reserves(Player player, String boundName) {
        String held = heldBeam(player);
        return held != null && !held.equalsIgnoreCase(boundName);
    }

    public static void release(Player player) {
        interrupt(player, 0, null);
    }

    /** The binding event precedes the change to the profile's bind map. */
    public static void bindingChanged(Player player, int slot, String replacement) {
        var effectGate279 = BloodGate.SpiritBeam_bindingChanged_effect1.observe(slot >= 1);
        if (effectGate279.probe == 2) effectGate279 = effectGate279.observe(slot <= 9);
        if (effectGate279.accept()) interrupt(player, slot, replacement);
    }

    private static void interrupt(Player player, int slot, String replacement) {
        SpiritAbility active = heldStage(player);
        if (active == null) return;
        CastOrigin origin = active instanceof Held held ? held.beamOrigin() : null;
        int action = BloodRules.umbra_interrupt(slot, origin == null ? 0 : origin.slot(), origin != null,
                slot != 0 && origin != null && origin.slot() == slot && parentName(active).equalsIgnoreCase(replacement));
        if (action == 0) return;
        if (action == 2) origin.cancelled = true;
        var effectGate280 = BloodGate.SpiritBeam_interrupt_effect1.observe(active.isStarted());
        if (effectGate280.probe == 2) effectGate280 = effectGate280.observe(active.isRemoved());
        if (effectGate280.accept()) active.remove();
    }

    private static String heldBeam(Player player) {
        var stage = heldStage(player);
        return stage == null ? null : parentName(stage);
    }

    private static String parentName(SpiritAbility cast) {
        return cast instanceof DarkBeam || cast instanceof DarkBeamCharge ? "DarkBeam" : "LightBeam";
    }

    private static final class HeldPriority {
        static final int[] ORDER = new int[STAGES.size() + 1];
        static final int COUNT = BloodRules.bindspirit_stages(ORDER);
    }

    private static SpiritAbility heldStage(Player player) {
        if (player == null) return null;
        for (int i = 0; i < HeldPriority.COUNT; i++) {
            int lane = HeldPriority.ORDER[i];
            if (lane < 0) {
                var opening = starting.get(player.getUniqueId());
                if (opening != null) return opening;
                continue;
            }
            var stage = CoreAbility.getAbility(player, STAGES.get(lane));
            var liveBranch526 = BloodGate.SpiritBeam_heldStage_branch1.observe(stage != null);
            if (liveBranch526.probe == 2) liveBranch526 = liveBranch526.observe(stage.isRemoved());
            if (liveBranch526.accept()) return stage;
        }
        return null;
    }

    /** Reserve capacity across synchronous start events, before CoreAbility registers the instance. */
    public static void startIfAvailable(SpiritAbility cast, Runnable start) {
        Player player = cast.getPlayer();
        var liveBranch527 = BloodGate.SpiritBeam_startIfAvailable_branch1.observe(player == null);
        if (liveBranch527.probe == 2) liveBranch527 = liveBranch527.observe(hasCast(player));
        if (liveBranch527.accept()) return;
        Set<UUID> owners = new HashSet<>(starting.keySet());
        for (var type : STAGES) {
            for (var stage : CoreAbility.getAbilities(type)) {
                if (!stage.isRemoved()) owners.add(stage.getPlayer().getUniqueId());
            }
        }
        int[] order = new int[3];
        int count = BloodRules.bindspirit_start(owners.size(), MAX_OWNERS, order);
        if (count == 0) return;
        UUID owner = player.getUniqueId();
        try {
            for (int i = 0; i < count; i++) switch (order[i]) {
                case BloodRules.BINDSPIRIT_OP_RESERVE -> starting.put(owner, cast);
                case BloodRules.BINDSPIRIT_OP_START -> start.run();
                case BloodRules.BINDSPIRIT_OP_VERIFY -> {
                    CastOrigin origin = cast instanceof Held held ? held.beamOrigin() : null;
                    var effectGate281 = BloodGate.SpiritBeam_startIfAvailable_effect1.observe(cast.isStarted());
                    if (effectGate281.probe == 2) effectGate281 = effectGate281.observe(cast.isRemoved());
                    if (effectGate281.probe == 3) effectGate281 = effectGate281.observe(origin != null);
                    if (effectGate281.probe == 4) effectGate281 = effectGate281.observe(origin.owns(cast, parentName(cast)));
                    if (effectGate281.accept()) cast.remove();
                }
            }
        } finally {
            starting.remove(owner);
        }
    }

    /** The normal window includes tick 200. Allow one second to punch even with a long custom charge. */
    public static boolean preparationExpired(long age, long chargeTicks) {
        return BloodRules.channel_deadline(age, chargeTicks);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark) {
        this(ability, dark, null);
    }

    public SpiritBeam(SpiritAbility ability, boolean dark, CastOrigin castOrigin) {
        this.ability = ability;
        this.dark = dark;
        this.castOrigin = castOrigin;
        this.palette = dark ? SpiritPalette.DARK : SpiritPalette.LIGHT;
        this.rope = new BeamRope(ability, 64, palette.brightness);
    }

    public boolean retainsOrigin() {
        var policy = BloodGate.SpiritBeam_retainsOrigin;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> castOrigin == null;
                case 2 -> castOrigin.owns(ability, ability.getName());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public CastOrigin origin() { return castOrigin; }

    public void advance(double range, double damage, double width) {
        var player = ability.getPlayer();
        Location eye = GeneralMethods.getBendingEye(player);
        this.aim = eye.getDirection();
        sampleOrigin(eye, true, range, damage, width);
        quarters = (int) profile[70];
        this.damage = profile[1];
        pending.add(this);
    }

    private void sampleOrigin(Location eye, boolean advance, double range, double damage, double width) {
        age = BloodRules.finalribbon_aim(advance, age, range, damage, width,
                eye.getX(), eye.getY(), eye.getZ(), aim.getX(), aim.getY(), aim.getZ(), profile);
        start = eye.clone();
        start.setX(profile[71]);
        start.setY(profile[72]);
        start.setZ(profile[73]);
        end = start.clone();
    }

    /** Wait for moving barriers to progress before sampling this tick's beam. */
    private void trace() {
        struckWall = false;
        Location eye = GeneralMethods.getBendingEye(ability.getPlayer());
        aim = eye.getDirection();
        bend.sample(aim);
        sampleOrigin(eye, false, 0, 0, 0);
        if (!AirMovementRoute.permitted(ability, eye, new Vector())) {
            ability.remove();
            return;
        }
        int quarters = this.quarters;
        int count = (int) profile[4];
        double[] axes = new double[3 * count];
        double[] samples = new double[3 * quarters];
        int accepted = 0;
        if (!visible(eye, start, profile[74])) {
            struckWall = hitTerrain(eye, start);
            start = eye;
            end = eye.clone();
        } else if (!blocked(eye, start, true)) {
            // Sample against the full range before clipping. A wall cuts off the tip
            // without compressing the turn into the remaining visible length.
            for (int i = 0; i < count; i++) {
                Vector tangent = bend.direction(profile[6+i]);
                axes[3*i] = tangent.getX();
                axes[3*i+1] = tangent.getY();
                axes[3*i+2] = tangent.getZ();
            }
            int traced = count == 0 ? 0 : BloodRules.channel_trace(quarters,
                    end.getX(), end.getY(), end.getZ(), axes, samples);
            while (traced > 0 && accepted < quarters) {
                if (!ready()) return;
                int pos = 3 * accepted;
                Location next = end.clone();
                next.setX(samples[pos]);
                next.setY(samples[pos+1]);
                next.setZ(samples[pos+2]);
                if (!visible(end, next, profile[74])) {
                    struckWall = hitTerrain(end, next);
                    break;
                }
                if (blocked(end, next, true)) break;
                end = next;
                accepted++;
            }
        }
        if (!ready()) return;
        int rows = BloodRules.finalribbon_clip(accepted, struckWall, age, nextChips, previousImpact != null, tip);
        double moved = tip[4] != 0 ? previousImpact.distanceSquared(end) : 1;
        double[] ends = new double[rows * 4];
        if (packed.length != 13 * rows) packed = new double[13 * rows];
        limits[0] = start.getX();
        limits[1] = start.getY();
        limits[2] = start.getZ();
        limits[3] = aim.getX();
        limits[4] = aim.getY();
        limits[5] = aim.getZ();
        limits[6] = end.getX();
        limits[7] = end.getY();
        limits[8] = end.getZ();
        int size = BloodRules.umbra_publish(accepted, axes, samples, path.size(),
                path.isEmpty() ? 0 : path.getLast().length, struckWall, moved, age, nextChips, CLASH_DISTANCE,
                ends, packed, limits, tip);
        firstTip = tip[0];
        impactDue = tip[2] != 0;
        drawable = tip[3] != 0;
        List<Span> spans = new ArrayList<>(rows);
        Location from = start;
        if (!drawable) spans.add(new Span(start, end, 0));
        for (int i = 0; i < size; i++) {
            Location to = from.clone();
            to.setX(ends[4*i]);
            to.setY(ends[4*i+1]);
            to.setZ(ends[4*i+2]);
            spans.add(new Span(from, to, ends[4*i+3]));
            from = to;
        }
        path = spans;
        bounds = new BoundingBox(limits[0], limits[1], limits[2], limits[3], limits[4], limits[5]);
        clashBounds = new BoundingBox(limits[6], limits[7], limits[8], limits[9], limits[10], limits[11]);
    }

    private boolean hitTerrain(Location from, Location to) {
        var policy = BloodGate.SpiritBeam_hitTerrain;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> AirMovementRoute.permitted(ability, from, to.toVector().subtract(from.toVector()));
                case 2 -> GeneralMethods.projectileClear(to.getWorld(), to.toVector(), profile[74]);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Resolve all current opposing volumes before any beam renders or damages a target. */
    public static void resolvePending() {
        if (pending.isEmpty()) return;
        final var frame = List.copyOf(pending);
        pending.clear();
        int[] actions = new int[6 * frame.size() + 4];
        int size = BloodRules.umbra_round(frame.size(), actions);
        for (int at = 0; at < size; at += 2) {
            int op = actions[at], i = actions[at + 1];
            if (op == BloodRules.UMBRA_OP_DARK) { sampleTips(frame, DarkBeam.class); continue; }
            if (op == BloodRules.UMBRA_OP_LIGHT) { sampleTips(frame, LightBeam.class); continue; }
            SpiritBeam beam = frame.get(i);
            try {
                if (!beam.readyToResolve()) continue;
                switch (op) {
                    case BloodRules.UMBRA_OP_TRACE -> beam.trace();
                    case BloodRules.UMBRA_OP_CLASH -> {
                        for (int j = i + 1; j < frame.size(); j++) {
                            SpiritBeam other = frame.get(j);
                            var gate1612 = BloodGate.SpiritBeam_resolvePending_gate1.observe(other.ready());
                            if (gate1612.probe == 2) gate1612 = gate1612.observe(beam.clash(other));
                            if (gate1612.accept()) break;
                        }
                    }
                    case BloodRules.UMBRA_OP_DISPLAY -> beam.displayAndHit();
                }
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
    }

    private static void sampleTips(List<SpiritBeam> frame, Class<? extends SpiritAbility> type) {
        int[] order = new int[3];
        for (SpiritBeam beam : frame) {
            if (!BloodRules.bindspirit_tips(type.isInstance(beam.ability), beam.profile[78] != 0,
                    beam.drawable, beam.path.size(), order)) continue;
            try {
                if (!beam.readyToResolve()) continue;
                tips: for (int i = beam.firstTip; i < beam.path.size(); i++) {
                    boolean accepted = false;
                    for (int op : order) switch (op) {
                        case BloodRules.BINDSPIRIT_OP_SAMPLE ->
                                accepted = TeamContact.sample(beam.ability, beam.path.get(i).to);
                        case BloodRules.BINDSPIRIT_OP_CONSUME -> {
                            if (!accepted) continue;
                            if (!beam.ability.isRemoved()) beam.ability.remove();
                            break tips;
                        }
                        case BloodRules.BINDSPIRIT_OP_RETAIN -> {
                            var gate1613 = BloodGate.SpiritBeam_sampleTips_gate1.observe(beam.ready());
                            if (gate1613.probe == 2) gate1613 = gate1613.observe(beam.retainsOrigin());
                            if (gate1613.accept()) break tips;
                        }
                    }
                }
            } catch (RuntimeException failure) {
                beam.fail(failure);
            }
        }
    }

    private boolean ready() {
        var player = ability.getPlayer();
        var decision823 = BloodGate.SpiritBeam_ready_decision1.observe(aim != null);
        if (decision823.probe == 2) decision823 = decision823.observe(start != null);
        if (decision823.probe == 3) decision823 = decision823.observe(end != null);
        if (decision823.probe == 4) decision823 = decision823.observe(ability.isStarted());
        if (decision823.probe == 5) decision823 = decision823.observe(ability.isRemoved());
        if (decision823.probe == 6) decision823 = decision823.observe(player != null);
        if (decision823.probe == 7) decision823 = decision823.observe(player.isOnline());
        if (decision823.probe == 8) decision823 = decision823.observe(player.isDead());
        if (decision823.probe == 9) decision823 = decision823.observe(player.isSneaking());
        if (decision823.probe == 10) decision823 = decision823.observe(player.getWorld().equals(start.getWorld()));
        return decision823.accept();
    }

    private boolean readyToResolve() {
        var bending = ability.getBendingPlayer();
        // A permission hook may itself interrupt the cast or change its slot.
        var liveBranch528 = BloodGate.SpiritBeam_readyToResolve_branch1.observe(ready());
        if (liveBranch528.probe == 2) liveBranch528 = liveBranch528.observe(retainsOrigin());
        if (liveBranch528.probe == 3) liveBranch528 = liveBranch528.observe(bending != null);
        if (liveBranch528.probe == 4) liveBranch528 = liveBranch528.observe(dark ? bending.canBendIgnoreBinds(ability)
                : bending.canBendIgnoreBindsCooldowns(ability));
        if (liveBranch528.probe == 5) liveBranch528 = liveBranch528.observe(ready());
        if (liveBranch528.probe == 6) liveBranch528 = liveBranch528.observe(retainsOrigin());
        if (liveBranch528.accept()) return true;
        var effectGate282 = BloodGate.SpiritBeam_readyToResolve_effect1.observe(ability.isStarted());
        if (effectGate282.probe == 2) effectGate282 = effectGate282.observe(ability.isRemoved());
        if (effectGate282.accept()) ability.remove();
        return false;
    }

    /** Compare only the current, already clipped spans, never the chord across a bend. */
    private Location contact(SpiritBeam other) {
        double[] points = new double[17];
        System.arraycopy(other.limits, 6, points, 6, 6);
        int cursor = 0;
        var incoming = other.path;
        while ((cursor = BloodRules.umbra_contact(packed, other.packed, cursor, points)) != 0) {
            Location left = path.get((int) points[12]).from.clone();
            Location right = incoming.get((int) points[13]).from.clone();
            left.setX(points[0]); left.setY(points[1]); left.setZ(points[2]);
            right.setX(points[3]); right.setY(points[4]); right.setZ(points[5]);
            Location impact = new Location(left.getWorld(), points[14], points[15], points[16]);
            var gate1614 = BloodGate.SpiritBeam_contact_gate1.observe(connected(left, impact));
            if (gate1614.probe == 2) gate1614 = gate1614.observe(other.connected(right, impact));
            if (gate1614.accept()) return impact;
            var gate1615 = BloodGate.SpiritBeam_contact_gate2.observe(ready());
            if (gate1615.probe == 2) gate1615 = gate1615.observe(other.ready());
            if (gate1615.accept()) return null;
        }
        return null;
    }

    private boolean clash(SpiritBeam other) {
        var gate1616 = BloodGate.SpiritBeam_clash_gate1.observe(dark == other.dark);
        if (gate1616.probe == 2) gate1616 = gate1616.observe(start.getWorld().equals(other.start.getWorld()));
        if (gate1616.probe == 3) gate1616 = gate1616.observe(path.isEmpty());
        if (gate1616.probe == 4) gate1616 = gate1616.observe(other.path.isEmpty());
        if (gate1616.probe == 5) gate1616 = gate1616.observe(clashBounds.overlaps(other.bounds));
        if (gate1616.accept()) return false;
        Location impact = contact(other);
        var liveBranch529 = BloodGate.SpiritBeam_clash_branch1.observe(impact == null);
        if (liveBranch529.probe == 2) liveBranch529 = liveBranch529.observe(other.readyToResolve());
        if (liveBranch529.accept()) return false;
        var gate1617 = BloodGate.SpiritBeam_clash_gate2.observe(AirMovementRoute.permitted(ability, impact, new Vector()));
        if (gate1617.probe == 2) gate1617 = gate1617.observe(AirMovementRoute.permitted(other.ability, impact, new Vector()));
        if (gate1617.probe == 3) gate1617 = gate1617.observe(ready());
        if (gate1617.probe == 4) gate1617 = gate1617.observe(other.ready());
        if (gate1617.accept()) return false;
        impact.getWorld().spawnParticle(Particle.FLASH, impact, 1, org.bukkit.Color.WHITE);
        impact.getWorld().spawnParticle(Particle.END_ROD, impact, 20, .5, .5, .5, 0);
        ExplosionDebris.burst(ability, impact, palette.accent);
        // Retire both frames before invoking either ability's normal cleanup/cooldown.
        this.aim = null;
        other.aim = null;
        try {
            ability.remove();
        } finally {
            other.ability.remove();
        }
        return true;
    }

    private void fail(RuntimeException failure) {
        org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to resolve " + ability.getName(), failure);
        try {
            ability.remove();
        } catch (RuntimeException cleanup) {
            org.bukkit.Bukkit.getLogger().log(java.util.logging.Level.SEVERE, "Unable to remove " + ability.getName(), cleanup);
        } finally {
            close();
        }
    }

    private void displayAndHit() {
        var player = ability.getPlayer();
        if (impactDue) {
            previousImpact = end.clone();
            nextChips = tip[1];
            ExplosionDebris.burst(ability, end, palette.accent);
        }
        var gate1618 = BloodGate.SpiritBeam_displayAndHit_gate1.observe(path.isEmpty());
        if (gate1618.probe == 2) gate1618 = gate1618.observe(drawable);
        if (gate1618.accept()) {
            rope.clear();
            return;
        }
        render();
        if (!readyToResolve()) return;
        int[] expiry = new int[hits.size()];
        int pos = 0;
        for (int until : hits.values()) expiry[pos++] = until;
        int action = BloodRules.summon_beam_frame(damage, age, MAX_RECENT_HITS, expiry);
        if (action == 0) return;
        var active = hits.values().iterator();
        for (int keep : expiry) {
            active.next();
            if (keep == 0) active.remove();
        }
        if (action == 1) return;
        // The rotating filaments reach just under half the rendered width.
        double halfWidth = profile[3];
        for (Contact contact : contacts(halfWidth)) {
            var gate1619 = BloodGate.SpiritBeam_displayAndHit_gate2.observe(ready());
            if (gate1619.probe == 2) gate1619 = gate1619.observe(hits.size() >= MAX_RECENT_HITS);
            if (gate1619.accept()) return;
            LivingEntity living = contact.target;
            var gate1620 = BloodGate.SpiritBeam_displayAndHit_gate3.observe(hits.containsKey(living.getUniqueId()));
            if (gate1620.probe == 2) gate1620 = gate1620.observe(opponent(player, living));
            if (gate1620.accept()) continue;
            BoundingBox body = living.getBoundingBox();
            Location center = body.getCenter().toLocation(living.getWorld());
            if (!connectedToBody(contact.index, halfWidth, body, center)) continue;
            if (!readyToResolve()) return;
            if (!stillAtContact(player, living, center)) continue;
            double healthBefore = living.getHealth() + living.getAbsorptionAmount();
            DamageHandler.damageEntity(living, damage, ability);
            if (!readyToResolve()) return;
            int impact = BloodRules.spirits_beam_hit(healthBefore, living.getHealth(), living.getAbsorptionAmount(),
                    age, dark, hitClock);
            if (impact == 0) continue;
            hits.put(living.getUniqueId(), hitClock[0]);
            ExplosionDebris.burst(ability, center, palette.accent);
            if (impact == 2) {
                for (var effect : List.copyOf(living.getActivePotionEffects())) {
                    var gate1621 = BloodGate.SpiritBeam_displayAndHit_gate4.observe(readyToResolve());
                    if (gate1621.probe == 2) gate1621 = gate1621.observe(stillAtContact(player, living, center));
                    if (gate1621.accept()) break;
                    // Potion listeners may replace a different effect while an earlier one is being removed.
                    if (!effect.equals(living.getPotionEffect(effect.getType()))) continue;
                    living.removePotionEffect(effect.getType());
                }
            }
        }
    }

    private record Contact(LivingEntity target, int index, double distanceSquared) {}

    /** One world query and one candidate per body, ordered by first contact along the rope. */
    private List<Contact> contacts(double halfWidth) {
        var nearby = start.getWorld().getNearbyEntities(bounds.clone().expand(halfWidth), GeneralMethods.getLivingEntityFilter());
        var targets = new ArrayList<LivingEntity>();
        for (var entity : nearby) {
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch530 = BloodGate.SpiritBeam_contacts_branch1.observe(target == ability.getPlayer());
            if (liveBranch530.probe == 2) liveBranch530 = liveBranch530.observe(hits.containsKey(target.getUniqueId()));
            if (liveBranch530.accept()) continue;
            targets.add(target);
        }
        if (targets.isEmpty()) return List.of();
        double[] rows = new double[targets.size() * 7];
        int pos = 0;
        for (var target : targets) {
            BoundingBox body = target.getBoundingBox();
            rows[pos++] = body.getMinX(); rows[pos++] = body.getMinY(); rows[pos++] = body.getMinZ();
            rows[pos++] = body.getMaxX(); rows[pos++] = body.getMaxY(); rows[pos++] = body.getMaxZ();
            rows[pos++] = target.getEntityId();
        }
        int[] order = new int[targets.size() * 2];
        int count = BloodRules.summon_contacts(packed, halfWidth, Double.POSITIVE_INFINITY, rows, order);
        var contacts = new ArrayList<Contact>(count);
        for (int i = 0; i < count; i++) {
            int k = order[i];
            contacts.add(new Contact(targets.get(k), (int) rows[7*k+1], rows[7*k]));
        }
        return contacts;
    }

    private boolean connectedToBody(int index, double halfWidth, BoundingBox body, Location center) {
        double[] points = new double[3 * path.size()];
        double[] box = {body.getMinX(), body.getMinY(), body.getMinZ(), body.getMaxX(), body.getMaxY(),
                body.getMaxZ(), center.getX(), center.getY(), center.getZ()};
        if (!BloodRules.summon_connect(packed, index, halfWidth, Double.POSITIVE_INFINITY, box, points)) return false;
        for (int i = index; i < path.size(); i++) {
            Span span = path.get(i);
            if (!Double.isFinite(points[i*3])) continue;
            Location from = span.from.clone();
            from.setX(points[i*3]); from.setY(points[i*3+1]); from.setZ(points[i*3+2]);
            if (connected(from, center)) return true;
        }
        return false;
    }

    private boolean stillAtContact(Player player, LivingEntity target, Location center) {
        var policy = BloodGate.SpiritBeam_stillAtContact;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> opponent(player, target);
                case 2 -> AirMovementRoute.permitted(ability, target.getLocation(), new Vector());
                case 3 -> ready();
                case 4 -> retainsOrigin();
                case 5 -> target.getWorld() == center.getWorld();
                case 6 -> target.getBoundingBox().getCenter().distanceSquared(center.toVector()) <= profile[76];
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean opponent(Player player, LivingEntity target) {
        var policy = BloodGate.SpiritBeam_opponent;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Methods.canHarm(ability, target);
                case 2 -> GeneralMethods.isRegionProtectedFromBuild(ability, player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean visible(Location from, Location to, double width) {
        var policy = BloodGate.SpiritBeam_visible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> from.getWorld().equals(to.getWorld());
                case 2 -> GeneralMethods.isRegionProtectedFromBuild(ability, to);
                case 3 -> AirMovementRoute.clear(ability, from, to.toVector().subtract(from.toVector()), width);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Only the short link off the traced curve must be clear, including local barriers. */
    private boolean connected(Location from, Location to) {
        if (!visible(from, to, profile[75])) return false;
        double distance = from.distance(to);
        double[] route = new double[4 + 3 * 8];
        Location previous = from;
        int remaining = -1;
        while (remaining != 0) {
            int count = BloodRules.umbra_bridge(remaining, distance,
                    previous.getX(), previous.getY(), previous.getZ(), to.getX(), to.getY(), to.getZ(), route);
            remaining = (int) route[3];
            for (int i = 0; i < count; i++) {
                int k = 4 + 3 * i;
                Location next = previous.clone();
                next.setX(route[k]);
                next.setY(route[k + 1]);
                next.setZ(route[k + 2]);
                if (blocked(previous, next, false)) return false;
                previous = next;
                remaining--;
                var gate1622 = BloodGate.SpiritBeam_connected_gate1.observe(next.getX() != route[k]);
                if (gate1622.probe == 2) gate1622 = gate1622.observe(next.getY() != route[k + 1]);
                if (gate1622.probe == 3) gate1622 = gate1622.observe(next.getZ() != route[k + 2]);
                if (gate1622.accept()) break;
            }
        }
        return !blocked(previous, to, false);
    }

    private boolean blocked(Location from, Location point, boolean impact) {
        var gate1623 = BloodGate.SpiritBeam_blocked_gate1.observe(GeneralMethods.crossesClosedCorner(from, point));
        if (gate1623.probe == 2) gate1623 = gate1623.observe(AirShield.blocksAttack(ability, from, point));
        if (gate1623.probe == 3) gate1623 = gate1623.observe(Shelter.blocksAttack(ability, point, impact));
        if (gate1623.accept()) return true;
        for (SurgeWall wall : CoreAbility.getAbilities(SurgeWall.class)) {
            Player defender = wall.getPlayer();
            var gate1624 = BloodGate.SpiritBeam_blocked_gate2.observe(defender == ability.getPlayer());
            if (gate1624.probe == 2) gate1624 = gate1624.observe(defender.getWorld() != point.getWorld());
            if (gate1624.probe == 3) gate1624 = gate1624.observe(defender.isOnline());
            if (gate1624.probe == 4) gate1624 = gate1624.observe(defender.isDead());
            if (gate1624.probe == 5) gate1624 = gate1624.observe(defender.isSneaking());
            if (gate1624.probe == 6) gate1624 = gate1624.observe(wall.isRemoved());
            if (gate1624.probe == 7) gate1624 = gate1624.observe(wall.isProgressing());
            if (gate1624.probe == 8) gate1624 = gate1624.observe(wall.isForming());
            if (gate1624.probe == 9) gate1624 = gate1624.observe(wall.isFrozen());
            if (gate1624.accept()) continue;
            Location center = wall.getLocation();
            if (center == null || center.getWorld() != point.getWorld()) continue;
            Vector offset = point.toVector().subtract(center.toVector());
            var facing = GeneralMethods.getBendingEye(defender).getDirection();
            var decision824 = BloodGate.SpiritBeam_blocked_decision1.observe(BloodRules.summon_wall(offset.getX(), offset.getY(), offset.getZ(), facing.getX(), facing.getY(), facing.getZ(), wall.getRadius()));
            if (decision824.probe == 2) decision824 = decision824.observe(GeneralMethods.isRegionProtectedFromBuild(wall, defender.getLocation()));
            if (decision824.probe == 3) decision824 = decision824.observe(GeneralMethods.isRegionProtectedFromBuild(wall, point));
            if (decision824.accept()) continue;
            if (nearWater(wall, point)) return true;
        }
        return false;
    }

    /** A formed Surge disc only intercepts near its own water. Frozen cells use the ordinary terrain check. */
    private static boolean nearWater(SurgeWall wall, Location point) {
        World world = point.getWorld();
        var cells = SurgeWall.getWallBlocks();
        if (cells.isEmpty()) return false;
        int[] positions = new int[375];
        int size = BloodRules.channel_water(point.getX(), point.getY(), point.getZ(),
                point.getBlockX(), point.getBlockY(), point.getBlockZ(), world.getMinHeight(), world.getMaxHeight(), positions);
        for (int i = 0; i < size; i += 3) {
            int x = positions[i], y = positions[i + 1], z = positions[i + 2];
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            var block = world.getBlockAt(x, y, z);
            var gate1625 = BloodGate.SpiritBeam_nearWater_gate1.observe(cells.get(block) == wall.getPlayer());
            if (gate1625.probe == 2) gate1625 = gate1625.observe(block.getType() == Material.WATER);
            if (gate1625.accept()) return true;
        }
        return false;
    }

    private void render() {
        Location root = DisplayOrigin.body(ability.getPlayer());
        rope.begin(path.size(), i -> i == 0 ? root : path.get(i - 1).to, i -> profile[3]);
        try {
            for (int i = 0; i < path.size() && ready(); i++) {
                Span span = path.get(i);
                var liveBranch531 = BloodGate.SpiritBeam_render_branch1.observe(rope.segment(i == 0 ? root : span.from, span.to, palette.core, palette.body, palette.accent, profile[3]));
                if (liveBranch531.probe == 2) liveBranch531 = liveBranch531.observe(ready());
                if (liveBranch531.probe == 3) liveBranch531 = liveBranch531.observe((i & 1) == (int) profile[77]);
                if (liveBranch531.accept()) {
                    span.to.getWorld().spawnParticle(palette.particle, span.to, 2, .06, .06, .06, 0);
                }
            }
        } finally {
            rope.end();
        }
    }

    public Location getLocation() {
        return end != null ? end.clone() : ability.getPlayer() == null ? null : ability.getPlayer().getLocation();
    }

    public void close() {
        pending.remove(this);
        aim = null;
        bend.clear();
        path = List.of();
        bounds = clashBounds = null;
        hits.clear();
        rope.close();
    }
}
