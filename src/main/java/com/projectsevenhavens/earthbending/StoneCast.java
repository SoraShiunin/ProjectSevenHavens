package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** Common ownership for prepared stone moves. An active flight need not occupy the next ready input. */
abstract class StoneCast extends EarthAbility {
    private record Opening(UUID player, Class<?> type) {}
    private static final Set<Opening> OPENING = new HashSet<>();
    private static int models;
    private static final double IMPULSE_DRIFT_SQ, ROUTE_CLEARANCE;
    private static final int CANDIDATES, MODEL_LIMIT;
    static final double ANCHOR_DRIFT_SQ, SUPPORT_GAP, MIN_SWEEP;
    static final int QUARRY_CANDIDATES, CHARGE_GRACE;
    static {
        double[] bounds = new double[5];
        int[] limits = new int[4];
        if (!BloodRules.finalquake_contacts(bounds, limits)) throw new IllegalStateException("Incomplete earth contact policy");
        IMPULSE_DRIFT_SQ = bounds[0];
        ROUTE_CLEARANCE = bounds[1];
        ANCHOR_DRIFT_SQ = bounds[2];
        SUPPORT_GAP = bounds[3];
        MIN_SWEEP = bounds[4];
        CANDIDATES = limits[0];
        MODEL_LIMIT = limits[1];
        QUARRY_CANDIDATES = limits[2];
        CHARGE_GRACE = limits[3];
    }
    private final List<BlockDisplay> displays = new ArrayList<>();
    final int slot;
    Location origin;
    boolean committed;
    private boolean busy;

    StoneCast(Player player) {
        super(player);
        slot = player == null ? -1 : player.getInventory().getHeldItemSlot();
    }

    /** Guard synchronous ability events as well as a second press during setup. */
    final void open(BooleanSupplier prepare) {
        if (bPlayer == null) return;
        int total = getAbilities(getClass()).size();
        var active = getAbilities(player, getClass());
        if (!BloodRules.sand_open(total, active.size(),
                active.stream().anyMatch(cast -> !cast.committed && !cast.isRemoved()))) return;
        var opening = new Opening(player.getUniqueId(), getClass());
        if (!OPENING.add(opening)) return;
        try {
            input(() -> {
                var effectGate163 = BloodGate.StoneCast_open_effect1.observe(mayBegin());
                if (effectGate163.probe == 2) effectGate163 = effectGate163.observe(isRemoved());
                if (effectGate163.probe == 3) effectGate163 = effectGate163.observe(prepare.getAsBoolean());
                if (effectGate163.probe == 4) effectGate163 = effectGate163.observe(isStarted());
                if (effectGate163.accept()) remove();
            });
        } finally {
            OPENING.remove(opening);
        }
    }

    final void input(Runnable gesture) {
        var gate927 = BloodGate.StoneCast_input_gate1.observe(busy);
        if (gate927.probe == 2) gate927 = gate927.observe(isRemoved());
        if (gate927.accept()) return;
        busy = true;
        try {
            gesture.run();
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            busy = false;
        }
    }

    private boolean mayBegin() {
        return bPlayer.canCurrentlyBendWithWeapons() && (this instanceof ComboAbility
                ? bPlayer.canBendIgnoreBinds(this) : bPlayer.canBend(this));
    }

    final boolean selected() {
        var policy = BloodGate.StoneCast_selected;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.maintain(this, true);
                case 2 -> player.getInventory().getHeldItemSlot() == slot;
                case 3 -> bPlayer.canCurrentlyBendWithWeapons();
                case 4 -> CastChecks.bound(this, slot + 1);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    final boolean pay() {
        if (committed) return false;
        int stage = BloodRules.flyrock_payment(0, CastChecks.active(this), true);
        while (stage == 1 || stage == 2) {
            boolean accepted = stage == 1 ? mayBegin() : Stamina.spend(this, false);
            stage = BloodRules.flyrock_payment(stage, accepted && CastChecks.active(this), accepted);
        }
        if (stage != 3) return false;
        committed = true;
        ChatUtil.castStarted(this);
        return !isRemoved();
    }

    final Block choose(double reach, Predicate<Block> eligible) {
        Block block = EarthAim.resolve(this, reach, CANDIDATES, eligible);
        return block != null && eligible.test(block) && !isRemoved() ? block : null;
    }

    final boolean available(Block cell) {
        var policy = BloodGate.StoneCast_available;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> EarthPatch.canSelect(player, getName(), cell);
                case 2 -> CastChecks.permitted(this, cell.getLocation());
                case 3 -> cell.getType().isSolid();
                case 4 -> isLavabendable(cell);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    /** Sample the footprint center and edges for a solid collision surface touching the feet. */
    final Block contact(LivingEntity target) {
        var box = target.getBoundingBox();
        if (target.isInsideVehicle() || target.isGliding() || target instanceof Player p && p.isFlying()) return null;
        var feet = target.getLocation();
        double[] points = new double[29];
        int count = BloodRules.flyrock_contact(target.getWidth(), feet.getX(), feet.getY(), feet.getZ(), points);
        for (int i = 0; i < count; i++) {
            Location at = feet.clone();
            at.setX(points[i * 3]);
            at.setY(points[i * 3 + 1]);
            at.setZ(points[i * 3 + 2]);
            if (!CastChecks.permitted(this, at)) continue;
            Block surface = at.getBlock();
            Block floor = surface;
            if (surface.getType() == Material.SNOW) {
                if (!EarthLayers.openSurface(this, surface)) continue;
                floor = surface.getRelative(BlockFace.DOWN);
            }
            var gate928 = BloodGate.StoneCast_contact_gate1.observe(EarthColumnGuard.canReadDryCell(this, floor));
            if (gate928.probe == 2) gate928 = gate928.observe(floor.getType().isSolid());
            if (gate928.probe == 3) gate928 = gate928.observe(EarthColumnGuard.unclaimed(floor));
            if (gate928.probe == 4) gate928 = gate928.observe(EarthLayers.settledSource(floor));
            if (gate928.accept()) continue;
            for (var shape : surface.getCollisionShape().getBoundingBoxes()) {
                var part = shape.clone().shift(surface.getX(), surface.getY(), surface.getZ());
                var gate929 = BloodGate.StoneCast_contact_gate2.observe(Math.abs(part.getMaxY() - box.getMinY()) <= points[27]);
                if (gate929.probe == 2) gate929 = gate929.observe(part.overlaps(box.clone().expand(0, points[28], 0)));
                if (gate929.accept()) return floor;
            }
        }
        return null;
    }

    final boolean unobstructed(Location from, Location to) {
        var policy = BloodGate.StoneCast_unobstructed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> from.getWorld() == to.getWorld();
                case 2 -> CastChecks.permitted(this, from);
                case 3 -> AirMovementRoute.clear(this, from, to.toVector().subtract(from.toVector()), ROUTE_CLEARANCE);
                case 4 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    final boolean impulse(LivingEntity target, Location before, Vector velocity) {
        return Wilds.hostile(this, target) && target.getWorld() == before.getWorld()
                && target.getLocation().distanceSquared(before) < IMPULSE_DRIFT_SQ && CastChecks.canMove(this, target, velocity)
                && GeneralMethods.trySetVelocity(this, target, velocity, (actual, adjusted) ->
                        actual == target && CastChecks.active(this) && Wilds.hostile(this, target)
                                && target.getWorld() == before.getWorld() && target.getLocation().distanceSquared(before) < IMPULSE_DRIFT_SQ
                                && CastChecks.canMove(this, target, adjusted));
    }

    /** Do not render a half slab, thin plate or fluid for a full cube hitbox. */
    static BlockData model(BlockData original) {
        Material material = original.getMaterial();
        if (material == Material.LAVA) return Material.MAGMA_BLOCK.createBlockData();
        if (original instanceof Slab slab) {
            var full = (Slab) slab.clone();
            full.setWaterlogged(false);
            full.setType(Slab.Type.DOUBLE);
            return full;
        }
        if (material.isOccluding()) return original;
        return (isMetal(material) ? Material.IRON_BLOCK : isSand(material) ? Material.SANDSTONE : Material.STONE).createBlockData();
    }

    final boolean roomForModel() {
        var policy = BloodGate.StoneCast_roomForModel;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> models < MODEL_LIMIT;
                case 2 -> CastChecks.active(this);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    final BlockDisplay show(Location at, BlockData data, float side) {
        if (!roomForModel()) return null;
        BlockDisplay display = MovingBlock.spawn(this, at, model(data), side);
        if (display == null) return null;
        displays.add(display);
        models++;
        Block air = at.getBlock();
        boolean lava = isLava(data.getMaterial());
        int light = BloodRules.flyrock_light(lava, lava ? 0 : air.getLightFromBlocks(), air.getLightFromSky());
        display.setBrightness(new Display.Brightness(light / 16, light % 16));
        return display;
    }

    final void hide(BlockDisplay display) {
        var liveBranch386 = BloodGate.StoneCast_hide_branch1.observe(display != null);
        if (liveBranch386.probe == 2) liveBranch386 = liveBranch386.observe(displays.remove(display));
        if (liveBranch386.accept()) {
            models--;
            display.remove();
        }
    }

    final void sound(Location at, Sound sound, float volume, float pitch) {
        var effectGate164 = BloodGate.StoneCast_sound_effect1.observe(getConfig().getBoolean("Properties.Earth.PlaySound", BloodTuning.Read_Properties_Earth_PlaySound));
        if (effectGate164.probe == 2) effectGate164 = effectGate164.observe(CastChecks.permitted(this, at));
        if (effectGate164.accept())
            at.getWorld().playSound(at, sound, volume, pitch);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); }
        finally { while (!displays.isEmpty()) hide(displays.getLast()); }
    }

    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.StoneCast.isCollidable; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.StoneCast.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.StoneCast.isSneakAbility; }
}
