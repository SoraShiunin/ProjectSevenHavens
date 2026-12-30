package checks;

import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Orientable;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.chiblocking.ChiContact;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.TempBlock;

/** Drive the normal melee, interact and sneak listeners on the two disposable players. */
final class ChiChecks {
    private final WildsCheck q;
    private double stamina;
    private Cow target;
    private double targetHealth;

    private ChiChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var chi = new ChiChecks(q);
        chi.backstab();
        chi.jab();
        chi.weakeningJab();
        chi.flyingKick();
        chi.ninja();
        chi.quickHands();
        chi.daggers();
        chi.bola();
        chi.camouflage();
        chi.dodging();
        chi.training();
    }

    private void ready(String name, double range) {
        q.bind(name);
        // Check the raw attack. KyoshiArts mitigation has separate coverage.
        q.permission(q.two, "bending.ability.KyoshiArts", false);
        q.face(q.two, q.at(7.5, 1, 4.5 + range), null);
        stamina = Stamina.remaining(q.one);
    }

    private void spent(double cost) {
        double actual = stamina - Stamina.remaining(q.one);
        q.require(Math.abs(actual - cost) < 1e-6, "stamina debit " + actual + ", expected " + cost);
    }

    private static int level(Player player, PotionEffectType effect) {
        var active = player.getPotionEffect(effect);
        return active == null ? -1 : active.getAmplifier();
    }

    private void melee(double base, double expected) {
        // Each probe uses a fresh hurt window. Native damage delivers the real entity contact.
        q.two.setNoDamageTicks(0);
        q.two.setLastDamage(0);
        double before = q.two.getHealth();
        q.two.damage(base, q.one);
        double lost = before - q.two.getHealth();
        q.require(Math.abs(lost - expected) < .001, "melee lost " + lost + " expected " + expected);
    }

    private void backstab() {
        q.group("Backstab");
        q.once("front contact stays ordinary", () -> {
            ready("Backstab", 2);
            q.aim(q.two, q.one.getEyeLocation());
            melee(2, 2);
            spent(0);
            q.require(!q.bp(q.two).isChiBlocked() && !q.bp(q.one).isOnCooldown("Backstab"), "front proc");
        });
        q.once("rear contact denied by permission", () -> {
            q.face(q.two, q.at(7.5, 1, 6.5), q.at(7.5, 2, 10));
            q.permission(q.one, "bending.ability.Backstab", false);
            melee(2, 2);
            spent(0);
            q.require(!q.bp(q.two).isChiBlocked(), "denied rear strike");
        });
        q.once("rear strike replaces melee once", () -> {
            q.permission(q.one, "bending.ability.Backstab", true);
            melee(2, 5);
            spent(80);
            q.require(!q.live("Backstab") && q.bp(q.one).isOnCooldown("Backstab")
                    && q.bp(q.two).isChiBlocked(), "missing rear block or recovery");
        });
        q.until("temporary block expires", 22, () -> !q.bp(q.two).isChiBlocked());
    }

    private void jab() {
        q.group("Jab");
        q.once("native contact starts chain and preserves melee", () -> {
            ready("Jab", 2);
            melee(2, 2);
            q.active("Jab");
            double health = q.two.getHealth();
            q.use(q.one, q.two);
            q.require(q.two.getHealth() == health && !q.bp(q.one).isOnCooldown("Jab"), "same-tick extra jab");
            spent(8);
        });
        for (int i = 2; i <= 4; i++) {
            final int contact = i;
            q.waitTicks(2);
            q.once("use contact " + contact, () -> {
                double health = q.two.getHealth();
                q.use(q.one, q.two);
                q.require(Math.abs(health - q.two.getHealth() - 1) < .001, "jab " + health + " -> " + q.two.getHealth());
                q.require(q.live("Jab") == (contact < 4) && q.bp(q.one).isOnCooldown("Jab") == (contact == 4),
                        "chain or recovery after " + contact);
                spent(8);
            });
        }
    }

    private void weakeningJab() {
        q.group("WeakeningJab air refusal");
        q.once("first Jab contact", () -> {
            ready("Jab", 2);
            melee(1, 1);
        });
        q.waitTicks(2);
        q.once("second Jab contact then step out of ordinary reach", () -> {
            melee(1, 1);
            spent(8);
            // Still in WeakeningJab's four-block aim cone, beyond the ordinary three-block Jab.
            q.face(q.two, q.at(7.5, 1, 8.1), null);
        });
        q.waitTicks(2);
        q.once("right-click air cannot mark the aimed opponent", () -> {
            q.require(ChiContact.aimed(q.one, 4, target -> target == q.two) == q.two, "target outside mark range");
            double health = q.two.getHealth();
            q.use(q.one);
            var inputs = ComboManager.getRecentlyUsedAbilities(q.one, 3);
            q.require(inputs.size() == 3 && inputs.get(0).getClickType() == ClickType.LEFT_CLICK_ENTITY
                    && inputs.get(1).getClickType() == ClickType.LEFT_CLICK_ENTITY
                    && inputs.get(2).getClickType() == ClickType.RIGHT_CLICK, "missing two punches and air use");
            q.require(q.live("Jab") && !q.live("WeakeningJab") && q.two.getHealth() == health
                    && !q.bp(q.one).isOnCooldown("WeakeningJab") && !q.bp(q.one).isOnCooldown("Jab"),
                    "air use marked, hit or started recovery");
            spent(8);
        });

        q.group("WeakeningJab");
        q.once("Jab first punch", () -> {
            ready("Jab", 2);
            q.edit("Abilities.Chi.WeakeningJab.Duration", 7);
            melee(1, 1);
        });
        q.waitTicks(2);
        q.once("Jab second punch", () -> {
            melee(1, 1);
            spent(8);
            q.require(!q.live("WeakeningJab"), "premature mark");
        });
        q.waitTicks(2);
        q.once("use marks without a third hit", () -> {
            double health = q.two.getHealth();
            q.use(q.one, q.two);
            q.active("WeakeningJab");
            q.require(q.two.getHealth() == health && !q.bp(q.one).isOnCooldown("WeakeningJab"), "extra hit or early recovery");
            spent(8 + 18);
        });
        q.once("marked victim takes 1.5 times damage", () -> {
            // An empty-handed QuickHands punch has no projectile to catch or other attack to add.
            q.bp(q.one).getAbilities().put(2, "QuickHands");
            q.slot(q.one, 2);
            melee(2, 3);
        });
        q.until("mark expires", 12, () -> !q.live("WeakeningJab"));
        q.once("expiry restores normal hits and starts recovery", () -> {
            q.require(q.bp(q.one).isOnCooldown("WeakeningJab"), "mark recovery missing");
            melee(2, 2);
            spent(26);
        });
    }

    private void flyingKick() {
        q.group("FlyingKick");
        q.once("line up kick", () -> ready("SwiftKick", 1.6));
        q.until("grounded", 10, () -> q.one.isOnGround());
        q.once("SwiftKick hold", () -> q.sneak(q.one, true));
        q.once("SwiftKick punch launches forward", () -> {
            q.punch(q.one);
            q.active("FlyingKick");
            var velocity = q.one.getVelocity();
            q.require(velocity.getY() > .1 && velocity.getZ() > 1 && !q.live("SwiftKick"), "launch " + velocity);
            spent(18);
            q.sneak(q.one, false);
            // The loopback client acknowledges positions but does not integrate velocity.
            // Supply the first position from the actual impulse so the foot sweeps the target.
            q.require(q.two.getHealth() == 20 && q.hits("FlyingKick", q.two) == 0, "hit before motion");
            q.face(q.one, q.one.getLocation().add(velocity), null);
        });
        q.until("flight contact", 5, () -> q.two.getHealth() < 20);
        q.once("same opponent remains in reach", () -> {
            q.active("FlyingKick");
            q.require(q.two.getHealth() == 18 && q.one.getLocation().distance(q.two.getLocation()) < 2,
                    "first kick health " + q.two.getHealth());
            q.two.setNoDamageTicks(0);
            q.two.setLastDamage(0);
            // Sweep a second segment through that opponent on the way back to solid ground.
            var landing = q.one.getLocation().add(0, 0, .6);
            landing.setY(q.at(7.5, 1, 4.5).getY());
            q.face(q.one, landing, null);
        });
        q.until("ground contact ends flight", 14, () -> !q.live("FlyingKick"));
        q.once("one kick per enemy", () -> {
            q.require(q.two.getHealth() == 18 && q.hits("FlyingKick", q.two) == 1
                    && q.bp(q.one).isOnCooldown("FlyingKick"), "landing health " + q.two.getHealth());
            spent(18);
        });
    }

    private void ninja() {
        q.group("NinjaStance");
        q.once("veto leaves no stance", () -> {
            ready("NinjaStance", 2);
            q.edit("Abilities.Chi.NinjaStance.Charge", 3);
            q.edit("Abilities.Chi.NinjaStance.Stealth", 7);
            q.veto("NinjaStance");
            q.punch(q.one);
            q.veto(null);
            q.require(q.bp(q.one).getStance() == null && !q.live("NinjaStance"), "vetoed stance survived");
            spent(0);
        });
        q.once("punch toggles on", () -> {
            q.punch(q.one);
            q.require(q.bp(q.one).getStance() == q.active("NinjaStance"), "wrong stance owner");
            spent(100);
        });
        q.until("movement boosts", 4, () -> level(q.one, PotionEffectType.SPEED) == 5
                && level(q.one, PotionEffectType.JUMP_BOOST) == 2);
        q.once("short charge", () -> q.sneak(q.one, true));
        q.once("early release", () -> {
            q.sneak(q.one, false);
            q.require(!q.one.hasPotionEffect(PotionEffectType.INVISIBILITY), "early stealth");
        });
        chargeCloak();
        q.once("incoming hit breaks cloak", () -> {
            q.one.damage(1);
            q.require(!q.one.hasPotionEffect(PotionEffectType.INVISIBILITY)
                    && !q.bp(q.one).isOnCooldown("NinjaStance.Stealth"), "interrupted cloak retained or cooling");
        });
        chargeCloak();
        q.until("natural expiry starts stealth recovery", 11, () ->
                !q.one.hasPotionEffect(PotionEffectType.INVISIBILITY) && q.bp(q.one).isOnCooldown("NinjaStance.Stealth"));
        q.once("bare hand penalty", () -> {
            q.bp(q.one).getAbilities().put(2, "QuickHands");
            q.slot(q.one, 2);
            melee(2, 1);
        });
        q.once("toggle off releases owned effects", () -> {
            q.slot(q.one, 1);
            q.punch(q.one);
            q.require(!q.live("NinjaStance") && q.bp(q.one).getStance() == null
                    && level(q.one, PotionEffectType.SPEED) < 5 && level(q.one, PotionEffectType.JUMP_BOOST) < 2,
                    "stance survived toggle");
            spent(100);
        });
    }

    private void chargeCloak() {
        q.once("hold sneak to charge", () -> q.sneak(q.one, true));
        q.waitTicks(3);
        q.once("release charged cloak", () -> {
            q.sneak(q.one, false);
            q.require(level(q.one, PotionEffectType.INVISIBILITY) == 2, "missing stealth");
        });
    }

    private int count(Material material) {
        int total = 0;
        for (var item : q.one.getInventory().getContents()) {
            if (item != null && item.getType() == material) total += item.getAmount();
        }
        return total;
    }

    private void quickHands() {
        q.group("QuickHands");
        q.once("begin held recipe", () -> {
            ready("QuickHands", 5);
            q.one.getInventory().setItemInMainHand(new ItemStack(Material.STICK, 2));
            q.one.getInventory().setItemInOffHand(new ItemStack(Material.FLINT, 2));
            q.sneak(q.one, true);
            q.active("QuickHands");
        });
        q.once("early release preserves both ingredients", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("QuickHands") && !q.bp(q.one).isOnCooldown("QuickHands")
                    && count(Material.STICK) == 2 && count(Material.FLINT) == 2 && count(Material.ARROW) == 0,
                    "interrupted recipe changed inventory or recovery");
            spent(0);
        });
        q.once("craft again", () -> q.sneak(q.one, true));
        q.until("single paid batch", 15, () -> {
            if (q.live("QuickHands")) return false;
            q.require(count(Material.STICK) == 1 && count(Material.FLINT) == 1 && count(Material.ARROW) == 4
                    && q.bp(q.one).isOnCooldown("QuickHands"), "recipe did not exchange 1 stick + 1 flint for 4 arrows");
            spent(80);
            q.sneak(q.one, false);
            return true;
        });

        q.group("QuickHands catch");
        q.once("skip forbidden arrow and catch exactly one free snowball", () -> {
            ready("QuickHands", 5);
            var arrow = q.spawn(q.one.getEyeLocation().add(0, 0, 1), Arrow.class);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            arrow.setVelocity(new Vector(0, 0, -.2));
            var snow = q.spawn(q.one.getEyeLocation().add(0, 0, 2), Snowball.class);
            snow.setItem(new ItemStack(Material.SNOWBALL));
            snow.setVelocity(new Vector(0, 0, -.4));
            q.punch(q.one);
            q.require(arrow.isValid() && !snow.isValid() && count(Material.ARROW) == 0 && count(Material.SNOWBALL) == 1
                    && !q.live("QuickHands") && q.bp(q.one).isOnCooldown("QuickHands"), "wrong catch or cleanup");
            spent(80);
            arrow.remove();
        });
    }

    private java.util.List<AbstractArrow> arrows() {
        return q.world.getNearbyEntities(q.at(7, 3, 11), 9, 8, 14).stream()
                .filter(e -> e instanceof AbstractArrow && e.isValid()).map(AbstractArrow.class::cast).toList();
    }

    private void daggers() {
        q.group("DaggerThrow");
        q.once("no ammunition", () -> {
            ready("DaggerThrow", 4);
            q.aim(q.one, q.two.getLocation().add(0, 1, 0));
            q.punch(q.one);
            q.require(!q.live("DaggerThrow") && arrows().isEmpty() && !q.bp(q.one).isOnCooldown("DaggerThrow"),
                    "empty volley started");
            spent(0);
        });
        q.once("cancelled throw keeps arrows", () -> {
            q.one.getInventory().setItemInOffHand(new ItemStack(Material.SPECTRAL_ARROW));
            q.one.getInventory().setItem(7, new ItemStack(Material.ARROW, 2));
            q.veto("DaggerThrow");
            q.punch(q.one);
            q.veto(null);
            q.require(!q.live("DaggerThrow") && arrows().isEmpty() && count(Material.SPECTRAL_ARROW) == 1
                    && count(Material.ARROW) == 2, "cancelled dagger consumed ammunition");
            spent(0);
        });
        q.once("one managed projectile per accepted punch", () -> {
            q.punch(q.one);
            q.active("DaggerThrow");
            q.punch(q.one);
            var heads = arrows();
            q.require(heads.size() == 1 && count(Material.SPECTRAL_ARROW) == 0 && count(Material.ARROW) == 2,
                    "wrong arrow priority or duplicate shot, heads=" + heads.size());
            var head = heads.getFirst();
            q.require(!PhysicalObjects.missile(head) && !head.isPersistent()
                    && head.getPickupStatus() == AbstractArrow.PickupStatus.DISALLOWED, "recoverable live dagger");
            spent(16);
        });
        q.until("spectral impact", 8, () -> q.two.hasPotionEffect(PotionEffectType.GLOWING));
        q.once("normal contact applies ammunition effect only", () -> {
            q.require(q.two.getHealth() == 18 && !q.two.hasPotionEffect(PotionEffectType.POISON) && arrows().isEmpty(),
                    "normal hit " + q.two.getHealth());
            q.sneak(q.one, true);
        });
        q.once("release then punch for poisonous throw", () -> {
            q.sneak(q.one, false);
            q.punch(q.one);
            q.require(count(Material.ARROW) == 1 && arrows().size() == 1, "second shot inventory");
            spent(16);
        });
        q.until("poisonous contact", 8, () -> q.two.hasPotionEffect(PotionEffectType.POISON));
        q.once("poison and rapid contact", () -> {
            q.require(q.two.getHealth() == 16 && arrows().isEmpty(), "poisonous hit " + q.two.getHealth());
            spent(16);
        });
        q.until("volley recovers without stray arrows", 14, () -> !q.live("DaggerThrow"));
        q.once("no free pickup", () -> q.require(q.bp(q.one).isOnCooldown("DaggerThrow")
                && arrows().isEmpty() && count(Material.ARROW) == 1, "missing dagger recovery or ammunition leak"));

        daggerMode("Explosive");
        q.once("throw at a grounded opponent beside a second target", () -> {
            q.edit("Abilities.Chi.DaggerThrow.BlastRadius", 6);
            q.edit("Abilities.Chi.DaggerThrow.BreakBlocks", 0);
            q.aim(q.one, q.two.getLocation().add(0, 1, 0));
            target = q.spawn(q.at(8.8, 1, 8.5), Cow.class);
            target.setAware(false);
            targetHealth = target.getHealth();
            throwDagger();
        });
        q.until("splash reaches the adjacent body", 8, () -> {
            if (q.hits("DaggerThrow", target) == 0) return false;
            q.require(targetHealth - target.getHealth() == 5 && q.two.getHealth() < 18
                    && q.hits("DaggerThrow", q.two) == 2, "blast health " + target.getHealth() + "/" + q.two.getHealth());
            var chips = FireChecks.debris(q);
            q.require(chips.stream().allMatch(FireChecks::tiny)
                    && chips.stream().anyMatch(p -> p.getBlock().getMaterial() == Material.IRON_BLOCK)
                    && q.b(7, 0, 8).getType() == Material.STONE, "disabled break produced a crater or wrong dagger chips");
            return true;
        });
        q.until("small dagger fragments expire", 14, () -> q.displays() == 0);

        explosiveWall(true);
        explosiveWall(false);

        daggerMode("ForceField");
        q.once("launch beside a grounded opponent", () -> {
            q.face(q.two, q.at(9, 1, 7.5), null);
            throwDagger();
            q.require(!arrows().getFirst().hasGravity(), "field body has gravity");
        });
        q.until("field pushes sideways without a hit", 7, () -> q.two.getVelocity().getX() > .2);
        q.once("cancel field flight", () -> {
            q.active("DaggerThrow").remove();
            q.require(q.two.getHealth() == 20 && arrows().isEmpty() && q.bp(q.one).isOnCooldown("DaggerThrow"),
                    "field hit or orphan projectile");
        });

        daggerMode("Electro");
        q.once("aim at the first body with a player off axis", () -> {
            q.edit("Abilities.Chi.DaggerThrow.Stun", 10);
            q.face(q.two, q.at(10.5, 1, 8.5), null);
            target = q.spawn(q.at(7.5, 1, 8.5), Cow.class);
            target.setAI(false);
            q.aim(q.one, target.getLocation().add(0, .7, 0));
            throwDagger();
        });
        q.until("chain restrains secondary player without direct damage", 8, () -> {
            if (!restrained()) return false;
            q.require(q.hits("DaggerThrow", target) == 1 && q.two.getHealth() == 20, "wrong electric contact");
            return true;
        });
        q.until("secondary restraint expires", 8, () -> !restrained());
        q.once("restore normal mode", () -> {
            q.active("DaggerThrow").remove();
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            q.require(selected("Normal") && arrows().isEmpty(), "mode did not cycle during recovery");
            spent(16);
        });
    }

    private void explosiveWall(boolean protectedWall) {
        q.group(protectedWall ? "DaggerThrow protected wall" : "DaggerThrow terrain");
        equipDagger("Explosive");
        var basalt = (Orientable) Material.POLISHED_BASALT.createBlockData();
        basalt.setAxis(Axis.X);
        q.once("aim at horizontal polished basalt", () -> {
            q.face(q.two, q.at(12.5, 1, 13.5), null);
            var wall = q.b(7, 2, 8);
            q.put(wall, basalt.getMaterial());
            wall.setBlockData(basalt, false);
            if (protectedWall) q.protect(wall);
            q.edit("Abilities.Chi.DaggerThrow.BlastRadius", 2);
            q.edit("Abilities.Chi.DaggerThrow.BreakBlocks", 1);
            q.edit("Abilities.Chi.DaggerThrow.PlaceFire", 0);
            q.aim(q.one, q.mid(wall));
            throwDagger();
        });
        q.until("only a real break throws the original block", 8, () -> {
            if (!arrows().isEmpty()) return false;
            var wall = q.b(7, 2, 8);
            if (protectedWall) {
                q.require(wall.getBlockData().equals(basalt) && !TempBlock.isTempBlock(wall) && q.displays() == 0,
                        "protected dagger impact broke terrain or emitted debris");
            } else {
                q.require(wall.getType().isAir() && TempBlock.isTempBlock(wall), "dagger left wall intact, actual="
                        + wall.getBlockData().getAsString() + " temporary=" + TempBlock.isTempBlock(wall)
                        + " displays=" + q.displays());
                var chunks = FireChecks.debris(q);
                q.require(chunks.size() == 1 && FireChecks.fullPiece(chunks.getFirst()) && chunks.getFirst().getBlock().equals(basalt),
                        "expected one full-size horizontal basalt fragment, found " + chunks.size());
            }
            return true;
        });
        if (!protectedWall) q.until("terrain fragments expire", 14, () -> q.displays() == 0);
    }

    private boolean restrained() {
        var from = q.two.getLocation();
        return FootRestraint.constrain(q.two, from, from.clone().add(.5, 0, 0)).getX() == from.getX();
    }

    private boolean selected(String mode) {
        return q.bp(q.one).getBoundAbility().getMovePreviewWithoutCooldownTimer(q.one, false).endsWith(mode);
    }

    private void daggerMode(String mode) {
        q.group("DaggerThrow " + mode);
        equipDagger(mode);
    }

    private void equipDagger(String mode) {
        q.once("equip one arrow", () -> {
            ready("DaggerThrow", 4);
            q.one.getInventory().setItem(7, new ItemStack(Material.ARROW));
        });
        // The selected mode persists beyond a volley, including across fixture groups.
        q.until("select " + mode, 6, () -> {
            if (selected(mode)) return true;
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            spent(0);
            return false;
        });
    }

    private void throwDagger() {
        q.punch(q.one);
        q.active("DaggerThrow");
        q.require(count(Material.ARROW) == 0 && arrows().size() == 1, "missing paid projectile");
        spent(16);
    }

    private void bola() {
        q.group("Bola");
        q.once("throw first rope", () -> {
            ready("Bola", 4);
            q.aim(q.one, q.two.getLocation().add(0, 1, 0));
            q.edit("Abilities.Chi.Bola.ShotDelay", 5);
            q.edit("Abilities.Chi.Bola.ChiDuration", 4);
            q.punch(q.one);
            q.punch(q.one);
            q.require(q.active("Bola").getLocations().size() == 8 && q.displays() == 8,
                    "one weighted rope expected, displays=" + q.displays());
            q.require(q.world.getEntitiesByClass(org.bukkit.entity.BlockDisplay.class).stream()
                    .allMatch(p -> q.one.getBoundingBox().contains(p.getLocation().toVector())),
                    "Bola did not unfold from caster");
            spent(24);
        });
        for (int i = 1; i <= 3; i++) {
            final int hit = i;
            if (hit > 1) {
                q.waitTicks(5);
                q.once("throw rope " + hit, () -> {
                    q.require(!q.bp(q.two).isChiBlocked(), "earlier block did not expire");
                    q.punch(q.one);
                    q.require(q.displays() == 8 * hit, "missing rope " + hit + " displays=" + q.displays());
                });
            }
            int slow = hit == 1 ? 1 : hit == 2 ? 3 : 6;
            q.until("restraint " + hit, 8, () -> {
                if (level(q.two, PotionEffectType.SLOWNESS) != slow) return false;
                q.require(q.two.getHealth() == 20 && q.bp(q.two).isChiBlocked() == (hit > 1)
                        && q.bp(q.one).isOnCooldown("Bola") == (hit == 3), "wrong restraint " + hit);
                spent(24);
                return true;
            });
        }
        q.once("cancellation frees all three bindings", () -> {
            q.active("Bola").remove();
            q.require(!q.live("Bola") && !q.bp(q.two).isChiBlocked() && q.displays() == 0
                    && !q.two.hasPotionEffect(PotionEffectType.SLOWNESS), "orphan rope, slow or chi block");
        });
    }

    private void camouflage() {
        q.group("Camouflage");
        q.once("short grass leaves eyes exposed", () -> {
            q.bind("Jab");
            stamina = Stamina.remaining(q.one);
            PassiveManager.registerPassives(q.one);
            q.active("Camouflage");
            q.put(q.b(7, 0, 4), Material.GRASS_BLOCK);
            q.put(q.b(7, 1, 4), Material.SHORT_GRASS);
            q.sneak(q.one, true);
        });
        q.waitTicks(2);
        q.once("cover both feet and eyes", () -> {
            q.require(!q.one.hasPotionEffect(PotionEffectType.INVISIBILITY), "concealed by short grass");
            q.put(q.b(7, 1, 4), Material.TALL_GRASS);
            var top = q.b(7, 2, 4);
            q.put(top, Material.TALL_GRASS);
            var upper = (Bisected) top.getBlockData();
            upper.setHalf(Bisected.Half.TOP);
            top.setBlockData(upper, false);
        });
        q.until("concealed", 5, () -> level(q.one, PotionEffectType.INVISIBILITY) == 10);
        q.once("release sneak leaves brief concealment", () -> {
            q.sneak(q.one, false);
            q.require(q.one.hasPotionEffect(PotionEffectType.INVISIBILITY), "no camouflage linger");
        });
        q.until("concealment fades", 13, () -> !q.one.hasPotionEffect(PotionEffectType.INVISIBILITY));
        q.once("sneak again", () -> q.sneak(q.one, true));
        q.until("concealed again", 5, () -> level(q.one, PotionEffectType.INVISIBILITY) == 10);
        q.once("removal clears owned invisibility", () -> {
            q.active("Camouflage").remove();
            q.require(!q.one.hasPotionEffect(PotionEffectType.INVISIBILITY), "orphan camouflage");
            q.sneak(q.one, false);
            spent(0);
        });
    }

    private void dodging() {
        q.group("Dodging");
        q.once("standing victim takes direct damage", () -> {
            ready("QuickHands", 2);
            q.bind(q.two, "Jab", 1);
            q.edit("Abilities.Chi.Passive.Dodging.Chance", 1.0);
            melee(2, 2);
        });
        q.once("sneak avoids attack but not environmental damage", () -> {
            q.sneak(q.two, true);
            melee(2, 0);
            double health = q.two.getHealth();
            q.two.setNoDamageTicks(0);
            q.two.setLastDamage(0);
            q.two.damage(1);
            q.require(q.two.getHealth() == health - 1, "non-attack damage dodged");
        });
        q.once("permission gate while crouching", () -> {
            q.permission(q.two, "bending.ability.Dodging", false);
            melee(2, 2);
            q.permission(q.two, "bending.ability.Dodging", true);
            q.edit("Abilities.Chi.Passive.Dodging.Chance", 0.0);
            melee(2, 2);
            q.sneak(q.two, false);
            q.require(Stamina.remaining(q.two) == Stamina.maximum(), "dodge spent stamina");
            spent(0);
        });
    }

    private void training() {
        q.group("Chi damage modifiers");
        q.once("weapon attack and ability callback use separate modifiers", () -> {
            q.bind("Jab");
            q.face(q.two, q.at(7.5, 1, 6.5), null);
            q.use(q.one, q.two);
            var cast = q.active("Jab");
            q.one.getInventory().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
            melee(5, 6);
            double before = q.two.getHealth();
            q.require(DamageHandler.rapidDamage(q.two, 5, cast), "ability damage was refused");
            double loss = before - q.two.getHealth();
            q.require(Math.abs(loss - 4) < .001, "KyoshiArts hit while holding sword " + loss);
        });
    }
}
