package checks;

import org.bukkit.Bukkit;
import org.bukkit.GameEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.LandingDraft;

/** Air channels, movement, floor marks and passives in the disposable arena. */
final class AirExtraChecks {
    private final WildsCheck q;
    private double before;
    private Location origin;

    private AirExtraChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var air = new AirExtraChecks(q);
        air.breath();
        air.scooter();
        air.echo();
        air.landing();
        air.step();
        air.passives();
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }

    private void spent(double expected) {
        double actual = before - Stamina.remaining(q.one);
        q.require(Math.abs(actual - expected) < .001, "spent " + actual + " expected " + expected);
    }

    private void free(String name) {
        q.require(!q.live(name) && !cooling(name), name + " started or cooled down");
        spent(0);
    }

    private void breath() {
        q.group("AirBreath");
        q.once("veto leaves the channel closed", () -> {
            q.bind("AirBreath");
            q.edit("Abilities.Air.AirBreath.GrowTime", 200);
            q.face(q.two, q.at(7.5, 1, 8.5), null);
            before = Stamina.remaining(q.one);
            q.veto("AirBreath");
            q.sneak(q.one, true);
            free("AirBreath");
            q.sneak(q.one, false);
            q.veto(null);
        });
        q.once("open channel and switch to an empty slot", () -> {
            q.sneak(q.one, true);
            q.active("AirBreath");
            spent(16);
            q.slot(q.one, 2);
        });
        q.until("growing beam hits and pushes off slot", 6, () -> {
            var cast = q.active("AirBreath");
            q.require(!cooling("AirBreath"), "channel already cooling");
            spent(16 + .4 * cast.getRunningTicks());
            if (q.hits("AirBreath", q.two) == 0) return false;
            q.require(q.two.getHealth() < 20 && q.two.getVelocity().getZ() > 0,
                    "breath contact hp=" + q.two.getHealth() + " motion=" + q.two.getVelocity());
            q.sneak(q.one, false);
            q.require(!q.live("AirBreath") && cooling("AirBreath"), "off-slot release did not close");
            before = Stamina.remaining(q.one);
            return true;
        });
        q.once("no further channel drain", () -> spent(0));
    }

    private void scooter() {
        q.group("AirScooter");
        q.until("grounded", 12, () -> q.one.isOnGround());
        q.once("sprint on ground cannot start a ride", () -> {
            q.bind("AirScooter");
            before = Stamina.remaining(q.one);
            q.one.setSprinting(true);
            q.punch(q.one);
            free("AirScooter");
            q.one.setSprinting(false);
            q.face(q.one, q.at(7.5, 3, 4.5), null);
        });
        q.until("airborne", 12, () -> !q.one.isOnGround());
        q.once("jump alone cannot start a ride", () -> {
            q.punch(q.one);
            free("AirScooter");
        });
        q.once("sprint in air grants controlled flight", () -> {
            q.one.setSprinting(true);
            q.punch(q.one);
            q.active("AirScooter");
            spent(15);
            q.require(q.one.getAllowFlight() && q.one.isFlying() && !q.one.isSprinting()
                    && !q.one.isInsideVehicle() && !cooling("AirScooter"), "scooter launch flags");
        });
        q.until("forward thrust and sneak dismount", 3, () -> {
            q.active("AirScooter");
            if (q.one.getVelocity().getZ() < .5) return false;
            q.sneak(q.one, true);
            q.require(!q.live("AirScooter") && cooling("AirScooter"), "scooter ignored dismount");
            return true;
        });
        q.once("restore survival flight", () -> q.require(!q.one.getAllowFlight() && !q.one.isFlying()
                && !q.one.isInsideVehicle(), "scooter flight leaked"));
    }

    private void echo() {
        q.group("EchoCast");
        q.once("launch toward a fixed wall face", () -> {
            q.bind("EchoCast");
            q.put(q.b(7, 2, 10), Material.STONE);
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            origin = q.active("EchoCast").getLocation();
            q.require(origin.distanceSquared(q.one.getEyeLocation()) < .0001 && cooling("EchoCast"),
                    "echo did not start at the eye");
            spent(16);
            q.slot(q.one, 2);
        });
        q.until("advance to the near face in three ticks", 4, () -> {
            var cast = q.active("EchoCast");
            // progressAll increments the clock after applying movement, including age zero.
            long age = cast.getRunningTicks() - 1;
            Location point = cast.getLocation();
            double z = origin.getZ() + (9.96 - origin.getZ()) * Math.min(1, age / 3.0);
            q.require(Math.abs(point.getZ() - z) < .001 && Math.abs(point.getX() - origin.getX()) < .001
                    && Math.abs(point.getY() - origin.getY()) < .001, "echo age=" + age + " point=" + point);
            return age == 3;
        });
        q.until("hold through the five tick footstep interval", 5, () -> {
            if (q.elapsed < 4) {
                q.require(Math.abs(q.active("EchoCast").getLocation().getZ() - 9.96) < .001, "echo drifted");
                return false;
            }
            spent(16);
            q.require(!q.live("EchoCast") && q.two.getHealth() == 20, "echo failed to retire harmlessly");
            return true;
        });
        q.group("EchoCast broken mark");
        q.once("remove support during travel", () -> {
            q.bind("EchoCast");
            q.put(q.b(7, 2, 10), Material.STONE);
            q.punch(q.one);
            q.active("EchoCast");
            q.put(q.b(7, 2, 10), Material.AIR);
        });
        q.until("cancel without redirecting", 2, () -> !q.live("EchoCast") && cooling("EchoCast"));
    }

    private EntityDamageEvent fall(Player player, double amount) {
        var event = new EntityDamageEvent(player, EntityDamageEvent.DamageCause.FALL,
                DamageSource.builder(DamageType.FALL).build(), amount);
        Bukkit.getPluginManager().callEvent(event);
        return event;
    }

    private void landing() {
        q.group("LandingDraft");
        q.once("aim at clear floor and isolate recipient from fall passives", () -> {
            q.bind("LandingDraft");
            q.bp(q.two).getElements().removeIf(element -> element != Element.FIRE);
            q.face(q.two, q.at(7.5, 1, 5.5), null);
            // A vertical ray stays on the same top face as the player crouches.
            q.top(q.one, q.b(7, 0, 4));
            before = Stamina.remaining(q.one);
        });
        q.until("both supported", 12, () -> q.one.isOnGround() && q.two.isOnGround());
        q.once("punch alone does not prepare a cushion", () -> {
            q.punch(q.one);
            free("LandingDraft");
        });
        q.once("hold sneak and punch", () -> {
            q.sneak(q.one, true);
            q.punch(q.one);
            q.require(q.active(LandingDraft.class).holding(), "no preparation");
        });
        q.once("early release discards unpaid preparation", () -> {
            q.sneak(q.one, false);
            free("LandingDraft");
        });
        q.once("prepare again", () -> {
            q.sneak(q.one, true);
            q.punch(q.one);
            q.active("LandingDraft");
        });
        q.until("payment on completion only", 11, () -> {
            var draft = q.active(LandingDraft.class);
            if (draft.holding()) {
                spent(0);
                q.require(!cooling("LandingDraft"), "draft cooled while preparing");
                return false;
            }
            q.require(draft.getRunningTicks() - 1 == 8 && cooling("LandingDraft"), "wrong draft commit tick");
            spent(22);
            q.sneak(q.one, false);
            return true;
        });
        q.once("standing recipient leaves the cushion intact", () -> {
            var event = fall(q.two, 16);
            q.require(!event.isCancelled() && event.getDamage() == 16 && q.live("LandingDraft"),
                    "unrequested reduction " + event.getDamage());
        });
        q.once("crouching consumes one capped reduction", () -> {
            q.sneak(q.two, true);
            var first = fall(q.two, 16);
            var second = fall(q.two, 16);
            q.require(!first.isCancelled() && first.getDamage() == 10 && !q.live("LandingDraft")
                    && !second.isCancelled() && second.getDamage() == 16,
                    "landing damage " + first.getDamage() + " then " + second.getDamage());
            spent(22);
        });
    }

    private void step() {
        q.group("SlipstreamStep");
        q.until("grounded", 12, () -> q.one.isOnGround());
        q.once("wall blocks the first stride", () -> {
            q.bind("SlipstreamStep");
            before = Stamina.remaining(q.one);
            q.put(q.b(7, 1, 5), Material.STONE);
            q.punch(q.one);
            free("SlipstreamStep");
            q.put(q.b(7, 1, 5), Material.AIR);
        });
        q.once("vetoed motion is free", () -> {
            q.vetoVelocity(true);
            q.punch(q.one);
            q.vetoVelocity(false);
            free("SlipstreamStep");
            q.require(Math.abs(q.one.getVelocity().getZ()) < .001, "vetoed step moved");
        });
        q.once("standstill dash follows horizontal aim", () -> {
            double vertical = q.one.getVelocity().getY();
            q.punch(q.one);
            q.active("SlipstreamStep");
            spent(16);
            var motion = q.one.getVelocity();
            q.require(cooling("SlipstreamStep") && Math.abs(motion.getX()) < .001
                    && Math.abs(motion.getY() - vertical) < .001 && Math.abs(motion.getZ() - .625) < .001,
                    "opening step " + motion);
        });
        q.once("external lateral impulse ends the dash", () -> {
            q.active("SlipstreamStep");
            Bukkit.getPluginManager().callEvent(new PlayerVelocityEvent(q.one, new Vector(.75, 0, 0)));
            q.require(!q.live("SlipstreamStep"), "step still steering after impulse");
            spent(16);
        });
    }

    private float exhaustion() {
        var event = new EntityExhaustionEvent(q.one, EntityExhaustionEvent.ExhaustionReason.SPRINT, 2f);
        Bukkit.getPluginManager().callEvent(event);
        q.require(!event.isCancelled(), "exhaustion cancelled");
        return event.getExhaustion();
    }

    private void airOnly() {
        q.bp(q.one).getElements().removeIf(element -> element != Element.AIR);
        q.bp(q.one).getSubElements().clear();
    }

    private boolean muted(Block listener, GameEvent type) {
        var event = new BlockReceiveGameEvent(type, listener, q.one);
        Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled();
    }

    private void passives() {
        q.group("AirAgility");
        q.once("register only Air and sprint", () -> {
            airOnly();
            q.edit("Abilities.Air.Passive.AirAgility.JumpPower", 2);
            q.edit("Abilities.Air.Passive.AirAgility.SpeedPower", 3);
            PassiveManager.registerPassives(q.one);
            q.active("AirAgility");
            q.one.setSprinting(true);
        });
        q.until("sprint grants both configured levels", 4, () -> {
            var jump = q.one.getPotionEffect(PotionEffectType.JUMP_BOOST);
            var speed = q.one.getPotionEffect(PotionEffectType.SPEED);
            if (jump == null || speed == null) return false;
            q.require(jump.getAmplifier() == 1 && speed.getAmplifier() == 2, "wrong sprint powers");
            q.one.setSprinting(false);
            q.one.removePotionEffect(PotionEffectType.JUMP_BOOST);
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 80, 5));
            return true;
        });
        q.until("restore only the missing grant during coast", 3, () -> {
            var jump = q.one.getPotionEffect(PotionEffectType.JUMP_BOOST);
            var speed = q.one.getPotionEffect(PotionEffectType.SPEED);
            q.require(speed != null && speed.getAmplifier() == 5, "external speed replaced");
            return jump != null && jump.getAmplifier() == 1 && jump.getDuration() < 10;
        });
        q.waitTicks(10);
        q.once("coast expires without clearing external speed", () -> {
            var speed = q.one.getPotionEffect(PotionEffectType.SPEED);
            q.require(!q.one.hasPotionEffect(PotionEffectType.JUMP_BOOST)
                    && speed != null && speed.getAmplifier() == 5, "coast cleanup");
        });

        q.group("AirSaturation");
        q.once("scale exhaustion only while permitted", () -> {
            airOnly();
            q.edit("Abilities.Air.Passive.Factor", .25);
            q.require(exhaustion() == .5f, "owner exhaustion factor ignored");
            q.permission(q.one, "bending.ability.AirSaturation", false);
            q.require(exhaustion() == 2f, "denied saturation still active");
        });

        q.group("GracefulDescent");
        q.once("catch falls only while permitted", () -> {
            airOnly();
            q.require(fall(q.one, 6).isCancelled(), "unprotected air landing");
            q.permission(q.one, "bending.ability.GracefulDescent", false);
            var raw = fall(q.one, 6);
            q.require(!raw.isCancelled() && raw.getDamage() == 6, "denied fall protection still active");
        });

        q.group("QuietStep");
        q.once("mask movement at calibrated sensors and shriekers", () -> {
            airOnly();
            Block sensor = q.b(7, 1, 7), shrieker = q.b(8, 1, 7);
            q.put(sensor, Material.CALIBRATED_SCULK_SENSOR);
            q.put(shrieker, Material.SCULK_SHRIEKER);
            q.require(muted(sensor, GameEvent.STEP) && muted(shrieker, GameEvent.HIT_GROUND),
                    "movement reached an eligible listener");
            q.require(!muted(sensor, GameEvent.BLOCK_CHANGE), "unrelated vibration suppressed");
            q.protect(shrieker);
            q.require(!muted(shrieker, GameEvent.HIT_GROUND), "protected listener silenced");
            q.protect(null);
            q.require(muted(shrieker, GameEvent.HIT_GROUND), "listener stayed unmasked after protection ended");
            q.permission(q.one, "bending.ability.QuietStep", false);
            q.require(!muted(sensor, GameEvent.STEP) && !muted(shrieker, GameEvent.HIT_GROUND),
                    "denied QuietStep still muted movement");
        });
    }
}
