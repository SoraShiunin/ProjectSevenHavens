package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.SandAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary sand screen. Only a paid hardening creates physical blocks. */
public final class SandDome extends SandAbility {
    private static final int[] BANDS = {16, 13, 10, 7, 3, 1};
    private static final ElementalPart SCREEN =
            ElementalPart.of(ElementalPart.Matter.SAND, ElementalPart.State.FIELD);
    // The sample stays intact. The temporary sandstone can be shattered, never mined or borrowed.
    private static final ElementalPart HARDENED =
            ElementalPart.of(ElementalPart.Matter.SAND, ElementalPart.State.SETTLED);
    private final List<TempBlock> shell = new ArrayList<>();
    private boolean committed, hardening, hardened, collapsing;
    private record Exit(TempBlock bottom, TempBlock top, BlockFace inward, long ready) {}
    private Exit exit;
    private boolean opened;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.CHARGE_DURATION) private int formation;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double height, hardenCost;
    private final double[] limits = new double[9];

    private double[] bounds() {
        if (limits[4] != radius)
            BloodRules.finalstratum_dome(false, radius, formation, collapse, hardenCost, limits);
        return limits;
    }

    private void updateLimits(double size, int rise, int fall, double cost) {
        BloodRules.finalstratum_dome(true, size, rise, fall, cost, limits);
        radius = limits[0];
        formation = (int) limits[1];
    }
    private int collapse, collapseTick, slot;
    private Location center;
    private BlockData sand;

    public SandDome(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            Block deposit = findSand();
            var liveBranch366 = BloodGate.SandDome_open_branch1.observe(deposit == null);
            if (liveBranch366.probe == 2) liveBranch366 = liveBranch366.observe(BloodTuning.Quota_SandDomeCasts.admit(getAbilities(SandDome.class).size()));
            if (liveBranch366.accept()) return;
            slot = bPlayer.getCurrentSlot() + 1;
            center = player.getLocation().getBlock().getLocation().add(.5, 0, .5);
            updateLimits(Wilds.number(this, "radius", BloodTuning.Wilds_SandDome_Radius),
                    Wilds.ticks(this, "formation", BloodTuning.Wilds_SandDome_Formation),
                    Wilds.ticks(this, "collapse", BloodTuning.Wilds_SandDome_Collapse),
                    Wilds.number(this, "harden-cost", BloodTuning.Wilds_SandDome_HardenCost));
            collapse = (int) limits[2];
            hardenCost = limits[3];
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_SandDome_Cooldown);
            sand = deposit.getBlockData();
            start(false);
            if (!CastChecks.active(this)) return;
            updateLimits(radius, formation, collapse, hardenCost);
            var gate862 = BloodGate.SandDome_SandDome_gate1.observe(render());
            if (gate862.probe == 2) gate862 = gate862.observe(inside());
            if (gate862.probe == 3) gate862 = gate862.observe(available(deposit));
            if (gate862.probe == 4) gate862 = gate862.observe(deposit.getBlockData().equals(sand));
            if (gate862.probe == 5) gate862 = gate862.observe(CastChecks.pay(this));
            if (gate862.accept()) { remove(); return; }
            committed = true;
            center.getWorld().playSound(center, Sound.BLOCK_SAND_BREAK, .65f, .8f);
        });
    }

    private boolean available(Block block) {
        if (!BlockSource.loaded(block.getLocation()) || block.getWorld() != player.getWorld()) return false;
        var decision508 = BloodGate.SandDome_available_decision1.observe(block.getType() == Material.SAND);
        if (decision508.probe == 2) decision508 = decision508.observe(block.getType() == Material.RED_SAND);
        if (decision508.probe == 3) decision508 = decision508.observe(EarthColumnGuard.canCaptureDrySource(this, block));
        if (decision508.probe == 4) decision508 = decision508.observe(DynamicSources.visibleEarth(player.getEyeLocation(), block, 6));
        return decision508.accept();
    }

    private Block findSand() {
        Location feet = player.getLocation();
        int[] cells = new int[7 * 7 * 3 * 3];
        int used = BloodRules.cliffs_deposit(cells);
        for (int p = 0; p < used; p += 3) {
            Location at = feet.clone().add(cells[p], cells[p + 1], cells[p + 2]);
            var gate863 = BloodGate.SandDome_findSand_gate1.observe(BlockSource.loaded(at));
            if (gate863.probe == 2) gate863 = gate863.observe(available(at.getBlock()));
            if (gate863.accept()) return at.getBlock();
        }
        return null;
    }

    private boolean inside() {
        var policy = BloodGate.SandDome_inside;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(this, center);
                case 2 -> player.getLocation().distanceSquared(center) <= bounds()[5];
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private final double[] sight = new double[4];

    private boolean exposed(Location point) {
        if (!CastChecks.permitted(this, point)) return false;
        Location eye = center.clone().add(0, .8, 0);
        Vector ray = point.toVector().subtract(eye.toVector());
        var decision509 = BloodGate.SandDome_exposed_decision1.observe(BloodRules.canopy_exposed(ray.getX(), ray.getY(), ray.getZ(), sight));
        if (decision509.probe == 2) decision509 = decision509.observe(BlockSource.clearAim(eye, new Vector(sight[0], sight[1], sight[2]), sight[3], null));
        return decision509.accept();
    }

    private static final double[] LATITUDE = new double[2 * BANDS.length];
    static {
        for (int band = 0; band < BANDS.length; band++) {
            double latitude = band * Math.PI / (2 * (BANDS.length - 1));
            LATITUDE[2 * band] = Math.cos(latitude);
            LATITUDE[2 * band + 1] = Math.sin(latitude);
        }
    }
    private final double[] screen = new double[50 * 4];

    private boolean render() {
        int used = BloodRules.cliffs_dome_screen(radius, getRunningTicks(), formation, Math.PI, BANDS, LATITUDE, screen);
        boolean visible = false;
        for (int p = 0; p < used; p += 4) {
            double r = screen[p], angle = screen[p + 2];
            Location point = center.clone().add(r * Math.cos(angle), screen[p + 1], r * Math.sin(angle));
            var gate864 = BloodGate.SandDome_render_gate1.observe(exposed(point));
            if (gate864.probe == 2) gate864 = gate864.observe(point.getBlock().isPassable());
            if (gate864.accept()) continue;
            if (screen[p + 3] > 0) dust(point, screen[p + 3]);
            visible = true;
        }
        return visible;
    }

    private void dust(Location point, double spread) {
        if (CastChecks.permitted(this, point))
            point.getWorld().spawnParticle(Particle.BLOCK, point, 1, spread, spread, spread, .01, sand);
    }

    private boolean safe(Block block) {
        var policy = BloodGate.SandDome_safe;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> EarthColumnGuard.canReadRisingCell(this, block);
                case 2 -> block.getType().isAir();
                case 3 -> EarthColumnGuard.occupants(block).isEmpty();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private List<Block> candidates() {
        List<Block> cells = new ArrayList<>();
        double[] roots = new double[193];
        int[] offsets = new int[9 * 17 * 17 * 3];
        int used = BloodRules.shape_cells(radius, roots, offsets);
        for (int i = 0; i < used; i += 3) {
            Location point = center.clone().add(offsets[i], offsets[i + 1] + .5, offsets[i + 2]);
            var effectGate149 = BloodGate.SandDome_candidates_effect1.observe(exposed(point));
            if (effectGate149.probe == 2) effectGate149 = effectGate149.observe(safe(point.getBlock()));
            if (effectGate149.accept()) cells.add(point.getBlock());
        }
        return cells;
    }

    void harden() {
        var decision510 = BloodGate.SandDome_harden_decision1.observe(committed);
        if (decision510.probe == 2) decision510 = decision510.observe(hardening);
        if (decision510.probe == 3) decision510 = decision510.observe(collapsing);
        if (decision510.probe == 4) decision510 = decision510.observe(player.isSneaking());
        boolean sneaking = decision510.accept();
        var decision511 = BloodGate.SandDome_harden_decision2.observe(BloodRules.shape_harden(committed, hardening, collapsing, sneaking, getRunningTicks(), formation));
        if (decision511.probe == 2) decision511 = decision511.observe(CastChecks.maintain(this, true));
        if (decision511.probe == 3) decision511 = decision511.observe(CastChecks.bound(this, slot));
        if (decision511.probe == 4) decision511 = decision511.observe(inside());
        if (decision511.accept()) return;
        long action = BloodRules.canopy_shell(false, hardened, opened, exit != null, false, collapsing);
        if (action == BloodRules.CANOPY_OP_DOOR) markExit();
        if (action != BloodRules.CANOPY_OP_FORM) return;
        hardening = true;
        List<TempBlock> staged = new ArrayList<>();
        try {
            var cells = candidates();
            var data = (sand.getMaterial() == Material.RED_SAND ? Material.RED_SANDSTONE : Material.SANDSTONE)
                    .createBlockData();
            int[] order = new int[256];
            int count = BloodRules.shape_surface(cells.size(), order);
            for (int n = 0; n < count; n++) {
                // Spread the block budget over the entire surface for unusually large radii.
                Block cell = cells.get(order[n]);
                var gate865 = BloodGate.SandDome_harden_gate1.observe(safe(cell));
                if (gate865.probe == 2) gate865 = gate865.observe(EarthLayers.place(this, cell, data, staged));
                if (gate865.accept()) return;
            }
            long plan = BloodRules.canopy_shell(true, hardened, opened, exit != null, staged.isEmpty(), collapsing);
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.CANOPY_OP_MAINTAIN -> { if (!CastChecks.maintain(this, true)) return; }
                    case BloodRules.CANOPY_OP_INSIDE -> { if (!inside()) return; }
                    case BloodRules.CANOPY_OP_SNEAKING -> { if (BloodGate.SandDome_sneakEdge.observe(player.isSneaking()).accept()) return; }
                    case BloodRules.CANOPY_OP_EXPOSED -> { if (!staged.stream().allMatch(TempBlock::isExposed)) return; }
                    case BloodRules.CANOPY_OP_SPEND -> { var liveBranch367 = BloodGate.SandDome_harden_branch1.observe(Stamina.spendAmount(this, hardenCost));
                    if (liveBranch367.probe == 2) liveBranch367 = liveBranch367.observe(isRemoved());
                    if (liveBranch367.accept()) return; }
                    case BloodRules.CANOPY_OP_COMMIT -> {
                        for (TempBlock layer : staged) layer.surface(HARDENED, null);
                        shell.addAll(staged);
                        staged.clear();
                        hardened = true;
                        center.getWorld().playSound(center, Sound.BLOCK_STONE_PLACE, .8f, .8f);
                    }
                    default -> throw new IllegalStateException("Unknown Blood hardening step");
                }
            }
        } finally {
            hardening = false;
            EarthLayers.rollback(staged);
        }
    }

    private final double[] impulse = new double[3];

    private Vector force(Vector delta, boolean shot) {
        BloodRules.cliffs_dome_force(delta.getX(), delta.getY(), delta.getZ(), shot, impulse);
        return new Vector(impulse[0], impulse[1], impulse[2]);
    }

    private void deflect(Projectile shot) {
        Location anchor = center.clone().add(0, .1, 0);
        if (!ShellInputs.incoming(this, shot, anchor, radius, true)) return;
        Vector away = force(shot.getLocation().toVector().subtract(anchor.toVector()), true);
        GeneralMethods.trySetVelocity(this, shot, away, (target, velocity) ->
                target == shot && !collapsing && !hardened && velocity.dot(away) > 0
                        && ShellInputs.incoming(this, shot, anchor, radius, true)
                        && CastChecks.canMove(this, shot, velocity));
    }

    private void repel() {
        double[] ranges = bounds();
        double[] response = new double[3];
        int budget = (int) ranges[8];
        double reach = ranges[7];
        for (var target : center.getWorld().getNearbyEntities(center, reach, reach, reach,
                e -> e != player && (e instanceof LivingEntity || e instanceof Projectile))) {
            var liveBranch368 = BloodGate.SandDome_repel_branch1.observe(isRemoved());
            if (liveBranch368.probe == 2) liveBranch368 = liveBranch368.observe(collapsing);
            if (liveBranch368.probe == 3) liveBranch368 = liveBranch368.observe(--budget < 0);
            if (liveBranch368.accept()) return;
            if (target instanceof Projectile shot) {
                deflect(shot);
            } else if (target instanceof LivingEntity living) {
                var box = target.getBoundingBox();
                Vector delta = box.getCenter().subtract(center.toVector());
                var decision512 = BloodGate.SandDome_repel_decision1.observe(BloodRules.hardstone_repel(center.getX(), center.getY(), center.getZ(), radius, delta.getX(), delta.getY(), delta.getZ(), box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ(), response));
                if (decision512.probe == 2) decision512 = decision512.observe(Wilds.hostile(this, living));
                if (decision512.probe == 3) decision512 = decision512.observe(exposed(box.getCenter().toLocation(center.getWorld())));
                if (decision512.accept()) continue;
                Vector push = new Vector(response[0], response[1], response[2]);
                if (!CastChecks.canMove(this, living, push)) continue;
                GeneralMethods.trySetVelocity(this, living, push, (actual, velocity) -> actual == living
                        && !collapsing && !hardened && CastChecks.active(this) && Wilds.hostile(this, living)
                        && box.equals(living.getBoundingBox()) && CastChecks.canMove(this, living, velocity));
            }
        }
    }

    private void markExit() {
        Block hit = BlockSource.aimed(player, bounds()[6]);
        long[] gap = new long[2];
        var decision513 = BloodGate.SandDome_markExit_decision1.observe(hit == null);
        if (decision513.probe == 2) decision513 = decision513.observe(BloodRules.canopy_mark(center.getBlockY(), hit.getY(), getRunningTicks(), gap));
        if (decision513.accept()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        var ray = hit.rayTrace(eye, eye.getDirection(), bounds()[6], FluidCollisionMode.NEVER);
        var gate866 = BloodGate.SandDome_markExit_gate1.observe(ray == null);
        if (gate866.probe == 2) gate866 = gate866.observe(ray.getHitBlockFace() == null);
        if (gate866.probe == 3) gate866 = gate866.observe(ray.getHitBlockFace().getModY() != 0);
        if (gate866.accept()) return;
        Block low = hit.getRelative(0, (int) gap[0], 0);
        var candidate = new Exit(TempBlock.get(low), TempBlock.get(low.getRelative(BlockFace.UP)),
                ray.getHitBlockFace(), gap[1]);
        if (validExit(candidate)) {
            exit = candidate;
            warnExit();
        }
    }

    private boolean releasable(TempBlock layer) {
        var gate867 = BloodGate.SandDome_releasable_gate1.observe(layer == null);
        if (gate867.probe == 2) gate867 = gate867.observe(shell.contains(layer));
        if (gate867.probe == 3) gate867 = gate867.observe(layer.getAbility().orElse(null) != this);
        if (gate867.accept()) return false;
        Block block = layer.getBlock();
        var decision514 = BloodGate.SandDome_releasable_decision1.observe(CastChecks.permitted(this, block.getLocation()));
        if (decision514.probe == 2) decision514 = decision514.observe(layer.isExposed());
        if (decision514.probe == 3) decision514 = decision514.observe(TempBlock.getAll(block).size() == 1);
        if (decision514.probe == 4) decision514 = decision514.observe(layer.getState().getType().isAir());
        return decision514.accept();
    }

    private boolean validExit(Exit gap) {
        var gate868 = BloodGate.SandDome_validExit_gate1.observe(releasable(gap.bottom()));
        if (gate868.probe == 2) gate868 = gate868.observe(releasable(gap.top()));
        if (gate868.accept()) return false;
        Block low = gap.bottom().getBlock();
        Block floor = low.getRelative(BlockFace.DOWN);
        var gate869 = BloodGate.SandDome_validExit_gate2.observe(CastChecks.permitted(this, floor.getLocation()));
        if (gate869.probe == 2) gate869 = gate869.observe(floor.getType().isSolid());
        if (gate869.accept()) return false;
        double[] offsets = new double[4];
        double top = GeneralMethods.collisionTop(floor, low.getLocation().add(.5, 0, .5));
        if (!BloodRules.canopy_floor(top, low.getY(), gap.inward().getModX(), gap.inward().getModZ(), offsets)) return false;
        for (int i = 0; i < offsets.length; i += 2) {
            Location side = low.getLocation().add(offsets[i], 0, offsets[i+1]);
            var gate870 = BloodGate.SandDome_validExit_gate3.observe(CastChecks.permitted(this, side));
            if (gate870.probe == 2) gate870 = gate870.observe(side.getBlock().isPassable());
            if (gate870.probe == 3) gate870 = gate870.observe(CastChecks.permitted(this, side.add(0, 1, 0)));
            if (gate870.probe == 4) gate870 = gate870.observe(side.getBlock().isPassable());
            if (gate870.accept()) return false;
        }
        return true;
    }

    private final double[] sides = new double[6];

    private void warnExit() { resolveExit(true); }

    private void progressExit() { resolveExit(false); }

    private void resolveExit(boolean initial) {
        var decision515 = BloodGate.SandDome_resolveExit_decision1.observe(initial);
        if (decision515.probe == 2) decision515 = decision515.observe(validExit(exit));
        boolean valid = decision515.accept();
        Exit gap = exit;
        long plan = BloodRules.hardstone_exit(valid, initial, valid ? getRunningTicks() : 0,
                valid ? gap.ready() : 0, valid ? gap.inward().getModX() : 0, valid ? gap.inward().getModZ() : 0, sides);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.HARDSTONE_OP_DISCARD -> exit = null;
                case BloodRules.HARDSTONE_OP_WARN -> {
                    for (int p = 0; p < sides.length; p += 3)
                        dust(exit.bottom().getBlock().getLocation().add(sides[p], sides[p + 1], sides[p + 2]), .12);
                }
                case BloodRules.HARDSTONE_OP_OPEN -> { exit = null; opened = true; }
                case BloodRules.HARDSTONE_OP_TOP -> { if (shell.remove(gap.top())) EarthLayers.retire(gap.top()); }
                case BloodRules.HARDSTONE_OP_BOTTOM -> { if (shell.remove(gap.bottom())) EarthLayers.retire(gap.bottom()); }
            }
        }
    }

    void collapse() {
        double[] state = new double[1];
        if (!BloodRules.shape_collapse(collapsing, committed, isRemoved(), radius, getRunningTicks(), formation, state)) return;
        collapsing = true;
        exit = null;
        height = state[0];
        bPlayer.addCooldown(this);
    }

    private void dissolve() {
        int[] levels = new int[shell.size()];
        for (int i = 0; i < levels.length; i++) levels[i] = shell.get(i).getBlock().getY();
        int samples = BloodRules.finalstratum_dissolve(radius, height, collapseTick, collapse,
                Math.PI, center.getY(), levels, screen);
        collapseTick = (int) screen[20];
        double ceiling = screen[19];
        for (int i = levels.length - 1; i >= 0; i--) {
            if (levels[i] != 0) EarthLayers.retire(shell.remove(i));
            if (isRemoved()) return;
        }
        if (samples == 0) { remove(); return; }
        double r = screen[0];
        for (int i = 0; i < samples; i++) {
            double angle = screen[i + 1];
            dust(center.clone().add(r * Math.cos(angle), ceiling, r * Math.sin(angle)), .035);
        }
    }

    @Override public void progress() {
        var gate871 = BloodGate.SandDome_progress_gate1.observe(committed);
        if (gate871.probe == 2) gate871 = gate871.observe(CastChecks.maintain(this, false));
        if (gate871.probe == 3) gate871 = gate871.observe(CastChecks.permitted(this, center));
        if (gate871.accept()) {
            remove();
            return;
        }
        updateLimits(radius, formation, collapse, hardenCost);
        var decision516 = BloodGate.SandDome_progress_decision1.observe(player.isSneaking());
        if (decision516.probe == 2) decision516 = decision516.observe(inside());
        if (decision516.probe == 3) decision516 = decision516.observe(CastChecks.bound(this, slot));
        boolean held = decision516.accept();
        int action = BloodRules.shape_phase(held, collapsing, exit != null, hardened, getRunningTicks(), formation);
        if (action == -3) {
            collapse();
            action = BloodRules.cliffs_dome_phase(collapsing, exit != null, hardened, getRunningTicks(), formation);
        }
        if (isRemoved()) return;
        if (action == -1) { dissolve(); return; }
        if (action == -2) { progressExit(); return; }
        var gate872 = BloodGate.SandDome_progress_gate2.observe((action & 1) != 0);
        if (gate872.probe == 2) gate872 = gate872.observe(render());
        if (gate872.accept()) { remove(); return; }
        if ((action & 2) != 0) repel();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            EarthLayers.rollback(shell);
            var effectGate150 = BloodGate.SandDome_remove_effect1.observe(committed);
            if (effectGate150.probe == 2) effectGate150 = effectGate150.observe(collapsing);
            if (effectGate150.accept()) bPlayer.addCooldown(this);
        }
    }

    public boolean isHardened() {
        var policy = BloodGate.SandDome_isHardened;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> hardened;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.SandDome_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> committed;
                case 2 -> collapsing;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public ElementalPart elementAt(Location point) { return hardened ? HARDENED : SCREEN; }
    @Override public String getName() { return "SandDome"; }
    @Override public Location getLocation() { return center == null ? null : center.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.SandDome.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SandDome.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SandDome.isHarmlessAbility; }
}
