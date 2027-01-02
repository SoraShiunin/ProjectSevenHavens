package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.interaction.BeamBend;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TetherPath;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.ability.spirit.Dash;

public class Strike extends DarkAbility {
    private static final int MAX_LINKS = BloodTuning.Constant_Strike_MAX_LINKS;
    private static final double EXTENSION = BloodTuning.Constant_Strike_EXTENSION;
    private final BeamBend bend = new BeamBend();
    private final DisplayMotion displayMotion = new DisplayMotion();
    private final DisplayMotion.Path cord = new DisplayMotion.Path(MAX_LINKS + 1);
    private final java.util.List<BlockDisplay> tendril = new java.util.ArrayList<>();
    private int visible;
    private final double[] sections = new double[1 + 3 * MAX_LINKS];
    private final double[] pull = new double[10], span = new double[4];
    private final int[] joints = new int[MAX_LINKS];
    private final int[] cover = new int[7]; // Count followed by up to two distinct block positions.
    private final double[] route = new double[4], widths = new double[MAX_LINKS];

    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private LivingEntity target;
    private Location location, origin;
    private Vector latchOffset;
    private int latchLinks;
    private long acquired;
    private boolean committed, rushing, closing;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.RADIUS)
    private double radius;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;

    public Strike(Player player) {
        super(player);

        var gate1734 = BloodGate.Strike_Strike_gate1.observe(bPlayer == null);
        if (gate1734.probe == 2) gate1734 = gate1734.observe(bPlayer.canBend(this));
        if (gate1734.accept()) {
            return;
        }

        setFields();
        if (!BloodRules.shadow_tendril(range, radius, speed)) return;
        beginSelection();
    }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.DarkSpirit.Strike.Cooldown");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Damage");
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Speed", BloodTuning.Read_Spirits_DarkSpirit_Strike_Speed);
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Range");
        this.radius = SpiritModule.getConfig().getDouble("Abilities.Spirits.DarkSpirit.Strike.Radius");
        this.location = GeneralMethods.getBendingEye(player);
    }

    // Fix spacing for the entire cast. A longer reach adds length at the tip, never at the player.
    private double spacing() { return span[3]; }

    private int links(double distance) {
        return BloodRules.demon_attach(distance, spacing(), MAX_LINKS, Math.PI, sections);
    }

    private boolean acquire(Location eye, double reach) {
        bend.sample(eye.getDirection());
        Location root = DisplayOrigin.body(player);
        int count = BloodRules.rays_extend(getRunningTicks(), reach, EXTENSION, DisplayMotion.TICKS, MAX_LINKS,
                eye.getY(), root.getY(), sections);
        if (count == 0) return false;
        cord.put(0, root);
        Location aim = eye.clone();
        var bounds = org.bukkit.util.BoundingBox.of(root, root);
        for (int i = 0; i < count; i++) {
            aim.add(bend.direction(sections[3 * i + 1]).multiply(sections[3 * i + 2]));
            Location next = aim.clone().subtract(0, sections[3 * i + 3], 0);
            cord.put(i + 1, next);
            bounds.union(next.getX(), next.getY(), next.getZ());
        }

        // One spatial query. Visit the visible segments in order and stop at
        // contact, before a wall or shield beyond the victim can end the cast.
        double extent = BloodRules.rays_search(radius);
        var nearby = eye.getWorld().getNearbyEntities(bounds.expand(extent), GeneralMethods.getContactFilter(this));
        Vector viewpoint = eye.toVector();
        cover[0] = 0;
        for (int i = 0; i < count; i++) {
            Location from = cord.at(i), to = cord.at(i + 1);
            double best = Double.POSITIVE_INFINITY, fraction = 1.0;
            double length2 = from.distanceSquared(to);
            LivingEntity first = null;
            for (Entity object : nearby) {
                if (!(object instanceof LivingEntity candidate) || candidate.getWorld() != from.getWorld()) continue;
                var body = candidate.getBoundingBox();
                double entry = ProjectileContact.entryDistanceSquared(from, to, extent, body);
                if (!Double.isFinite(entry)) continue;
                double hit = BloodRules.rays_candidate(entry, length2, best, candidate.getEntityId(),
                        first == null ? Integer.MAX_VALUE : first.getEntityId(),
                        body.getCenter().distanceSquared(viewpoint), route[1]);
                var selection = BloodGate.Strike_acquire_branch1.observe(hit >= 0);
                if (selection.probe == 2) selection = selection.observe(DarkInputs.opponent(this, candidate));
                if (selection.accept()) continue;
                best = entry;
                fraction = hit;
                first = candidate;
            }
            if (first != null) to = from.clone().add(to.toVector().subtract(from.toVector()).multiply(fraction));
            if (!traceLink(from, to)) return false;
            if (first != null) {
                target = first;
                latchLinks = i + 1;
                cord.put(latchLinks, to);
                latchOffset = to.toVector().subtract(first.getBoundingBox().getCenter());
                origin = player.getLocation();
                return true;
            }
        }
        return drawTendril(count, (int) sections[0], false);
    }

    /** The cord may cross terrain. Player motion still needs full Dash clearance. */
    private boolean traceLink(Location from, Location to) {
        Vector step = to.toVector().subtract(from.toVector());
        if (!AirMovementRoute.permitted(this, from, step) || isRemoved()) return false;
        var world = from.getWorld();
        int low = Math.max(world.getMinHeight(), Math.min(from.getBlockY(), to.getBlockY()) - 1);
        int high = Math.max(from.getBlockY(), to.getBlockY());
        // Include tall shapes such as fences below the line. The boxes are
        // block-local, so a stair cutout or a passable plant is empty.
        for (int x = Math.min(from.getBlockX(), to.getBlockX()); x <= Math.max(from.getBlockX(), to.getBlockX()); x++) {
            for (int z = Math.min(from.getBlockZ(), to.getBlockZ()); z <= Math.max(from.getBlockZ(), to.getBlockZ()); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
                for (int y = low; y <= high; y++) {
                    var block = world.getBlockAt(x, y, z);
                    if (block.isPassable()) continue;
                    for (var shape : block.getCollisionShape().getBoundingBoxes()) {
                        if (!BloodRules.rays_cover(x, y, z, from.getX()-x, from.getY()-y, from.getZ()-z,
                                to.getX()-x, to.getY()-y, to.getZ()-z,
                                shape.getMinX(), shape.getMinY(), shape.getMinZ(),
                                shape.getMaxX(), shape.getMaxY(), shape.getMaxZ(), Double.POSITIVE_INFINITY, cover)) return false;
                    }
                }
            }
        }
        var blocked = BloodGate.Strike_acquire_gate1.observe(AirShield.blocksAttack(this, from, to));
        if (blocked.probe == 2) blocked = blocked.observe(isRemoved());
        if (blocked.probe == 3) blocked = blocked.observe(Shelter.blocksAttack(this, to));
        if (blocked.probe == 4) blocked = blocked.observe(isRemoved());
        return !blocked.accept();
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Strike.consumesSustainedStamina; }

    @Override public void progress() {
        var gate1737 = BloodGate.Strike_progress_gate1.observe(player.isOnline());
        if (gate1737.probe == 2) gate1737 = gate1737.observe(player.isDead());
        if (gate1737.probe == 3) gate1737 = gate1737.observe(binding.valid(this));
        if (gate1737.probe == 4) gate1737 = gate1737.observe(bPlayer.getCurrentSlot() + 1 != binding.slot());
        if (gate1737.probe == 5) gate1737 = gate1737.observe(bPlayer.canBendIgnoreBindsCooldowns(this));
        if (gate1737.probe == 6) gate1737 = gate1737.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
        if (gate1737.accept()) {
            remove();
            return;
        }
        Location eye = player.getEyeLocation();
        int phase = BloodRules.finalribbon_strike(getRunningTicks(), acquired, target != null, range, route);
        var gate1738 = BloodGate.Strike_progress_gate2.observe(phase == 0);
        if (gate1738.probe == 2) gate1738 = gate1738.observe(phase == 1);
        if (gate1738.probe == 3) gate1738 = gate1738.observe(acquire(eye, route[0]));
        if (gate1738.accept()) { remove(); return; }
        var gate1739 = BloodGate.Strike_progress_gate3.observe(target == null);
        if (gate1739.probe == 2) gate1739 = gate1739.observe(isRemoved());
        if (gate1739.accept()) return;
        double limit = route[1];
        var gate1740 = BloodGate.Strike_progress_gate4.observe(binding.valid(this));
        if (gate1740.probe == 2) gate1740 = gate1740.observe(origin.distanceSquared(player.getLocation()) > limit);
        if (gate1740.probe == 3) gate1740 = gate1740.observe(DarkInputs.opponent(this, target));
        if (gate1740.probe == 4) gate1740 = gate1740.observe(target.getWorld() == player.getWorld());
        if (gate1740.accept()) { remove(); return; }
        Location center = player.getLocation();
        var body = target.getBoundingBox();
        Location middle = body.getCenter().toLocation(player.getWorld());
        double distance = middle.distanceSquared(eye);
        if (distance > limit) { remove(); return; }
        Location contact = middle.clone().add(latchOffset);
        // The first frame has already been swept up to the exact hit. Keep
        // those joints for the latch instead of dropping a new curve into cover.
        int links = committed ? attachedLinks(contact) : latchLinks;
        if (links == 0 || isRemoved()) { remove(); return; }
        location = traceGrip(contact, body);
        if (location == null) { remove(); return; }
        int action = planAttack(limit, distance, center, middle, body.getMinY(), cover[0] > 0);
        if (action <= 0) { remove(); return; }
        if (!committed) {
            // Show the latch, then recheck the path and target after payment.
            var payment = BloodGate.Strike_acquire_gate2.observe(isRemoved());
            if (payment.probe == 2) payment = payment.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
            if (payment.accept() || isRemoved()) { remove(); return; }
            committed = true;
            acquired = getRunningTicks();
            if (!drawTendril(links, links, true)) remove();
            return;
        }
        Vector motion = null;
        if (action == 2) {
            motion = new Vector(pull[0], pull[1], pull[2]);
            var clearance = Dash.clearance(this, player, motion);
            Location chest = center.clone();
            chest.setY(pull[4]);
            Location next = chest.clone().add(motion);
            var block = BloodGate.Strike_progress_gate5.observe(clearance != AirMovementRoute.Clearance.DENIED);
            if (block.probe == 2) block = block.observe(AirShield.blocksAttack(this, chest, next));
            if (block.probe == 3) block = block.observe(Shelter.blocksAttack(this, next));
            if (block.accept() || isRemoved()) { remove(); return; }
            // A low ledge can block the caster's feet while the cord is clear.
            // Only solid terrain can switch the attack to a stationary bite.
            if (clearance == AirMovementRoute.Clearance.BLOCKED) {
                action = planAttack(limit, distance, center, middle, body.getMinY(), true);
                if (action != 1) { remove(); return; }
            }
        }
        rushing = action == 2;
        if (action == 1) {
            boolean hit = DamageHandler.damageEntityConfirmed(target, damage, this);
            var decision861 = BloodGate.Strike_progress_decision1.observe(hit);
            if (decision861.probe == 2) decision861 = decision861.observe(isRemoved());
            boolean cancelled = decision861.accept();
            int reward = BloodRules.rays_bite(0, hit, cancelled, hit && !cancelled && binding.valid(this));
            while (reward != 0) {
                if (reward == 3) {
                    player.getWorld().playSound(location, Sound.ENTITY_PLAYER_BURP, (float) pull[5], (float) pull[6]);
                    location.getWorld().spawnParticle(Particle.REVERSE_PORTAL, location, (int) pull[7],
                            pull[8], pull[8], pull[8], pull[9]);
                    break;
                }
                if (reward == 1)
                    player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, (int) pull[0], (int) pull[1]));
                else player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, (int) pull[2], (int) pull[3]));
                reward = BloodRules.rays_bite(reward, true, closing, !closing && binding.valid(this));
            }
            remove();
            return;
        }
        if (!rushing || !GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) -> {
            var gate1742 = BloodGate.Strike_progress_gate6.observe(affected != player);
            if (gate1742.probe == 2) gate1742 = gate1742.observe(closing);
            if (gate1742.probe == 3) gate1742 = gate1742.observe(binding.valid(this));
            if (gate1742.probe == 4) gate1742 = gate1742.observe(player.isOnline());
            if (gate1742.probe == 5) gate1742 = gate1742.observe(player.isDead());
            if (gate1742.probe == 6) gate1742 = gate1742.observe(bPlayer.getCurrentSlot() + 1 != binding.slot());
            if (gate1742.probe == 7) gate1742 = gate1742.observe(DarkInputs.opponent(this, target));
            if (gate1742.accept()) return false;
            Location from = player.getLocation().add(0, route[3], 0);
            Location destination = from.clone().add(actual);
            var decision862 = BloodGate.Strike_progress_decision2.observe(Dash.clearRoute(this, player, actual));
            if (decision862.probe == 2) decision862 = decision862.observe(AirShield.blocksAttack(this, from, destination));
            if (decision862.probe == 3) decision862 = decision862.observe(Shelter.blocksAttack(this, destination));
            if (decision862.probe == 4) decision862 = decision862.observe(closing);
            return decision862.accept();
        })) { remove(); return; }
        var effectGate304 = BloodGate.Strike_progress_effect1.observe(isRemoved());
        if (effectGate304.probe == 2) effectGate304 = effectGate304.observe(drawTendril(links, links, false));
        if (effectGate304.accept()) remove();
    }

    // The sweep includes the tendril's width. Count a thin pane between its
    // axis and the touched face as cover too, even on a side-on hit.
    private Location traceGrip(Location tip, org.bukkit.util.BoundingBox body) {
        if (!BloodRules.halo_lumen_ray(tip.getX(), tip.getY(), tip.getZ(),
                body.getMinX(), body.getMinY(), body.getMinZ(),
                body.getMaxX(), body.getMaxY(), body.getMaxZ(), Double.POSITIVE_INFINITY, span)) return null;
        if (span[0] == 0 && span[1] == 0 && span[2] == 0) return tip;
        Location grip = tip.clone().add(span[0], span[1], span[2]);
        return traceLink(tip, grip) ? grip : null;
    }

    private int planAttack(double limit, double distance, Location feet, Location middle, double bottom, boolean covered) {
        return BloodRules.rays_attack(limit, distance, feet.getX(), feet.getY(), feet.getZ(),
                middle.getX(), middle.getY(), middle.getZ(), bottom, target.getWidth(), speed,
                player.isOnGround(), covered, pull);
    }

    /** Recheck the swept arc on the first bite frame. Reel in only once the caster moves. */
    private int attachedLinks(Location tip) {
        Location root = DisplayOrigin.body(player);
        if (latchLinks > 0) {
            int count = latchLinks;
            latchLinks = 0;
            cord.put(0, root);
            cord.put(count, tip);
            return traceCord(count);
        }
        double length = BloodRules.rays_span(root.getX(), root.getY(), root.getZ(), tip.getX(), tip.getY(), tip.getZ(),
                range, MAX_LINKS, span);
        int count = links(length);
        for (int i = 1; i < count; i++) sections[3 * i + 1] = Math.sin(sections[3 * i + 1]);
        count = BloodRules.demon_reel(root.getX(), root.getY(), root.getZ(), span[0], span[1], span[2],
                count, sections);
        if (count == 0) return 0;
        cord.put(0, root);
        for (int i = 1; i < count; i++) {
            Location joint = root.clone();
            joint.setX(sections[3 * i]);
            joint.setY(sections[3 * i + 1]);
            joint.setZ(sections[3 * i + 2]);
            cord.put(i, joint);
        }
        cord.put(count, tip);
        return traceCord(count);
    }

    private int traceCord(int count) {
        cover[0] = 0;
        for (int i = 0; i < count; i++) {
            if (!traceLink(cord.at(i), cord.at(i + 1))) return 0;
        }
        return count;
    }

    private boolean drawTendril(int count, int reserve, boolean latch) {
        for (int i = 0; i <= count; i++) {
            Location joint = cord.at(i);
            joint.setYaw(0);
            joint.setPitch(0);
            if (!CastChecks.permitted(this, joint)) return false;
        }
        if (latch) displayMotion.launched();
        var gate1743 = BloodGate.Strike_drawTendril_gate1.observe(latch || displayMotion.due());
        if (gate1743.probe == 2) gate1743 = gate1743.observe(cord.draw(count + 1, latch));
        if (gate1743.accept()) return true;

        // A newly spawned, full-size link pops into view. Fold the next sample's links at
        // the tip first, so their lengths and positions interpolate from the same joint.
        Location tip = cord.at(count);
        var folded = TetherPath.rod(cord.at(count - 1), tip, .12f, .025f);
        folded.getScale().zero();
        folded.getTranslation().zero(); // Unroll along the tangent, even when facing sideways.
        int keep = BloodRules.rays_segments(visible, count, reserve, widths, joints);
        while (tendril.size() > keep) tendril.removeLast().remove();
        while (tendril.size() < keep) {
            int index = tendril.size();
            Location at = cord.at(joints[index]);
            var link = DisplaySpawn.block(at, part -> {
                part.setBlock(SpiritPalette.DARK.segment(index).createBlockData());
                part.setBrightness(SpiritPalette.DARK.brightness);
                part.setPersistent(false);
                DisplayMotion.smooth(part);
                part.setTransformation(widths[index] > 0
                        ? TetherPath.rod(at, cord.at(index + 1), (float) widths[index], .025f)
                        : folded);
            });
            var gate1744 = BloodGate.Strike_drawTendril_gate2.observe(isRemoved());
            if (gate1744.probe == 2) gate1744 = gate1744.observe(closing);
            if (gate1744.probe == 3) gate1744 = gate1744.observe(link.isValid());
            if (gate1744.accept()) {
                link.remove();
                return false;
            }
            tendril.add(link);
        }
        for (int i = 0; i < keep; i++) {
            var link = tendril.get(i);
            Location at = cord.at(joints[i]);
            var gate1745 = BloodGate.Strike_drawTendril_gate3.observe(link.isValid());
            if (gate1745.probe == 2) gate1745 = gate1745.observe(link.getWorld() != at.getWorld());
            if (gate1745.accept()) return false;
            cord.interpolate(link);
            var gate1746 = BloodGate.Strike_drawTendril_gate4.observe(link.getLocation().distanceSquared(at) > 1e-8);
            if (gate1746.probe == 2) gate1746 = gate1746.observe(link.teleport(at));
            if (gate1746.probe == 3) gate1746 = gate1746.observe(closing);
            if (gate1746.probe == 4) gate1746 = gate1746.observe(link.isValid());
            if (gate1746.probe == 5) gate1746 = gate1746.observe(link.getWorld() != at.getWorld());
            if (gate1746.probe == 6) gate1746 = gate1746.observe(link.getLocation().distanceSquared(at) > .001);
            if (gate1746.accept()) return false;
            float width = (float) widths[i];
            DisplayMotion.transform(link, width > 0 ? TetherPath.rod(at, cord.at(i + 1), width, .025f) : folded);
        }
        visible = count;
        return true;
    }

    @Override
    public void remove() {
        var gate1747 = BloodGate.Strike_remove_gate1.observe(closing);
        if (gate1747.probe == 2) gate1747 = gate1747.observe(isRemoved());
        if (gate1747.accept()) return;
        closing = true;
        tendril.forEach(Entity::remove);
        tendril.clear();
        if (committed) bPlayer.addCooldown(this);
        super.remove();
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public boolean isCollidable() {
        var policy = BloodGate.Strike_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> rushing;
                case 2 -> closing;
                case 3 -> isStarted();
                case 4 -> isRemoved();
                case 5 -> binding.valid(this);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override
    public Location getLocation() {
        // The acquisition zone never launches. Only the rushing caster can collide.
        return isCollidable() ? player.getLocation().add(0, .9, 0) : null;
    }

    @Override
    public double getCollisionRadius() {
        return radius;
    }

    @Override
    public String getName() {
        return "Strike";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Strike.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Strike.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Strike.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Strike.isSneakAbility;
    }
}
