package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.spirit.ability.dark.combo.Nightmare;
import com.projectsevenhavens.spirit.ability.dark.combo.Overtake;
import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Original slots use PSH's one-based permanent bindings, never a temporary multi-ability bar. */
public final class DarkInputs {
    private DarkInputs() {}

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
        return !(target instanceof ArmorStand) && !target.isInvulnerable() && !target.hasMetadata("BendingImmunity")
                && (!(target instanceof Player other) || other.getGameMode() != GameMode.CREATIVE
                    && other.getGameMode() != GameMode.SPECTATOR && player.canSee(other))
                && Methods.canTargetOpponent(player, target, cast)
                && !com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(cast,
                        target.getBoundingBox().getCenter().toLocation(target.getWorld()));
    }

    public static boolean reservesRelease(Player player, String boundName) {
        return player != null && CoreAbility.hasAbility(player, Strike.class);
    }

    public static boolean reserves(Player player, String boundName) {
        if (player == null) return false;
        if (reservesRelease(player, boundName) || CoreAbility.hasAbility(player, Shadow.class)
                || CoreAbility.hasAbility(player, Onslaught.class)
                || (!"Sap".equalsIgnoreCase(boundName) && CoreAbility.hasAbility(player, Sap.class))) return true;
        var field = CoreAbility.getAbility(player, Corruption.class);
        var nightmare = CoreAbility.getAbility(player, Nightmare.class);
        return field != null && field.holding() || nightmare != null && nightmare.holding();
    }

    public static void release(Player player) {
        var field = CoreAbility.getAbility(player, Corruption.class);
        var nightmare = CoreAbility.getAbility(player, Nightmare.class);
        var shadow = CoreAbility.getAbility(player, Shadow.class);
        end(CoreAbility.getAbility(player, Intoxicate.class));
        end(CoreAbility.getAbility(player, Onslaught.class));
        end(CoreAbility.getAbility(player, Sap.class));
        if (field != null) field.release();
        if (nightmare != null) nightmare.release();
        if (shadow != null) shadow.release();
    }

    public static void slotChanged(Player player, int newSlot) {
        if (player.getInventory().getHeldItemSlot() == newSlot) return;
        end(CoreAbility.getAbility(player, Strike.class));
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
        if (strike != null) check(strike, strike.binding.slot(), slot, replacement);
        if (sap != null) check(sap, sap.castSlot, slot, replacement);
        if (shadow != null) check(shadow, shadow.binding.slot(), slot, replacement);
        if (shackle != null) check(shackle, shackle.binding.slot(), slot, replacement);
        if (rush != null) check(rush, rush.binding.slot(), slot, replacement);
        if (pulse != null) check(pulse, pulse.binding.slot(), slot, replacement);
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
