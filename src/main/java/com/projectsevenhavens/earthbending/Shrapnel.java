package com.projectsevenhavens.earthbending;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.wilds.Wilds;

/** A central shot and a golden-angle spread, paid for as one indivisible ammunition debit. */
public final class Shrapnel extends MetalVolley {
    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));

    public Shrapnel(Player player) {
        super(player);
        firstShot(this::fire);
    }

    static void punch(Player player) {
        Shrapnel existing = getAbility(player, Shrapnel.class);
        if (existing == null) new Shrapnel(player);
        else existing.input(existing::fire);
    }

    private boolean fire() {
        int count = player.isSneaking() ? Math.clamp(Wilds.ticks(this, "spread-count", 5), 1, 16) : 1;
        if (shots.size() + count > 32) return false;
        MetalSupply ammunition = MetalSupply.nuggets(player, count);
        if (ammunition == null) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        Vector forward = eye.getDirection().normalize();
        Vector right = forward.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < 1e-8) right = new Vector(1, 0, 0);
        else right.normalize();
        Vector up = right.clone().crossProduct(forward).normalize();
        double spread = Math.clamp(Wilds.number(this, "spread", .12), 0, .5);
        List<Head> volley = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double radial = spread * Math.sqrt(i / (double) Math.max(1, count - 1));
            Vector ray = forward.clone().add(right.clone().multiply(Math.cos(i * GOLDEN_ANGLE) * radial))
                    .add(up.clone().multiply(Math.sin(i * GOLDEN_ANGLE) * radial));
            volley.add(new Shard(eye, ray, ammunition.material(i)));
        }
        if (!launch(volley, ammunition, true, 0)) return false;
        eye.getWorld().playSound(eye, Sound.BLOCK_ANVIL_PLACE, .4f, 1);
        bPlayer.addCooldown(this);
        return true;
    }

    private final class Shard extends Head {
        private final double damage = Math.clamp(Wilds.number(Shrapnel.this, "damage", .5), 0, 100);

        Shard(Location eye, Vector heading, Material nugget) {
            super(eye, heading, Math.clamp(Wilds.number(Shrapnel.this, "range", 24), 1, 64),
                    Math.clamp(Wilds.number(Shrapnel.this, "speed", 2.2), .1, 5),
                    nugget == Material.GOLD_NUGGET ? Material.GOLD_BLOCK : Material.IRON_BLOCK, 1);
        }

        @Override void draw(Location anchor) {
            // Add a short tail behind the original tip. Keep the .055 contact radius and width.
            Location center = traveled > 0 ? anchor.clone().subtract(direction.clone().multiply(.08)) : anchor;
            model.piece(0, center, material, direction, .11, .11, .32);
            if (live()) at.getWorld().spawnParticle(Particle.CRIT, at, 1, 0, 0, 0, 0);
        }

        @Override boolean hit(Entity entity) {
            if (DamageHandler.damageEntityConfirmed((LivingEntity) entity, damage, Shrapnel.this) && live()) impact();
            return false;
        }

        @Override void blocked(Location point) { impact(); }

        private void impact() {
            at.getWorld().playSound(at, Sound.ENTITY_ARROW_HIT, .2f, 1);
            at.getWorld().spawnParticle(Particle.CRIT, at, 3, .08, .08, .08, .02);
        }
    }

    @Override public String getName() { return "Shrapnel"; }
    @Override public double getCollisionRadius() { return .055; }
    @Override public long getCooldown() { return Wilds.cooldown(this, 600); }
}
