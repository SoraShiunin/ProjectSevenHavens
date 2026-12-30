package checks;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.Tornado;
import com.projectsevenhavens.configuration.ConfigManager;
import com.projectsevenhavens.team.AirNation;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;

/** Synchronous contact simulation inside ElementsCheck's reset two-player arena. */
final class TeamSimulation {
    private static final String COMPONENT = "Abilities.Tornado.Activation";
    private static final String COMBO = "Abilities.AirNation.Activation";

    private static void require(boolean value, String detail) {
        if (!value) throw new IllegalStateException("AirNation " + detail);
    }

    private static void balances(Player one, Player two, double a, double b, String phase) {
        double left = Stamina.remaining(one), right = Stamina.remaining(two);
        require(Math.abs(left - a) < 1e-6 && Math.abs(right - b) < 1e-6,
                phase + " expected " + a + "/" + b + " remaining, got " + left + "/" + right);
    }

    private static void released(Player one, Player two) {
        require(!TeamComboManager.busy(one) && !TeamComboManager.busy(two)
                && CoreAbility.getAbilities(AirNation.class).isEmpty(), "cast or reservation leaked");
        require(TeamComboManager.partner(one) == two && TeamComboManager.partner(two) == one,
                "ending a cast lost the saved link");
    }

    static void run(Player one, Player two) {
        var players = List.of(one, two);
        for (Player p : players) {
            require(TeamLinks.partner(p.getUniqueId()) == null && !TeamComboManager.busy(p)
                    && BendingPlayer.getBendingPlayer(p).getAbilities().isEmpty()
                    && !p.isSneaking() && !p.hasPermission("bending.stamina.bypass"), "unclean fixture");
        }
        var config = ConfigManager.staminaConfig.get();
        Object oldComponent = config.get(COMPONENT), oldCombo = config.get(COMBO);
        Location start = one.getLocation(), finish = two.getLocation();
        Location center = start.clone().add(2, 0, 4);
        var plugin = JavaPlugin.getPlugin(ElementsCheck.class);
        var firstPermission = one.addAttachment(plugin, "bending.ability.AirNation", true);
        var lastPermission = two.addAttachment(plugin, "bending.ability.AirNation", true);
        try {
            config.set(COMPONENT, 3.25);
            config.set(COMBO, 24.75);
            for (Player p : players) {
                var bp = BendingPlayer.getBendingPlayer(p);
                bp.getAbilities().put(bp.getCurrentSlot() + 1, "Tornado");
                p.setSneaking(true);
                require(p.teleport(p.getLocation().setDirection(center.toVector().subtract(p.getEyeLocation().toVector()))),
                        "could not aim Tornado");
            }
            double a = Stamina.remaining(one), b = Stamina.remaining(two);
            Tornado first = new Tornado(one), last = new Tornado(two);
            require(first.isStarted() && !first.isRemoved() && last.isStarted() && !last.isRemoved(),
                    "both Tornado components must start");
            require(first.getOrigin().distanceSquared(center) < 1e-6
                    && last.getOrigin().distanceSquared(center) < 1e-6, "funnels aimed at different floor cells");
            balances(one, two, a - 3.25, b - 3.25, "component costs");

            // Supply the same core samples as Tornado.sampleCore without advancing the server clock.
            Location point = first.getOrigin().clone().add(0, 1, 0);
            require(!TeamContact.sample(first, point) && !TeamContact.sample(last, point),
                    "unlinked funnels fused");
            require(TeamLinks.pair(one, two) && !TeamLinks.enableSolo(one), "exclusive pair");
            require(Stamina.spendAmount(last, Stamina.remaining(two) - 14), "set low finisher balance");
            require(!TeamContact.sample(first, point) && !TeamContact.sample(last, point),
                    "unaffordable fusion succeeded");
            released(one, two);
            require(!first.isRemoved() && !last.isRemoved() && !first.getBendingPlayer().isOnCooldown("AirNation")
                    && !last.getBendingPlayer().isOnCooldown("AirNation"), "failed fusion consumed components or cooldown");
            balances(one, two, a - 3.25, 14, "unaffordable fusion");

            // A fresh intersection avoids retrying a rejected trail in the same tick.
            TeamContact.forget(one);
            config.set(COMBO, 11.75);
            require(!TeamContact.sample(first, point), "opener fused alone");
            require(!TeamContact.sample(last, point.clone().add(1.26, 0, 0)), "outside 1.25-block overlap");
            require(TeamContact.sample(last, point), "valid overlap did not fuse");
            require(first.isRemoved(), "opener retained after fusion");
            last.remove(); // Tornado removes the incoming cast when sampleCore reports contact.
            AirNation move = CoreAbility.getAbility(one, AirNation.class);
            require(move != null && move.channelled() && TeamComboManager.recipe(one) == move
                    && TeamComboManager.recipe(two) == move && TeamComboManager.linked(move, two)
                    && move.getLocation().distanceSquared(point) < 1e-8, "shared cast or contact center missing");
            balances(one, two, a - 11.75, 5.5, "activation credits");
            move.progress();
            require(!move.isRemoved() && TeamComboManager.linked(move, two), "both holding Sneak");
            two.setSneaking(false);
            move.progress();
            require(move.isRemoved(), "finisher release ignored during initial grace period");
            released(one, two);
            require(first.getBendingPlayer().isOnCooldown("AirNation")
                    && last.getBendingPlayer().isOnCooldown("AirNation"), "release lost a role cooldown");
            balances(one, two, a - 11.75, 5.5, "release");
        } finally {
            config.set(COMPONENT, oldComponent);
            config.set(COMBO, oldCombo);
            for (Player p : players) {
                TeamComboManager.leave(p);
                Tornado active = CoreAbility.getAbility(p, Tornado.class);
                if (active != null) active.remove();
                var bp = BendingPlayer.getBendingPlayer(p);
                bp.getAbilities().remove(bp.getCurrentSlot() + 1);
                bp.getCooldowns().remove("AirNation");
                p.setSneaking(false);
            }
            one.removeAttachment(firstPermission);
            two.removeAttachment(lastPermission);
            one.teleport(start);
            two.teleport(finish);
            Stamina.clear();
            if (TeamLinks.partner(one.getUniqueId()) != null) require(TeamLinks.leave(one), "unlink failed");
        }
    }
}
