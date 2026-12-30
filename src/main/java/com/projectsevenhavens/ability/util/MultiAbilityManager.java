package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.projectsevenhavens.board.BendingBoardManager;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.event.PlayerBindChangeEvent;
import com.projectsevenhavens.spirit.ability.light.LightForm;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;

public class MultiAbilityManager {

	// Bukkit players from successive logins may compare equal. A late quit must
	// never read, remove or replace the new connection's permanent bindings.
	public static Map<Player, HashMap<Integer, String>> playerAbilities = Collections.synchronizedMap(new IdentityHashMap<>());
	public static Map<Player, Integer> playerSlot = Collections.synchronizedMap(new IdentityHashMap<>());
	public static Map<Player, String> playerBoundAbility = Collections.synchronizedMap(new IdentityHashMap<>());
	public static ArrayList<MultiAbilityInfo> multiAbilityList = new ArrayList<MultiAbilityInfo>();

	private record Session(BendingPlayer profile, World world, String name, int slot, List<String> modes) {
		boolean owns(Player player) {
			var policy = BloodGate.MultiAbilityManager_owns;
			while (policy.probe > 0) {
			    policy = policy.observe(switch (policy.probe) {
			        case 1 -> profile.getPlayer() == player;
			        case 2 -> BendingPlayer.getBendingPlayer(player) == profile;
			        default -> throw new IllegalStateException("Unknown cast observation");
			    });
			}
			return policy.accept();
		}

		boolean usable(Player player) {
			int[] plan = overlayPlan();
			int op = 32;
			while (op > 0) {
				boolean result = switch (op) {
					case 32 -> owns(player);
					case 33 -> player.isOnline();
					case 34 -> Bukkit.getPlayer(player.getUniqueId()) == player;
					case 35 -> BloodRules.combo_overlay(player.isDead(), player.getGameMode() == GameMode.SPECTATOR,
							player.getWorld() == world, profile.canBendInWorld(), profile.isPermaRemoved());
					case 36 -> SelfScale.ownsModeInput(player);
					case 37 -> LightForm.ownsModeInput(player);
					default -> throw new IllegalStateException("Invalid overlay owner stage");
				};
				op = plan[op * 2 + (result ? 1 : 0)];
			}
			return op == -1;
		}

		boolean permitted(Player player, int index) {
			return player.hasPermission("bending.ability." + name + "." + modes.get(index));
		}
	}

	private static final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
	// A null entry keeps an interrupted bind blocked until its callback unwinds.
	private static final Map<UUID, Player> opening = new HashMap<>();
	private static boolean closingAll;

	private static volatile int[] overlayRoutes;

	// Share only branch targets. Live session data stays local to each callback.
	private static int[] overlayPlan() {
		int[] plan = overlayRoutes;
		if (plan == null) {
			plan = new int[84];
			if (BloodRules.pattern_overlay(plan) != 1) throw new IllegalStateException("Missing overlay plan");
			overlayRoutes = plan;
		}
		return plan;
	}

	public MultiAbilityManager() {
		multiAbilityList.clear();
		String[] labels = {"Pull", "Punch", "Grapple", "Grab", "Freeze", "Spear", "Cling", "Ending"};
		var waterArms = new ArrayList<MultiAbilityInfoSub>();
		int[] slots = new int[9];
		int count = BloodRules.pattern_modes(slots);
		for (int i = 0; i < count; i++) {
			int mode = slots[i];
			waterArms.add(new MultiAbilityInfoSub(labels[Math.abs(mode) - 1], mode < 0 ? Element.ICE : Element.WATER));
		}
		multiAbilityList.add(new MultiAbilityInfo("WaterArms", waterArms));
	}

	/**
	 * Sets up a player's binds for a MultiAbility.
	 *
	 * @param player Player having the multiability bound
	 * @param multiAbility MultiAbility being bound
	 */
	public static void bindMultiAbility(final Player player, final String multiAbility) {
		UUID id = player.getUniqueId();
		var gate107 = BloodGate.MultiAbilityManager_bindMultiAbility_gate1.observe(closingAll);
		if (gate107.probe == 2) gate107 = gate107.observe(opening.containsKey(id));
		if (gate107.accept()) return;
		opening.put(id, player);
		try {
			bind(player, multiAbility);
		} finally {
			opening.remove(id);
		}
	}

	private static List<String> modeNames(MultiAbilityInfo registered) {
		var modes = registered.getAbilities();
		var gate108 = BloodGate.MultiAbilityManager_modeNames_gate1.observe(modes == null);
		if (gate108.probe == 2) gate108 = gate108.observe(modes.isEmpty());
		if (gate108.probe == 3) gate108 = gate108.observe(modes.size() > 9);
		if (gate108.accept()) return List.of();
		List<String> names = new ArrayList<>(modes.size());
		for (var mode : modes) {
			var gate109 = BloodGate.MultiAbilityManager_modeNames_gate2.observe(mode == null);
			if (gate109.probe == 2) gate109 = gate109.observe(mode.getName() == null);
			if (gate109.probe == 3) gate109 = gate109.observe(mode.getName().isBlank());
			if (gate109.accept()) return List.of();
			names.add(mode.getName());
		}
		return List.copyOf(names);
	}

	private static void bind(Player player, String multiAbility) {
		var registered = getMultiAbility(multiAbility);
		var profile = BendingPlayer.getBendingPlayer(player);
		UUID id = player.getUniqueId();
		int[] plan = overlayPlan();
		int op = 1, held = 0, action = 0;
		List<String> names = null;
		Session previous = null, next = null;
		HashMap<Integer, String> underlying = null, saved = null, labels = null;
		while (op > 0) {
			boolean result = switch (op) {
				case 1 -> profile != null && profile.getPlayer() == player && registered != null && Bukkit.getPlayer(id) == player;
				case 2 -> {
					held = player.getInventory().getHeldItemSlot();
					names = modeNames(registered);
					yield held >= 0 && held < 9 && !names.isEmpty();
				}
				case 3 -> {
					previous = sessions.get(id);
					yield previous != null && !previous.owns(player);
				}
				case 4 -> {
					close(previous);
					previous = null;
					yield true;
				}
				case 5 -> {
					next = new Session(profile, player.getWorld(), registered.getName(),
							previous == null ? held : previous.slot(), names);
					yield next.usable(player);
				}
				case 6 -> {
					underlying = playerAbilities.get(player);
					saved = profile.savedBinds();
					var event = new PlayerBindChangeEvent(player, next.name(), 0, true, true);
					Bukkit.getPluginManager().callEvent(event);
					yield !event.isCancelled();
				}
				case 7 -> sessions.get(id) == previous;
				case 8 -> ready(player, next, registered, saved, held);
				case 9 -> {
					labels = new HashMap<>();
					var modes = List.copyOf(registered.getAbilities());
					for (int index = 0; index < modes.size(); index++) {
						var color = modes.get(index).getAbilityColor();
						labels.put(index + 1, (color == null ? ChatColor.RESET : color).toString()
								+ (next.permitted(player, index) ? "" : ChatColor.STRIKETHROUGH.toString()) + names.get(index));
					}
					yield ready(player, next, registered, saved, held);
				}
				case 10 -> {
					action = BloodRules.chain_bind(sessions.get(id) == previous, playerAbilities.get(player) == underlying,
							previous != null, previous != null && previous.equals(next));
					yield action != 0;
				}
				case 11 -> action == 2;
				case 12 -> {
					close(previous);
					yield true;
				}
				case 13 -> ready(player, next, registered, saved, next.slot());
				case 41 -> sessions.containsKey(id);
				case 14 -> {
					playerSlot.put(player, next.slot());
					playerBoundAbility.put(player, next.name());
					playerAbilities.put(player, saved);
					profile.getAbilities().clear();
					profile.getAbilities().putAll(labels);
					sessions.put(id, next);
					player.getInventory().setHeldItemSlot(0);
					BendingBoardManager.updateModeSlots(player);
					yield true;
				}
				default -> throw new IllegalStateException("Invalid overlay transaction stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

	private static boolean ready(Player player, Session next, MultiAbilityInfo registered,
			Map<Integer, String> saved, int held) {
		int[] plan = overlayPlan();
		int op = 15;
		while (op > 0) {
			boolean result = switch (op) {
				case 15 -> opening.get(player.getUniqueId()) == player;
				case 16 -> next.usable(player);
				case 17 -> player.getInventory().getHeldItemSlot() == held;
				case 18 -> saved.equals(next.profile().savedBinds());
				case 19 -> getMultiAbility(next.name()) == registered;
				case 20 -> next.modes().equals(modeNames(registered));
				default -> throw new IllegalStateException("Invalid overlay readiness stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -1;
	}
	
	/** Opaque identity for the active overlay. Editing a saved bind does not change this token. */
	public static Object getSessionToken(Player player) {
		Session session = sessions.get(player.getUniqueId());
		return session != null && session.owns(player) ? session : null;
	}

	/**
	 * Returns the MultiAbility the player has bound. Returns null if no
	 * multiability is bound and active.
	 *
	 * @param player The player to use
	 * @return name of multi ability bounded
	 */
	public static String getBoundMultiAbility(final Player player) {
		Session session = sessions.get(player.getUniqueId());
		return session != null && session.owns(player) ? session.name() : null;
	}

	/**
	 * Returns a MultiAbility based on name.
	 *
	 * @param multiAbility Name of the multiability
	 * @return the multiability object or null
	 */
	public static MultiAbilityInfo getMultiAbility(final String multiAbility) {
		for (final MultiAbilityInfo ma : multiAbilityList) {
			if (ma.getName().equalsIgnoreCase(multiAbility)) {
				return ma;
			}
		}
		return null;
	}

	/**
	 * Returns a boolean based on whether a player has a MultiAbility active.
	 *
	 * @param player The player to check
	 * @return true If player has a multiability active
	 */
	public static boolean hasMultiAbilityBound(final Player player) {
		return getBoundMultiAbility(player) != null;
	}

	/**
	 * MultiAbility equivalent of
	 * {@link BendingPlayer#getBoundAbility()}. Returns a boolean based
	 * on whether a player has a specific MultiAbility active.
	 *
	 * @param player The player to check
	 * @param multiAbility The multiability name
	 * @return true If player has the specified multiability active
	 */
	public static boolean hasMultiAbilityBound(final Player player, final String multiAbility) {
		var policy = BloodGate.MultiAbilityManager_hasMultiAbilityBound;
		while (policy.probe > 0) {
		    policy = policy.observe(switch (policy.probe) {
		        case 1 -> multiAbility != null;
		        case 2 -> multiAbility.equalsIgnoreCase(getBoundMultiAbility(player));
		        default -> throw new IllegalStateException("Unknown cast observation");
		    });
		}
		return policy.accept();
	}

	/**
	 * Clears all MultiAbility data for a player. Called on player quit event.
	 *
	 * @param player
	 */
	public static void remove(final Player player) {
		UUID id = player.getUniqueId();
		boolean guard = !opening.containsKey(id);
		var effectGate12 = BloodGate.MultiAbilityManager_remove_effect1.observe(guard);
		if (effectGate12.probe == 2) effectGate12 = effectGate12.observe(opening.get(id) == player);
		if (effectGate12.accept()) opening.put(id, null);
		try {
			unbindMultiAbility(player);
		} finally {
			if (guard) opening.remove(id);
		}
	}

	/** End overlays without letting callbacks open replacements during shutdown. */
	public static void removeAll() {
		if (closingAll) return;
		closingAll = true;
		try {
			opening.replaceAll((id, player) -> null);
			for (Session session : List.copyOf(sessions.values())) close(session);
		} finally {
			closingAll = false;
		}
	}

	/**
	 * Keeps track of the player's selected slot while a MultiAbility is active.
	 */
	public static boolean canChangeSlot(final Player player, int slot) {
		Session session = slot < 0 || slot >= 9 ? null : sessions.get(player.getUniqueId());
		int action = BloodRules.chain_slot(slot, session == null ? 0 : session.modes().size(),
				session != null && session.owns(player));
		if (action != 1) return action == 0;
		int[] plan = overlayPlan();
		int op = 38;
		while (op > 0) {
			boolean result = switch (op) {
				case 38 -> session.permitted(player, slot);
				case 39 -> session.usable(player);
				case 40 -> sessions.get(player.getUniqueId()) == session;
				default -> throw new IllegalStateException("Invalid slot stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
		return op == -1;
	}

	/**
	 * Reverts a player's binds to a previous state before use of a
	 * MultiAbility.
	 *
	 * @param player
	 */
	public static void unbindMultiAbility(final Player player) {
		UUID id = player.getUniqueId();
		if (opening.get(id) == player) opening.put(id, null);
		Session session = sessions.get(id);
		var liveBranch11 = BloodGate.MultiAbilityManager_unbindMultiAbility_branch1.observe(session != null);
		if (liveBranch11.probe == 2) liveBranch11 = liveBranch11.observe(session.profile().getPlayer() == player);
		if (liveBranch11.accept()) close(session);
	}

	private static void close(Session session) {
		var profile = session.profile();
		Player player = profile.getPlayer();
		UUID id = player.getUniqueId();
		int[] plan = overlayPlan();
		int op = 21;
		HashMap<Integer, String> saved = null;
		while (op > 0) {
			boolean result = switch (op) {
				case 21 -> sessions.get(id) == session;
				case 22 -> sessions.remove(id, session);
				case 23 -> {
					// An offhand exchange may have changed the underlying bar.
					saved = playerAbilities.remove(player);
					playerBoundAbility.remove(player);
					playerSlot.remove(player);
					yield saved != null;
				}
				case 24 -> {
					profile.getAbilities().clear();
					profile.getAbilities().putAll(saved);
					yield session.owns(player);
				}
				case 25 -> player.isOnline();
				case 26 -> Bukkit.getPlayer(id) == player;
				case 27 -> {
					player.getInventory().setHeldItemSlot(session.slot());
					Bukkit.getPluginManager().callEvent(new PlayerBindChangeEvent(player, session.name(), session.slot(), false, true));
					yield true;
				}
				case 28 -> closingAll;
				case 29 -> session.owns(player);
				case 30 -> sessions.containsKey(id);
				case 31 -> {
					BendingBoardManager.updateModeSlots(player);
					yield true;
				}
				default -> throw new IllegalStateException("Invalid overlay restoration stage");
			};
			op = plan[op * 2 + (result ? 1 : 0)];
		}
	}

	/**
	 * MultiAbility class. Manages each MultiAbility's sub abilities.
	 *
	 */
	public static class MultiAbilityInfo {
		private String name;
		private ArrayList<MultiAbilityInfoSub> abilities;

		public MultiAbilityInfo(final String name, final ArrayList<MultiAbilityInfoSub> abilities) {
			this.name = name;
			this.abilities = abilities;
		}

		public ArrayList<MultiAbilityInfoSub> getAbilities() {
			return this.abilities;
		}

		public String getName() {
			return this.name;
		}

		public void setAbilities(final ArrayList<MultiAbilityInfoSub> abilities) {
			this.abilities = abilities;
		}

		public void setName(final String name) {
			this.name = name;
		}
	}

	public static class MultiAbilityInfoSub {
		private String name;
		private Element element;
		private ChatColor color;

		public MultiAbilityInfoSub(final String name, final Element element) {
			this.name = name;
			this.element = element;
		}

		public MultiAbilityInfoSub(final String name, final Element element, final ChatColor color) {
			this.name = name;
			this.element = element;
			this.color = color;
		}

		public Element getElement() {
			return this.element;
		}

		public String getName() {
			return this.name;
		}

		public void setElement(final Element element) {
			this.element = element;
		}

		public void setName(final String name) {
			this.name = name;
		}

		public ChatColor getAbilityColor() {
			if (this.element == null){
				return null;
			}

			if (this.color == null){
				return this.element.getColor();
			}else{
				return this.color;
			}
		}
	}

}
