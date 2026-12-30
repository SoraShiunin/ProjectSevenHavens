package checks;

import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirShield;
import com.projectsevenhavens.airbending.Tornado;
import com.projectsevenhavens.chiblocking.QuickStrike;
import com.projectsevenhavens.earthbending.Catapult;
import com.projectsevenhavens.earthbending.metal.MetalClips;
import com.projectsevenhavens.team.BeifongAssault;
import com.projectsevenhavens.team.BreakingPoint;
import com.projectsevenhavens.team.CooperativeMove;
import com.projectsevenhavens.team.CycloneShield;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.TempArmor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Exercise linked players on real component slots and reserve both roles only on contact. */
final class TeamGuardChecks {
    private final WildsCheck q;

    private TeamGuardChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var guards = new TeamGuardChecks(q);
        guards.ridge();
        guards.shield();
        guards.cables(false);
        guards.cables(true);
    }

    private void pair(String recipe, String opener, String finisher, double price) {
        q.require(TeamLinks.pair(q.one, q.two), "could not link players");
        q.permission(q.one, "bending.ability." + recipe, true);
        q.permission(q.two, "bending.ability." + recipe, true);
        q.bind(q.one, opener, 1);
        q.bind(q.two, finisher, 1);
        q.edit("Stamina.Abilities." + recipe + ".Activation", price);
    }

    private void costs(double first, double second) {
        double a = Stamina.maximum() - Stamina.remaining(q.one);
        double b = Stamina.maximum() - Stamina.remaining(q.two);
        q.require(Math.abs(a - first) < .001 && Math.abs(b - second) < .001,
                "team debits " + a + "/" + b + " expected " + first + "/" + second);
    }

    private void reserved(CooperativeMove move) {
        q.require(TeamComboManager.recipe(q.one) == move && TeamComboManager.recipe(q.two) == move
                && TeamComboManager.linked(move, q.two) && q.bp(q.one).isOnCooldown(move.getName())
                && q.bp(q.two).isOnCooldown(move.getName()), "shared reservation or cooldown missing");
    }

    private void free(String name, boolean paid) {
        q.require(!q.live(name) && !TeamComboManager.busy(q.one) && !TeamComboManager.busy(q.two)
                && TeamLinks.linked(q.one, q.two), name + " leaked a reservation or lost the link");
        q.require(q.bp(q.one).isOnCooldown(name) == paid && q.bp(q.two).isOnCooldown(name) == paid,
                name + " wrong cooldown after contact");
    }

    private void ridge() {
        q.group("BreakingPoint");
        q.once("link Chi rider just beyond Catapult scatter", () -> {
            pair("BreakingPoint", "Catapult", "QuickStrike", 24);
            q.edit("Stamina.Abilities.Catapult.Activation", 30.0);
            // Oblique takeoff leaves the original top face exposed. The rider is within melee reach.
            q.face(q.one, q.at(7.5, 1, 7.5), q.at(7.5, 6.62, 10.5));
            q.face(q.two, q.at(7.5, 1, 5.125), q.at(7.5, .99, 7.5));
        });
        q.until("both feet settled", 12, () -> q.one.isOnGround() && q.two.isOnGround());
        q.once("no ridge before takeoff", () -> {
            q.require(!QuickStrike.strikeRidge(q.two, q.b(7, 0, 7)), "unmarked ground accepted");
            free("BreakingPoint", false);
            costs(0, 0);
            new Catapult(q.one, false);
            q.active(Catapult.class);
        });
        q.until("apply the paid Catapult impulse to the loopback player", 5, () -> {
            if (!q.bp(q.one).isOnCooldown("Catapult")) return false;
            Vector motion = q.one.getVelocity();
            q.require(motion.getY() > .5 && motion.getZ() > .2, "wrong takeoff " + motion);
            costs(30, 0);
            q.face(q.one, q.one.getLocation().add(motion), null);
            return true;
        });
        q.until("airborne scar accepts QuickStrike", 5, () -> {
            Catapult launch = q.active(Catapult.class);
            if (q.one.isOnGround() || !TeamContact.awaitingStrike(launch)) return false;
            q.require(launch.liveTakeoff(q.at(7.5, 1, 7.5)), "paid face no longer live");
            q.require(QuickStrike.strikeRidge(q.two, q.b(7, 0, 7)), "exposed takeoff refused");
            reserved(q.active(BreakingPoint.class));
            q.require(launch.isRemoved() && q.bp(q.two).isOnCooldown("QuickStrike")
                    && !CooperativeMove.punch(q.two, q.bp(q.two)), "component or grounded kick state");
            costs(30, 24); // Catapult already cost more than the recipe. No separate QuickStrike was cast.
            return true;
        });
        q.until("ridge reaches rider and launches", 10, () -> {
            q.active(BreakingPoint.class);
            Vector lift = q.two.getVelocity();
            if (lift.getY() < .3) return false;
            q.require(lift.getZ() > .3 && !q.bp(q.two).isOnCooldown("FlyingKick"), "early kick or bad lift " + lift);
            Location feet = q.two.getLocation().add(lift);
            q.face(q.two, feet, feet.clone().add(4, q.two.getEyeHeight(), 0));
            return true;
        });
        q.until("airborne punch follows rider aim", 4, () -> {
            if (q.two.isOnGround()) return false;
            q.require(CooperativeMove.punch(q.two, q.bp(q.two)) && q.two.getVelocity().getX() > .5,
                    "rider kick refused or wrong heading " + q.two.getVelocity());
            return true;
        });
        q.once("land rider", () -> q.face(q.two, q.at(9.5, 1, 5.75), null));
        q.until("landing releases ridge and commits kick cooldown", 8, () -> {
            if (q.live("BreakingPoint")) return false;
            free("BreakingPoint", true);
            q.require(q.bp(q.two).isOnCooldown("FlyingKick") && q.displays() == 0
                    && q.b(7, 0, 7).getType() == Material.STONE, "kick cooldown, ridge display or terrain leak");
            costs(30, 24);
            return true;
        });
    }

    private void shield() {
        q.group("CycloneShield");
        q.once("veto then intersect paid funnel and guard at the equator", () -> {
            pair("CycloneShield", "AirShield", "Tornado", 34);
            q.edit("Stamina.Abilities.AirShield.Activation", 24.0);
            q.edit("Stamina.Abilities.Tornado.Activation", 30.0);
            q.one.setSneaking(true);
            q.two.setSneaking(true);
            q.face(q.one, q.at(7.5, 1, 6.5), null);
            q.face(q.two, q.at(7.5, 1, 13.5), q.at(7.5, .99, 10.5));
            Location eye = q.one.getEyeLocation();
            AirShield guard = new AirShield(q.one);
            Tornado funnel = new Tornado(q.two);
            q.active(AirShield.class);
            q.active(q.two, Tornado.class);
            Location edge = funnel.getOrigin().clone();
            q.require(edge.distanceSquared(q.at(7.5, 1, 10.5)) < .001, "wrong funnel origin");
            costs(24, 30);
            q.veto("CycloneShield");
            q.require(!TeamContact.sample(guard, edge) && !TeamContact.sample(funnel, edge), "vetoed shield fused");
            free("CycloneShield", false);
            q.require(!guard.isRemoved() && !funnel.isRemoved(), "veto consumed a component");
            costs(24, 30);
            q.veto(null);
            TeamContact.forget(q.one); // A rejected intersection cannot be retried on the same trail this tick.
            q.require(!TeamContact.sample(guard, edge)
                    && !TeamContact.sample(funnel, edge.clone().add(1.26, 0, 0)), "distant funnel fused");
            q.require(TeamContact.sample(funnel, edge) && guard.isRemoved(), "valid shield overlap missed");
            funnel.remove(); // The Tornado caller retires the finisher on a successful sample.
            CycloneShield shield = q.active(CycloneShield.class);
            reserved(shield);
            costs(34, 34);
            Cow body = q.spawn(q.at(11.5, 1, 6.5), Cow.class);
            body.setAI(false);
            q.face(q.one, q.at(6.5, 1, 6.5), null);
            shield.progress();
            q.require(shield.getLocation().distanceSquared(eye) < .001 && body.getVelocity().getX() > .5
                    && Math.abs(q.one.getVelocity().getX()) < .001, "shield moved or missed outward push");
            q.two.setSneaking(false);
            shield.progress();
            free("CycloneShield", true);
            costs(34, 34);
        });
    }

    // As in CombatCheck, sweep a real paid ingot to its contact in one frame.
    private MetalClips hit(Player player, Husk victim) {
        player.getInventory().setItem(8, new ItemStack(Material.IRON_INGOT));
        MetalClips clips = new MetalClips(player, 0);
        q.require(q.active(player, MetalClips.class) == clips && clips.getTrackedIngots().size() == 1
                && !player.getInventory().contains(Material.IRON_INGOT), "expected one paid clip");
        var item = clips.getTrackedIngots().getFirst();
        q.require(item.teleport(victim.getBoundingBox().getCenter().toLocation(q.world)), "ingot sweep denied");
        victim.setNoDamageTicks(0);
        victim.setLastDamage(0);
        double before = victim.getHealth();
        clips.progress();
        q.require(victim.getHealth() < before && clips.getTrackedIngots().isEmpty(), "clip missed its wearer");
        return clips;
    }

    private void cables(boolean flank) {
        q.group(flank ? "BeifongAssault" : "BeifongAssault same side");
        q.once("two paid hits on the same armored target", () -> {
            pair("BeifongAssault", "MetalClips", "MetalClips", 32);
            q.edit("Stamina.Abilities.MetalClips.Activation", 16.0);
            Husk victim = q.spawn(q.at(7.5, 1, 8.5), Husk.class);
            victim.setAdult();
            victim.setAI(false);
            victim.setCanPickupItems(false);
            victim.getEquipment().clear();
            victim.getEquipment().setChestplate(new ItemStack(Material.LEATHER_CHESTPLATE));
            Location at = victim.getBoundingBox().getCenter().toLocation(q.world);
            q.face(q.one, q.at(7.5, 1, 5.5), at);
            q.face(q.two, flank ? q.at(7.5, 1, 11.5) : q.at(9.5, 1, 6.5), at);
            MetalClips first = hit(q.one, victim);
            q.require(MetalClips.getTargetToAbility().get(victim) == first && TempArmor.hasTempArmor(victim),
                    "first hit did not wrap the target");
            free("BeifongAssault", false);
            costs(16, 0);
            MetalClips last = hit(q.two, victim);
            if (!flank) {
                free("BeifongAssault", false);
                costs(16, 16);
                q.require(MetalClips.getTargetToAbility().get(victim) == first && first.getMetalClipsCount() == 1
                        && TempArmor.hasTempArmor(victim), "failed flank replaced or duplicated first wrap");
                first.remove();
                last.remove();
            } else {
                BeifongAssault move = q.active(BeifongAssault.class);
                reserved(move);
                q.require(first.isRemoved() && last.isRemoved(), "clips survived fusion");
                costs(32, 32);
                victim.setVelocity(new Vector());
                q.one.setSneaking(true);
                q.two.setSneaking(true);
                move.progress();
                q.require(victim.getVelocity().getY() > .4 && q.displays() > 0, "missing suspension or cables");
                q.one.setSneaking(false);
                move.progress();
                free("BeifongAssault", true);
                costs(32, 32);
            }
            var chest = victim.getEquipment().getChestplate();
            q.require(!MetalClips.isControlled(victim) && !TempArmor.hasTempArmor(victim)
                    && chest != null && chest.getType() == Material.LEATHER_CHESTPLATE
                    && q.displays() == 0, "leaked wraps, gear or cable displays");
        });
    }
}
