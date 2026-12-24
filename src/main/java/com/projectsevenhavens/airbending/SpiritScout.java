package com.projectsevenhavens.airbending;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import com.projectsevenhavens.ability.SpiritualAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** The player explores freely while a vulnerable, immovable mannequin stays at the projection point. */
public final class SpiritScout extends SpiritualAbility {
    private static final Map<UUID, SpiritScout> BODIES = new HashMap<>();
    private final SpiritualCharge wisps = new SpiritualCharge();
    private final List<Mob> attackers = new ArrayList<>();
    private final Set<UUID> viewers = new HashSet<>();
    private Location anchor, last;
    private Mannequin body;
    private ScoutReturn original;
    private int charge, duration;
    private double range;
    private long projectedAt = -1;
    private long lastWisp = -1;
    private boolean released, ending, closing;

    public SpiritScout(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            anchor = player.getLocation();
            range = Math.clamp(Wilds.number(this, "range", 48), 4, 128);
            charge = Math.clamp(Wilds.ticks(this, "charge", 30), 1, 200);
            duration = Math.clamp(Wilds.ticks(this, "duration", 1200), 20, 6000);
            if (stationary() && ScoutReturn.capture(player) != null) {
                start(false);
                if (CastChecks.active(this)) ChatUtil.castStarted(this);
            }
        });
    }

    private boolean stationary() {
        return !player.hasMetadata("NPC") && player.isOnGround() && !player.isInsideVehicle()
                && player.getPassengers().isEmpty() && !player.isSleeping() && !player.isHandRaised()
                && player.getWorld() == anchor.getWorld() && player.getLocation().distanceSquared(anchor) <= .25
                && !MultiAbilityManager.hasMultiAbilityBound(player) && CastChecks.permitted(this, player.getLocation());
    }

    static SpiritScout body(Entity entity) {
        return entity instanceof Mannequin ? BODIES.get(entity.getUniqueId()) : null;
    }

    boolean projecting() { return original != null && !isRemoved(); }

    boolean exploring() { return projectedAt >= 0 && projecting() && !ending; }

    void interrupt() { ending = true; }

    /** In spectator mode the raw sneak input can arrive without a Bukkit toggle event. */
    void sneak(boolean down) {
        if (!down) {
            if (!projecting()) remove();
            else released = true;
        } else if (released && exploring()) {
            ending = true;
        }
    }

    private void dress(Mannequin shell) {
        shell.setPersistent(false);
        shell.setImmovable(true);
        shell.setCanPickupItems(false);
        shell.setMainHand(player.getMainHand());
        shell.setPlayerProfile(player.getPlayerProfile());
        shell.setHideDescription(true);
        shell.setCustomName(player.getName());
        shell.setCustomNameVisible(true);
        shell.setInvulnerable(player.getGameMode() == GameMode.CREATIVE || player.isInvulnerable());
        shell.addScoreboardTag("wilds:no-rewards");
        var maximum = shell.getAttribute(Attribute.MAX_HEALTH);
        var source = player.getAttribute(Attribute.MAX_HEALTH);
        if (maximum != null && source != null) {
            maximum.setBaseValue(source.getValue());
            shell.setHealth(Math.min(maximum.getValue(), player.getHealth()));
        }
    }

    // Present the equipment to each new observer without ever making a second obtainable item.
    private void equipment() {
        Set<Player> tracking = body.getTrackedBy();
        var current = new HashSet<UUID>();
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        for (Player viewer : tracking) {
            current.add(viewer.getUniqueId());
            if (!viewers.add(viewer.getUniqueId())) continue;
            if (items.isEmpty()) {
                for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                        EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
                    var item = player.getInventory().getItem(slot);
                    if (item != null && !item.getType().isAir()) items.put(slot, item);
                }
            }
            if (!items.isEmpty()) viewer.sendEquipmentChange(body, items);
        }
        viewers.retainAll(current);
    }

    private boolean bodyIntact() {
        return body != null && body.isValid() && !body.isDead() && body.getWorld() == anchor.getWorld()
                && body.getLocation().distanceSquared(anchor) < .01 && CastChecks.permitted(this, anchor);
    }

    private boolean project() {
        wisps.clear();
        player.closeInventory();
        if (!CastChecks.active(this) || !stationary() || !bPlayer.canBend(this)) return false;
        anchor = player.getLocation();
        if (!SpiritRelocation.canOccupy(this, player, anchor) || !CastChecks.active(this)) return false;
        var shell = player.getWorld().spawn(anchor, Mannequin.class, this::dress);
        if (isRemoved()) { shell.remove(); return false; }
        body = shell;
        BODIES.put(body.getUniqueId(), this);
        if (!bodyIntact() || !stationary() || player.getLocation().distanceSquared(anchor) > 1e-6
                || !player.isSneaking() || !bPlayer.canBend(this)
                || !CastChecks.active(this)) return false;
        if (!Stamina.canAffordActivation(player, this)) {
            Stamina.spend(this, false); // Trigger the normal exhaustion feedback before changing mode.
            return false;
        }
        ScoutReturn state = ScoutReturn.capture(player);
        if (state == null) return false;
        original = state;
        try {
            if (!state.enter(player) || !CastChecks.active(this) || !bodyIntact() || !Stamina.spend(this, false)
                    || isRemoved()) return false;
        } finally {
            // A mode-change listener may have removed this instance before the change itself took effect.
            if (isRemoved()) ScoutReturn.restore(player, state);
        }
        projectedAt = getRunningTicks();
        last = anchor.clone();
        for (var nearby : body.getNearbyEntities(16, 16, 16)) {
            if (nearby instanceof Mob mob && mob.getTarget() == player && CastChecks.permitted(this, mob.getLocation())) {
                attackers.add(mob);
                mob.setTarget(body);
            }
            if (isRemoved()) return false;
        }
        equipment();
        return true;
    }

    /** The spirit can pass through terrain, but not a protected, unloaded or out-of-range location. */
    boolean travel(Location from, Location to) {
        if (!exploring() || from == null || to == null || from.getWorld() != anchor.getWorld()
                || to.getWorld() != anchor.getWorld() || to.distanceSquared(anchor) > range * range) return false;
        var motion = to.toVector().subtract(from.toVector());
        return AirMovementRoute.permitted(this, from, motion)
                && AirMovementRoute.permitted(this, from.clone().add(0, player.getEyeHeight(), 0), motion)
                && !isRemoved();
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (!projecting()) {
            if (!player.isSneaking() || !CastChecks.maintain(this, true) || !stationary()) { remove(); return; }
            if (age % 4 == 0) {
                double angle = age * .25;
                var point = anchor.clone().add(Math.cos(angle) * .5, .5 + age % 20 * .05, Math.sin(angle) * .5);
                player.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
            }
            if (age < charge) {
                double fraction = age / (double) charge;
                wisps.show(this, player.getEyeLocation(), anchor.clone().add(0, .35 + fraction * 1.4, 0), .58, fraction);
            } else if (!project()) remove();
            return;
        }
        Location at = player.getLocation();
        if (ending || age - projectedAt >= duration || player.getGameMode() != GameMode.SPECTATOR
                || player.getSpectatorTarget() != null || !bodyIntact() || !CastChecks.maintain(this, false)
                || !travel(last, at)) { remove(); return; }
        last = at;
        warnAtLimit(at, age);
        if ((age - projectedAt) % 5 == 1) equipment();
    }

    private void warnAtLimit(Location at, long age) {
        double fraction = at.distance(anchor) / range;
        if (fraction < .70) { lastWisp = -1; return; }
        if (lastWisp < 0) {
            if (fraction < .75) return;
            if (getConfig().getBoolean("Properties.Air.PlaySound"))
                player.playSound(at, Sound.BLOCK_NOTE_BLOCK_CHIME, .25f, 1.6f);
        } else if (age - lastWisp < (fraction > .90 ? 8 : 15)) return;
        lastWisp = age;
        Location eye = player.getEyeLocation();
        var offset = eye.getDirection().multiply(.7).setY(eye.getDirection().getY() * .7 - .12);
        if (!AirMovementRoute.clear(this, eye, offset, .02)) return;
        Location wisp = eye.clone().add(offset);
        var home = anchor.toVector().subtract(wisp.toVector()).normalize();
        player.spawnParticle(Particle.CLOUD, wisp, 0, home.getX(), home.getY(), home.getZ(), .055);
    }

    @Override public void remove() {
        if (isRemoved() || closing) return;
        closing = true;
        ending = true;
        wisps.clear();
        if (body != null) BODIES.remove(body.getUniqueId(), this);
        try {
            if (original != null) ScoutReturn.restore(player, original);
            for (Mob mob : List.copyOf(attackers)) {
                if (mob.isValid() && mob.getTarget() == body)
                    mob.setTarget(player.isOnline() && !player.isDead() && player.getWorld() == mob.getWorld()
                            && player.getGameMode() != GameMode.SPECTATOR ? player : null);
            }
        } finally {
            if (body != null) body.remove();
            super.remove();
        }
        if (projectedAt >= 0) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "SpiritScout"; }
    @Override public Location getLocation() { return anchor == null ? null : anchor.clone(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, 10000); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean consumesSustainedStamina() { return exploring(); }
}
