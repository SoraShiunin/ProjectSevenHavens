package com.projectsevenhavens;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
        if (!permitsSwitch(0, null, player)) return false;
        SpiritElement from = light ? SpiritElement.DARK : SpiritElement.LIGHT;
        int action = BloodRules.players_spirit_action(profile.getElements().contains(from), state != null, light);
        if (action == 0) return false;
        // An opposite cast undoes the switch. Never snapshot a temporary bar as the original.
        if (action == 1) {
            restore();
            player.sendMessage(UiColors.POSITIVE + "Your original Spirit and bindings have returned.");
            return true;
        }

        SpiritElement to = action == 2 ? SpiritElement.LIGHT : SpiritElement.DARK;
        String name = action == 2 ? "lightspiritpurify" : "darkspiritcorrupt";
        var view = new ArrayList<>(profile.elements);
        int index = view.indexOf(from);
        if (view.contains(to)) view.remove(index);
        else view.set(index, to);
        var pending = new State(view, profile.savedBinds(), to);
        changing = true;
        state = pending;
        boolean applied = false;
        try {
            var slots = resume == null ? loadout(player, name, to) : resolveLoadout(player, name, to, resume);
            var gate50 = BloodGate.SpiritSwitch_apply_gate1.observe(slots == null);
            if (gate50.probe == 2) gate50 = gate50.observe(permitsSwitch(1, pending, player));
            if (gate50.accept()) return false;
            profile.applySavedBinds(slots);
            refresh();
            if (!permitsSwitch(2, pending, player)) return false;
            applied = true;
            if (resume == null) player.sendMessage(UiColors.TEXT + "You are a " + to.getColor() + to.getName()
                    + UiColors.WARNING + " until death or logout. " + UiColors.TEXT + "Use " + UiColors.LINK
                    + "/b spirit keep" + UiColors.TEXT + " to make this Spirit and your current bindings permanent.");
            return true;
        } finally {
            try {
                var effectGate4 = BloodGate.SpiritSwitch_apply_effect1.observe(applied);
                if (effectGate4.probe == 2) effectGate4 = effectGate4.observe(state == pending);
                if (effectGate4.accept()) restore();
            } finally { changing = false; }
        }
    }

    private boolean permitsSwitch(int phase, State pending, Player player) {
        long plan = BloodRules.people_spirit_gate(phase, changing, state != null, state == pending);
        if (plan == 0) return false;
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_OWNS_PROFILE -> { if (!profile.ownsProfile()) return false; }
                case BloodRules.PEOPLE_OP_ALIVE -> { if ((player == null ? profile.getPlayer() : player).isDead()) return false; }
                case BloodRules.PEOPLE_OP_ACCESS -> { if (profile.isPermaRemoved()) return false; }
                case BloodRules.PEOPLE_OP_NORMAL_BAR -> { if (MultiAbilityManager.hasMultiAbilityBound(player)) return false; }
                case BloodRules.PEOPLE_OP_ORIGINAL_BAR -> { if (!profile.savedBinds().equals(pending.original)) return false; }
                case BloodRules.PEOPLE_OP_REPLACEMENT -> { if (!state.elements.contains(state.replacement)) return false; }
                default -> throw new IllegalStateException("Unknown Blood Spirit gate");
            }
        }
        return true;
    }

    private Map<Integer, String> loadout(Player player, String name, SpiritElement to) {
        return resolveLoadout(player, name, to, null);
    }

    private Map<Integer, String> resolveLoadout(Player player, String name, SpiritElement to, Map<Integer, String> resume) {
        long plan = BloodRules.people_spirit_loadout(resume != null, resume != null && resume.isEmpty());
        for (; plan != 0; plan >>>= 4) {
            Map<Integer, String> slots;
            switch ((int) (plan & 15)) {
                case BloodRules.PEOPLE_OP_EMPTY -> { return usable(resume, null); }
                case BloodRules.PEOPLE_OP_RESUME -> slots = usable(resume, null);
                case BloodRules.PEOPLE_OP_PERSONAL -> {
                    var gate51 = BloodGate.SpiritSwitch_permitsSwitch_gate1.observe(Preset.ready(player));
                    if (gate51.probe == 2) gate51 = gate51.observe(Preset.withinLimit(player, name));
                    if (gate51.accept()) continue;
                    var personal = Preset.getPresetContents(player, name);
                    if (personal == null) continue;
                    slots = usable(personal, to);
                }
                case BloodRules.PEOPLE_OP_SERVER -> {
                    var preset = Preset.externalPresets.get(name);
                    if (preset == null) continue;
                    var server = new HashMap<Integer, String>();
                    for (int i = 0; i < Math.min(preset.size(), 9); i++) server.put(i + 1, preset.get(i));
                    slots = usable(server, to);
                }
                case BloodRules.PEOPLE_OP_FALLBACK -> {
                    var fallback = new HashMap<Integer, String>();
                    CoreAbility.getAbilities().stream().filter(move -> Preset.selectable(move) && move.getElement() == to)
                            .sorted(java.util.Comparator.comparing(CoreAbility::getName))
                            .filter(profile::canBindPreview).limit(9)
                            .forEach(move -> fallback.put(fallback.size() + 1, move.getName()));
                    slots = fallback;
                }
                default -> throw new IllegalStateException("Unknown Blood Spirit loadout operation");
            }
            if (!slots.isEmpty()) return slots;
        }
        return null;
    }

    private Map<Integer, String> usable(Map<Integer, String> preset, SpiritElement to) {
        // Preserve the live read, permission and ability name order for each slot.
        int valid = 0;
        int matching = 0;
        String[] moves = new String[9];
        for (int i = 0; i < moves.length; i++) {
            String name = preset.get(i + 1);
            var gate52 = BloodGate.SpiritSwitch_permitsSwitch_gate2.observe(name == null);
            if (gate52.probe == 2) gate52 = gate52.observe(name.isBlank());
            if (gate52.probe == 3) gate52 = gate52.observe("null".equalsIgnoreCase(name));
            if (gate52.accept()) continue;
            CoreAbility move = CoreAbility.getAbility(name);
            var gate53 = BloodGate.SpiritSwitch_permitsSwitch_gate3.observe(Preset.selectable(move));
            if (gate53.probe == 2) gate53 = gate53.observe(profile.canBindPreview(move));
            if (gate53.accept()) continue;
            if (move.getElement() == to) matching |= 1 << i;
            moves[i] = move.getName();
            valid |= 1 << i;
        }
        int mask = BloodRules.people_spirit_slots(to == null, valid, matching);
        var result = new HashMap<Integer, String>();
        for (int i = 0; i < moves.length; i++) if ((mask & (1 << i)) != 0) result.put(i + 1, moves[i]);
        return result;
    }

    /** Called only by the recipient's explicit command. Save the element and all nine slots together. */
    public boolean keep() {
        if (!permitsSwitch(3, null, null)) return false;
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
