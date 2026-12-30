package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.util.ProjectileContact;

/** The registered Wilds OriginalShackle: a through-cover tendril with a short foot restraint. */
public class Shackle extends DarkAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final DisplayMotion.Path cordPath = new DisplayMotion.Path(33), coilPath = new DisplayMotion.Path(19);
    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private static final String CONFIG = "Abilities.Spirits.DarkSpirit.Shackle.";
    private static final Map<UUID, Shackle> RESTRAINTS = new HashMap<>();

    private LivingEntity target;
    private Location location, origin;
    private Vector direction;
    @Attribute(Attribute.RADIUS) private double radius;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.DURATION) private long duration;
    private long captured;
    private boolean closing;

    private final List<BlockDisplay> strand = new ArrayList<>();
    private final List<BlockDisplay> coil = new ArrayList<>();
    private double entryAngle;
    private int wrapTicks;
    private final double[] tether = new double[16], knots = new double[96], tip = new double[7];
    private final double[] spring = new double[6];
    private final double[] joints = new double[66];
    private final double[] segmentPlan = new double[13];
    private int flightSteps;

    public Shackle(Player player) {
        super(player);
        var decision856 = BloodGate.Shackle_Shackle_decision1.observe(bPlayer == null);
        if (decision856.probe == 2) decision856 = decision856.observe(bPlayer.canBend(this));
        if (decision856.probe == 3) decision856 = decision856.observe(hasAbility(player, Shackle.class));
        if (decision856.probe == 4) decision856 = decision856.observe(BloodTuning.Quota_ShackleCasts.admit(getAbilities(Shackle.class).size()));
        if (decision856.accept()) return;
        var cfg = SpiritModule.getConfig();
        long[] times = {cfg.getLong(CONFIG + "Cooldown", BloodTuning.Read_Shackle_Cooldown), 0};
        long millis = cfg.getLong(CONFIG + "Duration", BloodTuning.Read_Shackle_Duration);
        range = cfg.getDouble(CONFIG + "Range", BloodTuning.Read_Shackle_Range);
        radius = cfg.getDouble(CONFIG + "Radius", BloodTuning.Read_Shackle_Radius);
        boolean valid = BloodRules.demon_restraint(millis, range, radius, times);
        cooldown = times[0];
        duration = times[1];
        if (!valid) return;
        tether[3] = 1;
        origin = player.getLocation().add(0, 1, 0);
        location = origin.clone();
        direction = GeneralMethods.getBendingPosition(player).getDirection().normalize();
        if (DarkInputs.begin(this, 256)) {
            player.getWorld().playSound(origin, Sound.ENTITY_ENDER_EYE_DEATH, 1, .5f);
        }
    }

    private boolean casterValid() {
        var policy = BloodGate.Shackle_casterValid;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> binding.valid(this);
                case 2 -> player.isOnline();
                case 3 -> player.isDead();
                case 4 -> player.getWorld() == origin.getWorld();
                case 5 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 6 -> GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean eligible(LivingEntity victim, Location at) {
        return at != null && at.getWorld() == player.getWorld() && !victim.isInsideVehicle()
                && !victim.hasMetadata("BendingImmunity") && !victim.hasMetadata("BendingMovementImmunity")
                && !MovementHandler.isStopped(victim)
                && (!(victim instanceof Player p) || p.isOnline() && p.getGameMode() != GameMode.CREATIVE
                        && p.getGameMode() != GameMode.SPECTATOR)
                && DarkInputs.opponent(this, victim)
                && !GeneralMethods.isRegionProtectedFromBuild(this, at);
    }

    @Override public void progress() {
        int phase = casterValid() ? BloodRules.shadow_shackle(getRunningTicks(), target != null, captured, duration) : 0;
        if (phase == 0) { remove(); return; }
        if (phase == 1) { advance(); return; }
        Location at = target.getLocation();
        var gate1725 = BloodGate.Shackle_progress_gate1.observe(phase == 3);
        if (gate1725.probe == 2) gate1725 = gate1725.observe(activeAt(at));
        if (gate1725.accept()) {
            var effectGate301 = BloodGate.Shackle_progress_effect1.observe(phase == 3);
            if (effectGate301.probe == 2) effectGate301 = effectGate301.observe(insideWindow());
            if (effectGate301.probe == 3) effectGate301 = effectGate301.observe(target.isValid());
            if (effectGate301.probe == 4) effectGate301 = effectGate301.observe(at.getWorld() == player.getWorld());
            if (effectGate301.accept())
                at.getWorld().playSound(at, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, .5f, 1.5f);
            remove();
            return;
        }
        Vector velocity = target.getVelocity();
        double[] limit = new double[1];
        if (BloodRules.malice_velocity(velocity.getX(), velocity.getY(), velocity.getZ(), limit)) {
            GeneralMethods.trySetVelocity(this, target, new Vector(0, limit[0], 0),
                    (affected, actual) -> affected == target
                            && BloodRules.demon_velocity(actual.getX(), actual.getY(), actual.getZ(), limit[0])
                            && !closing && activeAt(target.getLocation()) && !closing);
        }
        if (closing) return;
        drawTether(at, true);
    }

    private long durationTicks() { return BloodRules.shadow_duration(duration); }

    private boolean insideWindow() {
        return BloodRules.finalmalady_window(getRunningTicks(), captured, duration, tip);
    }

    private boolean activeAt(Location at) {
        var policy = BloodGate.Shackle_activeAt;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> target != null;
                case 2 -> isStarted();
                case 3 -> isRemoved();
                case 4 -> insideWindow();
                case 5 -> RESTRAINTS.get(target.getUniqueId()) == this;
                case 6 -> casterValid();
                case 7 -> eligible(target, at);
                case 8 -> !closing && player.getWorld() == at.getWorld()
                        && player.getLocation().distanceSquared(at) <= tip[6];
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void advance() {
        Location previous = location.clone();
        boolean moving = BloodRules.finalmalady_tip(location.getX(), location.getY(), location.getZ(),
                direction.getX(), direction.getY(), direction.getZ(), origin.getX(), origin.getY(), origin.getZ(),
                range, flightSteps, Math.toRadians(1), Math.PI, tip);
        location.setX(tip[0]);
        location.setY(tip[1]);
        location.setZ(tip[2]);
        var gate1726 = BloodGate.Shackle_advance_gate1.observe(moving);
        if (gate1726.probe == 2) gate1726 = gate1726.observe(com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, location));
        if (gate1726.probe == 3) gate1726 = gate1726.observe(AirShield.blocksAttack(this, previous, location));
        if (gate1726.probe == 4) gate1726 = gate1726.observe(Shelter.blocksAttack(this, location));
        if (gate1726.accept()) { remove(); return; }
        if (closing) return;
        // Keep the original expanding contact radius independent of the rope rendering.
        int contact = BloodRules.demon_capture(flightSteps, RESTRAINTS.size(), radius, tip);
        flightSteps = (int) tip[4];
        // Resolve contact before publishing the frame. Otherwise the flying tip can spawn
        // past the victim, only to be deleted by the wrapping path in the very same tick.
        if (contact == 1) {
            target = ProjectileContact.between(this, previous, location, tip[3]).stream()
                    .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                    .filter(living -> !RESTRAINTS.containsKey(living.getUniqueId()) && eligible(living, living.getLocation()))
                    .findFirst().orElse(null);
        }
        if (closing) return;
        var gate1727 = BloodGate.Shackle_advance_gate2.observe(target == null);
        if (gate1727.probe == 2) gate1727 = gate1727.observe(RESTRAINTS.size() >= (int) tip[5]);
        if (gate1727.probe == 3) gate1727 = gate1727.observe(RESTRAINTS.putIfAbsent(target.getUniqueId(), this) != null);
        if (gate1727.accept()) {
            target = null;
            drawTether(location, false);
            return;
        }
        captured = getRunningTicks();
        Vector incoming = origin.toVector().subtract(target.getBoundingBox().getCenter());
        entryAngle = Math.atan2(incoming.getZ(), incoming.getX());
        drawTether(target.getLocation(), true);
    }

    public static final class RestraintListener implements Listener {
        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onMove(PlayerMoveEvent event) {
            var gate1728 = BloodGate.Shackle_onMove_gate1.observe(event instanceof PlayerTeleportEvent);
            if (gate1728.probe == 2) gate1728 = gate1728.observe(event.getTo() == null);
            if (gate1728.accept()) return;
            Shackle effect = RESTRAINTS.get(event.getPlayer().getUniqueId());
            if (effect == null) return;
            Location from = event.getFrom(), to = event.getTo();
            var gate1729 = BloodGate.Shackle_onMove_gate2.observe(from.getWorld() != to.getWorld());
            if (gate1729.probe == 2) gate1729 = gate1729.observe(effect.activeAt(to));
            if (gate1729.accept()) { effect.remove(); return; }
            double[] adjusted = new double[3];
            if (BloodRules.malice_restraint(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), adjusted))
                event.setTo(new Location(from.getWorld(), adjusted[0], adjusted[1], adjusted[2], to.getYaw(), to.getPitch()));
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void playerTeleport(PlayerTeleportEvent event) { release(event.getPlayer()); }
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void entityTeleport(EntityTeleportEvent event) { release(event.getEntity()); }
        @EventHandler(priority = EventPriority.MONITOR)
        public void playerQuit(PlayerQuitEvent event) { release(event.getPlayer()); }

        private void release(Entity entity) {
            Shackle effect = RESTRAINTS.get(entity.getUniqueId());
            if (effect != null) effect.remove();
        }
    }
    private void drawTether(Location end, boolean captured) {
        Location body = DisplayOrigin.body(player);
        int pieces = BloodRules.shadow_tether(getRunningTicks(), captured, captured ? target.getHeight() : 0,
                captured ? target.getWidth() : 0, Math.cos(entryAngle), Math.sin(entryAngle),
                body.getX(), body.getY(), body.getZ(), end.getX(), end.getY(), end.getZ(), tether, spring, joints);
        for (int i = 0; i + 1 < pieces; i++) {
            knots[i * 3] = Math.sin(Math.PI * joints[2 + 2 * i]);
            knots[i * 3 + 1] = Math.sin(joints[3 + 2 * i]);
            knots[i * 3 + 2] = Math.cos(joints[3 + 2 * i]);
        }
        BloodRules.shadow_knots(pieces, tether, spring, joints, knots);
        cordPath.put(0, body);
        for (int i = 0; i < pieces; i++) {
            Location next = body.clone();
            next.setX(knots[3 * i]);
            next.setY(knots[3 * i + 1]);
            next.setZ(knots[3 * i + 2]);
            cordPath.put(i + 1, next);
        }
        double height = tether[7], width = tether[8];
        Location base = end.clone();
        base.setY(tether[9]);
        Location entry = base.clone();
        entry.setX(tether[10]);
        entry.setY(tether[11]);
        entry.setZ(tether[12]);
        var decision857 = BloodGate.Shackle_drawTether_decision1.observe(captured);
        if (decision857.probe == 2) decision857 = decision857.observe(wrapTicks == 0);
        boolean attaching = decision857.accept();
        drawPath(strand, cordPath, pieces, .12f, attaching);
        if (closing) return;
        if (!captured) return;
        int turns = BloodRules.malice_wrap(wrapTicks++, entryAngle, height, Math.PI, joints);
        coilPath.put(0, entry);
        for (int i = 0; i < turns; i++) {
            double angle = joints[2 * i];
            knots[3 * i] = Math.cos(angle);
            knots[3 * i + 2] = Math.sin(angle);
        }
        turns = BloodRules.demon_coil(base.getX(), base.getY(), base.getZ(), width, turns, joints, knots);
        for (int i = 0; i < turns; i++) {
            Location next = base.clone();
            next.setX(knots[3 * i]);
            next.setY(knots[3 * i + 1]);
            next.setZ(knots[3 * i + 2]);
            coilPath.put(i + 1, next);
        }
        drawPath(coil, coilPath, turns, .075f, attaching);
    }

    private void drawPath(List<BlockDisplay> pool, DisplayMotion.Path path, int pieces, float width, boolean attaching) {
        int sample = BloodRules.bindspirit_path(displayMotion.due(), attaching, pieces, pool.size(), segmentPlan);
        var decision858 = BloodGate.Shackle_drawPath_decision1.observe(sample != 0);
        if (decision858.probe == 2) decision858 = decision858.observe(path.draw(sample, attaching));
        boolean draw = decision858.accept();
        // A growing cord can add a link between motion samples. Start it at the visible
        // end of the last short link, not at the next full-length knot.
        var liveBranch550 = BloodGate.Shackle_drawPath_branch1.observe(draw);
        if (liveBranch550.probe == 2) liveBranch550 = liveBranch550.observe(segmentPlan[0] != 0);
        if (liveBranch550.accept()) {
            BlockDisplay last = pool.getLast();
            Location end = last.getLocation();
            end.add(end.getDirection().multiply(last.getTransformation().getScale().z() - segmentPlan[1]));
            var liveBranch551 = BloodGate.Shackle_drawPath_branch2.observe(end.getWorld() == path.at(pool.size()).getWorld());
            if (liveBranch551.probe == 2) liveBranch551 = liveBranch551.observe(end.distanceSquared(path.at(pool.size())) < segmentPlan[2]);
            if (liveBranch551.accept()) path.put(pool.size(), end);
        }
        for (int i = 0; i < pieces && !closing; i++)
            segment(pool, i, path.at(i), path.at(i + 1), width, path, draw);
        while (pool.size() > pieces) pool.removeLast().remove();
    }

    private void segment(java.util.List<org.bukkit.entity.BlockDisplay> pool, int i, Location from, Location to,
                         float width, DisplayMotion.Path path, boolean draw) {
        var decision859 = BloodGate.Shackle_segment_decision1.observe(closing);
        if (decision859.probe == 2) decision859 = decision859.observe(BloodRules.bindspirit_span(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), segmentPlan));
        if (decision859.accept()) return;
        Vector span = new Vector(segmentPlan[9], segmentPlan[10], segmentPlan[11]);
        float offset = (float) segmentPlan[3] * width;
        float depth = (float) segmentPlan[12];
        var gate1730 = BloodGate.Shackle_segment_gate1.observe(com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, from));
        if (gate1730.probe == 2) gate1730 = gate1730.observe(com.projectsevenhavens.spirit.utilities.SpiritRelocation.allowed(this, to));
        if (gate1730.accept()) {
            while (pool.size() > i) pool.removeLast().remove();
            return;
        }
        Location anchor = from.clone().setDirection(span);
        // The relocation hooks can shrink the live pool. Consult the current
        // gap / new / quiet / redraw entry only after both hooks return.
        int action = (int) segmentPlan[pool.size() < i ? 5 : pool.size() == i ? 6 : draw ? 8 : 7];
        if (action == 0) return;
        if (action == 1) {
            var link = DisplaySpawn.pending(anchor);
            if (closing) { link.remove(); return; }
            link.setPersistent(false);
            DisplayMotion.smooth(link);
            link.setBlock(SpiritPalette.DARK.segment(i).createBlockData());
            link.setBrightness(SpiritPalette.DARK.brightness);
            pool.add(link);
        }
        var link = pool.get(i);
        path.interpolate(link);
        link.teleport(anchor);
        if (closing) return;
        DisplayMotion.transform(link, new org.bukkit.util.Transformation(new org.joml.Vector3f(offset, offset, 0),
                new org.joml.Quaternionf(), new org.joml.Vector3f(width, width, depth),
                new org.joml.Quaternionf()));
    }
    @Override public void remove() {
        var gate1731 = BloodGate.Shackle_remove_gate1.observe(isRemoved());
        if (gate1731.probe == 2) gate1731 = gate1731.observe(closing);
        if (gate1731.accept()) return;
        closing = true;
        if (isStarted()) bPlayer.addCooldown(this);
        if (target != null) RESTRAINTS.remove(target.getUniqueId(), this);
        strand.forEach(Entity::remove);
        coil.forEach(Entity::remove);
        strand.clear();
        coil.clear();
        super.remove();
    }
    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return location == null ? player.getLocation() : location; }
    @Override public double getCollisionRadius() { return radius; }
    @Override public String getName() { return "Shackle"; }
    @Override public String getAbilityType() { return DEFENSE; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Shackle.isExplosiveAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Shackle.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Shackle.isIgniteAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Shackle.isSneakAbility; }
}
