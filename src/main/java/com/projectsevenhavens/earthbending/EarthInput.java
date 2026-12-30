package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import org.bukkit.entity.Player;
import com.projectsevenhavens.wilds.WildsInput.Action;

/** Input ownership for existing Earth casts. Hotbar events use zero-based slots, binds use one-based slots. */
public final class EarthInput {
	private EarthInput() {}

	static boolean bound(Player player, int slot, String name) {
		var saved = MultiAbilityManager.playerAbilities.get(player);
		var bending = BendingPlayer.getBendingPlayer(player);
		return bending != null && name.equalsIgnoreCase((saved != null ? saved : bending.getAbilities()).get(slot));
	}

	// Stable IDs shared with shell_gesture. Input adapters own only the live cast and Bukkit effects.
	public enum Intent {
		PASS, CONSUME, START, RELEASE, REMOVE, RETURN_SHARD, ADD_SOURCE,
		STRIKE, RECALL, TAP, HOLD, CLOSE_CRACK, PUNCH_OVERLAY, SNEAK_OVERLAY, SAVE_PRESS
	}

	public enum Technique {
		EarthKick(0), EarthLaunch(1), EarthLine(2), EarthShard(3), Fissure(4),
		LavaFlux(5), LavaDisc(6), LavaThrow(7), OrePull(8),
		QuickWeld(9), MetalGloves(10), MetalStrips(11), Shrapnel(12), Repressure(13),
		ShapeIce(14), ShapeEarth(15), Shockwave(16), Bulldoze(17),
		Dig(18), EarthMole(19), SandDome(20), SandSurge(21), EarthSurf(22);

		private final int id;
		private static final Intent[] INTENTS = Intent.values();
		Technique(int id) { this.id = id; }

		public Intent plan(Action action, boolean active, boolean alternate) {
			int gesture = action == Action.PUNCH ? 1 : action == Action.SNEAK_DOWN ? 2 : action == Action.SNEAK_UP ? 3 : 0;
			return INTENTS[com.projectsevenhavens.util.BloodRules.shell_gesture(id, gesture, active, alternate)];
		}
	}

	public static boolean reserves(Player player, String selected) {
		return reserved(player, selected, false);
	}

	public static boolean reservesRelease(Player player, String selected) {
		return reserved(player, selected, true);
	}

	// Each native table depends only on the binding text, never on a player or cast.
	private static final java.util.concurrent.ConcurrentMap<String, int[]> ROUTES = new java.util.concurrent.ConcurrentHashMap<>();
	private static final Technique[] TECHNIQUES = Technique.values();
	private static final Intent[] OUTCOMES = Intent.values();

	private static int[] routes(String name) {
		String key = name == null || name.isEmpty() || name.length() > 16 ? "-" : name;
		if (ROUTES.size() > 512) ROUTES.clear();
		return ROUTES.computeIfAbsent(key, word -> {
			int[] rows = new int[97];
			int[] units = word.chars().toArray();
			int[] folded = word.chars().map(c -> Character.toLowerCase(Character.toUpperCase(c))).toArray();
			if (!BloodRules.rockcast_routes(units, folded, rows)) throw new IllegalStateException("Earth route table size");
			return rows;
		});
	}

	private static int selectedId(String selected) {
		return routes(selected)[0];
	}

	enum Family { SHELL, TUNNEL, SHAPE, STONE }

	static final class Route {
		private final int[] rows;
		private final int offset;
		Route(Family family, String name, Action action) {
			rows = routes(name);
			int gesture = action == Action.PUNCH ? 1 : action == Action.SNEAK_DOWN ? 2 : action == Action.SNEAK_UP ? 3 : 0;
			offset = 1 + family.ordinal() * 24 + gesture * 6;
		}
		Technique technique() {
			int code = rows[offset];
			return code == 0 ? null : TECHNIQUES[code - 1];
		}
		int queries() { return rows[offset + 1]; }
		Intent intent(boolean active, boolean alternate) {
			return OUTCOMES[rows[offset + 2 + (active ? 1 : 0) + (alternate ? 2 : 0)]];
		}
	}

	private static boolean reserved(Player player, String selected, boolean releaseOnly) {
		int id = selectedId(selected);
		boolean start = false, lifting = false, grabbed = false, flying = false, radial = false;
		if (id != 3) {
			for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class)) {
				EarthSmash.State state = smash.getState();
				start |= state == EarthSmash.State.START;
				lifting |= state == EarthSmash.State.LIFTING;
				grabbed |= state == EarthSmash.State.GRABBED;
				flying |= state == EarthSmash.State.FLYING;
			}
		}
		var gate670 = BloodGate.EarthInput_reserved_gate1.observe(releaseOnly);
		if (gate670.probe == 2) gate670 = gate670.observe(id != 8);
		if (gate670.accept()) {
			for (LavaFlow flow : CoreAbility.getAbilities(player, LavaFlow.class)) {
				var gate671 = BloodGate.EarthInput_reserved_gate2.observe(flow.getType() == LavaFlow.AbilityType.SHIFT);
				if (gate671.probe == 2) gate671 = gate671.observe(flow.isRemoving());
				if (gate671.accept()) { radial = true; break; }
			}
		}
		EarthArmor armor = CoreAbility.getAbility(player, EarthArmor.class);
		Shockwave wave = releaseOnly ? null : CoreAbility.getAbility(player, Shockwave.class);
		EarthGrab grab = releaseOnly ? null : CoreAbility.getAbility(player, EarthGrab.class);
		return com.projectsevenhavens.util.BloodRules.shell_reserved(id, releaseOnly,
				!releaseOnly && CoreAbility.hasAbility(player, EarthSurf.class), Catapult.pending(player) != null,
				armor != null && !armor.isFormed(), wave != null && wave.charging(),
				grab != null && grab.getMode() == EarthGrab.GrabMode.DRAG,
				!releaseOnly && CoreAbility.hasAbility(player, EarthTunnel.class), start, lifting, flying, grabbed, radial);
	}

	public static void release(Player player) {
		for (long plan = BloodRules.binds_earth_release(); plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 1 -> {
					var surf = CoreAbility.getAbility(player, EarthSurf.class);
					if (surf != null) surf.remove();
				}
				case 2 -> {
					var grab = CoreAbility.getAbility(player, EarthGrab.class);
					var effectGate105 = BloodGate.EarthInput_release_effect1.observe(grab != null);
					if (effectGate105.probe == 2) effectGate105 = effectGate105.observe(grab.getMode() == EarthGrab.GrabMode.DRAG);
					if (effectGate105.accept()) grab.remove();
				}
				case 3 -> {
					var tunnel = CoreAbility.getAbility(player, EarthTunnel.class);
					if (tunnel != null) tunnel.finishDrill();
				}
				case 4 -> {
					for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class)) smash.releaseInput();
				}
				case 5 -> {
					var clips = CoreAbility.getAbility(player, com.projectsevenhavens.earthbending.metal.MetalClips.class);
					if (clips != null) clips.releaseControl();
				}
				case 6 -> {
					Catapult pending = Catapult.pending(player);
					if (pending != null) pending.releaseInput();
				}
				case 7 -> {
					Shockwave wave = CoreAbility.getAbility(player, Shockwave.class);
					if (wave != null) wave.releaseInput();
				}
				case 8 -> {
					for (LavaFlow flow : CoreAbility.getAbilities(player, LavaFlow.class)) flow.releaseRadial();
				}
			}
		}
	}

	public static void originalBindingChanged(Player player, int slot, String replacement) {
		var profile = BendingPlayer.getBendingPlayer(player);
		originalBindingChanged(player, slot, profile == null ? null : profile.savedBinds().get(slot), replacement);
	}

	public static void originalBindingChanged(Player player, int slot, String old, String replacement) {
		int[] cancel = new int[12];
		long plan = BloodRules.rockcast_rebind(true, selectedId(old), selectedId(replacement), cancel);
		change(player, slot, true, cancel, plan);
	}

	public static void slotChanged(Player player, int selected) {
		com.projectsevenhavens.earthbending.lava.LavaThrow.slotChanged(player, selected);
		int[] cancel = new int[12];
		long plan = BloodRules.rockcast_rebind(false, player.getInventory().getHeldItemSlot(), selected, cancel);
		change(player, selected + 1, false, cancel, plan);
	}

	private static boolean follows(int policy, int castSlot, int slot) {
		return (policy & (castSlot == slot ? BloodRules.ROCKCAST_OP_SAME : BloodRules.ROCKCAST_OP_OTHER)) != 0;
	}

	private static void change(Player player, int slot, boolean edit, int[] cancel, long plan) {
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case 10 -> {
					var clips = CoreAbility.getAbility(player, com.projectsevenhavens.earthbending.metal.MetalClips.class);
					if (clips != null) clips.cancelWindup(cancel[10] == BloodRules.ROCKCAST_OP_INVENTORY
							? player.getInventory().getHeldItemSlot() : slot - 1);
				}
				case 4 -> {
					EarthSurf surf = CoreAbility.getAbility(player, EarthSurf.class);
					var effectGate106 = BloodGate.EarthInput_change_effect1.observe(surf != null);
					if (effectGate106.probe == 2) effectGate106 = effectGate106.observe(follows(cancel[4], surf.slot, slot));
					if (effectGate106.accept()) surf.remove();
				}
				case 9 -> {
					Pull pull = CoreAbility.getAbility(player, Pull.class);
					var effectGate107 = BloodGate.EarthInput_change_effect2.observe(pull != null);
					if (effectGate107.probe == 2) effectGate107 = effectGate107.observe(follows(cancel[9], pull.slot, slot));
					if (effectGate107.accept()) pull.remove();
				}
				case 5 -> {
					Shockwave wave = CoreAbility.getAbility(player, Shockwave.class);
					var effectGate108 = BloodGate.EarthInput_change_effect3.observe(wave != null);
					if (effectGate108.probe == 2) effectGate108 = effectGate108.observe(wave.charging());
					if (effectGate108.probe == 3) effectGate108 = effectGate108.observe(follows(cancel[5], wave.castSlot, slot));
					if (effectGate108.accept()) wave.remove();
				}
				case 1 -> {
					Catapult pending = Catapult.pending(player);
					var effectGate109 = BloodGate.EarthInput_change_effect4.observe(pending != null);
					if (effectGate109.probe == 2) effectGate109 = effectGate109.observe(follows(cancel[1], pending.castSlot, slot));
					if (effectGate109.accept()) pending.remove();
				}
				case 6 -> {
					for (EarthGrab grab : CoreAbility.getAbilities(player, EarthGrab.class))
						{
							var liveBranch306 = BloodGate.EarthInput_change_branch1.observe(grab.castSlot == slot);
							if (liveBranch306.probe == 2) liveBranch306 = liveBranch306.observe(grab.getMode() != EarthGrab.GrabMode.TRAP);
							if (liveBranch306.probe == 3) liveBranch306 = liveBranch306.observe(cancel[6] == BloodRules.ROCKCAST_OP_SAME);
							if (liveBranch306.accept()) grab.remove();
						}
				}
				case 2 -> {
					EarthArmor armor = CoreAbility.getAbility(player, EarthArmor.class);
					var effectGate110 = BloodGate.EarthInput_change_effect5.observe(armor != null);
					if (effectGate110.probe == 2) effectGate110 = effectGate110.observe(follows(cancel[2], armor.castSlot, slot));
					if (effectGate110.accept()) armor.remove();
				}
				case 7 -> {
					EarthTunnel tunnel = CoreAbility.getAbility(player, EarthTunnel.class);
					var effectGate111 = BloodGate.EarthInput_change_effect6.observe(tunnel != null);
					if (effectGate111.probe == 2) effectGate111 = effectGate111.observe(follows(cancel[7], tunnel.castSlot, slot));
					if (effectGate111.accept()) tunnel.finishDrill();
				}
				case 11 -> {
					for (EarthBlast blast : CoreAbility.getAbilities(player, EarthBlast.class))
						{
							var liveBranch307 = BloodGate.EarthInput_change_branch2.observe(blast.isProgressing());
							if (liveBranch307.probe == 2) liveBranch307 = liveBranch307.observe(follows(cancel[11], blast.castSlot, slot));
							if (liveBranch307.accept()) blast.remove();
						}
				}
				case 3 -> {
					for (EarthSmash smash : CoreAbility.getAbilities(player, EarthSmash.class))
						{
							var liveBranch308 = BloodGate.EarthInput_change_branch3.observe(smash.tiedToSlot());
							if (liveBranch308.probe == 2) liveBranch308 = liveBranch308.observe((cancel[3] & BloodRules.ROCKCAST_OP_FLYING) != 0);
							if (liveBranch308.probe == 3) liveBranch308 = liveBranch308.observe(smash.getState() == EarthSmash.State.FLYING);
							if (liveBranch308.probe == 4) liveBranch308 = liveBranch308.observe(follows(cancel[3], smash.castSlot, slot));
							if (liveBranch308.accept()) smash.remove();
						}
				}
			}
		}
	}
}
