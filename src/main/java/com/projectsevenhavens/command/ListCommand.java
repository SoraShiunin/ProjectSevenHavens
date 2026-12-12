package com.projectsevenhavens.command;

import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.*;
import net.md_5.bungee.api.chat.*;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

public class ListCommand extends BendingCommand {
    private static final List<String> TABS = List.of("Combat", "Utility", "Movement", "Combos", "Passives");
    private final YamlConfiguration categories;
    private final NamespacedKey view = new NamespacedKey("projectsevenhavens", "ability_list");

    public ListCommand() {
        super("list", "/b list [element] [tab] [page] [catalog|learned]", "Browse abilities by category.", new String[]{"list"});
        try (var reader = new java.io.InputStreamReader(ProjectSevenHavens.plugin.getResource("ability-categories.yml"), java.nio.charset.StandardCharsets.UTF_8)) {
            categories = YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
    }

    void refreshPassives(Player player) {
        String saved = player.getPersistentDataContainer().get(view, PersistentDataType.STRING);
        if (saved == null || !player.hasPermission("bending.command.list")) return;
        String[] parts = saved.split(" ");
        if (parts.length == 4 && parts[1].equals("Passives")) execute(player, List.of(parts));
    }

    private String category(CoreAbility ability) {
        if (ability instanceof ComboAbility) return "Combos";
        if (ability instanceof PassiveAbility) return "Passives";
        return categories.getString(ability.getName().toLowerCase(Locale.ROOT), ability.isHarmlessAbility() ? "Utility" : "Combat");
    }

    private TextComponent link(String label, String args) {
        var text = new TextComponent(label);
        text.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b list " + args));
        return text;
    }

    @Override
    public void execute(CommandSender sender, List<String> args) {
        if (!hasPermission(sender)) return;
        Player player = sender instanceof Player p ? p : null;
        var words = new ArrayList<>(args);
        if (player != null && words.isEmpty()) {
            String saved = player.getPersistentDataContainer().get(view, PersistentDataType.STRING);
            if (saved != null) words.addAll(List.of(saved.split(" ")));
        }
        boolean catalog = !words.isEmpty() && words.getLast().equalsIgnoreCase("catalog");
        if (catalog || !words.isEmpty() && words.getLast().equalsIgnoreCase("learned")) words.removeLast();
        int page = 1;
        if (!words.isEmpty() && words.getLast().matches("[0-9]+")) {
            try { page = Integer.parseInt(words.removeLast()); } catch (NumberFormatException e) { help(sender, false); return; }
        }
        String tab = null;
        if (!words.isEmpty()) {
            String candidate = switch (words.getLast().toLowerCase(Locale.ROOT)) {
                case "combo" -> "Combos";
                case "passive" -> "Passives";
                default -> words.getLast();
            };
            tab = TABS.stream().filter(t -> t.equalsIgnoreCase(candidate)).findFirst().orElse(null);
            if (tab != null) words.removeLast();
        }
        String scope = words.isEmpty() ? "all" : words.removeFirst();
        boolean all = scope.equalsIgnoreCase("all") || scope.equalsIgnoreCase("abilities");
        boolean activeOnly = scope.equalsIgnoreCase("active") || scope.equalsIgnoreCase("actives");
        Element element = all || activeOnly ? null : Element.fromString(scope);
        if (!words.isEmpty() || element == null && !all && !activeOnly || page < 1) { help(sender, false); return; }
        var bp = player == null ? null : BendingPlayer.getBendingPlayer(player);
        if (player != null && bp == null && !catalog) {
            sender.sendMessage(ConfigManager.languageConfig.get().getString("Commands.Bind.LoadingInfo", "Bending data is still loading."));
            return;
        }
        var abilities = CoreAbility.getAbilitiesByName().stream().filter(a -> a.isEnabled()
                && (!a.isHiddenAbility() || a instanceof PassiveAbility))
                .filter(a -> !activeOnly || !a.isHiddenAbility() && !(a instanceof ComboAbility || a instanceof PassiveAbility))
                .filter(a -> element == null || a.getElement() == element || a.getElement() instanceof Element.SubElement sub && sub.getParentElement() == element)
                .filter(a -> catalog || player == null || known(player, bp, a))
                .sorted(Comparator.comparing(CoreAbility::getName, String.CASE_INSENSITIVE_ORDER)).toList();
        String selected = tab == null ? TABS.stream().filter(t -> abilities.stream().anyMatch(a -> category(a).equals(t))).findFirst().orElse("Combat") : tab;
        var entries = abilities.stream().filter(a -> category(a).equals(selected)).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (bp != null && selected.equals("Combos")) {
            entries.sort(Comparator.comparingInt(a -> !known(player, bp, a) ? 2
                    : missingBinds(bp, a).filter(List::isEmpty).isPresent() ? 0 : 1));
        }
        int pages = Math.max(1, (entries.size() + 7) / 8);
        page = Math.min(page, pages);
        String filter = catalog ? "catalog" : "learned";
        String prefix = scope + " " + selected + " ";
        if (player != null) player.getPersistentDataContainer().set(view, PersistentDataType.STRING, prefix + page + " " + filter);
        var nav = new TextComponent();
        nav.addExtra(catalog ? link("Learned / ", prefix + "1 learned") : new TextComponent("Learned / "));
        nav.addExtra(catalog ? new TextComponent("Catalog") : link("Catalog", prefix + "1 catalog"));
        sender.spigot().sendMessage(nav);
        var tabs = new TextComponent();
        for (String t : TABS) {
            String label = t + " (" + abilities.stream().filter(a -> category(a).equals(t)).count() + ")  ";
            tabs.addExtra(t.equals(selected) ? new TextComponent(label) : link(label, scope + " " + t + " 1 " + filter));
        }
        sender.spigot().sendMessage(tabs);
        if (entries.isEmpty()) {
            sender.sendMessage(catalog ? "No abilities in this tab." : "No learned abilities in this tab.");
            return;
        }
        for (var a : entries.subList((page - 1) * 8, Math.min(page * 8, entries.size()))) {
            var name = new TextComponent(a.getName());
            name.setColor(a.getElement().getColor());
            if (sender.hasPermission("bending.command.help")) {
                name.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/b help " + a.getName()));
            }
            var hover = new StringBuilder(Objects.toString(a.getDescription(), ""));
            String instructions = Objects.toString(a.getInstructions(), "");
            if (!instructions.isBlank()) hover.append("\n").append(instructions);
            if (a instanceof ComboAbility) {
                for (String line : HelpCommand.recipeLines(a.getName())) hover.append("\n").append(line);
            }
            if (bp != null && !known(player, bp, a)) {
                name.addExtra(" · Unavailable");
            } else if (bp != null && a instanceof ComboAbility) {
                if (HelpCommand.automatic(a.getName()) != null) {
                    name.addExtra(" · Automatic");
                } else {
                    missingBinds(bp, a).ifPresent(missing ->
                            name.addExtra(missing.isEmpty() ? " · Binds ready" : " · Bind " + String.join(", ", missing)));
                    if (a.getName().equals("EarthDome")) {
                        CoreAbility projected = CoreAbility.getAbility("EarthDomeOthers");
                        if (projected != null && projected.isEnabled() && known(player, bp, projected)) {
                            missingBinds(bp, projected).ifPresent(missing -> hover.append("\n")
                                    .append(missing.isEmpty() ? "Projected binds ready" : "Projected · Bind " + String.join(", ", missing)));
                        }
                    }
                }
            } else if (bp != null && a instanceof PassiveAbility) {
                var own = a.getElement();
                var parent = own instanceof Element.SubElement sub ? sub.getParentElement() : own;
                if ((Commands.isToggledForAll || !bp.isToggled()) && ConfigManager.defaultConfig.get().getBoolean("Properties.TogglePassivesWithAllBending")) {
                    name.addExtra(" \u2022 Bending disabled");
                } else if (!bp.isToggledPassives()) {
                    name.addExtra(" \u2022 All passives disabled");
                } else if (!bp.isElementToggled(own) || !bp.isPassiveToggled(own) || !bp.isElementToggled(parent) || !bp.isPassiveToggled(parent)) {
                    name.addExtra(" \u2022 Disabled for this element");
                } else if (bp.individualPassiveEnabled(a) && !PassiveManager.hasPassive(player, a)) {
                    name.addExtra(" \u2022 Temporarily inactive");
                }
                if (player.hasPermission("bending.command.passive")) {
                    name.addExtra(PassiveCommand.toggleLink(a, bp, false));
                }
            }
            name.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hover.toString())));
            sender.spigot().sendMessage(name);
        }
        var footer = new TextComponent(selected + " · " + page + "/" + pages);
        if (page > 1) footer.addExtra(link("  Previous", prefix + (page - 1) + " " + filter));
        if (page < pages) footer.addExtra(link("  Next", prefix + (page + 1) + " " + filter));
        sender.spigot().sendMessage(footer);
    }
    private static boolean known(Player player, BendingPlayer bender, CoreAbility ability) {
        if (bender == null) return false;
        if (ability instanceof PassiveAbility) return PassiveCommand.available(player, bender, ability);
        if (!player.hasPermission("bending.ability." + ability.getName())) return false;
        return bender.hasElement(ability.getElement()) || ability instanceof AvatarAbility avatar && !avatar.requireAvatar();
    }

    private static java.util.Optional<List<String>> missingBinds(BendingPlayer bender, CoreAbility combo) {
        if (HelpCommand.automatic(combo.getName()) != null) return java.util.Optional.empty();
        var recipe = ComboManager.getComboAbilities().get(combo.getName());
        if (recipe == null) return java.util.Optional.empty();
        Set<String> bound = new HashSet<>();
        var saved = MultiAbilityManager.playerAbilities.get(bender.getPlayer());
        (saved == null ? bender.getAbilities() : saved).values().stream()
                .filter(Objects::nonNull).map(n -> n.toLowerCase(Locale.ROOT)).forEach(bound::add);
        return Stream.of(recipe.getAbilities(), recipe.getAlternateAbilities())
                .filter(sequence -> sequence != null && !sequence.isEmpty())
                .map(sequence -> sequence.stream().map(ComboManager.AbilityInformation::getAbilityName)
                        .distinct().filter(name -> !bound.contains(name.toLowerCase(Locale.ROOT))).toList())
                .min(Comparator.comparingInt(List::size));
    }

    @Override
    protected List<String> getTabCompletion(CommandSender sender, List<String> args) {
        if (!sender.hasPermission("bending.command.list")) return List.of();
        if (args.isEmpty()) {
            var elements = Stream.concat(Arrays.stream(Element.getAllElements()), Arrays.stream(Element.getAllSubElements()));
            return Stream.concat(elements.map(Element::getName),
                    Stream.concat(TABS.stream(), Stream.of("all", "active", "catalog", "learned"))).distinct().toList();
        }
        if ("catalog".equalsIgnoreCase(args.getLast()) || "learned".equalsIgnoreCase(args.getLast())) return List.of();
        if (args.size() == 1 && TABS.stream().noneMatch(t -> t.equalsIgnoreCase(args.getFirst()))) {
            return Stream.concat(TABS.stream(), Stream.of("catalog", "learned")).toList();
        }
        return args.size() <= 3 ? List.of("catalog", "learned") : List.of();
    }
}
