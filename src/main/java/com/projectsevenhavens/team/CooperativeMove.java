package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.List;
import java.util.function.BooleanSupplier;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.TeamComboAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.util.UiColors;

/** Two component abilities, one shared cast. An operator still has to select both real slots. */
public abstract class CooperativeMove extends CoreAbility implements TeamComboAbility {
    // Cache plans, never permission or world answers. No scratch state crosses a callback.
    private static final class Access {
        static final int MAINTAIN = BloodRules.finalflowfront_maintenance();
        static final long[][] RULES = {
                { BloodRules.linked_access(false, false), BloodRules.linked_access(false, true) },
                { BloodRules.linked_access(true, false), BloodRules.linked_access(true, true) }
        };
    }
    private World world;
    private Player second, lastActor;
    private CoreAbility opener, finisher;
    private Location meeting, incoming;
    private Vector direction;
    private BendingPlayer teammate;
    private int firstSlot, secondSlot, lastSlot;
    private long committed = -1, lastInput = -1;
    private boolean closing;
    private final long[] channelClock = {-1, 0, 0};
    public final boolean channelled() { return recipe().sustained(); }
    protected final boolean holdingChannel() {
        var policy = BloodGate.CooperativeMove_holdingChannel;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> channelClock[0] >= 0;
                case 2 -> closing;
                case 3 -> player.isSneaking();
                case 4 -> second.isSneaking();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    protected CooperativeMove(Player player) { super(player); }

    protected abstract boolean prepare();
    protected final Location contact() { return meeting.clone(); }
    protected final Location arrival() { return incoming.clone(); }
    protected final Vector openerDirection() { return direction.clone(); }
    protected final CoreAbility openerCast() { return opener; }
    protected final CoreAbility finisherCast() { return finisher; }
    protected abstract boolean activate();
    protected abstract void advance(int tick);
    protected boolean acceptsPunch(Player actor) { return false; }
    protected void trigger(Player actor) {}
    protected void cleanup() {}
    protected final Player partner() { return second; }
    protected final boolean solo() {
        var policy = BloodGate.CooperativeMove_solo;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> second != null;
                case 2 -> second == player;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    protected final boolean enemy(LivingEntity target) {
        var policy = BloodGate.CooperativeMove_enemy;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> second != null;
                case 2 -> target != null;
                case 3 -> target != player;
                case 4 -> target != second;
                case 5 -> CastChecks.enemy(this, target);
                case 6 -> solo();
                case 7 -> BendingBoardManager.isTeammate(second, target);
                case 8 -> RegionProtection.isRegionProtected(second, target.getLocation(), this);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private TeamRecipe recipe() { return TeamRecipe.valueOf(getName()); }
    @Override public final String getName() { return getClass().getSimpleName(); }
    public final String openerName() { return recipe().first; }
    public final String finisherName() { return recipe().second; }
    @Override public final Element getElement() {
        return switch (recipe().element) {
            case 0 -> Element.FIRE;
            case 1 -> Element.EARTH;
            case 2 -> Element.METAL;
            case 3 -> Element.AIR;
            case 4 -> Element.WATER;
            case 5 -> SpiritElement.DARK;
            default -> throw new IllegalStateException(getName());
        };
    }
    @Override public final boolean isHiddenAbility() { return com.projectsevenhavens.util.BloodCatalog.CooperativeMove.isHiddenAbility; } // The component slots are the binds.
    @Override public final boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.CooperativeMove.consumesSustainedStamina; }
    @Override public final boolean isEnabled() { return getConfig().getBoolean("TeamCombos." + getName() + ".Enabled", true); }
    @Override public final long getCooldown() {
        return BloodRules.linked_cooldown(getConfig().getLong("TeamCombos." + getName() + ".Cooldown", recipe().cooldown));
    }
    @Override public final String getDescription() { return recipe().description; }
    @Override public final String getInstructions() {
        return "Link once with /b teamcombo <player>. Stay within 12 blocks and in sight. "
                + recipe().instructions + " Stay on your slots." + (channelled()
                ? " Both hold Sneak as the moves meet. Release to stop." : " Sneak to cancel.");
    }
    @Override public final List<String> soloInstructions() {
        if (recipe() == TeamRecipe.BeifongAssault)
            return List.of("Use /b teamcombo solo. Hit the same wrapped target with MetalClips again, then hold Sneak.");
        return List.of("Use /b teamcombo solo. Cast " + openerName()
                + (openerName().equals(finisherName()) ? " again" : ", then use " + finisherName())
                + " and hit the visible trace within 6 seconds. Stay on the finishing slot."
                + (channelled() ? " Hold Sneak to maintain." : ""));
    }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public boolean isCollidable() { return com.projectsevenhavens.util.BloodCatalog.CooperativeMove.isCollidable; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.CooperativeMove.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.CooperativeMove.isExplosiveAbility; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.CooperativeMove.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.CooperativeMove.isHarmlessAbility; }

    /** Ordinary casts start and meet in the world. Only a prompted follow-up can claim a punch. */
    public static boolean punch(Player actor, BendingPlayer profile) {
        CooperativeMove move = TeamComboManager.recipe(actor);
        if (move == null) return false;
        int decision = BloodRules.united_input(move.committed, move.closing, move.channelled(),
                move.lastActor == actor, move.lastInput, getCurrentTick(), move.lastSlot,
                actor.getInventory().getHeldItemSlot());
        if (decision != 2) return decision == 1;
        var gate2224 = BloodGate.CooperativeMove_punch_gate1.observe(move.acceptsPunch(actor));
        if (gate2224.probe == 2) gate2224 = gate2224.observe(BendingListener.spiritInputReserved(actor, profile.getBoundAbilityName()));
        if (gate2224.accept()) return false;
        if (!move.maintained()) {
            move.remove();
            return false;
        }
        move.lastActor = actor;
        move.lastSlot = actor.getInventory().getHeldItemSlot();
        move.lastInput = getCurrentTick();
        move.trigger(actor);
        return true;
    }

    private boolean near(Player other) {
        var decision1047 = BloodGate.CooperativeMove_near_decision1.observe(TeamComboManager.teammates(player, other));
        if (decision1047.probe == 2) decision1047 = decision1047.observe(BloodRules.linked_reach(player.getLocation().distanceSquared(other.getLocation()), true));
        if (decision1047.probe == 3) decision1047 = decision1047.observe(player.hasLineOfSight(other));
        if (decision1047.probe == 4) decision1047 = decision1047.observe(other.hasLineOfSight(player));
        return decision1047.accept();
    }

    private boolean allowed(Player actor, BendingPlayer profile, String role, int slot, boolean selected, boolean starting) {
        CoreAbility component = null;
        long plan = Access.RULES[selected ? 1 : 0][starting ? 1 : 0];
        while (plan != 0) {
            boolean ok = switch ((int) plan & 15) {
                case BloodRules.LINKED_OP_PRESENT -> !isRemoved() && actor != null && actor.isOnline()
                        && actor.isValid() && !actor.isDead() && actor.getWorld() == world;
                case BloodRules.LINKED_OP_SESSION -> profile != null && BendingPlayer.getBendingPlayer(actor) == profile;
                case BloodRules.LINKED_OP_PERMISSION -> actor.hasPermission("bending.ability." + getName());
                case BloodRules.LINKED_OP_INPUT -> !BendingListener.useBlocked(actor);
                case BloodRules.LINKED_OP_OVERLAY -> !MultiAbilityManager.hasMultiAbilityBound(actor);
                case BloodRules.LINKED_OP_EQUIPMENT -> profile.canCurrentlyBendWithWeapons();
                case BloodRules.LINKED_OP_BINDING -> roleSlot(role, profile.getAbilities().get(slot + 1));
                case BloodRules.LINKED_OP_SELECTED -> slot == profile.getCurrentSlot()
                        && slot == actor.getInventory().getHeldItemSlot();
                case BloodRules.LINKED_OP_SITE -> CastChecks.permitted(this, actor.getLocation());
                case BloodRules.LINKED_OP_PARTNER -> actor == player
                        || !RegionProtection.isRegionProtected(actor, actor.getLocation(), this);
                case BloodRules.LINKED_OP_COMPONENT -> {
                    component = getAbility(role);
                    yield component != null && component.isEnabled();
                }
                case BloodRules.LINKED_OP_COOLDOWN -> !profile.isOnCooldown(getName());
                case BloodRules.LINKED_OP_BEND -> profile.canBendIgnoreBindsCooldowns(component);
                default -> throw new IllegalStateException("Unknown team access check");
            };
            if (!ok) return false;
            plan >>>= 4;
        }
        return true;
    }

    private static boolean roleSlot(String role, String binding) {
        if (role.equalsIgnoreCase(binding)) return true;
        if (!(getAbility(role) instanceof com.projectsevenhavens.ability.ComboAbility combo)) return false;
        var steps = combo.getCombination();
        var decision1048 = BloodGate.CooperativeMove_roleSlot_decision1.observe(steps != null);
        if (decision1048.probe == 2) decision1048 = decision1048.observe(steps.isEmpty());
        if (decision1048.probe == 3) decision1048 = decision1048.observe(steps.getLast().getAbilityName().equalsIgnoreCase(binding));
        return decision1048.accept();
    }

    /** Recheck the same live intersection (or solo trace) after start and protection hooks. */
    final boolean fuse(CoreAbility first, int slot, Player actor, CoreAbility last, Location at, Location tip,
                       Vector travel, BooleanSupplier validContact) {
        var liveBranch641 = BloodGate.CooperativeMove_fuse_branch1.observe(player == null);
        if (liveBranch641.probe == 2) liveBranch641 = liveBranch641.observe(bPlayer == null);
        if (liveBranch641.probe == 3) liveBranch641 = liveBranch641.observe(first.getPlayer() != player);
        if (liveBranch641.probe == 4) liveBranch641 = liveBranch641.observe(BloodTuning.Quota_CooperativeMoveCasts.admit(getAbilities(getClass()).size()));
        if (liveBranch641.probe == 5) liveBranch641 = liveBranch641.observe(actor == player ? !TeamComboManager.canSolo(actor) : !near(actor));
        if (liveBranch641.accept()) return false;
        world = player.getWorld();
        opener = first;
        finisher = last;
        meeting = at.clone();
        incoming = tip.clone();
        direction = travel.clone();
        firstSlot = slot;
        second = actor;
        teammate = BendingPlayer.getBendingPlayer(actor);
        if (teammate == null) return false;
        secondSlot = teammate.getCurrentSlot();
        int[] actions = new int[22];
        int count = BloodRules.linked_fusion(solo(), firstSlot, secondSlot, openerName().equals(finisherName()),
                first instanceof com.projectsevenhavens.earthbending.RaiseEarth, last != null, actions);
        var gate2225 = BloodGate.CooperativeMove_fuse_gate1.observe(count == 0);
        if (gate2225.probe == 2) gate2225 = gate2225.observe(allowed(player, bPlayer, openerName(), firstSlot, !solo(), true));
        if (gate2225.probe == 3) gate2225 = gate2225.observe(allowed(actor, teammate, finisherName(), secondSlot, true, true));
        if (gate2225.probe == 4) gate2225 = gate2225.observe(permittedContact());
        if (gate2225.probe == 5) gate2225 = gate2225.observe(validContact.getAsBoolean());
        if (gate2225.accept()) return false;
        try {
            start(false);
            String message = null;
            for (int i = 0; i < count; i++) {
                boolean proceed = switch (actions[i]) {
                    case 1 -> CastChecks.active(this);
                    case 2 -> TeamComboManager.connect(this, second);
                    case 3 -> prepare();
                    case 4 -> activate();
                    case 5 -> maintained();
                    case 6 -> permittedContact();
                    case 7 -> validContact.getAsBoolean();
                    case 8 -> TeamComboManager.linked(this, second);
                    case 9 -> near(actor);
                    case 10 -> first.getPlayer() == player;
                    case 11 -> CastChecks.active(first);
                    case 22 -> { CastChecks.active(first); yield true; } // Raised cells survive retirement.
                    case 12 -> CastChecks.active(last) && last.getPlayer() == actor;
                    case 13 -> !bPlayer.isOnCooldown(getName());
                    case 14 -> !teammate.isOnCooldown(getName());
                    case 15 -> {
                        if (!Stamina.payTeam(player, second, this, first, last)) yield false;
                        committed = getCurrentTick();
                        yield true;
                    }
                    case 16 -> { ComboManager.forget(player); yield true; }
                    case 17 -> { ComboManager.forget(second); yield true; }
                    case 18 -> { bPlayer.addCooldown(getName(), getCooldown()); yield true; }
                    case 19 -> { teammate.addCooldown(getName(), getCooldown()); yield true; }
                    case 20 -> {
                        message = UiColors.POSITIVE + teamComboName() + UiColors.TEXT + " · "
                                + (channelled() ? "Hold Sneak now. Release to stop." : recipe().instructions);
                        player.sendMessage(message);
                        yield true;
                    }
                    case 21 -> { second.sendMessage(message); yield true; }
                    default -> throw new IllegalStateException("Unknown team fusion action");
                };
                if (!proceed) return false;
            }
            return true;
        } finally {
            var effectGate426 = BloodGate.CooperativeMove_fuse_effect1.observe(committed < 0);
            if (effectGate426.probe == 2) effectGate426 = effectGate426.observe(isStarted());
            if (effectGate426.accept()) remove();
        }
    }

    private boolean permittedContact() {
        var policy = BloodGate.CooperativeMove_permittedContact;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> CastChecks.permitted(this, meeting);
                case 2 -> CastChecks.permitted(this, incoming);
                case 3 -> solo();
                case 4 -> RegionProtection.isRegionProtected(second, meeting, this);
                case 5 -> RegionProtection.isRegionProtected(second, incoming, this);
                case 6 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    protected final boolean maintained() {
        for (int checks = Access.MAINTAIN; checks != 0; checks >>>= 4) {
            boolean ok = switch (checks & 15) {
                case BloodRules.FINALFLOWFRONT_OP_ACTIVE -> CastChecks.active(this);
                case BloodRules.FINALFLOWFRONT_OP_ENABLED -> isEnabled();
                case BloodRules.FINALFLOWFRONT_OP_LINKED -> TeamComboManager.linked(this, second);
                case BloodRules.FINALFLOWFRONT_OP_DISTANCE -> solo()
                        || BloodRules.linked_reach(player.getLocation().distanceSquared(second.getLocation()), false);
                case BloodRules.FINALFLOWFRONT_OP_OPENER -> allowed(player, bPlayer, openerName(), firstSlot, !solo(), false);
                case BloodRules.FINALFLOWFRONT_OP_FINISHER -> allowed(second, teammate, finisherName(), secondSlot, true, false);
                case BloodRules.FINALFLOWFRONT_OP_SURVIVED -> !isRemoved();
                default -> throw new IllegalStateException("Unknown team maintenance check");
            };
            if (!ok) return false;
        }
        return true;
    }

    @Override public final void progress() {
        if (!maintained()) { remove(); return; }
        if (committed < 0) return;
        boolean held = channelled();
        int tick = BloodRules.team_progress(getCurrentTick(), committed, held,
                held && player.isSneaking(), held && second.isSneaking(), channelClock);
        if (tick < 0) remove();
        else if (tick > 0) advance(tick);
    }

    @Override public final void remove() {
        var gate2226 = BloodGate.CooperativeMove_remove_gate1.observe(closing);
        if (gate2226.probe == 2) gate2226 = gate2226.observe(isRemoved());
        if (gate2226.probe == 3) gate2226 = gate2226.observe(player == null);
        if (gate2226.accept()) return;
        closing = true;
        TeamComboManager.end(this);
        try { super.remove(); } finally { cleanup(); }
    }
}
