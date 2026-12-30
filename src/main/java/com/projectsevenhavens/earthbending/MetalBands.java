package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import static com.projectsevenhavens.util.BloodRules.*;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.TempArmor;

/** A single recipient-owned equipment lease covers all paid zones, even after repeat hits. */
final class MetalBands implements AutoCloseable {
    private static final Material[] PIECES = {
            Material.IRON_BOOTS, Material.IRON_LEGGINGS, Material.IRON_CHESTPLATE, Material.IRON_HELMET
    };
    private static final double[] NORMALS = new double[8];
    static {
        for (int side = 0; side < 4; side++) {
            double angle = side * Math.PI / 2;
            NORMALS[2 * side] = Math.sin(angle);
            NORMALS[2 * side + 1] = Math.cos(angle);
        }
    }
    private final MetalStrips cast;
    final Entity target;
    private final MetalModel[] rings = new MetalModel[4];
    private TempArmor armor;
    private long expires;
    private boolean closed;

    MetalBands(MetalStrips cast, Entity target) {
        this.cast = cast;
        this.target = target;
    }

    boolean add(Location at, int duration) {
        boolean body = target instanceof LivingEntity;
        double relativeY = body ? at.getY() - target.getLocation().getY() : 0;
        double height = body ? target.getHeight() : 0;
        var gate796 = BloodGate.MetalBands_add_gate1.observe(closed);
        if (gate796.probe == 2) gate796 = gate796.observe(cast.eligible(target));
        if (gate796.accept()) return false;
        int[] occupied = new int[rings.length + 2];
        for (int i = 0; i < rings.length; i++) occupied[i] = rings[i] == null ? 0 : 1;
        int action = BloodRules.finalgauntlet_band(body, relativeY, height, armor != null, occupied);
        int zone = occupied[4];
        if (action == CLIPS_OP_STOP) return false;
        var gate797 = BloodGate.MetalBands_add_gate2.observe(action == CLIPS_OP_CREATE);
        if (gate797.probe == 2) gate797 = gate797.observe(action == CLIPS_OP_REPLACE);
        if (gate797.accept()) {
            LivingEntity living = (LivingEntity) target;
            var gate798 = BloodGate.MetalBands_add_gate3.observe(living.getEquipment() == null);
            if (gate798.probe == 2) gate798 = gate798.observe(TempArmor.getVisibleTempArmor(living) != armor);
            if (gate798.accept()) return false;
            ItemStack[] parts = new ItemStack[rings.length];
            for (int i = 0; i < parts.length; i++) {
                if (occupied[i] != 0) parts[i] = new ItemStack(PIECES[i]);
            }
            if (action == CLIPS_OP_CREATE) armor = new TempArmor(living, occupied[5], cast, parts);
            else if (!armor.trySetArmor(parts)) return false;
            var gate799 = BloodGate.MetalBands_add_gate4.observe(TempArmor.getVisibleTempArmor(living) != armor);
            if (gate799.probe == 2) gate799 = gate799.observe(closed);
            if (gate799.probe == 3) gate799 = gate799.observe(cast.isRemoved());
            if (gate799.accept()) {
                armor.revert();
                return false;
            }
        }
        if (action != CLIPS_OP_REFRESH) rings[zone] = new MetalModel(cast, 4);
        expires = BloodRules.clips_expiry(cast.getRunningTicks(), duration, closed, expires, true);
        return valid();
    }

    boolean valid() {
        return BloodRules.clips_expiry(closed ? 0 : cast.getRunningTicks(), 0, closed, expires, false) != 0
                && cast.eligible(target)
                && (!(target instanceof LivingEntity living) || armor != null && TempArmor.getVisibleTempArmor(living) == armor);
    }

    void update() {
        if (!valid()) return;
        double[] position = new double[1];
        for (int i = 0; i < rings.length && !closed; i++) {
            if (rings[i] == null) continue;
            Location middle = target.getLocation();
            double width = BloodRules.clips_layout(i, target.getHeight(), target.getWidth(), position);
            ring(rings[i], middle.add(0, position[0], 0), width);
        }
        int[] effects = new int[9];
        int count = BloodRules.clips_effects(cast.getRunningTicks(), effects);
        if (target instanceof LivingEntity living) {
            for (int i = 0; i < count; i++) {
                int zone = effects[3 * i];
                var gate800 = BloodGate.MetalBands_update_gate1.observe(rings[zone] == null);
                if (gate800.probe == 2) gate800 = gate800.observe(rings[effects[3 * i + 1]] == null);
                if (gate800.accept()) continue;
                PotionEffectType type = switch (zone) {
                    case 3 -> PotionEffectType.BLINDNESS;
                    case 2 -> PotionEffectType.MINING_FATIGUE;
                    default -> PotionEffectType.SLOWNESS;
                };
                apply(living, type, effects[3 * i + 2]);
            }
        }
    }

    private void apply(LivingEntity living, PotionEffectType type, int power) {
        var gate801 = BloodGate.MetalBands_apply_gate1.observe(valid());
        if (gate801.probe == 2) gate801 = gate801.observe(CastChecks.active(cast));
        if (gate801.accept()) return;
        var active = living.getPotionEffect(type);
        int duration = BloodRules.clips_refresh(active != null, active == null ? 0 : active.getAmplifier(),
                active != null && active.isInfinite(), active == null ? 0 : active.getDuration(), power);
        if (duration > 0) living.addPotionEffect(new PotionEffect(type, duration, power, true, false, true));
    }

    static void ring(MetalModel model, Location center, double width) {
        double[] shape = new double[13];
        int sides = BloodRules.clips_ring(width, NORMALS, shape);
        for (int side = 0; side < sides; side++) {
            int offset = 2 * side;
            Vector normal = new Vector(NORMALS[offset], 0, NORMALS[offset + 1]);
            Location point = center.clone().add(shape[offset], 0, shape[offset + 1]);
            if (model.piece(side, point, Material.IRON_BLOCK, normal, shape[8], shape[9], shape[10])) continue;
            if (EarthAim.loaded(center)) center.getWorld().spawnParticle(Particle.BLOCK, center,
                    2, shape[11], shape[12], shape[11], 0, Material.IRON_BLOCK.createBlockData());
            break;
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        for (MetalModel ring : rings) if (ring != null) ring.close();
        if (armor != null) armor.revert();
    }
}
