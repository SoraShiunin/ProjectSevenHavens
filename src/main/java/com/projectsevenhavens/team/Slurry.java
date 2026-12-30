package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.joml.Quaternionf;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;

/** Surge carries the earth shot downhill. Only the supporting soil changes, never an occupied cell. */
public final class Slurry extends CooperativeMove {
    private static final ElementalPart SLURRY = ElementalPart.of(ElementalPart.Matter.EARTH,
            ElementalPart.State.LAUNCHED, ElementalPart.Effect.WET);
    private record Mound(BlockDisplay cap, TempBlock soil, int until) {
        void release() {
            cap.remove();
            if (soil != null) soil.revertBlock();
        }
    }

    private final int[] deadlines = new int[8];
    private TeamFront wave;
    private BlockData mud;
    private Location falling;
    private final double[] frame = new double[31];
    private BlockDisplay drop;
    private final DisplayMotion descent = new DisplayMotion();
    private final Set<UUID> caught = new HashSet<>();
    private final ArrayDeque<Mound> mounds = new ArrayDeque<>();

    public Slurry(Player player) { super(player); }

    @Override protected boolean prepare() {
        wave = new TeamFront(this, openerDirection(), 2);
        mud = Material.MUD.createBlockData();
        var decision1061 = BloodGate.Slurry_prepare_decision1.observe(wave.allowed(contact()));
        if (decision1061.probe == 2) decision1061 = decision1061.observe(wave.allowed(arrival()));
        return decision1061.accept();
    }

    @Override protected boolean activate() {
        // Find a landing before payment. Only the falling mud travels there during the channel.
        if (!wave.step(0, 5)) return false;
        int state = support(wave.center());
        if (state == 1) falling = contact();
        return state >= 0;
    }

    private boolean supported(Location base) {
        return support(base) >= 0;
    }

    private int support(Location base) {
        Location under = base.clone().subtract(0, 1, 0);
        if (!wave.allowed(under)) return -1;
        return BloodRules.breach_support(base.getY(), GeneralMethods.collisionTop(under.getBlock(), base), contact().getY());
    }

    private boolean descend() {
        Location landing = wave.center();
        if (!supported(landing)) return false;
        Location next = null;
        for (int plan = (int) frame[28]; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.TEAMSTORM_OP_SPAWN -> {
                    drop = MovingBlock.spawn(this, falling, mud, (float) frame[22]);
                    if (drop == null) return false;
                    if (isRemoved()) { drop.remove(); return false; }
                }
                case BloodRules.TEAMSTORM_OP_LAUNCH -> descent.launched();
                case BloodRules.TEAMSTORM_OP_ROUTE -> {
                    next = falling.clone();
                    next.setY(frame[0]);
                    if (!wave.clear(falling, next)) return false;
                }
                case BloodRules.TEAMSTORM_OP_MOVE -> {
                    if (!MovingBlock.move(this, drop, next, descent.due())) return false;
                    falling = next;
                    falling.getWorld().spawnParticle(Particle.BLOCK, falling, 4, .18, .16, .18, .03, mud);
                }
                case BloodRules.TEAMSTORM_OP_LAND -> {
                    drop.remove();
                    drop = null;
                    falling = null;
                }
                default -> { return false; }
            }
        }
        return true;
    }

    @Override protected void advance(int tick) {
        while (!mounds.isEmpty()) {
            int n = 0;
            for (Mound mound : mounds) {
                deadlines[n++] = mound.until();
                if (n == deadlines.length) break;
            }
            int due = BloodRules.siege_due(tick, deadlines, n);
            if (due == 0) break;
            for (int i = 0; i < due && !mounds.isEmpty(); i++) mounds.removeFirst().release();
            if (due < n) break;
        }
        if (falling == null)
            for (int lane = -2; lane <= 2; lane++) frame[lane + 2] = Math.sin(.42 * tick + lane);
        int commands = BloodRules.teamstorm_slurry(tick, falling != null, drop != null, falling == null ? 0 : falling.getY(),
                falling == null ? 0 : wave.center().getY(), frame);
        if (commands == 0) { remove(); return; }
        for (; commands != 0; commands >>>= 4) {
            boolean ok = switch (commands & 15) {
                case 1 -> descend();
                case 2 -> wave.step(frame[11], frame[12]);
                case 3 -> wave.spread((lane, base) -> surge(lane, base, tick));
                case 4 -> { EarthAbility.playMudbendingSound(wave.center()); yield true; }
                default -> false;
            };
            if (!ok) { remove(); return; }
        }
    }

    private boolean surge(int lane, Location base, int tick) {
        if (!supported(base)) return false;
        float height = (float) frame[lane + 2];
        Location lip = base.clone().add(0, frame[lane + 8], 0);
        for (int plan = (int) frame[29]; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.TEAMSTORM_OP_COLUMN -> {
                    if (!wave.column(lane, base, mud, height, (float) frame[23], (float) frame[24])) return false;
                }
                case BloodRules.TEAMSTORM_OP_REACT -> {
                    var gate2251 = BloodGate.Slurry_surge_gate1.observe(reactAt(lip, SLURRY, wave.motion(frame[11])));
                    if (gate2251.probe == 2) gate2251 = gate2251.observe(isRemoved());
                    if (gate2251.accept()) return false;
                }
                case BloodRules.TEAMSTORM_OP_PARTICLES -> {
                    lip.getWorld().spawnParticle(Particle.BLOCK, lip, 4, .35, .29, .3, .04, mud);
                    lip.getWorld().spawnParticle(Particle.SPLASH, lip, 3, .3, .22, .25, .02);
                }
                case BloodRules.TEAMSTORM_OP_PROBE -> {
                    for (var entity : ProjectileContact.between(this, base.clone().add(0, frame[16], 0), lip, frame[17])) {
                        var gate2252 = BloodGate.Slurry_surge_gate2.observe(caught.size() >= frame[13]);
                        if (gate2252.probe == 2) gate2252 = gate2252.observe(isRemoved());
                        if (gate2252.accept()) break;
                        if (entity instanceof LivingEntity victim) contactMud(lip, victim, tick);
                    }
                }
                default -> { return false; }
            }
        }
        return !isRemoved();
    }

    private void contactMud(Location lip, LivingEntity victim, int tick) {
        for (int hit = (int) frame[30]; hit != 0; hit >>>= 4) {
            switch (hit & 15) {
                case BloodRules.TEAMSTORM_OP_UNCAUGHT -> { if (caught.contains(victim.getUniqueId())) return; }
                case BloodRules.TEAMSTORM_OP_REACH -> { if (!wave.reaches(lip, victim)) return; }
                case BloodRules.TEAMSTORM_OP_MARK -> caught.add(victim.getUniqueId());
                case BloodRules.TEAMSTORM_OP_SLOW -> {
                    if (!victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) frame[14], (int) frame[15]))) return;
                }
                case BloodRules.TEAMSTORM_OP_BURY -> bury(victim.getLocation(), tick);
                default -> { return; }
            }
        }
    }

    private void bury(Location feet, int tick) {
        Location at = feet.clone().add(0, frame[18], 0);
        var gate2253 = BloodGate.Slurry_bury_gate1.observe(wave.allowed(at));
        if (gate2253.probe == 2) gate2253 = gate2253.observe(at.getBlock().isPassable());
        if (gate2253.accept()) return;
        BlockDisplay cap = MovingBlock.spawn(this, at, mud, (float) frame[25]);
        if (cap == null) return;
        MovingBlock.pose(cap, (float) frame[23], (float) frame[26], (float) frame[23],
                new Quaternionf().rotationY((float) frame[27]));
        TempBlock soil = null;
        Location under = feet.clone().subtract(0, frame[19], 0);
        if (wave.allowed(under)) {
            Block block = under.getBlock();
            // The real mud remains conductive for Electrify. Avoid replacing structures and leased layers.
            var liveBranch651 = BloodGate.Slurry_bury_branch1.observe(BloodRules.breach_soil(block.getType().name().chars().toArray(), true));
            if (liveBranch651.probe == 2) liveBranch651 = liveBranch651.observe(EarthAbility.isEarthbendable(partner(), getName(), block));
            if (liveBranch651.probe == 3) liveBranch651 = liveBranch651.observe(TempBlock.isTempBlock(block));
            if (liveBranch651.probe == 4) liveBranch651 = liveBranch651.observe(TempBlock.hasRecoveryRecord(block));
            if (liveBranch651.probe == 5) liveBranch651 = liveBranch651.observe(isRemoved());
            if (liveBranch651.accept()) {
                soil = new TempBlock(block, mud, (int) frame[20], this).setBendableSource(false).setCanSuffocate(false);
            }
        }
        Mound mound = new Mound(cap, soil, (int) frame[5]);
        if (isRemoved()) mound.release();
        else mounds.addLast(mound);
    }

    @Override protected void cleanup() {
        if (drop != null) drop.remove();
        if (wave != null) wave.close();
        while (!mounds.isEmpty()) mounds.removeFirst().release();
    }

    @Override public Location getLocation() {
        if (falling != null) return falling.clone();
        return wave == null ? super.getLocation() : wave.center();
    }
}
