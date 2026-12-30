package checks;

import java.util.ArrayList;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.firebending.Blaze;
import com.projectsevenhavens.firebending.BlazeArc;
import com.projectsevenhavens.firebending.BlazeRing;
import com.projectsevenhavens.firebending.EmberTrace;
import com.projectsevenhavens.firebending.FireBreath;
import com.projectsevenhavens.firebending.FireManipulation;
import com.projectsevenhavens.firebending.FireSki;
import com.projectsevenhavens.firebending.Illumination;
import com.projectsevenhavens.firebending.TwinCrescents;
import com.projectsevenhavens.firebending.lightning.LightningSpan;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Cow;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

/** Player gestures, moving effects, contact boundaries and teardown in the Wilds arena. */
final class FireExtraChecks {
    private final WildsCheck q;
    private Cow target, other, high;
    private Block cell, moved;
    private Location mark;
    private double before;
    private long firstTick;

    private FireExtraChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var fire = new FireExtraChecks(q);
        fire.trace();
        fire.light();
        fire.crescents();
        fire.span(true);
        fire.span(false);
        fire.ski();
        fire.breath();
        fire.manipulation();
        fire.blaze(false);
        fire.blaze(true);
    }

    private Cow cow(double x, double y, double z) {
        Cow cow = q.spawn(q.at(x, y, z), Cow.class);
        cow.setAI(false);
        return cow;
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }

    private void spent(double expected) {
        double actual = before - Stamina.remaining(q.one);
        q.require(Math.abs(actual - expected) < .001, "stamina debit " + actual + " expected " + expected);
    }

    private void spared(String name, Cow cow) {
        q.require(q.hits(name, cow) == 0 && cow.getHealth() == 10 && cow.getFireTicks() <= 0,
                name + " reached unintended body at " + cow.getLocation());
    }

    // FIRE_TICK is attributed to the same ability by FireDamageTimer. Its one-point
    // burn is separate from the direct mob hits (six for crescents, two for breath).
    private final class Contacts implements Listener {
        private final ArrayList<Double> damage = new ArrayList<>();
        private Cow victim;
        private String name;

        void watch(String ability, Cow cow) {
            victim = cow;
            name = ability;
            Bukkit.getPluginManager().registerEvents(this, q);
            Bukkit.getScheduler().runTaskLater(q, () -> HandlerList.unregisterAll(this), 24L);
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void observe(AbilityDamageEntityEvent event) {
            if (event.getEntity() == victim && event.getAbility().getName().equals(name) && event.getDamage() > 0)
                damage.add(event.getDamage());
        }

        void oneStrike() {
            HandlerList.unregisterAll(this);
            q.require(damage.size() == q.hits(name, victim) && !damage.isEmpty() && damage.getFirst() > 1
                    && damage.stream().skip(1).allMatch(amount -> amount == 1), name + " damage " + damage);
        }
    }

    private void manipulation() {
        String name = "FireManipulation";
        q.group(name);
        q.once("release before the first strand is free", () -> {
            q.world.setFullTime(18000);
            q.bp(q.one).getSubElements().remove(Element.BLUE_FIRE);
            q.edit("Abilities.Fire.FireManipulation.Shield.Range", 3.0);
            q.edit("Abilities.Fire.FireManipulation.Shield.FormTicks", 20);
            q.edit("Abilities.Fire.FireManipulation.Stream.Speed", 1.0);
            q.bind(name);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.require(q.active(FireManipulation.class).getLocations().isEmpty(), "instant strand");
            q.sneak(q.one, false);
        });
        q.once("draw a fresh ribbon", () -> {
            q.require(!q.live(name) && !cooling(name), "unpaid release left a cast or cooldown");
            spent(0);
            target = cow(7.5, 1.5, 7.5);
            other = cow(7.5, 1.5, 14.5);
            high = cow(7.5, 1.5, 18.5);
            for (int y = 1; y <= 4; y++) q.put(q.b(7, y, 16), Material.STONE);
            q.sneak(q.one, true);
        });
        q.until("first clear strand pays once", 3, () -> {
            var draw = q.active(FireManipulation.class);
            if (draw.getLocations().isEmpty()) return false;
            mark = draw.getLocations().getFirst().clone();
            q.require(draw.isPreparing() && Math.abs(mark.getZ() - 7.5) < .01 && !cooling(name),
                    "wrong ribbon origin " + mark);
            spent(80);
            q.punch(q.one);
            q.require(draw.getLocation().distanceSquared(q.one.getEyeLocation()) < .001, "early focus");
            q.aim(q.one, q.one.getEyeLocation().add(3, 0, 0));
            return true;
        });
        q.until("a turn adds a strand without dropping the first", 4, () -> {
            var points = q.active(FireManipulation.class).getLocations();
            return points.contains(mark) && points.stream().anyMatch(point -> point.getX() > 10);
        });
        q.until("shield contact waits for the damage threshold", 23, () -> {
            var draw = q.active(FireManipulation.class);
            if (q.hits(name, target) == 0) return false;
            q.require(draw.getRunningTicks() >= 20 && target.getHealth() < 10 && q.hits(name, target) == 1,
                    "shield contact at tick " + draw.getRunningTicks());
            spared(name, other);
            return true;
        });
        q.once("punch focuses the strands beyond the shield", () -> {
            q.face(q.one, q.at(7.5, 1, 4.5), null);
            q.punch(q.one);
            var draw = q.active(FireManipulation.class);
            mark = draw.getLocation().clone();
            q.require(draw.isPreparing() && Math.abs(mark.getZ() - 10.5) < .01 && !cooling(name),
                    "missing focus " + mark);
            spent(80);
        });
        q.until("merge into one stream and release forward", 13, () -> {
            var stream = q.active(FireManipulation.class);
            if (stream.isPreparing()) return false;
            q.require(stream.getLocations().size() == 1 && stream.getLocation().distanceSquared(mark) < .001,
                    "strands did not merge at focus");
            q.sneak(q.one, false);
            q.aim(q.one, q.one.getEyeLocation().add(3, 0, 0));
            return true;
        });
        q.until("released stream keeps its original heading", 5, () -> {
            var head = q.active(FireManipulation.class).getLocation();
            q.require(Math.abs(head.getX() - mark.getX()) < .01 && head.getZ() > mark.getZ() && !cooling(name),
                    "released stream turned or cooled early " + head);
            return q.hits(name, other) == 1 && other.getHealth() < 10;
        });
        q.until("wall ends the stream and starts recovery", 5, () -> !q.live(name) && cooling(name));
        q.once("no repeated hits or damage through cover", () -> {
            q.require(q.hits(name, target) == 1 && q.hits(name, other) == 1
                    && q.b(7, 2, 16).getType() == Material.STONE, "repeat damage or missing cover");
            spared(name, high);
            spent(80);
        });
    }

    private void blaze(boolean ring) {
        String key = ring ? "BlazeRing" : "BlazeArc";
        int branches = ring ? 4 : 3;
        var ignited = new ArrayList<Block>();
        q.group(ring ? "Blaze ring" : "Blaze fan");
        q.once("open unpaid branches", () -> {
            q.world.setFullTime(18000);
            q.bp(q.one).getSubElements().remove(Element.BLUE_FIRE);
            q.edit("Abilities.Fire.Blaze.Arc", 45);
            q.edit("Abilities.Fire.Blaze.ArcStep", 45.0);
            q.edit("Abilities.Fire.Blaze.Ring.Angle", 90.0);
            q.edit("Abilities.Fire.Blaze." + (ring ? "Ring." : "") + "Range", 3.5);
            q.edit("Abilities.Fire.Blaze.Speed", 20.0);
            q.edit("Abilities.Fire.Blaze.FireDuration", 300L);
            q.bind("Blaze");
            before = Stamina.remaining(q.one);
            if (ring) {
                q.sneak(q.one, true);
                q.active(BlazeRing.class);
                q.sneak(q.one, false);
            } else {
                q.punch(q.one);
                q.active(Blaze.class);
            }
            q.require(CoreAbility.getAbilities(q.one, BlazeArc.class).size() == branches
                    && !cooling(key) && q.b(7, 1, 6).getType().isAir(), "premature ignition or missing branches");
            spent(0);
        });
        q.until("first advancing branches pay once", 4, () -> {
            if (!cooling(key)) return false;
            var arcs = CoreAbility.getAbilities(q.one, BlazeArc.class);
            q.require(arcs.size() == branches && !CoreAbility.hasAbility(q.one, Blaze.class)
                    && !CoreAbility.hasAbility(q.one, BlazeRing.class) && !cooling(ring ? "BlazeArc" : "BlazeRing"),
                    "wrong surviving arcs or shared recovery");
            for (var arc : arcs) {
                Block flame = arc.getLocation().getBlock();
                q.require(TempBlock.isTempBlock(flame) && FireAbility.getFlameSource(flame) == arc,
                        "missing attributed flame " + flame);
                ignited.add(flame);
            }
            q.require(ignited.contains(q.b(7, 1, 6)) && ignited.contains(q.b(7, 1, 2)) == ring
                    && ignited.stream().distinct().count() == branches, "incorrect first footprint " + ignited);
            spent(32);
            return true;
        });
        q.once("advance another block without a second debit", () -> {
            var arcs = CoreAbility.getAbilities(q.one, BlazeArc.class);
            q.require(arcs.size() == branches, "branch stopped before its third block");
            for (var arc : arcs) {
                Block flame = arc.getLocation().getBlock();
                q.require(!ignited.contains(flame) && FireAbility.getFlameSource(flame) == arc,
                        "branch did not advance " + flame);
                ignited.add(flame);
            }
            spent(32);
        });
        q.until("all branches stop at range", 4, () -> !q.live("Blaze"));
        q.until("temporary fire and attribution expire", 10, () -> ignited.stream().allMatch(block ->
                block.getType().isAir() && !TempBlock.isTempBlock(block) && !FireAbility.getSourcePlayers().containsKey(block)
                        && block.getRelative(0, -1, 0).getType() == Material.STONE));
    }

    private void trace() {
        String name = "EmberTrace";
        q.group(name);
        q.once("aim at supported stone", () -> {
            q.bind(name);
            // Keep the ray on the same cell at standing and crouched eye heights.
            q.aim(q.one, q.at(7.5, 1, 7.9));
            before = Stamina.remaining(q.one);
        });
        q.until("grounded", 12, () -> q.one.isOnGround());
        q.once("early punch cannot commit", () -> {
            q.sneak(q.one, true);
            q.punch(q.one);
            q.require(q.active(EmberTrace.class).holding() && !cooling(name), "premature ignition");
            q.sneak(q.one, false);
        });
        q.until("release cancels preparation", 3, () -> !q.live(name));
        q.once("charge again without penalty", () -> {
            spent(0);
            q.require(!cooling(name), "cancel charged cooldown");
            q.sneak(q.one, true);
        });
        q.until("charge eight ticks", 11, () -> q.active(EmberTrace.class).getRunningTicks() >= 8);
        q.once("pay on punch and release the fixed path", () -> {
            target = cow(7.5, 1, 7.5);
            other = cow(7.5, 1, 9.5);
            high = cow(7.5, 2.1, 8.5);
            q.punch(q.one);
            q.require(!q.active(EmberTrace.class).holding() && cooling(name), "trace did not launch");
            spent(18);
            q.sneak(q.one, false);
        });
        q.waitTicks(4);
        q.once("travel and warning precede contact", () -> {
            q.active(name);
            spared(name, target);
            spared(name, other);
        });
        q.until("first ground flare", 9, () -> {
            if (q.hits(name, target) == 0) return false;
            q.require(target.getHealth() < 10 && target.getFireTicks() <= 0, "first flare damage or burn");
            spared(name, other);
            firstTick = CoreAbility.getCurrentTick();
            return true;
        });
        q.until("third flare follows two four-tick intervals", 10, () -> {
            if (q.hits(name, other) == 0) return false;
            long delta = CoreAbility.getCurrentTick() - firstTick;
            q.require(delta == 8 && other.getHealth() < 10 && other.getFireTicks() <= 0, "last flare after " + delta);
            return true;
        });
        q.once("finish without igniting terrain or airborne target", () -> {
            q.require(!q.live(name) && q.hits(name, target) == 1 && q.hits(name, other) == 1, "trace repeated");
            spared(name, high);
            for (int z = 7; z <= 9; z++)
                q.require(q.b(7, 0, z).getType() == Material.STONE && q.b(7, 1, z).getType().isAir(),
                        "trace modified cell " + z);
        });
    }

    private boolean lit(Block block, int level) {
        return block.getType() == Material.LIGHT && ((Levelled) block.getBlockData()).getLevel() == level
                && TempBlock.isTempBlock(block) && Illumination.getBlocks().get(block) == q.one;
    }

    private boolean clear(Block block) {
        return block.getType().isAir() && !TempBlock.isTempBlock(block) && !Illumination.getBlocks().containsKey(block);
    }

    private void light() {
        String name = "Illumination";
        q.group(name);
        q.once("carry a flame in a free hand", () -> {
            // Cupping drops the foot light below Tremorsense's threshold on this
            // stone floor. A glowing Tremorsense intentionally stops Illumination.
            q.bp(q.one).getElements().removeIf(element -> element != Element.FIRE);
            q.world.setFullTime(18000);
            q.bind(name);
            cell = q.one.getEyeLocation().getBlock();
            q.punch(q.one);
            q.active(name);
        });
        q.until("temporary full light", 8, () -> lit(cell, 15) && Illumination.isLit(q.one));
        q.once("cup the light", () -> q.sneak(q.one, true));
        q.once("brief sneak does not flicker", () -> q.require(lit(cell, 15), "dimmed too soon"));
        q.until("held sneak dims light", 5, () -> lit(cell, 6));
        q.once("uncover", () -> q.sneak(q.one, false));
        q.until("full brightness returns", 6, () -> {
            if (lit(cell, 15)) return true;
            if (q.elapsed == 5) q.log("ILLUMINATION live=" + q.live(name) + " sneak=" + q.one.isSneaking()
                    + " eye=" + q.one.getEyeLocation().getBlock().equals(cell) + " cell=" + cell.getBlockData()
                    + " temp=" + TempBlock.isTempBlock(cell) + " tremor=" + q.live("Tremorsense"));
            return false;
        });
        q.once("step across a cell boundary", () -> {
            q.face(q.one, q.at(8.5, 1, 4.5), null);
            moved = q.one.getEyeLocation().getBlock();
            q.require(!cell.equals(moved), "eye cell unchanged");
        });
        q.until("transfer light and unregister previous cell", 5, () -> clear(cell) && lit(moved, 15));
        q.once("occupy both hands", () -> {
            q.one.getInventory().setItemInMainHand(new ItemStack(Material.STONE));
            q.one.getInventory().setItemInOffHand(new ItemStack(Material.STONE));
        });
        q.until("restore both light cells", 4, () -> !q.live(name) && clear(moved) && clear(cell));
    }

    private void crescents() {
        String name = "TwinCrescents";
        Contacts contacts = new Contacts();
        q.group(name);
        q.once("start veto leaves both blades unspent", () -> {
            q.bind(name);
            before = Stamina.remaining(q.one);
            q.veto(name);
            q.punch(q.one);
            q.veto(null);
            q.require(!q.live(name) && !cooling(name), "vetoed blades active");
            spent(0);
        });
        q.once("obstruct only the left lane", () -> {
            for (int y = 1; y <= 4; y++) q.put(q.b(6, y, 8), Material.STONE);
            target = cow(8.8, 1.6, 10);
            other = cow(6.2, 1.6, 10);
            contacts.watch(name, target);
            q.punch(q.one);
            q.require(q.active(TwinCrescents.class).getLocations().size() == 14 && cooling(name), "missing blades");
            spent(28);
        });
        q.until("both blades diverge in flight", 4, () -> {
            var points = q.active(TwinCrescents.class).getLocations();
            return points.stream().anyMatch(at -> at.getX() < 7) && points.stream().anyMatch(at -> at.getX() > 8);
        });
        q.until("surviving blade burns the exposed target", 9, () -> {
            if (q.hits(name, target) == 0) return false;
            var points = q.active(TwinCrescents.class).getLocations();
            q.require(points.size() == 7 && points.stream().allMatch(at -> at.getX() > 7.5)
                    && target.getHealth() < 10 && target.getFireTicks() > 0, "wrong surviving blade or contact");
            return true;
        });
        q.until("expire at range", 11, () -> !q.live(name));
        q.once("no repeated hits or wall penetration", () -> {
            spared(name, other);
            contacts.oneStrike();
            q.require(q.b(6, 2, 8).getType() == Material.STONE, "crescent modified wall");
        });
    }

    private void span(boolean interrupt) {
        String name = "LightningSpan";
        q.group(interrupt ? "LightningSpan interrupted" : name);
        q.once("mark one exposed face for free", () -> {
            q.edit("Abilities.Fire.Lightning.ChainArcChance", 0.0);
            q.edit("Abilities.Fire.Lightning.StunChance", 0.0);
            q.bind(name);
            q.put(q.b(5, 2, 9), Material.STONE);
            q.put(q.b(9, 2, 9), Material.STONE);
            q.aim(q.one, q.at(5.5, 2.55, 9.1));
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            var span = q.active(LightningSpan.class);
            mark = span.getLocation();
            q.require(span.holding() && mark.getBlockX() == 5 && mark.getBlockZ() == 8 && !cooling(name),
                    "wrong first anchor " + mark);
            spent(0);
        });
        if (interrupt) {
            q.once("switch slots to abandon mark", () -> {
                q.slot(q.one, 2);
                q.require(!q.live(name) && !cooling(name), "mark survived slot change");
                spent(0);
                q.slot(q.one, 1);
            });
            q.once("mark again", () -> q.punch(q.one));
        }
        q.once("duplicate mark does not pay", () -> {
            q.punch(q.one);
            q.require(q.active(LightningSpan.class).holding() && !cooling(name), "zero-length discharge");
            spent(0);
        });
        q.once("second face launches the lead", () -> {
            q.aim(q.one, q.at(9.5, 2.55, 9.1));
            target = cow(7.5, 1.8, 8.9);
            other = cow(7.5, 1.8, 10.9);
            q.punch(q.one);
            var span = q.active(LightningSpan.class);
            q.require(!span.holding() && cooling(name) && span.getLocation().distanceSquared(mark) > 4,
                    "missing lead flight");
            spent(32);
        });
        q.until("lead reaches the original mark", 5, () -> q.active(name).getLocation().distanceSquared(mark) < .001);
        q.waitTicks(4);
        q.once("warning is harmless", () -> {
            q.active(name);
            spared(name, target);
            if (interrupt) q.put(q.b(9, 2, 9), Material.AIR);
        });
        if (interrupt) {
            q.until("lost anchor cancels before discharge", 3, () -> !q.live(name));
            q.waitTicks(6);
            q.once("no delayed strike after cancellation", () -> {
                spared(name, target);
                q.require(cooling(name), "lost paid cooldown");
            });
        } else {
            q.until("bolt hits the warned line", 10, () -> q.hits(name, target) == 1 && target.getHealth() < 10);
            q.until("discharge retires", 32, () -> !q.live(name));
            q.once("single hit without stray arc", () -> {
                spared(name, other);
                q.require(q.hits(name, target) == 1, "repeat lightning damage");
            });
        }
    }

    private void ski() {
        q.group("FireSki");
        q.once("select FireJet above clear ground", () -> {
            q.bind("FireJet");
            q.face(q.one, q.at(7.5, 6, 4.5), null);
        });
        q.until("airborne", 12, () -> !q.one.isOnGround());
        q.once("motion veto prevents payment or fallback", () -> {
            q.sneak(q.one, true);
            before = Stamina.remaining(q.one);
            q.vetoVelocity(true);
            q.punch(q.one);
            q.vetoVelocity(false);
            q.require(!q.live("FireSki") && !q.live("FireJet") && !q.one.getAllowFlight()
                    && !cooling("FireSki") && !cooling("FireJet"), "veto leaked motion or jet");
            spent(0);
        });
        q.once("sneak punch starts horizontal ski", () -> {
            target = cow(7.5, 4.4, 5);
            q.punch(q.one);
            var motion = q.one.getVelocity();
            q.require(q.active(FireSki.class).isFlying() && q.one.getAllowFlight() && !q.one.isFlying()
                    && !q.live("FireJet") && motion.getZ() > .5 && Math.abs(motion.getY()) <= .2
                    && Stamina.remaining(q.one) < before, "ski motion or charge " + motion);
            q.sneak(q.one, false);
        });
        q.until("jets ignite below after sneak release", 4, () -> q.live("FireSki") && target.getFireTicks() > 0);
        q.once("next punch cancels without starting FireJet", () -> {
            q.punch(q.one);
            q.require(!q.live("FireSki") && !q.live("FireJet"), "ski did not consume cancellation input");
        });
        q.until("flight permission restored", 4, () -> !q.one.getAllowFlight() && !q.one.isFlying());
    }

    private void breath() {
        String name = "FireBreath";
        Contacts contacts = new Contacts();
        q.group(name);
        q.once("hold sneak to breathe toward cover", () -> {
            q.bind(name);
            target = cow(7.5, 1.6, 9.5);
            other = cow(7.5, 1.6, 12.5);
            contacts.watch(name, target);
            for (int y = 1; y <= 4; y++) q.put(q.b(7, y, 11), Material.STONE);
            q.sneak(q.one, true);
            q.active(FireBreath.class);
            q.require(!cooling(name), "cooldown started during breath");
        });
        q.once("stream starts short", () -> {
            q.require(q.active(name).getLocation().getZ() < 6, "instant full reach");
            spared(name, target);
        });
        q.until("advancing breath damages and ignites", 8,
                () -> q.hits(name, target) > 0 && target.getHealth() < 10 && target.getFireTicks() > 0);
        q.until("stream approaches cover", 5, () -> q.active(name).getLocation().getZ() > 10.2);
        q.waitTicks(2);
        q.once("solid cover and hit interval hold", () -> {
            double head = q.active(name).getLocation().getZ();
            q.require(head < 11, "breath crossed cover at z=" + head);
            contacts.oneStrike();
            spared(name, other);
            q.sneak(q.one, false);
        });
        q.until("sneak release ends breath and starts cooldown", 3, () -> !q.live(name) && cooling(name));
    }
}
