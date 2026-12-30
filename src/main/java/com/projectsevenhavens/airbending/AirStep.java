package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.util.BlockSource;

/** The extra step is a landing entitlement, separate from the ability cooldown and selected slot. */
public final class AirStep extends AirAbility {
    private static final String CONFIG = "Abilities.Air.AirStep.";
    private static final Set<Player> SPENT = Collections.newSetFromMap(new WeakHashMap<>());
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute("Power") private double power;
    private Location origin;

    public AirStep(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            var gate221 = BloodGate.AirStep_AirStep_gate1.observe(airborne(player));
            if (gate221.probe == 2) gate221 = gate221.observe(SPENT.contains(player));
            if (gate221.accept()) return;
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_AirStep_Cooldown));
            power = CastChecks.number(CONFIG + "Power", BloodTuning.Limit_AirStep_Power_Initial, BloodTuning.Limit_AirStep_Power_Min, BloodTuning.Limit_AirStep_Power_Max);
            origin = player.getLocation();
            start(false);
            if (!CastChecks.active(this)) return;
            Vector current = player.getVelocity();
            double[] step = {current.getX(), current.getY(), current.getZ()};
            BloodRules.wind_step(power, step);
            Vector motion = new Vector(step[0], step[1], step[2]);
            if (!CastChecks.canMove(this, player, motion) || !GeneralMethods.tryDirectMotion(this, player, motion,
                    (target, adjusted) -> {
                        var decision139 = BloodGate.AirStep_AirStep_decision1.observe(target == player);
                        if (decision139.probe == 2) decision139 = decision139.observe(adjusted.getY() > 0);
                        boolean active = decision139.accept();
                        var decision140 = BloodGate.AirStep_AirStep_decision2.observe(active);
                        if (decision140.probe == 2) decision140 = decision140.observe(SPENT.contains(player));
                        boolean spent = decision140.accept();
                        var decision141 = BloodGate.AirStep_AirStep_decision3.observe(active);
                        if (decision141.probe == 2) decision141 = decision141.observe(spent);
                        if (decision141.probe == 3) decision141 = decision141.observe(airborne(player));
                        boolean free = decision141.accept();
                        var decision142 = BloodGate.AirStep_AirStep_decision4.observe(free);
                        if (decision142.probe == 2) decision142 = decision142.observe(origin.getWorld() == player.getWorld());
                        boolean same = decision142.accept();
                        return BloodRules.draft_step(active, active ? adjusted.getY() : 0, spent, free, same,
                                same ? origin.distanceSquared(player.getLocation()) : 0)
                                && CastChecks.canMove(this, player, adjusted) && CastChecks.pay(this);
                    })) {
                remove();
                return;
            }
            SPENT.add(player);
            bPlayer.addCooldown(this);
            playAirbendingSound(origin);
            puff(0);
        });
    }

    private static boolean airborne(Player player) {
        var gate222 = BloodGate.AirStep_airborne_gate1.observe(player.isOnGround());
        if (gate222.probe == 2) gate222 = gate222.observe(supported(player));
        if (gate222.accept()) return false;
        if (!BloodRules.draft_airborne(false, player.isFlying(), player.isGliding(),
                player.isInsideVehicle(), player.isSwimming(), player.isRiptiding(),
                player.isInWater(), player.isClimbing())) return false;
        return !player.getLocation().getBlock().isLiquid();
    }

    private static boolean supported(Player player) {
        var box = player.getBoundingBox();
        double[] bounds = {box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()};
        int[] cells = new int[6];
        if (!BloodRules.sky_probe(false, 0, 0, 0, bounds, cells)) return false;
        box.resize(bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
        var world = player.getWorld();
        int[] columns = new int[16*4];
        int used, first = 0;
        do {
            used = BloodRules.draft_columns(first, cells, columns);
            for (int i = 0; i < used; i += 4) {
                int x = columns[i], z = columns[i+1];
                for (int y = cells[1]; y <= cells[4]; y++) {
                    var gate223 = BloodGate.AirStep_supported_gate1.observe(BlockSource.loaded(new Location(world, x, y, z)));
                    if (gate223.probe == 2) gate223 = gate223.observe(world.getBlockAt(x, y, z).getCollisionShape().overlaps(box.clone().shift(-x,-y,-z)));
                    if (gate223.accept()) return true;
                }
            }
            first += used/4;
        } while (used == columns.length);
        return false;
    }

    public static void landings() {
        SPENT.removeIf(p -> !p.isOnline() || p.isDead() || p.isOnGround() && supported(p));
    }

    public static void forget(Player player) { SPENT.remove(player); }

    private void puff(long tick) { puff(tick, true); }

    private void puff(long tick, boolean opening) {
        double[] trig = new double[20];
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * i / 5 + tick * .2;
            trig[2*i] = Math.cos(angle);
            trig[2*i+1] = Math.sin(angle);
        }
        double[] path = new double[30];
        int end = BloodRules.draft_puff(tick, trig, path);
        var gate224 = BloodGate.AirStep_puff_gate1.observe(end == 0);
        if (gate224.probe == 2) gate224 = gate224.observe(opening);
        if (gate224.probe == 3) gate224 = gate224.observe(CastChecks.permitted(this, origin));
        if (gate224.accept()) { remove(); return; }
        for (int i = 0; i < end; i += 3)
            playAirbendingParticles(origin.clone().add(path[i], path[i+1], path[i+2]), 1, .03,.02,.03);
    }

    @Override public void progress() { puff(getRunningTicks(), false); }

    @Override public String getName() { return "AirStep"; }
    @Override public Location getLocation() { return origin == null ? null : origin.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.AirStep.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.AirStep.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.AirStep.isHarmlessAbility; }
}
