package com.projectsevenhavens.chiblocking;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.wilds.Wilds;

public final class NinjaStance extends ChiAbility implements StanceAbility {
    private static final String STEALTH = "NinjaStance.Stealth";
    private final StanceEffects movement = new StanceEffects();
    private final World world;
    private final int speed, jump;
    private final double outgoing;
    private StanceEffects cloak;
    private long began = -1;
    private long expires;
    private boolean selected, ending;

    public NinjaStance(Player player) {
        super(player);
        world = player.getWorld();
        int[] boosts = new int[2];
        outgoing = BloodRules.martial_ninja_profile(Wilds.ticks(this, "speed", BloodTuning.Wilds_NinjaStance_Speed), Wilds.ticks(this, "jump", BloodTuning.Wilds_NinjaStance_Jump),
                Wilds.number(this, "outgoing", BloodTuning.Wilds_NinjaStance_Outgoing), boosts);
        speed = boosts[0];
        jump = boosts[1];
        if (bPlayer == null) return;
        StanceAbility stance = bPlayer.getStance();
        if (stance instanceof NinjaStance active) {
            active.remove();
            return;
        }
        CastChecks.open(this, () -> {
            start(false);
            boolean startedHere = CastChecks.active(this);
            long actions = BloodRules.stance_entry(startedHere, startedHere && player.getWorld() == world, stance instanceof CoreAbility);
            while (actions != 0) {
                switch ((int) (actions & 15)) {
                    case BloodRules.STANCE_OP_ABORT -> { remove(); return; }
                    case BloodRules.STANCE_OP_ENTER -> {
                        if (!bPlayer.enterStance(stance, this)) { remove(); return; }
                        selected = true;
                    }
                    case BloodRules.STANCE_OP_RELEASE -> ((CoreAbility) stance).remove();
                    case BloodRules.STANCE_OP_CHECK -> { if (!live()) { remove(); return; } }
                    case BloodRules.STANCE_OP_SOUND -> world.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, .2f, 2);
                }
                actions >>>= 4;
            }
        });
    }

    private boolean live() {
        var policy = BloodGate.NinjaStance_live;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> ending;
                case 2 -> selected;
                case 3 -> bPlayer.getStance() == this;
                case 4 -> player.getWorld() == world;
                case 5 -> CastChecks.maintain(this, false);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    double unarmedMultiplier() { return BloodRules.stance_combat(true, live(), false, true, outgoing, 0); }

    private long chargeTime() {
        return Math.round(AvatarState.referenceValue(bPlayer, "ChargeTime", Wilds.ticks(this, "charge", BloodTuning.Wilds_NinjaStance_Charge)));
    }

    private boolean charged() {
        return BloodRules.martial_sneak(false, getCurrentTick(), began, cloak != null, chargeTime()) == 3;
    }

    void sneak(boolean down) {
        if (!live()) return;
        long required = !down && began >= 0 ? chargeTime() : 0;
        int action = BloodRules.martial_sneak(down, getCurrentTick(), began, cloak != null, required);
        if (action == 1) {
            if (!bPlayer.isOnCooldown(STEALTH)) began = getCurrentTick();
        } else if (action != 0) {
            var gate484 = BloodGate.NinjaStance_sneak_gate1.observe(action == 3);
            if (gate484.probe == 2) gate484 = gate484.observe(bPlayer.isOnCooldown(STEALTH));
            if (gate484.accept()) {
                expires = BloodRules.stance_cloak(getCurrentTick(), Math.round(AvatarState.referenceValue(bPlayer,
                        "Power", Wilds.ticks(this, "stealth", BloodTuning.Wilds_NinjaStance_Stealth))));
                cloak = new StanceEffects();
                cloak.maintain(player, PotionEffectType.INVISIBILITY, 2);
            }
            began = -1;
        }
    }

    /** Damage or a successful unarmed strike interrupts charging and stealth without natural recovery. */
    void interrupt() {
        began = -1;
        StanceEffects old = cloak;
        cloak = null;
        if (old != null) old.clear(player);
    }

    @Override public void progress() {
        if (!live()) {
            remove();
            return;
        }
        movement.maintain(player, PotionEffectType.SPEED, speed);
        movement.maintain(player, PotionEffectType.JUMP_BOOST, jump);
        var gate485 = BloodGate.NinjaStance_progress_gate1.observe(ending);
        if (gate485.probe == 2) gate485 = gate485.observe(isRemoved());
        if (gate485.accept()) return;
        long actions = BloodRules.stance_stealth(getCurrentTick(), began, began >= 0 && player.isSneaking(),
                cloak != null, expires);
        while (actions != 0) {
            int operation = (int) (actions & 15);
            actions >>>= 4;
            switch (operation) {
                case BloodRules.STANCE_OP_INTERRUPT -> interrupt();
                case BloodRules.STANCE_OP_CUE -> {
                    Location cue = GeneralMethods.pointAhead(player, 1);
                    if (CastChecks.permitted(this, cue))
                        world.spawnParticle(charged() ? Particle.HAPPY_VILLAGER : Particle.SMOKE, cue, 1, 0, 0, 0, 0);
                }
                case BloodRules.STANCE_OP_REFRESH -> {
                    if (cloak == null) return;
                    actions = BloodRules.stance_stealth(getCurrentTick(), -1, false, true, expires);
                }
                case BloodRules.STANCE_OP_RECOVERY -> bPlayer.addCooldown(STEALTH, Math.round(AvatarState.referenceValue(bPlayer,
                        "Cooldown", Wilds.ticks(this, "stealth-cooldown", BloodTuning.Wilds_NinjaStance_StealthCooldown) * 50L)));
                case BloodRules.STANCE_OP_RENEW -> cloak.maintain(player, PotionEffectType.INVISIBILITY, 2);
            }
        }
    }

    @Override public void remove() {
        var gate486 = BloodGate.NinjaStance_remove_gate1.observe(ending);
        if (gate486.probe == 2) gate486 = gate486.observe(isRemoved());
        if (gate486.accept()) return;
        ending = true;
        try {
            interrupt();
            if (player != null) movement.clear(player);
        } finally {
            super.remove();
            if (selected) {
                bPlayer.endStance(this);
                bPlayer.addCooldown(this);
            }
        }
    }

    @Override public String getName() { return "NinjaStance"; }
    @Override public String getStanceName() { return getName(); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return MartialInputs.recovery(this, 0); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.NinjaStance.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.NinjaStance.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.NinjaStance.isHarmlessAbility; }
}
