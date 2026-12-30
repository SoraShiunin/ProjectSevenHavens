package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodRules;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.projectsevenhavens.configuration.ConfigManager;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;

public class PassiveManager {

	private static final Map<String, CoreAbility> PASSIVES = new HashMap<>();
	private static final Map<PassiveAbility, Class<? extends CoreAbility>> PASSIVE_CLASSES = new HashMap<>();

	public static void registerPassives(final Player player) {
		final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
		if (bPlayer == null) {
			return;
		}
		for (final CoreAbility ability : PASSIVES.values()) {
			dispatch(player, ability, true);
		}
	}

	public static boolean hasPassive(final Player player, final CoreAbility passive) {
		return dispatch(player, passive, false);
	}

	private static boolean dispatch(final Player player, final CoreAbility passive, final boolean registration) {
		long plan = BloodRules.state_dispatch(player != null && passive != null, passive instanceof PassiveAbility, registration);
		if (plan == 0) return false;
		BendingPlayer bp = null;
		Element element = null;
		for (; plan != 0; plan >>>= 4) {
			switch ((int) (plan & 15)) {
				case BloodRules.STATE_OP_LOOKUP -> bp = BendingPlayer.getBendingPlayer(player);
				case BloodRules.STATE_OP_ELEMENT -> {
					element = passive.getElement();
					if (passive.getElement() instanceof SubElement) {
						element = ((SubElement) passive.getElement()).getParentElement();
					}
				}
				case BloodRules.STATE_OP_DECLINE -> { return false; }
				case BloodRules.STATE_OP_ELIGIBLE -> { if (bp == null) return false; }
				case BloodRules.FATIGUE_OP_AVAILABLE -> { if (!passive.isEnabled()) return false; }
				case BloodRules.FATIGUE_OP_ALLOWED -> { if (!bp.canBendPassive(passive)) return false; }
				case BloodRules.FATIGUE_OP_TOGGLES -> {
					boolean toggled = bp.isToggled();
					if (!BloodRules.combo_passive(toggled,
							!toggled && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"),
							bp.isElementToggled(element), bp.isPassiveToggled(element), bp.isToggledPassives())) return false;
				}
				case BloodRules.FATIGUE_OP_UNIQUE -> { if (CoreAbility.hasAbility(player, passive.getClass())) return false; }
				case BloodRules.FATIGUE_OP_INSTANCE -> { if (!((PassiveAbility) passive).isInstantiable()) return false; }
				case BloodRules.FATIGUE_OP_START -> {
					try {
						final Class<? extends CoreAbility> clazz = PASSIVE_CLASSES.get(passive);
						final Constructor<?> constructor = clazz.getConstructor(Player.class);
						((CoreAbility) constructor.newInstance(player)).start();
					} catch (InstantiationException | IllegalAccessException | IllegalArgumentException | InvocationTargetException | NoSuchMethodException | SecurityException e) {
						e.printStackTrace();
						return false;
					}
				}
				default -> throw new IllegalStateException("Unknown passive operation");
			}
		}
		return true;
	}

	public static Set<String> getPassivesForElement(final Element element) {
		final Set<String> passives = new HashSet<>();
		final int policy = BloodRules.state_element();
		for (final CoreAbility passive : PASSIVES.values()) {
			for (int plan = policy; plan != 0; plan >>>= 4) {
				boolean matches = switch (plan & 15) {
					case BloodRules.STATE_OP_DIRECT -> passive.getElement() == element;
					case BloodRules.STATE_OP_PARENT -> passive.getElement() instanceof SubElement
							&& ((SubElement) passive.getElement()).getParentElement() == element;
					default -> throw new IllegalStateException("Unknown passive element operation");
				};
				if (matches) {
					passives.add(passive.getName());
					break;
				}
			}
		}
		return passives;
	}

	public static Map<String, CoreAbility> getPassives() {
		return PASSIVES;
	}

	public static Map<PassiveAbility, Class<? extends CoreAbility>> getPassiveClasses() {
		return PASSIVE_CLASSES;
	}

}
