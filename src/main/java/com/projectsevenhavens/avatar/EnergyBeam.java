package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
        BLUE(Material.LAPIS_BLOCK, 0x0111ff), GREEN(Material.EMERALD_BLOCK, 0x229965),
        ORANGE(Material.SHROOMLIGHT, 0xffa500), BLACK(Material.OBSIDIAN, 0x000000),
        RED(Material.REDSTONE_BLOCK, 0xff5252), PURPLE(Material.AMETHYST_BLOCK, 0xc606ff),
        YELLOW(Material.GOLD_BLOCK, 0xc6c600), WHITE(Material.QUARTZ_BLOCK, 0xffffff),
        INDIGO(Material.CRYING_OBSIDIAN, 0x0a0082), BROWN(Material.DRIPSTONE_BLOCK, 0xd2691e),
        PINK(Material.BRAIN_CORAL_BLOCK, 0xe77aea), AQUA(Material.DIAMOND_BLOCK, 0x00ffff),
        GRAY(Material.POLISHED_ANDESITE, 0x647687), RAINBOW(Material.PEARLESCENT_FROGLIGHT, 0xabcdef);

        final Material material;
        final Particle.Spell spark;
        Hue(Material material, int rgb) {
            this.material = material;
            spark = new Particle.Spell(Color.fromRGB(rgb), .72f);
        }
    }

    private static final Hue[] HUES = Hue.values();
    private enum Contact {
        SUPPORT, HEAL, HIDE, HEARTS, HOSTILE, DAMAGE, SIPHON, RECHECK, IGNITE,
        SLOW, NAUSEA, GLOW, LIFT, BLIND, WITHER, DRAIN, PULL, PUSH, STOP
    }
    private static final Contact[] CONTACTS = Contact.values();
    private static final Map<UUID, Hue> SELECTED = new HashMap<>();
    private static final double RADIUS = BloodTuning.Constant_EnergyBeam_RADIUS;
    private static final int MAX_RANGE = BloodTuning.Constant_EnergyBeam_MAX_RANGE;
    // One bounded frame per channel. Contact hooks can stop the sweep at any substep.
    private final int[] previousHues = new int[MAX_RANGE], plans = new int[MAX_RANGE * 7 + 1];
    private final double[] path = new double[MAX_RANGE * 9];

    private final double[] limits = new double[6], probes = new double[21];

    private static final class Pulse {
        final Location from;
        final Vector direction;
        final Hue hue;
        Location head;
        int tint;
        boolean stopped;
        int row;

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
    private long[] clashTimes = new long[0];
    private final BeamBend bend = new BeamBend();
    private final BeamRope visuals = new BeamRope(this, MAX_RANGE);
    private long sampledTick = -1;
    private Location previousImpact;
    private final long[] nextChips = new long[1];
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
            var gate387 = BloodGate.EnergyBeam_EnergyBeam_gate1.observe(bPlayer.hasElement(Element.AVATAR));
            if (gate387.probe == 2) gate387 = gate387.observe(CastChecks.permitted(this, origin()));
            if (gate387.accept()) return;
            selected = SELECTED.getOrDefault(player.getUniqueId(), Hue.BLUE);
            double[] values = { AvatarState.referenceValue(bPlayer, "range", Wilds.number(this, "range", BloodTuning.Wilds_EnergyBeam_Range)),
                    AvatarState.referenceValue(bPlayer, "damage", Wilds.number(this, "damage", BloodTuning.Wilds_EnergyBeam_Damage)) };
            duration = BloodRules.cosmic_beam_limits(Math.round(AvatarState.referenceValue(bPlayer, "duration",
                    Wilds.ticks(this, "duration", BloodTuning.Wilds_EnergyBeam_Duration))), MAX_RANGE, values);
            range = values[0];
            damage = values[1];
            cooldown = Math.round(AvatarState.referenceValue(bPlayer, "cooldown", Wilds.cooldown(this, BloodTuning.Wilds_EnergyBeam_Cooldown)));
            effects = Wilds.flag(this, "color-effects", BloodTuning.Wilds_EnergyBeam_ColorEffects);
            start(false);
            var gate388 = BloodGate.EnergyBeam_EnergyBeam_gate2.observe(CastChecks.active(this));
            if (gate388.probe == 2) gate388 = gate388.observe(player.getWorld() != world);
            if (gate388.probe == 3) gate388 = gate388.observe(bPlayer.hasElement(Element.AVATAR));
            if (gate388.probe == 4) gate388 = gate388.observe(CastChecks.bound(this, slot));
            if (gate388.probe == 5) gate388 = gate388.observe(CastChecks.permitted(this, origin()));
            if (gate388.probe == 6) gate388 = gate388.observe(CastChecks.pay(this));
            if (gate388.accept()) {
                remove();
                return;
            }
            paid = true;
        });
    }

    static void forget(Player player) { SELECTED.remove(player.getUniqueId()); }
    static void forgetColors() { SELECTED.clear(); }

    private Location origin() {
        return player.getLocation().add(0, BloodRules.constellations_origin(player.getHeight()), 0);
    }

    private boolean channeling() {
        var decision273 = BloodGate.EnergyBeam_channeling_decision1.observe(paid);
        if (decision273.probe == 2) decision273 = decision273.observe(closing);
        if (decision273.probe == 3) decision273 = decision273.observe(player.isSneaking());
        boolean held = decision273.accept();
        var decision274 = BloodGate.EnergyBeam_channeling_decision2.observe(held);
        if (decision274.probe == 2) decision274 = decision274.observe(player.getWorld() == world);
        boolean here = decision274.accept();
        return BloodRules.elements_channel(here ? getRunningTicks() : 0, duration, paid, closing, held, here)
                && bPlayer.hasElement(Element.AVATAR)
                && CastChecks.bound(this, slot) && CastChecks.maintain(this, true);
    }

    void cycle() {
        boolean active = channeling();
        int next = BloodRules.constellations_sample(active, sampledTick, 0, active ? selected.ordinal() : 0, true);
        if (next < 0) return;
        selected = HUES[next];
        SELECTED.put(player.getUniqueId(), selected);
        ChatUtil.sendActionBar(Element.AVATAR.getColor() + "EnergyBeam " + selected.name().charAt(0)
                + selected.name().substring(1).toLowerCase(Locale.ROOT), player);
    }

    @Override public void progress() {
        boolean active = channeling();
        switch (BloodRules.constellations_sample(active, sampledTick, active ? getCurrentTick() : 0, 0, false)) {
            case -1 -> { remove(); return; }
            case 0 -> { return; }
        }
        Location origin = origin();
        Vector look = GeneralMethods.getBendingEye(player).getDirection();
        boolean permitted = CastChecks.permitted(this, origin);
        if (clashTimes.length != clashChecks.size()) clashTimes = new long[clashChecks.size()];
        int mark = 0;
        for (long time : clashChecks.values()) clashTimes[mark++] = time;
        if (!BloodRules.finalkeeper_aim(permitted, look.lengthSquared(), getCurrentTick(), clashTimes, limits)) {
            remove();
            return;
        }
        affected.clear();
        mark = 0;
        for (var it = clashChecks.values().iterator(); it.hasNext();) {
            it.next();
            if (clashTimes[mark++] == 0) it.remove();
        }
        // Only hues travel from the previous frame. Rebuild the arc from the moving
        // emitter, so each visible span and its collision sweep share both endpoints.
        int previous = pulses.size();
        for (int i = 0; i < previous; i++) previousHues[i] = pulses.get(i).hue.ordinal();
        pulses.clear();
        sampledTick = getCurrentTick();
        bend.sample(look);
        int count = BloodRules.elements_beam(range, getRunningTicks(), selected.ordinal(), effects, previous,
                previousHues, plans, path);
        Location cursor = origin;
        for (int i = 0; i < count; i++) {
            Vector tangent = bend.direction(path[i * 9]);
            var pulse = new Pulse(cursor, tangent, HUES[plans[i * 5]]);
            pulse.row = i;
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
        var effectGate55 = BloodGate.EnergyBeam_progress_effect1.observe(pulses.isEmpty());
        if (effectGate55.probe == 2) effectGate55 = effectGate55.observe(plans[MAX_RANGE * 7] != 0);
        if (effectGate55.accept())
            world.playSound(origin, Sound.ENTITY_WITHER_AMBIENT, .2f, .7f);
    }

    private boolean advance(Pulse pulse) {
        int row = pulse.row * 9;
        double travel = path[row + 1];
        var gate389 = BloodGate.EnergyBeam_advance_gate1.observe(CastChecks.permitted(this, pulse.from));
        if (gate389.probe == 2) gate389 = gate389.observe(GeneralMethods.projectileClear(pulse.from, RADIUS));
        if (gate389.accept()) return false;
        int blocked = 0;
        int wall = plans[pulse.row * 5 + 2];
        Vector axis = pulse.direction;
        Location from = pulse.from;
        int steps = BloodRules.constellations_span(from.getX(), from.getY(), from.getZ(), axis.getX(), axis.getY(),
                axis.getZ(), pulse.row, plans[pulse.row * 5 + 3], path, probes);
        for (int step = 0; step < steps; step++) {
            int p = step * 3;
            Location next = from.clone();
            next.setX(probes[p]);
            next.setY(probes[p + 1]);
            next.setZ(probes[p + 2]);
            var gate390 = BloodGate.EnergyBeam_advance_gate2.observe(CastChecks.permitted(this, next));
            if (gate390.probe == 2) gate390 = gate390.observe(AirShield.blocksAttack(this, pulse.head, next));
            if (gate390.accept()) {
                blocked = 1;
                break;
            }
            var gate391 = BloodGate.EnergyBeam_advance_gate3.observe(GeneralMethods.crossesClosedCorner(pulse.head, next));
            if (gate391.probe == 2) gate391 = gate391.observe(GeneralMethods.projectileClear(next, RADIUS));
            if (gate391.accept()) {
                blocked = 2;
                break;
            }
            var gate392 = BloodGate.EnergyBeam_advance_gate4.observe(wall == 1);
            if (gate392.probe == 2) gate392 = gate392.observe(reactAt(next, ElementalPart.FLAME, axis));
            if (gate392.accept()) {
                blocked = 1;
                break;
            }
            pulse.head = next;
        }
        if (isRemoved()) return false;
        int edge = BloodRules.constellations_edge(pulse.row, wall, blocked, from != pulse.head,
                blocked != 0 && from != pulse.head ? from.distanceSquared(pulse.head) : 0, travel);
        pulse.stopped = (edge & 2) != 0;
        pulse.tint = (edge >>> 4) & 1;
        if ((edge & 1) != 0) {
            var gate393 = BloodGate.EnergyBeam_advance_gate5.observe(clash(pulse));
            if (gate393.probe == 2) gate393 = gate393.observe(isRemoved());
            if (gate393.accept()) return false;
            for (var entity : ProjectileContact.between(this, pulse.from, pulse.head, RADIUS)) {
                if (!(entity instanceof LivingEntity target)) continue;
                var liveBranch82 = BloodGate.EnergyBeam_advance_branch1.observe(target == player);
                if (liveBranch82.probe == 2) liveBranch82 = liveBranch82.observe(affected.contains(target.getUniqueId()));
                if (liveBranch82.accept()) continue;
                Location touch = entry(pulse, target);
                var gate394 = BloodGate.EnergyBeam_advance_gate6.observe(touch != null);
                if (gate394.probe == 2) gate394 = gate394.observe(contact(pulse, target, touch));
                if (gate394.accept()) {
                    if (isRemoved()) return false;
                    pulse.head = touch;
                    pulse.stopped = true;
                    impact(pulse);
                    var decision275 = BloodGate.EnergyBeam_advance_decision1.observe(pulse.from.distanceSquared(touch) > limits[5]);
                    if (decision275.probe == 2) decision275 = decision275.observe(isRemoved());
                    return decision275.accept();
                }
                if (isRemoved()) return false;
            }
        }
        if ((edge & 4) != 0) {
            if ((edge & 8) != 0) push(0, pulse.head, player, pulse.head.toVector(), player.getLocation(), 0, 0);
            if (!isRemoved()) impact(pulse);
        }
        var decision276 = BloodGate.EnergyBeam_advance_decision2.observe((edge & 1) != 0);
        if (decision276.probe == 2) decision276 = decision276.observe(isRemoved());
        return decision276.accept();
    }

    private void impact(Pulse pulse) {
        long now = getCurrentTick();
        if (!BloodRules.elements_debris(now, previousImpact != null, previousImpact != null && now < nextChips[0]
                ? previousImpact.distanceSquared(pulse.head) : 0, nextChips)) return;
        previousImpact = pulse.head.clone();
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
        double[] offset = new double[3];
        Vector axis = pulse.direction;
        return BloodRules.constellations_contact(d2, axis.getX(), axis.getY(), axis.getZ(), offset)
                ? pulse.from.clone().add(offset[0], offset[1], offset[2]) : null;
    }

    private boolean touching(Pulse pulse, LivingEntity target) {
        var gate395 = BloodGate.EnergyBeam_touching_gate1.observe(closing);
        if (gate395.probe == 2) gate395 = gate395.observe(isRemoved());
        if (gate395.accept()) return false;
        // Recheck after cancellable hooks at the body's actual contact, even around a corner.
        Location point = entry(pulse, target);
        var decision277 = BloodGate.EnergyBeam_touching_decision1.observe(point != null);
        if (decision277.probe == 2) decision277 = decision277.observe(AvatarContact.visible(this, point, target));
        return decision277.accept();
    }

    private void heal(Pulse pulse, LivingEntity target, double amount) {
        var max = target.getAttribute(Attribute.MAX_HEALTH);
        var gate396 = BloodGate.EnergyBeam_heal_gate1.observe(max == null);
        if (gate396.probe == 2) gate396 = gate396.observe(supportAllowed(pulse, target));
        if (gate396.accept()) return;
        double offered = BloodRules.constellations_heal(false, max.getValue(), target.getHealth(), amount);
        if (offered <= 0) return;
        var event = new EntityRegainHealthEvent(target, offered, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(event);
        var gate397 = BloodGate.EnergyBeam_heal_gate2.observe(event.isCancelled());
        if (gate397.probe == 2) gate397 = gate397.observe(Double.isFinite(event.getAmount()));
        if (gate397.probe == 3) gate397 = gate397.observe(event.getAmount() <= 0);
        if (gate397.probe == 4) gate397 = gate397.observe(supportAllowed(pulse, target));
        if (gate397.accept()) return;
        max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) target.setHealth(BloodRules.constellations_heal(true, max.getValue(), target.getHealth(), event.getAmount()));
    }

    private boolean contact(Pulse pulse, LivingEntity target, Location touch) {
        int[] program = new int[45];
        int end = BloodRules.elements_contact(plans[pulse.row * 5 + 1], Math.round(damage), program);
        for (int i = 0; i < end; i += 3) {
            int amount = program[i + 1], level = program[i + 2];
            switch (CONTACTS[program[i]]) {
                case SUPPORT -> {
                    if (!supportAllowed(pulse, target)) return false;
                    affected.add(target.getUniqueId());
                }
                case HEAL -> heal(pulse, target, amount);
                case HIDE -> target.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, amount, level));
                case HEARTS -> world.spawnParticle(Particle.HEART, target.getBoundingBox().getCenter().toLocation(world),
                        amount, .4, .4, .4, .01);
                case HOSTILE -> {
                    var gate398 = BloodGate.EnergyBeam_contact_gate1.observe(Wilds.hostile(this, target));
                    if (gate398.probe == 2) gate398 = gate398.observe(touching(pulse, target));
                    if (gate398.accept()) return false;
                    affected.add(target.getUniqueId());
                }
                case DAMAGE -> {
                    boolean hit = amount != 0 ? DamageHandler.rapidDamage(target, damage, this)
                            : DamageHandler.damageEntityConfirmed(target, damage, this);
                    var gate399 = BloodGate.EnergyBeam_contact_gate2.observe(hit);
                    if (gate399.probe == 2) gate399 = gate399.observe(isRemoved());
                    if (gate399.accept()) return false;
                }
                case SIPHON -> heal(pulse, player, amount);
                case RECHECK -> { var liveBranch83 = BloodGate.EnergyBeam_contact_branch1.observe(Wilds.hostile(this, target));
                if (liveBranch83.probe == 2) liveBranch83 = liveBranch83.observe(touching(pulse, target));
                if (liveBranch83.accept()) return true; }
                case IGNITE -> FireDamageTimer.ignite(this, target, amount);
                case SLOW -> effect(pulse, target, PotionEffectType.SLOWNESS, amount, level);
                case NAUSEA -> effect(pulse, target, PotionEffectType.NAUSEA, amount, level);
                case GLOW -> effect(pulse, target, PotionEffectType.GLOWING, amount, level);
                case LIFT -> { if (AvatarContact.movable(target)) effect(pulse, target, PotionEffectType.LEVITATION, amount, level); }
                case BLIND -> effect(pulse, target, PotionEffectType.BLINDNESS, amount, level);
                case WITHER -> effect(pulse, target, PotionEffectType.WITHER, amount, level);
                case DRAIN -> {
                    if (AvatarContact.movable(target)) target.setRemainingAir(BloodRules.constellations_air(target.getRemainingAir(), amount, level));
                }
                case PULL -> push(1, touch, target, pulse.head.toVector(), target.getLocation(), amount, level);
                case PUSH -> {
                    if (touching(pulse, target)) push(2, touch, target, pulse.direction, null, amount, level);
                }
                case STOP -> { return true; }
            }
        }
        return false;
    }

    private void effect(Pulse pulse, LivingEntity target, PotionEffectType type, int ticks, int power) {
        var effectGate56 = BloodGate.EnergyBeam_effect_effect1.observe(Wilds.hostile(this, target));
        if (effectGate56.probe == 2) effectGate56 = effectGate56.observe(touching(pulse, target));
        if (effectGate56.accept()) target.addPotionEffect(new PotionEffect(type, ticks, power));
    }

    private void push(int kind, Location hit, LivingEntity target, Vector point, Location anchor, int amount, int level) {
        double[] v = new double[3];
        if (BloodRules.constellations_motion(kind, point.getX(), point.getY(), point.getZ(),
                anchor == null ? 0 : anchor.getX(), anchor == null ? 0 : anchor.getY(), anchor == null ? 0 : anchor.getZ(),
                amount, level, v)) AvatarContact.push(this, hit, target, new Vector(v[0], v[1], v[2]));
    }

    private boolean opposed(EnergyBeam other, Location at) {
        var policy = BloodGate.EnergyBeam_opposed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> other.closing;
                case 3 -> CastChecks.active(this);
                case 4 -> CastChecks.active(other);
                case 5 -> other.world == world;
                case 6 -> player.isSneaking();
                case 7 -> other.player.isSneaking();
                case 8 -> Wilds.hostile(this, other.player);
                case 9 -> Wilds.hostile(other, player);
                case 10 -> CastChecks.permitted(this, at);
                case 11 -> CastChecks.permitted(other, at);
                case 12 -> AirShield.blocksAttack(this, at);
                case 13 -> AirShield.blocksAttack(other, at);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean clash(Pulse pulse) {
        for (EnergyBeam other : getAbilities(EnergyBeam.class)) {
            var decision278 = BloodGate.EnergyBeam_clash_decision1.observe(other == this);
            if (decision278.probe == 2) decision278 = decision278.observe(other.world != world);
            if (decision278.probe == 3) decision278 = decision278.observe(BloodRules.constellations_pair(getCurrentTick(), clashChecks.getOrDefault(other.getId(), -1L), other.sampledTick, other.closing, other.isRemoved()));
            if (decision278.accept()) continue;
            // Even with a stationary emitter the bend keeps moving. The later
            // channel resolves the pair against this tick's swept spans only.
            var liveBranch84 = BloodGate.EnergyBeam_clash_branch1.observe(other.pulses.isEmpty());
            if (liveBranch84.probe == 2) liveBranch84 = liveBranch84.observe(other.player.getWorld() != world);
            if (liveBranch84.probe == 3) liveBranch84 = liveBranch84.observe(other.pulses.getFirst().from.distanceSquared(other.origin()) > limits[0]);
            if (liveBranch84.probe == 4) liveBranch84 = liveBranch84.observe(other.pulses.getFirst().direction.dot(GeneralMethods.getBendingEye(other.player).getDirection()) < limits[1]);
            if (liveBranch84.accept())
                continue;
            for (Pulse incoming : List.copyOf(other.pulses)) {
                if (pulse.head.distanceSquared(incoming.head) > limits[2]) continue;
                Location point = intersection(pulse, incoming);
                var gate400 = BloodGate.EnergyBeam_clash_gate1.observe(point == null);
                if (gate400.probe == 2) gate400 = gate400.observe(opposed(other, point));
                if (gate400.probe == 3) gate400 = gate400.observe(GeneralMethods.projectileClear(world, point.toVector(), limits[3]));
                if (gate400.accept()) continue;
                clashChecks.put(other.getId(), getCurrentTick());
                other.clashChecks.put(getId(), getCurrentTick());
                var event = new AbilityCollisionEvent(new Collision(this, other, true, true, point.clone(), point.clone()));
                Bukkit.getPluginManager().callEvent(event);
                var result = event.getCollision();
                boolean cancelled = event.isCancelled();
                var decision279 = BloodGate.EnergyBeam_clash_decision2.observe(cancelled);
                if (decision279.probe == 2) decision279 = decision279.observe(result != null);
                if (decision279.probe == 3) decision279 = decision279.observe(result.getAbilityFirst() == this);
                boolean first = decision279.accept();
                var decision280 = BloodGate.EnergyBeam_clash_decision3.observe(first);
                if (decision280.probe == 2) decision280 = decision280.observe(result.getAbilitySecond() == other);
                boolean second = decision280.accept();
                var decision281 = BloodGate.EnergyBeam_clash_decision4.observe(second);
                if (decision281.probe == 2) decision281 = decision281.observe(result.isRemovingFirst());
                boolean drop = decision281.accept();
                var decision282 = BloodGate.EnergyBeam_clash_decision5.observe(BloodRules.constellations_collision(cancelled, first, second, drop, drop && result.isRemovingSecond()));
                if (decision282.probe == 2) decision282 = decision282.observe(opposed(other, point));
                if (decision282.probe == 3) decision282 = decision282.observe(channeling());
                if (decision282.probe == 4) decision282 = decision282.observe(other.channeling());
                if (decision282.probe == 5) decision282 = decision282.observe(GeneralMethods.projectileClear(world, point.toVector(), limits[3]));
                if (decision282.accept()) return false;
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
        Location a = first.from, e = first.head, b = second.from, f = second.head;
        double[] point = new double[3];
        if (!BloodRules.cosmic_intersection(a.getX(), a.getY(), a.getZ(), e.getX(), e.getY(), e.getZ(),
                b.getX(), b.getY(), b.getZ(), f.getX(), f.getY(), f.getZ(), RADIUS, point)) return null;
        return new Location(e.getWorld(), point[0], point[1], point[2]);
    }

    private void burst(Location point) {
        int[] programs = new int[4];
        int actions = BloodRules.avatarcast_burst(programs);
        for (; actions != 0; actions >>>= 4) {
            switch (actions & 15) {
                case 1 -> ExplosionDebris.burst(this, point, selected.material);
                case 2 -> world.spawnParticle(Particle.EXPLOSION_EMITTER, point, 1);
                case 3 -> world.playSound(point, Sound.ENTITY_GENERIC_EXPLODE, .8f, 1);
                case 4 -> {
                    double radius = limits[4];
                    for (var entity : world.getNearbyEntities(point, radius, radius, radius, GeneralMethods.getLivingEntityFilter())) {
                        if (isRemoved()) return;
                        if (!(entity instanceof LivingEntity target)) continue;
                        int hits = programs[0];
                        for (; hits != 0; hits >>>= 4) {
                            boolean proceed = switch (hits & 15) {
                                case 1 -> ProjectileContact.overlapsSphere(point, radius, target.getBoundingBox());
                                case 2 -> AvatarContact.visible(this, point, target);
                                case 3 -> (programs[target == player ? 1 : 2] & 1) != 0 || Wilds.hostile(this, target);
                                case 4 -> (programs[target == player ? 1 : 2] & 2) != 0
                                        ? DamageHandler.damageSelf(this, damage, false)
                                        : DamageHandler.damageEntityConfirmed(target, damage, this);
                                case 5 -> {
                                    push(programs[3], point, target, target.getLocation().toVector(), point, 0, 0);
                                    yield true;
                                }
                                default -> throw new IllegalStateException("Unknown clash contact");
                            };
                            if (!proceed) break;
                        }
                    }
                }
                default -> throw new IllegalStateException("Unknown clash burst");
            }
        }
    }

    private void draw(Pulse pulse, int index) {
        Hue shown = HUES[plans[MAX_RANGE * 5 + pulse.row * 2 + pulse.tint]];
        boolean lit = visuals.segment(pulse.from, pulse.head, Material.SEA_LANTERN, shown.material, shown.material, RADIUS);
        var effectGate57 = BloodGate.EnergyBeam_draw_effect1.observe(isRemoved());
        if (effectGate57.probe == 2) effectGate57 = effectGate57.observe(lit);
        if (effectGate57.probe == 3) effectGate57 = effectGate57.observe(plans[index * 5 + 4] != 0);
        if (effectGate57.accept())
            world.spawnParticle(Particle.INSTANT_EFFECT, pulse.head, lit ? 1 : 3, .075, .075, .075, 0, shown.spark);
    }

    @Override public void remove() {
        var gate401 = BloodGate.EnergyBeam_remove_gate1.observe(closing);
        if (gate401.probe == 2) gate401 = gate401.observe(isRemoved());
        if (gate401.accept()) return;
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
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.EnergyBeam.isCollidable; } // Swept clashes and defenses are resolved above.
    @Override public Location getLocation() { return player == null ? null : origin(); }
    @Override public String getName() { return "EnergyBeam"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyBeam.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyBeam.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.EnergyBeam_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> player.isSneaking();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
}
