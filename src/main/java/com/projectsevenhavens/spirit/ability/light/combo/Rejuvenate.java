package com.projectsevenhavens.spirit.ability.light.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;

public class Rejuvenate extends LightAbility implements ComboAbility {


    private Location circleCenter;

    private boolean damageDarkSpirits, damageMonsters;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.RADIUS)
    private double radius, fullRadius;
    private int effectInt;
    private final double[] field = new double[5];
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private int regenduration;
    private int regenpower;

    public Rejuvenate(Player player) {
        super(player);

        var gate1940 = BloodGate.Rejuvenate_Rejuvenate_gate1.observe(bPlayer == null);
        if (gate1940.probe == 2) gate1940 = gate1940.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate1940.probe == 3) gate1940 = gate1940.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1940.accept()) {
            return;
        }
        setFields();
        if (!BloodRules.finalflarelight_field(radius, effectInt, false, field)) return;
        radius = fullRadius = field[0];
        effectInt = (int) field[1];
        if (!SpiritFieldTargets.begin(this)) return;
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, .07F, 5);
        bPlayer.addCooldown(this);
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Duration");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Radius");
        this.effectInt = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.EffectInterval");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Damage");
        this.damageDarkSpirits = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtDarkSpirits");
        this.damageMonsters = SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.HurtMonsters");
        this.regenduration = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenDuration");
        this.regenpower = SpiritModule.getConfig().getInt("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.RegenPower");
        circleCenter = player.getLocation();
    }

    @Override
    public void progress() {
        var gate1941 = BloodGate.Rejuvenate_progress_gate1.observe(player.isOnline());
        if (gate1941.probe == 2) gate1941 = gate1941.observe(player.isDead());
        if (gate1941.probe == 3) gate1941 = gate1941.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1941.probe == 4) gate1941 = gate1941.observe(player.getWorld().equals(circleCenter.getWorld()));
        if (gate1941.probe == 5) gate1941 = gate1941.observe(SpiritFieldTargets.allowed(this, circleCenter));
        if (gate1941.accept()) {
            remove();
            return;
        }
        double[] radii = new double[2];
        int step = BloodRules.finalflarelight_ring(getRunningTicks(), duration, fullRadius, field[3] != 0, radii);
        if (step < 0) { remove(); return; }
        radius = radii[0];
        if ((step & 1) == 0) return;
        SpiritFieldTargets.lightRing(this, circleCenter, radius, (step & 2) != 0);
        var effectGate360 = BloodGate.Rejuvenate_progress_effect1.observe(isRemoved());
        if (effectGate360.probe == 2) effectGate360 = effectGate360.observe((step & 8) != 0);
        if (effectGate360.accept()) grabEntities();
    }

    private void grabEntities() {
        int[] passes = new int[2];
        int count = BloodRules.garden_field(1, radius, passes);
        for (int i = 0; i < count; i++) {
            int pass = passes[i];
            boolean self = (pass & 1) != 0;
            var targets = self ? java.util.List.<LivingEntity>of(player)
                    : SpiritFieldTargets.candidates(circleCenter, radius, player);
            for (LivingEntity living : targets) {
                var gate1942 = BloodGate.Rejuvenate_grabEntities_gate1.observe((pass & 2) != 0);
                if (gate1942.probe == 2) gate1942 = gate1942.observe(isRemoved());
                if (gate1942.accept()) return;
                if (!SpiritFieldTargets.within(this, circleCenter, radius, living, self)) continue;
                roll(self ? player : living);
            }
        }
    }

    private void roll(LivingEntity target) {
        if (ThreadLocalRandom.current().nextInt(effectInt) == (int) field[2]) applyField(target);
    }

    private void applyField(LivingEntity target) {
        var decision920 = BloodGate.Rejuvenate_applyField_decision1.observe(damageMonsters);
        if (decision920.probe == 2) decision920 = decision920.observe(SpiritFieldTargets.monster(target));
        boolean monster = decision920.accept();
        var bender = target instanceof Player p ? BendingPlayer.getBendingPlayer(p) : null;
        var decision921 = BloodGate.Rejuvenate_applyField_decision2.observe(damageDarkSpirits);
        if (decision921.probe == 2) decision921 = decision921.observe(bender != null);
        if (decision921.probe == 3) decision921 = decision921.observe(bender.hasElement(SpiritElement.DARK));
        boolean dark = decision921.accept();
        int[] potion = new int[2];
        int action = BloodRules.halo_rejuvenate(target instanceof Player, monster, dark,
                dark && bender.hasElement(SpiritElement.LIGHT), damageMonsters, damageDarkSpirits,
                damage, regenduration, regenpower, potion);
        if (action <= 0) {
            var effectGate361 = BloodGate.Rejuvenate_applyField_effect1.observe(action < 0);
            if (effectGate361.probe == 2) effectGate361 = effectGate361.observe(SpiritFieldTargets.hostile(this, target));
            if (effectGate361.accept()) DamageHandler.damageEntity(target, damage, this);
            return;
        }
        var gate1943 = BloodGate.Rejuvenate_applyField_gate1.observe(target.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, potion[0], potion[1])));
        if (gate1943.probe == 2) gate1943 = gate1943.observe(isRemoved());
        if (gate1943.accept()) return;
        Methods.spawnParticle(Particle.HEART, target.getLocation().add(0, field[4], 0), 0, 0, 0, 0, 1);
    }
    @Override
    public Object createNewComboInstance(Player player) {
        return new Rejuvenate(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_REJUVENATE);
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
    public boolean isEnabled() { return SpiritModule.getConfig().getBoolean("Abilities.Spirits.LightSpirit.Combo.Rejuvenate.Enabled", BloodTuning.Read_Spirits_LightSpirit_Combo_Rejuvenate_Enabled); }

    @Override
    public String getName() {
        return "Rejuvenate";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Rejuvenate.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Rejuvenate.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Rejuvenate.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Rejuvenate.isSneakAbility;
    }
}
