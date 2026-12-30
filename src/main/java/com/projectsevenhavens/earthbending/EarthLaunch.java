package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ExplosionDebris;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.SourceFocus;
import com.projectsevenhavens.wilds.Wilds;

/** Charge an exposed patch, then deliver one grounded radial impulse. The rising caps are cosmetic. */
public final class EarthLaunch extends StoneCast {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private record Rising(Location base, BlockDisplay model) {}
    private final List<Rising> rocks = new ArrayList<>();
    private final List<BlockDisplay> chargePieces = new ArrayList<>();
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("CancelCooldown") private int cancelTicks;
    @Attribute(Attribute.CHARGE_DURATION) private int chargeTicks;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.KNOCKBACK) private double horizontal;
    @Attribute(Attribute.KNOCKUP) private double vertical;
    private final int hold;
    private final double[] site = new double[4];
    private long fired;
    private Block source;
    private EarthLayers.Source snapshot;
    private boolean ready, charging;

    public EarthLaunch(Player player) {
        super(player);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EarthLaunch_Cooldown);
        cancelTicks = Wilds.ticks(this, "cancel-cooldown", BloodTuning.Wilds_EarthLaunch_CancelCooldown);
        chargeTicks = Wilds.ticks(this, "charge", BloodTuning.Wilds_EarthLaunch_Charge);
        hold = BloodRules.finaldigging_launch(Wilds.ticks(this, "hold-duration", BloodTuning.Wilds_EarthLaunch_HoldDuration), site);
        radius = Wilds.number(this, "radius", BloodTuning.Wilds_EarthLaunch_Radius);
        damage = Wilds.number(this, "damage", BloodTuning.Wilds_EarthLaunch_Damage);
        horizontal = Wilds.number(this, "horizontal-force", BloodTuning.Wilds_EarthLaunch_HorizontalForce);
        vertical = Wilds.number(this, "vertical-force", BloodTuning.Wilds_EarthLaunch_VerticalForce);
        open(this::prepare);
    }

    private boolean exposed(Block ground) {
        var gate673 = BloodGate.EarthLaunch_exposed_gate1.observe(EarthColumnGuard.canCaptureDrySource(this, ground));
        if (gate673.probe == 2) gate673 = gate673.observe(ground.getType().isSolid());
        if (gate673.accept()) return false;
        Block above = ground.getRelative(BlockFace.UP);
        var decision429 = BloodGate.EarthLaunch_exposed_decision1.observe(EarthColumnGuard.canReadDryCell(this, above));
        if (decision429.probe == 2) decision429 = decision429.observe(above.isPassable());
        return decision429.accept();
    }

    private boolean prepare() {
        // This is a fixed rupture site, never a search for a different nearby target.
        source = EarthAim.target(player, site[0]);
        var gate674 = BloodGate.EarthLaunch_prepare_gate1.observe(source == null);
        if (gate674.probe == 2) gate674 = gate674.observe(exposed(source));
        if (gate674.accept()) return false;
        snapshot = new EarthLayers.Source(source);
        origin = source.getLocation().add(.5, site[3], .5);
        start(false);
        var gate675 = BloodGate.EarthLaunch_prepare_gate2.observe(valid());
        if (gate675.probe == 2) gate675 = gate675.observe(source.equals(EarthAim.target(player, site[0])));
        if (gate675.accept()) return false;
        charging = true;
        dust(origin, 14, .6, .1);
        return true;
    }

    private boolean valid() {
        var decision430 = BloodGate.EarthLaunch_valid_decision1.observe(selected());
        if (decision430.probe == 2) decision430 = decision430.observe(origin.getWorld() == player.getWorld());
        if (decision430.probe == 3) decision430 = decision430.observe(BloodRules.finaldigging_hold(getRunningTicks(), hold, true) != 0);
        if (decision430.probe == 4) decision430 = decision430.observe(player.getLocation().distanceSquared(origin) <= site[1]);
        if (decision430.probe == 5) decision430 = decision430.observe(exposed(source));
        if (decision430.probe == 6) decision430 = decision430.observe(snapshot.matches(source));
        if (decision430.probe == 7) decision430 = decision430.observe(CastChecks.permitted(this, origin));
        return decision430.accept();
    }


    private void dust(Location at, int amount, double width, double height) {
        if (CastChecks.permitted(this, at))
            at.getWorld().spawnParticle(Particle.BLOCK, at, amount, width, height, width, .015, snapshot.data());
    }

    private void charge() {
        double[] cue = new double[22];
        double fraction = BloodRules.deep_launch_charge(getRunningTicks(), chargeTicks, radius, ready, DisplayMotion.TICKS, Math.PI, cue);
        if (cue[1] != 0) {
            ready = true;
            origin.getWorld().spawnParticle(Particle.CRIT, origin, 6, .25, .25, .25, .02);
            sound(origin, Sound.BLOCK_AMETHYST_BLOCK_CHIME, .6f, .6f);
        }
        if (cue[2] != 0) SourceFocus.earth(player, source, snapshot.data());
        if (cue[3] != 0) {
            double reach = cue[0];
            // Keep the growing charge readable without spraying the entire ring every tick.
            for (int i = 0; i < 8 && !isRemoved(); i++) {
                double angle = cue[9 + i];
                Location rim = origin.clone().add(reach * Math.cos(angle), 0, reach * Math.sin(angle));
                var effectGate113 = BloodGate.EarthLaunch_charge_effect1.observe(ready);
                if (effectGate113.probe == 2) effectGate113 = effectGate113.observe(unobstructed(origin, rim));
                if (effectGate113.accept()) dust(rim, (int) cue[5], .08, cue[6]);
            }
            if (!ready) dust(origin, (int) cue[7], cue[8], .05);
        }
        if (cue[4] == 0) return;
        for (int i = 0; i < 5 && !isRemoved(); i++) {
            double angle = cue[17 + i];
            Location at = origin.clone().add(Math.cos(angle) * .32, .03 + (.1 + .06 * Math.sin(angle * 2)) * fraction,
                    Math.sin(angle) * .32);
            if (i == chargePieces.size()) {
                BlockDisplay chip = show(at, snapshot.data(), .12f);
                if (chip == null) break;
                chargePieces.add(chip);
            } else if (!MovingBlock.move(this, chargePieces.get(i), at,
                    displayMotion.position(i, chargePieces.get(i), at))) {
                hide(chargePieces.remove(i));
                break;
            }
        }
    }

    void release() {
        input(() -> {
            var gate676 = BloodGate.EarthLaunch_release_gate1.observe(committed);
            if (gate676.probe == 2) gate676 = gate676.observe(charging);
            if (gate676.accept()) return;
            var gate677 = BloodGate.EarthLaunch_release_gate2.observe(player.isSneaking());
            if (gate677.probe == 2) gate677 = gate677.observe(valid());
            if (gate677.probe == 3) gate677 = gate677.observe(DynamicSources.visibleEarth(GeneralMethods.getBendingEye(player), source, site[2]));
            if (gate677.accept()) {
                remove();
                return;
            }
            charging = false;
            if (!pay()) { remove(); return; }
            fired = getCurrentTick();
            for (BlockDisplay display : chargePieces) hide(display);
            chargePieces.clear();
            bPlayer.addCooldown(this);
            var gate678 = BloodGate.EarthLaunch_release_gate3.observe(isRemoved());
            if (gate678.probe == 2) gate678 = gate678.observe(exposed(source));
            if (gate678.probe == 3) gate678 = gate678.observe(snapshot.matches(source));
            if (gate678.accept()) { remove(); return; }
            double[] burst = new double[6];
            double reach = BloodRules.finaldigging_rupture(getRunningTicks(), chargeTicks, radius, burst);
            double charge = burst[0];
            dust(origin, 38, burst[1], .4);
            sound(origin, Sound.BLOCK_DRIPSTONE_BLOCK_BREAK, 1, .6f);
            Set<Block> shown = new HashSet<>();
            boolean shocked = false;
            double[] motion = new double[3];
            for (var body : origin.getWorld().getNearbyEntities(origin, reach, reach, reach)) {
                if (isRemoved()) return;
                if (!(body instanceof LivingEntity target)) continue;
                var liveBranch309 = BloodGate.EarthLaunch_release_branch1.observe(Wilds.hostile(this, target));
                if (liveBranch309.probe == 2) liveBranch309 = liveBranch309.observe(ProjectileContact.overlapsSphere(origin, reach, target.getBoundingBox()));
                if (liveBranch309.accept()) continue;
                Location feet = target.getLocation();
                var gate679 = BloodGate.EarthLaunch_release_gate4.observe(Math.abs(feet.getY() - origin.getY()) >= burst[3]);
                if (gate679.probe == 2) gate679 = gate679.observe(AirShield.blocksAttack(this, feet));
                if (gate679.probe == 3) gate679 = gate679.observe(unobstructed(origin.clone().add(0, burst[4], 0), feet.clone().add(0, target.getHeight() * burst[5], 0)));
                if (gate679.accept()) continue;
                Block ground = contact(target);
                if (ground == null) continue;
                double force = BloodRules.finaldigging_force(charge, horizontal, vertical, damage,
                        feet.getX() - origin.getX(), feet.getZ() - origin.getZ(), motion);
                Vector push = new Vector(motion[0], motion[1], motion[2]);
                var gate680 = BloodGate.EarthLaunch_release_gate5.observe(DamageHandler.damageEntityConfirmed(target, force, this));
                if (gate680.probe == 2) gate680 = gate680.observe(isRemoved());
                if (gate680.probe == 3) gate680 = gate680.observe(impulse(target, feet, push));
                if (gate680.accept()) continue;
                shocked = true;
                var gate681 = BloodGate.EarthLaunch_release_gate6.observe(shown.size() >= burst[2]);
                if (gate681.probe == 2) gate681 = gate681.observe(exposed(ground));
                if (gate681.probe == 3) gate681 = gate681.observe(shown.add(ground));
                if (gate681.accept()) continue;
                Location base = ground.getLocation().add(.5, .5, .5);
                BlockDisplay block = show(base, ground.getBlockData(), 1);
                if (block != null) rocks.add(new Rising(base, block));
            }
            var effectGate114 = BloodGate.EarthLaunch_release_effect1.observe(shocked);
            if (effectGate114.probe == 2) effectGate114 = effectGate114.observe(isRemoved());
            if (effectGate114.probe == 3) effectGate114 = effectGate114.observe(AirShield.blocksAttack(this, origin));
            if (effectGate114.accept())
                ExplosionDebris.burst(this, origin, snapshot.data().getMaterial());
        });
    }

    @Override public void progress() {
        if (!committed) {
            var effectGate115 = BloodGate.EarthLaunch_progress_effect1.observe(player.isSneaking());
            if (effectGate115.probe == 2) effectGate115 = effectGate115.observe(valid());
            if (effectGate115.accept()) remove();
            else charge();
            return;
        }
        long age = getCurrentTick() - fired;
        double[] motion = new double[1];
        int phase = BloodRules.rocks_eruption(age, DisplayMotion.TICKS, motion);
        var gate682 = BloodGate.EarthLaunch_progress_gate1.observe(phase < 0);
        if (gate682.probe == 2) gate682 = gate682.observe(CastChecks.maintain(this, false));
        if (gate682.accept()) { remove(); return; }
        double rise = motion[0];
        for (int i = 0; i < rocks.size(); i++) {
            Rising rock = rocks.get(i);
            Location next = rock.base.clone().add(0, rise, 0);
            var decision431 = BloodGate.EarthLaunch_progress_decision1.observe(phase == 1);
            if (decision431.probe == 2) decision431 = decision431.observe(displayMotion.position(i, rock.model, next));
            boolean draw = decision431.accept();
            var gate683 = BloodGate.EarthLaunch_progress_gate2.observe(CastChecks.permitted(this, rock.base));
            if (gate683.probe == 2) gate683 = gate683.observe(MovingBlock.move(this, rock.model, next, draw));
            if (gate683.accept()) {
                remove();
                return;
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        var decision432 = BloodGate.EarthLaunch_remove_decision1.observe(charging);
        if (decision432.probe == 2) decision432 = decision432.observe(committed);
        if (decision432.probe == 3) decision432 = decision432.observe(CastChecks.active(this));
        boolean cancelled = decision432.accept();
        super.remove();
        if (cancelled) bPlayer.addCooldown(getName(), BloodRules.deep_cooldown(cancelTicks));
    }

    @Override public String getName() { return "EarthLaunch"; }
    @Override public long getCooldown() { return cooldown; }
}
