package checks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.firebending.FireBlastCharged;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.firebending.combustion.Combustion;
import com.projectsevenhavens.firebending.lightning.ChargeBolt;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import org.bukkit.Axis;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Drive the fire recipes and bound attacks through ordinary player inputs. */
final class FireChecks {
    private final WildsCheck q;
    private CoreAbility cast;
    private Cow target, neighbor, dry;
    private double before;
    private Block crater;
    private FireJet jet;
    private long jetDuration;
    private double jetSpeed;
    private ChargeBolt bolts;

    private FireChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var fire = new FireChecks(q);
        for (Flight mode : Flight.values()) fire.combustion(mode);
        fire.comet();
        fire.wave();
        fire.breath();
        fire.rush();
        fire.columns();
        fire.bolts();
        fire.field();
    }

    private Cow cow(double x, double y, double z) {
        Cow cow = q.spawn(q.at(x, y, z), Cow.class);
        cow.setAI(false);
        return cow;
    }

    private void recipe(String first, String second) {
        q.bind(first);
        q.bp(q.one).getAbilities().put(2, second);
    }

    private void tap() {
        q.sneak(q.one, true);
        q.sneak(q.one, false);
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }

    private void spent(double cost) {
        double actual = before - Stamina.remaining(q.one);
        q.require(Math.abs(actual - cost) < .001, "stamina debit " + actual + " expected " + cost);
    }

    private void clear(String name) {
        q.require(!q.live(name) && q.displays() == 0, name + " still active or left a display");
    }

    static List<BlockDisplay> debris(WildsCheck q) {
        var pieces = q.world.getEntitiesByClass(BlockDisplay.class).stream().filter(BlockDisplay::isValid).toList();
        q.require(!pieces.isEmpty() && pieces.size() == q.displays(), "expected only block debris");
        for (var piece : pieces) {
            var size = piece.getTransformation().getScale();
            q.require(piece.getScoreboardTags().contains("psh.debris") && !piece.isPersistent() && !piece.hasGravity()
                    && (tiny(piece) ? piece.getBrightness() != null && piece.getBrightness().getBlockLight() == 13
                            : piece.getBrightness() == null)
                    && !piece.getBlock().getMaterial().isAir() && size.x() > 0 && size.y() > 0 && size.z() > 0,
                    "invalid fragment or surviving cast display " + piece.getBlock() + " size " + size);
        }
        return pieces;
    }

    static boolean tiny(BlockDisplay piece) {
        var size = piece.getTransformation().getScale();
        return Math.max(size.x(), Math.max(size.y(), size.z())) <= .17;
    }

    static boolean fullPiece(BlockDisplay piece) {
        var size = piece.getTransformation().getScale();
        return Math.min(size.x(), Math.min(size.y(), size.z())) >= .7
                && Math.max(size.x(), Math.max(size.y(), size.z())) <= .95;
    }

    private enum Flight { STOCK, NO_BREAK, STEERED, CURVED }
    private static final String COMBUSTION = "Abilities.Fire.Combustion.";
    private final List<Vector> path = new ArrayList<>();
    private Vector previousTwist;
    private List<AvatarChecks.BeamPose> heldBeam;
    private Combustion beam;
    private Block wall, protectedEdge;
    private Orientable timber;
    private long launchTick, primed;
    private BlockDisplay fragment;
    private Location fragmentStart;

    private void combustion(Flight mode) {
        boolean curve = mode == Flight.CURVED;
        boolean turning = curve || mode == Flight.STEERED;
        int turnTick = 2;
        boolean breaks = mode != Flight.NO_BREAK;
        q.group("Combustion " + mode);
        q.once("bind and begin a free charge", () -> {
            q.permission(q.one, "bending.fire.dayfactor", false);
            q.permission(q.one, "bending.ability.FieryCalm", false);
            q.edit(COMBUSTION + "MinimumCharge", 2);
            q.edit(COMBUSTION + "MaximumCharge", 8);
            q.edit(COMBUSTION + "BreakBlocks", breaks);
            q.edit(COMBUSTION + "RevertTicks", 10);
            q.edit(COMBUSTION + "Radius", 1.9);
            if (!breaks) q.edit(COMBUSTION + "Speed", 50.0);
            if (turning) {
                q.edit(COMBUSTION + "ClassicTargeting", !curve);
                q.edit(COMBUSTION + "CurveDelay", turnTick);
                q.edit(COMBUSTION + "SteeringDuration", 1);
                q.edit(COMBUSTION + "MaximumTurn", 1.5);
                q.edit(COMBUSTION + "Range", 19); // Include the first display frame after the trail fills.
            }
            q.bind("Combustion");
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            beam = q.active(Combustion.class);
            q.require(beam.isPreparing() && beam.getSpeed() == (breaks ? 31.36 : 50), "speed " + beam.getSpeed());
        });
        q.until("release once after minimum charge", 5, () -> {
            spent(0);
            q.require(beam.isPreparing() && q.displays() == 0, "premature beam");
            if (beam.getRunningTicks() < 3) return false;
            q.sneak(q.one, false);
            spent(36);
            q.require(beam.isCollidable() && !cooling("Combustion"), "missing paid flight");
            launchTick = CoreAbility.getCurrentTick();
            path.clear();
            previousTwist = null;
            path.add(beam.getOrigin().toVector());
            if (turning) q.aim(q.one, q.one.getEyeLocation().add(5, 0, 10));
            else {
                // Place the log on the actual forehead line. Only this cell may be excavated.
                int y = beam.getOrigin().getBlockY() - q.floor;
                wall = q.b(7, y, 18);
                protectedEdge = q.b(8, y, 18);
                q.put(wall, Material.STRIPPED_BIRCH_LOG);
                timber = (Orientable) wall.getBlockData();
                timber.setAxis(Axis.X);
                wall.setBlockData(timber, false);
                q.put(protectedEdge, Material.DIAMOND_BLOCK);
                q.protect(protectedEdge);
            }
            if (mode == Flight.STOCK) q.log("COMBUSTION_FLIGHT");
            return true;
        });
        q.until("connected winding strands follow the sampled path", 10, () -> {
            q.require(!beam.isRemoved() && !cooling("Combustion"), "lost cast in flight");
            if (!beam.isCollidable()) {
                if (mode == Flight.STOCK) q.log("COMBUSTION_PRIMED");
                q.require(!turning && path.size() == (breaks ? 8 : 6) && beam.getLocation().getBlockZ() == 17
                        && q.displays() == 0, "unexpected fuse or surviving beam at " + beam.getLocation());
                primed = CoreAbility.getCurrentTick();
                return true;
            }
            Vector head = beam.getLocation().toVector();
            Vector step = head.clone().subtract(path.getLast());
            // progressAll increments the clock after movement. Stride one used flight tick zero.
            long flightTick = CoreAbility.getCurrentTick() - launchTick - 1;
            // Native flight includes one extra collision sample per tick.
            double stride = breaks ? 1.568 * 17 / 16 : 2.6;
            q.require(flightTick == path.size() - 1 && step.getZ() > 0 && step.length() <= stride + .001
                    && (turning && flightTick >= turnTick || step.distance(new Vector(0, 0, stride)) < .001)
                    && (curve || Math.abs(step.length() - stride) < .001),
                    "unexpected stride " + step + " at speed " + beam.getSpeed() + " flight tick " + flightTick);
            path.add(head);
            // Ten stock strides require 30 spans. The oldest six must retire together.
            boolean trimmed = mode == Flight.STEERED && path.size() == 11;
            boolean sample = flightTick % 3 == 0;
            boolean rounded = sample && checkStrands(trimmed);
            if (sample) heldBeam = AvatarChecks.beamPose(q);
            else q.require(heldBeam.equals(AvatarChecks.beamPose(q)), "split trail at tick " + flightTick);
            if (!turning || flightTick < turnTick || curve && head.getX() - path.getFirst().getX() < .25) return false;
            if (curve && !sample) return false;
            if (sample && !trimmed) q.require(rounded, "sharp corner in " + mode + " at flight tick " + flightTick + " stride " + step);
            if (!curve) {
                if (flightTick == turnTick) {
                    q.require(step.getX() > .25, "missing turn at flight tick " + flightTick + " stride " + step);
                    q.log("COMBUSTION_STEERING turn tick=" + flightTick + " stride=" + step);
                    q.aim(q.one, q.one.getEyeLocation().add(-5, 0, 10));
                    return false;
                }
                Vector locked = path.get(turnTick + 1).clone().subtract(path.get(turnTick));
                q.require(step.distance(locked) < .001, "steering continued at flight tick " + flightTick
                        + " locked=" + locked + " actual=" + step);
                if (!trimmed) return false;
                q.log("COMBUSTION_STEERING locked tick=" + flightTick + " stride=" + step);
            }
            q.protect(beam.getLocation().getBlock());
            return true;
        });
        if (turning) {
            q.once("protection cancels the bent flight without a blast", () -> {
                clear("Combustion");
                q.require(beam.isRemoved() && cooling("Combustion"), "protected flight retained its cast");
            });
            q.until("no delayed protected debris", 6, () -> {
                clear("Combustion");
                return q.elapsed == 5;
            });
            return;
        }
        q.until("five-tick fuse then only eligible fragments", 6, () -> {
            long age = CoreAbility.getCurrentTick() - primed;
            q.require(protectedEdge.getType() == Material.DIAMOND_BLOCK && !TempBlock.isTempBlock(protectedEdge),
                    "protected edge excavated");
            if (age < 5) {
                q.require(!beam.isRemoved() && q.displays() == 0 && wall.getBlockData().equals(timber)
                        && !cooling("Combustion"), "premature blast at fuse age " + age);
                return false;
            }
            q.require(age == 5 && beam.isRemoved() && !q.live("Combustion") && cooling("Combustion"),
                    "missing blast or recovery at fuse age " + age);
            var pieces = debris(q);
            q.require(pieces.stream().noneMatch(p -> p.getBlock().getMaterial() == Material.DIAMOND_BLOCK),
                    "debris from a protected block");
            if (breaks) {
                q.require(wall.getType().isAir() && TempBlock.isTempBlock(wall) && pieces.size() == 1
                        && fullPiece(pieces.getFirst()) && pieces.getFirst().getBlock().equals(timber)
                        && pieces.getFirst().getLocation().distance(q.mid(wall)) < .01,
                        "missing exact X-axis log pop, pieces=" + pieces.size() + " wall=" + wall.getBlockData());
            } else {
                q.require(wall.getBlockData().equals(timber) && !TempBlock.isTempBlock(wall)
                        && !TempBlock.hasRecoveryRecord(wall) && pieces.stream().allMatch(FireChecks::tiny)
                        && pieces.stream().anyMatch(p -> p.getBlock().getMaterial() == Material.OCHRE_FROGLIGHT)
                        && pieces.stream().anyMatch(p -> p.getBlock().equals(timber)),
                        "cosmetic blast changed the wall or emitted a full block");
            }
            fragment = pieces.getFirst();
            fragmentStart = fragment.getLocation();
            q.require(q.world.getNearbyEntities(beam.getLocation(), 4, 4, 4,
                    e -> e instanceof FallingBlock || e instanceof Item).isEmpty(), "physical debris or drops");
            return true;
        });
        q.until("debris moves away from its spawn", 3, () -> fragment.isValid()
                && fragment.getLocation().distanceSquared(fragmentStart) > .0001);
        q.until("fragment lifetime and exact terrain restoration", 24, () -> {
            long age = CoreAbility.getCurrentTick() - primed - 5;
            q.require(age <= (breaks ? 14 : 11) || q.displays() == 0, "debris still visible at age " + age);
            return q.displays() == 0 && wall.getBlockData().equals(timber) && !TempBlock.isTempBlock(wall)
                    && !TempBlock.hasRecoveryRecord(wall) && protectedEdge.getType() == Material.DIAMOND_BLOCK;
        });
    }

    // All paths progress south, so transformed face centers can be matched in increasing Z.
    private List<BlockDisplay> strand(List<BlockDisplay> pieces, Material type) {
        return pieces.stream().filter(p -> p.getBlock().getMaterial() == type)
                .sorted(Comparator.comparingDouble(p -> AvatarChecks.renderedCenter(p).getZ())).toList();
    }

    private boolean checkStrands(boolean trimmed) {
        var pieces = q.world.getEntitiesByClass(BlockDisplay.class).stream().filter(BlockDisplay::isValid).toList();
        var core = strand(pieces, Material.SEA_LANTERN);
        var ash = strand(pieces, Material.TUFF);
        var flame = strand(pieces, beam.getFireType());
        q.require(core.size() >= 2 && core.size() <= 24 && core.size() == ash.size() && ash.size() == flame.size()
                && q.displays() == 3 * core.size(), "wrong beam counts " + core.size() + "/" + ash.size() + "/" + flame.size());
        for (var piece : pieces) {
            var size = piece.getTransformation().getScale();
            q.require(piece.getScoreboardTags().contains("psh.beam") && !piece.isPersistent() && !piece.hasGravity()
                    && piece.getTeleportDuration() == 3 && piece.getInterpolationDuration() == 3
                    && piece.getBrightness() != null && piece.getBrightness().getBlockLight() == 15
                    && size.x() > 0 && size.y() > 0 && Math.max(size.x(), size.y()) <= .09 && size.z() > 0,
                    "not a thin lit temporary beam segment " + piece.getBlock() + " size " + size);
        }
        for (var strand : List.of(core, ash, flame)) {
            if (!trimmed) q.require(q.one.getBoundingBox().contains(AvatarChecks.end(strand.getFirst(), 0)),
                    "Combustion begins outside the caster's head");
            for (int i = 1; i < strand.size(); i++) {
                double gap = AvatarChecks.end(strand.get(i - 1), 1).distance(AvatarChecks.end(strand.get(i), 0));
                q.require(gap < .035, "broken " + strand.get(i).getBlock() + " joint " + i + " gap " + gap);
            }
        }
        int first = trimmed ? 2 : 0;
        if (trimmed) q.require(core.size() == 24, "wrong trail length after trimming");
        q.require((!trimmed || AvatarChecks.end(core.getFirst(), 0).distance(path.get(first)) < .035)
                && AvatarChecks.end(core.getLast(), 1).distance(path.getLast()) < .035, "detached or stale beam");
        for (int i = first + 1; i < path.size() - 1; i++) {
            var point = path.get(i);
            q.require(core.stream().anyMatch(c -> AvatarChecks.end(c, 1).distance(point) < .035), "skipped turn " + point);
        }
        Vector initial = null;
        boolean winds = false;
        for (int i = 0; i < core.size(); i++) {
            var center = AvatarChecks.end(core.get(i), 1);
            var a = AvatarChecks.end(ash.get(i), 1).subtract(center);
            var b = AvatarChecks.end(flame.get(i), 1).subtract(center);
            q.require(a.length() > .01 && a.length() < .16 && a.clone().add(b).length() < .035,
                    "filaments off center at " + i + " offsets " + a + "/" + b);
            if (initial == null) initial = a.normalize();
            else if (Math.abs(initial.dot(a.normalize())) < .95) winds = true;
        }
        q.require(winds, "outer filaments did not wind around the core");
        q.require(previousTwist == null || initial.dot(previousTwist) < .99, "stationary twist between ticks");
        previousTwist = initial;
        return checkBends(core);
    }

    // Measure the actual display axes at flown corners. A straight chord per game tick
    // would fit the recorded positions but would still have the full abrupt turn.
    private boolean checkBends(List<BlockDisplay> core) {
        boolean rounded = false;
        for (int n = 1; n < core.size(); n++) {
            var left = core.get(n - 1);
            var right = core.get(n);
            Vector joint = AvatarChecks.end(left, 1).midpoint(AvatarChecks.end(right, 0));
            double nearest = Double.POSITIVE_INFINITY;
            for (int i = 1; i < path.size(); i++) {
                Vector a = path.get(i - 1), b = path.get(i);
                Vector stride = b.clone().subtract(a);
                double fraction = Math.clamp(joint.clone().subtract(a).dot(stride) / stride.lengthSquared(), 0, 1);
                nearest = Math.min(nearest, joint.distance(a.clone().add(stride.clone().multiply(fraction))));
                if (i + 1 == path.size() || joint.distance(b) > .005) continue;
                double turn = stride.angle(path.get(i + 1).clone().subtract(b));
                if (turn < .005) continue;
                Vector before = AvatarChecks.end(left, 1).subtract(AvatarChecks.end(left, 0));
                Vector after = AvatarChecks.end(right, 1).subtract(AvatarChecks.end(right, 0));
                if (before.angle(after) < .95 * turn) rounded = true;
            }
            q.require(nearest < .065, "trail strayed from the swept centerline by " + nearest);
        }
        return rounded;
    }

    private void comet() {
        q.group("FireComet");
        q.once("veto leaves no focus", () -> {
            q.bind("FireComet");
            q.edit("Abilities.Fire.FireComet.Charge", 5);
            q.edit("Abilities.Fire.FireComet.TerrainDuration", 8);
            before = Stamina.remaining(q.one);
            q.veto("FireComet");
            q.sneak(q.one, true);
            clear("FireComet");
            q.sneak(q.one, false);
            q.veto(null);
            spent(0);
        });
        q.once("start a free charge", () -> {
            q.sneak(q.one, true);
            cast = q.active("FireComet");
            q.require(!cast.isCollidable() && cast.getLocations().isEmpty(), "premature projectile");
        });
        q.once("early release retires lit core for free", () -> {
            Location focus = cast.getLocation();
            q.require(Math.abs(focus.getZ() - 10.5) < .01 && q.displays() == 1, "wrong focus " + focus);
            q.require(q.world.getNearbyEntities(focus, 1, 1, 1).stream()
                    .anyMatch(e -> e instanceof BlockDisplay d && d.isValid() && !d.isPersistent()
                            && FireAbility.isFire(d.getBlock().getMaterial()) && d.getBrightness() != null
                            && d.getBrightness().getBlockLight() == 15), "missing lit temporary fire display");
            q.sneak(q.one, false);
            clear("FireComet");
            q.require(!cooling("FireComet"), "early release started cooldown");
            spent(0);
        });
        q.once("recharge with a target ahead and a protected floor cell", () -> {
            q.face(q.two, q.at(7.5, 1, 16.5), null);
            q.protect(q.b(8, 0, 13));
            q.sneak(q.one, true);
            cast = q.active("FireComet");
        });
        q.until("hold through charge", 9, () -> cast.getRunningTicks() > 5);
        q.once("release launches one paid comet", () -> {
            spent(0);
            q.sneak(q.one, false);
            q.require(cast.isCollidable() && cast.getLocations().size() == 1
                    && q.displays() == 1 && !cooling("FireComet"), "wrong launch state");
            spent(80);
        });
        q.until("forward flight and impact", 8, () -> cast.isRemoved());
        q.once("single hit with protected crater edge", () -> {
            q.require(!q.live("FireComet"), "comet survived impact");
            var pieces = debris(q);
            q.require(pieces.size() <= 20 && pieces.stream().allMatch(p -> fullPiece(p)
                    && p.getBlock().getMaterial() == Material.STONE), "crater pieces did not match the borrowed stone");
            q.require(cooling("FireComet") && q.hits("FireComet", q.two) == 1 && q.two.getHealth() < 20,
                    "comet impact health " + q.two.getHealth());
            spent(80);
            crater = q.b(7, 0, 13);
            q.require(crater.getType().isAir() && TempBlock.isTempBlock(crater)
                    && q.b(8, 0, 13).getType() == Material.STONE, "wrong crater or protected cell");
        });
        q.until("borrowed floor restores and debris retires", 24, () -> crater.getType() == Material.STONE
                && !TempBlock.isTempBlock(crater) && !TempBlock.hasRecoveryRecord(crater) && q.displays() == 0);
    }

    private void wave() {
        q.group("FireWave");
        q.once("HeatControl first tap", () -> {
            recipe("HeatControl", "WallOfFire");
            // Above the ground flames, only a rising front can reach these bodies.
            target = cow(9.5, 2.1, 7.5);
            neighbor = cow(10.75, 2.1, 7.5);
            tap();
        });
        q.once("HeatControl second tap", () -> {
            tap();
            q.require(!q.live("FireWave"), "incomplete recipe activated");
        });
        q.once("hold WallOfFire to start the wave", () -> {
            q.slot(q.one, 2);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            cast = q.active("FireWave");
            q.require(cooling("FireWave") && !q.live("WallOfFire"), "wave did not take the gesture");
            spent(36);
        });
        q.until("five advancing lanes light supported ground", 8, () -> {
            if (cast.getLocation().getZ() < 5.2) return false;
            q.require(cast.getLocations().stream().map(Location::getBlockX).distinct().count() == 5,
                    "wrong wave width");
            q.require(FireAbility.getFlameSource(q.b(7, 1, 5)) == cast, "missing owned flame");
            return true;
        });
        q.until("outer lane hits and ignites", 14, () -> q.hits("FireWave", target) > 0);
        q.once("outside body spared and release stops the front", () -> {
            q.require(target.getHealth() < 10 && target.getFireTicks() > 0 && q.hits("FireWave", neighbor) == 0
                    && neighbor.getHealth() == 10, "wave contact " + target.getHealth() + " / " + neighbor.getHealth());
            q.sneak(q.one, false);
        });
        q.until("wave contacts retired", 4, () -> cast.isRemoved() && cast.getLocations().isEmpty());
    }

    private void breath() {
        q.group("FlameBreath");
        q.once("tap FireBlast toward the ground", () -> {
            recipe("FireBlast", "HeatControl");
            q.aim(q.one, q.at(7.5, 1.3, 11.5));
            target = cow(7.5, 1, 8.5);
            neighbor = cow(7.5, 1, 12.5);
            for (int y = 1; y <= 4; y++) q.put(q.b(7, y, 11), Material.STONE);
            tap();
        });
        q.once("hold HeatControl for the cone", () -> {
            q.slot(q.one, 2);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            cast = q.active("FlameBreath");
            spent(18);
        });
        q.once("breath starts short", () -> {
            q.require(!cast.getLocations().isEmpty() && cast.getLocation().getZ() < 6
                    && q.hits("FlameBreath", target) == 0, "instantly full cone");
        });
        q.until("growing cone ignites exposed body and dry floor", 14, () -> {
            Block groundFire = q.b(7, 1, 9);
            boolean hit = q.hits("FlameBreath", target) > 0 && target.getHealth() < 10 && target.getFireTicks() > 0;
            boolean lit = FireAbility.getFlameSource(groundFire) == cast;
            if (hit && lit) return true;
            if (q.elapsed == 6 || q.elapsed == 13) {
                var eye = q.one.getEyeLocation();
                var samples = cast.getLocations().stream().filter(at -> at.getZ() >= 9)
                        .map(at -> at.getBlockX() + "," + (at.getBlockY() - q.floor) + "," + at.getBlockZ()
                                + "@" + Math.round(100 * eye.distance(at)) / 100.0).toList();
                q.log("FLAME_BREATH age=" + cast.getRunningTicks() + " removed=" + cast.isRemoved()
                        + " eye=" + eye.toVector() + " aim=" + eye.getDirection() + " head=" + cast.getLocation().toVector()
                        + " target=" + target.getLocation().toVector() + " hits=" + q.hits("FlameBreath", target)
                        + " health=" + target.getHealth() + " burn=" + target.getFireTicks() + " samples=" + samples
                        + " floor=" + q.b(7, 0, 9).getType() + " cell=" + groundFire.getType() + " owned=" + lit
                        + " temp=" + TempBlock.isTempBlock(groundFire) + " recovery=" + TempBlock.hasRecoveryRecord(groundFire));
            }
            return false;
        });
        q.until("reach the stone wall", 6, () -> cast.getLocation().getZ() > 10.2);
        q.once("cover shields far body", () -> {
            q.require(cast.getLocations().stream().allMatch(at -> at.getZ() < 11)
                    && q.hits("FlameBreath", neighbor) == 0 && neighbor.getHealth() == 10, "breath crossed cover");
            q.require(!cooling("FlameBreath"), "cooldown started during the breath");
            q.sneak(q.one, false);
        });
        q.until("release retires cone and starts cooldown", 4,
                () -> cast.isRemoved() && cast.getLocations().isEmpty() && cooling("FlameBreath"));
    }

    private void rush() {
        q.group("FlameRush");
        q.once("hold FireBurst", () -> {
            recipe("FireBurst", "FireBlast");
            q.edit("Abilities.Fire.FlameRush.Formation", 4);
            q.edit("Abilities.Fire.FlameRush.Range", 7);
            target = cow(12.5, 2.1, 6.5);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
        });
        q.once("punch and release FireBurst", () -> {
            q.punch(q.one);
            q.sneak(q.one, false);
            q.require(!q.live("FlameRush") && !q.live("FireBurst"), "wrong burst release");
        });
        q.once("FireBlast tap starts gathering", () -> {
            q.slot(q.one, 2);
            tap();
            cast = q.active("FlameRush");
            q.require(!FireBlastCharged.isCharging(q.one) && !cast.isCollidable(), "competing fire charge");
        });
        q.until("gather to full size without payment", 7, () -> cast.getCollisionRadius() > 3.3);
        q.once("tap again to launch", () -> {
            spent(0);
            q.require(!cooling("FlameRush") && cast.getLocations().isEmpty(), "premature launch");
            tap();
        });
        q.once("turn east after the first southbound frame", () -> {
            spent(36);
            q.require(cast.isCollidable() && cooling("FlameRush") && cast.getLocation().getZ() > 6.3
                    && q.hits("FlameRush", target) == 0, "wrong first frame " + cast.getLocation());
            q.require(FireAbility.getFlameSource(q.b(7, 1, 6)) == cast, "missing rush trail");
            q.aim(q.one, q.one.getEyeLocation().add(6, 0, 0));
        });
        q.until("steered wave hits off-axis target", 3, () -> cast.getLocation().getX() > 9
                && q.hits("FlameRush", target) == 1 && target.getHealth() < 10);
        q.until("flight ends at range", 6, () -> cast.isRemoved());
        q.once("one payment and one hit", () -> {
            spent(36);
            clear("FlameRush");
            q.require(q.hits("FlameRush", target) == 1, "repeated rush damage");
        });
    }

    private void columns() {
        q.group("RagingFire");
        q.once("first FireBlast and two source flames", () -> {
            recipe("FireBlast", "Blaze");
            q.bp(q.one).getAbilities().put(3, "FireJet");
            q.edit("Abilities.Fire.RagingFire.Duration", 12);
            q.edit("Abilities.Fire.RagingFire.SupportChance", 0);
            for (int z : new int[]{10, 2}) {
                q.put(q.b(9, 0, z), Material.NETHERRACK);
                q.put(q.b(9, 1, z), Material.FIRE);
            }
            target = cow(9.5, 3.1, 10.5);
            neighbor = cow(9.5, 3.1, 2.5);
            q.punch(q.one);
        });
        q.once("second FireBlast", () -> q.punch(q.one));
        q.once("Blaze punch raises visible fire", () -> {
            q.slot(q.one, 2);
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            cast = q.active("RagingFire");
            spent(30);
            q.require(cooling("RagingFire"), "missing column cooldown");
        });
        q.once("column starts below target", () -> {
            q.require(cast.getLocations().size() == 1 && cast.getLocations().getFirst().getBlock().equals(q.b(9, 1, 10))
                    && q.hits("RagingFire", target) == 0, "wrong initial column");
            q.slot(q.one, 3);
            q.punch(q.one);
            jet = q.active(FireJet.class);
            jetDuration = jet.getDuration();
            jetSpeed = jet.getSpeed();
        });
        q.until("column boosts a live jet", 4, () -> jet.getDuration() > jetDuration);
        q.until("growth reaches elevated target", 8, () -> cast.getLocations().size() >= 3
                && q.hits("RagingFire", target) > 0 && target.getHealth() < 10);
        q.once("one boost and no rear hit", () -> {
            q.require(jet.isFlying() && jet.getDuration() == jetDuration + 3000
                    && Math.abs(jet.getSpeed() - jetSpeed - .1) < .001, "wrong or repeated jet boost");
            q.require(q.hits("RagingFire", neighbor) == 0 && neighbor.getHealth() == 10, "rear flame activated");
            jet.remove();
        });
        q.until("column expires without deleting existing fire", 12, () -> cast.isRemoved()
                && cast.getLocations().isEmpty() && q.b(9, 1, 10).getType() == Material.FIRE);
    }

    private void bolts() {
        q.group("ChargeBolt");
        q.once("lightning required", () -> {
            q.bind("ChargeBolt");
            q.edit("Abilities.Fire.ChargeBolt.Charge", 5);
            before = Stamina.remaining(q.one);
            q.bp(q.one).getSubElements().remove(Element.LIGHTNING);
            q.sneak(q.one, true);
            clear("ChargeBolt");
            q.sneak(q.one, false);
            q.bp(q.one).getSubElements().add(Element.LIGHTNING);
        });
        q.once("start charging", () -> {
            q.sneak(q.one, true);
            bolts = q.active(ChargeBolt.class);
        });
        q.once("early punch and release cost nothing", () -> {
            q.punch(q.one);
            q.require(!bolts.ready() && bolts.remaining() == 6 && !bolts.isCollidable()
                    && q.displays() > 0, "premature bolt or missing sparks");
            q.sneak(q.one, false);
            clear("ChargeBolt");
            q.require(!cooling("ChargeBolt"), "early discharge cooldown");
            spent(0);
        });
        q.once("recharge at a narrow target", () -> {
            target = cow(7.2, 1.6, 9.5);
            neighbor = cow(8.5, 1.6, 7.5);
            q.sneak(q.one, true);
            bolts = q.active(ChargeBolt.class);
        });
        q.until("charged sparks", 9, () -> bolts.ready() && q.displays() > 0);
        q.once("one punch launches one bolt", () -> {
            spent(0);
            q.punch(q.one);
            q.require(bolts.remaining() == 5 && bolts.getLocations().size() == 1 && !cooling("ChargeBolt")
                    && Math.abs(bolts.getLocation().getX() - 7.2) < .01,
                    "unexpected right-hand discharge " + bolts.getLocations());
            spent(40);
        });
        q.until("aimed bolt hits and retires", 6, () -> q.hits("ChargeBolt", target) == 1
                && target.getHealth() < 10 && bolts.getLocations().isEmpty());
        q.once("release sends five remaining bolts", () -> {
            q.require(q.hits("ChargeBolt", neighbor) == 0 && neighbor.getHealth() == 10, "near miss took damage");
            q.require(q.world.getEntitiesByClass(BlockDisplay.class).stream().noneMatch(p -> p.isValid()
                    && p.getScoreboardTags().contains("psh.debris")), "body hit produced terrain fragments");
            q.sneak(q.one, false);
            q.require(bolts.remaining() == 0 && bolts.getLocations().size() == 5
                    && cooling("ChargeBolt"), "missing volley or cooldown");
            spent(40);
        });
        q.once("all five advance inside the forward cone", () -> {
            var heads = bolts.getLocations();
            q.require(heads.size() == 5 && heads.stream().allMatch(point -> point.getZ() > 6
                    && Math.abs(point.getX() - 7.5) <= .751)
                    && q.displays() > 0, "wrong volley " + heads);
        });
        q.until("all paths and lightning strokes retire", 15, () -> {
            if (!bolts.isRemoved()) return false;
            q.require(!q.live("ChargeBolt") && bolts.getLocations().isEmpty(), "remaining bolt path");
            // Random downward shots may have struck the floor. No lightning stroke may linger.
            if (q.displays() > 0) q.require(debris(q).stream().allMatch(FireChecks::tiny),
                    "non-cosmetic fragment from a volley");
            return true;
        });
        q.until("volley impact chips retire", 11, () -> q.displays() == 0);

        q.group("ChargeBolt impact");
        q.once("charge a single aimed bolt facing stone", () -> {
            q.bind("ChargeBolt");
            q.edit("Abilities.Fire.ChargeBolt.Charge", 3);
            q.edit("Abilities.Fire.ChargeBolt.Bolts", 1);
            wall = q.b(7, 2, 9);
            q.put(wall, Material.STONE);
            q.sneak(q.one, true);
            bolts = q.active(ChargeBolt.class);
        });
        q.until("punch once at full charge", 6, () -> {
            if (!bolts.ready()) return false;
            q.punch(q.one);
            q.require(bolts.remaining() == 0 && bolts.getLocations().size() == 1, "missing aimed bolt");
            return true;
        });
        q.until("solid contact creates only small chips", 5, () -> {
            if (!bolts.isRemoved()) return false;
            var chips = debris(q);
            q.require(chips.stream().allMatch(p -> tiny(p) && p.getLocation().distance(q.mid(wall)) < 1.2)
                    && chips.stream().anyMatch(p -> p.getBlock().getMaterial() == Material.LIGHT_BLUE_CONCRETE_POWDER)
                    && wall.getType() == Material.STONE && !TempBlock.isTempBlock(wall), "wrong stone impact");
            q.sneak(q.one, false);
            return true;
        });
        q.until("stone impact chips retire", 11, () -> q.displays() == 0 && wall.getType() == Material.STONE);
    }

    private static boolean debuffed(LivingEntity victim) {
        var slow = victim.getPotionEffect(PotionEffectType.SLOWNESS);
        var weak = victim.getPotionEffect(PotionEffectType.WEAKNESS);
        return slow != null && slow.getAmplifier() == 1 && weak != null && weak.getAmplifier() == 0;
    }

    private static boolean unaffected(LivingEntity victim) {
        return !victim.hasPotionEffect(PotionEffectType.SLOWNESS) && !victim.hasPotionEffect(PotionEffectType.WEAKNESS);
    }

    private void field() {
        q.group("Electrify");
        q.once("ordinary stone cannot conduct", () -> {
            q.bind("Electrify");
            q.edit("Abilities.Fire.Electrify.Duration", 8);
            q.top(q.one, q.b(7, 0, 9));
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            clear("Electrify");
            spent(0);
        });
        q.once("valid metal still requires permission", () -> {
            for (int x = 5; x <= 9; x++) q.put(q.b(x, 0, 9), Material.IRON_BLOCK);
            q.put(q.b(10, 0, 9), Material.WATER);
            q.put(q.b(7, 0, 11), Material.WATER);
            q.top(q.one, q.b(7, 0, 9));
            q.face(q.two, q.at(5.5, 1, 9.5), null);
            q.permission(q.one, "bending.ability.Electrify", false);
            q.punch(q.one);
            clear("Electrify");
            q.require(!cooling("Electrify"), "denied field on cooldown");
            spent(0);
            q.permission(q.one, "bending.ability.Electrify", true);
        });
        q.once("punch metal connected to water", () -> {
            dry = cow(7.5, 1, 9.5);
            // The metal front arrives one tick earlier. Its .08 contact margin reaches
            // a centered cow's flank and would reserve that victim for ten ticks.
            target = cow(10.65, 1, 9.5);
            q.require(target.getBoundingBox().getMinX() > 10.08, "wet victim also touches the iron");
            neighbor = cow(7.5, 1, 11.5);
            // The previous punch was a tick ago. A queued loopback position/rotation
            // update can change that aim before the permitted punch samples it.
            Block source = q.b(7, 0, 9);
            Block aimed = BlockSource.aimed(q.one, 12);
            if (!source.equals(aimed)) {
                q.log("ELECTRIFY_REAIM prior=" + (aimed == null ? "none" : aimed.getType())
                        + " pitch=" + q.one.getEyeLocation().getPitch());
                q.top(q.one, source);
            }
            q.require(q.one.hasPermission("bending.ability.Electrify"), "field permission not restored");
            q.punch(q.one);
            cast = q.active("Electrify");
            spent(28);
            q.require(cooling("Electrify"), "missing field cooldown");
            // The late bridge must not add the isolated water to this paid field.
            q.put(q.b(7, 0, 10), Material.IRON_BLOCK);
        });
        q.until("lead reaches metal before shocking connected water", 5, () -> {
            q.require(!cast.isRemoved() && q.hits("Electrify", target) == 0
                    && target.getHealth() == 10 && unaffected(target), "premature water shock or lost lead");
            if (!debuffed(dry)) return false;
            q.require(cast.getLocation().distanceSquared(q.mid(q.b(7, 0, 9))) < .001,
                    "field energized away from the source");
            return true;
        });
        q.until("arc and connected water shock", 3, () -> q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .anyMatch(p -> p.isValid() && !p.isPersistent() && p.getBrightness() != null
                        && p.getBrightness().getBlockLight() == 15
                        && p.getBlock().getMaterial() == Material.LIGHT_BLUE_CONCRETE_POWDER
                        && p.getTransformation().getScale().z() > 0)
                && q.hits("Electrify", target) == 1 && target.getHealth() < 10 && debuffed(target));
        q.once("metal weakens without damage and lightning users resist", () -> {
            q.require(debuffed(dry) && dry.getHealth() == 10 && q.hits("Electrify", dry) == 0,
                    "wrong metal effects " + dry.getActivePotionEffects());
            q.require(unaffected(q.two) && q.two.getHealth() == 20, "lightning user debuffed");
        });
        q.until("field and display cleanup", 12, () -> cast.isRemoved() && q.displays() == 0);
        q.once("no new contacts or source edits", () -> {
            q.require(unaffected(neighbor) && neighbor.getHealth() == 10 && q.hits("Electrify", neighbor) == 0,
                    "late connection conducted");
            q.require(q.b(7, 0, 9).getType() == Material.IRON_BLOCK && q.b(10, 0, 9).getType() == Material.WATER,
                    "field replaced terrain");
            spent(28);
        });
    }
}
