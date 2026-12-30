package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.SoundAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireShield;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;

/** A charged pressure pulse. Its disorientation requires a confirmed damaging contact. */
public final class SonicBlast extends SoundAbility {
    private static final int[] GATES = new int[30];
    private static final double CLEARANCE = BloodRules.finalcentering_contact(true, GATES);
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final ElementalPart PULSE = ElementalPart.of(ElementalPart.Matter.AIR, ElementalPart.State.LAUNCHED);
    private static final Set<UUID> OPENING = new HashSet<>();
    private final BlockDisplay[] notes = new BlockDisplay[4];
    private Location point;
    private Vector direction;
    private Vector side;
    private Vector up;
    @Attribute(Attribute.CHARGE_DURATION) private int charge;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    private double travelled;
    private double radius;
    private boolean flying;
    private boolean releasing;

    public SonicBlast(Player player) {
        super(player);
        // A 24-block pulse can still be in flight when the 20-tick cooldown ends.
        // Own only one preparation, independently of the already released pulses.
        var liveBranch59 = BloodGate.SonicBlast_open_branch1.observe(bPlayer == null);
        if (liveBranch59.probe == 2) liveBranch59 = liveBranch59.observe(charging(player) != null);
        if (liveBranch59.probe == 3) liveBranch59 = liveBranch59.observe(BloodTuning.Quota_SonicBlastCasts.admit(getAbilities(SonicBlast.class).size()));
        if (liveBranch59.probe == 4) liveBranch59 = liveBranch59.observe(OPENING.add(player.getUniqueId()));
        if (liveBranch59.accept()) return;
        try {
            var gate283 = BloodGate.SonicBlast_SonicBlast_gate1.observe(bPlayer.canBend(this));
            if (gate283.probe == 2) gate283 = gate283.observe(isRemoved());
            if (gate283.accept()) return;
            point = GeneralMethods.getBendingEye(player);
            charge = Wilds.ticks(this, "charge", BloodTuning.Wilds_SonicBlast_Charge);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_SonicBlast_Cooldown);
            range = Wilds.number(this, "range", BloodTuning.Wilds_SonicBlast_Range);
            radius = Wilds.number(this, "radius", BloodTuning.Wilds_SonicBlast_Radius);
            damage = Wilds.number(this, "damage", BloodTuning.Wilds_SonicBlast_Damage);
            double[] values = {range, radius, damage, 0};
            charge = BloodRules.finalcentering_sonic(charge, values);
            range = values[0];
            radius = values[1];
            damage = values[2];
            var effectGate41 = BloodGate.SonicBlast_SonicBlast_effect1.observe(values[3] != 0);
            if (effectGate41.probe == 2) effectGate41 = effectGate41.observe(CastChecks.permitted(this, point));
            if (effectGate41.accept()) start(false);
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    public boolean isCharging() {
        var policy = BloodGate.SonicBlast_isCharging;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isStarted();
                case 2 -> isRemoved();
                case 3 -> flying;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static SonicBlast charging(Player player) {
        for (var blast : getAbilities(player, SonicBlast.class)) {
            if (blast.isCharging()) return blast;
        }
        return null;
    }

    void release() {
        int plan = BloodRules.arcbreeze_release(isCharging(), releasing);
        double[] probe = null;
        for (; plan != 0; plan >>>= 4) {
            boolean pass = true;
            switch (plan & 15) {
                case BloodRules.ARCBREEZE_OP_RESERVE -> {
                    releasing = true;
                    pass = point.getWorld() == player.getWorld();
                }
                case BloodRules.ARCBREEZE_OP_AIM -> {
                    point = GeneralMethods.getBendingEye(player);
                    direction = point.getDirection();
                    probe = new double[]{direction.getX(), direction.getY(), direction.getZ()};
                }
                case BloodRules.ARCBREEZE_OP_PROBE ->
                        pass = BloodRules.pressure_release(getRunningTicks(), charge, range, flying, probe);
                case BloodRules.ARCBREEZE_OP_CLEAR ->
                        pass = GustContact.clear(this, point, point.clone().add(probe[0], probe[1], probe[2]), CLEARANCE);
                case BloodRules.ARCBREEZE_OP_PAY -> pass = CastChecks.pay(this);
                case BloodRules.ARCBREEZE_OP_LAUNCH -> {
                    flying = true;
                    clearNotes();
                }
                case BloodRules.ARCBREEZE_OP_BASIS -> {
                    Vector[] axes = GustContact.basis(direction);
                    side = axes[0];
                    up = axes[1];
                }
                case BloodRules.ARCBREEZE_OP_COOLDOWN -> bPlayer.addCooldown(this);
                default -> throw new IllegalStateException("Unknown sonic release operation");
            }
            if (!pass) { remove(); return; }
        }
    }

    @Override public void progress() {
        var gate284 = BloodGate.SonicBlast_progress_gate1.observe(point.getWorld() != player.getWorld());
        if (gate284.probe == 2) gate284 = gate284.observe(CastChecks.maintain(this, !flying));
        if (gate284.accept()) { remove(); return; }
        int stage = BloodRules.gusts_sonic(getRunningTicks(), charge, range, flying, !flying && player.isSneaking(), false);
        if (stage < 0) { remove(); return; }
        if (stage == 1) {
            point = GeneralMethods.getBendingEye(player);
            if (!CastChecks.permitted(this, point)) { remove(); return; }
            gather();
            return;
        }
        if (stage == 2) release();
        var effectGate42 = BloodGate.SonicBlast_progress_effect1.observe(flying);
        if (effectGate42.probe == 2) effectGate42 = effectGate42.observe(isRemoved());
        if (effectGate42.accept()) pulse();
    }

    /** Four lit notes close around the aim line, then pulse at full charge. */
    private void gather() {
        long age = getRunningTicks();
        Vector look = point.getDirection();
        Vector[] axes = GustContact.basis(look);
        double[] frame = new double[9];
        boolean flash = BloodRules.pressure_gather(age, charge, Math.cos(age * .45),
                look.getX(), look.getY(), look.getZ(), frame);
        Location mouth = point.clone().add(frame[5], frame[6], frame[7]).subtract(0, frame[8], 0);
        double[] path = GustContact.orbits(axes[0], axes[1], frame, 1, notes.length, frame[0]);
        for (int i = 0; i < notes.length; i++) {
            Location at = GustContact.sample(mouth, path, i);
            if (!GustContact.visible(this, point, at)) {
                clearNote(i);
                continue;
            }
            var decision178 = BloodGate.SonicBlast_gather_decision1.observe(displayMotion.due());
            if (decision178.probe == 2) decision178 = decision178.observe(displayMotion.position(i, notes[i], at));
            boolean draw = decision178.accept();
            if (notes[i] == null) {
                Material material = i % 2 == 0 ? Material.SEA_LANTERN : Material.LIGHT_BLUE_STAINED_GLASS;
                BlockDisplay note = MovingBlock.spawn(this, at, material.createBlockData(), .095f);
                if (note != null) {
                    note.setBrightness(new Display.Brightness(15, 15));
                    note.addScoreboardTag("psh_sonic_charge");
                    notes[i] = note;
                }
            } else if (!MovingBlock.move(this, notes[i], at, draw)) clearNote(i);
            if (isRemoved()) return;
        }
        if (flash) GustContact.cloud(player.getLocation().add(0, 1, 0), 5, .5);
    }

    private void pulse() {
        double[] pulse = new double[10], angles = new double[18];
        pulse[0] = direction.getX();
        pulse[1] = direction.getY();
        pulse[2] = direction.getZ();
        int steps = BloodRules.pressure_wave(range, travelled, pulse, angles);
        if (steps == 0) { remove(); return; }
        Vector step = new Vector(pulse[0], pulse[1], pulse[2]);
        double[] path = GustContact.orbits(side, up, angles, 0, angles.length, radius);
        for (int sample = 0; sample < steps; sample++) {
            Location next = point.clone().add(step);
            if (!GustContact.clear(this, point, next, CLEARANCE)) {
                solidImpact(next);
                remove();
                return;
            }
            if (reactAt(next, step)) { remove(); return; }
            Location from = point;
            point = next;
            // Interleave the 18 ring points across the five substeps of a one-block pulse.
            for (int i = (int) pulse[4+sample]; i < pulse[5+sample]; i++) {
                Location at = GustContact.sample(point, path, i);
                if (GustContact.visible(this, point, at)) GustContact.cloud(at, 1, 0);
            }
            for (var body : ProjectileContact.between(this, from, next, radius)) {
                LivingEntity living = body instanceof LivingEntity target ? target : null;
                int op = 1;
                while (op > 0) {
                    boolean result = switch (op) {
                        case 1 -> living != null;
                        case 2 -> living == player;
                        case 4 -> ProjectileContact.overlapsSphere(next, radius, living.getBoundingBox());
                        case 5 -> GustContact.exposed(this, point, living);
                        case 7 -> DamageHandler.damageEntityConfirmed(living, damage, this);
                        case 8 -> isRemoved();
                        case 9 -> ProjectileContact.overlapsSphere(point, radius, living.getBoundingBox());
                        case 10 -> GustContact.exposed(this, point, living);
                        default -> throw new IllegalStateException("Unknown air contact check");
                    };
                    op = GATES[op * 2 + (result ? 1 : 0)];
                }
                if (op == 0) continue;
                for (int plan = -op; plan != 0; plan >>>= 4) {
                    switch (plan & 15) {
                        case BloodRules.ARCBREEZE_OP_DISORIENT -> disorient(living);
                        case BloodRules.ARCBREEZE_OP_DEBRIS -> {
                            if (!isRemoved()) ExplosionDebris.burst(this, point, Material.SEA_LANTERN);
                        }
                        case BloodRules.ARCBREEZE_OP_END -> remove();
                        default -> throw new IllegalStateException("Unknown sonic impact operation");
                    }
                }
                return;
            }
        }
        boolean finished = BloodRules.pressure_wave_finish(travelled, range, pulse);
        travelled = pulse[3];
        if (finished) remove();
        else if (getConfig().getBoolean("Properties.Air.PlaySound")) {
            point.getWorld().playSound(point, Sound.ENTITY_GENERIC_EXPLODE, 1, 0);
        }
    }

    /** A denied route or shield can stop the pulse without a physical impact. */
    private void solidImpact(Location next) {
        Location end = next.clone().add(direction.clone().multiply(CLEARANCE));
        var gate285 = BloodGate.SonicBlast_solidImpact_gate1.observe(CastChecks.permitted(this, point));
        if (gate285.probe == 2) gate285 = gate285.observe(CastChecks.permitted(this, next));
        if (gate285.probe == 3) gate285 = gate285.observe(CastChecks.permitted(this, end));
        if (gate285.probe == 4) gate285 = gate285.observe(AirShield.blocksAttack(this, point, next));
        if (gate285.probe == 5) gate285 = gate285.observe(FireShield.isWithinShield(next, player));
        if (gate285.accept()) return;
        var world = point.getWorld();
        if (!world.isChunkLoaded(point.getBlockX() >> 4, end.getBlockZ() >> 4)
                || !world.isChunkLoaded(end.getBlockX() >> 4, point.getBlockZ() >> 4)) return;
        var hit = world.rayTraceBlocks(point, direction, point.distance(end), FluidCollisionMode.NEVER, true);
        var gate286 = BloodGate.SonicBlast_solidImpact_gate2.observe(hit != null);
        if (gate286.probe == 2) gate286 = gate286.observe(hit.getHitBlock() != null);
        if (gate286.probe == 3) gate286 = gate286.observe(CastChecks.permitted(this, hit.getHitBlock().getLocation()));
        if (gate286.accept()) {
            ExplosionDebris.burst(this, point, Material.SEA_LANTERN);
        }
    }

    private void disorient(LivingEntity target) {
        int blind = Wilds.ticks(this, "blind-duration", BloodTuning.Wilds_SonicBlast_BlindDuration);
        int nausea = Wilds.ticks(this, "nausea-duration", BloodTuning.Wilds_SonicBlast_NauseaDuration);
        int[] duration = new int[2];
        int effects = BloodRules.pressure_disorient(blind, nausea, duration);
        if ((effects & 1) != 0) target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, duration[0], 1, false, false));
        var gate287 = BloodGate.SonicBlast_disorient_gate1.observe((effects & 2) != 0);
        if (gate287.probe == 2) gate287 = gate287.observe(isRemoved());
        if (gate287.probe == 3) gate287 = gate287.observe(Wilds.hostile(this, target));
        if (gate287.accept()) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, duration[1], 0, false, false));
        }
    }

    private void clearNote(int i) {
        BlockDisplay note = notes[i];
        notes[i] = null;
        if (note != null) note.remove();
    }

    private void clearNotes() {
        for (int i = 0; i < notes.length; i++) clearNote(i);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        clearNotes();
        super.remove();
    }

    @Override public String getName() { return "SonicBlast"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_SonicBlast_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SonicBlast.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SonicBlast.isHarmlessAbility; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.SonicBlast_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> flying;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return radius; }
    @Override public Location getLocation() { return point; }
    @Override public ElementalPart elementAt(Location at) { return flying ? PULSE : ElementalPart.NONE; }
}
