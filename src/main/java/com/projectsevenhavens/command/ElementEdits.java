package com.projectsevenhavens.command;

import com.projectsevenhavens.util.UiColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.event.Cancellable;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.Element.SubElement;
import com.projectsevenhavens.OfflineBendingPlayer;
import com.projectsevenhavens.event.PlayerChangeElementEvent;
import com.projectsevenhavens.event.PlayerChangeSubElementEvent;

/** Stage permanent element changes before touching the live profile. A listener can veto, reload or reenter. */
final class ElementEdits {
    private ElementEdits() {}

    static final List<Element> AVATAR = List.of(Element.AIR, Element.EARTH, Element.FIRE, Element.WATER);

    /** One pending chat review per sender and command. Reject changed recipients, grants or hotbars. */
    static final class Reviews {
        static final String FLAG = "--confirm";
        private record Change(String command, UUID target, List<Element> requested, List<Element> existing,
                              List<SubElement> children, Map<Integer, String> binds) {}
        private record Pending(Change change, long created) {}
        private final Map<CommandSender, Pending> pending = new WeakHashMap<>();

        boolean confirmed(CommandSender sender, OfflineBendingPlayer profile, String command,
                          List<Element> requested, boolean confirming, String summary) {
            var change = new Change(command, profile.getUUID(), List.copyOf(requested), profile.savedElements(),
                    List.copyOf(profile.getSubElements()), profile.savedBinds());
            var previous = pending.remove(sender);
            long now = System.nanoTime();
            if (confirming && previous != null && previous.change().equals(change)
                    && now - previous.created() < 30_000_000_000L) return true;
            pending.put(sender, new Pending(change, now));
            sender.sendMessage(UiColors.WARNING + summary);
            String confirmation = command + " " + FLAG;
            var link = new net.md_5.bungee.api.chat.TextComponent("Confirm within 30 seconds with " + confirmation);
            link.setColor(UiColors.LINK);
            link.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(
                    net.md_5.bungee.api.chat.ClickEvent.Action.SUGGEST_COMMAND, confirmation));
            sender.spigot().sendMessage(link);
            return false;
        }
    }

    static boolean change(CommandSender sender, OfflineBendingPlayer profile, Element element,
                          PlayerChangeElementEvent.Result action, BooleanSupplier permitted) {
        if (element == Element.GLOBAL || !permitted.getAsBoolean()) return false;
        final boolean revoke = action == PlayerChangeElementEvent.Result.PERMAREMOVE;
        final boolean remove = action == PlayerChangeElementEvent.Result.REMOVE || revoke;
        if (profile.isPermaRemoved() && !remove) return false;
        final List<Element> previous = profile.savedElements();
        final List<Element> view = profile.getElements();
        final List<SubElement> previousSubs = List.copyOf(profile.getSubElements());
        final boolean removed = profile.isPermaRemoved();
        BooleanSupplier current = () -> permitted.getAsBoolean()
                && profile.isPermaRemoved() == removed && view == profile.getElements()
                && previous.equals(profile.savedElements()) && previousSubs.equals(profile.getSubElements());
        final var parentEvent = element instanceof SubElement child
                ? new PlayerChangeSubElementEvent(sender, profile.getPlayer(), child, PlayerChangeSubElementEvent.Result.valueOf(action.name()))
                : new PlayerChangeElementEvent(sender, profile.getPlayer(), element, action);
        Bukkit.getPluginManager().callEvent(parentEvent);
        if (((Cancellable) parentEvent).isCancelled() || !current.getAsBoolean()) return false;

        List<Element> parents = new ArrayList<>(previous);
        List<SubElement> children = new ArrayList<>(previousSubs);
        if (element instanceof SubElement child) {
            if (remove) children.remove(child);
            else if (!children.contains(child)) children.add(child);
        } else if (remove) {
            if (element == null) {
                parents.clear();
                children.clear();
            } else {
                parents.remove(element);
                children.removeIf(child -> child.childOf(element) && parents.stream().noneMatch(child::childOf));
            }
        } else {
            if (action == PlayerChangeElementEvent.Result.CHOOSE) {
                parents.clear();
                children.clear();
            }
            List<Element> requested = element == Element.AVATAR ? AVATAR : List.of(element);
            for (Element parent : requested) if (!parents.contains(parent)) parents.add(parent);
            if (profile instanceof BendingPlayer online) {
                for (Element parent : requested) {
                    for (SubElement child : Element.getSubElements(parent)) {
                        if (children.contains(child) || !online.hasSubElementPermission(child)) continue;
                        var grant = new PlayerChangeSubElementEvent(sender, profile.getPlayer(), child,
                                PlayerChangeSubElementEvent.Result.valueOf(action.name()));
                        Bukkit.getPluginManager().callEvent(grant);
                        if (!current.getAsBoolean()) return false;
                        if (!grant.isCancelled() && online.hasSubElementPermission(child)) children.add(child);
                    }
                }
            }
        }
        if (!current.getAsBoolean()) return false;
        // A veto must leave the temporary bar in place. Apply a successful edit to the underlying profile.
        if (profile instanceof BendingPlayer active && active.spiritSwitch().active()) {
            active.spiritSwitch().restore();
            if (!permitted.getAsBoolean() || active.spiritSwitch().active() || profile.isPermaRemoved() != removed
                    || !previous.equals(profile.getElements()) || !previousSubs.equals(profile.getSubElements())) return false;
        }
        if (revoke) {
            profile.revokePermanentBending();
        } else {
            profile.getElements().clear();
            profile.getElements().addAll(parents);
            profile.getSubElements().clear();
            profile.getSubElements().addAll(children);
            profile.saveElementAccess();
        }
        if (profile instanceof BendingPlayer active && (remove || action == PlayerChangeElementEvent.Result.CHOOSE)) {
            active.removeUnusableAbilities();
        }
        return true;
    }
}
