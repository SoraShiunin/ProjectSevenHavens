package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.World;

import com.projectsevenhavens.ability.util.MultiAbilityManager;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;

/** Wilds' separately registered, interruptible levitation variant. */
public final class Float2 extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.Float2.";
    private final int castSlot;
    private final World castWorld;
    private long cooldown;
    private int duration;
    private int amplifier;
    private boolean committed;

    public Float2(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
        var gate1990 = BloodGate.Float2_Float2_gate1.observe(bPlayer == null);
        if (gate1990.probe == 2) gate1990 = gate1990.observe(bPlayer.canBend(this));
        if (gate1990.probe == 3) gate1990 = gate1990.observe(hasAbility(player, Float2.class));
        if (gate1990.accept()) return;
        var config = SpiritModule.getConfig();
        long recovery = config.getLong(CONFIG + "Cooldown", BloodTuning.Read_Float2_Cooldown);
        int[] settings = new int[2];
        cooldown = BloodRules.shade_float_settings(true, config.getInt(CONFIG + "DurationTicks", BloodTuning.Read_Float2_DurationTicks),
                config.getInt(CONFIG + "Amplifier", BloodTuning.Read_Float2_Amplifier), recovery, settings);
        duration = settings[0];
        amplifier = settings[1];
        committed = Methods.startFloat(this);
    }

    /** Dispatch exactly once per qualifying left-click. */
    public static void punch(Player player) {
        var active = getAbility(player, Float2.class);
        if (active == null) new Float2(player);
        else active.remove();
    }

    public static void cancel(Player player) {
        var active = getAbility(player, Float2.class);
        if (active != null) active.remove();
    }

    private boolean ownsCast() {
        if (bPlayer == null || castWorld == null || castWorld != player.getWorld()) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override public void progress() {
        int[] options = new int[2];
        int order = !committed ? 0 : BloodRules.statechange_float(true, committed, ownsCast(), player.isOnline(),
                player.isDead(), getRunningTicks(), duration, options);
        var gate1991 = BloodGate.Float2_progress_gate1.observe(order == 0);
        if (gate1991.probe == 2) gate1991 = gate1991.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1991.accept()) { remove(); return; }
        for (; order != 0; order >>>= 4) {
            switch (order & 15) {
                case BloodRules.STATECHANGE_OP_RENDER -> {
                    if (!committed) return;
                    var particleLocation = player.getLocation().add(0, .15, 0);
                    var palette = Methods.getSpiritType(player);
                    if (palette == SpiritElement.DARK) Methods.spawnParticle(Particle.WITCH, particleLocation, options[0], .3, .3, .3, 0);
                    else if (palette == SpiritElement.LIGHT) Methods.displaySpellInstantParticle(particleLocation, options[0], .3, .3, .3, 0);
                    else Methods.spawnParticle(Particle.ENCHANTED_HIT, particleLocation, options[0], .3, .3, .3, 0);
                }
                case BloodRules.STATECHANGE_OP_PULSE ->
                        player.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, options[1], amplifier));
            }
        }
    }

    @Override public void remove() {
        int order = committed ? BloodRules.statechange_stop_float(true, true) : 0;
        committed = false;
        for (; order != 0; order >>>= 4) {
            switch (order & 15) {

                case BloodRules.STATECHANGE_OP_COOL -> bPlayer.addCooldown(this);
            }
        }
        super.remove();
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Float2_consumesSustainedStamina.observe(committed).accept(); }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", BloodTuning.Read_Float2_Enabled); }
    @Override public String getName() { return "Float2"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Float2.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Float2.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Float2.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Float2.isIgniteAbility; }
}
