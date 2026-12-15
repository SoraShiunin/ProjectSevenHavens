package com.projectsevenhavens.firebending;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** Each breath extends the visible cone. A body crossing multiple samples receives one pulse. */
public final class FlameBreath extends FlameCast implements ComboAbility {
    private static final int[] RAINBOW = {0xff0900, 0xff7f00, 0xffef00, 0x00f11d, 0x00ffff, 0x0079ff, 0xa800ff};
    private record Sample(Location point, double radius) {}
    private final Map<UUID, Long> nextHit = new HashMap<>();
    private final Map<Block, TempBlock> fire = new HashMap<>();
    private final List<Sample> stream = new ArrayList<>();
    private final double range, speed, damage;
    private final int duration, interval, burn;
    private final boolean ground, rainbow;
    private double reach;

    public FlameBreath(Player player) {
        super(player);
        range = number("range", 10, .1, 32);
        speed = number("speed", .65, .1, 3);
        damage = number("damage", 1, 0, 1000);
        duration = Math.clamp(Wilds.ticks(this, "duration", 80), 1, 1200);
        interval = Math.max(1, Wilds.ticks(this, "hit-interval", 10));
        burn = Wilds.flag(this, "burn-entities", true) ? Math.min(1190, Wilds.ticks(this, "fire-ticks", 30)) + 10 : 0;
        ground = Wilds.flag(this, "burn-ground", true);
        rainbow = Wilds.flag(this, "rainbow", false) && player.hasPermission("bending.ability.FlameBreath.rainbow");
        begin(false, () -> open(GeneralMethods.getBendingEye(player)));
    }

    @Override public void progress() {
        Location eye = GeneralMethods.getBendingEye(player);
        if (!CastChecks.maintain(this, false) || !player.isSneaking() || !bPlayer.canCurrentlyBendWithWeapons()
                || getRunningTicks() > duration || !open(eye)) {
            remove();
            return;
        }
        stream.clear();
        fire.values().removeIf(TempBlock::isReverted);
        at = eye;
        Vector direction = eye.getDirection();
        reach = Math.min(range, reach + speed);
        int points = Math.clamp((int) Math.ceil(reach / speed), 1, 48);
        Particle.DustOptions color = rainbow && player.hasPermission("bending.ability.FlameBreath.rainbow")
                ? new Particle.DustOptions(Color.fromRGB(RAINBOW[(int) (getRunningTicks() / 8 % RAINBOW.length)]), .7f) : null;
        for (int i = 1; i <= points && !isRemoved(); i++) {
            double distance = reach * i / points;
            Location sample = eye.clone().add(direction.clone().multiply(distance));
            if (!advance(sample)) break;
            double radius = Math.max(.1, .25 * (distance - speed));
            stream.add(new Sample(sample, radius));
            int particles = Math.clamp((int) Math.ceil(distance), 1, 6);
            double spread = radius * .4;
            if (color == null) playFirebendingParticles(sample, particles, spread, spread, spread);
            else sample.getWorld().spawnParticle(Particle.DUST, sample, particles, spread, spread, spread, 0, color);
            if (ground && distance >= range / 2 && fire.size() < 128) {
                Block cell = sample.getBlock();
                if (cell.getType().isAir() && !fire.containsKey(cell)) {
                    TempBlock lease = light(cell, 60);
                    if (lease != null) fire.put(cell, lease);
                }
            }
        }
        if (isRemoved() || stream.isEmpty()) return;
        if (getRunningTicks() % 6 == 0) playFirebendingSound(at);
        affect(eye);
    }

    private boolean advance(Location sample) {
        Location start = at;
        Vector delta = sample.toVector().subtract(at.toVector());
        int count = Math.max(1, (int) Math.ceil(delta.length() / .2));
        for (int i = 1; i <= count; i++) {
            Location next = start.clone().add(delta.clone().multiply(i / (double) count));
            if (step(at, next, ElementalPart.FIRE_SHOT) != Step.OPEN) return false;
            at = next;
        }
        return true;
    }

    private void affect(Location eye) {
        var bounds = BoundingBox.of(eye, at).expand(stream.getLast().radius);
        long age = getRunningTicks();
        nextHit.values().removeIf(next -> next <= age);
        int seen = 0;
        for (var entity : eye.getWorld().getNearbyEntities(bounds)) {
            if (++seen > 128 || isRemoved() || nextHit.size() >= 256) break;
            if (!(entity instanceof LivingEntity target) || target == player || nextHit.containsKey(target.getUniqueId())) continue;
            var body = target.getBoundingBox();
            if (stream.stream().noneMatch(p -> ProjectileContact.overlapsSphere(p.point, p.radius, body)
                    && reachable(p.point, target))) continue;
            Location before = target.getLocation();
            if (!DamageHandler.damageEntityConfirmed(target, damage, this)) continue;
            nextHit.put(target.getUniqueId(), age + interval);
            if (burn > 0 && CastChecks.active(this) && before.equals(target.getLocation()) && Wilds.hostile(this, target))
                FireDamageTimer.ignite(this, target, burn);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        stream.clear();
        fire.clear(); // The individual ground flames retain their 60-tick leases.
        super.remove();
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "FlameBreath"; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 1000); }
    @Override public List<Location> getLocations() { return stream.stream().map(p -> p.point.clone()).toList(); }
    @Override public ElementalPart elementAt(Location point) { return ElementalPart.FIRE_SHOT; }
    @Override public Object createNewComboInstance(Player player) { return new FlameBreath(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
}
