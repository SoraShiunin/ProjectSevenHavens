package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.SurgeWall;

/** The beams leave a guard at their meeting point. Light aims and returns one caught shot. */
public final class Eclipse extends CooperativeMove implements ContactFields.Receiver {
    private enum Stage { GUARD, PASS, READY, BEAM, SPENT }

    // Use the shared directional guard and its collision veto without impersonating a water source.
    private static final ElementalPart GUARD = ElementalPart.of(ElementalPart.Matter.NONE,
            ElementalPart.State.FIELD, ElementalPart.Effect.GUARD);
    private static final ElementalPart RETURN = ElementalPart.of(ElementalPart.Matter.NONE, ElementalPart.State.LAUNCHED);
    private static final SpiritPalette DARK = SpiritPalette.DARK, LIGHT = SpiritPalette.LIGHT;
    private static final double GUARD_RADIUS = BloodTuning.Constant_Eclipse_GUARD_RADIUS, BEAM_RADIUS = BloodTuning.Constant_Eclipse_BEAM_RADIUS;
    private static final Stage[] STAGES = Stage.values();
    private static final int TRAIL = BloodTuning.Constant_Eclipse_TRAIL, RANGE = BloodTuning.Constant_Eclipse_RANGE;
    private final SpiritShards shadow = new SpiritShards(8, DARK);
    private final SpiritShards light = new SpiritShards(6, LIGHT);
    private final List<Location> path = new ArrayList<>(TRAIL + 1);
    private BeamRope beam;
    private Stage stage;
    private final long[] phaseClock = new long[1];
    private Location head;
    private Vector direction;
    private int distance;

    private enum Event { POLL, COMMIT, PUNCH, DISPLAY, CONSUME, GUARDING, INTERCEPT, FIRE }
    private final double[] widths = new double[8];

    private int phase(Event event, boolean partnerInput) {
        // Registry prototypes skip field initialization but can still receive contact queries.
        return BloodRules.solar_eclipse(event.ordinal(), stage == null ? -1 : stage.ordinal(),
                getCurrentTick(), RANGE, partnerInput, phaseClock == null ? new long[1] : phaseClock);
    }

    private void nextPhase() {
        stage = STAGES[phase(Event.COMMIT, false)];
    }

    public Eclipse(Player player) { super(player); }

    private static Location chest(Player who) {
        return who.getLocation().add(0, BloodRules.solar_chest(who.getHeight()), 0);
    }

    private static void hint(Player who, String message) {
        ChatUtil.sendActionBar(UiColors.TITLE + "Eclipse" + UiColors.DOT + UiColors.TEXT + message, who);
    }

    @Override protected boolean prepare() {
        boolean enabled = Reaction.WATER_INTERCEPTION.enabled();
        if (!BloodRules.solar_optics(enabled, enabled && player.getWorld().getPVP(), widths)) {
            hint(player, "Enemy projectile interception is disabled here.");
            return false;
        }
        head = contact();
        return clear(arrival(), head, widths[0]);
    }

    @Override protected boolean activate() {
        var policy = BloodGate.Eclipse_activate;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> Reaction.WATER_INTERCEPTION.enabled();
                case 2 -> player.getWorld().getPVP();
                case 3 -> clear(head, chest(partner()), widths[1]);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private int eclipsePlan() {
        return BloodRules.teamstorm_eclipse(stage == null ? -1 : stage.ordinal(), getCurrentTick(), RANGE, phaseClock);
    }

    @Override protected void advance(int tick) {
        int plan = eclipsePlan();
        while (plan != 0) {
            int operation = plan & 15;
            plan >>>= 4;
            switch (operation) {
                case BloodRules.TEAMSTORM_OP_BEGIN -> {
                    nextPhase();
                    hint(player, "Face the incoming shot to catch it.");
                }
                case BloodRules.TEAMSTORM_OP_PARTNER -> {
                    if (!solo()) hint(partner(), "Wait for the catch, then aim and punch.");
                }
                case BloodRules.TEAMSTORM_OP_POLL -> plan = eclipsePlan();
                case BloodRules.TEAMSTORM_OP_EXPIRED -> hint(player, "The guard expired.");
                case BloodRules.TEAMSTORM_OP_LOST -> hint(partner(), "The charge faded before it reached you.");
                case BloodRules.TEAMSTORM_OP_FADED -> hint(partner(), "The charge faded.");
                case BloodRules.TEAMSTORM_OP_REMOVE -> remove();
                case BloodRules.TEAMSTORM_OP_INTERCEPTION -> {
                    var gate2232 = BloodGate.Eclipse_advance_gate1.observe(Reaction.WATER_INTERCEPTION.enabled());
                    if (gate2232.probe == 2) gate2232 = gate2232.observe(clear(head, head, widths[0]));
                    if (gate2232.accept()) { remove(); return; }
                }
                case BloodRules.TEAMSTORM_OP_GUARD -> guard(head, GUARD_RADIUS, tick);
                case BloodRules.TEAMSTORM_OP_PUBLISH -> {
                    var effectGate429 = BloodGate.Eclipse_advance_effect1.observe(isRemoved());
                    if (effectGate429.probe == 2) effectGate429 = effectGate429.observe(phase(Event.GUARDING, false) != 0);
                    if (effectGate429.accept()) ContactFields.publish(this, List.of(head), GUARD_RADIUS);
                }
                case BloodRules.TEAMSTORM_OP_PASS -> pass(tick);
                case BloodRules.TEAMSTORM_OP_FOLLOW -> {
                    head = chest(partner());
                    if (!clear(head, head, widths[1])) { remove(); return; }
                }
                case BloodRules.TEAMSTORM_OP_CHARGE -> charge(widths[3 + Stage.READY.ordinal()], tick);
                case BloodRules.TEAMSTORM_OP_PROMPT -> {
                    if (phase(Event.DISPLAY, false) != 0) hint(partner(), "Aim and punch now!");
                }
                case BloodRules.TEAMSTORM_OP_FLY -> fly();
            }
        }
    }

    @Override public ElementalPart material(CoreAbility cast, Location point) {
        return phase(Event.GUARDING, false) != 0 ? GUARD : ElementalPart.NONE;
    }

    @Override public boolean accepts(Reaction rule, CoreAbility source, Location contact) {
        // A returned beam can strike ordinary guards but can never charge another Eclipse.
        var liveBranch646 = BloodGate.Eclipse_accepts_branch1.observe(rule != Reaction.WATER_INTERCEPTION);
        if (liveBranch646.probe == 2) liveBranch646 = liveBranch646.observe(phase(Event.INTERCEPT, source instanceof Eclipse) == 0);
        if (liveBranch646.probe == 3) liveBranch646 = liveBranch646.observe(contact.getWorld() != player.getWorld());
        if (liveBranch646.accept()) return false;
        Location center = head;
        double x = contact.getX(), y = contact.getY(), z = contact.getZ();
        double cx = center.getX(), cy = center.getY(), cz = center.getZ();
        Vector facing = GeneralMethods.getBendingEye(player).getDirection();
        // The attacking cast may be progressing between our ticks. Recheck both players
        // here, including when a collision listener changed a slot or revoked permission.
        return BloodRules.solar_guard(x, y, z, cx, cy, cz,
                facing.getX(), facing.getY(), facing.getZ(), GUARD_RADIUS)
                && maintained() && enemy(source.getPlayer()) && clear(contact, center, widths[2]);
    }

    @Override public boolean receive(Reaction rule, CoreAbility source, Location contact) {
        var gate2233 = BloodGate.Eclipse_receive_gate1.observe(accepts(rule, source, contact));
        if (gate2233.probe == 2) gate2233 = gate2233.observe(phase(Event.GUARDING, false) == 0);
        if (gate2233.probe == 3) gate2233 = gate2233.observe(isRemoved());
        if (gate2233.accept()) return false;
        // Retire the receiver before any effects can trigger another contact. The incoming
        // ability owns removal of the intercepted component, including multi-shot casts.
        nextPhase();
        ContactFields.forget(this);
        head = contact.clone();
        shadow.close();
        spark(head, DARK, 12);
        head.getWorld().playSound(head, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, .8f, .55f);
        hint(player, "Shot caught!");
        return true;
    }

    private void pass(int tick) {
        Location end = chest(partner());
        if (head.getWorld() != end.getWorld()) { remove(); return; }
        double[] pass = new double[4];
        Location next = BloodRules.united_pass(head.getX(), head.getY(), head.getZ(), end.getX(), end.getY(),
                end.getZ(), pass) ? end.clone() : head.clone();
        next.setX(pass[0]);
        next.setY(pass[1]);
        next.setZ(pass[2]);
        if (!clear(head, next, widths[1])) {
            if (!isRemoved()) hint(partner(), "The charge was blocked.");
            remove();
            return;
        }
        head = next;
        spark(head, LIGHT, 3);
        if (pass[3] != 0) {
            nextPhase();
            head.getWorld().playSound(head, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .8f, 1.5f);
            hint(partner(), "Aim and punch to return the shot within 3 seconds.");
        }
        charge(widths[3 + stage.ordinal()], tick);
    }

    @Override protected boolean acceptsPunch(Player actor) {
        return phase(Event.PUNCH, actor == partner()) != 0;
    }

    @Override protected void trigger(Player actor) {
        Location eye = GeneralMethods.getBendingEye(actor);
        Vector aim = eye.getDirection();
        double[] launch = {aim.getX(), aim.getY(), aim.getZ()};
        if (!BloodRules.united_aim(launch)) return;
        var gate2234 = BloodGate.Eclipse_trigger_gate1.observe(clear(chest(actor), eye, widths[0]));
        if (gate2234.probe == 2) gate2234 = gate2234.observe(GeneralMethods.projectileClear(eye, BEAM_RADIUS));
        if (gate2234.accept()) {
            if (!isRemoved()) hint(actor, "Move clear and punch to fire.");
            return;
        }
        var gate2235 = BloodGate.Eclipse_trigger_gate2.observe(isRemoved());
        if (gate2235.probe == 2) gate2235 = gate2235.observe(phase(Event.FIRE, false) == 0);
        if (gate2235.accept()) return;
        nextPhase();
        direction = new Vector(launch[0], launch[1], launch[2]);
        head = eye;
        path.add(head);
        beam = new BeamRope(this, TRAIL, LIGHT.brightness);
        light.close();
        head.getWorld().playSound(head, Sound.ENTITY_EVOKER_CAST_SPELL, .65f, 1.8f);
    }

    private boolean clear(Location from, Location to, double width) {
        var policy = BloodGate.Eclipse_clear;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> from.getWorld() == to.getWorld();
                case 2 -> partner().getWorld() == from.getWorld();
                case 3 -> CastChecks.permitted(this, from);
                case 4 -> CastChecks.permitted(this, to);
                case 5 -> AirMovementRoute.clear(this, partner(), from, to.toVector().subtract(from.toVector()), width);
                case 6 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean blocked(Location next) {
        var gate2236 = BloodGate.Eclipse_blocked_gate1.observe(clear(head, next, BEAM_RADIUS));
        if (gate2236.probe == 2) gate2236 = gate2236.observe(GeneralMethods.crossesClosedCorner(head, next));
        if (gate2236.probe == 3) gate2236 = gate2236.observe(AirShield.blocksAttack(this, head, next));
        if (gate2236.probe == 4) gate2236 = gate2236.observe(SurgeWall.getWallBlocks().containsKey(next.getBlock()));
        if (gate2236.accept()) return true;
        for (Shelter shelter : getAbilities(Shelter.class)) {
            var gate2237 = BloodGate.Eclipse_blocked_gate2.observe(shelter.getPlayer() != player);
            if (gate2237.probe == 2) gate2237 = gate2237.observe(shelter.getPlayer() != partner());
            if (gate2237.probe == 3) gate2237 = gate2237.observe(shelter.protects(next));
            if (gate2237.accept()) return true;
        }
        var decision1052 = BloodGate.Eclipse_blocked_decision1.observe(ContactFields.intercept(this, next, RETURN, direction));
        if (decision1052.probe == 2) decision1052 = decision1052.observe(isRemoved());
        return decision1052.accept();
    }

    private void fly() {
        // Only the moving front hits. The trailing braid occupies the last four traveled blocks.
        double[] samples = new double[22];
        int[] braid = new int[4];
        int steps = BloodRules.dance_beam(distance, RANGE, TRAIL, path.size(),
                head.getX(), head.getY(), head.getZ(), direction.getX(), direction.getY(), direction.getZ(),
                samples, braid);
        for (int step = 0; step < steps * 4; step += 4) {
            Location next = head.clone();
            next.setX(samples[step]);
            next.setY(samples[step + 1]);
            next.setZ(samples[step + 2]);
            if (blocked(next)) { remove(); return; }
            for (var body : ProjectileContact.between(this, head, next, BEAM_RADIUS)) {
                if (!(body instanceof LivingEntity target)) continue;
                var liveBranch647 = BloodGate.Eclipse_fly_branch1.observe(target instanceof ArmorStand);
                if (liveBranch647.probe == 2) liveBranch647 = liveBranch647.observe(enemy(target));
                if (liveBranch647.accept()) continue;
                Location center = target.getBoundingBox().getCenter().toLocation(target.getWorld());
                var gate2238 = BloodGate.Eclipse_fly_gate1.observe(clear(next, center, widths[2]));
                if (gate2238.probe == 2) gate2238 = gate2238.observe(AirShield.blocksAttack(this, next, center));
                if (gate2238.probe == 3) gate2238 = gate2238.observe(isRemoved());
                if (gate2238.accept()) continue;
                stage = STAGES[phase(Event.CONSUME, false)];
                head = next;
                spark(head, LIGHT, 12);
                DamageHandler.damageEntity(target, partner(), samples[20], this);
                remove();
                return;
            }
            head = next;
        }
        spark(head, LIGHT, 3);
        if (braid[0] != 0) path.removeFirst();
        path.add(head);
        int spans = braid[1];
        beam.begin(spans, path::get, i -> BEAM_RADIUS);
        try {
            for (int i = 0; i < spans && !isRemoved(); i++) {
                var liveBranch648 = BloodGate.Eclipse_fly_branch2.observe(beam.segment(path.get(i), path.get(i + 1), LIGHT.core, LIGHT.accent, DARK.core, BEAM_RADIUS));
                if (liveBranch648.probe == 2) liveBranch648 = liveBranch648.observe(CastChecks.permitted(this, path.get(i)));
                if (liveBranch648.accept()) spark(path.get(i), DARK, 2);
            }
        } finally {
            beam.end();
        }
        distance = braid[2];
        if (braid[3] != 0) remove();
    }

    // The rim sits at the boundary of the forward spherical cap accepted above.
    private void guard(Location center, double radius, int tick) {
        Location eye = GeneralMethods.getBendingEye(player);
        double yaw = Math.toRadians(eye.getYaw());
        Vector forward = eye.getDirection();
        double[] rim = new double[8 * 4];
        int angles = BloodRules.solar_angles(0, tick, Math.TAU, rim);
        for (int i = 0; i < angles; i++) {
            double angle = rim[4*i + 3];
            rim[4*i] = Math.cos(angle);
            rim[4*i + 1] = Math.sin(angle);
        }
        int count = BloodRules.united_guard(center.getX(), center.getY(), center.getZ(),
                forward.getX(), forward.getY(), forward.getZ(), Math.cos(yaw), Math.sin(yaw), radius, rim);
        for (int i = 0; i < count && !isRemoved(); i++) {
            double angle = rim[4*i + 3];
            Location at = center.clone();
            at.setX(rim[4*i]);
            at.setY(rim[4*i + 1]);
            at.setZ(rim[4*i + 2]);
            var effectGate430 = BloodGate.Eclipse_guard_effect1.observe(clear(at, center, widths[2]));
            if (effectGate430.probe == 2) effectGate430 = effectGate430.observe(GeneralMethods.projectileClear(at, widths[1]));
            if (effectGate430.accept()) shadow.hide(i);
            else shadow.place(i, at, DARK.segment(i), .12f, .48f, .13f, -yaw, angle);
        }
    }

    private void charge(double radius, int tick) {
        double[] orbit = new double[6 * 4];
        int angles = BloodRules.solar_angles(1, tick, Math.TAU, orbit);
        for (int i = 0; i < angles; i++) {
            double angle = orbit[i*4 + 3];
            orbit[i*4] = Math.cos(angle);
            orbit[i*4 + 1] = Math.sin(orbit[i*4 + 1]);
            orbit[i*4 + 2] = Math.sin(angle);
        }
        int count = BloodRules.dance_charge(radius, orbit);
        for (int i = 0; i < count && !isRemoved(); i++) {
            Location at = head.clone().add(orbit[i*4], orbit[i*4 + 1], orbit[i*4 + 2]);
            var effectGate431 = BloodGate.Eclipse_charge_effect1.observe(CastChecks.permitted(this, at));
            if (effectGate431.probe == 2) effectGate431 = effectGate431.observe(GeneralMethods.projectileClear(at, widths[1]));
            if (effectGate431.accept()) light.hide(i);
            else light.place(i, at, LIGHT.segment(i), .12f, .22f, .13f, orbit[i*4 + 3], .36);
        }
    }

    private static void spark(Location at, SpiritPalette palette, int count) {
        at.getWorld().spawnParticle(palette.particle, at, count, .09, .09, .09, 0);
    }

    @Override public Location getLocation() {
        return head == null ? super.getLocation() : head.clone();
    }

    @Override protected void cleanup() {
        ContactFields.forget(this);
        shadow.close();
        light.close();
        if (beam != null) beam.close();
    }
}
