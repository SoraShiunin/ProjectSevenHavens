package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritFormAttributes;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritSizeLeases;
import com.projectsevenhavens.util.ActionBar;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.util.DamageHandler;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.util.Vector;

/** Main-thread player port of the active Wilds SelfScale session. */
public final class SelfScale extends SpiritAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.SelfScale.";
    private static final String RELEASE = "SelfScaleRelease", JUMP = "SelfScaleJump", BREAK = "SelfScaleBreak";
    private static final double[] CIRCLE = new double[48];
    static {
        for (int i = 0; i < 24; i++) {
            double angle = i * Math.PI / 12;
            CIRCLE[2 * i] = Math.cos(angle);
            CIRCLE[2 * i + 1] = Math.sin(angle);
        }
    }
    private enum Mode { HUGE, JUMP, BREAK, SYNERGIZE, ENERGY_RELEASE, TINY, EXIT, NONE }
    private final World origin;
    private final long cooldown;
    private final int oldSlot;
    private SpiritSizeLeases.Lease body;
    private SpiritFormAttributes attributes;
    private boolean synergized, jumpAirborne, exitRequested, closing;
    private long jumpedAt = -1, breakingAt = -1, chargeAt = -1, beamAt = -1;
    private double beamGrowth;
    private final double[] frame = new double[74];
    private final int[] traits = new int[2];

    public SelfScale(Player player) {
        super(player);
        origin = player == null ? null : player.getWorld();
        oldSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        cooldown = integer("Cooldown", BloodTuning.Rule_SelfScale_integer_Cooldown_Default, BloodTuning.Rule_SelfScale_integer_Cooldown_Min, BloodTuning.Rule_SelfScale_integer_Cooldown_Max);
        var manager = SpiritModule.getSizeLeases();
        var gate2020 = BloodGate.SelfScale_SelfScale_gate1.observe(manager == null);
        if (gate2020.probe == 2) gate2020 = gate2020.observe(bPlayer == null);
        if (gate2020.probe == 3) gate2020 = gate2020.observe(bPlayer.canCurrentlyBendWithWeapons());
        if (gate2020.probe == 4) gate2020 = gate2020.observe(bPlayer.canBend(this));
        if (gate2020.probe == 5) gate2020 = gate2020.observe(hasAbility(player, SelfScale.class));
        if (gate2020.probe == 6) gate2020 = gate2020.observe(hasAbility(player, com.projectsevenhavens.spirit.ability.light.LightForm.class));
        if (gate2020.probe == 7) gate2020 = gate2020.observe(MultiAbilityManager.hasMultiAbilityBound(player));
        if (gate2020.accept()) return;
        body = manager.acquire(player, this::allowed);
        if (body == null) return;
        start();
        var gate2021 = BloodGate.SelfScale_SelfScale_gate2.observe(isStarted());
        if (gate2021.probe == 2) gate2021 = gate2021.observe(isRemoved());
        if (gate2021.accept()) { if (body != null) body.close(); return; }
        var gate2022 = BloodGate.SelfScale_SelfScale_gate3.observe(body == null);
        if (gate2022.probe == 2) gate2022 = gate2022.observe(body.isActive());
        if (gate2022.probe == 3) gate2022 = gate2022.observe(player.getWorld() != origin);
        if (gate2022.probe == 4) gate2022 = gate2022.observe(bPlayer.canBend(this));
        if (gate2022.probe == 5) gate2022 = gate2022.observe(player.getInventory().getHeldItemSlot() != oldSlot);
        if (gate2022.probe == 6) gate2022 = gate2022.observe(MultiAbilityManager.hasMultiAbilityBound(player));
        if (gate2022.probe == 7) gate2022 = gate2022.observe(hasAbility(player, com.projectsevenhavens.spirit.ability.light.LightForm.class));
        if (gate2022.accept()) { remove(); return; }
        if (body == null) return;
        attributes = new SpiritFormAttributes(player);
        player.getInventory().setHeldItemSlot(0);
        BendingBoardManager.updateModeSlots(player);
        var controls = new java.util.StringJoiner(UiColors.DIVIDER + " • ");
        for (int slot = 0; slot < 7; slot++) {
            controls.add(UiColors.TITLE.toString() + (slot + 1) + " " + UiColors.TEXT + modeName(slot));
        }
        ActionBar.sendActionBar(getElement().getColor() + getName() + UiColors.DIVIDER + " | " + controls, player);
    }

    private boolean allowed(Location at) {
        var policy = BloodGate.SelfScale_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> at.getWorld() == origin;
                case 2 -> at.getBlockY() >= origin.getMinHeight();
                case 3 -> at.getBlockY() < origin.getMaxHeight();
                case 4 -> origin.getWorldBorder().isInside(at);
                case 5 -> origin.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
                case 6 -> GeneralMethods.isRegionProtectedFromBuild(this, at);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Mode mode() {
        int slot = player.getInventory().getHeldItemSlot();
        return slot >= 0 && slot < 7 ? Mode.values()[slot] : Mode.NONE;
    }

    public static String modeName(int slot) {
        return switch (slot) {
            case 0 -> "Huge";
            case 1 -> "Jump";
            case 2 -> "Break";
            case 3 -> "Synergize";
            case 4 -> "EnergyRelease";
            case 5 -> "Tiny";
            case 6 -> "Exit";
            default -> "";
        };
    }

    public boolean modeToggled(int slot) {
        var policy = BloodGate.SelfScale_modeToggled;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> slot == 3;
                case 2 -> closing;
                case 3 -> isRemoved();
                case 4 -> body != null;
                case 5 -> body.isActive();
                case 6 -> synergized;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean live() {
        var policy = BloodGate.SelfScale_live;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> isRemoved();
                case 3 -> body != null;
                case 4 -> body.isActive();
                case 5 -> attributes != null;
                case 6 -> player.isOnline();
                case 7 -> player.isDead();
                case 8 -> player.getWorld() == origin;
                case 9 -> MultiAbilityManager.hasMultiAbilityBound(player);
                case 10 -> getName().equalsIgnoreCase(bPlayer.getAbilities().get(oldSlot + 1));
                case 11 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 12 -> allowed(player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        // A permission or region hook can synchronously close the lease during the final probes.
        return policy.accept() && body != null;
    }

    public static boolean ownsModeInput(Player player) {
        var form = getAbility(player, SelfScale.class);
        var decision959 = BloodGate.SelfScale_ownsModeInput_decision1.observe(form != null);
        if (decision959.probe == 2) decision959 = decision959.observe(form.attributes != null);
        if (decision959.probe == 3) decision959 = decision959.observe(form.isRemoved());
        return decision959.accept();
    }

    /** The seventh action is Exit. Slots eight and nine never expose ordinary bindings. */
    public static boolean modeSlot(Player player, int slot) {
        if (!ownsModeInput(player)) return com.projectsevenhavens.spirit.ability.light.LightForm.modeSlot(player, slot);
        var effectGate378 = BloodGate.SelfScale_modeSlot_effect1.observe(slot >= 0);
        if (effectGate378.probe == 2) effectGate378 = effectGate378.observe(slot < 7);
        if (effectGate378.accept()) ActionBar.sendActionBar(UiColors.hint(SpiritElement.NEUTRAL.getColor(), "SelfScale", UiColors.TITLE, modeName(slot)), player);
        return true;
    }

    private void punch() {
        if (!live()) return;
        Mode mode = mode();
        int action = BloodRules.ghosts_punch(mode.ordinal(), beamAt, exitRequested, body.factor(), jumpedAt,
                breakingAt, mode == Mode.JUMP && player.isOnGround());
        if (action == 0) return;
        if (action == 6) { exitRequested = true; return; }
        long tick = getRunningTicks();
        switch (action) {
            case 1 -> {
                if (bPlayer.isOnCooldown(JUMP)) return;
                Vector aim = GeneralMethods.getBendingEye(player).getDirection();
                double[] impulsePlan = new double[3];
                BloodRules.finalselfward_jump(aim.getX(), aim.getZ(), number("JumpVelocity", BloodTuning.Rule_SelfScale_number_JumpVelocity_Default), impulsePlan);
                Vector velocity = new Vector(impulsePlan[0], impulsePlan[1], impulsePlan[2]);
                if (!GeneralMethods.tryDirectMotion(this, player, velocity, (affected, impulse) -> affected == player
                        && live() && AirMovementRoute.permitted(this, player.getLocation(), impulse) && !isRemoved()
                        && Stamina.spendForAction(this, "Jump"))) return;
                bPlayer.addCooldown(JUMP, integer("JumpCooldown", BloodTuning.Rule_SelfScale_integer_JumpCooldown_Default, BloodTuning.Rule_SelfScale_integer_JumpCooldown_Min, BloodTuning.Rule_SelfScale_integer_JumpCooldown_Max), false);
                jumpedAt = tick;
                jumpAirborne = false;
            }
            case 2 -> {
                var gate2023 = BloodGate.SelfScale_punch_gate1.observe(bPlayer.isOnCooldown(BREAK));
                if (gate2023.probe == 2) gate2023 = gate2023.observe(Stamina.spendForAction(this, "Break"));
                if (gate2023.accept()) {
                    breakingAt = tick;
                    bPlayer.addCooldown(BREAK, integer("BreakCooldown", BloodTuning.Rule_SelfScale_integer_BreakCooldown_Default, BloodTuning.Rule_SelfScale_integer_BreakCooldown_Min, BloodTuning.Rule_SelfScale_integer_BreakCooldown_Max), false);
                }
            }
            case 3 -> changeHealth(!synergized);
            default -> { }
        }
    }

    @Override public void progress() {
        if (!live()) { remove(); return; }
        long tick = getRunningTicks();
        body.refresh();
        var gate2024 = BloodGate.SelfScale_progress_gate1.observe(closing);
        if (gate2024.probe == 2) gate2024 = gate2024.observe(isRemoved());
        if (gate2024.accept()) return;
        if (beamAt >= 0) frame[2] = number("BeamRange", BloodTuning.Rule_SelfScale_number_BeamRange_Default);
        int stage = BloodRules.finalselfward_body(tick, exitRequested, beamAt, beamAt >= 0 && player.isSneaking(),
                beamAt < 0 ? 0 : integer("BeamDurationTicks", BloodTuning.Rule_SelfScale_integer_BeamDurationTicks_Default), frame);
        if (stage < 0) { remove(); return; }
        var gate2025 = BloodGate.SelfScale_progress_gate2.observe(stage == 1);
        if (gate2025.probe == 2) gate2025 = gate2025.observe(stage == 2);
        if (gate2025.accept()) {
            if (body.restoreBody()) remove();
            else if (stage == 2) ActionBar.sendActionBar(getElement().getColor() + "SelfScale: " + UiColors.WARNING + "move into open space to restore your size.", player);
            return;
        }
        if (stage == 3) { beam(tick); return; }
        Mode mode = mode();
        int[] phases = new int[6];
        int count = BloodRules.magnitude_body(mode.ordinal(), phases);
        for (int i = 0; i < count; i++) {
            switch (phases[i]) {
                case 1 -> changeHealth(false);
                case 2 -> body.resize(BloodRules.finalselfward_resize(true, body.factor(), integer("GrowthTicks", BloodTuning.Rule_SelfScale_integer_GrowthTicks_Default)));
                case 3 -> body.resize(BloodRules.finalselfward_resize(false, body.factor(), integer("ShrinkTicks", BloodTuning.Rule_SelfScale_integer_ShrinkTicks_Default)));
                case 4 -> {
                    var gate2026 = BloodGate.SelfScale_progress_gate3.observe(closing);
                    if (gate2026.probe == 2) gate2026 = gate2026.observe(isRemoved());
                    if (gate2026.accept()) return;
                    int synergy = BloodRules.ghosts_traits(tick, body.factor(), synergized, traits);
                    attributes.set(Attribute.MOVEMENT_SPEED, traits[0]);
                    var effectGate379 = BloodGate.SelfScale_progress_effect1.observe(synergy < 0);
                    if (effectGate379.probe == 2) effectGate379 = effectGate379.observe(synergy == 1);
                    if (effectGate379.probe == 3) effectGate379 = effectGate379.observe(Stamina.spendForAction(this, "Synergize"));
                    if (effectGate379.accept()) changeHealth(false);
                }
                case 5 -> {
                    if (jumpedAt < 0) continue;
                    int landing = BloodRules.ghosts_jump(tick, jumpedAt, jumpAirborne, player.isOnGround());
                    jumpAirborne = landing > 0;
                    if (landing == 2) {
                        impact(player.getLocation(), number("ImpactRadius", BloodTuning.Rule_SelfScale_number_ImpactRadius_Default), number("ImpactDamage", BloodTuning.Rule_SelfScale_number_ImpactDamage_Default), false);
                        if (!live()) return;
                        jumpedAt = -1;
                    } else if (landing < 0) jumpedAt = -1;
                }
                case 6 -> {
                    if (breakingAt < 0) continue;
                    Methods.spawnParticle(Particle.END_ROD, player.getEyeLocation().add(player.getEyeLocation().getDirection()), 2, .25, .25, .25, 0);
                    if (BloodRules.size_strike(tick, breakingAt, integer("BreakWindupTicks", BloodTuning.Rule_SelfScale_integer_BreakWindupTicks_Default), frame)) {
                        impact(player.getLocation().add(frame[0], frame[1], frame[2]), number("BreakRange", BloodTuning.Rule_SelfScale_number_BreakRange_Default), number("BreakDamage", BloodTuning.Rule_SelfScale_number_BreakDamage_Default), true);
                        if (!live()) return;
                        breakingAt = -1;
                    }
                }
                case 7 -> charge(tick, mode);
            }
        }
    }

    private void charge(long tick, Mode mode) {
        chargeAt = BloodRules.finalselfward_charge(tick, chargeAt, mode.ordinal(), player.isSneaking(), body.factor(),
                integer("BeamChargeTicks", BloodTuning.Rule_SelfScale_integer_BeamChargeTicks_Default), frame, traits);
        if (chargeAt >= 0) {
            double spread = frame[0];
            Methods.spawnParticle(Particle.END_ROD, player.getEyeLocation(), 2, spread, spread, spread, 0);
            if (traits[0] != 0) {
                int[] effects = new int[6];
                long[] times = new long[3];
                int count = BloodRules.magnitude_release(tick, traits[0], bPlayer.isOnCooldown(RELEASE), effects, times);
                if (count > 0) {
                    releaseBeam(effects, count, times);
                    // A cooldown listener may have removed the form before this tick's HUD update.
                    if (body == null) return;
                }
            }
        }
        if (traits[1] != 0) ActionBar.sendActionBar(getElement().getColor() + "SelfScale: " + UiColors.TEXT + mode + "  " + UiColors.TITLE + Math.round(body.factor() * 100) + "%", player);
    }

    private void releaseBeam(int[] effects, int count, long[] times) {
        double stored = body.factor();
        var gate2027 = BloodGate.SelfScale_releaseBeam_gate1.observe(body.restoreBody());
        if (gate2027.probe == 2) gate2027 = gate2027.observe(live());
        if (gate2027.accept()) return;
        for (int i = 0; i < count; i++) {
            switch (effects[i]) {
                case 0 -> beamGrowth = stored;
                case 1 -> changeHealth(false);
                case 2 -> attributes.set(Attribute.MOVEMENT_SPEED, 1);
                case 3 -> {
                    jumpedAt = times[0];
                    breakingAt = times[1];
                    beamAt = times[2];
                }
                case 4 -> bPlayer.addCooldown(RELEASE, integer("BeamCooldown", BloodTuning.Rule_SelfScale_integer_BeamCooldown_Default, BloodTuning.Rule_SelfScale_integer_BeamCooldown_Min, BloodTuning.Rule_SelfScale_integer_BeamCooldown_Max), false);
                case 5 -> bPlayer.addCooldown(this);
            }
        }
    }

    private void changeHealth(boolean wanted) {
        int level = BloodRules.magnitude_health(wanted, synergized);
        var gate2028 = BloodGate.SelfScale_changeHealth_gate1.observe(level != 0);
        if (gate2028.probe == 2) gate2028 = gate2028.observe(attributes != null);
        if (gate2028.probe == 3) gate2028 = gate2028.observe(attributes.set(Attribute.MAX_HEALTH, level));
        if (gate2028.accept()) {
            synergized = wanted;
            BendingBoardManager.updateModeSlots(player);
        }
    }

    private void impact(Location center, double rawRadius, double rawDamage, boolean forward) {
        if (!allowed(center)) return;
        Vector view = GeneralMethods.getBendingEye(player).getDirection();
        double[] plane = new double[6];
        int budget = BloodRules.finalselfward_impact(forward, rawRadius, rawDamage, view.getX(), view.getZ(), plane);
        double radius = plane[4], damage = plane[5];
        int scanned = 0;
        for (var candidate : origin.getNearbyEntities(center, radius, radius, radius, LivingEntity.class::isInstance)) {
            if (++scanned > budget) break;
            if (!(candidate instanceof LivingEntity target) || !hostile(target)) continue;
            Vector offset = target.getBoundingBox().getCenter().subtract(center.toVector());
            double[] impulsePlan = {offset.getX(), offset.getY(), offset.getZ()};
            var decision960 = BloodGate.SelfScale_impact_decision1.observe(BloodRules.size_contact(forward, plane[0], plane[1], radius, impulsePlan));
            if (decision960.probe == 2) decision960 = decision960.observe(AirMovementRoute.clear(this, center, offset, plane[3]));
            if (decision960.accept()) continue;
            var gate2029 = BloodGate.SelfScale_impact_gate1.observe(damage <= 0);
            if (gate2029.probe == 2) gate2029 = gate2029.observe(DamageHandler.damageEntityConfirmed(target, damage, this));
            if (gate2029.accept()) continue;
            var gate2030 = BloodGate.SelfScale_impact_gate2.observe(isRemoved());
            if (gate2030.probe == 2) gate2030 = gate2030.observe(target.isValid());
            if (gate2030.probe == 3) gate2030 = gate2030.observe(target.isDead());
            if (gate2030.probe == 4) gate2030 = gate2030.observe(hostile(target));
            if (gate2030.accept()) {
                Vector impulse = new Vector(impulsePlan[0], impulsePlan[1], impulsePlan[2]);
                GeneralMethods.trySetVelocity(this, target, impulse, (affected, velocity) -> affected == target
                        && live() && hostile(target) && AirMovementRoute.permitted(this, target.getLocation(), velocity)
                        && !isRemoved());
            }
        }
        double[] offsets = new double[48];
        int count = BloodRules.size_ring(forward, plane[0], plane[1], radius, CIRCLE, offsets);
        for (int i = 0; i < count; i += 2) {
            var spot = center.clone().add(offsets[i], plane[2], offsets[i + 1]);
            if (allowed(spot)) Methods.spawnParticle(Particle.END_ROD, spot, 1, .1, .1, .1, 0);
        }
        origin.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, .7f, .7f);
        if (live()) ExplosionDebris.burst(this, center, SpiritPalette.SPIRIT.body);
    }

    private void beam(long tick) {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection().normalize();
        double range;
        Location end = eye;
        int limit = BloodRules.size_beam(aim.getX(), aim.getY(), aim.getZ(), frame);
        for (int i = 2; i < limit; i += 3) {
            var spot = eye.clone().add(frame[i], frame[i + 1], frame[i + 2]);
            var gate2031 = BloodGate.SelfScale_beam_gate1.observe(allowed(spot));
            if (gate2031.probe == 2) gate2031 = gate2031.observe(AirMovementRoute.clear(this, end, spot.toVector().subtract(end.toVector()), .1));
            if (gate2031.probe == 3) gate2031 = gate2031.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, end, spot));
            if (gate2031.accept()) break;
            end = spot;
            if (frame[0] != 0) Methods.spawnParticle(Particle.END_ROD, spot, 1, .15, .15, .15, 0);
        }
        range = end.distance(eye);
        double[] bounds = new double[2];
        int budget = BloodRules.magnitude_pulse(frame[1], range, bounds);
        if (budget == 0) return;
        int scanned = 0;
        for (var candidate : origin.getNearbyEntities(org.bukkit.util.BoundingBox.of(eye, end).expand(bounds[0]), LivingEntity.class::isInstance)) {
            if (++scanned > budget) break;
            if (!(candidate instanceof LivingEntity target) || !hostile(target)) continue;
            var hit = target.getBoundingBox().clone().expand(bounds[0]).rayTrace(eye.toVector(), aim, range);
            var gate2032 = BloodGate.SelfScale_beam_gate2.observe(hit != null);
            if (gate2032.probe == 2) gate2032 = gate2032.observe(allowed(hit.getHitPosition().toLocation(origin)));
            if (gate2032.probe == 3) gate2032 = gate2032.observe(AirMovementRoute.clear(this, eye, target.getBoundingBox().getCenter().subtract(eye.toVector()), bounds[1]));
            if (gate2032.accept()) {
                double damage = BloodRules.magnitude_damage(SpiritModule.getConfig().getDouble(PATH + "BeamDamage", 1), beamGrowth);
                var effectGate380 = BloodGate.SelfScale_beam_effect1.observe(damage > 0);
                if (effectGate380.probe == 2) effectGate380 = effectGate380.observe(DamageHandler.damageEntityConfirmed(target, damage, this));
                if (effectGate380.probe == 3) effectGate380 = effectGate380.observe(live());
                if (effectGate380.accept())
                    ExplosionDebris.burst(this, hit.getHitPosition().toLocation(origin), SpiritPalette.SPIRIT.accent);
            }
        }
    }

    private boolean hostile(LivingEntity target) {
        var policy = BloodGate.SelfScale_hostile;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> isRemoved();
                case 3 -> player.getWorld() == origin;
                case 4 -> player.isOnline();
                case 5 -> player.isDead();
                case 6 -> Methods.canHarm(this, target);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static Vector horizontal(Vector v) {
        double[] plane = new double[4];
        BloodRules.magnitude_plane(v.getX(), v.getZ(), plane);
        return new Vector(plane[0], 0, plane[1]);
    }

    @Override public void remove() {
        boolean restoreSlot = false;
        long plan = BloodRules.essence_remove(isRemoved(), closing, attributes != null, oldSlot, beamAt);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.ESSENCE_OP_CLOSING -> closing = true;
                case BloodRules.ESSENCE_OP_ATTRIBUTES -> { attributes.close(); attributes = null; }
                case BloodRules.ESSENCE_OP_SLOT -> restoreSlot = player.isOnline() && !MultiAbilityManager.hasMultiAbilityBound(player);
                case BloodRules.ESSENCE_OP_BOARD -> {
                    if (restoreSlot) {
                        player.getInventory().setHeldItemSlot(oldSlot);
                        BendingBoardManager.updateModeSlots(player);
                    }
                }
                case BloodRules.ESSENCE_OP_COOLDOWN -> { if (bPlayer != null) bPlayer.addCooldown(this); }
                case BloodRules.ESSENCE_OP_BODY -> { if (body != null) { body.close(); body = null; } }
                case BloodRules.ESSENCE_OP_REMOVE -> super.remove();
                default -> throw new IllegalStateException("Unknown SelfScale removal operation");
            }
        }
    }

    private static double number(String key, double fallback) {
        return SpiritModule.getConfig().getDouble(PATH + key, fallback);
    }
    private static int integer(String key, int fallback) {
        return SpiritModule.getConfig().getInt(PATH + key, fallback);
    }
    private static int integer(String key, int fallback, int min, int max) {
        return Math.clamp(SpiritModule.getConfig().getInt(PATH + key, fallback), min, max);
    }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_SelfScale_Enabled); }
    @Override public String getName() { return "SelfScale"; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() {
        return BloodRules.magnitude_cooldown(beamAt, cooldown, beamAt >= 0 ? integer("BeamCooldown", BloodTuning.Rule_SelfScale_integer_BeamCooldown_Default, BloodTuning.Rule_SelfScale_integer_BeamCooldown_Min, BloodTuning.Rule_SelfScale_integer_BeamCooldown_Max) : 0);
    }
    @Override public boolean consumesSustainedStamina() { return BloodGate.SelfScale_consumesSustainedStamina.observe(attributes != null).accept(); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SelfScale.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SelfScale.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.SelfScale.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.SelfScale.isExplosiveAbility; }

    public static final class Controls implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onAnimation(PlayerAnimationEvent event) {
            if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
            Player player = event.getPlayer();
            if (com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)) return;
            var active = getAbility(player, SelfScale.class);
            var bender = active == null ? com.projectsevenhavens.BendingPlayer.getBendingPlayer(player) : null;
            var decision961 = BloodGate.SelfScale_onAnimation_decision1.observe(bender != null);
            if (decision961.probe == 2) decision961 = decision961.observe("SelfScale".equalsIgnoreCase(bender.getBoundAbilityName()));
            boolean bound = decision961.accept();
            int action = BloodRules.essence_animation(active != null,
                    active == null ? -1 : active.player.getInventory().getHeldItemSlot(), bound,
                    bound && com.projectsevenhavens.BendingListener.spiritInputReserved(player, bender.getBoundAbilityName()));
            switch (action) {
                case BloodRules.ESSENCE_OP_PUNCH -> active.punch();
                case BloodRules.ESSENCE_OP_OPEN -> new SelfScale(player);
            }
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onFall(EntityDamageEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
            var active = getAbility(p, SelfScale.class);
            var effectGate381 = BloodGate.SelfScale_onFall_effect1.observe(active != null);
            if (effectGate381.probe == 2) effectGate381 = effectGate381.observe(active.jumpedAt >= 0);
            if (effectGate381.probe == 3) effectGate381 = effectGate381.observe(active.live());
            if (effectGate381.accept()) event.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onMelee(EntityDamageByEntityEvent event) {
            var damager = event.getDamager();
            Player player = damager instanceof Player p ? p
                    : damager instanceof Projectile shot && shot.getShooter() instanceof Player p ? p : null;
            if (player == null) return;
            var active = getAbility(player, SelfScale.class);
            if (active == null || active.body == null) {
                var leases = SpiritModule.getSizeLeases();
                var liveBranch603 = BloodGate.SelfScale_onMelee_branch1.observe(leases != null);
                if (liveBranch603.probe == 2) liveBranch603 = liveBranch603.observe(leases.awaitingTinyReturn(player));
                if (liveBranch603.accept()) event.setCancelled(true);
                return;
            }
            int multiplier = BloodRules.size_melee(active.body.factor(), damager == player,
                    event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK);
            if (multiplier < 0) { event.setCancelled(true); return; }
            if (multiplier > 0
                    && player.getInventory().getItemInMainHand().getType().isAir()
                    && event.getEntity() instanceof LivingEntity target && active.live() && active.hostile(target)
                    && !DamageHandler.isReceivingDamage(target)) {
                event.setDamage(event.getDamage() * multiplier);
                Methods.spawnParticle(Particle.END_ROD, target.getLocation().add(0, .6, 0), 8, .3, .3, .3, 0);
            }
        }
    }
}
