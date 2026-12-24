package com.projectsevenhavens.firebending;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.Comparator;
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
    private static final List<Offset> SEARCH = search();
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
    private boolean drawing;
    private final List<Location> embers = new ArrayList<>();
    private final Set<UUID> hit = new HashSet<>();

    public Backdraft(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!Reaction.FIRE_ABSORPTION.enabled()) return;
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 4500));
            chargeTicks = FieryCalm.chargeTicks(this, CastChecks.ticks(CONFIG + "ChargeTime", 250, 40), 4, 40);
            duration = CastChecks.ticks(CONFIG + "Duration", 3000, 200) + chargeTicks;
            cap = Math.clamp(getConfig().getInt(CONFIG + "MaxCharges", 5), 1, 12);
            radius = CastChecks.number(CONFIG + "Radius", 4, 1, 6);
            range = CastChecks.number(CONFIG + "Range", 12, 1, 24);
            baseDamage = CastChecks.number(CONFIG + "Damage", 2, 0, 100);
            extra = CastChecks.number(CONFIG + "DamagePerCharge", .8, 0, 20);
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
        List<Offset> positions = new ArrayList<>();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = -6; y <= 6; y++) {
            int d = x*x + y*y + z*z;
            if (d <= 49) positions.add(new Offset(x,y,z,d));
        }
        positions.sort(Comparator.comparingInt(Offset::squared));
        return List.copyOf(positions);
    }

    private void charge() {
        center = player.getLocation().add(0,1,0);
        if (!CastChecks.permitted(this, center)) { remove(); return; }
        radius = Math.clamp(radius, 1, 6);
        double reach = Math.max(.55, EffectTravel.reach(getRunningTicks(), 1.25, radius));
        if (charges < cap && Reaction.FIRE_ABSORPTION.enabled()) {
            ContactFields.publish(this, List.of(center), reach);
            if (!drawing) {
                drawing = true;
                try {
                    // Consume on contact, including the first frame. Only converting captured heat takes time.
                    drawFlames(reach);
                    while (absorbing() && charges < cap) {
                        Location flame = ContactFields.draw(this, center, reach, ElementalPart.ABSORB);
                        if (flame == null || !absorbing()) break;
                        store(flame);
                    }
                } finally { drawing = false; }
            }
        }
        if (isRemoved()) return;
        for (int n = 0; n < Math.max(charges, 1); n++) {
            double theta = getRunningTicks() * .28 + Math.PI * 2 * n / Math.max(charges, 1);
            Location point = center.clone().add(.65 * Math.cos(theta), .22 * Math.sin(theta * 2), .65 * Math.sin(theta));
            if (charges > 0) playFirebendingParticles(point, 2, .08,.08,.08);
            else point.getWorld().spawnParticle(Particle.SMOKE, point, 1, .06,.06,.06,.01);
        }
    }

    private void drawFlames(double reach) {
        double limit = (reach + 1) * (reach + 1);
        Location cell = center.getBlock().getLocation().add(.5, .5, .5);
        for (Offset d : SEARCH) {
            if (d.squared > limit || charges >= cap || !absorbing()) break;
            Location at = cell.clone().add(d.x, d.y, d.z);
            if (!BlockSource.loaded(at) || !isFire(at.getBlock())) continue;
            Vector ray = at.toVector().subtract(center.toVector());
            // A flame at the perimeter still reaches the reserve when its near face is inside the sphere.
            double dx = Math.max(0, Math.abs(ray.getX()) - .5);
            double dy = Math.max(0, Math.abs(ray.getY()) - .5);
            double dz = Math.max(0, Math.abs(ray.getZ()) - .5);
            if (dx * dx + dy * dy + dz * dz > reach * reach) continue;
            if (ray.lengthSquared() > .001 && !BlockSource.clearAim(center, ray.clone().normalize(), ray.length(), null)) continue;
            if (TerrainReactions.consumeFlame(this, at.getBlock(), Reaction.FIRE_ABSORPTION) && absorbing()) store(at);
        }
    }

    private void store(Location at) {
        charges++;
        readyAt = getRunningTicks() + chargeTicks;
        embers.add(at.clone());
        playFirebendingParticles(at, 2, .04, .04, .04);
        if (soundTick != getRunningTicks()) {
            soundTick = getRunningTicks();
            center.getWorld().playSound(center, Sound.ITEM_FIRECHARGE_USE, .45f, 1.1f + charges * .06f);
        }
        if (charges >= cap) ContactFields.forget(this);
    }

    @Override public boolean accepts(Reaction reaction, CoreAbility source, Location where) {
        return reaction == Reaction.FIRE_ABSORPTION && absorbing() && !drawing && charges < cap
                && getRunningTicks() < duration && CastChecks.maintain(this, true) && CastChecks.bound(this, slot);
    }

    @Override public boolean receive(Reaction reaction, CoreAbility source, Location where) {
        if (!absorbing() || charges >= cap) return false;
        store(where);
        return true;
    }

    public void release() {
        if (!absorbing() || drawing) return;
        ContactFields.forget(this);
        if (charges == 0 || !CastChecks.maintain(this, true) || !CastChecks.bound(this, slot)) { remove(); return; }
        direction = GeneralMethods.getBendingEye(player).getDirection().normalize();
        if (getRunningTicks() >= readyAt) ignite();
    }

    private void ignite() {
        origin = GeneralMethods.getBendingEye(player);
        if (!CastChecks.permitted(this, origin)) { remove(); return; }
        center = origin.clone();
        playFirebendingSound(origin);
        ExplosionDebris.burst(this, origin, getFireType() == Material.SOUL_FIRE ? Material.SEA_LANTERN : Material.MAGMA_BLOCK);
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, absorbing()) || !CastChecks.permitted(this, center)) { remove(); return; }
        if (!embers.isEmpty()) {
            Location hand = player.getLocation().add(0, 1, 0);
            for (int i = embers.size() - 1; i >= 0; i--) {
                Location from = embers.get(i);
                if (from.getWorld() != hand.getWorld()) { remove(); return; }
                Location next = EffectTravel.tip(from, hand, 1.6);
                if (!CastChecks.permitted(this, next)) { embers.remove(i); continue; }
                playFirebendingParticles(next, 2, .04, .04, .04);
                if (next.distanceSquared(hand) < .001) embers.remove(i);
                else embers.set(i, next);
            }
        }
        if (absorbing()) {
            if (!CastChecks.bound(this, slot) || getRunningTicks() >= duration || !player.isSneaking()) { remove(); return; }
            charge();
            return;
        }
        if (origin == null) {
            // Keep the release direction even when Shift is let go during the final intake.
            if (getRunningTicks() < readyAt) {
                center = player.getLocation().add(0, 1, 0);
                if (!CastChecks.permitted(this, center)) { remove(); return; }
                playFirebendingParticles(center.clone().add(direction.clone().multiply(.55)), 4, .11,.11,.11);
                return;
            }
            ignite();
            if (isRemoved()) return;
        }
        double step = Math.min(1.25, Math.clamp(range, 1, 24) - distance);
        if (step <= .001) { remove(); return; }
        int samples = (int) Math.ceil(step / .2);
        for (int i = 0; i < samples; i++) {
            Location next = center.clone().add(direction.clone().multiply(step / samples));
            if (!CastChecks.permitted(this, next) || AirShield.blocksAttack(this, center, next)
                    || FireShield.isWithinShield(next, player) || BlockSource.liquidStopsFire(next.getBlock()) || isRemoved()) { remove(); return; }
            if (!next.getBlock().isPassable()) {
                TerrainReactions.touch(this, next, ElementalPart.FIRE_SHOT);
                remove();
                return;
            }
            if (ContactFields.intercept(this, next, ElementalPart.FIRE_SHOT, direction) || isRemoved()) { remove(); return; }
            center = next;
            distance += step / samples;
        }
        double width = .55 + distance * .125;
        playFirebendingParticles(center, 16 + charges * 3, width * .54, width * .38, width * .54);
        int budget = 64;
        for (var entity : center.getWorld().getNearbyEntities(center, width, width, width, LivingEntity.class::isInstance)) {
            if (isRemoved() || --budget < 0) return;
            if (!(entity instanceof LivingEntity living) || hit.contains(living.getUniqueId()) || !canAffectTarget(this, living)) continue;
            Vector ray = living.getBoundingBox().getCenter().subtract(origin.toVector());
            if (ray.dot(direction) <= 0 || !BlockSource.clearAim(origin, ray.clone().normalize(), ray.length(), null)
                    || AirShield.blocksAttack(this, origin, living.getEyeLocation()) || isRemoved()) continue;
            hit.add(living.getUniqueId());
            DamageHandler.damageEntityConfirmed(living, Math.clamp(baseDamage + charges * extra, 0, 100), this);
        }
    }

    public boolean absorbing() { return direction == null && !isRemoved(); }
    public int getCharges() { return charges; }
    public int ownerSlot() { return slot; }
    @Override public boolean consumesSustainedStamina() { return absorbing(); }
    @Override public ElementalPart elementAt(Location point) { return absorbing() ? ElementalPart.ABSORB : origin == null ? ElementalPart.NONE : ElementalPart.FIRE_SHOT; }
    @Override public String getName() { return "Backdraft"; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return origin != null && !isRemoved(); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
