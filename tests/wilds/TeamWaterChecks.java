package checks;

import java.util.function.Consumer;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.airbending.combo.AirSweep;
import com.projectsevenhavens.firebending.lightning.Lightning;
import com.projectsevenhavens.team.CloudBending;
import com.projectsevenhavens.team.Cloudburst;
import com.projectsevenhavens.team.CooperativeMove;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.team.Thunderstorm;
import com.projectsevenhavens.team.WaterSaw;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.waterbending.util.WaterIntake;

/** Drive real casts and recipes. Only the finishing projectile's intersection is synthetic. */
final class TeamWaterChecks {
    private final WildsCheck q;
    private Location contact, locked;
    private Cow target;

    private TeamWaterChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var checks = new TeamWaterChecks(q);
        checks.saw();
        checks.burst();
        checks.thunder();
        checks.mist();
    }

    private void pair(String name, String first, String second) {
        q.permission(q.one, "bending.ability." + name, true);
        q.permission(q.two, "bending.ability." + name, true);
        q.bind(first);
        q.bind(q.two, second, 1);
        q.require(TeamLinks.pair(q.one, q.two), "could not pair for " + name);
    }

    private boolean intersect(CoreAbility opener, CoreAbility finisher) {
        q.require(opener.isStarted() && !opener.isRemoved() && finisher.isStarted() && !finisher.isRemoved(),
                "missing component " + opener.getName() + " or " + finisher.getName());
        // Isolate this crossing from prior path samples, including any rejected crossing.
        TeamContact.forget(q.one);
        q.require(!TeamContact.sample(opener, contact), "opener completed a recipe alone");
        return TeamContact.sample(finisher, contact);
    }

    private void fuse(CoreAbility opener, CoreAbility finisher, String name) {
        q.require(intersect(opener, finisher), "contact rejected for " + name + " at " + contact);
        q.require(opener.isRemoved(), "opener survived " + name);
        // A successful sample delegates retirement of the incoming shot to its caller.
        if (finisher instanceof WaterManipulation shot) shot.setProgressing(false);
        finisher.remove();
        var move = q.active(name);
        q.require(TeamComboManager.recipe(q.one) == move && TeamComboManager.recipe(q.two) == move
                && TeamComboManager.linked(move, q.two), "incomplete reservation for " + name);
        q.require(q.bp(q.one).isOnCooldown(name) && q.bp(q.two).isOnCooldown(name),
                "missing joint cooldown for " + name);
    }

    private void released(String name) {
        q.require(!q.live(name) && !TeamComboManager.busy(q.one) && !TeamComboManager.busy(q.two),
                name + " retained a reservation");
        q.require(TeamLinks.linked(q.one, q.two), name + " broke the team link");
    }

    private WaterManipulation launch(Player caster, Block pool) {
        q.put(pool, Material.WATER);
        q.aim(caster, q.at(7.5, 2.62, 19.5));
        var stream = new WaterManipulation(caster, pool);
        stream.moveWater();
        q.require(stream.isProgressing() && !stream.isRemoved(), "failed to launch from " + pool);
        return stream;
    }

    private void stream(String name, String second, Consumer<WaterManipulation> cross) {
        q.once("paired water launch", () -> {
            pair(name, "WaterManipulation", second);
            launch(q.one, q.b(7, 0, 6));
        });
        q.until("cross the moving water head", 40, () -> {
            var shot = q.active(WaterManipulation.class);
            if (shot.isSettingUp() || shot.getLocation().getBlockZ() < 9) return false;
            Block head = shot.getSourceBlock();
            q.require(shot.isProgressing() && head.getType() == Material.WATER, "missing paid head");
            contact = q.mid(head);
            cross.accept(shot);
            return true;
        });
    }

    private void saw() {
        q.group("WaterSaw shared supply");
        stream("WaterSaw", "WaterManipulation", first -> {
            var last = launch(q.two, q.b(12, 0, 10));
            q.put(q.b(7, 0, 9), Material.WATER);
            fuse(first, last, "WaterSaw");
            q.one.setSneaking(true);
        });
        q.once("one hand cannot prime", () -> {
            q.require(q.active(WaterSaw.class).getLocation().distanceSquared(contact) < 1e-8,
                    "jet extended before both held");
            q.two.setSneaking(true);
        });
        q.until("both hold and extend jet", 12, () -> {
            if (q.active(WaterSaw.class).getLocation().distanceSquared(contact) < .25) return false;
            q.require(q.b(7, 0, 9).getType() == Material.WATER, "renewable pool was spent");
            q.put(q.b(7, 0, 9), Material.AIR);
            q.put(q.b(7, 0, 6), Material.AIR);
            q.put(q.b(12, 0, 10), Material.AIR);
            return true;
        });
        q.waitTicks(2);
        q.once("paid interval remains", () -> q.active(WaterSaw.class));
        q.until("next draw needs water", 22, () -> !q.live("WaterSaw"));
        q.once("jet cleanup", () -> {
            released("WaterSaw");
            q.require(q.displays() == 0, "orphaned jet displays");
        });
    }

    private Cow under(Location cloud) {
        Location feet = cloud.clone();
        feet.setY(q.floor + 1.4);
        var cow = q.spawn(feet, Cow.class);
        cow.setAI(false);
        return cow;
    }

    private void burst() {
        q.group("Cloudburst lift and rain");
        q.once("distinct component costs", () -> {
            q.edit("Stamina.Abilities.WaterManipulation.Activation", 3.25);
            q.edit("Stamina.Abilities.AirBlast.Activation", 5.5);
            q.edit("Stamina.Abilities.Cloudburst.Activation", 24.75);
        });
        stream("Cloudburst", "AirBlast", first -> {
            q.aim(q.two, q.at(7.5, .95, 12.5));
            var gust = new AirBlast(q.two);
            double water = Stamina.remaining(q.one), air = Stamina.remaining(q.two);
            Block roof = contact.clone().add(0, 6, 0).getBlock();
            q.put(roof, Material.GLASS);
            q.require(!intersect(first, gust), "cloud lifted through roof");
            released("Cloudburst");
            q.require(!q.bp(q.one).isOnCooldown("Cloudburst") && !q.bp(q.two).isOnCooldown("Cloudburst"),
                    "blocked lift charged cooldown");
            q.require(Stamina.remaining(q.one) == water && Stamina.remaining(q.two) == air,
                    "blocked lift charged stamina");
            q.put(roof, Material.AIR);
            fuse(first, gust, "Cloudburst");
            q.require(Math.abs(water - Stamina.remaining(q.one) - (24.75 - 3.25)) < 1e-6
                    && Math.abs(air - Stamina.remaining(q.two) - (24.75 - 5.5)) < 1e-6,
                    "did not credit paid components against Cloudburst");
        });
        q.until("no rain in transit", 2, () -> {
            var cloud = q.active(Cloudburst.class);
            q.require(!CooperativeMove.punch(q.two, q.bp(q.two)), "released during lift");
            Location head = WaterIntake.head(cloud);
            // progressAll increments its clock after the cast pass. The first pass after
            // a synthetic crossing can still be the commit tick, before lift() runs.
            if (head == null && q.elapsed == 0 && cloud.getLocation().distanceSquared(contact) < 1e-8)
                return false;
            q.require(head != null && head.getY() > contact.getY() && head.getY() < contact.getY() + 7,
                    "missing rising water at age=" + cloud.getRunningTicks()
                            + " contact=" + contact + " head=" + head + " cloud=" + cloud.getLocation());
            return true;
        });
        q.until("air partner releases gathered cloud", 38, () -> {
            var cloud = q.active(Cloudburst.class);
            q.require(!CooperativeMove.punch(q.one, q.bp(q.one)), "water partner released rain");
            if (!CooperativeMove.punch(q.two, q.bp(q.two))) return false;
            q.require(Math.abs(cloud.getLocation().getY() - contact.getY() - 7) < 1e-6,
                    "wrong release height");
            target = under(cloud.getLocation());
            return true;
        });
        q.until("rain reaches ground", 20, () -> !q.live("Cloudburst"));
        q.once("one hit across rain streams", () -> {
            q.require(q.hits("Cloudburst", target) == 1, "rain hits=" + q.hits("Cloudburst", target));
            released("Cloudburst");
        });
    }

    private void thunder() {
        q.group("Thunderstorm warned column");
        q.once("select torrent", () -> {
            pair("Thunderstorm", "Torrent", "Lightning");
            Block pool = q.b(7, 0, 9);
            q.put(pool, Material.WATER);
            q.top(q.one, pool);
            q.punch(q.one);
            q.active(Torrent.class);
            q.one.setSneaking(true);
        });
        q.until("charge an exposed torrent cell", 70, () -> {
            var ring = q.active(Torrent.class);
            if (!ring.isFormed() || ring.getBlocks().isEmpty()) return false;
            var layer = ring.getBlocks().stream().filter(TempBlock::isExposed).findFirst().orElseThrow();
            contact = q.mid(layer.getBlock());
            q.aim(q.two, contact);
            q.two.setSneaking(true);
            var bolt = new Lightning(q.two);
            bolt.setChargeTime(0);
            q.two.setSneaking(false);
            Lightning.release(q.two);
            q.require(bolt.getDestination() != null && q.bp(q.two).isOnCooldown("Lightning"), "no paid bolt");
            fuse(ring, bolt, "Thunderstorm");
            q.one.setSneaking(false);
            q.aim(q.two, q.at(7.5, .94, 13.5));
            return true;
        });
        q.until("charged water reaches cloud", 38, () ->
                q.active(Thunderstorm.class).getLocation().getY() >= contact.getY() + 6.999);
        q.waitTicks(32);
        q.once("turn during first warning", () -> {
            locked = q.active(Thunderstorm.class).getLocation().clone();
            q.require(locked.distanceSquared(contact.clone().add(0, 7, 0)) > 1, "cloud never steered");
            target = under(locked);
            q.aim(q.two, q.at(12.5, .96, 8.5));
        });
        q.until("discharge stays on warning", 17, () -> {
            q.require(q.active(Thunderstorm.class).getLocation().distanceSquared(locked) < 1e-8,
                    "warning followed new aim");
            return q.hits("Thunderstorm", target) > 0;
        });
        q.once("lightning partner changes slot", () -> q.slot(q.two, 2));
        q.until("cancel remaining strikes", 4, () -> !q.live("Thunderstorm"));
        q.once("storm cleanup", () -> released("Thunderstorm"));
    }

    private void mist() {
        q.group("CloudBending spout handoff");
        q.once("raise supported column", () -> {
            pair("CloudBending", "WaterSpout", "AirBurst");
            q.permission(q.two, "bending.ability.AirSweep", true);
            q.put(q.b(7, 0, 4), Material.WATER);
            q.face(q.one, q.at(7.5, 1.15, 4.5), q.at(7.5, 4, 10.5));
            q.one.setGravity(false);
            q.face(q.two, q.at(7.5, 1, 12.5), q.at(7.5, 2.45, 4.5));
            new WaterSpout(q.one);
            q.active(WaterSpout.class);
        });
        q.until("sweep crosses live column", 15, () -> {
            var spout = q.active(WaterSpout.class);
            Block layer = q.b(7, 1, 4);
            if (spout.cloudSupport(layer) == null || layer.getType() != Material.WATER) return false;
            contact = q.mid(layer);
            fuse(spout, new AirSweep(q.two), "CloudBending");
            q.one.setSneaking(true);
            q.two.setSneaking(true);
            return true;
        });
        q.until("mist covers nearby eyes", 14, () -> {
            q.active(CloudBending.class);
            if (!q.one.hasPotionEffect(PotionEffectType.INVISIBILITY)) return false;
            q.require(!q.two.hasPotionEffect(PotionEffectType.INVISIBILITY), "remote partner invisible");
            q.require(TempBlock.get(contact.getBlock()) == null, "spout layer retained");
            q.put(q.b(7, 0, 4), Material.STONE);
            return true;
        });
        q.waitTicks(2);
        q.once("detached mist needs no refill", () -> {
            q.active(CloudBending.class);
            q.two.setSneaking(false);
        });
        q.until("release clears mist", 4, () -> !q.live("CloudBending"));
        q.once("mist cleanup", () -> {
            released("CloudBending");
            q.require(!q.one.hasPotionEffect(PotionEffectType.INVISIBILITY), "invisibility outlived cloud");
            q.one.setGravity(true);
        });
    }
}
