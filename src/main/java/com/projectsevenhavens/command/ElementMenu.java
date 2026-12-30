package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.event.PlayerChangeElementEvent;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.util.ChatUtil;

/** The server owns the choices and confirmation. No item or inventory title is an authorization token. */
public final class ElementMenu implements Listener {
	private record Choice(int slot, Element element, Material icon) {
		boolean allowed(Player player) {
			return Element.getElement(element.getName()) == element
					&& player.hasPermission("bending.command.choose." + element.getName().toLowerCase(Locale.ROOT));
		}
	}

	private static final List<Choice> CHOICES = List.of(
			new Choice(10, Element.AIR, Material.FEATHER),
			new Choice(12, Element.WATER, Material.WATER_BUCKET),
			new Choice(14, Element.EARTH, Material.GRASS_BLOCK),
			new Choice(16, Element.FIRE, Material.BLAZE_POWDER),
			new Choice(28, Element.CHI, Material.STICK),
			new Choice(30, SpiritElement.NEUTRAL, Material.AMETHYST_SHARD),
			new Choice(32, SpiritElement.LIGHT, Material.GLOWSTONE_DUST),
			new Choice(34, SpiritElement.DARK, Material.ECHO_SHARD));
	private static final int CONFIRM = 38;
	private static final int CLOSE = 53;
	private static ElementMenu active;
	private final ProjectSevenHavens plugin;
	private final ChooseCommand command;
	private final ElementReminders reminders;

	private ElementMenu(ProjectSevenHavens plugin, ElementReminders reminders) {
		this.plugin = plugin;
		this.command = (ChooseCommand) BendingCommand.instances.get("choose");
		this.reminders = reminders;
	}

	/** Reinstall after soft reload, retaining only the connected players' reminder budgets. */
	public static void start(ProjectSevenHavens plugin) {
		ElementReminders reminders = active == null ? new ElementReminders() : active.reminders;
		stop();
		ElementMenu menu = new ElementMenu(plugin, reminders);
		active = menu;
		var elements = plugin.getCommand("elements");
		elements.setExecutor((sender, command, label, args) -> {
			int action = BloodRules.registergate_open(args.length, active == menu, false, sender instanceof Player);
			if (action < 0) return false;
			if (action > 0) menu.command.showMenu(sender, action == 1 ? null : args[0]);
			return true;
		});
		elements.setTabCompleter((sender, command, label, args) -> {
			if (BloodRules.registergate_open(args.length, active == menu, true, sender instanceof Player) != 3
					|| !(sender instanceof Player player) || !player.hasPermission("bending.command.choose")) return List.of();
			return BendingTabComplete.getPossibleCompletions(args, CHOICES.stream().filter(c -> c.allowed(player))
					.map(c -> c.element.getName()).toList());
		});
		Bukkit.getPluginManager().registerEvents(menu, plugin);
		reminders.start(plugin);
	}

	public static void stop() {
		ElementMenu menu = active;
		if (menu == null) return;
		active = null;
		menu.reminders.stop();
		for (Player player : Bukkit.getOnlinePlayers()) close(player);
		HandlerList.unregisterAll(menu);
	}

	static boolean selectable(Element element) {
		return CHOICES.stream().anyMatch(c -> c.element == element);
	}

	static boolean available(Player player) {
		return player.hasPermission("bending.command.choose") && CHOICES.stream().anyMatch(c -> c.allowed(player));
	}

	static boolean busy(Player player) {
		return !player.isOnline() || player.isDead() || player.hasMetadata("NPC") || player.getGameMode() == GameMode.SPECTATOR
				|| MultiAbilityManager.hasMultiAbilityBound(player)
				|| CoreAbility.getAbilitiesByInstances().stream().anyMatch(a -> a.getPlayer() == player && !(a instanceof PassiveAbility));
	}

	static String text(String key, String fallback) {
		return ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Choose.Menu." + key, fallback));
	}

	// PSH has no stored revision number. Capture the state that this edit can replace or invalidate.
	private record Review(BendingPlayer profile, UUID world, List<Element> elements, List<SubElement> children,
			Map<Element, Long> temporary, Map<SubElement, Long> temporaryChildren, Map<Integer, String> binds, long cooldown) {
		Review(BendingPlayer profile) {
			this(profile, profile.getPlayer().getWorld().getUID(), List.copyOf(profile.getElements()), List.copyOf(profile.getSubElements()),
					Map.copyOf(profile.getTempElements()), Map.copyOf(profile.getTempSubElements()),
					new HashMap<>(profile.getAbilities()), profile.getCooldown("ChooseElement"));
		}

		boolean matches(Player player) {
			return player == profile.getPlayer() && player.isOnline() && world.equals(player.getWorld().getUID())
					&& BendingPlayer.getBendingPlayer(player) == profile && !profile.isPermaRemoved()
					&& elements.equals(profile.getElements()) && children.equals(profile.getSubElements())
					&& temporary.equals(profile.getTempElements()) && temporaryChildren.equals(profile.getTempSubElements())
					&& binds.equals(profile.getAbilities()) && cooldown == profile.getCooldown("ChooseElement");
		}
	}

	private static final class View implements InventoryHolder {
		final Review review;
		final Inventory inventory;
		final Map<Integer, Choice> slots = new HashMap<>();
		final boolean confirming;
		boolean closed;
		boolean queued;

		View(Review review, boolean confirming) {
			this.review = review;
			this.confirming = confirming;
			this.inventory = Bukkit.createInventory(this, 54, confirming ? ChatColor.DARK_RED + text("ConfirmTitle", "Confirm element change")
					: ChatColor.DARK_BLUE + text("Title", "Choose your element"));
		}

		@Override
		public Inventory getInventory() {
			return inventory;
		}
	}

	private static ItemStack item(Material type, String title, String... lore) {
		ItemStack item = new ItemStack(type);
		var meta = item.getItemMeta();
		meta.setDisplayName(title);
		meta.setLore(List.of(lore));
		item.setItemMeta(meta);
		return item;
	}

	// Preview the branches that pass this player's permission check. The actual
	// grants are reviewed by ElementEdits and its cancellable events on confirm.
	private static ItemStack choiceItem(Choice choice, BendingPlayer profile, String instruction) {
		var lore = new ArrayList<String>();
		for (SubElement branch : Element.getSubElements()) {
			var liveBranch189 = BloodGate.ElementMenu_choiceItem_branch1.observe(branch.childOf(choice.element));
			if (liveBranch189.probe == 2) liveBranch189 = liveBranch189.observe(profile.hasSubElementPermission(branch));
			if (liveBranch189.accept()) continue;
			if (lore.isEmpty()) lore.add(UiColors.MUTED + text("Branches", "Available branches"));
			lore.add("  " + branch.getColor() + branch.getDisplayName());
		}
		lore.add(instruction);
		return item(choice.icon, choice.element.getColor() + choice.element.getDisplayName(), lore.toArray(String[]::new));
	}

	static void open(ChooseCommand command, Player player, BendingPlayer profile, Element requested) {
		if (active == null || active.command != command) return;
		var liveBranch190 = BloodGate.ElementMenu_open_branch1.observe(busy(player));
		if (liveBranch190.probe == 2) liveBranch190 = liveBranch190.observe(player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING);
		if (liveBranch190.probe == 3) liveBranch190 = liveBranch190.observe(player.getOpenInventory().getTopInventory().getHolder() instanceof View);
		if (liveBranch190.accept()) {
			ChatUtil.sendBrandingMessage(player, UiColors.NEGATIVE + text("Busy", "Finish your current activity before choosing an element."));
			return;
		}
		Review review = new Review(profile);
		View view = new View(review, false);
		for (Choice choice : CHOICES) {
			if (!choice.allowed(player)) continue;
			if (requested == choice.element) {
				confirmation(player, review, choice);
				return;
			}
			view.slots.put(choice.slot, choice);
			view.inventory.setItem(choice.slot, choiceItem(choice, profile,
					UiColors.LINK + text("Review", "Click to review this choice.")));
		}
		if (requested != null || view.slots.isEmpty()) {
			ChatUtil.sendBrandingMessage(player, command.noPermissionMessage);
			return;
		}
		view.inventory.setItem(CLOSE, item(Material.BARRIER, UiColors.NEGATIVE + text("Close", "Close")));
		player.openInventory(view.inventory);
	}

	private static void confirmation(Player player, Review review, Choice choice) {
		View view = new View(review, true);
		view.slots.put(CONFIRM, choice);
		view.inventory.setItem(22, choiceItem(choice, review.profile,
				UiColors.WARNING + text("Warning", "This replaces your permanent elements and removes unusable binds.")));
		view.inventory.setItem(CONFIRM, item(Material.LIME_DYE, UiColors.POSITIVE
				+ text("Confirm", "Choose {element}").replace("{element}", choice.element.getDisplayName())));
		view.inventory.setItem(CLOSE, item(Material.BARRIER, UiColors.NEGATIVE + text("Cancel", "Cancel")));
		player.openInventory(view.inventory);
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void click(InventoryClickEvent event) {
		if (!(event.getView().getTopInventory().getHolder() instanceof View view)) return;
		boolean denied = event.isCancelled();
		event.setCancelled(true);
		if (!(event.getWhoClicked() instanceof Player player)) return;
		Choice choice = view.slots.get(event.getRawSlot());
		if (!BloodRules.menu_click(denied, view.closed, view.queued, event.getClick() == ClickType.LEFT,
				player == view.review.profile.getPlayer(), choice != null, event.getRawSlot() == CLOSE)) return;
		view.queued = true;
		Bukkit.getScheduler().runTask(plugin, () -> handle(player, view, choice));
	}

	private boolean accepted(Player player, View view, Choice choice, int[] checks) {
		for (int step : checks) {
			boolean pass = switch (step) {
				case BloodRules.REGISTERGATE_OP_ACTIVE -> active == this;
				case BloodRules.REGISTERGATE_OP_REVIEW -> view.review.matches(player);
				case BloodRules.REGISTERGATE_OP_IDLE -> !busy(player);
				case BloodRules.REGISTERGATE_OP_CHOOSE -> player.hasPermission("bending.command.choose");
				case BloodRules.REGISTERGATE_OP_ALLOWED -> choice.allowed(player);
				case BloodRules.REGISTERGATE_OP_CRAFTING -> player.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING;
				case BloodRules.REGISTERGATE_OP_REGISTERED -> Element.getElement(choice.element.getName()) == choice.element;
				default -> false;
			};
			if (!pass) return false;
		}
		return true;
	}

	private void handle(Player player, View view, Choice choice) {
		int[] initial = new int[4], commit = new int[5];
		int action = BloodRules.registergate_view(active == this, view.closed, choice != null, view.confirming, initial, commit);
		var liveBranch191 = BloodGate.ElementMenu_handle_branch1.observe(action < 0);
		if (liveBranch191.probe == 2) liveBranch191 = liveBranch191.observe(player.isOnline());
		if (liveBranch191.probe == 3) liveBranch191 = liveBranch191.observe(player.getOpenInventory().getTopInventory().getHolder() != view);
		if (liveBranch191.accept()) return;
		if (action == 0) {
			close(player);
			return;
		}
		if (!accepted(player, view, choice, initial)) {
			close(player);
			ChatUtil.sendBrandingMessage(player, UiColors.NEGATIVE + text("Changed", "Your profile changed. Open /elements again."));
			return;
		}
		if (action == 1) {
			confirmation(player, view.review, choice);
			return;
		}
		close(player);
		// InventoryClose and element-change listeners can replace the profile, reopen a view or reload PSH.
		command.confirm(player, view.review.profile, choice.element, () -> accepted(player, view, choice, commit));
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void drag(InventoryDragEvent event) {
		if (event.getView().getTopInventory().getHolder() instanceof View) event.setCancelled(true);
	}

	@EventHandler
	public void closed(InventoryCloseEvent event) {
		if (event.getInventory().getHolder() instanceof View view) view.closed = true;
	}

	private static void close(Player player) {
		if (player.getOpenInventory().getTopInventory().getHolder() instanceof View view && !view.closed) {
			view.closed = true;
			player.closeInventory();
		}
	}

	@EventHandler
	public void join(PlayerJoinEvent event) {
		reminders.join(event.getPlayer());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void removing(PlayerChangeElementEvent event) {
		var liveBranch192 = BloodGate.ElementMenu_removing_branch1.observe(event.isAsynchronous());
		if (liveBranch192.probe == 2) liveBranch192 = liveBranch192.observe(event.getResult() == PlayerChangeElementEvent.Result.REMOVE);
		if (liveBranch192.accept()) {
			BendingPlayer profile = BendingPlayer.getBendingPlayer(event.getTarget());
			if (profile != null && !profile.getElements().isEmpty()) reminders.removing(profile.getUUID());
		}
	}

	@EventHandler
	public void quit(PlayerQuitEvent event) {
		reminders.leave(event.getPlayer());
		close(event.getPlayer());
	}

	@EventHandler
	public void death(PlayerDeathEvent event) {
		close(event.getEntity());
	}

	@EventHandler
	public void world(PlayerChangedWorldEvent event) {
		close(event.getPlayer());
	}
}
