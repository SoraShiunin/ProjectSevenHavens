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
    private final double[] route = new double[4], widths = new double[MAX_LINKS];

    final DarkInputs.Binding binding = DarkInputs.Binding.take(player);
    private LivingEntity target;
    private Location location, origin;
    private long acquired;
    private boolean committed, closing;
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
        location = eye;
        for (int i = 0; i < count; i++) {
            Vector step = bend.direction(sections[3 * i + 1]).multiply(sections[3 * i + 2]);
            Location next = location.clone().add(step);
            var gate1735 = BloodGate.Strike_acquire_gate1.observe(AirMovementRoute.clear(this, location, step, route[2]));
            if (gate1735.probe == 2) gate1735 = gate1735.observe(AirShield.blocksAttack(this, location, next));
            if (gate1735.probe == 3) gate1735 = gate1735.observe(isRemoved());
            if (gate1735.accept()) return false;
            location = next;
            // Keep the eye trace clear of the caster. Ease the first few visible links up from the torso.
            double drop = sections[3 * i + 3];
            cord.put(i + 1, next.clone().subtract(0, drop, 0));
        }
        var world = eye.getWorld();
        if (!CastChecks.permitted(this, location)) return false;
        double[] scan = new double[2];
        double search = BloodRules.rays_search(radius, reach, scan);
        Vector zone = location.toVector();
        LivingEntity nearest = null;
        for (Entity object : world.getNearbyEntities(location, search, search, search)) {
            if (!(object instanceof LivingEntity candidate)) continue;
            var liveBranch553 = BloodGate.Strike_acquire_branch1.observe(DarkInputs.opponent(this, candidate));
            if (liveBranch553.probe == 2) liveBranch553 = liveBranch553.observe(player.hasLineOfSight(candidate));
            if (liveBranch553.accept()) continue;
            int decision = BloodRules.rays_candidate(radius, candidate.getWidth(),
                    candidate.getBoundingBox().getCenter().distanceSquared(zone),
                    candidate.getBoundingBox().getCenter().distanceSquared(eye.toVector()), scan);
            var effectGate303 = BloodGate.Strike_acquire_effect1.observe(decision == 1);
            if (effectGate303.probe == 2) effectGate303 = effectGate303.observe(decision == 2);
            if (effectGate303.probe == 3) effectGate303 = effectGate303.observe(BloodRules.rays_nearest( nearest.getBoundingBox().getCenter().distanceSquared(zone), candidate.getBoundingBox().getCenter().distanceSquared(zone)));
            if (effectGate303.accept()) nearest = candidate;
        }
        target = nearest;
        if (target == null) return drawTendril(count, (int) sections[0]);
        var gate1736 = BloodGate.Strike_acquire_gate2.observe(isRemoved());
        if (gate1736.probe == 2) gate1736 = gate1736.observe(com.projectsevenhavens.ability.util.Stamina.spend(this, false));
        if (gate1736.accept()) return false;
        committed = true;
        acquired = getRunningTicks();
        origin = player.getLocation();
        return true;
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
        if (gate1740.probe == 4) gate1740 = gate1740.observe(player.hasLineOfSight(target));
        if (gate1740.accept()) { remove(); return; }
        double distance = target.getBoundingBox().getCenter().distanceSquared(eye.toVector());
        Location center = player.getLocation();
        Location contact = target.getBoundingBox().getCenter().toLocation(player.getWorld());
        int action = BloodRules.rays_attack(limit, distance, center.getX(), center.getY(), center.getZ(),
                contact.getX(), contact.getY(), contact.getZ(), target.getWidth(), speed, pull);
        if (action < 0) { remove(); return; }
        center.setY(pull[4]);
        location = contact;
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
        if (action == 0) { remove(); return; }
        Vector motion = new Vector(pull[0], pull[1], pull[2]);
        Location next = center.clone().add(motion);
        var gate1741 = BloodGate.Strike_progress_gate5.observe(com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, motion));
        if (gate1741.probe == 2) gate1741 = gate1741.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, center, next));
        if (gate1741.probe == 3) gate1741 = gate1741.observe(Shelter.blocksAttack(this, next));
        if (gate1741.accept()) {
            remove();
            return;
        }
        if (!GeneralMethods.tryDirectMotion(this, player, motion, (affected, actual) -> {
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
            var decision862 = BloodGate.Strike_progress_decision2.observe(com.projectsevenhavens.spirit.ability.spirit.Dash.clearRoute(this, player, actual));
            if (decision862.probe == 2) decision862 = decision862.observe(com.projectsevenhavens.airbending.AirShield.blocksAttack(this, from, destination));
            if (decision862.probe == 3) decision862 = decision862.observe(Shelter.blocksAttack(this, destination));
            if (decision862.probe == 4) decision862 = decision862.observe(closing);
            return decision862.accept();
        })) { remove(); return; }
        var effectGate304 = BloodGate.Strike_progress_effect1.observe(isRemoved());
        if (effectGate304.probe == 2) effectGate304 = effectGate304.observe(drawAttached(location));
        if (effectGate304.accept()) remove();
    }

    /** Once attached the far end stays on the victim, and slack is reeled in as the caster approaches. */
    private boolean drawAttached(Location tip) {
        Location root = DisplayOrigin.body(player);
        double length = BloodRules.rays_span(root.getX(), root.getY(), root.getZ(), tip.getX(), tip.getY(), tip.getZ(),
                range, MAX_LINKS, span);
        int count = links(length);
        for (int i = 1; i < count; i++) sections[3 * i + 1] = Math.sin(sections[3 * i + 1]);
        count = BloodRules.demon_reel(root.getX(), root.getY(), root.getZ(), span[0], span[1], span[2],
                count, sections);
        if (count == 0) return false;
        cord.put(0, root);
        for (int i = 1; i < count; i++) {
            Location joint = root.clone();
            joint.setX(sections[3 * i]);
            joint.setY(sections[3 * i + 1]);
            joint.setZ(sections[3 * i + 2]);
            cord.put(i, joint);
        }
        cord.put(count, tip);
        return drawTendril(count, count);
    }

    private boolean drawTendril(int count, int reserve) {
        for (int i = 0; i <= count; i++) {
            Location joint = cord.at(i);
            joint.setYaw(0);
            joint.setPitch(0);
            if (!CastChecks.permitted(this, joint)) return false;
        }
        var gate1743 = BloodGate.Strike_drawTendril_gate1.observe(displayMotion.due());
        if (gate1743.probe == 2) gate1743 = gate1743.observe(cord.draw(count + 1));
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
                case 1 -> committed;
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
