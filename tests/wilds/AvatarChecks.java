package checks;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.avatar.AvatarState;
import com.projectsevenhavens.avatar.ElementSphere;
import com.projectsevenhavens.avatar.EnergyBeam;
import com.projectsevenhavens.avatar.EnergyLocks;
import com.projectsevenhavens.avatar.EnergySever;
import com.projectsevenhavens.avatar.SpiritAvatar;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.primal.PrimalLink;
import com.projectsevenhavens.spirit.utilities.PrimalConnectionLease;
import com.projectsevenhavens.util.TempBlock;

/** Real inputs and server-side display geometry on the disposable two-player arena. */
final class AvatarChecks {
    private final WildsCheck q;
    private ElementSphere sphere;
    private Map<Integer, String> originalBar;
    private EnergyBeam beam, opposed;
    private Cow witness, turnedTarget;
    private Vector lastTip, firstKnot;
    private List<BeamPose> heldBeam;
    private Map<BlockDisplay, Location> fragments;
    private boolean fragmentsMoved;
    private Profile target;
    private double before;

    private AvatarChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var tests = new AvatarChecks(q);
        tests.sphere();
        tests.spirit();
        tests.beam();
        tests.seal();
        tests.sever();
    }

    private void resources(int air, int earth, int fire, int water) {
        var actual = List.of(sphere.remaining(0), sphere.remaining(1), sphere.remaining(2), sphere.remaining(3));
        q.require(actual.equals(List.of(air, earth, fire, water)), "Air/Earth/Fire/Water uses " + actual);
    }

    private void sphereBar() {
        q.bind(q.one, "ElementSphere", 4);
        q.bp(q.one).getAbilities().put(7, "AirBlast");
        originalBar = q.bp(q.one).savedBinds();
        // The orbit, earth shot and stream copy the exposed floor at activation.
        // Use a distinct bendable block so the generic stone fallback cannot pass.
        q.put(q.b(7, 0, 4), Material.DIRT);
        q.require(!q.one.getAllowFlight() && q.displays() == 0, "dirty flight or display baseline");
    }

    private void sphereRestored() {
        q.require(!MultiAbilityManager.hasMultiAbilityBound(q.one) && !sphere.controls()
                && q.bp(q.one).getAbilities().equals(originalBar) && q.one.getInventory().getHeldItemSlot() == 3,
                "did not return to original bar and slot 4");
        q.require(!q.one.getAllowFlight() && !q.one.isFlying(), "sphere left flight enabled");
    }

    private boolean shown(Material type) {
        return shown(type, 0);
    }

    private boolean shown(Material type, float minimumWidth) {
        return q.world.getEntitiesByClass(BlockDisplay.class).stream().anyMatch(part ->
                part.isValid() && !part.isPersistent() && !part.getScoreboardTags().contains("psh.debris")
                        && part.getBlock().getMaterial() == type
                        && part.getTransformation().getScale().x() >= minimumWidth
                        && part.getBrightness() != null && part.getBrightness().getBlockLight() == 15);
    }

    private boolean fourElementsShown() {
        return shown(Material.GLASS) && shown(Material.DIRT) && shown(Material.BLUE_ICE)
                && shown(q.bp(q.one).canUseSubElement(Element.BLUE_FIRE) ? Material.SOUL_FIRE : Material.FIRE);
    }

    private void sphere() {
        q.group("ElementSphere");
        q.once("veto leaves the original bar, stamina and flight alone", () -> {
            sphereBar();
            q.edit("Abilities.Avatar.ElementSphere.AirUses", 3);
            q.edit("Abilities.Avatar.ElementSphere.StreamRange", 9);
            double stamina = Stamina.remaining(q.one);
            q.veto("ElementSphere");
            try { q.punch(q.one); } finally { q.veto(null); }
            q.require(!q.live("ElementSphere") && !MultiAbilityManager.hasMultiAbilityBound(q.one)
                    && q.bp(q.one).getAbilities().equals(originalBar) && !q.one.getAllowFlight()
                    && Stamina.remaining(q.one) == stamina && q.displays() == 0, "vetoed sphere left state");
        });
        q.once("punch opens all six modes", () -> {
            double stamina = Stamina.remaining(q.one);
            q.punch(q.one);
            sphere = q.active(ElementSphere.class);
            q.require(sphere.controls() && MultiAbilityManager.hasMultiAbilityBound(q.one, "ElementSphere")
                    && q.bp(q.one).savedBinds().equals(originalBar) && q.one.getInventory().getHeldItemSlot() == 0
                    && q.bp(q.one).isOnCooldown("ElementSphere")
                    && Stamina.remaining(q.one) == stamina - 75, "overlay, recovery or activation debit");
            int slot = 1;
            for (String mode : List.of("Air", "Earth", "Fire", "Water", "Stream", "Ending"))
                q.require(q.bp(q.one).getAbilities().getOrDefault(slot++, "").endsWith(mode), "missing mode " + mode);
            resources(3, 20, 20, 20);
        });
        q.until("four distinct lit orbits and flight", 4, () -> q.one.getAllowFlight() && q.one.isFlying()
                && fourElementsShown());
        q.once("air spends one use and a single shot cost", () -> {
            double stamina = Stamina.remaining(q.one);
            q.punch(q.one);
            resources(2, 20, 20, 20);
            q.require(sphere.shots() == 1 && Stamina.remaining(q.one) == stamina - 5, "air launch");
        });
        q.once("air recovery rejects a second punch without payment", () -> {
            double stamina = Stamina.remaining(q.one);
            q.punch(q.one);
            resources(2, 20, 20, 20);
            q.require(Stamina.remaining(q.one) == stamina, "charged for a recovering ring");
        });
        q.once("fire remains ready during air recovery", () -> {
            q.slot(q.one, 3);
            q.punch(q.one);
            resources(2, 20, 19, 20);
        });
        q.once("stream spends two of each and releases controls", () -> {
            q.slot(q.one, 5);
            double stamina = Stamina.remaining(q.one);
            q.punch(q.one);
            resources(0, 18, 17, 18);
            q.require(Stamina.remaining(q.one) == stamina - 25 && sphere.shots() > 0, "stream missing or wrong price");
            sphereRestored();
        });
        q.until("four-strand stream remains after the overlay closes", 4, this::fourElementsShown);
        q.once("stream strands share a root inside the caster", () -> {
            long attached = q.world.getEntitiesByClass(BlockDisplay.class).stream()
                    .filter(d -> d.isValid() && q.one.getBoundingBox().contains(end(d, 1))).count();
            q.require(attached >= 4, "detached stream strands, roots=" + attached);
        });
        sphereDrain("detached shots finish", 22);
        q.once("stream cleanup preserves saved hotbar", () -> {
            sphereRestored();
            q.require(q.bp(q.one).isOnCooldown("ElementSphere"), "missing sphere recovery");
        });

        q.group("ElementSphere exit");
        q.once("start with one undersupplied ring", () -> {
            sphereBar();
            q.edit("Abilities.Avatar.ElementSphere.WaterUses", 1);
            q.punch(q.one);
            sphere = q.active(ElementSphere.class);
        });
        q.once("insufficient water rejects the whole stream", () -> {
            q.slot(q.one, 5);
            double stamina = Stamina.remaining(q.one);
            q.punch(q.one);
            resources(20, 20, 20, 1);
            q.require(sphere.controls() && sphere.shots() == 0 && Stamina.remaining(q.one) == stamina,
                    "unfunded stream started, ended or charged");
            q.sneak(q.one, true);
        });
        q.once("first sneaking punch keeps control", () -> {
            q.punch(q.one);
            q.require(sphere.controls() && sphere.shots() == 0, "first exit punch fired or closed the sphere");
        });
        q.once("second sneaking punch returns original slot", () -> {
            q.punch(q.one);
            q.sneak(q.one, false);
            sphereRestored();
        });
        q.until("manual exit removes all pieces", 4, () -> sphere.isRemoved() && q.displays() == 0);

        q.group("ElementSphere depletion");
        q.once("open with a single water draw", () -> {
            sphereBar();
            q.edit("Abilities.Avatar.ElementSphere.WaterUses", 1);
            q.edit("Abilities.Avatar.ElementSphere.WaterCooldown", 0);
            q.edit("Abilities.Avatar.ElementSphere.WaterRange", 6);
            q.edit("Abilities.Avatar.ElementSphere.EarthRange", 7);
            q.punch(q.one);
            sphere = q.active(ElementSphere.class);
            q.require(shown(Material.BLUE_ICE), "water ring absent before draw");
        });
        q.once("water draw retires only its own orbit", () -> {
            q.slot(q.one, 4);
            q.punch(q.one);
            resources(20, 20, 20, 0);
            q.require(!shown(Material.BLUE_ICE) && shown(Material.DIRT) && sphere.shots() == 1,
                    "depleted ring or water shot");
        });
        q.once("empty ring cannot fire even with zero recovery", () -> {
            double stamina = Stamina.remaining(q.one);
            q.punch(q.one);
            resources(20, 20, 20, 0);
            q.require(Stamina.remaining(q.one) == stamina && sphere.shots() == 1, "duplicate water draw");
        });
        q.until("water shot retires and leaves no trail", 8, () -> sphere.shots() == 0
                && java.util.stream.IntStream.rangeClosed(4, 11).allMatch(z -> q.b(7, 2, z).getType().isAir()));
        q.once("earth remains armed after water depletion", () -> {
            q.slot(q.one, 2);
            q.punch(q.one);
            resources(20, 19, 20, 0);
        });
        // The orbit is only .25 wide and the launch preview .45. Require the full flying block.
        q.until("moving earth model", 3, () -> shown(Material.DIRT, 1));
        q.once("choose Ending while earth is airborne", () -> q.slot(q.one, 6));
        q.once("ending restores saved controls", this::sphereRestored);
        sphereDrain("last earth shot retires", 6);

        q.group("ElementSphere rapid Ending");
        q.once("open on Air", () -> {
            sphereBar();
            q.punch(q.one);
            sphere = q.active(ElementSphere.class);
            q.require(sphere.controls() && q.one.getInventory().getHeldItemSlot() == 0, "missing Air control");
        });
        q.once("cancel selection of Ending", () -> {
            var change = new PlayerItemHeldEvent(q.one, 0, 5);
            change.setCancelled(true);
            Bukkit.getPluginManager().callEvent(change);
            q.require(change.isCancelled() && sphere.controls(), "cancelled selection closed the sphere");
        });
        q.once("Ending then Air in one tick blocks a fresh shot", () -> {
            q.require(sphere.controls() && q.one.getInventory().getHeldItemSlot() == 0 && q.one.getAllowFlight(),
                    "cancelled selection ended control on the next tick");
            double stamina = Stamina.remaining(q.one);
            q.slot(q.one, 6);
            q.slot(q.one, 1);
            q.punch(q.one);
            resources(20, 20, 20, 20);
            q.require(sphere.controls() && sphere.shots() == 0 && Stamina.remaining(q.one) == stamina,
                    "pending Ending released before slot commit, fired or charged");
        });
        q.once("rapid Ending restores slot, flight and displays", () -> {
            sphereRestored();
            q.require(sphere.isRemoved() && q.displays() == 0, "rapid Ending left an active sphere or displays");
        });
        for (boolean stream : List.of(false, true)) {
            crater(stream, true);
            crater(stream, false);
        }
    }

    private void sphereDrain(String name, int timeout) {
        q.until(name, timeout, () -> {
            if (!sphere.isRemoved()) return false;
            q.require(sphere.shots() == 0, "retired sphere still holds a shot");
            if (q.displays() > 0) FireChecks.debris(q);
            return true;
        });
        q.until("last impact clears all displays", 14, () -> q.displays() == 0);
    }

    private void crater(boolean stream, boolean excavate) {
        String mode = stream ? "Stream" : "Earth";
        Material original = stream ? Material.PRISMARINE : Material.ANDESITE;
        Material dust = stream ? Material.BLUE_ICE : Material.DIRT;
        q.group("ElementSphere " + mode + (excavate ? " crater" : " zero-radius impact"));
        q.once("one removable block beside protected stone", () -> {
            sphereBar();
            q.edit("Abilities.Avatar.ElementSphere." + mode + "CraterRadius", excavate ? 1 : 0);
            q.edit("Abilities.Avatar.ElementSphere." + mode + "CraterDuration", 10);
            q.put(q.b(7, 2, 9), original);
            q.put(q.b(8, 2, 9), Material.STONE);
            q.protect(q.b(8, 2, 9));
            q.punch(q.one);
            sphere = q.active(ElementSphere.class);
        });
        q.once("launch and leave the overlay", () -> {
            q.slot(q.one, stream ? 5 : 2);
            q.punch(q.one);
            q.require(sphere.shots() == 1, "missing " + mode + " shot");
            if (!stream) q.slot(q.one, 6);
        });
        q.once("model in flight before contact", () -> {
            sphereRestored();
            q.require(shown(dust) && q.b(7, 2, 9).getType() == original && chips().isEmpty(),
                    "missing projectile or premature debris");
        });
        q.until("only excavated terrain produces large debris", 6, () -> {
            if (!sphere.isRemoved()) return false;
            var cell = q.b(7, 2, 9);
            var hole = TempBlock.get(cell);
            q.require(sphere.shots() == 0 && q.b(8, 2, 9).getType() == Material.STONE
                    && !TempBlock.isTempBlock(q.b(8, 2, 9)), "surviving shot or edited protected neighbor");
            var pieces = FireChecks.debris(q);
            if (excavate) {
                q.require(cell.getType().isAir() && hole != null && hole.isExposed() && hole.getState().getType() == original,
                        "missing temporary crater or original material");
                q.require(pieces.size() == 1 && FireChecks.fullPiece(pieces.getFirst())
                        && pieces.getFirst().getBlock().equals(hole.getState().getBlockData()),
                        "expected one full " + original + " piece, found " + pieces.size());
            } else {
                q.require(cell.getType() == original && hole == null && pieces.stream().allMatch(FireChecks::tiny)
                        && pieces.stream().anyMatch(p -> p.getBlock().getMaterial() == dust),
                        "zero radius removed terrain, emitted full blocks or lost " + dust);
            }
            return true;
        });
        q.until("crater fragments finish", 14, () -> q.displays() == 0);
        q.until("original block recovers without disturbing its neighbor", 16, () -> {
            var cell = q.b(7, 2, 9);
            return cell.getType() == original && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell)
                    && q.b(8, 2, 9).getType() == Material.STONE && q.displays() == 0;
        });
    }

    private void spirit() {
        q.group("SpiritAvatar");
        q.once("eligible passive below threshold without a link", () -> {
            q.bind("AvatarState");
            PassiveManager.registerPassives(q.one);
            q.active(SpiritAvatar.class);
            q.one.setHealth(2);
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 200, 0));
            q.face(q.two, q.at(7.5, 1, 8.5), q.one.getLocation().add(0, 1, 0));
            for (var element : List.of(SpiritElement.NEUTRAL, SpiritElement.LIGHT, SpiritElement.DARK, SpiritElement.PRIMAL))
                q.bp(q.two).addElement(element);
            q.permission(q.two, "bending.ability.PrimalLink", true);
        });
        q.waitTicks(2);
        q.once("no unlinked awakening or cleanse", () -> {
            q.require(!PrimalConnectionLease.received(q.one) && !q.bp(q.one).isAvatarState()
                    && q.one.hasPotionEffect(PotionEffectType.WEAKNESS), "low health bypassed link gate");
            q.one.setHealth(20);
            q.permission(q.one, "bending.avatar", false);
        });
        q.until("revocation retires SpiritAvatar", 4, () -> !CoreAbility.hasAbility(q.one, SpiritAvatar.class));
        q.once("restore eligibility in the same login", () -> q.permission(q.one, "bending.avatar", true));
        tether("Neutral", "SpiritTether", 1);
        tether("LightSpirit", "LightTether", 2);
        tether("DarkSpirit", "DarkTether", 3);
        q.until("automatic PrimalLink joins the two players", 10,
                () -> PrimalConnectionLease.received(q.one) && CoreAbility.hasAbility(q.two, PrimalLink.class));
        q.once("link alone does not awaken at full health", () -> {
            q.active(SpiritAvatar.class);
            q.require(!q.bp(q.one).isAvatarState(), "awakened before health dip");
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 120, 0));
            q.one.setHealth(2);
        });
        q.until("linked low health triggers AvatarState", 4, () -> q.bp(q.one).isAvatarState());
        q.once("cleanse only harmful effects and dismiss the state", () -> {
            q.require(!q.one.hasPotionEffect(PotionEffectType.WEAKNESS) && q.one.hasPotionEffect(PotionEffectType.LUCK),
                    "wrong effects after awakening");
            q.punch(q.one);
            q.require(!q.bp(q.one).isAvatarState() && q.bp(q.one).isOnCooldown("AvatarState"), "manual dismissal");
            // Isolate the passive's latch from the independent two-hour AvatarState cooldown.
            q.bp(q.one).removeCooldown("AvatarState");
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 120, 0));
        });
        q.waitTicks(2);
        q.once("no repeat while still below threshold", () -> {
            q.require(PrimalConnectionLease.received(q.one) && q.one.getHealth() < 6
                    && q.bp(q.one).canBendIgnoreBinds(CoreAbility.getAbility(AvatarState.class))
                    && !q.bp(q.one).isAvatarState() && q.one.hasPotionEffect(PotionEffectType.WEAKNESS),
                    "state was not latched independently of cooldown");
            q.one.setHealth(20);
        });
        q.waitTicks(2);
        q.once("healing rearms without triggering", () -> {
            q.require(!q.bp(q.one).isAvatarState(), "premature rearm");
            q.one.setHealth(2);
        });
        q.until("second dip awakens and cleanses", 4,
                () -> q.bp(q.one).isAvatarState() && !q.one.hasPotionEffect(PotionEffectType.WEAKNESS));
        q.once("recipient leaves the link", () -> q.sneak(q.one, true));
        q.until("loss of link ends the owned state", 5,
                () -> !PrimalConnectionLease.received(q.one) && !q.bp(q.one).isAvatarState()
                        && !PrimalConnectionLease.controlsCaster(q.two) && q.two.getGameMode() == GameMode.SURVIVAL);
    }

    private void tether(String family, String name, int slot) {
        q.once("prepare " + name, () -> {
            q.edit("Spirits.Abilities.Spirits." + family + "." + name + ".ChargeTime", 100);
            q.permission(q.two, "bending.ability." + name, true);
            q.bind(q.two, name, slot);
            q.sneak(q.two, true);
            q.active(q.two, name);
            q.require(TetherAbility.sourceOf(name, q.one) == null, "premature " + name);
        });
        // The 100 ms charge precedes the cord's four-block flight at .45 blocks per tick.
        q.until("charge and connect " + name, 12, () -> {
            var source = TetherAbility.sourceOf(name, q.one);
            // The five-tick automatic pulse may already have consumed the final charged cord.
            if (source == null && !(slot == 3 && PrimalConnectionLease.received(q.one))) return false;
            q.require(q.elapsed + 1 >= 11, name + " connected before its tip could arrive");
            q.require(source == null || source.getPlayer() == q.two, "wrong tether owner");
            if (q.two.isSneaking()) q.sneak(q.two, false);
            return true;
        });
    }

    private List<BlockDisplay> beamParts(Material type) {
        return q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(part -> !part.getScoreboardTags().contains("psh.debris"))
                .filter(part -> part.isValid() && part.getBlock().getMaterial() == type).toList();
    }

    record BeamPose(int id, Material material, Vector start, Vector tip) {}

    static List<BeamPose> beamPose(WildsCheck q) {
        return q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(p -> p.isValid() && p.getScoreboardTags().contains("psh.beam"))
                .map(p -> new BeamPose(p.getEntityId(), p.getBlock().getMaterial(), end(p, 0), end(p, 1)))
                .sorted(Comparator.comparingInt(BeamPose::id)).toList();
    }

    // Sample the transformed face centers. Entity positions alone cannot detect gaps or misaligned spans.
    static Vector end(BlockDisplay part, int z) {
        var transform = part.getTransformation();
        var offset = new Vector3f(.5f, .5f, z).rotate(transform.getRightRotation()).mul(transform.getScale())
                .rotate(transform.getLeftRotation()).add(transform.getTranslation());
        return part.getLocation().toVector().add(new Vector(offset.x(), offset.y(), offset.z()));
    }

    static Vector renderedCenter(BlockDisplay part) {
        return end(part, 0).midpoint(end(part, 1));
    }

    // Both lanes run in positive X/Z. Their diagonal orders every span even during a corner.
    private Vector braid(Vector aim, boolean straight) {
        var origin = beam.getLocation().toVector();
        var path = beam.getLocations();
        var cores = beamParts(Material.SEA_LANTERN).stream()
                .sorted(Comparator.comparingDouble(c -> renderedCenter(c).dot(new Vector(1, 0, 1)))).toList();
        var ribbons = beamParts(Material.LAPIS_BLOCK);
        q.require(cores.size() == beam.pulseCount() && cores.size() >= 2 && ribbons.size() == 2 * cores.size()
                        && q.displays() == 3 * cores.size() + chips().size(),
                "beam heads/cores/ribbons " + beam.pulseCount() + "/" + cores.size() + "/" + ribbons.size());
        Vector initial = null, previous = origin, knot = null, tangent = aim;
        List<Vector> strandTips = List.of();
        boolean turns = false;
        for (int i = 0; i < cores.size(); i++) {
            var core = cores.get(i);
            var start = end(core, 0);
            var tip = end(core, 1);
            var axis = tip.clone().subtract(start).normalize();
            q.require(start.distance(previous) < .035 && (i > 0 && !straight
                    ? axis.dot(tangent) > .4 : axis.dot(aim) > .999)
                    && path.get(i).toVector().distance(tip) < .035,
                    "detached or stale beam from " + start + " to " + tip + " after " + previous);
            tangent = axis;
            previous = tip;
            var center = start.clone().midpoint(tip);
            var pair = ribbons.stream().filter(r -> end(r, 0).distance(start) < .15
                    && end(r, 1).distance(tip) < .15).toList();
            q.require(pair.size() == 2, "missing braid pair at " + center);
            if (i == 0) knot = end(pair.getFirst(), 0).subtract(start);
            for (var part : List.of(core, pair.getFirst(), pair.getLast())) {
                q.require(!part.isPersistent() && part.getScoreboardTags().contains("psh.beam")
                        && part.getBrightness() != null && part.getBrightness().getBlockLight() == 15
                        && part.getTeleportDuration() == 3 && part.getInterpolationDuration() == 3,
                        "unexpected lighting or mismatched beam interpolation");
                q.require(renderedCenter(part).distance(part.getLocation().toVector()) <= .500001,
                        "beam anchor drifted away from the rendered span");
            }
            for (var part : pair) {
                var tail = end(part, 0);
                double extent = end(part, 1).distance(tip) + .5 * part.getTransformation().getScale().x();
                q.require(tail.distance(start) < .15 && Math.abs(extent - .18) < .01
                        && (strandTips.isEmpty() || strandTips.stream().anyMatch(v -> v.distance(tail) < .035)),
                        "loose or broken strand at " + tail);
            }
            strandTips = pair.stream().map(part -> end(part, 1)).toList();
            var first = renderedCenter(pair.getFirst());
            var last = renderedCenter(pair.getLast());
            var across = first.clone().subtract(last).normalize();
            if (initial == null) initial = across;
            else if (Math.abs(across.dot(initial)) < .95) turns = true;
            q.require(first.distance(last) > .15 && first.midpoint(last).distance(center) < .01,
                    "ribbons overlap or are not centered on the core");
        }
        q.require(turns, "colored strands are parallel instead of winding around the core");
        return knot;
    }

    private void intact(int z, boolean wall) {
        for (int x = 5; x <= 9; x++) for (int y = 0; y <= 4; y++) for (int k = z - 2; k <= z + 2; k++) {
            var expected = y == 0 || wall && x == 7 && y == 2 && k == z ? Material.STONE : Material.AIR;
            q.require(q.b(x, y, k).getType() == expected, "beam impact edited terrain at " + x + "," + y + "," + k);
        }
        q.require(q.world.getNearbyEntities(q.at(7.5, 2, z + .5), 3, 3, 3,
                e -> e instanceof FallingBlock || e instanceof Item).isEmpty(), "impact spawned physical debris");
    }

    private List<BlockDisplay> chips() {
        return q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(p -> p.isValid() && p.getScoreboardTags().contains("psh.debris")).toList();
    }

    private Map<BlockDisplay, Location> debris(Location at) {
        var pieces = chips();
        q.require(pieces.size() >= 2, "missing debris at " + at.toVector());
        for (var piece : pieces) {
            var scale = piece.getTransformation().getScale();
            q.require(!piece.isPersistent() && !piece.hasGravity() && !piece.getBlock().getMaterial().isAir()
                    && piece.getBrightness() != null && piece.getBrightness().getBlockLight() > 0
                    && Math.min(scale.x(), Math.min(scale.y(), scale.z())) > 0
                    && FireChecks.tiny(piece)
                    && piece.getLocation().distanceSquared(at) < 9, "invalid, oversized or misplaced debris " + scale);
        }
        return pieces.stream().collect(Collectors.toMap(p -> p, p -> p.getLocation()));
    }

    private void cornerShot(boolean blocked) {
        q.group("EnergyBeam " + (blocked ? "blocked bend" : "around cover"));
        q.once("place a target behind cover off both straight lanes", () -> {
            q.bind("EnergyBeam");
            witness = q.spawn(q.at(10.4, 1, 11.4), Cow.class);
            witness.setAdult();
            witness.setAI(false);
            before = witness.getHealth();
            for (int y = 1; y <= 2; y++) {
                q.put(q.b(8, y, 6), Material.STONE);
                if (blocked) q.put(q.b(10, y, 8), Material.STONE);
            }
            q.sneak(q.one, true);
            beam = q.active(EnergyBeam.class);
        });
        q.until("turn a full channel past the near corner", 13, () -> {
            if (beam.pulseCount() < 10 || q.elapsed < 11) return false;
            Vector sight = witness.getBoundingBox().getCenter().subtract(beam.getLocation().toVector());
            var obstruction = q.world.rayTraceBlocks(beam.getLocation(), sight.clone().normalize(), sight.length());
            q.require(obstruction != null && q.b(8, 1, 6).equals(obstruction.getHitBlock())
                    && q.hits("EnergyBeam", witness) == 0 && witness.getHealth() == before,
                    "invalid cover or premature contact");
            q.aim(q.one, q.one.getEyeLocation().add(7, 0, 0));
            return true;
        });
        q.once("only cover on the visible bend can block the hit", () -> {
            var tip = beam.getLocations().getLast();
            int hits = q.hits("EnergyBeam", witness);
            braid(new Vector(1, 0, 0), false);
            q.require(tip.getX() > 10 && tip.getX() < 11 && (blocked
                    ? tip.getZ() > 7.4 && tip.getZ() < 8 && hits == 0 && witness.getHealth() == before
                    : tip.getZ() > 10.5 && tip.getZ() < 11.5 && hits == 1 && witness.getHealth() < before),
                    "corner blocked=" + blocked + " tip=" + tip.toVector() + " hits=" + hits);
            q.sneak(q.one, false);
        });
        q.until("corner shot clears", 3, () -> beam.isRemoved() && beam.pulseCount() == 0
                && q.displays() == chips().size());
    }

    private void beam() {
        q.group("EnergyBeam turn");
        q.once("start blue with a distant target in each lane", () -> {
            q.bind("EnergyBeam");
            witness = q.spawn(q.at(7.5, 1, 11.5), Cow.class);
            turnedTarget = q.spawn(q.at(14.5, 1, 4.5), Cow.class);
            for (var cow : List.of(witness, turnedTarget)) {
                cow.setAdult();
                cow.setAI(false);
            }
            before = witness.getHealth();
            q.sneak(q.one, true);
            beam = q.active(EnergyBeam.class);
        });
        q.until("turn east with four connected spans still travelling south", 6, () -> {
            if (beam.pulseCount() < 4) return false;
            q.require(beam.pulseCount() == 4 && witness.getHealth() == before, "premature beam contact");
            firstKnot = braid(new Vector(0, 0, 1), true);
            q.require(beamParts(Material.LAPIS_BLOCK).stream().anyMatch(p ->
                            renderedCenter(p).distance(p.getLocation().toVector()) > .01),
                    "the winding braid never carried motion in a transform");
            lastTip = beam.getLocations().getLast().toVector();
            heldBeam = beamPose(q);
            q.aim(q.one, q.one.getEyeLocation().add(7, 0, 0));
            return true;
        });
        for (int frame = 1; frame <= 4; frame++) {
            int count = 4 + frame;
            q.once("east base, bending middle and south tip, turn frame " + frame, () -> {
                var path = beam.getLocations();
                q.require(q.active(EnergyBeam.class) == beam && path.size() == count,
                        "turn reset or duplicated the beam, pulses=" + path.size());
                if (count == 7) {
                    var knot = braid(new Vector(1, 0, 0), false);
                    q.require(firstKnot.distance(knot) > .01, "frozen winding on the turned base");
                    heldBeam = beamPose(q);
                } else q.require(heldBeam.equals(beamPose(q)), "partial beam update at pulse " + count);
                var tip = path.getLast().toVector();
                q.require(tip.getX() > lastTip.getX() + .5
                        && tip.getZ() > beam.getLocation().getZ() + 1
                        && tip.clone().subtract(path.get(count - 2).toVector()).getZ() > .99
                        && path.stream().allMatch(at -> Math.abs(at.getY() - tip.getY()) < .001)
                        && witness.getHealth() == before && turnedTarget.getHealth() == before,
                        "stale or snapped curve " + lastTip + " -> " + tip);
                lastTip = tip;
            });
        }
        q.once("fifth frame aligns and hits the new lane once", () -> {
            q.require(heldBeam.equals(beamPose(q)), "off-frame hit moved the braid early");
            q.require(q.hits("EnergyBeam", turnedTarget) == 1 && turnedTarget.getHealth() < before,
                    "missed or repeated contact on alignment");
        });
        q.once("the abandoned path cannot deal detached damage", () -> {
            braid(new Vector(1, 0, 0), true);
            q.require(q.hits("EnergyBeam", witness) == 0 && witness.getHealth() == before, "old lane took damage");
            q.put(q.b(10, 2, 4), Material.STONE);
        });
        q.once("nearby obstruction retracts the entire model without loose pieces", () -> {
            q.require(beam.getLocations().stream().allMatch(at -> at.getX() < 10)
                    && q.b(10, 2, 4).getType() == Material.STONE, "turned beam extended through new cover");
            braid(new Vector(1, 0, 0), true);
            q.sneak(q.one, false);
        });
        q.until("turned rope clears on release", 3, () -> beam.isRemoved()
                && beam.pulseCount() == 0 && q.displays() == chips().size());
        q.until("no lasting impact displays", 14, () -> q.displays() == 0);

        cornerShot(false);
        cornerShot(true);

        q.group("EnergyBeam bent clash");
        q.once("extend the first channel south", () -> {
            q.bind("EnergyBeam");
            q.bind(q.two, "EnergyBeam", 1);
            q.sneak(q.one, true);
            beam = q.active(EnergyBeam.class);
        });
        q.until("parallel east-facing players with the second shot crossing only the arc", 11, () -> {
            if (beam.pulseCount() < 10) return false;
            q.aim(q.one, q.one.getEyeLocation().add(7, 0, 0));
            q.face(q.two, q.at(9.4, 1, 9.2), q.at(12, 1 + q.two.getEyeHeight(), 9.2));
            q.sneak(q.two, true);
            opposed = q.active(q.two, EnergyBeam.class);
            return true;
        });
        q.once("the two visible paths collide on the first frame of the bend", () -> {
            q.require(beam.isRemoved() && opposed.isRemoved() && beam.pulseCount() == 0 && opposed.pulseCount() == 0
                    && q.displays() == debris(q.at(10.4, 2, 9.2)).size()
                    && q.bp(q.one).isOnCooldown("EnergyBeam") && q.bp(q.two).isOnCooldown("EnergyBeam"),
                    "missed curved clash or lingering channel");
            q.sneak(q.one, false);
            q.sneak(q.two, false);
        });

        q.group("EnergyBeam");
        q.once("channel blue energy at a blocked target", () -> {
            q.bind("EnergyBeam");
            q.put(q.b(7, 2, 8), Material.STONE);
            witness = q.spawn(q.at(7.5, 1, 11.5), Cow.class);
            witness.setAdult();
            witness.setAI(false);
            witness.getAttribute(Attribute.KNOCKBACK_RESISTANCE).setBaseValue(1);
            witness.setHealth(8);
            double stamina = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            beam = q.active(EnergyBeam.class);
            q.require("BLUE".equals(beam.color()) && Stamina.remaining(q.one) == stamina - 40, "initial hue or debit");
        });
        q.until("tiny chips start at the exposed face of the wall", 8, () -> {
            if (chips().isEmpty()) return false;
            Location face = q.at(7.5, 2, 8);
            fragments = debris(face);
            q.require(fragments.values().stream().allMatch(at -> at.getZ() < face.getZ()
                    && at.distanceSquared(face) < 1.44), "beam debris started away from the struck face");
            return true;
        });
        q.waitTicks(4);
        q.once("solid wall bounds the lit braid and sheds tiny temporary chips", () -> {
            braid(new Vector(0, 0, 1), true);
            intact(8, true);
            q.require(fragments.entrySet().stream().anyMatch(e -> e.getKey().isValid()
                    && e.getKey().getLocation().distanceSquared(e.getValue()) > .16)
                    && chips().stream().allMatch(p -> p.getLocation().distanceSquared(q.at(7.5, 2, 8)) < 9),
                    "wall chips failed to scatter close to the impact");
            q.require(witness.getHealth() == 8 && beam.getLocations().stream().allMatch(at -> at.getZ() < 8),
                    "energy crossed solid terrain");
            q.put(q.b(7, 2, 8), Material.AIR);
        });
        q.until("blue pulse damages after opening the lane", 10,
                () -> witness.getHealth() < 8 && q.hits("EnergyBeam", witness) > 0);
        q.once("punch cycles the channel in place", () -> {
            q.punch(q.one);
            q.require(q.active(EnergyBeam.class) == beam && "GREEN".equals(beam.color()), "cycle replaced the beam");
        });
        q.until("new green pulses follow earlier blue ones on the next display frame", 3,
                () -> beamParts(Material.EMERALD_BLOCK).size() >= 2 && !beamParts(Material.LAPIS_BLOCK).isEmpty());
        q.until("green restores the injured target", 12, () -> witness.getHealth() > 8);
        q.once("release stops emission", () -> q.sneak(q.one, false));
        q.until("release retires every display and charges recovery", 4, () -> beam.isRemoved()
                && beam.pulseCount() == 0 && q.displays() == 0 && q.bp(q.one).isOnCooldown("EnergyBeam"));
        q.once("impact left the opened lane intact", () -> intact(8, false));

        q.group("EnergyBeam clash");
        q.once("align opposing channels with an off-axis witness", () -> {
            q.bind("EnergyBeam");
            q.bind(q.two, "EnergyBeam", 1);
            q.face(q.two, q.at(7.5, 1, 16.5), q.one.getEyeLocation());
            witness = q.spawn(q.at(9.5, 1, 10.5), Cow.class);
            witness.setAdult();
            witness.setAI(false);
            before = witness.getHealth();
        });
        q.once("both channels are live", () -> {
            q.sneak(q.one, true);
            q.sneak(q.two, true);
            beam = q.active(EnergyBeam.class);
            opposed = q.active(q.two, EnergyBeam.class);
        });
        q.once("no burst before intersection", () -> {
            q.require(beam.pulseCount() > 0 && opposed.pulseCount() > 0 && witness.getHealth() == before
                    && chips().isEmpty(),
                    "missing pulse or premature burst");
        });
        q.until("opposed pulses collide leaving only tiny debris", 10, () -> {
            if (!beam.isRemoved() || !opposed.isRemoved()) return false;
            intact(10, false);
            fragments = debris(q.at(7.5, 2, 10.5));
            fragmentsMoved = false;
            q.require(q.displays() == fragments.size(), "clash left beam displays behind");
            return true;
        });
        q.once("burst hits off-axis and retires both channels", () -> {
            q.require(witness.getHealth() < before && q.hits("EnergyBeam", witness) == 1
                    && beam.pulseCount() == 0 && opposed.pulseCount() == 0
                    && q.bp(q.one).isOnCooldown("EnergyBeam") && q.bp(q.two).isOnCooldown("EnergyBeam"),
                    "clash burst or recovery");
            q.sneak(q.one, false);
            q.sneak(q.two, false);
        });
        q.until("clash debris travels then clears within fourteen ticks", 13, () -> {
            intact(10, false);
            fragmentsMoved |= fragments.entrySet().stream().anyMatch(e -> e.getKey().isValid()
                    && e.getKey().getLocation().distanceSquared(e.getValue()) > .001);
            if (q.displays() != 0) return false;
            q.require(fragmentsMoved && fragments.keySet().stream().noneMatch(BlockDisplay::isValid),
                    "clash debris vanished without motion or survived cleanup");
            return true;
        });
    }

    private record Profile(List<Element> elements, List<Element.SubElement> subelements, Map<Integer,String> binds,
                           boolean enabled, boolean passives, boolean removed) {
        Profile(BendingPlayer bp) {
            this(bp.savedElements(), List.copyOf(bp.getSubElements()), bp.savedBinds(),
                    bp.isToggled(), bp.isToggledPassives(), bp.isPermaRemoved());
        }
    }

    private void nonOperator(Runnable action) {
        q.require(q.one.isOp(), "expected synthetic operator");
        try {
            q.one.setOp(false);
            q.require(!q.one.isOp() && q.one.hasPermission("bending.avatar")
                    && q.one.hasPermission("bending.ability.EnergySever") && q.one.hasPermission("bending.command.energy")
                    && q.bp(q.one).hasElement(Element.ENERGY), "explicit permissions missing on non-operator");
            action.run();
        } finally {
            q.one.setOp(true);
        }
    }

    private void restoreCommand() {
        q.require(Bukkit.dispatchCommand(q.one, "b energy restore " + q.two.getName()), "restore command not routed");
    }

    private void seal() {
        q.group("EnergySeal expiry");
        q.once("check one-minute default and start through the bound slot", () -> {
            q.require(CoreAbility.getConfig().getInt("Abilities.Avatar.EnergySeal.Duration") == 1200,
                    "the default seal should last one minute");
            q.edit("Abilities.Avatar.EnergySeal.Charge", 5);
            q.edit("Abilities.Avatar.EnergySeal.Duration", 14);
            q.bind("EnergySeal");
            q.bind(q.two, "AirBlast", 1);
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            q.aim(q.one, q.two.getLocation().add(0, 1, 0));
            target = new Profile(q.bp(q.two));
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.active("EnergySeal");
            q.require(Stamina.remaining(q.one) == before && !EnergyLocks.isLocked(q.two.getUniqueId()),
                    "seal charged or applied before the windup");
        });
        q.until("the paid seal takes effect", 10, () -> EnergyLocks.isLocked(q.two.getUniqueId()));
        q.once("seal suppresses casts without changing the saved profile", () -> {
            q.sneak(q.one, false);
            q.punch(q.two);
            q.require(!EnergyLocks.isSevered(q.two.getUniqueId()) && !CoreAbility.hasAbility(q.two, AirBlast.class)
                    && !q.bp(q.two).canBend(CoreAbility.getAbility(AirBlast.class))
                    && target.equals(new Profile(q.bp(q.two))) && Stamina.remaining(q.one) == before - 80
                    && q.bp(q.one).isOnCooldown("EnergySeal") && !q.live("EnergySeal") && q.displays() == 0,
                    "seal remained active, cost changed, profile edited or cast escaped");
        });
        q.until("expiry resumes bending without a restore command", 40, () -> !EnergyLocks.isLocked(q.two.getUniqueId())
                && q.bp(q.two).canBend(CoreAbility.getAbility(AirBlast.class)));
        q.once("original bind works immediately after expiry", () -> {
            q.require(target.equals(new Profile(q.bp(q.two))), "passive refresh changed saved choices");
            q.punch(q.two);
            q.active(q.two, AirBlast.class);
        });
    }

    private void sever() {
        q.group("EnergySever");
        q.once("place the target in sight inside sever range", () -> {
            q.edit("Abilities.Avatar.EnergySever.Charge", 9);
            for (String permission : List.of("bending.avatar", "bending.avatar.energybending",
                    "bending.ability.EnergySever", "bending.command.energy"))
                q.permission(q.one, permission, true);
            q.bind("EnergySever");
            q.bind(q.two, "AirBlast", 1);
            q.bp(q.two).getAbilities().put(2, "EnergyBeam");
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            q.aim(q.one, q.two.getLocation().add(0, 1, 0));
            target = new Profile(q.bp(q.two));
            q.require(!target.removed() && target.enabled() && !target.elements().isEmpty()
                    && !target.subelements().isEmpty() && q.bp(q.two).canBend(CoreAbility.getAbility(AirBlast.class)),
                    "target lacks a working profile");
            before = Stamina.remaining(q.one);
        });
        q.once("explicit permission cannot replace operator status", () -> nonOperator(() -> {
            q.require(!q.bp(q.one).canBindPreview(CoreAbility.getAbility(EnergySever.class)), "non-operator eligible to bind sever");
            q.sneak(q.one, true);
            q.require(!q.live("EnergySever") && !EnergyLocks.isLocked(q.two.getUniqueId())
                    && Stamina.remaining(q.one) == before, "non-operator began sever");
            q.sneak(q.one, false);
        }));
        q.once("operator begins a cancellable channel", () -> {
            q.sneak(q.one, true);
            q.active(EnergySever.class);
        });
        q.until("unpaid visible windup", 4, () -> q.displays() > 0);
        q.once("early release cancels without a debit or lock", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("EnergySever") && q.displays() == 0 && Stamina.remaining(q.one) == before
                    && !q.bp(q.one).isOnCooldown("EnergySever") && !EnergyLocks.isLocked(q.two.getUniqueId()),
                    "cancelled sever left charge, visual or lock");
        });
        q.once("target starts bending before the full channel", () -> {
            q.slot(q.two, 2);
            q.sneak(q.two, true);
            beam = q.active(q.two, EnergyBeam.class);
        });
        q.once("hold sneak to charge the same nearby target", () -> {
            q.sneak(q.one, true);
            q.active(EnergySever.class);
            q.require(!EnergyLocks.isLocked(q.two.getUniqueId()) && !beam.isRemoved(), "premature sever");
        });
        q.waitTicks(4);
        q.once("mid-charge still permits bending and has no cost", () -> {
            q.active(EnergySever.class);
            q.require(!EnergyLocks.isLocked(q.two.getUniqueId()) && !beam.isRemoved()
                    && Stamina.remaining(q.one) == before, "sever applied or charged before the configured windup");
        });
        q.until("complete the sever", 13, () -> EnergyLocks.isSevered(q.two.getUniqueId()));
        q.once("sever cancels casts and preserves the profile", () -> {
            q.sneak(q.one, false);
            if (q.two.isSneaking()) q.sneak(q.two, false);
            q.require(EnergyLocks.isLocked(q.two.getUniqueId()) && beam.isRemoved() && !q.live("EnergySever")
                    && q.displays() == 0 && q.bp(q.one).isOnCooldown("EnergySever")
                    && Stamina.remaining(q.one) == before - 80, "charge payment or cast retirement");
            q.require(target.equals(new Profile(q.bp(q.two))), "sever modified grants, preferences or binds");
            q.slot(q.two, 1);
            q.punch(q.two);
            q.require(!q.bp(q.two).canBend(CoreAbility.getAbility(AirBlast.class))
                    && !CoreAbility.hasAbility(q.two, AirBlast.class), "severed player still cast AirBlast");
        });
        q.once("non-operator cannot restore even with the command permission", () -> {
            nonOperator(this::restoreCommand);
            q.require(EnergyLocks.isSevered(q.two.getUniqueId()), "non-operator lifted the restriction");
        });
        q.once("operator restores by exact online name", () -> {
            restoreCommand();
            q.require(!EnergyLocks.isLocked(q.two.getUniqueId()) && !EnergyLocks.isSevered(q.two.getUniqueId())
                    && target.equals(new Profile(q.bp(q.two))), "restore failed or modified the profile");
            q.punch(q.two);
            q.active(q.two, AirBlast.class);
        });
    }
}
