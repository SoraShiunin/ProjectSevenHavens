package checks;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Display;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.earthbending.EarthLayers;
import com.projectsevenhavens.earthbending.EarthSphere;
import com.projectsevenhavens.earthbending.SandDome;
import com.projectsevenhavens.earthbending.SandSurge;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.SurgeWave;

/** Drive the public gestures. Inspect live shots, the actual bodies they hit and the ground they leave. */
final class EarthChecks {
    private final WildsCheck q;
    private Cow target, other;
    private long lastBurst;

    private EarthChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var earth = new EarthChecks(q);
        earth.kick();
        earth.launch();
        earth.line();
        earth.shards();
        earth.toss();
        earth.sphereRefusals();
        earth.sphere(true);
        earth.sphere(false);
        earth.dome();
        earth.surge();
    }

    private Cow cow(double x, double y, double z) {
        Cow cow = q.spawn(q.at(x, y, z), Cow.class);
        cow.setAdult();
        cow.setAI(false);
        cow.setNoDamageTicks(0);
        return cow;
    }

    private void tap() {
        q.sneak(q.one, true);
        q.sneak(q.one, false);
    }

    private void paid(double before, double expected) {
        double actual = before - Stamina.remaining(q.one);
        q.require(Math.abs(actual - expected) < .001, "stamina debit " + actual + " expected " + expected);
    }

    private static boolean clean(Block cell, Material material) {
        return cell.getType() == material && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell);
    }

    private static boolean borrowed(Block cell, CoreAbility owner) {
        var layer = TempBlock.get(cell);
        return cell.getType().isAir() && layer != null && layer.isExposed()
                && layer.getAbility().orElse(null) == owner && TempBlock.getAll(cell).size() == 1;
    }

    private void kick() {
        q.group("EarthKick");
        q.once("permission denial leaves the source alone", () -> {
            q.bind("EarthKick");
            q.permission(q.one, "bending.ability.EarthKick", false);
            q.top(q.one, q.b(7,0,6));
            double before = Stamina.remaining(q.one);
            tap();
            paid(before, 0);
            q.require(!q.live("EarthKick") && !q.bp(q.one).isOnCooldown("EarthKick")
                    && q.displays() == 0 && clean(q.b(7,0,6), Material.STONE), "denied kick");
        });
        q.once("tap at a near face launches one fan", () -> {
            q.permission(q.one, "bending.ability.EarthKick", true);
            q.top(q.one, q.b(7,0,6));
            target = cow(7.5,1,8.5);
            other = cow(9,1,8.5);
            double before = Stamina.remaining(q.one);
            tap();
            var kick = q.active("EarthKick");
            q.require(kick.getLocations().size() == 9 && q.displays() == 9
                    && q.bp(q.one).isOnCooldown("EarthKick"), "missing full fan");
            paid(before, 24);
        });
        q.until("fragments rise and advance", 3, () -> q.active("EarthKick").getLocations().stream()
                .anyMatch(at -> at.getZ() > 7 && at.getY() > q.floor + 1.6));
        q.until("nine single hits without splash or excavation", 8, () -> {
            if (q.live("EarthKick")) return false;
            q.require(q.hits("EarthKick", target) == 9 && target.getHealth() == 5.5
                    && q.hits("EarthKick", other) == 0 && other.getHealth() == 10,
                    "fan hits=" + q.hits("EarthKick", target) + " health=" + target.getHealth() + " beside=" + other.getHealth());
            q.require(q.displays() == 0 && clean(q.b(7,0,6), Material.STONE), "kick residue");
            return true;
        });
    }

    // SourceFocus orbits are private to the caster and can outlast the cast by eight ticks.
    // Count public models during play, but keep the all-display checks at teardown.
    private long publicDisplays() {
        return q.world.getEntitiesByClass(Display.class).stream()
                .filter(d -> d.isValid() && d.isVisibleByDefault()).count();
    }

    private void eruption(Block cap, Location burst) {
        int models = 0, chips = 0;
        for (var piece : q.world.getEntitiesByClass(BlockDisplay.class)) {
            if (!piece.isValid() || !piece.isVisibleByDefault()) continue;
            var size = piece.getTransformation().getScale();
            q.require(piece.getBlock().getMaterial() == Material.STONE && !piece.isPersistent() && !piece.hasGravity(),
                    "unexpected eruption display " + piece.getBlock());
            if (piece.getScoreboardTags().contains("psh.debris")) {
                // EarthLine progresses before the fixture and its chips can already have flown one step.
                q.require(size.x() > 0 && size.y() > 0 && size.z() > 0 && FireChecks.tiny(piece)
                        && piece.getLocation().distanceSquared(burst) < .36, "oversized or misplaced stone chip");
                chips++;
            } else {
                q.require(piece.getLocation().getBlock().equals(cap) && size.x() == 1 && size.y() == 1 && size.z() == 1,
                        "wrong rising stone at " + piece.getLocation().toVector() + " size=" + size);
                models++;
            }
        }
        q.require(models == 1 && chips == 14 && publicDisplays() == 15, "rupture models=" + models + " chips=" + chips);
        lastBurst = CoreAbility.getCurrentTick();
    }

    private void checkChipExpiry() {
        if (CoreAbility.getCurrentTick() - lastBurst >= 14)
            q.require(q.world.getEntitiesByClass(BlockDisplay.class).stream().noneMatch(piece ->
                    piece.isValid() && piece.getScoreboardTags().contains("psh.debris")), "stone chips outlived 14 ticks");
    }

    private void launch() {
        q.group("EarthLaunch cancel");
        q.once("hold over exposed ground", () -> {
            q.bind("EarthLaunch");
            q.top(q.one, q.b(7,0,8));
            q.sneak(q.one, true);
            q.active("EarthLaunch");
        });
        q.until("show charge before payment", 5, () -> publicDisplays() == 5 && Stamina.remaining(q.one) == Stamina.maximum());
        q.once("releasing sneak cancels", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("EarthLaunch") && publicDisplays() == 0 && q.bp(q.one).isOnCooldown("EarthLaunch")
                    && Stamina.remaining(q.one) == Stamina.maximum(), "cancel left a charge or spent stamina");
        });
        q.until("private focus expires after cancellation", 10, () -> q.displays() == 0);

        q.group("EarthLaunch");
        q.once("hold for full charge", () -> {
            q.edit("Abilities.Earth.EarthLaunch.Charge", 4);
            q.bind("EarthLaunch");
            q.top(q.one, q.b(7,0,8));
            q.sneak(q.one, true);
        });
        q.until("charged ground", 8, () -> q.active("EarthLaunch").getRunningTicks() >= 4 && publicDisplays() == 5);
        q.once("punch ruptures only under grounded bodies", () -> {
            var grounded = cow(8.5,1,8.5);
            var airborne = cow(6.5,2,8.5);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            paid(before, 28);
            var motion = grounded.getVelocity();
            q.require(grounded.getHealth() == 5 && q.hits("EarthLaunch", grounded) == 1
                    && motion.getX() > .5 && motion.getY() > .5,
                    "grounded health=" + grounded.getHealth() + " impulse=" + motion);
            q.require(airborne.getHealth() == 10 && airborne.getVelocity().lengthSquared() < .001
                    && q.bp(q.one).isOnCooldown("EarthLaunch"), "wrong rupture footprint");
            eruption(q.b(8,0,8), q.at(7.5,1.1,8.5));
            q.sneak(q.one, false);
        });
        q.until("rising cap retires with intact ground", 18, () -> {
            checkChipExpiry();
            return !q.live("EarthLaunch") && q.displays() == 0 && clean(q.b(8,0,8), Material.STONE);
        });
    }

    private void line() {
        q.group("EarthLine");
        q.once("select without excavating", () -> {
            q.edit("Abilities.Earth.EarthLine.Range", 5);
            q.edit("Abilities.Earth.EarthLine.TrailRevert", 9);
            q.edit("Properties.Terrain.RecoveryTime", 600L);
            q.bind("EarthLine");
            q.top(q.one, q.b(7,0,7));
            double before = Stamina.remaining(q.one);
            tap();
            paid(before, 0);
            q.require(!q.active("EarthLine").isCollidable() && publicDisplays() == 0 && q.displays() == 2
                    && clean(q.b(7,0,7), Material.STONE), "premature eruption");
        });
        q.once("punch straight ahead", () -> {
            q.aim(q.one, q.one.getEyeLocation().add(0,0,5));
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            paid(before, 24);
            q.require(borrowed(q.b(7,0,7), q.active("EarthLine")) && q.bp(q.one).isOnCooldown("EarthLine"),
                    "unpaid or missing start cell");
        });
        q.until("hold sneak to bend the next eruption east", 5, () -> {
            if (!borrowed(q.b(7,0,8), q.active("EarthLine"))) return false;
            eruption(q.b(7,0,8), q.at(7.5,.8,8.5));
            q.protect(q.b(11,0,8));
            q.sneak(q.one, true);
            // End a five-block level ray directly east of the first eruption, even as the eye drops on sneak.
            q.aim(q.one, q.one.getEyeLocation().add(3,0,4));
            target = cow(10.5,1,8.5);
            other = cow(7.5,1,11.5);
            return true;
        });
        q.until("follow the turn and stop at protection", 12, () -> {
            if (!q.b(10,0,8).getType().isAir()) return false;
            q.require(q.b(8,0,8).getType().isAir() && q.b(9,0,8).getType().isAir(), "disconnected trail");
            lastBurst = CoreAbility.getCurrentTick();
            q.sneak(q.one, false);
            return true;
        });
        q.until("one hit per target and full trail recovery", 45, () -> {
            checkChipExpiry();
            q.require(clean(q.b(11,0,8), Material.STONE) && clean(q.b(7,0,9), Material.STONE), "crossed boundary");
            if (q.live("EarthLine")) return false;
            q.require(q.hits("EarthLine", target) == 1 && target.getHealth() == 6.5 && other.getHealth() == 10,
                    "line hits=" + q.hits("EarthLine", target) + " health=" + target.getHealth() + " ahead=" + other.getHealth());
            for (int x = 7; x <= 10; x++) if (!clean(q.b(x,0,8), Material.STONE)) return false;
            return clean(q.b(7,0,7), Material.STONE) && q.displays() == 0;
        });
    }

    private void shards() {
        q.group("EarthShard cancel");
        q.once("an early punch cannot launch a rising shard", () -> {
            q.bind("EarthShard");
            q.bp(q.one).getAbilities().put(2, "EarthKick");
            q.top(q.one, q.b(7,0,7));
            double before = Stamina.remaining(q.one);
            tap();
            q.punch(q.one);
            paid(before, 0);
            q.require(borrowed(q.b(7,0,7), q.active("EarthShard")) && q.displays() == 1
                    && !q.bp(q.one).isOnCooldown("EarthShard"), "premature shard launch");
        });
        q.once("slot change returns the unpaid shard", () -> {
            q.slot(q.one, 2);
            q.require(!q.live("EarthShard") && q.displays() == 0 && clean(q.b(7,0,7), Material.STONE),
                    "lost source on slot change");
        });

        q.group("EarthShard blocked release");
        q.once("lift a shard in the open", () -> {
            q.bind("EarthShard");
            q.top(q.one, q.b(7,0,7));
            tap();
        });
        q.until("ready before the wall goes up", 15, () -> q.active("EarthShard").getRunningTicks() >= 11);
        q.once("a hidden shard cannot launch from behind a new wall", () -> {
            q.put(q.b(7,2,6), Material.STONE);
            q.aim(q.one, q.one.getEyeLocation().add(0,0,12));
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            paid(before, 0);
            q.require(!q.live("EarthShard") && !q.bp(q.one).isOnCooldown("EarthShard")
                    && q.displays() == 0 && clean(q.b(7,0,7), Material.STONE), "hidden piece shot or was consumed");
        });

        q.group("EarthShard");
        q.once("tap separate stone and metal sources", () -> {
            q.edit("Properties.Terrain.RecoveryTime", 800L);
            q.bind("EarthShard");
            q.put(q.b(9,0,7), Material.IRON_BLOCK);
            q.top(q.one, q.b(7,0,7));
            tap();
        });
        q.once("second tap adds to the same held volley", () -> {
            var volley = q.active("EarthShard");
            q.top(q.one, q.b(9,0,7));
            tap();
            q.require(q.active("EarthShard") == volley && q.displays() == 2 && !volley.isCollidable()
                    && borrowed(q.b(7,0,7), volley) && borrowed(q.b(9,0,7), volley)
                    && Stamina.remaining(q.one) == Stamina.maximum(), "split, missing or paid held volley");
        });
        q.until("rise to eye height", 15, () -> {
            var volley = q.active("EarthShard");
            return volley.getRunningTicks() >= 11 && Math.abs(volley.getLocation().getY() - q.one.getEyeLocation().getY()) < .05;
        });
        q.once("one punch launches both parallel shards", () -> {
            q.aim(q.one, q.one.getEyeLocation().add(0,0,12));
            target = cow(7.5,1.6,11.5);
            other = cow(9.5,1.6,11.5);
            q.face(q.two, q.at(8.5,1.6,11.5), null);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            paid(before, 20);
            var shots = q.active("EarthShard").getLocations();
            q.require(shots.size() == 2 && shots.stream().allMatch(at -> at.getY() > q.floor + 2.2)
                    && q.bp(q.one).isOnCooldown("EarthShard"), "ready shards " + shots);
        });
        q.until("material damage and a clean miss between shards", 12, () -> {
            if (q.live("EarthShard")) return false;
            q.require(q.hits("EarthShard", target) == 1 && q.hits("EarthShard", other) == 1
                    && target.getHealth() == 9.5 && other.getHealth() == 7.5 && q.two.getHealth() == 20,
                    "stone=" + target.getHealth() + " metal=" + other.getHealth() + " between=" + q.two.getHealth());
            return q.displays() == 0;
        });
        q.until("both paid sources recover", 20, () -> clean(q.b(7,0,7), Material.STONE)
                && clean(q.b(9,0,7), Material.IRON_BLOCK));
    }

    private void toss() {
        q.group("Toss");
        q.once("place a falling target and an airborne bystander", () -> {
            // Toss requires native ground contact at selection and again when the warning ends.
            target = q.spawn(q.at(7.5,1.15,9.5), Cow.class);
            target.setAdult();
            target.setAware(false);
            target.setGravity(true);
            target.setNoDamageTicks(0);
            other = cow(9.5,2,9.5);
        });
        q.until("target settles on stone", 12, () -> target.isOnGround()
                && Math.abs(target.getLocation().getY() - q.floor - 1) < .001);
        q.once("EarthBlast punch", () -> {
            q.edit("Abilities.Earth.Toss.Duration", 400L);
            q.bind("EarthBlast");
            q.bp(q.one).getAbilities().put(2, "Catapult");
            q.punch(q.one);
        });
        q.once("hold EarthBlast then switch to Catapult", () -> {
            q.sneak(q.one, true);
            q.slot(q.one, 2);
            q.require(!q.live("Toss"), "Toss before release");
        });
        q.once("release toward a landing cell", () -> {
            q.top(q.one, q.b(7,0,14));
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, false);
            paid(before, 0);
            q.require(q.active("Toss").getLocation().getBlock().equals(q.b(7,0,14))
                    && !q.bp(q.one).isOnCooldown("Toss"), "wrong warning destination or premature cooldown");
        });
        q.until("eight-tick warning then one paid throw", 10, () -> {
            var toss = q.active("Toss");
            var motion = target.getVelocity();
            if (!q.bp(q.one).isOnCooldown("Toss")) {
                paid(Stamina.maximum(), 0);
                q.require(target.isOnGround() && motion.getY() <= 0 && Math.abs(motion.getZ()) < .01,
                        "early Toss impulse " + motion);
                return false;
            }
            paid(Stamina.maximum(), 24);
            q.require(toss.getRunningTicks() >= 8 && toss.getLocation().getBlock().equals(q.b(7,0,14))
                    && motion.getY() > .5 && motion.getZ() > .5 && Math.abs(motion.getX()) < .01
                    && target.getHealth() == 10 && other.getHealth() == 10 && other.getVelocity().lengthSquared() < .001,
                    "wrong launch " + motion + " destination " + toss.getLocation());
            return true;
        });
        q.until("two temporary steps behind the thrown target", 10, () -> !q.live("Toss")
                && EarthLayers.settledSource(q.b(7,2,8)) && EarthLayers.settledSource(q.b(7,1,8))
                && EarthLayers.settledSource(q.b(7,1,7)) && clean(q.b(7,2,7), Material.AIR));
        q.until("steps and excavations revert", 15, () -> {
            for (int z = 7; z <= 8; z++) for (int y = -1; y <= 2; y++)
                if (!clean(q.b(7,y,z), y <= 0 ? Material.STONE : Material.AIR)) return false;
            return true;
        });
    }

    private enum Footing { EARTH, GLASS, PROTECTED }

    private void sphereArena(String label) {
        q.group(label);
        q.once("stand on earth with a valid armor target ahead", () -> {
            q.edit("Abilities.Earth.EarthSphere.Formation", 4);
            q.bind("EarthSurf");
            q.bp(q.one).getAbilities().put(2, "EarthArmor");
            q.top(q.one, q.b(7,0,7));
        });
        q.until("feet on support", 12, () -> q.one.isOnGround());
    }

    private void footing(Footing type) {
        Block under = q.b(7,0,4);
        q.put(under, type == Footing.GLASS ? Material.GLASS : Material.STONE);
        q.protect(type == Footing.PROTECTED ? under : null);
    }

    private void noComponents(Footing type) {
        var profile = q.bp(q.one);
        q.require(!q.live("EarthSurf") && !q.live("EarthArmor")
                && !profile.isOnCooldown("EarthSurf") && !profile.isOnCooldown("EarthArmor"),
                "sphere gesture fired a component");
        q.require(clean(q.b(7,0,4), type == Footing.GLASS ? Material.GLASS : Material.STONE)
                && clean(q.b(7,0,7), Material.STONE) && clean(q.b(7,-1,7), Material.STONE),
                "sphere took support or the aimed armor pair");
    }

    private void unspent(Footing type) {
        noComponents(type);
        q.require(!q.live("EarthSphere") && !q.bp(q.one).isOnCooldown("EarthSphere")
                && q.displays() == 0 && Stamina.remaining(q.one) == Stamina.maximum(),
                "unexpected shell, cooldown or debit: stamina=" + Stamina.remaining(q.one));
    }

    private void rejectedSphere(Footing down, Footing up) {
        q.once("hold on " + down + " then switch to EarthArmor", () -> {
            q.bind("EarthSurf");
            footing(down);
            q.sneak(q.one, true);
            q.slot(q.one, 2);
            unspent(down);
        });
        q.once("reject " + down + " to " + up + " on release", () -> {
            footing(up);
            q.sneak(q.one, false);
            unspent(up);
        });
    }

    private void sphereRefusals() {
        sphereArena("EarthSphere ground checks");
        rejectedSphere(Footing.GLASS, Footing.EARTH);
        rejectedSphere(Footing.PROTECTED, Footing.EARTH);
        rejectedSphere(Footing.EARTH, Footing.GLASS);
        rejectedSphere(Footing.EARTH, Footing.PROTECTED);

        sphereArena("EarthSphere veto");
        q.once("cancel an otherwise valid release", () -> {
            q.sneak(q.one, true);
            q.slot(q.one, 2);
            q.veto("EarthSphere");
            try { q.sneak(q.one, false); } finally { q.veto(null); }
            unspent(Footing.EARTH);
        });
    }

    private void sphere(boolean slotExit) {
        sphereArena(slotExit ? "EarthSphere slot exit" : "EarthSphere");
        q.once("hold sneak on EarthSurf", () -> {
            q.sneak(q.one, true);
            unspent(Footing.EARTH);
        });
        q.once("switch to EarthArmor without releasing", () -> {
            q.slot(q.one, 2);
            q.require(q.one.isSneaking() && "EarthArmor".equals(q.bp(q.one).getBoundAbilityName()), "lost hold");
            unspent(Footing.EARTH);
        });
        q.once("release once for one paid shell", () -> {
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, false);
            paid(before, 30);
            noComponents(Footing.EARTH);
            var sphere = q.active(EarthSphere.class);
            q.require(sphere.getDurability() == 24 && CoreAbility.getAbilities(q.one, EarthSphere.class).size() == 1
                    && q.displays() == 72 && !q.bp(q.one).isOnCooldown("EarthSphere"),
                    "missing or doubled shell, plates=" + q.displays());
        });
        if (!slotExit) {
            q.until("shell forms around the wearer", 7, () -> q.active(EarthSphere.class).getRunningTicks() >= 4);
            q.once("one hostile hit spends shell durability", () -> {
                q.face(q.two, q.at(9.5,1,4.5), q.one.getEyeLocation());
                var sphere = q.active(EarthSphere.class);
                q.one.damage(4, q.two);
                q.require(q.one.getHealth() == 20 && sphere.getDurability() == 20,
                        "health=" + q.one.getHealth() + " durability=" + sphere.getDurability());
            });
            q.until("shed damaged plates", 3, () -> q.displays() == 60);
        }
        q.once(slotExit ? "leave during formation" : "dismiss on EarthArmor without casting armor", () -> {
            var sphere = q.active(EarthSphere.class);
            double before = Stamina.remaining(q.one);
            if (slotExit) q.slot(q.one, 1);
            else tap();
            paid(before, 0);
            noComponents(Footing.EARTH);
            q.require(sphere.isRemoved() && !q.live("EarthSphere") && q.displays() == 0
                    && q.bp(q.one).isOnCooldown("EarthSphere"), "sphere not dismissed");
        });
        q.once("cooldown blocks a fresh hold and release", () -> {
            q.slot(q.one, 1);
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.slot(q.one, 2);
            q.sneak(q.one, false);
            paid(before, 0);
            noComponents(Footing.EARTH);
            q.require(!q.live("EarthSphere") && q.displays() == 0 && q.bp(q.one).isOnCooldown("EarthSphere"),
                    "shell recast during cooldown");
        });
    }

    private void dome() {
        q.group("SandDome");
        q.once("ordinary stone cannot supply a dome", () -> {
            q.edit("Abilities.Earth.SandDome.Formation", 5);
            q.edit("Abilities.Earth.SandDome.Collapse", 8);
            q.bind("SandDome");
            double before = Stamina.remaining(q.one);
            tap();
            paid(before, 0);
            q.require(!q.live("SandDome") && q.displays() == 0, "formed without sand");
        });
        q.once("hold near red sand and try an early punch", () -> {
            q.put(q.b(7,0,4), Material.RED_SAND);
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.punch(q.one);
            paid(before, 32);
            q.require(!q.active(SandDome.class).isHardened() && q.displays() == 0
                    && clean(q.b(7,4,4), Material.AIR), "early punch created sand or sandstone");
        });
        q.until("loose sand stays particle-only before and after formation", 9, () -> {
            var dome = q.active(SandDome.class);
            q.require(!dome.isHardened() && clean(q.b(7,4,4), Material.AIR)
                    && clean(q.b(7,0,4), Material.RED_SAND), "premature sandstone or lost deposit");
            q.require(q.displays() == 0, "unexpected sand display at tick " + dome.getRunningTicks());
            return dome.getRunningTicks() >= 7;
        });
        q.once("punch hardens exactly once", () -> {
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            q.punch(q.one);
            paid(before, 20);
            var dome = q.active(SandDome.class);
            q.require(dome.isHardened() && q.displays() == 0, "expected only real temporary sandstone");
            q.require(clean(q.b(7,1,4), Material.AIR) && clean(q.b(7,2,4), Material.AIR), "filled the center");
            for (Block cell : java.util.List.of(q.b(7,4,4), q.b(4,1,4), q.b(10,1,4), q.b(7,1,1), q.b(7,1,7)))
                q.require(cell.getType() == Material.RED_SANDSTONE && TempBlock.isTempBlock(cell)
                        && TempBlock.get(cell).getAbility().orElse(null) == dome && TempBlock.getAll(cell).size() == 1,
                        "missing or doubled sandstone " + cell.getLocation().toVector());
            q.sneak(q.one, false);
        });
        q.until("dissolve from the top", 5, () -> clean(q.b(7,4,4), Material.AIR)
                && q.b(4,1,4).getType() == Material.RED_SANDSTONE && q.bp(q.one).isOnCooldown("SandDome"));
        q.until("every temporary shell cell retires", 11, () -> {
            if (q.live("SandDome")) return false;
            for (int x = 4; x <= 10; x++) for (int y = 1; y <= 4; y++) for (int z = 1; z <= 7; z++)
                q.require(clean(q.b(x,y,z), Material.AIR), "sandstone residue " + x + "/" + y + "/" + z);
            return q.displays() == 0 && clean(q.b(7,0,4), Material.RED_SAND);
        });
    }

    private void raiseSand() {
        q.bind("SandSurge");
        for (int x = 6; x <= 9; x++) q.put(q.b(x,0,8), Material.SAND);
        q.top(q.one, q.b(7,0,8));
        double before = Stamina.remaining(q.one);
        tap();
        paid(before, 28);
        var surge = q.active(SandSurge.class);
        q.require(surge.getSourceBlock().equals(q.b(7,0,8)) && surge.getLocations().size() == 20
                && publicDisplays() == 20 && q.bp(q.one).isOnCooldown("SandSurge"), "wrong surge dimensions");
    }

    private void surge() {
        q.group("SandSurge");
        q.once("tap an intact four-block sand line", () -> {
            q.edit("Abilities.Earth.SandSurge.Range", 5);
            raiseSand();
        });
        q.until("punch the rising sand toward the target", 4, () -> {
            var surge = q.active(SandSurge.class);
            if (surge.getLocations().stream().noneMatch(at -> at.getY() > q.floor + 1.8)) return false;
            q.aim(q.one, q.one.getEyeLocation().add(0,0,12));
            target = cow(7.5,1,11.5);
            other = cow(11,1,11.5);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            paid(before, 0);
            return true;
        });
        q.until("throw crosses the original line", 5, () -> q.active(SandSurge.class).getLocations().stream()
                .anyMatch(at -> at.getZ() > 9.5));
        q.until("only contact damages and blinds", 10, () -> q.hits("SandSurge", target) > 0 && target.getHealth() < 10
                && target.hasPotionEffect(PotionEffectType.BLINDNESS));
        q.until("no sand duplicates or missed-target effects", 15, () -> {
            if (q.live("SandSurge")) return false;
            q.require(other.getHealth() == 10 && !other.hasPotionEffect(PotionEffectType.BLINDNESS), "lateral splash");
            for (int x = 6; x <= 9; x++)
                q.require(clean(q.b(x,0,8), Material.SAND) && clean(q.b(x,1,8), Material.AIR), "changed donor " + x);
            return q.displays() == 0;
        });

        q.group("SandSurge heavy impact");
        q.once("select water for opposing Surge", () -> {
            q.bind(q.two, "Surge", 1);
            // A center ray clips the stone lip. Select the exposed face of a full water source.
            Block supply = q.b(10,0,10);
            q.put(supply, Material.WATER);
            q.top(q.two, supply);
            q.sneak(q.two, true);
            var wave = q.active(q.two, SurgeWave.class);
            q.require(supply.equals(wave.getSourceBlock()) && !wave.isProgressing(), "wrong Surge selection");
        });
        q.once("Surge disperses three columns and spares the fourth", () -> {
            raiseSand();
            var sand = q.active(SandSurge.class);
            var point = sand.getLocations().stream().filter(at -> at.getBlockX() == 9).findFirst().orElseThrow();
            q.aim(q.two, point);
            q.punch(q.two);
            var wave = q.active(q.two, SurgeWave.class);
            q.require(wave.isCollidable() && clean(q.b(10,0,10), Material.WATER), "Surge launch or supply lost");
            // Pin contact before random grain drift. Heavy pairs have both removal flags clear.
            var hit = new AbilityCollisionEvent(new Collision(sand, wave, false, false, point, point.clone()));
            Bukkit.getPluginManager().callEvent(hit);
            q.require(!hit.isCancelled(), "direct Surge contact rejected");
            sand.handleCollision(hit.getCollision());
            var left = sand.getLocations();
            q.require(left.size() == 5 && left.stream().allMatch(at -> at.getBlockX() == 6)
                    && publicDisplays() == 5 && wave.isCollidable(), "remaining sand=" + left.size());
            var miss = new AbilityCollisionEvent(new Collision(sand, wave, false, false, left.getFirst(), point));
            Bukkit.getPluginManager().callEvent(miss);
            q.require(miss.isCancelled(), "Surge contact accepted three blocks away");
        });
    }
}
