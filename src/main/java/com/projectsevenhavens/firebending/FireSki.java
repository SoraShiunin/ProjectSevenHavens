package com.projectsevenhavens.firebending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;


import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.attribute.markers.DayNightFactor;
import com.projectsevenhavens.firebending.util.FireDamageTimer;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.TerrainReactions;

/** Hidden FireJet child adapted from the owner-maintained Avatar Wilds FireSki. */
public final class FireSki extends FireAbility {
    private static final String CONFIG = "Abilities.Fire.FireSki.";
    @Attribute(Attribute.COOLDOWN) @DayNightFactor(invert = true)
    private long cooldown;
    @Attribute(Attribute.DURATION) @DayNightFactor
    private long duration;
    @Attribute(Attribute.SPEED) @DayNightFactor
    private double speed;
    @Attribute(Attribute.FIRE_TICK)
    private int fireTicks;
    private World flightWorld;
    private double hoverHeight;
    private final double[] hoverVector = new double[3];
    private boolean flying;
    private boolean ignite;

    public FireSki(Player player) {
        super(player);
        var gate1263 = BloodGate.FireSki_FireSki_gate1.observe(bPlayer == null);
        if (gate1263.probe == 2) gate1263 = gate1263.observe(player.hasPermission("bending.ability.FireSki"));
        if (gate1263.probe == 3) gate1263 = gate1263.observe(player.isOnGround());
        if (gate1263.probe == 4) gate1263 = gate1263.observe(player.isSneaking());
        if (gate1263.probe == 5) gate1263 = gate1263.observe(hasAbility(player, FireSki.class));
        if (gate1263.probe == 6) gate1263 = gate1263.observe(bPlayer.isOnCooldown(this));
        if (gate1263.accept()) return;
        var jetAbility = getAbility(FireJet.class);
        var gate1264 = BloodGate.FireSki_FireSki_gate2.observe(jetAbility == null);
        if (gate1264.probe == 2) gate1264 = gate1264.observe(bPlayer.canBend(jetAbility));
        if (gate1264.accept()) return;
        FireJet activeJet = getAbility(player, FireJet.class);
        if (!BloodRules.torch_entry(activeJet != null, activeJet != null && activeJet.canYieldToSki(),
                activeJet == null ? getAbilities(FireJet.class).size() : 0,
                activeJet == null ? getAbilities(FireSki.class).size() : 0)) return;

        cooldown = getConfig().getLong(CONFIG + "Cooldown");
        duration = getConfig().getLong(CONFIG + "Duration");
        speed = getConfig().getDouble(CONFIG + "Speed");
        fireTicks = getConfig().getInt(CONFIG + "FireTicks");
        ignite = getConfig().getBoolean(CONFIG + "IgniteEntities");
        double clearance = BloodRules.torch_clearance(getConfig().getDouble(CONFIG + "RequiredHeight"));
        recalculateAttributes();

        Location feet = GeneralMethods.getBendingPosition(player);
        flightWorld = feet.getWorld();
        hoverHeight = feet.getY();
        var gate1265 = BloodGate.FireSki_FireSki_gate3.observe(getFloorHit(feet, clearance));
        if (gate1265.probe == 2) gate1265 = gate1265.observe(FireJet.canTravel(this, player, velocity(feet)));
        if (gate1265.accept()) return;

        start(false);
        var gate1266 = BloodGate.FireSki_FireSki_gate4.observe(isStarted());
        if (gate1266.probe == 2) gate1266 = gate1266.observe(isRemoved());
        if (gate1266.accept()) return;
        // The regular activation cost deliberately skips hidden children.
        if (!GeneralMethods.tryDirectMotion(this, player, velocity(feet), (affected, applied) ->
				affected == player && acceptMotion(feet, true)
				&& player.hasPermission("bending.ability.FireSki") && bPlayer.canBend(jetAbility)
				&& !bPlayer.isOnCooldown(this) && activeJet == getAbility(player, FireJet.class)
				&& (activeJet == null || activeJet.canYieldToSki()) && !getFloorHit(player.getLocation(), clearance)
				&& FireJet.canTravel(this, player, applied) && Stamina.spendCombo(player, getName()))) {
            remove();
            return;
        }

        AirSpout spout = getAbility(player, AirSpout.class);
        if (spout != null) spout.remove();
        if (activeJet != null) activeJet.remove();
        var gate1267 = BloodGate.FireSki_FireSki_gate5.observe(isRemoved());
        if (gate1267.probe == 2) gate1267 = gate1267.observe(player.isOnline());
        if (gate1267.probe == 3) gate1267 = gate1267.observe(player.isDead());
        if (gate1267.probe == 4) gate1267 = gate1267.observe(player.getWorld() != flightWorld);
        if (gate1267.accept()) {
            remove();
            return;
        }
        flightHandler.createInstance(player, getName());
        flying = true;
        player.setAllowFlight(true);
        player.setFlying(false);
        player.setFallDistance(0);
        bPlayer.addCooldown(this);
    }

    public boolean isFlying() {
        var policy = BloodGate.FireSki_isFlying;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> flying;
                case 2 -> isRemoved();
                case 3 -> player.getWorld() == flightWorld;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean applyMotion(Vector motion) {
        final Location start = player.getLocation();
        return GeneralMethods.tryDirectMotion(this, player, motion, (affected, applied) ->
                affected == player && acceptMotion(start, false)
                        && player.hasPermission("bending.ability.FireSki") && validJet()
                        && FireJet.canTravel(this, player, applied));
    }

    private boolean acceptMotion(Location start, boolean entering) {
        var decision687 = BloodGate.FireSki_acceptMotion_decision1.observe(entering);
        if (decision687.probe == 2) decision687 = decision687.observe(flying);
        if (decision687.probe == 3) decision687 = decision687.observe(isRemoved());
        if (decision687.probe == 4) decision687 = decision687.observe(player.getWorld() == flightWorld);
        if (decision687.probe == 5) decision687 = decision687.observe(player.isOnline());
        if (decision687.probe == 6) decision687 = decision687.observe(player.isDead());
        if (decision687.probe == 7) decision687 = decision687.observe(player.isOnGround());
        boolean valid = decision687.accept();
        var decision688 = BloodGate.FireSki_acceptMotion_decision2.observe(entering);
        if (decision688.probe == 2) decision688 = decision688.observe(valid);
        if (decision688.probe == 3) decision688 = decision688.observe(player.isSneaking());
        boolean sneaking = decision688.accept();
        return BloodRules.torch_motion(entering, flying, valid, sneaking,
                valid && (!entering || sneaking) ? player.getLocation().distanceSquared(start) : 0);
    }

    private boolean validJet() {
        var jet = getAbility(FireJet.class);
        var decision689 = BloodGate.FireSki_validJet_decision1.observe(jet != null);
        if (decision689.probe == 2) decision689 = decision689.observe(bPlayer.canBendIgnoreBindsCooldowns(jet));
        return decision689.accept();
    }

    /** Returns true when the click canceled or started the ski; false falls back to FireJet. */
    public static boolean handleSwing(Player player) {
        FireSki active = getAbility(player, FireSki.class);
        if (active != null) {
            active.remove();
            return true;
        }
        var gate1268 = BloodGate.FireSki_handleSwing_gate1.observe(player.isSneaking());
        if (gate1268.probe == 2) gate1268 = gate1268.observe(player.isOnGround());
        if (gate1268.accept()) return false;
        FireSki ski = new FireSki(player);
        var decision690 = BloodGate.FireSki_handleSwing_decision1.observe(ski.isStarted());
        if (decision690.probe == 2) decision690 = decision690.observe(ski.isRemoved());
        return decision690.accept();
    }

    private static boolean getFloorHit(Location feet, double clearance) {
        var policy = BloodGate.FireSki_getFloorHit;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> clearance > 0;
                case 2 -> feet.getWorld().rayTraceBlocks(feet.clone().add(0, .01, 0), new Vector(0, -1, 0), clearance, FluidCollisionMode.NEVER, true) != null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static Vector heading(float yaw) {
        double angle = Math.toRadians(yaw);
        return new Vector(-Math.sin(angle), 0, Math.cos(angle));
    }

    private Vector velocity(Location feet) {
        Vector heading = heading(feet.getYaw());
        BloodRules.torch_ski(heading.getX(), heading.getZ(), feet.getY(), hoverHeight, speed, hoverVector);
        return new Vector(hoverVector[0], hoverVector[1], hoverVector[2]);
    }

    @Override public void progress() {
        var jetAbility = getAbility(FireJet.class);
        boolean active = flying;
        var decision691 = BloodGate.FireSki_progress_decision1.observe(active);
        if (decision691.probe == 2) decision691 = decision691.observe(player.isDead());
        if (decision691.probe == 3) decision691 = decision691.observe(player.isOnline());
        if (decision691.probe == 4) decision691 = decision691.observe(player.getWorld() == flightWorld);
        if (decision691.probe == 5) decision691 = decision691.observe(player.isOnGround());
        if (decision691.probe == 6) decision691 = decision691.observe(jetAbility != null);
        if (decision691.probe == 7) decision691 = decision691.observe(bPlayer.canBendIgnoreBindsCooldowns(jetAbility));
        if (decision691.probe == 8) decision691 = decision691.observe(player.hasPermission("bending.ability.FireSki"));
        boolean permitted = decision691.accept();
        if (!BloodRules.torch_flight(active, permitted, permitted ? getRunningTicks() : 0, duration)) {
            remove();
            return;
        }

        Location feet = GeneralMethods.getBendingPosition(player);
        Vector motion = velocity(feet);
        var gate1269 = BloodGate.FireSki_progress_gate1.observe(FireJet.canTravel(this, player, motion));
        if (gate1269.probe == 2) gate1269 = gate1269.observe(applyMotion(motion));
        if (gate1269.accept()) {
            remove();
            return;
        }

        player.setAllowFlight(true);
        player.setFlying(false);
        player.setFallDistance(0);
        if (getConfig().getBoolean("Properties.Fire.PlaySound"))
            flightWorld.playSound(feet, org.bukkit.Sound.BLOCK_FIRE_AMBIENT, .35F, 1F);
        handJets();
        if (reactAt(feet)) return;
        igniteBelow(feet);
    }

    private void handJets() {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector forward = heading(eye.getYaw());
        double[] jets = new double[48];
        BloodRules.embers_ski(eye.getX(), eye.getY(), eye.getZ(), forward.getX(), forward.getZ(),
                Math.cos(Math.toRadians(15)), Math.sin(Math.toRadians(15)), jets);
        var random = ThreadLocalRandom.current();
        for (int arm = 0; arm < 48; arm += 24) {
            for (int k = arm; k < arm + 24; k += 4) {
                Location at = eye.clone();
                at.setX(jets[k]);
                at.setY(jets[k + 1]);
                at.setZ(jets[k + 2]);
                var gate1270 = BloodGate.FireSki_handJets_gate1.observe(FireBlast.hasLoadedPath(eye, at));
                if (gate1270.probe == 2) gate1270 = gate1270.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
                if (gate1270.accept()) break;
                double size = jets[k + 3];
                double x = .01 + random.nextDouble() * size;
                double y = .01 + random.nextDouble() * size;
                double z = .01 + random.nextDouble() * size;
                playFirebendingParticles(at, 4, x, y, z);
                at.getWorld().spawnParticle(Particle.SMOKE, at, 1, x, y, z, .08);
            }
        }
        emitFirebendingLight(eye);
    }

    private void igniteBelow(Location feet) {
        double[] area = new double[3];
        if (!BloodRules.finaljetstream_ski(ignite, fireTicks, area)) return;
        Location center = feet.clone().add(0, area[0], 0);
        if (FireBlast.hasLoadedPath(feet, center)) {
            if (TerrainReactions.snow(feet.getBlock().getType())) TerrainReactions.thaw(this, feet.getBlock());
            TerrainReactions.thaw(this, center.getBlock());
        }
        for (var entity : flightWorld.getNearbyEntities(center, area[1], area[1], area[1])) {
            if (!isFlying()) return;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch446 = BloodGate.FireSki_igniteBelow_branch1.observe(canAffectTarget(this, target));
            if (liveBranch446.probe == 2) liveBranch446 = liveBranch446.observe(target.isValid());
            if (liveBranch446.probe == 3) liveBranch446 = liveBranch446.observe(target.isDead());
            if (liveBranch446.probe == 4) liveBranch446 = liveBranch446.observe(target.getLocation().distanceSquared(center) > area[2]);
            if (liveBranch446.probe == 5) liveBranch446 = liveBranch446.observe(player.hasLineOfSight(target));
            if (liveBranch446.probe == 6) liveBranch446 = liveBranch446.observe(GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation()));
            if (liveBranch446.accept()) continue;
            FireDamageTimer.ignite(this, target, fireTicks);
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        super.remove();
        if (flying) {
            flying = false;
            flightHandler.removeInstance(player, getName());
            player.setFallDistance(0);
        }
    }

    @Override public String getName() { return "FireSki"; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isHiddenAbility() { return com.projectsevenhavens.util.BloodCatalog.FireSki.isHiddenAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.FireSki.isHarmlessAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.FireSki.isSneakAbility; }

    @Override public ElementalPart elementAt(org.bukkit.Location point) {
        return ElementalPart.FLAME;
    }
}
