package checks;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.TetherAbility;
import com.projectsevenhavens.spirit.ability.spirit.Possess;
import com.projectsevenhavens.spirit.ability.spirit.Swap;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Cow;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Neutral Spirit gestures through the registered listeners in the disposable two-player arena. */
final class SpiritExtraChecks {
    private static final String CONFIG = "Spirits.Abilities.Spirits.Neutral.";
    private final WildsCheck q;
    private Cow first, second;
    private Location start, end;
    private double before, scale;
    private int food;
    private double health;

    private SpiritExtraChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var spirit = new SpiritExtraChecks(q);
        spirit.momentum(false);
        spirit.momentum(true);
        spirit.paint();
        spirit.possess();
        spirit.scale(false);
        spirit.scale(true);
        spirit.swap(false);
        spirit.swap(true);
        spirit.trueConnections();
        spirit.vanish();
        spirit.vortex();
    }

    private void bind(String name) {
        var bp = q.bp(q.one);
        bp.getElements().clear();
        bp.getElements().add(SpiritElement.NEUTRAL);
        q.permission(q.one, "bending.ability." + name, true);
        q.bind(name);
        q.require(bp.canBend(bp.getBoundAbility()), "cannot use " + name);
        before = Stamina.remaining(q.one);
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }
    private void charged(double amount) {
        double debit = before - Stamina.remaining(q.one);
        q.require(Math.abs(debit - amount) < .001, "stamina debit " + debit + " expected " + amount);
    }

    private Cow cow(double x, double y, double z) {
        Cow mob = q.spawn(q.at(x, y, z), Cow.class);
        mob.setAI(false);
        mob.setAdult();
        return mob;
    }

    private void aim(Cow mob) {
        q.aim(q.one, mob.getBoundingBox().getCenter().toLocation(q.world));
    }

    private void momentum(boolean veto) {
        String name = "MomentumExchange";
        q.group(veto ? name + " veto" : name);
        q.once("first punch reserves a visible opponent for free", () -> {
            bind(name);
            first = cow(5.5, 1.5, 9.5);
            second = cow(9.5, 1.5, 9.5);
            aim(first);
            q.punch(q.one);
            q.active(name);
            charged(0);
            q.require(!cooling(name), "selection started cooldown");
        });
        q.once("second punch exchanges bounded motion or leaves both untouched", () -> {
            aim(second);
            start = first.getLocation();
            end = second.getLocation();
            Vector across = new Vector(.35, 0, 0), up = new Vector(0, .8, 0);
            first.setVelocity(across);
            second.setVelocity(up);
            q.vetoVelocity(veto);
            q.punch(q.one);
            q.require(!q.live(name) && cooling(name) == !veto, "incorrect exchange completion");
            q.require(first.getLocation().distanceSquared(start) < .000001
                    && second.getLocation().distanceSquared(end) < .000001, "exchange moved a position");
            q.require(first.getVelocity().distanceSquared(veto ? across : new Vector(0, .5, 0)) < .000001
                    && second.getVelocity().distanceSquared(veto ? up : across) < .000001,
                    "exchange velocities " + first.getVelocity() + " / " + second.getVelocity());
            charged(veto ? 0 : 80);
        });
    }

    private void paint() {
        q.group("Paint");
        q.once("sample a block only on a matching ray", () -> {
            bind("Paint");
            q.edit(CONFIG + "Paint.Duration", 300L);
            var swatch = q.b(7, 2, 7);
            var offAxis = q.b(8, 2, 7);
            q.put(swatch, Material.RED_WOOL);
            q.put(offAxis, Material.BLUE_WOOL);
            q.aim(q.one, q.mid(swatch));
            var key = new NamespacedKey(SpiritModule.plugin, "paint_color");
            var data = q.one.getPersistentDataContainer();
            var type = PersistentDataType.INTEGER;
            Integer saved = data.get(key, type);
            try {
                data.remove(key);
                q.use(q.one, offAxis);
                q.require(!data.has(key, type), "sampled a block outside the ray");
                q.use(q.one, swatch);
                int rgb = swatch.getBlockData().getMapColor().asRGB();
                q.require(data.getOrDefault(key, type, -1) == rgb, "wrong swatch colour");
                // A block use reserves its accompanying air swing until the next scheduler tick.
                q.punch(q.one);
                q.require(!q.live("Paint") && !cooling("Paint"), "sampling also drew a mark");
                charged(0);
            } finally {
                if (saved == null) data.remove(key);
                else data.set(key, type, saved);
            }
        });
        q.waitTicks(1);
        q.once("a separate punch draws a manual mark", () -> {
            q.punch(q.one);
            q.active("Paint");
            charged(0);
        });
        q.waitTicks(2);
        q.once("a manual mark survives release without changing the block", () -> {
            q.active("Paint");
            q.require(q.b(7, 2, 7).getType() == Material.RED_WOOL, "paint edited the world");
        });
        q.until("mark and cast expire on their own", 6, () -> !q.live("Paint"));
    }

    private void possess() {
        q.group("Possess");
        q.once("charge toward a survival player", () -> {
            bind("Possess");
            q.edit(CONFIG + "Possess.ChargeTime", 200L);
            q.edit(CONFIG + "Possess.Duration", 2000L);
            q.face(q.two, q.at(7.5, 1, 10.5), null);
            q.sneak(q.one, true);
            q.require(!q.active(Possess.class).isCollidable(), "projection before release");
        });
        q.once("release too early costs nothing", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("Possess") && !cooling("Possess"), "early release committed");
            charged(0);
        });
        q.once("charge again", () -> q.sneak(q.one, true));
        q.until("hold through the charge", 7, () -> q.active(Possess.class).getRunningTicks() >= 4);
        q.once("release launches a paid projection", () -> {
            charged(0);
            q.sneak(q.one, false);
            q.require(q.active(Possess.class).isCollidable() && Possess.getPossessed(q.two) == null,
                    "missing flight or immediate possession");
            charged(32);
        });
        q.until("contact tethers and slows the victim", 12, () -> {
            var cast = q.active(Possess.class);
            return Possess.getPossessed(q.two) == cast && !cast.isCollidable()
                    && q.two.hasPotionEffect(PotionEffectType.SLOWNESS)
                    && q.two.hasPotionEffect(PotionEffectType.DARKNESS);
        });
        q.once("second press resolves one blow and frees the target", () -> {
            q.sneak(q.one, true);
            q.require(!q.live("Possess") && Possess.getPossessed(q.two) == null && cooling("Possess"),
                    "possession survived finisher");
            q.require(q.hits("Possess", q.two) == 1 && q.two.getHealth() < 20
                    && q.two.hasPotionEffect(PotionEffectType.WITHER)
                    && q.one.hasPotionEffect(PotionEffectType.REGENERATION)
                    && q.one.getGameMode() == GameMode.SURVIVAL, "missing finisher effect or wrong game mode");
        });
    }

    private double size() { return first.getAttribute(Attribute.SCALE).getValue(); }

    private void scale(boolean shrink) {
        q.group(shrink ? "Scale shrink" : "Scale growth");
        q.once("aim a real arm swing at an adult mob", () -> {
            bind("Scale");
            first = cow(7.5, 1, 9.5);
            health = q.one.getHealth();
            food = q.one.getFoodLevel();
            scale = size();
            if (shrink) q.sneak(q.one, true);
            aim(first);
            Bukkit.getPluginManager().callEvent(new PlayerAnimationEvent(q.one, PlayerAnimationType.ARM_SWING));
            q.require(size() == scale && !cooling("Scale"), "changed size on the swing");
            charged(0);
        });
        q.until("signal travels before payment", 4, () -> {
            if (!q.live("Scale")) return false;
            q.require(size() == scale && q.one.getHealth() == health && q.one.getFoodLevel() == food,
                    "paid before arrival");
            charged(0);
            return true;
        });
        q.until("one persistent scale step at contact", 10, () -> {
            q.active("Scale");
            if (size() == scale) return false;
            q.require(Math.abs(size() - scale * (shrink ? .9 : 1.1)) < .00001, "unexpected size " + size());
            q.require(q.one.getHealth() == health - 1 && q.one.getFoodLevel() == food - 1 && cooling("Scale"),
                    "missing resize cost or cooldown");
            charged(80);
            return true;
        });
        q.until("animation expires without undoing mob size", 20, () -> {
            q.require(Math.abs(size() - scale * (shrink ? .9 : 1.1)) < .00001, "lost size after contact");
            return !q.live("Scale");
        });
    }

    private void swap(boolean wall) {
        q.group(wall ? "Swap wall" : "Swap");
        q.once("single shot enters flight before either endpoint moves", () -> {
            bind("Swap");
            q.face(q.two, q.at(7.5, 1, 11.5), null);
            if (wall) for (int y = 1; y <= 4; y++) q.put(q.b(7, y, 7), Material.STONE);
            start = q.one.getLocation();
            end = q.two.getLocation();
            q.punch(q.one);
            var shot = q.active(Swap.class);
            q.require(shot.getLocations().size() == 1 && cooling("Swap"), "incorrect single portal launch");
            q.require(q.one.getLocation().distanceSquared(start) < .001 && q.two.getLocation().distanceSquared(end) < .001,
                    "teleported before contact");
            charged(25);
        });
        q.until("portal reaches contact and closes", 12, () -> !q.live("Swap"));
        q.once("swap both endpoints only on an unobstructed route", () -> {
            q.require(q.one.getLocation().distanceSquared(wall ? start : end) < .0025
                    && q.two.getLocation().distanceSquared(wall ? end : start) < .0025,
                    "wrong endpoints " + q.one.getLocation() + " / " + q.two.getLocation());
            q.require(q.one.getHealth() == 20 && q.two.getHealth() == 20, "portal caused injury");
        });
    }

    private void tether(String family, String name, int slot) {
        q.once("charge " + name + " toward the companion", () -> {
            q.edit("Spirits.Abilities.Spirits." + family + "." + name + ".ChargeTime", 100L);
            q.permission(q.one, "bending.ability." + name, true);
            q.bind(q.one, name, slot);
            q.sneak(q.one, true);
            q.active(name);
            q.require(TetherAbility.sourceOf(name, q.two) == null, "instant connection on " + name);
        });
        q.until(name + " reaches the companion and survives release", 15, () -> {
            var cast = q.active(name);
            if (TetherAbility.sourceOf(name, q.two) != cast) return false;
            q.sneak(q.one, false);
            q.require(TetherAbility.sourceOf(name, q.two) == cast, "release cut " + name);
            return true;
        });
    }

    private void trueConnections() {
        q.group("TrueConnections");
        q.once("water-only companion cannot use AirBlast", () -> {
            q.face(q.two, q.at(7.5, 1, 8.5), null);
            q.aim(q.one, q.two.getLocation().add(0, 1, 0));
            q.bp(q.one).addElement(SpiritElement.LIGHT);
            q.bp(q.one).addElement(SpiritElement.DARK);
            var borrower = q.bp(q.two);
            borrower.getElements().clear();
            borrower.getSubElements().clear();
            borrower.getElements().add(Element.WATER);
            q.permission(q.two, "bending.ability.AirBlast", true);
            q.edit(CONFIG + "Combo.TrueConnections.Lend.Fire", false);
            q.require(!borrower.canBind(CoreAbility.getAbility("AirBlast")) && !TrueConnections.awakened(q.two),
                    "unlinked companion already has air access");
        });
        tether("LightSpirit", "LightTether", 1);
        q.once("one tether grants no loan", () -> {
            q.require(!TrueConnections.awakened(q.two) && !q.bp(q.two).canBind(CoreAbility.getAbility("AirBlast")),
                    "LightTether alone granted air");
        });
        tether("DarkSpirit", "DarkTether", 2);
        // The scheduled pulse opens a loan and owns the glow. There is no manual combo instance.
        q.until("the pair automatically awakens the companion", 6,
                () -> TrueConnections.awakened(q.two) && q.two.hasPotionEffect(PotionEffectType.GLOWING));
        q.once("only enabled elements are offered and ability permissions still apply", () -> {
            var offered = TrueConnections.displayedElements(q.two);
            var air = CoreAbility.getAbility("AirBlast");
            q.require(offered.contains(Element.AIR) && !offered.contains(Element.FIRE)
                    && !TrueConnections.lendsElement(q.two, CoreAbility.getAbility("FireBlast"), false)
                    && q.bp(q.two).canBindPreview(air) && !q.bp(q.two).hasElement(Element.AIR),
                    "incorrect element loan " + offered);
            q.permission(q.two, "bending.ability.AirBlast", false);
            q.require(!q.bp(q.two).canBind(air), "loan bypassed AirBlast permission");
            q.permission(q.two, "bending.ability.AirBlast", true);
        });
        q.once("borrowed AirBlast launches and pays its normal costs", () -> {
            var borrower = q.bp(q.two);
            q.require(borrower.canBind(CoreAbility.getAbility("AirBlast")), "loan cannot bind");
            q.bind(q.two, "AirBlast", 1);
            q.put(q.b(7, 2, 14), Material.STONE);
            double stamina = Stamina.remaining(q.two);
            q.punch(q.two);
            start = q.active(q.two, "AirBlast").getLocation().clone();
            q.require(borrower.isOnCooldown("AirBlast") && Stamina.remaining(q.two) < stamina
                    && !borrower.hasElement(Element.AIR), "borrowed shot bypassed payment or granted permanent air");
        });
        q.until("borrowed shot travels forward", 3,
                () -> q.active(q.two, "AirBlast").getLocation().getZ() > start.getZ());
        q.until("borrowed shot ends at cover", 10, () -> !q.live(q.two, "AirBlast"));
        q.once("unbind DarkTether only", () -> {
            q.require(TrueConnections.awakened(q.two), "loan dropped during the cast");
            q.bp(q.one).getAbilities().remove(2);
        });
        q.until("losing one tether revokes the loan and glow", 8, () -> {
            if (q.live("DarkTether") || TrueConnections.awakened(q.two)
                    || q.two.hasPotionEffect(PotionEffectType.GLOWING)) return false;
            var borrower = q.bp(q.two);
            var air = CoreAbility.getAbility("AirBlast");
            q.require(TetherAbility.sourceOf("LightTether", q.two) == q.active("LightTether")
                    && TrueConnections.displayedElements(q.two).isEmpty()
                    && !borrower.canBind(air) && !borrower.canBindPreview(air)
                    && !borrower.hasElement(Element.AIR) && borrower.hasElement(Element.WATER),
                    "remaining tether kept the loan or changed the companion's elements");
            q.bp(q.one).getAbilities().remove(1);
            return true;
        });
        q.until("last cord and its displays disappear", 6,
                () -> !q.live("LightTether") && !TetherAbility.hasIncoming(q.two) && q.displays() == 0);
    }

    private void vanish() {
        q.group("Vanish");
        q.once("start a short channel with a nearby observer", () -> {
            bind("Vanish");
            q.edit(CONFIG + "Vanish.ChargeTime", 150L);
            q.edit(CONFIG + "Vanish.Range", 5.0);
            q.require(q.two.canSee(q.one), "caster initially hidden");
            q.sneak(q.one, true);
            q.active("Vanish");
            charged(0);
        });
        q.until("charge hides the caster and grants both effects", 7, () -> {
            q.active("Vanish");
            return !q.two.canSee(q.one) && q.one.hasPotionEffect(PotionEffectType.INVISIBILITY)
                    && q.one.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE);
        });
        q.once("release blinks forward and restores visibility", () -> {
            q.require(before - Stamina.remaining(q.one) >= 30 && !cooling("Vanish"), "wrong charge timing");
            start = q.one.getLocation();
            q.sneak(q.one, false);
            var travel = q.one.getLocation().subtract(start);
            q.require(travel.getZ() > 4.9 && travel.getZ() < 5.1 && Math.abs(travel.getX()) < .01,
                    "wrong blink displacement " + travel);
            q.require(!q.live("Vanish") && cooling("Vanish") && q.two.canSee(q.one)
                    && !q.one.hasPotionEffect(PotionEffectType.INVISIBILITY)
                    && !q.one.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE), "concealment leaked after blink");
        });
    }

    private void vortex() {
        q.group("Vortex");
        q.once("standing punch cannot open a vortex", () -> {
            bind("Vortex");
            q.edit(CONFIG + "Vortex.Duration", 600L);
            q.edit(CONFIG + "Vortex.Radius", 5.0);
            q.edit(CONFIG + "Vortex.PulseSlowTicks", 3);
            first = cow(7.5, 2, 7.5);
            second = cow(7.5, 2, 11.5);
            q.punch(q.one);
            q.require(!q.live("Vortex") && !cooling("Vortex"), "standing vortex opened");
            charged(0);
        });
        q.once("sneak and punch creates an expanding field", () -> {
            q.sneak(q.one, true);
            q.vetoVelocity(true);
            q.punch(q.one);
            q.active("Vortex");
            charged(32);
        });
        q.until("velocity veto also withholds the slow", 8, () -> {
            long age = q.active("Vortex").getRunningTicks();
            q.require(!first.hasPotionEffect(PotionEffectType.SLOWNESS) && !cooling("Vortex"),
                    "vetoed pulse slowed its target or committed cooldown");
            if (age < 5) return false;
            q.vetoVelocity(false);
            return true;
        });
        q.until("only nearby opponents are pulled downward and slowed", 4, () -> {
            q.active("Vortex");
            var slow = first.getPotionEffect(PotionEffectType.SLOWNESS);
            if (slow == null) return false;
            q.require(slow.getAmplifier() == 1 && first.getVelocity().getY() < -.1,
                    "incorrect pull " + first.getVelocity() + " / " + slow);
            q.require(!second.hasPotionEffect(PotionEffectType.SLOWNESS)
                    && !q.one.hasPotionEffect(PotionEffectType.SLOWNESS), "pulse hit caster or distant mob");
            return true;
        });
        q.until("field ends and starts cooldown", 10, () -> !q.live("Vortex") && cooling("Vortex"));
        q.until("last slow wears off", 5, () -> !first.hasPotionEffect(PotionEffectType.SLOWNESS));
    }
}
