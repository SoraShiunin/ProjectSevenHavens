package com.projectsevenhavens.avatar;

import com.projectsevenhavens.interaction.EffectTravel;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EnergyAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.ProjectileVisual;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** Both techniques hold a single target for the entire windup. A moving target never changes the recipient. */
abstract class EnergyChannel extends EnergyAbility {
    private static final Map<UUID, EnergyChannel> LIVE = new HashMap<>();
    private Player target;
    private World world;
    private double range;
    private int slot, charge, duration;
    private ProjectileVisual visual;
    private EffectTravel.Flight energy;

    EnergyChannel(Player player) {
        super(player);
        CastChecks.open(this, this::begin);
    }

    private void begin() {
        boolean sever = this instanceof EnergySever;
        if (sever && !player.isOp() || !player.hasPermission("bending.avatar") || player.hasMetadata("NPC")) return;
        range = Math.clamp(Wilds.number(this, "range", 3), 1, 6);
        charge = Math.clamp(Wilds.ticks(this, "charge", sever ? 160 : 80), 1, 2400);
        duration = Math.max(1, Wilds.ticks(this, "duration", 1200));
        slot = player.getInventory().getHeldItemSlot();
        world = player.getWorld();
        Location eye = GeneralMethods.getBendingEye(player);
        var ray = world.rayTraceEntities(eye, eye.getDirection(), range,
                entity -> entity instanceof Player other && other != player && player.canSee(other));
        if (ray == null || !(ray.getHitEntity() instanceof Player recipient)
                || !BlockSource.clearAim(eye, eye.getDirection(), eye.toVector().distance(ray.getHitPosition()), null)) return;
        target = recipient;
        if (!eligible() || LIVE.putIfAbsent(player.getUniqueId(), this) != null) return;
        try {
            // Sneak-down can precede the server setting the player's sneaking flag.
            start(false);
            if (!CastChecks.active(this) || !eligible()) {
                remove();
                return;
            }
            energy = new EffectTravel.Flight(eye, 1);
            visual = ProjectileVisual.create(sever ? ProjectileVisual.Shape.DARK : ProjectileVisual.Shape.LIGHT, true);
        } finally {
            if (!isStarted() || isRemoved()) LIVE.remove(player.getUniqueId(), this);
        }
    }

    private boolean eligible() {
        boolean sever = this instanceof EnergySever;
        return !isRemoved() && (!sever || player.isOp()) && player.hasPermission("bending.avatar")
                && slot == player.getInventory().getHeldItemSlot() && getName().equals(bPlayer.getBoundAbilityName())
                && world == player.getWorld() && world == target.getWorld() && !target.hasMetadata("NPC")
                && Bukkit.getPlayer(target.getUniqueId()) == target && EnergyLocks.accepts(target, sever)
                && player.getLocation().distanceSquared(target.getLocation()) <= range * range
                && Wilds.hostile(this, target) && !isRemoved() && clear(target.getBoundingBox().getCenter().toLocation(world));
    }

    private boolean clear(Location at) {
        Location eye = player.getEyeLocation();
        var delta = at.toVector().subtract(eye.toVector());
        double length = delta.length();
        return eye.getWorld() == at.getWorld() && (length < .001 || BlockSource.clearAim(eye, delta.normalize(), length, null));
    }

    @Override public final void progress() {
        if (!CastChecks.active(this) || !player.isSneaking() || !bPlayer.canBend(this) || !eligible()) {
            remove();
            return;
        }
        long age = getRunningTicks();
        if (energy == null || !energy.deliver(this, target, Particle.END_ROD)) return;
        if (age >= charge) {
            try {
                if (clear(target.getEyeLocation())) EnergyLocks.apply(this, target, duration);
            } finally {
                remove();
            }
            return;
        }
        if (age % 4 == 0) ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(),
                UiColors.TITLE, (age * 100 / charge) + "%"), player);
        Location center = target.getBoundingBox().getCenter().toLocation(world);
        world.spawnParticle(Particle.END_ROD, center, 1, .15, .35, .15, 0);
        if (visual == null) return;
        // A tightening orbit, reusing the shared bounded display pool. A veto leaves the particle cue.
        double phase = age * .16;
        double radius = target.getWidth() * .5 + .55 - .35 * age / charge;
        Location point = center.clone().add(Math.cos(phase) * radius, .18 * Math.sin(2 * phase), Math.sin(phase) * radius);
        if (!CastChecks.permitted(this, point) || !point.getBlock().isPassable() || !clear(point)
                || !visual.move(point, center.toVector().subtract(point.toVector()))) {
            closeVisual();
        }
    }

    private void closeVisual() {
        if (visual != null) visual.close();
        visual = null;
    }

    @Override public final void remove() {
        if (isRemoved() || player == null) return;
        LIVE.remove(player.getUniqueId(), this);
        closeVisual();
        super.remove();
    }

    static void release(Player player) {
        EnergyChannel active = LIVE.get(player.getUniqueId());
        if (active != null && active.player == player) active.remove();
    }

    static void bindingChanged(Player player, int slot, String replacement) {
        EnergyChannel active = LIVE.get(player.getUniqueId());
        if (active != null && active.player == player && active.slot + 1 == slot
                && !active.getName().equalsIgnoreCase(replacement)) active.remove();
    }

    static void endFor(Player player) {
        for (var active : List.copyOf(LIVE.values())) {
            if (player == null || active.player == player || active.target == player) active.remove();
        }
    }

    @Override public final boolean consumesSustainedStamina() { return false; }
    @Override public final boolean isHarmlessAbility() { return false; }
    @Override public final boolean isSneakAbility() { return true; }
    @Override public final long getCooldown() { return Wilds.cooldown(this, 30000); }
    @Override public final Location getLocation() { return player == null ? null : player.getLocation(); }
}
