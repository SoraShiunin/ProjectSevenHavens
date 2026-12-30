package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import com.projectsevenhavens.board.BendingBoardManager;

import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.interaction.ExplosionDebris;

import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;


import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.utilities.SpiritDisplayParts;

public class Orb extends LightAbility {

    private static final String PATH = "Abilities.Spirits.LightSpirit.Orb.";

    private Location targetLoc;
    private final int castSlot;
    private final World castWorld;

    private boolean requireGround;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute("DetonateRange")
    private double detonateRange;
    @Attribute(Attribute.RANGE)
    private double effectRange;
    private int blindDuration, nauseaDuration, plantRange, potionAmp;
    @Attribute(Attribute.CHARGE_DURATION)
    private long chargeTime;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    private long warmUpTime, plantedAt;

    private boolean closing, shattered;
    private final double[] orbit = new double[63];
    private final double[] frame = new double[13];
    private final double[] noPath = new double[1];

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        Orb cast = getAbility(player, Orb.class);
        var effectGate341 = BloodGate.Orb_bindingChanged_effect1.observe(cast != null);
        if (effectGate341.probe == 2) effectGate341 = effectGate341.observe(cast.isRemoved());
        if (effectGate341.probe == 3) effectGate341 = effectGate341.observe(cast.targetLoc == null);
        if (effectGate341.probe == 4) effectGate341 = effectGate341.observe(cast.castSlot == slotOneBased);
        if (effectGate341.probe == 5) effectGate341 = effectGate341.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate341.accept()) cast.remove();
    }

    public static void release(Player player) {
        Orb cast = getAbility(player, Orb.class);
        var effectGate342 = BloodGate.Orb_release_effect1.observe(cast != null);
        if (effectGate342.probe == 2) effectGate342 = effectGate342.observe(cast.isRemoved());
        if (effectGate342.probe == 3) effectGate342 = effectGate342.observe(cast.targetLoc == null);
        if (effectGate342.accept()) cast.advance(true);
    }

    public static boolean isPreparing(Player player) {
        Orb cast = getAbility(player, Orb.class);
        var decision903 = BloodGate.Orb_isPreparing_decision1.observe(cast != null);
        if (decision903.probe == 2) decision903 = decision903.observe(cast.isRemoved());
        if (decision903.probe == 3) decision903 = decision903.observe(cast.targetLoc == null);
        return decision903.accept();
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Orb_consumesSustainedStamina.observe(targetLoc != null).accept(); }

    public Orb(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        castWorld = player == null ? null : player.getWorld();

        var effectGate343 = BloodGate.Orb_Orb_effect1.observe(bPlayer == null);
        if (effectGate343.probe == 2) effectGate343 = effectGate343.observe(BloodTuning.Quota_OrbCasts.admit(getAbilities(Orb.class).size()));
        if (effectGate343.probe == 3) effectGate343 = effectGate343.observe(bPlayer.canBend(this));
        if (effectGate343.probe == 4) effectGate343 = effectGate343.observe(hasAbility(player, Orb.class));
        if (effectGate343.accept())
            return;

        setFields();
        beginSelection();
    }

    private void setFields() {
        var config = SpiritModule.getConfig();
        long[] timers = {config.getLong(PATH + "Cooldown", BloodTuning.Read_Orb_Cooldown), config.getLong(PATH + "ChargeTime", BloodTuning.Read_Orb_ChargeTime),
                config.getLong(PATH + "Duration", BloodTuning.Read_Orb_Duration), config.getLong(PATH + "WarmUpTime", BloodTuning.Read_Orb_WarmUpTime),
                config.getInt(PATH + "PlaceRange", BloodTuning.Read_Orb_PlaceRange), config.getInt(PATH + "BlindnessDuration", BloodTuning.Read_Orb_BlindnessDuration),
                config.getInt(PATH + "NauseaDuration", BloodTuning.Read_Orb_NauseaDuration), config.getInt(PATH + "PotionPower", BloodTuning.Read_Orb_PotionPower)};
        double[] shape = {config.getDouble(PATH + "Damage", BloodTuning.Read_Orb_Damage), config.getDouble(PATH + "DetonateRange", BloodTuning.Read_Orb_DetonateRange),
                config.getDouble(PATH + "EffectRange", BloodTuning.Read_Orb_EffectRange)};
        BloodRules.halo_orb_settings(timers, shape);
        cooldown = timers[0];
        chargeTime = timers[1];
        duration = timers[2];
        warmUpTime = timers[3];
        plantRange = (int) timers[4];
        blindDuration = (int) timers[5];
        nauseaDuration = (int) timers[6];
        potionAmp = (int) timers[7];
        damage = shape[0];
        detonateRange = shape[1];
        effectRange = shape[2];
        requireGround = config.getBoolean(PATH + "RequireGround", BloodTuning.Read_Orb_RequireGround);
    }

    private boolean ownsPreparation() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override
    public void progress() { advance(false); }

    private void advance(boolean releasing) {
        var gate1874 = BloodGate.Orb_advance_gate1.observe(closing);
        if (gate1874.probe == 2) gate1874 = gate1874.observe(player.isOnline());
        if (gate1874.probe == 3) gate1874 = gate1874.observe(player.isDead());
        if (gate1874.probe == 4) gate1874 = gate1874.observe(castWorld != player.getWorld());
        if (gate1874.probe == 5) gate1874 = gate1874.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1874.accept()) { remove(); return; }
        long tick = getRunningTicks();
        if (targetLoc == null) {
            if (!ownsPreparation()) { remove(); return; }
            double charge = BloodRules.light_orb_charge(tick, chargeTime);
            if (charge < 0) { remove(); return; }
            Location eye = GeneralMethods.getBendingEye(player);
            var gate1875 = BloodGate.Orb_advance_gate2.observe(loaded(eye));
            if (gate1875.probe == 2) gate1875 = gate1875.observe(GeneralMethods.isRegionProtectedFromBuild(this, eye));
            if (gate1875.accept()) { remove(); return; }
            var decision904 = BloodGate.Orb_advance_decision1.observe(releasing);
            if (decision904.probe == 2) decision904 = decision904.observe(player.isSneaking());
            boolean held = decision904.accept();
            Vector aim = eye.getDirection();
            double[] path = held ? noPath : new double[plantRange * 12];
            int action = BloodRules.finalflarelight_orb(held, releasing, charge, requireGround, plantRange,
                    aim.getX(), aim.getY(), aim.getZ(), frame, path);
            if (action == 0) { remove(); return; }
            double sweep = frame[6];
            if (action == 1) {
                Location preview = eye.clone().add(frame[0], frame[1], frame[2]);
                var effectGate344 = BloodGate.Orb_advance_effect1.observe(loaded(preview));
                if (effectGate344.probe == 2) effectGate344 = effectGate344.observe(GeneralMethods.isRegionProtectedFromBuild(this, preview));
                if (effectGate344.probe == 3) effectGate344 = effectGate344.observe(clear(eye, preview, sweep));
                if (effectGate344.accept()) render(preview, charge);
                else pieces.clear();
                return;
            }
            Location point = eye.clone();
            int samples = (int) frame[0], depth = (int) frame[1];
            double lift = frame[2], minimum = frame[3];
            for (int i = 0; i < samples; i++) {
                Location next = eye.clone().add(path[i * 3], path[i * 3 + 1], path[i * 3 + 2]);
                var gate1876 = BloodGate.Orb_advance_gate3.observe(loaded(next));
                if (gate1876.probe == 2) gate1876 = gate1876.observe(next.getBlock().isPassable());
                if (gate1876.probe == 3) gate1876 = gate1876.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
                if (gate1876.probe == 4) gate1876 = gate1876.observe(clear(point, next, sweep));
                if (gate1876.accept()) break;
                point = next;
                if (!targets(point, frame[7]).isEmpty()) break;
            }
            if (depth > 0) {
                Block support = null;
                for (int step = 0; step < depth; step++) {
                    Location candidate = point.clone().subtract(0, frame[9 + step], 0);
                    Location above = candidate.clone().add(0, frame[8], 0);
                    if (!loaded(candidate) || !loaded(above)) continue;
                    Block block = candidate.getBlock();
                    Block air = above.getBlock();
                    if (block.getType().isSolid() && !(block.getState() instanceof org.bukkit.block.TileState)
                            && air.isPassable() && !air.isLiquid()
                            && !(air.getBlockData() instanceof org.bukkit.block.data.Waterlogged wet && wet.isWaterlogged())) {
                        support = block;
                        break;
                    }
                }
                if (support == null) { remove(); return; }
                Location adjusted = point.clone();
                adjusted.setY(support.getY() + lift);
                var gate1877 = BloodGate.Orb_advance_gate4.observe(loaded(adjusted));
                if (gate1877.probe == 2) gate1877 = gate1877.observe(adjusted.getBlock().isPassable());
                if (gate1877.probe == 3) gate1877 = gate1877.observe(clear(point, adjusted, sweep));
                if (gate1877.probe == 4) gate1877 = gate1877.observe(GeneralMethods.isRegionProtectedFromBuild(this, adjusted));
                if (gate1877.accept()) { remove(); return; }
                point = adjusted;
            }
            var gate1878 = BloodGate.Orb_advance_gate5.observe(point.distanceSquared(eye) < minimum);
            if (gate1878.probe == 2) gate1878 = gate1878.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
            if (gate1878.accept()) { remove(); return; }
            if (!com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
            targetLoc = point;
            plantedAt = tick;
            if (action == 2) {
                render(targetLoc, 1);
                return;
            }
        }

        var gate1879 = BloodGate.Orb_advance_gate6.observe(targetLoc.getWorld() != player.getWorld());
        if (gate1879.probe == 2) gate1879 = gate1879.observe(loaded(targetLoc));
        if (gate1879.probe == 3) gate1879 = gate1879.observe(GeneralMethods.isRegionProtectedFromBuild(this, targetLoc));
        if (gate1879.accept()) {
            remove();
            return;
        }
        int trigger = BloodRules.arcplasma_trigger(0, tick, plantedAt, duration, warmUpTime, burstAge, false, closing);
        while (trigger != 4) {
            boolean nearby = false;
            switch (trigger) {
                case -2 -> { return; }
                case -1 -> { remove(); return; }
                case 0 -> { render(targetLoc, 1); return; }
                case 1 -> nearby = !targets(targetLoc, detonateRange).isEmpty();
                case 2 -> pieces.hide(0);
                case 3 -> {
                    burstAge = 0;
                    targetLoc.getWorld().playSound(targetLoc, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.4f);
                }
                default -> throw new IllegalStateException("Unknown orb trigger");
            }
            if (trigger == 3) break;
            trigger = BloodRules.arcplasma_trigger(trigger, tick, plantedAt, duration, warmUpTime, burstAge, nearby, closing);
        }

        int burst = BloodRules.arcplasma_burst(burstAge, SpiritModule.getConfig().getInt(PATH + "ExpansionTicks", BloodTuning.Read_Orb_ExpansionTicks),
                effectRange, blindDuration, nauseaDuration, frame);
        double radius = frame[0];
        double hitRadiusSquared = frame[4];
        int nextAge = (int) frame[1], capacity = (int) frame[2];
        render(targetLoc, 1);
        if ((burst & 1) != 0) {
            for (LivingEntity living : targets(targetLoc, radius)) {
                if (closing) return;
                var gate1880 = BloodGate.Orb_advance_gate7.observe(hit.size() >= capacity);
                if (gate1880.probe == 2) gate1880 = gate1880.observe(hit.contains(living.getUniqueId()));
                if (gate1880.probe == 3) gate1880 = gate1880.observe(AirShield.blocksAttack(this, living.getEyeLocation()));
                if (gate1880.probe == 4) gate1880 = gate1880.observe(Shelter.blocksAttack(this, living.getBoundingBox().getCenter().toLocation(living.getWorld())));
                // Earlier damage and shield callbacks can move or disqualify a later
                // recipient. Reserve the hit only after checking the live position.
                if (gate1880.probe == 5) gate1880 = gate1880.observe(validHit(living, hitRadiusSquared) && hit.add(living.getUniqueId()));
                if (gate1880.accept()) continue;
                int action = 0;
                boolean success = false;
                while ((action = BloodRules.arcplasma_hit(action, burst, damage, success, shattered, closing, isRemoved())) != 0) {
                    switch (action & 15) {
                        case 1 -> success = DamageHandler.damageEntityConfirmed(living, damage, this);
                        case 2, 4 -> success = validHit(living, hitRadiusSquared);
                        case 3 -> success = living.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blindDuration, potionAmp));
                        case 5 -> success = living.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, nauseaDuration, potionAmp));
                        case 6 -> {
                            shattered = true;
                            ExplosionDebris.burst(this, targetLoc, SpiritPalette.LIGHT.accent);
                        }
                        default -> throw new IllegalStateException("Unknown orb hit action");
                    }
                    if (action == 6) break;
                }
            }
            double[] shell = new double[96];
            int points = BloodRules.glow_sphere(radius, false, shell);
            double[] angles = new double[points * 2];
            for (int i = 0; i < points; i++) {
                double angle = shell[3*i+2];
                angles[2*i] = Math.cos(angle);
                angles[2*i+1] = Math.sin(angle);
            }
            int count = BloodRules.arcplasma_shell(shell, angles);
            for (int i = 0; i < count; i++) {
                Location at = targetLoc.clone().add(shell[3*i], shell[3*i+1], shell[3*i+2]);
                var effectGate345 = BloodGate.Orb_advance_effect2.observe(closing);
                if (effectGate345.probe == 2) effectGate345 = effectGate345.observe(loaded(at));
                if (effectGate345.probe == 3) effectGate345 = effectGate345.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
                if (effectGate345.accept())
                    LightMotes.glow(at, tick, 1, .03);
            }
        }
        burstAge = nextAge;
        if ((burst & 2) != 0) remove();
    }

    private boolean validHit(LivingEntity target, double radiusSquared) {
        var gate1881 = BloodGate.Orb_validHit_gate1.observe(closing);
        if (gate1881.probe == 2) gate1881 = gate1881.observe(player.getWorld() != castWorld);
        if (gate1881.probe == 3) gate1881 = gate1881.observe(target.getWorld() != castWorld);
        if (gate1881.probe == 4) gate1881 = gate1881.observe(com.projectsevenhavens.spirit.utilities.Methods.canTargetOpponent(player, target, this));
        if (gate1881.accept() || !susceptible(target)) return false;
        Location point = target.getBoundingBox().getCenter().toLocation(castWorld);
        if (!loaded(point) || GeneralMethods.isRegionProtectedFromBuild(this, point)) return false;
        var decision905 = BloodGate.Orb_validHit_decision1.observe(point.distanceSquared(targetLoc) <= radiusSquared);
        if (decision905.probe == 2) decision905 = decision905.observe(clear(targetLoc, point, frame[5]));
        return decision905.accept();
    }

    private static boolean loaded(Location point) {
        var world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(point) && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private boolean clear(Location from, Location to, double radius) {
        Vector ray = to.toVector().subtract(from.toVector());
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, from, ray, radius);
    }

    private int burstAge = -1;
    private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
    private final SpiritDisplayParts pieces = new SpiritDisplayParts(7);

    private boolean susceptible(LivingEntity living) {
        return !living.isInvulnerable() && !(living instanceof org.bukkit.entity.ArmorStand)
                && !living.hasMetadata("BendingImmunity")
                && !(living instanceof org.bukkit.entity.Tameable pet && player.equals(pet.getOwner()));
    }

    private List<LivingEntity> targets(Location point, double radius) {
        List<LivingEntity> eligible = new ArrayList<>();
        double[] limits = new double[2];
        int capacity = BloodRules.arcplasma_search(radius, limits);
        if (capacity == 0) return eligible;
        for (Entity entity : point.getWorld().getNearbyEntities(point, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity living) || living.equals(player) || !living.isValid() || living.isDead()
                    || !susceptible(living)) continue;
            if (living instanceof Player recipient) {
                var liveBranch573 = BloodGate.Orb_targets_branch1.observe(recipient.isOnline());
                if (liveBranch573.probe == 2) liveBranch573 = liveBranch573.observe(recipient.getGameMode() == org.bukkit.GameMode.SPECTATOR);
                if (liveBranch573.probe == 3) liveBranch573 = liveBranch573.observe(recipient.getGameMode() == org.bukkit.GameMode.CREATIVE);
                if (liveBranch573.probe == 4) liveBranch573 = liveBranch573.observe(point.getWorld().getPVP());
                if (liveBranch573.probe == 5) liveBranch573 = liveBranch573.observe(player.canSee(recipient));
                if (liveBranch573.probe == 6) liveBranch573 = liveBranch573.observe(com.projectsevenhavens.command.Commands.invincible.contains(recipient.getName()));
                if (liveBranch573.probe == 7) liveBranch573 = liveBranch573.observe(BendingBoardManager.isTeammate(player, recipient));
                if (liveBranch573.accept()) continue;
            }
            Location center = living.getBoundingBox().getCenter().toLocation(point.getWorld());
            var gate1882 = BloodGate.Orb_targets_gate1.observe(loaded(center));
            if (gate1882.probe == 2) gate1882 = gate1882.observe(center.distanceSquared(point) > limits[0]);
            if (gate1882.probe == 3) gate1882 = gate1882.observe(GeneralMethods.isRegionProtectedFromBuild(this, living.getLocation()));
            if (gate1882.probe == 4) gate1882 = gate1882.observe(GeneralMethods.isRegionProtectedFromBuild(this, center));
            if (gate1882.probe == 5) gate1882 = gate1882.observe(clear(point, center, limits[1]));
            if (gate1882.accept()) continue;
            eligible.add(living);
            if (eligible.size() >= capacity) break;
        }
        return eligible;
    }

    private void render(Location center, double charge) {
        int phase = BloodRules.shadow_orbit(getRunningTicks(), burstAge, charge, Math.PI, orbit);
        boolean bursting = phase == 1;
        for (int i = 1; i < 7; i++) {
            int row = 6 * i;
            double angle = orbit[row];
            orbit[row] = Math.cos(angle);
            orbit[row + 1] = Math.sin(orbit[row + 1]);
            orbit[row + 5] = Math.sin(angle);
        }
        int first = BloodRules.arcplasma_orbit(bursting, orbit);
        if (first < 0) throw new IllegalStateException("Incomplete orb offsets");
        for (int i = first; !closing && i < 7; i++) {
            int row = i * 6;
            Location at = center.clone();
            Vector direction = new Vector(orbit[row], orbit[row + 1], orbit[row + 5]);
            if (i != 0) at.add(orbit[42+3*i], orbit[43+3*i], orbit[44+3*i]);
            at.setYaw(0); at.setPitch(0);
            var gate1883 = BloodGate.Orb_render_gate1.observe(loaded(at));
            if (gate1883.probe == 2) gate1883 = gate1883.observe(GeneralMethods.isRegionProtectedFromBuild(this, at));
            if (gate1883.accept()) {
                pieces.hide(i);
                continue;
            }
            if (!pieces.due(i)) continue;
            float size = (float) orbit[row + 3];
            float spin = (float) orbit[row + 4];
            var rotation = bursting
                    ? new org.joml.Quaternionf().rotationYXZ((float) Math.atan2(direction.getX(), direction.getZ()),
                            (float) -Math.asin(direction.getY()), spin)
                    : new org.joml.Quaternionf().rotateZ(spin);
            var material = i == 0 ? SpiritPalette.LIGHT.core : SpiritPalette.LIGHT.accent;
            if (!pieces.pose(i, at, material, size, size, size, rotation)) continue;
            var piece = pieces.place(i, at, material);
            if (piece == null) continue;
            if (piece.getTeleportDuration() == 0) DisplayMotion.smooth(piece);
            DisplayMotion.transform(piece, new org.bukkit.util.Transformation(rotation.transform(new org.joml.Vector3f(-size/2)),
                    rotation, new org.joml.Vector3f(size), new org.joml.Quaternionf()));
        }
        var liveBranch574 = BloodGate.Orb_render_branch1.observe(closing);
        if (liveBranch574.probe == 2) liveBranch574 = liveBranch574.observe(phase == 2);
        if (liveBranch574.probe == 3) liveBranch574 = liveBranch574.observe(loaded(center));
        if (liveBranch574.probe == 4) liveBranch574 = liveBranch574.observe(GeneralMethods.isRegionProtectedFromBuild(this, center));
        if (liveBranch574.accept()) LightMotes.glow(center, getRunningTicks(), 2, .16);
    }

    @Override
    public void remove() {
        if (closing) return;
        closing = true;
        try {
            pieces.close();
            if (targetLoc != null) bPlayer.addCooldown(this);
        } finally {
            super.remove();
        }
    }
    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return targetLoc;
    }

    @Override
    public String getName() {
        return "Orb";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Orb.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Orb.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Orb.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Orb.isSneakAbility;
    }
}
