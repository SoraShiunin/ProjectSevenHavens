package com.projectsevenhavens.spirit.ability.spirit;

import org.bukkit.Location;
import org.bukkit.World;

import com.projectsevenhavens.ability.util.MultiAbilityManager;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects;

/** Wilds' separately registered, interruptible levitation variant. */
public final class Float2 extends SpiritAbility {
    private static final String CONFIG = "Abilities.Spirits.Neutral.Float2.";
    private final TemporarySpiritEffects effects = new TemporarySpiritEffects();
    private final int castSlot;
    private final World castWorld;
    private long cooldown;
    private int duration;
    private int amplifier;
    private int age;
    private boolean committed;

    public Float2(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();
        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Float2.class)) return;
        var config = SpiritModule.getConfig();
        cooldown = Math.max(0, config.getLong(CONFIG + "Cooldown", 500));
        duration = Math.clamp(config.getInt(CONFIG + "DurationTicks", 90), 1, 1200);
        amplifier = Math.clamp(config.getInt(CONFIG + "Amplifier", 1), 0, 4);
        start();
        committed = isStarted() && !isRemoved();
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
        if (!committed || !ownsCast() || !player.isOnline() || player.isDead() || age >= duration
                || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
            remove();
            return;
        }
        effects.maintain(player, PotionEffectType.LEVITATION, amplifier);
        if (age++ % 5 == 0) {
            var particleLocation = player.getLocation().add(0, .15, 0);
            if (bPlayer.hasElement(SpiritElement.DARK)) Methods.spawnParticle(Particle.WITCH, particleLocation, 4, .3, .3, .3, 0);
            else if (bPlayer.hasElement(SpiritElement.LIGHT)) Methods.displaySpellInstantParticle(particleLocation, 4, .3, .3, .3, 0);
            else Methods.spawnParticle(Particle.ENCHANTED_HIT, particleLocation, 4, .3, .3, .3, 0);
        }
    }

    @Override public void remove() {
        if (committed) {
            committed = false;
            effects.release(player);
            bPlayer.addCooldown(this);
        }
        super.remove();
    }

    @Override public boolean consumesSustainedStamina() { return committed; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(CONFIG + "Enabled", true); }
    @Override public String getName() { return "Float2"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public String getAbilityType() { return MOBILITY; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
}
