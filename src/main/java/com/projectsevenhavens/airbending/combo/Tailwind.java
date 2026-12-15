package com.projectsevenhavens.airbending.combo;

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
            if (hasAbility(player, Tailwind.class) || submerged()) return;
            duration = Wilds.ticks(this, "duration", 440);
            level = Math.clamp(Wilds.ticks(this, "speed", 9), 1, 13);
            cooldown = Wilds.cooldown(this, 1000);
            start(false);
            if (!CastChecks.active(this)) return;
            duration = Math.clamp(duration, 1, 2400);
            if (player.getWorld() != world || submerged() || !WindCombos.commit(this)) {
                remove();
                return;
            }
            paid = true;
            wind.maintain(player, PotionEffectType.SPEED, level - 1);
        });
    }

    private boolean submerged() {
        return player.getLocation().getBlock().isLiquid() && player.getEyeLocation().getBlock().isLiquid();
    }

    @Override public void progress() {
        if (player.getWorld() != world || getRunningTicks() > duration || submerged() || !CastChecks.maintain(this, false)) {
            remove();
            return;
        }
        wind.maintain(player, PotionEffectType.SPEED, level - 1);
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
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, 1000); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
