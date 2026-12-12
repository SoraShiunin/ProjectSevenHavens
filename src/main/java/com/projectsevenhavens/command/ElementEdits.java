package com.projectsevenhavens.command;

import java.util.ArrayList;
import java.util.List;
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

    static boolean change(CommandSender sender, OfflineBendingPlayer profile, Element element,
                          PlayerChangeElementEvent.Result action, BooleanSupplier permitted) {
        if (element == Element.GLOBAL || !permitted.getAsBoolean()) return false;
        final boolean revoke = action == PlayerChangeElementEvent.Result.PERMAREMOVE;
        final boolean remove = action == PlayerChangeElementEvent.Result.REMOVE || revoke;
        if (profile.isPermaRemoved() && !remove) return false;
        final List<Element> previous = List.copyOf(profile.getElements());
        final List<SubElement> previousSubs = List.copyOf(profile.getSubElements());
        final boolean removed = profile.isPermaRemoved();
        BooleanSupplier current = () -> permitted.getAsBoolean() && profile.isPermaRemoved() == removed
                && previous.equals(profile.getElements()) && previousSubs.equals(profile.getSubElements());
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
