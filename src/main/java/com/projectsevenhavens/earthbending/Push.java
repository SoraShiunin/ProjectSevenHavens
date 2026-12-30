package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.earthbending.EarthPatch.Stone;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;
import static com.projectsevenhavens.earthbending.EarthPatch.RADIUS;

/** One punch throws an exposed patch of earth along the caster's original line of sight. */
public final class Push extends EarthAbility {
    private static final String CONFIG = "Abilities.Earth.Push.";
    @Attribute(Attribute.COOLDOWN) private long cooldown;
    @Attribute(Attribute.SELECT_RANGE) private double selectRange;
    @Attribute(Attribute.RANGE) private double range;
    @Attribute(Attribute.SPEED) private double speed;
    @Attribute(Attribute.DAMAGE) private double damage;
    @Attribute(Attribute.KNOCKBACK) private double knockback;
    private final int maxBlocks;
    private final Vector direction;
    private EarthPatch patch;
    private final Set<UUID> hit = new HashSet<>();
    private List<Block> sources = List.of();
    private double travelled;
    private final double[] throwStep = new double[6];

    public Push(Player player) {
        super(player);
        cooldown = Math.max(0, getConfig().getLong(CONFIG + "Cooldown", BloodTuning.Read_Push_Cooldown));
        selectRange = CastChecks.number(CONFIG + "SelectRange", BloodTuning.Limit_Push_SelectRange_Initial, BloodTuning.Limit_Push_SelectRange_Min, BloodTuning.Limit_Push_SelectRange_Max);
        range = CastChecks.number(CONFIG + "Range", BloodTuning.Limit_Push_Range_Initial, BloodTuning.Limit_Push_Range_Min, BloodTuning.Limit_Push_Range_Max);
        speed = CastChecks.number(CONFIG + "Speed", BloodTuning.Limit_Push_Speed_Initial, BloodTuning.Limit_Push_Speed_Min, BloodTuning.Limit_Push_Speed_Max);
        damage = CastChecks.number(CONFIG + "Damage", BloodTuning.Limit_Push_Damage_Initial, BloodTuning.Limit_Push_Damage_Min, BloodTuning.Limit_Push_Damage_Max);
        knockback = CastChecks.number(CONFIG + "Knockback", BloodTuning.Limit_Push_Knockback_Initial, BloodTuning.Limit_Push_Knockback_Min, BloodTuning.Limit_Push_Knockback_Max);
        maxBlocks = BloodRules.flyrock_blocks(false, getConfig().getInt(CONFIG + "MaxBlocks", BloodTuning.Read_Push_MaxBlocks), new int[3]);
        Location eye = GeneralMethods.getBendingEye(player);
        direction = eye.getDirection().normalize();
        CastChecks.open(this, () -> {
            EarthPatch held = EarthPatch.held(player);
            patch = held != null ? held : new EarthPatch(this, eye, selectRange, maxBlocks);
            if (held == null ? !patch.select(eye) : !patch.transferable(this, maxBlocks)) return;
            sources = patch.sources();
            start(false);
            if (!CastChecks.active(this)) return;
            boolean launched = false;
            try {
                launched = launch(held != null);
            } finally {
                if (!launched) remove();
            }
        });
    }

    private boolean launch(boolean fromHold) {
        double[] limits = new double[4];
        long route = BloodRules.ferry_launch(fromHold, speed, range, damage, knockback, limits);
        var gate838 = BloodGate.Push_launch_gate1.observe(route == 0);
        if (gate838.probe == 2) gate838 = gate838.observe(bPlayer.canBend(this));
        if (gate838.accept()) return false;
        speed = limits[0];
        range = limits[1];
        damage = limits[2];
        knockback = limits[3];
        for (; route != 0; route >>>= 4) {
            int op = (int) (route & 15);
            switch (op) {
                case BloodRules.FERRY_OP_EXTRACT -> { if (!patch.extract()) return false; }
                case BloodRules.FERRY_OP_FILTER, BloodRules.FERRY_OP_PICK -> {
                    boolean usable = false;
                    for (Stone stone : List.copyOf(patch.stones)) {
                        if (stone.hasExit(direction, fromHold)) usable = true;
                        else if (op == BloodRules.FERRY_OP_FILTER) patch.returnStone(stone);
                    }
                    if (!usable) {
                        ChatUtil.castCancelled(this);
                        return false;
                    }
                    sources = patch.sources();
                }
                case BloodRules.FERRY_OP_REUSE -> { if (!patch.transferable(this, maxBlocks)) return false; }
                case BloodRules.FERRY_OP_SHOW -> { if (!patch.show()) return false; }
                case BloodRules.FERRY_OP_PAY -> { if (!CastChecks.pay(this)) return false; }
                case BloodRules.FERRY_OP_TRANSFER -> patch.transfer(this);
                case BloodRules.FERRY_OP_REMEMBER -> patch.remember();
                case BloodRules.FERRY_OP_COOL -> { if (!isRemoved()) bPlayer.addCooldown(this); }
                case BloodRules.FERRY_OP_SOUND -> {
                    if (!isRemoved()) {
                        playEarthbendingSound(getLocation());
                        for (Stone stone : patch.stones) stone.debris(7);
                    }
                }
                default -> { return false; }
            }
        }
        return true;
    }

    public static boolean canSelect(Player player, Block block) {
        return EarthPatch.canSelect(player, "Push", block);
    }

    @Override public ElementalPart elementAt(Location point) {
        if (patch != null) for (Stone stone : patch.stones) {
            if (stone.center.equals(point)) return stone.shot;
        }
        return ElementalPart.NONE;
    }

    @Override public void progress() {
        boolean active = bPlayer.canBendIgnoreBindsCooldowns(this);
        int phase = BloodRules.ferry_tick(active, active ? patch.stones.size() : 0, active ? patch.lift : 0,
                travelled, speed, range, throwStep);
        if (phase < 0) { remove(); return; }
        boolean rising = phase == 1;
        double step = throwStep[0];
        Vector heading = rising ? new Vector(throwStep[3], throwStep[4], throwStep[5]) : direction;
        patch.lift = throwStep[1];
        travelled = throwStep[2];
        for (Stone stone : List.copyOf(patch.stones)) {
            if (isRemoved()) return;
            if (stone.waypoint != null) {
                Vector exit = stone.waypoint.toVector().subtract(stone.center.toVector());
                double stride = BloodRules.flyrock_exit(exit.getX(), exit.getY(), exit.getZ(), step, throwStep);
                exit.setX(throwStep[0]).setY(throwStep[1]).setZ(throwStep[2]);
                if (!advance(stone, exit, stride, false)) retire(stone);
                else if (BloodRules.ferry_arrived(true, stone.center.distanceSquared(stone.waypoint), 0, 0)) stone.waypoint = null;
            } else if (!advance(stone, heading, step, rising)) retire(stone);
        }
        if (BloodRules.ferry_arrived(false, travelled, range, patch.stones.size())) remove();
    }

    private boolean mayHit(LivingEntity victim) {
        Player other = victim instanceof Player p ? p : null;
        long plan = BloodRules.ferry_target(other != null);
        for (; plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.FERRY_OP_OTHER -> !victim.equals(player);
                case BloodRules.FERRY_OP_WORLD -> victim.getWorld() == player.getWorld();
                case BloodRules.FERRY_OP_ALIVE -> victim.isValid() && !victim.isDead();
                case BloodRules.FERRY_OP_VULNERABLE -> !victim.isInvulnerable();
                case BloodRules.FERRY_OP_IMMUNITY -> !victim.hasMetadata("BendingImmunity");
                case BloodRules.FERRY_OP_PROTECTION -> !GeneralMethods.isRegionProtectedFromBuild(this, victim.getLocation());
                case BloodRules.FERRY_OP_ONLINE -> other.isOnline();
                case BloodRules.FERRY_OP_PVP -> player.getWorld().getPVP();
                case BloodRules.FERRY_OP_VISIBLE -> player.canSee(other);
                case BloodRules.FERRY_OP_MODE -> other.getGameMode() != GameMode.CREATIVE && other.getGameMode() != GameMode.SPECTATOR;
                case BloodRules.FERRY_OP_INVINCIBLE -> !Commands.invincible.contains(other.getName());
                case BloodRules.FERRY_OP_TEAM -> !BendingBoardManager.isTeammate(player, victim);
                default -> false;
            };
            if (!allowed) return false;
        }
        return true;
    }

    private void impact(LivingEntity victim) {
        var gate839 = BloodGate.Push_impact_gate1.observe(mayHit(victim));
        if (gate839.probe == 2) gate839 = gate839.observe(isRemoved());
        if (gate839.probe == 3) gate839 = gate839.observe(hit.add(victim.getUniqueId()));
        if (gate839.accept()) return;
        Location before = victim.getLocation();
        double health = victim.getHealth() + victim.getAbsorptionAmount();
        var liveBranch361 = BloodGate.Push_impact_branch1.observe(DamageHandler.damageEntityConfirmed(victim, damage, this));
        if (liveBranch361.probe == 2) liveBranch361 = liveBranch361.observe(isRemoved());
        if (liveBranch361.probe == 3) liveBranch361 = liveBranch361.observe(mayHit(victim));
        if (liveBranch361.probe == 4) liveBranch361 = liveBranch361.observe(BloodRules.flyrock_push_hit(health, victim.getHealth() + victim.getAbsorptionAmount(), knockback,
                        direction.getX(), direction.getY(), direction.getZ(), throwStep));
        if (liveBranch361.accept())
            Shockwave.applyHitImpulse(this, player, before.getWorld(), victim, before,
                    new Vector(throwStep[0], throwStep[1], throwStep[2]));
    }

    private final double[] sweep = new double[61];

    private boolean advance(Stone stone, Vector heading, double step, boolean rising) {
        var gate840 = BloodGate.Push_advance_gate1.observe(stone.display.isValid());
        if (gate840.probe == 2) gate840 = gate840.observe(EarthAim.loaded(stone.center));
        if (gate840.accept()) return false;
        // Sweep the volume before tracing entities, so a thin wall always wins over a target behind it.
        Location end = stone.center;
        int samples = BloodRules.ferry_path(step, heading.getX(), heading.getY(), heading.getZ(), rising, sweep);
        boolean attack = sweep[60] != 0;
        for (int i = 0; i < samples; i++) {
            Location next = stone.center.clone().add(sweep[i * 3], sweep[i * 3 + 1], sweep[i * 3 + 2]);
            if (!stone.clear(next)) break;
            var gate841 = BloodGate.Push_advance_gate2.observe(AirShield.blocksAttack(this, end, next));
            if (gate841.probe == 2) gate841 = gate841.observe(isRemoved());
            if (gate841.accept()) return false;
            var gate842 = BloodGate.Push_advance_gate3.observe(attack);
            if (gate842.probe == 2) gate842 = gate842.observe(reactAt(next, stone.shot, heading));
            if (gate842.accept()) return false;
            end = next;
        }
        var gate843 = BloodGate.Push_advance_gate4.observe(isRemoved());
        if (gate843.probe == 2) gate843 = gate843.observe(end == stone.center);
        if (gate843.accept()) return false;
        if (attack) {
            var contact = stone.center.getWorld().rayTraceEntities(stone.center, heading, stone.center.distance(end), RADIUS,
                    entity -> entity instanceof LivingEntity living && mayHit(living));
            if (isRemoved()) return false;
            if (contact != null && contact.getHitEntity() instanceof LivingEntity living) {
                stone.center = contact.getHitPosition().toLocation(stone.center.getWorld());
                impact(living);
                return false;
            }
        }
        boolean clear = BloodRules.flyrock_resolve(stone.center.distanceSquared(end), step);
        stone.center = end;
        var decision503 = BloodGate.Push_advance_decision1.observe(clear);
        if (decision503.probe == 2) decision503 = decision503.observe(stone.updateDisplay());
        return decision503.accept();
    }

    private void retire(Stone stone) {
        var gate844 = BloodGate.Push_retire_gate1.observe(patch.stones.remove(stone));
        if (gate844.probe == 2) gate844 = gate844.observe(stone.display == null);
        if (gate844.accept()) return;
        try {
            var effectGate144 = BloodGate.Push_retire_effect1.observe(stone.display.isValid());
            if (effectGate144.probe == 2) effectGate144 = effectGate144.observe(EarthAim.loaded(stone.center));
            if (effectGate144.accept()) stone.debris(12);
        } finally {
            stone.display.remove();
        }
    }

    @Override public void handleCollision(Collision collision) {
        long plan = BloodRules.starpush_collision(collision.isRemovingFirst(), false);
        Stone hit = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case 3 -> {
                    for (Stone stone : patch.stones) {
                        if (stone.center.equals(collision.getLocationFirst())) {
                            hit = stone;
                            break;
                        }
                    }
                    if (hit == null) return;
                }
                case 4 -> retire(hit);
                case 5 -> { if (!patch.stones.isEmpty()) return; }
                case 7 -> remove();
            }
        }
    }

    @Override public void remove() {
        if (isRemoved()) return;
        try {
            super.remove();
        } finally {
            if (patch != null) patch.close(this);
        }
    }

    public List<Block> getSourceBlocks() { return sources == null ? List.of() : sources; }
    public Vector getDirection() { return direction == null ? new Vector() : direction.clone(); }
    @Override public Location getLocation() { return patch == null ? null : patch.location(); }
    @Override public List<Location> getLocations() { return patch == null ? List.of() : patch.locations(); }
    @Override public double getCollisionRadius() { return RADIUS; }
    @Override public String getName() { return "Push"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Push.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Push.isHarmlessAbility; }
}
