package com.projectsevenhavens.earthbending;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.earthbending.EarthPatch.Stone;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import static com.projectsevenhavens.earthbending.EarthPatch.RADIUS;

/** One punch throws an exposed patch of earth along the caster's original line of sight. */
public final class Push extends EarthAbility {
    private static final String CONFIG = "Abilities.Earth.Push.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double selectRange;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.KNOCKBACK) private double knockback;
    private final int maxBlocks;
    private final Vector direction;
    private EarthPatch patch;
    private final Set<UUID> hit = new HashSet<>();
    private List<Block> sources = List.of();
    private double travelled;

    public Push(Player player) {
        super(player);
        cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 3500));
        selectRange = CastChecks.number(CONFIG + "SelectRange", 6, 1, 12);
        range = CastChecks.number(CONFIG + "Range", 18, 1, 48);
        speed = CastChecks.number(CONFIG + "Speed", .9, .2, 4);
        damage = CastChecks.number(CONFIG + "Damage", 3, 0, 100);
        knockback = CastChecks.number(CONFIG + "Knockback", .8, 0, 4);
        maxBlocks = Math.clamp(getConfig().getInt(CONFIG + "MaxBlocks", 3), 1, 5);
        Location eye = GeneralMethods.getBendingEye(player);
        direction = eye.getDirection().normalize();
        CastChecks.open(this, () -> {
            EarthPatch held = EarthPatch.held(player);
            patch = held != null ? held : new EarthPatch(this, eye, selectRange, maxBlocks);
            if (held == null ? !patch.select(eye) : !patch.transferable(this, maxBlocks)) return;
            sources = patch.sources();
            start(false);
            if (!CastChecks.active(this)) return;
            boolean launched = false;
            try {
                launched = launch(held != null);
            } finally {
                if (!launched) remove();
            }
        });
    }

    private boolean launch(boolean fromHold) {
        if (!Double.isFinite(speed) || !Double.isFinite(range) || !Double.isFinite(damage)
                || !Double.isFinite(knockback) || !bPlayer.canBend(this)) return false;
        speed = Math.clamp(speed, .2, 4);
        range = Math.clamp(range, 1, 48);
        damage = Math.clamp(damage, 0, 100);
        knockback = Math.clamp(knockback, 0, 4);
        if (!fromHold && !patch.extract()) return false;
        boolean usable = false;
        for (Stone stone : List.copyOf(patch.stones)) {
            if (stone.hasExit(direction, fromHold)) usable = true;
            else if (!fromHold) patch.returnStone(stone);
        }
        if (!usable) {
            ChatUtil.castCancelled(this);
            return false;
        }
        sources = patch.sources();
        if (fromHold ? !patch.transferable(this, maxBlocks) : !patch.show()) return false;
        if (!CastChecks.pay(this)) return false;
        if (fromHold) patch.transfer(this);
        patch.remember();
        if (!isRemoved()) bPlayer.addCooldown(this);
        if (!isRemoved()) {
            playEarthbendingSound(getLocation());
            for (Stone stone : patch.stones) stone.debris(7);
        }
        return true;
    }

    public static boolean canSelect(Player player, Block block) {
        return EarthPatch.canSelect(player, "Push", block);
    }

    @Override public ElementalPart elementAt(Location point) {
        if (patch != null) for (Stone stone : patch.stones) {
            if (stone.center.equals(point)) return stone.shot;
        }
        return ElementalPart.NONE;
    }

    @Override public void progress() {
        if (!bPlayer.canBendIgnoreBindsCooldowns(this) || patch.stones.isEmpty()) { remove(); return; }
        boolean rising = patch.lift > 0;
        double step = Math.min(speed, rising ? patch.lift : range - travelled);
        Vector heading = rising ? new Vector(0, 1, 0) : direction;
        if (rising) patch.lift -= step;
        else travelled += step;
        for (Stone stone : List.copyOf(patch.stones)) {
            if (isRemoved()) return;
            if (stone.waypoint != null) {
                Vector exit = stone.waypoint.toVector().subtract(stone.center.toVector());
                double stride = Math.min(exit.length(), step);
                if (!advance(stone, exit.normalize(), stride, false)) retire(stone);
                else if (stone.center.distanceSquared(stone.waypoint) < .000001) stone.waypoint = null;
            } else if (!advance(stone, heading, step, rising)) retire(stone);
        }
        if (patch.stones.isEmpty() || travelled >= range) remove();
    }

    private boolean mayHit(LivingEntity victim) {
        if (victim.equals(player) || victim.getWorld() != player.getWorld() || !victim.isValid() || victim.isDead()
                || victim.isInvulnerable() || victim.hasMetadata("BendingImmunity")
                || GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation())) return false;
        if (victim instanceof Player other && (!other.isOnline() || !player.getWorld().getPVP() || !player.canSee(other)
                || other.getGameMode() == GameMode.CREATIVE || other.getGameMode() == GameMode.SPECTATOR
                || Commands.invincible.contains(other.getName()))) return false;
        return !BendingBoardManager.isTeammate(player, victim);
    }

    private void impact(LivingEntity victim) {
        if (!mayHit(victim) || isRemoved() || !hit.add(victim.getUniqueId())) return;
        Location before = victim.getLocation();
        double health = victim.getHealth() + victim.getAbsorptionAmount();
        if (DamageHandler.damageEntityConfirmed(victim, damage, this) && !isRemoved() && mayHit(victim)
                && victim.getHealth() + victim.getAbsorptionAmount() < health && knockback > 0)
            Shockwave.applyHitImpulse(this, player, before.getWorld(), victim, before, direction.clone().multiply(knockback));
    }

    private boolean advance(Stone stone, Vector heading, double step, boolean rising) {
        if (!stone.display.isValid() || !EarthAim.loaded(stone.center)) return false;
        // Sweep the volume before tracing entities, so a thin wall always wins over a target behind it.
        Location end = stone.center;
        int samples = (int) Math.ceil(step / .2);
        for (int i = 1; i <= samples; i++) {
            Location next = stone.center.clone().add(heading.clone().multiply(step * i / samples));
            if (!stone.clear(next)) break;
            if (AirShield.blocksAttack(this, end, next) || isRemoved()) return false;
            if (!rising && reactAt(next, stone.shot, heading)) return false;
            end = next;
        }
        if (isRemoved() || end == stone.center) return false;
        if (!rising) {
            var contact = stone.center.getWorld().rayTraceEntities(stone.center, heading, stone.center.distance(end), RADIUS,
                    entity -> entity instanceof LivingEntity living && mayHit(living));
            if (isRemoved()) return false;
            if (contact != null && contact.getHitEntity() instanceof LivingEntity living) {
                stone.center = contact.getHitPosition().toLocation(stone.center.getWorld());
                impact(living);
                return false;
            }
        }
        boolean clear = stone.center.distanceSquared(end) + 1e-8 >= step * step;
        stone.center = end;
        return clear && stone.display.teleport(stone.center);
    }

    private void retire(Stone stone) {
        if (!patch.stones.remove(stone) || stone.display == null) return;
        try {
            if (stone.display.isValid() && EarthAim.loaded(stone.center)) stone.debris(12);
        } finally {
            stone.display.remove();
        }
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst()) return;
        for (Stone stone : patch.stones) {
            if (stone.center.equals(collision.getLocationFirst())) {
                retire(stone);
                if (patch.stones.isEmpty()) remove();
                return;
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try {
            super.remove();
        } finally {
            if (patch != null) patch.close(this);
        }
    }

    public List<Block> getSourceBlocks() { return sources == null ? List.of() : sources; }
    public Vector getDirection() { return direction == null ? new Vector() : direction.clone(); }
    @Override public Location getLocation() { return patch == null ? null : patch.location(); }
    @Override public List<Location> getLocations() { return patch == null ? List.of() : patch.locations(); }
    @Override public double getCollisionRadius() { return RADIUS; }
    @Override public String getName() { return "Push"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
