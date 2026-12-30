package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.interaction.TerrainReactions;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;

/** Flame reserve and single swept burst. The charging volume never applies damage. */
public final class Backdraft extends FireAbility implements ContactFields.Receiver {
    private static final String CONFIG = "Abilities.Fire.Backdraft.";
    private record Offset(int x, int y, int z, int squared) {}
    private static final class Intake {
        static final int[] ENDS = new int[50];
        static final List<Offset> CELLS = search();
    }
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double baseDamage;
    @Attribute("DamagePerCharge") private double extra;
    private int duration, chargeTicks, cap, charges, slot;
    private long readyAt, soundTick = -1;
    private Location center, origin;
    private Vector direction;
    private double distance;
    private final double[] sweepPlan = new double[17];
    private boolean drawing;
    private final List<Location> embers = new ArrayList<>();
    private final Set<UUID> hit = new HashSet<>();

    public Backdraft(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!Reaction.FIRE_ABSORPTION.enabled()) return;
            long recovery = getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_Backdraft_Cooldown);
            chargeTicks = FieryCalm.chargeTicks(this, CastChecks.ticks(CONFIG + "ChargeTime", BloodTuning.Limit_Backdraft_ChargeTime_Millis, BloodTuning.Limit_Backdraft_ChargeTime_Cap), 4, 40);
            int[] limits = new int[2];
            cooldown = BloodRules.scales_reservoir(recovery, CastChecks.ticks(CONFIG + "Duration",
                    BloodTuning.Limit_Backdraft_Duration_Millis, BloodTuning.Limit_Backdraft_Duration_Cap),
                    chargeTicks, getConfig().getInt(CONFIG + "MaxCharges", BloodTuning.Read_Backdraft_MaxCharges), limits);
            duration = limits[0];
            cap = limits[1];
            radius = CastChecks.number(CONFIG + "Radius", BloodTuning.Limit_Backdraft_Radius_Initial, BloodTuning.Limit_Backdraft_Radius_Min, BloodTuning.Limit_Backdraft_Radius_Max);
            range = CastChecks.number(CONFIG + "Range", BloodTuning.Limit_Backdraft_Range_Initial, BloodTuning.Limit_Backdraft_Range_Min, BloodTuning.Limit_Backdraft_Range_Max);
            baseDamage = CastChecks.number(CONFIG + "Damage", BloodTuning.Limit_Backdraft_Damage_Initial, BloodTuning.Limit_Backdraft_Damage_Min, BloodTuning.Limit_Backdraft_Damage_Max);
            extra = CastChecks.number(CONFIG + "DamagePerCharge", BloodTuning.Limit_Backdraft_DamagePerCharge_Initial, BloodTuning.Limit_Backdraft_DamagePerCharge_Min, BloodTuning.Limit_Backdraft_DamagePerCharge_Max);
            slot = bPlayer.getCurrentSlot() + 1;
            center = player.getLocation().add(0,1,0);
            start(false);
            if (!CastChecks.active(this)) return;
            if (!CastChecks.pay(this)) { remove(); return; }
            bPlayer.addCooldown(this);
            if (!isRemoved()) charge();
        });
    }

    private static List<Offset> search() {
        int[] cells = new int[4 * 13 * 13 * 13];
        int count = BloodRules.charge_search(cells, Intake.ENDS);
        if (count < 0) throw new IllegalStateException("Backdraft search capacity");
        List<Offset> positions = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            positions.add(new Offset(cells[i*4], cells[i*4+1], cells[i*4+2], cells[i*4+3]));
        return List.copyOf(positions);
    }

    private void charge() {
        center = player.getLocation().add(0,1,0);
        if (!CastChecks.permitted(this, center)) { remove(); return; }
        double[] frame = new double[2];
        boolean open = BloodRules.charge_intake(getRunningTicks(), radius, charges, cap, frame);
        radius = frame[0];
        double reach = frame[1];
        var gate1138 = BloodGate.Backdraft_charge_gate1.observe(open);
        if (gate1138.probe == 2) gate1138 = gate1138.observe(Reaction.FIRE_ABSORPTION.enabled());
        if (gate1138.accept()) {
            ContactFields.publish(this, List.of(center), reach);
            if (!drawing) {
                drawing = true;
                try {
                    // Consume on contact, including the first frame. Only converting captured heat takes time.
                    drawFlames(reach);
                    while (reserve(BloodRules.SCALES_OP_TAKE)) {
                        Location flame = ContactFields.draw(this, center, reach, ElementalPart.ABSORB);
                        var liveBranch403 = BloodGate.Backdraft_charge_branch1.observe(flame == null);
                        if (liveBranch403.probe == 2) liveBranch403 = liveBranch403.observe(absorbing());
                        if (liveBranch403.accept()) break;
                        store(flame);
                    }
                } finally { drawing = false; }
            }
        }
        if (isRemoved()) return;
        int n = 0;
        double[] orbit = new double[26];
        do {
            int stored = charges;
            long tick = getRunningTicks();
            if (stored > 12) orbit = new double[2 + 2 * stored];
            int count = BloodRules.scales_orbit(tick, stored, orbit);
            for (; n < Math.abs(count); n++) {
                var gate1139 = BloodGate.Backdraft_charge_gate2.observe(stored != charges);
                if (gate1139.probe == 2) gate1139 = gate1139.observe(tick != getRunningTicks());
                if (gate1139.accept()) break;
                double theta = orbit[2*n + 2];
                Location point = center.clone().add(orbit[0] * Math.cos(theta),
                        orbit[1] * Math.sin(orbit[2*n + 3]), orbit[0] * Math.sin(theta));
                if (count > 0) playFirebendingParticles(point, 2, .08,.08,.08);
                else point.getWorld().spawnParticle(Particle.SMOKE, point, 1, .06,.06,.06,.01);
            }
            var gate1140 = BloodGate.Backdraft_charge_gate3.observe(stored == charges);
            if (gate1140.probe == 2) gate1140 = gate1140.observe(tick == getRunningTicks());
            if (gate1140.accept()) break;
        } while (true);
    }

    private void drawFlames(double reach) {
        int limit = BloodRules.charge_perimeter(reach, Intake.ENDS);
        Location cell = center.getBlock().getLocation().add(.5, .5, .5);
        double[] aim = new double[4];
        // The capacity is immutable after startup. Recheck the intake
        // policy only when a hook has changed the reserve.
        int checked = charges;
        if (!reserve(BloodRules.SCALES_OP_TAKE)) return;
        for (int i = 0; i < limit; i++) {
            var liveBranch404 = BloodGate.Backdraft_drawFlames_branch1.observe(direction != null);
            if (liveBranch404.probe == 2) liveBranch404 = liveBranch404.observe(isRemoved());
            if (liveBranch404.accept()) break;
            if (checked != charges) {
                if (!reserve(BloodRules.SCALES_OP_TAKE)) break;
                checked = charges;
            }
            Offset d = Intake.CELLS.get(i);
            Location at = cell.clone().add(d.x, d.y, d.z);
            var gate1141 = BloodGate.Backdraft_drawFlames_gate1.observe(BlockSource.loaded(at));
            if (gate1141.probe == 2) gate1141 = gate1141.observe(isFire(at.getBlock()));
            if (gate1141.accept()) continue;
            int action = BloodRules.finalcoal_intake(at.getX(), at.getY(), at.getZ(),
                    center.getX(), center.getY(), center.getZ(), reach, aim);
            var gate1142 = BloodGate.Backdraft_drawFlames_gate2.observe(action < 0);
            if (gate1142.probe == 2) gate1142 = gate1142.observe(action > 0);
            if (gate1142.probe == 3) gate1142 = gate1142.observe(BlockSource.clearAim(center, new Vector(aim[0], aim[1], aim[2]), aim[3], null));
            if (gate1142.accept()) continue;
            var effectGate199 = BloodGate.Backdraft_drawFlames_effect1.observe(TerrainReactions.consumeFlame(this, at.getBlock(), Reaction.FIRE_ABSORPTION));
            if (effectGate199.probe == 2) effectGate199 = effectGate199.observe(absorbing());
            if (effectGate199.accept()) store(at);
        }
    }

    private void store(Location at) {
        long[] clock = new long[1];
        charges = BloodRules.scales_store(getRunningTicks(), chargeTicks, charges, clock);
        readyAt = clock[0];
        embers.add(at.clone());
        playFirebendingParticles(at, 2, .04, .04, .04);
        double[] note = new double[1];
        int stored = charges;
        boolean full = BloodRules.finalcoal_note(getRunningTicks(), soundTick, stored, cap, note);
        float pitch = (float) note[0];
        if (pitch != 0) {
            soundTick = getRunningTicks();
            center.getWorld().playSound(center, Sound.ITEM_FIRECHARGE_USE, .45f, pitch);
        }
        if (stored != charges) full = BloodRules.finalcoal_note(getRunningTicks(), soundTick, charges, cap, note);
        if (full) ContactFields.forget(this);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        var decision635 = BloodGate.Backdraft_accepts_decision1.observe(reaction == Reaction.FIRE_ABSORPTION);
        if (decision635.probe == 2) decision635 = decision635.observe(reserve(BloodRules.SCALES_OP_OFFER));
        if (decision635.probe == 3) decision635 = decision635.observe(CastChecks.maintain(this, true));
        if (decision635.probe == 4) decision635 = decision635.observe(CastChecks.bound(this, slot));
        return decision635.accept();
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        if (!reserve(BloodRules.SCALES_OP_TAKE)) return false;
        store(where);
        return true;
    }

    public void release() {
        if (!reserve(BloodRules.SCALES_OP_RELEASE)) return;
        ContactFields.forget(this);
        double[] aim = new double[3];
        var decision636 = BloodGate.Backdraft_release_decision1.observe(BloodRules.scales_release(charges, getRunningTicks(), readyAt, false, 0, 0, 0, aim) < 0);
        if (decision636.probe == 2) decision636 = decision636.observe(CastChecks.maintain(this, true));
        if (decision636.probe == 3) decision636 = decision636.observe(CastChecks.bound(this, slot));
        if (decision636.accept()) { remove(); return; }
        Vector facing = GeneralMethods.getBendingEye(player).getDirection();
        int launch = BloodRules.scales_release(charges, getRunningTicks(), readyAt, true,
                facing.getX(), facing.getY(), facing.getZ(), aim);
        direction = new Vector(aim[0], aim[1], aim[2]);
        if (launch == 1) ignite();
    }

    private void ignite() {
        origin = GeneralMethods.getBendingEye(player);
        if (!CastChecks.permitted(this, origin)) { remove(); return; }
        center = origin.clone();
        playFirebendingSound(origin);
        ExplosionDebris.burst(this, origin, getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK);
    }

    @Override public void progress() {
        var gate1143 = BloodGate.Backdraft_progress_gate1.observe(CastChecks.maintain(this, absorbing()));
        if (gate1143.probe == 2) gate1143 = gate1143.observe(CastChecks.permitted(this, center));
        if (gate1143.accept()) { remove(); return; }
        if (!embers.isEmpty()) {
            Location hand = player.getLocation().add(0, 1, 0);
            double[] points = new double[4 * embers.size() + 1];
            for (int i = 0; i < embers.size(); i++) {
                Location from = embers.get(i);
                points[4*i] = from.getX();
                points[4*i+1] = from.getY();
                points[4*i+2] = from.getZ();
            }
            int count = BloodRules.scales_embers(hand.getX(), hand.getY(), hand.getZ(), points);
            for (int i = count - 1; i >= 0; i--) {
                Location from = embers.get(i);
                if (from.getWorld() != hand.getWorld()) { remove(); return; }
                Location next = points[4*i+3] != 0 ? hand.clone() : from.clone();
                if (points[4*i+3] == 0) {
                    next.setX(points[4*i]);
                    next.setY(points[4*i+1]);
                    next.setZ(points[4*i+2]);
                }
                if (!CastChecks.permitted(this, next)) { embers.remove(i); continue; }
                playFirebendingParticles(next, 2, .04, .04, .04);
                if (next.distanceSquared(hand) < points[points.length - 1]) embers.remove(i);
                else embers.set(i, next);
            }
        }
        boolean holding = absorbing();
        var gate1144 = BloodGate.Backdraft_progress_gate2.observe(holding);
        if (gate1144.probe == 2) gate1144 = gate1144.observe(CastChecks.bound(this, slot));
        if (gate1144.accept()) { remove(); return; }
        double[] glow = new double[3];
        int phase = BloodRules.scales_phase(holding, getRunningTicks(), duration, origin != null, readyAt,
                direction == null ? 0 : direction.getX(), direction == null ? 0 : direction.getY(),
                direction == null ? 0 : direction.getZ(), glow);
        if (phase < 0) { remove(); return; }
        if (phase == 0) {
            if (BloodGate.Backdraft_sneakEdge.observe(player.isSneaking()).accept()) { remove(); return; }
            charge();
            return;
        }
        if (phase < 3) {
            if (phase == 1) {
                center = player.getLocation().add(0, 1, 0);
                if (!CastChecks.permitted(this, center)) { remove(); return; }
                playFirebendingParticles(center.clone().add(glow[0], glow[1], glow[2]), 4, .11,.11,.11);
                return;
            }
            ignite();
            if (isRemoved()) return;
        }
        int samples = BloodRules.scales_burst(range, distance, charges, direction.getX(),
                direction.getY(), direction.getZ(), sweepPlan);
        if (samples == 0) { remove(); return; }
        for (int i = 0; i < samples; i++) {
            Location next = center.clone().add(sweepPlan[6], sweepPlan[7], sweepPlan[8]);
            var gate1145 = BloodGate.Backdraft_progress_gate3.observe(CastChecks.permitted(this, next));
            if (gate1145.probe == 2) gate1145 = gate1145.observe(AirShield.blocksAttack(this, center, next));
            if (gate1145.probe == 3) gate1145 = gate1145.observe(FireShield.isWithinShield(next, player));
            if (gate1145.probe == 4) gate1145 = gate1145.observe(BlockSource.liquidStopsFire(next.getBlock()));
            if (gate1145.probe == 5) gate1145 = gate1145.observe(isRemoved());
            if (gate1145.accept()) { remove(); return; }
            if (!next.getBlock().isPassable()) {
                TerrainReactions.touch(this, next, ElementalPart.FIRE_SHOT);
                remove();
                return;
            }
            var gate1146 = BloodGate.Backdraft_progress_gate4.observe(ContactFields.intercept(this, next, ElementalPart.FIRE_SHOT, direction));
            if (gate1146.probe == 2) gate1146 = gate1146.observe(isRemoved());
            if (gate1146.accept()) { remove(); return; }
            center = next;
            distance = sweepPlan[9+i];
        }
        double width = sweepPlan[2];
        playFirebendingParticles(center, (int) sweepPlan[3], sweepPlan[4], sweepPlan[5], sweepPlan[4]);
        int budget = (int) sweepPlan[16];
        double[] sight = new double[4];
        for (var entity : center.getWorld().getNearbyEntities(center, width, width, width, LivingEntity.class::isInstance)) {
            var liveBranch405 = BloodGate.Backdraft_progress_branch1.observe(isRemoved());
            if (liveBranch405.probe == 2) liveBranch405 = liveBranch405.observe(--budget < 0);
            if (liveBranch405.accept()) return;
            if (!(entity instanceof LivingEntity living)) continue;
            var liveBranch406 = BloodGate.Backdraft_progress_branch2.observe(hit.contains(living.getUniqueId()));
            if (liveBranch406.probe == 2) liveBranch406 = liveBranch406.observe(canAffectTarget(this, living));
            if (liveBranch406.accept()) continue;
            Vector target = living.getBoundingBox().getCenter();
            var decision637 = BloodGate.Backdraft_progress_decision1.observe(BloodRules.scales_sight(target.getX(), target.getY(), target.getZ(), origin.getX(), origin.getY(), origin.getZ(), true, direction.getX(), direction.getY(), direction.getZ(), sight) < 0);
            if (decision637.probe == 2) decision637 = decision637.observe(BlockSource.clearAim(origin, new Vector(sight[0], sight[1], sight[2]), sight[3], null));
            if (decision637.probe == 3) decision637 = decision637.observe(AirShield.blocksAttack(this, origin, living.getEyeLocation()));
            if (decision637.probe == 4) decision637 = decision637.observe(isRemoved());
            if (decision637.accept()) continue;
            hit.add(living.getUniqueId());
            DamageHandler.damageEntityConfirmed(living, BloodRules.scales_damage(baseDamage, charges, extra), this);
        }
    }

    private boolean reserve(int action) {
        return (BloodRules.scales_reserve(direction != null, isRemoved(), drawing, charges, cap,
                getRunningTicks(), duration) & action) != 0;
    }

    public boolean absorbing() { return reserve(BloodRules.SCALES_OP_HOLD); }
    public int getCharges() { return charges; }
    public int ownerSlot() { return slot; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.Backdraft_consumesSustainedStamina.observe(absorbing()).accept(); }
    @Override public ElementalPart elementAt(Location point) { return absorbing() ? ElementalPart.ABSORB : origin == null ? ElementalPart.NONE : ElementalPart.FIRE_SHOT; }
    @Override public String getName() { return "Backdraft"; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.Backdraft_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> origin != null;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Backdraft.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Backdraft.isHarmlessAbility; }
}
