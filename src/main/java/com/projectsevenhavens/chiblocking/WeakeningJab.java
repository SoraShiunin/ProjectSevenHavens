package com.projectsevenhavens.chiblocking;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.chiblocking.passive.ChiPassive;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.wilds.Wilds;

/** The final Use marks one opponent. Multiple attackers cannot stack marks on the same body. */
public final class WeakeningJab extends ChiAbility implements ComboAbility {
    private static final Map<UUID, WeakeningJab> MARKS = new HashMap<>();
    private static final Particle.DustOptions AMBER = new Particle.DustOptions(Color.fromRGB(0xe99b43), .6f);
    private final World world;
    private final LivingEntity victim;
    private final long duration;
    private final double multiplier;

    public WeakeningJab(Player player) { this(player, null); }

    public WeakeningJab(Player player, Entity contact) {
        super(player);
        double reach = Math.clamp(Wilds.number(this, "range", 4), 0, 8);
        world = player.getWorld();
        victim = contact == null ? ChiContact.aimed(player, reach, t -> t.isValid() && !t.isDead() && player.canSee(t))
                : contact instanceof LivingEntity living ? living : null;
        duration = Math.clamp(Math.round(AvatarState.referenceValue(bPlayer, "Power",
                Wilds.ticks(this, "duration", 80))), 1L, 1200L);
        multiplier = Math.clamp(Wilds.number(this, "vulnerability", 1.5), 0, 4);
        if (bPlayer == null || victim == null || hasAbility(player, WeakeningJab.class)
                || hasAbility(player, RapidPunch.class) || !canMark(reach)) return;
        start(false);
        if (!CastChecks.active(this)) return;
        if (!canMark(reach) || !CastChecks.active(this) || MARKS.containsKey(victim.getUniqueId())
                || !Stamina.spend(this, false)) {
            remove();
            return;
        }
        MARKS.put(victim.getUniqueId(), this);
        ChatUtil.castStarted(this);
    }

    private boolean canMark(double reach) {
        return !MARKS.containsKey(victim.getUniqueId()) && bPlayer.canBendIgnoreBinds(this)
                && eligible() && ChiContact.reachable(player, victim, reach, false);
    }

    private boolean eligible() {
        return player.getWorld() == world && Wilds.hostile(this, victim)
                && (!(victim instanceof Player target) || ChiPassive.canReceiveChiBlock(target))
                && player.getWorld() == world && victim.getWorld() == world
                && player.getLocation().distanceSquared(victim.getLocation()) <= 128 * 128;
    }

    private boolean live() {
        return getRunningTicks() < duration && CastChecks.maintain(this, false) && eligible()
                && MARKS.get(victim.getUniqueId()) == this && !isRemoved();
    }

    static double incoming(LivingEntity victim) {
        WeakeningJab mark = MARKS.get(victim.getUniqueId());
        return mark != null && mark.victim == victim && mark.live() ? mark.multiplier : 1;
    }

    static void release(LivingEntity victim) {
        WeakeningJab mark = MARKS.get(victim.getUniqueId());
        if (mark != null && mark.victim == victim) mark.remove();
    }

    static void releaseAll() {
        for (WeakeningJab mark : List.copyOf(MARKS.values())) mark.remove();
    }

    @Override public void progress() {
        if (!live()) {
            remove();
            return;
        }
        if (getRunningTicks() % 4 == 0) {
            Location center = victim.getBoundingBox().getCenter().toLocation(world);
            world.spawnParticle(Particle.CRIT, center, 5, .25, .25, .25, 0);
            world.spawnParticle(Particle.DUST, center, 3, 0, 0, 0, 0, AMBER);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        boolean marked = victim != null && MARKS.remove(victim.getUniqueId(), this);
        super.remove();
        if (marked) bPlayer.addCooldown(this);
    }

    @Override public WeakeningJab createNewComboInstance(Player player) { return new WeakeningJab(player); }
    @Override public ArrayList<AbilityInformation> getCombination() {
        ArrayList<AbilityInformation> recipe = Wilds.recipe(this);
        int contact = Wilds.ticks(this, "contact-step", 3);
        if (recipe != null && contact > 0 && contact <= recipe.size()) {
            AbilityInformation step = recipe.get(contact - 1);
            if (step.getClickType() == ClickType.RIGHT_CLICK) step.setClickType(ClickType.RIGHT_CLICK_ENTITY);
            if (step.getClickType() == ClickType.LEFT_CLICK) step.setClickType(ClickType.LEFT_CLICK_ENTITY);
        }
        return recipe;
    }
    @Override public String getName() { return "WeakeningJab"; }
    @Override public Location getLocation() { return victim == null ? null : victim.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 6000); }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
}
