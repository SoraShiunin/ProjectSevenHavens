package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class RadiantCorruption extends LightAbility implements ComboAbility {

    private Location circleCenter;

    @Attribute(Attribute.DAMAGE)
    private double playerDamage;
    @Attribute(Attribute.DAMAGE)
    private double radiantcorruptionMobDamage;
    @Attribute(Attribute.RADIUS)
    private double radius, fullRadius;
    private int effectInt;
    private final double[] field = new double[5];
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    
    public RadiantCorruption(Player player) {
        super(player);

        var gate1935 = BloodGate.RadiantCorruption_RadiantCorruption_gate1.observe(bPlayer == null);
        if (gate1935.probe == 2) gate1935 = gate1935.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate1935.probe == 3) gate1935 = gate1935.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1935.accept()) {
            return;
        }
        setFields();
        if (!BloodRules.finalflarelight_field(radius, effectInt, true, field)) return;
        radius = fullRadius = field[0];
        effectInt = (int) field[1];
        if (!SpiritFieldTargets.begin(this)) return;
        circleCenter.getWorld().playSound(circleCenter, Sound.ENTITY_WITHER_SPAWN, 0.07F, 5);
        bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Duration");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.Radius");
        this.effectInt = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.EffectInterval");
        this.playerDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.playerDamage");
        this.radiantcorruptionMobDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.RadiantCorruption.radiantcorruptionMobDamage");
        circleCenter = player.getLocation();
    }

    @Override
    public void progress() {
        var gate1936 = BloodGate.RadiantCorruption_progress_gate1.observe(player.isOnline());
        if (gate1936.probe == 2) gate1936 = gate1936.observe(player.isDead());
        if (gate1936.probe == 3) gate1936 = gate1936.observe(player.getWorld() != circleCenter.getWorld());
        if (gate1936.probe == 4) gate1936 = gate1936.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1936.probe == 5) gate1936 = gate1936.observe(SpiritFieldTargets.allowed(this, circleCenter));
        if (gate1936.accept()) {
            remove();
            return;
        }
        double[] radii = new double[2];
        int step = BloodRules.finalflarelight_ring(getRunningTicks(), duration, fullRadius, field[3] != 0, radii);
        if (step < 0) { remove(); return; }
        radius = radii[0];
        if ((step & 1) == 0) return;
        SpiritFieldTargets.lightRing(this, circleCenter, radius, (step & 2) != 0);
        if ((step & 4) != 0) fullRadius = radii[1];
        if (!isRemoved()) grabEntities();
    }

    private void grabEntities() {
        int[] passes = new int[2];
        int count = BloodRules.garden_field(2, radius, passes);
        for (int i = 0; i < count; i++) {
            int pass = passes[i];
            boolean self = (pass & 1) != 0;
            var targets = self ? java.util.List.<LivingEntity>of(player)
                    : SpiritFieldTargets.candidates(circleCenter, radius, player);
            for (LivingEntity living : targets) {
                var gate1937 = BloodGate.RadiantCorruption_grabEntities_gate1.observe((pass & 2) != 0);
                if (gate1937.probe == 2) gate1937 = gate1937.observe(isRemoved());
                if (gate1937.accept()) return;
                if (!SpiritFieldTargets.within(this, circleCenter, radius, living, self)) continue;
                if (ThreadLocalRandom.current().nextInt(effectInt) != (int) field[2]) continue;
                var effectGate359 = BloodGate.RadiantCorruption_grabEntities_effect1.observe((pass & 8) != 0);
                if (effectGate359.probe == 2) effectGate359 = effectGate359.observe(live(living));
                if (effectGate359.accept()) disruptVitality(living);
            }
        }
    }

    private boolean live(LivingEntity target) {
        var policy = BloodGate.RadiantCorruption_live;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> isRemoved();
                case 2 -> player.isOnline();
                case 3 -> player.isDead();
                case 4 -> player.getWorld() == circleCenter.getWorld();
                case 5 -> SpiritFieldTargets.allowed(this, circleCenter);
                case 6 -> SpiritFieldTargets.hostile(this, target);
                case 7 -> SpiritFieldTargets.within(this, circleCenter, radius, target, false);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void disruptVitality(LivingEntity target) {
        Player human = target instanceof Player p ? p : null;
        double[] hit = new double[3];
        int actions = BloodRules.healers_corrupt(human != null, human == null ? 0F : human.getSaturation(),
                playerDamage, radiantcorruptionMobDamage, hit);
        if ((actions & 1) != 0) human.setSaturation(0);
        if ((actions & 2) != 0)
            target.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, (int) hit[1], (int) hit[0]));
        var gate1938 = BloodGate.RadiantCorruption_disruptVitality_gate1.observe((actions & 4) == 0);
        if (gate1938.probe == 2) gate1938 = gate1938.observe(live(target));
        if (gate1938.accept()) return;
        var gate1939 = BloodGate.RadiantCorruption_disruptVitality_gate2.observe((actions & 8) != 0);
        if (gate1939.probe == 2) gate1939 = gate1939.observe(DamageHandler.damageEntityConfirmed(target, hit[2], this));
        if (gate1939.probe == 3) gate1939 = gate1939.observe(live(target));
        if (gate1939.accept()) return;

        // Snapshot all three effects before Wither. Potion callbacks may replace them or close the field.
        var converted = new java.util.ArrayList<PotionEffect>(3);
        int[] effects = new int[6];
        for (var type : java.util.List.of(PotionEffectType.ABSORPTION, PotionEffectType.HEALTH_BOOST, PotionEffectType.REGENERATION)) {
            PotionEffect effect = target.getPotionEffect(type);
            if (effect == null) continue;
            int offset = converted.size() * 2;
            effects[offset] = effect.getDuration();
            effects[offset + 1] = effect.getAmplifier();
            converted.add(effect);
        }
        int duration = BloodRules.halo_wither(effects);
        if (duration > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, duration, effects[0]));
        for (PotionEffect effect : converted) {
            if (!live(target)) return;
            if (effect.equals(target.getPotionEffect(effect.getType()))) target.removePotionEffect(effect.getType());
        }
        if (!live(target)) return;
        Methods.spawnParticle(Particle.END_ROD, target.getLocation().add(0, field[4], 0), 0, 0, 0, 0, 1);
    }
    @Override
    public Object createNewComboInstance(Player player) {
        return new RadiantCorruption(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_RADIANT_CORRUPTION);
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return circleCenter;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "RadiantCorruption";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.RadiantCorruption.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.RadiantCorruption.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.RadiantCorruption.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.RadiantCorruption.isSneakAbility;
    }
}
