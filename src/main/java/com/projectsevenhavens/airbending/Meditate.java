package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.DisplayMotion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffectType;
import org.joml.Quaternionf;

import com.projectsevenhavens.ability.AirAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.chiblocking.StanceEffects;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.wilds.Wilds;

/** A stationary, unpaid focus followed by a single absorption grant and maintained movement buffs. */
public final class Meditate extends AirAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final BlockDisplay[] wisps = new BlockDisplay[4];
    private final StanceEffects movement = new StanceEffects(11);
    private StanceEffects absorption;
    private Location origin;
    private double health;
    private boolean hurt;
    private long boosted = -1;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.CHARGE_DURATION) private int charge;
    @Attribute(Attribute.DURATION) private int duration;
    @Attribute("SpeedLevel") private int speed;
    @Attribute("JumpLevel") private int jump;
    @Attribute("AbsorptionLevel") private int shielding;

    public Meditate(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            var gate274 = BloodGate.Meditate_Meditate_gate1.observe(player.isOnGround());
            if (gate274.probe == 2) gate274 = gate274.observe(player.isInsideVehicle());
            if (gate274.accept()) return;
            origin = player.getLocation();
            health = player.getHealth();
            charge = Wilds.ticks(this, "charge", BloodTuning.Wilds_Meditate_Charge);
            duration = Wilds.ticks(this, "duration", BloodTuning.Wilds_Meditate_Duration);
            speed = Wilds.ticks(this, "speed-level", BloodTuning.Wilds_Meditate_SpeedLevel);
            jump = Wilds.ticks(this, "jump-level", BloodTuning.Wilds_Meditate_JumpLevel);
            shielding = Wilds.ticks(this, "absorption-level", BloodTuning.Wilds_Meditate_AbsorptionLevel);
            cooldown = Wilds.cooldown(this, BloodTuning.Wilds_Meditate_Cooldown);
            start(false);
            if (!CastChecks.active(this)) return;
            int[] settings = new int[1];
            charge = BloodRules.pressure_focus_limits(charge, duration, settings);
            duration = settings[0];
        });
    }

    public static boolean charging(Player player) {
        Meditate cast = getAbility(player, Meditate.class);
        var decision169 = BloodGate.Meditate_charging_decision1.observe(cast != null);
        if (decision169.probe == 2) decision169 = decision169.observe(cast.isRemoved());
        if (decision169.probe == 3) decision169 = decision169.observe(cast.boosted < 0);
        return decision169.accept();
    }

    @SuppressWarnings("deprecation")
    void hit(EntityDamageEvent event) {
        if (boosted >= 0) return;
        // Final damage alone excludes a hit absorbed completely by golden hearts.
        double loss = event.getFinalDamage();
        var modifier = EntityDamageEvent.DamageModifier.ABSORPTION;
        if (BloodRules.wind_interrupted(loss, event.isApplicable(modifier) ? event.getDamage(modifier) : 0)) hurt = true;
    }

    private final double[] frame = new double[8];

    private int focusStage() {
        if (player.getWorld() != origin.getWorld()) return -1;
        return BloodRules.pressure_focus_stage(hurt, player.isOnGround(), player.isInsideVehicle(), player.isSneaking(),
                origin.distanceSquared(player.getLocation()), player.getHealth(), health, getRunningTicks(), charge,
                DisplayMotion.TICKS, frame);
    }

    @Override public void progress() {
        var decision170 = BloodGate.Meditate_progress_decision1.observe(player.getWorld() == origin.getWorld());
        if (decision170.probe == 2) decision170 = decision170.observe(CastChecks.maintain(this, boosted < 0));
        boolean live = decision170.accept();
        int[] plan = new int[36];
        int op = BloodRules.finaltalent_meditate(live, getCurrentTick(), boosted, duration, plan);
        int phase = plan[0], stage = 0;
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> (stage = focusStage()) >= 0;
                case 2 -> { health = player.getHealth(); yield stage >= 2; }
                case 3 -> stage == 1;
                case 4 -> { focus(frame[0]); yield true; }
                case 6 -> { clearWisps(); yield true; }
                case 7 -> focusStage() >= 0;
                case 8 -> CastChecks.pay(this);
                case 9 -> {
                    boosted = getCurrentTick();
                    origin.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1, 0), 18, .5, .5, .5, 0);
                    absorption = new StanceEffects(duration);
                    absorption.maintain(player, PotionEffectType.ABSORPTION, amplifier(shielding));
                    yield true;
                }
                case 10 -> (phase = BloodRules.pressure_meditate_tick(true, getCurrentTick(), boosted, duration)) >= 0;
                case 11 -> phase == 3 && !isRemoved();
                case 12 -> { ring(player.getLocation(), .65); yield true; }
                case 13 -> phase >= 2 && !isRemoved();
                case 14 -> { movement.maintain(player, PotionEffectType.SPEED, amplifier(speed)); yield true; }
                case 15 -> !isRemoved();
                case 16 -> { movement.maintain(player, PotionEffectType.JUMP_BOOST, amplifier(jump)); yield true; }
                default -> throw new IllegalStateException("Unknown meditation phase");
            };
            op = plan[op * 2 + (result ? 1 : 0)];
        }
        if (op < 0) remove();
    }

    private static int amplifier(int level) { return BloodRules.pressure_level(level); }

    private void ring(Location center, double radius) {
        double[] angles = new double[12];
        int count = BloodRules.pressure_ring(getRunningTicks(), angles);
        for (int i = 0; i < count; i++) {
            double angle = angles[i];
            Location at = center.clone().add(Math.cos(angle) * radius, .2, Math.sin(angle) * radius);
            center.getWorld().spawnParticle(Particle.CLOUD, at, 1, .02, .02, .02, 0);
        }
    }

    private static final class Focus {
        static final int[] ROUTE = new int[22];
        static final double[] GEOMETRY = new double[6];
        static final int START = BloodRules.windwalk_focus(ROUTE, GEOMETRY);
        static final Material[] MATERIALS = { Material.LIGHT_BLUE_STAINED_GLASS, Material.PEARLESCENT_FROGLIGHT };
    }

    private void focus(double fraction) {
        float length = (float) frame[7];
        ring(origin, frame[1]);
        double[] shape = Focus.GEOMETRY;
        float width = (float) shape[3], height = (float) shape[4];
        for (int i = 0; i < wisps.length && !isRemoved(); i++) {
            double angle = frame[3 + i];
            Location at = origin.clone().add(Math.cos(angle) * shape[0], frame[2], Math.sin(angle) * shape[0]);
            BlockDisplay item = null;
            Quaternionf rotation = null;
            boolean draw = false;
            int op = Focus.START;
            while (op > 0) {
                boolean result = switch (op) {
                    case 1 -> GustContact.visible(this, origin.clone().add(0, shape[1], 0), at);
                    case 2 -> { clearWisp(i); yield true; }
                    case 3 -> {
                        origin.getWorld().spawnParticle(Particle.END_ROD, at, 1, .02, .02, .02, 0);
                        item = wisps[i];
                        rotation = new Quaternionf().rotateY((float) -angle).rotateX((float) shape[2]);
                        draw = displayMotion.pose(i, item, at, width, height, length, rotation);
                        yield item == null;
                    }
                    case 4 -> {
                        Material material = Focus.MATERIALS[Focus.ROUTE[18 + i]];
                        item = MovingBlock.spawn(this, at, material.createBlockData(), (float) shape[5]);
                        yield item != null;
                    }
                    case 5 -> {
                        wisps[i] = item;
                        item.setBrightness(new Display.Brightness(14, 15));
                        yield true;
                    }
                    case 6 -> MovingBlock.move(this, item, at, draw);
                    case 7 -> draw;
                    case 8 -> { MovingBlock.pose(item, width, height, length, rotation); yield true; }
                    default -> throw new IllegalStateException("Unknown meditation wisp step");
                };
                op = Focus.ROUTE[op * 2 + (result ? 1 : 0)];
            }
        }
    }

    private void clearWisp(int index) {
        BlockDisplay part = wisps[index];
        wisps[index] = null;
        if (part != null) part.remove();
    }

    private void clearWisps() {
        for (int i = 0; i < wisps.length; i++) clearWisp(i);
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        clearWisps();
        movement.clear(player);
        if (absorption != null) absorption.clear(player);
        if (boosted >= 0) bPlayer.addCooldown(this);
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Meditate_consumesSustainedStamina.observe(boosted >= 0).accept(); }
    @Override public String getName() { return "Meditate"; }
    @Override public long getCooldown() { return isStarted() ? cooldown : Wilds.cooldown(this, BloodTuning.Wilds_Meditate_Cooldown); }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.Meditate.isCollidable; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Meditate.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Meditate.isHarmlessAbility; }
}
