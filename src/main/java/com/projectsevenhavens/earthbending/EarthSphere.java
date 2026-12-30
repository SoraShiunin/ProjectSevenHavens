package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.SmallFireball;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** The surface underfoot supplies the shell's material without excavating the floor. */
public final class EarthSphere extends EarthAbility implements ComboAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final int PLATES = BloodTuning.Constant_EarthSphere_PLATES;
    private final double[] plateFrame = new double[1 + PLATES * 3];
    private static final Set<UUID> OPENING = new HashSet<>();
    private final List<BlockDisplay> shell = new ArrayList<>(PLATES);
    private final List<Vector3f> offsets = new ArrayList<>(PLATES);
    private final Quaternionf roll = new Quaternionf();
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.SPEED) private double climb;
    @Attribute("Power") private double maximum;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute(Attribute.CHARGE_DURATION) private int formation;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double health, renderedRadius;
    private int slot;
    private String binding;
    private boolean committed, climbing;
    private Location previous;
    private BlockData dust;

    public EarthSphere(Player player) {
        super(player);
        var decision466 = BloodGate.EarthSphere_EarthSphere_decision1.observe(bPlayer == null);
        if (decision466.probe == 2) decision466 = decision466.observe(hasAbility(player, EarthSphere.class));
        if (decision466.probe == 3) decision466 = decision466.observe(BloodTuning.Quota_EarthSphereCasts.admit(getAbilities(EarthSphere.class).size()));
        if (decision466.probe == 4) decision466 = decision466.observe(OPENING.add(player.getUniqueId()));
        if (decision466.accept()) return;
        try {
            var gate755 = BloodGate.EarthSphere_EarthSphere_gate1.observe(bPlayer.canBendIgnoreBinds(this));
            if (gate755.probe == 2) gate755 = gate755.observe(ShellInputs.validSpherePress(player));
            if (gate755.accept()) return;
            Block ground = foundation(player);
            if (ground == null) return;
            var source = new EarthLayers.Source(ground);
            double[] limits = new double[5];
            BloodRules.shape_shell_limits(Wilds.ticks(this, "duration", BloodTuning.Wilds_EarthSphere_Duration),
                    Wilds.ticks(this, "formation", BloodTuning.Wilds_EarthSphere_Formation),
                    Wilds.number(this, "radius", BloodTuning.Wilds_EarthSphere_Radius),
                    Wilds.number(this, "climb", BloodTuning.Wilds_EarthSphere_Climb),
                    Wilds.number(this, "health", BloodTuning.Wilds_EarthSphere_Health), limits);
            duration = (int) limits[0];
            formation = (int) limits[1];
            radius = limits[2];
            climb = limits[3];
            maximum = limits[4];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EarthSphere_Cooldown);
            slot = bPlayer.getCurrentSlot();
            binding = bPlayer.getBoundAbilityName();
            previous = player.getLocation();
            dust = source.data();
            start(false);
            if (!CastChecks.active(this)) return;
            BloodRules.shape_shell_limits(duration, formation, radius, climb, maximum, limits);
            health = maximum = limits[4];
            radius = limits[2];
            var gate756 = BloodGate.EarthSphere_EarthSphere_gate2.observe(form());
            if (gate756.probe == 2) gate756 = gate756.observe(bPlayer.canBendIgnoreBinds(this));
            if (gate756.probe == 3) gate756 = gate756.observe(ground.equals(foundation(player)));
            if (gate756.probe == 4) gate756 = gate756.observe(CastChecks.permitted(this, ground.getLocation()));
            if (gate756.probe == 5) gate756 = gate756.observe(source.matches(ground));
            if (gate756.probe == 6) gate756 = gate756.observe(CastChecks.active(this));
            if (gate756.probe == 7) gate756 = gate756.observe(selected());
            if (gate756.probe == 8) gate756 = gate756.observe(player.getWorld() != previous.getWorld());
            if (gate756.probe == 9) gate756 = gate756.observe(player.getLocation().distanceSquared(previous) > StoneCast.ANCHOR_DRIFT_SQ);
            if (gate756.probe == 10) gate756 = gate756.observe(Stamina.spend(this, false));
            if (gate756.accept()) { remove(); return; }
            committed = true;
            if (!isRemoved()) {
                ChatUtil.castStarted(this);
                playEarthbendingSound(previous);
            }
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    /** Test the collision surface at the feet, never a lower layer through a gap or a bridge. */
    static Block foundation(Player player) {
        long plan = BloodRules.starpush_foundation(false, 0, 0, StoneCast.SUPPORT_GAP);
        Location feet = null;
        Block block = null;
        while (plan != 0) {
            int op = (int) (plan & 15);
            plan >>>= 4;
            switch (op) {
                case 1 -> { if (player.isFlying()) return null; }
                case 2 -> { if (player.isInsideVehicle()) return null; }
                case 3 -> { if (player.isGliding()) return null; }
                case 4 -> { if (player.isSwimming()) return null; }
                case 5 -> { if (player.isInWater()) return null; }
                case 6 -> { if (player.isRiptiding()) return null; }
                case 7 -> { if (hasAbility(player, EarthSurf.class)) return null; }
                case 8 -> {
                    feet = player.getLocation();
                    Location below = feet.clone().subtract(0, StoneCast.SUPPORT_GAP, 0);
                    if (!BlockSource.loaded(below) || !player.getWorld().getWorldBorder().isInside(below)) return null;
                    block = below.getBlock();
                }
                case 9 -> {
                    var gate757 = BloodGate.EarthSphere_foundation_gate1.observe(block.getType().isSolid());
                    if (gate757.probe == 2) gate757 = gate757.observe(block.isLiquid());
                    if (gate757.probe == 3) gate757 = gate757.observe(EarthPatch.canSelect(player, "EarthSphere", block));
                    if (gate757.accept()) return null;
                }
                case 10 -> plan = BloodRules.starpush_foundation(true, EarthSurf.top(block, feet), feet.getY(), StoneCast.SUPPORT_GAP);
                case 11 -> {
                    var layer = TempBlock.get(block);
                    var gate758 = BloodGate.EarthSphere_foundation_gate2.observe(layer != null);
                    if (gate758.probe == 2) gate758 = gate758.observe(layer.isExposed());
                    if (gate758.probe == 3) gate758 = gate758.observe(EarthLayers.settledSource(block));
                    if (gate758.accept()) return null;
                }
                case 12 -> { return block; }
            }
        }
        return null;
    }

    private boolean selected() {
        var policy = BloodGate.EarthSphere_selected;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> slot == bPlayer.getCurrentSlot();
                case 2 -> binding.equalsIgnoreCase(bPlayer.getBoundAbilityName());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean form() {
        // Scramble the Fibonacci sphere so lost durability leaves chips all around the wearer.
        double[] points = new double[PLATES * 3];
        if (!BloodRules.rocks_shell_shape(PLATES, Math.PI, points)) return false;
        double[] trig = new double[PLATES * 2], rows = new double[PLATES * 7];
        for (int i = 0; i < PLATES; i++) {
            double angle = points[3*i + 2];
            trig[2*i] = Math.cos(angle);
            trig[2*i+1] = Math.sin(angle);
        }
        int count = BloodRules.sphere_seed(points, trig, rows);
        if (count != PLATES) return false;
        for (int i = 0; i < count; i++) {
            int p = i*7;
            offsets.add(new Vector3f((float) rows[p], (float) rows[p+1], (float) rows[p+2]));
            Location at = previous.clone().add(rows[p+3]*radius, rows[p+5], rows[p+4]*radius);
            BlockDisplay plate = ShellInputs.display(this, at, dust, (float) rows[p+6]);
            if (plate == null) return false;
            shell.add(plate);
        }
        return shell.stream().allMatch(BlockDisplay::isValid);
    }

    private final double[] step = new double[5];
    private int mode;

    private boolean render(Location feet, Vector stride) {
        Vector facing = mode == 1 ? CastChecks.horizontal(player) : stride;
        double diagonal = mode == 2 ? Math.hypot(step[4], stride.getY()) : 0;
        double[] axis = new double[6];
        int intact = BloodRules.sphere_roll(mode, getRunningTicks(), formation, PLATES, health, maximum, radius, step,
                facing.getX(), facing.getZ(), stride.getY(), diagonal, axis, plateFrame);
        if (axis[0] != 0)
            roll.premul(new Quaternionf().rotationAxis((float) axis[1], (float) axis[2], 0, (float) axis[3])).normalize();
        while (shell.size() > intact) shell.removeLast().remove();
        boolean draw = displayMotion.due();
        boolean settled = plateFrame[0] != 0;
        var decision467 = BloodGate.EarthSphere_render_decision1.observe(settled);
        if (decision467.probe == 2) decision467 = decision467.observe(renderedRadius == radius);
        boolean atRest = decision467.accept();
        for (int i = 0; i < shell.size(); i++) {
            BlockDisplay plate = shell.get(i);
            if (!plate.isValid()) return false;
            if (atRest) continue;
            double growth = plateFrame[i * 3 + 1];
            var offset = roll.transform(new Vector3f(offsets.get(i))).mul((float) radius);
            double horizontal = plateFrame[i * 3 + 2];
            Location at = feet.clone().add(offset.x * horizontal, axis[4] + (offset.y + axis[5]) * growth,
                    offset.z * horizontal);
            float size = (float) plateFrame[i * 3 + 3];
            var decision468 = BloodGate.EarthSphere_render_decision2.observe(draw);
            if (decision468.probe == 2) decision468 = decision468.observe(displayMotion.pose(i, plate, at, size, size, size, roll));
            if (decision468.probe == 3) decision468 = decision468.observe(settled);
            boolean publish = decision468.accept();
            if (!MovingBlock.move(this, plate, at, publish)) return false;
            if (!publish) continue;
            MovingBlock.pose(plate, size, size, size, roll);
        }
        // A rider can stop between samples. Deliver that last roll before sleeping.
        if (!atRest) renderedRadius = draw && settled ? radius : 0;
        return true;
    }

    private boolean climb(Location feet, Vector stride) {
        var gate759 = BloodGate.EarthSphere_climb_gate1.observe(player.isFlying());
        if (gate759.probe == 2) gate759 = gate759.observe(player.isInsideVehicle());
        if (gate759.probe == 3) gate759 = gate759.observe(player.isGliding());
        if (gate759.probe == 4) gate759 = gate759.observe(player.isSwimming());
        if (gate759.probe == 5) gate759 = gate759.observe(player.isInWater());
        if (gate759.probe == 6) gate759 = gate759.observe(player.isRiptiding());
        if (gate759.probe == 7) gate759 = gate759.observe(hasAbility(player, EarthSurf.class));
        if (gate759.accept()) return false;
        var input = player.getCurrentInput();
        Vector facing = input == null ? stride : CastChecks.horizontal(player);
        double[] probe = new double[4];
        if (!BloodRules.rocks_climb(stride.getX(), stride.getZ(), facing.getX(), facing.getZ(),
                input != null && input.isForward(), input != null && input.isBackward(), input != null && input.isLeft(),
                input != null && input.isRight(), player.getWidth(), probe)) return false;
        Location edge = feet.clone().add(probe[0], 0, probe[1]);
        for (int index = 2; index < probe.length; index++) {
            Location at = edge.clone().add(0, probe[index], 0);
            if (!BlockSource.loaded(at)) return false;
            var wall = at.getBlock();
            var gate760 = BloodGate.EarthSphere_climb_gate2.observe(wall.getType().isSolid());
            if (gate760.probe == 2) gate760 = gate760.observe(wall.isPassable());
            if (gate760.probe == 3) gate760 = gate760.observe(EarthPatch.canSelect(player, getName(), wall));
            if (gate760.probe == 4) gate760 = gate760.observe(CastChecks.permitted(this, at));
            if (gate760.accept()) continue;
            Vector motion = player.getVelocity();
            motion.setY(BloodRules.sphere_ascent(climb, motion.getY(), probe));
            if (!CastChecks.canMove(this, player, motion)) motion.setX(probe[0]).setZ(probe[1]);
            return CastChecks.moveSelf(this, motion);
        }
        return false;
    }

    double reserve(double damage) {
        var gate761 = BloodGate.EarthSphere_reserve_gate1.observe(committed);
        if (gate761.probe == 2) gate761 = gate761.observe(Double.isFinite(damage));
        if (gate761.probe == 3) gate761 = gate761.observe(damage <= 0);
        if (gate761.probe == 4) gate761 = gate761.observe(CastChecks.maintain(this, false));
        if (gate761.probe == 5) gate761 = gate761.observe(selected());
        if (gate761.accept()) return 0;
        double[] balance = new double[1];
        double debit = BloodRules.shape_reserve(health, damage, getRunningTicks(), duration, balance);
        health = balance[0];
        return debit;
    }

    void settle(double amount, boolean veto) {
        if (isRemoved()) return;
        if (veto) { health = BloodRules.shape_balance(health, amount, maximum, true); return; }
        Location center = getLocation();
        if (CastChecks.permitted(this, center)) {
            center.getWorld().spawnParticle(Particle.BLOCK, center, 8, .65, .65, .65, .02, dust);
            center.getWorld().playSound(center, Sound.BLOCK_STONE_BREAK, .45f, 1.15f);
        }
        if (health <= 0) remove();
    }

    private void intercept(Location center) {
        double[] plan = new double[4];
        int budget = BloodRules.sphere_scan(radius, plan);
        double scan = plan[0];
        double[] receipt = new double[1];
        for (var object : center.getWorld().getNearbyEntities(center, scan, scan, scan, PhysicalObjects::missile)) {
            var liveBranch316 = BloodGate.EarthSphere_intercept_branch1.observe(isRemoved());
            if (liveBranch316.probe == 2) liveBranch316 = liveBranch316.observe(--budget < 0);
            if (liveBranch316.accept()) return;
            if (!(object instanceof Projectile shot) || !ShellInputs.incoming(this, shot, center, radius, false))
                continue;
            double damage = shot instanceof AbstractArrow arrow ? arrow.getDamage() : 0;
            double speed = shot instanceof AbstractArrow ? shot.getVelocity().length() : 0;
            int action = BloodRules.shape_shot(shot instanceof AbstractArrow, shot instanceof SmallFireball,
                    damage, speed, health, receipt);
            for (int commands = (int) plan[action + 1]; commands != 0; commands >>>= 4) {
                switch (commands & 15) {
                    case 1 -> shot.remove();
                    case 2 -> health = BloodRules.shape_balance(health, receipt[0], maximum, false);
                    case 3 -> settle(receipt[0], false);
                }
            }
        }
    }

    @Override public void progress() {
        var decision469 = BloodGate.EarthSphere_progress_decision1.observe(committed);
        if (decision469.probe == 2) decision469 = decision469.observe(health <= 0);
        boolean occupied = decision469.accept();
        var decision470 = BloodGate.EarthSphere_progress_decision2.observe(occupied);
        if (decision470.probe == 2) decision470 = decision470.observe(player.isSneaking());
        boolean sneaking = decision470.accept();
        var decision471 = BloodGate.EarthSphere_progress_decision3.observe(BloodRules.finalquake_sphere(false, committed, health, sneaking, occupied && !sneaking && selected(), getRunningTicks(), duration));
        if (decision471.probe == 2) decision471 = decision471.observe(CastChecks.maintain(this, false));
        if (decision471.accept()) { remove(); return; }
        Location feet = player.getLocation();
        mode = BloodRules.shape_stride(feet.getX(), feet.getY(), feet.getZ(), previous.getX(), previous.getY(),
                previous.getZ(), radius, climbing, step);
        radius = step[3];
        int commands = BloodRules.sphere_tick(feet.getWorld() == previous.getWorld(), mode);
        Vector stride = null;
        for (; commands != 0; commands >>>= 4) {
            switch (commands & 15) {
                case 1 -> remove();
                case 2 -> {
                    stride = new Vector(step[0], step[1], step[2]);
                    if (!render(feet, stride)) { remove(); return; }
                }
                case 3 -> previous = feet;
                case 4 -> {
                    climbing = climb(feet, stride);
                    if (isRemoved()) return;
                }
                case 5 -> intercept(getLocation());
                case 6 -> {
                    long[] hud = new long[2];
                    var effectGate127 = BloodGate.EarthSphere_progress_effect1.observe(isRemoved());
                    if (effectGate127.probe == 2) effectGate127 = effectGate127.observe(BloodRules.shape_hud(getRunningTicks(), duration, health, hud));
                    if (effectGate127.accept())
                        ChatUtil.sendActionBar(getElement().getColor() + "EarthSphere · " + hud[0]
                                + " shell · " + hud[1] + "s", player);
                }
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            for (var piece : shell) piece.remove();
            shell.clear();
            if (committed) bPlayer.addCooldown(this);
        }
    }

    public double getDurability() { return health; }
    @Override public boolean consumesSustainedStamina() {
        var decision472 = BloodGate.EarthSphere_consumesSustainedStamina_decision1.observe(committed);
        if (decision472.probe == 2) decision472 = decision472.observe(selected());
        boolean bound = decision472.accept();
        var decision473 = BloodGate.EarthSphere_consumesSustainedStamina_decision2.observe(bound);
        if (decision473.probe == 2) decision473 = decision473.observe(player.isSneaking());
        boolean sneak = decision473.accept();
        return BloodRules.finalquake_sphere(true, committed, health, sneak, bound,
                bound && !sneak ? getRunningTicks() : 0L, duration);
    }
    @Override public EarthSphere createNewComboInstance(Player player) { return new EarthSphere(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "EarthSphere"; }
    @Override public Location getLocation() { return previous == null ? null : previous.clone().add(0, .9, 0); }
    @Override public ElementalPart elementAt(Location at) {
        return ElementalPart.of(ElementalPart.Matter.EARTH, ElementalPart.State.ORBITING);
    }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.EarthSphere.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthSphere.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.EarthSphere.isHarmlessAbility; }
}
