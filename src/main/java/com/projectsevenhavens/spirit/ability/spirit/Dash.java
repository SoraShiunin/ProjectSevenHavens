package com.projectsevenhavens.spirit.ability.spirit;

import org.bukkit.Location;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class Dash extends SpiritAbility {

    private final int castSlot;
    private final World castWorld;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    @Attribute("Distance")
    private double distance;

    public Dash(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        if (bPlayer == null || !bPlayer.canBend(this) || CoreAbility.hasAbility(player, Levitation.class)) {
            return;
        }

        setFields();
        if (!com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, player.getLocation().getDirection().multiply(Math.clamp(distance, 0, 3)).setY(.2))) return;
        //Even though this is just a dash ability, we do it via start() so that attribute modifiers can work
        Methods.startAgility(this);

    }

    @Override
    public String getAbilityType() {
        return MOBILITY;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Agility.Dash.Cooldown");
        this.distance = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Agility.Dash.Distance");
    }

    private boolean ownsSelectedCast() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld() || bPlayer.getCurrentSlot() + 1 != castSlot) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot)) && bPlayer.canBendIgnoreBinds(this);
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !ownsSelectedCast()) {
            remove();
            return;
        }
        Vector velocity = Methods.setVelocity(player, (float) Math.clamp(distance, 0, 3), 0.2);
        if (!clearRoute(this, player, velocity)) {
            super.remove();
            return;
        }
        progressDash(velocity);
    }

    public static boolean clearRoute(SpiritAbility ability, Player player, Vector velocity) {
        if (!Double.isFinite(velocity.lengthSquared()) || velocity.lengthSquared() < 1e-8) return false;
        Location feet = player.getLocation();
        if (GeneralMethods.isRegionProtectedFromBuild(ability, feet.clone().add(velocity))) return false;
        // Keep the bottom of the sweep above the supporting block when launching horizontally.
        return clearPath(player.getEyeLocation(), velocity, .25) && clearPath(feet.add(0, .300001, 0), velocity, .3);
    }

    private static boolean clearPath(Location start, Vector velocity, double radius) {
        var world = start.getWorld();
        int steps = (int) Math.ceil(velocity.length() / .2);
        for (int step = 1; step <= steps; step++) {
            Vector point = start.toVector().add(velocity.clone().multiply((double) step / steps));
            BoundingBox box = BoundingBox.of(point, radius, radius, radius);
            for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
                for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                    for (int y = (int) Math.floor(box.getMinY()); y <= Math.floor(box.getMaxY()); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return false;
                        var block = world.getBlockAt(x, y, z);
                        if (!block.isPassable() && block.getBoundingBox().overlaps(box)) return false;
                    }
                }
            }
        }
        return true;
    }
    private void progressDash(Vector velocity) {
        bPlayer.addCooldown("Dash", cooldown);
        GeneralMethods.setVelocity(this, player, velocity);
        Location location = player.getLocation();
        location.getWorld().playSound(location, Sound.ENTITY_ELDER_GUARDIAN_HURT, 1.5F, 0.5F);
        location.getWorld().playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.3F, 0.5F);
        Methods.agilityTrail(player, this, 10);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 7));
        remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return player.getLocation();
    }

    @Override
    public String getName() {
        return "Agility";
    }

    @Override
    public boolean isExplosiveAbility() {
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return true;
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