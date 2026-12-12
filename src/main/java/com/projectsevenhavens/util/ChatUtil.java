package com.projectsevenhavens.util;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.configuration.ConfigManager;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.apache.logging.log4j.util.Strings;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class ChatUtil {

    private static final java.util.Map<java.util.UUID, Feedback> FEEDBACK = new java.util.HashMap<>();

    private static final class Feedback {
        long generation;
        long nextMessage;
        boolean pending;
        boolean cancelled;
        String requested;
    }

    public static boolean toggleFeedback(Player player) {
        if (FEEDBACK.remove(player.getUniqueId()) != null) return false;
        FEEDBACK.put(player.getUniqueId(), new Feedback());
        return true;
    }

    public static void clearFeedback(Player player) {
        FEEDBACK.remove(player.getUniqueId());
    }

    public static void clearFeedback() {
        FEEDBACK.clear();
    }

    // Report observable gates only. Replaying canBend or canBind can change the player's state.
    private static String restriction(Player player, BendingPlayer bp, CoreAbility ability) {
        return restriction(player, bp, ability, null);
    }

    private static String restriction(Player player, BendingPlayer bp, CoreAbility ability, Boolean sneak) {
        if (!ability.isEnabled()) return "ability disabled";
        if (bp.isPermaRemoved()) return "bending removed";
        if (com.projectsevenhavens.command.Commands.isToggledForAll) return "bending disabled globally";
        if (!bp.isToggled()) return "bending toggled off";
        if (!bp.isElementToggled(ability.getElement())) return "element toggled off";
        if (!bp.canBendInWorld()) return "bending disabled in this world";
        if (!player.hasPermission("bending.ability." + ability.getName())) return "ability permission missing";
        if (player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return "spectator mode";
        if (bp.isChiBlocked()) return "chi blocked";
        if (bp.isParalyzed()) return "paralyzed";
        if (bp.isBloodbent() && !ability.getName().equalsIgnoreCase("AvatarState")) return "bloodbent";
        if (bp.isControlledByMetalClips()) return "held by metal clips";
        if (com.projectsevenhavens.ability.util.Stamina.exhausted(player)) return "exhausted";
        if (!bp.canBendWithWeapons(ability.getElement())) return "weapon in main hand";
        if (com.projectsevenhavens.region.RegionProtection.isRegionProtected(player, player.getLocation(), ability)) return "protected here";
        if (bp.isOnCooldown(ability.getName())) return "on cooldown";
        if (sneak != null) {
            String lane = sneak ? "Soar" : "Dash";
            String key = switch (ability.getName()) {
                case "Agility" -> lane;
                case "Agility2" -> "Agility2" + lane;
                case "LightAgility" -> "Light" + lane;
                case "DarkAgility" -> "Dark" + lane;
                default -> null;
            };
            if (key != null && bp.isOnCooldown(key)) return lane + " on cooldown";
        }
        if (bp.getCooldowns().entrySet().stream().anyMatch(e -> e.getKey().equalsIgnoreCase(ability.getName() + ":source")
                && e.getValue().getCooldown() > System.currentTimeMillis())) return "source on cooldown";
        if (!com.projectsevenhavens.ability.util.Stamina.canAffordActivation(player, ability)) return "not enough stamina";
        return null;
    }

    private static boolean mode(Player player) {
        return com.projectsevenhavens.ability.util.MultiAbilityManager.hasMultiAbilityBound(player)
                || com.projectsevenhavens.spirit.ability.spirit.SelfScale.ownsModeInput(player)
                || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player);
    }

    public static String selectedStatus(Player player, BendingPlayer bp) {
        String slot = "Slot " + (player.getInventory().getHeldItemSlot() + 1) + " · ";
        if (mode(player)) return slot + "mode controls";
        CoreAbility selected = bp.getBoundAbility();
        if (selected == null) return slot + "unbound";
        String reason = restriction(player, bp, selected);
        return slot + selected.getName() + (reason == null ? "" : " · " + reason);
    }

    // Only feedback explicitly requested by this player, tied to a recent ordinary input.
    public static void castInput(Player player) {
        castInput(player, false);
    }

    public static void castInput(Player player, boolean sneak) {
        Feedback state = FEEDBACK.get(player.getUniqueId());
        if (state == null) return;
        long ticket = ++state.generation;
        state.pending = false;
        if (!player.hasPermission("bending.command.status") || !player.isOnline()
                || state.nextMessage > System.currentTimeMillis() || mode(player)) return;
        BendingPlayer bp = BendingPlayer.getBendingPlayer(player);
        CoreAbility ability = bp == null ? null : bp.getBoundAbility();
        if (ability == null || ability instanceof com.projectsevenhavens.ability.PassiveAbility
                || ability.isHiddenAbility() || CoreAbility.hasAbility(player, ability.getClass())) return;
        int slot = player.getInventory().getHeldItemSlot();
        var world = player.getWorld();
        String reason = restriction(player, bp, ability, sneak);
        state.requested = ability.getName();
        state.cancelled = false;
        state.pending = true;
        org.bukkit.Bukkit.getScheduler().runTaskLater(com.projectsevenhavens.ProjectSevenHavens.plugin, () -> {
            if (state != FEEDBACK.get(player.getUniqueId()) || ticket != state.generation || !state.pending) return;
            state.pending = false;
            if (!player.isOnline() || !player.hasPermission("bending.command.status")
                    || player.getWorld() != world || player.isDead() || mode(player)
                    || player.getInventory().getHeldItemSlot() != slot || BendingPlayer.getBendingPlayer(player) != bp
                    || bp.getBoundAbility() != ability || CoreAbility.hasAbility(player, ability.getClass())
                    || !state.cancelled && (reason == null || !reason.equals(restriction(player, bp, ability, sneak)))) return;
            state.nextMessage = System.currentTimeMillis() + 1500L;
            player.sendMessage(ChatColor.YELLOW + ability.getName() + " · " + (state.cancelled ? "cast cancelled" : reason));
        }, 2L);
    }

    public static void castCancelled(CoreAbility ability) {
        Feedback state = FEEDBACK.get(ability.getPlayer().getUniqueId());
        if (state != null && state.pending && ability.getName().equalsIgnoreCase(state.requested)) state.cancelled = true;
    }

    public static void castStarted(CoreAbility ability) {
        if (ability instanceof com.projectsevenhavens.ability.PassiveAbility || ability.getPlayer() == null) return;
        Player player = ability.getPlayer();
        Feedback state = FEEDBACK.get(player.getUniqueId());
        if (state == null || !state.pending || !ability.getName().equalsIgnoreCase(state.requested)) return;
        state.pending = false;
        if (!player.isOnline() || !player.hasPermission("bending.command.status")
                || ability.isHiddenAbility()) return;
        state.nextMessage = System.currentTimeMillis() + 1500L;
        player.sendMessage(ChatColor.GREEN + ability.getName() + " · started");
    }

    /**
     * Send a message prefixed with the ProjectSevenHavens branding to the provided receiver
     * @param receiver The person to send the message to
     * @param message The message to send
     */
    public static void sendBrandingMessage(final CommandSender receiver, final String message) {
        if (Strings.isEmpty(ChatColor.stripColor(message))) return;

        sendBrandingMessage(receiver, TextComponent.fromLegacyText(color(message)));
    }

    /**
     * Send a message prefixed with the ProjectSevenHavens branding to the provided receiver
     * @param receiver The person to send the message to
     * @param message The message to send
     */
    public static void sendBrandingMessage(final CommandSender receiver, final BaseComponent[] message) {
        if (message == null || message.length == 0) return;

        BaseComponent newComp = new TextComponent();

        for (BaseComponent comp : message) {
            newComp.addExtra(comp);
        }
        sendBrandingMessage(receiver, newComp);
    }

    /**
     * Send a message prefixed with the ProjectSevenHavens branding to the provided receiver
     * @param receiver The person to send the message to
     * @param message The message to send
     */
    public static void sendBrandingMessage(final CommandSender receiver, final BaseComponent message) {
        ChatColor color;
        try {
            color = ChatColor.of(ConfigManager.languageConfig.get().getString("Chat.Branding.Color").toUpperCase());
        } catch (final IllegalArgumentException exception) {
            color = ChatColor.GOLD;
        }

        final String start = color(ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Prefix", ""));
        final String main = color(ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Main", "Project Seven Havens"));
        final String end = color(ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Suffix", " \u00BB "));
        final String prefix = color + start + main + end;
        if (!(receiver instanceof Player)) {
            receiver.sendMessage(prefix + message.toLegacyText());
        } else {
            final TextComponent prefixComponent = new TextComponent(prefix);
            final String hover = multiline(color + ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Hover", "Project Seven Havens bending."));
            final String click = ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Click", "");
            if (!hover.equals(""))
                prefixComponent.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder(hover).create()));
            if (!click.isBlank()) {
                ClickEvent.Action action = ClickEvent.Action.RUN_COMMAND;
                if (click.toLowerCase().startsWith("http://") || click.toLowerCase().startsWith("https://") || click.toLowerCase().startsWith("www.")) {
                    action = ClickEvent.Action.OPEN_URL;
                }
                prefixComponent.setClickEvent(new ClickEvent(action, click));
            }
            final TextComponent messageComponent = new TextComponent(message);
            messageComponent.setColor(ChatColor.YELLOW); //Set the base color to yellow
            ((Player) receiver).spigot().sendMessage(new TextComponent(prefixComponent, messageComponent));
        }
    }

    /**
     * Colors a string with color codes and hex color codes. This also does &amp;#RRGGBB codes which are not
     * done by ChatColor's methods
     * @param string The string to color
     * @return The colored string
     */
    public static String color(String string) {
        string = string == null ? "" : string; //Ensure no NullPointers
        return ChatColor.translateAlternateColorCodes('&', string.replaceAll("\\\\n", "\n")
                .replaceAll("[\u00A7&]#([A-Fa-f\\d]{1})([A-Fa-f\\d]{1})([A-Fa-f\\d]{1})([A-Fa-f\\d]{1})([A-Fa-f\\d]{1})([A-Fa-f\\d]{1})",
                        "\u00A7x\u00A7$1\u00A7$2\u00A7$3\u00A7$4\u00A7$5\u00A7$6")); //Replaces &#RRGGBB to &x&R&R&B&B&G&G (how hex actually works)
    }

    /**
     * Ensures a multiline string is properly formatted with color codes
     * @param string The string to format
     * @return The formatted string
     */
    public static String multiline(String string) {
        string = color(string);
        String prefix = "";
        List<String> lines = new ArrayList<>();
        for (String line : string.split("\n", -1)) {
            String formatted = prefix + line;
            lines.add(formatted);
            prefix = org.bukkit.ChatColor.getLastColors(formatted);
        }
        return String.join("\n", lines);
    }

    /**
     * Previews the current move to the player
     * @param player The player
     * @param slot The slot to display
     */
    public static void displayMovePreview(final Player player, final int slot) {
        if (!ConfigManager.ownerSettings().getBoolean("Properties.BendingPreview")) {
            return;
        }

        final BendingPlayer bPlayer = BendingPlayer.getBendingPlayer(player);
        if (bPlayer == null) {
            return;
        }
        String displayedMessage = bPlayer.getAbilities().get(slot);
        final CoreAbility ability = CoreAbility.getAbility(displayedMessage);

        if (ability != null && bPlayer != null) {
            displayedMessage = ability.getMovePreview(player);
        } else if (displayedMessage == null || displayedMessage.isEmpty() || displayedMessage.equals("")) {
            displayedMessage = "";
        }

        sendActionBar(displayedMessage, player);
    }

    /**
     * Previews the current move to the player
     * @param player The player
     */
    public static void displayMovePreview(final Player player) {
        displayMovePreview(player, player.getInventory().getHeldItemSlot() + 1);
    }

    /**
     * Sends an action bar message to the player
     *
     * @param message the message to send
     * @param player the player to send the message to
     */
    public static void sendActionBar(final String message, final Player... player) {
        for (Player e : player) {
            e.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(TextComponent.fromLegacyText(message)));
        }
    }
}
