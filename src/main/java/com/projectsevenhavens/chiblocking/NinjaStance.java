package com.projectsevenhavens.chiblocking;

import org.bukkit.Color;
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
    private static final Particle.DustOptions CHARGING = new Particle.DustOptions(Color.BLACK, 1);
    private static final Particle.DustOptions READY = new Particle.DustOptions(Color.fromRGB(0x00ee00), 1);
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
        speed = Math.min(15, Wilds.ticks(this, "speed", 5));
        jump = Math.min(15, Wilds.ticks(this, "jump", 2));
        outgoing = Math.clamp(Wilds.number(this, "outgoing", .5), 0, 4);
        if (bPlayer == null) return;
        StanceAbility stance = bPlayer.getStance();
        if (stance instanceof NinjaStance active) {
            active.remove();
            return;
        }
        CastChecks.open(this, () -> {
            start(false);
            if (!CastChecks.active(this)) return;
            if (player.getWorld() != world || !bPlayer.enterStance(stance, this)) {
                remove();
                return;
            }
            selected = true;
            if (stance instanceof CoreAbility previous) previous.remove();
            if (!live()) {
                remove();
                return;
            }
            world.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_HURT, .2f, 2);
        });
    }

    private boolean live() {
        return !ending && selected && bPlayer.getStance() == this && player.getWorld() == world
                && CastChecks.maintain(this, false);
    }

    double unarmedMultiplier() { return live() ? outgoing : 1; }

    private boolean charged() {
        long required = Math.round(AvatarState.referenceValue(bPlayer, "ChargeTime", Wilds.ticks(this, "charge", 24)));
        return began >= 0 && getCurrentTick() - began >= required;
    }

    void sneak(boolean down) {
        if (!live()) return;
        if (down) {
            if (began < 0 && cloak == null && !bPlayer.isOnCooldown(STEALTH)) began = getCurrentTick();
        } else if (began >= 0) {
            if (charged() && !bPlayer.isOnCooldown(STEALTH)) {
                expires = getCurrentTick() + Math.clamp(Math.round(AvatarState.referenceValue(bPlayer,
                        "Power", Wilds.ticks(this, "stealth", 120))), 1L, 1200L);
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
        if (ending || isRemoved()) return;
        if (began >= 0) {
            if (!player.isSneaking()) interrupt();
            else {
                Location cue = GeneralMethods.pointAhead(player, 1);
                if (CastChecks.permitted(this, cue))
                    world.spawnParticle(Particle.DUST, cue, 1, 0, 0, 0, 0, charged() ? READY : CHARGING);
            }
        }
        if (cloak == null) return;
        if (getCurrentTick() >= expires) {
            interrupt();
            bPlayer.addCooldown(STEALTH, Math.round(AvatarState.referenceValue(bPlayer, "Cooldown",
                    Wilds.ticks(this, "stealth-cooldown", 380) * 50L)));
        } else cloak.maintain(player, PotionEffectType.INVISIBILITY, 2);
    }

    @Override public void remove() {
        if (ending || isRemoved()) return;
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
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return true; }
}
