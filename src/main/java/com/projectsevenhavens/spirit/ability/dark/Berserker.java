package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.spirit.combo.Levitation;
import com.projectsevenhavens.spirit.utilities.Methods;

public class Berserker extends DarkAbility {
    private final DisplayMotion burstMotion = new DisplayMotion();

    //TODO: Update sounds.

    private Location location;

    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    private final List<BlockDisplay> fragments = new ArrayList<>();
    private int burstAge;
    private int surgeTicks;
    private double power = 1;
    private boolean activated, closing;

    public Berserker(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this) || CoreAbility.hasAbility(player, Levitation.class)
                || CoreAbility.hasAbility(player, Berserker.class)
                || player.getHealth() < player.getMaxHealth() * .5
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            return;
        }

        setFields();
        if (player.getHealth() <= 2) return;
        if (DarkInputs.begin(this, 256)) progress();

    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Berserker.Cooldown");
        this.surgeTicks = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Berserker.DurationTicks", 200), 1, 1200);
        this.location = player.getLocation();
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || !player.getWorld().equals(location.getWorld())
                || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
            remove();
            return;
        }
        if (!activated) {
            if (!bPlayer.canBend(this) || player.getHealth() < player.getMaxHealth() * .5
                    || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) {
                remove();
                return;
            }
            double before = player.getHealth();
            double cost = Math.min(before - 2, before * .75);
            if (!Double.isFinite(cost) || cost <= 0) {
                remove();
                return;
            }
            player.setHealth(Math.max(2, before - cost));
            double sacrifice = Math.max(0, before - player.getHealth());
            if (sacrifice <= 0) {
                remove();
                return;
            }
            activated = true;
            power = 1 + Math.min(1.5, sacrifice / Math.max(1, player.getMaxHealth()) * 2);
            int points = (int) Math.floor(sacrifice);
            int ticks = Math.clamp((long) points * 10, 1, 1200);
            buff(PotionEffectType.GLOWING, ticks, 0);
            buff(PotionEffectType.STRENGTH, ticks, points / 10);
            buff(PotionEffectType.SPEED, ticks, points / 3);
            buff(PotionEffectType.DOLPHINS_GRACE, ticks, points / 3);
            buff(PotionEffectType.RESISTANCE, ticks, points / 15);
            buff(PotionEffectType.ABSORPTION, ticks, points / 15);
            if (closing || player.getWorld() != location.getWorld()) return;
            Methods.playSpiritParticles(player, location, .5, .5, .5, 0, 10);
            location.getWorld().playSound(location, Sound.ITEM_TRIDENT_RETURN, 1F, .6F);
            location = player.getLocation().add(0, 1, 0);
            int count = Math.min(60, (int) Math.ceil(sacrifice * 1.5));
            for (int i = 0; i < count; i++) {
                Material material = SpiritPalette.DARK.segment(i);
                if (isRemoved()) return;
                var shard = DisplaySpawn.block(location, display -> {
                    display.setPersistent(false);
                    display.setBlock(material.createBlockData());
                    display.setBrightness(SpiritPalette.DARK.brightness);
                    display.setInterpolationDuration(DisplayMotion.TICKS);
                });
                if (isRemoved()) { shard.remove(); return; }
                fragments.add(shard);
            }
        }
        if (burstAge >= surgeTicks) {
            remove();
            return;
        }
        if (burstAge % 5 == 0) {
            buff(PotionEffectType.SPEED, 7, 1);
            buff(PotionEffectType.JUMP_BOOST, 7, 1);
        }
        if (burstAge >= 24) {
            clearFragments();
            burstAge++;
            return;
        }
        if (burstAge % DisplayMotion.TICKS != 0) { burstAge++; return; }
        double radius = .15 + 3 * (1 - Math.exp(-burstAge / 8.0));
        for (int i = 0; i < fragments.size(); i++) {
            double y = 1 - 2 * (i + .5) / fragments.size();
            double horizontal = Math.sqrt(1 - y * y);
            double angle = i * 2.399963229728653;
            Vector3f axis = new Vector3f((float) (horizontal * Math.cos(angle)), (float) y, (float) (horizontal * Math.sin(angle)));
            float size = (float) ((.12 + .06 * (i % 3)) * Math.min(1, (24 - burstAge) / 8.0));
            BlockDisplay piece = fragments.get(i);
            var rotation = new Quaternionf().rotationAxis((float) (burstAge * .12 + i), axis);
            var offset = new Vector3f(axis).mul((float) radius);
            var pivot = rotation.transform(new Vector3f(size / 2)).add(offset);
            if (!burstMotion.pose(i, piece, location.clone().add(pivot.x, pivot.y, pivot.z), size, size, size, rotation)) continue;
            DisplayMotion.transform(piece, new Transformation(offset, rotation, new Vector3f(size), new Quaternionf()));
        }
        burstAge++;
    }

    private void buff(PotionEffectType effect, int ticks, int level) {
        if (!closing) player.addPotionEffect(new PotionEffect(effect, ticks, Math.clamp(level, 0, 16)));
    }

    public static double outgoingMultiplier(Player owner, org.bukkit.entity.LivingEntity target) {
        Berserker surge = CoreAbility.getAbility(owner, Berserker.class);
        if (surge == null || !surge.activated || surge.isRemoved() || surge.burstAge >= surge.surgeTicks
                || !owner.isOnline() || owner.isDead() || owner.getWorld() != surge.location.getWorld()
                || target.getWorld() != owner.getWorld() || !surge.bPlayer.canBendIgnoreBindsCooldowns(surge)
                || GeneralMethods.isRegionProtectedFromBuild(surge, owner.getLocation())
                || GeneralMethods.isRegionProtectedFromBuild(surge, target.getLocation())) return 1;
        return surge.power;
    }

    private void clearFragments() {
        fragments.forEach(BlockDisplay::remove);
        fragments.clear();
    }

    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        if (activated) {
            activated = false;
            bPlayer.addCooldown(this);
        }
        clearFragments();
        super.remove();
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
        return "Berserker";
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
