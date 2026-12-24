package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.spirit.ability.dark.combo.Nightmare;
import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.board.BendingBoardManager;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Original slots use PSH's one-based permanent bindings, never a temporary multi-ability bar. */
public final class DarkInputs {
    private DarkInputs() {}

    private record Opening(Class<? extends CoreAbility> type, java.util.UUID owner) {}
    private static final java.util.Set<Opening> OPENING = new java.util.HashSet<>();

    /** Reserve capacity before the cancellable start event can attempt another cast. */
    public static boolean begin(CoreAbility cast, int limit) {
        Player player = cast.getPlayer();
        if ((cast instanceof Corruption || cast instanceof Nightmare) && !canHoldField(player)) return false;
        Class<? extends CoreAbility> type = cast.getClass();
        Opening pending = new Opening(type, player.getUniqueId());
        if (CoreAbility.getAbilities(type).size() + OPENING.stream().filter(key -> key.type() == type).count() >= limit
                || !OPENING.add(pending)) return false;
        try {
            cast.start();
            return cast.isStarted() && !cast.isRemoved();
        } finally {
            OPENING.remove(pending);
        }
    }

    private static Corruption heldField(Player player) {
        for (var field : CoreAbility.getAbilities(player, Corruption.class)) if (field.holding()) return field;
        return null;
    }

    private static Nightmare heldNightmare(Player player) {
        for (var curse : CoreAbility.getAbilities(player, Nightmare.class)) if (curse.holding()) return curse;
        return null;
    }

    private static Echoes heldEchoes(Player player) {
        var cast = CoreAbility.getAbility(player, Echoes.class);
        return cast != null && cast.holding() ? cast : null;
    }

    /** A released field no longer owns input, even while its effects are still running. */
    public static boolean canHoldField(Player player) {
        return !OPENING.contains(new Opening(Corruption.class, player.getUniqueId()))
                && !OPENING.contains(new Opening(Nightmare.class, player.getUniqueId()))
                && heldField(player) == null && heldNightmare(player) == null
                && CoreAbility.getAbilities(player, Corruption.class).size() + CoreAbility.getAbilities(player, Nightmare.class).size() < 32;
    }

    record Binding(World world, int slot) {
        static Binding take(Player player) {
            return player == null ? null : new Binding(player.getWorld(), player.getInventory().getHeldItemSlot() + 1);
        }

        boolean valid(CoreAbility cast) {
            Player player = cast.getPlayer();
            return world == player.getWorld() && cast.getName().equalsIgnoreCase(bound(player, slot));
        }
    }

    private static String bound(Player player, int slot) {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        if (saved != null) return saved.get(slot);
        var profile = BendingPlayer.getBendingPlayer(player);
        return profile == null ? null : profile.getAbilities().get(slot);
    }

    public static boolean opponent(CoreAbility cast, LivingEntity target) {
        Player player = cast.getPlayer();
        // canHarm checks both protected points and the owner's pets. Non-player
        // allies also participate in scoreboard teams, even with a private HUD.
        return !cast.isRemoved() && Methods.canHarm(cast, target)
                && (target instanceof Player || !BendingBoardManager.isTeammate(player, target))
                && !cast.isRemoved();
    }

    public static boolean visibleOpponent(CoreAbility cast, LivingEntity target, org.bukkit.Location origin) {
        return origin.getWorld() == target.getWorld() && opponent(cast, target)
                && com.projectsevenhavens.airbending.AirMovementRoute.clear(cast, origin,
                        target.getBoundingBox().getCenter().subtract(origin.toVector()), .05)
                && !cast.isRemoved();
    }

    public static boolean reservesRelease(Player player, String boundName) {
        return player != null && CoreAbility.hasAbility(player, Strike.class);
    }

    public static boolean reserves(Player player, String boundName) {
        if (player == null) return false;
        if (reservesRelease(player, boundName) || CoreAbility.hasAbility(player, Shadow.class)
                || CoreAbility.hasAbility(player, Onslaught.class)
                || CoreAbility.hasAbility(player, Intoxicate.class)
                || (!"Sap".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, Sap.class))) return true;
        return heldField(player) != null || heldNightmare(player) != null || heldEchoes(player) != null;
    }

    public static void release(Player player) {
        var field = heldField(player);
        var nightmare = heldNightmare(player);
        var echoes = heldEchoes(player);
        var shadow = CoreAbility.getAbility(player, Shadow.class);
        end(CoreAbility.getAbility(player, Intoxicate.class));
        end(CoreAbility.getAbility(player, Onslaught.class));
        end(CoreAbility.getAbility(player, Sap.class));
        if (field != null) field.release();
        if (nightmare != null) nightmare.release();
        if (echoes != null) echoes.release();
        if (shadow != null) shadow.release();
    }

    public static void slotChanged(Player player, int newSlot) {
        if (player.getInventory().getHeldItemSlot() == newSlot) return;
        end(CoreAbility.getAbility(player, Strike.class));
        end(heldEchoes(player));
        end(CoreAbility.getAbility(player, Sap.class));
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
		bindingChanged(player, slot, bound(player, slot), replacement);
	}

	public static void bindingChanged(Player player, int slot, String old, String replacement) {
        if (slot < 1 || slot > 9) return;
        var strike = CoreAbility.getAbility(player, Strike.class);
        var sap = CoreAbility.getAbility(player, Sap.class);
        var shadow = CoreAbility.getAbility(player, Shadow.class);
        var shackle = CoreAbility.getAbility(player, Shackle.class);
        var rush = CoreAbility.getAbility(player, Onslaught.class);
        var pulse = CoreAbility.getAbility(player, Intoxicate.class);
        var echoes = heldEchoes(player);
        if (echoes != null) check(echoes, echoes.castSlot(), slot, replacement);
        var field = heldField(player);
        if (strike != null) check(strike, strike.binding.slot(), slot, replacement);
        if (sap != null) check(sap, sap.castSlot, slot, replacement);
        if (shadow != null) check(shadow, shadow.binding.slot(), slot, replacement);
        if (shackle != null) check(shackle, shackle.binding.slot(), slot, replacement);
        if (rush != null) check(rush, rush.binding.slot(), slot, replacement);
        if (pulse != null) check(pulse, pulse.binding.slot(), slot, replacement);
        if (field != null && field.holding()) check(field, field.binding.slot(), slot, replacement);
        if (old == null || old.equalsIgnoreCase(replacement)) return;
        var profile = BendingPlayer.getBendingPlayer(player);
        if (profile != null && profile.getStance() instanceof CoreAbility stance
                && (stance instanceof WildsSpiritStance || stance instanceof MaliceStance)
                && old.equalsIgnoreCase(stance.getName())) end(stance);
        if ("Berserker".equalsIgnoreCase(old)) end(CoreAbility.getAbility(player, Berserker.class));
        if ("Overtake".equalsIgnoreCase(old)) end(CoreAbility.getAbility(player, Overtake.class));
    }

    private static void check(CoreAbility cast, int original, int slot, String replacement) {
        if (original == slot && !cast.getName().equalsIgnoreCase(replacement)) end(cast);
    }

    private static void end(CoreAbility cast) {
        if (cast != null && !cast.isRemoved()) cast.remove();
    }
}
