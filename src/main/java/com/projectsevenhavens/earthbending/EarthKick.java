package com.projectsevenhavens.earthbending;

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

    public EarthKick(Player player) {
        super(player);
        damage = Wilds.number(this, "damage", .5);
        cooldown = Wilds.cooldown(this, 4000);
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
        if (!available(block) || GeneralMethods.getBendingEye(player).distanceSquared(block.getLocation().add(.5,.5,.5)) > 16)
            return false;
        Location at = startPoint(block);
        return at != null && CastChecks.permitted(this, at) && GeneralMethods.projectileClear(at.getWorld(), at.toVector(), .5)
                && AirMovementRoute.clear(this, at, CastChecks.horizontal(player).multiply(.5).setY(.16), .5);
    }

    private boolean kick() {
        Block block = choose(3, this::clear);
        if (block == null) return false;
        var source = new EarthLayers.Source(block);
        origin = startPoint(block);
        if (origin == null) return false;
        start(false);
        if (!selected() || !block.equals(choose(3, this::clear)) || !source.matches(block)) return false;
        if (isLava(source.data().getMaterial()))
            multiplier = Math.clamp(Wilds.number(this, "lava-multiplier", 1.5), 0, 10);
        Vector forward = CastChecks.horizontal(player);
        Vector right = forward.clone().crossProduct(new Vector(0, 1, 0));
        var random = ThreadLocalRandom.current();
        int count = Math.clamp(Wilds.ticks(this, "fragments", 9), 1, 32);
        for (int i = 0; i < count; i++) {
            double angle = Math.toRadians(random.nextInt(-12, 13));
            Vector velocity = forward.clone().multiply(Math.cos(angle) / 1.2)
                    .add(right.clone().multiply(Math.sin(angle) / 1.2)).setY(Math.max(.3, random.nextDouble() / 2));
            if (!AirMovementRoute.clear(this, origin, velocity.clone().multiply(PACE), .5)) continue;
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
            if (!fall(piece, Math.clamp(damage * multiplier, 0, 100))) {
                debris(piece, 4);
                retire(piece);
            } else if (piece.age % 2 == 0) debris(piece, 2);
        }
        if (pieces.isEmpty()) remove();
    }

    @Override public String getName() { return "EarthKick"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public double getCollisionRadius() { return .5; }
}
