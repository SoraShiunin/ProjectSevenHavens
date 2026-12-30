package checks;

import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;

/** Excavation leases, permanent construction, erosion and farming in the disposable arena. */
final class ShapeChecks {
    private final WildsCheck q;
    private Map<Integer, String> original;

    private ShapeChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var checks = new ShapeChecks(q);
        checks.bulldoze();
        checks.mole();
        checks.dig();
        checks.crevice();
        checks.shapeEarth();
        checks.shapeModes();
        checks.shapeIce();
        checks.repressure();
        checks.reshape();
        checks.gardenModes();
    }

    private String terrain(Block cell) {
        return cell.getBlockData().getAsString() + " temp=" + TempBlock.isTempBlock(cell)
                + " recovery=" + TempBlock.hasRecoveryRecord(cell);
    }

    private void permanent(Block cell, Material expected) {
        q.require(cell.getType() == expected && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell),
                "expected permanent " + expected + " at " + cell.getX() + "," + (cell.getY() - q.floor)
                        + "," + cell.getZ() + " got " + terrain(cell));
    }

    private void tunnel(Block cell, String name) {
        var layer = TempBlock.get(cell);
        long remaining = layer == null ? 0 : layer.getRevertTime() - System.currentTimeMillis();
        q.require(cell.getType().isAir() && layer != null && layer.isExposed()
                        && layer.getAbility().filter(a -> a.getName().equals(name) && a.getPlayer() == q.one).isPresent()
                        && remaining > 110_000 && remaining <= 120_000,
                name + " missing owned two-minute excavation at " + cell.getX() + "," + (cell.getY() - q.floor)
                        + "," + cell.getZ() + " got " + cell.getType() + " remaining=" + remaining);
    }

    private void bulldoze() {
        q.group("Bulldoze");
        q.once("veto leaves the face intact", () -> {
            q.bind("Bulldoze");
            q.edit("Abilities.Earth.Bulldoze.RangeIncrement", 1.0);
            for (int z = 8; z <= 11; z++) q.put(q.b(7, 2, z), Material.STONE);
            q.put(q.b(6, 2, 8), Material.STONE);
            q.put(q.b(8, 2, 8), Material.BEDROCK);
            q.protect(q.b(6, 2, 8));
            q.aim(q.one, q.mid(q.b(7, 2, 8)));
            q.veto("Bulldoze");
            q.sneak(q.one, true);
            q.require(!q.live("Bulldoze") && q.displays() == 0, "vetoed preview");
            permanent(q.b(7, 2, 8), Material.STONE);
            q.sneak(q.one, false);
            q.veto(null);
        });
        q.once("hold on stone", () -> q.sneak(q.one, true));
        q.until("unpaid source marker", 5, () -> {
            q.active("Bulldoze");
            q.require(Stamina.remaining(q.one) == Stamina.maximum(), "preview charged");
            permanent(q.b(7, 2, 8), Material.STONE);
            return q.displays() == 1;
        });
        q.once("release opens the face", () -> {
            q.sneak(q.one, false);
            tunnel(q.b(7, 2, 8), "Bulldoze");
            permanent(q.b(7, 2, 11), Material.STONE);
            q.require(q.displays() == 0, "preview survived release");
        });
        q.until("bore finishes", 10, () -> !q.live("Bulldoze"));
        q.once("advance with one debit and skip protected rock", () -> {
            tunnel(q.b(7, 2, 11), "Bulldoze");
            permanent(q.b(6, 2, 8), Material.STONE);
            permanent(q.b(8, 2, 8), Material.BEDROCK);
            q.require(q.bp(q.one).isOnCooldown("Bulldoze")
                    && Math.abs(Stamina.maximum() - Stamina.remaining(q.one) - 35) < .001, "bore charge or cooldown");
        });
    }

    private void mole() {
        q.group("EarthMole");
        // Setup can inherit the previous group's grounded bit until the client
        // acknowledges its teleport. Both the opener and descend() check ground.
        q.once("bind above supported stone", () -> {
            q.bind("EarthMole");
            q.face(q.one, q.at(7.5, 2, 4.5), null);
        });
        q.until("airborne above shaft", 12, () -> !q.one.isOnGround());
        q.once("land at shaft", () -> q.face(q.one, q.at(7.5, 1, 4.5), null));
        int[] grounded = {0};
        q.until("standing at shaft", 12, () -> {
            if (!q.one.isOnGround()) {
                grounded[0] = 0;
                return false;
            }
            q.require(q.one.getLocation().distanceSquared(q.at(7.5, 1, 4.5)) < .001, "wrong shaft entry");
            return ++grounded[0] >= 2;
        });
        q.once("hold to descend", () -> {
            q.require(q.one.isOnGround(), "lost footing before the hold");
            q.sneak(q.one, true);
            q.active("EarthMole");
        });
        q.until("four-block drop and two-high forward passage", 8, () -> {
            if (!q.live("EarthMole")) q.log("MOLE feet=" + q.one.getLocation().toVector()
                    + " grounded=" + q.one.isOnGround() + " sneaking=" + q.one.isSneaking()
                    + " lip=" + terrain(q.b(7, 0, 4)) + " support=" + terrain(q.b(7, -4, 4)));
            q.active("EarthMole");
            if (!q.b(7, -3, 5).getType().isAir()) return false;
            q.require(q.one.getLocation().getBlockY() == q.floor - 3, "unexpected depth");
            for (int y = -3; y <= 0; y++) tunnel(q.b(7, y, 4), "EarthMole");
            tunnel(q.b(7, -3, 5), "EarthMole");
            tunnel(q.b(7, -2, 5), "EarthMole");
            permanent(q.b(7, -4, 4), Material.STONE);
            permanent(q.b(7, -1, 5), Material.STONE);
            return true;
        });
        q.once("release launches through the shaft", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("EarthMole") && q.one.getVelocity().getY() > 0
                    && q.bp(q.one).isOnCooldown("EarthMole"), "missing launch or stuck burrow");
            // The test client acknowledges teleports but does not integrate a launch as a real client would.
            q.face(q.one, q.at(5.5, 1, 4.5), null);
        });
    }

    private void dig() {
        q.group("Dig");
        q.once("hold at an earth face with movement vetoed", () -> {
            q.bind("Dig");
            for (int z = 5; z <= 8; z++) for (int y = 1; y <= 3; y++) q.put(q.b(7, y, z), Material.STONE);
            q.aim(q.one, q.at(7.5, 2.6, 8.5));
            q.vetoVelocity(true);
            q.sneak(q.one, true);
            q.active("Dig");
        });
        q.until("veto rolls back the cut and charge", 5, () -> {
            if (q.live("Dig")) return false;
            permanent(q.b(7, 2, 5), Material.STONE);
            permanent(q.b(7, 0, 4), Material.STONE);
            q.require(!q.one.isSwimming() && Stamina.remaining(q.one) == Stamina.maximum()
                    && !q.bp(q.one).isOnCooldown("Dig"), "vetoed swim charged");
            q.sneak(q.one, false);
            q.vetoVelocity(false);
            return true;
        });
        q.once("hold again without a veto", () -> {
            q.sneak(q.one, true);
            q.active("Dig");
        });
        q.until("open a passage and swim forward", 6, () -> {
            q.active("Dig");
            if (!q.b(7, 2, 5).getType().isAir()) return false;
            tunnel(q.b(7, 2, 5), "Dig");
            tunnel(q.b(7, 1, 5), "Dig");
            q.require(q.one.getVelocity().getZ() > 0 && q.one.hasPotionEffect(PotionEffectType.NIGHT_VISION),
                    "missing forward motion or digging vision");
            return true;
        });
        q.once("release drops swimming and night vision", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("Dig") && !q.one.isSwimming() && !q.one.hasPotionEffect(PotionEffectType.NIGHT_VISION)
                    && q.bp(q.one).isOnCooldown("Dig"), "dig state leaked");
            tunnel(q.b(7, 2, 5), "Dig");
        });
    }

    private void crevice() {
        q.group("Crevice");
        q.once("use Collapse on exposed earth", () -> {
            q.bind("Collapse");
            q.bp(q.one).getAbilities().put(2, "Shockwave");
            q.top(q.one, q.b(7, 0, 7));
            q.use(q.one, q.b(7, 0, 7));
        });
        q.once("switch to Shockwave and sneak", () -> {
            q.slot(q.one, 2);
            q.sneak(q.one, true);
        });
        q.once("release does not open a crack yet", () -> {
            q.sneak(q.one, false);
            permanent(q.b(7, 0, 7), Material.STONE);
        });
        q.once("second press opens three columns", () -> {
            q.top(q.one, q.b(7, 0, 7));
            q.sneak(q.one, true);
            q.active("Crevice");
            q.require(!q.live("Shockwave"), "ordinary wave leaked through combo");
            for (int x = 6; x <= 8; x++) for (int y = -4; y <= 0; y++) tunnel(q.b(x, y, 7), "Crevice");
        });
        q.once("release combo", () -> q.sneak(q.one, false));
        q.until("advance beyond the original row", 6, () -> {
            for (int x = 5; x <= 9; x++) if (q.b(x, 0, 8).getType().isAir()) {
                tunnel(q.b(x, 0, 8), "Crevice");
                return true;
            }
            return false;
        });
        q.once("start the closing Shockwave tap", () -> {
            q.sneak(q.one, true);
            q.active("Shockwave");
        });
        q.once("release over the opening", () -> q.sneak(q.one, false));
        q.until("all columns restored without a shockwave", 12, () -> {
            if (q.live("Crevice") || q.live("Shockwave")) return false;
            for (int x = 1; x <= 14; x++) for (int z = 6; z <= 16; z++) for (int y = -4; y <= 0; y++) {
                var cell = q.b(x, y, z);
                if (cell.getType() != Material.STONE || TempBlock.isTempBlock(cell)) return false;
            }
            return q.one.getHealth() == 20 && q.two.getHealth() == 20;
        });
    }

    private void open(String name, boolean sneak, int exitSlot) {
        q.bind(q.one, name, 4);
        q.bp(q.one).getAbilities().put(1, "EarthBlast");
        original = q.bp(q.one).savedBinds();
        if (sneak) q.sneak(q.one, true);
        else q.punch(q.one);
        q.active(name);
        q.require(MultiAbilityManager.hasMultiAbilityBound(q.one, name)
                        && q.one.getInventory().getHeldItemSlot() == 0
                        && q.bp(q.one).getAbilities().size() == exitSlot
                        && q.bp(q.one).getAbilities().get(exitSlot).endsWith("Exit")
                        && original.equals(q.bp(q.one).savedBinds()), "bad mode overlay for " + name);
        if (sneak) q.sneak(q.one, false);
    }

    private void exit(String name, int slot) {
        q.slot(q.one, slot);
        q.punch(q.one);
        q.require(!q.live(name) && !MultiAbilityManager.hasMultiAbilityBound(q.one)
                        && q.bp(q.one).getAbilities().equals(original) && q.one.getInventory().getHeldItemSlot() == 3
                        && q.displays() == 0, name + " leaked overlay, slot or preview");
    }

    private void wall(boolean lifted) {
        for (int x = 6; x <= 8; x++) {
            int y = lifted ? 1 : 0;
            permanent(q.b(x, y, 8), Material.COARSE_DIRT);
            permanent(q.b(x, y - 1, 8), Material.COBBLESTONE);
            permanent(q.b(x, y - 2, 8), Material.STONE);
            permanent(q.b(x, lifted ? -2 : 1, 8), Material.AIR);
        }
    }

    private void shapeEarth() {
        q.group("ShapeEarth");
        q.once("enter the building bar without editing", () -> {
            for (int x = 6; x <= 8; x++) {
                q.put(q.b(x, 0, 8), Material.COARSE_DIRT);
                q.put(q.b(x, -1, 8), Material.COBBLESTONE);
            }
            q.top(q.one, q.b(7, 0, 8));
            q.permission(q.one, "bending.ability.ShapeEarth.Ramp", false);
            open("ShapeEarth", true, 9);
            var change = new PlayerItemHeldEvent(q.one, 0, 4);
            Bukkit.getPluginManager().callEvent(change);
            q.require(change.isCancelled() && q.one.getInventory().getHeldItemSlot() == 0, "denied ramp selectable");
            wall(false);
        });
        q.once("one protected cell blocks the whole wall", () -> {
            q.slot(q.one, 2);
            q.protect(q.b(8, 1, 8));
            q.punch(q.one);
            wall(false);
            q.protect(null);
        });
        q.once("an occupied destination blocks all nine moves", () -> {
            q.face(q.two, q.at(6.5, 1, 8.5), null);
            q.punch(q.one);
            wall(false);
            q.face(q.two, q.at(12.5, 1, 13.5), null);
        });
        q.once("a placement veto costs nothing and leaves no partial wall", () -> {
            var veto = new Listener() {
                boolean seen;
                @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
                public void place(BlockPlaceEvent event) {
                    if (event.getPlayer() == q.one && event.getBlockPlaced().equals(q.b(8, 1, 8))) {
                        seen = true;
                        event.setCancelled(true);
                    }
                }
            };
            Bukkit.getPluginManager().registerEvents(veto, q);
            try { q.punch(q.one); }
            finally { HandlerList.unregisterAll(veto); }
            q.require(veto.seen && Stamina.remaining(q.one) == Stamina.maximum(), "missing veto or failed edit charged");
            wall(false);
        });
        q.once("lift a mixed wall without duplicating overlapping cells", () -> {
            q.punch(q.one);
            wall(true);
            q.require(Stamina.remaining(q.one) < Stamina.maximum(), "free wall");
        });
        q.waitTicks(4);
        q.once("undo restores the exact source layers", () -> {
            q.slot(q.one, 8);
            q.punch(q.one);
            wall(false);
        });
        q.waitTicks(4);
        q.once("raise a second wall", () -> {
            q.slot(q.one, 2);
            q.punch(q.one);
            wall(true);
        });
        q.waitTicks(4);
        q.once("a replacement invalidates the whole undo", () -> {
            q.put(q.b(8, 1, 8), Material.GLASS);
            q.slot(q.one, 8);
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            permanent(q.b(8, 1, 8), Material.GLASS);
            permanent(q.b(7, -2, 8), Material.AIR);
            permanent(q.b(6, 1, 8), Material.COARSE_DIRT);
            q.require(Stamina.remaining(q.one) == before, "rejected undo charged");
        });
        q.once("exit keeps the permanent edit", () -> {
            exit("ShapeEarth", 9);
            permanent(q.b(7, 1, 8), Material.COARSE_DIRT);
            permanent(q.b(8, 1, 8), Material.GLASS);
            q.require(q.bp(q.one).isOnCooldown("ShapeEarth"), "no exit cooldown");
        });
    }

    private void shapeModes() {
        q.group("ShapeEarth Block and Pillar");
        q.once("raise only the top block", () -> {
            open("ShapeEarth", true, 9);
            q.top(q.one, q.b(7, 0, 8));
            q.punch(q.one);
            permanent(q.b(7, 1, 8), Material.STONE);
            permanent(q.b(7, 0, 8), Material.AIR);
            permanent(q.b(7, -1, 8), Material.STONE);
        });
        q.waitTicks(4);
        q.once("sneak lowers a single block", () -> {
            q.top(q.one, q.b(7, 1, 8));
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            permanent(q.b(7, 1, 8), Material.AIR);
            permanent(q.b(7, 0, 8), Material.STONE);
        });
        q.waitTicks(4);
        q.once("a pillar moves one three-deep column", () -> {
            q.slot(q.one, 4);
            q.top(q.one, q.b(7, 0, 8));
            q.punch(q.one);
            for (int y = -1; y <= 1; y++) permanent(q.b(7, y, 8), Material.STONE);
            permanent(q.b(7, -2, 8), Material.AIR);
            permanent(q.b(6, 1, 8), Material.AIR);
            permanent(q.b(8, 1, 8), Material.AIR);
        });
        q.once("leave the pillar in place", () -> exit("ShapeEarth", 9));

        q.group("ShapeEarth Platform");
        q.once("leave a disconnected corner behind", () -> {
            // All three wide shapes sweep this earlier IceWalk pocket. A pending
            // restoration fences the whole edit even when the arena looks empty.
            permanent(q.b(7, 1, 9), Material.AIR);
            open("ShapeEarth", true, 9);
            q.slot(q.one, 3);
            q.put(q.b(6, 0, 8), Material.GLASS);
            q.put(q.b(7, 0, 7), Material.GLASS);
            q.top(q.one, q.b(7, 0, 8));
            q.punch(q.one);
            for (int x = 6; x <= 8; x++) for (int z = 7; z <= 9; z++) {
                boolean connected = x + z > 14;
                permanent(q.b(x, 1, z), connected ? Material.STONE : Material.AIR);
                permanent(q.b(x, 0, z), connected ? Material.AIR : x + z == 14 ? Material.GLASS : Material.STONE);
            }
        });
        q.once("leave the platform in place", () -> exit("ShapeEarth", 9));

        q.group("ShapeEarth Ramp");
        q.once("three rows lift to successive heights", () -> {
            permanent(q.b(7, 1, 9), Material.AIR);
            open("ShapeEarth", true, 9);
            q.slot(q.one, 5);
            q.top(q.one, q.b(7, 0, 8));
            q.punch(q.one);
            for (int x = 6; x <= 8; x++) for (int step = 1; step <= 3; step++) {
                for (int y = 0; y < step; y++) permanent(q.b(x, y, 7 + step), Material.AIR);
                permanent(q.b(x, step, 7 + step), Material.STONE);
            }
        });
        q.once("leave the staircase in place", () -> exit("ShapeEarth", 9));

        q.group("ShapeEarth PushPull");
        q.once("push a freestanding wall", () -> {
            permanent(q.b(7, 1, 9), Material.AIR);
            open("ShapeEarth", true, 9);
            q.slot(q.one, 6);
            for (int x = 6; x <= 8; x++) for (int y = 1; y <= 3; y++) q.put(q.b(x, y, 8), Material.COBBLESTONE);
            q.aim(q.one, q.mid(q.b(7, 2, 8)));
            q.punch(q.one);
            for (int x = 6; x <= 8; x++) for (int y = 1; y <= 3; y++) {
                permanent(q.b(x, y, 8), Material.AIR);
                permanent(q.b(x, y, 9), Material.COBBLESTONE);
            }
        });
        q.waitTicks(4);
        q.once("sneak pulls all nine blocks back", () -> {
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            for (int x = 6; x <= 8; x++) for (int y = 1; y <= 3; y++) {
                permanent(q.b(x, y, 8), Material.COBBLESTONE);
                permanent(q.b(x, y, 9), Material.AIR);
            }
            exit("ShapeEarth", 9);
        });
    }

    private void shapeIce() {
        q.group("ShapeIce");
        q.once("an ice bar cannot raise stone", () -> {
            q.top(q.one, q.b(7, 0, 8));
            open("ShapeIce", true, 9);
            q.punch(q.one);
            permanent(q.b(7, 0, 8), Material.STONE);
            q.require(Stamina.remaining(q.one) == Stamina.maximum(), "stone charged ice");
        });
        q.once("select packed ice without lifting the real source", () -> {
            q.put(q.b(7, 1, 8), Material.PACKED_ICE);
            q.top(q.one, q.b(7, 1, 8));
            q.slot(q.one, 7);
            q.punch(q.one);
            permanent(q.b(7, 1, 8), Material.PACKED_ICE);
            q.require(q.displays() == 1, "no ControlBlock preview");
        });
        q.once("sneak cancels just the preview", () -> {
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            q.active("ShapeIce");
            q.require(q.displays() == 0, "cancel left a model");
            permanent(q.b(7, 1, 8), Material.PACKED_ICE);
        });
        q.waitTicks(4);
        q.once("select again", () -> {
            q.punch(q.one);
            q.require(q.displays() == 1, "second selection failed");
        });
        q.once("aim across a blocked path", () -> {
            q.put(q.b(8, 1, 8), Material.GLASS);
            q.top(q.one, q.b(10, 0, 8));
        });
        q.waitTicks(3);
        q.once("no move through glass", () -> {
            q.punch(q.one);
            permanent(q.b(7, 1, 8), Material.PACKED_ICE);
            permanent(q.b(10, 1, 8), Material.AIR);
            q.require(q.displays() == 1, "blocked placement discarded selection");
        });
        q.once("clear route transfers exactly one ice block", () -> {
            q.put(q.b(8, 1, 8), Material.AIR);
            q.punch(q.one);
            permanent(q.b(7, 1, 8), Material.AIR);
            permanent(q.b(10, 1, 8), Material.PACKED_ICE);
            q.require(q.displays() == 0, "placed block still displayed");
        });
        q.waitTicks(4);
        q.once("undo restores packed ice", () -> {
            q.slot(q.one, 8);
            q.punch(q.one);
            permanent(q.b(7, 1, 8), Material.PACKED_ICE);
            permanent(q.b(10, 1, 8), Material.AIR);
        });
        q.waitTicks(4);
        q.once("exit while previewing", () -> {
            q.slot(q.one, 7);
            q.top(q.one, q.b(7, 1, 8));
            q.punch(q.one);
            q.require(q.displays() == 1, "missing final preview");
        });
        q.once("restore the hotbar and retire the preview", () -> {
            exit("ShapeIce", 9);
            permanent(q.b(7, 1, 8), Material.PACKED_ICE);
        });
    }

    private void repressure() {
        q.group("Repressure");
        q.once("punch sends a front toward intact stone", () -> {
            q.bind("Repressure");
            q.top(q.one, q.b(7, 0, 6));
            q.put(q.b(6, 0, 6), Material.DIRT);
            q.put(q.b(8, 0, 6), Material.SAND);
            q.protect(q.b(8, 0, 7));
            q.punch(q.one);
            permanent(q.b(7, 0, 6), Material.STONE);
            q.require(q.live("Repressure") && !q.bp(q.one).isOnCooldown("Repressure Click")
                    && Stamina.remaining(q.one) == Stamina.maximum(), "click charged before arrival");
        });
        q.until("punch erodes just one cell on arrival", 8, () -> {
            if (q.live("Repressure")) return false;
            permanent(q.b(7, 0, 6), Material.GRAVEL);
            permanent(q.b(6, 0, 6), Material.DIRT);
            q.require(q.bp(q.one).isOnCooldown("Repressure Click") && !q.bp(q.one).isOnCooldown("Repressure Area"),
                    "click and area timers coupled");
            q.require(Math.abs(Stamina.maximum() - Stamina.remaining(q.one) - 6) < .001, "click cost");
            return true;
        });
        q.once("repeat punch blocked while area is ready", () -> {
            double before = Stamina.remaining(q.one);
            q.punch(q.one);
            permanent(q.b(7, 0, 6), Material.GRAVEL);
            q.require(!q.live("Repressure") && Stamina.remaining(q.one) == before, "repeat started or charged");
        });
        q.once("tap sneak sends an independent area front", () -> {
            double before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            permanent(q.b(7, 0, 6), Material.GRAVEL);
            q.require(q.live("Repressure") && !q.bp(q.one).isOnCooldown("Repressure Area")
                    && Stamina.remaining(q.one) == before, "area charged before arrival");
        });
        q.until("sneak advances gravel once and skips protected or final cells", 8, () -> {
            if (q.live("Repressure")) return false;
            for (int x = 6; x <= 8; x++) for (int z = 5; z <= 7; z++)
                permanent(q.b(x, 0, z), z == 6 && x >= 7 ? Material.SAND
                        : x == 8 && z == 7 ? Material.STONE : Material.GRAVEL);
            permanent(q.b(7, 0, 8), Material.STONE);
            q.require(!q.live("Repressure") && q.bp(q.one).isOnCooldown("Repressure Area")
                    && Math.abs(Stamina.maximum() - Stamina.remaining(q.one) - 12) < .001, "patch cost or recovery");
            return true;
        });
    }

    private void reshape() {
        q.group("Reshape");
        q.once("open on bare stone", () -> open("Reshape", false, 7));
        q.once("fertile punch without water", () -> {
            q.put(q.b(7, 0, 8), Material.DIRT);
            q.put(q.b(8, 0, 8), Material.DIRT);
            q.top(q.one, q.b(7, 0, 8));
            q.punch(q.one);
        });
        q.until("moisture changes only the selected surface", 5, () -> {
            if (!(q.b(7, 0, 8).getBlockData() instanceof Farmland soil)) return false;
            q.require(soil.getMoisture() == soil.getMaximumMoisture(), "farmland not hydrated");
            permanent(q.b(7, 0, 8), Material.FARMLAND);
            permanent(q.b(8, 0, 8), Material.DIRT);
            q.require(q.displays() > 0 && Math.abs(Stamina.maximum() - Stamina.remaining(q.one) - .75) < .001,
                    "missing growth visuals or soil cost");
            return true;
        });
        q.once("dry boost", () -> {
            q.slot(q.one, 3);
            q.top(q.one, q.b(8, 0, 8));
            q.punch(q.one);
        });
        q.waitTicks(3);
        q.once("boost needs a nearby water source", () -> {
            permanent(q.b(8, 1, 8), Material.AIR);
            q.require(!q.bp(q.one).isOnCooldown("Reshape Boost")
                    && Math.abs(Stamina.maximum() - Stamina.remaining(q.one) - .75) < .001, "dry boost charged");
            q.put(q.b(10, 0, 8), Material.WATER);
            q.punch(q.one);
        });
        q.until("moving water on the route", 5, () -> {
            var arc = q.b(9, 1, 8);
            return arc.getType() == Material.WATER && TempBlock.isTempBlock(arc);
        });
        q.until("reuse the water to grow grass", 16, () -> {
            Block sprout = q.b(8, 1, 8);
            if (sprout.getType() != Material.SHORT_GRASS) {
                if (q.elapsed == 15) q.log("BOOST_TIMEOUT live=" + q.live("Reshape")
                        + " cooldown=" + q.bp(q.one).isOnCooldown("Reshape Boost")
                        + " spent=" + (Stamina.maximum() - Stamina.remaining(q.one))
                        + " soil=" + terrain(q.b(8, 0, 8)) + " plant=" + terrain(sprout)
                        + " supported=" + Material.SHORT_GRASS.createBlockData().isSupported(sprout)
                        + " route=" + terrain(q.b(9, 1, 8)) + " source=" + terrain(q.b(10, 0, 8)));
                return false;
            }
            permanent(q.b(10, 0, 8), Material.WATER);
            permanent(q.b(9, 1, 8), Material.AIR);
            permanent(q.b(8, 1, 8), Material.SHORT_GRASS);
            q.require(q.bp(q.one).isOnCooldown("Reshape Boost"), "boost recovery missing");
            return true;
        });
        q.once("prune grass without disturbing its soil", () -> {
            q.slot(q.one, 5);
            q.aim(q.one, q.at(8.5, .97, 8.5));
            q.punch(q.one);
        });
        q.until("growth removed", 5, () -> q.b(8, 1, 8).getType().isAir());
        q.once("exit leaves soil and water intact", () -> {
            exit("Reshape", 7);
            permanent(q.b(8, 0, 8), Material.DIRT);
            permanent(q.b(8, 1, 8), Material.AIR);
            permanent(q.b(10, 0, 8), Material.WATER);
        });
    }

    private void gardenModes() {
        q.group("Reshape Path");
        q.once("stationary feet and a punch leave soil alone", () -> {
            for (int x = 7; x <= 9; x++) q.put(q.b(x, 0, 4), Material.DIRT);
            open("Reshape", true, 7);
            q.slot(q.one, 2);
            q.punch(q.one);
        });
        q.until("ready for a grounded step", 12, () -> q.one.isOnGround());
        q.once("request one eastward step", () -> {
            permanent(q.b(7, 0, 4), Material.DIRT);
            q.log("PATH_STEP");
        });
        q.until("only the traversed cell becomes a path", 18, () -> {
            q.active("Reshape");
            if (q.one.getLocation().getBlockX() != 8 || q.b(8, 0, 4).getType() != Material.DIRT_PATH) return false;
            permanent(q.b(7, 0, 4), Material.DIRT);
            permanent(q.b(8, 0, 4), Material.DIRT_PATH);
            permanent(q.b(9, 0, 4), Material.DIRT);
            return true;
        });
        q.once("teleport onto adjacent dirt", () -> q.face(q.one, q.at(9.5, 1, 4.5), null));
        q.waitTicks(2);
        q.once("teleports do not count as walking", () -> {
            permanent(q.b(9, 0, 4), Material.DIRT);
            exit("Reshape", 7);
        });

        q.group("Reshape Regrow");
        q.once("hold on exposed ground beside a protected cell", () -> {
            q.edit("Abilities.Water.Reshape.ExpansionInterval", 2);
            for (int x = 5; x <= 8; x++) q.put(q.b(x, 0, 8), Material.COARSE_DIRT);
            q.protect(q.b(8, 0, 8));
            open("Reshape", false, 7);
            q.slot(q.one, 4);
            q.top(q.one, q.b(7, 0, 8));
            q.sneak(q.one, true);
        });
        q.until("regrow spreads to the unprotected neighbor", 10, () -> {
            if (q.b(6, 0, 8).getType() != Material.GRASS_BLOCK) return false;
            q.sneak(q.one, false);
            permanent(q.b(6, 0, 8), Material.GRASS_BLOCK);
            permanent(q.b(7, 0, 8), Material.GRASS_BLOCK);
            permanent(q.b(8, 0, 8), Material.COARSE_DIRT);
            q.require(q.bp(q.one).isOnCooldown("Reshape Regrow Spread")
                    && Math.abs(Stamina.maximum() - Stamina.remaining(q.one) - 1.5) < .001, "spread debit or timer");
            return true;
        });
        q.waitTicks(4);
        q.once("release stops further rings", () -> {
            permanent(q.b(5, 0, 8), Material.COARSE_DIRT);
            exit("Reshape", 7);
        });

        q.group("Reshape Bloom");
        q.once("aim at an existing poppy", () -> {
            open("Reshape", false, 7);
            q.slot(q.one, 6);
            for (int x : new int[]{5, 7, 8}) q.put(q.b(x, 0, 8), Material.GRASS_BLOCK);
            q.put(q.b(10, 0, 8), Material.WATER);
            Block flower = q.b(7, 1, 8);
            q.put(flower, Material.POPPY);
            q.aim(q.one, flower.getBoundingBox().getCenter().toLocation(q.world));
            q.require(flower.equals(BlockSource.aimed(q.one, 12)), "flower aim missed");
            q.punch(q.one);
        });
        q.until("one watered bloom preserves the original and the source", 23, () -> {
            if (q.b(8, 1, 8).getType() != Material.POPPY) return false;
            permanent(q.b(7, 1, 8), Material.POPPY);
            permanent(q.b(8, 1, 8), Material.POPPY);
            permanent(q.b(5, 1, 8), Material.AIR);
            permanent(q.b(10, 0, 8), Material.WATER);
            q.require(q.bp(q.one).isOnCooldown("Reshape Bloom"), "bloom recovery missing");
            return true;
        });
        q.once("retire growth displays", () -> exit("Reshape", 7));
    }
}
