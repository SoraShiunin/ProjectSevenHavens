package com.projectsevenhavens.firebending.lightning;

import com.projectsevenhavens.util.UiColors;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.LightningAbility;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.passive.FieryCalm;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.ProjectileContact;

/** A visible, continuously aimed channel. The beam and every branch share one victim set per pulse. */
public final class LightningStream extends LightningAbility {
    private static final String CONFIG = "Abilities.Fire.LightningStream.";
    private static final String ELECTRIC = "Abilities.Fire.Lightning.";
    private final Map<Block, Long> rods = new HashMap<>();
    private final Set<UUID> struck = new HashSet<>();
    private final LightningVisual visual = new LightningVisual(this);
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.DAMAGE) private double damage;
    private double waterRange, metalRange;
    private int duration, chargeTicks, pulseTicks, slot, waterArcs, metalArcs;
    private long startedAt = -1;
    private boolean paying;
    private boolean ice, copper, chainRods, selfWater, selfClose, allowJet;
    private Location front;
    private long lastPulse = -1;
    private int pulses;
    private static final double SPEED = 2.5;
    private Block conductor;
    private long contactedAt;

    public LightningStream(Player player) {
        super(player);
        CastChecks.open(this, () -> {
            slot = bPlayer.getCurrentSlot() + 1;
            cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", 5500));
            duration = CastChecks.ticks(CONFIG + "Duration", 4000, 400);
            chargeTicks = FieryCalm.chargeTicks(this, CastChecks.ticks(CONFIG + "ChargeTime", 3000, 200), 1, 200);
            range = CastChecks.number(CONFIG + "Range", 18, 1, 48);
            damage = CastChecks.number(CONFIG + "Damage", 1.5, 0, 100);
            pulseTicks = Math.clamp(getConfig().getInt(CONFIG + "PulseTicks", 8), 2, 60);
            ice = getConfig().getBoolean(ELECTRIC + "ArcOnIce");
            copper = getConfig().getBoolean(ELECTRIC + "ArcOnCopper");
            selfWater = getConfig().getBoolean(ELECTRIC + "SelfHitWater");
            selfClose = getConfig().getBoolean(ELECTRIC + "SelfHitClose");
            chainRods = getConfig().getBoolean(ELECTRIC + "ChainLightningRods");
            allowJet = getConfig().getBoolean(ELECTRIC + "AllowOnFireJet");
            waterRange = CastChecks.number(ELECTRIC + "WaterArcRange", 7, 0, 16);
            metalRange = CastChecks.number(ELECTRIC + "ConductivityRange", 5, 0, 16);
            waterArcs = Math.clamp(getConfig().getInt(ELECTRIC + "WaterArcs", 4), 0, 12);
            metalArcs = Math.clamp(getConfig().getInt(ELECTRIC + "MaxCopperArcs", 4), 0, 12);
            front = GeneralMethods.getBendingEye(player);
            if (!eligible() || !allowed(front)) return;
            start(false);
            if (!CastChecks.active(this)) return;
            if (!eligible() || !allowed(front)) remove();
        });
    }

    /** Preparing the channel is free. The first accepted punch starts both timers and the debit. */
    public static void punch(Player player) {
        LightningStream stream = getAbility(player, LightningStream.class);
        if (stream != null && !stream.paying && stream.ready() && player.isSneaking()) stream.activate();
    }

    private void activate() {
        paying = true;
        try {
            front = GeneralMethods.getBendingEye(player);
            if (!eligible() || !CastChecks.bound(this, slot) || !allowed(front) || !CastChecks.pay(this)) {
                remove();
                return;
            }
            startedAt = getRunningTicks();
            bPlayer.addCooldown(this);
            if (!isRemoved()) playLightningbendingSound(front);
        } finally { paying = false; }
    }

    public boolean ready() { return !isRemoved() && startedAt < 0 && getRunningTicks() >= chargeTicks; }
    public boolean channeling() { return startedAt >= 0 && !isRemoved(); }
    @Override public boolean consumesSustainedStamina() { return channeling(); }

    private boolean eligible() {
        return bPlayer.canLightningbend() && (allowJet || !hasAbility(player, FireJet.class));
    }

    @Override public void progress() {
        long age = getRunningTicks();
        if (!player.isSneaking() || !CastChecks.maintain(this, true)
                || !CastChecks.bound(this, slot) || !eligible()) { remove(); return; }
        if (!channeling()) {
            Location eye = GeneralMethods.getBendingEye(player);
            if (!allowed(eye) || age >= chargeTicks + 120) { remove(); return; }
            visual.begin();
            try { front = visual.charge(ready(), getCurrentTick()); }
            finally { visual.end(); }
            if (age == chargeTicks) com.projectsevenhavens.util.ChatUtil.sendActionBar(
                    UiColors.hint(getElement().getColor(), getName(), UiColors.POSITIVE, "Charged") + UiColors.DOT + UiColors.TEXT + "Left-click to fire", player);
            return;
        }
        if (age - startedAt > duration) { remove(); return; }
        Conduction.retire(this, rods, false);
        double reach = EffectTravel.reach(age - startedAt, SPEED, Math.clamp(range, 1, 48));
        if (reach == 0) return;
        // The entire opening stroke shares one hit set. Start the repeat clock at full extension.
        boolean pulse = lastPulse < 0 || age - lastPulse >= pulseTicks;
        if (pulse && (pulses == 0 || lastPulse >= 0)) {
            pulses++;
            struck.clear();
        }
        if (pulse && reach >= Math.clamp(range, 1, 48)) lastPulse = age;
        Location eye = GeneralMethods.getBendingEye(player);
        if (!allowed(eye)) { remove(); return; }
        visual.begin();
        try { trace(eye, pulse, reach); }
        finally { visual.end(); }
    }

    private void trace(Location eye, boolean pulse, double reach) {
        Vector aim = eye.getDirection();
        int steps = (int) Math.ceil(reach / .23);
        front = eye.clone();
        Block contact = null;
        for (int n = 1; n <= steps && !isRemoved(); n++) {
            double stride = n * reach / steps;
            Location next = eye.clone().add(aim.getX() * stride, aim.getY() * stride, aim.getZ() * stride);
            if (!allowed(next) || AirShield.blocksAttack(this, front, next) || isRemoved()) break;
            if (pulse && Conduction.redirect(this, next)) { remove(); return; }
            front = next;
            Block block = front.getBlock();
            if (Conduction.wet(block, ice) || Conduction.rod(block) || !block.isPassable() || block.isLiquid()) {
                contact = block;
                break;
            }
        }
        if (isRemoved()) return;
        draw(eye, front);
        if (isRemoved()) return;
        if (pulse) segment(eye, front, false);
        if (!java.util.Objects.equals(conductor, contact)) {
            conductor = contact;
            contactedAt = getCurrentTick();
        }
        if (isRemoved() || contact == null) return;
        double spread = EffectTravel.reach(getCurrentTick() - contactedAt, SPEED, 192);
        if (Conduction.wet(contact, ice)) {
            // Trace the live pool for the same luminous strokes as Lightning. The beam moves
            // every frame, but only the pulse may redirect, hit or charge another cast.
            var edges = Conduction.connected(this, contact, block -> Conduction.wet(block, ice), waterRange, waterArcs * 8, (int) spread);
            // The beam reaches the near face. The first branch begins at the cell center.
            if (!edges.isEmpty() && !isRemoved()) {
                Location root = edges.getFirst().start();
                if (!AirShield.blocksAttack(this, front, root)) visual.line(front, root, getCurrentTick());
            }
            for (var edge : edges) {
                if (isRemoved()) return;
                visual.line(edge.start(), edge.end(), getCurrentTick());
            }
            if (pulse && !isRemoved()) water(contact, edges);
            return;
        }
        if (!pulse) return;
        if (Conduction.rod(contact) || copper && Conduction.copper(contact)) metal(contact, spread);
        else if (selfClose && !contact.isLiquid() && front.distanceSquared(player.getLocation()) < 9) strike(player);
    }

    private void draw(Location from, Location to) {
        Vector direction = to.toVector().subtract(from.toVector());
        int count = Math.max(1, (int) Math.ceil(direction.length() / 4));
        if (direction.lengthSquared() < .000225) return;
        Location last = from;
        for (int n = 1; n <= count && !isRemoved(); n++) {
            Location next = from.clone().add(direction.clone().multiply(n / (double) count));
            visual.line(last, next, getCurrentTick(), n == 1 ? DisplayOrigin.body(player) : null);
            last = next;
        }
    }

    private void segment(Location from, Location to, boolean conductive) {
        Vector line = to.toVector().subtract(from.toVector());
        if (line.lengthSquared() < .0001) return;
        BoundingBox bounds = BoundingBox.of(from, to).expand(Lightning.ARC_RADIUS);
        int budget = 96;
        for (var object : from.getWorld().getNearbyEntities(bounds, e -> e instanceof LivingEntity)) {
            if (isRemoved() || --budget < 0) break;
            if (!(object instanceof LivingEntity living) || living == player && (!conductive || !selfWater)) continue;
            if (!ProjectileContact.touches(from, to, Lightning.ARC_RADIUS, living.getBoundingBox())) continue;
            if (!conductive) {
                Vector end = living.getBoundingBox().getCenter().subtract(from.toVector());
                if (end.lengthSquared() > .001 && !BlockSource.clearAim(from, end.clone().normalize(), end.length(), null)) continue;
            }
            strike(living);
        }
    }

    private void strike(LivingEntity living) {
        if (isRemoved() || living.isDead() || !living.isValid() || !allowed(living.getLocation())
                || living != player && (!canAffectTarget(this, living) || AirShield.blocksAttack(this, living.getLocation()))
                || !struck.add(living.getUniqueId())) return;
        double amount = Math.clamp(damage, 0, 100);
        boolean hit = living == player ? DamageHandler.damageSelf(this, amount, false)
                : DamageHandler.rapidDamage(living, amount, this);
        if (hit && !isRemoved()) playLightningbendingHitSound(living.getLocation());
    }

    private void water(Block root, List<Conduction.Edge> branches) {
        Set<Block> nodes = new HashSet<>();
        nodes.add(root);
        for (var branch : branches) {
            if (isRemoved()) return;
            if (Conduction.redirect(this, branch.end())) { remove(); return; }
            nodes.add(branch.to());
        }
        int budget = 128;
        for (Block block : nodes) {
            if (isRemoved() || budget <= 0) break;
            BoundingBox area = BoundingBox.of(block).expand(.02,.12,.02);
            for (var entity : block.getWorld().getNearbyEntities(area, e -> e instanceof LivingEntity)) {
                if (--budget < 0 || isRemoved()) break;
                if (entity instanceof LivingEntity target && (target != player || selfWater)) strike(target);
            }
        }
    }

    private void metal(Block source, double remaining) {
        Set<Block> visited = new HashSet<>();
        Block current = source;
        for (int hop = 0; hop <= metalArcs && !isRemoved() && visited.add(current); hop++) {
            if (Conduction.rod(current)) {
                Conduction.power(this, current, chainRods, rods);
                if (isRemoved() || Conduction.grounded(current)) break;
            }
            if (selfWater && player.getLocation().distanceSquared(Conduction.center(current)) <= 6.25) strike(player);
            if (hop == metalArcs || remaining <= 0 || isRemoved()) break;
            Block next = Conduction.next(this, current, visited, copper, ice, metalRange);
            if (next == null) break;
            Location from = Conduction.center(current), to = Conduction.center(next);
            double hopLength = from.distance(to);
            if (hopLength > remaining) {
                Location tip = EffectTravel.tip(from, to, remaining);
                draw(from, tip);
                segment(from, tip, true);
                break;
            }
            remaining -= hopLength;
            if (Conduction.redirect(this, to)) { remove(); return; }
            draw(from, to);
            segment(from, to, true);
            current = next;
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try { super.remove(); } finally {
            Conduction.retire(this, rods, true);
            visual.close();
        }
    }

    public int ownerSlot() { return slot; }
    public int pulses() { return pulses; }
    @Override public String getName() { return "LightningStream"; }
    @Override public Location getLocation() { return front == null ? null : front.clone(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
}
