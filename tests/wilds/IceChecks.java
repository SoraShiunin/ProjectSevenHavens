package checks;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.FootRestraint;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterManipulation;
import com.projectsevenhavens.waterbending.ice.FlashFreeze;
import com.projectsevenhavens.waterbending.ice.IceClaws;
import com.projectsevenhavens.waterbending.ice.IceWalk;
import com.projectsevenhavens.waterbending.ice.IceWall;
import com.projectsevenhavens.waterbending.plant.PlantWhip;
import com.projectsevenhavens.waterbending.plant.Sprout;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.potion.PotionEffectType;

/** Ice controls, source ownership, contact and the lifetime of the two plant attacks. */
final class IceChecks {
    private final WildsCheck q;
    private double streamDamage, clawBalance, bystanderHealth;
    private Cow bystander;

    private IceChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var checks = new IceChecks(q);
        checks.flashFreeze();
        checks.iceClaws();
        checks.iceWalk();
        checks.iceWall();
        checks.plantWhip();
        checks.sprout();
    }

    private double balance() { return Stamina.remaining(q.one); }

    private void target(double x, double z) {
        // These contacts measure the raw attack. ChiChecks exercises the separate 20% reduction.
        q.permission(q.two, "bending.ability.KyoshiArts", false);
        q.require(!q.two.hasPermission("bending.ability.KyoshiArts"), "target still has KyoshiArts");
        q.face(q.two, q.at(x, 1, z), q.one.getEyeLocation());
    }

    private void paid(String name, double before, double cost) {
        double debit = before - balance();
        q.require(Math.abs(debit - cost) < .001 && q.bp(q.one).isOnCooldown(name),
                name + " debit=" + debit + " cooldown=" + q.bp(q.one).isOnCooldown(name));
    }

    private void refused(String name, double before) {
        q.require(!q.live(name) && balance() == before && !q.bp(q.one).isOnCooldown(name),
                name + " active=" + q.live(name) + " debit=" + (before - balance()));
    }

    private boolean owned(Block cell, Material material, Class<? extends CoreAbility> type) {
        TempBlock layer = TempBlock.get(cell);
        return cell.getType() == material && layer != null && layer.isExposed()
                && layer.getAbility().orElse(null) == q.active(type);
    }

    private boolean restored(Block cell, Material material) {
        return cell.getType() == material && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell);
    }

    private void flashFreeze() {
        q.group("FlashFreeze");
        q.once("select water without arming", () -> {
            q.bind("WaterManipulation");
            q.bp(q.one).getAbilities().put(2, "PhaseChange");
            target(7.5, 13.5);
            Block pool = q.b(7, 0, 7);
            q.put(pool, Material.WATER);
            q.top(q.one, pool);
            double before = balance();
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            var shot = q.active(WaterManipulation.class);
            q.require(shot.isPrepared() && pool.equals(shot.getSourceBlock()) && balance() == before,
                    "unpaid water selection missing");
            q.aim(q.one, q.at(7.5, 1.8, 13.5));
        });
        q.once("punch launches the parent", () -> {
            q.punch(q.one);
            var shot = q.active(WaterManipulation.class);
            streamDamage = shot.getDamage();
            q.require(shot.isProgressing() && streamDamage > 0 && !q.live("FlashFreeze")
                    && q.displays() == 0, "missing immediate stream or unexpected intake display");
        });
        q.once("PhaseChange sneak arms the moving stream", () -> {
            q.slot(q.one, 2);
            double before = balance();
            q.sneak(q.one, true);
            paid("FlashFreeze", before, 9);
            q.require(q.active(FlashFreeze.class).getLocation().getBlock()
                    .equals(q.active(WaterManipulation.class).getLocation().getBlock())
                    && !q.live("PhaseChange") && q.two.getHealth() == 20, "combo did not take over melt");
            q.sneak(q.one, false);
        });
        q.until("the armed parent carries real water without intake displays", 8, () -> {
            var parent = q.active(WaterManipulation.class);
            Block tip = parent.getLocation().getBlock();
            q.require(q.displays() == 0 && q.two.getHealth() == 20
                    && q.active(FlashFreeze.class).getLocation().getBlock().equals(tip),
                    "unexpected display or detached FlashFreeze before impact");
            return tip.getY() > q.floor && owned(tip, Material.WATER, WaterManipulation.class);
        });
        q.until("only stream damage with six restraining shards", 24, () -> {
            if (q.two.getHealth() == 20) {
                q.require(q.displays() == 0, "display appeared before the restraining shards");
                return false;
            }
            var from = q.two.getLocation();
            var step = from.clone().add(.2, .1, 0);
            q.require(Math.abs(20 - q.two.getHealth() - streamDamage) < .01 && !q.live("WaterManipulation")
                    && q.hits("WaterManipulation", q.two) == 1 && q.hits("FlashFreeze", q.two) == 0
                    && q.live("FlashFreeze") && q.displays() == 6
                    && FootRestraint.constrain(q.two, from, step).distanceSquared(from) < .00001,
                    "health=" + q.two.getHealth() + " normal damage=" + streamDamage + " shards=" + q.displays());
            return true;
        });
        q.until("ankles free after the short hold", 18, () -> {
            if (q.live("FlashFreeze")) return false;
            var from = q.two.getLocation();
            var step = from.clone().add(.2, .1, 0);
            q.require(q.elapsed >= 10 && q.displays() == 0 && FootRestraint.constrain(q.two, from, step).equals(step)
                    && restored(q.b(7, 0, 7), Material.WATER), "hold lasted " + (q.elapsed + 1) + " ticks");
            return true;
        });
    }

    private void iceClaws() {
        q.group("IceClaws");
        q.once("ice access and early release", () -> {
            q.bind("IceClaws");
            double before = balance();
            q.bp(q.one).getSubElements().remove(Element.ICE);
            q.sneak(q.one, true);
            refused("IceClaws", before);
            q.sneak(q.one, false);
            q.bp(q.one).getSubElements().add(Element.ICE);
            q.sneak(q.one, true);
            q.punch(q.one);
            q.require(!q.active(IceClaws.class).formed(), "premature volley");
            q.sneak(q.one, false);
            refused("IceClaws", before);
            q.require(q.displays() == 0, "cancelled claws left displays");
        });
        q.once("hold sneak to charge", () -> {
            target(7.5, 10.5);
            q.aim(q.one, q.at(7.5, 2.2, 10.5));
            clawBalance = balance();
            q.sneak(q.one, true);
        });
        q.until("three blades appear together", 10, () -> {
            var claws = q.active(IceClaws.class);
            if (!claws.formed()) {
                q.require(balance() == clawBalance && q.displays() == 0, "spent before charge");
                return false;
            }
            paid("IceClaws", clawBalance, 20);
            q.require(!claws.fired() && q.displays() == 3, "held blades=" + q.displays());
            return true;
        });
        q.once("one punch throws all three blades", () -> {
            bystander = q.spawn(q.at(8.5, 1, 8.5), Cow.class);
            bystander.setAI(false);
            bystanderHealth = bystander.getHealth();
            q.punch(q.one);
            var claws = q.active(IceClaws.class);
            q.require(claws.fired() && claws.getLocations().size() == 3 && balance() == clawBalance - 20,
                    "incorrect volley or second payment");
            q.sneak(q.one, false);
        });
        q.until("one accepted hit and no adjacent splash", 14, () -> {
            if (q.live("IceClaws")) return false;
            var slow = q.two.getPotionEffect(PotionEffectType.SLOWNESS);
            q.require(q.two.getHealth() == 17 && slow != null && slow.getAmplifier() == 2
                    && q.hits("IceClaws", q.two) == 1 && q.hits("IceClaws", bystander) == 0
                    && bystander.getHealth() == bystanderHealth
                    && !bystander.hasPotionEffect(PotionEffectType.SLOWNESS) && q.displays() == 0,
                    "target=" + q.two.getHealth() + " slow=" + slow + " bystander=" + bystander.getHealth());
            return true;
        });
    }

    private void iceWalk() {
        q.group("IceWalk");
        q.once("a physical click on stone cannot count toward three ice uses", () -> {
            q.bind("PhaseChange");
            q.bp(q.one).getAbilities().put(2, "Sprout");
            Block stone = q.b(8, 0, 4);
            q.top(q.one, stone);
            q.use(q.one, stone);
            q.put(q.b(7, 1, 5), Material.PACKED_ICE);
            // Only face-connected ice spreads. Keep the isolated ceiling as a negative control.
            q.put(q.b(8, 1, 5), Material.PACKED_ICE);
            q.put(q.b(7, 3, 4), Material.PACKED_ICE);
            q.put(q.b(6, 1, 5), Material.ICE);
            q.protect(q.b(6, 1, 5));
            for (int z = 6; z <= 10; z++) q.put(q.b(7, 1, z), Material.BLUE_ICE);
            q.aim(q.one, q.mid(q.b(7, 1, 5)));
        });
        for (int click = 1; click <= 3; click++) {
            int step = click;
            q.once("PhaseChange right click " + step, () -> {
                double before = balance();
                q.use(q.one, q.b(7, 1, 5));
                if (step < 3) refused("IceWalk", before);
                else paid("IceWalk", before, 18);
            });
        }
        // The first sweep opens only the clicked seed. The next can reach adjacent cells.
        q.until("open just the nearby allowed passage", 12, () -> {
            q.require(restored(q.b(6, 1, 5), Material.ICE) && restored(q.b(7, 3, 4), Material.PACKED_ICE)
                    && restored(q.b(7, 1, 6), Material.BLUE_ICE) && restored(q.b(7, 1, 10), Material.BLUE_ICE),
                    "opened protected, disconnected or distant ice");
            return owned(q.b(7, 1, 5), Material.WATER, IceWalk.class)
                    && owned(q.b(8, 1, 5), Material.WATER, IceWalk.class);
        });
        for (int next = 6; next <= 10; next++) {
            int z = next;
            q.once("move through the connected opening toward " + z, () ->
                    q.face(q.one, q.at(7.5, 1, z - .5), q.mid(q.b(7, 1, z))));
            q.until("advance one pocket without early refreeze at " + z, 8, () -> {
                q.require(owned(q.b(7, 1, z - 1), Material.WATER, IceWalk.class)
                        && owned(q.b(7, 1, Math.max(5, z - 3)), Material.WATER, IceWalk.class), "early refreeze");
                q.require(restored(q.b(6, 1, 5), Material.ICE), "opened protected ice");
                return owned(q.b(7, 1, z), Material.WATER, IceWalk.class);
            });
        }
        q.until("abandoned pocket refreezes as packed ice", 13, () -> restored(q.b(7, 1, 5), Material.PACKED_ICE)
                && restored(q.b(8, 1, 5), Material.PACKED_ICE));
        q.once("sneak punch exits after changing slots", () -> {
            q.require(owned(q.b(7, 1, 10), Material.WATER, IceWalk.class), "active pocket lost");
            Block feet = q.b(7, 1, 9);
            q.require(q.one.getLocation().getBlock().equals(feet) && owned(feet, Material.WATER, IceWalk.class),
                    "player outside the last occupied pocket");
            q.slot(q.one, 2);
            q.sneak(q.one, true);
            q.punch(q.one);
            q.require(!q.live("IceWalk"), "IceWalk survived exit");
            // TempBlock must defer solid restoration while the caster is still inside.
            TempBlock pending = TempBlock.get(feet);
            boolean deferred = feet.getType() == Material.WATER && pending != null && !pending.isExposed()
                    && TempBlock.hasRecoveryRecord(feet);
            q.sneak(q.one, false);
            q.face(q.one, q.at(7.5, 1, 4.5), null);
            q.require(deferred, "occupied pocket failed to defer blue ice restoration");
            for (int z = 6; z <= 10; z++) if (z != 9)
                q.require(restored(q.b(7, 1, z), Material.BLUE_ICE), "exit lost original blue ice at " + z);
        });
        q.until("vacated pocket refreezes and clears recovery", 4, () -> {
            if (!restored(q.b(7, 1, 9), Material.BLUE_ICE)) return false;
            for (int z = 6; z <= 10; z++)
                q.require(restored(q.b(7, 1, z), Material.BLUE_ICE), "blue ice changed after exit at " + z);
            return true;
        });
    }

    private void iceWall() {
        q.group("IceWall");
        q.once("first draw requires an explicit source", () -> {
            q.bind("IceWall");
            q.put(q.b(7, 0, 8), Material.PACKED_ICE);
            q.put(q.b(6, 0, 8), Material.WATER);
            q.put(q.b(9, 0, 8), Material.BLUE_ICE);
            q.put(q.b(10, 0, 8), Material.PACKED_ICE);
            q.protect(q.b(9, 0, 8));
            double before = balance();
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            refused("IceWall", before);
            q.top(q.one, q.b(7, 0, 8));
        });
        q.once("veto leaves the base intact", () -> {
            double before = balance();
            q.veto("IceWall");
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            q.veto(null);
            refused("IceWall", before);
            q.require(restored(q.b(7, 0, 8), Material.PACKED_ICE) && q.displays() == 0,
                    "veto changed terrain or left debris");
        });
        q.once("raise from the aimed column", () -> {
            double before = balance();
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            paid("IceWall", before, 32);
            q.require(owned(q.b(7, 0, 8), Material.ICE, IceWall.class), "base missing");
        });
        q.until("arched top follows real sources and skips gaps", 18, () -> {
            if (!owned(q.b(7, 9, 8), Material.ICE, IceWall.class)) return false;
            q.require(owned(q.b(6, 1, 8), Material.ICE, IceWall.class),
                    "water column y=1 is " + q.b(6, 1, 8).getType());
            // Width nine has four steps from the center to the rim. The third step rises five blocks.
            q.require(owned(q.b(10, 5, 8), Material.ICE, IceWall.class) && restored(q.b(10, 6, 8), Material.AIR),
                    "arch x=10 y=5/6 " + q.b(10, 5, 8).getType() + "/" + q.b(10, 6, 8).getType());
            q.require(restored(q.b(8, 1, 8), Material.AIR), "filled gap x=8");
            q.require(restored(q.b(9, 0, 8), Material.BLUE_ICE) && restored(q.b(9, 1, 8), Material.AIR),
                    "protected column x=9 changed");
            return true;
        });
        q.once("sneak on owned ice to shatter", () -> {
            target(7.5, 10.5);
            q.aim(q.one, q.mid(q.b(7, 2, 8)));
            q.require(q.displays() == 0, "wall shed debris before shattering");
            double before = balance();
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            var chips = q.world.getEntitiesByClass(BlockDisplay.class).stream()
                    .filter(d -> d.isValid() && d.getScoreboardTags().contains("psh.debris")).toList();
            q.require(!chips.isEmpty() && chips.size() <= 14
                    && chips.stream().allMatch(d -> !d.isPersistent() && !d.hasGravity() && FireChecks.tiny(d))
                    && chips.stream().anyMatch(d -> d.getBlock().getMaterial() == Material.ICE),
                    "expected one ice debris burst, chips=" + chips.size());
            int flying = q.displays() - chips.size();
            q.require(q.active(IceWall.class).isCollidable() && flying > 0 && flying <= 32
                    && q.active(IceWall.class).getLocations().size() == flying
                    && balance() == before && q.two.getHealth() == 20, "expected flying shards, no instant hit");
        });
        q.until("shards strike once and the original surfaces return", 10, () -> {
            if (q.live("IceWall")) return false;
            if (q.displays() > 0) FireChecks.debris(q);
            q.require(q.two.getHealth() == 19.5 && q.hits("IceWall", q.two) == 1
                    && restored(q.b(7, 0, 8), Material.PACKED_ICE)
                    && restored(q.b(6, 0, 8), Material.WATER) && restored(q.b(10, 0, 8), Material.PACKED_ICE),
                    "health=" + q.two.getHealth() + " debris=" + q.displays());
            for (int x = 3; x <= 11; x++) for (int y = 1; y <= 9; y++)
                q.require(restored(q.b(x, y, 8), Material.AIR), "wall residue x=" + x + " y=" + y);
            return true;
        });
        q.until("wall debris expires", 12, () -> q.displays() == 0);
    }

    private void plantWhip() {
        q.group("PlantWhip unarmed");
        q.once("select the log with a short-lived trail", () -> {
            q.bind("PlantWhip");
            q.edit("Abilities.Water.PlantWhip.Duration", 6);
            target(7.5, 14.5);
            q.put(q.b(5, 1, 7), Material.BIRCH_LOG);
            q.aim(q.one, q.mid(q.b(5, 1, 7)));
            q.sneak(q.one, true);
            q.aim(q.one, q.at(7.5, 1.8, 14.5));
        });
        q.once("punch just once", () -> {
            q.punch(q.one);
            q.require(q.active(PlantWhip.class).isCollidable(), "unarmed launch missing");
        });
        q.until("one hit without arming", 20, () -> {
            if (q.two.getHealth() == 20) return false;
            q.require(q.two.getHealth() == 17 && q.hits("PlantWhip", q.two) == 1, "unarmed hit=" + q.two.getHealth());
            q.sneak(q.one, false);
            return true;
        });
        q.until("unarmed hit leaves no trap", 9, () -> {
            q.require(restored(q.b(9, 1, 14), Material.AIR), "one punch seeded a dome");
            return !q.live("PlantWhip") && q.displays() == 0;
        });

        q.group("PlantWhip");
        q.once("nearby vegetation needs an aimed first draw", () -> {
            q.bind("PlantWhip");
            target(7.5, 14.5);
            q.put(q.b(5, 1, 7), Material.BIRCH_LOG);
            double before = balance();
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            refused("PlantWhip", before);
            q.aim(q.one, q.mid(q.b(5, 1, 7)));
        });
        q.once("plant access and cancelled selection", () -> {
            double before = balance();
            q.bp(q.one).getSubElements().remove(Element.PLANT);
            q.sneak(q.one, true);
            refused("PlantWhip", before);
            q.sneak(q.one, false);
            q.bp(q.one).getSubElements().add(Element.PLANT);
            q.sneak(q.one, true);
            q.require(!q.active(PlantWhip.class).isCollidable(), "selection launched before punch");
            q.sneak(q.one, false);
            refused("PlantWhip", before);
        });
        q.once("hold at birch and aim at the target", () -> {
            double before = balance();
            q.sneak(q.one, true);
            q.require(q.active(PlantWhip.class).getLocation().getBlock().equals(q.b(5, 1, 7))
                    && balance() == before, "source or selection cost");
            q.aim(q.one, q.at(7.5, 1.8, 14.5));
        });
        q.once("first punch launches from the exposed face", () -> {
            double before = balance();
            q.punch(q.one);
            paid("PlantWhip", before, 20);
            var whip = q.active(PlantWhip.class);
            q.require(whip.isCollidable() && whip.getLocation().getBlock().equals(q.b(5, 1, 8))
                    && restored(q.b(5, 1, 7), Material.BIRCH_LOG), "incorrect emergence or log consumed");
        });
        q.once("second punch arms the flying vine", () -> {
            double before = balance();
            q.punch(q.one);
            q.require(q.active(PlantWhip.class).isCollidable() && q.displays() > 0 && balance() == before,
                    "arm cancelled the vine or charged twice");
        });
        q.until("physical trail uses the source species", 8, () ->
                owned(q.b(5, 1, 8), Material.BIRCH_LEAVES, PlantWhip.class));
        q.until("accepted hit seeds a trap", 20, () -> {
            if (q.two.getHealth() == 20) return false;
            q.require(q.two.getHealth() == 17 && q.hits("PlantWhip", q.two) == 1
                    && !q.active(PlantWhip.class).isCollidable(), "hit=" + q.two.getHealth());
            q.sneak(q.one, false);
            return true;
        });
        q.until("released trap encloses the target without filling its cell", 24, () -> {
            if (!owned(q.b(7, 3, 14), Material.BIRCH_LEAVES, PlantWhip.class)) return false;
            Block side = q.b(9, 1, 14);
            q.require(owned(side, Material.BIRCH_LEAVES, PlantWhip.class) && ((Leaves) side.getBlockData()).isPersistent()
                    && restored(q.b(7, 1, 14), Material.AIR) && restored(q.b(7, 2, 14), Material.AIR)
                    && q.displays() == 0, "missing dome, filled interior or stranded bud");
            return true;
        });
        q.once("breaking one dome leaf suppresses harvesting", () -> {
            var event = new BlockBreakEvent(q.b(9, 1, 14), q.two);
            Bukkit.getPluginManager().callEvent(event);
            q.require(event.isCancelled() && restored(event.getBlock(), Material.AIR), "leaf break not handled");
        });
        q.until("the entire dome and trail retire", 4, () -> {
            if (q.live("PlantWhip")) return false;
            q.require(restored(q.b(5, 1, 7), Material.BIRCH_LOG), "lost source");
            for (int x = 5; x <= 9; x++) for (int z = 8; z <= 16; z++) for (int y = 1; y <= 3; y++) {
                Block cell = q.b(x, y, z);
                if (!restored(cell, Material.AIR))
                    throw new IllegalStateException("vine residue x=" + x + " y=" + y + " z=" + z
                            + " data=" + cell.getBlockData().getAsString() + " temp=" + TempBlock.isTempBlock(cell)
                            + " recovery=" + TempBlock.hasRecoveryRecord(cell));
            }
            return true;
        });
    }

    private void sprout() {
        q.group("Sprout");
        q.once("sneak punch cannot root in stone", () -> {
            q.bind("Sprout");
            double before = balance();
            q.sneak(q.one, true);
            q.punch(q.one);
            q.sneak(q.one, false);
            refused("Sprout", before);
            for (int x = 7; x <= 13; x++) for (int z = 4; z <= 8; z++) q.put(q.b(x, 0, z), Material.GRASS_BLOCK);
        });
        q.once("a standing punch is not a cast", () -> {
            double before = balance();
            q.punch(q.one);
            refused("Sprout", before);
            q.sneak(q.one, true);
        });
        q.once("fertile ground still requires permission", () -> {
            double before = balance();
            q.permission(q.one, "bending.ability.Sprout", false);
            q.punch(q.one);
            refused("Sprout", before);
            q.permission(q.one, "bending.ability.Sprout", true);
        });
        q.once("a crouched punch starts the shoot", () -> {
            double before = balance();
            q.punch(q.one);
            paid("Sprout", before, 4);
            q.require(q.active(Sprout.class).isCollidable(), "missing root");
        });
        q.until("steer the growing shoot through a right angle", 6, () -> {
            var head = q.active(Sprout.class).getLocation();
            if (head.getZ() < 6) return false;
            q.require(q.displays() > 1 && Math.abs(head.getX() - 7.5) < .01, "no straight stem before steering");
            target(12.5, head.getZ());
            q.aim(q.one, q.at(12.5, 1.5, 4.5));
            return true;
        });
        q.until("turned bud damages and slows", 11, () -> {
            if (q.two.getHealth() == 20) return false;
            var slow = q.two.getPotionEffect(PotionEffectType.SLOWNESS);
            q.require(q.two.getHealth() == 17 && q.hits("Sprout", q.two) == 1 && slow != null && slow.getAmplifier() == 3
                    && !q.active(Sprout.class).isCollidable() && q.displays() > 0,
                    "target=" + q.two.getHealth() + " slow=" + slow);
            q.sneak(q.one, false);
            return true;
        });
        q.until("stems wilt without changing the turf", 16, () -> {
            if (q.live("Sprout")) return false;
            q.require(q.displays() == 0 && restored(q.b(7, 0, 4), Material.GRASS_BLOCK)
                    && restored(q.b(11, 0, 6), Material.GRASS_BLOCK), "lingering stem or altered soil");
            return true;
        });
    }
}
