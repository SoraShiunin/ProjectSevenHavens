package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.projectsevenhavens.OfflineBendingPlayer;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.ElementType;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import org.jetbrains.annotations.NotNull;

/**
 * Executor for /b who. Extends {@link BendingCommand}.
 */
public class WhoCommand extends BendingCommand {
	final Map<String, String> playerInfoWords = new HashMap<String, String>();

	private final String databaseOverload, noPlayersOnline, playerOffline, playerUnknown, subelementsWithoutParentElements, elementSpaces;

    //Air
    private final String canFly, canUseSpiritualProjection;

    //Water
    private final String canPlantbend, canBloodbendAnytime, canBloodbend, canIcebend, canHeal;

    //Earth
    private final String canMetalbend, canLavabend, canSandbend;

    //Fire
    private final String canCombustionbend, canLightningbend, canUseBlueFire;

	public WhoCommand() {
		super("who", "/b who [Page/Player]", ConfigManager.languageConfig.get().getString("Commands.Who.Description"), new String[] { "who", "w" });

		this.databaseOverload = ConfigManager.languageConfig.get().getString("Commands.Who.DatabaseOverload");
		this.noPlayersOnline = ConfigManager.languageConfig.get().getString("Commands.Who.NoPlayersOnline");
		this.playerOffline = ConfigManager.languageConfig.get().getString("Commands.Who.PlayerOffline");
		this.playerUnknown = ConfigManager.languageConfig.get().getString("Commands.Who.PlayerUnknown");
        this.subelementsWithoutParentElements = ConfigManager.languageConfig.get().getString("Commands.Who.SubElementWithoutParentElement");

        this.elementSpaces = "    ";

        //Air
        this.canFly = this.elementSpaces + Element.FLIGHT.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Air.CanFly");
        this.canUseSpiritualProjection = this.elementSpaces + Element.SPIRITUAL.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Air.CanUseSpiritualProjection");

        //Water
        this.canPlantbend = this.elementSpaces + Element.PLANT.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanPlantbend");
        this.canBloodbendAnytime = this.elementSpaces + Element.BLOOD.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanBloodbendAnytime");
        this.canBloodbend = this.elementSpaces + Element.BLOOD.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanBloodbend");
        this.canIcebend = this.elementSpaces + Element.ICE.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanIcebend");
        this.canHeal = this.elementSpaces + Element.HEALING.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanHeal");

        //Earth
        this.canMetalbend = this.elementSpaces + Element.METAL.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Earth.CanMetalbend");
        this.canLavabend = this.elementSpaces + Element.LAVA.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Earth.CanLavabend");
        this.canSandbend = this.elementSpaces + Element.SAND.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Earth.CanSandbend");

        //Fire
        this.canCombustionbend = this.elementSpaces + Element.COMBUSTION.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Fire.CanCombustionbend");
        this.canLightningbend = this.elementSpaces + Element.LIGHTNING.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Fire.CanLightningbend");
        this.canUseBlueFire = this.elementSpaces + Element.BLUE_FIRE.getIcon() + " " + ConfigManager.languageConfig.get().getString("Commands.Who.Fire.CanUseBlueFire");

	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		var liveBranch268 = BloodGate.WhoCommand_execute_branch1.observe(this.hasPermission(sender));
		if (liveBranch268.probe == 2) liveBranch268 = liveBranch268.observe(this.correctLength(sender, args.size(), 0, 1));
		if (liveBranch268.accept()) {
			return;
		} else if (args.size() == 1 && isName(sender, args.getFirst())) {
			String name = args.getFirst();
			this.getPlayer(name).whenComplete((player, failure) -> {
				if (!canReply(sender)) return;
				if (failure != null || player == null || player.getName() == null) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerUnknown.replace("{target}", name));
					return;
				}
				this.whoPlayer(sender, player);
			});
		} else if (args.size() == 0 || args.size() == 1) {
			int page = 1;
			if (args.size() == 1 && args.get(0).matches("[0-9]+")) {
                try { page = Integer.parseInt(args.get(0)); } catch (NumberFormatException badPage) { help(sender, false); return; }
			}
			final List<String> players = new ArrayList<String>();
			for (final Player player : visiblePlayers(sender)) {

				final String playerName = player.getName();
				String result = "";
				BendingPlayer bp = BendingPlayer.getBendingPlayer(player);
                if (bp == null) continue;

				for (final Element element : bp.getElements()) {
					if (result == "") {
						result = UiColors.LINK + playerName + UiColors.DIVIDER + " - " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getIcon());
					} else {
						result = result + UiColors.DIVIDER + " | " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getIcon());
					}
				}
				Set<Element> tempElements = new HashSet<>(bp.getTempElements().keySet());
				tempElements.removeIf(element -> !bp.hasTempElement(element));
				if (tempElements.contains(Element.AVATAR)) {
					tempElements.remove(Element.AVATAR);
					Arrays.stream(Element.getAllElements()).filter(Element::isAvatarElement).forEach(tempElements::add);
				}
				bp.getElements().forEach(tempElements::remove); //Remove elements that are already displayed

				for (Element element : tempElements) {
					if (result == "") {
						result = UiColors.LINK + playerName + UiColors.DIVIDER + " - " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getIcon() + UiColors.LINK + "*");
					} else {
						result = result + UiColors.DIVIDER + " | " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getIcon() + UiColors.LINK + "*");
					}
				}
				if (result == "") {
					result = UiColors.LINK + playerName;
				}
				players.add(result);
			}
			if (players.isEmpty()) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.noPlayersOnline);
			} else {
				MenuPage window = menuPage(players.size(), 8, page);
				int pages = window.pages();
                if (!window.valid()) {
                    sender.sendMessage(UiColors.WARNING + "Choose a page between 1 and " + pages + ".");
                    return;
                }
                var rows = this.getPage(players, UiColors.TITLE + "Benders online" + UiColors.DOT + UiColors.TEXT + players.size(), page, false);
                ChatUtil.sendBrandingMessage(sender, rows.getFirst());
                sender.sendMessage(rows.get(1));
                ChatUtil.sectionBreak(sender);
                for (String row : rows.subList(2, rows.size())) {
                    String target = ChatColor.stripColor(row).split(" ", 2)[0];
                    var components = new net.md_5.bungee.api.chat.ComponentBuilder().appendLegacy(row).create();
                    var click = new net.md_5.bungee.api.chat.ClickEvent(
                            net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/b who " + target);
                    for (var component : components) component.setClickEvent(click);
                    sender.spigot().sendMessage(components);
                }
			}
		}
	}

	private static boolean isName(CommandSender sender, String input) {
		if (!input.matches("[0-9]+")) return true;
		// Keep numeric player names clickable while allowing page numbers of any length.
		Player player = input.length() > 2 ? Bukkit.getPlayerExact(input) : null;
		return player != null && visible(sender, player);
	}

	private boolean canReply(CommandSender sender) {
		return instances.get("who") == this && (!(sender instanceof Player p) || p.isOnline())
				&& sender.hasPermission("bending.command.who");
	}

	private static boolean visible(CommandSender sender, Player online) {
		return online == null || !online.hasMetadata("NPC") && (!(sender instanceof Player viewer) || viewer.canSee(online));
	}

	private static List<Player> visiblePlayers(CommandSender sender) {
		return Bukkit.getOnlinePlayers().stream().filter(p -> visible(sender, p))
				.sorted(java.util.Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER))
				.collect(Collectors.toList());
	}

	/**
	 * Sends information on the given player to the CommandSender.
	 *
	 * @param sender The CommandSender to display the information to
	 * @param player The Player to look up
	 */
	private void whoPlayer(final CommandSender sender, OfflinePlayer player) {
		var liveBranch269 = BloodGate.WhoCommand_whoPlayer_branch1.observe(player.isOnline());
		if (liveBranch269.probe == 2) liveBranch269 = liveBranch269.observe(player.hasPlayedBefore());
		if (liveBranch269.accept()) {
			ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerUnknown.replace("{target}", player.getName()));
			return;
		}
        if (!visible(sender, player.getPlayer())) {
            ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerUnknown.replace("{target}", player.getName()));
            return;
        }
		BendingPlayer.getOrLoadOfflineAsync(player).whenComplete((bPlayer, error) -> {
			if (!canReply(sender)) return;
			if (error != null || bPlayer == null) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.databaseOverload);
				return;
			}
			Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
				var liveBranch270 = BloodGate.WhoCommand_whoPlayer_branch2.observe(canReply(sender));
				if (liveBranch270.probe == 2) liveBranch270 = liveBranch270.observe(currentProfile(sender, bPlayer));
				if (liveBranch270.accept()) return;
				Player online = Bukkit.getPlayer(player.getUniqueId());
				if (!visible(sender, online)) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerUnknown.replace("{target}", player.getName()));
					return;
				}
				boolean offline = online == null;
				if (offline) {
					ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playerOffline.replace("{target}", player.getName()));
				}
				if (!(bPlayer instanceof BendingPlayer)) { //Uncache after 30s
					bPlayer.uncacheAfter(30_000);
				}

				String heading = UiColors.TITLE + player.getName() + (offline ? UiColors.MUTED + " (Offline)" : UiColors.POSITIVE + " (Online)");
				Boolean enabled = bPlayer.getSavedBendingEnabled();
				if (enabled != null) {
					heading += UiColors.DOT + UiColors.state(enabled) + (enabled
							? ConfigManager.languageConfig.get().getString("Commands.Who.BendingOn", "Bending on")
							: ConfigManager.languageConfig.get().getString("Commands.Who.BendingOff", "Bending off"));
				}
				sender.sendMessage(heading);
				ChatUtil.sectionBreak(sender);
				if (bPlayer.hasElement(Element.AIR)) {
					sender.sendMessage(elementLine(Element.AIR, bPlayer));

					if (bPlayer.canUseFlight()) {
						sender.sendMessage(Element.FLIGHT.getColor() + this.canFly + this.getTime(Element.FLIGHT, bPlayer));
					}
					if (bPlayer.canUseSpiritualProjection()) {
						sender.sendMessage(Element.SPIRITUAL.getColor() + this.canUseSpiritualProjection + this.getTime(Element.SPIRITUAL, bPlayer));
					}
					if (bPlayer.hasElement(Element.SOUND)) {
						sender.sendMessage(elementSpaces + elementLine(Element.SOUND, bPlayer));
					}
					for (final SubElement se : Element.getAddonSubElements(Element.AIR)) {
						if (bPlayer.canUseSubElement(se)) {
							sender.sendMessage(se.getColor() + this.elementSpaces + se.getIcon() + " Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.WATER)) {
					sender.sendMessage(elementLine(Element.WATER, bPlayer));

					if (bPlayer.canPlantbend()) {
						sender.sendMessage(Element.PLANT.getColor() + this.canPlantbend + this.getTime(Element.PLANT, bPlayer));
					}
					if (bPlayer.canBloodbend()) {
						if (bPlayer.canBloodbendAtAnytime()) {
							sender.sendMessage(Element.BLOOD.getColor() + this.canBloodbendAnytime + this.getTime(Element.BLOOD, bPlayer));
						} else {
							sender.sendMessage(Element.BLOOD.getColor() + this.canBloodbend + this.getTime(Element.BLOOD, bPlayer));
						}
					}
					if (bPlayer.canIcebend()) {
						sender.sendMessage(Element.ICE.getColor() + this.canIcebend + this.getTime(Element.ICE, bPlayer));
					}
					if (bPlayer.canWaterHeal()) {
						sender.sendMessage(Element.HEALING.getColor() + this.canHeal + this.getTime(Element.HEALING, bPlayer));
					}
					for (final SubElement se : Element.getAddonSubElements(Element.WATER)) {
						if (bPlayer.canUseSubElement(se)) {
							sender.sendMessage(se.getColor() + this.elementSpaces + se.getIcon() + " Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.EARTH)) {
					sender.sendMessage(elementLine(Element.EARTH, bPlayer));

					if (bPlayer.canMetalbend()) {
						sender.sendMessage(Element.METAL.getColor() + this.canMetalbend + this.getTime(Element.METAL, bPlayer));
					}
					if (bPlayer.canLavabend()) {
						sender.sendMessage(Element.LAVA.getColor() + this.canLavabend + this.getTime(Element.LAVA, bPlayer));
					}
					if (bPlayer.canSandbend()) {
						sender.sendMessage(Element.SAND.getColor() +this.canSandbend + this.getTime(Element.SAND, bPlayer));
					}
					for (final SubElement se : Element.getAddonSubElements(Element.EARTH)) {
						if (bPlayer.canUseSubElement(se)) {
							sender.sendMessage(se.getColor() + this.elementSpaces + se.getIcon() + " Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.FIRE)) {
					sender.sendMessage(elementLine(Element.FIRE, bPlayer));

					if (bPlayer.canCombustionbend()) {
						sender.sendMessage(Element.COMBUSTION.getColor() + this.canCombustionbend + this.getTime(Element.COMBUSTION, bPlayer));
					}
					if (bPlayer.canLightningbend()) {
						sender.sendMessage(Element.LIGHTNING.getColor() + this.canLightningbend + this.getTime(Element.LIGHTNING, bPlayer));
					}
					if (bPlayer.hasSubElement(Element.BLUE_FIRE)) {
						sender.sendMessage(Element.BLUE_FIRE.getColor() + this.canUseBlueFire + this.getTime(Element.BLUE_FIRE, bPlayer));
					}
					for (final SubElement se : Element.getAddonSubElements(Element.FIRE)) {
						if (bPlayer.canUseSubElement(se)) {
							sender.sendMessage(se.getColor() + this.elementSpaces + se.getIcon() + " Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.CHI)) {
					sender.sendMessage(elementLine(Element.CHI, bPlayer));
					if (bPlayer.hasElement(Element.DAGGERS)) {
						sender.sendMessage(elementSpaces + elementLine(Element.DAGGERS, bPlayer));
					}

					for (final SubElement se : Element.getAddonSubElements(Element.CHI)) {
						if (bPlayer.canUseSubElement(se)) {
							sender.sendMessage(se.getColor() + this.elementSpaces + se.getIcon() + " Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				// Avatar is permission-based and absent from the stored elements list.
				if (bPlayer.hasElement(Element.ENERGY)) {
					sender.sendMessage(Element.AVATAR.getColor() + Element.AVATAR.getDisplayName());
					sender.sendMessage(elementSpaces + elementLine(Element.ENERGY, bPlayer));
				}

				for (final Element element : Element.getAddonElements()) {
					if (bPlayer.hasElement(element)) {
						sender.sendMessage(elementLine(element, bPlayer));

						for (final SubElement subelement : Element.getSubElements(element)) {
							if (bPlayer.canUseSubElement(subelement)) {
								sender.sendMessage(subelement.getColor() + this.elementSpaces + subelement.getIcon() + " Can " + (!subelement.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + subelement.getName() + subelement.getType().getBend() + this.getTime(subelement, bPlayer));
							}
						}
					}
				}

				Set<SubElement> blockedSubs = bPlayer.getTempSubElements().entrySet().stream()
						.filter(entry -> entry.getValue() > System.currentTimeMillis() || entry.getValue() == -1L)
						.map(Map.Entry::getKey)
						.filter(sub -> !bPlayer.hasElement(sub.getParentElement()))
						.collect(Collectors.toSet());

				if (!blockedSubs.isEmpty()) {
					sender.sendMessage(UiColors.WARNING + this.subelementsWithoutParentElements);
					for (SubElement sub : blockedSubs) {
						sender.sendMessage(sub.getColor() + " - " + sub.getDisplayName() + this.getTime(sub, bPlayer));
					}
				}

				var liveBranch271 = BloodGate.WhoCommand_whoPlayer_branch3.observe(bPlayer.getElements().isEmpty());
				if (liveBranch271.probe == 2) liveBranch271 = liveBranch271.observe(bPlayer.hasElement(Element.ENERGY));
				if (liveBranch271.probe == 3) liveBranch271 = liveBranch271.observe(blockedSubs.isEmpty());
				if (liveBranch271.accept()) ChatUtil.sectionBreak(sender);
				sender.sendMessage(UiColors.TITLE + "Abilities: ");
				var binds = bPlayer.savedBinds();
				for (int i = 1; i <= 9; i++) {
					final String ability = binds.get(i);
					final CoreAbility coreAbil = CoreAbility.getAbility(ability);
					if (coreAbil == null) continue;

					sender.sendMessage(UiColors.TITLE.toString() + i + UiColors.DIVIDER + " - " + coreAbil.getElement().getColor() + coreAbil.getElement().withIcon(ability));
				}

			}, 1L);
		});
	}

	private String elementLine(Element element, OfflineBendingPlayer profile) {
		String style = profile.isElementToggled(element) ? "" : ChatColor.STRIKETHROUGH.toString();
		return element.getColor() + style + element.getDisplayName() + element.getType().getBender() + getTime(element, profile);
	}

	/**
	 * Get a string for when this element expires.
	 * @param element The element
	 * @param bPlayer The bending player
	 * @return The string.
	 */
	private String getTime(Element element, OfflineBendingPlayer bPlayer) {
		boolean hasBase = element instanceof SubElement ? bPlayer.getSubElements().contains((SubElement) element) : bPlayer.getElements().contains(element);

		boolean timed = !hasBase && bPlayer.hasTempElement(element);
		boolean avatar = timed && element.isAvatarElement() && bPlayer.hasTempElement(Element.AVATAR);
		boolean child = element instanceof SubElement;
		// An inherited Avatar grant can lapse between the two probes and has no member entry.
		long ownEnd = !timed || avatar ? 0L : bPlayer.getTempElementTime(element);
		long avatarEnd = avatar ? bPlayer.getTempElementTime(Element.AVATAR) : 0L;
		long[] clock = new long[1];
		if (!BloodRules.chat_expiry(hasBase, timed, avatar, child, ownEnd, avatarEnd, System.currentTimeMillis(), clock)) return "";
		return " " + UiColors.WARNING + "(" + TimeUtil.formatTime(clock[0]) + ")";
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		var liveBranch272 = BloodGate.WhoCommand_getTabCompletion_branch1.observe(args.size() >= 1);
		if (liveBranch272.probe == 2) liveBranch272 = liveBranch272.observe(sender.hasPermission("bending.command.who"));
		if (liveBranch272.accept()) {
			return new ArrayList<String>();
		}

		return visiblePlayers(sender).stream().map(Player::getName).toList();
	}
}
