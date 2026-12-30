package com.projectsevenhavens.ability.util;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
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
            return run(this, VALIDATE, false, false);
        }
    }

    private static final Map<UUID, Pair> participants = new HashMap<>();

    private static final int VALIDATE = 0, RESERVE = 1, LINKED = 2, EXPIRE = 3, OPT_OUT = 4, RELEASE = 5,
            CANCEL = 6, SHUTDOWN = 7;

    private static final int TICK = 0, CLEAR = 1, DEPART = 2;

    // Lazy initialization keeps class discovery independent of plugin startup.
    // Only the branch tables are shared. Every cursor and handle stays local
    // because visibility and removal hooks may reenter this manager.
    private static final class Plans {
        static final int WIDTH = 40;
        static final int[] routes = new int[11 * 16 * WIDTH];
        static final int[] cycle = new int[30];
        static {
            if (!BloodRules.contract_routes(new int[WIDTH], routes, cycle))
                throw new IllegalStateException("Missing team reservation plan");
        }
    }

    private static boolean live(Player caster, Player partner, boolean solo) {
        return BloodRules.combo_team(solo, !solo && !caster.getUniqueId().equals(partner.getUniqueId()),
                caster.isOnline() && (solo || partner.isOnline()), caster.isDead() || !solo && partner.isDead(),
                solo || caster.getWorld() == partner.getWorld(),
                caster.getGameMode() == GameMode.SPECTATOR || !solo && partner.getGameMode() == GameMode.SPECTATOR);
    }

    public static boolean canSolo(Player player) {
        return resolvePartner(player, player, null, 0) != null;
    }

    public static boolean teammates(Player caster, Player partner) {
        return resolvePartner(caster, partner, null, 1) != null;
    }

    private static Player resolvePartner(Player caster, Player partner, UUID id, int request) {
        var decision73 = BloodGate.TeamComboManager_resolvePartner_decision1.observe(id != null);
        if (decision73.probe == 2) decision73 = decision73.observe(id.equals(caster.getUniqueId()));
        boolean same = decision73.accept();
        return execute(null, caster, partner, id, request + 8, id != null, same, false, false);
    }

    private static boolean run(Pair pair, int request, boolean owner, boolean passenger) {
        var policy = BloodGate.TeamComboManager_run;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> pair != null;
                case 2 -> execute(pair, pair.caster, pair.partner, null, request, pair.caster == pair.partner, owner, passenger, pair.owner instanceof CooperativeMove) != null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static Player execute(Pair pair, Player caster, Player partner, UUID id, int request,
                                  boolean same, boolean owner, boolean passenger, boolean cooperative) {
        int flags = (same ? 1 : 0) | (owner ? 2 : 0) | (passenger ? 4 : 0) | (cooperative ? 8 : 0);
        int[] plan = Plans.routes;
        int base = (request * 16 + flags) * Plans.WIDTH;
        int op = plan[base];
        while (op > 0) {
            boolean result = switch (op) {
                case 1 -> CastChecks.active(pair.owner);
                case 2 -> {
                    partner = caster;
                    yield TeamLinks.solo(caster);
                }
                case 3 -> TeamLinks.linked(caster, partner);
                case 4, 18 -> live(caster, partner, op == 18);
                case 5 -> caster.canSee(partner);
                case 6 -> partner.canSee(caster);
                case 7 -> BloodRules.chain_pair(0, participants.containsKey(caster.getUniqueId()),
                        participants.containsKey(partner.getUniqueId()));
                case 8 -> { participants.put(caster.getUniqueId(), pair); yield true; }
                case 9 -> { partner = Bukkit.getPlayer(id); yield true; }
                case 11, 12 -> participants.remove(caster.getUniqueId(), pair);
                case 13 -> { end(pair.owner); yield true; }
                case 14 -> pair.owner.isRemoved();
                case 15 -> { pair.owner.remove(); yield true; }
                case 16 -> { participants.put(partner.getUniqueId(), pair); yield true; }
                case 17 -> participants.remove(partner.getUniqueId(), pair);
                default -> throw new IllegalStateException("Invalid team reservation stage");
            };
            op = plan[base + op * 2 + (result ? 1 : 0)];
        }
        return op == -1 ? partner : null;
    }

    public static Player partner(Player caster) {
        return resolvePartner(caster, null, TeamLinks.partner(caster.getUniqueId()), 2);
    }

    public static boolean busy(Player player) {
        return participants.containsKey(player.getUniqueId());
    }

    /** Reserve both roles only when the two effects meet, or when Undertow reaches its rider. */
    public static boolean connect(CoreAbility owner, Player partner) {
        var gate121 = BloodGate.TeamComboManager_connect_gate1.observe(owner instanceof TeamComboAbility);
        if (gate121.probe == 2) gate121 = gate121.observe(partner == null);
        if (gate121.accept()) return false;
        return run(new Pair(owner, partner), RESERVE, false, false);
    }

    public static CooperativeMove recipe(Player player) {
        Pair pair = participants.get(player.getUniqueId());
        return pair != null && pair.owner instanceof CooperativeMove move ? move : null;
    }

    public static boolean linked(CoreAbility owner, Player partner) {
        Pair pair = participants.get(partner.getUniqueId());
        var decision74 = BloodGate.TeamComboManager_linked_decision1.observe(pair != null);
        if (decision74.probe == 2) decision74 = decision74.observe(run(pair, LINKED, pair.owner == owner, pair.partner == partner));
        return decision74.accept();
    }

    public static boolean optOut(Player player) {
        Pair pair = participants.get(player.getUniqueId());
        var decision75 = BloodGate.TeamComboManager_optOut_decision1.observe(pair != null);
        if (decision75.probe == 2) decision75 = decision75.observe(run(pair, OPT_OUT, false, pair.partner == player));
        return decision75.accept();
    }

    public static void leave(Player player) {
        maintain(DEPART, player);
    }

    public static void end(CoreAbility owner) {
        Pair pair = participants.get(owner.getPlayer().getUniqueId());
        if (pair != null) run(pair, RELEASE, pair.owner == owner, false);
    }

    private static void cancel(Pair pair) {
        run(pair, CANCEL, false, false);
    }

    public static void tick() {
        maintain(TICK, null);
    }

    public static void clear() {
        maintain(CLEAR, null);
    }

    private static void maintain(int request, Player player) {
        int[] plan = Plans.cycle;
        Iterator<Map.Entry<UUID, Pair>> entries = null;
        Iterator<Pair> pairs = null;
        Pair departing = null;
        int op = plan[request];
        while (op > 0) {
            boolean result = switch (op) {
                case 2 -> { TeamContact.tick(); yield true; }
                case 3 -> participants.isEmpty();
                case 4 -> { entries = new ArrayList<>(participants.entrySet()).iterator(); yield true; }
                case 5 -> entries.hasNext();
                case 6 -> {
                    var entry = entries.next();
                    Pair pair = entry.getValue();
                    yield run(pair, EXPIRE, entry.getKey().equals(pair.caster.getUniqueId()), false);
                }
                case 7 -> { TeamContact.clear(); yield true; }
                case 8 -> { pairs = new ArrayList<>(participants.values()).iterator(); yield true; }
                case 9 -> pairs.hasNext();
                case 10 -> {
                    Pair pair = pairs.next();
                    yield run(pair, SHUTDOWN, participants.get(pair.caster.getUniqueId()) == pair, false);
                }
                case 11 -> { participants.clear(); yield true; }
                case 12 -> { TeamContact.forget(player); yield true; }
                case 13 -> {
                    departing = participants.get(player.getUniqueId());
                    yield departing != null;
                }
                case 14 -> { cancel(departing); yield true; }
                default -> throw new IllegalStateException("Invalid team maintenance stage");
            };
            op = plan[op * 2 + (result ? 1 : 0)];
        }
    }
}
