package com.projectsevenhavens.firebending;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A low, advancing ground front. Quenching one lane leaves its neighbors moving. */
public final class FireWave extends FlameCast implements ComboAbility, ContactFields.Receiver {
    private record Sample(int lane, Location point) {}
    private final List<Sample> front = new ArrayList<>();
    private final Set<Integer> quenched = new HashSet<>();
    private final Set<UUID> hit = new HashSet<>();
    private final Map<Block, TempBlock> flames = new HashMap<>();
    private final Vector forward, side;
    private final double range, height, damage;
    private final int width;
    private double distance;

    public FireWave(Player player) {
        super(player);
        forward = CastChecks.horizontal(player);
        side = new Vector(-forward.getZ(), 0, forward.getX());
        range = number("range", 16, .2, 48);
        height = number("height", 6, 1, 12);
        width = (int) number("width", 2, 0, 8);
        damage = number("damage", 3, 0, 1000);
        if (begin(false, this::grounded)) bPlayer.addCooldown(this);
    }

    private boolean grounded() {
        Location feet = player.getLocation();
        Location base = surface(feet, 0);
        if (base == null || !clear(feet.clone().add(0, .1, 0), base.clone().add(0, .2, 0))) return false;
        at = base;
        return true;
    }

    /** Follow a stair or a drop, without climbing a wall or jumping a gap. */
    private Location surface(Location point, int up) {
        for (int dy = up; dy >= -4; dy--) {
            Location check = point.clone().add(0, dy, 0);
            if (!BlockSource.loaded(check)) return null;
            Block floor = check.getBlock();
            if (floor.isPassable() && !wet(floor)) continue;
            if (!dryFloor(floor) || !CastChecks.permitted(this, check)) return null;
            Location base = point.clone();
            base.setY(floor.getY() + 1);
            return open(base) ? base : null;
        }
        return null;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !player.isSneaking() || !bPlayer.canCurrentlyBendWithWeapons()
                || getRunningTicks() > 100 || distance + .00001 >= range || !permitted(at)) {
            remove();
            return;
        }
        double advance = Math.min(.2, range - distance);
        Location next = surface(at.clone().add(forward.clone().multiply(advance)), 0);
        if (next == null || !crossing(at, next)) {
            remove();
            return;
        }
        at = next;
        distance += advance;
        front.clear();
        ContactFields.forget(this);
        double rise = height * Math.min(1, .2 + distance / 10);
        for (int lane = -width; lane <= width && !isRemoved(); lane++) {
            if (quenched.contains(lane)) continue;
            Location foot = at.clone().add(side.clone().multiply(lane));
            Location low = foot.clone().add(0, .2, 0);
            if (!open(low) || !clear(at.clone().add(0, .2, 0), low)) continue;
            for (int level = 0; level + .2 <= rise; level++) {
                Location point = low.clone().add(0, level, 0);
                if (!open(point) || level > 0 && !clear(point.clone().subtract(0, 1, 0), point)) break;
                if (reactAt(point, ElementalPart.FIRE_SHOT, forward)) {
                    if (level == 0) quenched.add(lane);
                    break;
                }
                front.add(new Sample(lane, point));
                if (getRunningTicks() % 2 == 0 || distance <= .2) {
                    playFirebendingParticles(point, 2, .15, .16, .15);
                    if ((lane + level + getRunningTicks()) % 3 == 0)
                        point.getWorld().spawnParticle(Particle.SMOKE, point, 1, .12, .12, .12, .01);
                }
                if (level == 0 && flames.size() < 256 && !flames.containsKey(foot.getBlock())) {
                    TempBlock lease = light(foot.getBlock(), 130);
                    if (lease != null) flames.put(foot.getBlock(), lease);
                }
            }
        }
        if (isRemoved()) return;
        if (front.isEmpty()) {
            remove();
            return;
        }
        if (getRunningTicks() % 10 == 0) playFirebendingSound(at);
        ContactFields.publish(this, getLocations(), .76);
        affect(rise);
    }

    private boolean crossing(Location from, Location to) {
        Location high = from.clone();
        high.setY(Math.max(from.getY(), to.getY()) + .2);
        Location across = to.clone();
        across.setY(high.getY());
        return clear(from.clone().add(0, .2, 0), high) && clear(high, across)
                && clear(across, to.clone().add(0, .2, 0));
    }

    private void affect(double rise) {
        int seen = 0;
        for (var entity : at.getWorld().getNearbyEntities(at, width + 1, rise + 1, width + 1)) {
            if (isRemoved() || ++seen > 128) break;
            if (!(entity instanceof LivingEntity target) || target == player || hit.contains(target.getUniqueId())) continue;
            Location before = target.getLocation();
            if (front.stream().noneMatch(p -> ProjectileContact.touches(p.point, p.point, .5, target.getBoundingBox())
                    && reachable(p.point, target))) continue;
            if (!DamageHandler.damageEntityConfirmed(target, damage, this)) continue;
            hit.add(target.getUniqueId());
            if (!CastChecks.active(this) || !Wilds.hostile(this, target) || !target.getLocation().equals(before)) continue;
            FireDamageTimer.ignite(this, target, 60);
            if (Wilds.hostile(this, target) && target.getLocation().equals(before))
                CastChecks.move(this, target, forward.clone().multiply(.65));
        }
    }

    private Sample nearest(Location point) {
        Sample nearest = null;
        double best = .76 * .76;
        for (Sample sample : front) {
            double d = point.distanceSquared(sample.point);
            if (d <= best) {
                best = d;
                nearest = sample;
            }
        }
        return nearest;
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        Sample sample = nearest(where);
        return (reaction == Reaction.FIRE_ABSORPTION || reaction == Reaction.WATER_EXTINGUISHES_FIRE
                || reaction == Reaction.AIR_EXTINGUISHES_FIRE) && sample != null && open(sample.point);
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        Sample sample = nearest(where);
        if (sample == null || !quenched.add(sample.lane)) return false;
        front.removeIf(p -> p.lane == sample.lane);
        if (reaction == Reaction.WATER_EXTINGUISHES_FIRE)
            where.getWorld().spawnParticle(Particle.CLOUD, where, 6, .2, .2, .2, .02);
        if (front.isEmpty()) remove();
        else ContactFields.publish(this, getLocations(), .76);
        return true;
    }

    @Override public void remove() {
        if (isRemoved()) return;
        for (TempBlock lease : flames.values())
            if (!lease.isReverted()) lease.setRevertTime(1500);
        flames.clear();
        front.clear();
        super.remove();
    }

    @Override public String getName() { return "FireWave"; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 4000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public List<Location> getLocations() { return front.stream().map(p -> p.point.clone()).toList(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FLAME; }
    @Override public Object createNewComboInstance(Player player) { return new FireWave(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
