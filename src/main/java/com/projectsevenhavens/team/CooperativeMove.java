package com.projectsevenhavens.team;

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
    private static final int MAX_ACTIVE = 240, RANGE = 12;
    private World world;
    private Player second, lastActor;
    private CoreAbility opener, finisher;
    private Location meeting, incoming;
    private Vector direction;
    private BendingPlayer teammate;
    private int firstSlot, secondSlot, lastSlot;
    private long committed = -1, lastInput = -1;
    private boolean closing;
    private long channelStart = -1;
    private boolean heldFirst, heldSecond;
    public final boolean channelled() { return recipe().sustained(); }
    protected final boolean holdingChannel() {
        return channelStart >= 0 && !closing && player.isSneaking() && second.isSneaking();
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
    protected final boolean solo() { return second != null && second == player; }

    protected final boolean enemy(LivingEntity target) {
        return second != null && target != null && target != player && target != second && CastChecks.enemy(this, target)
                && (solo() || !BendingBoardManager.isTeammate(second, target)
                    && !RegionProtection.isRegionProtected(second, target.getLocation(), this));
    }

    private TeamRecipe recipe() { return TeamRecipe.valueOf(getName()); }
    @Override public final String getName() { return getClass().getSimpleName(); }
    public final String openerName() { return recipe().first; }
    public final String finisherName() { return recipe().second; }
    @Override public final Element getElement() {
        return switch (recipe()) {
            case DragonDance -> Element.FIRE;
            case TidalFault, MoltenSiege, BreakingPoint, SiegePillar, PalaceBreach, Colossus -> Element.EARTH;
            case BeifongAssault -> Element.METAL;
            case AirNation, CycloneShield -> Element.AIR;
            case Cloudburst, Thunderstorm, Slurry, WaterSaw, CloudBending -> Element.WATER;
            case Eclipse -> SpiritElement.DARK;
        };
    }
    @Override public final boolean isHiddenAbility() { return true; } // The component slots are the binds.
    @Override public final boolean consumesSustainedStamina() { return false; }
    @Override public final boolean isEnabled() { return getConfig().getBoolean("TeamCombos." + getName() + ".Enabled", true); }
    @Override public final long getCooldown() {
        return Math.max(0, getConfig().getLong("TeamCombos." + getName() + ".Cooldown", recipe().cooldown));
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
    @Override public boolean isCollidable() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }

    /** Ordinary casts start and meet in the world. Only a prompted follow-up can claim a punch. */
    public static boolean punch(Player actor, BendingPlayer profile) {
        CooperativeMove move = TeamComboManager.recipe(actor);
        if (move == null || move.closing || move.committed < 0) return false;
        if (move.lastActor == actor && move.lastInput == getCurrentTick()
                && move.lastSlot == actor.getInventory().getHeldItemSlot()) return true;
        if (move.channelled()) return true;
        if (!move.acceptsPunch(actor) || BendingListener.spiritInputReserved(actor, profile.getBoundAbilityName())) return false;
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
        return TeamComboManager.teammates(player, other)
                && player.getLocation().distanceSquared(other.getLocation()) <= RANGE * RANGE
                && player.hasLineOfSight(other) && other.hasLineOfSight(player);
    }

    private boolean allowed(Player actor, BendingPlayer profile, String role, int slot, boolean selected, boolean starting) {
        if (isRemoved() || actor == null || !actor.isOnline() || !actor.isValid() || actor.isDead() || actor.getWorld() != world
                || profile == null || BendingPlayer.getBendingPlayer(actor) != profile
                || !actor.hasPermission("bending.ability." + getName()) || BendingListener.useBlocked(actor)
                || MultiAbilityManager.hasMultiAbilityBound(actor) || selected && !profile.canCurrentlyBendWithWeapons()
                || !roleSlot(role, profile.getAbilities().get(slot + 1))
                || selected && (slot != profile.getCurrentSlot() || slot != actor.getInventory().getHeldItemSlot())
                || !CastChecks.permitted(this, actor.getLocation())
                || actor != player && RegionProtection.isRegionProtected(actor, actor.getLocation(), this)) return false;
        CoreAbility component = getAbility(role);
        if (component == null || !component.isEnabled()) return false;
        // A live projectile will normally already have put its own ability on cooldown.
        return (!starting || !profile.isOnCooldown(getName())) && profile.canBendIgnoreBindsCooldowns(component);
    }

    private static boolean roleSlot(String role, String binding) {
        if (role.equalsIgnoreCase(binding)) return true;
        if (!(getAbility(role) instanceof com.projectsevenhavens.ability.ComboAbility combo)) return false;
        var steps = combo.getCombination();
        return steps != null && !steps.isEmpty() && steps.getLast().getAbilityName().equalsIgnoreCase(binding);
    }

    /** Recheck the same live intersection (or solo trace) after start and protection hooks. */
    final boolean fuse(CoreAbility first, int slot, Player actor, CoreAbility last, Location at, Location tip,
                       Vector travel, BooleanSupplier validContact) {
        if (player == null || bPlayer == null || first.getPlayer() != player || getAbilities(getClass()).size() >= 64
                || (actor == player ? !TeamComboManager.canSolo(actor) : !near(actor))) return false;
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
        if (solo() && firstSlot == secondSlot && !openerName().equals(finisherName()) || !allowed(player, bPlayer, openerName(), firstSlot, !solo(), true)
                || !allowed(actor, teammate, finisherName(), secondSlot, true, true)
                || !permittedContact() || !validContact.getAsBoolean()) return false;
        try {
            start(false);
            if (!CastChecks.active(this) || !TeamComboManager.connect(this, second) || !prepare()
                    || !CastChecks.active(this) || !activate() || !maintained() || !permittedContact()
                    || !validContact.getAsBoolean() || !TeamComboManager.linked(this, second) || !solo() && !near(actor)
                    || first.getPlayer() != player || !solo() && !CastChecks.active(first)
                            && !(first instanceof com.projectsevenhavens.earthbending.RaiseEarth)
                    || last != null && (!CastChecks.active(last) || last.getPlayer() != actor)
                    || bPlayer.isOnCooldown(getName()) || teammate.isOnCooldown(getName())) return false;
            if (!Stamina.payTeam(player, second, this, first, last)) return false;
            committed = getCurrentTick();
            ComboManager.forget(player);
            if (!solo()) ComboManager.forget(second);
            bPlayer.addCooldown(getName(), getCooldown());
            if (!solo()) teammate.addCooldown(getName(), getCooldown());
            String message = UiColors.POSITIVE + teamComboName() + UiColors.TEXT + " · "
                    + (channelled() ? "Hold Sneak now. Release to stop." : recipe().instructions);
            player.sendMessage(message);
            if (!solo()) second.sendMessage(message);
            return true;
        } finally {
            if (committed < 0 && isStarted()) remove();
        }
    }

    private boolean permittedContact() {
        return CastChecks.permitted(this, meeting) && CastChecks.permitted(this, incoming)
                && (solo() || !RegionProtection.isRegionProtected(second, meeting, this)
                    && !RegionProtection.isRegionProtected(second, incoming, this)) && !isRemoved();
    }

    protected final boolean maintained() {
        if (!CastChecks.active(this) || !isEnabled() || !TeamComboManager.linked(this, second)
                || !solo() && player.getLocation().distanceSquared(second.getLocation()) > 32 * 32) return false;
        return allowed(player, bPlayer, openerName(), firstSlot, !solo(), false)
                && allowed(second, teammate, finisherName(), secondSlot, true, false) && !isRemoved();
    }

    @Override public final void progress() {
        if (!maintained()) { remove(); return; }
        if (committed < 0) return;
        long age = getCurrentTick() - committed;
        if (channelled()) {
            boolean a = player.isSneaking(), b = second.isSneaking();
            if (heldFirst && !a || heldSecond && !b) { remove(); return; }
            heldFirst |= a;
            heldSecond |= b;
            if (!a || !b) {
                if (age >= 12) remove();
                return;
            }
            if (channelStart < 0) channelStart = getCurrentTick();
            age = getCurrentTick() - channelStart + 1;
        }
        if (age > MAX_ACTIVE) remove();
        else if (age > 0) advance((int) age);
    }

    @Override public final void remove() {
        if (closing || isRemoved() || player == null) return;
        closing = true;
        TeamComboManager.end(this);
        try { super.remove(); } finally { cleanup(); }
    }
}
