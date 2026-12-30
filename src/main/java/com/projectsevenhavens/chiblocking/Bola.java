package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A three-throw window. Every rope retains its own model from launch through release. */
public final class Bola extends ChiAbility {
    private static final class Layout {
        static final double[] TRIG = new double[14], SIZE = new double[32];
        static final int[] PART = new int[32];
        static {
            double[] angles = new double[7];
            if (!BloodRules.weighted_layout(Math.PI, angles, PART, SIZE)) throw new IllegalStateException("Bola display layout");
            for (int i = 0; i < angles.length; i++) {
                TRIG[2*i] = Math.cos(angles[i]);
                TRIG[2*i+1] = Math.sin(angles[i]);
            }
        }
    }
    private static int models;
    private final List<Rope> ropes = new ArrayList<>();
    private final Map<UUID, Integer> hits = new HashMap<>();
    private int used;
    private long next;
    private boolean cooling, busy, closing;

    private static Bola activeVolley(Player player) {
        var volleys = getAbilities(player, Bola.class).toArray(Bola[]::new);
        if (volleys.length == 0) return null;
        int[] cooling = new int[volleys.length];
        for (int i = 0; i < volleys.length; i++) cooling[i] = volleys[i].cooling ? 1 : 0;
        int selected = BloodRules.weighted_volley(cooling);
        return selected < 0 ? null : volleys[selected];
    }

    public static void punch(Player player) {
        Bola volley = activeVolley(player);
        if (volley != null) volley.throwRope();
        else new Bola(player);
    }

    public Bola(Player player) {
        super(player);
        if (activeVolley(player) == null) ToolsInputs.openVolley(this, this::throwRope);
    }

    private int volleyPhase() {
        return BloodRules.chi_volley(used, 3, getRunningTicks(), 0, next, Wilds.ticks(this, "window", BloodTuning.Wilds_Bola_Window));
    }

    private void throwRope() {
        var gate438 = BloodGate.Bola_throwRope_gate1.observe(busy);
        if (gate438.probe == 2) gate438 = gate438.observe(closing);
        if (gate438.probe == 3) gate438 = gate438.observe(isRemoved());
        if (gate438.probe == 4) gate438 = gate438.observe(cooling);
        if (gate438.accept()) return;
        long launch = BloodRules.weighted_launch(volleyPhase(), used);
        if (launch == 0) return;
        busy = true;
        try {
            Location eye = GeneralMethods.getBendingEye(player);
            int slot = player.getInventory().getHeldItemSlot();
            for (; launch != 0; launch >>>= 4) {
                switch ((int) (launch & 15)) {
                    case BloodRules.WEIGHTED_OP_PERMIT -> { if (!CastChecks.permitted(this, eye)) return; }
                    case BloodRules.WEIGHTED_OP_START -> start(false);
                    case BloodRules.WEIGHTED_OP_ACTIVE -> { if (!CastChecks.active(this)) return; }
                    case BloodRules.WEIGHTED_OP_BEND -> { if (!bPlayer.canBend(this)) return; }
                    default -> { return; }
                }
            }
            Rope rope = new Rope(eye);
            boolean accepted = false;
            try {
                if (!rope.create()) return;
                long payment = BloodRules.dagger_payment(false, true, used);
                for (; payment != 0; payment >>>= 4) {
                    boolean acceptedGate = switch ((int) (payment & 15)) {
                        case BloodRules.DAGGER_OP_BEND -> bPlayer.canBend(this);
                        case BloodRules.DAGGER_OP_BINDING -> CastChecks.bound(this, slot + 1);
                        case BloodRules.DAGGER_OP_ORIGIN -> player.getInventory().getHeldItemSlot() == slot && player.getWorld() == eye.getWorld()
                            && !(player.getEyeLocation().distanceSquared(eye) > .0001);
                        case BloodRules.DAGGER_OP_STAMINA -> Stamina.spend(this, false);
                        case BloodRules.DAGGER_OP_VISIBLE -> rope.visible();
                        default -> false;
                    };
                    if (!acceptedGate) { return; }
                }
                ropes.add(rope);
                accepted = true;
                long[] clocks = new long[3];
                long commit = BloodRules.weighted_paid(used, getRunningTicks(),
                        Wilds.ticks(this, "shot-delay", BloodTuning.Wilds_Bola_ShotDelay), clocks);
                used = (int) clocks[2];
                next = clocks[1];
                for (; commit != 0; commit >>>= 4) {
                    switch ((int) (commit & 15)) {
                        case BloodRules.WEIGHTED_OP_ANNOUNCE -> ChatUtil.castStarted(this);
                        case BloodRules.WEIGHTED_OP_SHOOT -> eye.getWorld().playSound(eye, Sound.ENTITY_ARROW_SHOOT, 1, .5f);
                        case BloodRules.WEIGHTED_OP_RECOVER -> recover();
                    }
                }
            } finally {
                if (!accepted) rope.close();
            }
        } finally {
            busy = false;
            var effectGate67 = BloodGate.Bola_throwRope_effect1.observe(BloodRules.weighted_settle(BloodRules.WEIGHTED_OP_ABORT, used, cooling, false));
            if (effectGate67.probe == 2) effectGate67 = effectGate67.observe(isStarted());
            if (effectGate67.accept()) remove();
        }
    }

    private void recover() {
        if (!BloodRules.weighted_settle(BloodRules.WEIGHTED_OP_RECOVER, used, cooling, false)) return;
        cooling = true;
        if (BendingPlayer.getBendingPlayer(player) == bPlayer) bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        var gate439 = BloodGate.Bola_progress_gate1.observe(closing);
        if (gate439.probe == 2) gate439 = gate439.observe(busy);
        if (gate439.probe == 3) gate439 = gate439.observe(isRemoved());
        if (gate439.accept()) return;
        busy = true;
        try {
            boolean sustained = CastChecks.maintain(this, false);
            long plan = BloodRules.dagger_progress(sustained, true, sustained ? volleyPhase() : 0);
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DAGGER_OP_REMOVE -> remove();
                    case BloodRules.DAGGER_OP_RECOVER -> recover();
                    case BloodRules.DAGGER_OP_UNWIND -> {
                        for (Rope rope : List.copyOf(ropes).reversed()) {
                            if (isRemoved()) return;
                            if (!rope.tick()) rope.close();
                        }
                        ropes.removeIf(rope -> rope.closed);
                    }
                    case BloodRules.DAGGER_OP_FINISH -> {
                        if (BloodRules.weighted_settle(BloodRules.WEIGHTED_OP_FINISH, used, cooling, ropes.isEmpty())) remove();
                    }
                    default -> { return; }
                }
            }
        } finally {
            busy = false;
        }
    }

    private boolean allowed(LivingEntity victim) {
        long checks = BloodRules.weighted_eligibility(victim instanceof ArmorStand, victim instanceof Player);
        if (checks == 0) return false;
        for (; checks != 0; checks >>>= 4) {
            boolean pass = switch ((int) (checks & 15)) {
                case BloodRules.WEIGHTED_OP_IMMUNITY -> !victim.hasMetadata("BendingMovementImmunity");
                case BloodRules.WEIGHTED_OP_CHI -> ChiPassive.canReceiveChiBlock((Player) victim);
                case BloodRules.WEIGHTED_OP_HOSTILE -> Wilds.hostile(this, victim);
                case BloodRules.WEIGHTED_OP_LIVE -> CastChecks.active(this);
                default -> false;
            };
            if (!pass) return false;
        }
        return true;
    }

    private final class Rope {
        private final DisplayMotion displayMotion = new DisplayMotion();
        private boolean wrapPending;
        private final DisplayMotion.Path band = new DisplayMotion.Path(1);
        private final DisplayMotion.Path flight = new DisplayMotion.Path(2);
        private final BlockDisplay[] parts = new BlockDisplay[8];
        private final Vector direction;
        private final Vector forward;
        private Vector across;
        private final double speed = Wilds.number(Bola.this, "speed", BloodTuning.Wilds_Bola_Speed);
        private final double range = Wilds.number(Bola.this, "range", BloodTuning.Wilds_Bola_Range);
        private Location center;
        private Vector axis, modeledAxis;
        private final double[] model = new double[32], frame = new double[6], belt = new double[42];
        private double traveled, angle;
        private final double[] movement = new double[67], sweep = new double[105];
        private LivingEntity bound;
        private long until;
        private StanceEffects slow;
        private TemporarySpiritEffects npcSlow;
        private int slowLevel;
        private Runnable releaseChi;
        private boolean reserved, closed;

        Rope(Location origin) {
            center = origin;
            direction = origin.getDirection();
            Location flat = origin.clone();
            flat.setPitch(0);
            forward = flat.getDirection();
        }

        boolean create() {
            double[] launchOffsets = new double[27];
            if (!BloodRules.weighted_open(center.getX(), center.getY(), center.getZ(), forward.getX(), forward.getZ(),
                    models, model, launchOffsets)) return false;
            across = new Vector(launchOffsets[24], launchOffsets[25], launchOffsets[26]);
            axis = across.clone();
            modeledAxis = axis;
            models++;
            reserved = true;
            Location root = DisplayOrigin.body(player);
            for (int i = 0; i < parts.length; i++) {
                Location point = point(i);
                if (!clear(point, model[4*i+3])) return false;
                int p = 4*i;
                var material = Layout.PART[p] != 0 ? Material.STRIPPED_DARK_OAK_LOG : Material.IRON_BLOCK;
                // The rope unfurls from the torso. Its full sweep above still checks clearance.
                Location launch = root.clone().add(launchOffsets[3*i], launchOffsets[3*i+1], launchOffsets[3*i+2]);
                var piece = MovingBlock.spawn(Bola.this, launch, material.createBlockData(), .1f);
                if (piece == null) return false;
                parts[i] = piece;
                piece.setBrightness(new Display.Brightness(Layout.PART[p+1], Layout.PART[p+2]));
                piece.addScoreboardTag("psh_bola");
                pose(piece, axis, (float) Layout.SIZE[p], (float) Layout.SIZE[p+1]);
            }
            return true;
        }

        boolean visible() {
            if (closed) return false;
            for (var part : parts) if (part == null || !part.isValid()) return false;
            return true;
        }

        private Location point(int index) {
            if (modeledAxis != axis) {
                BloodRules.fists_bola_model(axis.getX(), axis.getY(), axis.getZ(), model);
                modeledAxis = axis;
            }
            int p = index * 4;
            return center.clone().add(model[p], model[p+1], model[p+2]);
        }

        private boolean clear(Location at, double width) {
            var policy = BloodGate.Bola_clear;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> closed;
                    case 2 -> CastChecks.permitted(Bola.this, at);
                    case 3 -> GeneralMethods.projectileClear(at.getWorld(), at.toVector(), width);
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        private void pose(BlockDisplay part, Vector along, float width, float length) {
            Quaternionf turn = new Quaternionf().rotationTo(0, 0, 1,
                    (float) along.getX(), (float) along.getY(), (float) along.getZ());
            MovingBlock.pose(part, width, width, length, turn);
        }

        boolean tick() {
            boolean intact = visible();
            int steps = BloodRules.weighted_tick(intact, bound != null, intact && bound != null ? getRunningTicks() : 0, until,
                    speed, range, traveled, angle, direction.getX(), direction.getY(), direction.getZ(),
                    center.getX(), center.getY(), center.getZ(), movement);
            if (steps == 0) return false;
            if (steps < 0) return follow();
            var search = new BoundingBox(movement[61], movement[62], movement[63], movement[64], movement[65], movement[66]);
            var bodies = center.getWorld().getNearbyEntities(search,
                    entity -> entity != player && entity instanceof LivingEntity && !(entity instanceof ArmorStand)
                            && entity.isValid() && !entity.isDead());
            List<org.bukkit.entity.Entity> ordered = List.copyOf(bodies);
            double[] entries = new double[ordered.size() * (sweep.length / 7)];
            double[] bounds = ordered.isEmpty() ? null : new double[Math.multiplyExact(6, entries.length)];
            Vector stride = new Vector(movement[0], movement[1], movement[2]);
            for (int step = 0; step < steps; step++) {
                angle = movement[9+step];
                if (!BloodRules.fists_bola_step(center.getX(), center.getY(), center.getZ(),
                        axis.getX(), axis.getY(), axis.getZ(), across.getX(), across.getZ(),
                        Math.cos(angle), Math.sin(angle), movement, frame, sweep)) return false;
                Location next = new Location(center.getWorld(), frame[0], frame[1], frame[2], center.getYaw(), center.getPitch());
                Vector nextAxis = new Vector(frame[3], frame[4], frame[5]);
                int cursor = 0;
                for (int i = 0; i < sweep.length; i += 7) {
                    double half = sweep[i+6];
                    Location from = new Location(center.getWorld(), sweep[i], sweep[i+1], sweep[i+2], center.getYaw(), center.getPitch());
                    Location to = new Location(next.getWorld(), sweep[i+3], sweep[i+4], sweep[i+5], next.getYaw(), next.getPitch());
                    var gate440 = BloodGate.Bola_tick_gate1.observe(clear(to, half));
                    if (gate440.probe == 2) gate440 = gate440.observe(GeneralMethods.crossesClosedCorner(from, to));
                    if (gate440.probe == 3) gate440 = gate440.observe(reactAt(to, ElementalPart.METAL_SHOT, stride));
                    if (gate440.probe == 4) gate440 = gate440.observe(closed);
                    if (gate440.accept()) return false;
                    if (ordered.isEmpty()) continue;
                    // Hooks may move a victim or change an endpoint before the next strand.
                    sweep[i] = from.getX();
                    sweep[i+1] = from.getY();
                    sweep[i+2] = from.getZ();
                    sweep[i+3] = to.getX();
                    sweep[i+4] = to.getY();
                    sweep[i+5] = to.getZ();
                    if (from.getWorld() != to.getWorld()) sweep[i+6] = -1;
                    for (var body : ordered) {
                        var box = body.getBoundingBox();
                        bounds[cursor++] = box.getMinX();
                        bounds[cursor++] = box.getMinY();
                        bounds[cursor++] = box.getMinZ();
                        bounds[cursor++] = box.getMaxX();
                        bounds[cursor++] = box.getMaxY();
                        bounds[cursor++] = box.getMaxZ();
                    }
                }
                center = next;
                axis = nextAxis;
                if (!ordered.isEmpty()) {
                    int first = BloodRules.weighted_contacts(sweep, bounds, ordered.size(), Double.POSITIVE_INFINITY, entries);
                    if (first >= 0) return catchTarget((LivingEntity) ordered.get(first));
                }
            }
            traveled = movement[8];
            boolean draw = displayMotion.due();
            if (draw) {
                // Both weights define the whole rotating line, including the six links.
                flight.put(0, point(6));
                flight.put(1, point(7));
                draw = flight.draw(2);
            }
            for (int i = 0; i < parts.length; i++) {
                if (draw) flight.interpolate(parts[i]);
                var gate441 = BloodGate.Bola_tick_gate2.observe(MovingBlock.move(Bola.this, parts[i], point(i), draw));
                if (gate441.probe == 2) gate441 = gate441.observe(closed);
                if (gate441.accept()) return false;
                if (draw) pose(parts[i], axis, (float) Layout.SIZE[4*i], (float) Layout.SIZE[4*i+1]);
            }
            return true;
        }

        private boolean catchTarget(LivingEntity victim) {
            var gate442 = BloodGate.Bola_catchTarget_gate1.observe(allowed(victim));
            if (gate442.probe == 2) gate442 = gate442.observe(closed);
            if (gate442.accept()) return false;
            int previous = hits.getOrDefault(victim.getUniqueId(), 0);
            boolean playerHit = victim instanceof Player;
            var decision309 = BloodGate.Bola_catchTarget_decision1.observe(playerHit);
            if (decision309.probe == 2) decision309 = decision309.observe(victim.hasMetadata("NPC"));
            if (decision309.probe == 3) decision309 = decision309.observe(victim.getType().name().equals("MANNEQUIN"));
            boolean surrogate = decision309.accept();
            int[] settings = new int[3];
            long actions = BloodRules.dagger_capture(previous, playerHit, surrogate, settings);
            int stage = settings[0];
            String prefix = switch (settings[1]) { case 0 -> "first-"; case 1 -> "second-"; default -> "third-"; };
            if (actions == BloodRules.DAGGER_OP_DAMAGE) {
                double damage = Wilds.number(Bola.this, settings[1] == 0 ? "damage" : prefix + "damage", 12);
                if (DamageHandler.damageEntityConfirmed(victim, damage, Bola.this)) hits.put(victim.getUniqueId(), stage);
                return false;
            }
            int durationSetting = Wilds.ticks(Bola.this, prefix + "duration", Wilds.ticks(Bola.this, "duration", BloodTuning.Wilds_Bola_Duration));
            int levelSetting = Wilds.ticks(Bola.this, prefix + "slowness", settings[2]);
            bound = victim;
            center = victim.getLocation();
            int[] plan = new int[3];
            until = BloodRules.fists_bola_hold(getRunningTicks(), stage, victim instanceof Player, durationSetting, levelSetting, plan);
            int duration = plan[0], level = plan[1];
            for (; actions != 0; actions >>>= 4) {
                switch ((int) (actions & 15)) {
                    case BloodRules.DAGGER_OP_WRAP -> {
                        for (var part : parts) DisplayMotion.smooth(part);
                        if (!wrap()) return false;
                    }
                    case BloodRules.DAGGER_OP_SLOW -> {
                        Player target = (Player) victim;
                        slow = new StanceEffects(duration);
                        slow.maintain(target, PotionEffectType.SLOWNESS, level);
                        PotionEffect applied = target.getPotionEffect(PotionEffectType.SLOWNESS);
                        var liveBranch113 = BloodGate.Bola_catchTarget_branch1.observe(applied == null);
                        if (liveBranch113.probe == 2) liveBranch113 = liveBranch113.observe(applied.getAmplifier() < level);
                        if (liveBranch113.accept()) return false;
                    }
                    case BloodRules.DAGGER_OP_NPC -> {
                        npcSlow = new TemporarySpiritEffects();
                        slowLevel = level;
                        if (!maintainNpcSlow() || !victim.hasPotionEffect(PotionEffectType.SLOWNESS)) return false;
                    }
                    case BloodRules.DAGGER_OP_CHECK -> { var liveBranch114 = BloodGate.Bola_catchTarget_branch2.observe(closed);
                    if (liveBranch114.probe == 2) liveBranch114 = liveBranch114.observe(allowed(victim));
                    if (liveBranch114.accept()) return false; }
                    case BloodRules.DAGGER_OP_DISMOUNT -> {
                        var effectGate68 = BloodGate.Bola_catchTarget_effect1.observe(Wilds.flag(Bola.this, "dismount", BloodTuning.Wilds_Bola_Dismount));
                        if (effectGate68.probe == 2) effectGate68 = effectGate68.observe(victim.isInsideVehicle());
                        if (effectGate68.accept()) victim.leaveVehicle();
                    }
                    case BloodRules.DAGGER_OP_RECORD -> hits.put(victim.getUniqueId(), stage);
                    case BloodRules.DAGGER_OP_BLOCK -> {
                        long millis = BloodRules.dagger_block_time(Wilds.ticks(Bola.this, "chi-duration", BloodTuning.Wilds_Bola_ChiDuration));
                        if (millis > 0) {
                            Runnable release = ChiPassive.blockChiFor((Player) victim, millis);
                            var gate443 = BloodGate.Bola_catchTarget_gate2.observe(closed);
                            if (gate443.probe == 2) gate443 = gate443.observe(allowed(victim));
                            if (gate443.accept()) {
                                release.run();
                                return false;
                            }
                            releaseChi = release;
                        }
                    }
                    case BloodRules.DAGGER_OP_SOUND -> center.getWorld().playSound(center, Sound.ENTITY_PLAYER_ATTACK_CRIT, 2, .5f);
                    default -> { return false; }
                }
            }
            return true;
        }

        private boolean maintainNpcSlow() {
            npcSlow.maintain(bound, PotionEffectType.SLOWNESS, slowLevel);
            // A potion listener can release the rope before the effect is recorded, or teleport the target.
            if (closed) {
                npcSlow.release(bound);
                return false;
            }
            return bound.getWorld() == center.getWorld() && player.getWorld() == center.getWorld();
        }

        private boolean follow() {
            var gate444 = BloodGate.Bola_follow_gate1.observe(allowed(bound));
            if (gate444.probe == 2) gate444 = gate444.observe(bound.getWorld() != center.getWorld());
            if (gate444.accept() || player.getWorld() != center.getWorld()) return false;
            double distance = bound.getLocation().distanceSquared(center);
            long plan = BloodRules.weighted_follow(distance, npcSlow != null);
            if (plan == 0) return false;
            while (plan != 0) {
                int action = (int) (plan & 15);
                plan >>>= 4;
                switch (action) {
                    case BloodRules.WEIGHTED_OP_OWNER -> {
                        if (BloodRules.dagger_follow(distance, bound.getLocation().distanceSquared(player.getLocation()),
                                npcSlow != null) == 0) return false;
                    }
                    case BloodRules.WEIGHTED_OP_SLOW -> { if (!maintainNpcSlow()) return false; }
                    case BloodRules.WEIGHTED_OP_REFRESH -> {
                        plan = BloodRules.weighted_wrap(bound.getLocation().distanceSquared(center), wrapPending);
                        if (plan == 0) return true;
                    }
                    case BloodRules.WEIGHTED_OP_CENTER -> {
                        center = bound.getLocation();
                        wrapPending = true;
                    }
                    case BloodRules.WEIGHTED_OP_DRAW -> { if (!displayMotion.due()) return true; }
                    default -> { return false; }
                }
            }
            band.put(0, center);
            if (!band.draw(1)) return true;
            for (var part : parts) band.interpolate(part);
            wrapPending = false;
            return wrap();
        }

        private boolean wrap() {
            if (!BloodRules.fists_bola_wrap(center.getX(), center.getY(), center.getZ(), Layout.TRIG, belt)) return false;
            for (int i = 0; i < parts.length; i++) {
                int row = 4*i;
                int p = Layout.PART[row+3];
                Location point = new Location(center.getWorld(), belt[p], belt[p+1], belt[p+2], center.getYaw(), center.getPitch());
                var gate445 = BloodGate.Bola_wrap_gate1.observe(MovingBlock.move(Bola.this, parts[i], point));
                if (gate445.probe == 2) gate445 = gate445.observe(closed);
                if (gate445.accept()) return false;
                float width = (float) Layout.SIZE[row+2], length = (float) Layout.SIZE[row+3];
                if (Layout.PART[row] != 0) pose(parts[i], new Vector(belt[p+3], belt[p+4], belt[p+5]), width, length);
                else MovingBlock.pose(parts[i], width, width, length, new Quaternionf());
            }
            return true;
        }

        void close() {
            long plan = BloodRules.weighted_release(closed, reserved);
            if (plan == 0) return;
            closed = true;
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.WEIGHTED_OP_QUOTA -> models--;
                    case BloodRules.WEIGHTED_OP_PARTS -> { for (BlockDisplay part : parts) if (part != null) part.remove(); }
                    case BloodRules.WEIGHTED_OP_UNBLOCK -> { if (releaseChi != null) releaseChi.run(); }
                    case BloodRules.WEIGHTED_OP_CLEAR -> { if (slow != null && bound instanceof Player target) slow.clear(target); }
                    case BloodRules.WEIGHTED_OP_RELEASE -> { if (npcSlow != null) npcSlow.release(bound); }
                }
            }
        }
    }

    @Override public void remove() {
        var gate446 = BloodGate.Bola_remove_gate1.observe(closing);
        if (gate446.probe == 2) gate446 = gate446.observe(isRemoved());
        if (gate446.accept()) return;
        closing = true;
        try {
            for (Rope rope : ropes.reversed()) rope.close();
            ropes.clear();
            recover();
        } finally {
            super.remove();
        }
    }

    private int selection(boolean collision) {
        if (ropes == null || ropes.isEmpty()) return 0;
        int states = 0;
        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            states |= ((rope.closed ? 1 : 0) | (rope.bound != null ? 2 : 0)) << (2*i);
        }
        return BloodRules.weighted_selection(states, ropes.size(), collision);
    }

    @Override public boolean isCollidable() {
        return selection(true) != 0;
    }

    @Override public List<Location> getLocations() {
        if (ropes == null) return List.of();
        List<Location> points = new ArrayList<>();
        for (int mask = selection(true); mask != 0; mask &= mask - 1) {
            Rope rope = ropes.get(Integer.numberOfTrailingZeros(mask));
            for (int i = 0; i < rope.parts.length; i++) points.add(rope.point(i));
        }
        return points;
    }

    @Override public void handleCollision(Collision collision) {
        var gate447 = BloodGate.Bola_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate447.probe == 2) gate447 = gate447.observe(collision.getLocationFirst() == null);
        if (gate447.accept()) return;
        for (int mask = selection(true); mask != 0; mask &= mask - 1) {
            Rope rope = ropes.get(Integer.numberOfTrailingZeros(mask));
            for (int i = 0; i < rope.parts.length; i++) if (rope.point(i).equals(collision.getLocationFirst())) {
                rope.close();
                return;
            }
        }
    }

    @Override public Location getLocation() {
        int mask = selection(false);
        if (mask != 0) return ropes.get(Integer.numberOfTrailingZeros(mask)).center.clone();
        return player == null ? null : player.getLocation();
    }

    @Override public ElementalPart elementAt(Location point) { return isCollidable() ? ElementalPart.METAL_SHOT : ElementalPart.NONE; }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.Bola.getCollisionRadius; }
    @Override public String getName() { return "Bola"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Bola.getCooldown); }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Bola.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Bola.isSneakAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Bola.consumesSustainedStamina; }
}
