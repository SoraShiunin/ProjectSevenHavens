package com.projectsevenhavens.command;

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
        this.canFly = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Air.CanFly");
        this.canUseSpiritualProjection = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Air.CanUseSpiritualProjection");

        //Water
        this.canPlantbend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanPlantbend");
        this.canBloodbendAnytime = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanBloodbendAnytime");
        this.canBloodbend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanBloodbend");
        this.canIcebend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanIcebend");
        this.canHeal = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Water.CanHeal");

        //Earth
        this.canMetalbend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Earth.CanMetalbend");
        this.canLavabend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Earth.CanLavabend");
        this.canSandbend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Earth.CanSandbend");

        //Fire
        this.canCombustionbend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Fire.CanCombustionbend");
        this.canLightningbend = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Fire.CanLightningbend");
        this.canUseBlueFire = this.elementSpaces + ConfigManager.languageConfig.get().getString("Commands.Who.Fire.CanUseBlueFire");

	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 0, 1)) {
			return;
		} else if (args.size() == 1 && isName(sender, args.getFirst())) {
			String name = args.getFirst();
			this.getPlayer(name).whenComplete((player, failure) -> {
				if (!canReply(sender)) return;
				if (failure != null || player == null || player.getName() == null) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerUnknown.replace("{target}", name));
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
						result = ChatColor.WHITE + playerName + " - " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getName().substring(0, 1));
					} else {
						result = result + ChatColor.WHITE + " | " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getName().substring(0, 1));
					}
				}
				Set<Element> tempElements = new HashSet<>(bp.getTempElements().keySet());
				if (tempElements.contains(Element.AVATAR)) {
					tempElements.remove(Element.AVATAR);
					Arrays.stream(Element.getAllElements()).filter(Element::isAvatarElement).forEach(tempElements::add);
				}
				bp.getElements().forEach(tempElements::remove); //Remove elements that are already displayed

				for (Element element : tempElements) {
					if (result == "") {
						result = ChatColor.WHITE + playerName + " - " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getName().substring(0, 1) + ChatColor.WHITE + "*");
					} else {
						result = result + ChatColor.WHITE + " | " + (((!bp.isElementToggled(element) || !bp.isToggled()) ? element.getColor() + "" + ChatColor.STRIKETHROUGH : element.getColor()) + element.getName().substring(0, 1) + ChatColor.WHITE + "*");
					}
				}
				if (result == "") {
					result = ChatColor.WHITE + playerName;
				}
				players.add(result);
			}
			if (players.isEmpty()) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.noPlayersOnline);
			} else {
				int pages = (players.size() + 7) / 8;
                if (page < 1 || page > pages) {
                    sender.sendMessage("Choose a page between 1 and " + pages + ".");
                    return;
                }
                var rows = this.getPage(players, ChatColor.GOLD + "Benders online · " + players.size(), page, false);
                ChatUtil.sendBrandingMessage(sender, rows.getFirst());
                sender.sendMessage(rows.get(1));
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
		if (!player.isOnline() && !player.hasPlayedBefore()) {
			ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerUnknown.replace("{target}", player.getName()));
			return;
		}
        if (!visible(sender, player.getPlayer())) {
            ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerUnknown.replace("{target}", player.getName()));
            return;
        }
		BendingPlayer.getOrLoadOfflineAsync(player).whenComplete((bPlayer, error) -> {
			if (!canReply(sender)) return;
			if (error != null || bPlayer == null) {
				ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.databaseOverload);
				return;
			}
			Bukkit.getScheduler().runTaskLater(ProjectSevenHavens.plugin, () -> {
				if (!canReply(sender) || !currentProfile(sender, bPlayer)) return;
				Player online = Bukkit.getPlayer(player.getUniqueId());
				if (!visible(sender, online)) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerUnknown.replace("{target}", player.getName()));
					return;
				}
				boolean offline = online == null;
				if (offline) {
					ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.playerOffline.replace("{target}", player.getName()));
				}
				if (!(bPlayer instanceof BendingPlayer)) { //Uncache after 30s
					bPlayer.uncacheAfter(30_000);
				}

				String heading = player.getName() + (offline ? ChatColor.RESET + " (Offline)" : " (Online)");
				Boolean enabled = bPlayer.getSavedBendingEnabled();
				if (enabled != null) {
					heading += " · " + (enabled
							? ConfigManager.languageConfig.get().getString("Commands.Who.BendingOn", "Bending on")
							: ConfigManager.languageConfig.get().getString("Commands.Who.BendingOff", "Bending off"));
				}
				sender.sendMessage(heading);
				if (bPlayer.hasElement(Element.AIR)) {
					if (bPlayer.isElementToggled(Element.AIR)) {
						sender.sendMessage(Element.AIR.getColor() + "- Airbender" + this.getTime(Element.AIR, bPlayer));
					} else {
						sender.sendMessage(Element.AIR.getColor() + "" + ChatColor.STRIKETHROUGH + "- Airbender" + this.getTime(Element.AIR, bPlayer));
					}

					if (bPlayer.canUseFlight()) {
						sender.sendMessage(Element.FLIGHT.getColor() + this.canFly + this.getTime(Element.FLIGHT, bPlayer));
					}
					if (bPlayer.canUseSpiritualProjection()) {
						sender.sendMessage(Element.SPIRITUAL.getColor() + this.canUseSpiritualProjection + this.getTime(Element.SPIRITUAL, bPlayer));
					}
					for (final SubElement se : Element.getAddonSubElements(Element.AIR)) {
						if (bPlayer.canUseSubElement(se)) {
							sender.sendMessage(se.getColor() + "    Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.WATER)) {
					if (bPlayer.isElementToggled(Element.WATER)) {
						sender.sendMessage(Element.WATER.getColor() + "- Waterbender" + this.getTime(Element.WATER, bPlayer));
					} else {
						sender.sendMessage(Element.WATER.getColor() + "" + ChatColor.STRIKETHROUGH + "- Waterbender" + this.getTime(Element.WATER, bPlayer));
					}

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
							sender.sendMessage(se.getColor() + "    Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.EARTH)) {
					if (bPlayer.isElementToggled(Element.EARTH)) {
						sender.sendMessage(Element.EARTH.getColor() + "- Earthbender" + this.getTime(Element.EARTH, bPlayer));
					} else {
						sender.sendMessage(Element.EARTH.getColor() + "" + ChatColor.STRIKETHROUGH + "- Earthbender" + this.getTime(Element.EARTH, bPlayer));
					}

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
							sender.sendMessage(se.getColor() + "    Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.FIRE)) {
					if (bPlayer.isElementToggled(Element.FIRE)) {
						sender.sendMessage(Element.FIRE.getColor() + "- Firebender" + this.getTime(Element.FIRE, bPlayer));
					} else {
						sender.sendMessage(Element.FIRE.getColor() + "" + ChatColor.STRIKETHROUGH + "- Firebender" + this.getTime(Element.FIRE, bPlayer));
					}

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
							sender.sendMessage(se.getColor() + "    Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				if (bPlayer.hasElement(Element.CHI)) {
					if (bPlayer.isElementToggled(Element.CHI)) {
						sender.sendMessage(Element.CHI.getColor() + "- Chiblocker" + this.getTime(Element.CHI, bPlayer));
					} else {
						sender.sendMessage(Element.CHI.getColor() + "" + ChatColor.STRIKETHROUGH + "- Chiblocker" + this.getTime(Element.CHI, bPlayer));
					}

					for (final SubElement se : Element.getAddonSubElements(Element.CHI)) {
						if (bPlayer.canUseSubElement(se)) {
							sender.sendMessage(se.getColor() + "    Can " + (!se.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + se.getName() + se.getType().getBend() + this.getTime(se, bPlayer));
						}
					}
				}

				for (final Element element : Element.getAddonElements()) {
					if (bPlayer.hasElement(element)) {
						sender.sendMessage(element.getColor() + "" + (bPlayer.isElementToggled(element) ? "" : ChatColor.STRIKETHROUGH) + "- " + element.getName() + (element.getType() != null ? element.getType().getBender() : "") + this.getTime(element, bPlayer));

						for (final SubElement subelement : Element.getSubElements(element)) {
							if (bPlayer.canUseSubElement(subelement)) {
								sender.sendMessage(subelement.getColor() + "    Can " + (!subelement.getType().equals(ElementType.NO_SUFFIX) ? "" : "use ") + subelement.getName() + subelement.getType().getBend() + this.getTime(subelement, bPlayer));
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
					sender.sendMessage(ChatColor.DARK_GRAY + this.subelementsWithoutParentElements);
					for (SubElement sub : blockedSubs) {
						sender.sendMessage(sub.getColor() + " - " + sub.getName() + this.getTime(sub, bPlayer));
					}
				}

				sender.sendMessage("Abilities: ");
				var binds = bPlayer.savedBinds();
				for (int i = 1; i <= 9; i++) {
					final String ability = binds.get(i);
					final CoreAbility coreAbil = CoreAbility.getAbility(ability);
					if (coreAbil == null) continue;

					sender.sendMessage(i + " - " + coreAbil.getElement().getColor() + ability);
				}

			}, 1L);
		});
	}

	/**
	 * Get a string for when this element expires.
	 * @param element The element
	 * @param bPlayer The bending player
	 * @return The string.
	 */
	private String getTime(Element element, OfflineBendingPlayer bPlayer) {
		boolean hasBase = element instanceof SubElement ? bPlayer.getSubElements().contains((SubElement) element) : bPlayer.getElements().contains(element);

		if (hasBase || !bPlayer.hasTempElement(element)) return "";

		if (element.isAvatarElement() && bPlayer.hasTempElement(Element.AVATAR)) {
			long time = bPlayer.getTempElements().get(Element.AVATAR) - System.currentTimeMillis();
			String timeString = TimeUtil.formatTime(time);
			return " " + ChatColor.DARK_GRAY + "(" + timeString + ")";
		}

		if (element instanceof SubElement) {
			long time = bPlayer.getTempSubElements().get(element);
			if (time == -1L) return ""; //The subelement is linked to the parent element, so don't bother adding a time

			String timeString = TimeUtil.formatTime(time - System.currentTimeMillis());
			return " " + ChatColor.DARK_GRAY + "(" + timeString + ")";
		}

		long time = bPlayer.getTempElements().get(element) - System.currentTimeMillis();
		String timeString = TimeUtil.formatTime(time);

		return " " + ChatColor.DARK_GRAY + "(" + timeString + ")";
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (args.size() >= 1 || !sender.hasPermission("bending.command.who")) {
			return new ArrayList<String>();
		}

		return visiblePlayers(sender).stream().map(Player::getName).toList();
	}
}
