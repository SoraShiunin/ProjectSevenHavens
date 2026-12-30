package com.projectsevenhavens.util;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.PassiveAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.Suffocate;
import com.projectsevenhavens.board.BendingBoard;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.spirit.ability.light.LightForm;
import com.projectsevenhavens.spirit.ability.spirit.SelfScale;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.waterbending.OctopusForm;
import com.projectsevenhavens.waterbending.SurgeWall;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.ice.IceSpikeBlast;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.apache.logging.log4j.util.Strings;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class ChatUtil {

    private static final java.util.regex.Pattern HEX_CODE = java.util.regex.Pattern.compile(
            "[\u00A7&]#([A-Fa-f\\d])([A-Fa-f\\d])([A-Fa-f\\d])([A-Fa-f\\d])([A-Fa-f\\d])([A-Fa-f\\d])");

    private static final java.util.Map<java.util.UUID, Feedback> FEEDBACK = new java.util.HashMap<>();

    private static final class Feedback {
        long nextMessage;
        Attempt pending;
    }

    private enum Denial { CANCELLED, PROTECTED, COOLDOWN, UNAVAILABLE }

    private static final class Attempt {
        final BendingPlayer profile;
        final CoreAbility selected;
        final org.bukkit.World world;
        final int slot;
        final long tick = CoreAbility.getCurrentTick();
        Denial denial;

        Attempt(Player player, BendingPlayer profile, CoreAbility selected) {
            this.profile = profile;
            this.selected = selected;
            this.world = player.getWorld();
            this.slot = player.getInventory().getHeldItemSlot();
        }

        boolean matches(Player player, CoreAbility ability) {
            var policy = BloodGate.ChatUtil_matches;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> profile.getPlayer() == player;
                    case 2 -> selected.getName().equalsIgnoreCase(ability.getName());
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean current(Player player) {
            var policy = BloodGate.ChatUtil_current;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> player.isOnline();
                    case 2 -> player.isDead();
                    case 3 -> player.getWorld() == world;
                    case 4 -> BendingPlayer.getBendingPlayer(player) == profile;
                    case 5 -> player.hasPermission("bending.command.status");
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }

        boolean stillSelected(Player player) {
            var policy = BloodGate.ChatUtil_stillSelected;
            while (policy.probe > 0) {
                policy = policy.observe(switch (policy.probe) {
                    case 1 -> player.getInventory().getHeldItemSlot() == slot;
                    case 2 -> profile.getBoundAbility() == selected;
                    default -> throw new IllegalStateException("Unknown cast observation");
                });
            }
            return policy.accept();
        }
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

    /** A reserved gesture or a completed combo consumed this input instead of the selected move. */
    public static void discardInput(Player player) {
        Feedback state = FEEDBACK.get(player.getUniqueId());
        if (state != null && state.pending != null && state.pending.profile.getPlayer() == player) state.pending = null;
    }

    // Never replay admission or protection callbacks for an input. A null gesture is an explicit /b status query.
    private static String restriction(Player player, BendingPlayer bp, CoreAbility ability, Boolean sneak) {
        if (!ability.isEnabled()) return "ability disabled";
        if (bp.isPermaRemoved()) return "bending removed";
        if (com.projectsevenhavens.command.Commands.isToggledForAll) return "bending disabled globally";
        if (!bp.isToggled()) return "bending toggled off · /b toggle";
        if (!bp.isElementToggled(ability.getElement())) return "element toggled off";
        if (com.projectsevenhavens.avatar.EnergyLocks.isLocked(player.getUniqueId())) return "bending sealed";
        if (!bp.canBendInWorld()) return "bending disabled in this world";
        if (player.getGameMode() == org.bukkit.GameMode.SPECTATOR) return "spectator mode";
        if (PrimalConnectionLease.controlsCaster(player)) return "primal connection active";
        if (bp.isChiBlocked()) return "chi blocked";
        if (bp.isParalyzed()) return "paralyzed";
        if (bp.isBloodbent() && !ability.getName().equalsIgnoreCase("AvatarState")) return "bloodbent";
        if (bp.isControlledByMetalClips()) return "held by metal clips";
        if (Stamina.exhausted(player)) return "exhausted · wait for stamina to recover";
        if (!bp.canBendWithWeapons(ability.getElement())) return "put away your main-hand weapon";
        if (sneak != null) {
            if (Suffocate.isBreathbent(player) && (!sneak || !List.of("AirSwipe", "FireBlast", "EarthBlast",
                    "WaterManipulation").contains(ability.getName()))) return "breathbent";
            return sneak ? null : punchRequirement(player, ability.getName());
        }
        if (!bp.canBindPreview(ability)) return unavailable(player, ability.getName());
        if (com.projectsevenhavens.region.RegionProtection.isRegionProtected(player, player.getLocation(), ability)) return "protected here";
        if (bp.isOnCooldown(ability.getName())) return "on cooldown";
        if (bp.getCooldowns().entrySet().stream().anyMatch(e -> e.getKey().equalsIgnoreCase(ability.getName() + ":source")
                && e.getValue().getCooldown() > System.currentTimeMillis())) return "source on cooldown";
        // A free preparation can succeed below the activation cost. Actual exhaustion has its own message.
        if (!Stamina.canAffordActivation(player, ability)) return "not enough stamina to activate";
        return null;
    }

    private static String unavailable(Player player, String name) {
        return player.hasPermission("bending.ability." + name)
                ? "binding unavailable · check your element and access" : "ability permission missing";
    }

    private static String punchRequirement(Player player, String name) {
        switch (name) {
            case "AirScooter" -> {
                if (player.isInsideVehicle()) return "dismount first";
                if (player.isOnGround() || !player.isSprinting()) return "sprint, jump and punch while airborne";
            }
            case "Flight" -> {
                if (!player.hasPermission("bending.ability.Flight.Soar")) return "Soar permission missing";
                if (player.isInsideVehicle() || !player.getPassengers().isEmpty()) return "dismount and release passengers first";
                if (player.isGliding()) return "stop gliding first";
                if (player.isOnGround()) return "jump and punch while airborne";
            }
            case "MetalClips" -> {
                if (!CoreAbility.hasAbility(player, MetalClips.class)
                        && !player.getInventory().containsAtLeast(new org.bukkit.inventory.ItemStack(org.bukkit.Material.IRON_INGOT), 1))
                    return "carry an iron ingot to shoot";
            }
            default -> {}
        }
        return null;
    }

    // Only identify an action when this gesture unambiguously selects it. Alternate paths such as
    // FireSki -> FireJet or WaterSpout wave -> flight can still succeed while a child timer is running.
    private static String actionKey(Player player, String name, boolean sneak, CoreAbility active) {
        return switch (name) {
            // These constructors check their own primary recovery before reaching canBend.
            case "FireBlast", "Vortex", "Flight", "AirScooter", "Torrent" -> !sneak && active == null ? name : null;
            case "AirBurst" -> sneak && active == null ? name : null;
            case "AirSwipe", "LavaFlow" -> active == null ? name : null;
            case "Illumination" -> !sneak && active == null
                    && !ConfigManager.defaultConfig.get().getBoolean("Abilities.Fire.Illumination.Passive") ? name : null;
            case "Agility" -> sneak ? "Soar" : "Dash";
            case "Agility2" -> sneak ? "Agility2Soar" : "Agility2Dash";
            case "LightAgility" -> sneak ? "LightSoar" : "LightDash";
            case "DarkAgility" -> sneak ? "DarkSoar" : "DarkDash";
            case "Blaze" -> sneak ? "BlazeRing" : "BlazeArc";
            case "RaiseEarth", "Collapse" -> name + (sneak ? "Wall" : "Pillar");
            case "PhaseChange" -> sneak ? "PhaseChangeMelt" : "PhaseChangeFreeze";
            case "EarthTunnel" -> sneak ? null : "EarthTunnel Burst";
            case "HighJump" -> {
                var config = CoreAbility.getConfig();
                if (config.getBoolean("Abilities.Chi.HighJump.SharedCooldown", BloodTuning.Read_Chi_HighJump_SharedCooldown) || !sneak && !player.isOnGround()) yield null;
                String key = sneak ? (player.isOnGround() ? "HighJump.Evade" : "HighJump.AirJump")
                        : (player.isSprinting() ? "HighJump.Lunge" : "HighJump.Jump");
                yield config.getBoolean("Abilities.Chi." + key + ".Enabled", true) ? key : null;
            }
            case "MetalClips" -> {
                MetalClips clips = CoreAbility.getAbility(player, MetalClips.class);
                if (sneak) yield clips == null ? "MetalClips Magnet" : null;
                if (clips != null && player.isSneaking() && clips.isControlling())
                    yield clips.fullyWrapped() ? "MetalClips Crush" : null;
                yield "MetalClips Shoot";
            }
            case "OctopusForm" -> {
                OctopusForm form = CoreAbility.getAbility(player, OctopusForm.class);
                yield !sneak && player.isSneaking() && form != null && form.isFormed() ? "OctopusAttack" : null;
            }
            case "Surge" -> {
                SurgeWave wave = SurgeWave.active(player);
                if (wave != null) yield !sneak && !wave.isProgressing() ? "SurgeWave" : null;
                if (CoreAbility.hasAbility(player, SurgeWall.class)) yield null;
                yield sneak ? "SurgeWave" : "SurgeWall";
            }
            case "IceSpike" -> !sneak && CoreAbility.getAbilities(player, IceSpikeBlast.class).stream()
                    .anyMatch(IceSpikeBlast::isPrepared) ? "IceSpikeBlast" : null;
            default -> null;
        };
    }

    private static boolean mode(Player player) {
        var policy = BloodGate.ChatUtil_mode;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> MultiAbilityManager.hasMultiAbilityBound(player);
                case 2 -> SelfScale.ownsModeInput(player);
                case 3 -> LightForm.ownsModeInput(player);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static String modeStatus(String owner, String label) {
        CoreAbility ability = CoreAbility.getAbility(owner);
        return (ability == null ? UiColors.TEXT : ability.getElement().getColor()) + owner + UiColors.DOT
                + (label == null || label.isBlank() ? UiColors.MUTED + "no action in this slot" : UiColors.SETTING + label);
    }

    /** A chat wrapper can receive messages and answer permission checks, but never owns a hotbar. */
    public static BendingPlayer viewerProfile(Player viewer) {
        if (viewer == null || !viewer.isOnline()) return null;
        Player session = org.bukkit.Bukkit.getPlayer(viewer.getUniqueId());
        if (session == null || !session.isOnline()) return null;
        BendingPlayer profile = BendingPlayer.getBendingPlayer(session);
        return profile != null && profile.getPlayer() == session ? profile : null;
    }

    /** Read the live requirements without attempting a cast or changing the temporary bar. */
    public static String modeRestriction(Player player, BendingPlayer profile, String owner, String mode) {
        if (mode == null || mode.isBlank()) return null;
        if (!player.hasPermission("bending.ability." + owner + "." + mode)) return "mode permission missing";
        // Spear also works without icebending. Only Freeze requires the subelement.
        if ("WaterArms".equalsIgnoreCase(owner) && "Freeze".equalsIgnoreCase(mode)
                && (profile == null || !player.isOnline() || profile.getPlayer() != org.bukkit.Bukkit.getPlayer(player.getUniqueId())
				|| !profile.canIcebend())) return "icebending required";
        return null;
    }

    public static String selectedStatus(Player player, BendingPlayer bp) {
        return ChatColor.stripColor(coloredStatus(player, bp));
    }

    public static String coloredStatus(Player player, BendingPlayer bp) {
        Player session = bp.getPlayer();
        int held = session.getInventory().getHeldItemSlot();
        String slot = UiColors.TITLE + "Slot " + (held + 1) + UiColors.DOT;
        String owner = MultiAbilityManager.getBoundMultiAbility(session);
        if (owner != null) {
            String label = ChatColor.stripColor(bp.getAbilities().getOrDefault(held + 1, ""));
            String restriction = modeRestriction(player, bp, owner, label);
            return slot + modeStatus(owner, label) + (restriction == null ? "" : UiColors.DOT + UiColors.WARNING + restriction);
        }
        if (SelfScale.ownsModeInput(session)) return slot + modeStatus("SelfScale", SelfScale.modeName(held));
        if (LightForm.ownsModeInput(session)) return slot + modeStatus("LightForm", LightForm.modeName(held));
        CoreAbility selected = bp.getBoundAbility();
        if (selected == null) return slot + UiColors.MUTED + "unbound";
        String reason = restriction(player, bp, selected, null);
        return slot + selected.getElement().getColor() + selected.getName() + (reason == null ? "" : UiColors.DOT + UiColors.WARNING + reason);
    }

    // Only feedback explicitly requested by this player, tied to a recent ordinary input.
    public static void castInput(Player player) {
        castInput(player, false);
    }

    public static void castInput(Player player, boolean sneak) {
        Feedback state = FEEDBACK.get(player.getUniqueId());
        if (state == null) return;
        state.pending = null;
        if (!player.hasPermission("bending.command.status") || !player.isOnline()
                || state.nextMessage > System.currentTimeMillis() || mode(player)) return;
        BendingPlayer bp = BendingPlayer.getBendingPlayer(player);
        CoreAbility ability = bp == null ? null : bp.getBoundAbility();
        if (ability == null || ability instanceof PassiveAbility || ability.isHiddenAbility()) return;
        String name = ability.getName();
        CoreAbility active = CoreAbility.getAbility(player, ability.getClass());
        String action = actionKey(player, name, sneak, active);
        long actionEnd = action == null ? -1 : bp.getCooldown(action);
        long primaryEnd = bp.getCooldown(name);
        long now = System.currentTimeMillis();
        if (active != null && actionEnd <= now && primaryEnd <= now) return;
        Attempt attempt = new Attempt(player, bp, ability);
        state.pending = attempt;
        String reason = active == null ? restriction(player, bp, ability, sneak) : null;
        org.bukkit.Bukkit.getScheduler().runTaskLater(com.projectsevenhavens.ProjectSevenHavens.plugin, () -> {
            if (state != FEEDBACK.get(player.getUniqueId()) || state.pending != attempt) return;
            state.pending = null;
            if (!attempt.current(player) || !attempt.stillSelected(player) || mode(player)
                    || CoreAbility.getAbility(player, ability.getClass()) != active) return;
            String message;
            String blocked = name + UiColors.DOT + UiColors.WARNING;
            if (attempt.denial == Denial.CANCELLED) message = blocked + "cast cancelled";
            else if (attempt.denial == Denial.PROTECTED) message = blocked + "protected here";
            else if (attempt.denial == Denial.UNAVAILABLE) message = blocked + unavailable(player, name);
            else if (attempt.denial == Denial.COOLDOWN) message = cooldownMessage(bp, name, primaryEnd);
            else if (reason != null && reason.equals(restriction(player, bp, ability, sneak))) message = blocked + reason;
            else if (action != null && actionEnd > now && action.equals(actionKey(player, name, sneak, active)))
                message = cooldownMessage(bp, action, actionEnd);
            else return;
            sendFeedback(player, state, ability.getElement().getColor(), message);
        }, actionEnd > now ? 1L : 2L);
    }

    private static void sendFeedback(Player player, Feedback state, ChatColor color, String message) {
        long now = System.currentTimeMillis();
        if (message == null || state != FEEDBACK.get(player.getUniqueId()) || state.pending != null || state.nextMessage > now) return;
        state.nextMessage = now + 1500L;
        player.sendMessage(color + message);
    }

    /** Round upward so an unexpired short timer never reads as 0.0 seconds. */
    public static String cooldownSeconds(long millis) {
        return String.format(java.util.Locale.ROOT, "%.1f", Math.ceil(millis / 100.0) / 10.0);
    }

    private static String cooldownMessage(BendingPlayer profile, String key, long observedEnd) {
        long remaining = observedEnd - System.currentTimeMillis();
        if (remaining <= 0 || profile.getCooldown(key) != observedEnd) return null;
        return BendingBoard.cooldownLabel(key) + UiColors.WARNING + " on cooldown (" + cooldownSeconds(remaining) + "s)";
    }

    // Only the matching input may consume a synchronous gate. Maintenance checks on a later tick
    // must not explain a different cast, even if they refer to the same ability.
    private static void denied(Player player, CoreAbility ability, Denial reason) {
        if (player == null || ability instanceof PassiveAbility) return;
        Feedback state = FEEDBACK.get(player.getUniqueId());
        Attempt attempt = state == null ? null : state.pending;
        if (attempt == null || !attempt.matches(player, ability) || attempt.tick != CoreAbility.getCurrentTick()) return;
        if (attempt.denial == null || reason == Denial.CANCELLED) attempt.denial = reason;
    }

    public static void castProtected(Player player, CoreAbility ability) {
        denied(player, ability, Denial.PROTECTED);
    }

    public static void castOnCooldown(Player player, CoreAbility ability) {
        denied(player, ability, Denial.COOLDOWN);
    }

    public static void castUnavailable(Player player, CoreAbility ability) {
        denied(player, ability, Denial.UNAVAILABLE);
    }

    public static void castCancelled(CoreAbility ability) {
        denied(ability.getPlayer(), ability, Denial.CANCELLED);
    }

    public static void castStarted(CoreAbility ability) {
        if (ability instanceof PassiveAbility || ability.getPlayer() == null) return;
        Player player = ability.getPlayer();
        Feedback state = FEEDBACK.get(player.getUniqueId());
        Attempt attempt = state == null ? null : state.pending;
        if (attempt == null || !attempt.matches(player, ability)) return;
        state.pending = null;
        if (ability.isHiddenAbility() || !attempt.current(player)
                || !attempt.stillSelected(player) && !MultiAbilityManager.hasMultiAbilityBound(player, ability.getName())) return;
        sendFeedback(player, state, ability.getElement().getColor(), ability.getName() + UiColors.DOT + UiColors.POSITIVE + "started");
    }

    /** One visible blank row in player chat. A zero-length component can be discarded. */
    public static void sectionBreak(CommandSender sender) {
        if (sender instanceof Player) sender.sendMessage(" ");
    }

    public static ChatColor brandColor() {
        try {
            return ChatColor.of(ConfigManager.languageConfig.get().getString("Chat.Branding.Color", "#FFD477"));
        } catch (IllegalArgumentException ex) {
            return UiColors.TITLE;
        }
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
        ChatColor color = brandColor();

        final String start = color(ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Prefix", ""));
        final String main = color(ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Main", "Project Seven Havens"));
        final String end = color(ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Suffix", " \u00BB "));
        final String prefix = color + start + main + end;
        if (!(receiver instanceof Player)) {
            receiver.sendMessage(prefix + message.toLegacyText());
        } else {
            final TextComponent prefixComponent = new TextComponent(TextComponent.fromLegacyText(prefix));
            final String hover = multiline(color + ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Hover", "Project Seven Havens bending."));
            final String click = ConfigManager.languageConfig.get().getString("Chat.Branding.ChatPrefix.Click", "");
            if (!hover.equals(""))
                prefixComponent.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(hover)));
            if (!click.isBlank()) {
                ClickEvent.Action action = ClickEvent.Action.RUN_COMMAND;
                if (click.toLowerCase().startsWith("http://") || click.toLowerCase().startsWith("https://") || click.toLowerCase().startsWith("www.")) {
                    action = ClickEvent.Action.OPEN_URL;
                }
                prefixComponent.setClickEvent(new ClickEvent(action, click));
            }
            final TextComponent messageComponent = new TextComponent(message);
            messageComponent.setColor(UiColors.TEXT);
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
        if (string == null) return "";
        string = string.replace("\\n", "\n");
        if (string.indexOf('#') >= 0) string = HEX_CODE.matcher(string)
                .replaceAll("\u00A7x\u00A7$1\u00A7$2\u00A7$3\u00A7$4\u00A7$5\u00A7$6");
        return string.indexOf('&') < 0 ? string : ChatColor.translateAlternateColorCodes('&', string);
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
