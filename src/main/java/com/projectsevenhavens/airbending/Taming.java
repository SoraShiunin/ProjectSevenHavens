package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wolf;
import org.bukkit.event.entity.EntityTameEvent;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.SpiritualAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A permanent native tame or a short truce that breaks on the first accepted injury. */
public final class Taming extends SpiritualAbility {
    private static final Map<UUID, Taming> CALM = new HashMap<>();
    private final SpiritualCharge wisps = new SpiritualCharge();
    private Mob animal;
    private double range, scanRadius, initialDistance, clearance;
    private int charge, duration;
    private long calmedAt = -1;
    private LivingEntity previous;
    private boolean angry;

    public Taming(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            double[] profile = {
                    Wilds.number(this, "range", BloodTuning.Wilds_Taming_Range),
                    Wilds.ticks(this, "charge", BloodTuning.Wilds_Taming_Charge),
                    Wilds.ticks(this, "calm", BloodTuning.Wilds_Taming_Calm), 0, 0
            };
            clearance = BloodRules.finaltalent_taming(profile);
            scanRadius = profile[3];
            initialDistance = profile[4];
            range = profile[0];
            charge = (int) profile[1];
            duration = (int) profile[2];
            animal = aim();
            var liveBranch65 = BloodGate.Taming_open_branch1.observe(animal != null);
            if (liveBranch65.probe == 2) liveBranch65 = liveBranch65.observe(eligible());
            if (liveBranch65.accept()) {
                start(false);
                if (CastChecks.active(this)) ChatUtil.castStarted(this);
            }
        });
    }

    private static class CompanionChecks {
        static final int[] ROUTE = new int[30];
        static final int START = BloodRules.finaltalent_companion(ROUTE);
    }

    static boolean ordinary(CoreAbility cast, Mob mob) {
        Player owner = cast.getPlayer();
        int op = CompanionChecks.START;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> BloodRules.gusts_ordinary(mob.isValid(), !mob.isDead(), mob.hasAI(), mob.isAware(), mob.isInvulnerable(),
                        mob.getWorld() == owner.getWorld(), mob.isInsideVehicle(), !mob.getPassengers().isEmpty(),
                        mob instanceof Boss, mob instanceof Warden);
                case 2 -> SpiritSummons.marked(mob);
                case 3 -> mob.hasMetadata("NPC");
                case 4 -> mob.hasMetadata("BendingImmunity");
                case 5 -> mob.hasMetadata("BendingMovementImmunity");
                case 6 -> MovementHandler.isStopped(mob);
                case 7 -> mob.getScoreboardTags().contains("wilds:uncontrollable");
                case 8 -> mob.getScoreboardTags().contains("wilds:boss");
                case 9 -> mob.getPersistentDataContainer().getKeys().stream().anyMatch(key ->
                        key.toString().equals("wildsmobs:mob_type") || key.toString().equals("wildsnpcs:npc-id"));
                case 10 -> mob.isLeashed();
                case 11 -> mob.getLeashHolder() == owner;
                case 12 -> owner.canSee(mob);
                case 13 -> CastChecks.permitted(cast, mob.getLocation());
                case 14 -> CastChecks.permitted(cast, mob.getBoundingBox().getCenter().toLocation(mob.getWorld()));
                default -> throw new IllegalStateException("Unknown companion check");
            };
            op = CompanionChecks.ROUTE[op * 2 + (result ? 1 : 0)];
        }
        return op == -1;
    }

    static boolean owned(Player player, Tameable pet) {
        var policy = BloodGate.Taming_owned;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> pet.isTamed();
                case 2 -> pet.getOwner() != null;
                case 3 -> player.getUniqueId().equals(pet.getOwner().getUniqueId());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private Mob aim() {
        Location eye = GeneralMethods.getBendingEye(player);
        double nearest = initialDistance;
        Mob found = null;
        for (Entity entity : player.getNearbyEntities(scanRadius, scanRadius, scanRadius)) {
            if (!(entity instanceof LivingEntity living)) continue;
            var liveBranch66 = BloodGate.Taming_aim_branch1.observe(entity.isValid());
            if (liveBranch66.probe == 2) liveBranch66 = liveBranch66.observe(entity.isDead());
            if (liveBranch66.probe == 3) liveBranch66 = liveBranch66.observe(living.isInvisible());
            if (liveBranch66.probe == 4) liveBranch66 = liveBranch66.observe(player.canSee(entity));
            if (liveBranch66.accept()) continue;
            var center = entity.getBoundingBox().getCenter().subtract(eye.toVector());
            var view = eye.getDirection();
            double distance = BloodRules.animal_aim(center.getX(), center.getY(), center.getZ(),
                    view.getX(), view.getY(), view.getZ(), range, entity.getWidth(), nearest);
            var gate299 = BloodGate.Taming_aim_gate1.observe(distance < 0);
            if (gate299.probe == 2) gate299 = gate299.observe(AirMovementRoute.clear(this, eye, center, clearance));
            if (gate299.accept()) continue;
            // Do not select through a nearer, ineligible creature or somebody else's pet.
            nearest = distance;
            found = entity instanceof Mob mob ? mob : null;
        }
        return found;
    }

    private boolean tameable() {
        return !player.hasMetadata("NPC") && animal instanceof Tameable pet && !pet.isTamed() && pet.getOwner() == null;
    }

    private boolean eligible() {
        if (!ordinary(this, animal)) return false;
        boolean hidden = animal.isInvisible();
        var decision190 = BloodGate.Taming_eligible_decision1.observe(hidden);
        if (decision190.probe == 2) decision190 = decision190.observe(calm(animal) != null);
        boolean busy = decision190.accept();
        var decision191 = BloodGate.Taming_eligible_decision2.observe(hidden);
        if (decision191.probe == 2) decision191 = decision191.observe(busy);
        if (decision191.probe == 3) decision191 = decision191.observe(WhistleCall.called(animal));
        boolean claimed = decision191.accept();
        if (!BloodRules.animal_target(hidden, busy, claimed, hidden || busy || claimed ? 0
                : animal.getLocation().distanceSquared(player.getLocation()), range)) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!AirMovementRoute.clear(this, eye, animal.getBoundingBox().getCenter().subtract(eye.toVector()), clearance))
            return false;
        boolean pet = animal instanceof Tameable;
        return BloodRules.gusts_truce(pet, tameable(), pet && owned(player, (Tameable) animal),
                animal instanceof Enemy, animal.getTarget() != null, animal instanceof Wolf wolf && wolf.isAngry());
    }

    static Taming calm(Entity entity) {
        return entity == null ? null : CALM.get(entity.getUniqueId());
    }

    boolean charging() { return calmedAt < 0; }

    @Override public void progress() {
        boolean maintained = CastChecks.maintain(this, true);
        int phase = BloodRules.animal_truce_tick(maintained && !charging() ? getRunningTicks() : 0,
                calmedAt, duration, maintained);
        if (phase == BloodRules.ANIMAL_OP_ABORT) { remove(); return; }
        if (phase != BloodRules.ANIMAL_OP_CHARGE) {
            if (!ordinary(this, animal) || animal instanceof Tameable pet && !owned(player, pet)) { remove(); return; }
            if (phase == BloodRules.ANIMAL_OP_QUIET) quiet();
            return;
        }
        boolean held = player.isSneaking();
        var decision192 = BloodGate.Taming_progress_decision1.observe(held);
        if (decision192.probe == 2) decision192 = decision192.observe(eligible());
        boolean valid = decision192.accept();
        long age = valid ? getRunningTicks() : 0;
        double[] pose = new double[5];
        int stage = BloodRules.animal_focus(BloodRules.ANIMAL_OP_TAME, held, valid, age, charge,
                valid ? animal.getHeight() : 0, valid ? animal.getWidth() : 0, pose);
        if (stage == BloodRules.ANIMAL_OP_ABORT) { remove(); return; }
        if ((stage & BloodRules.ANIMAL_OP_CHARGE) != 0) {
            Location center = animal.getBoundingBox().getCenter().toLocation(animal.getWorld());
            wisps.show(this, center, center.clone().add(0, pose[1], 0), pose[2], pose[0]);
            if ((stage & BloodRules.ANIMAL_OP_MARK) != 0) {
                double angle = pose[3];
                var point = animal.getLocation().add(Math.cos(angle) * .5, .8, Math.sin(angle) * .5);
                animal.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
                Location eye = player.getEyeLocation();
                eye.add(animal.getBoundingBox().getCenter().subtract(eye.toVector()).multiply(pose[0]));
                animal.getWorld().spawnParticle(Particle.CLOUD, eye, 1, .04, .04, .04, 0);
            }
            return;
        }
        wisps.clear();
        boolean tame = tameable();
        int action = BloodRules.animal_commit(BloodRules.ANIMAL_OP_ACTIVATE, tame, true, tame, false);
        if (action == BloodRules.ANIMAL_OP_EVENT) {
            var event = new EntityTameEvent(animal, player);
            Bukkit.getPluginManager().callEvent(event);
            var decision193 = BloodGate.Taming_progress_decision2.observe(event.isCancelled());
            if (decision193.probe == 2) decision193 = decision193.observe(CastChecks.active(this));
            if (decision193.probe == 3) decision193 = decision193.observe(tameable());
            if (decision193.probe == 4) decision193 = decision193.observe(eligible());
            valid = decision193.accept();
            action = BloodRules.animal_commit(action, tame, valid, valid, false);
        }
        if (action == BloodRules.ANIMAL_OP_PAY) {
            var decision194 = BloodGate.Taming_progress_decision3.observe(CastChecks.pay(this));
            if (decision194.probe == 2) decision194 = decision194.observe(eligible());
            valid = decision194.accept();
            action = BloodRules.animal_commit(action, tame, valid, valid && tameable(), isRemoved());
        }
        if (action == BloodRules.ANIMAL_OP_ABORT) { remove(); return; }
        if (action == BloodRules.ANIMAL_OP_ADOPT) {
            ((Tameable) animal).setOwner(player);
            if (animal instanceof Wolf wolf) wolf.setAngry(false);
            animal.setTarget(null);
        } else {
            previous = animal.getTarget();
            angry = animal instanceof Wolf wolf && wolf.isAngry();
            calmedAt = age;
            CALM.put(animal.getUniqueId(), this);
            if (angry) ((Wolf) animal).setAngry(false);
            quiet();
            var path = CompanionPath.of(animal);
            var liveBranch67 = BloodGate.Taming_progress_branch1.observe(path != null);
            if (liveBranch67.probe == 2) liveBranch67 = liveBranch67.observe(isRemoved());
            if (liveBranch67.accept()) path.stop();
        }
        bPlayer.addCooldown(this);
        if (isRemoved()) return;
        animal.getWorld().spawnParticle(Particle.END_ROD, animal.getLocation().add(0, 1, 0), 8, .4, .4, .4, 0);
        if (action == BloodRules.ANIMAL_OP_ADOPT) remove();
    }

    private void quiet() {
        if (animal instanceof Creeper creeper && creeper.getFuseTicks() > 0) creeper.setFuseTicks(0);
        if (animal.getTarget() != null) animal.setTarget(null);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        boolean release = animal != null && CALM.remove(animal.getUniqueId(), this);
        super.remove();
        wisps.clear();
        if (!release) return;
        boolean valid = animal.isValid();
        var decision195 = BloodGate.Taming_remove_decision1.observe(valid);
        if (decision195.probe == 2) decision195 = decision195.observe(animal.isDead());
        boolean dead = decision195.accept();
        var decision196 = BloodGate.Taming_remove_decision2.observe(valid);
        if (decision196.probe == 2) decision196 = decision196.observe(dead);
        if (decision196.probe == 3) decision196 = decision196.observe(calm(animal) != null);
        boolean claimed = decision196.accept();
        boolean pet = animal instanceof Tameable;
        int revert = BloodRules.animal_revert(release, valid, dead, claimed, pet,
                valid && !dead && !claimed && pet && owned(player, (Tameable) animal), angry);
        if (revert == BloodRules.ANIMAL_OP_ABORT) return;
        if (revert == BloodRules.ANIMAL_OP_RESTORE_ANGER && animal instanceof Wolf wolf) wolf.setAngry(true);
        var liveBranch68 = BloodGate.Taming_remove_branch1.observe(animal.getTarget() == null);
        if (liveBranch68.probe == 2) liveBranch68 = liveBranch68.observe(previous != null);
        if (liveBranch68.probe == 3) liveBranch68 = liveBranch68.observe(previous.isValid());
        if (liveBranch68.probe == 4) liveBranch68 = liveBranch68.observe(previous.isDead());
        if (liveBranch68.probe == 5) liveBranch68 = liveBranch68.observe(animal.getWorld() == previous.getWorld());
        if (liveBranch68.accept()) animal.setTarget(previous);
    }

    @Override public String getName() { return "Taming"; }
    @Override public Location getLocation() { return animal == null ? null : animal.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Taming.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Taming.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Taming.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Taming.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.Taming_consumesSustainedStamina.observe(charging()).accept(); }
}
