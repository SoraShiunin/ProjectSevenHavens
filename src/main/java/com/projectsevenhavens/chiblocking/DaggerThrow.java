package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.DaggersAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.wilds.Wilds;

/** A paid volley of native arrow bodies. Each launch keeps its own mode and ammunition effects. */
public final class DaggerThrow extends DaggersAbility {
    private static final class Layout {
        static final int[] MODES = new int[15];
        static final double[] CLOUD_ANGLES = new double[64];
        static final double[] FIELD_ANGLES = new double[40];
        static final double CLEARANCE, TOLERANCE, SIGHT, SWEEP, CENTER, LIFT, HOLD_RANGE_SQUARED;

        static {
            double[] geometry = new double[7];
            if (!BloodRules.daggers_layout(Math.PI, MODES, CLOUD_ANGLES, FIELD_ANGLES, geometry))
                throw new IllegalStateException("Invalid dagger layout");
            pairs(CLOUD_ANGLES);
            pairs(FIELD_ANGLES);
            CLEARANCE = geometry[0];
            TOLERANCE = geometry[1];
            SIGHT = geometry[2];
            SWEEP = geometry[3];
            CENTER = geometry[4];
            LIFT = geometry[5];
            HOLD_RANGE_SQUARED = geometry[6];
        }

        private static void pairs(double[] table) {
            for (int i = 0; i < table.length; i += 2) {
                double angle = table[i];
                table[i] = Math.cos(angle);
                table[i+1] = Math.sin(angle);
            }
        }
    }

    private static final String HEAD = "psh_dagger";
    private static final double HALF_WIDTH = BloodTuning.Constant_DaggerThrow_HALF_WIDTH;
    private static final Map<UUID, Kind> TYPES = new HashMap<>();
    private static final Map<UUID, Shot> FLIGHT = new HashMap<>();

    private enum Kind {
        NORMAL("Normal", Particle.CRIT), POISON("Poisonous", Particle.WITCH), EXPLOSIVE("Explosive", Particle.SMALL_FLAME),
        FIELD("ForceField", Particle.ENCHANTED_HIT), ELECTRO("Electro", Particle.ELECTRIC_SPARK);

        final String label;
        final Particle trail;

        Kind(String label, Particle trail) {
            this.label = label;
            this.trail = trail;
        }

        Kind successor() { return values()[Layout.MODES[ordinal()*3]]; }
        boolean timed() { return Layout.MODES[ordinal()*3+1] != 0; }
        boolean lethalBlast() { return Layout.MODES[ordinal()*3+2] != 0; }

        void trace(Location at) {
            if (BlockSource.loaded(at)) at.getWorld().spawnParticle(trail, at, 1, 0, 0, 0, 0);
        }
    }

    private record Hold(LivingEntity victim, FootRestraint lease, long expires) { }
    private final Map<UUID, Integer> hits = new HashMap<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<Cloud> clouds = new ArrayList<>();
    private final List<Hold> holds = new ArrayList<>();
    private int used;
    private long last, next;
    private boolean busy, cooling, closing;

    private static Kind selected(Player player) {
        return TYPES.getOrDefault(player.getUniqueId(), Kind.NORMAL);
    }

    static void cycle(Player player) {
        var profile = BendingPlayer.getBendingPlayer(player);
        var ability = getAbility(DaggerThrow.class);
        var gate458 = BloodGate.DaggerThrow_cycle_gate1.observe(profile == null);
        if (gate458.probe == 2) gate458 = gate458.observe(ability == null);
        if (gate458.probe == 3) gate458 = gate458.observe(profile.canBendIgnoreCooldowns(ability));
        if (gate458.accept()) return;
        Kind type = selected(player).successor();
        TYPES.put(player.getUniqueId(), type);
        ChatUtil.discardInput(player);
        ChatUtil.sendActionBar(UiColors.hint(ability.getElement().getColor(), "Daggers", UiColors.TITLE, type.label), player);
    }

    static void forget(Player player) { TYPES.remove(player.getUniqueId()); }
    static void clearModes() { TYPES.clear(); }

    @Override public String getMovePreviewWithoutCooldownTimer(Player player, boolean forceCooldown) {
        return super.getMovePreviewWithoutCooldownTimer(player, forceCooldown) + UiColors.DOT + UiColors.TITLE + selected(player).label;
    }

    public static void punch(Player player) {
        for (DaggerThrow volley : getAbilities(player, DaggerThrow.class)) {
            if (!volley.cooling) {
                volley.launch();
                return;
            }
        }
        new DaggerThrow(player);
    }

    public DaggerThrow(Player player) {
        super(player);
        if (getAbilities(player, DaggerThrow.class).stream().noneMatch(volley -> !volley.cooling))
            ToolsInputs.openVolley(this, this::launch);
    }

    private int volleyPhase() {
        return BloodRules.dagger_volley(used, Wilds.ticks(this, "shots", BloodTuning.Wilds_DaggerThrow_Shots), getRunningTicks(), last, next,
                Wilds.ticks(this, "threshold", BloodTuning.Wilds_DaggerThrow_Threshold), FLIGHT.size());
    }

    private void launch() {
        var gate459 = BloodGate.DaggerThrow_launch_gate1.observe(busy);
        if (gate459.probe == 2) gate459 = gate459.observe(closing);
        if (gate459.probe == 3) gate459 = gate459.observe(isRemoved());
        if (gate459.probe == 4) gate459 = gate459.observe(cooling);
        if (gate459.accept()) return;
        int available = volleyPhase();
        long flying = available <= 0 ? 0 : FLIGHT.values().stream().filter(shot -> shot.arrow.getShooter() == player).count();
        long checks = BloodRules.daggers_launch(available, flying, used);
        if (checks == 0) return;
        busy = true;
        Arrow arrow = null;
        try {
            var inventory = player.getInventory();
            int slot = inventory.getHeldItemSlot();
            DaggerAmmo ammo = DaggerAmmo.find(inventory);
            if (ammo == null) {
                ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.WARNING, "Carry an arrow to throw"), player);
                return;
            }
            Location eye = GeneralMethods.getBendingEye(player);
            var gate460 = BloodGate.DaggerThrow_launch_gate2.observe(CastChecks.permitted(this, eye));
            if (gate460.probe == 2) gate460 = gate460.observe(GeneralMethods.projectileClear(eye.getWorld(), eye.toVector(), Layout.CLEARANCE));
            if (gate460.accept()) return;
            Kind kind = selected(player);
            for (; checks != 0; checks >>>= 4) {
                boolean proceed = switch ((int) (checks & 15)) {
                    case BloodRules.DAGGERS_OP_START -> { start(false); yield true; }
                    case BloodRules.DAGGERS_OP_ACTIVE -> CastChecks.active(this);
                    case BloodRules.DAGGERS_OP_ACCESS -> bPlayer.canBend(this);
                    case BloodRules.DAGGERS_OP_AMMO -> ammo.matches(inventory);
                    default -> false;
                };
                if (!proceed) return;
            }
            double[] muzzle = new double[2];
            boolean gravity = BloodRules.dagger_muzzle(Wilds.number(this, "speed", BloodTuning.Wilds_DaggerThrow_Speed), kind.ordinal(), muzzle);
            Vector direction = eye.getDirection();
            var target = ChiContact.aimed(player, muzzle[1], this::opponent);
            Location feet = target == null ? eye : target.getLocation();
            double[] launch = new double[3];
            BloodRules.dagger_aim(muzzle[0], direction.getX(), direction.getY(), direction.getZ(),
                    eye.getX(), eye.getY(), eye.getZ(), feet.getX(), feet.getY(), feet.getZ(),
                    target == null ? 0 : target.getHeight(), launch);
            Vector velocity = new Vector(launch[0], launch[1], launch[2]);
            arrow = eye.getWorld().spawn(eye, Arrow.class, body -> {
                body.addScoreboardTag(HEAD);
                body.setShooter(player);
                body.setCritical(false);
                body.setDamage(0);
                body.setGravity(gravity);
                body.setInvulnerable(true);
                body.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                body.setPersistent(false);
                body.setSilent(true);
                body.setVelocity(velocity);
            });
            Shot shot = new Shot(arrow, eye, kind, ammo.effects());
            // Launch vetoes, changes to the chosen slot and a moved caster all precede both debits.
            long payment = BloodRules.dagger_payment(false, false, used);
            for (; payment != 0; payment >>>= 4) {
                boolean acceptedGate = switch ((int) (payment & 15)) {
                    case BloodRules.DAGGER_OP_ACTIVE -> CastChecks.active(this);
                    case BloodRules.DAGGER_OP_BEND -> bPlayer.canBend(this);
                    case BloodRules.DAGGER_OP_REGION -> CastChecks.permitted(this, eye);
                    case BloodRules.DAGGER_OP_BINDING -> CastChecks.bound(this, slot + 1);
                    case BloodRules.DAGGER_OP_ORIGIN -> inventory.getHeldItemSlot() == slot && player.getWorld() == eye.getWorld()
                            && !(player.getEyeLocation().distanceSquared(eye) > Layout.TOLERANCE);
                    case BloodRules.DAGGER_OP_VISIBLE -> shot.valid();
                    case BloodRules.DAGGER_OP_AMMO -> ammo.matches(inventory);
                    case BloodRules.DAGGER_OP_SPAWN -> !(arrow.getLocation().distanceSquared(eye) > Layout.TOLERANCE || arrow.getVelocity().distanceSquared(velocity) > Layout.TOLERANCE);
                    case BloodRules.DAGGER_OP_STAMINA -> Stamina.spend(this, false);
                    case BloodRules.DAGGER_OP_DEBIT -> { ammo.consume(inventory); yield true; }
                    default -> false;
                };
                if (!acceptedGate) { return; }
            }
            PhysicalObjects.manage(arrow);
            shots.add(shot);
            FLIGHT.put(arrow.getUniqueId(), shot);
            arrow = null;
            long[] clocks = new long[3];
            used = BloodRules.finaltraumas_paid(used, getRunningTicks(), Wilds.ticks(this, "shot-interval", BloodTuning.Wilds_DaggerThrow_ShotInterval), clocks);
            last = clocks[0];
            next = clocks[1];
            if (clocks[2] != 0) ChatUtil.castStarted(this);
            eye.getWorld().playSound(eye, Sound.ITEM_TRIDENT_THROW, .7f, 1.3f);
        } finally {
            if (arrow != null) arrow.remove();
            busy = false;
            var effectGate70 = BloodGate.DaggerThrow_launch_effect1.observe(used == 0);
            if (effectGate70.probe == 2) effectGate70 = effectGate70.observe(isStarted());
            if (effectGate70.accept()) remove();
        }
    }

    static boolean head(Entity entity) {
        var policy = BloodGate.DaggerThrow_head;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> entity instanceof Arrow;
                case 2 -> entity.getScoreboardTags().contains(HEAD);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static void hit(ProjectileHitEvent event) {
        Shot shot = FLIGHT.get(event.getEntity().getUniqueId());
        var gate461 = BloodGate.DaggerThrow_hit_gate1.observe(shot == null);
        if (gate461.probe == 2) gate461 = gate461.observe(shot.arrow != event.getEntity());
        if (gate461.probe == 3) gate461 = gate461.observe(shot.closed);
        if (gate461.probe == 4) gate461 = gate461.observe(shot.resolving);
        if (gate461.accept()) return;
        try {
            var effectGate71 = BloodGate.DaggerThrow_hit_effect1.observe(event.isCancelled());
            if (effectGate71.probe == 2) effectGate71 = effectGate71.observe(shot.valid());
            if (effectGate71.accept()) shot.impact(event);
        } finally {
            shot.close();
        }
    }

    private boolean opponent(LivingEntity target) {
        var policy = BloodGate.DaggerThrow_opponent;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target instanceof ArmorStand;
                case 2 -> closing;
                case 3 -> Wilds.hostile(this, target);
                case 4 -> CastChecks.active(this) && target.getWorld() == player.getWorld();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static Location middle(LivingEntity target) {
        return target.getBoundingBox().getCenter().toLocation(target.getWorld());
    }

    private boolean exposed(Location from, LivingEntity target) {
        Location to = middle(target);
        if (!SourceExit.clear(this, from, to, Layout.SIGHT)) return false;
        double[] ray = new double[3];
        double distance = BloodRules.daggers_sight(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), ray);
        var decision315 = BloodGate.DaggerThrow_exposed_decision1.observe(distance == 0);
        if (decision315.probe == 2) decision315 = decision315.observe(BlockSource.clearAim(from, new Vector(ray[0], ray[1], ray[2]), distance, null));
        return decision315.accept();
    }

    private List<LivingEntity> targets(Location at, double radius) {
        if (!CastChecks.permitted(this, at)) return List.of();
        var candidates = at.getWorld().getNearbyEntities(at, radius, radius, radius).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(target -> ProjectileContact.overlapsSphere(at, radius, target.getBoundingBox())
                        && opponent(target) && exposed(at, target))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        // A later region check can move an earlier candidate before the distance sort.
        candidates.removeIf(target -> target.getWorld() != at.getWorld());
        if (candidates.size() < 2) return candidates;
        double[] distance = new double[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) distance[i] = middle(candidates.get(i)).distanceSquared(at);
        int[] order = new int[32];
        int count = BloodRules.knife_targets(distance, order);
        List<LivingEntity> nearest = new ArrayList<>(count);
        for (int i = 0; i < count; i++) nearest.add(candidates.get(order[i]));
        return List.copyOf(nearest);
    }

    private final class Shot {
        final Arrow arrow;
        final Location origin;
        final Kind kind;
        final List<PotionEffect> effects;
        final long born = getRunningTicks();
        final long[] age = new long[1];
        final double range = BloodRules.daggers_range(Wilds.number(DaggerThrow.this, "range", BloodTuning.Wilds_DaggerThrow_Range));
        Location previous;
        boolean closed, resolving;

        Shot(Arrow arrow, Location eye, Kind kind, List<PotionEffect> effects) {
            this.arrow = arrow;
            this.origin = eye;
            this.previous = eye;
            this.kind = kind;
            this.effects = effects;
        }

        boolean valid() {
            var policy = BloodGate.DaggerThrow_valid;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> closed;
                    case 2 -> closing;
                    case 3 -> head(arrow);
                    case 4 -> arrow.isValid();
                    case 5 -> arrow.isDead();
                    case 6 -> arrow.getWorld() == origin.getWorld();
                    case 7 -> arrow.getShooter() == player;
                    case 8 -> arrow.getPickupStatus() == AbstractArrow.PickupStatus.DISALLOWED;
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        private boolean inBounds(Location at) {
            var decision316 = BloodGate.DaggerThrow_inBounds_decision1.observe(at.getWorld() == origin.getWorld());
            if (decision316.probe == 2) decision316 = decision316.observe(BloodRules.chi_dagger_bounds( at.distanceSquared(origin), at.distanceSquared(previous), range));
            if (decision316.probe == 3) decision316 = decision316.observe(CastChecks.permitted(DaggerThrow.this, at));
            return decision316.accept();
        }

        private boolean flight(Location at) {
            return flight(at, new double[3]);
        }

        private boolean flight(Location at, double[] travel) {
            if (at.getWorld() != origin.getWorld()) return false;
            int sweep = BloodRules.knife_flight(at.distanceSquared(origin), range, at.getX(), at.getY(), at.getZ(),
                    previous.getX(), previous.getY(), previous.getZ(), travel);
            long plan = BloodRules.daggers_segment(sweep);
            if (plan == 0) return false;
            Vector motion = new Vector(travel[0], travel[1], travel[2]);
            for (; plan != 0; plan >>>= 4) {
                boolean proceed = switch ((int) (plan & 15)) {
                    case BloodRules.DAGGERS_OP_PERMIT -> CastChecks.permitted(DaggerThrow.this, at);
                    case BloodRules.DAGGERS_OP_ROUTE -> AirMovementRoute.permitted(DaggerThrow.this, previous, motion);
                    case BloodRules.DAGGERS_OP_CLEAR -> SourceExit.clear(DaggerThrow.this, previous, at, Layout.SWEEP);
                    case BloodRules.DAGGERS_OP_REACT -> !reactAlong(previous, motion);
                    case BloodRules.DAGGERS_OP_VALID -> valid();
                    default -> false;
                };
                if (!proceed) return false;
            }
            return true;
        }

        boolean tick() {
            long tick = getRunningTicks();
            if (!valid()) return false;
            int action = BloodRules.finaltraumas_flight(tick, born, arrow.isInBlock(), kind.ordinal(),
                    kind.timed() ? Wilds.ticks(DaggerThrow.this, "field-duration", BloodTuning.Wilds_DaggerThrow_FieldDuration) : 0, age);
            if (action == 0) return false;
            Location at = arrow.getLocation();
            double[] travel = new double[3];
            if (!flight(at, travel)) return false;
            if (action == 2) field(at, new Vector(travel[0], travel[1], travel[2]), age[0]);
            else kind.trace(at);
            previous = at;
            return valid();
        }

        void impact(ProjectileHitEvent event) {
            resolving = true;
            var gate462 = BloodGate.DaggerThrow_impact_gate1.observe(busy);
            if (gate462.probe == 2) gate462 = gate462.observe(CastChecks.maintain(DaggerThrow.this, false));
            if (gate462.probe == 3) gate462 = gate462.observe(valid());
            if (gate462.accept()) return;
            Location start = arrow.getLocation();
            Vector step = arrow.getVelocity();
            int route = BloodRules.knife_collision(step.getX(), step.getY(), step.getZ(),
                    event.getHitBlock() != null, event.getHitEntity() != null);
            double[] end = new double[3];
            long plan = BloodRules.daggers_impact(route, start.getX(), start.getY(), start.getZ(),
                    step.getX(), step.getY(), step.getZ(), end);
            LivingEntity victim = null;
            Location point = null;
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DAGGERS_OP_FACE -> impactBlock(event, start, step);
                    case BloodRules.DAGGERS_OP_FLIGHT -> {
                        if (!flight(start)) return;
                        previous = start;
                    }
                    case BloodRules.DAGGERS_OP_TARGET -> {
                        if (!(event.getHitEntity() instanceof LivingEntity entity) || !opponent(entity)) return;
                        victim = entity;
                    }
                    case BloodRules.DAGGERS_OP_CONTACT -> {
                        Location tip = new Location(start.getWorld(), end[0], end[1], end[2], start.getYaw(), start.getPitch());
                        double entry = ProjectileContact.entryDistanceSquared(start, tip, HALF_WIDTH, victim.getBoundingBox());
                        int contact = BloodRules.knife_contact(step.getX(), step.getY(), step.getZ(), entry, end);
                        if (contact < 0) return;
                        point = start.clone();
                        if (contact > 0) point.add(end[0], end[1], end[2]);
                    }
                    case BloodRules.DAGGERS_OP_EXPOSED -> { var liveBranch116 = BloodGate.DaggerThrow_impact_branch1.observe(flight(point));
                    if (liveBranch116.probe == 2) liveBranch116 = liveBranch116.observe(exposed(point, victim));
                    if (liveBranch116.accept()) return; }
                    case BloodRules.DAGGERS_OP_STRIKE -> strike(victim);
                    default -> { return; }
                }
            }
        }

        private void impactBlock(ProjectileHitEvent event, Location reported, Vector step) {
            var cell = event.getHitBlock();
            var gate463 = BloodGate.DaggerThrow_impactBlock_gate1.observe(inBounds(reported));
            if (gate463.probe == 2) gate463 = gate463.observe(CastChecks.permitted(DaggerThrow.this, cell.getLocation()));
            if (gate463.accept()) return;
            // Spigot 26.3 moves the arrow onto the face before the event. Trace from the last
            // clear position so the clearance sweep never treats that face as an obstruction.
            double[] ray = new double[4];
            int report = BloodRules.knife_face(step.getX(), step.getY(), step.getZ(),
                    previous.distanceSquared(reported), ray);
            if (report == 0) return;
            boolean atStart = report == 1;
            var hit = origin.getWorld().rayTraceBlocks(previous, new Vector(ray[0], ray[1], ray[2]),
                    ray[3], FluidCollisionMode.NEVER, true);
            var gate464 = BloodGate.DaggerThrow_impactBlock_gate2.observe(hit == null);
            if (gate464.probe == 2) gate464 = gate464.observe(cell.equals(hit.getHitBlock()));
            if (gate464.probe == 3) gate464 = gate464.observe(hit.getHitBlockFace() == null);
            if (gate464.probe == 4) gate464 = gate464.observe(event.getHitBlockFace() != null);
            if (gate464.probe == 5) gate464 = gate464.observe(event.getHitBlockFace() != hit.getHitBlockFace());
            if (gate464.accept()) return;
            Location point = hit.getHitPosition().toLocation(origin.getWorld());
            if (!inBounds(point)) return;
            Vector normal = hit.getHitBlockFace().getDirection();
            int effect = BloodRules.dagger_face(kind.ordinal(), atStart, atStart ? 0 : point.distanceSquared(reported),
                    normal.getX(), normal.getY(), normal.getZ(), ray);
            var gate465 = BloodGate.DaggerThrow_impactBlock_gate3.observe(effect < 0);
            if (gate465.probe == 2) gate465 = gate465.observe(flight(point.add(ray[0], ray[1], ray[2])));
            if (gate465.accept()) return;
            if (effect == BloodRules.DAGGER_OP_CLOUD) clouds.add(new Cloud(point));
            else if (effect == BloodRules.DAGGER_OP_BLAST) explode(point, cell.getLocation().add(Layout.CENTER, Layout.CENTER, Layout.CENTER));
        }

        private void strike(LivingEntity victim) {
            int count = hits.getOrDefault(victim.getUniqueId(), 0);
            Location impact = victim.getLocation();
            int accepted = BloodRules.dagger_hit(count, Wilds.ticks(DaggerThrow.this, "maximum-hits", BloodTuning.Wilds_DaggerThrow_MaximumHits));
            var decision317 = BloodGate.DaggerThrow_strike_decision1.observe(accepted == 0);
            if (decision317.probe == 2) decision317 = decision317.observe(valid());
            if (decision317.probe == 3) decision317 = decision317.observe(opponent(victim));
            if (decision317.probe == 4) decision317 = decision317.observe(DamageHandler.rapidDamage(victim, Wilds.number(DaggerThrow.this, "damage", BloodTuning.Wilds_DaggerThrow_Damage), DaggerThrow.this));
            if (decision317.accept()) return;
            hits.put(victim.getUniqueId(), accepted);
            long plan = BloodRules.dagger_strike(kind.ordinal(), kind.lethalBlast() && victim.isDead(), victim instanceof Player);
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DAGGER_OP_POTIONS -> {
                        for (PotionEffect effect : effects) {
                            if (!opponent(victim)) return;
                            victim.addPotionEffect(effect);
                        }
                    }
                    case BloodRules.DAGGER_OP_ENEMY -> { if (!opponent(victim)) return; }
                    case BloodRules.DAGGER_OP_SPOUTS -> {
                        Player target = (Player) victim;
                        AirSpout air = getAbility(target, AirSpout.class);
                        if (air != null) air.remove();
                        WaterSpout water = getAbility(target, WaterSpout.class);
                        var effectGate72 = BloodGate.DaggerThrow_strike_effect1.observe(water != null);
                        if (effectGate72.probe == 2) effectGate72 = effectGate72.observe(opponent(victim));
                        if (effectGate72.accept()) water.remove();
                    }
                    case BloodRules.DAGGER_OP_POISON -> poison(victim, false);
                    case BloodRules.DAGGER_OP_BLAST -> explode(impact.clone().add(0, Layout.LIFT, 0), impact);
                    case BloodRules.DAGGER_OP_CHAIN -> chain(victim);
                    default -> { return; }
                }
            }
        }

        void close() {
            if (closed) return;
            closed = true;
            FLIGHT.remove(arrow.getUniqueId(), this);
            PhysicalObjects.release(arrow);
            arrow.remove();
        }
    }

    private void poison(LivingEntity target, boolean burst) {
        if (!opponent(target)) return;
        int[] dose = new int[1];
        int duration = BloodRules.dagger_poison_dose(Wilds.ticks(this, "poison-duration", BloodTuning.Wilds_DaggerThrow_PoisonDuration), burst,
                Wilds.ticks(this, "poison-level", BloodTuning.Wilds_DaggerThrow_PoisonLevel), dose);
        target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, duration, dose[0], false, false, true));
    }

    private final class Cloud {
        final Location center;
        final long born = getRunningTicks();
        final java.util.Set<UUID> affected = new HashSet<>();

        Cloud(Location center) {
            this.center = center;
        }

        boolean tick() {
            double[] shell = new double[97];
            long plan = BloodRules.finaltraumas_cloud(getRunningTicks(), born,
                    Wilds.number(DaggerThrow.this, "poison-radius", BloodTuning.Wilds_DaggerThrow_PoisonRadius),
                    Layout.CLOUD_ANGLES, center.getX(), center.getY(), center.getZ(), shell);
            double radius = shell[96];
            if (plan == 0) return false;
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DAGGERS_OP_CENTER -> { if (!CastChecks.permitted(DaggerThrow.this, center)) return false; }
                    case BloodRules.DAGGERS_OP_SHELL -> {
                        for (int i = 0; i + 2 < shell.length; i += 3) {
                            Location tip = new Location(center.getWorld(), shell[i], shell[i+1], shell[i+2], center.getYaw(), center.getPitch());
                            if (SourceExit.clear(DaggerThrow.this, center, tip, Layout.SIGHT)) Kind.POISON.trace(tip);
                        }
                    }
                    case BloodRules.DAGGERS_OP_POISON -> {
                        for (var target : targets(center, radius))
                            if (affected.add(target.getUniqueId())) poison(target, true);
                    }
                    default -> { return false; }
                }
            }
            return true;
        }
    }

    private void field(Location at, Vector motion, long age) {
        double[] impulse = new double[3];
        double radius = BloodRules.dagger_field_config(Wilds.number(this, "field-radius", BloodTuning.Wilds_DaggerThrow_FieldRadius),
                Wilds.number(this, "field-push", BloodTuning.Wilds_DaggerThrow_FieldPush), impulse);
        double push = impulse[0];
        for (var target : targets(at, radius)) {
            Vector away = target.getLocation().toVector().subtract(at.toVector());
            int action = BloodRules.dagger_shove(away.getX(), away.getY(), away.getZ(), push, impulse);
            var gate466 = BloodGate.DaggerThrow_field_gate1.observe(action == 0);
            if (gate466.probe == 2) gate466 = gate466.observe(opponent(target));
            if (gate466.accept()) continue;
            away.setX(impulse[0]).setY(impulse[1]).setZ(impulse[2]);
            var decision318 = BloodGate.DaggerThrow_field_decision1.observe((action & 2) != 0);
            if (decision318.probe == 2) decision318 = decision318.observe(CastChecks.canMove(this, target, away));
            boolean grounded = decision318.accept();
            if (grounded) away.setY(0);
            var liveBranch117 = BloodGate.DaggerThrow_field_branch1.observe((action & (grounded ? 4 : 1)) != 0);
            if (liveBranch117.probe == 2) liveBranch117 = liveBranch117.observe(opponent(target));
            if (liveBranch117.accept()) CastChecks.move(this, target, away);
        }
        double[] ring = new double[60];
        if (!BloodRules.knife_field(age, motion.getX(), motion.getY(), motion.getZ(),
                at.getX(), at.getY(), at.getZ(), Layout.FIELD_ANGLES, ring)) return;
        for (int i = 0; i < ring.length; i += 3)
            Kind.FIELD.trace(new Location(at.getWorld(), ring[i], ring[i+1], ring[i+2], at.getYaw(), at.getPitch()));
    }

    private void chain(LivingEntity first) {
        double[] limits = new double[1];
        int maximum = BloodRules.dagger_network(Wilds.ticks(this, "chain-count", BloodTuning.Wilds_DaggerThrow_ChainCount), Wilds.number(this, "chain-radius", BloodTuning.Wilds_DaggerThrow_ChainRadius), limits);
        double radius = limits[0];
        long[] stun = new long[1];
        var queue = new ArrayDeque<LivingEntity>();
        var seen = new HashSet<UUID>();
        queue.add(first);
        seen.add(first.getUniqueId());
        long chain = BloodRules.daggers_chain(maximum, radius);
        propagate:
        while (!queue.isEmpty() && !isRemoved()) {
            LivingEntity target = queue.removeFirst();
            int ticks = 0, remaining = 0;
            FootRestraint lease = null;
            for (long plan = chain; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DAGGERS_OP_ENEMY -> { if (!opponent(target)) continue propagate; }
                    case BloodRules.DAGGERS_OP_MOBILE -> {
                        if (target.hasMetadata("BendingMovementImmunity")) continue propagate;
                    }
                    case BloodRules.DAGGERS_OP_LEASE -> {
                        ticks = Wilds.ticks(this, "stun", BloodTuning.Wilds_DaggerThrow_Stun);
                        lease = FootRestraint.apply(target, this, () -> { });
                        if (lease == null) continue propagate;
                    }
                    case BloodRules.DAGGERS_OP_VERIFY -> {
                        if (!opponent(target)) { lease.close(); continue propagate; }
                    }
                    case BloodRules.DAGGERS_OP_HOLD -> {
                        remaining = BloodRules.dagger_stun(getRunningTicks(), ticks, target != first, seen.size(), maximum, radius, stun);
                        holds.add(new Hold(target, lease, stun[0]));
                    }
                    case BloodRules.DAGGERS_OP_EXPAND -> {
                        if (remaining != 0) expand(queue, seen, target, radius, remaining);
                    }
                    default -> { return; }
                }
            }
        }
    }

    private void expand(ArrayDeque<LivingEntity> queue, java.util.Set<UUID> seen, LivingEntity target, double radius, int remaining) {
        Location start = middle(target);
        for (var nearby : targets(start, radius)) {
            if (remaining == 0) break;
            var gate467 = BloodGate.DaggerThrow_expand_gate1.observe(nearby.hasMetadata("BendingMovementImmunity"));
            if (gate467.probe == 2) gate467 = gate467.observe(seen.add(nearby.getUniqueId()));
            if (gate467.accept()) continue;
            Vector delta = middle(nearby).toVector().subtract(start.toVector());
            double[] arc = new double[99];
            int samples = BloodRules.knife_line(false, delta.getX(), delta.getY(), delta.getZ(), arc);
            remaining = BloodRules.daggers_arc(start.getX(), start.getY(), start.getZ(), samples, remaining, arc);
            for (int i = 0; i < samples * 3; i += 3)
                Kind.ELECTRO.trace(new Location(start.getWorld(), arc[i], arc[i+1], arc[i+2], start.getYaw(), start.getPitch()));
            queue.add(nearby);
        }
    }

    private void explode(Location at, Location terrain) {
        if (!CastChecks.permitted(this, at)) return;
        double[] profile = new double[1];
        long plan = BloodRules.dagger_blast(Wilds.number(this, "blast-radius", BloodTuning.Wilds_DaggerThrow_BlastRadius), profile);
        double radius = profile[0];
        ExplosionDebris debris = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DAGGER_OP_CUE -> {
                    at.getWorld().spawnParticle(Particle.EXPLOSION, at, 1);
                    at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, .5f, 1.2f);
                }
                case BloodRules.DAGGER_OP_BURST -> {
                    for (LivingEntity target : targets(at, radius)) {
                        if (opponent(target)) DamageHandler.damageEntityConfirmed(target, Wilds.number(this, "blast-damage", BloodTuning.Wilds_DaggerThrow_BlastDamage), this);
                    }
                }
                case BloodRules.DAGGER_OP_TERRAIN -> {
                    debris = new ExplosionDebris(this, at, Material.IRON_BLOCK);
                    if (Wilds.flag(this, "break-blocks", BloodTuning.Wilds_DaggerThrow_BreakBlocks)) DaggerTerrain.blast(this, terrain, radius, debris);
                }
                case BloodRules.DAGGER_OP_DEBRIS -> {
                    var effectGate73 = BloodGate.DaggerThrow_explode_effect1.observe(CastChecks.active(this));
                    if (effectGate73.probe == 2) effectGate73 = effectGate73.observe(CastChecks.permitted(this, at));
                    if (effectGate73.accept()) debris.emit();
                }
                default -> { return; }
            }
        }
    }

    private void updateHold(Hold hold) {
        LivingEntity victim = hold.victim;
        int stage = BloodRules.dagger_hold(getRunningTicks(), hold.expires);
        for (long plan = BloodRules.daggers_restraint(stage); plan != 0; plan >>>= 4) {
            boolean keep = switch ((int) (plan & 15)) {
                case BloodRules.DAGGERS_OP_RELEASE -> false;
                case BloodRules.DAGGERS_OP_ENEMY -> opponent(victim);
                case BloodRules.DAGGERS_OP_DISTANCE -> !(victim.getLocation().distanceSquared(player.getLocation()) > Layout.HOLD_RANGE_SQUARED);
                case BloodRules.DAGGERS_OP_FOLLOW -> hold.lease.progress();
                case BloodRules.DAGGERS_OP_SPARK -> { Kind.ELECTRO.trace(middle(victim)); yield true; }
                default -> false;
            };
            if (!keep) {
                holds.remove(hold);
                hold.lease.close();
                return;
            }
        }
    }

    private void recover() {
        var gate468 = BloodGate.DaggerThrow_recover_gate1.observe(cooling);
        if (gate468.probe == 2) gate468 = gate468.observe(used == 0);
        if (gate468.accept()) return;
        cooling = true;
        if (BendingPlayer.getBendingPlayer(player) == bPlayer) bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        var gate469 = BloodGate.DaggerThrow_progress_gate1.observe(busy);
        if (gate469.probe == 2) gate469 = gate469.observe(closing);
        if (gate469.probe == 3) gate469 = gate469.observe(isRemoved());
        if (gate469.accept()) return;
        busy = true;
        try {
            boolean sustained = CastChecks.maintain(this, false);
            long plan = BloodRules.dagger_progress(sustained, false, sustained ? volleyPhase() : 0);
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.DAGGER_OP_REMOVE -> remove();
                    case BloodRules.DAGGER_OP_RECOVER -> recover();
                    case BloodRules.DAGGER_OP_SHOTS -> {
                        for (Shot shot : List.copyOf(shots)) if (!shot.tick()) shot.close();
                        shots.removeIf(shot -> shot.closed);
                    }
                    case BloodRules.DAGGER_OP_CLOUDS -> {
                        for (Cloud cloud : List.copyOf(clouds)) if (!cloud.tick()) clouds.remove(cloud);
                    }
                    case BloodRules.DAGGER_OP_HOLDS -> {
                        for (Hold hold : List.copyOf(holds)) updateHold(hold);
                    }
                    case BloodRules.DAGGER_OP_FINISH -> retire(false);
                    default -> { return; }
                }
            }
        } finally {
            busy = false;
        }
    }

    private void retire(boolean forced) {
        long plan = BloodRules.daggers_retire(forced, cooling, used, shots.size(), holds.size(), clouds.size());
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DAGGERS_OP_SHOTS -> {
                    shots.forEach(Shot::close);
                    shots.clear();
                }
                case BloodRules.DAGGERS_OP_HOLDS -> {
                    holds.forEach(hold -> hold.lease.close());
                    holds.clear();
                }
                case BloodRules.DAGGERS_OP_CLOUDS -> clouds.clear();
                case BloodRules.DAGGERS_OP_RECOVER -> recover();
                case BloodRules.DAGGERS_OP_END -> remove();
                default -> { return; }
            }
        }
    }

    @Override public void remove() {
        var gate470 = BloodGate.DaggerThrow_remove_gate1.observe(closing);
        if (gate470.probe == 2) gate470 = gate470.observe(isRemoved());
        if (gate470.accept()) return;
        closing = true;
        try {
            retire(true);
        } finally {
            super.remove();
        }
    }

    @Override public boolean isCollidable() {
        var policy = BloodGate.DaggerThrow_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> shots != null;
                case 2 -> shots.stream().anyMatch(Shot::valid);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public List<Location> getLocations() {
        if (shots == null) return List.of();
        return shots.stream().filter(Shot::valid).map(shot -> shot.arrow.getLocation()).toList();
    }

    @Override public void handleCollision(Collision collision) {
        var gate471 = BloodGate.DaggerThrow_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate471.probe == 2) gate471 = gate471.observe(collision.getLocationFirst() == null);
        if (gate471.accept()) return;
        for (Shot shot : shots) {
            var liveBranch118 = BloodGate.DaggerThrow_handleCollision_branch1.observe(shot.valid());
            if (liveBranch118.probe == 2) liveBranch118 = liveBranch118.observe(shot.arrow.getLocation().equals(collision.getLocationFirst()));
            if (liveBranch118.accept()) {
            shot.close();
            return;
        }
        }
    }

    @Override public Location getLocation() {
        if (shots != null) for (Shot shot : shots) if (shot.valid()) return shot.arrow.getLocation();
        return player == null ? null : player.getLocation();
    }

    @Override public ElementalPart elementAt(Location point) { return isCollidable() ? ElementalPart.METAL_SHOT : ElementalPart.NONE; }
    @Override public double getCollisionRadius() { return HALF_WIDTH; }
    @Override public String getName() { return "DaggerThrow"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.DaggerThrow.getCooldown); }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.DaggerThrow.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.DaggerThrow.isSneakAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.DaggerThrow.consumesSustainedStamina; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.DaggerThrow.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.DaggerThrow.isIgniteAbility; }
}
