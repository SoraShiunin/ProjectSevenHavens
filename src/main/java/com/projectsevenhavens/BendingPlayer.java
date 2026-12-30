package com.projectsevenhavens;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;

import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.StanceAbility;
import com.projectsevenhavens.command.CooldownCommand;
import com.projectsevenhavens.event.PlayerChangeElementEvent;
import com.projectsevenhavens.event.PlayerChangeSubElementEvent;
import com.projectsevenhavens.event.PlayerStanceChangeEvent;
import com.projectsevenhavens.firebending.passive.FirePassive;
import com.projectsevenhavens.hooks.CanBendHook;
import com.projectsevenhavens.hooks.CanBindHook;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.ChatColor;

import org.apache.commons.lang3.tuple.ImmutablePair;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.ability.ChiAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.avatar.EnergyLocks;
import com.projectsevenhavens.firebending.passive.FieryRage;
import com.projectsevenhavens.waterbending.BloodInputs;
import com.projectsevenhavens.wilds.Wilds;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.event.PlayerCooldownChangeEvent;
import com.projectsevenhavens.event.PlayerCooldownChangeEvent.Result;
import com.projectsevenhavens.util.Cooldown;
import com.projectsevenhavens.waterbending.blood.Bloodbending;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/**
 * Class that presents a player and stores all bending information about the
 * player.
 */
public class BendingPlayer extends OfflineBendingPlayer {
	private final SpiritSwitch spiritSwitch = new SpiritSwitch(this);

	public SpiritSwitch spiritSwitch() { return spiritSwitch; }

	@Override
	public java.util.List<Element> getElements() {
		return spiritSwitch != null && spiritSwitch.active() ? spiritSwitch.elements() : super.getElements();
	}

	protected static Map<JavaPlugin, CanBendHook> BEND_HOOKS = new HashMap<>();
	protected static Map<JavaPlugin, CanBindHook> BIND_HOOKS = new HashMap<>();
	static Set<String> DISABLED_WORLDS = new HashSet<>();

	private long slowTime;
	private final Player player;
	private StanceAbility stance;
	private boolean changingStance;
	private final Set<String> endingCooldowns = new HashSet<>();
	private final Set<String> addingCooldowns = new HashSet<>();
	private boolean recalculatingGrants;
	private boolean fixingSubelements;

	protected boolean tremorSense;
	protected boolean illumination;
	protected boolean chiBlocked;

	public BendingPlayer(OfflineBendingPlayer player) {
		super(player);

		this.player = Bukkit.getPlayer(player.uuid);
		this.tremorSense = true;
		this.illumination = true;
		this.chiBlocked = false;
	}

	public BendingPlayer(Player player) {
		super(player);

		this.player = player;
		this.tremorSense = true;
		this.illumination = true;
		this.chiBlocked = false;
	}

	/**
	 * Adds an ability to the cooldowns map while firing a
	 * {@link PlayerCooldownChangeEvent}.
	 *
	 * @param ability Name of the ability
	 * @param cooldown The cooldown time
	 * @param database If the value should be saved to the database
	 */
	@Override
    public void addCooldown(final String ability, final long cooldown, final boolean database) {
        long plan = BloodRules.grants_cooldown(true, true, cooldown);
        var gate38 = BloodGate.BendingPlayer_addCooldown_gate1.observe(plan == 0);
        if (gate38.probe == 2) gate38 = gate38.observe(addingCooldowns.add(ability));
        if (gate38.accept()) return;
        Cooldown previous = cooldowns.get(ability);
        var event = new PlayerCooldownChangeEvent(player, ability, cooldown, Result.ADDED);
        try {
            Bukkit.getPluginManager().callEvent(event);
        } finally {
            addingCooldowns.remove(ability);
        }
        finishCooldown(plan, ability, database, previous, event);
    }

    private void finishCooldown(long plan, String ability, boolean database, Cooldown previous, PlayerCooldownChangeEvent event) {
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_COOLDOWN_VETO -> { if (event.isCancelled()) return; }
                case BloodRules.GRANTS_OP_DURATION -> { if (event.getCooldown() <= 0) return; }
                case BloodRules.GRANTS_OP_SESSION -> { if (getBendingPlayer(player) != this) return; }
                case BloodRules.GRANTS_OP_TIMER -> { if (cooldowns.get(ability) != previous) return; }
                case BloodRules.GRANTS_OP_START_CLOCK -> {
                    long now = System.currentTimeMillis();
                    cooldowns.put(ability, new Cooldown(BloodRules.players_deadline(now, event.getCooldown()), database));
                }
                case BloodRules.GRANTS_OP_STOP_CLOCK -> cooldowns.remove(ability);
                case BloodRules.GRANTS_OP_PREVIEW -> {
                    if (ability.equalsIgnoreCase(getBoundAbilityName())) ChatUtil.displayMovePreview(player);
                }
                case BloodRules.GRANTS_OP_MARK, BloodRules.GRANTS_OP_UNMARK ->
                        BendingBoardManager.updateBoard(player, ability, (plan & 15) == BloodRules.GRANTS_OP_MARK, 0);
                case BloodRules.GRANTS_OP_REGISTER -> CooldownCommand.addCooldownType(ability);
                default -> throw new IllegalStateException("Unknown Blood cooldown operation");
            }
        }
    }

	/**
	 * @deprecated This method does not have any current functionality and will always return an empty map.
	 */
	@Deprecated(since = "1.13.0", forRemoval = true)
	public Map<String, Cooldown> loadCooldowns() {
		return new ConcurrentHashMap<>();
	}

	/**
	 * Checks to see if a Player is effected by BloodBending.
	 *
	 * @return true If {@link #isChiBlocked()} is true <br />
	 *         false If player is BloodBender and Bending is toggled on, or if
	 *         player is in AvatarState
	 */
    public boolean canBeBloodbent() {
        boolean avatar = isAvatarState();
        var decision17 = BloodGate.BendingPlayer_canBeBloodbent_decision1.observe(avatar);
        if (decision17.probe == 2) decision17 = decision17.observe(canBendIgnoreBindsCooldowns(CoreAbility.getAbility("Bloodbending")));
        boolean defender = decision17.accept();
        return BloodRules.people_blood_target(avatar, avatar && isChiBlocked(), defender, defender && isToggled());
    }

	public boolean canBend(final CoreAbility ability) {
		return this.canBend(ability, false, false);
	}

    private boolean canBend(final CoreAbility ability, final boolean ignoreBinds, final boolean ignoreCooldowns) {
        long plan = BloodRules.players_cast_policy(ability != null, ability != null && isPermaRemoved(), ignoreBinds, ignoreCooldowns);
        if (plan == 0) return false;
        while (plan != 0) {
            // Call each Spigot query only if the previous checks permitted it.
            int step = (int) (plan & 15);
            plan >>>= 4;
            switch (step) {
                case BloodRules.PLAYERS_OP_ACCESS -> {
                    if (!permitted(Query.ACCESS, ability, null)) return false;
                }
                case BloodRules.PLAYERS_OP_FREE, BloodRules.PLAYERS_OP_MAINTAIN -> {
                    var decision18 = BloodGate.BendingPlayer_canBend_decision1.observe(com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.controlsCaster(player));
                    if (decision18.probe == 2) decision18 = decision18.observe(step == BloodRules.PLAYERS_OP_FREE);
                    if (decision18.probe == 3) decision18 = decision18.observe(com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.mayMaintain(player, ability));
                    if (decision18.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_HOOKS -> {
                    for (JavaPlugin plugin : BEND_HOOKS.keySet()) {
                        CanBendHook hook = BEND_HOOKS.get(plugin);
                        try {
                            Optional<Boolean> result = hook.canBend(this, ability, ignoreBinds, ignoreCooldowns);
                            if (result.isPresent()) return result.get();
                        } catch (Exception e) {
                            ProjectSevenHavens.log.severe("An error occurred while running CanBendHook registered by " + plugin.getName() + ".");
                            e.printStackTrace();
                        }
                    }
                }
                case BloodRules.PLAYERS_OP_LIVING, BloodRules.PLAYERS_OP_FOLLOW -> {
                    var decision19 = BloodGate.BendingPlayer_canBend_decision2.observe(player.isDead());
                    if (decision19.probe == 2) decision19 = decision19.observe(player.getGameMode() == GameMode.SPECTATOR);
                    if (decision19.probe == 3) decision19 = decision19.observe(step == BloodRules.PLAYERS_OP_LIVING);
                    if (decision19.probe == 4) decision19 = decision19.observe(com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.mayFollow(player, ability));
                    if (decision19.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_ENABLED -> {
                    if (!permitted(Query.TOGGLES, ability, null)) return false;
                }
                case BloodRules.PLAYERS_OP_BIND -> {
                    if (!canBind(ability)) {
                        ChatUtil.castUnavailable(player, ability);
                        return false;
                    }
                }
                case BloodRules.PLAYERS_OP_WORLD -> {
                    var gate39 = BloodGate.BendingPlayer_canBend_gate1.observe(ability.getPlayer() != null);
                    if (gate39.probe == 2) gate39 = gate39.observe(ability.getLocation() != null);
                    if (gate39.probe == 3) gate39 = gate39.observe(player.getWorld().equals(ability.getLocation().getWorld()));
                    if (gate39.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_READY -> {
                    if (isOnCooldown(ability.getName())) {
                        ChatUtil.castOnCooldown(player, ability);
                        return false;
                    }
                }
                case BloodRules.PLAYERS_OP_SLOT -> {
                    if (!ability.getName().equals(getBoundAbilityName())) return false;
                }
                case BloodRules.PLAYERS_OP_WORLD_ACCESS -> {
                    if (!canBendInWorld()) return false;
                }
                case BloodRules.PLAYERS_OP_GLOBAL -> {
                    if (cooldowns.containsKey(ability.getName())) {
                        if (BloodRules.players_global_lock(System.currentTimeMillis(), cooldowns.get(ability.getName()).getCooldown(),
                                ConfigManager.ownerSettings().getLong("Properties.GlobalCooldown"))) return false;
                        cooldowns.remove(ability.getName());
                    }
                }
                case BloodRules.PLAYERS_OP_MOTION -> {
                    if (!allowsControl(ability)) return false;
                }
                case BloodRules.PLAYERS_OP_PROTECTION -> {
                    if (RegionProtection.isRegionProtected(player, player.getLocation(), ability)) {
                        ChatUtil.castProtected(player, ability);
                        return false;
                    }
                }
                default -> throw new IllegalStateException("Unknown Blood cast gate " + step);
            }
        }
        return true;
    }

	public boolean canBendIgnoreBinds(final CoreAbility ability) {
		return this.canBend(ability, true, false);
	}

	public boolean canBendIgnoreBindsCooldowns(final CoreAbility ability) {
		return this.canBend(ability, true, true);
	}

	public boolean canBendIgnoreCooldowns(final CoreAbility ability) {
		return this.canBend(ability, false, true);
	}

    // Cache instructions, never the result of a Bukkit or add-on query.
    private static final class Query {
        static final int BOARD = BloodRules.roster_board();
        static final int ACCESS = BloodRules.roster_gate(BloodRules.ROSTER_OP_ACCESS);
        static final int TOGGLES = BloodRules.roster_gate(BloodRules.ROSTER_OP_TOGGLES);
        static final int WORLD = BloodRules.roster_gate(BloodRules.ROSTER_OP_WORLD);
        static final int WEAPONS = BloodRules.roster_gate(BloodRules.ROSTER_OP_WEAPONS);
        static final int ANYTIME = BloodRules.roster_gate(BloodRules.ROSTER_OP_ANYTIME);
        static final int PREFERENCE = BloodRules.roster_gate(BloodRules.ROSTER_OP_PREFERENCE);
        static final int LINKED = BloodRules.roster_gate(BloodRules.ROSTER_OP_LINKED);
        static final int EDIT_ACTIVE = BloodRules.roster_reconcile(false, false, false);
        static final int EDIT_PASSIVE = BloodRules.roster_reconcile(false, true, false);
        static final int TOGGLE = BloodRules.roster_reconcile(true, false, false);
        static final int ADDON = BloodRules.roster_reconcile(true, false, true);
        static final int REPAIR = BloodRules.playergrant_work(true);
        static final int EXPIRE = BloodRules.playergrant_work(false);
        static final int HAND = BloodRules.playergrant_weapon(false);
        static final int OVERLAY = BloodRules.playergrant_weapon(true);
    }

    private boolean permitted(int plan, CoreAbility ability, Element element) {
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.ROSTER_OP_UNLOCKED -> { if (EnergyLocks.isLocked(player.getUniqueId())) return false; }
                case BloodRules.ROSTER_OP_WILDS -> { if (!Wilds.permits(player, ability)) return false; }
                case BloodRules.ROSTER_OP_FREE -> { if (BloodInputs.held(player)) return false; }
                case BloodRules.ROSTER_OP_FRESH -> { if (com.projectsevenhavens.ability.util.Stamina.exhausted(player)) return false; }
                case BloodRules.ROSTER_OP_GLOBAL -> { if (Commands.isToggledForAll) return false; }
                case BloodRules.ROSTER_OP_PERSONAL -> { if (!isToggled()) return false; }
                case BloodRules.ROSTER_OP_ELEMENT -> { if (!isElementToggled(ability.getElement())) return false; }
                case BloodRules.ROSTER_OP_ALLOWED_WORLD -> { if (DISABLED_WORLDS.contains(player.getWorld().getName())) return false; }
                case BloodRules.ROSTER_OP_UNARMED -> {
                    if (!GeneralMethods.isWeapon(player.getInventory().getItemInMainHand().getType())) return true;
                }
                case BloodRules.ROSTER_OP_WEAPON_ALLOWED -> {
                    if (GeneralMethods.getElementsWithNoWeaponBending().contains(element)) return false;
                }
                case BloodRules.ROSTER_OP_BLOOD -> { if (!canBloodbend()) return false; }
                case BloodRules.ROSTER_OP_HOUR -> { if (!player.hasPermission("bending.water.bloodbending.anytime")) return false; }
                case BloodRules.ROSTER_OP_PASSIVE -> { if (!canBendPassiveIgnoringPreference(ability)) return false; }
                case BloodRules.ROSTER_OP_INDIVIDUAL -> { if (!individualPassiveEnabled(ability)) return false; }
                case BloodRules.ROSTER_OP_LINK -> {
                    var decision20 = BloodGate.BendingPlayer_permitted_decision1.observe(Commands.isToggledForAll);
                    if (decision20.probe == 2) decision20 = decision20.observe(isToggled());
                    if (decision20.probe == 3) decision20 = decision20.observe(ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending"));
                    return decision20.accept();
                }
                default -> throw new IllegalStateException("Unknown online access operation");
            }
        }
        return true;
    }

    public boolean passivesDisabledByToggle() {
        return permitted(Query.LINKED, null, null);
    }

    private void refreshToggles() {
        for (CoreAbility active : java.util.List.copyOf(CoreAbility.getAbilitiesByInstances())) {
            int steps = active instanceof com.projectsevenhavens.ability.AddonAbility ? Query.ADDON : Query.TOGGLE;
            if (!reconcileCast(active, steps)) return;
        }
        if (ownsProfile()) PassiveManager.registerPassives(player);
    }

    // False aborts the whole snapshot. True advances to the next cast.
    private boolean reconcileCast(CoreAbility active, int plan) {
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.ROSTER_OP_PROFILE -> { if (!ownsProfile()) return false; }
                case BloodRules.ROSTER_OP_CASTER -> { if (active.getPlayer() != player) return true; }
                case BloodRules.ROSTER_OP_RUNNING -> { if (active.isRemoved()) return true; }
                case BloodRules.ROSTER_OP_SKIP -> { return true; }
                case BloodRules.ROSTER_OP_SWITCHES -> {
                    Element element = active.getElement();
                    var gate40 = BloodGate.BendingPlayer_reconcileCast_gate1.observe(element == null);
                    if (gate40.probe == 2) gate40 = gate40.observe(togglesPermit(active, element));
                    if (gate40.accept()) return true;
                }
                case BloodRules.ROSTER_OP_KEEP_PASSIVE -> { if (PassiveManager.hasPassive(player, active)) return true; }
                case BloodRules.ROSTER_OP_KEEP_ACTIVE -> { if (canBendIgnoreBindsCooldowns(active)) return true; }
                case BloodRules.ROSTER_OP_REMOVE -> active.remove();
                default -> throw new IllegalStateException("Unknown online cast operation");
            }
        }
        return true;
    }

    private boolean togglesPermit(CoreAbility active, Element element) {
        for (long plan = BloodRules.people_toggle_policy(active instanceof PassiveAbility); plan != 0; plan >>>= 4) {
            boolean enabled = switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_GLOBAL_TOGGLE -> !passivesDisabledByToggle();
                case BloodRules.PEOPLE_OP_ALL_PASSIVES -> isToggledPassives();
                case BloodRules.PEOPLE_OP_PASSIVE_TOGGLE -> isPassiveToggled(element);
                case BloodRules.PEOPLE_OP_PLAYER_TOGGLE -> isToggled();
                case BloodRules.PEOPLE_OP_ELEMENT_TOGGLE -> isElementToggled(element);
                default -> throw new IllegalStateException("Unknown Blood toggle operation");
            };
            if (!enabled) return false;
        }
        return true;
    }

	public boolean canBendPassive(final CoreAbility ability) {
		return permitted(Query.PREFERENCE, ability, null);
	}

	/** Check whether a passive could be enabled without altering its saved individual preference. */
    public boolean canBendPassiveIgnoringPreference(final CoreAbility ability) {
        return passiveAccess(ability, false);
    }

    private boolean passiveAccess(CoreAbility ability, boolean live) {
        long plan = BloodRules.players_passive_policy(isPermaRemoved(), ability instanceof PassiveAbility, ability instanceof FieryRage, live);
        if (plan == 0) return false;
        Element element = null;
        while (plan != 0) {
            int step = (int) (plan & 15);
            plan >>>= 4;
            switch (step) {
                case BloodRules.PLAYERS_OP_ENERGY -> {
                    if (EnergyLocks.isLocked(player.getUniqueId())) return false;
                }
                case BloodRules.PLAYERS_OP_HELD -> {
                    if (BloodInputs.held(player)) return false;
                }
                case BloodRules.PLAYERS_OP_LEASE -> {
                    if (com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.controlsCaster(player)) return false;
                }
                case BloodRules.PLAYERS_OP_REST -> {
                    if (com.projectsevenhavens.ability.util.Stamina.exhausted(player)) return false;
                }
                case BloodRules.PLAYERS_OP_PREFERENCE -> {
                    var gate41 = BloodGate.BendingPlayer_passiveAccess_gate1.observe(ability == null);
                    if (gate41.probe == 2) gate41 = gate41.observe(individualPassiveEnabled(ability));
                    if (gate41.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_PASSIVE_ENABLED -> {
                    if (!ability.isEnabled()) return false;
                }
                case BloodRules.PLAYERS_OP_ELEMENT -> {
                    element = ability.getElement();
                    var gate42 = BloodGate.BendingPlayer_passiveAccess_gate2.observe(live);
                    if (gate42.probe == 2) gate42 = gate42.observe(element == null);
                    if (gate42.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_PASSIVE_TOGGLE -> {
                    var liveBranch104 = BloodGate.BendingPlayer_passiveAccess_branch1.observe(ability == null);
                    if (liveBranch104.probe == 2) liveBranch104 = liveBranch104.observe(isPassiveToggled(live ? element : ability.getElement()));
                    if (liveBranch104.probe == 3) liveBranch104 = liveBranch104.observe(isToggledPassives());
                    if (liveBranch104.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_ELEMENT_TOGGLE -> {
                    if (!isElementToggled(element)) return false;
                }
                case BloodRules.PLAYERS_OP_ALL_TOGGLE -> {
                    if (passivesDisabledByToggle()) return false;
                }
                case BloodRules.PLAYERS_OP_PERMISSION -> {
                    var gate43 = BloodGate.BendingPlayer_passiveAccess_gate3.observe(player == null);
                    if (gate43.probe == 2) gate43 = gate43.observe(player.hasPermission("bending." + element.getName() + ".passive"));
                    if (gate43.probe == 3) gate43 = gate43.observe(player.hasPermission("bending.ability." + ability.getName()));
                    if (gate43.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_OWNERSHIP -> {
                    if (!hasElement(element)) return false;
                }
                case BloodRules.PLAYERS_OP_PRESENT -> {
                    var gate44 = BloodGate.BendingPlayer_passiveAccess_gate4.observe(canBendInWorld());
                    if (gate44.probe == 2) gate44 = gate44.observe(player.getGameMode() == GameMode.SPECTATOR);
                    if (gate44.accept()) return false;
                }
                case BloodRules.PLAYERS_OP_PASSIVE_CONTROL -> {
                    if (!meetsPassiveConditions(ability, false)) return false;
                }
                default -> throw new IllegalStateException("Unknown Blood passive gate " + step);
            }
        }
        return true;
    }

	public boolean individualPassiveEnabled(final CoreAbility ability) {
		return !player.getPersistentDataContainer().has(passiveKey(ability), org.bukkit.persistence.PersistentDataType.BYTE);
	}

	private org.bukkit.NamespacedKey passiveKey(CoreAbility ability) {
		return new org.bukkit.NamespacedKey("projectsevenhavens", "disabled_passive/" + java.util.HexFormat.of().formatHex(
				ability.getName().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
	}

    public void setIndividualPassive(CoreAbility ability, boolean enabled) {
        for (long plan = BloodRules.grants_individual(enabled); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_PREFERENCE_CLEAR -> player.getPersistentDataContainer().remove(passiveKey(ability));
                case BloodRules.GRANTS_OP_PREFERENCE_SET ->
                        player.getPersistentDataContainer().set(passiveKey(ability), org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
                case BloodRules.GRANTS_OP_PASSIVES -> PassiveManager.registerPassives(player);
                case BloodRules.GRANTS_OP_CLEAR_INSTANCES -> {
                    for (CoreAbility instance : java.util.List.copyOf(CoreAbility.getAbilities(player, ability.getClass()))) instance.remove();
                }
                default -> throw new IllegalStateException("Unknown Blood passive preference operation");
            }
        }
    }

	/** Check training passives in one pass. canBendPassive already checks the locks,
	 * exhaustion, element toggles and saved preference for this exact call. */
    public boolean canActivatePassive(final CoreAbility ability) {
        return meetsPassiveConditions(ability, true);
    }

    public boolean canUsePassive(final CoreAbility ability) {
        return passiveAccess(ability, true);
    }

	private boolean allowsControl(CoreAbility activeCast) {
        boolean chi = isChiBlocked();
        var decision21 = BloodGate.BendingPlayer_allowsControl_decision1.observe(chi);
        if (decision21.probe == 2) decision21 = decision21.observe(isParalyzed());
        boolean paralyzed = decision21.accept();
        var decision22 = BloodGate.BendingPlayer_allowsControl_decision2.observe(chi);
        if (decision22.probe == 2) decision22 = decision22.observe(paralyzed);
        if (decision22.probe == 3) decision22 = decision22.observe(isBloodbent());
        boolean blood = decision22.accept();
        for (int steps = BloodRules.playergrant_motion(chi, paralyzed, blood, activeCast != null);
                steps != 0; steps >>>= 4) {
            switch (steps & 15) {
                case BloodRules.PLAYERGRANT_OP_NAME -> {
                    if (!activeCast.getName().equalsIgnoreCase("AvatarState")) return false;
                }
                case BloodRules.PLAYERGRANT_OP_METAL -> { if (isControlledByMetalClips()) return false; }
                case BloodRules.PLAYERGRANT_OP_ALLOW -> { return true; }
                default -> throw new IllegalStateException("Unknown control restriction");
            }
        }
        return false;
    }

    private boolean meetsPassiveConditions(CoreAbility ability, boolean activation) {
        for (long plan = BloodRules.grants_passive(activation); plan != 0; plan >>>= 4) {
            boolean allowed = switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_PASSIVE_ACCESS -> canBendPassive(ability);
                case BloodRules.GRANTS_OP_FREE_HANDS -> !BloodInputs.held(player);
                case BloodRules.GRANTS_OP_ENABLED -> ability.isEnabled();
                case BloodRules.GRANTS_OP_CONTROL -> allowsControl(null);
                case BloodRules.GRANTS_OP_READY -> !isOnCooldown(ability);
                case BloodRules.GRANTS_OP_REGION -> !RegionProtection.isRegionProtected(player, player.getLocation(), ability);
                default -> throw new IllegalStateException("Unknown Blood passive activation operation");
            };
            if (!allowed) return false;
        }
        return true;
    }

	public boolean canCurrentlyBendWithWeapons() {
        // The temporary hotbar contains colored mode labels. Check its owning ability.
        final String overlay = MultiAbilityManager.getBoundMultiAbility(player);
        CoreAbility ability = null;
        for (int plan = overlay == null ? Query.HAND : Query.OVERLAY; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.PLAYERGRANT_OP_HAND -> ability = getBoundAbility();
                case BloodRules.PLAYERGRANT_OP_OVERLAY -> ability = CoreAbility.getAbility(overlay);
                case BloodRules.PLAYERGRANT_OP_INSPECT -> { return ability != null && canBendWithWeapons(ability.getElement()); }
                default -> throw new IllegalStateException("Unknown weapon access operation");
            }
        }
        return false;
    }

    public boolean canBendWithWeapons(final Element element) {
        return permitted(Query.WEAPONS, null, element);
    }

	/**
	 * Checks to see if {@link BendingPlayer} can be slowed.
	 *
	 * @return true If player can be slowed
	 */
	public boolean canBeSlowed() {
		return BloodRules.players_cooling(System.currentTimeMillis(), this.slowTime);
	}

	/**
	 * Check if the {@link BendingPlayer} can bend in the world they are in
	 */
	public boolean canBendInWorld() {
		return permitted(Query.WORLD, null, null);
	}

	/**
	 * Check if the {@link BendingPlayer} can bind the provided {@link CoreAbility}
	 * @param ability The {@link CoreAbility} to check
	 * @return True if they can bind it
	 */
	public boolean canBind(final CoreAbility ability) {
		return canBind(ability, true);
	}

	/** Inspect a menu or completion without admitting the player to a new shared link. */
	public boolean canBindPreview(final CoreAbility ability) {
		return canBind(ability, false);
	}

	// Normal recipe casts use canBind too. Restrict only direct hotbar slots, after the bind hooks.
    boolean canBindSlot(CoreAbility ability) {
        int plan = BloodRules.playergrant_slot(ability instanceof com.projectsevenhavens.team.CooperativeMove,
                ability instanceof ComboAbility);
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.PLAYERGRANT_OP_BIND -> { if (!canBind(ability)) return false; }
                case BloodRules.PLAYERGRANT_OP_DEBUG -> { if (!ComboManager.canDebugBind(player, ability)) return false; }
                default -> throw new IllegalStateException("Unknown hotbar restriction");
            }
        }
        return true;
    }

    private boolean canBind(CoreAbility ability, boolean allowAdmission) {
        long plan = BloodRules.people_binding(ability != null, ability != null && isPermaRemoved(),
                ability instanceof AvatarAbility, allowAdmission);
        if (plan == 0) return false;
        boolean owned = false;
        SubElement branch = null;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_WILDS -> {
                    if (!Wilds.permits(player, ability)) return false;
                }
                case BloodRules.PEOPLE_OP_BIND_HOOKS -> {
                    for (JavaPlugin plugin : BIND_HOOKS.keySet()) {
                        CanBindHook hook = BIND_HOOKS.get(plugin);
                        try {
                            Optional<Boolean> result = hook.canBind(this, ability);
                            if (result.isPresent()) return result.get();
                        } catch (Exception e) {
                            ProjectSevenHavens.log.severe("An error occurred while running CanBindHook registered by " + plugin.getName() + ".");
                            e.printStackTrace();
                        }
                    }
                }
                case BloodRules.PEOPLE_OP_ONLINE -> {
                    if (!player.isOnline()) return false;
                }
                case BloodRules.PEOPLE_OP_ENABLED -> {
                    if (!ability.isEnabled()) return false;
                }
                case BloodRules.PEOPLE_OP_PERMISSION -> {
                    if (!player.hasPermission("bending.ability." + ability.getName())) return false;
                }
                case BloodRules.PEOPLE_OP_ELEMENT -> owned = hasElement(ability.getElement());
                case BloodRules.PEOPLE_OP_OPTIONAL_AVATAR -> {
                    if (!owned) owned = !((AvatarAbility) ability).requireAvatar();
                }
                case BloodRules.PEOPLE_OP_ADMIT, BloodRules.PEOPLE_OP_PREVIEW -> {
                    if (!owned) owned = com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections
                            .lendsElement(player, ability, (plan & 15) == BloodRules.PEOPLE_OP_ADMIT);
                }
                case BloodRules.PEOPLE_OP_PRIMAL -> {
                    var gate45 = BloodGate.BendingPlayer_canBind_gate1.observe(owned);
                    if (gate45.probe == 2) gate45 = gate45.observe(com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.lendsElement(player, ability));
                    if (gate45.accept()) return false;
                }
                case BloodRules.PEOPLE_OP_PARENTS -> {
                    if (ability.getElement() instanceof SubElement child) {
                        branch = child;
                        if (!checkParents(child, false, true, this::hasElement)) return false;
                    }
                }
                case BloodRules.PEOPLE_OP_BRANCH -> {
                    var gate46 = BloodGate.BendingPlayer_canBind_gate2.observe(branch != null);
                    if (gate46.probe == 2) gate46 = gate46.observe(hasSubElement(branch));
                    if (gate46.accept()) return false;
                }
                default -> throw new IllegalStateException("Unknown Blood bind operation");
            }
        }
        return true;
    }

	@Override
	public boolean canBloodbendAtAnytime() {
		return permitted(Query.ANYTIME, null, null);
	}

	/**
	 * Gets a BendingPlayer instance for the provided player
	 * @param oPlayer The player
	 * @return The BendingPlayer instance
	 */
	public static BendingPlayer getBendingPlayer(@NotNull final OfflinePlayer oPlayer) {
		return OfflineBendingPlayer.ONLINE_PLAYERS.get(oPlayer.getUniqueId());
	}

	/**
	 * Gets a OfflineBendingPlayer instance for the provided player
	 * @param oPlayer The player
	 * @return The OfflineBendingPlayer instance
	 */
	public static OfflineBendingPlayer getCachedOffline(@NotNull final OfflinePlayer oPlayer) {
		return OfflineBendingPlayer.PLAYERS.get(oPlayer.getUniqueId());
	}

	/**
	 * Gets an offline BendingPlayer instance for the provided player. If the instance is
	 * not already cached, it will load it from the database.
	 * @param oPlayer The offline player
	 * @return A CompletedFuture of the OfflineBendingPlayer instance
	 */
	public static CompletableFuture<OfflineBendingPlayer> getOrLoadOfflineAsync(@NotNull final OfflinePlayer oPlayer) {
		return OfflineBendingPlayer.loadAsync(oPlayer.getUniqueId(), false);
	}

	/**
	 * Gets an offline BendingPlayer instance for the provided player. If the instance is
	 * not already cached, it will load it from the database. Note: This will do it on the
	 * main thread!
	 * @param oPlayer The offline player
	 * @return The OfflineBendingPlayer instance
	 */
	public static OfflineBendingPlayer getOrLoadOffline(@NotNull final OfflinePlayer oPlayer) {
		try {
			if (Bukkit.isPrimaryThread()) return OfflineBendingPlayer.loadNow(oPlayer.getUniqueId());
			return getOrLoadOfflineAsync(oPlayer).get();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			return null;
		} catch (ExecutionException | java.util.concurrent.CompletionException | java.util.concurrent.CancellationException e) {
			e.printStackTrace();
			return null;
		}
	}

	/**
	 * Gets a BendingPlayer instance for the provided player
	 * @param player The player
	 * @return The BendingPlayer instance
	 */
	public static BendingPlayer getBendingPlayer(@NotNull final Player player) {
		return getBendingPlayer((OfflinePlayer)player);
	}

	/**
	 * Attempts to get a {@link BendingPlayer} from specified player name. this
	 * method tries to get a {@link Player} object and gets the uuid and then
	 * calls {@link #getBendingPlayer(OfflinePlayer)}
	 *
	 * @param playerName The name of the Player
	 * @return The BendingPlayer object if {@link BendingPlayer#PLAYERS}
	 *         contains the player name, <b>NOTE: This will always return null for offline players</b>
	 *
	 * @see #getBendingPlayer(OfflinePlayer)
	 */
	public static BendingPlayer getBendingPlayer(final String playerName) {
		if (playerName == null) {
			return null;
		}
		Player player = Bukkit.getPlayer(playerName);
		return player == null ? null : getBendingPlayer(player);
	}

	/**
	 * Attempts to get a {@link OfflineBendingPlayer} from specified player name. this
	 * method tries to get a {@link Player} object and gets the uuid and then
	 * calls {@link #getBendingPlayer(OfflinePlayer)}
	 *
	 * @param playerName The name of the Player
	 * @return The OfflineBendingPlayer object if {@link BendingPlayer#PLAYERS}
	 *         contains the player name
	 *
	 * @see #getBendingPlayer(OfflinePlayer)
	 */
	public static OfflineBendingPlayer getOfflineBendingPlayer(final String playerName) {
		return playerName != null ? getBendingPlayer(Bukkit.getOfflinePlayer(playerName)) : null;
	}

	private static FileConfiguration getConfig() {
		return ConfigManager.getConfig();
	}

	@Override
	public void uncache() throws IllegalStateException {
		throw new IllegalStateException("Cannot uncache an online BendingPlayer!");
	}

	@Override
	public void uncacheAfter(long time) throws IllegalStateException {
		throw new IllegalStateException("Cannot uncache an online BendingPlayer!");
	}

	@Override
	public int getCurrentSlot() {
		return this.player.getInventory().getHeldItemSlot();
	}

	/**
	 * Gets the bukkit Player this {@link BendingPlayer} is wrapping.
	 *
	 * @return Player object this BendingPlayer is wrapping.
	 */
	public Player getPlayer() {
		return this.player;
	}

	/**
	 * Gets the map of {@link BendingPlayer}s.
	 *
	 * @return {@link #ONLINE_PLAYERS}
	 */
	public static Map<UUID, BendingPlayer> getPlayers() {
		return OfflineBendingPlayer.ONLINE_PLAYERS;
	}

	/**
	 * Gets the map of {@link OfflineBendingPlayer}s.
	 *
	 * @return {@link #PLAYERS}
	 */
	public static Map<UUID, OfflineBendingPlayer> getOfflinePlayers() {
		return OfflineBendingPlayer.PLAYERS;
	}

	/**
	 * Registers a new {@link CanBendHook} for the specified plugin. The hook changes the {@link #canBend(CoreAbility)} method
	 * @param plugin The plugin registering the hook
	 * @param hook The hook to register
	 */
	public static void registerCanBendHook(@NotNull JavaPlugin plugin, @NotNull CanBendHook hook) {
		BEND_HOOKS.put(plugin, hook);
	}

	/**
	 * Registers a new {@link CanBindHook} for the specified plugin. The hook changes the {@link #canBind(CoreAbility)} method
	 * @param plugin The plugin registering the hook
	 * @param hook The hook to register
	 */
	public static void registerCanBindHook(@NotNull JavaPlugin plugin, @NotNull CanBindHook hook) {
		BIND_HOOKS.put(plugin, hook);
	}

	/**
	 * Gets the {@link ChiAbility Chi stance} the player is in
	 *
	 * @return The player's stance object
	 */
	public StanceAbility getStance() {
		return this.stance;
	}

	/**
	 * Returns whether the player has permission to bend the subelement
	 *
	 * @param sub The SubElement
	 */
    public boolean hasSubElementPermission(final SubElement sub) {
        return checkParents(sub, sub == null, false, parent -> hasSubElementPermission(player, parent, sub));
    }

    /** Use the same branch permission for grants and command previews. */
    public static boolean hasSubElementPermission(CommandSender sender, Element parent, SubElement branch) {
        if (sender == null || parent == null || branch == null) return false;
        String base = "bending." + parent.getName().toLowerCase(java.util.Locale.ROOT) + "."
                + branch.getName().toLowerCase(java.util.Locale.ROOT);
        String node = base + branch.getType().getBending();
        boolean granted = sender.hasPermission(node);
        if (branch != Element.BLUE_FIRE || parent != Element.FIRE) return granted;

        // plugin.yml grants bluefire. Existing permission managers can also set bluefirebending.
        boolean declared = sender.hasPermission(base);
        return BloodRules.playergrant_bluefire(declared, granted,
                !declared && sender.isPermissionSet(base), !granted && sender.isPermissionSet(node));
    }

	public boolean isAvatarState() {
		return CoreAbility.hasAbility(this.player, AvatarState.class);
	}

	public boolean isBloodbent() {
		return Bloodbending.isBloodbent(this.player);
	}

	public boolean isControlledByMetalClips() {
		return MetalClips.isActivelyControlled(this.player);
	}

	/**
	 * Checks to see if a specific ability is on cooldown.
	 *
	 * @param ability The ability name to check
	 * @return true if the cooldown map contains the ability
	 */
	@Override
	public boolean isOnCooldown(final String ability) {
		Cooldown cooldown = this.cooldowns.get(ability);
		if (cooldown == null) return false;
		long now = System.currentTimeMillis();
		return BloodRules.players_cooling(cooldown.getCooldown(), now);
	}

	public boolean isParalyzed() {
		return this.player.hasMetadata("movement:stop");
	}

	/**
	 * Checks to see if the {@link BendingPlayer} is chi blocked.
	 *
	 * @return true If the player is chi blocked
	 */
	public boolean isChiBlocked() {
		return this.chiBlocked;
	}

	/**
	 * Sets the {@link BendingPlayer}'s chi blocked to false.
	 */
	public void unblockChi() {
		changeSwitch(BloodRules.ROSTER_OP_UNBLOCK, null);
	}

	/**
	 * Sets chiBlocked to true.
	 */
	public void blockChi() {
		changeSwitch(BloodRules.ROSTER_OP_BLOCK, null);
	}

	/**
	 * Checks if the {@link BendingPlayer} can be chiblocked. Will return false if they are already chiblocked
	 */
	public boolean canBeChiblocked() {
		return allowsChiBlock(true);
    }

    private boolean allowsChiBlock(boolean checkExisting) {
        boolean avatar = isAvatarState();
        var decision23 = BloodGate.BendingPlayer_allowsChiBlock_decision1.observe(avatar);
        if (decision23.probe == 2) decision23 = decision23.observe(ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.CanBeChiblocked"));
        boolean permitted = decision23.accept();
        return BloodRules.people_chi_target(avatar, permitted, checkExisting && (!avatar || permitted) && isChiBlocked());
	}

	/**
	 * Checks if the {@link BendingPlayer} is tremor sensing.
	 *
	 * @return true if player is tremor sensing
	 */
	public boolean isTremorSensing() {
		return this.tremorSense;
	}

	/**
	 * Checks if the {@link BendingPlayer} is using illumination.
	 *
	 * @return true if player is using illumination
	 */
	public boolean isIlluminating() {
		return this.illumination;
	}

	/**
	 * Check if bending is disabled in the provided world
	 * @param world The world to check
	 * @return True if bending is disabled in the world
	 */
	public static boolean isWorldDisabled(World world) {
		return DISABLED_WORLDS.contains(world.getName());
	}

	/**
	 * Removes the cooldown of an ability.
	 *
	 * @param ability The ability's cooldown to remove
	 */
	@Override
    public void removeCooldown(final String ability) {
        if (!endingCooldowns.add(ability)) return;
        try {
            Cooldown previous = cooldowns.get(ability);
            var event = new PlayerCooldownChangeEvent(player, ability, 0, Result.REMOVED);
            Bukkit.getPluginManager().callEvent(event);
            finishCooldown(BloodRules.grants_cooldown(true, false, 0), ability, false, previous, event);
        } finally {
            endingCooldowns.remove(ability);
        }
    }

    // Scratch data contains no references and is consumed before any listener can
    // re-enter. Only build an event snapshot when there are actual expirations.
    private long[] cooldownTimes = new long[0];

    @Override
    protected void removeOldCooldowns() {
        long now = System.currentTimeMillis();
        int n = cooldowns.size();
        if (n == 0) return;
        var gate47 = BloodGate.BendingPlayer_removeOldCooldowns_gate1.observe(cooldownTimes.length < n);
        if (gate47.probe == 2) gate47 = gate47.observe(cooldownTimes.length > Math.max(32L, n * 4L));
        if (gate47.accept()) {
            cooldownTimes = new long[Math.max(8, n)];
        }
        int count = 0;
        for (Cooldown entry : cooldowns.values()) cooldownTimes[count++] = entry.getCooldown();
        int due = BloodRules.players_expirations(now, count, cooldownTimes);
        if (due == 0) return;
        var liveBranch105 = BloodGate.BendingPlayer_removeOldCooldowns_branch1.observe(due < 0);
        if (liveBranch105.probe == 2) liveBranch105 = liveBranch105.observe(due > count);
        if (liveBranch105.accept()) throw new IllegalStateException("Invalid Blood cooldown batch");
        var expired = new HashMap<String, Cooldown>();
        int index = 0, next = 0;
        for (var entry : cooldowns.entrySet()) {
            if (index++ == cooldownTimes[next]) {
                expired.put(entry.getKey(), entry.getValue());
                if (++next == due) break;
            }
        }
        // Listeners may add, renew or clear other entries, including the one being retired.
		expired.forEach((key, value) -> {
			if (cooldowns.get(key) == value) removeCooldown(key);
		});
	}

	/**
	 * Sets the player's {@link StanceAbility stance}
	 * Also update any previews
	 *
	 * @param stance The player's new stance object
	 */
	public void setStance(final StanceAbility stance) {
		changeStance(this.stance, stance, null);
	}

	/** Open an unpaid stance without disturbing the current one on a veto. */
	public boolean enterStance(StanceAbility previous, CoreAbility ability) {
		return ability instanceof StanceAbility next && ability.getPlayer() == player
				&& changeStance(previous, next, ability);
	}

	private boolean changeStance(StanceAbility previous, StanceAbility next, CoreAbility payment) {
		int action = BloodRules.players_stance(changingStance, this.stance == previous, previous == next, payment != null);
        if (action != 2) return action == 1;
		String oldName = previous == null ? "" : previous.getStanceName();
		String newName = next == null ? "" : next.getStanceName();
		var world = player.getWorld();
		changingStance = true;
		try {
			var event = new PlayerStanceChangeEvent(player, oldName, newName);
			Bukkit.getPluginManager().callEvent(event);
            long plan = BloodRules.people_stance_commit(event.isCancelled(), this.stance == previous, payment != null);
            if (plan == 0) return false;
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.PEOPLE_OP_STANCE_VALID -> { if (getBendingPlayer(player) != this) return false; }
                    case BloodRules.PEOPLE_OP_STANCE_ALIVE -> { var liveBranch106 = BloodGate.BendingPlayer_changeStance_branch1.observe(player.isOnline());
                    if (liveBranch106.probe == 2) liveBranch106 = liveBranch106.observe(player.isDead());
                    if (liveBranch106.accept()) return false; }
                    case BloodRules.PEOPLE_OP_STANCE_WORLD -> { if (world != player.getWorld()) return false; }
                    case BloodRules.PEOPLE_OP_STANCE_RUNNING -> { var liveBranch107 = BloodGate.BendingPlayer_changeStance_branch2.observe(payment.isStarted());
                    if (liveBranch107.probe == 2) liveBranch107 = liveBranch107.observe(payment.isRemoved());
                    if (liveBranch107.accept()) return false; }
                    case BloodRules.PEOPLE_OP_STANCE_ACCESS -> { if (!canBend(payment)) return false; }
                    case BloodRules.PEOPLE_OP_STANCE_CHARGE -> {
                        if (!com.projectsevenhavens.ability.util.Stamina.spend(payment, false)) return false;
                    }
                    case BloodRules.PEOPLE_OP_STANCE_COMMIT -> this.stance = next;
                    default -> throw new IllegalStateException("Unknown Blood stance operation");
                }
            }
		} finally {
			changingStance = false;
		}
		finishStance(false, null, payment, oldName, newName);
		return true;
	}

	/** An expired instance cannot be resurrected by a cancellation of its cleanup notification. */
	public void endStance(StanceAbility ended) {
		finishStance(true, ended, null, null, "");
	}

    private void finishStance(boolean ending, StanceAbility ended, CoreAbility payment, String oldName, String newName) {
        for (int plan = BloodRules.roster_stance(ending, payment != null); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.ROSTER_OP_MATCH -> { var liveBranch108 = BloodGate.BendingPlayer_finishStance_branch1.observe(ended == null);
                if (liveBranch108.probe == 2) liveBranch108 = liveBranch108.observe(stance != ended);
                if (liveBranch108.accept()) return; }
                case BloodRules.ROSTER_OP_CHANGE -> { if (changeStance(ended, null, null)) return; }
                case BloodRules.ROSTER_OP_CLEAR -> {
                    stance = null;
                    oldName = ended.getStanceName();
                }
                case BloodRules.ROSTER_OP_ANNOUNCE -> ChatUtil.castStarted(payment);
                case BloodRules.ROSTER_OP_BOARD -> refreshStance(oldName, newName);
                default -> throw new IllegalStateException("Unknown stance cleanup operation");
            }
        }
    }

    private void refreshStance(String oldName, String newName) {
        for (int plan = Query.BOARD; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.ROSTER_OP_ONLINE -> { if (!player.isOnline()) return; }
                case BloodRules.ROSTER_OP_SESSION -> { if (getBendingPlayer(player) != this) return; }
                case BloodRules.ROSTER_OP_OLD -> { if (!oldName.isEmpty()) BendingBoardManager.updateBoard(player, oldName, false, 0); }
                case BloodRules.ROSTER_OP_NEW -> { if (!newName.isEmpty()) BendingBoardManager.updateBoard(player, newName, false, 0); }
                case BloodRules.ROSTER_OP_PREVIEW -> ChatUtil.displayMovePreview(player);
                default -> throw new IllegalStateException("Unknown stance board operation");
            }
        }
    }

	/**
	 * Slow the {@link BendingPlayer} for a certain amount of time.
	 *
	 * @param cooldown The amount of time to slow.
	 */
	public void slow(final long cooldown) {
		this.slowTime = BloodRules.grants_slow_until(System.currentTimeMillis(), cooldown);
	}

	/**
	 * Toggles the {@link BendingPlayer}'s bending.
	 */
	@Override
	public void toggleBending() {
		changeSwitch(BloodRules.ROSTER_OP_TOGGLE_BENDING, null);
	}

	@Override
	public void toggleAllPassives() {
		changeSwitch(BloodRules.ROSTER_OP_TOGGLE_ALL, null);
	}

	@Override
	public void toggleElement(@NotNull final Element element) {
		changeSwitch(BloodRules.ROSTER_OP_TOGGLE_ELEMENT, element);
	}

	@Override
	public void togglePassive(@NotNull final Element element) {
		changeSwitch(BloodRules.ROSTER_OP_TOGGLE_PASSIVE, element);
	}

    private void changeSwitch(int request, Element element) {
        boolean forget = true;
        for (int plan = BloodRules.roster_change(request, tremorSense, illumination); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.ROSTER_OP_TOGGLE_BENDING -> super.toggleBending();
                case BloodRules.ROSTER_OP_TOGGLE_ELEMENT -> super.toggleElement(element);
                case BloodRules.ROSTER_OP_DISABLED -> forget = !isToggled() && ownsProfile();
                case BloodRules.ROSTER_OP_ELEMENT_OFF -> forget = !isElementToggled(element) && ownsProfile();
                case BloodRules.ROSTER_OP_TOGGLE_ALL -> super.toggleAllPassives();
                case BloodRules.ROSTER_OP_TOGGLE_PASSIVE -> super.togglePassive(element);
                case BloodRules.ROSTER_OP_FORGET -> { if (forget) ComboManager.forget(player); }
                case BloodRules.ROSTER_OP_REFRESH -> refreshToggles();
                case BloodRules.ROSTER_OP_SENSE_ON -> tremorSense = true;
                case BloodRules.ROSTER_OP_SENSE_OFF -> tremorSense = false;
                case BloodRules.ROSTER_OP_LIGHT_ON -> illumination = true;
                case BloodRules.ROSTER_OP_LIGHT_OFF -> illumination = false;
                case BloodRules.ROSTER_OP_VULNERABLE -> { if (!allowsChiBlock(false)) return; }
                case BloodRules.ROSTER_OP_BLOCK -> chiBlocked = true;
                case BloodRules.ROSTER_OP_UNBLOCK -> chiBlocked = false;
                default -> throw new IllegalStateException("Unknown player switch operation");
            }
        }
    }

	/**
	 * Recalculate temporary elements the player has. This will remove any that have expired, as well as send
	 * the player a message about them
	 * @param wasOffline Whether the player was previously offline. E.g. they just logged in
	 */
	public void recalculateTempElements(boolean wasOffline) {
        runGrantPass(Query.EXPIRE, wasOffline);
    }

    private void runGrantPass(int plan, boolean wasOffline) {
        for (; plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.PLAYERGRANT_OP_SESSION -> { if (!ownsProfile()) return; }
                case BloodRules.PLAYERGRANT_OP_CLEAN -> { if (isPermaRemoved()) return; }
                case BloodRules.PLAYERGRANT_OP_EXPIRE -> {
                    if (recalculatingGrants) return;
                    recalculatingGrants = true;
                    try { expireGrants(wasOffline); }
                    finally { recalculatingGrants = false; }
                }
                case BloodRules.PLAYERGRANT_OP_REPAIR -> {
                    if (fixingSubelements) return;
                    fixingSubelements = true;
                    try { restoreSubelements(); }
                    finally { fixingSubelements = false; }
                }
                default -> throw new IllegalStateException("Unknown grant maintenance operation");
            }
        }
    }

	private void expireGrants(boolean wasOffline) {
		String expired = ConfigManager.languageConfig.get().getString("Commands.Temp.Expired" + (wasOffline ? "Offline" : ""));
		String expiredAvatar = ConfigManager.languageConfig.get().getString("Commands.Temp.ExpiredAvatar" + (wasOffline ? "Offline" : ""));

		long now = System.currentTimeMillis();
        long plan = BloodRules.grants_expiry(wasOffline, !tempElements.isEmpty() || !tempSubElements.isEmpty());
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_CHILDREN -> {
                    if (!expireTimed(now, true, expired, expiredAvatar)) return;
                }
                case BloodRules.GRANTS_OP_PARENTS -> {
                    if (!expireTimed(now, false, expired, expiredAvatar)) return;
                }
                case BloodRules.GRANTS_OP_ORPHANS -> {
                    if (!detachBranches(Set.copyOf(tempSubElements.keySet()), null, player, true)) return;
                }
                case BloodRules.GRANTS_OP_RECHECK -> {
                    removeUnusableAbilities();
                    if (!ownsProfile()) return;
                }
                case BloodRules.GRANTS_OP_RESCHEDULE -> {
                    TEMP_ELEMENTS.removeIf(pair -> pair.getLeft().getUniqueId().equals(getUUID()));
                    long[] deadlines = new long[tempElements.size() + tempSubElements.size()];
                    int count = 0;
                    for (long value : tempElements.values()) deadlines[count++] = value;
                    for (long value : tempSubElements.values()) deadlines[count++] = value;
                    long next = count == 0 ? Long.MAX_VALUE : BloodRules.players_next_grant(now, deadlines);
                    if (next != Long.MAX_VALUE) TEMP_ELEMENTS.add(new ImmutablePair<>(player, next));
                }
                case BloodRules.GRANTS_OP_PERSIST -> saveTempElements();
                case BloodRules.GRANTS_OP_NEW_GRANTS -> {
                    if (!tempElements.isEmpty() || !tempSubElements.isEmpty()) saveTempElements();
                }
                default -> throw new IllegalStateException("Unknown Blood expiry operation");
            }
        }
    }

    private boolean expireTimed(long now, boolean child, String expired, String expiredAvatar) {
        Map<? extends Element, Long> live = child ? tempSubElements : tempElements;
        if (live.isEmpty()) return true;
        var entries = new java.util.ArrayList<>(new HashMap<>(live).entrySet());
        long[] times = new long[entries.size()];
        int avatar = -1;
        for (int i = 0; i < times.length; i++) {
            var entry = entries.get(i);
            times[i] = entry.getValue();
            if (entry.getKey() == Element.AVATAR) avatar = i;
        }
        int due = BloodRules.playergrant_expirations(now, child, avatar, times);
        expiry: for (int i = 0; i < due; i++) {
            var entry = entries.get((int) (times[i] >>> 32));
            Element key = entry.getKey();
            long time = entry.getValue();
            boolean approved = false;
            for (int plan = (int) times[i]; plan != 0; plan >>>= 4) {
                switch (plan & 15) {
                    case BloodRules.ROSTER_OP_SAME_TIME -> {
                        if ((child ? tempSubElements : tempElements).getOrDefault(key, -1L) != time) continue expiry;
                    }
                    case BloodRules.ROSTER_OP_EXPIRE_CHILD -> approved = grantEvent(key, new PlayerChangeSubElementEvent(
                            null, player, (SubElement) key, PlayerChangeSubElementEvent.Result.TEMP_EXPIRE));
                    case BloodRules.ROSTER_OP_EXPIRE_PARENT -> approved = grantEvent(key, new PlayerChangeElementEvent(
                            null, player, key, PlayerChangeElementEvent.Result.TEMP_EXPIRE));
                    case BloodRules.ROSTER_OP_DELETE -> {
                        if (approved) approved = (child ? tempSubElements : tempElements).remove(key, time);
                    }
                    case BloodRules.ROSTER_OP_MESSAGE -> { if (approved) sendExpired(key, expired); }
                    case BloodRules.ROSTER_OP_AVATAR_MESSAGE -> { if (approved) sendExpired(key, expiredAvatar); }
                    case BloodRules.ROSTER_OP_CURRENT -> { if (!ownsProfile()) return false; }
                    default -> throw new IllegalStateException("Unknown grant retirement operation");
                }
            }
        }
        return true;
    }

	private void sendExpired(Element element, String template) {
		var liveBranch109 = BloodGate.BendingPlayer_sendExpired_branch1.observe(template == null);
		if (liveBranch109.probe == 2) liveBranch109 = liveBranch109.observe(template.isBlank());
		if (liveBranch109.accept()) return;
		ChatUtil.sendBrandingMessage(player, ChatUtil.color(UiColors.WARNING + template
				.replace("{element}", element.toString())
				.replace("{bending}", element.getType().getBending())
				.replace("{bender}", element.getType().getBender())
				.replace("{bend}", element.getType().getBend())));
	}

	void stopUnusableCasts() {
		if (!ownsProfile()) return;
		// Editing element access must never end an unrelated running cast on cooldown.
		for (CoreAbility prototype : java.util.List.copyOf(CoreAbility.getAbilities())) {
			for (CoreAbility active : java.util.List.copyOf(CoreAbility.getAbilities(player, prototype.getClass()))) {
				if (!reconcileCast(active, active instanceof PassiveAbility ? Query.EDIT_PASSIVE : Query.EDIT_ACTIVE)) return;
			}
		}

	}

    public void removeUnusableAbilities() {
        HashMap<Integer, String> slots = null;
        HashMap<Integer, String> valid = null;
        for (long plan = BloodRules.grants_reconcile(); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_STOP_INVALID -> stopUnusableCasts();
                case BloodRules.GRANTS_OP_VALIDATE_SLOTS -> {
                    if (!ownsProfile()) return;
                    slots = savedBinds();
                    valid = new HashMap<>();
                    for (int slot : slots.keySet()) {
                        if (canBindSlot(CoreAbility.getAbility(slots.get(slot)))) valid.put(slot, slots.get(slot));
                    }
                }
                case BloodRules.GRANTS_OP_COMMIT_SLOTS -> {
                    // Permission hooks can replace the profile or hotbar.
                    var liveBranch110 = BloodGate.BendingPlayer_removeUnusableAbilities_branch1.observe(ownsProfile());
                    if (liveBranch110.probe == 2) liveBranch110 = liveBranch110.observe(slots.equals(valid));
                    if (liveBranch110.probe == 3) liveBranch110 = liveBranch110.observe(slots.equals(savedBinds()));
                    if (liveBranch110.accept()) return;
                    applySavedBinds(valid);
                }
                case BloodRules.GRANTS_OP_PRUNE -> {
                    if (!ownsProfile()) return;
                    var current = savedBinds();
                    int[] rows = new int[slots.size() * 3];
                    int index = 0;
                    for (int slot : slots.keySet()) {
                        rows[index++] = slot;
                        rows[index++] = valid.containsKey(slot) ? 1 : 0;
                        rows[index++] = current.containsKey(slot) ? 1 : 0;
                    }
                    int count = BloodRules.grants_prune(rows);
                    for (int i = 0; i < count; i++) {
                        if (!spiritSwitch.active()) com.projectsevenhavens.storage.DBConnection.sql.modifyQuery(
                                "UPDATE psh_players SET slot" + rows[i] + " = ? WHERE uuid = ?", "null", uuid.toString());
                    }
                }
                case BloodRules.GRANTS_OP_REFRESH -> BendingBoardManager.updateAllSlots(player);
                default -> throw new IllegalStateException("Unknown Blood grant reconciliation operation");
            }
        }
    }

	/**
	 * Do all the stuff we need to after the BendingPlayer instance is loaded
	 */
	protected void postLoad() {
		restoreTogglePreferences();
        for (long plan = BloodRules.grants_login(toggled); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.GRANTS_OP_REMIND -> ChatUtil.sendBrandingMessage(player, UiColors.WARNING
                        + ConfigManager.languageConfig.get().getString("Commands.Toggle.Reminder", "Bending is disabled. Use /b toggle to enable it."));
                case BloodRules.GRANTS_OP_PRESETS -> Preset.loadPresets(player);
                case BloodRules.GRANTS_OP_PREFIX -> updateDisplayPrefix();
                case BloodRules.GRANTS_OP_RESTORE -> { if (!isPermaRemoved()) fixSubelements(); }
                case BloodRules.GRANTS_OP_LOGIN_OWNER -> { if (!ownsProfile()) return; }
                case BloodRules.GRANTS_OP_EXPIRE_CLOCKS -> removeOldCooldowns();
                case BloodRules.GRANTS_OP_EXPIRE_ACCESS -> recalculateTempElements(true);
                case BloodRules.GRANTS_OP_REGISTER_PASSIVES -> PassiveManager.registerPassives(player);
                case BloodRules.GRANTS_OP_FIRE -> FirePassive.handle(player);
                case BloodRules.GRANTS_OP_BOARD -> Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
                    var gate48 = BloodGate.BendingPlayer_postLoad_gate1.observe(player.isOnline());
                    if (gate48.probe == 2) gate48 = gate48.observe(getBendingPlayer(player) != this);
                    if (gate48.accept()) return;
                    BendingBoardManager.changeWorld(player);
                }, 1L);
                default -> throw new IllegalStateException("Unknown Blood player login operation");
            }
        }
    }

	void updateDisplayPrefix() {
        com.projectsevenhavens.spirit.listeners.SpiritBendingListener.refresh(player);
        if (!ConfigManager.languageConfig.get().getBoolean("Chat.Enable")) return;
        String prefix = ChatColor.WHITE + ChatUtil.color(ConfigManager.languageConfig.get().getString("Chat.Prefixes.Nonbender", "")) + " ";
        boolean complete = true;
        label: for (int plan = BloodRules.roster_prefix(isPermaRemoved()); plan != 0; plan >>>= 4) {
            switch (plan & 15) {
                case BloodRules.ROSTER_OP_AVATAR -> {
                    if (player.hasPermission("bending.avatar")) {
                        prefix = Element.AVATAR.getPrefix();
                        break label;
                    }
                }
                case BloodRules.ROSTER_OP_AIR -> complete = complete && hasElement(Element.AIR);
                case BloodRules.ROSTER_OP_EARTH -> complete = complete && hasElement(Element.EARTH);
                case BloodRules.ROSTER_OP_FIRE -> complete = complete && hasElement(Element.FIRE);
                case BloodRules.ROSTER_OP_WATER -> {
                    var gate49 = BloodGate.BendingPlayer_updateDisplayPrefix_gate1.observe(complete);
                    if (gate49.probe == 2) gate49 = gate49.observe(hasElement(Element.WATER));
                    if (gate49.accept()) {
                        prefix = Element.AVATAR.getPrefix();
                        break label;
                    }
                }
                case BloodRules.ROSTER_OP_PRIMARY -> {
                    if (!getElements().isEmpty()) {
                        prefix = getElements().getFirst().getPrefix();
                        break label;
                    }
                }
                case BloodRules.ROSTER_OP_TEMPORARY -> {
                    for (Element candidate : Element.getAllElements()) {
                        if (hasTempElement(candidate)) { prefix = candidate.getPrefix(); break label; }
                    }
                }
                default -> throw new IllegalStateException("Unknown display prefix operation");
            }
        }
        player.setDisplayName(prefix + ChatColor.RESET + player.getName());
    }

    @Override
    public void setCurrentSlot(int slot) {
		this.player.getInventory().setHeldItemSlot(BloodRules.grants_held(slot));
	}

	/**
	 * Toggles the {@link BendingPlayer}'s tremor sensing.
	 */
	public void toggleTremorSense() {
		changeSwitch(BloodRules.ROSTER_OP_SENSE_ON, null);
	}

	/**
	 * Toggles the {@link BendingPlayer}'s illumination.
	 */
	public void toggleIllumination() {
		changeSwitch(BloodRules.ROSTER_OP_LIGHT_ON, null);
	}

	/**
	 * Gives all subelements a player doesn't have when they log in.
	 */
	public void fixSubelements() {
        runGrantPass(Query.REPAIR, false);
    }

	private void restoreSubelements() {
		// Older profiles can already have siblings such as Flight. Offer only the new
		// branches once in that case, using the existing permission and event checks.
		var data = player.getPersistentDataContainer();
		var marker = new org.bukkit.NamespacedKey(ProjectSevenHavens.plugin, "sound_and_daggers");
		var type = org.bukkit.persistence.PersistentDataType.BYTE;
		boolean upgrade = !data.has(marker, type);
        boolean save = false;
        for (int plan = BloodRules.roster_restore(upgrade); plan != 0; plan >>>= 4) {
            int operation = plan & 15;
            switch (operation) {
                case BloodRules.ROSTER_OP_REGULAR, BloodRules.ROSTER_OP_UPGRADE -> {
                    for (Element parent : java.util.List.copyOf(elements)) {
                        boolean siblings = subelements.stream().anyMatch(child -> child.getParentElement() == parent);
                        int result = restoreChildren(parent, false, siblings, upgrade);
                        if (result < 0) return;
                        if (result > 0) save = true;
                    }
                }
                case BloodRules.ROSTER_OP_VALIDATE -> { var liveBranch111 = BloodGate.BendingPlayer_restoreSubelements_branch1.observe(ownsProfile());
                if (liveBranch111.probe == 2) liveBranch111 = liveBranch111.observe(isPermaRemoved());
                if (liveBranch111.accept()) return; }
                case BloodRules.ROSTER_OP_SAVE -> { if (save) saveSubElements(); }
                case BloodRules.ROSTER_OP_TIMED, BloodRules.ROSTER_OP_UPGRADE_TIMED -> {
                    for (var entry : new HashMap<>(tempElements).entrySet()) {
                        if (BloodRules.players_grant_due(entry.getValue(), System.currentTimeMillis(), false)) continue;
                        for (Element parent : Element.getAllElements()) {
                            boolean avatar = entry.getKey() == Element.AVATAR;
                            if (!BloodRules.grants_restore_parent(avatar, avatar && parent.isAvatarElement(), parent == entry.getKey())) continue;
                            boolean siblings = tempSubElements.keySet().stream().anyMatch(child -> child.childOf(parent));
                            if (restoreChildren(parent, true, siblings, upgrade) < 0) return;
                        }
                    }
                }
                case BloodRules.ROSTER_OP_MARK -> data.set(marker, type, (byte) 1);
                default -> throw new IllegalStateException("Unknown branch restore operation");
            }
        }
    }

    private int restoreChildren(Element parent, boolean timed, boolean siblings, boolean upgrade) {
        long[] offers = new long[3];
        if (!BloodRules.playergrant_offers(timed, siblings, upgrade, offers)) return 0;
        int added = 0;
        for (SubElement child : Element.getSubElements(parent)) {
            long offer = offers[child == Element.SOUND ? 1 : child == Element.DAGGERS ? 2 : 0];
            int result = offerChild(offer, parent, child, null, this, player);
            if (result < 0) return result;
            if (result > 0) added = result;
        }
        return added;
	}
}
