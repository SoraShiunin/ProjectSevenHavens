package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.UiColors;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;

/** A visible, continuously aimed channel. The beam and every branch share one victim set per pulse. */
public final class LightningStream extends LightningAbility {
    private static final String CONFIG = "Abilities.Fire.LightningStream.";
    private static final String ELECTRIC = "Abilities.Fire.Lightning.";
    private final Map<Block, Long> rods = new HashMap<>();
    private final Set<UUID> struck = new HashSet<>();
    private final LightningVisual visual = new LightningVisual(this);
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    private double waterRange, metalRange;
    private int duration, chargeTicks, pulseTicks, slot, waterArcs, metalArcs;
    private long startedAt = -1;
    private boolean paying;
    private boolean ice, copper, chainRods, selfWater, selfClose, allowJet;
    private Location front;
    private long lastPulse = -1;
    private int pulses;
    private final double[] beam = new double[1];
    private final double[] offsets = new double[209 * 3]; // ceil(48 / .23) steps
    private final double[] spreadPlan = new double[3];
    private static final double SPEED = BloodTuning.Constant_LightningStream_SPEED;
    private Block conductor;
    private long contactedAt;

    public LightningStream(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            slot = bPlayer.getCurrentSlot() + 1;
            long recovery = getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_LightningStream_Cooldown);
            duration = CastChecks.ticks(CONFIG + "Duration", BloodTuning.Limit_LightningStream_Duration_Millis, BloodTuning.Limit_LightningStream_Duration_Cap);
            chargeTicks = FieryCalm.chargeTicks(this, CastChecks.ticks(CONFIG + "ChargeTime", BloodTuning.Limit_LightningStream_ChargeTime_Millis, BloodTuning.Limit_LightningStream_ChargeTime_Cap), 1, 200);
            range = CastChecks.number(CONFIG + "Range", BloodTuning.Limit_LightningStream_Range_Initial, BloodTuning.Limit_LightningStream_Range_Min, BloodTuning.Limit_LightningStream_Range_Max);
            damage = CastChecks.number(CONFIG + "Damage", BloodTuning.Limit_LightningStream_Damage_Initial, BloodTuning.Limit_LightningStream_Damage_Min, BloodTuning.Limit_LightningStream_Damage_Max);
            int interval = getConfig().getInt(CONFIG + "PulseTicks", BloodTuning.Read_LightningStream_PulseTicks);
            ice = getConfig().getBoolean(ELECTRIC + "ArcOnIce");
            copper = getConfig().getBoolean(ELECTRIC + "ArcOnCopper");
            selfWater = getConfig().getBoolean(ELECTRIC + "SelfHitWater");
            selfClose = getConfig().getBoolean(ELECTRIC + "SelfHitClose");
            chainRods = getConfig().getBoolean(ELECTRIC + "ChainLightningRods");
            allowJet = getConfig().getBoolean(ELECTRIC + "AllowOnFireJet");
            waterRange = CastChecks.number(ELECTRIC + "WaterArcRange", BloodTuning.Limit_LightningStream_WaterArcRange_Initial, BloodTuning.Limit_LightningStream_WaterArcRange_Min, BloodTuning.Limit_LightningStream_WaterArcRange_Max);
            metalRange = CastChecks.number(ELECTRIC + "ConductivityRange", BloodTuning.Limit_LightningStream_ConductivityRange_Initial, BloodTuning.Limit_LightningStream_ConductivityRange_Min, BloodTuning.Limit_LightningStream_ConductivityRange_Max);
            int[] limits = new int[3];
            cooldown = BloodRules.flash_channel_limits(interval, getConfig().getInt(ELECTRIC + "WaterArcs", BloodTuning.Read_LightningStream_WaterArcs),
                    getConfig().getInt(ELECTRIC + "MaxCopperArcs", BloodTuning.Read_LightningStream_MaxCopperArcs), recovery, limits);
            pulseTicks = limits[0];
            waterArcs = limits[1];
            metalArcs = limits[2];
            front = GeneralMethods.getBendingEye(player);
            if (!guards(BloodRules.SCALES_OP_OPEN)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!guards(BloodRules.SCALES_OP_OPEN)) remove();
        });
    }

    /** Preparing the channel is free. The first accepted punch starts both timers and the debit. */
    public static void punch(Player player) {
        LightningStream stream = getAbility(player, LightningStream.class);
        if (stream == null) return;
        int action = BloodRules.flash_stream_input(stream.getRunningTicks(), stream.startedAt,
                stream.chargeTicks, stream.paying, stream.isRemoved());
        var effectGate261 = BloodGate.LightningStream_punch_effect1.observe(action == 1);
        if (effectGate261.probe == 2) effectGate261 = effectGate261.observe(player.isSneaking());
        if (effectGate261.accept()) stream.activate();
    }

    private void activate() {
        paying = true;
        try {
            front = GeneralMethods.getBendingEye(player);
            if (!guards(BloodRules.SCALES_OP_ACTIVATE)) {
                remove();
                return;
            }
            startedAt = getRunningTicks();
            bPlayer.addCooldown(this);
            if (!isRemoved()) playLightningbendingSound(front);
        } finally { paying = false; }
    }

    public boolean ready() {
        return BloodRules.flash_stream_input(getRunningTicks(), startedAt, chargeTicks, false, isRemoved()) == 1;
    }
    public boolean channeling() { return BloodRules.flash_stream_input(getRunningTicks(), startedAt, chargeTicks, false, isRemoved()) == 2; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.LightningStream_consumesSustainedStamina.observe(channeling()).accept(); }

    private boolean guards(int request) {
        for (int ops = BloodRules.scales_guards(request, allowJet); ops != 0; ops >>>= 4) {
            boolean pass = switch (ops & 15) {
                case BloodRules.SCALES_OP_LIGHTNING -> bPlayer.canLightningbend();
                case BloodRules.SCALES_OP_GROUND -> !hasAbility(player, FireJet.class);
                case BloodRules.SCALES_OP_ALLOWED -> allowed(front);
                case BloodRules.SCALES_OP_BOUND -> CastChecks.bound(this, slot);
                case BloodRules.SCALES_OP_PAY -> CastChecks.pay(this);
                case BloodRules.SCALES_OP_SNEAK -> player.isSneaking();
                case BloodRules.SCALES_OP_MAINTAIN -> CastChecks.maintain(this, true);
                default -> throw new IllegalStateException("Unknown stream guard");
            };
            if (!pass) return false;
        }
        return true;
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (!guards(BloodRules.SCALES_OP_TICK)) { remove(); return; }
        long[] timers = new long[2];
        int phase = BloodRules.scales_channel(age, startedAt, chargeTicks, duration, lastPulse,
                pulseTicks, pulses, range, isRemoved(), beam, timers);
        var gate1512 = BloodGate.LightningStream_progress_gate1.observe(phase == -2);
        if (gate1512.probe == 2) gate1512 = gate1512.observe(phase == 8);
        if (gate1512.probe == 3) gate1512 = gate1512.observe(phase == 16);
        if (gate1512.probe == 4) gate1512 = gate1512.observe(phase == 32);
        if (gate1512.accept()) {
            Location eye = GeneralMethods.getBendingEye(player);
            var gate1513 = BloodGate.LightningStream_progress_gate2.observe(allowed(eye));
            if (gate1513.probe == 2) gate1513 = gate1513.observe(phase < 0);
            if (gate1513.accept()) { remove(); return; }
            visual.begin();
            try { front = visual.charge(phase != 8, getCurrentTick()); }
            finally { visual.end(); }
            if (phase == 16) com.projectsevenhavens.util.ChatUtil.sendActionBar(
                    UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE, "Charged") + UiColors.DOT + UiColors.TEXT + "Left-click to fire", player);
            return;
        }
        if (phase < 0) { remove(); return; }
        Conduction.retire(this, rods, false);
        if (phase == 64) return;
        double reach = beam[0];
        boolean pulse = (phase & 1) != 0;
        if ((phase & 2) != 0) {
            pulses += (int) timers[0];
            struck.clear();
        }
        if ((phase & 4) != 0) lastPulse = timers[1];
        Location eye = GeneralMethods.getBendingEye(player);
        if (!allowed(eye)) { remove(); return; }
        visual.begin();
        try { trace(eye, pulse, reach); }
        finally { visual.end(); }
    }

    private void trace(Location eye, boolean pulse, double reach) {
        Vector aim = eye.getDirection();
        int steps = BloodRules.bolt_trace(true, reach, aim.getX(), aim.getY(), aim.getZ(), offsets);
        if (steps < 0) throw new IllegalStateException("LightningStream trace bounds");
        front = eye.clone();
        Block contact = null;
        for (int n = 0; n < steps && !isRemoved(); n++) {
            Location next = eye.clone().add(offsets[3*n], offsets[3*n+1], offsets[3*n+2]);
            var gate1514 = BloodGate.LightningStream_trace_gate1.observe(allowed(next));
            if (gate1514.probe == 2) gate1514 = gate1514.observe(AirShield.blocksAttack(this, front, next));
            if (gate1514.probe == 3) gate1514 = gate1514.observe(isRemoved());
            if (gate1514.accept()) break;
            var gate1515 = BloodGate.LightningStream_trace_gate2.observe(pulse);
            if (gate1515.probe == 2) gate1515 = gate1515.observe(Conduction.redirect(this, next));
            if (gate1515.accept()) { remove(); return; }
            front = next;
            Block block = front.getBlock();
            var gate1516 = BloodGate.LightningStream_trace_gate3.observe(Conduction.wet(block, ice));
            if (gate1516.probe == 2) gate1516 = gate1516.observe(Conduction.rod(block));
            if (gate1516.probe == 3) gate1516 = gate1516.observe(block.isPassable());
            if (gate1516.probe == 4) gate1516 = gate1516.observe(block.isLiquid());
            if (gate1516.accept()) {
                contact = block;
                break;
            }
        }
        if (isRemoved()) return;
        draw(eye, front);
        if (isRemoved()) return;
        if (pulse) segment(eye, front, false);
        if (!java.util.Objects.equals(conductor, contact)) {
            conductor = contact;
            contactedAt = getCurrentTick();
        }
        var gate1517 = BloodGate.LightningStream_trace_gate4.observe(isRemoved());
        if (gate1517.probe == 2) gate1517 = gate1517.observe(contact == null);
        if (gate1517.accept()) return;
        long now = getCurrentTick(), since = contactedAt;
        boolean wet = Conduction.wet(contact, ice);
        var decision788 = BloodGate.LightningStream_trace_decision1.observe(wet);
        if (decision788.probe == 2) decision788 = decision788.observe(pulse);
        if (decision788.probe == 3) decision788 = decision788.observe(Conduction.rod(contact));
        if (decision788.probe == 4) decision788 = decision788.observe(copper);
        if (decision788.probe == 5) decision788 = decision788.observe(Conduction.copper(contact));
        boolean metalContact = decision788.accept();
        int action = BloodRules.scales_contact(now, since, SPEED, pulse, wet, metalContact, selfClose,
                !wet && pulse && !metalContact && selfClose && contact.isLiquid(), waterArcs, spreadPlan);
        double spread = spreadPlan[0];
        var gate1518 = BloodGate.LightningStream_trace_gate5.observe(action == 1);
        if (gate1518.probe == 2) gate1518 = gate1518.observe(action == 4);
        if (gate1518.accept()) {
            // Trace the live pool for the same luminous strokes as Lightning. The beam moves
            // every frame, but only the pulse may redirect, hit or charge another cast.
            var edges = Conduction.connected(this, contact, block -> Conduction.wet(block, ice), waterRange, (int) spreadPlan[1], (int) spread);
            // The beam reaches the near face. The first branch begins at the cell center.
            var liveBranch481 = BloodGate.LightningStream_trace_branch1.observe(edges.isEmpty());
            if (liveBranch481.probe == 2) liveBranch481 = liveBranch481.observe(isRemoved());
            if (liveBranch481.accept()) {
                Location root = edges.getFirst().start();
                if (!AirShield.blocksAttack(this, front, root)) visual.line(front, root, getCurrentTick());
            }
            for (var edge : edges) {
                if (isRemoved()) return;
                visual.line(edge.start(), edge.end(), getCurrentTick());
            }
            var effectGate262 = BloodGate.LightningStream_trace_effect1.observe(action == 4);
            if (effectGate262.probe == 2) effectGate262 = effectGate262.observe(isRemoved());
            if (effectGate262.accept()) water(contact, edges);
            return;
        }
        if (action == 2) metal(contact, spread);
        else {
            var liveBranch482 = BloodGate.LightningStream_trace_branch2.observe(action == 3);
            if (liveBranch482.probe == 2) liveBranch482 = liveBranch482.observe(front.distanceSquared(player.getLocation()) < spreadPlan[2]);
            if (liveBranch482.accept()) strike(player);
        }
    }

    private void draw(Location from, Location to) {
        double[] samples = new double[3 * 16];
        int count = BloodRules.scales_line(from.getX(), from.getY(), from.getZ(),
                to.getX(), to.getY(), to.getZ(), samples);
        if (count < 0) throw new IllegalStateException("Lightning stream span");
        Location last = from;
        for (int n = 1; n <= count && !isRemoved(); n++) {
            Location next = from.clone().add(samples[3 * n], samples[3 * n + 1], samples[3 * n + 2]);
            visual.line(last, next, getCurrentTick(), n == 1 ? DisplayOrigin.body(player) : null);
            last = next;
        }
    }

    private void segment(Location from, Location to, boolean conductive) {
        double[] area = new double[4];
        int budget = BloodRules.scales_area(false, selfWater, from.getX(), from.getY(),
                from.getZ(), to.getX(), to.getY(), to.getZ(), Lightning.ARC_RADIUS, area);
        if (budget == 0) return;
        BoundingBox bounds = BoundingBox.of(from, to).expand(area[0], area[1], area[2]);
        double[] ray = new double[4];
        for (var object : from.getWorld().getNearbyEntities(bounds, e -> e instanceof LivingEntity)) {
            var liveBranch483 = BloodGate.LightningStream_segment_branch1.observe(isRemoved());
            if (liveBranch483.probe == 2) liveBranch483 = liveBranch483.observe(--budget < 0);
            if (liveBranch483.accept()) break;
            if (!(object instanceof LivingEntity living) || from.getWorld() != to.getWorld()) continue;
            BoundingBox box = living.getBoundingBox();
            int action = BloodRules.flash_segment(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(),
                    Lightning.ARC_RADIUS, box.getMinX(), box.getMinY(), box.getMinZ(),
                    box.getMaxX(), box.getMaxY(), box.getMaxZ(), Double.POSITIVE_INFINITY,
                    conductive, living == player, selfWater);
            if (action == 0) continue;
            if (action == 2) {
                Vector end = living.getBoundingBox().getCenter();
                int sight = BloodRules.scales_sight(end.getX(), end.getY(), end.getZ(),
                        from.getX(), from.getY(), from.getZ(), false, 0, 0, 0, ray);
                var gate1519 = BloodGate.LightningStream_segment_gate1.observe(sight > 0);
                if (gate1519.probe == 2) gate1519 = gate1519.observe(BlockSource.clearAim(from, new Vector(ray[0], ray[1], ray[2]), ray[3], null));
                if (gate1519.accept()) continue;
            }
            strike(living);
        }
    }

    private void strike(LivingEntity living) {
        var gate1520 = BloodGate.LightningStream_strike_gate1.observe(isRemoved());
        if (gate1520.probe == 2) gate1520 = gate1520.observe(living.isDead());
        if (gate1520.probe == 3) gate1520 = gate1520.observe(living.isValid());
        if (gate1520.accept()) return;
        int guards = living == player ? Conduction.Circuit.selfGuards : Conduction.Circuit.enemyGuards;
        for (; guards != 0; guards >>>= 4) {
            boolean pass = switch (guards & 15) {
                case BloodRules.FINALTHUNDERHEAD_OP_AREA -> allowed(living.getLocation());
                case BloodRules.FINALTHUNDERHEAD_OP_OPPONENT -> canAffectTarget(this, living);
                case BloodRules.FINALTHUNDERHEAD_OP_SHIELD -> !AirShield.blocksAttack(this, living.getLocation());
                case BloodRules.FINALTHUNDERHEAD_OP_RESERVE -> struck.add(living.getUniqueId());
                case BloodRules.FINALTHUNDERHEAD_OP_SELF -> DamageHandler.damageSelf(this, BloodRules.scales_damage(damage, 0, 0), false);
                case BloodRules.FINALTHUNDERHEAD_OP_ENEMY -> DamageHandler.rapidDamage(living, BloodRules.scales_damage(damage, 0, 0), this);
                default -> throw new IllegalStateException("Unknown lightning contact guard");
            };
            if (!pass) return;
        }
        if (!isRemoved()) playLightningbendingHitSound(living.getLocation());
    }

    private void water(Block root, List<Conduction.Edge> branches) {
        Set<Block> nodes = new HashSet<>();
        nodes.add(root);
        for (var branch : branches) {
            if (isRemoved()) return;
            if (Conduction.redirect(this, branch.end())) { remove(); return; }
            nodes.add(branch.to());
        }
        double[] areaPlan = new double[4];
        int budget = BloodRules.scales_area(true, selfWater, 0, 0, 0, 0, 0, 0, 0, areaPlan);
        for (Block block : nodes) {
            var gate1521 = BloodGate.LightningStream_water_gate1.observe(isRemoved());
            if (gate1521.probe == 2) gate1521 = gate1521.observe(budget <= 0);
            if (gate1521.accept()) break;
            BoundingBox area = BoundingBox.of(block).expand(areaPlan[0], areaPlan[1], areaPlan[2]);
            for (var entity : block.getWorld().getNearbyEntities(area, e -> e instanceof LivingEntity)) {
                var liveBranch484 = BloodGate.LightningStream_water_branch1.observe(--budget < 0);
                if (liveBranch484.probe == 2) liveBranch484 = liveBranch484.observe(isRemoved());
                if (liveBranch484.accept()) break;
                if (entity instanceof LivingEntity target) {
                    var liveBranch485 = BloodGate.LightningStream_water_branch2.observe(target != player);
                    if (liveBranch485.probe == 2) liveBranch485 = liveBranch485.observe(areaPlan[3] != 0);
                    if (liveBranch485.accept()) strike(target);
                }
            }
        }
    }

    private void metal(Block source, double remaining) {
        Set<Block> visited = new HashSet<>();
        double[] delta = new double[3];
        Block current = source;
        for (int hop = 0; hop <= metalArcs && !isRemoved() && visited.add(current); hop++) {
            boolean grounded = false;
            if (Conduction.rod(current)) {
                Conduction.power(this, current, chainRods, rods);
                if (isRemoved()) break;
                grounded = Conduction.grounded(current);
            }
            double distance = !grounded && selfWater ? player.getLocation().distanceSquared(Conduction.center(current)) : 0;
            int action = BloodRules.flash_hop(grounded, selfWater, distance, hop, metalArcs, remaining);
            if ((action & 1) != 0) strike(player);
            var gate1522 = BloodGate.LightningStream_metal_gate1.observe((action & 2) == 0);
            if (gate1522.probe == 2) gate1522 = gate1522.observe(isRemoved());
            if (gate1522.accept()) break;
            Block next = Conduction.next(this, current, visited, copper, ice, metalRange);
            if (next == null) break;
            Location from = Conduction.center(current), to = Conduction.center(next);
            remaining = BloodRules.scales_hop(remaining, from.getX(), from.getY(), from.getZ(),
                    to.getX(), to.getY(), to.getZ(), delta);
            if (remaining < 0) {
                Location tip = remaining == -2 ? to.clone() : from.clone().add(delta[0], delta[1], delta[2]);
                draw(from, tip);
                segment(from, tip, true);
                break;
            }
            if (Conduction.redirect(this, to)) { remove(); return; }
            draw(from, to);
            segment(from, to, true);
            current = next;
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            Conduction.retire(this, rods, true);
            visual.close();
        }
    }

    public int ownerSlot() { return slot; }
    public int pulses() { return pulses; }
    @Override public String getName() { return "LightningStream"; }
    @Override public Location getLocation() { return front == null ? null : front.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.LightningStream.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LightningStream.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LightningStream.isHarmlessAbility; }
}
