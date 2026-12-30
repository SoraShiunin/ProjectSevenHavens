package checks;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirSwipe;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.firebending.FireBlast;
import com.projectsevenhavens.interaction.Reaction;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.dark.DarkBeam;
import com.projectsevenhavens.spirit.ability.light.LightBeam;
import com.projectsevenhavens.team.CooperativeMove;
import com.projectsevenhavens.team.DragonDance;
import com.projectsevenhavens.team.Eclipse;
import com.projectsevenhavens.team.MoltenSiege;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;

/** Supply deterministic intersection points to the same contact dispatcher used by the projectiles. */
final class TeamFlameChecks {
    private final WildsCheck q;
    private Cow target;
    private double health;

    private TeamFlameChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var checks = new TeamFlameChecks(q);
        checks.dragon();
        checks.siege();
        checks.eclipse();
    }

    private void roles(String move, String opener, String finisher, boolean solo) {
        q.face(q.two, q.at(11.5, 1, 4.5), null);
        q.require(solo ? TeamLinks.enableSolo(q.one) : TeamLinks.pair(q.one, q.two), "link refused");
        Player other = solo ? q.one : q.two;
        q.require(TeamComboManager.partner(q.one) == other, "wrong partner");
        q.permission(q.one, "bending.ability." + move, true);
        q.permission(other, "bending.ability." + move, true);
        q.permission(q.one, "bending.ability." + opener, true);
        q.permission(other, "bending.ability." + finisher, true);
        // Distinct prices make a missing, duplicated or swapped component credit visible.
        q.edit("Stamina.Abilities." + opener + ".Activation", 13.0);
        q.edit("Stamina.Abilities." + finisher + ".Activation", 17.0);
        q.edit("Stamina.Abilities." + move + ".Activation", 90.0);
        q.bind(other, finisher, solo ? 2 : 1);
        q.bind(opener);
    }

    private void meet(String name, CoreAbility opener, CoreAbility finisher, Location point) {
        Player other = finisher.getPlayer();
        boolean solo = other == q.one;
        double before = Stamina.remaining(q.one), second = Stamina.remaining(other);
        q.require(TeamContact.sample(finisher, point), name + " contact rejected at " + point.toVector());
        var cast = q.active(name);
        q.require(TeamComboManager.recipe(q.one) == cast && TeamComboManager.recipe(other) == cast
                && TeamComboManager.linked(cast, other), "roles did not share one cast");
        q.require(q.bp(q.one).isOnCooldown(name) && q.bp(other).isOnCooldown(name), "missing team cooldown");
        q.require(before - Stamina.remaining(q.one) == (solo ? 60 : 77)
                && (solo || second - Stamina.remaining(other) == 73), "incorrect payment after component credits");
        q.require(opener.isRemoved(), "opener survived fusion");
        // The finishing projectile normally handles its own retirement on a true sample result.
        if (!finisher.isRemoved()) finisher.remove();
    }

    private void victim(double y, double z) {
        target = q.spawn(q.at(7.5, y, z), Cow.class);
        target.setAdult();
        target.setAI(false);
        health = target.getHealth();
    }

    private void drained(String name, int timeout) {
        q.until("release both roles and remove displays", timeout, () -> {
            if (q.live(name) || q.displays() > 0) return false;
            q.require(!TeamComboManager.busy(q.one) && !TeamComboManager.busy(q.two), "role reservation leaked");
            q.require(q.hits(name, target) == 1 && target.getHealth() < health, "expected one attributed hit");
            return true;
        });
    }

    private void dragon() {
        q.group("DragonDance");
        q.once("separated shots miss and crossing shots fuse", () -> {
            roles("DragonDance", "FireBlast", "AirSwipe", false);
            victim(1, 11.5);
            var fire = new FireBlast(q.one);
            var air = new AirSwipe(q.two);
            q.require(q.active(FireBlast.class) == fire && q.active(q.two, AirSwipe.class) == air, "shots missing");
            Location point = q.at(7.5, 2, 8.5);
            double a = Stamina.remaining(q.one), b = Stamina.remaining(q.two);
            q.require(!TeamContact.sample(fire, point, new Vector(0, 0, 1))
                    && !TeamContact.sample(air, point.clone().add(2, 0, 0)), "distant casts fused");
            q.require(!q.live("DragonDance") && !TeamComboManager.busy(q.one) && !TeamComboManager.busy(q.two)
                    && !q.bp(q.one).isOnCooldown("DragonDance") && !q.bp(q.two).isOnCooldown("DragonDance")
                    && a == Stamina.remaining(q.one) && b == Stamina.remaining(q.two), "miss charged or reserved roles");
            meet("DragonDance", fire, air, point);
        });
        q.until("only the moving head collides and strikes", 16, () -> {
            var dragon = q.active(DragonDance.class);
            if (q.hits("DragonDance", target) == 0) return false;
            q.require(dragon.getLocation().getZ() > 10 && dragon.getLocations().size() == 1
                    && dragon.getLocations().getFirst().equals(dragon.getLocation()) && q.displays() >= 5,
                    "missing flame body or non-head collision");
            q.slot(q.two, 2);
            return true;
        });
        drained("DragonDance", 6);
    }

    private long magma() {
        return q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && d.getBlock().getMaterial() == Material.MAGMA_BLOCK).count();
    }

    private void siege() {
        q.group("MoltenSiege");
        q.once("select stone and launch EarthBlast", () -> {
            roles("MoltenSiege", "EarthBlast", "FireBlast", false);
            q.top(q.one, q.b(7, 0, 7));
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            var stone = q.active(EarthBlast.class);
            q.require(!stone.isProgressing() && stone.getSourceBlock().equals(q.b(7, 0, 7)), "wrong selected stone");
            q.face(q.one, q.at(7.5, 1, 4.5), null);
            q.punch(q.one);
        });
        q.until("FireBlast melts the exposed travelling stone", 24, () -> {
            var stone = q.active(EarthBlast.class);
            if (!stone.isProgressing() || stone.isSettingUp() || stone.getLocation().getZ() < 9) return false;
            Location point = stone.getLocation().clone();
            q.require(!TeamContact.sample(stone, point), "stone unexpectedly consumed");
            var fire = new FireBlast(q.two);
            q.require(q.active(q.two, FireBlast.class) == fire, "finishing fire missing");
            meet("MoltenSiege", stone, fire, point);
            return true;
        });
        q.until("one hot boulder obeys only the earth player", 6, () -> {
            var siege = q.active(MoltenSiege.class);
            if (magma() == 0) return false;
            q.require(magma() == 1 && !CooperativeMove.punch(q.two, q.bp(q.two)), "fire player launched the boulder");
            victim(1.6, siege.getLocation().getZ() + 4);
            q.aim(q.one, target.getLocation().add(0, .8, 0));
            q.require(CooperativeMove.punch(q.one, q.bp(q.one)), "earth player could not launch");
            return true;
        });
        q.until("single impact scatters eight molten shards", 14, () -> {
            if (q.hits("MoltenSiege", target) == 0) return false;
            q.require(magma() == 8, "wrong fragment count " + magma());
            return true;
        });
        drained("MoltenSiege", 22);
    }

    private void eclipse() {
        q.group("Eclipse");
        q.once("solo LightBeam intersects a retired DarkBeam trace", () -> {
            q.bp(q.one).addElement(SpiritElement.NEUTRAL);
            q.bp(q.one).addElement(SpiritElement.DARK);
            q.bp(q.one).addElement(SpiritElement.LIGHT);
            roles("Eclipse", "DarkBeam", "LightBeam", true);
            Location point = q.at(7.5, 3, 8.5);
            q.one.setSneaking(true);
            try {
                var dark = new DarkBeam(q.one);
                q.require(q.active(DarkBeam.class) == dark && !TeamContact.sample(dark, point), "dark trace missing");
                dark.remove();
                q.slot(q.one, 2);
                var light = new LightBeam(q.one);
                q.require(q.active(LightBeam.class) == light, "light beam missing");
                meet("Eclipse", dark, light, point);
            } finally {
                q.one.setSneaking(false);
            }
        });
        q.until("dark guard rejects rear contact and catches a single forward shot", 6, () -> {
            var guard = q.active(Eclipse.class);
            if (q.displays() == 0) return false;
            q.bind(q.two, "FireBlast", 1);
            var shot = new FireBlast(q.two);
            q.require(q.active(q.two, FireBlast.class) == shot, "enemy fire missing");
            var reaction = Reaction.WATER_INTERCEPTION;
            Location center = guard.getLocation(), front = center.clone().add(0, 0, 1);
            q.require(!CooperativeMove.punch(q.one, q.bp(q.one)), "empty guard fired");
            q.require(!guard.receive(reaction, shot, center.clone().subtract(0, 0, 1)), "rear shot caught");
            q.require(guard.receive(reaction, shot, front) && !guard.receive(reaction, shot, front),
                    "forward shot was missed or caught twice");
            shot.remove();
            victim(1, 12.5);
            return true;
        });
        q.until("return the charge after it reaches Light", 24, () -> {
            var guard = q.active(Eclipse.class);
            if (guard.getLocation().distanceSquared(q.one.getLocation()) > 4) return false;
            q.aim(q.one, target.getLocation().add(0, .8, 0));
            return CooperativeMove.punch(q.one, q.bp(q.one));
        });
        drained("Eclipse", 18);
    }
}
