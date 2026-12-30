package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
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
    private double[] poses = new double[1];
    private int surgeTicks;
    private double power = 1;
    private boolean activated, closing;

    public Berserker(Player player) {
        super(player);

        var gate1657 = BloodGate.Berserker_Berserker_gate1.observe(bPlayer == null);
        if (gate1657.probe == 2) gate1657 = gate1657.observe(bPlayer.canBend(this));
        if (gate1657.probe == 3) gate1657 = gate1657.observe(CoreAbility.hasAbility(player, Levitation.class));
        if (gate1657.probe == 4) gate1657 = gate1657.observe(CoreAbility.hasAbility(player, Berserker.class));
        if (gate1657.probe == 5) gate1657 = gate1657.observe(player.getHealth() < player.getMaxHealth() * .5);
        if (gate1657.probe == 6) gate1657 = gate1657.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1657.accept()) {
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
        this.surgeTicks = Math.clamp(SpiritModule.getConfig().getInt("Abilities.Spirits.DarkSpirit.Berserker.DurationTicks", BloodTuning.Read_Spirits_DarkSpirit_Berserker_DurationTicks), BloodTuning.Rule_Berserker_Bounds_Abilities_Spirits_DarkSpirit_Berserker_DurationTicks_Min, BloodTuning.Rule_Berserker_Bounds_Abilities_Spirits_DarkSpirit_Berserker_DurationTicks_Max);
        this.location = player.getLocation();
    }

    @Override
    public void progress() {
        var gate1658 = BloodGate.Berserker_progress_gate1.observe(player.isOnline());
        if (gate1658.probe == 2) gate1658 = gate1658.observe(player.isDead());
        if (gate1658.probe == 3) gate1658 = gate1658.observe(player.getWorld().equals(location.getWorld()));
        if (gate1658.probe == 4) gate1658 = gate1658.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1658.probe == 5) gate1658 = gate1658.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1658.accept() || closing) {
            remove();
            return;
        }
        if (!activated) {
            var gate1659 = BloodGate.Berserker_progress_gate2.observe(bPlayer.canBend(this));
            if (gate1659.probe == 2) gate1659 = gate1659.observe(player.getHealth() < player.getMaxHealth() * .5);
            if (gate1659.probe == 3) gate1659 = gate1659.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
            // Permission callbacks may have retired the cast before the sacrifice.
            if (gate1659.accept() || closing || player.getWorld() != location.getWorld()) {
                remove();
                return;
            }
            double before = player.getHealth();
            double remaining = BloodRules.dark_sacrifice(before);
            if (remaining <= 0) { remove(); return; }
            player.setHealth(remaining);
            int[] buffs = new int[5];
            double multiplier = BloodRules.dark_berserker(before, player.getHealth(), player.getMaxHealth(), buffs);
            if (multiplier <= 0) { remove(); return; }
            activated = true;
            power = multiplier;
            int ticks = buffs[0];
            buff(PotionEffectType.GLOWING, ticks, 0);
            buff(PotionEffectType.STRENGTH, ticks, buffs[1]);
            buff(PotionEffectType.SPEED, ticks, buffs[2]);
            buff(PotionEffectType.DOLPHINS_GRACE, ticks, buffs[2]);
            buff(PotionEffectType.RESISTANCE, ticks, buffs[3]);
            buff(PotionEffectType.ABSORPTION, ticks, buffs[3]);
            var gate1660 = BloodGate.Berserker_progress_gate3.observe(closing);
            if (gate1660.probe == 2) gate1660 = gate1660.observe(player.getWorld() != location.getWorld());
            if (gate1660.accept()) return;
            Methods.playSpiritParticles(player, location, .5, .5, .5, 0, 10);
            location.getWorld().playSound(location, Sound.ITEM_TRIDENT_RETURN, 1F, .6F);
            location = player.getLocation().add(0, 1, 0);
            int count = buffs[4];
            poses = new double[1 + count * 5];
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
        int plan = BloodRules.malice_burst(burstAge, surgeTicks, DisplayMotion.TICKS, fragments.size(),
                Math.exp(-burstAge / 8.0), poses);
        if (plan < 0) {
            remove();
            return;
        }
        if ((plan & 1) != 0) {
            buff(PotionEffectType.SPEED, 7, 1);
            buff(PotionEffectType.JUMP_BOOST, 7, 1);
        }
        if ((plan & 2) != 0) {
            if (poses.length > 1) poses = new double[1];
            clearFragments();
            burstAge++;
            return;
        }
        if ((plan & 4) == 0) { burstAge++; return; }
        double radius = poses[0];
        for (int i = 0; i < fragments.size(); i++) {
            double y = poses[i * 5 + 1], horizontal = poses[i * 5 + 2], angle = poses[i * 5 + 3];
            Vector3f axis = new Vector3f((float) (horizontal * Math.cos(angle)), (float) y, (float) (horizontal * Math.sin(angle)));
            float size = (float) poses[i * 5 + 4];
            BlockDisplay piece = fragments.get(i);
            var rotation = new Quaternionf().rotationAxis((float) poses[i * 5 + 5], axis);
            var offset = new Vector3f(axis).mul((float) radius);
            var pivot = rotation.transform(new Vector3f(size / 2)).add(offset);
            if (!burstMotion.pose(i, piece, location.clone().add(pivot.x, pivot.y, pivot.z), size, size, size, rotation)) continue;
            DisplayMotion.transform(piece, new Transformation(offset, rotation, new Vector3f(size), new Quaternionf()));
        }
        burstAge++;
    }

    private void buff(PotionEffectType effect, int ticks, int level) {
        if (!closing) player.addPotionEffect(new PotionEffect(effect, ticks, Math.clamp(level, BloodTuning.Rule_Berserker_Bounds_level_Min, BloodTuning.Rule_Berserker_Bounds_level_Max)));
    }

    public static double outgoingMultiplier(Player owner, org.bukkit.entity.LivingEntity target) {
        Berserker surge = CoreAbility.getAbility(owner, Berserker.class);
        var gate1661 = BloodGate.Berserker_outgoingMultiplier_gate1.observe(surge == null);
        if (gate1661.probe == 2) gate1661 = gate1661.observe(surge.activated);
        if (gate1661.probe == 3) gate1661 = gate1661.observe(surge.isRemoved());
        if (gate1661.probe == 4) gate1661 = gate1661.observe(surge.burstAge >= surge.surgeTicks);
        if (gate1661.probe == 5) gate1661 = gate1661.observe(owner.isOnline());
        if (gate1661.probe == 6) gate1661 = gate1661.observe(owner.isDead());
        if (gate1661.probe == 7) gate1661 = gate1661.observe(owner.getWorld() != surge.location.getWorld());
        if (gate1661.probe == 8) gate1661 = gate1661.observe(target.getWorld() != owner.getWorld());
        if (gate1661.probe == 9) gate1661 = gate1661.observe(surge.bPlayer.canBendIgnoreBindsCooldowns(surge));
        if (gate1661.probe == 10) gate1661 = gate1661.observe(GeneralMethods.isRegionProtectedFromBuild(surge, owner.getLocation()));
        if (gate1661.probe == 11) gate1661 = gate1661.observe(GeneralMethods.isRegionProtectedFromBuild(surge, target.getLocation()));
        if (gate1661.accept() || surge.closing) return 1;
        return surge.power;
    }

    private void clearFragments() {
        if (fragments.isEmpty()) return;
        var owned = List.copyOf(fragments);
        fragments.clear();
        owned.forEach(BlockDisplay::remove);
    }

    @Override
    public void remove() {
        var gate1662 = BloodGate.Berserker_remove_gate1.observe(closing);
        if (gate1662.probe == 2) gate1662 = gate1662.observe(isRemoved());
        if (gate1662.accept()) return;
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
        return com.projectsevenhavens.util.BloodCatalog.Berserker.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Berserker.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Berserker.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Berserker.isSneakAbility;
    }
}
