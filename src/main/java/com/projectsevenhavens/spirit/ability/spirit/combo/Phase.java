package com.projectsevenhavens.spirit.ability.spirit.combo;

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
    private double wallReach;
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
            if (player.getGameMode() == org.bukkit.GameMode.CREATIVE || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
            player.setAllowFlight(true);
            player.setFlying(true);
            if (player.getFlySpeed() != requested) {
                before = player.getFlySpeed();
                player.setFlySpeed(requested);
                changed = true;
            }
        }

        @Override public void close() {
            if (changed && player.getFlySpeed() == requested) player.setFlySpeed(before);
            handler.removeInstance(player, name);
        }
    }

    public Phase(Player player) {
        super(player);
        if (bPlayer == null || !bPlayer.canBendIgnoreBinds(this) || player.isInsideVehicle()
                || !player.getPassengers().isEmpty() || hasAbility(player, Phase.class)
                || hasAbility(player, Levitation.class) || hasAbility(player, Vanish.class)
                || getAbilities(Phase.class).size() >= 256) return;
        setFields();
        if (player.getHealth() < minHealth || !allowed(origin)) return;
        start();
        if (!isStarted() || isRemoved()) return;
        if (!live()) { remove(); return; }
        flight = new FlightLease(player, getName(), flightHandler, flightSpeed);
        isPhased = true;
        maintain();
        if (!isRemoved()) playEffects();
    }

    public static boolean finish(Player player) {
        Phase phase = getAbility(player, Phase.class);
        if (phase == null || phase.closing) return false;
        phase.remove();
        return true;
    }

    public static boolean permitsMove(Player player, Location destination) {
        Phase phase = getAbility(player, Phase.class);
        return phase == null || !phase.isPhased || phase.permitted(destination);
    }

    private void setFields() {
        this.multiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.CooldownMultiplier");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Combo.Phase.Duration");
        this.range = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Combo.Phase.Range");
        this.minHealth = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Combo.Phase.MinHealth");
        this.applyVanishCD = SpiritModule.getConfig().getBoolean("Abilities.Spirits.Neutral.Combo.Phase.Vanish.ApplyCooldown");
        this.vanishMultiplier = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.Vanish.CooldownMultiplier");

        this.origin = player.getLocation();
        wallReach = Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.WallReach", 4), 0, 6);
        flightSpeed = (float) Math.clamp(SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Combo.Phase.FlightSpeed", .1), 0, 1);
        this.isPhased = false;
    }

    @Override
    public void progress() {
        if (!isPhased || closing || isRemoved()) return;
        if (!live()) { remove(); return; }
        flight.refresh();
        maintain();
        if (isRemoved() || closing) return;
        var input = player.getCurrentInput();
        if (getRunningTicks() < nextCrossing || !(input.isForward() != input.isBackward()
                || input.isLeft() != input.isRight() || input.isJump())) return;
        crossWall(GeneralMethods.getBendingPosition(player));
    }

    private boolean live() {
        return !closing && !isRemoved() && player.isOnline() && !player.isDead() && !player.isInsideVehicle()
                && player.getPassengers().isEmpty() && player.getHealth() >= minHealth
                && getRunningTicks() * 50L <= Math.min(duration, 15000L)
                && allowed(player.getLocation()) && bPlayer.canBendIgnoreBindsCooldowns(this) && !isRemoved();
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
        for (int step = 0; step * .125 <= wallReach; step++) {
            double distance = step * .125;
            var offset = aim.clone().multiply(distance);
            Location next = from.clone().add(offset);
            if (!allowed(next) || isRemoved()) return;
            var bounds = player.getBoundingBox().expand(-.01).shift(offset);
            boolean solid = false;
            for (int x = (int)Math.floor(bounds.getMinX()); x < bounds.getMaxX(); x++) {
                for (int z = (int)Math.floor(bounds.getMinZ()); z < bounds.getMaxZ(); z++) {
                    if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
                    for (int y = (int)Math.floor(bounds.getMinY()); y < bounds.getMaxY(); y++) {
                        if (y < world.getMinHeight() || y >= world.getMaxHeight()) return;
                        var block = world.getBlockAt(x, y, z);
                        if (checked.add(block) && (!world.getWorldBorder().isInside(block.getLocation())
                                || GeneralMethods.isRegionProtectedFromBuild(this, block.getLocation()))) return;
                        if (!block.isPassable() && block.getBoundingBox().overlaps(bounds)) {
                            crossed.add(((long)x << 32) ^ (z & 0xffffffffL));
                            if (crossed.size() > 2) return;
                            solid = true;
                        }
                    }
                }
            }
            if (step == 6) {
                if (!solid) return;
                nextCrossing = getRunningTicks() + 3;
            }
            if (step < 8 || step % 2 != 0 || solid || crossed.isEmpty()) continue;
            if (!SpiritRelocation.canOccupy(this, player, next) || !live() || from.distanceSquared(player.getLocation()) > .000001) return;
            if (player.teleport(next) && !isRemoved() && player.getWorld() == world)
                world.spawnParticle(Particle.PORTAL, from.clone().add(0, 1, 0), 8, .3, .3, .3, 0);
            return;
        }
    }

    private final com.projectsevenhavens.spirit.utilities.SpiritConcealment concealment = new com.projectsevenhavens.spirit.utilities.SpiritConcealment();
    private final com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects phaseEffects = new com.projectsevenhavens.spirit.utilities.TemporarySpiritEffects();

    private boolean allowed(Location point) {
        return permitted(point) && origin.distanceSquared(point) <= Math.pow(Math.clamp(range, 0, 24), 2);
    }

    private boolean permitted(Location point) {
        return point != null && origin.getWorld() == point.getWorld()
                && point.getWorld().getWorldBorder().isInside(point) && point.getY() >= point.getWorld().getMinHeight() && point.getY()+player.getHeight() < point.getWorld().getMaxHeight()
                && point.getWorld().isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)
                && !com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point);
    }
    @Override
    public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        try {
            if (!isPhased) return;
            isPhased = false;
            flight.close();
            concealment.release(player);
            phaseEffects.release(player);
            long elapsed = getRunningTicks() * 50L;
            cooldown = Math.clamp((long) Math.ceil(elapsed * multiplier), 0L, 600_000_000L);
            if (applyVanishCD) bPlayer.addCooldown("Vanish", Math.max(0L, (long)(elapsed * vanishMultiplier)));
            bPlayer.addCooldown(this);
            if (player.isOnline() && !player.isDead() && origin.getWorld() == player.getWorld()) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20, 0));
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
        ArrayList<AbilityInformation> combo = new ArrayList<AbilityInformation>();
        combo.add(new AbilityInformation("Vanish", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Vanish", ClickType.LEFT_CLICK));
        combo.add(new AbilityInformation("Possess", ClickType.LEFT_CLICK));
        return combo;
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
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }
}
