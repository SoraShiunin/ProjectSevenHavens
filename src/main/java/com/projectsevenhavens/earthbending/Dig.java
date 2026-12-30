package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.BloodTuning;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import com.projectsevenhavens.wilds.Wilds;

/** Steered excavation around the swimmer's eyes. The velocity event decides whether each step commits. */
public final class Dig extends EarthAbility {
    private static final int CAP = BloodTuning.Constant_Dig_CAP;
    private Location last;
    private int duration, slot, opened;
    private boolean paid, swimming;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public Dig(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            var gate568 = BloodGate.Dig_Dig_gate1.observe(TunnelCut.mobile(this));
            if (gate568.probe == 2) gate568 = gate568.observe(player.isSwimming());
            if (gate568.probe == 3) gate568 = gate568.observe(hasAbility(player, EarthMole.class));
            if (gate568.accept()) return;
            last = player.getLocation();
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Dig_Cooldown);
            speed = Wilds.number(this, "speed", BloodTuning.Wilds_Dig_Speed);
            duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_Dig_Duration);
            var face = TunnelCut.select(this, EarthAim.target(player, 4));
            var gate569 = BloodGate.Dig_Dig_gate2.observe(grounded());
            if (gate569.probe == 2) gate569 = gate569.observe(face == null);
            if (gate569.accept()) return;
            start(false);
            var effectGate89 = BloodGate.Dig_Dig_effect1.observe(CastChecks.active(this));
            if (effectGate89.probe == 2) effectGate89 = effectGate89.observe(face.matches(this));
            if (effectGate89.probe == 3) effectGate89 = effectGate89.observe(grounded());
            if (effectGate89.accept()) remove();
        });
    }

    private boolean grounded() {
        Location feet = player.getLocation().subtract(0, .1, 0);
        if (!EarthAim.loaded(feet)) return false;
        var support = feet.getBlock();
        if (support.getType() == org.bukkit.Material.SNOW) support = support.getRelative(0, -1, 0);
        return TunnelCut.earth(this, support);
    }

    private boolean inControl() {
        var policy = BloodGate.Dig_inControl;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.maintain(this, true);
                case 2 -> player.isSneaking();
                case 3 -> bPlayer.canCurrentlyBendWithWeapons();
                case 4 -> bPlayer.getCurrentSlot() + 1 == slot;
                case 5 -> CastChecks.bound(this, slot);
                case 6 -> TunnelCut.mobile(this);
                case 7 -> player.getWorld() == last.getWorld();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private double leashSquared;

    private boolean holding() {
        var policy = BloodGate.Dig_holding;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> inControl();
                case 2 -> player.getLocation().distanceSquared(last) <= leashSquared;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override public void progress() {
        double[] plan = new double[9];
        int action = inControl() ? BloodRules.finaldigging_dive(getRunningTicks(), duration,
                opened, CAP, paid, player.getLocation().distanceSquared(last), plan) : 0;
        var gate570 = BloodGate.Dig_progress_gate1.observe(action == 0);
        if (gate570.probe == 2) gate570 = gate570.observe(action == 1);
        if (gate570.probe == 3) gate570 = gate570.observe(grounded());
        if (gate570.accept()) {
            remove();
            return;
        }
        var target = TunnelCut.select(this, EarthAim.target(player, plan[6]));
        if (target == null) {
            var effectGate90 = BloodGate.Dig_progress_effect1.observe(paid);
            if (effectGate90.probe == 2) effectGate90 = effectGate90.observe(CastChecks.active(this));
            if (effectGate90.accept())
                CastChecks.moveSelf(this, GeneralMethods.getBendingEye(player).getDirection().multiply(plan[3]));
            remove();
            return;
        }
        leashSquared = plan[4];
        // Spigot may clear the swimming flag between dry-land ticks. Never retain it beyond the ride.
        if (!player.isSwimming()) {
            swimming = true;
            player.setSwimming(true);
        }
        var gate571 = BloodGate.Dig_progress_gate2.observe(holding());
        if (gate571.probe == 2) gate571 = gate571.observe(player.isSwimming());
        if (gate571.probe == 3) gate571 = gate571.observe(target.matches(this));
        if (gate571.accept()) { remove(); return; }
        Location eye = GeneralMethods.getBendingEye(player);
        last = player.getLocation();
        Vector direction = eye.getDirection();
        double[] travel = new double[3];
        com.projectsevenhavens.util.BloodRules.soil_stride(direction.getX(), direction.getY(), direction.getZ(), speed, true, travel);
        Vector motion = new Vector(travel[0], travel[1], travel[2]);
        try (var cut = new TunnelCut(this)) {
            if (!cut.sphere(eye, plan[0], (int) plan[1]) || !paid && cut.count() < plan[7]
                    || !CastChecks.canMove(this, player, motion)
                    || !GeneralMethods.tryDirectMotion(this, player, motion, (entity, adjusted) ->
                            entity == player && holding() && player.getLocation().distanceSquared(last) < plan[5]
                            && adjusted.lengthSquared() > plan[8] && CastChecks.canMove(this, player, adjusted)
                            && cut.intact() && (paid || CastChecks.pay(this)))) {
                remove();
                return;
            }
            paid = true;
            opened += cut.count();
            cut.commit();
        }
        if (!isRemoved()) SpiritBuffs.maintain(player, this, PotionEffectType.NIGHT_VISION, 1);
        var effectGate91 = BloodGate.Dig_progress_effect2.observe(isRemoved());
        if (effectGate91.probe == 2) effectGate91 = effectGate91.observe(plan[2] != 0);
        if (effectGate91.accept())
            eye.getWorld().spawnParticle(Particle.CRIT, eye, 5, .55, .55, .55, .01);
    }

    @Override public void remove() {
        var gate572 = BloodGate.Dig_remove_gate1.observe(isRemoved());
        if (gate572.probe == 2) gate572 = gate572.observe(player == null);
        if (gate572.accept()) return;
        super.remove();
        var effectGate92 = BloodGate.Dig_remove_effect1.observe(swimming);
        if (effectGate92.probe == 2) effectGate92 = effectGate92.observe(player.isSwimming());
        if (effectGate92.probe == 3) effectGate92 = effectGate92.observe(player.isInWater());
        if (effectGate92.accept()) player.setSwimming(false);
        SpiritBuffs.release(player, this, PotionEffectType.NIGHT_VISION);
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Dig_consumesSustainedStamina.observe(paid).accept(); }
    @Override public String getName() { return "Dig"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Dig.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Dig.isHarmlessAbility; }
    @Override public Location getLocation() { return last == null ? null : last.clone(); }
}
