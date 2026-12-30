package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
    private final World world;
    private final LivingEntity victim;
    private final long duration;
    private final double multiplier;

    public WeakeningJab(Player player) { this(player, null); }

    public WeakeningJab(Player player, Entity contact) {
        super(player);
        double reach = BloodRules.ninja_reach(Wilds.number(this, "range", BloodTuning.Wilds_WeakeningJab_Range));
        world = player.getWorld();
        victim = contact == null ? ChiContact.aimed(player, reach, t -> t.isValid() && !t.isDead() && player.canSee(t))
                : contact instanceof LivingEntity living ? living : null;
        double[] tuning = new double[1];
        duration = BloodRules.ninja_mark_profile(Math.round(AvatarState.referenceValue(bPlayer, "Power",
                Wilds.ticks(this, "duration", BloodTuning.Wilds_WeakeningJab_Duration))),
                Wilds.number(this, "vulnerability", BloodTuning.Wilds_WeakeningJab_Vulnerability), tuning);
        multiplier = tuning[0];
        long plan = BloodRules.ninja_mark(bPlayer != null, victim != null);
        var gate523 = BloodGate.WeakeningJab_WeakeningJab_gate1.observe(plan == 0);
        if (gate523.probe == 2) gate523 = gate523.observe(hasAbility(player, WeakeningJab.class));
        if (gate523.probe == 3) gate523 = gate523.observe(hasAbility(player, RapidPunch.class));
        if (gate523.accept()) return;
        boolean opened = false;
        for (; plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.NINJA_OP_FREE -> !MARKS.containsKey(victim.getUniqueId());
                case BloodRules.NINJA_OP_ACCESS -> bPlayer.canBendIgnoreBinds(this);
                case BloodRules.NINJA_OP_ELIGIBLE -> eligible();
                case BloodRules.NINJA_OP_CONTACT -> ChiContact.reachable(player, victim, reach, false);
                case BloodRules.NINJA_OP_START -> {
                    start(false);
                    opened = CastChecks.active(this);
                    yield opened;
                }
                case BloodRules.NINJA_OP_ACTIVE -> CastChecks.active(this);
                case BloodRules.NINJA_OP_RESERVE -> Stamina.spend(this, false);
                case BloodRules.NINJA_OP_COMMIT -> {
                    MARKS.put(victim.getUniqueId(), this);
                    ChatUtil.castStarted(this);
                    yield true;
                }
                default -> false;
            };
            if (!allowed) {
                if (opened) remove();
                return;
            }
        }
    }

    private boolean eligible() {
        return player.getWorld() == world && Wilds.hostile(this, victim)
                && (!(victim instanceof Player target) || ChiPassive.canReceiveChiBlock(target))
                && player.getWorld() == world && victim.getWorld() == world
                && player.getLocation().distanceSquared(victim.getLocation()) <= BloodTuning.Rule_WeakeningJab_ReachSquared;
    }

    private boolean live() {
        return markPhase() != 0;
    }

    private int markPhase() {
        long plan = BloodRules.ninja_mark_tick(getRunningTicks(), duration);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.NINJA_OP_SUSTAIN -> { if (!CastChecks.maintain(this, false)) return 0; }
                case BloodRules.NINJA_OP_CHECK_MARK -> { if (!eligible()) return 0; }
                case BloodRules.NINJA_OP_MINE -> { var liveBranch129 = BloodGate.WeakeningJab_markPhase_branch1.observe(MARKS.get(victim.getUniqueId()) != this);
                if (liveBranch129.probe == 2) liveBranch129 = liveBranch129.observe(isRemoved());
                if (liveBranch129.accept()) return 0; }
                case BloodRules.NINJA_OP_QUIET -> { return 1; }
                case BloodRules.NINJA_OP_FLASH -> { return 2; }
                default -> { return 0; }
            }
        }
        return 0;
    }

    static double incoming(LivingEntity victim) {
        WeakeningJab mark = MARKS.get(victim.getUniqueId());
        return mark != null && mark.victim == victim && mark.live() ? mark.multiplier : 1;
    }

    static void release(LivingEntity victim) {
        WeakeningJab mark = MARKS.get(victim.getUniqueId());
        var liveBranch130 = BloodGate.WeakeningJab_release_branch1.observe(mark != null);
        if (liveBranch130.probe == 2) liveBranch130 = liveBranch130.observe(mark.victim == victim);
        if (liveBranch130.accept()) mark.remove();
    }

    static void releaseAll() {
        for (WeakeningJab mark : List.copyOf(MARKS.values())) mark.remove();
    }

    @Override public void progress() {
        int phase = markPhase();
        if (phase == 0) {
            remove();
            return;
        }
        if (phase == 2) {
            Location center = victim.getBoundingBox().getCenter().toLocation(world);
            world.spawnParticle(Particle.CRIT, center, 5, .25, .25, .25, 0);
            world.spawnParticle(Particle.ENCHANTED_HIT, center, 3, 0, 0, 0, 0);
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
        int contact = Wilds.ticks(this, "contact-step", BloodTuning.Wilds_WeakeningJab_ContactStep);
        int index = BloodRules.ninja_recipe(contact, recipe == null ? 0 : recipe.size());
        if (index >= 0) {
            AbilityInformation step = recipe.get(index);
            if (step.getClickType() == ClickType.RIGHT_CLICK) step.setClickType(ClickType.RIGHT_CLICK_ENTITY);
            if (step.getClickType() == ClickType.LEFT_CLICK) step.setClickType(ClickType.LEFT_CLICK_ENTITY);
        }
        return recipe;
    }
    @Override public String getName() { return "WeakeningJab"; }
    @Override public Location getLocation() { return victim == null ? null : victim.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 6000); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.WeakeningJab.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.WeakeningJab.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.WeakeningJab.isHarmlessAbility; }
}
