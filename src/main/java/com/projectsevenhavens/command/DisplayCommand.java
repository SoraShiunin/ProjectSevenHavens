package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.TeamComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.util.ChatUtil;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Executor for /b display. Extends {@link BendingCommand}.
 */
public class DisplayCommand extends BendingCommand {

	private static final Map<String, String> abbreviations = new HashMap<>();
	private final String noCombosAvailable;
	private final String noPassivesAvailable;
	private final String noAbilitiesAvailable;
	private final String noCombosAccess;
	private final String noPassivesAccess;
	private final String noAbilitiesAccess;
	private final String invalidArgument;
	private final String playersOnly;
	private final String noBinds;
	private final String format;
	private final String separator;
	private final String hoverType;
	private final String hoverAbility;
	private final String subHeader;
	private final String comboPassiveHeader;

	public DisplayCommand() {
		super("display", "/b display binds or /b display [element] [tab] [page] [catalog|learned]", ConfigManager.languageConfig.get().getString("Commands.Display.Description"), new String[] { "display", "dis", "d" });

		this.noCombosAvailable = ConfigManager.languageConfig.get().getString("Commands.Display.NoCombosAvailable");
		this.noPassivesAvailable = ConfigManager.languageConfig.get().getString("Commands.Display.NoPassivesAvailable");
		this.noAbilitiesAvailable = ConfigManager.languageConfig.get().getString("Commands.Display.NoAbilitiesAvailable");
		this.noCombosAccess = ConfigManager.languageConfig.get().getString("Commands.Display.NoCombosAccess");
		this.noPassivesAccess = ConfigManager.languageConfig.get().getString("Commands.Display.NoPassivesAccess");
		this.noAbilitiesAccess = ConfigManager.languageConfig.get().getString("Commands.Display.NoAbilitiesAccess");
		this.invalidArgument = ConfigManager.languageConfig.get().getString("Commands.Display.InvalidArgument");
		this.playersOnly = ConfigManager.languageConfig.get().getString("Commands.Display.PlayersOnly");
		this.noBinds = ConfigManager.languageConfig.get().getString("Commands.Display.NoBinds");
		this.format = ConfigManager.languageConfig.get().getString("Commands.Display.Format");
		this.separator = ConfigManager.languageConfig.get().getString("Commands.Display.Separator").replaceAll("\\\\n", "\n");
		this.hoverType = ConfigManager.languageConfig.get().getString("Commands.Display.HoverType");
		this.hoverAbility = ConfigManager.languageConfig.get().getString("Commands.Display.HoverAbility");
		this.subHeader = ConfigManager.languageConfig.get().getString("Commands.Display.SubHeader").replaceAll("\\\\n", "\n");
		this.comboPassiveHeader = ConfigManager.languageConfig.get().getString("Commands.Display.ComboPassiveHeader").replaceAll("\\\\n", "\n");
		this.fillAbbreviations();
	}

	@Override
	public void execute(final CommandSender sender, final List<String> args) {
		if (!this.hasPermission(sender)) return;
        var liveBranch174 = BloodGate.DisplayCommand_execute_branch1.observe(sender instanceof Player);
        if (liveBranch174.probe == 2) liveBranch174 = liveBranch174.observe(args.size() == 1);
        if (liveBranch174.probe == 3) liveBranch174 = liveBranch174.observe(args.getFirst().equalsIgnoreCase("binds"));
        if (liveBranch174.accept()) {
            displayBinds(sender);
            return;
        }
        if (sender instanceof Player && sender.hasPermission("bending.command.list")
                && instances.get("list") instanceof ListCommand catalog && ListCommand.accepts(args)) {
            catalog.execute(sender, args);
            return;
        }
        if (!this.correctLength(sender, args.size(), 0, 1)) {
			return;
		}

		// bending display [Element].
		if (args.size() == 1) {
			String elementName = args.get(0).toLowerCase(java.util.Locale.ROOT).replace("bending", "");
			elementName = abbreviations.getOrDefault(elementName, elementName);
			
			final Element element = Element.fromString(elementName.replace("combos", "").replace("combo", "").replace("passives", "").replace("passive", ""));
			final ChatColor color = element == null ? null : element.getColor();
			// Combos.
			if (elementName.contains("combo")) {
				if (element == null) {
					final List<String> allCombos = new ArrayList<>();
					final List<String> allPermittedCombos = new ArrayList<>();
					for (final Element e : Element.getAllElements()) {
						final List<String> combos = this.getCombos(e);
						final List<String> permittedCombos = this.filterAbilities(sender, combos);
						allPermittedCombos.addAll(permittedCombos);
						allCombos.addAll(combos);
					}
					
					if (allPermittedCombos.isEmpty()) {
						ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + (allCombos.isEmpty() ? this.noCombosAvailable : this.noCombosAccess).replace("{element}", ""));
						return;
					}
					
					sender.sendMessage(UiColors.TITLE.toString() + ChatColor.BOLD + "Combos");
					ChatUtil.sectionBreak(sender);
					this.iterateAbilities(sender, allPermittedCombos);
					return;
				}
				
				final List<String> allCombos = this.getCombos(element);
				final List<String> combos = this.filterAbilities(sender, allCombos);
				
				if (combos.isEmpty()) {
					ChatUtil.sendBrandingMessage(sender, color + (allCombos.isEmpty() ? this.noCombosAvailable : this.noCombosAccess).replace("{element}", element.getDisplayName()));
					return;
				}
				
				sender.sendMessage(element.getColor() + (ChatColor.BOLD + element.getDisplayName()) + element.getType().getBending() +  " Combos");
				ChatUtil.sectionBreak(sender);
				this.iterateAbilities(sender, combos);
				return;
				// Passives.
			} else if (elementName.contains("passive")) {
				if (element == null) {
					final List<String> allPassives = new ArrayList<>();
					final List<String> allPermittedPassives = new ArrayList<>();
					for (final Element e : Element.getAllElements()) {
						final Set<String> passives = PassiveManager.getPassivesForElement(e);
						final List<String> permittedPassives = this.filterAbilities(sender, passives);
						allPermittedPassives.addAll(permittedPassives);
						allPassives.addAll(passives);
					}
					
					if (allPermittedPassives.isEmpty()) {
						ChatUtil.sendBrandingMessage(sender, UiColors.WARNING + (allPassives.isEmpty() ? this.noPassivesAvailable : this.noPassivesAccess).replace("{element}", ""));
						return;
					}
					
					sender.sendMessage(UiColors.TITLE.toString() + ChatColor.BOLD + "Passives");
					ChatUtil.sectionBreak(sender);
					this.iterateAbilities(sender, allPermittedPassives);
					return;
				}
				
				final Set<String> allPassives = PassiveManager.getPassivesForElement(element);
				final List<String> passives = this.filterAbilities(sender, allPassives);

				if (passives.isEmpty()) {
					ChatUtil.sendBrandingMessage(sender, color + (allPassives.isEmpty() ? this.noPassivesAvailable : this.noPassivesAccess).replace("{element}", element.getDisplayName()));
					return;
				}

				sender.sendMessage(element.getColor() + (ChatColor.BOLD + element.getDisplayName()) + element.getType().getBending() + " Passives");
				ChatUtil.sectionBreak(sender);
				this.iterateAbilities(sender, passives);
				return;
			} else if (element != null) {
				this.displayElement(sender, element);
			} else {
				final ComponentBuilder elements = new ComponentBuilder().appendLegacy(UiColors.NEGATIVE + this.invalidArgument).append("\nElements: ").color(UiColors.TITLE);
				
				for (final Element e : Element.getAllElements()) {
					var liveBranch175 = BloodGate.DisplayCommand_execute_branch2.observe(e instanceof SubElement);
					if (liveBranch175.probe == 2) liveBranch175 = liveBranch175.observe(sender instanceof Player);
					if (liveBranch175.probe == 3) liveBranch175 = liveBranch175.observe(sender.hasPermission("bending." + e.getName()));
					if (liveBranch175.accept()) {
						continue;
					}
					
					if (elements.getParts().size() > 2) {
						elements.append(" | ").color(UiColors.DIVIDER);
					}
					
					elements.appendLegacy(e.getDisplayName()).color(e.getColor());
					elements.event(this.hoverEvent(e.getColor() + this.hoverType.replace("{type}", e.getDisplayName())));
					elements.event(this.clickEvent("/b display " + e.getName()));
				}
				
				final ComponentBuilder subelements = new ComponentBuilder().append("SubElements: ").color(UiColors.TITLE);
				for (final SubElement e : Element.getAllSubElements()) {
					var liveBranch176 = BloodGate.DisplayCommand_execute_branch3.observe(sender instanceof Player);
					if (liveBranch176.probe == 2) liveBranch176 = liveBranch176.observe(BendingPlayer.hasSubElementPermission(sender, e.getParentElement(), e));
					if (liveBranch176.accept()) {
						continue;
					}
					
					if (subelements.getParts().size() > 1) {
						subelements.append(" | ").color(UiColors.DIVIDER);
					}
					
					subelements.append(e.getDisplayName()).color(e.getColor());
					subelements.event(this.hoverEvent(e.getColor() + this.hoverType.replace("{type}", e.getDisplayName())));
					subelements.event(this.clickEvent("/b display " + e.getName()));
				}
				
				sender.spigot().sendMessage(elements.create());
				sender.spigot().sendMessage(subelements.create());
			}
		}
		
		if (args.isEmpty()) {
			// Bending Display.
			if (!(sender instanceof Player)) {
				ChatUtil.sendBrandingMessage(sender, UiColors.NEGATIVE + this.playersOnly);
				return;
			}
			
			this.displayBinds(sender);
		}
	}

	/**
	 * Iterates over a given list of Abilities (Moves, Passives, Combos) and sends them
	 *
	 * @param sender The CommandSender to show the abilities to
	 * @param abilityNames The list to iterate through
	 */
	private void iterateAbilities(final CommandSender sender, final Collection<String> abilityNames) {
		if (abilityNames.isEmpty()) {
			return;
		}
		
		final ComponentBuilder messageBuilder = new ComponentBuilder();
		for (String abilityName : abilityNames) {
			final CoreAbility coreAbil = CoreAbility.getAbility(abilityName);
			if (coreAbil == null) {
				continue;
			}
			
			if (!messageBuilder.getParts().isEmpty()) {
				messageBuilder.appendLegacy(ChatUtil.color(this.separator));
			}

			final ChatColor color = coreAbil.getElement().getColor();
			final ChatColor subColor = coreAbil.getElement() instanceof SubElement || coreAbil.getElement() == Element.AVATAR ? color : coreAbil.getElement().getSubColor();
			
			String style = coreAbil instanceof ComboAbility || coreAbil instanceof TeamComboAbility
					? ChatColor.UNDERLINE.toString() : "";
			messageBuilder.appendLegacy(ChatUtil.color(this.format.replace("{ability}", color + style + abilityName)));
			messageBuilder.event(this.hoverEvent(color + ChatUtil.color(this.hoverAbility.replace("{ability}", subColor + abilityName))));
			if (sender.hasPermission("bending.command.help")) {
				messageBuilder.event(this.clickEvent("/b help " + coreAbil.getName()));
			}
		}
		sender.spigot().sendMessage(messageBuilder.create());
	}

	/**
	 * Displays the enabled moves and subelements for the given element to the CommandSender.
	 *
	 * @param sender The CommandSender to show the moves to
	 * @param element The element to show the moves for
	 */
	private void displayElement(final CommandSender sender, final Element element) {
		final List<String> allAbilities = this.getAbilities(element);
		final List<String> abilities = this.filterAbilities(sender, allAbilities);
		final Set<String> allPassives = PassiveManager.getPassivesForElement(element);
		final List<String> passives = this.filterAbilities(sender, allPassives);
		final List<String> allCombos = this.getCombos(element);
		final List<String> combos = this.filterAbilities(sender, allCombos);
		final String elementName = element.getName();
		final String label = element.getDisplayName();
		final String bending = element.getType().getBending();
		final ChatColor mainColor = element.getColor();
		final ChatColor subColor = element instanceof SubElement || element == Element.AVATAR ? mainColor : element.getSubColor();

		if (abilities.isEmpty() && combos.isEmpty() && passives.isEmpty()) {
			sender.sendMessage(UiColors.WARNING + (allAbilities.isEmpty() && allCombos.isEmpty() && allPassives.isEmpty() ? this.noAbilitiesAvailable : this.noAbilitiesAccess).replace("{element}", mainColor + label + UiColors.WARNING));
			return;
		}
		
		sender.sendMessage(mainColor + (ChatColor.BOLD + label) + bending);
		ChatUtil.sectionBreak(sender);
		
		this.iterateAbilities(sender, abilities);

		var liveBranch177 = BloodGate.DisplayCommand_displayElement_branch1.observe(combos.isEmpty());
		if (liveBranch177.probe == 2) liveBranch177 = liveBranch177.observe(passives.isEmpty());
		if (liveBranch177.probe == 3) liveBranch177 = liveBranch177.observe(ChatColor.stripColor(this.comboPassiveHeader).length() > 0);
		if (liveBranch177.accept()) {
			sender.spigot().sendMessage(TextComponent.fromLegacyText(ChatUtil.multiline(mainColor + ChatUtil.color(this.comboPassiveHeader
					.replaceAll("\\{(?i)element}", label).replaceAll("\\{(?i)element_?color}", mainColor.toString())))));
		}

		//Display the number of Passives and Combos
		if (!combos.isEmpty()) {
			final ComponentBuilder messageBuilder = new ComponentBuilder().appendLegacy(subColor + label + " Combos (#)".replace("#", String.valueOf(combos.size())));
			messageBuilder.underlined(true);
			messageBuilder.event(this.hoverEvent(mainColor + ChatUtil.color(this.hoverType.replace("{type}", subColor + label + " Combos"))));
			messageBuilder.event(this.clickEvent("/b display " + elementName + "Combos"));
			sender.spigot().sendMessage(messageBuilder.create());
		}
		
		if (!passives.isEmpty()) {
			final ComponentBuilder messageBuilder = new ComponentBuilder().appendLegacy(subColor + label + " Passives (#)".replace("#", String.valueOf(passives.size())));
			messageBuilder.event(this.hoverEvent(mainColor + ChatUtil.color(this.hoverType.replace("{type}", subColor + label + " Passives"))));
			messageBuilder.event(this.clickEvent("/b display " + elementName + "Passives"));
			sender.spigot().sendMessage(messageBuilder.create());
		}

		// Display the subelements and the number of their abilities
		if (Element.getSubElements(element).length > 0) {
			final ComponentBuilder message = new ComponentBuilder();
			for (final SubElement sub : Element.getSubElements(element)) {
				final int count = this.filterAbilities(sender, this.getAbilities(sub)).size();
				var liveBranch178 = BloodGate.DisplayCommand_displayElement_branch2.observe(sender instanceof Player);
				if (liveBranch178.probe == 2) liveBranch178 = liveBranch178.observe(BendingPlayer.hasSubElementPermission(sender, element, sub));
				if (liveBranch178.probe == 3) liveBranch178 = liveBranch178.observe(count > 0);
				if (liveBranch178.accept()) {
					final ChatColor color = sub.getColor();
					final String name = sub.getName();
					
					if (!message.getParts().isEmpty()) {
						message.appendLegacy(ChatUtil.color(this.separator));
					}
					
					message.appendLegacy(color + sub.getDisplayName() + " Abilities (#)".replace("#", String.valueOf(count)));
					message.event(this.hoverEvent(color + ChatUtil.color(this.hoverType.replace("{type}", color + sub.getDisplayName()))));
					message.event(this.clickEvent("/b display " + name));
				}
			}
			if (!message.getParts().isEmpty()) {
				if (ChatColor.stripColor(this.subHeader).length() > 0) {
					sender.spigot().sendMessage(TextComponent.fromLegacyText(ChatUtil.multiline(mainColor + ChatUtil.color(this.subHeader)
							.replaceAll("\\{(?i)element}", label).replaceAll("\\{(?i)element_?color}", mainColor.toString()))));
				}
				sender.spigot().sendMessage(message.create());
			}
		}
	}

	/**
	 * Displays a Player's bound abilities.
	 *
	 * @param sender The CommandSender to output the bound abilities to
	 */
	private void displayBinds(final CommandSender sender) {
		BendingPlayer bPlayer = ChatUtil.viewerProfile((Player) sender);
        if (bPlayer == null) {
            sender.sendMessage(UiColors.WARNING + ConfigManager.languageConfig.get().getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
        var abilities = bPlayer.savedBinds();

		if (abilities.isEmpty()) {
			sender.sendMessage(UiColors.NEGATIVE + this.noBinds);
			return;
		}

		sender.sendMessage(UiColors.TITLE + (ChatColor.BOLD + "Abilities"));
		ChatUtil.sectionBreak(sender);

		for (int i = 1; i <= 9; i++) {
			final String ability = abilities.get(i);
            var liveBranch179 = BloodGate.DisplayCommand_displayBinds_branch1.observe(ability == null);
            if (liveBranch179.probe == 2) liveBranch179 = liveBranch179.observe(ability.isBlank());
            if (liveBranch179.accept()) continue;
            CoreAbility coreAbil = CoreAbility.getAbility(ability);
            var liveBranch180 = BloodGate.DisplayCommand_displayBinds_branch2.observe(coreAbil == null);
            if (liveBranch180.probe == 2) liveBranch180 = liveBranch180.observe(coreAbil.isEnabled());
            if (liveBranch180.probe == 3) liveBranch180 = liveBranch180.observe(coreAbil.isHiddenAbility());
            if (liveBranch180.accept()) continue;
            var row = UiColors.text(i + ". ", UiColors.TITLE);
            row.addExtra(ListCommand.abilityLabel(coreAbil));
            if (sender.hasPermission("bending.command.help"))
                row.setClickEvent(clickEvent("/b help " + coreAbil.getName()));
            sender.spigot().sendMessage(row);
		}
	}
	
	private List<String> filterAbilities(final CommandSender sender, final Collection<String> abilities) {
		final List<String> filteredAbilities = new ArrayList<>();
		for (String ability : abilities) {
			final CoreAbility coreAbil = CoreAbility.getAbility(ability);
			var liveBranch181 = BloodGate.DisplayCommand_filterAbilities_branch1.observe(coreAbil == null);
			if (liveBranch181.probe == 2) liveBranch181 = liveBranch181.observe(filteredAbilities.contains(coreAbil.getName()));
			if (liveBranch181.probe == 3) liveBranch181 = liveBranch181.observe(coreAbil.isEnabled());
			if (liveBranch181.probe == 4) liveBranch181 = liveBranch181.observe(coreAbil instanceof PassiveAbility);
			if (liveBranch181.probe == 5) liveBranch181 = liveBranch181.observe(coreAbil.isHiddenAbility());
			if (liveBranch181.probe == 6) liveBranch181 = liveBranch181.observe(sender instanceof Player);
			if (liveBranch181.probe == 7) liveBranch181 = liveBranch181.observe(sender.hasPermission("bending.ability." + coreAbil.getName()));
			if (liveBranch181.accept()) {
				continue;
			}
			filteredAbilities.add(coreAbil.getName());
		}
		return filteredAbilities;
	}
	
	private List<String> getAbilities(final Element element) {
		return registered(element, false);
	}

	private List<String> getCombos(final Element element) {
		return element instanceof SubElement ? registered(element, true) : ComboManager.getCombosForElement(element);
	}

	private List<String> registered(Element element, boolean combos) {
		var moves = CoreAbility.getAbilitiesByElement(element);
		int[] flags = new int[moves.size()], indices = new int[moves.size()];
		for (int i = 0; i < moves.size(); i++) {
			CoreAbility move = moves.get(i);
			boolean combo = move instanceof ComboAbility;
			boolean same = !combos && move.getElement().equals(element);
			boolean enabled = (combos ? combo : same) && move.isEnabled();
			flags[i] = (enabled ? 1 : 0) | (enabled && move.isHiddenAbility() ? 2 : 0)
					| (combo ? 4 : 0) | (move instanceof PassiveAbility ? 8 : 0) | (same ? 16 : 0);
		}
		int count = BloodRules.commands_display(combos, flags, indices);
		var names = new java.util.LinkedHashSet<String>();
		for (int i = 0; i < count; i++) names.add(moves.get(indices[i]).getName());
		return new ArrayList<>(names);
	}

	@Override
	protected List<String> getTabCompletion(final CommandSender sender, final List<String> args) {
        if (!sender.hasPermission("bending.command.display")) return List.of();
        if (sender instanceof Player && sender.hasPermission("bending.command.list") && instances.get("list") instanceof ListCommand catalog) {
            var completions = catalog.getTabCompletion(sender, args);
            if (!args.isEmpty()) return completions;
            return java.util.stream.Stream.concat(completions.stream(), java.util.stream.Stream.of("binds")).distinct().toList();
        }
		if (!args.isEmpty()) {
			return new ArrayList<>();
		}
		final List<String> list = new ArrayList<>();
		
		for (final Element e : Element.getAllElements()) {
			if (filterAbilities(sender, getAbilities(e)).size() > 0) {
				list.add(e.getName());
			}
			for (final SubElement s : Element.getSubElements(e)) {
				if (filterAbilities(sender, getAbilities(s)).size() > 0) {
					list.add(s.getName());
				}
			}
		}

		for (String elementName : new ArrayList<>(list)) {
			if (filterAbilities(sender, getCombos(Element.getElement(elementName))).size() > 0)
				list.add(elementName + "Combos");
			if (filterAbilities(sender, PassiveManager.getPassivesForElement(Element.getElement(elementName))).size() > 0)
				list.add(elementName + "Passives");
		}

        if (sender instanceof Player) list.add("binds");
		return list;
	}

    static String expandAbbreviation(String key) {
        return abbreviations.getOrDefault(key, key);
    }

    static Set<String> abbreviationNames() {
        return abbreviations.keySet();
    }
	
	private void fillAbbreviations() {
		abbreviations.put("ac", "aircombo");
		abbreviations.put("ap", "airpassive");
		abbreviations.put("avc", "avatarcombo");
		abbreviations.put("avp", "avatarpassive");
		abbreviations.put("cc", "chicombo");
		abbreviations.put("cp", "chipassive");
		abbreviations.put("ec", "earthcombo");
		abbreviations.put("ep", "earthpassive");
		abbreviations.put("fc", "firecombo");
		abbreviations.put("fp", "firepassive");
		abbreviations.put("wc", "watercombo");
		abbreviations.put("wp", "waterpassive");
	}
	
	public void addAbbreviation(String abbreviated, String unAbbreviated) {
		abbreviations.put(abbreviated, unAbbreviated);
	}
	
	private HoverEvent hoverEvent(String string) {
		return new HoverEvent(HoverEvent.Action.SHOW_TEXT, text(string));
	}
	
	private ClickEvent clickEvent(String string) {
		return new ClickEvent(ClickEvent.Action.RUN_COMMAND, string);
	}
	
	private Text text(String string) {
		return new Text(new ComponentBuilder().appendLegacy(ChatUtil.color(string)).create());
	}
}
