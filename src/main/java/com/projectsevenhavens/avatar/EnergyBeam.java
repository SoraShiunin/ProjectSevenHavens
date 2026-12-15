package com.projectsevenhavens.avatar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.BeamBend;
import com.projectsevenhavens.interaction.BeamRope;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Turns travel down the anchored braid. The selected hue advances one block per tick. */
public final class EnergyBeam extends AvatarAbility {
    private enum Hue {
        BLUE(Material.BLUE_CONCRETE, 0x0111ff), GREEN(Material.GREEN_CONCRETE, 0x229965),
        ORANGE(Material.ORANGE_CONCRETE, 0xffa500), BLACK(Material.BLACK_CONCRETE, 0x000000),
        RED(Material.RED_CONCRETE, 0xff5252), PURPLE(Material.PURPLE_CONCRETE, 0xc606ff),
        YELLOW(Material.YELLOW_CONCRETE, 0xc6c600), WHITE(Material.WHITE_CONCRETE, 0xffffff),
        INDIGO(Material.BLUE_TERRACOTTA, 0x0a0082), BROWN(Material.BROWN_CONCRETE, 0xd2691e),
        PINK(Material.PINK_CONCRETE, 0xe77aea), AQUA(Material.LIGHT_BLUE_CONCRETE, 0x00ffff),
        GRAY(Material.GRAY_CONCRETE, 0x647687), RAINBOW(Material.MAGENTA_CONCRETE, 0xabcdef);

        final Material material;
        final Particle.DustOptions dust;
        Hue(Material material, int rgb) {
            this.material = material;
            dust = new Particle.DustOptions(Color.fromRGB(rgb), .72f);
        }
    }

    private static final Hue[] HUES = Hue.values();
    private static final Hue[] SPECTRUM = { Hue.RED, Hue.ORANGE, Hue.YELLOW, Hue.GREEN, Hue.AQUA, Hue.BLUE, Hue.PURPLE };
    private static final Map<UUID, Hue> SELECTED = new HashMap<>();
    private static final double RADIUS = .18;
    private static final int MAX_RANGE = 64;

    private static final class Pulse {
        final Location from;
        final Vector direction;
        final Hue hue;
        Location head;
        double distance;
        boolean stopped;

        Pulse(Location origin, Vector direction, Hue hue) {
            this.head = origin;
            this.from = origin;
            this.direction = direction;
            this.hue = hue;
        }
    }

    private final List<Pulse> pulses = new ArrayList<>();
    private final Set<UUID> affected = new HashSet<>();
    private final Map<Integer, Long> clashChecks = new HashMap<>();
    private final BeamBend bend = new BeamBend();
    private final BeamRope visuals = new BeamRope(this, MAX_RANGE);
    private long sampledTick = -1;
    private Location previousImpact;
    private long nextChips;
    private World world;
    private Hue selected;
    private double range, damage;
    private int duration, slot;
    private long cooldown;
    private boolean paid, effects, closing;

    public EnergyBeam(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = player.getInventory().getHeldItemSlot() + 1;
            if (!bPlayer.hasElement(Element.AVATAR) || !CastChecks.permitted(this, origin())) return;
            selected = SELECTED.getOrDefault(player.getUniqueId(), Hue.BLUE);
            range = Math.clamp(AvatarState.referenceValue(bPlayer, "range", Wilds.number(this, "range", 10)), .1, MAX_RANGE);
            damage = Math.clamp(AvatarState.referenceValue(bPlayer, "damage", Wilds.number(this, "damage", 3)), 0, 100);
            duration = Math.clamp(Math.round(AvatarState.referenceValue(bPlayer, "duration", Wilds.ticks(this, "duration", 200))), 1, 1200);
            cooldown = Math.round(AvatarState.referenceValue(bPlayer, "cooldown", Wilds.cooldown(this, 30000)));
            effects = Wilds.flag(this, "color-effects", true);
            start(false);
            if (!CastChecks.active(this) || player.getWorld() != world || !bPlayer.hasElement(Element.AVATAR)
                    || !CastChecks.bound(this, slot) || !CastChecks.permitted(this, origin()) || !CastChecks.pay(this)) {
                remove();
                return;
            }
            paid = true;
        });
    }

    static void forget(Player player) { SELECTED.remove(player.getUniqueId()); }
    static void forgetColors() { SELECTED.clear(); }

    private Location origin() {
        return player.getLocation().add(0, Math.min(1, player.getHeight() * .75), 0);
    }

    private boolean channeling() {
        return paid && !closing && player.isSneaking() && player.getWorld() == world
                && getRunningTicks() < duration && bPlayer.hasElement(Element.AVATAR)
                && CastChecks.bound(this, slot) && CastChecks.maintain(this, true);
    }

    void cycle() {
        if (!channeling()) return;
        selected = HUES[(selected.ordinal() + 1) % HUES.length];
        SELECTED.put(player.getUniqueId(), selected);
        ChatUtil.sendActionBar(Element.AVATAR.getColor() + "EnergyBeam " + selected.name().charAt(0)
                + selected.name().substring(1).toLowerCase(Locale.ROOT), player);
    }

    @Override public void progress() {
        if (!channeling()) { remove(); return; }
        if (sampledTick == getCurrentTick()) return;
        Location origin = origin();
        Vector look = GeneralMethods.getBendingEye(player).getDirection();
        if (!CastChecks.permitted(this, origin) || !Double.isFinite(look.lengthSquared()) || look.lengthSquared() < .001) {
            remove();
            return;
        }
        affected.clear();
        clashChecks.values().removeIf(tick -> tick != getCurrentTick());
        // Only hues travel from the previous frame. Rebuild the arc from the moving
        // emitter, so each visible span and its collision sweep share both endpoints.
        var previous = List.copyOf(pulses);
        pulses.clear();
        sampledTick = getCurrentTick();
        bend.sample(look);
        int count = Math.min(previous.size() + 1, (int) Math.ceil(range));
        Location cursor = origin;
        for (int i = 0; i < count; i++) {
            Vector tangent = bend.direction(i / (double) Math.max(1, count - 1));
            var pulse = new Pulse(cursor, tangent, i == 0 ? selected : previous.get(i - 1).hue);
            pulse.distance = i;
            if (!advance(pulse)) break;
            if (isRemoved()) return;
            pulses.add(pulse);
            if (pulse.stopped) break;
            cursor = pulse.head;
        }
        if (isRemoved()) return;
        visuals.begin(pulses.size(), i -> i == 0 ? pulses.getFirst().from : pulses.get(i - 1).head, i -> RADIUS);
        try {
            int index = 0;
            for (Pulse pulse : List.copyOf(pulses)) {
                if (isRemoved()) return;
                draw(pulse, index++);
            }
        } finally {
            visuals.end();
        }
        if (!pulses.isEmpty() && getRunningTicks() % 16 == 1)
            world.playSound(origin, Sound.ENTITY_WITHER_AMBIENT, .2f, .7f);
    }

    private boolean advance(Pulse pulse) {
        double travel = Math.min(1, range - pulse.distance);
        if (travel < .000001 || !CastChecks.permitted(this, pulse.from)
                || !GeneralMethods.projectileClear(pulse.from, RADIUS)) return false;
        boolean hitWall = false;
        int steps = (int) Math.ceil(travel / .15);
        for (int step = 1; step <= steps; step++) {
            double stride = travel * step / steps;
            Location next = pulse.from.clone().add(pulse.direction.getX() * stride,
                    pulse.direction.getY() * stride, pulse.direction.getZ() * stride);
            if (!CastChecks.permitted(this, next) || AirShield.blocksAttack(this, pulse.head, next)) {
                pulse.stopped = true;
                break;
            }
            if (GeneralMethods.crossesClosedCorner(pulse.head, next) || !GeneralMethods.projectileClear(next, RADIUS)) {
                hitWall = true;
                pulse.stopped = true;
                break;
            }
            if (effects && (pulse.hue == Hue.ORANGE || pulse.hue == Hue.RAINBOW)
                    && reactAt(next, ElementalPart.FLAME, pulse.direction)) {
                pulse.stopped = true;
                break;
            }
            pulse.head = next;
        }
        if (isRemoved()) return false;
        // A partial stride still has an exposed segment on the near side of the obstruction.
        if (pulse.from != pulse.head) {
            pulse.distance += pulse.stopped ? pulse.from.distance(pulse.head) : travel;
            if (clash(pulse) || isRemoved()) return false;
            for (var entity : ProjectileContact.between(this, pulse.from, pulse.head, RADIUS)) {
                if (!(entity instanceof LivingEntity target) || target == player || affected.contains(target.getUniqueId())) continue;
                Location touch = entry(pulse, target);
                if (touch != null && contact(pulse, target, touch)) {
                    if (isRemoved()) return false;
                    pulse.head = touch;
                    pulse.stopped = true;
                    impact(pulse);
                    return pulse.from.distanceSquared(touch) > 1e-8 && !isRemoved();
                }
                if (isRemoved()) return false;
            }
        }
        if (hitWall) {
            if (effects && pulse.hue == Hue.BROWN)
                AvatarContact.push(this, pulse.head, player, pulse.head.toVector().subtract(player.getLocation().toVector()).multiply(.2));
            if (!isRemoved()) impact(pulse);
        }
        return pulse.from != pulse.head && !isRemoved();
    }

    private void impact(Pulse pulse) {
        if (previousImpact != null && getCurrentTick() < nextChips && previousImpact.distanceSquared(pulse.head) < 1) return;
        previousImpact = pulse.head.clone();
        nextChips = getCurrentTick() + 6;
        ExplosionDebris.burst(this, pulse.head, pulse.hue.material);
    }

    private boolean supportAllowed(Pulse pulse, LivingEntity target) {
        return CastChecks.active(this) && target.isValid() && !target.isDead() && !target.hasMetadata("BendingImmunity")
                && target.getWorld() == world && player.getWorld() == world && CastChecks.permitted(this, target.getLocation())
                && (target == player || touching(pulse, target))
                && (!(target instanceof Player other) || other.isOnline() && player.canSee(other)
                && !RegionProtection.isRegionProtected(other, target.getLocation(), this));
    }

    private static Location entry(Pulse pulse, LivingEntity target) {
        double d2 = ProjectileContact.entryDistanceSquared(pulse.from, pulse.head, RADIUS, target.getBoundingBox());
        return Double.isFinite(d2) ? pulse.from.clone().add(pulse.direction.clone().multiply(Math.sqrt(d2))) : null;
    }

    private boolean touching(Pulse pulse, LivingEntity target) {
        if (closing || isRemoved()) return false;
        // Recheck after cancellable hooks at the body's actual contact, even around a corner.
        Location point = entry(pulse, target);
        return point != null && AvatarContact.visible(this, point, target);
    }

    private void heal(Pulse pulse, LivingEntity target, double amount) {
        var max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || !supportAllowed(pulse, target)) return;
        double offered = Math.min(amount, max.getValue() - target.getHealth());
        if (offered <= 0) return;
        var event = new EntityRegainHealthEvent(target, offered, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !Double.isFinite(event.getAmount()) || event.getAmount() <= 0 || !supportAllowed(pulse, target)) return;
        max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) target.setHealth(Math.min(max.getValue(), target.getHealth() + event.getAmount()));
    }

    private boolean contact(Pulse pulse, LivingEntity target, Location touch) {
        Hue hue = effects ? pulse.hue : Hue.BLUE;
        if (hue == Hue.GREEN || hue == Hue.PINK || hue == Hue.GRAY) {
            if (!supportAllowed(pulse, target)) return false;
            affected.add(target.getUniqueId());
            if (hue == Hue.GREEN) heal(pulse, target, 8);
            else if (hue == Hue.GRAY) target.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 30, 2));
            else world.spawnParticle(Particle.HEART, target.getBoundingBox().getCenter().toLocation(world), 4, .4, .4, .4, .01);
            return false;
        }
        if (!Wilds.hostile(this, target) || !touching(pulse, target)) return false;
        affected.add(target.getUniqueId());
        boolean rainbow = hue == Hue.RAINBOW;
        boolean rapid = rainbow || hue == Hue.RED;
        boolean damages = rapid || hue == Hue.BLUE || hue == Hue.ORANGE || hue == Hue.BLACK;
        if (damages) {
            boolean hit = rapid ? DamageHandler.rapidDamage(target, damage, this)
                    : DamageHandler.damageEntityConfirmed(target, damage, this);
            if (!hit || isRemoved()) return false;
            if (hue == Hue.BLACK || rainbow) heal(pulse, player, Math.min(20, 4 << Math.clamp(Math.round(damage) - 1, 0, 3)));
            if (!Wilds.hostile(this, target) || !touching(pulse, target)) return true;
            if (hue == Hue.ORANGE || rainbow) FireDamageTimer.ignite(this, target, 90);
        }
        if (hue == Hue.PURPLE || rainbow) {
            effect(pulse, target, PotionEffectType.SLOWNESS, 30, 1);
            effect(pulse, target, PotionEffectType.NAUSEA, 30, 1);
            effect(pulse, target, PotionEffectType.GLOWING, 80, 1);
        }
        if ((hue == Hue.YELLOW || rainbow) && AvatarContact.movable(target)) effect(pulse, target, PotionEffectType.LEVITATION, 80, 9);
        if (hue == Hue.INDIGO) {
            effect(pulse, target, PotionEffectType.BLINDNESS, 80, 6);
            effect(pulse, target, PotionEffectType.WITHER, 80, 2);
        }
        if (hue == Hue.AQUA && AvatarContact.movable(target)) target.setRemainingAir(Math.max(-20, target.getRemainingAir() - 1));
        if (hue == Hue.WHITE) AvatarContact.push(this, touch, target,
                pulse.head.toVector().subtract(target.getLocation().toVector()).multiply(.5));
        if (rainbow && touching(pulse, target)) AvatarContact.push(this, touch, target, pulse.direction.clone().multiply(3));
        return damages || hue == Hue.WHITE;
    }

    private void effect(Pulse pulse, LivingEntity target, PotionEffectType type, int ticks, int power) {
        if (Wilds.hostile(this, target) && touching(pulse, target)) target.addPotionEffect(new PotionEffect(type, ticks, power));
    }

    private boolean opposed(EnergyBeam other, Location at) {
        return !closing && !other.closing && CastChecks.active(this) && CastChecks.active(other)
                && other.world == world && player.isSneaking() && other.player.isSneaking()
                && Wilds.hostile(this, other.player) && Wilds.hostile(other, player)
                && CastChecks.permitted(this, at) && CastChecks.permitted(other, at)
                && !AirShield.blocksAttack(this, at) && !AirShield.blocksAttack(other, at);
    }

    private boolean clash(Pulse pulse) {
        for (EnergyBeam other : getAbilities(EnergyBeam.class)) {
            if (other == this || other.world != world || other.closing || other.isRemoved()
                    || clashChecks.getOrDefault(other.getId(), -1L) == getCurrentTick()) continue;
            // Even with a stationary emitter the bend keeps moving. The later
            // channel resolves the pair against this tick's swept spans only.
            if (other.sampledTick != getCurrentTick() || other.pulses.isEmpty() || other.player.getWorld() != world
                    || other.pulses.getFirst().from.distanceSquared(other.origin()) > .0001
                    || other.pulses.getFirst().direction.dot(GeneralMethods.getBendingEye(other.player).getDirection()) < .99999)
                continue;
            for (Pulse incoming : List.copyOf(other.pulses)) {
                if (pulse.head.distanceSquared(incoming.head) > 6) continue;
                Location point = intersection(pulse, incoming);
                if (point == null || !opposed(other, point) || !GeneralMethods.projectileClear(world, point.toVector(), .01)) continue;
                clashChecks.put(other.getId(), getCurrentTick());
                other.clashChecks.put(getId(), getCurrentTick());
                var event = new AbilityCollisionEvent(new Collision(this, other, true, true, point.clone(), point.clone()));
                Bukkit.getPluginManager().callEvent(event);
                var result = event.getCollision();
                if (event.isCancelled() || result == null || result.getAbilityFirst() != this
                        || result.getAbilitySecond() != other || !result.isRemovingFirst() || !result.isRemovingSecond()
                        || !opposed(other, point) || !channeling() || !other.channeling()
                        || !GeneralMethods.projectileClear(world, point.toVector(), .01)) return false;
                other.remove();
                if (!isRemoved()) {
                    try { burst(point); } finally { remove(); }
                }
                return true;
            }
        }
        return false;
    }

    /** Closest points on the two finite visible segments. Opposite parallel paths also meet. */
    private static Location intersection(Pulse first, Pulse second) {
        Vector a = first.from.toVector(), b = second.from.toVector();
        Vector u = first.head.toVector().subtract(a), v = second.head.toVector().subtract(b);
        Vector w = a.clone().subtract(b);
        double uu = u.dot(u), vv = v.dot(v), uv = u.dot(v), uw = u.dot(w), vw = v.dot(w);
        if (uu < 1e-10 || vv < 1e-10) return null;
        double determinant = uu * vv - uv * uv;
        double t = determinant < 1e-10 ? 0 : Math.clamp((uv * vw - vv * uw) / determinant, 0, 1);
        double s = Math.clamp((t * uv + vw) / vv, 0, 1);
        t = Math.clamp((s * uv - uw) / uu, 0, 1);
        a.add(u.multiply(t));
        b.add(v.multiply(s));
        return a.distanceSquared(b) > 4 * RADIUS * RADIUS ? null : a.midpoint(b).toLocation(first.head.getWorld());
    }

    private void burst(Location point) {
        ExplosionDebris.burst(this, point, selected.material);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, point, 1);
        world.playSound(point, Sound.ENTITY_GENERIC_EXPLODE, .8f, 1);
        for (var entity : world.getNearbyEntities(point, 4, 4, 4, GeneralMethods.getLivingEntityFilter())) {
            if (isRemoved()) return;
            if (!(entity instanceof LivingEntity target) || !ProjectileContact.overlapsSphere(point, 4, target.getBoundingBox())
                    || !AvatarContact.visible(this, point, target) || target != player && !Wilds.hostile(this, target)) continue;
            // The clash is a separate explosion shared by the two opposing channels.
            if (target == player ? DamageHandler.damageSelf(this, damage, false)
                    : DamageHandler.damageEntityConfirmed(target, damage, this))
                AvatarContact.push(this, point, target, target.getLocation().add(0, .75, 0).toVector().subtract(point.toVector()).multiply(3.5));
        }
    }

    private void draw(Pulse pulse, int index) {
        Hue shown = pulse.hue != Hue.RAINBOW ? pulse.hue
                : SPECTRUM[(int) ((getRunningTicks() / 2 + (int) pulse.distance) % SPECTRUM.length)];
        boolean lit = visuals.segment(pulse.from, pulse.head, Material.SEA_LANTERN, shown.material, shown.material, RADIUS);
        if (!isRemoved() && (!lit || (index + getRunningTicks()) % 5 == 0))
            world.spawnParticle(Particle.DUST, pulse.head, lit ? 1 : 3, .075, .075, .075, 0, shown.dust);
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        try {
            pulses.clear();
            bend.clear();
            visuals.close();
            if (paid) bPlayer.addCooldown(this);
        } finally { super.remove(); }
    }

    public String color() { return selected == null ? "BLUE" : selected.name(); }
    public int pulseCount() { return pulses == null ? 0 : pulses.size(); }
    @Override public List<Location> getLocations() {
        return pulses == null ? List.of() : pulses.stream().map(p -> p.head.clone()).toList();
    }
    @Override public boolean isCollidable() { return false; } // Swept clashes and defenses are resolved above.
    @Override public Location getLocation() { return player == null ? null : origin(); }
    @Override public String getName() { return "EnergyBeam"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return paid && player.isSneaking(); }
}
