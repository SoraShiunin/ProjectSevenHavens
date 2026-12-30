package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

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
    private enum Pulse { CANCEL, WAIT, COMMIT, ORBIT, HINT }
    private static final Pulse[] PULSES = Pulse.values();
    private final double[] orbit = new double[6];
    private EffectTravel.Flight energy;

    EnergyChannel(Player player) {
        super(player);
        CastChecks.open(this, this::begin);
    }

    private void begin() {
        boolean sever = this instanceof EnergySever;
        var decision283 = BloodGate.EnergyChannel_begin_decision1.observe(sever);
        if (decision283.probe == 2) decision283 = decision283.observe(player.isOp());
        boolean privileged = decision283.accept();
        var decision284 = BloodGate.EnergyChannel_begin_decision2.observe(privileged);
        if (decision284.probe == 2) decision284 = decision284.observe(player.hasPermission("bending.avatar"));
        boolean allowed = decision284.accept();
        int fallback = BloodRules.finalkeeper_charge(sever, privileged, allowed, allowed && player.hasMetadata("NPC"));
        if (fallback == 0) return;
        int[] settings = new int[4];
        range = BloodRules.force_windup(sever, Wilds.number(this, "range", BloodTuning.Wilds_EnergyChannel_Range),
                Wilds.ticks(this, "charge", fallback),
                Wilds.ticks(this, "duration", BloodTuning.Wilds_EnergyChannel_Duration), settings, orbit);
        charge = settings[0];
        duration = settings[1];
        slot = player.getInventory().getHeldItemSlot();
        world = player.getWorld();
        Location eye = GeneralMethods.getBendingEye(player);
        var ray = world.rayTraceEntities(eye, eye.getDirection(), range,
                entity -> entity instanceof Player other && other != player && player.canSee(other));
        if (ray == null || !(ray.getHitEntity() instanceof Player recipient)
                || !BlockSource.clearAim(eye, eye.getDirection(), eye.toVector().distance(ray.getHitPosition()), null)) return;
        target = recipient;
        var gate402 = BloodGate.EnergyChannel_begin_gate1.observe(eligible());
        if (gate402.probe == 2) gate402 = gate402.observe(LIVE.putIfAbsent(player.getUniqueId(), this) != null);
        if (gate402.accept()) return;
        try {
            // Sneak-down can precede the server setting the player's sneaking flag.
            start(false);
            var gate403 = BloodGate.EnergyChannel_begin_gate2.observe(CastChecks.active(this));
            if (gate403.probe == 2) gate403 = gate403.observe(eligible());
            if (gate403.accept()) {
                remove();
                return;
            }
            energy = new EffectTravel.Flight(eye, settings[3]);
            visual = ProjectileVisual.create(settings[2] != 0 ? ProjectileVisual.Shape.DARK : ProjectileVisual.Shape.LIGHT, true);
        } finally {
            var effectGate58 = BloodGate.EnergyChannel_begin_effect1.observe(isStarted());
            if (effectGate58.probe == 2) effectGate58 = effectGate58.observe(isRemoved());
            if (effectGate58.accept()) LIVE.remove(player.getUniqueId(), this);
        }
    }

    private boolean eligible() {
        boolean sever = this instanceof EnergySever;
        var decision285 = BloodGate.EnergyChannel_eligible_decision1.observe(isRemoved());
        if (decision285.probe == 2) decision285 = decision285.observe(sever);
        if (decision285.probe == 3) decision285 = decision285.observe(player.isOp());
        if (decision285.probe == 4) decision285 = decision285.observe(player.hasPermission("bending.avatar"));
        if (decision285.probe == 5) decision285 = decision285.observe(slot == player.getInventory().getHeldItemSlot());
        if (decision285.probe == 6) decision285 = decision285.observe(getName().equals(bPlayer.getBoundAbilityName()));
        if (decision285.probe == 7) decision285 = decision285.observe(world == player.getWorld());
        if (decision285.probe == 8) decision285 = decision285.observe(world == target.getWorld());
        if (decision285.probe == 9) decision285 = decision285.observe(target.hasMetadata("NPC"));
        if (decision285.probe == 10) decision285 = decision285.observe(Bukkit.getPlayer(target.getUniqueId()) == target);
        if (decision285.probe == 11) decision285 = decision285.observe(EnergyLocks.accepts(target, sever));
        if (decision285.probe == 12) decision285 = decision285.observe(player.getLocation().distanceSquared(target.getLocation()) <= orbit[5]);
        if (decision285.probe == 13) decision285 = decision285.observe(Wilds.hostile(this, target));
        if (decision285.probe == 14) decision285 = decision285.observe(isRemoved());
        if (decision285.probe == 15) decision285 = decision285.observe(clear(target.getBoundingBox().getCenter().toLocation(world)));
        return decision285.accept();
    }

    private boolean clear(Location at) {
        Location eye = player.getEyeLocation();
        double[] ray = new double[3];
        double length = BloodRules.finalkeeper_ray(eye.getX(), eye.getY(), eye.getZ(),
                at.getX(), at.getY(), at.getZ(), ray);
        var decision286 = BloodGate.EnergyChannel_clear_decision1.observe(eye.getWorld() == at.getWorld());
        if (decision286.probe == 2) decision286 = decision286.observe(length == 0);
        if (decision286.probe == 3) decision286 = decision286.observe(BlockSource.clearAim(eye, new org.bukkit.util.Vector(ray[0], ray[1], ray[2]), length, null));
        return decision286.accept();
    }

    @Override public final void progress() {
        var decision287 = BloodGate.EnergyChannel_progress_decision1.observe(CastChecks.active(this));
        if (decision287.probe == 2) decision287 = decision287.observe(player.isSneaking());
        if (decision287.probe == 3) decision287 = decision287.observe(bPlayer.canBend(this));
        if (decision287.probe == 4) decision287 = decision287.observe(eligible());
        boolean valid = decision287.accept();
        long age = valid ? getRunningTicks() : 0;
        var decision288 = BloodGate.EnergyChannel_progress_decision2.observe(valid);
        if (decision288.probe == 2) decision288 = decision288.observe(energy != null);
        if (decision288.probe == 3) decision288 = decision288.observe(energy.deliver(this, target, Particle.END_ROD));
        boolean delivered = decision288.accept();
        Pulse action = PULSES[BloodRules.force_channel(valid, delivered, age, charge,
                delivered ? target.getWidth() : 0, orbit)];
        switch (action) {
            case CANCEL -> { remove(); return; }
            case WAIT -> { return; }
            case COMMIT -> {
                try {
                    if (clear(target.getEyeLocation())) EnergyLocks.apply(this, target, duration);
                } finally { remove(); }
                return;
            }
            case HINT -> ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(),
                    UiColors.TITLE, (long) orbit[2] + "%"), player);
            case ORBIT -> { }
        }
        Location center = target.getBoundingBox().getCenter().toLocation(world);
        world.spawnParticle(Particle.END_ROD, center, 1, .15, .35, .15, 0);
        if (visual == null) return;
        // A tightening orbit, reusing the shared bounded display pool. A veto leaves the particle cue.
        if (!BloodRules.force_orbit(Math.cos(orbit[0]), Math.sin(orbit[3]), Math.sin(orbit[0]), orbit)) return;
        Location point = center.clone().add(orbit[0], orbit[1], orbit[2]);
        var gate404 = BloodGate.EnergyChannel_progress_gate1.observe(CastChecks.permitted(this, point));
        if (gate404.probe == 2) gate404 = gate404.observe(point.getBlock().isPassable());
        if (gate404.probe == 3) gate404 = gate404.observe(clear(point));
        if (gate404.probe == 4) gate404 = gate404.observe(visual.move(point, center.toVector().subtract(point.toVector())));
        if (gate404.accept()) {
            closeVisual();
        }
    }

    private void closeVisual() {
        if (visual != null) visual.close();
        visual = null;
    }

    @Override public final void remove() {
        var gate405 = BloodGate.EnergyChannel_remove_gate1.observe(isRemoved());
        if (gate405.probe == 2) gate405 = gate405.observe(player == null);
        if (gate405.accept()) return;
        LIVE.remove(player.getUniqueId(), this);
        closeVisual();
        super.remove();
    }

    static void release(Player player) {
        EnergyChannel active = LIVE.get(player.getUniqueId());
        var effectGate59 = BloodGate.EnergyChannel_release_effect1.observe(active != null);
        if (effectGate59.probe == 2) effectGate59 = effectGate59.observe(BloodRules.force_release(active.player == player, false, active.slot, 0, false));
        if (effectGate59.accept())
            active.remove();
    }

    static void bindingChanged(Player player, int slot, String replacement) {
        EnergyChannel active = LIVE.get(player.getUniqueId());
        var liveBranch85 = BloodGate.EnergyChannel_bindingChanged_branch1.observe(active == null);
        if (liveBranch85.probe == 2) liveBranch85 = liveBranch85.observe(active.player != player);
        if (liveBranch85.accept()) return;
        if (BloodRules.force_release(true, true, active.slot, slot,
                active.slot + 1 == slot && active.getName().equalsIgnoreCase(replacement))) active.remove();
    }

    static void endFor(Player player) {
        for (var active : List.copyOf(LIVE.values())) {
            var effectGate60 = BloodGate.EnergyChannel_endFor_effect1.observe(player == null);
            if (effectGate60.probe == 2) effectGate60 = effectGate60.observe(active.player == player);
            if (effectGate60.probe == 3) effectGate60 = effectGate60.observe(active.target == player);
            if (effectGate60.accept()) active.remove();
        }
    }

    @Override public final boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.EnergyChannel.consumesSustainedStamina; }
    @Override public final boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyChannel.isHarmlessAbility; }
    @Override public final boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EnergyChannel.isSneakAbility; }
    @Override public final long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.EnergyChannel.getCooldown); }
    @Override public final Location getLocation() { return player == null ? null : player.getLocation(); }
}
