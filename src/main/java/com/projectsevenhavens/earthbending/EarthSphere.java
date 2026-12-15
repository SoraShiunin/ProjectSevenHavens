package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.interaction.DisplayMotion;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.SmallFireball;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.wilds.Wilds;

/** The surface underfoot supplies the shell's material without excavating the floor. */
public final class EarthSphere extends EarthAbility implements ComboAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final int PLATES = 72;
    private static final Set<UUID> OPENING = new HashSet<>();
    private final List<BlockDisplay> shell = new ArrayList<>(PLATES);
    private final List<Vector3f> offsets = new ArrayList<>(PLATES);
    private final Quaternionf roll = new Quaternionf();
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.SPEED) private double climb;
    @Attribute("Power") private double maximum;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute(Attribute.CHARGE_DURATION) private int formation;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    private double health, renderedRadius;
    private int slot;
    private String binding;
    private boolean committed, climbing;
    private Location previous;
    private BlockData dust;

    public EarthSphere(Player player) {
        super(player);
        if (bPlayer == null || hasAbility(player, EarthSphere.class) || getAbilities(EarthSphere.class).size() >= 16
                || !OPENING.add(player.getUniqueId())) return;
        try {
            if (!bPlayer.canBendIgnoreBinds(this) || !ShellInputs.validSpherePress(player)) return;
            Block ground = foundation(player);
            if (ground == null) return;
            var source = new EarthLayers.Source(ground);
            duration = Math.clamp(Wilds.ticks(this, "duration", 300), 1, 2400);
            formation = Math.clamp(Wilds.ticks(this, "formation", 12), 1, duration);
            radius = Math.clamp(Wilds.number(this, "radius", 1.65), 1.25, 8);
            climb = Math.clamp(Wilds.number(this, "climb", .24), .05, .45);
            maximum = Math.clamp(Wilds.number(this, "health", 24), 1, 1024);
            cooldown = Wilds.cooldown(this, 8000);
            slot = bPlayer.getCurrentSlot();
            binding = bPlayer.getBoundAbilityName();
            previous = player.getLocation();
            dust = source.data();
            start(false);
            if (!CastChecks.active(this)) return;
            health = maximum = Math.clamp(maximum, 1, 1024);
            radius = Math.clamp(radius, 1.25, 8);
            if (!form() || !bPlayer.canBendIgnoreBinds(this) || !ground.equals(foundation(player))
                    || !CastChecks.permitted(this, ground.getLocation()) || !source.matches(ground)
                    || !CastChecks.active(this) || !selected() || player.getWorld() != previous.getWorld()
                    || player.getLocation().distanceSquared(previous) > .01
                    || !Stamina.spend(this, false)) { remove(); return; }
            committed = true;
            if (!isRemoved()) {
                ChatUtil.castStarted(this);
                playEarthbendingSound(previous);
            }
        } catch (RuntimeException failure) {
            if (isStarted()) remove();
            throw failure;
        } finally {
            OPENING.remove(player.getUniqueId());
        }
    }

    /** Test the collision surface at the feet, never a lower layer through a gap or a bridge. */
    static Block foundation(Player player) {
        if (player.isFlying() || player.isInsideVehicle() || player.isGliding() || player.isSwimming()
                || player.isInWater() || player.isRiptiding() || hasAbility(player, EarthSurf.class)) return null;
        Location feet = player.getLocation();
        Location below = feet.clone().subtract(0, .001, 0);
        if (!BlockSource.loaded(below) || !player.getWorld().getWorldBorder().isInside(below)) return null;
        Block block = below.getBlock();
        if (!block.getType().isSolid() || block.isLiquid() || !EarthPatch.canSelect(player, "EarthSphere", block)
                || Math.abs(EarthSurf.top(block, feet) - feet.getY()) > .001) return null;
        var layer = TempBlock.get(block);
        if (layer != null && (!layer.isExposed() || !EarthLayers.settledSource(block))) return null;
        return block;
    }

    private boolean selected() {
        return slot == bPlayer.getCurrentSlot() && binding.equalsIgnoreCase(bPlayer.getBoundAbilityName());
    }

    private boolean form() {
        // Scramble the Fibonacci sphere so lost durability leaves chips all around the wearer.
        for (int i = 0; i < PLATES; i++) {
            int index = i * 29 % PLATES;
            double y = 1 - 2 * (index + .5) / PLATES, side = Math.sqrt(1 - y * y);
            double angle = index * Math.PI * (3 - Math.sqrt(5));
            var offset = new Vector3f((float) (side * Math.cos(angle)), (float) y, (float) (side * Math.sin(angle)));
            offsets.add(offset);
            Location at = previous.clone().add(offset.x * .45 * radius, .15, offset.z * .45 * radius);
            BlockDisplay plate = ShellInputs.display(this, at, dust, .015f);
            if (plate == null) return false;
            shell.add(plate);
        }
        return shell.stream().allMatch(BlockDisplay::isValid);
    }

    private boolean render(Location feet, Vector stride) {
        Vector axis = new Vector(stride.getZ(), 0, -stride.getX());
        double distance = axis.length();
        if (climbing && distance < .001) {
            var facing = CastChecks.horizontal(player);
            axis.setX(facing.getZ()).setZ(-facing.getX());
            distance = stride.getY();
        } else if (climbing) distance = Math.hypot(distance, stride.getY());
        if (Math.abs(distance) > .00001) {
            axis.normalize();
            roll.premul(new Quaternionf().rotationAxis((float) Math.clamp(distance / radius, -.3, .3),
                    (float) axis.getX(), 0, (float) axis.getZ())).normalize();
        }
        int intact = (int) Math.ceil(PLATES * Math.clamp(health / maximum, 0, 1));
        while (shell.size() > intact) shell.removeLast().remove();
        double time = Math.min(1, (getRunningTicks() + 1.0) / Math.max(1, formation));
        boolean draw = displayMotion.due();
        boolean atRest = time >= 1 && renderedRadius == radius && stride.lengthSquared() < 1e-10;
        for (int i = 0; i < shell.size(); i++) {
            BlockDisplay plate = shell.get(i);
            if (!plate.isValid()) return false;
            if (atRest) continue;
            double phase = Math.clamp((time - .65 * i / (PLATES - 1)) / .35, 0, 1);
            double growth = phase * phase * (3 - 2 * phase);
            var offset = roll.transform(new Vector3f(offsets.get(i))).mul((float) radius);
            double horizontal = .45 + .55 * growth;
            Location at = feet.clone().add(offset.x * horizontal, .15 + (offset.y + .75) * growth,
                    offset.z * horizontal);
            float size = (float) Math.max(.015, radius * .39 * growth);
            boolean publish = draw && (displayMotion.pose(i, plate, at, size, size, size, roll)
                    || (time >= 1 && stride.lengthSquared() < 1e-10));
            if (!MovingBlock.move(this, plate, at, publish)) return false;
            if (!publish) continue;
            MovingBlock.pose(plate, size, size, size, roll);
        }
        // A rider can stop between samples. Deliver that last roll before sleeping.
        if (!atRest) renderedRadius = draw && time >= 1 && stride.lengthSquared() < 1e-10 ? radius : 0;
        return true;
    }

    private boolean climb(Location feet, Vector stride) {
        if (player.isFlying() || player.isInsideVehicle() || player.isGliding() || player.isSwimming()
                || player.isInWater() || player.isRiptiding() || hasAbility(player, EarthSurf.class)) return false;
        Vector toward = stride.clone().setY(0);
        var input = player.getCurrentInput();
        if (input != null) {
            var facing = CastChecks.horizontal(player);
            Vector left = new Vector(facing.getZ(), 0, -facing.getX());
            int z = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
            int x = (input.isLeft() ? 1 : 0) - (input.isRight() ? 1 : 0);
            if (z != 0 || x != 0) toward = facing.multiply(z).add(left.multiply(x));
        }
        if (toward.lengthSquared() < .015 * .015) return false;
        Location edge = feet.clone().add(toward.normalize().multiply(player.getWidth() * .5 + .18));
        for (double y : new double[] { .3, 1.1 }) {
            Location at = edge.clone().add(0, y, 0);
            if (!BlockSource.loaded(at)) return false;
            var wall = at.getBlock();
            if (!wall.getType().isSolid() || wall.isPassable() || !EarthPatch.canSelect(player, getName(), wall)
                    || !CastChecks.permitted(this, at)) continue;
            Vector motion = player.getVelocity();
            motion.setY(Math.max(Math.clamp(climb, .05, .45), motion.getY()));
            // The wall can obstruct horizontal motion. Only lift into free headroom.
            if (!CastChecks.canMove(this, player, motion)) motion.setX(0).setZ(0);
            return CastChecks.moveSelf(this, motion);
        }
        return false;
    }

    double reserve(double damage) {
        if (!committed || !Double.isFinite(damage) || damage <= 0 || !CastChecks.maintain(this, false)
                || !selected() || health <= 0 || getRunningTicks() >= duration) return 0;
        double debit = Math.min(health, damage);
        health -= debit;
        return debit;
    }

    void settle(double amount, boolean veto) {
        if (isRemoved()) return;
        if (veto) { health = Math.min(maximum, health + amount); return; }
        Location center = getLocation();
        if (CastChecks.permitted(this, center)) {
            center.getWorld().spawnParticle(Particle.BLOCK, center, 8, .65, .65, .65, .02, dust);
            center.getWorld().playSound(center, Sound.BLOCK_STONE_BREAK, .45f, 1.15f);
        }
        if (health <= 0) remove();
    }

    private void intercept(Location center) {
        double scan = radius + 5;
        int budget = 32;
        for (var object : center.getWorld().getNearbyEntities(center, scan, scan, scan, PhysicalObjects::missile)) {
            if (isRemoved() || --budget < 0) return;
            if (!(object instanceof Projectile shot) || !ShellInputs.incoming(this, shot, center, radius, false))
                continue;
            double impact = shot instanceof AbstractArrow arrow
                    ? Math.clamp(Math.ceil(arrow.getDamage() * shot.getVelocity().length()), 1, 12)
                    : shot instanceof SmallFireball ? 4 : 1;
            if (!Double.isFinite(impact)) continue;
            // A projectile that breaks through continues with its original native damage.
            if (impact <= health) shot.remove();
            health = Math.max(0, health - impact);
            settle(impact, false);
        }
    }

    @Override public void progress() {
        if (!committed || health <= 0 || player.isSneaking() || !selected()
                || getRunningTicks() >= duration || !CastChecks.maintain(this, false)) { remove(); return; }
        radius = Math.clamp(radius, 1.25, 8);
        Location feet = player.getLocation();
        if (feet.getWorld() != previous.getWorld() || feet.distanceSquared(previous) > 16) { remove(); return; }
        Vector stride = feet.toVector().subtract(previous.toVector());
        if (!render(feet, stride)) { remove(); return; }
        previous = feet;
        climbing = climb(feet, stride);
        if (isRemoved()) return;
        intercept(getLocation());
        if (!isRemoved() && getRunningTicks() % 20 == 0)
            ChatUtil.sendActionBar(getElement().getColor() + "EarthSphere · " + (int) Math.ceil(health)
                    + " shell · " + ((duration - getRunningTicks() + 19) / 20) + "s", player);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            for (var piece : shell) piece.remove();
            shell.clear();
            if (committed) bPlayer.addCooldown(this);
        }
    }

    public double getDurability() { return health; }
    @Override public boolean consumesSustainedStamina() {
        return committed && selected() && !player.isSneaking() && getRunningTicks() < duration;
    }
    @Override public EarthSphere createNewComboInstance(Player player) { return new EarthSphere(player); }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "EarthSphere"; }
    @Override public Location getLocation() { return previous == null ? null : previous.clone().add(0, .9, 0); }
    @Override public ElementalPart elementAt(Location at) {
        return ElementalPart.of(ElementalPart.Matter.EARTH, ElementalPart.State.ORBITING);
    }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
