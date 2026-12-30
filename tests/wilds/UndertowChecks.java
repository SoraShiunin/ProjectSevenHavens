package checks;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.waterbending.UndertowRescue;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Undertow is bound by the rescuer alone. The saved link outlives the ride reservation. */
final class UndertowChecks {
    private static final String NAME = "UndertowRescue";
    private final WildsCheck q;

    private UndertowChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var rescue = new UndertowChecks(q);
        rescue.refusal();
        rescue.obstruction();
        rescue.paired();
        rescue.solo();
    }

    private void bank(String group, boolean solo) {
        q.group("UndertowRescue " + group);
        // The loopback client reports its ground flag on the tick *after* a teleport
        // acknowledgement. Let both dry setup moves settle before submerging the rider.
        q.until("both setup positions grounded", 12, () -> q.one.isOnGround() && q.two.isOnGround());
        q.once("bind on a stone bank beside a deep source lane", () -> {
            q.bind(NAME);
            q.edit("Abilities.Water.UndertowRescue.Charge", 3);
            for (int x = 6; x <= 8; x++) for (int y = -2; y <= 0; y++)
                for (int z = 5; z <= 11; z++) q.put(q.b(x, y, z), Material.WATER);
            q.face(q.one, q.at(7.5, 1, 4.5), q.at(7.5, solo ? .89 : 1.15, 9.5));
            if (!solo) {
                // A Sneak refusal before reservation can also trigger the unrelated swim passive.
                q.permission(q.two, "bending.ability.FastSwim", false);
                q.face(q.two, q.at(7.5, .25, 9.5), null);
            }
        });
        q.waitTicks(2);
        q.until("rescuer grounded and rider afloat", 12, () -> q.one.isOnGround()
                && (solo || q.two.isInWater() && !q.two.isOnGround() && q.one.hasLineOfSight(q.two)));
    }

    private void debit(boolean paid) {
        double spent = Stamina.maximum() - Stamina.remaining(q.one);
        q.require(Math.abs(spent - (paid ? 28 : 0)) < .001 && q.bp(q.one).isOnCooldown(NAME) == paid,
                "caster spent " + spent + " cooldown=" + q.bp(q.one).isOnCooldown(NAME));
        q.require(Stamina.remaining(q.two) == Stamina.maximum() && !q.bp(q.two).isOnCooldown(NAME),
                "charged the second player");
    }

    private void free() {
        q.require(!TeamComboManager.busy(q.one) && !TeamComboManager.busy(q.two), "players reserved");
    }

    private void start() {
        q.sneak(q.one, true);
        var end = q.active(UndertowRescue.class).getLocation();
        q.require(end.getBlock().equals(q.b(7, 0, 5)), "lane missed the water beside the bank");
        free();
        debit(false);
    }

    private void refusal() {
        bank("consent", false);
        q.once("unlinked swimmer cannot be pulled", () -> {
            q.require(!TeamComboManager.teammates(q.one, q.two), "unexpected saved link");
            q.sneak(q.one, true);
            q.require(!q.live(NAME), "unlinked rescue started");
            free();
            debit(false);
            q.sneak(q.one, false);
        });
        q.once("pair and begin charging", () -> {
            q.require(TeamLinks.pair(q.one, q.two), "failed to save pair");
            start();
        });
        q.once("rider declines before foam arrives", () -> {
            q.active(UndertowRescue.class);
            q.sneak(q.two, true);
        });
        q.until("decline ends charge", 3, () -> !q.live(NAME));
        q.once("no payment or lost partnership", () -> {
            free();
            debit(false);
            q.require(TeamComboManager.teammates(q.one, q.two), "declining erased the link");
        });
    }

    private void obstruction() {
        bank("broken lane", false);
        q.once("start on an intact lane", () -> {
            q.require(TeamLinks.pair(q.one, q.two), "pair setup");
            start();
        });
        q.until("close the corridor while the foam travels", 7, () -> {
            if (q.active(UndertowRescue.class).getRunningTicks() <= 3) return false;
            free();
            q.put(q.b(7, 0, 7), Material.STONE);
            return true;
        });
        q.until("lane recheck aborts pickup", 3, () -> !q.live(NAME));
        q.once("no charge or pull through stone", () -> {
            free();
            debit(false);
            q.require(q.b(7, 0, 7).getType() == Material.STONE && Math.abs(q.two.getVelocity().getZ()) < .001,
                    "rescue changed the obstacle or moved the swimmer");
        });
    }

    private void paired() {
        bank("paired", false);
        q.once("only rescuer holds a binding", () -> {
            q.require(TeamLinks.pair(q.one, q.two) && q.bp(q.two).getAbilities().isEmpty(), "pair setup");
            start();
        });
        q.until("foam travels then picks up the linked rider", 16, () -> {
            if (!q.live(NAME)) {
                q.log("UNDERTOW early end tick=" + (q.elapsed + 1) + " held=" + q.one.isSneaking()
                        + " grounded=" + q.one.isOnGround() + " pitch=" + q.one.getLocation().getPitch()
                        + " wet=" + q.two.isInWater() + " riderGround=" + q.two.isOnGround()
                        + " sight=" + q.one.hasLineOfSight(q.two) + " paired=" + TeamComboManager.teammates(q.one, q.two)
                        + " lane=" + q.b(7, 0, 7).getType());
            }
            var cast = q.active(UndertowRescue.class);
            if (!TeamComboManager.busy(q.one)) {
                free();
                debit(false);
                q.require(Math.abs(q.two.getVelocity().getZ()) < .001, "pulled before pickup");
                return false;
            }
            q.require(cast.getRunningTicks() > 3 && TeamComboManager.busy(q.two)
                    && TeamComboManager.linked(cast, q.two), "early pickup or incomplete reservation");
            debit(true);
            return true;
        });
        pull(q.two);
        q.once("swimmer sneaks out of a paid ride", () -> q.sneak(q.two, true));
        ended(false);
    }

    private void solo() {
        bank("solo", true);
        q.once("operator marks open water", () -> {
            q.require(TeamLinks.enableSolo(q.one) && TeamComboManager.canSolo(q.one), "solo setup");
            q.require(q.b(7, 0, 9).equals(BlockSource.aimed(q.one, 7)), "wrong water mark");
            start();
        });
        q.until("reserve only the operator without payment", 16, () -> {
            var cast = q.active(UndertowRescue.class);
            debit(false);
            q.require(!TeamComboManager.busy(q.two), "solo reserved a bystander");
            return TeamComboManager.linked(cast, q.one);
        });
        q.once("release and swim beside the foam", () -> {
            q.sneak(q.one, false);
            q.face(q.one, q.at(8.5, .25, 7.5), null);
        });
        q.until("swimmer afloat outside the lane", 8, () -> q.one.isInWater() && !q.one.isOnGround());
        q.once("no pickup until crossing into the lane midway", () -> {
            q.require(TeamComboManager.linked(q.active(UndertowRescue.class), q.one), "lost solo offer");
            debit(false);
            q.face(q.one, q.at(7.5, .25, 7.5), null);
        });
        q.until("midway pickup starts recovery", 5, () -> q.bp(q.one).isOnCooldown(NAME));
        pull(q.one);
        q.once("solo rider sneaks to cancel", () -> q.sneak(q.one, true));
        ended(true);
    }

    private void pull(Player rider) {
        q.until("shoreward impulse only on the rider", 5, () -> {
            q.require(TeamComboManager.linked(q.active(UndertowRescue.class), rider), "lost paid ride");
            debit(true);
            Player other = rider == q.one ? q.two : q.one;
            q.require(Math.abs(other.getVelocity().getZ()) < .001 && q.one.getHealth() == 20
                    && q.two.getHealth() == 20, "rescue pulled the wrong player or caused damage");
            var motion = rider.getVelocity();
            return motion.getZ() < -.05 && Math.abs(motion.getX()) < .001;
        });
    }

    private void ended(boolean solo) {
        q.until("opt out ends the ride", 3, () -> !q.live(NAME));
        q.once("release reservations only and preserve the water", () -> {
            free();
            debit(true);
            q.require(solo ? TeamComboManager.canSolo(q.one) : TeamComboManager.teammates(q.one, q.two),
                    "ride cancellation erased saved membership");
            for (int z = 5; z <= 9; z++)
                q.require(q.b(7, 0, z).getType() == Material.WATER, "lost lane water at " + z);
        });
    }
}
