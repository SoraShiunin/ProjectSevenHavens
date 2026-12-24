package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import org.bukkit.entity.Player;

/** Input ownership for existing Earth casts. Hotbar events use zero-based slots, binds use one-based slots. */
public final class EarthInput {
	private EarthInput() {}

	static boolean bound(Player player, int slot, String name) {
		var saved = MultiAbilityManager.playerAbilities.get(player);
		var bending = BendingPlayer.getBendingPlayer(player);
		return bending != null && name.equalsIgnoreCase((saved != null ? saved : bending.getAbilities()).get(slot));
	}

	public static boolean reserves(Player player, String selected) {
		if (!"EarthSurf".equalsIgnoreCase(selected) && CoreAbility.hasAbility(player, EarthSurf.class)) return true;
		if (reservesRelease(player, selected)) return true;
		Shockwave wave = CoreAbility.getAbility(player, Shockwave.class);
		if (wave != null && wave.charging() && !"Shockwave".equalsIgnoreCase(selected)) return true;
		EarthGrab grab = CoreAbility.getAbility(player, EarthGrab.class);
		if (grab != null && grab.getMode() == EarthGrab.GrabMode.DRAG && !"EarthGrab".equalsIgnoreCase(selected)) return true;
		if (!"EarthTunnel".equalsIgnoreCase(selected) && CoreAbility.hasAbility(player, EarthTunnel.class)) return true;
		if (!"EarthSmash".equalsIgnoreCase(selected)) {
			for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class))
				if (smash.getState() == EarthSmash.State.FLYING || smash.getState() == EarthSmash.State.GRABBED) return true;
		}
		if (!"LavaFlow".equalsIgnoreCase(selected)) {
			for (LavaFlow flow : CoreAbility.getAbilities(player, LavaFlow.class))
				if (flow.getType() == LavaFlow.AbilityType.SHIFT && !flow.isRemoving()) return true;
		}
		return false;
	}

	public static boolean reservesRelease(Player player, String selected) {
		if (!"Catapult".equalsIgnoreCase(selected) && Catapult.pending(player) != null) return true;
		EarthArmor armor = CoreAbility.getAbility(player, EarthArmor.class);
		if (armor != null && !armor.isFormed() && !"EarthArmor".equalsIgnoreCase(selected)) return true;
		if (!"EarthSmash".equalsIgnoreCase(selected)) {
			for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class))
				if (smash.getState() == EarthSmash.State.LIFTING || smash.getState() == EarthSmash.State.START) return true;
		}
		return false;
	}

	public static void release(Player player) {
		EarthSurf surf = CoreAbility.getAbility(player, EarthSurf.class);
		if (surf != null) surf.remove();
		EarthGrab grab = CoreAbility.getAbility(player, EarthGrab.class);
		if (grab != null && grab.getMode() == EarthGrab.GrabMode.DRAG) grab.remove();
		EarthTunnel tunnel = CoreAbility.getAbility(player, EarthTunnel.class);
		if (tunnel != null) tunnel.finishDrill();
		for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class)) smash.releaseInput();
		var clips = CoreAbility.getAbility(player, com.projectsevenhavens.earthbending.metal.MetalClips.class);
		if (clips != null) clips.releaseControl();
		Catapult pending = Catapult.pending(player);
		if (pending != null) pending.releaseInput();
		Shockwave wave = CoreAbility.getAbility(player, Shockwave.class);
		if (wave != null) wave.releaseInput();
		for (LavaFlow flow : CoreAbility.getAbilities(player, LavaFlow.class)) flow.releaseRadial();
	}

	public static void originalBindingChanged(Player player, int slot, String replacement) {
		var profile = BendingPlayer.getBendingPlayer(player);
		originalBindingChanged(player, slot, profile == null ? null : profile.savedBinds().get(slot), replacement);
	}

	public static void originalBindingChanged(Player player, int slot, String old, String replacement) {
		if ("MetalClips".equalsIgnoreCase(old) && !"MetalClips".equalsIgnoreCase(replacement)) {
			var clips = CoreAbility.getAbility(player, com.projectsevenhavens.earthbending.metal.MetalClips.class);
			if (clips != null) clips.cancelWindup(slot - 1);
		}
		EarthSurf surf = CoreAbility.getAbility(player, EarthSurf.class);
		if (surf != null && surf.slot == slot && !"EarthSurf".equalsIgnoreCase(replacement)) surf.remove();
		Pull pull = CoreAbility.getAbility(player, Pull.class);
		if (pull != null && pull.slot == slot && !"Pull".equalsIgnoreCase(replacement)) pull.remove();
		Shockwave wave = CoreAbility.getAbility(player, Shockwave.class);
		if (wave != null && wave.charging() && wave.castSlot == slot && !"Shockwave".equalsIgnoreCase(replacement)) wave.remove();
		Catapult pending = Catapult.pending(player);
		if (pending != null && pending.castSlot == slot && !"Catapult".equalsIgnoreCase(replacement)) pending.remove();
		for (EarthGrab grab : CoreAbility.getAbilities(player, EarthGrab.class))
			if (grab.castSlot == slot && grab.getMode() != EarthGrab.GrabMode.TRAP && !"EarthGrab".equalsIgnoreCase(replacement)) grab.remove();
		if ("EarthArmor".equalsIgnoreCase(old) && !"EarthArmor".equalsIgnoreCase(replacement)) {
			EarthArmor armor = CoreAbility.getAbility(player, EarthArmor.class);
			if (armor != null && armor.castSlot == slot) armor.remove();
		}
		if ("EarthTunnel".equalsIgnoreCase(old) && !"EarthTunnel".equalsIgnoreCase(replacement)) {
			EarthTunnel tunnel = CoreAbility.getAbility(player, EarthTunnel.class);
			if (tunnel != null && tunnel.castSlot == slot) tunnel.finishDrill();
		}
		if (!"EarthBlast".equalsIgnoreCase(replacement))
			for (EarthBlast blast : CoreAbility.getAbilities(player, EarthBlast.class))
				if (!blast.isProgressing() && blast.castSlot == slot) blast.remove();
		if (!"EarthSmash".equalsIgnoreCase(replacement))
			for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class))
				if ((smash.tiedToSlot() || smash.getState() == EarthSmash.State.FLYING) && smash.castSlot == slot) smash.remove();
	}

	public static void slotChanged(Player player, int selected) {
		if (selected != player.getInventory().getHeldItemSlot()) {
			var clips = CoreAbility.getAbility(player, com.projectsevenhavens.earthbending.metal.MetalClips.class);
			if (clips != null) clips.cancelWindup(player.getInventory().getHeldItemSlot());
		}
		EarthSurf surf = CoreAbility.getAbility(player, EarthSurf.class);
		if (surf != null && surf.slot != selected + 1) surf.remove();
		for (EarthBlast blast : CoreAbility.getAbilities(player, EarthBlast.class))
			if (!blast.isProgressing() && blast.castSlot != selected + 1) blast.remove();
		for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class))
			if (smash.tiedToSlot() && smash.castSlot != selected + 1) smash.remove();
	}
}
