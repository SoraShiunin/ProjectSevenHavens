package com.projectsevenhavens.command;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
            if (BloodRules.menu_review_valid(confirming, previous != null && previous.change().equals(change),
                    now, previous == null ? now : previous.created())) return true;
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
        var liveBranch182 = BloodGate.ElementEdits_change_branch1.observe(element == Element.GLOBAL);
        if (liveBranch182.probe == 2) liveBranch182 = liveBranch182.observe(permitted.getAsBoolean());
        if (liveBranch182.accept()) return false;
        final boolean revoke = action == PlayerChangeElementEvent.Result.PERMAREMOVE;
        final boolean remove = action == PlayerChangeElementEvent.Result.REMOVE || revoke;
        var liveBranch183 = BloodGate.ElementEdits_change_branch2.observe(profile.isPermaRemoved());
        if (liveBranch183.probe == 2) liveBranch183 = liveBranch183.observe(remove);
        if (liveBranch183.accept()) return false;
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

        // Preserve object identity, order, and multi-parent relationships across veto callbacks.
        boolean childEdit = element instanceof SubElement;
        List<Element> requested = remove && element == null ? List.of()
                : !remove && element == Element.AVATAR ? AVATAR : List.of(element);
        int[] existing = new int[requested.size()], links = new int[previousSubs.size()];
        for (int i = 0; i < existing.length; i++) {
            existing[i] = (childEdit ? previousSubs : previous).indexOf(requested.get(i));
        }
        var liveBranch184 = BloodGate.ElementEdits_change_branch3.observe(remove);
        if (liveBranch184.probe == 2) liveBranch184 = liveBranch184.observe(childEdit);
        if (liveBranch184.probe == 3) liveBranch184 = liveBranch184.observe(element != null);
        if (liveBranch184.accept()) {
            for (int i = 0; i < links.length; i++) {
                SubElement candidate = previousSubs.get(i);
                if (!candidate.childOf(element)) continue;
                links[i] = 1;
                for (int p = 0; p < previous.size(); p++) {
                    if (p != existing[0] && candidate.childOf(previous.get(p))) {
                        links[i] = 2;
                        break;
                    }
                }
            }
        }
        int[] keep = new int[previous.size() + previousSubs.size()], append = new int[requested.size()];
        boolean grantChildren = BloodRules.chat_elements(remove, action == PlayerChangeElementEvent.Result.CHOOSE,
                childEdit, existing, links, keep, append);
        List<Element> parents = new ArrayList<>();
        List<SubElement> children = new ArrayList<>();
        for (int i = 0; i < previous.size(); i++) if (keep[i] != 0) parents.add(previous.get(i));
        for (int i = 0; i < previousSubs.size(); i++) if (keep[previous.size() + i] != 0) children.add(previousSubs.get(i));
        for (int i = 0; i < append.length; i++) {
            if (append[i] == 1) parents.add(requested.get(i));
            if (append[i] == 2) children.add((SubElement) requested.get(i));
        }
        if (grantChildren) {
            if (profile instanceof BendingPlayer online) {
                for (Element parent : requested) {
                    for (SubElement child : Element.getSubElements(parent)) {
                        var liveBranch185 = BloodGate.ElementEdits_change_branch4.observe(children.contains(child));
                        if (liveBranch185.probe == 2) liveBranch185 = liveBranch185.observe(online.hasSubElementPermission(child));
                        if (liveBranch185.accept()) continue;
                        var grant = new PlayerChangeSubElementEvent(sender, profile.getPlayer(), child,
                                PlayerChangeSubElementEvent.Result.valueOf(action.name()));
                        Bukkit.getPluginManager().callEvent(grant);
                        if (!current.getAsBoolean()) return false;
                        var liveBranch186 = BloodGate.ElementEdits_change_branch5.observe(grant.isCancelled());
                        if (liveBranch186.probe == 2) liveBranch186 = liveBranch186.observe(online.hasSubElementPermission(child));
                        if (liveBranch186.accept()) children.add(child);
                    }
                }
            }
        }
        if (!current.getAsBoolean()) return false;
        // A veto must leave the temporary bar in place. Apply a successful edit to the underlying profile.
        if (profile instanceof BendingPlayer active && active.spiritSwitch().active()) {
            active.spiritSwitch().restore();
            var liveBranch187 = BloodGate.ElementEdits_change_branch6.observe(permitted.getAsBoolean());
            if (liveBranch187.probe == 2) liveBranch187 = liveBranch187.observe(active.spiritSwitch().active());
            if (liveBranch187.probe == 3) liveBranch187 = liveBranch187.observe(profile.isPermaRemoved() != removed);
            if (liveBranch187.probe == 4) liveBranch187 = liveBranch187.observe(previous.equals(profile.getElements()));
            if (liveBranch187.probe == 5) liveBranch187 = liveBranch187.observe(previousSubs.equals(profile.getSubElements()));
            if (liveBranch187.accept()) return false;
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
        if (profile instanceof BendingPlayer active) {
            var liveBranch188 = BloodGate.ElementEdits_change_branch7.observe(remove);
            if (liveBranch188.probe == 2) liveBranch188 = liveBranch188.observe(action == PlayerChangeElementEvent.Result.CHOOSE);
            if (liveBranch188.accept()) {
            active.removeUnusableAbilities();
        }
        }
        return true;
    }
}
