package com.projectsevenhavens.airbending;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.Comparator;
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
            range = Math.clamp(Wilds.number(this, "range", 24), 0, 48);
            arrival = Math.clamp(Wilds.number(this, "arrival", 3), 1, 8);
            charge = Math.clamp(Wilds.ticks(this, "charge", 20), 1, 200);
            duration = Math.clamp(Wilds.ticks(this, "duration", 300), 1, 1200);
            count = Math.clamp(Wilds.ticks(this, "animals", 12), 0, 24);
            if (count > 0 && range > 0) {
                focus = aimedCompanion();
                start(false);
                if (CastChecks.active(this)) ChatUtil.castStarted(this);
            }
        });
    }

    boolean charging() { return calledAt < 0; }

    static boolean called(Entity entity) { return CALLS.containsKey(entity.getUniqueId()); }

    boolean owns(Mob mob) { return CALLS.get(mob.getUniqueId()) == this && !isRemoved(); }

    private boolean eligible(Mob mob) {
        boolean species = switch (mob.getType()) {
            case COW, MOOSHROOM, PIG, SHEEP, CHICKEN, GOAT, RABBIT -> true;
            default -> mob instanceof Wolf wolf && Taming.owned(player, wolf)
                    || mob instanceof Cat cat && Taming.owned(player, cat);
        };
        return species && mob.getTarget() == null && Taming.calm(mob) == null && Taming.ordinary(this, mob);
    }

    private Mob aimedCompanion() {
        Location eye = GeneralMethods.getBendingEye(player);
        Mob closest = null;
        double nearest = range;
        for (Entity entity : player.getNearbyEntities(range, range, range)) {
            if (!(entity instanceof Mob pet) || !(pet instanceof Wolf || pet instanceof Cat)
                    || !Taming.owned(player, (Tameable) pet) || pet.isInvisible() || !player.canSee(pet)) continue;
            var hit = pet.getBoundingBox().rayTrace(eye.toVector(), eye.getDirection(), nearest);
            if (hit == null) continue;
            var path = hit.getHitPosition().subtract(eye.toVector());
            if (path.lengthSquared() < 1e-8 || !AirMovementRoute.clear(this, eye, path, .01)) continue;
            nearest = path.length();
            closest = pet;
        }
        return closest;
    }

    private boolean focusValid() {
        if (focus.isInvisible() || called(focus) || !eligible(focus)
                || focus.getLocation().distanceSquared(player.getLocation()) > range * range) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        return AirMovementRoute.clear(this, eye, focus.getBoundingBox().getCenter().subtract(eye.toVector()), .02);
    }

    private boolean summon() {
        Location center = player.getLocation();
        int remaining = Math.min(count, 256 - CALLS.size());
        if (remaining <= 0) return false;
        if (focus != null && (!focusValid() || focus.getLocation().distanceSquared(center) <= arrival * arrival)) return false;
        var candidates = focus != null ? List.of(focus) : player.getNearbyEntities(range, range, range).stream()
                .filter(Mob.class::isInstance).map(Mob.class::cast)
                .filter(mob -> mob.getLocation().distanceSquared(center) <= range * range && !called(mob) && eligible(mob))
                .sorted(Comparator.comparingDouble(mob -> mob.getLocation().distanceSquared(center)))
                .limit(remaining).toList();
        for (Mob mob : candidates) {
            var path = CompanionPath.of(mob);
            if (path == null || !eligible(mob) || CALLS.size() >= 256 || isRemoved()) continue;
            if (CALLS.putIfAbsent(mob.getUniqueId(), this) == null)
                pack.add(new Call(mob, path, mob instanceof Sittable pet && pet.isSitting()));
        }
        if (pack.isEmpty() || !CastChecks.pay(this)) return false;
        calledAt = getRunningTicks();
        source = player.getEyeLocation();
        bPlayer.addCooldown(this);
        if (!CastChecks.active(this)) return false;
        player.getWorld().playSound(player.getEyeLocation(), Sound.BLOCK_NOTE_BLOCK_FLUTE, 1, 1.8f);
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            Location point = player.getLocation().add(Math.cos(angle), 1, Math.sin(angle));
            player.getWorld().spawnParticle(Particle.CLOUD, point, 1, 0, 0, 0, 0);
        }
        return true;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, true)) { remove(); return; }
        if (charging()) {
            if (!player.isSneaking() || focus != null && !focusValid()) { remove(); return; }
            if (getRunningTicks() < charge) {
                double fraction = getRunningTicks() / (double) charge;
                var mouth = player.getEyeLocation();
                wisps.show(this, mouth, mouth.clone().add(mouth.getDirection().multiply(.7)).subtract(0, .2, 0),
                        .32 - .15 * fraction, fraction);
                if (getRunningTicks() % 4 == 0) {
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
        long age = getRunningTicks() - calledAt;
        Location destination = player.getLocation();
        if (age >= duration || !CastChecks.permitted(this, destination)) { remove(); return; }
        for (Call call : List.copyOf(pack)) {
            if (isRemoved()) return;
            var mob = call.mob;
            double distance = mob.getWorld() == destination.getWorld()
                    ? mob.getLocation().distanceSquared(destination) : Double.POSITIVE_INFINITY;
            if (distance <= arrival * arrival || distance > 64 * 64 || !eligible(mob)
                    || source.getWorld() != destination.getWorld()) { release(call); continue; }
            if (!heard.contains(mob)) {
                Location ears = mob.getEyeLocation();
                double reach = EffectTravel.reach(age, 2.5, range + 2);
                if (ears.distanceSquared(source) > reach * reach) {
                    if (reach >= range + 2) { release(call); continue; }
                    Location tip = EffectTravel.tip(source, ears, reach);
                    if (age > 0 && CastChecks.permitted(this, tip) && tip.getBlock().isPassable())
                        tip.getWorld().spawnParticle(Particle.CLOUD, tip, 1, .05, .02, .05, 0);
                    continue;
                }
                heard.add(mob);
                if (call.sitting) ((Sittable) mob).setSitting(false);
            }
            if (mob instanceof Sittable pet && pet.isSitting()) {
                release(call);
            } else if (age % 5 == 0 && owns(mob)) {
                call.path.walk(this, mob, destination);
            }
        }
        if (pack.isEmpty()) remove();
    }

    private void release(Call call) {
        Mob mob = call.mob;
        if (!pack.remove(call) || !CALLS.remove(mob.getUniqueId(), this) || charging() || !mob.isValid() || mob.isDead()) return;
        if (!heard.remove(mob)) return;
        call.path.stop();
        if (call.sitting && mob instanceof Sittable pet && !pet.isSitting()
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
    @Override public long getCooldown() { return Wilds.cooldown(this, 5000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return !charging(); }
}
