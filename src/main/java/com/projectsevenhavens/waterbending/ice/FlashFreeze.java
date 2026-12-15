package com.projectsevenhavens.waterbending.ice;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.IceAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.wilds.Wilds;
import java.util.ArrayList;
import java.util.Comparator;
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
        if (bPlayer == null || !Wilds.flag(this, "augment-parent", true)
                || !bPlayer.canIcebend() || !bPlayer.canBendIgnoreBinds(this)
                || hasAbility(player, FlashFreeze.class) || getAbilities(FlashFreeze.class).size() >= 128) return;
        stream = getAbilities(player, WaterManipulation.class).stream().filter(this::launched)
                .max(Comparator.comparingInt(WaterManipulation::getId)).orElse(null);
        if (stream == null) return;
        duration = Math.clamp(Wilds.ticks(this, "freeze-duration", 13), 1, 200);
        cooldown = Wilds.cooldown(this, 4000);
        start(false);
        if (!CastChecks.active(this)) return;
        if (!bPlayer.canBendIgnoreBinds(this) || !bPlayer.canIcebend() || !launched(stream)
                || !Stamina.spend(this, false)) {
            remove();
            return;
        }
        armed = true;
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
    }

    private boolean launched(WaterManipulation shot) {
        return shot != null && shot.getPlayer() == player && shot.getBendingPlayer() == bPlayer
                && shot.isProgressing() && !shot.isDisplacing() && !shot.isFalling()
                && CastChecks.permitted(this, shot.getLocation()) && CastChecks.active(shot);
    }

    /** Called only after the actual damage event for this specific shot was accepted. */
    public static void acceptedHit(WaterManipulation shot, LivingEntity target) {
        FlashFreeze cast = getAbility(shot.getPlayer(), FlashFreeze.class);
        if (cast == null || !cast.armed || cast.stream != shot || !CastChecks.active(shot)) return;
        cast.armed = false;
        cast.stream = null;
        if (!CastChecks.maintain(cast, false) || !cast.bPlayer.canIcebend() || !Wilds.hostile(cast, target)) {
            cast.remove();
            return;
        }
        cast.victim = target;
        FrostCuff hold = new FrostCuff(cast, target, cast.getRunningTicks() + cast.duration);
        if (cast.isRemoved()) { hold.close(); return; }
        cast.cuff = hold;
        if (!hold.progress(cast.getRunningTicks())) { cast.remove(); return; }
        hold.show();
        if (!cast.isRemoved()) target.getWorld().spawnParticle(Particle.SNOWFLAKE,
                target.getLocation().add(0, .8, 0), 12, .3, .3, .3, .02);
    }

    @Override public void progress() {
        if (!CastChecks.maintain(this, false) || !bPlayer.canIcebend()) { remove(); return; }
        if (armed) {
            if (getRunningTicks() >= 100 || !launched(stream)) remove();
            else if (getRunningTicks() % 2 == 0) player.getWorld().spawnParticle(Particle.SNOWFLAKE,
                    stream.getLocation(), 2, .22, .22, .22, .01);
        } else if (cuff == null || !Wilds.hostile(this, victim) || !cuff.progress(getRunningTicks())) remove();
    }

    @Override public void remove() {
        if (isRemoved()) return;
        armed = false;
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
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean consumesSustainedStamina() { return false; }
}
