package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import java.util.ArrayList;
import java.util.UUID;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.World;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

public final class Alleviate extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.Alleviate.";
    private static final double RESERVED_HEALTH = BloodTuning.Constant_Alleviate_RESERVED_HEALTH;
    private static final int PETALS = BloodTuning.Constant_Alleviate_PETALS;
    private final SpiritShards petals = new SpiritShards(PETALS);
    private static final PotionEffectType[] OTHER_BLESSING = {PotionEffectType.REGENERATION,
        PotionEffectType.NIGHT_VISION, PotionEffectType.ABSORPTION, PotionEffectType.FIRE_RESISTANCE,
        PotionEffectType.GLOWING, PotionEffectType.HEALTH_BOOST, PotionEffectType.RESISTANCE, PotionEffectType.STRENGTH};

    private final int castSlot;
    private final World castWorld;
    private UUID selected;
    private double range;
    private final double[] path = new double[2];
    private double healthCost;
    private double healing;
    private long cooldown;
    private int charge;
    private int duration;
    private int interval;
    private int blessingDuration;
    private int blessingAmplifier;
    private int nightVision;
    private boolean cleanseSelf;
    private boolean strength;
    private long begun = -1;
    private long nextHeal;
    private EffectTravel.Flight light;
    private Particle.Spell healingSpell;

    private boolean closing;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Alleviate cast = getAbility(player, Alleviate.class);
        var effectGate311 = BloodGate.Alleviate_bindingChanged_effect1.observe(cast != null);
        if (effectGate311.probe == 2) effectGate311 = effectGate311.observe(cast.isRemoved());
        if (effectGate311.probe == 3) effectGate311 = effectGate311.observe(cast.castSlot == slotOneBased);
        if (effectGate311.probe == 4) effectGate311 = effectGate311.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate311.accept()) cast.remove();
    }

    public static void release(Player player) {
        Alleviate cast = getAbility(player, Alleviate.class);
        var effectGate312 = BloodGate.Alleviate_release_effect1.observe(cast != null);
        if (effectGate312.probe == 2) effectGate312 = effectGate312.observe(cast.isRemoved());
        if (effectGate312.accept()) cast.remove();
    }

    public Alleviate(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
        var decision867 = BloodGate.Alleviate_Alleviate_decision1.observe(bPlayer == null);
        if (decision867.probe == 2) decision867 = decision867.observe(BloodTuning.Quota_AlleviateCasts.admit(getAbilities(Alleviate.class).size()));
        if (decision867.probe == 3) decision867 = decision867.observe(hasAbility(player, Alleviate.class));
        if (decision867.probe == 4) decision867 = decision867.observe(bPlayer.canBend(this));
        if (decision867.accept()) return;
        var cfg = SpiritModule.getConfig();
        range = BloodRules.day_reach(cfg.getDouble(PATH + "Others.Range", BloodTuning.Read_Alleviate_Others_Range), path);
        var target = findRecipient();
        if (target != null) {
            selected = target.getUniqueId();
            light = new EffectTravel.Flight(player.getEyeLocation(), path[0]);
        }
        String mode = selected == null ? "Self." : "Others.";
        Object channel = cfg.get(PATH + mode + "ChannelTicks", null);
        Object blessing = cfg.get(PATH + mode + "PotionDuration", null);
        long[] timers = {cfg.getLong(PATH + mode + "Cooldown", 3000), cfg.getLong(PATH + "Self.ChargeTime", BloodTuning.Read_Alleviate_Self_ChargeTime),
                cfg.getInt(PATH + "Self.HealDuration", BloodTuning.Read_Alleviate_Self_HealDuration), channel instanceof Number n ? n.intValue() : 0,
                cfg.getLong(PATH + "Others.HealInterval", BloodTuning.Read_Alleviate_Others_HealInterval), blessing instanceof Number b ? b.intValue() : 0,
                cfg.getInt(PATH + mode + "PotionLevel", 0), cfg.getInt(PATH + "Self.NightVisionDuration", BloodTuning.Read_Alleviate_Self_NightVisionDuration)};
        double[] costs = {cfg.getDouble(PATH + "Others.SelfDamage", BloodTuning.Read_Alleviate_Others_SelfDamage), cfg.getDouble(PATH + "Others.Healing", BloodTuning.Read_Alleviate_Others_Healing)};
        BloodRules.halo_channel(selected == null, channel instanceof Number, blessing instanceof Number, timers, costs);
        cooldown = timers[0];
        charge = (int) timers[1];
        duration = (int) timers[3];
        interval = (int) timers[4];
        healthCost = costs[0];
        healing = costs[1];
        blessingDuration = (int) timers[5];
        blessingAmplifier = (int) timers[6];
        nightVision = (int) timers[7];
        cleanseSelf = cfg.getBoolean(PATH + "Self.RemoveNegativePotionEffects", BloodTuning.Read_Alleviate_Self_RemoveNegativePotionEffects);
        strength = cfg.getBoolean(PATH + "StrengthEnabled", BloodTuning.Read_Alleviate_StrengthEnabled);
        int[] rgb = new int[3];
        BloodRules.day_color(color("Red"), color("Green"), color("Blue"), rgb);
        healingSpell = new Particle.Spell(Color.fromRGB(rgb[0], rgb[1], rgb[2]), 1f);
        beginSelection();
    }

    private static int color(String component) {
        return SpiritModule.getConfig().getInt(PATH + "ParticleColor." + component, 255);
    }

    private LivingEntity findRecipient() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector start = eye.toVector(), direction = eye.getDirection().normalize();
        LivingEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (var entity : eye.getWorld().getNearbyEntities(eye, range, range, range, e -> e instanceof LivingEntity)) {
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch555 = BloodGate.Alleviate_findRecipient_branch1.observe(target == player);
            if (liveBranch555.probe == 2) liveBranch555 = liveBranch555.observe(canReach(target));
            if (liveBranch555.accept()) continue;
            Vector center = target.getBoundingBox().getCenter();
            double distance = BloodRules.halo_aim(0, start.getX(), start.getY(), start.getZ(),
                    center.getX(), center.getY(), center.getZ(), direction.getX(), direction.getY(), direction.getZ(),
                    range, 0, nearestDistance);
            if (distance < 0) continue;
            nearest = target;
            nearestDistance = distance;
        }
        return nearest;
    }

    private static boolean loaded(Location point) {
        var world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private boolean canReach(LivingEntity target) {
        var gate1787 = BloodGate.Alleviate_canReach_gate1.observe(LightRecipients.eligible(player, target));
        if (gate1787.probe == 2) gate1787 = gate1787.observe(loaded(target.getLocation()));
        if (gate1787.probe == 3) gate1787 = gate1787.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
        if (gate1787.accept()) return false;
        Location point = target.getBoundingBox().getCenter().toLocation(target.getWorld());
        var gate1788 = BloodGate.Alleviate_canReach_gate2.observe(loaded(point));
        if (gate1788.probe == 2) gate1788 = gate1788.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
        if (gate1788.accept()) return false;
        if (target == player) return true;
        Location eye = player.getEyeLocation();
        if (!loaded(eye)) return false;
        double[] ray = new double[3];
        var decision868 = BloodGate.Alleviate_canReach_decision1.observe(BloodRules.finalflarelight_reach(eye.getX(), eye.getY(), eye.getZ(), point.getX(), point.getY(), point.getZ(), range, ray));
        if (decision868.probe == 2) decision868 = decision868.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, eye, new Vector(ray[0], ray[1], ray[2]), path[1]));
        return decision868.accept();
    }

    private boolean needsHelp(LivingEntity target, boolean self) {
        var max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return false;
        int need = BloodRules.day_need(target.getHealth(), max.getValue(), self, cleanseSelf);
        return need == 1 || need == 2 && target.getActivePotionEffects().stream()
                .anyMatch(effect -> effect.getType().getCategory() == org.bukkit.potion.PotionEffectTypeCategory.HARMFUL);
    }

    private boolean debitHealth() {
        if (!canReach(player)) return false;
        double[] debit = new double[1];
        int action = BloodRules.halo_channel_pay(player.getHealth(), healthCost, RESERVED_HEALTH, debit);
        if (action < 0) return false;
        if (action > 0) player.setHealth(debit[0]);
        return true;
    }

    private void heal(LivingEntity recipient) {
        var gate1789 = BloodGate.Alleviate_heal_gate1.observe(ownsChannel());
        if (gate1789.probe == 2) gate1789 = gate1789.observe(canReach(recipient));
        if (gate1789.accept()) return;
        var event = new EntityRegainHealthEvent(recipient, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(event);
        var max = recipient.getAttribute(Attribute.MAX_HEALTH);
        var effectGate313 = BloodGate.Alleviate_heal_effect1.observe(event.isCancelled());
        if (effectGate313.probe == 2) effectGate313 = effectGate313.observe(Double.isFinite(event.getAmount()));
        if (effectGate313.probe == 3) effectGate313 = effectGate313.observe(event.getAmount() > 0);
        if (effectGate313.probe == 4) effectGate313 = effectGate313.observe(max != null);
        if (effectGate313.probe == 5) effectGate313 = effectGate313.observe(ownsChannel());
        if (effectGate313.probe == 6) effectGate313 = effectGate313.observe(canReach(recipient));
        if (effectGate313.accept()) recipient.setHealth(BloodRules.day_regain(max.getValue(), recipient.getHealth(), event.getAmount()));
    }

    private boolean ownsChannel() {
        var gate1790 = BloodGate.Alleviate_ownsChannel_gate1.observe(closing);
        if (gate1790.probe == 2) gate1790 = gate1790.observe(isRemoved());
        if (gate1790.probe == 3) gate1790 = gate1790.observe(player.isOnline());
        if (gate1790.probe == 4) gate1790 = gate1790.observe(player.isDead());
        if (gate1790.probe == 5) gate1790 = gate1790.observe(bPlayer == null);
        if (gate1790.probe == 6) gate1790 = gate1790.observe(castWorld == null);
        if (gate1790.probe == 7) gate1790 = gate1790.observe(castWorld != player.getWorld());
        if (gate1790.accept()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    // Close around the recipient during selection, then bloom in slow waves while healing.
    private void drawHealing(LivingEntity recipient, long tick) {
        var body = recipient.getBoundingBox();
        Location center = body.getCenter().toLocation(recipient.getWorld());
        double[] cosine = new double[PETALS], poses = new double[PETALS * 5];
        if (begun >= 0) for (int i = 0; i < PETALS; i++) cosine[i] = Math.cos((tick - begun) * .19 + i * Math.PI);
        int count = BloodRules.day_petals(tick, charge, begun, body.getHeight(), body.getWidthX(), body.getWidthZ(),
                Math.TAU, cosine, poses);
        for (int i = 0; i < count && !closing; i++) {
            int p = i * 5;
            double angle = poses[p], radius = poses[p + 1], lift = poses[p + 2];
            Location at = center.clone().add(radius * Math.cos(angle), lift, radius * Math.sin(angle));
            if (!LightBarrier.allowed(this, at)) {
                petals.hide(i);
                continue;
            }
            petals.place(i, at, i % 2 == 0 ? SpiritPalette.LIGHT.core : SpiritPalette.LIGHT.accent,
                    .075F, (float) poses[p + 3], .11F, -angle, poses[p + 4]);
        }
    }

    @Override public void progress() {
        boolean self = selected == null;
        LivingEntity recipient = self ? player : Bukkit.getEntity(selected) instanceof LivingEntity living ? living : null;
        var gate1791 = BloodGate.Alleviate_progress_gate1.observe(player.isOnline());
        if (gate1791.probe == 2) gate1791 = gate1791.observe(player.isDead());
        if (gate1791.probe == 3) gate1791 = gate1791.observe(player.isSneaking());
        if (gate1791.probe == 4) gate1791 = gate1791.observe(canReach(player));
        if (gate1791.probe == 5) gate1791 = gate1791.observe(canReach(recipient));
        if (gate1791.probe == 6) gate1791 = gate1791.observe(ownsChannel());
        if (gate1791.probe == 7) gate1791 = gate1791.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1791.probe == 8) gate1791 = gate1791.observe(needsHelp(recipient, self));
        if (gate1791.accept()) { remove(); return; }
        long tick = getRunningTicks();
        Location point = self ? player.getLocation() : recipient.getBoundingBox().getCenter().toLocation(recipient.getWorld());
        long[] ops = new long[16];
        double[] frame = new double[4];
        int count = BloodRules.finalflarelight_channel(tick, begun, charge, duration, self, nextHeal, interval, nightVision,
                healthCost, RESERVED_HEALTH, healing, cleanseSelf, ops, frame);
        if (count < 0) { remove(); return; }
        for (int cursor = 0; cursor < count; cursor++) {
            int action = (int) ops[cursor];
            switch (action) {
                case 1 -> { if (!light.deliver(this, point, Particle.END_ROD)) return; }
                case 2 -> point.getWorld().spawnParticle(Particle.END_ROD, point, (int) frame[1], frame[0], .2, frame[0], 0);
                case 3, 15 -> {
                    var gate1792 = BloodGate.Alleviate_progress_gate2.observe(action == 15);
                    if (gate1792.probe == 2) gate1792 = gate1792.observe(player.getHealth() < frame[2]);
                    if (gate1792.probe == 3) gate1792 = gate1792.observe(Stamina.spend(this, false));
                    if (gate1792.accept()) { remove(); return; }
                }
                case 4 -> { if (!debitHealth()) { remove(); return; } }
                case 5 -> {
                    begun = tick;
                    nextHeal = ops[15];
                    point.getWorld().playSound(point, Sound.ENTITY_ENDER_EYE_DEATH, .5F, 1F);
                }
                case 6 -> heal(recipient);
                case 7 -> effect(recipient, PotionEffectType.NIGHT_VISION, nightVision, 0);
                case 8 -> cleanse(recipient, self);
                case 9 -> bless(recipient, self);
                case 10 -> { var liveBranch556 = BloodGate.Alleviate_progress_branch1.observe(ownsChannel());
                if (liveBranch556.probe == 2) liveBranch556 = liveBranch556.observe(canReach(recipient));
                if (liveBranch556.accept()) { remove(); return; } }
                case 11 -> nextHeal = ops[15];
                case 12, 18 -> {
                    if (closing) return;
                    if (action == 12) cleanse(recipient, self);
                    effect(recipient, PotionEffectType.REGENERATION, (int) frame[3], 0);
                }
                case 13, 16 -> {
                    if (closing) return;
                    point.getWorld().spawnParticle(Particle.END_ROD, point, 3, .3, .3, .3, 0);
                    if (action == 16) {
                        Location eye = player.getEyeLocation();
                        var step = point.toVector().subtract(eye.toVector());
                        double[] delta = {step.getX(), step.getY(), step.getZ()};
                        int steps = BloodRules.day_heal_path(step.length(), delta);
                        for (int i = 0; i < steps; i++) {
                            eye.add(delta[0], delta[1], delta[2]);
                            var gate1793 = BloodGate.Alleviate_progress_gate3.observe(loaded(eye));
                            if (gate1793.probe == 2) gate1793 = gate1793.observe(GeneralMethods.isRegionProtectedFromBuild(this, eye));
                            if (gate1793.accept()) break;
                            eye.getWorld().spawnParticle(Particle.INSTANT_EFFECT, eye, 1, 0, 0, 0, 0, healingSpell);
                        }
                    }
                }
                case 14 -> { if (!closing) drawHealing(recipient, tick); }
                case 17 -> drawHealing(recipient, tick);
            }
        }
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Alleviate_consumesSustainedStamina.observe(begun >= 0).accept(); }

    @Override public void remove() {
        if (closing) return;
        closing = true;
        try {
            petals.close();
            if (begun >= 0) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }

    private void effect(LivingEntity entity, PotionEffectType type, int ticks, int level) {
        var effectGate314 = BloodGate.Alleviate_effect_effect1.observe(ownsChannel());
        if (effectGate314.probe == 2) effectGate314 = effectGate314.observe(canReach(entity));
        if (effectGate314.accept()) entity.addPotionEffect(new PotionEffect(type, ticks, level));
    }

    private void cleanse(LivingEntity recipient, boolean self) {
        if (!canReach(recipient)) return;
        for (PotionEffect active : new ArrayList<>(recipient.getActivePotionEffects()))
            {
                var liveBranch557 = BloodGate.Alleviate_cleanse_branch1.observe(ownsChannel());
                if (liveBranch557.probe == 2) liveBranch557 = liveBranch557.observe(canReach(recipient));
                if (liveBranch557.probe == 3) liveBranch557 = liveBranch557.observe(active.getType().getCategory() == org.bukkit.potion.PotionEffectTypeCategory.HARMFUL);
                if (liveBranch557.accept())
                recipient.removePotionEffect(active.getType());
            }
    }

    private void bless(LivingEntity recipient, boolean self) {
        if (!canReach(recipient)) return;
        int[] gifts = new int[27];
        int end = BloodRules.day_gifts(self, self ? recipient.getHealth() : 0, blessingDuration,
                blessingAmplifier, strength, gifts);
        for (int p = 0; p < end; p += 3) {
            int id = gifts[p];
            effect(id >= 8 ? player : recipient, OTHER_BLESSING[id & 7], gifts[p + 1], gifts[p + 2]);
        }
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "Alleviate"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Alleviate.isSneakAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Alleviate.isExplosiveAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Alleviate.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Alleviate.isIgniteAbility; }
}
