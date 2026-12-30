package com.projectsevenhavens.airbending.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.StanceEffects;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.wilds.Wilds;

/** AirBlast sneak-down, AirBurst sneak-up. Full submersion ends the boost. */
public final class Tailwind extends AirAbility implements ComboAbility {
    private final StanceEffects wind = new StanceEffects(10);
    private World world;
    private boolean paid;
    private int level;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute(Attribute.COOLDOWN) private long cooldown;

    public Tailwind(Player player) {
        super(player);
        WindCombos.open(this, () -> {
            world = player.getWorld();
            var gate335 = BloodGate.Tailwind_Tailwind_gate1.observe(hasAbility(player, Tailwind.class));
            if (gate335.probe == 2) gate335 = gate335.observe(speedLevel(0) == 0);
            if (gate335.accept()) return;
            duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_Tailwind_Duration);
            level = Wilds.ticks(this, "speed", BloodTuning.Wilds_Tailwind_Speed);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Tailwind_Cooldown);
            start(false);
            if (!CastChecks.active(this)) return;
            duration = BloodRules.currents_duration(duration, true);
            applyWind(true);
        });
    }

    private int speedLevel(long age) {
        boolean wet = player.getLocation().getBlock().isLiquid();
        return BloodRules.wind_tailwind(age, duration, level, wet, wet && player.getEyeLocation().getBlock().isLiquid());
    }

    @Override public void progress() {
        applyWind(false);
    }

    private void applyWind(boolean opening) {
        boolean current = player.getWorld() == world;
        long age = current && !opening ? getRunningTicks() : 0;
        var decision235 = BloodGate.Tailwind_applyWind_decision1.observe(current);
        if (decision235.probe == 2) decision235 = decision235.observe(player.getLocation().getBlock().isLiquid());
        boolean wet = decision235.accept();
        int[] effect = new int[2];
        int action = BloodRules.vortexes_tail_request(opening, current, age, duration, level, wet,
                wet && player.getEyeLocation().getBlock().isLiquid(), effect);
        boolean approved = switch (action) {
            case 1 -> WindCombos.commit(this);
            case 2 -> CastChecks.maintain(this, false);
            default -> false;
        };
        if (!approved) { remove(); return; }
        if (action == 1) {
            paid = true;
            level = effect[0];
        }
        wind.maintain(player, PotionEffectType.SPEED, effect[1]);
        if (action == 1) return;
        if (isRemoved()) return;
        world.spawnParticle(Particle.CLOUD, player.getEyeLocation(), 1, .1, .1, .1, 0);
        world.spawnParticle(Particle.CLOUD, player.getLocation().add(0, .4, 0), 1, .15, .15, .15, 0);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        wind.clear(player);
        if (paid) bPlayer.addCooldown(this);
    }

    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public Object createNewComboInstance(Player player) { return new Tailwind(player); }
    @Override public String getName() { return "Tailwind"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_Tailwind_Cooldown); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Tailwind.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Tailwind.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Tailwind.isHarmlessAbility; }
}
