package com.projectsevenhavens.earthbending;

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
    private static final double[] HEIGHTS = { .10, .34, .62, .88 };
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

    private static int zone(Entity entity, Location at) {
        if (!(entity instanceof LivingEntity)) return 2;
        double height = (at.getY() - entity.getLocation().getY()) / Math.max(.3, entity.getHeight());
        return height > .8 ? 3 : height > .45 ? 2 : height > .18 ? 1 : 0;
    }

    boolean add(Location at, int duration) {
        int zone = zone(target, at);
        if (closed || !cast.eligible(target)) return false;
        if (rings[zone] == null) {
            if (target instanceof LivingEntity living) {
                if (living.getEquipment() == null || TempArmor.getVisibleTempArmor(living) != armor) return false;
                ItemStack[] parts = new ItemStack[4];
                for (int i = 0; i < rings.length; i++) {
                    if (i == zone || rings[i] != null) parts[i] = new ItemStack(PIECES[i]);
                }
                if (armor == null) armor = new TempArmor(living, 120_000L, cast, parts);
                else if (!armor.trySetArmor(parts)) return false;
                if (TempArmor.getVisibleTempArmor(living) != armor || closed || cast.isRemoved()) {
                    armor.revert();
                    return false;
                }
            }
            rings[zone] = new MetalModel(cast, 4);
        }
        expires = cast.getRunningTicks() + duration;
        return valid();
    }

    boolean valid() {
        return !closed && cast.getRunningTicks() < expires && cast.eligible(target)
                && (!(target instanceof LivingEntity living) || armor != null && TempArmor.getVisibleTempArmor(living) == armor);
    }

    void update() {
        if (!valid()) return;
        for (int i = 0; i < rings.length && !closed; i++) {
            if (rings[i] != null) {
                Location middle = target.getLocation().add(0, Math.clamp(target.getHeight(), .3, 5) * HEIGHTS[i], 0);
                ring(rings[i], middle, Math.clamp(target.getWidth() + .12, .35, 3));
            }
        }
        if (cast.getRunningTicks() % 5 == 0 && target instanceof LivingEntity living) {
            if (rings[3] != null) apply(living, PotionEffectType.BLINDNESS, 0);
            if (rings[2] != null) apply(living, PotionEffectType.MINING_FATIGUE, 2);
            if (rings[1] != null || rings[0] != null) apply(living, PotionEffectType.SLOWNESS, 1);
        }
    }

    private void apply(LivingEntity living, PotionEffectType type, int power) {
        if (!valid() || !CastChecks.active(cast)) return;
        var active = living.getPotionEffect(type);
        if (active == null || active.getAmplifier() < power || active.getAmplifier() == power
                && !active.isInfinite() && active.getDuration() < 10)
            living.addPotionEffect(new PotionEffect(type, 10, power, true, false, true));
    }

    static void ring(MetalModel model, Location center, double width) {
        for (int side = 0; side < 4; side++) {
            double angle = side * Math.PI / 2;
            Vector normal = new Vector(Math.sin(angle), 0, Math.cos(angle));
            Location point = center.clone().add(normal.clone().multiply(width / 2));
            if (!model.piece(side, point, Material.IRON_BLOCK, normal, width + .06, .10, .055)) {
                if (EarthAim.loaded(center)) center.getWorld().spawnParticle(Particle.BLOCK, center,
                        2, width / 3, .04, width / 3, 0, Material.IRON_BLOCK.createBlockData());
                break;
            }
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        for (MetalModel ring : rings) if (ring != null) ring.close();
        if (armor != null) armor.revert();
    }
}
