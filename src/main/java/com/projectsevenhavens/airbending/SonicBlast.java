package com.projectsevenhavens.airbending;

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
import com.projectsevenhavens.ability.util.ChargeParticles;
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
        if (bPlayer == null || charging(player) != null || getAbilities(SonicBlast.class).size() >= 128
                || !OPENING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBend(this) || isRemoved()) return;
            point = GeneralMethods.getBendingEye(player);
            charge = Math.clamp(Wilds.ticks(this, "charge", 28), 0, 200);
            cooldown = Wilds.cooldown(this, 1000);
            range = Math.clamp(Wilds.number(this, "range", 24), 0, 96);
            radius = Math.clamp(Wilds.number(this, "radius", 1.3), .05, 3);
            damage = Math.clamp(Wilds.number(this, "damage", 7), 0, 1000);
            if (range > 0 && CastChecks.permitted(this, point)) start(false);
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    public boolean isCharging() { return isStarted() && !isRemoved() && !flying; }

    static SonicBlast charging(Player player) {
        for (var blast : getAbilities(player, SonicBlast.class)) {
            if (blast.isCharging()) return blast;
        }
        return null;
    }

    void release() {
        if (!isCharging() || releasing) return;
        releasing = true;
        if (point.getWorld() != player.getWorld()) { remove(); return; }
        point = GeneralMethods.getBendingEye(player);
        direction = point.getDirection();
        if (getRunningTicks() < charge || getRunningTicks() > 200 || range <= 0
                || !GustContact.clear(this, point, point.clone().add(direction.clone().multiply(.2)), .01)
                || !CastChecks.pay(this)) { remove(); return; }
        flying = true;
        clearNotes();
        side = GustContact.side(direction);
        up = side.clone().crossProduct(direction).normalize();
        bPlayer.addCooldown(this);
    }

    @Override public void progress() {
        if (point.getWorld() != player.getWorld() || !CastChecks.maintain(this, !flying)) { remove(); return; }
        if (!flying) {
            if (getRunningTicks() > 200) { remove(); return; }
            if (player.isSneaking()) {
                point = GeneralMethods.getBendingEye(player);
                if (!CastChecks.permitted(this, point)) { remove(); return; }
                gather();
                return;
            }
            release();
        }
        if (flying && !isRemoved()) pulse();
    }

    /** Four lit notes close around the aim line, then pulse at full charge. */
    private void gather() {
        long age = getRunningTicks();
        Vector look = point.getDirection();
        Vector across = GustContact.side(look);
        Vector vertical = across.clone().crossProduct(look).normalize();
        Location mouth = point.clone().add(look.multiply(.76)).subtract(0, .18, 0);
        double size = age >= charge ? .24 + .03 * Math.cos(age * .45)
                : .5 - .26 * ChargeParticles.progress(age, charge);
        for (int i = 0; i < notes.length; i++) {
            Location at = GustContact.orbit(mouth, across, vertical, age * .16 + i * Math.PI / 2, size);
            if (!GustContact.visible(this, point, at)) {
                clearNote(i);
                continue;
            }
            boolean draw = displayMotion.due() && displayMotion.position(i, notes[i], at);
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
        if (age >= charge && age % 3 == 0) GustContact.cloud(player.getLocation().add(0, 1, 0), 5, .5);
    }

    private void pulse() {
        double advance = Math.min(1, Math.min(96, range) - travelled);
        if (!(advance > 1e-6)) { remove(); return; }
        Vector step = direction.clone().multiply(advance / 5);
        for (int sample = 0; sample < 5; sample++) {
            Location next = point.clone().add(step);
            if (!GustContact.clear(this, point, next, .01)) {
                solidImpact(next);
                remove();
                return;
            }
            if (reactAt(next, step)) { remove(); return; }
            Location from = point;
            point = next;
            // Interleave the 18 ring points across the five substeps of a one-block pulse.
            for (int i = sample; i < 18; i += 5) {
                Location at = GustContact.orbit(point, side, up, i * Math.PI / 9, radius);
                if (GustContact.visible(this, point, at)) GustContact.cloud(at, 1, 0);
            }
            for (var body : ProjectileContact.between(this, from, next, radius)) {
                if (!(body instanceof LivingEntity living) || living == player
                        || !ProjectileContact.overlapsSphere(next, radius, living.getBoundingBox())
                        || !GustContact.exposed(this, point, living)) continue;
                if (DamageHandler.damageEntityConfirmed(living, damage, this) && !isRemoved()) {
                    if (ProjectileContact.overlapsSphere(point, radius, living.getBoundingBox())
                            && GustContact.exposed(this, point, living)) disorient(living);
                    if (!isRemoved()) ExplosionDebris.burst(this, point, Material.SEA_LANTERN);
                }
                remove();
                return;
            }
        }
        travelled += advance;
        if (travelled >= Math.min(96, range)) remove();
        else if (getConfig().getBoolean("Properties.Air.PlaySound")) {
            point.getWorld().playSound(point, Sound.ENTITY_GENERIC_EXPLODE, 1, 0);
        }
    }

    /** A denied route or shield can stop the pulse without a physical impact. */
    private void solidImpact(Location next) {
        Location end = next.clone().add(direction.clone().multiply(.01));
        if (!CastChecks.permitted(this, point) || !CastChecks.permitted(this, next) || !CastChecks.permitted(this, end)
                || AirShield.blocksAttack(this, point, next) || FireShield.isWithinShield(next, player)) return;
        var world = point.getWorld();
        if (!world.isChunkLoaded(point.getBlockX() >> 4, end.getBlockZ() >> 4)
                || !world.isChunkLoaded(end.getBlockX() >> 4, point.getBlockZ() >> 4)) return;
        var hit = world.rayTraceBlocks(point, direction, point.distance(end), FluidCollisionMode.NEVER, true);
        if (hit != null && hit.getHitBlock() != null && CastChecks.permitted(this, hit.getHitBlock().getLocation())) {
            ExplosionDebris.burst(this, point, Material.SEA_LANTERN);
        }
    }

    private void disorient(LivingEntity target) {
        int blind = Math.clamp(Wilds.ticks(this, "blind-duration", 80), 0, 1200);
        int nausea = Math.clamp(Wilds.ticks(this, "nausea-duration", 120), 0, 1200);
        if (blind > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blind, 1, false, false));
        if (nausea > 0 && !isRemoved() && Wilds.hostile(this, target)) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, nausea, 0, false, false));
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
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 1000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return flying && !isRemoved(); }
    @Override public double getCollisionRadius() { return radius; }
    @Override public Location getLocation() { return point; }
    @Override public ElementalPart elementAt(Location at) { return flying ? PULSE : ElementalPart.NONE; }
}
