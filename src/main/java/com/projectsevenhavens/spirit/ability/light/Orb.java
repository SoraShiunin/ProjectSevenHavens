package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ExplosionDebris;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;


import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;

public class Orb extends LightAbility {

    private static final String PATH = "Abilities.Spirits.LightSpirit.Orb.";

    private Location targetLoc;
    private final int castSlot;
    private final World castWorld;

    private boolean requireGround;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute("DetonateRange")
    private double detonateRange;
    @Attribute(Attribute.RANGE)
    private double effectRange;
    private int blindDuration, nauseaDuration, plantRange, potionAmp;
    @Attribute(Attribute.CHARGE_DURATION)
    private long chargeTime;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private long warmUpTime, plantedAt;

    private boolean closing, shattered;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Orb cast = getAbility(player, Orb.class);
        if (cast != null && !cast.isRemoved() && cast.targetLoc == null && cast.castSlot == slotOneBased
                && !cast.getName().equalsIgnoreCase(replacement)) cast.remove();
    }

    public static void release(Player player) {
        Orb cast = getAbility(player, Orb.class);
        if (cast != null && !cast.isRemoved() && cast.targetLoc == null) cast.advance(true);
    }

    public static boolean isPreparing(Player player) {
        Orb cast = getAbility(player, Orb.class);
        return cast != null && !cast.isRemoved() && cast.targetLoc == null;
    }

    @Override public boolean consumesSustainedStamina() { return targetLoc != null; }

    public Orb(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        if (bPlayer == null || getAbilities(Orb.class).size() >= 256 || !bPlayer.canBend(this) || hasAbility(player, Orb.class))
            return;

        setFields();
        beginSelection();
    }

    private void setFields() {
        var config = SpiritModule.getConfig();
        cooldown = Math.clamp(config.getLong(PATH + "Cooldown", 4500), 0, 120000);
        chargeTime = Math.clamp(config.getLong(PATH + "ChargeTime", 2000), 0, 60000);
        duration = Math.clamp(config.getLong(PATH + "Duration", 2500), 0, 60000);
        warmUpTime = Math.clamp(config.getLong(PATH + "WarmUpTime", 500), 0, 60000);
        damage = setting(config.getDouble(PATH + "Damage", 4), 0, 200, 4);
        plantRange = Math.clamp(config.getInt(PATH + "PlaceRange", 16), 1, 48);
        detonateRange = setting(config.getDouble(PATH + "DetonateRange", 2), 0, 12, 2);
        effectRange = setting(config.getDouble(PATH + "EffectRange", 3), 0, 16, 3);
        blindDuration = Math.clamp(config.getInt(PATH + "BlindnessDuration", 60), 0, 1200);
        nauseaDuration = Math.clamp(config.getInt(PATH + "NauseaDuration", 220), 0, 1200);
        potionAmp = Math.clamp(config.getInt(PATH + "PotionPower", 2), 0, 5);
        requireGround = config.getBoolean(PATH + "RequireGround", false);
    }

    private static double setting(double value, double min, double max, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    private boolean ownsPreparation() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override
    public void progress() { advance(false); }

    private void advance(boolean releasing) {
        if (closing || !player.isOnline() || player.isDead() || castWorld != player.getWorld() || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
        long tick = getRunningTicks();
        if (targetLoc == null) {
            if (!ownsPreparation() || tick > Math.max(200, (chargeTime + 49) / 50)) { remove(); return; }
            double charge = chargeTime <= 0 ? 1 : Math.clamp(tick * 50.0 / Math.max(1, chargeTime), 0, 1);
            Location eye = GeneralMethods.getBendingEye(player);
            if (!loaded(eye) || GeneralMethods.isRegionProtectedFromBuild(this, eye)) { remove(); return; }
            if (!releasing && player.isSneaking()) {
                Location preview = eye.clone().add(eye.getDirection().multiply(.7));
                if (loaded(preview) && !GeneralMethods.isRegionProtectedFromBuild(this, preview) && clear(eye, preview)) render(preview, charge);
                else pieces.clear();
                return;
            }
            if (charge < 1) { remove(); return; }
            Location point = eye.clone();
            for (double d = .25; d <= plantRange; d += .25) {
                Location next = eye.clone().add(eye.getDirection().multiply(d));
                if (!loaded(next) || !next.getBlock().isPassable() || GeneralMethods.isRegionProtectedFromBuild(this, next)
                        || !clear(point, next)) break;
                point = next;
                if (!targets(point, 1).isEmpty()) break;
            }
            if (requireGround) {
                Block support = null;
                for (int step = 0; step <= 3; step++) {
                    Location candidate = point.clone().subtract(0, step, 0);
                    Location above = candidate.clone().add(0, 1, 0);
                    if (!loaded(candidate) || !loaded(above)) continue;
                    Block block = candidate.getBlock();
                    Block air = above.getBlock();
                    if (block.getType().isSolid() && !(block.getState() instanceof org.bukkit.block.TileState)
                            && air.isPassable() && !air.isLiquid()
                            && !(air.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())) {
                        support = block;
                        break;
                    }
                }
                if (support == null) { remove(); return; }
                Location adjusted = point.clone();
                adjusted.setY(support.getY() + 1.35);
                if (!loaded(adjusted) || !adjusted.getBlock().isPassable() || !clear(point, adjusted)
                        || GeneralMethods.isRegionProtectedFromBuild(this, adjusted)) { remove(); return; }
                point = adjusted;
            }
            if (point.distanceSquared(eye) < .25 || GeneralMethods.isRegionProtectedFromBuild(this, point)) { remove(); return; }
            if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            targetLoc = point;
            plantedAt = tick;
            if (releasing) {
                render(targetLoc, 1);
                return;
            }
        }

        if (targetLoc.getWorld() != player.getWorld() || !loaded(targetLoc) || GeneralMethods.isRegionProtectedFromBuild(this, targetLoc)) {
            remove();
            return;
        }
        if (burstAge < 0) {
            long plantedMillis = (tick - plantedAt) * 50;
            if (plantedMillis > duration) { remove(); return; }
            if (plantedMillis < warmUpTime || targets(targetLoc, detonateRange).isEmpty()) {
                render(targetLoc, 1);
                return;
            }
            // The first planted tick may trigger if configured with a zero warmup.
            pieces.hide(0);
            if (closing) return;
            burstAge = 0;
            targetLoc.getWorld().playSound(targetLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.4f);
        }

        int expansion = Math.clamp(SpiritModule.getConfig().getInt(PATH + "ExpansionTicks", 8), 1, 40);
        double radius = Math.clamp(effectRange, 0, 16) * Math.min(1, (burstAge + 1.0) / expansion);
        render(targetLoc, 1);
        if (burstAge < expansion) {
            for (LivingEntity living : targets(targetLoc, radius)) {
                if (closing) return;
                if (hit.size() >= 128 || hit.contains(living.getUniqueId()) || AirShield.blocksAttack(this, living.getEyeLocation())
                        || Shelter.blocksAttack(this, living.getBoundingBox().getCenter().toLocation(living.getWorld()))
                        || !hit.add(living.getUniqueId())) continue;
                if (damage > 0 && !DamageHandler.damageEntityConfirmed(living, damage, this)) continue;
                boolean applied = damage > 0;
                if (validHit(living, radius)) {
                    if (blindDuration > 0) applied |= living.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blindDuration, potionAmp));
                    if (nauseaDuration > 0 && validHit(living, radius)) applied |= living.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, nauseaDuration, potionAmp));
                }
                // One shatter for the entire expanding orb, even when it hits several targets.
                if (applied && !shattered && !closing && !isRemoved()) {
                    shattered = true;
                    ExplosionDebris.burst(this, targetLoc, SpiritPalette.LIGHT.accent);
                }
            }
            for (int i = 0; i < 32; i++) {
                double y = 1 - 2 * (i + .5) / 32, angle = i * 2.3999632297, r = Math.sqrt(1-y*y);
                Location at = targetLoc.clone().add(radius*r*Math.cos(angle),radius*y,radius*r*Math.sin(angle));
                if (!closing && loaded(at) && !GeneralMethods.isRegionProtectedFromBuild(this, at))
                    LightMotes.glow(at, tick, 1, .03);
            }
        }
        if (++burstAge >= Math.max(16, expansion)) remove();
    }

    private boolean validHit(LivingEntity target, double radius) {
        if (closing || player.getWorld() != castWorld || target.getWorld() != castWorld
                || !com.projectsevenhavens.spirit.utilities.Methods.canTargetOpponent(player, target, this)) return false;
        Location point = target.getBoundingBox().getCenter().toLocation(castWorld);
        return point.distanceSquared(targetLoc) <= radius * radius && clear(targetLoc, point, .05);
    }

    private static boolean loaded(Location point) {
        var world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(point) && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private boolean clear(Location from, Location to) { return clear(from, to, .15); }

    private boolean clear(Location from, Location to, double radius) {
        Vector ray = to.toVector().subtract(from.toVector());
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, from, ray, radius);
    }

    private int burstAge = -1;
    private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
    private final SpiritDisplayParts pieces = new SpiritDisplayParts(7);

    private List<LivingEntity> targets(Location point, double radius) {
        List<LivingEntity> eligible = new ArrayList<>();
        if (radius <= 0) return eligible;
        for (Entity entity : point.getWorld().getNearbyEntities(point, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || living.equals(player) || !living.isValid() || living.isDead()
                    || living.isInvulnerable() || living instanceof org.bukkit.entity.ArmorStand
                    || living.hasMetadata("BendingImmunity")
                    || living instanceof org.bukkit.entity.Tameable pet && player.equals(pet.getOwner())) continue;
            if (living instanceof Player recipient && (!recipient.isOnline() || recipient.getGameMode() == org.bukkit.GameMode.SPECTATOR
                    || recipient.getGameMode() == org.bukkit.GameMode.CREATIVE || !point.getWorld().getPVP() || !player.canSee(recipient)
                    || com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName())
                    || BendingBoardManager.isTeammate(player, recipient))) continue;
            Location center = living.getBoundingBox().getCenter().toLocation(point.getWorld());
            if (!loaded(center) || center.distanceSquared(point) > radius * radius
                    || GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation())
                    || GeneralMethods.isRegionProtectedFromBuild(this, center)
                    || !clear(point, center, .05)) continue;
            eligible.add(living);
            if (eligible.size() >= 128) break;
        }
        return eligible;
    }

    private void render(Location center, double charge) {
        int first = burstAge < 0 ? 0 : 1;
        for (int i = first; !closing && i < 7; i++) {
            double angle = (getRunningTicks() - Math.max(0, burstAge)) * .065 + (i - 1) * Math.PI / 3;
            double radius = burstAge < 0 ? .9 - .48 * charge : .42 + burstAge * .12;
            Location at = center.clone();
            Vector direction = new Vector(Math.cos(angle), .55 * Math.sin(angle * 2 + i - 1), Math.sin(angle));
            if (burstAge >= 0) direction.normalize();
            if (i != 0) at.add(direction.clone().multiply(radius));
            at.setYaw(0); at.setPitch(0);
            if (!loaded(at) || GeneralMethods.isRegionProtectedFromBuild(this, at)) {
                pieces.hide(i);
                continue;
            }
            if (!pieces.due(i)) continue;
            float size = (float)(i == 0 ? .18 + charge*.16 : .14*Math.max(0,1-Math.max(0,burstAge+1)/16.0));
            var rotation = burstAge < 0
                    ? new org.joml.Quaternionf().rotateZ((float)(getRunningTicks()*.035 + (i == 0 ? 0 : .35)))
                    : new org.joml.Quaternionf().rotationYXZ((float) Math.atan2(direction.getX(), direction.getZ()),
                            (float) -Math.asin(direction.getY()), (float) (burstAge * .09));
            var material = i == 0 ? SpiritPalette.LIGHT.core : SpiritPalette.LIGHT.accent;
            if (!pieces.pose(i, at, material, size, size, size, rotation)) continue;
            var piece = pieces.place(i, at, material);
            if (piece == null) continue;
            if (piece.getTeleportDuration() == 0) DisplayMotion.smooth(piece);
            DisplayMotion.transform(piece, new org.bukkit.util.Transformation(rotation.transform(new org.joml.Vector3f(-size/2)),
                    rotation, new org.joml.Vector3f(size), new org.joml.Quaternionf()));
        }
        if (!closing && burstAge < 0 && getRunningTicks() % 6 == 0 && loaded(center)
                && !GeneralMethods.isRegionProtectedFromBuild(this, center)) LightMotes.glow(center, getRunningTicks(), 2, .16);
    }

    @Override
    public void remove() {
        if (closing) return;
        closing = true;
        try {
            pieces.close();
            if (targetLoc != null) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }
    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return targetLoc;
    }

    @Override
    public String getName() {
        return "Orb";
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
