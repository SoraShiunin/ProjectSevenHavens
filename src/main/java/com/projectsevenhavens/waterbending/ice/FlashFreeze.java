package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.wilds.Wilds;
import java.util.ArrayList;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Augment one real stream. Only WaterManipulation resolves contact, damage and knockback. */
public final class FlashFreeze extends IceAbility implements ComboAbility {
    private WaterManipulation stream;
    private LivingEntity victim;
    private FrostCuff cuff;
    private int duration;
    private long cooldown;
    private boolean armed;

    public FlashFreeze(Player player) {
        super(player);
        var decision1327 = BloodGate.FlashFreeze_FlashFreeze_decision1.observe(bPlayer == null);
        if (decision1327.probe == 2) decision1327 = decision1327.observe(Wilds.flag(this, "augment-parent", BloodTuning.Wilds_FlashFreeze_AugmentParent));
        if (decision1327.probe == 3) decision1327 = decision1327.observe(bPlayer.canIcebend());
        if (decision1327.probe == 4) decision1327 = decision1327.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision1327.probe == 5) decision1327 = decision1327.observe(hasAbility(player, FlashFreeze.class));
        if (decision1327.probe == 6) decision1327 = decision1327.observe(BloodTuning.Quota_FlashFreezeCasts.admit(getAbilities(FlashFreeze.class).size()));
        if (decision1327.accept()) return;
        var shots = getAbilities(player, WaterManipulation.class).stream().filter(this::launched).toList();
        int index = BloodRules.skating_stream(shots.stream().mapToInt(WaterManipulation::getId).toArray());
        if (index < 0) return;
        stream = shots.get(index);
        duration = Wilds.ticks(this, "freeze-duration", BloodTuning.Wilds_FlashFreeze_FreezeDuration);
        cooldown = Wilds.cooldown(this, BloodTuning.Wilds_FlashFreeze_Cooldown);
        start(false);
        if (!CastChecks.active(this)) return;
        var decision1328 = BloodGate.FlashFreeze_FlashFreeze_decision2.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision1328.probe == 2) decision1328 = decision1328.observe(bPlayer.canIcebend());
        if (decision1328.probe == 3) decision1328 = decision1328.observe(launched(stream));
        if (decision1328.probe == 4) decision1328 = decision1328.observe(Stamina.spend(this, false));
        boolean paid = decision1328.accept();
        armed = BloodRules.spear_flash(0, paid, armed, cuff != null, 0, duration, new double[4]) == 1;
        if (!armed) { remove(); return; }
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
    }

    private boolean launched(WaterManipulation shot) {
        var decision1329 = BloodGate.FlashFreeze_launched_decision1.observe(shot != null);
        if (decision1329.probe == 2) decision1329 = decision1329.observe(shot.getPlayer() == player);
        if (decision1329.probe == 3) decision1329 = decision1329.observe(shot.getBendingPlayer() == bPlayer);
        if (decision1329.probe == 4) decision1329 = decision1329.observe(BloodRules.spear_shot(shot.isProgressing(), shot.isDisplacing(), shot.isFalling()));
        if (decision1329.probe == 5) decision1329 = decision1329.observe(CastChecks.permitted(this, shot.getLocation()));
        if (decision1329.probe == 6) decision1329 = decision1329.observe(CastChecks.active(shot));
        return decision1329.accept();
    }

    /** Called only after the actual damage event for this specific shot was accepted. */
    public static void acceptedHit(WaterManipulation shot, LivingEntity target) {
        FlashFreeze cast = getAbility(shot.getPlayer(), FlashFreeze.class);
        if (cast == null) return;
        double[] effect = new double[6];
        int ticks = (int) BloodRules.spear_flash(1, cast.stream == shot, cast.armed, cast.cuff != null, 0, cast.duration, effect);
        var gate2759 = BloodGate.FlashFreeze_acceptedHit_gate1.observe(ticks < 0);
        if (gate2759.probe == 2) gate2759 = gate2759.observe(CastChecks.active(shot));
        if (gate2759.accept()) return;
        cast.armed = false;
        cast.stream = null;
        var gate2760 = BloodGate.FlashFreeze_acceptedHit_gate2.observe(CastChecks.maintain(cast, false));
        if (gate2760.probe == 2) gate2760 = gate2760.observe(cast.bPlayer.canIcebend());
        if (gate2760.probe == 3) gate2760 = gate2760.observe(Wilds.hostile(cast, target));
        if (gate2760.accept()) {
            cast.remove();
            return;
        }
        cast.victim = target;
        FrostCuff hold = new FrostCuff(cast, target, cast.getRunningTicks(), ticks, effect);
        if (cast.isRemoved()) { hold.close(); return; }
        cast.cuff = hold;
        if (!hold.progress(cast.getRunningTicks())) { cast.remove(); return; }
        hold.show();
        if (!cast.isRemoved()) target.getWorld().spawnParticle(Particle.SNOWFLAKE,
                target.getLocation().add(0, effect[0], 0), (int) effect[1], effect[2], effect[2], effect[2], effect[3]);
    }

    @Override public void progress() {
        var decision1330 = BloodGate.FlashFreeze_progress_decision1.observe(CastChecks.maintain(this, false));
        if (decision1330.probe == 2) decision1330 = decision1330.observe(bPlayer.canIcebend());
        boolean allowed = decision1330.accept();
        double[] effect = new double[4];
        int phase = (int) BloodRules.spear_flash(3, allowed, armed, cuff != null, allowed ? getRunningTicks() : 0, duration, effect);
        if (phase < 0) { remove(); return; }
        if (phase == 2) {
            var effectGate527 = BloodGate.FlashFreeze_progress_effect1.observe(Wilds.hostile(this, victim));
            if (effectGate527.probe == 2) effectGate527 = effectGate527.observe(cuff.progress(getRunningTicks()));
            if (effectGate527.accept()) remove();
        } else if (!launched(stream)) remove();
        else if (phase == 1) player.getWorld().spawnParticle(Particle.SNOWFLAKE,
                stream.getLocation(), (int) effect[1], effect[2], effect[2], effect[2], effect[3]);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        armed = BloodRules.spear_flash(4, false, armed, cuff != null, 0, duration, new double[4]) == 1;
        try { if (cuff != null) cuff.close(); }
        finally { super.remove(); }
    }

    @Override public FlashFreeze createNewComboInstance(Player player) {
        FlashFreeze cast = new FlashFreeze(player);
        return CastChecks.active(cast) ? cast : null;
    }
    @Override public ArrayList<AbilityInformation> getCombination() { return Wilds.recipe(this); }
    @Override public String getName() { return "FlashFreeze"; }
    @Override public Location getLocation() { return stream != null ? stream.getLocation() : victim == null ? null : victim.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.FlashFreeze.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FlashFreeze.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FlashFreeze.isHarmlessAbility; }
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.FlashFreeze.consumesSustainedStamina; }
}
