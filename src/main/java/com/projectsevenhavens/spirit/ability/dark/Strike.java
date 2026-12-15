package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.BeamBend;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.util.TetherPath;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;

public class Strike extends DarkAbility {
    private static final int MAX_LINKS = 24;
    private static final double EXTENSION = .55;
    private final BeamBend bend = new BeamBend();
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final DisplayMotion.Path cord = new DisplayMotion.Path(MAX_LINKS + 1);
    private final java.util.List<BlockDisplay> tendril = new java.util.ArrayList<>();
    private int visible;

    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private LivingEntity target;
    private Location location, origin;
    private long acquired;
    private boolean committed, closing;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    public Strike(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this)) {
            return;
        }

        setFields();
        if (!Double.isFinite(radius) || !Double.isFinite(range) || !Double.isFinite(speed)
                || radius <= 0 || range <= 0 || speed <= 0) return;
        beginSelection();
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Strike.Cooldown");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Damage");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Speed", .9);
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Radius");
        this.location = GeneralMethods.getBendingEye(player);
    }

    // Fix spacing for the entire cast. A longer reach adds length at the tip, never at the player.
    private double spacing() { return Math.max(.6, Math.min(24, range) / MAX_LINKS); }

    private int links(double distance) {
        return Math.clamp((int) Math.ceil(distance / spacing() - 1e-8), 1, MAX_LINKS);
    }

    private boolean acquire(Location eye, double reach) {
        if (getRunningTicks() > 60) return false;
        double distance = Math.min(reach, .6 + getRunningTicks() * EXTENSION);
        bend.sample(eye.getDirection());
        int count = links(distance);
        Location root = DisplayOrigin.body(player);
        cord.put(0, root);
        location = eye;
        for (int i = 0; i < count; i++) {
            double from = i * spacing(), to = Math.min(distance, from + spacing());
            Vector step = bend.direction((from + to) / (2 * distance)).multiply(to - from);
            Location next = location.clone().add(step);
            if (!AirMovementRoute.clear(this, location, step, .15)
                    || AirShield.blocksAttack(this, location, next) || isRemoved()) return false;
            location = next;
            // Keep the eye trace clear of the caster. Ease the first few visible links up from the torso.
            double drop = (eye.getY() - root.getY()) * Math.max(0, 1 - to / 3) * Math.min(1, distance - to);
            cord.put(i + 1, next.clone().subtract(0, drop, 0));
        }
        var world = eye.getWorld();
        if (!CastChecks.permitted(this, location)) return false;
        double search = Math.min(2, radius) + .5;
        Vector zone = location.toVector();
        target = world.getNearbyEntities(location, search, search, search).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(e -> DarkInputs.opponent(this, e) && player.hasLineOfSight(e))
                .filter(e -> e.getBoundingBox().getCenter().distanceSquared(zone) <= Math.pow(Math.max(radius, e.getWidth() / 2), 2)
                        && e.getBoundingBox().getCenter().distanceSquared(eye.toVector()) <= Math.pow(reach + 2, 2))
                .min(java.util.Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(zone))).orElse(null);
        if (target == null) return drawTendril(count, links(Math.min(reach, distance + DisplayMotion.TICKS * EXTENSION)));
        if (isRemoved() || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) return false;
        committed = true;
        acquired = getRunningTicks();
        origin = player.getLocation();
        return true;
    }

    @Override public boolean consumesSustainedStamina() { return false; }

    @Override public void progress() {
        if (!player.isOnline() || player.isDead() || !binding.valid(this) || bPlayer.getCurrentSlot() + 1 != binding.slot()
                || !bPlayer.canBendIgnoreBindsCooldowns(this) || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            remove();
            return;
        }
        double reach = Math.min(24, range);
        Location eye = player.getEyeLocation();
        if (target == null && !acquire(eye, reach)) { remove(); return; }
        if (target == null || isRemoved()) return;
        double limit = (reach + 2) * (reach + 2);
        if (getRunningTicks() - acquired > 35 || !binding.valid(this) || origin.distanceSquared(player.getLocation()) > limit
                || !DarkInputs.opponent(this, target) || !player.hasLineOfSight(target)
                || target.getBoundingBox().getCenter().distanceSquared(eye.toVector()) > limit) { remove(); return; }
        Location center = player.getLocation().add(0, .9, 0);
        location = target.getBoundingBox().getCenter().toLocation(player.getWorld());
        Vector delta = location.toVector().subtract(center.toVector());
        if (delta.length() <= Math.max(1.1, target.getWidth() / 2 + .6)) {
            if (DamageHandler.damageEntityConfirmed(target, damage, this) && !isRemoved() && binding.valid(this)) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 1));
                if (closing || !binding.valid(this)) { remove(); return; }
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 7));
                if (closing || !binding.valid(this)) { remove(); return; }
                player.getWorld().playSound(location, Sound.ENTITY_PLAYER_BURP, .2F, .5F);
                location.getWorld().spawnParticle(Particle.REVERSE_PORTAL, location, 16, .3, .3, .3, 0);
            }
            remove();
            return;
        }
        if (!Double.isFinite(speed) || speed <= 0) { remove(); return; }
        Vector motion = delta.normalize().multiply(Math.min(1.5, speed));
        motion.setY(Math.clamp(motion.getY(), -.5, .5));
        Location next = center.clone().add(motion);
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, motion)
                || com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center, next)
                || Shelter.blocksAttack(this, next)) {
            remove();
            return;
        }
        if (!GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) -> {
            if (affected != player || closing || !binding.valid(this) || !player.isOnline() || player.isDead()
                    || bPlayer.getCurrentSlot() + 1 != binding.slot() || !DarkInputs.opponent(this, target)) return false;
            Location from = player.getLocation().add(0, .9, 0);
            Location destination = from.clone().add(actual);
            return com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, actual)
                    && !com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, destination)
                    && !Shelter.blocksAttack(this, destination) && !closing;
        })) { remove(); return; }
        if (!isRemoved() && !drawAttached(location)) remove();
    }

    /** Once attached the far end stays on the victim, and slack is reeled in as the caster approaches. */
    private boolean drawAttached(Location tip) {
        Location root = DisplayOrigin.body(player);
        Vector span = tip.toVector().subtract(root.toVector());
        double length = span.length();
        if (length < .0001) return false;
        int count = links(length);
        cord.put(0, root);
        for (int i = 1; i < count; i++) {
            double t = i * spacing() / length;
            cord.put(i, root.clone().add(span.clone().multiply(t)).subtract(0,
                    Math.sin(Math.PI * t) * Math.min(.8, length * .085), 0));
        }
        cord.put(count, tip);
        return drawTendril(count, count);
    }

    private boolean drawTendril(int count, int reserve) {
        for (int i = 0; i <= count; i++) {
            Location joint = cord.at(i);
            joint.setYaw(0);
            joint.setPitch(0);
            if (!CastChecks.permitted(this, joint)) return false;
        }
        if (!displayMotion.due() || !cord.draw(count + 1)) return true;

        // A newly spawned, full-size link pops into view. Fold the next sample's links at
        // the tip first, so their lengths and positions interpolate from the same joint.
        Location tip = cord.at(count);
        var folded = TetherPath.rod(cord.at(count - 1), tip, .12f, .025f);
        folded.getScale().zero();
        folded.getTranslation().zero(); // Unroll along the tangent, even when facing sideways.
        int keep = Math.max(visible, reserve);
        while (tendril.size() > keep) tendril.removeLast().remove();
        while (tendril.size() < keep) {
            int index = tendril.size();
            Location at = index < count ? cord.at(index) : tip;
            var link = DisplaySpawn.block(at, part -> {
                part.setBlock(SpiritPalette.DARK.segment(index).createBlockData());
                part.setBrightness(SpiritPalette.DARK.brightness);
                part.setPersistent(false);
                DisplayMotion.smooth(part);
                part.setTransformation(index < count
                        ? TetherPath.rod(at, cord.at(index + 1), index == count - 1 ? .12f : .22f, .025f)
                        : folded);
            });
            if (isRemoved() || closing || !link.isValid()) {
                link.remove();
                return false;
            }
            tendril.add(link);
        }
        for (int i = 0; i < keep; i++) {
            var link = tendril.get(i);
            Location at = i < count ? cord.at(i) : tip;
            if (!link.isValid() || link.getWorld() != at.getWorld()) return false;
            cord.interpolate(link);
            if (link.getLocation().distanceSquared(at) > 1e-8 && (!link.teleport(at) || closing
                    || !link.isValid() || link.getWorld() != at.getWorld()
                    || link.getLocation().distanceSquared(at) > .001)) return false;
            float width = i == count - 1 ? .12f : .22f;
            DisplayMotion.transform(link, i < count ? TetherPath.rod(at, cord.at(i + 1), width, .025f) : folded);
        }
        visible = count;
        return true;
    }

    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        tendril.forEach(Entity::remove);
        tendril.clear();
        if (committed) bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public boolean isCollidable() {
        return committed && !closing && isStarted() && !isRemoved() && binding.valid(this);
    }

    @Override
    public Location getLocation() {
        // The acquisition zone never launches. Only the rushing caster can collide.
        return isCollidable() ? player.getLocation().add(0, .9, 0) : null;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "Strike";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }
}
