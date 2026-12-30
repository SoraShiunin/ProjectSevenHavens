package com.projectsevenhavens.spirit.ability.spirit.combo;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.util.ClickType;

import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.spirit.Vanish;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.GeneralMethods;

public class Phase extends SpiritAbility implements ComboAbility {

    private Location origin;
    private FlightLease flight;
    private float flightSpeed;
    private long nextCrossing;
    private final double[] profile = new double[7];
    private boolean applyVanishCD, isPhased, closing;
    private double multiplier, vanishMultiplier;
    private int minHealth, range;
    private long cooldown, duration;

    /** FlightHandler owns permission and flying state. Restore speed only if our request is still in effect. */
    static final class FlightLease implements AutoCloseable {
        private final Player player;
        private final String name;
        private final com.projectsevenhavens.util.FlightHandler handler;
        private final float requested;
        private float before;
        private boolean changed;

        FlightLease(Player player, String name, com.projectsevenhavens.util.FlightHandler handler, float speed) {
            this.player = player;
            this.name = name;
            this.handler = handler;
            requested = Float.isFinite(speed) ? speed : .1f;
            handler.createInstance(player, player, name);
            refresh();
        }

        void refresh() {
            var gate2072 = BloodGate.Phase_refresh_gate1.observe(player.getGameMode() == org.bukkit.GameMode.CREATIVE);
            if (gate2072.probe == 2) gate2072 = gate2072.observe(player.getGameMode() == org.bukkit.GameMode.SPECTATOR);
            if (gate2072.accept()) return;
            player.setAllowFlight(true);
            player.setFlying(true);
            if (player.getFlySpeed() != requested) {
                before = player.getFlySpeed();
                player.setFlySpeed(requested);
                changed = true;
            }
        }

        @Override public void close() {
            var effectGate391 = BloodGate.Phase_close_effect1.observe(changed);
            if (effectGate391.probe == 2) effectGate391 = effectGate391.observe(player.getFlySpeed() == requested);
            if (effectGate391.accept()) player.setFlySpeed(before);
            handler.removeInstance(player, name);
        }
    }

    public Phase(Player player) {
        super(player);
        var decision971 = BloodGate.Phase_Phase_decision1.observe(bPlayer == null);
        if (decision971.probe == 2) decision971 = decision971.observe(bPlayer.canBendIgnoreBinds(this));
        if (decision971.probe == 3) decision971 = decision971.observe(player.isInsideVehicle());
        if (decision971.probe == 4) decision971 = decision971.observe(player.getPassengers().isEmpty());
        if (decision971.probe == 5) decision971 = decision971.observe(hasAbility(player, Phase.class));
        if (decision971.probe == 6) decision971 = decision971.observe(hasAbility(player, Levitation.class));
        if (decision971.probe == 7) decision971 = decision971.observe(hasAbility(player, Vanish.class));
        if (decision971.probe == 8) decision971 = decision971.observe(BloodTuning.Quota_PhaseCasts.admit(getAbilities(Phase.class).size()));
        if (decision971.accept()) return;
        setFields();
        var decision972 = BloodGate.Phase_Phase_decision2.observe(BloodRules.finalsentinel_phase(profile[2], profile[1], range, player.getHealth(), minHealth, profile));
        if (decision972.probe == 2) decision972 = decision972.observe(allowed(origin));
        if (decision972.accept()) return;
        flightSpeed = (float) profile[1];
        start();
        var gate2073 = BloodGate.Phase_Phase_gate1.observe(isStarted());
        if (gate2073.probe == 2) gate2073 = gate2073.observe(isRemoved());
        if (gate2073.accept()) return;
        if (!live()) { remove(); return; }
        flight = new FlightLease(player, getName(), flightHandler, flightSpeed);
        isPhased = true;
        maintain();
        if (!isRemoved()) playEffects();
    }

    public static boolean finish(Player player) {
        Phase phase = getAbility(player, Phase.class);
        var gate2074 = BloodGate.Phase_finish_gate1.observe(phase == null);
        if (gate2074.probe == 2) gate2074 = gate2074.observe(phase.closing);
        if (gate2074.accept()) return false;
        phase.remove();
        return true;
    }

    public static boolean permitsMove(Player player, Location destination) {
        Phase phase = getAbility(player, Phase.class);
        var decision973 = BloodGate.Phase_permitsMove_decision1.observe(phase == null);
        if (decision973.probe == 2) decision973 = decision973.observe(phase.isPhased);
        if (decision973.probe == 3) decision973 = decision973.observe(phase.permitted(destination));
        return decision973.accept();
    }

    private void setFields() {
        this.multiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.CooldownMultiplier");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Phase.Duration");
        this.range = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Combo.Phase.Range");
        this.minHealth = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Combo.Phase.MinHealth");
        this.applyVanishCD = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Phase.Vanish.ApplyCooldown");
        this.vanishMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.Vanish.CooldownMultiplier");

        this.origin = player.getLocation();
        profile[2] = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.WallReach", BloodTuning.Read_Spirits_Neutral_Combo_Phase_WallReach);
        profile[1] = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.FlightSpeed", BloodTuning.Read_Spirits_Neutral_Combo_Phase_FlightSpeed);
        this.isPhased = false;
    }

    @Override
    public void progress() {
        var gate2075 = BloodGate.Phase_progress_gate1.observe(isPhased);
        if (gate2075.probe == 2) gate2075 = gate2075.observe(closing);
        if (gate2075.probe == 3) gate2075 = gate2075.observe(isRemoved());
        if (gate2075.accept()) return;
        if (!live()) { remove(); return; }
        flight.refresh();
        maintain();
        var gate2076 = BloodGate.Phase_progress_gate2.observe(isRemoved());
        if (gate2076.probe == 2) gate2076 = gate2076.observe(closing);
        if (gate2076.accept()) return;
        var input = player.getCurrentInput();
        if (!BloodRules.primal_phase_start(getRunningTicks(), nextCrossing, input.isForward(), input.isBackward(),
                input.isLeft(), input.isRight(), input.isJump())) return;
        crossWall(GeneralMethods.getBendingPosition(player));
    }

    private boolean live() {
        var decision974 = BloodGate.Phase_live_decision1.observe(closing);
        if (decision974.probe == 2) decision974 = decision974.observe(isRemoved());
        if (decision974.probe == 3) decision974 = decision974.observe(player.isOnline());
        if (decision974.probe == 4) decision974 = decision974.observe(player.isDead());
        if (decision974.probe == 5) decision974 = decision974.observe(player.isInsideVehicle());
        if (decision974.probe == 6) decision974 = decision974.observe(player.getPassengers().isEmpty());
        if (decision974.probe == 7) decision974 = decision974.observe(BloodRules.primal_phase_duration(getRunningTicks(), duration, player.getHealth(), minHealth));
        if (decision974.probe == 8) decision974 = decision974.observe(allowed(player.getLocation()));
        if (decision974.probe == 9) decision974 = decision974.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (decision974.probe == 10) decision974 = decision974.observe(isRemoved());
        return decision974.accept();
    }

    private void maintain() {
        concealment.maintain(player);
        phaseEffects.maintain(player, PotionEffectType.FIRE_RESISTANCE, 0);
        if (!isRemoved()) phaseEffects.maintain(player, PotionEffectType.INVISIBILITY, 0);
        if (isRemoved()) phaseEffects.release(player);
    }

    private void crossWall(Location from) {
        var aim = from.getDirection();
        var world = from.getWorld();
        var crossed = new java.util.HashSet<Long>();
        var checked = new java.util.HashSet<org.bukkit.block.Block>();
        // Sample the whole body through the wall. Crossing two vertical blocks in
        // one column counts once, crossing a third distinct column is forbidden.
        double[] path = new double[147];
        int samples = BloodRules.finalsentinel_path(aim.getX(), aim.getY(), aim.getZ(), profile[2], path);
        for (int step = 0; step < samples; step++) {
            var offset = new org.bukkit.util.Vector(path[3*step], path[3*step+1], path[3*step+2]);
            Location next = from.clone().add(offset);
            var gate2077 = BloodGate.Phase_crossWall_gate1.observe(allowed(next));
            if (gate2077.probe == 2) gate2077 = gate2077.observe(isRemoved());
            if (gate2077.accept()) return;
            var bounds = player.getBoundingBox().expand(profile[3]).shift(offset);
            boolean solid = false;
            for (int x = (int)Math.floor(bounds.getMinX()); x < bounds.getMaxX(); x++) {
                for (int z = (int)Math.floor(bounds.getMinZ()); z < bounds.getMaxZ(); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
                    for (int y = (int)Math.floor(bounds.getMinY()); y < bounds.getMaxY(); y++) {
                        var gate2078 = BloodGate.Phase_crossWall_gate2.observe(y < world.getMinHeight());
                        if (gate2078.probe == 2) gate2078 = gate2078.observe(y >= world.getMaxHeight());
                        if (gate2078.accept()) return;
                        var block = world.getBlockAt(x, y, z);
                        var gate2079 = BloodGate.Phase_crossWall_gate3.observe(checked.add(block));
                        if (gate2079.probe == 2) gate2079 = gate2079.observe(world.getWorldBorder().isInside(block.getLocation()));
                        if (gate2079.probe == 3) gate2079 = gate2079.observe(GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()));
                        if (gate2079.accept()) return;
                        var gate2080 = BloodGate.Phase_crossWall_gate4.observe(block.isPassable());
                        if (gate2080.probe == 2) gate2080 = gate2080.observe(block.getBoundingBox().overlaps(bounds));
                        if (gate2080.accept()) {
                            crossed.add(((long)x << 32) ^ (z & 0xffffffffL));
                            if (!BloodTuning.Quota_Phase_crossed.retain(crossed.size())) return;
                            solid = true;
                        }
                    }
                }
            }
            int decision = BloodRules.primal_phase_step(step, solid, crossed.size());
            if (decision < 0) return;
            if (decision == 1) nextCrossing = getRunningTicks() + (long) profile[5];
            if (decision != 2) continue;
            var gate2081 = BloodGate.Phase_crossWall_gate5.observe(SpiritRelocation.canOccupy(this, player, next));
            if (gate2081.probe == 2) gate2081 = gate2081.observe(live());
            if (gate2081.probe == 3) gate2081 = gate2081.observe(from.distanceSquared(player.getLocation()) > profile[4]);
            if (gate2081.accept()) return;
            var effectGate392 = BloodGate.Phase_crossWall_effect1.observe(player.teleport(next));
            if (effectGate392.probe == 2) effectGate392 = effectGate392.observe(isRemoved());
            if (effectGate392.probe == 3) effectGate392 = effectGate392.observe(player.getWorld() == world);
            if (effectGate392.accept())
                world.spawnParticle(Particle.PORTAL, from.clone().add(0, 1, 0), 8, .3, .3, .3, 0);
            return;
        }
    }

    private final com.projectsevenhavens.spirit.utilities.SpiritConcealment concealment = new com.projectsevenhavens.spirit.utilities.SpiritConcealment();
    private final com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects phaseEffects = new com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects();

    private boolean allowed(Location point) {
        var policy = BloodGate.Phase_allowed;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> permitted(point);
                case 2 -> origin.distanceSquared(point) <= profile[0];
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean permitted(Location point) {
        var policy = BloodGate.Phase_permitted;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> point != null;
                case 2 -> origin.getWorld() == point.getWorld();
                case 3 -> point.getWorld().getWorldBorder().isInside(point);
                case 4 -> point.getY() >= point.getWorld().getMinHeight();
                case 5 -> point.getY()+player.getHeight() < point.getWorld().getMaxHeight();
                case 6 -> point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
                case 7 -> com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override
    public void remove() {
        var gate2082 = BloodGate.Phase_remove_gate1.observe(closing);
        if (gate2082.probe == 2) gate2082 = gate2082.observe(isRemoved());
        if (gate2082.accept()) return;
        closing = true;
        try {
            if (!isPhased) return;
            isPhased = false;
            flight.close();
            concealment.release(player);
            phaseEffects.release(player);
            long[] linked = new long[1];
            cooldown = BloodRules.finalsentinel_vanish(getRunningTicks(), multiplier, applyVanishCD, vanishMultiplier, linked);
            if (linked[0] >= 0) bPlayer.addCooldown("Vanish", linked[0]);
            bPlayer.addCooldown(this);
            var gate2083 = BloodGate.Phase_remove_gate2.observe(player.isOnline());
            if (gate2083.probe == 2) gate2083 = gate2083.observe(player.isDead());
            if (gate2083.probe == 3) gate2083 = gate2083.observe(origin.getWorld() == player.getWorld());
            if (gate2083.accept()) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, (int) profile[6], 0));
                playEffects();
            }
        } finally {
            super.remove();
        }
    }

    private void playEffects() {
        Methods.spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 0, 0, 0, (int) 1.5F, 100);
        Methods.playSpiritParticles(player, player.getLocation().add(0, 1, 0), 1, 1, 1, 0, 20);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, .5F, .5F);
    }

    @Override
    public Object createNewComboInstance(Player player) {
        return new Phase(player);
    }

    @Override
    public ArrayList<AbilityInformation> getCombination() {
        return com.projectsevenhavens.ability.util.ComboUtil.spiritSequence(
                com.projectsevenhavens.util.BloodRules.ASTRAL_OP_PHASE);
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return player == null ? null : player.getLocation();
    }

    @Override
    public String getName() {
        return "Phase";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Phase.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Phase.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Phase.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Phase.isSneakAbility;
    }
}
