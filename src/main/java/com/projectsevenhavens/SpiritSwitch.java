package com.projectsevenhavens;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.board.BendingBoardManager;
import com.projectsevenhavens.object.Preset;
import com.projectsevenhavens.spirit.SpiritElement;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A single online life. The saved elements and slots remain untouched until the recipient opts in. */
public final class SpiritSwitch {
    private final BendingPlayer profile;
    private State state;
    private boolean changing;

    private record State(List<Element> elements, Map<Integer, String> original, SpiritElement replacement) {}

    SpiritSwitch(BendingPlayer profile) {
        this.profile = profile;
    }

    public boolean active() { return state != null; }
    List<Element> elements() { return state.elements; }
    Map<Integer, String> original() { return state.original; }

    // A settings reload rebuilds profiles without ending the player's session.
    record Resume(boolean light, Map<Integer, String> slots) {}

    Resume snapshot() {
        return active() && !changing ? new Resume(state.replacement == SpiritElement.LIGHT, profile.savedBinds()) : null;
    }

    void resume(Resume saved) {
        if (!active()) apply(saved.light, saved.slots);
    }

    public boolean apply(boolean light) {
        return apply(light, null);
    }

    private boolean apply(boolean light, Map<Integer, String> resume) {
        Player player = profile.getPlayer();
        if (changing || !profile.ownsProfile() || player.isDead() || profile.isPermaRemoved()
                || MultiAbilityManager.hasMultiAbilityBound(player)) return false;
        SpiritElement from = light ? SpiritElement.DARK : SpiritElement.LIGHT;
        SpiritElement to = light ? SpiritElement.LIGHT : SpiritElement.DARK;
        if (!profile.getElements().contains(from)) return false;
        // An opposite cast undoes the switch. Never snapshot a temporary bar as the original.
        if (active()) {
            restore();
            player.sendMessage(UiColors.POSITIVE + "Your original Spirit and bindings have returned.");
            return true;
        }

        String name = light ? "lightspiritpurify" : "darkspiritcorrupt";
        var view = new ArrayList<>(profile.elements);
        int index = view.indexOf(from);
        if (view.contains(to)) view.remove(index);
        else view.set(index, to);
        var pending = new State(view, profile.savedBinds(), to);
        changing = true;
        state = pending;
        boolean applied = false;
        try {
            boolean cleared = resume != null && resume.isEmpty();
            var slots = resume == null ? Map.<Integer, String>of() : usable(resume, null);
            if (!cleared && slots.isEmpty()) slots = loadout(player, name, to);
            if ((!cleared && slots.isEmpty()) || state != pending || !profile.ownsProfile() || player.isDead()
                    || profile.isPermaRemoved() || MultiAbilityManager.hasMultiAbilityBound(player)
                    || !profile.savedBinds().equals(pending.original)) return false;
            profile.applySavedBinds(slots);
            refresh();
            if (state != pending || !profile.ownsProfile() || player.isDead()) return false;
            applied = true;
            if (resume == null) player.sendMessage(UiColors.TEXT + "You are a " + to.getColor() + to.getName()
                    + UiColors.WARNING + " until death or logout. " + UiColors.TEXT + "Use " + UiColors.LINK
                    + "/b spirit keep" + UiColors.TEXT + " to make this Spirit and your current bindings permanent.");
            return true;
        } finally {
            try {
                if (!applied && state == pending) restore();
            } finally { changing = false; }
        }
    }

    private Map<Integer, String> loadout(Player player, String name, SpiritElement to) {
        // Keep the player's chosen slots, including gaps. A missing or unusable preset falls back as a unit.
        if (Preset.ready(player) && Preset.withinLimit(player, name)) {
            var personal = Preset.getPresetContents(player, name);
            if (personal != null) {
                var valid = usable(personal, to);
                if (!valid.isEmpty()) return valid;
            }
        }
        var preset = Preset.externalPresets.get(name);
        if (preset != null) {
            var server = new HashMap<Integer, String>();
            for (int i = 0; i < Math.min(preset.size(), 9); i++) server.put(i + 1, preset.get(i));
            var valid = usable(server, to);
            if (!valid.isEmpty()) return valid;
        }
        // A server can disable individual abilities or the whole preset. Never strand a player with an empty bar.
        var fallback = new HashMap<Integer, String>();
        CoreAbility.getAbilities().stream().filter(move -> Preset.selectable(move) && move.getElement() == to)
                .sorted(java.util.Comparator.comparing(CoreAbility::getName))
                .filter(profile::canBindPreview).limit(9)
                .forEach(move -> fallback.put(fallback.size() + 1, move.getName()));
        return fallback;
    }

    private Map<Integer, String> usable(Map<Integer, String> preset, SpiritElement to) {
        var result = new HashMap<Integer, String>();
        boolean matching = to == null;
        for (int i = 1; i <= 9; i++) {
            String name = preset.get(i);
            if (name == null || name.isBlank() || "null".equalsIgnoreCase(name)) continue;
            CoreAbility move = CoreAbility.getAbility(name);
            if (!Preset.selectable(move) || !profile.canBindPreview(move)) continue;
            if (move.getElement() == to) matching = true;
            result.put(i, move.getName());
        }
        return matching ? result : Map.of();
    }

    /** Called only by the recipient's explicit command. Save the element and all nine slots together. */
    public boolean keep() {
        if (changing || !active() || !profile.ownsProfile() || profile.isPermaRemoved()
                || profile.getPlayer().isDead() || !state.elements.contains(state.replacement)) return false;
        profile.elements.clear();
        profile.elements.addAll(state.elements);
        profile.persistSlots(profile.savedBinds(), true);
        state = null;
        return true;
    }

    public void restore() {
        if (!active()) return;
        var before = state.original;
        state = null;
        boolean busy = changing;
        changing = true;
        try {
            profile.applySavedBinds(before);
            refresh();
        } finally {
            changing = busy;
        }
    }

    private void refresh() {
        if (!profile.ownsProfile()) return;
        profile.stopUnusableCasts();
        if (!profile.ownsProfile()) return;
        profile.updateDisplayPrefix();
        if (!profile.getPlayer().isDead()) PassiveManager.registerPassives(profile.getPlayer());
        BendingBoardManager.updateAllSlots(profile.getPlayer());
    }
}
