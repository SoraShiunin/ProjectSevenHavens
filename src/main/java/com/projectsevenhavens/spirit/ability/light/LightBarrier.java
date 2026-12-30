package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritFieldTargets;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;
import com.projectsevenhavens.spirit.ability.api.SpiritBuffs;
import org.bukkit.entity.LivingEntity;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.potion.PotionEffectType;

public final class LightBarrier extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightBarrier.";
    private static final List<PotionEffectType> GRANTS = List.of(PotionEffectType.NIGHT_VISION,
            PotionEffectType.DOLPHINS_GRACE, PotionEffectType.GLOWING, PotionEffectType.SPEED, PotionEffectType.RESISTANCE);
    // Keep the precise player instance for releasing shared grants even during logout.
    private final Set<Player> recipients = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final int PLATES = BloodTuning.Constant_LightBarrier_PLATES;
    private final SpiritShards plates = new SpiritShards(PLATES);
    private final double[] preparation = new double[23];
    private boolean committed;
    private boolean closing;
    private final java.util.Map<Player, EffectTravel.Flight> sharing = new IdentityHashMap<>();
    private long begun;
    private int durationTicks;
    private long expires;
    // Reserve the entire group before an end or cooldown event can release a second charge.
    private static final Set<Player> locking = Collections.newSetFromMap(new IdentityHashMap<>());
    private long cooldown;
    private World world;
    private final int castSlot;

    public static void bindingChanged(Player player, int slotOneBased, String replacement) {
        LightBarrier cast = getAbility(player, LightBarrier.class);
        var effectGate318 = BloodGate.LightBarrier_bindingChanged_effect1.observe(cast != null);
        if (effectGate318.probe == 2) effectGate318 = effectGate318.observe(cast.isRemoved());
        if (effectGate318.probe == 3) effectGate318 = effectGate318.observe(cast.castSlot == slotOneBased);
        if (effectGate318.probe == 4) effectGate318 = effectGate318.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate318.accept()) cast.remove();
    }

    public static void release(Player player) {
        LightBarrier cast = getAbility(player, LightBarrier.class);
        var effectGate319 = BloodGate.LightBarrier_release_effect1.observe(cast != null);
        if (effectGate319.probe == 2) effectGate319 = effectGate319.observe(cast.isRemoved());
        if (effectGate319.probe == 3) effectGate319 = effectGate319.observe(cast.committed);
        if (effectGate319.accept()) cast.advance(true);
    }

    public LightBarrier(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        var gate1802 = BloodGate.LightBarrier_LightBarrier_gate1.observe(bPlayer == null);
        if (gate1802.probe == 2) gate1802 = gate1802.observe(locking.contains(player));
        if (gate1802.probe == 3) gate1802 = gate1802.observe(bPlayer.isOnCooldown(getName()));
        if (gate1802.probe == 4) gate1802 = gate1802.observe(hasRoom());
        if (gate1802.probe == 5) gate1802 = gate1802.observe(hasAbility(player, LightBarrier.class));
        if (gate1802.probe == 6) gate1802 = gate1802.observe(Enlightenment.isPreparing(player));
        if (gate1802.probe == 7) gate1802 = gate1802.observe(bPlayer.canBend(this));
        if (gate1802.probe == 8) gate1802 = gate1802.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1802.accept()) return;
        int[] clock = new int[1];
        cooldown = BloodRules.lumen_barrier_clock(SpiritModule.getConfig().getInt(PATH + "DurationTicks", BloodTuning.Read_LightBarrier_DurationTicks),
                SpiritModule.getConfig().getLong(PATH + "Cooldown", BloodTuning.Read_LightBarrier_Cooldown), clock);
        durationTicks = clock[0];
        world = player.getWorld();
        if (!LightBarrier.reserve(player)) return;
        try {
            start(false);
            var effectGate320 = BloodGate.LightBarrier_LightBarrier_effect1.observe(isStarted());
            if (effectGate320.probe == 2) effectGate320 = effectGate320.observe(committed);
            if (effectGate320.probe == 3) effectGate320 = effectGate320.observe(bPlayer.isOnCooldown(getName()));
            if (effectGate320.accept()) remove();
        } finally {
            LightBarrier.unreserve(player);
        }
    }

    // Cover both variants during cancellable start callbacks, before CoreAbility registers the instance.
    private static final java.util.Set<java.util.UUID> opening = new java.util.HashSet<>();

    static boolean reserve(Player player) {
        var policy = BloodGate.LightBarrier_reserve;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> hasRoom();
                case 2 -> opening.add(player.getUniqueId());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    static void unreserve(Player player) { opening.remove(player.getUniqueId()); }

    static boolean hasRoom() {
        return BloodRules.shine_room(opening.size(), getAbilities(LightBarrier.class).size(), getAbilities(Enlightenment.class).size());
    }

    static boolean allowed(LightAbility cast, Location point) {
        World world = point.getWorld();
        var decision871 = BloodGate.LightBarrier_allowed_decision1.observe(world == cast.getPlayer().getWorld());
        if (decision871.probe == 2) decision871 = decision871.observe(point.getBlockY() >= world.getMinHeight());
        if (decision871.probe == 3) decision871 = decision871.observe(point.getBlockY() < world.getMaxHeight());
        if (decision871.probe == 4) decision871 = decision871.observe(world.getWorldBorder().isInside(point));
        if (decision871.probe == 5) decision871 = decision871.observe(world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4));
        if (decision871.probe == 6) decision871 = decision871.observe(GeneralMethods.isRegionProtectedFromBuild(cast, point));
        return decision871.accept();
    }

    static boolean eligible(LightAbility cast, Player target) {
        Player owner = cast.getPlayer();
        var gate1803 = BloodGate.LightBarrier_eligible_gate1.observe(cast.isRemoved());
        if (gate1803.probe == 2) gate1803 = gate1803.observe(LightRecipients.eligible(owner, target));
        if (gate1803.probe == 3) gate1803 = gate1803.observe(allowed(cast, target.getLocation()));
        if (gate1803.accept()) return false;
        var profile = BendingPlayer.getBendingPlayer(target);
        if (profile == null) return false;
        boolean blocked = profile.isChiBlocked(), caster = target == owner, barrier = cast instanceof LightBarrier;
        var decision872 = BloodGate.LightBarrier_eligible_decision1.observe(blocked);
        if (decision872.probe == 2) decision872 = decision872.observe(caster);
        if (decision872.probe == 3) decision872 = decision872.observe(profile.hasElement(SpiritElement.LIGHT));
        boolean light = decision872.accept();
        var decision873 = BloodGate.LightBarrier_eligible_decision2.observe(blocked);
        if (decision873.probe == 2) decision873 = decision873.observe(caster);
        if (decision873.probe == 3) decision873 = decision873.observe(light);
        if (decision873.probe == 4) decision873 = decision873.observe(profile.hasElement(SpiritElement.NEUTRAL));
        boolean neutral = decision873.accept();
        return BloodRules.glow_alliance(blocked, caster, barrier, light, neutral,
                neutral && !barrier && profile.hasElement(SpiritElement.DARK));
    }

    static java.util.List<Player> companions(LightAbility cast, double radius) {
        Player owner = cast.getPlayer();
        boolean barrier = cast instanceof LightBarrier;
        Location origin = barrier ? owner.getEyeLocation() : owner.getLocation();
        double[] scan = new double[4];
        int limit = BloodRules.shine_allies(barrier, radius, scan);
        Location from = owner.getEyeLocation().add(0, scan[0], 0);
        var gate1804 = BloodGate.LightBarrier_companions_gate1.observe(limit == 0);
        if (gate1804.probe == 2) gate1804 = gate1804.observe(allowed(cast, from));
        if (gate1804.accept()) return java.util.List.of();
        var candidates = owner.getWorld().getNearbyEntities(origin, radius, radius, radius).stream()
                .filter(Player.class::isInstance).map(Player.class::cast)
                .filter(target -> target != owner && eligible(cast, target))
                .filter(target -> {
                    var center = target.getBoundingBox().getCenter();
                    var selection = scan[3] != 0 ? center : target.getLocation().toVector();
                    var decision874 = BloodGate.LightBarrier_companions_decision1.observe(origin.toVector().distanceSquared(selection) <= scan[1]);
                    if (decision874.probe == 2) decision874 = decision874.observe(AirMovementRoute.clear(cast, from, center.subtract(from.toVector()), scan[2]));
                    return decision874.accept();
                }).toList();
        if (candidates.isEmpty()) return candidates;
        double[] distances = new double[candidates.size()];
        for (int i = 0; i < candidates.size(); i++)
            distances[i] = origin.toVector().distanceSquared(candidates.get(i).getBoundingBox().getCenter());
        int[] order = new int[Math.min(limit, distances.length)];
        int selected = BloodRules.ray_priority(distances, order);
        var sorted = new java.util.ArrayList<Player>(selected);
        for (int i = 0; i < selected; i++) sorted.add(candidates.get(order[i]));
        return List.copyOf(sorted);
    }

    private static boolean hostile(LightAbility cast, LivingEntity target) {
        Player owner = cast.getPlayer();
        var gate1805 = BloodGate.LightBarrier_hostile_gate1.observe(cast.isRemoved());
        if (gate1805.probe == 2) gate1805 = gate1805.observe(owner.isOnline());
        if (gate1805.probe == 3) gate1805 = gate1805.observe(owner.isDead());
        if (gate1805.probe == 4) gate1805 = gate1805.observe(target.isInvulnerable());
        if (gate1805.probe == 5) gate1805 = gate1805.observe(target.hasMetadata("BendingImmunity"));
        if (gate1805.probe == 6) gate1805 = gate1805.observe(Methods.canTargetOpponent(owner, target, cast));
        if (gate1805.accept()) return false;
        if (target instanceof Player other) {
            var profile = BendingPlayer.getBendingPlayer(other);
            var decision875 = BloodGate.LightBarrier_hostile_decision1.observe(other.isOnline());
            if (decision875.probe == 2) decision875 = decision875.observe(owner.canSee(other));
            if (decision875.probe == 3) decision875 = decision875.observe(other.getGameMode() != GameMode.SPECTATOR);
            if (decision875.probe == 4) decision875 = decision875.observe(other.getGameMode() != GameMode.CREATIVE);
            if (decision875.probe == 5) decision875 = decision875.observe(profile != null);
            if (decision875.probe == 6) decision875 = decision875.observe(profile.hasElement(SpiritElement.DARK));
            return decision875.accept();
        }
        return SpiritFieldTargets.monster(target);
    }

    static void field(LightAbility cast, Location center, double radius, double damage, double repel, boolean strike) {
        var gate1806 = BloodGate.LightBarrier_field_gate1.observe(Double.isFinite(radius));
        if (gate1806.probe == 2) gate1806 = gate1806.observe(allowed(cast, center));
        if (gate1806.accept()) return;
        boolean fixed = cast instanceof LightBarrier;
        double[] shell = new double[3 * (fixed ? 24 : 48)];
        int count = BloodRules.glow_sphere(radius, true, shell);
        int base = 3 * count;
        double[] frame = new double[base + 5];
        for (int p = 0; p < base; p += 3) {
            frame[p] = Math.cos(shell[p + 2]);
            frame[p + 2] = Math.sin(shell[p + 2]);
        }
        int limit = BloodRules.shine_shell(fixed, shell, frame);
        for (int p = 0; p < base; p += 3) {
            Location point = center.clone().add(frame[p], frame[p + 1], frame[p + 2]);
            if (!allowed(cast, point)) continue;
            if (frame[base + 4] != 0) LightMotes.glow(point, cast.getRunningTicks(), 1, frame[base + 3]);
            else Methods.displaySpellInstantParticle(point, 1, 0, 0, 0, 0);
        }
        Location from = center.clone().add(0, frame[base], 0);
        var nearby = center.getWorld().getNearbyEntities(center, radius, radius, radius).stream()
                .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                .filter(target -> hostile(cast, target)).toList();
        if (nearby.isEmpty()) return;
        int[] order = new int[nearby.size()];
        double[] distances = new double[nearby.size()];
        if (nearby.size() > 1) for (int i = 0; i < nearby.size(); i++)
            distances[i] = nearby.get(i).getLocation().distanceSquared(center);
        int ranked = BloodRules.shine_priority(distances, order);
        int checked = 0;
        for (int i = 0; i < ranked; i++) {
            LivingEntity target = nearby.get(order[i]);
            var gate1807 = BloodGate.LightBarrier_field_gate2.observe(checked >= limit);
            if (gate1807.probe == 2) gate1807 = gate1807.observe(cast.isRemoved());
            if (gate1807.probe == 3) gate1807 = gate1807.observe(allowed(cast, center));
            if (gate1807.accept()) return;
            if (!hostile(cast, target)) continue;
            var body = target.getBoundingBox();
            var at = body.getCenter();
            int action = BloodRules.lumen_contact(fixed, radius, strike, damage, center.getX(), center.getY(), center.getZ(),
                    at.getX(), at.getY(), at.getZ(), body.getMinX(), body.getMinY(), body.getMinZ(),
                    body.getMaxX(), body.getMaxY(), body.getMaxZ());
            if (action == 0) continue;
            if (!AirMovementRoute.clear(cast, from, at.clone().subtract(from.toVector()), frame[base + 1])) continue;
            checked++;
            var delta = (action & 1) != 0 ? at.subtract(center.toVector()).setY(0)
                    : target.getLocation().subtract(center).add(0, frame[base + 2], 0).toVector();
            if ((action & 1) != 0) push(cast, target, delta, repel);
            var gate1808 = BloodGate.LightBarrier_field_gate3.observe((action & 4) == 0);
            if (gate1808.probe == 2) gate1808 = gate1808.observe(hostile(cast, target));
            if (gate1808.probe == 3) gate1808 = gate1808.observe((action & 8) == 0);
            if (gate1808.accept()) continue;
            var decision876 = BloodGate.LightBarrier_field_decision1.observe((action & 16) == 0);
            if (decision876.probe == 2) decision876 = decision876.observe(DamageHandler.damageEntityConfirmed(target, damage, cast));
            boolean hit = decision876.accept();
            var effectGate321 = BloodGate.LightBarrier_field_effect1.observe((action & 2) != 0);
            if (effectGate321.probe == 2) effectGate321 = effectGate321.observe(hit);
            if (effectGate321.accept()) push(cast, target, delta, repel);
        }
    }

    private static void push(LightAbility cast, LivingEntity target, org.bukkit.util.Vector offset, double repel) {
        double[] impulse = {offset.getX(), offset.getY(), offset.getZ()};
        var decision877 = BloodGate.LightBarrier_push_decision1.observe(BloodRules.glow_impulse(repel, impulse));
        if (decision877.probe == 2) decision877 = decision877.observe(hostile(cast, target));
        if (decision877.probe == 3) decision877 = decision877.observe(target.hasMetadata("BendingMovementImmunity"));
        if (decision877.accept()) return;
        GeneralMethods.trySetVelocity(cast, target, new org.bukkit.util.Vector(impulse[0], impulse[1], impulse[2]),
                (affected, actual) -> affected == target && hostile(cast, target) && !target.hasMetadata("BendingMovementImmunity")
                        && AirMovementRoute.permitted(cast, target.getLocation(), actual));
    }

    public static boolean isPreparing(Player player) {
        final LightBarrier session = getAbility(player, LightBarrier.class);
        var decision878 = BloodGate.LightBarrier_isPreparing_decision1.observe(session != null);
        if (decision878.probe == 2) decision878 = decision878.observe(session.isStarted());
        if (decision878.probe == 3) decision878 = decision878.observe(session.isRemoved());
        if (decision878.probe == 4) decision878 = decision878.observe(session.committed);
        return decision878.accept();
    }

    private boolean ownsBlessing() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.LightBarrier_consumesSustainedStamina.observe(committed).accept(); }
    @Override public void progress() { advance(false); }

    // The curling fragments stand upright and lock into a shield when ready.
    private void drawCharge(Location center, long age, int charge) {
        double[] offsets = new double[4 * PLATES];
        for (int i = 0; i < PLATES; i++) {
            double angle = preparation[7 + i];
            offsets[4 * i] = Math.cos(angle);
            offsets[4 * i + 1] = Math.sin(angle * 2);
            offsets[4 * i + 2] = Math.sin(angle);
        }
        int count = BloodRules.shine_plates(preparation, offsets);
        for (int i = 0; i < count && !closing && !committed; i++) {
            double angle = preparation[7 + i];
            int p = i * 4;
            Location at = center.clone().add(offsets[p], offsets[p + 1], offsets[p + 2]);
            if (!allowed(this, at)) {
                plates.hide(i);
                continue;
            }
            float height = (float) preparation[15 + i];
            plates.place(i, at, offsets[p + 3] == 0 ? SpiritPalette.LIGHT.core : SpiritPalette.LIGHT.accent,
                    .055F, height, .16F, -angle, preparation[6]);
        }
    }

    private void advance(boolean releasing) {
        var gate1809 = BloodGate.LightBarrier_advance_gate1.observe(closing);
        if (gate1809.probe == 2) gate1809 = gate1809.observe(player.getWorld() != world);
        if (gate1809.probe == 3) gate1809 = gate1809.observe(eligible(this, player));
        if (gate1809.probe == 4) gate1809 = gate1809.observe(ownsBlessing());
        if (gate1809.probe == 5) gate1809 = gate1809.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1809.accept()) { remove(); return; }
        var config = SpiritModule.getConfig();
        long age = getRunningTicks();
        int charge = 0;
        if (!committed) {
            var decision879 = BloodGate.LightBarrier_advance_decision1.observe(locking.contains(player));
            if (decision879.probe == 2) decision879 = decision879.observe(bPlayer.isOnCooldown(getName()));
            boolean locked = decision879.accept();
            charge = BloodRules.lumen_plates(age, config.getInt(PATH + "ChargeTicks", BloodTuning.Read_LightBarrier_ChargeTicks),
                    !releasing && player.isSneaking(), locked, Math.TAU, preparation);
        }
        long[] ops = new long[14];
        int count = BloodRules.shine_barrier(committed, age, charge, ops);
        double[] radii = null;
        for (int cursor = 0; cursor < count; cursor++) {
            int op = (int) ops[cursor];
            switch (op) {
                case -1 -> { remove(); return; }
                case 1 -> {
                    Location center = player.getEyeLocation().subtract(0, .4, 0);
                    if (!allowed(this, center)) { plates.clear(); return; }
                    if (preparation[0] > 0) LightMotes.glow(center, age, (int) preparation[0], preparation[1]);
                    drawCharge(center, age, (int) ops[11]);
                }
                case 2 -> {
                    var gate1810 = BloodGate.LightBarrier_advance_gate2.observe(closing);
                    if (gate1810.probe == 2) gate1810 = gate1810.observe(Stamina.spend(this, false));
                    if (gate1810.probe == 3) gate1810 = gate1810.observe(closing);
                    if (gate1810.accept()) { remove(); return; }
                    committed = true;
                    begun = ops[11];
                    plates.close();
                    if (closing) return;
                }
                case 3 -> {
                    radii = new double[2];
                    expires = BloodRules.lumen_commit(System.currentTimeMillis(), durationTicks, rawSetting("ShareRadius", BloodTuning.Rule_LightBarrier_rawSetting_ShareRadius_Default),
                            rawSetting("FieldRadius", BloodTuning.Rule_LightBarrier_rawSetting_FieldRadius_Default), radii);
                    lockNearby(radii[1]);
                    if (closing) return;
                }
                case 4 -> {
                    recipients.add(player);
                    var nearby = companions(this, radii[0]);
                    if (closing) return;
                    for (Player ally : nearby) {
                        if (ally != player) sharing.put(ally, new EffectTravel.Flight(player.getEyeLocation(), ops[12]));
                    }
                }
                case 5 -> {
                    world.playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, .3F, 1F);
                    Methods.spawnParticle(Particle.BLOCK, player.getEyeLocation(), (int) ops[13], .25F, .25F, .25F, 0F,
                            org.bukkit.Material.GLOWSTONE.createBlockData());
                }
                case 6 -> {
                    count = BloodRules.finalcoronas_sustain(cursor, age, begun, durationTicks, System.currentTimeMillis(),
                            expires, releasing, !sharing.isEmpty(), ops);
                }
                case 7, 8 -> {
                    for (Player ally : List.copyOf(sharing.keySet())) {
                        var flight = sharing.get(ally);
                        var gate1811 = BloodGate.LightBarrier_advance_gate3.observe(closing);
                        if (gate1811.probe == 2) gate1811 = gate1811.observe(flight == null);
                        if (gate1811.accept()) return;
                        var gate1812 = BloodGate.LightBarrier_advance_gate4.observe(eligible(this, ally));
                        if (gate1812.probe == 2) gate1812 = gate1812.observe(op == 8);
                        if (gate1812.probe == 3) gate1812 = gate1812.observe(flight.advance(this, ally.getBoundingBox().getCenter().toLocation(world)));
                        if (gate1812.accept()) {
                            sharing.remove(ally);
                            continue;
                        }
                        var gate1813 = BloodGate.LightBarrier_advance_gate5.observe(closing);
                        if (gate1813.probe == 2) gate1813 = gate1813.observe(sharing.get(ally) != flight);
                        if (gate1813.accept()) return;
                        world.spawnParticle(Particle.END_ROD, flight.head(), 2, .05, .05, .05, 0);
                        if (flight.arrived()) {
                            sharing.remove(ally);
                            recipients.add(ally);
                        }
                    }
                }
                case 9 -> {
                    for (Player target : List.copyOf(recipients)) {
                        if (closing) return;
                        if (!eligible(this, target)) drop(target);
                    }
                    var gate1814 = BloodGate.LightBarrier_advance_gate6.observe(closing);
                    if (gate1814.probe == 2) gate1814 = gate1814.observe(recipients.contains(player));
                    if (gate1814.accept()) { remove(); return; }
                }
                case 10 -> {
                    int[] levels = new int[GRANTS.size()];
                    BloodRules.lumen_grants(recipients.size(), config.getInt(PATH + "CompanionLevelCap", BloodTuning.Read_LightBarrier_CompanionLevelCap),
                            config.getInt(PATH + "EffectLevel", BloodTuning.Read_LightBarrier_EffectLevel),
                            config.getInt(PATH + "ResistanceLevel", BloodTuning.Read_LightBarrier_ResistanceLevel), levels);
                    for (Player target : List.copyOf(recipients)) {
                        for (int i = 0; i < GRANTS.size(); i++) {
                            var gate1815 = BloodGate.LightBarrier_advance_gate7.observe(closing);
                            if (gate1815.probe == 2) gate1815 = gate1815.observe(recipients.contains(target));
                            if (gate1815.probe == 3) gate1815 = gate1815.observe(eligible(this, target));
                            if (gate1815.accept()) break;
                            if (levels[i] < 0) SpiritBuffs.release(target, this, GRANTS.get(i));
                            else SpiritBuffs.maintain(target, this, GRANTS.get(i), levels[i]);
                        }
                    }
                }
                case 11, 12 -> {
                    var decision880 = BloodGate.LightBarrier_advance_decision2.observe(closing);
                    if (decision880.probe == 2) decision880 = decision880.observe(config.getBoolean(PATH + "DarkField", BloodTuning.Read_LightBarrier_DarkField));
                    if (decision880.accept()) return;
                    Location at = player.getLocation();
                    double[] pulse = new double[4];
                    BloodRules.finalcoronas_pulse(age, begun, rawSetting("FieldRadius", BloodTuning.Rule_LightBarrier_rawSetting_FieldRadius_Default), rawSetting("Damage", BloodTuning.Rule_LightBarrier_rawSetting_Damage_Default), rawSetting("Repel", BloodTuning.Rule_LightBarrier_rawSetting_Repel_Default), pulse);
                    field(this, at.add(0, pulse[3], 0), pulse[0], pulse[1], pulse[2], op == 12);
                }
            }
        }
    }

    private void lockNearby(double radius) {
        Location center = player.getLocation();
        var group = new java.util.ArrayList<Player>();
        group.add(player);
        var players = List.copyOf(world.getPlayers());
        if (!players.isEmpty()) {
            double[] distances = new double[players.size()];
            int[] order = new int[players.size()];
            for (int i = 0; i < players.size(); i++) {
                Player other = players.get(i);
                distances[i] = other == player || locking.contains(other) ? -1 : other.getLocation().distanceSquared(center);
            }
            int count = BloodRules.lumen_lock(radius, distances, order);
            for (int i = 0; i < count; i++) group.add(players.get(order[i]));
        }
        locking.addAll(group);
        try {
            long now = System.currentTimeMillis();
            long until = BloodRules.lumen_deadline(now, cooldown);
            for (Player nearby : group) {
                var other = getAbility(nearby, LightBarrier.class);
                var effectGate322 = BloodGate.LightBarrier_lockNearby_effect1.observe(other != null);
                if (effectGate322.probe == 2) effectGate322 = effectGate322.observe(other != this);
                if (effectGate322.probe == 3) effectGate322 = effectGate322.observe(other.committed);
                if (effectGate322.accept()) other.remove();
                var profile = BendingPlayer.getBendingPlayer(nearby);
                var gate1816 = BloodGate.LightBarrier_lockNearby_gate1.observe(profile != null);
                if (gate1816.probe == 2) gate1816 = gate1816.observe(profile.getPlayer() == nearby);
                if (gate1816.probe == 3) gate1816 = gate1816.observe(profile.getCooldown(getName()) < until);
                if (gate1816.accept()) {
                    profile.addCooldown(getName(), until - System.currentTimeMillis());
                }
            }
        } finally {
            locking.removeAll(group);
        }
    }

    private static double rawSetting(String key, double fallback) {
        return SpiritModule.getConfig().getDouble(PATH + key, fallback);
    }

    /** Disconnect, death and world changes can also end a grant from someone else's barrier. */
    public static void unshare(Player target) {
        for (LightBarrier barrier : List.copyOf(getAbilities(LightBarrier.class))) {
            if (barrier.player != target) barrier.drop(target);
        }
    }

    private void drop(Player target) {
        sharing.remove(target);
        if (!recipients.remove(target)) return;
        for (var type : GRANTS) SpiritBuffs.release(target, this, type);
    }

    @Override public void remove() {
        if (closing) return;
        closing = true;
        sharing.clear();
        try {
            plates.close();
            for (Player target : List.copyOf(recipients)) drop(target);
        } finally {
            super.remove();
        }
    }

    public static final class DamageListener implements Listener {
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onAbilityDamage(AbilityDamageEntityEvent event) {
            var gate1817 = BloodGate.LightBarrier_onAbilityDamage_gate1.observe(event.getAbility().getElement() != SpiritElement.LIGHT);
            if (gate1817.probe == 2) gate1817 = gate1817.observe(event.getAbility() instanceof LightBarrier);
            if (gate1817.probe == 3) gate1817 = gate1817.observe(event.getSource() == null);
            if (gate1817.probe == 4) gate1817 = gate1817.observe(event.getDamage() <= 0);
            if (gate1817.accept()) return;
            Player source = event.getSource();
            double multiplier = 1;
            for (LightBarrier barrier : List.copyOf(getAbilities(LightBarrier.class))) {
                var gate1818 = BloodGate.LightBarrier_onAbilityDamage_gate2.observe(barrier.committed);
                if (gate1818.probe == 2) gate1818 = gate1818.observe(barrier.closing);
                if (gate1818.probe == 3) gate1818 = gate1818.observe(barrier.recipients.contains(source));
                if (gate1818.probe == 4) gate1818 = gate1818.observe(barrier.player.getWorld() == barrier.world);
                if (gate1818.probe == 5) gate1818 = gate1818.observe(eligible(barrier, barrier.player));
                if (gate1818.probe == 6) gate1818 = gate1818.observe(eligible(barrier, source));
                if (gate1818.accept()) {
                    int company = 0;
                    for (Player companion : List.copyOf(barrier.recipients)) {
                        var liveBranch561 = BloodGate.LightBarrier_onAbilityDamage_branch1.observe(companion != barrier.player);
                        if (liveBranch561.probe == 2) liveBranch561 = liveBranch561.observe(eligible(barrier, companion));
                        if (liveBranch561.accept()) company++;
                    }
                    var gate1819 = BloodGate.LightBarrier_onAbilityDamage_gate3.observe(barrier.closing);
                    if (gate1819.probe == 2) gate1819 = gate1819.observe(barrier.recipients.contains(source));
                    if (gate1819.accept()) continue;
                    multiplier = BloodRules.lumen_multiplier(multiplier, rawSetting("DamageMultiplier", BloodTuning.Rule_LightBarrier_rawSetting_DamageMultiplier_Default),
                            rawSetting("CompanionDamageCap", BloodTuning.Rule_LightBarrier_rawSetting_CompanionDamageCap_Default), company, rawSetting("CompanionDamageStep", BloodTuning.Rule_LightBarrier_rawSetting_CompanionDamageStep_Default));
                }
            }
            // The native damage attribute is capped after applying all eligible providers.
            var liveBranch562 = BloodGate.LightBarrier_onAbilityDamage_branch2.observe(multiplier > 1);
            if (liveBranch562.probe == 2) liveBranch562 = liveBranch562.observe(Double.isFinite(event.getDamage()));
            if (liveBranch562.accept())
                event.setDamage(BloodRules.lumen_scaled_damage(multiplier, event.getDamage()));
        }
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player.getLocation(); }
    @Override public String getName() { return "LightBarrier"; }
    @Override public String getAbilityType() { return SpiritAbility.DEFENSE; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.LightBarrier.isSneakAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.LightBarrier.isExplosiveAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.LightBarrier.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.LightBarrier.isIgniteAbility; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_LightBarrier_Enabled); }
    @Override public String getDescription() { return "Share protective and mobility effects with nearby Spirits and strengthen their Light Spirit damage. A defensive aura repels nearby monsters and hostile Dark Spirits."; }
    @Override public String getInstructions() { return "Hold sneak to charge, then release near ally Spirits to share the barrier. The first release cancels nearby LightBarrier charges and starts everyone's cooldown. The barrier follows you."; }
}
