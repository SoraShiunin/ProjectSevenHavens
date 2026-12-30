package com.projectsevenhavens.airbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import com.projectsevenhavens.ability.SpiritualAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritRelocation;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.wilds.Wilds;

/** The player explores freely while a vulnerable, immovable mannequin stays at the projection point. */
public final class SpiritScout extends SpiritualAbility {
    private static final Map<UUID, SpiritScout> BODIES = new HashMap<>();
    private final SpiritualCharge wisps = new SpiritualCharge();
    private final List<Mob> attackers = new ArrayList<>();
    private final Set<UUID> viewers = new HashSet<>();
    private Location anchor, last;
    private Mannequin body;
    private ScoutReturn original;
    private int charge, duration;
    private double range;
    private long projectedAt = -1;
    private long lastWisp = -1;
    private boolean released, ending, closing;

    public SpiritScout(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            anchor = player.getLocation();
            double[] profile = {
                    Wilds.number(this, "range", BloodTuning.Wilds_SpiritScout_Range),
                    Wilds.ticks(this, "charge", BloodTuning.Wilds_SpiritScout_Charge),
                    Wilds.ticks(this, "duration", BloodTuning.Wilds_SpiritScout_Duration)
            };
            BloodRules.animal_profile(BloodRules.ANIMAL_OP_SCOUT, profile);
            range = profile[0];
            charge = (int) profile[1];
            duration = (int) profile[2];
            var gate288 = BloodGate.SpiritScout_SpiritScout_gate1.observe(stationary());
            if (gate288.probe == 2) gate288 = gate288.observe(ScoutReturn.capture(player) != null);
            if (gate288.accept()) {
                start(false);
                if (CastChecks.active(this)) ChatUtil.castStarted(this);
            }
        });
    }

    private boolean stationary() {
        var decision179 = BloodGate.SpiritScout_stationary_decision1.observe(player.getWorld() == anchor.getWorld());
        if (decision179.probe == 2) decision179 = decision179.observe(BloodRules.gusts_anchor(player.hasMetadata("NPC"), player.isOnGround(), player.isInsideVehicle(), !player.getPassengers().isEmpty(), player.isSleeping(), player.isHandRaised(), player.getLocation().distanceSquared(anchor)));
        if (decision179.probe == 3) decision179 = decision179.observe(MultiAbilityManager.hasMultiAbilityBound(player));
        if (decision179.probe == 4) decision179 = decision179.observe(CastChecks.permitted(this, player.getLocation()));
        return decision179.accept();
    }

    static SpiritScout body(Entity entity) {
        return entity instanceof Mannequin ? BODIES.get(entity.getUniqueId()) : null;
    }

    int state(boolean pending) {
        return BloodRules.animal_scout_state(original != null, isRemoved(), projectedAt, ending, pending);
    }

    boolean projecting() { return (state(false) & BloodRules.ANIMAL_OP_PROJECTING) != 0; }

    boolean exploring() { return (state(false) & BloodRules.ANIMAL_OP_EXPLORING) != 0; }

    void interrupt() { ending = true; }

    /** In spectator mode the raw sneak input can arrive without a Bukkit toggle event. */
    void sneak(boolean down) {
        switch (BloodRules.gusts_scout_press(down, projecting(), released, exploring())) {
            case -1 -> remove();
            case 1 -> released = true;
            case 2 -> ending = true;
        }
    }

    private void dress(Mannequin shell) {
        shell.setPersistent(false);
        shell.setImmovable(true);
        shell.setCanPickupItems(false);
        shell.setMainHand(player.getMainHand());
        shell.setPlayerProfile(player.getPlayerProfile());
        shell.setHideDescription(true);
        shell.setCustomName(player.getName());
        shell.setCustomNameVisible(true);
        shell.setInvulnerable(player.getGameMode() == GameMode.CREATIVE || player.isInvulnerable());
        shell.addScoreboardTag("wilds:no-rewards");
        var maximum = shell.getAttribute(Attribute.MAX_HEALTH);
        var source = player.getAttribute(Attribute.MAX_HEALTH);
        if (maximum != null && source != null) {
            maximum.setBaseValue(source.getValue());
            shell.setHealth(Math.min(maximum.getValue(), player.getHealth()));
        }
    }

    private static final class Outfit {
        static final int[] ROUTE = new int[22];
        static final int START = BloodRules.windwalk_outfit(ROUTE);
        static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND };
    }

    // Present the equipment to each new observer without ever making a second obtainable item.
    private void equipment() {
        Set<Player> tracking = body.getTrackedBy();
        var current = new HashSet<UUID>();
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        for (Player viewer : tracking) {
            current.add(viewer.getUniqueId());
            int op = Outfit.START;
            while (op > 0) {
                boolean result = switch (op) {
                    case 1 -> viewers.add(viewer.getUniqueId());
                    case 2, 9 -> items.isEmpty();
                    case 3, 4, 5, 6, 7, 8 -> {
                        EquipmentSlot slot = Outfit.SLOTS[op - 3];
                        ItemStack item = player.getInventory().getItem(slot);
                        var effectGate43 = BloodGate.SpiritScout_equipment_effect1.observe(item != null);
                        if (effectGate43.probe == 2) effectGate43 = effectGate43.observe(item.getType().isAir());
                        if (effectGate43.accept()) items.put(slot, item);
                        yield true;
                    }
                    case 10 -> { viewer.sendEquipmentChange(body, items); yield true; }
                    default -> throw new IllegalStateException("Unknown projection equipment step");
                };
                op = Outfit.ROUTE[op * 2 + (result ? 1 : 0)];
            }
        }
        viewers.retainAll(current);
    }

    private boolean bodyIntact() {
        boolean valid = body != null && body.isValid();
        var decision180 = BloodGate.SpiritScout_bodyIntact_decision1.observe(valid);
        if (decision180.probe == 2) decision180 = decision180.observe(body.isDead());
        boolean dead = decision180.accept();
        var decision181 = BloodGate.SpiritScout_bodyIntact_decision2.observe(valid);
        if (decision181.probe == 2) decision181 = decision181.observe(dead);
        if (decision181.probe == 3) decision181 = decision181.observe(body.getWorld() == anchor.getWorld());
        boolean same = decision181.accept();
        return BloodRules.animal_body(valid, dead, same, same ? body.getLocation().distanceSquared(anchor) : 0)
                && CastChecks.permitted(this, anchor);
    }

    private boolean project() {
        wisps.clear();
        player.closeInventory();
        var gate289 = BloodGate.SpiritScout_project_gate1.observe(CastChecks.active(this));
        if (gate289.probe == 2) gate289 = gate289.observe(stationary());
        if (gate289.probe == 3) gate289 = gate289.observe(bPlayer.canBend(this));
        if (gate289.accept()) return false;
        anchor = player.getLocation();
        var gate290 = BloodGate.SpiritScout_project_gate2.observe(SpiritRelocation.canOccupy(this, player, anchor));
        if (gate290.probe == 2) gate290 = gate290.observe(CastChecks.active(this));
        if (gate290.accept()) return false;
        var shell = player.getWorld().spawn(anchor, Mannequin.class, this::dress);
        if (isRemoved()) { shell.remove(); return false; }
        body = shell;
        BODIES.put(body.getUniqueId(), this);
        var decision182 = BloodGate.SpiritScout_project_decision1.observe(bodyIntact());
        if (decision182.probe == 2) decision182 = decision182.observe(stationary());
        if (decision182.probe == 3) decision182 = decision182.observe(BloodRules.animal_home(true, player.getLocation().distanceSquared(anchor), false));
        if (decision182.probe == 4) decision182 = decision182.observe(player.isSneaking());
        if (decision182.probe == 5) decision182 = decision182.observe(bPlayer.canBend(this));
        if (decision182.probe == 6) decision182 = decision182.observe(CastChecks.active(this));
        if (decision182.accept()) return false;
        int action = BloodRules.animal_project(BloodRules.ANIMAL_OP_ACTIVATE,
                Stamina.canAffordActivation(player, this), false);
        if (action == BloodRules.ANIMAL_OP_EXHAUST) {
            Stamina.spend(this, false); // Trigger normal exhaustion feedback before changing mode.
            return false;
        }
        ScoutReturn state = ScoutReturn.capture(player);
        action = BloodRules.animal_project(action, state != null, false);
        if (action != BloodRules.ANIMAL_OP_ENTER) return false;
        original = state;
        try {
            action = BloodRules.animal_project(action, state.enter(player) && CastChecks.active(this) && bodyIntact(), false);
            if (action != BloodRules.ANIMAL_OP_PAY) return false;
            if (BloodRules.animal_project(action, Stamina.spend(this, false), isRemoved())
                    != BloodRules.ANIMAL_OP_START) return false;
        } finally {
            // A mode-change listener may have removed this instance before the change itself took effect.
            if (isRemoved()) ScoutReturn.restore(player, state);
        }
        projectedAt = getRunningTicks();
        last = anchor.clone();
        for (var nearby : body.getNearbyEntities(16, 16, 16)) {
            if (nearby instanceof Mob mob) {
                var liveBranch60 = BloodGate.SpiritScout_project_branch1.observe(mob.getTarget() == player);
                if (liveBranch60.probe == 2) liveBranch60 = liveBranch60.observe(CastChecks.permitted(this, mob.getLocation()));
                if (liveBranch60.accept()) {
                attackers.add(mob);
                mob.setTarget(body);
            }
            }
            if (isRemoved()) return false;
        }
        equipment();
        return true;
    }

    /** The spirit can pass through terrain, but not a protected, unloaded or out-of-range location. */
    boolean travel(Location from, Location to) {
        boolean exploring = exploring();
        var gate291 = BloodGate.SpiritScout_travel_gate1.observe(exploring);
        if (gate291.probe == 2) gate291 = gate291.observe(from == null);
        if (gate291.probe == 3) gate291 = gate291.observe(to == null);
        if (gate291.probe == 4) gate291 = gate291.observe(from.getWorld() != anchor.getWorld());
        if (gate291.probe == 5) gate291 = gate291.observe(to.getWorld() != anchor.getWorld());
        if (gate291.accept()) return false;
        double[] delta = new double[3];
        if (!BloodRules.animal_travel(exploring, to.distanceSquared(anchor), range, from.getX(), from.getY(),
                from.getZ(), to.getX(), to.getY(), to.getZ(), delta)) return false;
        var motion = new org.bukkit.util.Vector(delta[0], delta[1], delta[2]);
        var decision183 = BloodGate.SpiritScout_travel_decision1.observe(AirMovementRoute.permitted(this, from, motion));
        if (decision183.probe == 2) decision183 = decision183.observe(AirMovementRoute.permitted(this, from.clone().add(0, player.getEyeHeight(), 0), motion));
        if (decision183.probe == 3) decision183 = decision183.observe(isRemoved());
        return decision183.accept();
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (!projecting()) {
            boolean held = player.isSneaking();
            var decision184 = BloodGate.SpiritScout_progress_decision1.observe(held);
            if (decision184.probe == 2) decision184 = decision184.observe(CastChecks.maintain(this, true));
            if (decision184.probe == 3) decision184 = decision184.observe(stationary());
            boolean valid = decision184.accept();
            double[] pose = new double[5];
            int stage = BloodRules.animal_focus(BloodRules.ANIMAL_OP_SCOUT, held, valid, age, charge, 0, 0, pose);
            if (stage == BloodRules.ANIMAL_OP_ABORT) { remove(); return; }
            if ((stage & BloodRules.ANIMAL_OP_MARK) != 0) {
                var point = anchor.clone().add(Math.cos(pose[3]) * .5, pose[4], Math.sin(pose[3]) * .5);
                player.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
            }
            if ((stage & BloodRules.ANIMAL_OP_CHARGE) != 0) {
                wisps.show(this, player.getEyeLocation(), anchor.clone().add(0, pose[1], 0), pose[2], pose[0]);
            } else if (!project()) remove();
            return;
        }
        Location at = player.getLocation();
        boolean spectator = player.getGameMode() == GameMode.SPECTATOR;
        int phase = BloodRules.gusts_scout_tick(age, projectedAt, duration, ending, spectator,
                spectator && player.getSpectatorTarget() != null);
        var gate292 = BloodGate.SpiritScout_progress_gate1.observe(phase < 0);
        if (gate292.probe == 2) gate292 = gate292.observe(bodyIntact());
        if (gate292.probe == 3) gate292 = gate292.observe(CastChecks.maintain(this, false));
        if (gate292.probe == 4) gate292 = gate292.observe(travel(last, at));
        if (gate292.accept()) { remove(); return; }
        last = at;
        warnAtLimit(at, age);
        if (phase == 1) equipment();
    }

    private void warnAtLimit(Location at, long age) {
        int warning = BloodRules.wind_scout_warning(at.distance(anchor), range, age, lastWisp);
        if (warning < 0) { lastWisp = -1; return; }
        if (warning == 0) return;
        var effectGate44 = BloodGate.SpiritScout_warnAtLimit_effect1.observe(warning == 2);
        if (effectGate44.probe == 2) effectGate44 = effectGate44.observe(getConfig().getBoolean("Properties.Air.PlaySound"));
        if (effectGate44.accept())
            player.playSound(at, Sound.BLOCK_NOTE_BLOCK_CHIME, .25f, 1.6f);
        lastWisp = age;
        Location eye = player.getEyeLocation();
        var view = eye.getDirection();
        double[] line = {view.getX(), view.getY(), view.getZ(), 0, 0, 0};
        double clearance = BloodRules.animal_compass(anchor.getX(), anchor.getY(), anchor.getZ(),
                eye.getX(), eye.getY(), eye.getZ(), line);
        var offset = new org.bukkit.util.Vector(line[0], line[1], line[2]);
        if (!AirMovementRoute.clear(this, eye, offset, clearance)) return;
        Location wisp = eye.clone().add(offset);
        player.spawnParticle(Particle.CLOUD, wisp, 0, line[3], line[4], line[5], .055);
    }

    @Override public void remove() {
        int[] plan = new int[24];
        int op = BloodRules.windwalk_close(isRemoved(), closing, projectedAt, plan);
        if (op == 0) return;
        closing = true;
        ending = true;
        wisps.clear();
        if (body != null) BODIES.remove(body.getUniqueId(), this);
        try {
            java.util.Iterator<Mob> snapshot = null;
            Mob mob = null;
            while (op > 0) {
                boolean result = switch (op) {
                    case 1 -> original != null;
                    case 2 -> { ScoutReturn.restore(player, original); yield true; }
                    case 3 -> {
                        if (snapshot == null) snapshot = List.copyOf(attackers).iterator();
                        yield snapshot.hasNext();
                    }
                    case 4 -> (mob = snapshot.next()).isValid();
                    case 5 -> mob.getTarget() == body;
                    case 6 -> player.isOnline();
                    case 7 -> player.isDead();
                    case 8 -> player.getWorld() == mob.getWorld();
                    case 9 -> player.getGameMode() == GameMode.SPECTATOR;
                    case 10 -> { mob.setTarget(player); yield true; }
                    case 11 -> { mob.setTarget(null); yield true; }
                    default -> throw new IllegalStateException("Unknown projection return step");
                };
                op = plan[op * 2 + (result ? 1 : 0)];
            }
        } finally {
            if (body != null) body.remove();
            super.remove();
        }
        if (plan[0] != 0) bPlayer.addCooldown(this);
    }

    @Override public String getName() { return "SpiritScout"; }
    @Override public Location getLocation() { return anchor == null ? null : anchor.clone(); }
    @Override public long getCooldown() { return Wilds.cooldown(this, com.projectsevenhavens.util.BloodCatalog.SpiritScout.getCooldown); }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritScout.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritScout.isHarmlessAbility; }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.SpiritScout.isCollidable; }
    @Override public boolean consumesSustainedStamina() { return BloodGate.SpiritScout_consumesSustainedStamina.observe(exploring()).accept(); }
}
