package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ContactFields;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.util.UiColors;

/** FireBlast melts an EarthBlast in flight or on its trail. Earth aims the resulting hot boulder. */
public final class MoltenSiege extends CooperativeMove {
    private final double[] shape = new double[10];
    private int sizeIndex;
    private final double[] plan = new double[8];
    private static final Display.Brightness GLOW = new Display.Brightness(15, 15);
    private static final ElementalPart MOLTEN = ElementalPart.of(ElementalPart.Matter.LAVA,
            ElementalPart.State.LAUNCHED, ElementalPart.Effect.HEAT);

    private enum Step { MOVED, IMPACT, STOP }

    private static final class Rock {
        final BlockDisplay display;
        Location at;
        Vector velocity;
        final double[] sweep = new double[99];

        Rock(BlockDisplay display, Location at) {
            this.display = display;
            this.at = at;
        }
    }

    private final DisplayMotion motion = new DisplayMotion();
    private final List<Rock> shards = new ArrayList<>();
    private final Set<UUID> struck = new HashSet<>();
    private Location center;
    private Rock rock;
    private int fragmentAge;
    private double radius, distance;

    public MoltenSiege(Player player) { super(player); }

    @Override protected boolean prepare() {
        center = contact();
        // Keep a low shot at its actual point of contact. Grow only as far as the free space permits.
        int options = BloodRules.solar_magma(shape);
        for (int i = 0; i < options; i++) {
            sizeIndex = i;
            radius = shape[i];
            if (room(true)) return true;
        }
        return false;
    }

    private boolean launchedStone(TempBlock layer) {
        var policy = BloodGate.MoltenSiege_launchedStone;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> layer != null;
                case 2 -> openerCast() != null;
                case 3 -> layer.getAbility().orElse(null) == openerCast();
                case 4 -> layer.isExposed();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean room(boolean handoff) {
        return permitted(center) && !BlockSource.liquidStopsFire(center.getBlock())
                && !AirShield.blocksAttack(this, center)
                && CastChecks.clearBody(this, partner(), BoundingBox.of(center.toVector(), radius, radius, radius),
                        handoff ? block -> launchedStone(TempBlock.get(block))
                                || openerCast() instanceof EarthBlast shot && shot.liveLegacyStone(block) : null)
                && !isRemoved();
    }

    @Override protected boolean activate() {
        Location fire = arrival();
        var gate2239 = BloodGate.MoltenSiege_activate_gate1.observe(permitted(fire));
        if (gate2239.probe == 2) gate2239 = gate2239.observe(BlockSource.liquidStopsFire(fire.getBlock()));
        if (gate2239.probe == 3) gate2239 = gate2239.observe(room(true));
        if (gate2239.accept()) return false;
        double[] rays = new double[11];
        boolean touching = BloodRules.solar_handoff(center.getX(), center.getY(), center.getZ(),
                fire.getX(), fire.getY(), fire.getZ(), rays);
        Vector path = new Vector(rays[8], rays[9], rays[10]);
        return AirMovementRoute.permitted(this, partner(), fire, path)
                && !AirShield.blocksAttack(this, fire, center)
                && (touching || openerCast() instanceof EarthBlast shot && shot.liveLegacyStone(center.getBlock())
                        && AirMovementRoute.clearFromSource(this, partner(), center,
                                new Vector(rays[2], rays[3], rays[4]), rays[1])
                        || BlockSource.clearAim(fire, new Vector(rays[5], rays[6], rays[7]), rays[0], this::launchedStone))
                && !isRemoved();
    }

    private boolean permitted(Location at) {
        Player other = partner();
        var decision1053 = BloodGate.MoltenSiege_permitted_decision1.observe(CastChecks.permitted(this, at));
        if (decision1053.probe == 2) decision1053 = decision1053.observe(other == null);
        if (decision1053.probe == 3) decision1053 = decision1053.observe(other == player);
        if (decision1053.probe == 4) decision1053 = decision1053.observe(other.getWorld() == at.getWorld());
        if (decision1053.probe == 5) decision1053 = decision1053.observe(RegionProtection.isRegionProtected(other, at, this));
        if (decision1053.probe == 6) decision1053 = decision1053.observe(isRemoved());
        return decision1053.accept();
    }

    private void prompt(String text) {
        ChatUtil.sendActionBar(UiColors.hint(getElement().getColor(), getName(), UiColors.TITLE, text), player);
    }

    // EarthBlast retires its own moving block on commit. Recheck the real clearance before spawning.
    private boolean form() {
        if (!room(false)) return false;
        BlockDisplay display = MovingBlock.spawn(this, center, Material.MAGMA_BLOCK.createBlockData(), (float) shape[5 + sizeIndex]);
        if (display == null) return false;
        rock = new Rock(display, center);
        var gate2240 = BloodGate.MoltenSiege_form_gate1.observe(room(false));
        if (gate2240.probe == 2) gate2240 = gate2240.observe(display.isValid());
        if (gate2240.accept()) return false;
        display.setBrightness(GLOW);
        center.getWorld().playSound(center, Sound.BLOCK_LAVA_POP, 1, .6f);
        center.getWorld().spawnParticle(Particle.FLAME, center, 32, shape[7 + sizeIndex], shape[7 + sizeIndex], shape[7 + sizeIndex], .045);
        return true;
    }

    @Override protected boolean acceptsPunch(Player actor) {
        return BloodRules.solar_punch(actor == player, rock != null, rock != null && rock.velocity != null);
    }

    @Override protected void trigger(Player actor) {
        var gate2241 = BloodGate.MoltenSiege_trigger_gate1.observe(room(false));
        if (gate2241.probe == 2) gate2241 = gate2241.observe(rock.display.isValid());
        if (gate2241.accept()) { remove(); return; }
        Location aim = BlockSource.projectileAim(player, shape[2], shape[3], this::enemy);
        var gate2242 = BloodGate.MoltenSiege_trigger_gate2.observe(aim == null);
        if (gate2242.probe == 2) gate2242 = gate2242.observe(isRemoved());
        if (gate2242.probe == 3) gate2242 = gate2242.observe(aim.getWorld() != center.getWorld());
        if (gate2242.accept()) return;
        double[] launch = new double[3];
        if (!BloodRules.solar_launch(aim.getX(), aim.getY(), aim.getZ(),
                center.getX(), center.getY(), center.getZ(), launch)) return;
        rock.velocity = new Vector(launch[0], launch[1], launch[2]);
        motion.launched();
        center.getWorld().playSound(center, Sound.ENTITY_BLAZE_SHOOT, 1, .65f);
        prompt("Launched");
    }

    @Override protected void advance(int tick) {
        Vector velocity = rock == null ? null : rock.velocity;
        int commands = BloodRules.solar_molten(tick, !shards.isEmpty(), fragmentAge, rock != null,
                velocity != null, distance, velocity == null ? 0 : velocity.getX(),
                velocity == null ? 0 : velocity.getY(), velocity == null ? 0 : velocity.getZ(), plan);
        int seconds = (int) plan[0];
        for (; commands != 0; commands >>>= 4) {
            switch (commands & 15) {
                case 1 -> { if (!form()) { remove(); return; } }
                case 2 -> { var liveBranch649 = BloodGate.MoltenSiege_advance_branch1.observe(room(false));
                if (liveBranch649.probe == 2) liveBranch649 = liveBranch649.observe(rock.display.isValid());
                if (liveBranch649.accept()) { remove(); return; } }
                case 3 -> fly();
                case 4 -> { fragmentAge = (int) plan[1]; scatter(); }
                case 5 -> prompt("Aim and punch to launch · " + seconds + "s");
                case 6 -> center.getWorld().spawnParticle(Particle.LAVA, center.clone().add(0, radius, 0), 1, .4, .04, .4, 0);
                case 7 -> { remove(); return; }
            }
        }
    }

    /** A guard consumes the shot without triggering its impact. */
    private Step travel(Rock piece, Vector delta, double radius, double damage) {
        var gate2243 = BloodGate.MoltenSiege_travel_gate1.observe(piece.display.isValid());
        if (gate2243.probe == 2) gate2243 = gate2243.observe(permitted(piece.at));
        if (gate2243.probe == 3) gate2243 = gate2243.observe(CastChecks.clearBody(this, partner(), BoundingBox.of(piece.at.toVector(), radius, radius, radius), null));
        if (gate2243.probe == 4) gate2243 = gate2243.observe(isRemoved());
        if (gate2243.accept()) return Step.STOP;
        double[] sweep = piece.sweep;
        int end = BloodRules.solar_flight(piece.at.getX(), piece.at.getY(), piece.at.getZ(),
                delta.getX(), delta.getY(), delta.getZ(), radius, sweep);
        if (end < 0) return Step.STOP;
        Vector step = new Vector(sweep[0], sweep[1], sweep[2]);
        for (int i = 6, corner = 24; i < end; i += 3, corner += 12) {
            Location next = piece.at.clone();
            next.setX(sweep[i]);
            next.setY(sweep[i+1]);
            next.setZ(sweep[i+2]);
            if (!permitted(next)) return Step.STOP;
            for (int j = corner; j < corner + 12; j += 3) {
                Location probe = next.clone();
                probe.setX(sweep[j]);
                probe.setY(sweep[j+1]);
                probe.setZ(sweep[j+2]);
                if (!BlockSource.loaded(probe)) return Step.STOP;
            }
            if (!AirMovementRoute.clear(this, partner(), piece.at, step, radius)) {
                boolean valid = !isRemoved();
                int action = BloodRules.solar_contact(false, valid,
                        valid && AirMovementRoute.permitted(this, partner(), piece.at, step), false);
                return action == 1 ? Step.IMPACT : Step.STOP;
            }
            var gate2244 = BloodGate.MoltenSiege_travel_gate2.observe(isRemoved());
            if (gate2244.probe == 2) gate2244 = gate2244.observe(AirShield.blocksAttack(this, piece.at, next));
            if (gate2244.probe == 3) gate2244 = gate2244.observe(ContactFields.intercept(this, next, MOLTEN, delta));
            if (gate2244.probe == 4) gate2244 = gate2244.observe(isRemoved());
            if (gate2244.probe == 5) gate2244 = gate2244.observe(BlockSource.liquidStopsFire(next.getBlock()));
            if (gate2244.accept()) return Step.STOP;
            Location previous = piece.at;
            piece.at = next;
            for (var body : ProjectileContact.between(this, previous, next, radius)) {
                if (!(body instanceof LivingEntity target)) continue;
                var decision1054 = BloodGate.MoltenSiege_travel_decision1.observe(struck.contains(target.getUniqueId()));
                if (decision1054.probe == 2) decision1054 = decision1054.observe(enemy(target));
                boolean eligible = decision1054.accept();
                var decision1055 = BloodGate.MoltenSiege_travel_decision2.observe(eligible);
                if (decision1055.probe == 2) decision1055 = decision1055.observe(AirShield.blocksAttack(this, target.getLocation()));
                boolean guarded = decision1055.accept();
                int action = BloodRules.solar_contact(true, eligible && !guarded && !isRemoved(), eligible, guarded);
                if (action == 0) continue;
                if (action == 2) return Step.STOP;
                struck.add(target.getUniqueId());
                DamageHandler.damageEntityConfirmed(target, damage, this);
                return Step.IMPACT;
            }
        }
        if (!MovingBlock.move(this, piece.display, piece.at, motion.due())) return Step.STOP;
        piece.at.getWorld().spawnParticle(Particle.FLAME, piece.at, (int) sweep[piece == rock ? 97 : 98],
                sweep[96], sweep[96], sweep[96], .01);
        return Step.MOVED;
    }

    private void fly() {
        double nextDistance = plan[2];
        boolean atLimit = plan[0] != 0;
        Step result = travel(rock, new Vector(plan[5], plan[6], plan[7]), radius, plan[4]);
        if (isRemoved()) return;
        int action = BloodRules.breach_impact(false, result.ordinal(), atLimit);
        if (action == -2) { remove(); return; }
        distance = nextDistance;
        if (action == 0) return;
        Location impact = rock.at;
        rock.display.remove();
        rock = null;
        if (!permitted(impact)) { remove(); return; }
        impact.getWorld().playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, .95f, .85f);
        var magma = Material.MAGMA_BLOCK.createBlockData();
        impact.getWorld().spawnParticle(Particle.BLOCK, impact, 42, .6, .6, .6, .08, magma);
        impact.getWorld().spawnParticle(Particle.FLAME, impact, 27, .38, .38, .38, .09);
        double[] rays = new double[8 * 4];
        int angles = BloodRules.solar_angles(2, 0, Math.PI, rays);
        for (int i = 0; i < angles; i++) {
            double angle = rays[4 * i + 3];
            rays[4 * i] = Math.cos(angle);
            rays[4 * i + 2] = Math.sin(angle);
        }
        int count = BloodRules.joint_rays(1, rays);
        for (int i = 0; i < count && !isRemoved(); i++) {
            BlockDisplay chip = MovingBlock.spawn(this, impact, magma, (float) shape[9]);
            if (chip == null) continue;
            Rock shard = new Rock(chip, impact);
            shards.add(shard);
            chip.setBrightness(GLOW);
            shard.velocity = new Vector(rays[4 * i], rays[4 * i + 1], rays[4 * i + 2]);
        }
        motion.launched();
        if (shards.isEmpty()) remove();
    }

    private void scatter() {
        for (Rock shard : List.copyOf(shards)) {
            Step result = travel(shard, shard.velocity, shape[4], plan[4]);
            if (isRemoved()) return;
            if (BloodRules.breach_impact(true, result.ordinal(), false) == 2) {
                shard.velocity.setX(shard.sweep[3]).setY(shard.sweep[4]).setZ(shard.sweep[5]);
            } else {
                shards.remove(shard);
                shard.display.remove();
            }
        }
        if (shards.isEmpty()) remove();
    }

    @Override public Location getLocation() {
        if (rock != null) return rock.at.clone();
        if (shards != null && !shards.isEmpty()) return shards.getFirst().at.clone();
        return center == null ? super.getLocation() : center.clone();
    }

    @Override protected void cleanup() {
        if (rock != null) rock.display.remove();
        for (Rock shard : shards) shard.display.remove();
        shards.clear();
    }
}
