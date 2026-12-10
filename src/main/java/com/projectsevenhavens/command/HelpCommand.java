package com.projectsevenhavens.command;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.AddonAbility;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Executor for /b help. Extends {@link BendingCommand}.
 */
public class HelpCommand extends BendingCommand {
	private final String properUsage;
	private final Map<Element, String> elementHelp = new HashMap<>();
	private final String invalidTopic;
	private final String usage;
	private final String slotFormat;
	private final String bindStart;
	private final String bindSeperator;
	private final String bindEnd;
	private final String hoverBind;
	private final boolean enableQuickBind;

	public HelpCommand() {
		super("help", "/b help <Page/Topic>", ConfigManager.languageConfig.get().getString("Commands.Help.Description"), new String[] { "help", "h" });
		this.properUsage = ConfigManager.languageConfig.get().getString("Commands.Help.ProperUsage");
		this.invalidTopic = ConfigManager.languageConfig.get().getString("Commands.Help.InvalidTopic");
		this.usage = ConfigManager.languageConfig.get().getString("Commands.Help.Usage");
		this.slotFormat = ConfigManager.languageConfig.get().getString("Commands.Help.SlotFormat");
		this.bindStart = ConfigManager.languageConfig.get().getString("Commands.Help.BindStart");
		this.bindSeperator = ConfigManager.languageConfig.get().getString("Commands.Help.BindSeparator");
		this.bindEnd = ConfigManager.languageConfig.get().getString("Commands.Help.BindEnd");
		this.hoverBind = ConfigManager.languageConfig.get().getString("Commands.Help.HoverBind");
		this.enableQuickBind = ConfigManager.languageConfig.get().getBoolean("Commands.Help.EnableQuickBind");

		elementHelp.clear();

		for (Element e : Element.getAllElements()) {
			if (ConfigManager.languageConfig.get().contains("Commands.Help.Elements." + e.getName())) {
				elementHelp.put(e, ChatUtil.multiline(ChatUtil.color(ConfigManager.languageConfig.get().getString("Commands.Help.Elements." + e.getName()))));
			}
		}
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
        if (!this.hasPermission(sender) || !this.correctLength(sender, args.size(), 0, 1)) return;
        if (args.isEmpty()) {
            showCommands(sender, 1);
            return;
        }

        final String arg = args.getFirst().toLowerCase(java.util.Locale.ROOT);
        if (arg.matches("[0-9]+")) {
            try { showCommands(sender, Integer.parseInt(arg)); }
            catch (NumberFormatException badPage) { help(sender, false); }
		} else if (instances.keySet().contains(arg)) {// bending help command.
			if (sender.hasPermission("bending.command." + arg)) instances.get(arg).help(sender, true);
            else ChatUtil.sendBrandingMessage(sender, ChatColor.RED + this.noPermissionMessage);
		} else if (Arrays.asList(Commands.comboaliases).contains(arg)) { // bending help elementcombo.
			sender.sendMessage(ChatColor.GOLD + this.properUsage.replace("{command1}", ChatColor.RED + "/b display " + arg + ChatColor.GOLD).replace("{command2}", ChatColor.RED + "/b help <Combo Name>" + ChatColor.GOLD));
		} else if (Arrays.asList(Commands.passivealiases).contains(arg)) { // bending help elementpassive.
			sender.sendMessage(ChatColor.GOLD + this.properUsage.replace("{command1}", ChatColor.RED + "/b display " + arg + ChatColor.GOLD).replace("{command2}", ChatColor.RED + "/b help <Passive Name>" + ChatColor.RED));
		} else if (CoreAbility.getAbility(arg) != null && !(CoreAbility.getAbility(arg) instanceof ComboAbility) && CoreAbility.getAbility(arg).isEnabled() && !CoreAbility.getAbility(arg).isHiddenAbility() || CoreAbility.getAbility(arg) instanceof PassiveAbility) { // bending help ability.
			final CoreAbility ability = CoreAbility.getAbility(arg);
			final ChatColor color = ability.getElement().getColor();
			final boolean isAddonAbility = ability instanceof AddonAbility;
			final boolean isPassiveAbility = ability instanceof PassiveAbility;
			
			
			sender.sendMessage(color + (ChatColor.BOLD + ability.getName()) + ChatColor.WHITE + (isAddonAbility ? (isPassiveAbility ? " (Addon Passive)" : " (Addon)") : (isPassiveAbility ? " (Passive)" : "")));
			sender.sendMessage(color + ability.getDescription());
			
			if (!ability.getInstructions().isEmpty()) {
				sender.sendMessage(ChatColor.WHITE + this.usage + ability.getInstructions());
			}
			
			if (!isPassiveAbility && sender instanceof Player player && this.enableQuickBind
                    && player.hasPermission("bending.command.bind") && BendingPlayer.getBendingPlayer(player) != null
                    && BendingPlayer.getBendingPlayer(player).canBind(ability)) {
                var selected = new net.md_5.bungee.api.chat.TextComponent("Bind to your selected slot");
                selected.setColor(color);
                selected.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b bind " + ability.getName()));
                sender.spigot().sendMessage(selected);
				final ComponentBuilder bindShortcut = new ComponentBuilder();
				bindShortcut.appendLegacy(ChatUtil.color(this.bindStart));
				bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);

				for (int i = 1; i <= 9; i++) {
					if (i > 1) {
						bindShortcut.appendLegacy(ChatUtil.color(this.bindSeperator));
						bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);
					}
					
					bindShortcut.appendLegacy(ChatUtil.color(this.slotFormat.replace("{slot}", String.valueOf(i)).replace("{element_color}", color.toString())));
					bindShortcut.event(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(new ComponentBuilder().appendLegacy( ChatColor.WHITE + this.hoverBind.replace("{ability}", color + ability.getName() + ChatColor.WHITE).replace("{slot}", color + String.valueOf(i) + ChatColor.WHITE)).create())));
					bindShortcut.event(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b bind " + ability.getName() + " " + i));
					bindShortcut.append("", ComponentBuilder.FormatRetention.NONE);
				}

				bindShortcut.appendLegacy(ChatUtil.color(this.bindEnd));
				sender.spigot().sendMessage(bindShortcut.create());
			}
			
			if (isAddonAbility) {
				final AddonAbility addonAbility = (AddonAbility) ability;
				sender.sendMessage(color + "- Version: " + ChatColor.WHITE + addonAbility.getVersion());
			}
		} else if (Arrays.asList(Commands.airaliases).contains(arg)) {
			sender.sendMessage(Element.AIR.getColor() + this.elementHelp.get(Element.AIR).replaceAll("(?i)/b display air", Element.AIR.getSubColor() + "/b display air" + Element.AIR.getColor()));
		} else if (Arrays.asList(Commands.wateraliases).contains(arg)) {
			sender.sendMessage(Element.WATER.getColor() + this.elementHelp.get(Element.WATER).replaceAll("(?i)/b display water", Element.WATER.getSubColor() + "/b display water" + Element.WATER.getColor()));
		} else if (Arrays.asList(Commands.earthaliases).contains(arg)) {
			sender.sendMessage(Element.EARTH.getColor() + this.elementHelp.get(Element.EARTH).replaceAll("(?i)/b display earth", Element.EARTH.getSubColor() + "/b display earth" + Element.EARTH.getColor()));
		} else if (Arrays.asList(Commands.firealiases).contains(arg)) {
			sender.sendMessage(Element.FIRE.getColor() + this.elementHelp.get(Element.FIRE).replaceAll("(?i)/b display fire", Element.FIRE.getSubColor() + "/b display fire" + Element.FIRE.getColor()));
		} else if (Arrays.asList(Commands.chialiases).contains(arg)) {
			sender.sendMessage(Element.CHI.getColor() + this.elementHelp.get(Element.CHI).replaceAll("(?i)/b display chi", Element.CHI.getSubColor() + "/b display chi" + Element.CHI.getColor()));
		} else if (Arrays.asList(Commands.avataraliases).contains(arg)) {
			sender.sendMessage(Element.AVATAR.getColor() + this.elementHelp.get(Element.AVATAR).replaceAll("(?i)/b display avatar", Element.AVATAR.getSubColor() + "/b display avatar" + Element.AVATAR.getColor()));
		} else if (Element.getElement(arg) != null && elementHelp.containsKey(Element.getElement(arg))) {
			Element element = Element.getElement(arg);
			sender.sendMessage(element.getColor() + this.elementHelp.get(element).replaceAll("(?i)/b display " + element.getName().toLowerCase(), element.getSubColor() + "/b display " + element.getName().toLowerCase() + element.getColor()));
		} else {
			// combos - handled differently because they're stored in CamelCase in ComboManager.
			for (final String combo : ComboManager.getDescriptions().keySet()) {
				if (combo.equalsIgnoreCase(arg)) {
					final CoreAbility ability = CoreAbility.getAbility(combo);
					if (ability == null) continue;
                    final ChatColor color = ability.getElement().getColor();

					if (ability instanceof AddonAbility) {
						sender.sendMessage(color + (ChatColor.BOLD + ability.getName()) + ChatColor.WHITE + " (Addon Combo)");
						sender.sendMessage(color + ability.getDescription());

						if (!ability.getInstructions().isEmpty()) {
							sender.sendMessage(ChatColor.WHITE + this.usage + ability.getInstructions());
						}

						final AddonAbility abil = (AddonAbility) CoreAbility.getAbility(arg);
						sender.sendMessage(color + "- Version: " + ChatColor.WHITE + abil.getVersion());
					} else {
						sender.sendMessage(color + (ChatColor.BOLD + ability.getName()) + ChatColor.WHITE + " (Combo)");
                        String description = ComboManager.getDescriptions().get(combo);
                        if (description != null && !description.isBlank()) sender.sendMessage(color + description);
                        String instructions = ComboManager.getInstructions().get(combo);
                        if (instructions != null && !instructions.isBlank()) sender.sendMessage(ChatColor.WHITE + this.usage + instructions);
					}

                    sendRegisteredRecipe(sender, combo);
                    return;
				}
			}

			sender.sendMessage(ChatColor.RED + this.invalidTopic);
		}
	}


    private void sendRegisteredRecipe(CommandSender sender, String combo) {
        var config = ConfigManager.languageConfig.get();
        var recipe = ComboManager.getComboAbilities().get(combo);
        if (recipe == null) return;
        sendRecipe(sender, config.getString("Commands.Help.Recipe", "Recipe: "), recipe.getAbilities());
        if (!recipeText(recipe.getAbilities()).equals(recipeText(recipe.getAlternateAbilities()))) {
            sendRecipe(sender, config.getString("Commands.Help.AlternateRecipe", "Alternate recipe: "), recipe.getAlternateAbilities());
        }
        if (combo.equalsIgnoreCase("EarthDome")) {
            var projected = ComboManager.getComboAbilities().get("EarthDomeOthers");
            if (projected != null) {
                sendRecipe(sender, config.getString("Commands.Help.ProjectedRecipe", "Projected recipe: "), projected.getAbilities());
                if (!recipeText(projected.getAbilities()).equals(recipeText(projected.getAlternateAbilities()))) {
                    sendRecipe(sender, config.getString("Commands.Help.AlternateRecipe", "Alternate recipe: "), projected.getAlternateAbilities());
                }
            }
        }
    }

    private static void sendRecipe(CommandSender sender, String prefix, List<ComboManager.AbilityInformation> steps) {
        if (steps.isEmpty()) return;
        sender.sendMessage(ChatColor.WHITE + prefix + recipeText(steps));
    }

    private static String recipeText(List<ComboManager.AbilityInformation> steps) {
        return steps.stream().map(step -> step.getAbilityName() + " (" + switch (step.getClickType()) {
            case SHIFT_DOWN -> "press sneak";
            case SHIFT_UP -> "release sneak";
            case LEFT_CLICK -> "left-click";
            case LEFT_CLICK_ENTITY -> "hit an entity";
            case RIGHT_CLICK -> "right-click";
            case RIGHT_CLICK_BLOCK -> "right-click a block";
            case RIGHT_CLICK_ENTITY -> "right-click an entity";
            case OFFHAND_TRIGGER -> "swap hands";
            case CUSTOM -> "custom input";
        } + ")").collect(java.util.stream.Collectors.joining(" > "));
    }

	private void showCommands(CommandSender sender, int page) {
        var visible = instances.values().stream()
                .filter(command -> sender.hasPermission("bending.command." + command.getName()))
                .sorted(java.util.Comparator.comparing(BendingCommand::getName)).toList();
        int pages = Math.max(1, (visible.size() + 7) / 8);
        if (page < 1 || page > pages) {
            sender.sendMessage("Choose a page between 1 and " + pages + ".");
            return;
        }
        ChatUtil.sendBrandingMessage(sender, ChatColor.GOLD + "Bending commands · " + page + "/" + pages);
        for (BendingCommand command : visible.subList((page - 1) * 8, Math.min(page * 8, visible.size()))) {
            var row = new net.md_5.bungee.api.chat.TextComponent(command.getProperUse());
            row.setColor(ChatColor.YELLOW);
            row.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + command.getName()));
            sender.spigot().sendMessage(row);
        }
        if (page > 1 || page < pages) {
            var navigation = new net.md_5.bungee.api.chat.TextComponent();
            if (page > 1) navigation.addExtra(pageLink("‹ Previous", page - 1));
            if (page < pages) navigation.addExtra(pageLink("  Next ›", page + 1));
            sender.spigot().sendMessage(navigation);
        }
    }

    private static net.md_5.bungee.api.chat.TextComponent pageLink(String label, int page) {
        var link = new net.md_5.bungee.api.chat.TextComponent(label);
        link.setColor(ChatColor.AQUA);
        link.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + page));
        return link;
    }

    @Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
		if (!args.isEmpty() || !sender.hasPermission("bending.command.help")) {
			return new ArrayList<>();
		}

		final List<String> list = new ArrayList<>();
		for (final Element e : Element.getAllElements()) {
			list.add(e.getName());
		}

		final List<String> abils = new ArrayList<>();
		for (final CoreAbility coreAbil : CoreAbility.getAbilities()) {
			if (!(sender instanceof Player) && (!coreAbil.isHiddenAbility()) && coreAbil.isEnabled() && !abils.contains(coreAbil.getName())) {
				abils.add(coreAbil.getName());
			} else if (sender instanceof Player) {
				if ((!coreAbil.isHiddenAbility()) && coreAbil.isEnabled() && !abils.contains(coreAbil.getName())) {
					abils.add(coreAbil.getName());
				}
			}
		}

		Collections.sort(abils);
		list.addAll(abils);
		return list;
	}
}
