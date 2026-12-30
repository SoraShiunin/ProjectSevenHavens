package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
        boolean spread = player.isSneaking();
        int count = BloodRules.sand_ammo(spread, spread ? Wilds.ticks(this, "spread-count", BloodTuning.Wilds_Shrapnel_SpreadCount) : 1, shots.size());
        if (count == 0) return false;
        MetalSupply ammunition = MetalSupply.nuggets(player, count);
        if (ammunition == null) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        Vector forward = eye.getDirection();
        double[] basis = new double[9];
        double[] rays = new double[count * 3];
        for (int i = 0; i < count; i++) {
            rays[i * 3 + 1] = Math.cos(i * GOLDEN_ANGLE);
            rays[i * 3 + 2] = Math.sin(i * GOLDEN_ANGLE);
        }
        if (!BloodRules.ore_spread(forward.getX(), forward.getY(), forward.getZ(),
                Wilds.number(this, "spread", BloodTuning.Wilds_Shrapnel_Spread), basis, rays)) return false;
        List<Head> volley = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Vector ray = new Vector(rays[i * 3], rays[i * 3 + 1], rays[i * 3 + 2]);
            volley.add(new Shard(eye, ray, ammunition.material(i)));
        }
        if (!launch(volley, ammunition, true, 0)) return false;
        eye.getWorld().playSound(eye, Sound.BLOCK_ANVIL_PLACE, .4f, 1);
        bPlayer.addCooldown(this);
        return true;
    }

    private double[] shardSetup() {
        double[] setup = new double[3];
        BloodRules.ore_shard(Wilds.number(this, "range", BloodTuning.Wilds_Shrapnel_Range),
                Wilds.number(this, "speed", BloodTuning.Wilds_Shrapnel_Speed),
                Wilds.number(this, "damage", BloodTuning.Wilds_Shrapnel_Damage), setup);
        return setup;
    }

    private final class Shard extends Head {
        private final double damage;

        Shard(Location eye, Vector heading, Material nugget) {
            this(eye, heading, nugget, Shrapnel.this.shardSetup());
        }

        private Shard(Location eye, Vector heading, Material nugget, double[] setup) {
            super(eye, heading, setup[0], setup[1],
                    nugget == Material.GOLD_NUGGET ? Material.GOLD_BLOCK : Material.IRON_BLOCK, 1);
            damage = setup[2];
        }

        @Override void draw(Location anchor) {
            // Add a short tail behind the original tip. Keep the .055 contact radius and width.
            Location center = traveled > 0 ? anchor.clone().subtract(direction.clone().multiply(.08)) : anchor;
            model.piece(0, center, material, direction, .11, .11, .32);
            if (live()) at.getWorld().spawnParticle(Particle.CRIT, at, 1, 0, 0, 0, 0);
        }

        @Override boolean hit(Entity entity) {
            var effectGate162 = BloodGate.Shrapnel_hit_effect1.observe(DamageHandler.damageEntityConfirmed((LivingEntity) entity, damage, Shrapnel.this));
            if (effectGate162.probe == 2) effectGate162 = effectGate162.observe(live());
            if (effectGate162.accept()) impact();
            return false;
        }

        @Override void blocked(Location point) { impact(); }

        private void impact() {
            at.getWorld().playSound(at, Sound.ENTITY_ARROW_HIT, .2f, 1);
            at.getWorld().spawnParticle(Particle.CRIT, at, 3, .08, .08, .08, .02);
        }
    }

    @Override public String getName() { return "Shrapnel"; }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.Shrapnel.getCollisionRadius; }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.Shrapnel.getCooldown); }
}
