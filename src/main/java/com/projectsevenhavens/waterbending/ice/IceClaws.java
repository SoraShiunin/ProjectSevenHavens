package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.waterbending.WaterPace;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.wilds.Wilds;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Condense moisture in the hand, then release three parallel blades on one punch. */
public final class IceClaws extends IceAbility {
    private static final Particle.DustOptions CYAN = new Particle.DustOptions(Color.fromRGB(0x66ffff), .6f);
    private static final Particle.DustOptions WHITE = new Particle.DustOptions(Color.fromRGB(0xccffff), .5f);
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("Charge") private int charge;
    private int slot, slow;
    private Location hand;
    private FrostShards volley;
    private boolean fired;

    public IceClaws(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            if (!bPlayer.canIcebend()) return;
            damage = Wilds.number(this, "damage", 3);
            range = Wilds.number(this, "range", 8);
            cooldown = Wilds.cooldown(this, 500);
            charge = Wilds.ticks(this, "charge", 4);
            slow = Math.clamp(Wilds.ticks(this, "slow-duration", 100), 0, 120000);
            slot = bPlayer.getCurrentSlot() + 1;
            hand = hand(GeneralMethods.getBendingEye(player));
            start(false);
        });
    }

    private static Location hand(Location eye) {
        return eye.clone().add(eye.getDirection().multiply(.55)).subtract(0, .35, 0);
    }

    private Location[] blades(Location eye) {
        hand = hand(eye);
        Vector side = CastChecks.horizontal(player).crossProduct(new Vector(0, 1, 0)).multiply(.15);
        Location[] centers = { hand.clone().subtract(side), hand, hand.clone().add(side) };
        for (Location center : centers) {
            Location tip = center.clone().add(eye.getDirection().multiply(.215));
            Vector toTip = tip.toVector().subtract(eye.toVector());
            if (!CastChecks.permitted(this, center) || !CastChecks.permitted(this, tip)
                    || AirShield.blocksAttack(this, eye, tip)
                    || !WaterSpout.clearTravelPath(eye, toTip, FrostShards.CLAW_RADIUS)
                    || !WaterSpout.clearTravelPath(center, eye.getDirection().multiply(-.215), FrostShards.CLAW_RADIUS))
                return null;
        }
        return centers;
    }

    private boolean holding() {
        return CastChecks.maintain(this, true) && bPlayer.canIcebend()
                && bPlayer.getCurrentSlot() + 1 == slot && CastChecks.bound(this, slot) && getRunningTicks() < 400;
    }

    @Override public void progress() {
        if (fired) {
            if (!CastChecks.maintain(this, false) || !bPlayer.canIcebend()) { remove(); return; }
            volley.progress();
            if (!volley.flying()) remove();
            return;
        }
        if (!holding() || !formed() && !player.isSneaking()) { remove(); return; }
        Location eye = GeneralMethods.getBendingEye(player);
        Location[] centers = blades(eye);
        if (centers == null) { remove(); return; }
        if (!formed()) {
            if (getRunningTicks() < WaterPace.ATTACK.ticks(Math.clamp(charge, 0, 399))) {
                if (getRunningTicks() % 2 == 0) player.getWorld().spawnParticle(Particle.SPLASH, hand, 2, .08, .08, .08, 0);
                return;
            }
            if (!CastChecks.pay(this)) { remove(); return; }
            volley = new FrostShards(this, true, damage, slow);
            bPlayer.addCooldown(this);
            if (isRemoved()) return;
            player.getWorld().playSound(hand, Sound.BLOCK_GLASS_PLACE, .45f, 1.65f);
        }
        for (int i = 0; i < centers.length; i++) volley.show(i, centers[i], eye.getDirection());
        if (isRemoved()) return;
        player.getWorld().spawnParticle(Particle.DUST, hand, 1, .06, .04, .06, 0, CYAN);
        player.getWorld().spawnParticle(Particle.DUST, hand, 1, .06, .04, .06, 0, WHITE);
    }

    public void fire() {
        if (!formed() || fired || !holding()) return;
        Location eye = GeneralMethods.getBendingEye(player);
        Location[] centers = blades(eye);
        if (centers == null) { remove(); return; }
        fired = true;
        for (int i = 0; i < centers.length; i++) volley.launch(i, centers[i], eye.getDirection(), Math.clamp(range, 1, 24));
        if (!volley.flying()) { remove(); return; }
        player.getWorld().playSound(hand, Sound.BLOCK_GLASS_BREAK, .4f, 1.9f);
    }

    public boolean formed() { return volley != null; }
    public boolean fired() { return fired; }

    @Override public void remove() {
        if (isRemoved()) return;
        try { if (volley != null) volley.close(); }
        finally { super.remove(); }
    }

    @Override public String getName() { return "IceClaws"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return formed() && !fired; }
    @Override public boolean isCollidable() { return fired && volley.flying(); }
    @Override public double getCollisionRadius() { return FrostShards.CLAW_RADIUS; }
    @Override public List<Location> getLocations() { return fired ? volley.heads() : List.of(); }
    @Override public Location getLocation() { return isCollidable() ? getLocations().getFirst() : hand; }
    @Override public ElementalPart elementAt(Location point) {
        return fired ? ElementalPart.ICE_SHOT : formed() ? ElementalPart.HELD_ICE : ElementalPart.NONE;
    }
    @Override public void handleCollision(Collision collision) {
        if (isCollidable()) {
            volley.collide(collision);
            if (!volley.flying()) remove();
        }
    }
}
