package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.SourceExit;
import com.projectsevenhavens.util.DynamicSources;
import com.projectsevenhavens.wilds.Wilds;

/** A fan of gravity-driven full blocks. The selected ground itself is never excavated. */
public final class EarthKick extends StoneVolley {
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double multiplier = 1;
    private final double[] site = new double[5];

    public EarthKick(Player player) {
        super(player);
        damage = Wilds.number(this, "damage", BloodTuning.Wilds_EarthKick_Damage);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_EarthKick_Cooldown);
        BloodRules.finaldigging_kick_site(site);
        open(this::kick);
    }

    private Location startPoint(Block block) {
        Location at = SourceExit.outside(block, BlockFace.UP, getCollisionRadius());
        var cover = EarthLayers.snowOver(this, block);
        if (cover == null) return null;
        if (cover.before() != null) at.add(0, cover.cell().getBoundingBox().getMaxY() - cover.cell().getY(), 0);
        return at;
    }

    private boolean clear(Block block) {
        var effectGate112 = BloodGate.EarthKick_clear_effect1.observe(available(block));
        if (effectGate112.probe == 2) effectGate112 = effectGate112.observe(GeneralMethods.getBendingEye(player).distanceSquared(block.getLocation().add(.5,.5,.5)) > site[1]);
        if (effectGate112.accept())
            return false;
        Location at = startPoint(block);
        var decision428 = BloodGate.EarthKick_clear_decision1.observe(at != null);
        if (decision428.probe == 2) decision428 = decision428.observe(CastChecks.permitted(this, at));
        if (decision428.probe == 3) decision428 = decision428.observe(GeneralMethods.projectileClear(at.getWorld(), at.toVector(), site[2]));
        if (decision428.probe == 4) decision428 = decision428.observe(AirMovementRoute.clear(this, at, CastChecks.horizontal(player).multiply(site[3]).setY(site[4]), site[2]));
        return decision428.accept();
    }

    private boolean kick() {
        Block block = choose(site[0], this::clear);
        if (block == null) return false;
        var source = new EarthLayers.Source(block);
        origin = startPoint(block);
        if (origin == null) return false;
        start(false);
        var gate672 = BloodGate.EarthKick_kick_gate1.observe(selected());
        if (gate672.probe == 2) gate672 = gate672.observe(block.equals(choose(site[0], this::clear)));
        if (gate672.probe == 3) gate672 = gate672.observe(source.matches(block));
        if (gate672.accept()) return false;
        boolean lava = isLava(source.data().getMaterial());
        double bonus = lava ? Wilds.number(this, "lava-multiplier", BloodTuning.Wilds_EarthKick_LavaMultiplier) : 1;
        Vector forward = CastChecks.horizontal(player);
        var random = ThreadLocalRandom.current();
        double[] fan = new double[5];
        int count = BloodRules.finaldigging_kick(Wilds.ticks(this, "fragments", BloodTuning.Wilds_EarthKick_Fragments), lava, bonus,
                forward.getX(), forward.getY(), forward.getZ(), fan);
        multiplier = fan[0];
        double[] motion = new double[6];
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians(random.nextInt((int) fan[3], (int) fan[4]));
            BloodRules.flyrock_fragment(forward.getX(), forward.getZ(), fan[1], fan[2],
                    Math.cos(angle), Math.sin(angle), random.nextDouble(), PACE, motion);
            Vector velocity = new Vector(motion[0], motion[1], motion[2]);
            if (!AirMovementRoute.clear(this, origin, new Vector(motion[3], motion[4], motion[5]), site[2])) continue;
            Piece fragment = piece(block, origin.clone());
            if (fragment == null) return false;
            fragment.velocity = velocity;
        }
        if (pieces.isEmpty() || !selected() || !clear(block) || !origin.equals(startPoint(block)) || !source.matches(block)
                || pieces.stream().anyMatch(p -> !p.display.isValid()) || !pay()) return false;
        DynamicSources.remember(this, block, source.data().getMaterial());
        bPlayer.addCooldown(this);
        sound(origin, Sound.BLOCK_STONE_BREAK, .65f, .8f);
        return true;
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false)) { remove(); return; }
        for (Piece piece : List.copyOf(pieces)) {
            if (isRemoved()) return;
            boolean alive = fall(piece, damage * multiplier);
            int debrisCount = BloodRules.flyrock_debris(alive, piece.age);
            if (debrisCount != 0) debris(piece, Math.abs(debrisCount));
            if (debrisCount < 0) retire(piece);
        }
        if (pieces.isEmpty()) remove();
    }

    @Override public String getName() { return "EarthKick"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.EarthKick.getCollisionRadius; }
}
