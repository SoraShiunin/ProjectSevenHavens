package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.FluidCollisionMode;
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
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;

/** Wilds' selected Intoxicate handler (Intoxicate2Session): repeated free-aim pulses. */
public class Intoxicate extends DarkAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private static final String CONFIG = "Abilities.Spirits.DarkSpirit.Intoxicate.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute("SelfDamage") private double selfDamage;
    private double traveled;
    private double shardAngle;
    private final double[] shardPose = new double[18];
    private final double[] samples = new double[125];
    private Location location;
    private Vector vector;
    private long nextPulse;
    private boolean committed, closing;
    private int interval, wither, hunger, nausea;
    private final List<BlockDisplay> shards = new ArrayList<>(3);

    public Intoxicate(Player player) {
        super(player);
        var gate1692 = BloodGate.Intoxicate_Intoxicate_gate1.observe(bPlayer == null);
        if (gate1692.probe == 2) gate1692 = gate1692.observe(bPlayer.canBend(this));
        if (gate1692.accept()) return;
        var config = SpiritModule.getConfig();
        cooldown = Math.max(0, config.getLong(CONFIG + "Cooldown", BloodTuning.Read_Intoxicate_Cooldown));
        range = config.getDouble(CONFIG + "Range", BloodTuning.Read_Intoxicate_Range);
        speed = config.getDouble(CONFIG + "BlastSpeed", BloodTuning.Read_Intoxicate_BlastSpeed);
        selfDamage = config.getDouble(CONFIG + "SelfDamage", BloodTuning.Read_Intoxicate_SelfDamage);
        int[] effects = {config.getInt(CONFIG + "PulseIntervalTicks", BloodTuning.Read_Intoxicate_PulseIntervalTicks), config.getInt(CONFIG + "Potions.WitherTicks", BloodTuning.Read_Intoxicate_Potions_WitherTicks),
                config.getInt(CONFIG + "Potions.HungerTicks", BloodTuning.Read_Intoxicate_Potions_HungerTicks), config.getInt(CONFIG + "Potions.NauseaTicks", BloodTuning.Read_Intoxicate_Potions_NauseaTicks)};
        if (!BloodRules.malice_intoxicate(speed, range, selfDamage, player.getHealth(), effects)) return;
        interval = effects[0];
        wither = effects[1];
        hunger = effects[2];
        nausea = effects[3];
        beginSelection();
    }

    private boolean canPay() {
        return BloodRules.malice_payment(selfDamage, player.getHealth());
    }

    @Override public void progress() {
        var gate1693 = BloodGate.Intoxicate_progress_gate1.observe(player.isOnline());
        if (gate1693.probe == 2) gate1693 = gate1693.observe(player.isDead());
        if (gate1693.probe == 3) gate1693 = gate1693.observe(binding.valid(this));
        if (gate1693.probe == 4) gate1693 = gate1693.observe(bPlayer.canBendIgnoreBinds(this));
        if (gate1693.accept()) {
            remove();
            return;
        }
        int phase = BloodRules.malice_pulse(getRunningTicks(), committed, nextPulse, location != null,
                player.isSneaking(), player.getHealth(), selfDamage);
        if (phase < 0) { remove(); return; }
        if (phase == 0) return;
        if (phase == 1) {
            location = GeneralMethods.getBendingEye(player);
            vector = location.getDirection().normalize();
            traveled = 0;
        }
        if (!location.getWorld().equals(player.getWorld())) {
            remove();
            return;
        }
        int end = BloodRules.dark_pulse(range, traveled, speed, location.getX(), location.getY(), location.getZ(),
                vector.getX(), vector.getY(), vector.getZ(), samples);
        if (end == 0) { finishPulse(); return; }
        double step = samples[0];
        var world = location.getWorld();
        for (int i = 1; i < end; i += 4) {
            double length = samples[i];
            Location sample = location.clone();
            sample.setX(samples[i + 1]);
            sample.setY(samples[i + 2]);
            sample.setZ(samples[i + 3]);
            var gate1694 = BloodGate.Intoxicate_progress_gate2.observe(!world.isChunkLoaded(sample.getBlockX() >> 4, sample.getBlockZ() >> 4));
            if (gate1694.probe == 2) gate1694 = gate1694.observe(GeneralMethods.isRegionProtectedFromBuild(this, sample));
            if (gate1694.probe == 3) gate1694 = gate1694.observe(AirShield.blocksAttack(this, location, sample));
            if (gate1694.probe == 4) gate1694 = gate1694.observe(Shelter.blocksAttack(this, sample));
            if (gate1694.probe == 5) gate1694 = gate1694.observe(world.rayTraceBlocks(location, vector, length, FluidCollisionMode.NEVER, true) != null);
            if (gate1694.accept()) {
                finishPulse();
                return;
            }
            location = sample;
            var at = sample.toVector();
            LivingEntity target = world.getNearbyEntities(sample, 1, 1, 1,
                    entity -> entity instanceof LivingEntity living && living != player && !living.isDead()
                            && !(living instanceof Player p && (!p.isOnline() || !player.canSee(p)
                                || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.getGameMode() == org.bukkit.GameMode.CREATIVE))
                            && touches(living, at))
                    .stream().map(LivingEntity.class::cast)
                    .min(Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceSquared(at)))
                    .orElse(null);
            if (target != null) {
                var effectGate298 = BloodGate.Intoxicate_progress_effect1.observe(DarkInputs.opponent(this, target));
                if (effectGate298.probe == 2) effectGate298 = effectGate298.observe(canPay());
                if (effectGate298.accept()) impact(target);
                finishPulse();
                return;
            }
        }
        int frame = BloodRules.demon_pulse(traveled, step, range, shardPose);
        traveled = shardPose[0];
        shardAngle = shardPose[1];
        world.spawnParticle(SpiritPalette.DARK.particle, location, 2, .03, .03, .03, 0);
        drawShards((frame & 1) != 0);
        if ((frame & 2) != 0) finishPulse();
    }

    // Measure against the vertical body segment, including the rounded end caps.
    private static boolean touches(LivingEntity living, Vector at) {
        var feet = living.getLocation();
        return BloodRules.dark_pulse_contact(feet.getX(), feet.getY(), feet.getZ(), at.getX(), at.getY(),
                at.getZ(), living.getHeight(), living.getWidth());
    }

    private void impact(LivingEntity target) {
        if (!committed) {
            if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            committed = true;
        }
        var gate1695 = BloodGate.Intoxicate_impact_gate1.observe(isRemoved());
        if (gate1695.probe == 2) gate1695 = gate1695.observe(canPay());
        if (gate1695.probe == 3) gate1695 = gate1695.observe(binding.valid(this));
        if (gate1695.probe == 4) gate1695 = gate1695.observe(DarkInputs.opponent(this, target));
        if (gate1695.accept()) return;
        int[] doses = new int[8];
        player.setHealth(BloodRules.finalmarktime_doses(player.getHealth(), selfDamage, wither, hunger, nausea, doses));
        for (PotionEffect effect : target.getActivePotionEffects()) {
            var gate1696 = BloodGate.Intoxicate_impact_gate2.observe(closing);
            if (gate1696.probe == 2) gate1696 = gate1696.observe(DarkInputs.opponent(this, target));
            if (gate1696.accept()) return;
            if (effect.getType().getCategory() == org.bukkit.potion.PotionEffectTypeCategory.BENEFICIAL) target.removePotionEffect(effect.getType());
        }
        PotionEffectType[] types = {PotionEffectType.WITHER, PotionEffectType.HUNGER, PotionEffectType.NAUSEA, PotionEffectType.DARKNESS};
        for (int i = 0; i < types.length; i++) {
            var gate1697 = BloodGate.Intoxicate_impact_gate3.observe(closing);
            if (gate1697.probe == 2) gate1697 = gate1697.observe(doses[4+i] != 0);
            if (gate1697.probe == 3) gate1697 = gate1697.observe(DarkInputs.opponent(this, target));
            if (gate1697.accept()) {
                target.addPotionEffect(new PotionEffect(types[i], doses[i], doses[4+i]));
            }
        }
        Location at = target.getLocation().add(0, target.getHeight() * .5, 0);
        at.getWorld().playSound(at, Sound.ENTITY_ENDER_EYE_DEATH, .5f, .5f);
        at.getWorld().spawnParticle(Particle.WITCH, at, 8, .3, .3, .3, 0);
    }

    private void drawShards(boolean launching) {
        var gate1698 = BloodGate.Intoxicate_drawShards_gate1.observe(displayMotion.due());
        if (gate1698.probe == 2) gate1698 = gate1698.observe(shards.isEmpty());
        if (gate1698.accept()) return;
        Location anchor = launching ? DisplayOrigin.body(player) : location;
        var gate1699 = BloodGate.Intoxicate_drawShards_gate2.observe(launching);
        if (gate1699.probe == 2) gate1699 = gate1699.observe(com.projectsevenhavens.interaction.CastChecks.permitted(this, anchor));
        if (gate1699.accept()) return;
        int count = BloodRules.demon_shards(launching, traveled, anchor.getX(), anchor.getY(), anchor.getZ(),
                vector.getX(), vector.getY(), vector.getZ(), shardAngle, Math.cos(shardAngle), Math.sin(shardAngle), shardPose);
        for (int i = 0; i < count; i++) {
            int k = i * 6;
            Location at = anchor.clone();
            at.setX(shardPose[k]);
            at.setY(shardPose[k + 1]);
            at.setZ(shardPose[k + 2]);
            at.setDirection(vector);
            if (shards.size() <= i) {
                var shard = DisplaySpawn.pending(at);
                if (closing) { shard.remove(); return; }
                shard.setPersistent(false);
                DisplayMotion.smooth(shard);
                shard.setBlock(SpiritPalette.DARK.segment(i).createBlockData());
                shard.setBrightness(SpiritPalette.DARK.brightness);
                shards.add(shard);
            }
            var shard = shards.get(i);
            float width = (float) shardPose[k + 3], length = (float) shardPose[k + 4];
            var rotation = new org.joml.Quaternionf().rotateZ((float) shardPose[k + 5]);
            if (!displayMotion.pose(i, shard, at, width, width, length, rotation)) continue;
            shard.teleport(at);
            if (closing) return;
            DisplayMotion.transform(shard, new org.bukkit.util.Transformation(rotation.transform(new org.joml.Vector3f(-width/2,-width/2,-length/2)),
                    rotation, new org.joml.Vector3f(width,width,length), new org.joml.Quaternionf()));
        }
        if (launching) displayMotion.launched();
    }

    @Override public void handleCollision(Collision collision) {
        var gate1700 = BloodGate.Intoxicate_handleCollision_gate1.observe(collision.isRemovingFirst());
        if (gate1700.probe == 2) gate1700 = gate1700.observe(isCollidable());
        if (gate1700.accept()) return;
        Location contact = collision.getLocationFirst();
        var effectGate299 = BloodGate.Intoxicate_handleCollision_effect1.observe(contact == null);
        if (effectGate299.probe == 2) effectGate299 = effectGate299.observe(contact.getWorld() == location.getWorld());
        if (effectGate299.probe == 3) effectGate299 = effectGate299.observe(location.distanceSquared(contact) == 0);
        if (effectGate299.accept())
            finishPulse();
    }

    private void finishPulse() {
        location = null;
        nextPulse = BloodRules.combojet_expiry(getRunningTicks(), interval);
        var owned = List.copyOf(shards);
        shards.clear();
        owned.forEach(Entity::remove);
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Intoxicate_consumesSustainedStamina.observe(committed).accept(); }

    @Override public void remove() {
        var gate1701 = BloodGate.Intoxicate_remove_gate1.observe(closing);
        if (gate1701.probe == 2) gate1701 = gate1701.observe(isRemoved());
        if (gate1701.accept()) return;
        closing = true;
        shards.forEach(Entity::remove);
        shards.clear();
        if (committed) bPlayer.addCooldown(this);
        super.remove();
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return location == null ? player.getLocation() : location; }
    @Override public boolean isCollidable() {
        var policy = BloodGate.Intoxicate_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> isStarted();
                case 3 -> isRemoved();
                case 4 -> location != null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.Intoxicate.getCollisionRadius; }
    @Override public String getName() { return "Intoxicate"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Intoxicate.isExplosiveAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Intoxicate.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Intoxicate.isIgniteAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Intoxicate.isSneakAbility; }
}
