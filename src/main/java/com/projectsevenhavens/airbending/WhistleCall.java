package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Cat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sittable;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Wolf;

import com.projectsevenhavens.ability.SpiritualAbility;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** A single whistle summons the nearest eligible animals on foot, then releases them on arrival. */
public final class WhistleCall extends SpiritualAbility {
    private static final Map<UUID, WhistleCall> CALLS = new HashMap<>();
    private final SpiritualCharge wisps = new SpiritualCharge();
    private final List<Call> pack = new ArrayList<>();
    private int charge, duration, count;
    private double range, arrival;
    private long calledAt = -1;
    private Location source;
    private final java.util.Set<Mob> heard = new java.util.HashSet<>();
    private Mob focus;

    private record Call(Mob mob, CompanionPath path, boolean sitting) {}

    public WhistleCall(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            double[] profile = {
                    Wilds.number(this, "range", BloodTuning.Wilds_WhistleCall_Range),
                    Wilds.number(this, "arrival", BloodTuning.Wilds_WhistleCall_Arrival),
                    Wilds.ticks(this, "charge", BloodTuning.Wilds_WhistleCall_Charge),
                    Wilds.ticks(this, "duration", BloodTuning.Wilds_WhistleCall_Duration),
                    Wilds.ticks(this, "animals", BloodTuning.Wilds_WhistleCall_Animals)
            };
            boolean enabled = BloodRules.animal_profile(BloodRules.ANIMAL_OP_CALL, profile);
            range = profile[0];
            charge = (int) profile[2];
            duration = (int) profile[3];
            arrival = profile[1];
            count = (int) profile[4];
            if (enabled) {
                focus = aimedCompanion();
                start(false);
                if (CastChecks.active(this)) ChatUtil.castStarted(this);
            }
        });
    }

    boolean charging() { return calledAt < 0; }

    static boolean called(Entity entity) { return CALLS.containsKey(entity.getUniqueId()); }

    boolean owns(Mob mob) {
        var policy = BloodGate.WhistleCall_owns;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CALLS.get(mob.getUniqueId()) == this;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean eligible(Mob mob) {
        boolean species = switch (mob.getType()) {
            case COW, MOOSHROOM, PIG, SHEEP, CHICKEN, GOAT, RABBIT -> true;
            default -> mob instanceof Wolf wolf && Taming.owned(player, wolf)
                    || mob instanceof Cat cat && Taming.owned(player, cat);
        };
        var decision210 = BloodGate.WhistleCall_eligible_decision1.observe(species);
        if (decision210.probe == 2) decision210 = decision210.observe(mob.getTarget() == null);
        if (decision210.probe == 3) decision210 = decision210.observe(Taming.calm(mob) == null);
        if (decision210.probe == 4) decision210 = decision210.observe(Taming.ordinary(this, mob));
        return decision210.accept();
    }

    private Mob aimedCompanion() {
        Location eye = GeneralMethods.getBendingEye(player);
        Mob closest = null;
        double nearest = range;
        double[] ray = new double[3];
        for (Entity entity : player.getNearbyEntities(range, range, range)) {
            if (!(entity instanceof Mob pet)) continue;
            var liveBranch71 = BloodGate.WhistleCall_aimedCompanion_branch1.observe(pet instanceof Wolf);
            if (liveBranch71.probe == 2) liveBranch71 = liveBranch71.observe(pet instanceof Cat);
            if (liveBranch71.probe == 3) liveBranch71 = liveBranch71.observe(Taming.owned(player, (Tameable) pet));
            if (liveBranch71.probe == 4) liveBranch71 = liveBranch71.observe(pet.isInvisible());
            if (liveBranch71.probe == 5) liveBranch71 = liveBranch71.observe(player.canSee(pet));
            if (liveBranch71.accept()) continue;
            var hit = pet.getBoundingBox().rayTrace(eye.toVector(), eye.getDirection(), nearest);
            if (hit == null) continue;
            var point = hit.getHitPosition();
            double distance = BloodRules.finaltalent_ray(point.getX(), point.getY(), point.getZ(),
                    eye.getX(), eye.getY(), eye.getZ(), ray);
            var gate319 = BloodGate.WhistleCall_aimedCompanion_gate1.observe(distance < 0);
            if (gate319.probe == 2) gate319 = gate319.observe(AirMovementRoute.clear(this, eye, new org.bukkit.util.Vector(ray[0], ray[1], ray[2]), .01));
            if (gate319.accept()) continue;
            nearest = distance;
            closest = pet;
        }
        return closest;
    }

    private boolean focusValid() {
        boolean hidden = focus.isInvisible();
        var decision211 = BloodGate.WhistleCall_focusValid_decision1.observe(hidden);
        if (decision211.probe == 2) decision211 = decision211.observe(called(focus));
        boolean claimed = decision211.accept();
        var decision212 = BloodGate.WhistleCall_focusValid_decision2.observe(hidden);
        if (decision212.probe == 2) decision212 = decision212.observe(claimed);
        if (decision212.probe == 3) decision212 = decision212.observe(eligible(focus));
        boolean busy = decision212.accept();
        if (!BloodRules.animal_target(hidden, busy, claimed, hidden || claimed || busy ? 0
                : focus.getLocation().distanceSquared(player.getLocation()), range)) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        return AirMovementRoute.clear(this, eye, focus.getBoundingBox().getCenter().subtract(eye.toVector()), .02);
    }

    private boolean summon() {
        Location center = player.getLocation();
        int remaining = BloodRules.animal_slots(count, CALLS.size());
        if (remaining <= 0) return false;
        var decision213 = BloodGate.WhistleCall_summon_decision1.observe(focus != null);
        if (decision213.probe == 2) decision213 = decision213.observe(focusValid());
        if (decision213.probe == 3) decision213 = decision213.observe(BloodRules.animal_candidate(true, focus.getLocation().distanceSquared(center), range, arrival));
        if (decision213.accept()) return false;
        var candidates = focus != null ? List.of(focus) : player.getNearbyEntities(range, range, range).stream()
                .filter(Mob.class::isInstance).map(Mob.class::cast)
                .filter(mob -> BloodRules.animal_candidate(false, mob.getLocation().distanceSquared(center), range, arrival)
                        && !called(mob) && eligible(mob))
                .toList();
        double[] distances = new double[candidates.size()];
        for (int i = 0; i < distances.length; i++) distances[i] = candidates.get(i).getLocation().distanceSquared(center);
        int[] order = new int[remaining];
        int chosen = candidates.isEmpty() ? 0 : BloodRules.gusts_pack(distances, order);
        for (int i = 0; i < chosen; i++) {
            Mob mob = candidates.get(order[i]);
            var path = CompanionPath.of(mob);
            var decision214 = BloodGate.WhistleCall_summon_decision2.observe(path == null);
            if (decision214.probe == 2) decision214 = decision214.observe(eligible(mob));
            if (decision214.probe == 3) decision214 = decision214.observe(BloodRules.animal_slots(count, CALLS.size()) == 0);
            if (decision214.probe == 4) decision214 = decision214.observe(isRemoved());
            if (decision214.accept()) continue;
            if (CALLS.putIfAbsent(mob.getUniqueId(), this) == null)
                pack.add(new Call(mob, path, mob instanceof Sittable pet && pet.isSitting()));
        }
        var gate320 = BloodGate.WhistleCall_summon_gate1.observe(pack.isEmpty());
        if (gate320.probe == 2) gate320 = gate320.observe(CastChecks.pay(this));
        if (gate320.accept()) return false;
        calledAt = getRunningTicks();
        source = player.getEyeLocation();
        bPlayer.addCooldown(this);
        if (!CastChecks.active(this)) return false;
        player.getWorld().playSound(player.getEyeLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 1, 1.8f);
        double[] angles = new double[12];
        int points = BloodRules.animal_call_ring(angles);
        for (int i = 0; i < points; i++) {
            double angle = angles[i];
            Location point = player.getLocation().add(Math.cos(angle), 1, Math.sin(angle));
            player.getWorld().spawnParticle(Particle.CLOUD, point, 1, 0, 0, 0, 0);
        }
        return true;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, true)) { remove(); return; }
        if (charging()) {
            boolean held = player.isSneaking();
            var decision215 = BloodGate.WhistleCall_progress_decision1.observe(held);
            if (decision215.probe == 2) decision215 = decision215.observe(focus == null);
            if (decision215.probe == 3) decision215 = decision215.observe(focusValid());
            boolean valid = decision215.accept();
            double[] pose = new double[5];
            int stage = BloodRules.animal_focus(BloodRules.ANIMAL_OP_CALL, held, valid,
                    valid ? getRunningTicks() : 0, charge, 0, 0, pose);
            if (stage == BloodRules.ANIMAL_OP_ABORT) { remove(); return; }
            if ((stage & BloodRules.ANIMAL_OP_CHARGE) != 0) {
                var mouth = player.getEyeLocation();
                wisps.show(this, mouth, mouth.clone().add(mouth.getDirection().multiply(.7)).subtract(0, pose[1], 0),
                        pose[2], pose[0]);
                if ((stage & BloodRules.ANIMAL_OP_MARK) != 0) {
                    if (focus != null) {
                        Location marker = focus.getLocation().add(0, focus.getHeight() + .15, 0);
                        if (CastChecks.permitted(this, marker))
                            player.spawnParticle(Particle.END_ROD, marker, 1, .05, .02, .05, 0);
                    }
                    var eye = player.getEyeLocation();
                    player.getWorld().spawnParticle(Particle.CLOUD, eye.add(eye.getDirection().multiply(.45)), 2, .08, .08, .08, 0);
                }
                return;
            }
            wisps.clear();
            if (!summon()) { remove(); return; }
        }
        long now = getRunningTicks();
        long since = calledAt;
        Location destination = player.getLocation();
        long[] clock = new long[1];
        var decision216 = BloodGate.WhistleCall_progress_decision2.observe(BloodRules.finaltalent_call(now, since, duration, clock));
        if (decision216.probe == 2) decision216 = decision216.observe(CastChecks.permitted(this, destination));
        if (decision216.accept()) { remove(); return; }
        long age = clock[0];
        for (Call call : List.copyOf(pack)) {
            if (isRemoved()) return;
            var mob = call.mob;
            double distance = mob.getWorld() == destination.getWorld()
                    ? mob.getLocation().distanceSquared(destination) : Double.POSITIVE_INFINITY;
            int action = BloodRules.animal_follow(age, distance, arrival);
            var decision217 = BloodGate.WhistleCall_progress_decision3.observe(action == BloodRules.ANIMAL_OP_RELEASE);
            if (decision217.probe == 2) decision217 = decision217.observe(eligible(mob));
            if (decision217.probe == 3) decision217 = decision217.observe(source.getWorld() != destination.getWorld());
            if (decision217.accept()) { release(call); continue; }
            if (!heard.contains(mob)) {
                Location ears = mob.getEyeLocation();
                double[] delta = new double[3];
                int hearing = BloodRules.finaltalent_pulse(age, range, call.sitting,
                        ears.getX(), ears.getY(), ears.getZ(), source.getX(), source.getY(), source.getZ(), delta);
                if (hearing == BloodRules.ANIMAL_OP_RELEASE) { release(call); continue; }
                if (hearing == BloodRules.ANIMAL_OP_WAIT_PULSE) continue;
                if (hearing == BloodRules.ANIMAL_OP_TRAVEL) {
                    Location tip = source.clone().add(delta[0], delta[1], delta[2]);
                    var effectGate47 = BloodGate.WhistleCall_progress_effect1.observe(CastChecks.permitted(this, tip));
                    if (effectGate47.probe == 2) effectGate47 = effectGate47.observe(tip.getBlock().isPassable());
                    if (effectGate47.accept())
                        tip.getWorld().spawnParticle(Particle.CLOUD, tip, 1, .05, .02, .05, 0);
                    continue;
                }
                heard.add(mob);
                if (hearing == BloodRules.ANIMAL_OP_WAKE) ((Sittable) mob).setSitting(false);
            }
            if (mob instanceof Sittable pet && pet.isSitting()) {
                release(call);
            } else {
                var liveBranch72 = BloodGate.WhistleCall_progress_branch1.observe(action == BloodRules.ANIMAL_OP_WALK);
                if (liveBranch72.probe == 2) liveBranch72 = liveBranch72.observe(owns(mob));
                if (liveBranch72.accept()) {
                call.path.walk(this, mob, destination);
            }
            }
        }
        if (pack.isEmpty()) remove();
    }

    private void release(Call call) {
        Mob mob = call.mob;
        var gate321 = BloodGate.WhistleCall_release_gate1.observe(pack.remove(call));
        if (gate321.probe == 2) gate321 = gate321.observe(CALLS.remove(mob.getUniqueId(), this));
        if (gate321.accept()) return;
        boolean charging = charging();
        var decision218 = BloodGate.WhistleCall_release_decision1.observe(charging);
        if (decision218.probe == 2) decision218 = decision218.observe(mob.isValid());
        boolean valid = decision218.accept();
        int release = BloodRules.animal_release(charging, valid, valid && mob.isDead(), call.sitting);
        var decision219 = BloodGate.WhistleCall_release_decision2.observe(release == BloodRules.ANIMAL_OP_ABORT);
        if (decision219.probe == 2) decision219 = decision219.observe(heard.remove(mob));
        if (decision219.accept()) return;
        call.path.stop();
        if (release == BloodRules.ANIMAL_OP_REST && mob instanceof Sittable pet && !pet.isSitting()
                && mob instanceof Tameable owned && Taming.owned(player, owned)) pet.setSitting(true);
    }

    static void unload(Entity entity) {
        var cast = CALLS.get(entity.getUniqueId());
        if (cast == null) return;
        for (Call call : List.copyOf(cast.pack)) if (call.mob == entity) cast.release(call);
        if (cast.pack.isEmpty()) cast.remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        for (Call call : List.copyOf(pack)) release(call);
        super.remove();
        wisps.clear();
    }

    @Override public String getName() { return "WhistleCall"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.WhistleCall.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.WhistleCall.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.WhistleCall.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.WhistleCall.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.WhistleCall_consumesSustainedStamina.observe(charging()).accept(); }
}
