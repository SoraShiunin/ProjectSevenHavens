package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.Random;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;

public class Infest extends DarkAbility implements ComboAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final double[] rootFrame = new double[257];

    //TODO: Add sounds.

    private Location circleCenter;
    private Location  location;
    private Location  location2;
    private Location  location3;

    private boolean damageEntities;
    private boolean healDarkSpirits;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.RADIUS)
    private double radius, fullRadius;
    private double counter;
    private int currPoint;
    private int effectInt;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private int resistanceDuration;
    private int offenseDuration;
    private int resistancePower;
    private int offensePower;
    
    public Infest(Player player) {
        super(player);

        var gate1750 = BloodGate.Infest_Infest_gate1.observe(bPlayer == null);
        if (gate1750.probe == 2) gate1750 = gate1750.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate1750.probe == 3) gate1750 = gate1750.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1750.accept()) {
            return;
        }
        setFields();
        var gate1751 = BloodGate.Infest_Infest_gate2.observe(Double.isFinite(radius));
        if (gate1751.probe == 2) gate1751 = gate1751.observe(radius <= 0);
        if (gate1751.probe == 3) gate1751 = gate1751.observe(SpiritFieldTargets.begin(this));
        if (gate1751.accept()) return;
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.3F, 0.1F);
        bPlayer.addCooldown(this);
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Combo.Infest.Cooldown");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Combo.Infest.Duration");
        var cfg = SpiritModule.getConfig();
        String root = "Abilities.Spirits.DarkSpirit.Combo.Infest.";
        double rawRadius = cfg.getDouble(root + "Radius");
        int interval = cfg.getInt(root + "EffectInterval");
        damage = cfg.getDouble(root + "Damage");
        damageEntities = cfg.getBoolean(root + "DamageEntities");
        healDarkSpirits = cfg.getBoolean(root + "HealDarkSpirits");
        int[] settings = {interval, cfg.getInt(root + "ResistanceDuration"), cfg.getInt(root + "ResistancePower"),
                cfg.getInt(root + "OffenseDuration"), cfg.getInt(root + "OffensePower")};
        fullRadius = radius = BloodRules.malice_infest_settings(rawRadius, settings);
        effectInt = settings[0];
        resistanceDuration = settings[1];
        resistancePower = settings[2];
        offenseDuration = settings[3];
        offensePower = settings[4];
        location = player.getLocation();
        location2 = player.getLocation();
        location3 = player.getLocation();
        circleCenter = player.getLocation();
    }

    @Override
    public void progress() {
        var gate1752 = BloodGate.Infest_progress_gate1.observe(player.isOnline());
        if (gate1752.probe == 2) gate1752 = gate1752.observe(player.isDead());
        if (gate1752.probe == 3) gate1752 = gate1752.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1752.probe == 4) gate1752 = gate1752.observe(player.getWorld().equals(circleCenter.getWorld()));
        if (gate1752.probe == 5) gate1752 = gate1752.observe(SpiritFieldTargets.allowed(this, circleCenter));
        if (gate1752.accept()) {
            remove();
            return;
        }
        double nextRadius = BloodRules.haunt_infest(getRunningTicks(), duration, fullRadius, DisplayMotion.TICKS, Math.PI, rootFrame);
        if (nextRadius < 0) { remove(); return; }
        radius = nextRadius;
        if (radius <= 0) return;
        spawnCircle();
        if (!isRemoved()) grabEntities();
    }

    private final java.util.List<org.bukkit.entity.BlockDisplay> roots = new java.util.ArrayList<>();
    private boolean closing;

    private void spawnCircle() {
        if (rootFrame[256] == 0) return;
        for (int j = 0; j < 256; j += 8) {
            double angle = rootFrame[j], end = rootFrame[j + 3];
            rootFrame[j] = Math.cos(angle);
            rootFrame[j + 1] = Math.sin(rootFrame[j + 1]);
            rootFrame[j + 2] = Math.sin(angle);
            rootFrame[j + 3] = Math.cos(end);
            rootFrame[j + 4] = Math.sin(rootFrame[j + 4]);
            rootFrame[j + 5] = Math.sin(end);
        }
        int count = BloodRules.haunt_roots(rootFrame);
        for (int i = 0; i < count; i++) {
            int p = i * 8;
            var from = new org.bukkit.util.Vector(rootFrame[p], rootFrame[p + 1], rootFrame[p + 2]);
            var span = new org.bukkit.util.Vector(rootFrame[p + 3], rootFrame[p + 4], rootFrame[p + 5]);
            float length = (float) rootFrame[p + 6];
            if (i == roots.size()) {
                var anchor = circleCenter.clone();
                anchor.setYaw(0);
                anchor.setPitch(0);
                var root = DisplaySpawn.pending(anchor);
                if (isRemoved()) { root.remove(); return; }
                root.setPersistent(false);
                root.setBlock(SpiritPalette.DARK.segment(i).createBlockData());
                root.setBrightness(SpiritPalette.DARK.brightness);
                root.setInterpolationDuration(DisplayMotion.TICKS);
                roots.add(root);
            }
            if (length < .00001) continue;
            Location left = circleCenter.clone().add(from), right = circleCenter.clone().add(from.clone().add(span));
            boolean blocked = !SpiritFieldTargets.allowed(this, left);
            if (isRemoved()) return;
            if (!blocked) blocked = !SpiritFieldTargets.allowed(this, right);
            if (isRemoved()) return;
            if (blocked) {
                displayMotion.forget(i);
                roots.get(i).setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(),
                        new org.joml.Quaternionf(), new org.joml.Vector3f(0), new org.joml.Quaternionf()));
                continue;
            }
            float w = (float) rootFrame[p + 7];
            var rotation = new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0, 0, 1),
                    new org.joml.Vector3f((float) span.getX(), (float) span.getY(), (float) span.getZ()).normalize());
            var offset = rotation.transform(new org.joml.Vector3f(-w / 2, -w / 2, -.01f))
                    .add((float) from.getX(), (float) from.getY(), (float) from.getZ());
            if (!displayMotion.pose(i, roots.get(i), left.clone().add(span.clone().multiply(.5)),
                    w, w, length + .02f, rotation)) continue;
            DisplayMotion.transform(roots.get(i), new org.bukkit.util.Transformation(offset, rotation,
                    new org.joml.Vector3f(w, w, length + .02f), new org.joml.Quaternionf()));
        }
    }

    @Override
    public void remove() {
        var gate1753 = BloodGate.Infest_remove_gate1.observe(closing);
        if (gate1753.probe == 2) gate1753 = gate1753.observe(isRemoved());
        if (gate1753.accept()) return;
        closing = true;
        roots.forEach(org.bukkit.entity.Entity::remove);
        roots.clear();
        super.remove();
    }
    private void grabEntities() {
        int[] passes = new int[2];
        int count = BloodRules.garden_field(0, radius, passes);
        for (int i = 0; i < count; i++) {
            int pass = passes[i];
            boolean self = (pass & 1) != 0;
            var targets = self ? java.util.List.<LivingEntity>of(player)
                    : SpiritFieldTargets.candidates(circleCenter, radius, player);
            for (LivingEntity living : targets) {
                var gate1754 = BloodGate.Infest_grabEntities_gate1.observe((pass & 2) != 0);
                if (gate1754.probe == 2) gate1754 = gate1754.observe(isRemoved());
                if (gate1754.accept()) return;
                if (!SpiritFieldTargets.within(this, circleCenter, radius, living, self)) continue;
                var effectGate306 = BloodGate.Infest_grabEntities_effect1.observe((pass & 4) == 0);
                if (effectGate306.probe == 2) effectGate306 = effectGate306.observe(isRemoved());
                if (effectGate306.accept()) infestEntities(self ? player : living);
            }
        }
    }

    private void infestEntities(Entity entity) {
        if (java.util.concurrent.ThreadLocalRandom.current().nextInt(effectInt) != 0 || !(entity instanceof LivingEntity living)) return;
        BendingPlayer profile = entity instanceof Player p ? BendingPlayer.getBendingPlayer(p) : null;
        int[] effects = new int[10];
        int effectPlan = BloodRules.finalmarktime_infest(entity instanceof Player,
                profile != null && profile.hasElement(com.projectsevenhavens.spirit.SpiritElement.DARK),
                !(entity instanceof Player) && SpiritFieldTargets.monster(living), healDarkSpirits, damageEntities, damage,
                resistanceDuration, resistancePower, offenseDuration, offensePower, effects);
        if (effectPlan > 0) {
            PotionEffectType[] types = {PotionEffectType.RESISTANCE, PotionEffectType.FIRE_RESISTANCE,
                    PotionEffectType.STRENGTH, PotionEffectType.SPEED};
            for (int i = 0; i < effectPlan; i++) {
                var gate1755 = BloodGate.Infest_infestEntities_gate1.observe(effects[8] != 0);
                if (gate1755.probe == 2) gate1755 = gate1755.observe(closing);
                if (gate1755.probe == 3) gate1755 = gate1755.observe(!SpiritFieldTargets.within(this, circleCenter, radius, living, living == player));
                if (gate1755.accept()) return;
                living.addPotionEffect(new PotionEffect(types[i], effects[i * 2], effects[i * 2 + 1]));
            }
            Methods.spawnParticle(effects[8] != 0 ? Particle.SOUL : Particle.ANGRY_VILLAGER,
                    living.getLocation().add(0, effects[9], 0), 1, 0, 0, 0, 0);
        } else {
            var liveBranch538 = BloodGate.Infest_infestEntities_branch1.observe(effectPlan < 0);
            if (liveBranch538.probe == 2) liveBranch538 = liveBranch538.observe(com.projectsevenhavens.spirit.ability.dark.DarkInputs.opponent(this, living));
            if (liveBranch538.probe == 3) liveBranch538 = liveBranch538.observe(DamageHandler.damageEntityConfirmed(living, damage, this));
            if (liveBranch538.accept()) {
            Methods.spawnParticle(Particle.PORTAL, living.getLocation().add(0, 1, 0), 0, 0, 0, 1.5F, 5);
        }
        }
    }

    @Override
    public Object createNewComboInstance(Player player) {
        return new Infest(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_INFEST);
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return location;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public boolean isEnabled() { return SpiritModule.getConfig().getBoolean("Abilities.Spirits.DarkSpirit.Combo.Infest.Enabled", BloodTuning.Read_Spirits_DarkSpirit_Combo_Infest_Enabled); }

    @Override
    public String getName() {
        return "Infest";
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Infest.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Infest.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Infest.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Infest.isSneakAbility;
    }
}
