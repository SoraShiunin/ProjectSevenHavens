package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.wilds.Wilds;

/** A low-cost held jet. Releasing sneak ends the thrust even if the slot has changed. */
public final class Jets extends FireAbility {
    private World world;
    private double speed;
    private int slot;
    private boolean committed, glide;
    private long cooldown, thrustUntil;

    public Jets(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot() + 1;
            speed = Wilds.number(this, "speed", BloodTuning.Wilds_Jets_Speed);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Jets_Cooldown);
            var gate1354 = BloodGate.Jets_Jets_gate1.observe(JetInputs.available(this));
            if (gate1354.probe == 2) gate1354 = gate1354.observe(bPlayer.canCurrentlyBendWithWeapons());
            if (gate1354.accept()) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!thrust()) { remove(); return; }
            thrustUntil = BloodRules.combojet_expiry(getCurrentTick(), Wilds.ticks(this, "duration", BloodTuning.Wilds_Jets_Duration));
            committed = true;
            var decision723 = BloodGate.Jets_Jets_decision1.observe(Wilds.flag(this, "show-gliding", BloodTuning.Wilds_Jets_ShowGliding));
            if (decision723.probe == 2) decision723 = decision723.observe(player.isGliding());
            if (decision723.accept()) {
                player.setGliding(true);
                glide = player.isGliding();
                var effectGate234 = BloodGate.Jets_Jets_effect1.observe(glide);
                if (effectGate234.probe == 2) effectGate234 = effectGate234.observe(isRemoved());
                if (effectGate234.accept()) player.setGliding(false);
            }
        });
    }

    private boolean thrust() {
        var look = GeneralMethods.getBendingEye(player).getDirection();
        double[] thrust = new double[3];
        int plan = BloodRules.airjet_force(committed, speed, look.getX(), look.getY(), look.getZ(), thrust);
        if (plan == 0) return false;
        return JetInputs.thrust(this, new org.bukkit.util.Vector(thrust[0], thrust[1], thrust[2]),
                () -> world == player.getWorld() && guards(plan));
    }

    private boolean guards(int plan) {
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            boolean valid = switch (plan & 15) {
                case BloodRules.AIRJET_OP_AVAILABLE -> JetInputs.available(this);
                case BloodRules.AIRJET_OP_BOUND -> CastChecks.bound(this, slot);
                case BloodRules.AIRJET_OP_WEAPONS -> bPlayer.canCurrentlyBendWithWeapons();
                case BloodRules.AIRJET_OP_MAINTAIN -> CastChecks.maintain(this, true);
                case BloodRules.AIRJET_OP_PAY -> CastChecks.pay(this);
                case BloodRules.AIRJET_OP_POWERED -> powered();
                default -> throw new IllegalStateException("Unknown thrust guard");
            };
            if (!valid) return false;
        }
        return true;
    }

    boolean powered() {
        var decision724 = BloodGate.Jets_powered_decision1.observe(committed);
        if (decision724.probe == 2) decision724 = decision724.observe(guards(BloodRules.airjet_power(getCurrentTick(), thrustUntil, player.isSneaking(), player.getWorld() == world, player.isInsideVehicle())));
        return decision724.accept();
    }

    boolean ownsGlide() {
        var policy = BloodGate.Jets_ownsGlide;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> glide;
                case 2 -> powered();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        // The accepted launch already supplied the first tick of thrust.
        double[] view = new double[3];
        int phase = BloodRules.airjet_plume(0, powered(), getRunningTicks(), view);
        if (phase == BloodRules.COMBOJET_OP_THRUST) phase = BloodRules.airjet_plume(phase, thrust(), 0, view);
        if (phase == BloodRules.COMBOJET_OP_REMOVE) { remove(); return; }
        Location plume = player.getLocation().add(0, view[0], 0);
        var gate1355 = BloodGate.Jets_progress_gate1.observe(CastChecks.permitted(this, plume));
        if (gate1355.probe == 2) gate1355 = gate1355.observe(reactAt(plume));
        if (gate1355.accept()) { remove(); return; }
        playFirebendingParticles(plume, (int) view[1], view[2], view[2], view[2]);
        emitFirebendingLight(plume);
        if (BloodRules.combojet_jets(phase, true, getRunningTicks()) == BloodRules.COMBOJET_OP_SOUND) playFirebendingSound(plume);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        var effectGate235 = BloodGate.Jets_remove_effect1.observe(glide);
        if (effectGate235.probe == 2) effectGate235 = effectGate235.observe(player.isGliding());
        if (effectGate235.accept()) player.setGliding(false);
        if (committed) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Jets_consumesSustainedStamina.observe(powered()).accept(); }
    @Override public String getName() { return "Jets"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Jets.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Jets.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Jets.isCollidable; }
    @Override public ElementalPart elementAt(Location point) { return committed ? ElementalPart.FLAME : ElementalPart.NONE; }
}
