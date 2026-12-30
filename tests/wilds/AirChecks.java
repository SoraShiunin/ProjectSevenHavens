package checks;

import java.util.HashMap;

import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.ClickType;
import org.bukkit.Bukkit;
import org.bukkit.GameEvent;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.entity.EntityTargetEvent.TargetReason;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Real gestures and contacts in the disposable Wilds arena, including all four Air recipes. */
final class AirChecks {
    private final WildsCheck q;
    private Cow bystander;
    private Creeper hostile;
    private Wolf pet, other;
    private Location start, previous;
    private Mannequin body;
    private float flySpeed;
    private double before;

    private AirChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var air = new AirChecks(q);
        // Native wolves remember their owner's recent attackers even across fixture resets.
        // Test a peaceful recall before either player has fought or taken a body hit.
        air.recall();
        air.taming();
        air.gusts();
        air.movement();
        air.focus();
        air.sound();
        air.combos();
        air.scout(false);
        air.scout(true);
    }

    private double stamina() { return Stamina.remaining(q.one); }
    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }
    private void spent(double initial, double expected) {
        double actual = initial - stamina();
        q.require(Math.abs(actual - expected) < .001, "stamina debit " + actual + " expected " + expected);
    }

    private void clear(String name) {
        q.require(!q.live(name) && q.displays() == 0, name + " still active or left a display");
    }

    private void gusts() {
        q.group("AirBlade");
        q.once("ability permission gates punch", () -> {
            q.bind("AirBlade");
            q.face(q.two, q.at(7.5, 1, 10), null);
            q.permission(q.one, "bending.ability.AirBlade", false);
            double initial = stamina();
            q.punch(q.one);
            clear("AirBlade");
            q.require(!cooling("AirBlade"), "denied blade started cooldown");
            spent(initial, 0);
            q.permission(q.one, "bending.ability.AirBlade", true);
        });
        q.once("launch through a close miss", () -> {
            bystander = q.spawn(q.at(8.65, 1.5, 6.5), Cow.class);
            bystander.setAI(false);
            before = bystander.getHealth();
            double initial = stamina();
            q.punch(q.one);
            q.active("AirBlade");
            spent(initial, 16);
            q.require(cooling("AirBlade"), "missing blade cooldown");
        });
        q.until("crescent reaches target", 8, () -> !q.live("AirBlade"));
        q.once("only direct contact hurts", () -> {
            q.require(bystander.getHealth() == before && q.hits("AirBlade", bystander) == 0
                    && q.two.getHealth() < 20 && q.hits("AirBlade", q.two) == 1,
                    "blade close miss / direct hit " + bystander.getHealth() + " / " + q.two.getHealth());
            clear("AirBlade");
        });

        q.group("AirBlade wall");
        q.once("launch at obstructed target", () -> {
            q.bind("AirBlade");
            q.face(q.two, q.at(7.5, 1, 9.5), null);
            for (int y = 1; y <= 5; y++) q.put(q.b(7, y, 6), Material.STONE);
            q.punch(q.one);
            q.active("AirBlade");
        });
        q.until("wall ends blade", 6, () -> !q.live("AirBlade"));
        q.once("wall protects target", () -> q.require(q.two.getHealth() == 20
                && q.b(7, 2, 6).getType() == Material.STONE, "blade reached through stone"));

        q.group("AirKick");
        q.once("start veto prevents impulse and charge", () -> {
            q.bind("AirKick");
            q.face(q.two, q.at(9.5, 1, 6.5), null);
            q.veto("AirKick");
            double initial = stamina();
            q.sneak(q.one, true);
            clear("AirKick");
            q.require(!cooling("AirKick") && Math.abs(q.two.getVelocity().getX()) < .001, "vetoed kick moved target");
            spent(initial, 0);
        });
        q.once("release vetoed kick", () -> {
            q.sneak(q.one, false);
            q.veto(null);
        });
        q.once("launch a kick with impulses vetoed", () -> {
            before = stamina();
            q.vetoVelocity(true);
            q.sneak(q.one, true);
            q.active("AirKick");
        });
        // The wave advances one block per tick. Keep the veto through the whole sweep.
        q.until("vetoing the impulse also prevents payment", 7, () -> {
            q.require(!cooling("AirKick") && Math.abs(q.two.getVelocity().getX()) < .001, "vetoed impulse landed");
            spent(before, 0);
            return !q.live("AirKick");
        });
        q.once("allow impulses", () -> {
            q.sneak(q.one, false);
            q.vetoVelocity(false);
        });
        q.once("launch toward two equidistant targets", () -> {
            bystander = q.spawn(q.at(5.5, 1, 6.5), Cow.class);
            bystander.setAI(false);
            before = stamina();
            q.sneak(q.one, true);
            q.active("AirKick");
            q.require(!cooling("AirKick"), "kick cooled down before contact");
            spent(before, 0);
        });
        q.until("opposite lateral pushes cost one kick", 7, () -> {
            if (!cooling("AirKick")) {
                q.active("AirKick");
                spent(before, 0);
                return false;
            }
            q.require(bystander.getVelocity().getX() < -2 && q.two.getVelocity().getX() > 2,
                    "kick velocities " + bystander.getVelocity() + " / " + q.two.getVelocity());
            spent(before, 80);
            return true;
        });
        q.until("wave ends after the outer ring", 4, () -> {
            spent(before, 80);
            if (q.live("AirKick")) return false;
            clear("AirKick");
            return true;
        });

        q.group("GaleGust");
        q.once("place target away from original aim", () -> {
            q.bind("GaleGust");
            q.face(q.two, q.at(10.2, 1, 6), null);
        });
        q.once("launch south and steer east", () -> {
            q.punch(q.one);
            start = q.active("GaleGust").getLocation().clone();
            q.aim(q.one, q.one.getEyeLocation().add(4, 0, 0));
            q.sneak(q.one, true);
        });
        q.until("steered path leaves the original line", 5,
                () -> q.active("GaleGust").getLocation().getX() - start.getX() > .5);
        q.until("off-axis damage and forward push", 7,
                () -> q.two.getHealth() < 20 && q.two.getVelocity().getX() > .2);
        q.until("gust and wake expire", 18, () -> !q.live("GaleGust"));
    }

    private void movement() {
        q.group("AirGlide");
        q.until("grounded", 12, () -> q.one.isOnGround());
        q.once("cannot glide from ground", () -> {
            q.bind("AirGlide");
            double initial = stamina();
            q.sneak(q.one, true);
            clear("AirGlide");
            spent(initial, 0);
        });
        q.once("move into open air", () -> {
            q.sneak(q.one, false);
            q.face(q.one, q.at(7.5, 6, 4.5), null);
        });
        q.until("airborne", 12, () -> !q.one.isOnGround());
        q.once("forward glide with controlled descent", () -> {
            double initial = stamina();
            q.sneak(q.one, true);
            q.active("AirGlide");
            Vector motion = q.one.getVelocity();
            q.require(motion.getZ() > .5 && motion.getY() < 0 && motion.getY() > -.1, "glide " + motion);
            spent(initial, 10);
        });
        q.once("release retains glide", () -> {
            q.sneak(q.one, false);
            q.active("AirGlide");
        });
        q.once("next tap stops without granting flight", () -> {
            q.sneak(q.one, true);
            clear("AirGlide");
            q.require(!q.one.isFlying() && !q.one.getAllowFlight(), "glide leaked flight");
        });

        q.group("DeflectStance");
        q.once("punch enters stance for free", () -> {
            q.bind("DeflectStance");
            // Empty-slot attacks otherwise have a random chance to chi-block the defender.
            q.permission(q.two, "bending.chi.passive", false);
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            double initial = stamina();
            q.punch(q.one);
            q.require(q.bp(q.one).getStance() == q.active("DeflectStance"), "stance not selected");
            spent(initial, 0);
        });
        q.once("accepted melee hurts defender and pushes attacker", () -> {
            double initial = stamina();
            q.one.damage(2, q.two);
            q.require(q.one.getHealth() < 20 && q.two.getVelocity().getZ() > .5 && q.two.getHealth() == 20,
                    "deflection health " + q.one.getHealth() + " attacker velocity " + q.two.getVelocity());
            spent(initial, 8);
            q.two.setVelocity(new Vector());
            double hurt = q.one.getHealth();
            q.one.damage(4, q.two); // Exceed the first hit's native damage threshold in the same interval.
            spent(initial, 8);
            q.require(q.one.getHealth() < hurt && q.two.getVelocity().getZ() == 0, "counter repeated inside interval");
        });
        q.once("punch leaves stance", () -> {
            q.punch(q.one);
            clear("DeflectStance");
            q.require(q.bp(q.one).getStance() == null && cooling("DeflectStance"), "stance exit");
        });

        q.group("QuietStep");
        q.once("sculk receives ordinary vibrations but not movement", () -> {
            Block sensor = q.b(7, 1, 7);
            q.put(sensor, Material.SCULK_SENSOR);
            q.require(muted(sensor, GameEvent.STEP) && muted(sensor, GameEvent.HIT_GROUND), "loud footfall");
            q.require(!muted(sensor, GameEvent.BLOCK_CHANGE) && !muted(q.b(7, 0, 7), GameEvent.STEP),
                    "quieted an unrelated event or block");
            q.permission(q.one, "bending.ability.QuietStep", false);
            q.require(!muted(sensor, GameEvent.STEP), "passive ignored permission denial");
        });
    }

    private boolean muted(Block block, GameEvent type) {
        var event = new BlockReceiveGameEvent(type, block, q.one);
        Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled();
    }

    private boolean boosted(PotionEffectType type, int amplifier) {
        var effect = q.one.getPotionEffect(type);
        return effect != null && effect.getAmplifier() >= amplifier;
    }

    private void focus() {
        q.group("Meditate");
        q.until("stationary on ground", 12, () -> q.one.isOnGround());
        q.once("hold focus", () -> {
            q.bind("Meditate");
            q.edit("Abilities.Air.Meditate.Charge", 8);
            q.edit("Abilities.Air.Meditate.Duration", 8);
            before = stamina();
            q.sneak(q.one, true);
            q.active("Meditate");
        });
        q.until("four focus wisps", 7, () -> q.displays() == 4);
        q.once("accepted hit interrupts focus", () -> {
            q.one.damage(2);
            q.require(q.one.getHealth() < 20, "interruption hit refused");
        });
        q.until("interrupted charge closes", 4, () -> !q.live("Meditate"));
        q.once("no early debit or boost", () -> {
            clear("Meditate");
            spent(before, 0);
            q.require(!cooling("Meditate") && !boosted(PotionEffectType.ABSORPTION, 0), "paid on interruption");
            q.sneak(q.one, false);
        });
        q.once("restart focus", () -> q.sneak(q.one, true));
        q.until("automatic absorption and movement boosts", 13, () -> boosted(PotionEffectType.ABSORPTION, 0)
                && boosted(PotionEffectType.SPEED, 4) && boosted(PotionEffectType.JUMP_BOOST, 4));
        q.once("commit clears wisps and releasing retains buffs", () -> {
            q.sneak(q.one, false);
            q.active("Meditate");
            spent(before, 20);
            q.require(q.displays() == 0 && q.one.getAbsorptionAmount() > 0, "missing absorption or leftover wisps");
        });
        q.until("meditation expires", 12, () -> !q.live("Meditate"));
        q.once("only cast effects end", () -> q.require(cooling("Meditate") && !boosted(PotionEffectType.SPEED, 4)
                && !boosted(PotionEffectType.JUMP_BOOST, 4) && !boosted(PotionEffectType.ABSORPTION, 0),
                "meditation left boosts or skipped cooldown"));
    }

    private void sound() {
        q.group("SonicBlast");
        q.once("begin sound charge", () -> {
            q.bind("SonicBlast");
            q.edit("Abilities.Air.SonicBlast.Charge", 6);
            q.face(q.two, q.at(7.5, 1, 10.5), null);
            before = stamina();
            q.sneak(q.one, true);
            q.active("SonicBlast");
        });
        q.until("lit nonpersistent notes", 4, () -> q.displays() == 4 &&
                q.world.getNearbyEntities(q.one.getEyeLocation(), 2, 2, 2, e -> e instanceof BlockDisplay note
                        && !note.isPersistent() && note.getBrightness() != null
                        && note.getScoreboardTags().contains("psh_sonic_charge")).size() == 4);
        q.once("early release", () -> q.sneak(q.one, false));
        q.until("unpaid charge removed", 3, () -> !q.live("SonicBlast"));
        q.once("cancel frees all notes, restart", () -> {
            clear("SonicBlast");
            q.require(!cooling("SonicBlast") && q.two.getHealth() == 20, "early pulse");
            spent(before, 0);
            q.sneak(q.one, true);
        });
        q.until("full charge", 10, () -> q.active("SonicBlast").getRunningTicks() >= 6 && q.displays() == 4);
        q.once("release pressure pulse", () -> {
            q.log("SONIC_BEGIN");
            // Bracket the actual sound packets on the same loopback connection.
            q.one.sendMessage("WILDS_CHECK SONIC_BEGIN");
            q.sneak(q.one, false);
        });
        q.until("notes become a moving pulse", 3, () -> q.active("SonicBlast").isCollidable() && q.displays() == 0);
        var chips = new HashMap<BlockDisplay, Location>();
        q.until("contact ends pulse with one tiny burst", 12, () -> {
            if (q.live("SonicBlast")) {
                q.require(q.displays() == 0, "debris before contact");
                return false;
            }
            var pieces = FireChecks.debris(q);
            q.require(pieces.size() == 14 && pieces.stream().allMatch(FireChecks::tiny)
                    && pieces.stream().anyMatch(p -> p.getBlock().getMaterial() == Material.SEA_LANTERN),
                    "expected one sonic chip burst, got " + pieces.size() + " pieces");
            for (var piece : pieces) {
                var location = piece.getLocation();
                q.require(location.distanceSquared(q.at(7.5, 2.4, 9)) < 2.25, "chip away from impact");
                chips.put(piece, location);
            }
            return true;
        });
        q.once("damage and both disorientation effects", () -> {
            q.one.sendMessage("WILDS_CHECK SONIC_END");
            q.log("SONIC_END");
            spent(before, 32);
            q.require(q.two.getHealth() < 20 && q.hits("SonicBlast", q.two) == 1
                    && q.two.hasPotionEffect(PotionEffectType.BLINDNESS)
                    && q.two.hasPotionEffect(PotionEffectType.NAUSEA), "missing sonic effects, hp=" + q.two.getHealth());
        });
        q.once("chips hold their initial display for the first two steps", () ->
            chips.forEach((piece, start) -> q.require(piece.isValid()
                    && piece.getLocation().distanceSquared(start) < .000001, "early chip motion")));
        q.once("sonic chips disperse after contact", () -> {
            // Three steps of the original compact pop, including drag and gravity.
            double farthest = 0;
            for (var entry : chips.entrySet()) {
                BlockDisplay piece = entry.getKey();
                Vector travel = piece.getLocation().subtract(entry.getValue()).toVector();
                double across = Math.hypot(travel.getX(), travel.getZ());
                q.require(piece.isValid() && across >= .370 && across <= 1.113
                        && travel.getY() >= .288 && travel.getY() <= .917, "invalid chip trajectory " + travel);
                farthest = Math.max(farthest, across);
            }
            q.log("SONIC_CHIPS count=" + chips.size() + " maxSidewaysAtTick3=" + farthest);
        });
        q.until("sonic chips retire within fourteen ticks", 11, () -> {
            if (q.displays() != 0) return false;
            q.require(chips.keySet().stream().noneMatch(BlockDisplay::isValid), "sonic chip escaped cleanup");
            clear("SonicBlast");
            return true;
        });
    }

    private void beginCombo(String first, String second) {
        q.bind(first);
        q.bp(q.one).getAbilities().put(2, second);
        q.sneak(q.one, true);
    }

    private void switchAndRelease() {
        q.slot(q.one, 2);
        q.sneak(q.one, false);
    }

    private void combos() {
        q.group("AirSlam");
        q.once("hold AirSwipe", () -> {
            q.face(q.two, q.at(7.5, 1, 8.5), null);
            beginCombo("AirSwipe", "AirBlast");
        });
        q.once("release on AirBlast", this::switchAndRelease);
        q.once("final sneak launches the lifting gust", () -> {
            before = stamina();
            q.sneak(q.one, true);
            q.active("AirSlam");
            q.require(!cooling("AirSlam") && q.two.getVelocity().getY() <= 0, "slam lifted before travel");
            spent(before, 0);
        });
        q.until("gust arrives and lifts opponent", 8, () -> {
            q.active("AirSlam");
            if (!cooling("AirSlam")) {
                q.require(q.two.getVelocity().getY() <= 0, "slam lifted before payment");
                spent(before, 0);
                return false;
            }
            q.require(q.two.getVelocity().getY() > 1, "slam lift " + q.two.getVelocity());
            spent(before, 60);
            q.aim(q.one, q.one.getEyeLocation().add(4, 0, 0));
            return true;
        });
        q.until("slam follows new aim", 6, () -> q.two.getVelocity().getX() > 2);
        q.once("cancel drive", () -> {
            q.active("AirSlam").remove();
            q.two.setVelocity(new Vector());
        });
        q.once("no delayed drive", () -> {
            clear("AirSlam");
            q.require(Math.abs(q.two.getVelocity().getX()) < .001, "drive survived cancellation");
        });

        q.group("AirSpin");
        q.once("hold AirBlast", () -> {
            q.face(q.two, q.at(7.5, 1, 8.5), null);
            beginCombo("AirBlast", "AirSuction");
        });
        q.once("release on AirSuction", this::switchAndRelease);
        q.once("only the forward target gets a gust", () -> {
            Cow behind = q.spawn(q.at(7.5, 1, 2), Cow.class);
            behind.setAI(false);
            start = q.two.getLocation();
            double initial = stamina();
            q.sneak(q.one, true);
            q.require(q.active("AirSpin").getLocations().size() == 1 && cooling("AirSpin"), "spin targeting");
            spent(initial, 60);
        });
        q.until("gust turns opponent in place", 18, () -> !q.live("AirSpin"));
        q.once("reversed facing without displacement", () -> {
            Location after = q.two.getLocation();
            q.require(after.getDirection().dot(start.getDirection()) < -.99 && after.distanceSquared(start) < .001,
                    "spin yaw " + start.getYaw() + " -> " + after.getYaw());
        });

        q.group("Tailwind");
        q.once("hold AirBlast", () -> {
            q.edit("Abilities.Air.Tailwind.Duration", 6);
            beginCombo("AirBlast", "AirBurst");
        });
        q.once("AirBurst release grants running speed", () -> {
            double initial = stamina();
            switchAndRelease();
            q.active("Tailwind");
            q.require(boosted(PotionEffectType.SPEED, 8) && !cooling("Tailwind"), "missing speed or early cooldown");
            spent(initial, 24);
        });
        q.until("tailwind expires", 12, () -> !q.live("Tailwind"));
        q.once("speed clears on exit", () -> q.require(!boosted(PotionEffectType.SPEED, 8)
                && cooling("Tailwind"), "speed leaked or cooldown skipped"));

        q.group("Tailwind prerequisite");
        q.once("ordinary player loses AirBurst just before release", () -> {
            q.require(q.one.isOp(), "expected disposable operator");
            try {
                q.one.setOp(false);
                q.require(!q.one.isOp() && q.one.hasPermission("bending.ability.AirBlast")
                        && q.one.hasPermission("bending.ability.AirBurst") && q.one.hasPermission("bending.ability.Tailwind"),
                        "ordinary player missing initial recipe permissions");
                double initial = stamina();
                beginCombo("AirBlast", "AirBurst");
                q.slot(q.one, 2);
                var prefix = ComboManager.getRecentlyUsedAbilities(q.one, 1);
                q.require(prefix.size() == 1 && "AirBlast".equals(prefix.getFirst().getAbilityName())
                        && prefix.getFirst().getClickType() == ClickType.SHIFT_DOWN, "AirBlast hold not recorded");
                q.permission(q.one, "bending.ability.AirBurst", false);
                q.require("AirBurst".equals(q.bp(q.one).getBoundAbilityName())
                        && !q.one.hasPermission("bending.ability.AirBurst") && q.one.hasPermission("bending.ability.AirBlast")
                        && q.one.hasPermission("bending.ability.Tailwind"), "prerequisite denial not isolated");
                q.sneak(q.one, false);
                clear("Tailwind");
                q.require(!boosted(PotionEffectType.SPEED, 8) && !cooling("Tailwind"), "denied release granted Tailwind");
                spent(initial, 0);
            } finally { q.one.setOp(true); }
        });

        q.group("SwiftStream");
        q.once("first Flight tap", () -> {
            q.edit("Abilities.Air.SwiftStream.Duration", 7);
            q.edit("Abilities.Air.SwiftStream.WallImpactTicks", 6);
            q.face(q.two, q.at(9.25, 1, 4.5), null);
            q.bind("Flight");
            q.sneak(q.one, true);
        });
        q.once("single tap does not launch", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("SwiftStream") && !q.live("Flight"), "premature stream or flight");
        });
        q.once("second Flight tap", () -> q.sneak(q.one, true));
        q.once("launch on second release without Flight", () -> {
            double initial = stamina();
            q.sneak(q.one, false);
            q.active("SwiftStream");
            q.require(!q.live("Flight") && cooling("SwiftStream") && q.one.getVelocity().getZ() > 3
                    && q.one.getVelocity().getY() > 0, "stream launch " + q.one.getVelocity());
            q.require(q.two.getVelocity().getZ() > 1, "no initial wake impulse " + q.two.getVelocity());
            spent(initial, 60);
        });
        q.once("hold target inside wake", () -> q.two.setVelocity(new Vector()));
        q.once("no second impulse", () -> {
            q.active("SwiftStream");
            q.require(Math.abs(q.two.getVelocity().getZ()) < .001, "wake pushed twice");
        });
        q.until("wake and impact observation end", 15, () -> !q.live("SwiftStream"));
    }

    private static final NamespacedKey JOURNAL = new NamespacedKey("projectsevenhavens", "scout_return");

    private void spiritualCharge() {
        q.until("three lit temporary wisps", 4, () -> q.displays() == 3 && q.world.getEntitiesByClass(BlockDisplay.class)
                .stream().filter(e -> e.isValid() && !e.isPersistent() && e.getBrightness() != null
                        && e.getScoreboardTags().contains("psh_spiritual_charge")).count() == 3);
    }

    private void scout(boolean hit) {
        q.group(hit ? "SpiritScout body damage" : "SpiritScout");
        // The return and setup teleports share an anchor. A teleport acknowledgement
        // precedes the client's next position packet, so an old grounded bit can
        // survive setup. Observe a fresh landing before starting the stationary hold.
        q.once("leave support before projection", () -> q.face(q.one, q.at(7.5, 2, 4.5), null));
        q.until("airborne before projection", 12, () -> !q.one.isOnGround());
        q.once("land at anchor", () -> q.face(q.one, q.at(7.5, 1, 4.5), null));
        q.until("hold at anchor", 12, () -> {
            if (!q.one.isOnGround()) return false;
            q.require(q.one.getLocation().distanceSquared(q.at(7.5, 1, 4.5)) < .001, "wrong scout anchor");
            q.bind("SpiritScout");
            q.edit("Abilities.Air.SpiritScout.Charge", 4);
            q.edit("Abilities.Air.SpiritScout.Range", 5);
            q.face(q.two, q.at(7.5, 1, 7), q.one.getEyeLocation());
            q.permission(q.two, "bending.chi.passive", false);
            q.one.setNoDamageTicks(0);
            start = q.one.getLocation();
            flySpeed = q.one.getFlySpeed();
            q.require(q.one.getGameMode() == GameMode.SURVIVAL && !q.one.getAllowFlight()
                    && !q.one.isFlying() && !q.one.getPersistentDataContainer().has(JOURNAL), "unsafe scout start");
            q.one.getInventory().setHelmet(new ItemStack(Material.LEATHER_HELMET));
            q.sneak(q.one, true);
            q.active("SpiritScout");
            return true;
        });
        spiritualCharge();
        q.until("project to spectator", 10, () -> {
            if (q.one.getGameMode() == GameMode.SPECTATOR) return true;
            boolean live = q.live("SpiritScout");
            if (!live || q.elapsed == 9) {
                throw new IllegalStateException("projection tick=" + (q.elapsed + 1) + " live=" + live
                        + " grounded=" + q.one.isOnGround() + " held=" + q.one.isSneaking()
                        + " drift2=" + q.one.getLocation().distanceSquared(start)
                        + " mode=" + q.one.getGameMode() + " allowFlight=" + q.one.getAllowFlight()
                        + " journal=" + q.one.getPersistentDataContainer().has(JOURNAL)
                        + " wisps=" + q.displays() + " cooldown=" + cooling("SpiritScout")
                        + " stamina=" + stamina());
            }
            return false;
        });
        q.once("one vulnerable body, no duplicated gear", () -> {
            q.active("SpiritScout");
            var shells = q.world.getNearbyEntities(start, 2, 2, 2, e -> e instanceof Mannequin && e.isValid());
            q.require(shells.size() == 1 && q.displays() == 0 && q.one.getPersistentDataContainer().has(JOURNAL),
                    "body, wisps or journal incorrect");
            body = (Mannequin) shells.iterator().next();
            var helmet = body.getEquipment().getHelmet();
            q.require(!body.isPersistent() && !body.isInvulnerable() && body.getLocation().distanceSquared(start) < .01
                    && (helmet == null || helmet.getType().isAir()), "body misplaced, protected or holding copied gear");
            q.sneak(q.one, false);
        });
        q.once("normal travel allowed, escape blocked", () -> {
            q.active("SpiritScout");
            var nearby = new PlayerMoveEvent(q.one, start.clone(), start.clone().add(1, 0, 0));
            var far = new PlayerMoveEvent(q.one, start.clone(), start.clone().add(0, 0, 7));
            var teleport = new PlayerTeleportEvent(q.one, start.clone(), start.clone().add(1, 0, 0),
                    PlayerTeleportEvent.TeleportCause.PLUGIN);
            Bukkit.getPluginManager().callEvent(nearby);
            Bukkit.getPluginManager().callEvent(far);
            Bukkit.getPluginManager().callEvent(teleport);
            q.require(!nearby.isCancelled() && far.isCancelled() && teleport.isCancelled(), "scout travel guard");
            if (!hit) q.log("SCOUT_STEP");
        });
        if (!hit) q.until("loopback spectator moves while body stays", 30, () -> {
            q.active("SpiritScout");
            q.require(body.isValid() && body.getLocation().distanceSquared(start) < .01, "body followed scout");
            return q.one.getLocation().distanceSquared(start.clone().add(1, 0, 0)) < .001;
        });
        q.once(hit ? "strike body while first return is vetoed" : "tap to return", () -> {
            if (hit) interruptReturn();
            else q.sneak(q.one, true);
        });
        q.until("survival restored", 8, () -> !q.live("SpiritScout") && q.one.getGameMode() == GameMode.SURVIVAL
                && (!hit || q.one.getHealth() < 20));
        q.once("body, journal and spectator powers cleared", () -> {
            clear("SpiritScout");
            q.require(!body.isValid() && !q.one.getPersistentDataContainer().has(JOURNAL)
                    && q.one.getLocation().distanceSquared(start) < .001 && !q.one.getAllowFlight() && !q.one.isFlying()
                    && q.one.getFlySpeed() == flySpeed && cooling("SpiritScout"), "scout return did not restore state");
            var helmet = q.one.getInventory().getHelmet();
            q.require(helmet != null && helmet.getType() == Material.LEATHER_HELMET
                    && (hit ? q.one.getHealth() < 20 : q.one.getHealth() == 20), "scout gear or damage mismatch");
        });
    }

    private void interruptReturn() {
        var veto = new Listener() {
            boolean seen;
            @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
            public void change(PlayerGameModeChangeEvent event) {
                if (!seen && event.getPlayer() == q.one && event.getNewGameMode() == GameMode.SURVIVAL) {
                    seen = true;
                    event.setCancelled(true);
                }
            }
        };
        Bukkit.getPluginManager().registerEvents(veto, q);
        try { body.damage(2, q.two); }
        finally { HandlerList.unregisterAll(veto); }
        q.require(veto.seen && q.one.getGameMode() == GameMode.SPECTATOR && !body.isValid()
                && q.one.getHealth() == 20 && q.one.getPersistentDataContainer().has(JOURNAL),
                "pending return lost the journal, body cleanup or deferred hit");
    }

    private Wolf seated(Player owner, Location at) {
        Wolf wolf = q.spawn(at, Wolf.class);
        wolf.setGravity(true);
        wolf.setOwner(owner);
        wolf.setSitting(true);
        return wolf;
    }

    private void taming() {
        q.group("Taming");
        q.once("refuse another player's wolf", () -> {
            q.bind("Taming");
            q.edit("Abilities.Air.Taming.Charge", 4);
            other = seated(q.two, q.at(7.5, 1, 8.5));
            q.aim(q.one, other.getBoundingBox().getCenter().toLocation(q.world));
            before = stamina();
            q.sneak(q.one, true);
            clear("Taming");
            q.require(q.two.equals(other.getOwner()) && !cooling("Taming"), "foreign wolf changed");
            spent(before, 0);
        });
        q.once("aim at wild wolf", () -> {
            q.sneak(q.one, false);
            other.remove();
            pet = q.spawn(q.at(7.5, 1, 8.5), Wolf.class);
            q.aim(q.one, pet.getBoundingBox().getCenter().toLocation(q.world));
        });
        q.once("charge without immediate ownership", () -> {
            q.sneak(q.one, true);
            q.active("Taming");
            q.require(!pet.isTamed(), "instant tame");
        });
        spiritualCharge();
        q.until("charge tames wolf", 10, () -> pet.isTamed() && !q.live("Taming"));
        q.once("native ownership and payment", () -> {
            q.require(q.one.equals(pet.getOwner()) && cooling("Taming"), "wolf owner or cooldown");
            spent(before, 20);
            clear("Taming");
        });

        q.group("Taming truce");
        q.once("aim at engaged hostile mob", () -> {
            q.bind("Taming");
            q.edit("Abilities.Air.Taming.Charge", 3);
            hostile = q.spawn(q.at(7.5, 1, 10.5), Creeper.class);
            hostile.setTarget(q.one);
            q.aim(q.one, hostile.getBoundingBox().getCenter().toLocation(q.world));
            q.require(hostile.getTarget() == q.one, "missing hostile target");
        });
        q.once("hold to calm", () -> q.sneak(q.one, true));
        q.until("calm drops aggro", 8, () -> cooling("Taming") && hostile.getTarget() == null);
        q.once("truce blocks retargeting until damage", () -> {
            q.sneak(q.one, false);
            q.active("Taming");
            var beforeHit = new EntityTargetLivingEntityEvent(hostile, q.one, TargetReason.CLOSEST_PLAYER);
            Bukkit.getPluginManager().callEvent(beforeHit);
            q.require(beforeHit.isCancelled(), "calm allowed retargeting");
            double health = hostile.getHealth();
            hostile.damage(2);
            q.require(hostile.getHealth() < health, "truce hit refused");
            clear("Taming");
            var afterHit = new EntityTargetLivingEntityEvent(hostile, q.one, TargetReason.CLOSEST_PLAYER);
            Bukkit.getPluginManager().callEvent(afterHit);
            q.require(!afterHit.isCancelled(), "truce outlived damage");
        });

    }

    private String recallState() {
        Location at = pet.getLocation();
        var target = pet.getTarget();
        return "tick=" + q.elapsed + " x=" + at.getX() + " y=" + (at.getY() - q.floor) + " z=" + at.getZ()
                + " ai=" + pet.hasAI() + " aware=" + pet.isAware() + " sitting=" + pet.isSitting()
                + " grounded=" + pet.isOnGround() + " active=" + q.live("WhistleCall")
                + " target=" + (target == null ? "none" : target.getType());
    }

    private void recall() {
        q.group("WhistleCall");
        q.once("seat two owners' wolves", () -> {
            q.bind("WhistleCall");
            q.edit("Abilities.Air.WhistleCall.Charge", 4);
            q.edit("Abilities.Air.WhistleCall.Duration", 70);
            pet = seated(q.one, q.at(7.5, 1, 10.5));
            other = seated(q.two, q.at(10.5, 1, 10.5));
        });
        q.until("both pets seated on solid ground", 12, () -> pet.isOnGround() && other.isOnGround()
                && pet.isSitting() && other.isSitting() && pet.getTarget() == null && other.getTarget() == null);
        q.once("call seated companion", () -> {
            q.require(pet.hasAI() && pet.isAware() && pet.getLocation().distanceSquared(q.one.getLocation()) > 25,
                    "invalid recall start " + recallState());
            previous = pet.getLocation();
            before = stamina();
            q.sneak(q.one, true);
            q.active("WhistleCall");
        });
        spiritualCharge();
        q.until("own pet stands", 10, () -> !pet.isSitting() && cooling("WhistleCall"));
        q.once("release whistle, keep walking", () -> {
            spent(before, 12);
            q.sneak(q.one, false);
            q.active("WhistleCall");
        });
        q.until("walk home and sit again", 65, () -> {
            Location now = pet.getLocation();
            if (q.elapsed % 15 == 0 || !q.live("WhistleCall") || pet.getTarget() != null) {
                q.log("RECALL " + recallState());
            }
            q.require(pet.getTarget() == null, "combat interrupted peaceful recall " + recallState());
            q.require(other.isSitting() && q.two.equals(other.getOwner()), "foreign pet recalled");
            q.require(now.distanceSquared(previous) < 2.25, "pet teleported");
            previous = now;
            if (q.live("WhistleCall")) return false;
            q.require(pet.isSitting() && now.distanceSquared(q.one.getLocation()) < 11,
                    "recall released before seated arrival " + recallState());
            return true;
        });
        q.once("release all recall state", () -> {
            clear("WhistleCall");
            q.require(q.one.equals(pet.getOwner()) && pet.isSitting() && other.isSitting(), "sitting state leaked");
        });
    }
}
