package com.projectsevenhavens.waterbending.blood;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.BloodAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.UiColors;
import com.projectsevenhavens.wilds.Wilds;

/** The charge locks a body. The released pulse travels to the marked point and can miss. */
public final class BloodRip extends BloodAbility {
    private final SpiritDisplayParts charge = new SpiritDisplayParts(1);
    private LivingEntity target;
    private World world;
    private int slot;
    private double range, damage;
    private long releaseTick = -1;
    private EffectTravel.Flight shot;
    private Location impact;
    private record Shot(double damage, double padding, int count, double spread) {}
    private Shot released;
    private boolean closing;

    public BloodRip(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            world = player.getWorld();
            slot = bPlayer.getCurrentSlot();
            double[] limits = new double[2];
            BloodRules.plasma_rip_config(Wilds.number(this, "range", BloodTuning.Wilds_BloodRip_Range),
                    Wilds.number(this, "damage", BloodTuning.Wilds_BloodRip_Damage), limits);
            range = limits[0];
            damage = limits[1];
            target = BloodTargets.focus(this, range);
            if (target == null) return;
            start(false);
            var effectGate512 = BloodGate.BloodRip_BloodRip_effect1.observe(isStarted());
            if (effectGate512.probe == 2) effectGate512 = effectGate512.observe(focused());
            if (effectGate512.accept()) remove();
        });
    }

    private boolean focused() {
        var decision1278 = BloodGate.BloodRip_focused_decision1.observe(closing);
        if (decision1278.probe == 2) decision1278 = decision1278.observe(player.getWorld() == world);
        if (decision1278.probe == 3) decision1278 = decision1278.observe(bPlayer.getCurrentSlot() == slot);
        if (decision1278.probe == 4) decision1278 = decision1278.observe(CastChecks.maintain(this, true));
        if (decision1278.probe == 5) decision1278 = decision1278.observe(BloodTargets.focus(this, range) == target);
        if (decision1278.probe == 6) decision1278 = decision1278.observe(isRemoved());
        return decision1278.accept();
    }

    private long requiredTicks() {
        var max = target.getAttribute(Attribute.MAX_HEALTH);
        double maximum = max == null ? target.getHealth() : max.getValue();
        int base = Wilds.ticks(this, "charge", BloodTuning.Wilds_BloodRip_Charge);
        return BloodRules.plant_charge(target.getHealth(), maximum, damage, base);
    }

    public void release() {
        var decision1279 = BloodGate.BloodRip_release_decision1.observe(BloodRules.currentshift_phase(releaseTick, 1, slot, slot, false) != BloodRules.CURRENTSHIFT_OP_RELEASE);
        if (decision1279.probe == 2) decision1279 = decision1279.observe(closing);
        if (decision1279.probe == 3) decision1279 = decision1279.observe(isRemoved());
        if (decision1279.accept()) return;
        if (!focused()) { remove(); return; }
        long required = requiredTicks();
        long age = getRunningTicks();
        if (!BloodRules.seed_rip(age, required, true, new double[3])) { remove(); return; }
        boolean lethal = Wilds.flag(this, "can-kill", BloodTuning.Wilds_BloodRip_CanKill);
        double amount = BloodRules.plant_release(age, required, damage, lethal, lethal ? 0 : target.getHealth());
        double[] params = new double[5];
        for (int plan = BloodRules.currentshift_release(amount, params); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.CURRENTSHIFT_OP_RESERVE -> {
                    releaseTick = getCurrentTick();
                    charge.close();
                }
                case BloodRules.CURRENTSHIFT_OP_REMOVE -> { remove(); return; }
                case BloodRules.CURRENTSHIFT_OP_DEBIT -> {
                    var gate2678 = BloodGate.BloodRip_release_gate1.observe(focused());
                    if (gate2678.probe == 2) gate2678 = gate2678.observe(CastChecks.pay(this));
                    if (gate2678.accept()) { remove(); return; }
                }
                case BloodRules.CURRENTSHIFT_OP_LAUNCH -> {
                    impact = BloodTargets.center(target);
                    shot = new EffectTravel.Flight(GeneralMethods.getBendingEye(player), params[0]);
                    released = new Shot(params[1], params[2], (int) params[3], params[4]);
                }
                case BloodRules.CURRENTSHIFT_OP_HUD -> ChatUtil.sendActionBar("", player);
                case BloodRules.CURRENTSHIFT_OP_COOLDOWN -> bPlayer.addCooldown(this);
                default -> throw new IllegalStateException("Unknown BloodRip release step");
            }
        }
    }

    private void hit() {
        var decision1280 = BloodGate.BloodRip_hit_decision1.observe(BloodTargets.eligible(this, target));
        if (decision1280.probe == 2) decision1280 = decision1280.observe(target.getBoundingBox().expand(released.padding()).contains(impact.toVector()));
        if (decision1280.accept()) return;
        boolean lethal = Wilds.flag(this, "can-kill", BloodTuning.Wilds_BloodRip_CanKill);
        double amount = BloodRules.plasma_rip_hit(lethal, released.damage(), lethal ? 0 : target.getHealth());
        var gate2679 = BloodGate.BloodRip_hit_gate1.observe(amount > 0);
        if (gate2679.probe == 2) gate2679 = gate2679.observe(DamageHandler.damageEntityConfirmed(target, amount, this));
        if (gate2679.probe == 3) gate2679 = gate2679.observe(CastChecks.permitted(this, impact));
        if (gate2679.accept()) {
            world.spawnParticle(Particle.BLOCK, impact, released.count(),
                    released.spread(), released.spread(), released.spread(), 0, Material.REDSTONE_BLOCK.createBlockData());
        }
    }

    public void switched(int nextSlot) {
        if (BloodRules.currentshift_phase(releaseTick, 2, slot, nextSlot, false) == BloodRules.CURRENTSHIFT_OP_REMOVE) remove();
    }

    @Override public void progress() {
        if (BloodRules.currentshift_phase(releaseTick, 0, slot, slot, false) == BloodRules.CURRENTSHIFT_OP_FLIGHT) {
            var decision1281 = BloodGate.BloodRip_progress_decision1.observe(shot != null);
            if (decision1281.probe == 2) decision1281 = decision1281.observe(player.getWorld() == world);
            if (decision1281.probe == 3) decision1281 = decision1281.observe(CastChecks.maintain(this, false));
            if (decision1281.probe == 4) decision1281 = decision1281.observe(target.getWorld() == world);
            if (decision1281.probe == 5) decision1281 = decision1281.observe(target.isValid());
            if (decision1281.probe == 6) decision1281 = decision1281.observe(shot.advance(this, impact));
            boolean advanced = decision1281.accept();
            if (advanced) BloodTargets.pulse(shot.head());
            int action = BloodRules.plasma_flight(advanced, advanced && shot.arrived(), false, true);
            for (int plan = BloodRules.currentshift_arrival(action); plan != 0; plan >>>= 4) {
                switch (plan & 15) {
                    case BloodRules.CURRENTSHIFT_OP_CONSUME -> shot = null;
                    case BloodRules.CURRENTSHIFT_OP_HIT -> hit();
                    case BloodRules.CURRENTSHIFT_OP_REMOVE -> remove();
                    default -> throw new IllegalStateException("Unknown BloodRip flight step");
                }
            }
            return;
        }
        var gate2680 = BloodGate.BloodRip_progress_gate1.observe(player.isSneaking());
        if (gate2680.probe == 2) gate2680 = gate2680.observe(focused());
        if (gate2680.accept()) { remove(); return; }
        long required = requiredTicks();
        long age = getRunningTicks();
        double[] cue = new double[9];
        int smoke = BloodRules.plasma_rip_cue(age, required, cue);
        int display = BloodRules.currentshift_visual(smoke, cue);
        if (display == BloodRules.CURRENTSHIFT_OP_REMOVE) { remove(); return; }
        Location eye = GeneralMethods.getBendingEye(player);
        Vector aim = eye.getDirection();
        eye.setPitch(0);
        Vector side = eye.getDirection();
        Location hand = player.getLocation();
        double[] at = {hand.getX(), hand.getY(), hand.getZ()};
        BloodRules.plasma_hand(side.getX(), side.getZ(), aim.getX(), aim.getY(), aim.getZ(), at);
        hand.setX(at[0]);
        hand.setY(at[1]);
        hand.setZ(at[2]);
        hand.setYaw(0);
        hand.setPitch(0);
        if (!CastChecks.permitted(this, hand)) charge.hide(0);
        else if (charge.due(0)) {
            float size = (float) cue[1];
            Quaternionf rotation = new Quaternionf().rotateY((float) cue[3]).rotateZ((float) cue[6]);
            var part = charge.pose(0, hand, Material.REDSTONE_BLOCK, size, size, size, rotation)
                    ? charge.place(0, hand, Material.REDSTONE_BLOCK) : null;
            if (part != null) {
                if (part.getTeleportDuration() == 0) {
                    part.setBrightness(new Display.Brightness(15, 15));
                    DisplayMotion.smooth(part);
                    part.setShadowRadius(0);
                }
                DisplayMotion.transform(part, new Transformation(rotation.transform(new Vector3f((float) cue[5])), rotation,
                        new Vector3f(size), new Quaternionf()));
            }
        }
        var decision1282 = BloodGate.BloodRip_progress_decision2.observe((display >>> 4) == BloodRules.CURRENTSHIFT_OP_CUE);
        if (decision1282.probe == 2) decision1282 = decision1282.observe(closing);
        if (decision1282.accept()) {
            if (CastChecks.permitted(this, hand)) BloodTargets.pulse(hand);
            world.spawnParticle(Particle.SMOKE, BloodTargets.center(target), smoke, cue[7], cue[7], cue[7], cue[8]);
            String detail = (long) cue[4] + "%" + (cue[2] != 0 ? " · Release sneak" : "");
            ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TEXT, detail), player);
        }
    }

    @Override public void remove() {
        var gate2681 = BloodGate.BloodRip_remove_gate1.observe(closing);
        if (gate2681.probe == 2) gate2681 = gate2681.observe(isRemoved());
        if (gate2681.accept()) return;
        closing = true;
        charge.close();
        var effectGate513 = BloodGate.BloodRip_remove_effect1.observe(BloodRules.currentshift_phase(releaseTick, 3, slot, slot, isStarted()) == BloodRules.CURRENTSHIFT_OP_HUD);
        if (effectGate513.probe == 2) effectGate513 = effectGate513.observe(player.isOnline());
        if (effectGate513.accept()) ChatUtil.sendActionBar("", player);
        super.remove();
    }

    @Override public String getName() { return "BloodRip"; }
    @Override public Location getLocation() { return shot != null ? shot.head() : player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, BloodTuning.Wilds_BloodRip_Cooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.BloodRip.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.BloodRip.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.BloodRip.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.BloodRip.consumesSustainedStamina; }
}
