package com.projectsevenhavens;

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
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.Element.MultiSubElement;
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
		if (cooldown <= 0 || !addingCooldowns.add(ability)) {
			return;
		}

		final Cooldown previous = cooldowns.get(ability);
		final PlayerCooldownChangeEvent event = new PlayerCooldownChangeEvent(this.player, ability, cooldown, Result.ADDED);
		try {
			Bukkit.getPluginManager().callEvent(event);
		} finally {
			addingCooldowns.remove(ability);
		}

		if (!event.isCancelled()) {
			if (event.getCooldown() <= 0 || getBendingPlayer(player) != this || cooldowns.get(ability) != previous) return;
            final long now = System.currentTimeMillis();
            this.cooldowns.put(ability, new Cooldown(now + Math.min(event.getCooldown(), Long.MAX_VALUE - now), database));

			if (ability.equalsIgnoreCase(this.getBoundAbilityName())) {
				ChatUtil.displayMovePreview(this.player);
			}
			
			BendingBoardManager.updateBoard(this.player, ability, true, 0);
			CooldownCommand.addCooldownType(ability);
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
		if (this.isAvatarState()) {
			return this.isChiBlocked();
		}

		return !this.canBendIgnoreBindsCooldowns(CoreAbility.getAbility("Bloodbending")) || !this.isToggled();
	}

	public boolean canBend(final CoreAbility ability) {
		return this.canBend(ability, false, false);
	}

	private boolean canBend(final CoreAbility ability, final boolean ignoreBinds, final boolean ignoreCooldowns) {
		if (ability == null || isPermaRemoved() || EnergyLocks.isLocked(player.getUniqueId())
				|| !Wilds.permits(player, ability) || BloodInputs.held(player)
				|| com.projectsevenhavens.ability.util.Stamina.exhausted(player)
				|| com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.controlsCaster(player)
				&& !(ignoreBinds && ignoreCooldowns
					&& com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.mayMaintain(player, ability))) {
			return false;
		}
		// Loop through all hooks and test them
		for (JavaPlugin plugin : BEND_HOOKS.keySet()) {
			CanBendHook hook = BEND_HOOKS.get(plugin);
			try {
				Optional<Boolean> result = hook.canBend(this, ability, ignoreBinds, ignoreCooldowns);
				if (result.isPresent()) return result.get(); //If the hook didn't return
			} catch (Exception e) {
				ProjectSevenHavens.log.severe("An error occurred while running CanBendHook registered by " + plugin.getName() + ".");
				e.printStackTrace();
			}
		}

		if (this.player.isDead() || this.player.getGameMode() == GameMode.SPECTATOR
				&& !(ignoreBinds && ignoreCooldowns
					&& com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.mayFollow(this.player, ability))) {
			return false;
		} else if (Commands.isToggledForAll || !this.isToggled() || !this.isElementToggled(ability.getElement())) {
			return false;
		} else if (!this.canBind(ability)) {
			ChatUtil.castUnavailable(player, ability);
			return false;
		} else if (ability.getPlayer() != null && ability.getLocation() != null && !this.player.getWorld().equals(ability.getLocation().getWorld())) {
			return false;
		} else if (!ignoreCooldowns && this.isOnCooldown(ability.getName())) {
			ChatUtil.castOnCooldown(player, ability);
			return false;
		} else if (!ignoreBinds && (!ability.getName().equals(this.getBoundAbilityName()))) {
			return false;
		} else if (!canBendInWorld()) {
			return false;
		}

		if (!ignoreCooldowns && this.cooldowns.containsKey(ability.getName())) {
			if (System.currentTimeMillis() - this.cooldowns.get(ability.getName()).getCooldown() <= ConfigManager.ownerSettings().getLong("Properties.GlobalCooldown")) {
				return false;
			}

			this.cooldowns.remove(ability.getName());
		}

		if (this.isChiBlocked() || this.isParalyzed() || (this.isBloodbent() && !ability.getName().equalsIgnoreCase("AvatarState")) || this.isControlledByMetalClips()) {
			return false;
		}
		if (RegionProtection.isRegionProtected(this.player, player.getLocation(), ability)) {
			ChatUtil.castProtected(player, ability);
			return false;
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

	public boolean passivesDisabledByToggle() {
		return (Commands.isToggledForAll || !isToggled())
				&& ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending");
	}

	private void refreshToggles() {
		// A toggle suspends matching effects without erasing any of the player's saved binds.
		for (CoreAbility active : java.util.List.copyOf(CoreAbility.getAbilitiesByInstances())) {
			if (!ownsProfile()) return;
			if (active.getPlayer() != player || active.isRemoved()
					|| active instanceof com.projectsevenhavens.ability.AddonAbility) continue;
			Element element = active.getElement();
			if (element == null) continue;
			boolean disabled = active instanceof PassiveAbility
					? passivesDisabledByToggle() || !isToggledPassives() || !isPassiveToggled(element)
					: !isToggled();
			if (disabled || !isElementToggled(element)) active.remove();
		}
		if (ownsProfile()) PassiveManager.registerPassives(this.player);
	}

	public boolean canBendPassive(final CoreAbility ability) {
		return canBendPassiveIgnoringPreference(ability) && individualPassiveEnabled(ability);
	}

	/** Check whether a passive could be enabled without altering its saved individual preference. */
	public boolean canBendPassiveIgnoringPreference(final CoreAbility ability) {
        if (isPermaRemoved() || EnergyLocks.isLocked(player.getUniqueId())) return false;
        if (com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.controlsCaster(player)) return false;
		if (ability instanceof com.projectsevenhavens.ability.PassiveAbility && !(ability instanceof FieryRage)
				&& com.projectsevenhavens.ability.util.Stamina.exhausted(player)) return false;
		if (ability == null || !this.isPassiveToggled(ability.getElement()) || !this.isToggledPassives()) {
			return false; // If the passive is disabled.
		}
		final Element element = ability.getElement();
		if (element == null || !isElementToggled(element) || passivesDisabledByToggle()) {
			return false;
		}

		if (this.player == null) {
			return false;
		} else if (!this.player.hasPermission("bending." + element.getName() + ".passive")) {
			return false;
		} else if (!this.player.hasPermission("bending.ability." + ability.getName())) {
			return false;
		} else if (!this.hasElement(element)) {
			return false;
		} else if (!this.canBendInWorld()) {
			return false;
		} else return this.player.getGameMode() != GameMode.SPECTATOR;
	}

	public boolean individualPassiveEnabled(final CoreAbility ability) {
		return !player.getPersistentDataContainer().has(passiveKey(ability), org.bukkit.persistence.PersistentDataType.BYTE);
	}

	private org.bukkit.NamespacedKey passiveKey(CoreAbility ability) {
		return new org.bukkit.NamespacedKey("projectsevenhavens", "disabled_passive/" + java.util.HexFormat.of().formatHex(
				ability.getName().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
	}

	public void setIndividualPassive(CoreAbility ability, boolean enabled) {
		if (enabled) {
			player.getPersistentDataContainer().remove(passiveKey(ability));
			com.projectsevenhavens.ability.util.PassiveManager.registerPassives(player);
		} else {
			player.getPersistentDataContainer().set(passiveKey(ability), org.bukkit.persistence.PersistentDataType.BYTE, (byte)1);
			for (CoreAbility instance : java.util.List.copyOf(CoreAbility.getAbilities(player, ability.getClass()))) instance.remove();
		}
	}

	/** Check training passives in one pass. canBendPassive already checks the locks,
	 * exhaustion, element toggles and saved preference for this exact call. */
	public boolean canActivatePassive(final CoreAbility ability) {
		return canBendPassive(ability) && !BloodInputs.held(player)
				&& ability.isEnabled() && meetsPassiveConditions(ability);
	}

	public boolean canUsePassive(final CoreAbility ability) {
        if (isPermaRemoved() || EnergyLocks.isLocked(player.getUniqueId()) || BloodInputs.held(player)) return false;
		if (ability instanceof com.projectsevenhavens.ability.PassiveAbility && !(ability instanceof FieryRage)
				&& com.projectsevenhavens.ability.util.Stamina.exhausted(player)) return false;
		if (ability != null && !individualPassiveEnabled(ability)) return false;
		if (ability == null || !ability.isEnabled()) {
			return false;
		}
		final Element element = ability.getElement();
		if (passivesDisabledByToggle() || !this.isElementToggled(element) || !this.isPassiveToggled(element) || !this.isToggledPassives()) {
			return false;
		}
		return meetsPassiveConditions(ability);
	}

	private boolean meetsPassiveConditions(final CoreAbility ability) {
		if (this.isChiBlocked() || this.isParalyzed() || this.isBloodbent()) {
			return false;
		} else if (this.isOnCooldown(ability)) {
			return false;
		} else return !RegionProtection.isRegionProtected(this.player, this.player.getLocation(), ability);
	}

	public boolean canCurrentlyBendWithWeapons() {
        // The temporary hotbar contains colored mode labels. Check its owning ability.
        final String overlay = MultiAbilityManager.getBoundMultiAbility(player);
        final CoreAbility ability = overlay == null ? getBoundAbility() : CoreAbility.getAbility(overlay);
        return ability != null && canBendWithWeapons(ability.getElement());
    }

    public boolean canBendWithWeapons(final Element element) {
        return !GeneralMethods.isWeapon(player.getInventory().getItemInMainHand().getType())
                || !GeneralMethods.getElementsWithNoWeaponBending().contains(element);
    }

	/**
	 * Checks to see if {@link BendingPlayer} can be slowed.
	 *
	 * @return true If player can be slowed
	 */
	public boolean canBeSlowed() {
		return (System.currentTimeMillis() > this.slowTime);
	}

	/**
	 * Check if the {@link BendingPlayer} can bend in the world they are in
	 */
	public boolean canBendInWorld() {
		return !EnergyLocks.isLocked(player.getUniqueId()) && !DISABLED_WORLDS.contains(this.player.getWorld().getName());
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
		return !(ability instanceof com.projectsevenhavens.team.CooperativeMove) && canBind(ability)
				&& (!(ability instanceof ComboAbility) || ComboManager.canDebugBind(player, ability));
	}

	private boolean canBind(CoreAbility ability, boolean allowAdmission) {
        if (ability == null || isPermaRemoved() || !Wilds.permits(player, ability)) return false;
		//Loop through all hooks and test them
		for (JavaPlugin plugin : BIND_HOOKS.keySet()) {
			CanBindHook hook = BIND_HOOKS.get(plugin);
			try {
				Optional<Boolean> result = hook.canBind(this, ability);
				if (result.isPresent()) return result.get(); //If the hook didn't return
			} catch (Exception e) {
				ProjectSevenHavens.log.severe("An error occurred while running CanBindHook registered by " + plugin.getName() + ".");
				e.printStackTrace();
			}
		}

		if (ability == null || !this.player.isOnline() || !ability.isEnabled()) {
			return false;
		} else if (!this.player.hasPermission("bending.ability." + ability.getName())) {
			return false;
		} else if (!this.hasElement(ability.getElement()) && !(ability instanceof AvatarAbility avatarAbility && !avatarAbility.requireAvatar())
                && !com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections.lendsElement(this.player, ability, allowAdmission)
                && !com.projectsevenhavens.spirit.utilities.PrimalConnectionLease.lendsElement(this.player, ability)) {
			return false;
		} else if (ability.getElement() instanceof SubElement subElement) {
            if (subElement instanceof MultiSubElement multiSubElement) {
				for (Element parent : multiSubElement.getParentElements()) {
					if (!this.hasElement(parent)) return false;
				}
			} else if (!this.hasElement(subElement.getParentElement())) {
				return false;
			}
			return this.hasSubElement(subElement);
		}
		return true;
	}

	@Override
	public boolean canBloodbendAtAnytime() {
		return this.canBloodbend() && this.player.hasPermission("bending.water.bloodbending.anytime");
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
		if (sub == null) {
			return false;
		}

		if (sub instanceof MultiSubElement multiSubElement) {
			for (Element parent : multiSubElement.getParentElements()) {
				if (this.player.hasPermission("bending." + parent.getName().toLowerCase(java.util.Locale.ROOT) + "." + sub.getName().toLowerCase(java.util.Locale.ROOT) + sub.getType().getBending())) {
					return true;
				}
			}
			return false;
		}

		return this.player.hasPermission("bending." + sub.getParentElement().getName().toLowerCase(java.util.Locale.ROOT) + "." + sub.getName().toLowerCase(java.util.Locale.ROOT) + sub.getType().getBending());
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
		return cooldown != null && System.currentTimeMillis() < cooldown.getCooldown();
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
		this.chiBlocked = false;
	}

	/**
	 * Sets chiBlocked to true.
	 */
	public void blockChi() {
		if (this.isAvatarState() && !ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.CanBeChiblocked")) return;

		this.chiBlocked = true;
		ComboManager.forget(player);
	}

	/**
	 * Checks if the {@link BendingPlayer} can be chiblocked. Will return false if they are already chiblocked
	 */
	public boolean canBeChiblocked() {
		return (!this.isAvatarState() || ConfigManager.avatarStateConfig.get().getBoolean("AvatarState.CanBeChiblocked")) && !this.isChiBlocked();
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
			Cooldown expected = this.cooldowns.get(ability);
			final PlayerCooldownChangeEvent event = new PlayerCooldownChangeEvent(this.player, ability, 0, Result.REMOVED);
			Bukkit.getPluginManager().callEvent(event);
			if (event.isCancelled() || this.cooldowns.get(ability) != expected || getBendingPlayer(player) != this) return;
			this.cooldowns.remove(ability);
			if (ability.equalsIgnoreCase(this.getBoundAbilityName())) ChatUtil.displayMovePreview(this.player);
			BendingBoardManager.updateBoard(this.player, ability, false, 0);
		} finally {
			endingCooldowns.remove(ability);
		}
	}

	/** Cooldown listeners may add, renew or clear other entries, including the one being retired. */
	@Override
	protected void removeOldCooldowns() {
		long now = System.currentTimeMillis();
		if (cooldowns.isEmpty()) return;
		var expired = new HashMap<String, Cooldown>();
		cooldowns.forEach((key, value) -> {
			if (value.getCooldown() <= now) expired.put(key, value);
		});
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
		if (changingStance || this.stance != previous) return false;
		if (previous == next) return payment == null;
		String oldName = previous == null ? "" : previous.getStanceName();
		String newName = next == null ? "" : next.getStanceName();
		var world = player.getWorld();
		changingStance = true;
		try {
			var event = new PlayerStanceChangeEvent(player, oldName, newName);
			Bukkit.getPluginManager().callEvent(event);
			if (event.isCancelled() || this.stance != previous || getBendingPlayer(player) != this) return false;
			if (payment != null && (!player.isOnline() || player.isDead() || world != player.getWorld()
					|| !payment.isStarted() || payment.isRemoved() || !canBend(payment)
					|| !com.projectsevenhavens.ability.util.Stamina.spend(payment, false))) return false;
			this.stance = next;
		} finally {
			changingStance = false;
		}
		if (payment != null) ChatUtil.castStarted(payment);
		refreshStance(oldName, newName);
		return true;
	}

	/** An expired instance cannot be resurrected by a cancellation of its cleanup notification. */
	public void endStance(StanceAbility ended) {
		if (ended == null || this.stance != ended) return;
		if (!changeStance(ended, null, null) && this.stance == ended) {
			this.stance = null;
			refreshStance(ended.getStanceName(), "");
		}
	}

	private void refreshStance(String oldName, String newName) {
		if (!player.isOnline() || getBendingPlayer(player) != this) return;
		if (!oldName.isEmpty()) BendingBoardManager.updateBoard(player, oldName, false, 0);
		if (!newName.isEmpty()) BendingBoardManager.updateBoard(player, newName, false, 0);
		ChatUtil.displayMovePreview(player);
	}

	/**
	 * Slow the {@link BendingPlayer} for a certain amount of time.
	 *
	 * @param cooldown The amount of time to slow.
	 */
	public void slow(final long cooldown) {
		this.slowTime = System.currentTimeMillis() + cooldown;
	}

	/**
	 * Toggles the {@link BendingPlayer}'s bending.
	 */
	@Override
	public void toggleBending() {
		super.toggleBending();
		if (!isToggled() && ownsProfile()) ComboManager.forget(player);
		refreshToggles();
	}

	@Override
	public void toggleAllPassives() {
		super.toggleAllPassives();
		refreshToggles();
	}

	@Override
	public void toggleElement(@NotNull final Element element) {
		super.toggleElement(element);
		if (!isElementToggled(element) && ownsProfile()) ComboManager.forget(player);
		refreshToggles();
	}

	@Override
	public void togglePassive(@NotNull final Element element) {
		super.togglePassive(element);
		refreshToggles();
	}

	/**
	 * Recalculate temporary elements the player has. This will remove any that have expired, as well as send
	 * the player a message about them
	 * @param wasOffline Whether the player was previously offline. E.g. they just logged in
	 */
	public void recalculateTempElements(boolean wasOffline) {
		if (!ownsProfile() || recalculatingGrants) return;
		recalculatingGrants = true;
		try {
			expireGrants(wasOffline);
		} finally {
			recalculatingGrants = false;
		}
	}

	private void expireGrants(boolean wasOffline) {
		String expired = ConfigManager.languageConfig.get().getString("Commands.Temp.Expired" + (wasOffline ? "Offline" : ""));
		String expiredAvatar = ConfigManager.languageConfig.get().getString("Commands.Temp.ExpiredAvatar" + (wasOffline ? "Offline" : ""));

		long now = System.currentTimeMillis();
		boolean hadTemporary = !tempElements.isEmpty() || !tempSubElements.isEmpty();
		for (var entry : new HashMap<>(tempSubElements).entrySet()) {
			SubElement sub = entry.getKey();
			long time = entry.getValue();
			if (time == -1L || now < time || tempSubElements.getOrDefault(sub, -1L) != time) continue;
			var event = new PlayerChangeSubElementEvent(null, player, sub, PlayerChangeSubElementEvent.Result.TEMP_EXPIRE);
			if (grantEvent(sub, event) && tempSubElements.remove(sub, time)) sendExpired(sub, expired);
			if (!ownsProfile()) return;
		}
		for (var entry : new HashMap<>(tempElements).entrySet()) {
			Element element = entry.getKey();
			long time = entry.getValue();
			if (now < time || tempElements.getOrDefault(element, -1L) != time) continue;
			var event = new PlayerChangeElementEvent(null, player, element, PlayerChangeElementEvent.Result.TEMP_EXPIRE);
			if (grantEvent(element, event) && tempElements.remove(element, time)) {
				sendExpired(element, element == Element.AVATAR ? expiredAvatar : expired);
			}
			if (!ownsProfile()) return;
		}
		for (SubElement sub : Set.copyOf(tempSubElements.keySet())) {
			if (tempSubElements.getOrDefault(sub, 0L) != -1L || hasTemporaryParent(sub)) continue;
			var event = new PlayerChangeSubElementEvent(null, player, sub, PlayerChangeSubElementEvent.Result.TEMP_PARENT_EXPIRE);
			if (grantEvent(sub, event) && !hasTemporaryParent(sub)) tempSubElements.remove(sub, -1L);
			if (!ownsProfile()) return;
		}
		removeUnusableAbilities();
		if (!ownsProfile()) return;
		TEMP_ELEMENTS.removeIf(pair -> pair.getLeft().getUniqueId().equals(this.getUUID()));
		long next = Long.MAX_VALUE;
		for (long value : tempElements.values()) if (value > now) next = Math.min(next, value);
		for (long value : tempSubElements.values()) if (value > now) next = Math.min(next, value);
		if (next != Long.MAX_VALUE) TEMP_ELEMENTS.add(new ImmutablePair<>(player, next));
		if (hadTemporary || !wasOffline || !tempElements.isEmpty() || !tempSubElements.isEmpty()) saveTempElements();
	}

	private void sendExpired(Element element, String template) {
		if (template == null || template.isBlank()) return;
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
				if (!ownsProfile()) return;
				if (active.isRemoved()) continue;
				if (active instanceof PassiveAbility ? PassiveManager.hasPassive(player, active)
						: canBendIgnoreBindsCooldowns(active)) continue;
				if (!ownsProfile()) return;
				active.remove();
			}
		}

	}

	public void removeUnusableAbilities() {
		stopUnusableCasts();
		if (!ownsProfile()) return;
		final HashMap<Integer, String> slots = savedBinds();
		final HashMap<Integer, String> finalAbilities = new HashMap<>();
		for (final int i : slots.keySet()) {
			if (this.canBindSlot(CoreAbility.getAbility(slots.get(i)))) {
				// The player will still be able to use this given Ability, do not remove it from their binds.
				finalAbilities.put(i, slots.get(i));
			}
		}
		// Permission hooks may reload the plugin or replace the hotbar during expiry.
		if (ownsProfile() && !slots.equals(finalAbilities) && slots.equals(savedBinds())) {
			applySavedBinds(finalAbilities);
			if (!ownsProfile()) return;
			var current = savedBinds();
			// A missing addon may own another stored slot. Never erase it just because
			// a different move lost permission during automatic cleanup.
			for (int slot : slots.keySet()) {
				if (!spiritSwitch.active() && slot >= 1 && slot <= 9 && !finalAbilities.containsKey(slot) && !current.containsKey(slot)) {
					com.projectsevenhavens.storage.DBConnection.sql.modifyQuery(
							"UPDATE psh_players SET slot" + slot + " = ? WHERE uuid = ?", "null", uuid.toString());
				}
			}
			BendingBoardManager.updateAllSlots(player);
		}
	}

	/**
	 * Do all the stuff we need to after the BendingPlayer instance is loaded
	 */
	protected void postLoad() {
		restoreTogglePreferences();
		if (!this.toggled) {
			ChatUtil.sendBrandingMessage(this.player, UiColors.WARNING + ConfigManager.languageConfig.get().getString("Commands.Toggle.Reminder", "Bending is disabled. Use /b toggle to enable it."));
		}

		Preset.loadPresets(this.player);

		updateDisplayPrefix();
        if (!isPermaRemoved()) this.fixSubelements();
		if (!ownsProfile()) return;
		this.removeOldCooldowns();
		if (!ownsProfile()) return;
		this.recalculateTempElements(true); //Remove all temp elements that have expired and send messages about them
		if (!ownsProfile()) return;
		PassiveManager.registerPassives(this.player);
		FirePassive.handle(player);

		// Avoid opening a board on a stale session after a rapid reconnect.
		Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
			if (!player.isOnline() || getBendingPlayer(player) != this) return;
			//Hide the board if they spawn in a world with bending disabled
			BendingBoardManager.changeWorld(this.player);
		}, 1L);
	}

	void updateDisplayPrefix() {
        com.projectsevenhavens.spirit.listeners.SpiritBendingListener.refresh(player);
        if (!ConfigManager.languageConfig.get().getBoolean("Chat.Enable")) return;
        String prefix = ChatColor.WHITE + ChatUtil.color(ConfigManager.languageConfig.get().getString("Chat.Prefixes.Nonbender", "")) + " ";
        if (!isPermaRemoved()) {
            if (player.hasPermission("bending.avatar") || hasElement(Element.AIR) && hasElement(Element.EARTH)
                    && hasElement(Element.FIRE) && hasElement(Element.WATER)) {
                prefix = Element.AVATAR.getPrefix();
            } else if (!getElements().isEmpty()) {
                prefix = getElements().getFirst().getPrefix();
            } else {
                for (Element candidate : Element.getAllElements()) {
                    if (hasTempElement(candidate)) { prefix = candidate.getPrefix(); break; }
                }
            }
        }
        player.setDisplayName(prefix + ChatColor.RESET + player.getName());
    }

    @Override
    public void setCurrentSlot(int slot) {
		this.player.getInventory().setHeldItemSlot(slot % 9);
	}

	/**
	 * Toggles the {@link BendingPlayer}'s tremor sensing.
	 */
	public void toggleTremorSense() {
		this.tremorSense = !this.tremorSense;
	}

	/**
	 * Toggles the {@link BendingPlayer}'s illumination.
	 */
	public void toggleIllumination() {
		this.illumination = !this.illumination;
	}

	/**
	 * Gives all subelements a player doesn't have when they log in.
	 */
	public void fixSubelements() {
		if (!ownsProfile() || isPermaRemoved() || fixingSubelements) return;
		fixingSubelements = true;
		try {
			restoreSubelements();
		} finally {
			fixingSubelements = false;
		}
	}

	private void restoreSubelements() {
		// Older profiles can already have siblings such as Flight. Offer only the new
		// branches once in that case, using the existing permission and event checks.
		var data = player.getPersistentDataContainer();
		var marker = new org.bukkit.NamespacedKey(ProjectSevenHavens.plugin, "sound_and_daggers");
		var type = org.bukkit.persistence.PersistentDataType.BYTE;
		boolean upgrade = !data.has(marker, type);
		Set<SubElement> additions = upgrade ? Set.of(Element.SOUND, Element.DAGGERS) : Set.of();
		boolean save = false;
		for (Element element : java.util.List.copyOf(this.elements)) {
			boolean hasChildren = this.subelements.stream().anyMatch(sub -> sub.getParentElement() == element);
			if (hasChildren && !upgrade) continue;
			for (SubElement sub : Element.getSubElements(element)) {
				if (subelements.contains(sub) || hasChildren && !additions.contains(sub)) continue;
				if (this.hasSubElementPermission(sub)) {
                    var grant = new PlayerChangeSubElementEvent(null, player, sub, PlayerChangeSubElementEvent.Result.ADD);
                    if (!grantEvent(sub, grant) || !hasSubElementPermission(sub)) continue;
                    if (!ownsProfile() || isPermaRemoved()) return;
                    if (!elements.contains(element) || subelements.contains(sub)) continue;
                    this.addSubElement(sub);
                    save = true;
				}
			}
		}

		if (!ownsProfile() || isPermaRemoved()) return;
		if (save) saveSubElements();
		// Temporary subelements stay linked to their temporary parent. Do not overwrite
		// a separately timed grant or regrant a child vetoed while its siblings exist.
		for (var entry : new HashMap<>(tempElements).entrySet()) {
			if (entry.getValue() <= System.currentTimeMillis()) continue;
			for (Element parent : Element.getAllElements()) {
				if (entry.getKey() == Element.AVATAR ? !parent.isAvatarElement() : parent != entry.getKey()) continue;
				boolean hasChildren = tempSubElements.keySet().stream().anyMatch(child -> child.childOf(parent));
				if (hasChildren && !upgrade) continue;
				for (SubElement sub : Element.getSubElements(parent)) {
					if (hasChildren && !additions.contains(sub)) continue;
					if (!hasSubElementPermission(sub) || hasSubElement(sub)) continue;
					var event = new PlayerChangeSubElementEvent(null, player, sub, PlayerChangeSubElementEvent.Result.TEMP_PARENT_ADD);
					if (!grantEvent(sub, event) || !hasSubElementPermission(sub)) continue;
					if (!ownsProfile() || isPermaRemoved()) return;
					if (hasTempElement(parent) && !hasSubElement(sub)) tempSubElements.putIfAbsent(sub, -1L);
				}
			}
		}
		if (upgrade && ownsProfile() && !isPermaRemoved()) data.set(marker, type, (byte) 1);
	}
}
