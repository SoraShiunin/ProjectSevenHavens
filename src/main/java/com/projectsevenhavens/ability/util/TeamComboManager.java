package com.projectsevenhavens.ability.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.TeamComboAbility;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.team.CooperativeMove;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.team.TeamContact;

/** Temporary reservations for one cast per pair. Only explicit commands change the saved link. */
public final class TeamComboManager {
    private TeamComboManager() {}

    private static final class Pair {
        final CoreAbility owner;
        final Player caster, partner;

        Pair(CoreAbility owner, Player partner) {
            this.owner = owner;
            this.caster = owner.getPlayer();
            this.partner = partner;
        }

        boolean valid() {
            return CastChecks.active(owner)
                    && (caster == partner ? canSolo(caster) : teammates(caster, partner));
        }
    }

    private static final Map<UUID, Pair> participants = new HashMap<>();

    public static boolean canSolo(Player player) {
        return TeamLinks.solo(player) && player.isOnline() && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR;
    }

    public static boolean teammates(Player caster, Player partner) {
        return TeamLinks.linked(caster, partner) && !caster.getUniqueId().equals(partner.getUniqueId())
                && caster.isOnline() && partner.isOnline() && !caster.isDead() && !partner.isDead()
                && caster.getWorld() == partner.getWorld() && caster.getGameMode() != GameMode.SPECTATOR
                && partner.getGameMode() != GameMode.SPECTATOR && caster.canSee(partner) && partner.canSee(caster);
    }

    public static Player partner(Player caster) {
        UUID id = TeamLinks.partner(caster.getUniqueId());
        if (id == null) return null;
        if (id.equals(caster.getUniqueId())) return canSolo(caster) ? caster : null;
        Player other = Bukkit.getPlayer(id);
        return teammates(caster, other) ? other : null;
    }

    public static boolean busy(Player player) {
        return participants.containsKey(player.getUniqueId());
    }

    /** Reserve both roles only when the two effects meet, or when Undertow reaches its rider. */
    public static boolean connect(CoreAbility owner, Player partner) {
        if (!(owner instanceof TeamComboAbility) || partner == null) return false;
        Pair pair = new Pair(owner, partner);
        if (!pair.valid() || participants.containsKey(pair.caster.getUniqueId())
                || participants.containsKey(partner.getUniqueId())) return false;
        participants.put(pair.caster.getUniqueId(), pair);
        participants.put(partner.getUniqueId(), pair);
        return true;
    }

    public static CooperativeMove recipe(Player player) {
        Pair pair = participants.get(player.getUniqueId());
        return pair != null && pair.owner instanceof CooperativeMove move ? move : null;
    }

    public static boolean linked(CoreAbility owner, Player partner) {
        Pair pair = participants.get(partner.getUniqueId());
        return pair != null && pair.owner == owner && pair.partner == partner && pair.valid();
    }

    public static boolean optOut(Player player) {
        Pair pair = participants.get(player.getUniqueId());
        if (pair == null || pair.partner != player && !(pair.owner instanceof CooperativeMove)) return false;
        cancel(pair);
        return true;
    }

    public static void leave(Player player) {
        TeamContact.forget(player);
        Pair pair = participants.get(player.getUniqueId());
        if (pair != null) cancel(pair);
    }

    public static void end(CoreAbility owner) {
        Pair pair = participants.get(owner.getPlayer().getUniqueId());
        if (pair != null && pair.owner == owner) {
            participants.remove(pair.caster.getUniqueId(), pair);
            if (pair.partner != pair.caster) participants.remove(pair.partner.getUniqueId(), pair);
        }
    }

    private static void cancel(Pair pair) {
        end(pair.owner);
        if (!pair.owner.isRemoved()) pair.owner.remove();
    }

    public static void tick() {
        TeamContact.tick();
        if (participants.isEmpty()) return;
        for (var entry : new ArrayList<>(participants.entrySet())) {
            Pair pair = entry.getValue();
            if (entry.getKey().equals(pair.caster.getUniqueId()) && !pair.valid()) cancel(pair);
        }
    }

    public static void clear() {
        TeamContact.clear();
        for (Pair pair : new ArrayList<>(participants.values())) {
            if (participants.get(pair.caster.getUniqueId()) == pair) cancel(pair);
        }
        participants.clear();
    }
}
