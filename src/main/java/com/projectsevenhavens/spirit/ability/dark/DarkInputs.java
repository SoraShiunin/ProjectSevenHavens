package com.projectsevenhavens.spirit.ability.dark;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        var gate1684 = BloodGate.DarkInputs_begin_gate1.observe(cast instanceof Corruption);
        if (gate1684.probe == 2) gate1684 = gate1684.observe(cast instanceof Nightmare);
        if (gate1684.probe == 3) gate1684 = gate1684.observe(canHoldField(player));
        if (gate1684.accept()) return false;
        Class<? extends CoreAbility> type = cast.getClass();
        Opening pending = new Opening(type, player.getUniqueId());
        if (!BloodRules.malice_capacity(CoreAbility.getAbilities(type).size(),
                OPENING.stream().filter(key -> key.type() == type).count(), limit)
                || !OPENING.add(pending)) return false;
        try {
            cast.start();
            var decision848 = BloodGate.DarkInputs_begin_decision1.observe(cast.isStarted());
            if (decision848.probe == 2) decision848 = decision848.observe(cast.isRemoved());
            return decision848.accept();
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
        return BloodRules.malice_field_slot(OPENING.contains(new Opening(Corruption.class, player.getUniqueId())),
                OPENING.contains(new Opening(Nightmare.class, player.getUniqueId())),
                heldField(player) != null, heldNightmare(player) != null,
                CoreAbility.getAbilities(player, Corruption.class).size(), CoreAbility.getAbilities(player, Nightmare.class).size());
    }

    record Binding(World world, int slot) {
        static Binding take(Player player) {
            return player == null ? null : new Binding(player.getWorld(), player.getInventory().getHeldItemSlot() + 1);
        }

        boolean valid(CoreAbility cast) {
            Player player = cast.getPlayer();
            var decision849 = BloodGate.DarkInputs_valid_decision1.observe(world == player.getWorld());
            if (decision849.probe == 2) decision849 = decision849.observe(cast.getName().equalsIgnoreCase(bound(player, slot)));
            return decision849.accept();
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
        var policy = BloodGate.DarkInputs_visibleOpponent;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> origin.getWorld() == target.getWorld();
                case 2 -> opponent(cast, target);
                case 3 -> com.projectsevenhavens.airbending.AirMovementRoute.clear(cast, origin, target.getBoundingBox().getCenter().subtract(origin.toVector()), .05);
                case 4 -> cast.isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean reservesRelease(Player player, String boundName) {
        var policy = BloodGate.DarkInputs_reservesRelease;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> player != null;
                case 2 -> CoreAbility.hasAbility(player, Strike.class);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static boolean reserves(Player player, String boundName) {
        if (player == null) return false;
        return BloodRules.malice_claim(reservesRelease(player, boundName), CoreAbility.hasAbility(player, Shadow.class),
                CoreAbility.hasAbility(player, Onslaught.class), CoreAbility.hasAbility(player, Intoxicate.class),
                "Sap".equalsIgnoreCase(boundName), CoreAbility.hasAbility(player, Sap.class),
                heldField(player) != null, heldNightmare(player) != null, heldEchoes(player) != null);
    }

    public static void release(Player player) {
        var field = heldField(player);
        var nightmare = heldNightmare(player);
        var echoes = heldEchoes(player);
        var shadow = CoreAbility.getAbility(player, Shadow.class);
        long plan = BloodRules.darkdrive_release(field != null, nightmare != null, echoes != null, shadow != null);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DARKDRIVE_OP_INTOXICATE -> end(CoreAbility.getAbility(player, Intoxicate.class));
                case BloodRules.DARKDRIVE_OP_ONSLAUGHT -> end(CoreAbility.getAbility(player, Onslaught.class));
                case BloodRules.DARKDRIVE_OP_SAP -> end(CoreAbility.getAbility(player, Sap.class));
                case BloodRules.DARKDRIVE_OP_FIELD -> field.release();
                case BloodRules.DARKDRIVE_OP_NIGHTMARE -> nightmare.release();
                case BloodRules.DARKDRIVE_OP_ECHOES -> echoes.release();
                case BloodRules.DARKDRIVE_OP_SHADOW -> shadow.release();
                default -> throw new IllegalStateException("Unknown dark release");
            }
        }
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
        long tail = BloodRules.darkdrive_binding(slot, old != null && !old.equalsIgnoreCase(replacement),
                "Berserker".equalsIgnoreCase(old), "Overtake".equalsIgnoreCase(old));
        if (tail < 0) return;
        var strike = CoreAbility.getAbility(player, Strike.class);
        var sap = CoreAbility.getAbility(player, Sap.class);
        var shadow = CoreAbility.getAbility(player, Shadow.class);
        var shackle = CoreAbility.getAbility(player, Shackle.class);
        var rush = CoreAbility.getAbility(player, Onslaught.class);
        var pulse = CoreAbility.getAbility(player, Intoxicate.class);
        var echoes = heldEchoes(player);
        if (echoes != null) check(echoes, echoes.castSlot(), slot, replacement);
        var field = heldField(player);
        long plan = BloodRules.darkdrive_slots(slot, strike == null ? 0 : strike.binding.slot(),
                sap == null ? 0 : sap.castSlot, shadow == null ? 0 : shadow.binding.slot(),
                shackle == null ? 0 : shackle.binding.slot(), rush == null ? 0 : rush.binding.slot(),
                pulse == null ? 0 : pulse.binding.slot(), field != null, tail);
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.DARKDRIVE_OP_STRIKE -> check(strike, replacement);
                case BloodRules.DARKDRIVE_OP_SAP -> check(sap, replacement);
                case BloodRules.DARKDRIVE_OP_SHADOW -> check(shadow, replacement);
                case BloodRules.DARKDRIVE_OP_SHACKLE -> check(shackle, replacement);
                case BloodRules.DARKDRIVE_OP_ONSLAUGHT -> check(rush, replacement);
                case BloodRules.DARKDRIVE_OP_INTOXICATE -> check(pulse, replacement);
                case BloodRules.DARKDRIVE_OP_FIELD -> {
                    if (field.holding()) check(field, field.binding.slot(), slot, replacement);
                }
                case BloodRules.DARKDRIVE_OP_STANCE -> {
                    var profile = BendingPlayer.getBendingPlayer(player);
                    if (profile != null && profile.getStance() instanceof CoreAbility stance
                            && (stance instanceof WildsSpiritStance || stance instanceof MaliceStance)
                            && old.equalsIgnoreCase(stance.getName())) end(stance);
                }
                case BloodRules.DARKDRIVE_OP_BERSERKER -> end(CoreAbility.getAbility(player, Berserker.class));
                case BloodRules.DARKDRIVE_OP_OVERTAKE -> end(CoreAbility.getAbility(player, Overtake.class));
                default -> throw new IllegalStateException("Unknown dark binding change");
            }
        }
    }

    private static void check(CoreAbility cast, int original, int slot, String replacement) {
        if (original == slot) check(cast, replacement);
    }

    private static void check(CoreAbility cast, String replacement) {
        if (!cast.getName().equalsIgnoreCase(replacement)) end(cast);
    }

    private static void end(CoreAbility cast) {
        var effectGate293 = BloodGate.DarkInputs_end_effect1.observe(cast != null);
        if (effectGate293.probe == 2) effectGate293 = effectGate293.observe(cast.isRemoved());
        if (effectGate293.accept()) cast.remove();
    }
}
