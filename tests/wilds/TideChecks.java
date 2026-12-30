package checks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Cod;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Item;
import org.bukkit.entity.boat.OakBoat;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.WaterAbility;
import com.projectsevenhavens.ability.util.PassiveManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.util.WaterIntake;
import com.projectsevenhavens.waterbending.util.WaterReturn;

/** Real gestures in the disposable arena, with the original hull, catch and parcel tracked by identity. */
final class TideChecks {
    private final WildsCheck q;
    private final Set<Block> turf = new HashSet<>();
    private Boat boat;
    private Cod fish;
    private Item parcel;
    private Cow nearMiss;
    private double before, health;

    private TideChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var tide = new TideChecks(q);
        tide.skiff();
        tide.swimming();
        tide.whirlpool();
        tide.stream();
        tide.interruptedParcel();
        tide.parcel(false);
        tide.parcel(true);
        tide.parcelTurf();
        tide.fishing();
        tide.affinity();
        tide.channel(false);
        tide.channel(true);
        tide.cancelledChannel();
        tide.whip();
    }

    private void pool(int z, int radius, int depth) {
        for (int y = 1 - depth; y <= 0; y++)
            for (int x = 7 - radius; x <= 7 + radius; x++)
                for (int row = z - radius; row <= z + radius; row++)
                    q.put(q.b(x, y, row), Material.WATER);
    }

    private void surface(int z) {
        q.aim(q.one, q.at(7.5, .89, z + .5));
        q.require(q.b(7, 0, z).equals(BlockSource.aimed(q.one, 15)), "missed water at z=" + z);
    }

    private void south() { q.aim(q.one, q.one.getEyeLocation().add(0, 0, 10)); }

    private void source(String name, int z) {
        q.require(q.active(name) instanceof WaterAbility cast && q.b(7, 0, z).equals(cast.getSourceBlock()),
                name + " did not use the aimed block");
    }

    private void paid(String name, int cost) {
        double spent = before - Stamina.remaining(q.one);
        q.require(Math.abs(spent - cost) < .001, name + " spent " + spent + ", expected " + cost);
    }

    private boolean restored(Block cell) {
        return cell.getType().isAir() && !TempBlock.owns(cell) && !TempBlock.hasRecoveryRecord(cell);
    }

    private boolean onlyEffectDisplays() {
        return q.displays() > 0 && q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .noneMatch(d -> d.isValid() && d.getScoreboardTags().contains("psh_water_intake"));
    }

    // Both marking turf and paying for a patch show one private SourceFocus pair.
    private boolean turfCue(Block source) {
        return q.displays() == 2 && q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(d -> d.isValid() && !d.isVisibleByDefault() && !d.isPersistent()
                        && d.getLocation().getBlock().equals(source) && d.getBlock().getMaterial() == Material.MOSS_BLOCK)
                .count() == 2;
    }

    private void directLift(String name, int z) {
        Block cell = q.b(7, 1, z);
        TempBlock lease = TempBlock.get(cell);
        Block source = q.b(7, 0, z);
        q.require(source.getType() == Material.DIRT ? turfCue(source) : q.displays() == 0,
                name + " unexpected lift displays=" + q.displays());
        q.require(cell.getType() == Material.WATER && lease != null
                && lease.isExposed() && lease.getAbility().orElse(null) == q.active(name),
                name + " did not lift water directly above the source");
    }

    // Sample one point a tick, but age the physical wake only when the head enters a new cell.
    private final class Draw {
        private final List<Block> cells = new ArrayList<>();
        private Location last;
        private Block bottleOrigin;

        // The sneak only selects the item. Water starts travelling on a later progress tick.
        void beginParcel(Block aboveSource) {
            var cast = q.active("TideParcel");
            freeParcel();
            last = cast.getLocation().clone();
            if (aboveSource == null) {
                bottleOrigin = last.getBlock();
                q.require(last.distance(q.one.getEyeLocation()) < .8, "bottle draw did not start at the hand");
            } else q.require(last.getBlock().equals(aboveSource), "intake did not start over the selected source");
            q.require(WaterIntake.head(cast) == null && !cast.isCollidable() && !cast.consumesSustainedStamina()
                    && restored(last.getBlock()), "parcel started moving or charging on selection");
        }

        boolean parcelMoving() {
            freeParcel();
            if (cells.isEmpty() && WaterIntake.head(q.active("TideParcel")) == null) return false;
            pending("TideParcel");
            return true;
        }

        void pending(String name) {
            var cast = q.active(name);
            paid("gathering " + name, 0);
            q.require(!cast.isCollidable() && !cast.consumesSustainedStamina() && !q.bp(q.one).isOnCooldown(name)
                    && q.displays() == 0, name + " armed, started recovery or used a display during collection");
            Location head = WaterIntake.head(cast);
            q.require(head != null, name + " has no moving water");
            if (last != null) q.require(last.distance(head) <= .501, name + " jumped " + last.distance(head));
            last = head.clone();
            Block tip = head.getBlock();
            if (cells.isEmpty() || !cells.getLast().equals(tip)) cells.add(tip);
            for (int i = 0; i < cells.size(); i++) {
                Block cell = cells.get(cells.size() - i - 1);
                // WaterIntake never places a layer inside its origin, including the bottle hand.
                if (i > 2 || cell.equals(bottleOrigin)) {
                    q.require(restored(cell), name + " stranded water at " + cell);
                    continue;
                }
                TempBlock lease = TempBlock.get(cell);
                int expected = i == 0 ? 0 : 8 - i;
                q.require(cell.getType() == Material.WATER && cell.getBlockData() instanceof Levelled level
                        && level.getLevel() == expected && lease != null && lease.isExposed()
                        && lease.getAbility().orElse(null) == cast && !WaterAbility.isSource(q.one, cell),
                        name + " expected owned level " + expected + " at " + cell);
            }
        }

        void released() {
            q.require(!cells.isEmpty() && cells.stream().allMatch(TideChecks.this::restored),
                    "gathering water or its recovery record survived release");
        }
    }

    private void skiff() {
        q.group("CurrentSkiff");
        q.once("seat the driver and passenger in the same boat", () -> {
            q.bind("CurrentSkiff");
            q.bind(q.two, "CurrentSkiff", 1);
            pool(9, 3, 2);
            boat = q.spawn(q.at(7.5, .55, 8.5), OakBoat.class);
            q.face(q.one, q.at(7.5, 1, 8.5), null);
            q.face(q.two, q.at(7.5, 1, 8), null);
            q.require(boat.addPassenger(q.one) && boat.addPassenger(q.two), "could not mount both riders");
        });
        q.until("hull floating over clear water", 6, () -> boat.isInWater());
        q.once("passenger cannot drive", () -> {
            double passenger = Stamina.remaining(q.two);
            q.jump(q.two, true);
            q.jump(q.two, false);
            q.require(!q.live(q.two, "CurrentSkiff") && Stamina.remaining(q.two) == passenger
                    && Math.abs(boat.getVelocity().getZ()) < .01,
                    "passenger drove or paid for a current");
        });
        q.once("a vetoed first impulse costs the driver nothing", () -> {
            before = Stamina.remaining(q.one);
            q.vetoVelocity(true);
            q.jump(q.one, true);
            q.jump(q.one, false);
            q.vetoVelocity(false);
            paid("vetoed CurrentSkiff", 0);
            q.require(!q.live("CurrentSkiff") && !q.bp(q.one).isOnCooldown("CurrentSkiff")
                    && boat.getVelocity().setY(0).lengthSquared() < .0001, "vetoed skiff still drove");
        });
        q.once("jump propels the occupied hull", () -> {
            before = Stamina.remaining(q.one);
            q.jump(q.one, true);
            q.active("CurrentSkiff");
            paid("CurrentSkiff", 15);
            q.require(boat.getVelocity().getZ() > .4 && boat.getPassengers().equals(List.of(q.one, q.two)),
                    "wrong boat impulse or riders " + boat.getVelocity());
        });
        q.once("release jump without dismounting", () -> q.jump(q.one, false));
        q.once("second jump brakes without ejecting", () -> {
            q.jump(q.one, true);
            q.jump(q.one, false);
            q.require(!q.live("CurrentSkiff") && q.bp(q.one).isOnCooldown("CurrentSkiff")
                    && boat.getVelocity().setY(0).lengthSquared() < .0001
                    && boat.getPassengers().equals(List.of(q.one, q.two)), "failed to brake or lost a rider");
            q.two.leaveVehicle();
            q.one.leaveVehicle();
            q.require(PhysicalObjects.free(boat), "skiff still reserved after stopping");
        });
    }

    private void swimming() {
        q.group("Hydrojet");
        q.once("enter the pool without swimming", () -> {
            pool(8, 2, 3);
            PassiveManager.registerPassives(q.one);
            q.face(q.one, q.at(7.5, -1, 8.5), null);
        });
        q.until("submerged", 6, () -> q.one.isInWater());
        q.once("only a swimmer receives grace", () -> {
            q.active("Hydrojet");
            q.require(!q.one.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE), "grace while standing");
            q.one.setSprinting(true);
            q.one.setSwimming(true);
        });
        q.until("native grace without a horizontal shove", 5, () -> {
            var grace = q.one.getPotionEffect(PotionEffectType.DOLPHINS_GRACE);
            if (grace == null) return false;
            q.require(grace.getAmplifier() == 8 && q.one.getVelocity().setY(0).lengthSquared() < .0001,
                    "wrong grace or extra thrust " + q.one.getVelocity());
            q.one.setSprinting(false);
            q.one.setSwimming(false);
            q.face(q.one, q.at(7.5, 1, 4.5), null);
            return true;
        });
        q.until("remove owned grace on exit", 4, () -> !q.one.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE));
    }

    private void whirlpool() {
        q.group("Whirlpool");
        q.once("hold PhaseChange on the bank", () -> {
            q.bind("PhaseChange");
            q.bp(q.one).getAbilities().put(2, "Torrent");
            pool(12, 4, 4);
            q.face(q.two, q.at(9.5, -.2, 12.5), null);
            q.sneak(q.one, true);
        });
        q.once("first Torrent punch selects the deep column", () -> {
            q.slot(q.one, 2);
            surface(12);
            q.punch(q.one);
            source("Torrent", 12);
            q.require(!q.live("Whirlpool"), "recipe completed one gesture early");
        });
        q.once("second Torrent punch commits one whirlpool", () -> {
            surface(12);
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            source("Whirlpool", 12);
            paid("Whirlpool", 24);
            q.require(!q.live("Torrent") && q.bp(q.one).isOnCooldown("Whirlpool"), "precursor or cooldown");
        });
        q.until("visible current pulls a swimmer inward and down", 6, () -> {
            q.active("Whirlpool");
            var motion = q.two.getVelocity();
            if (motion.getX() >= -.06 || motion.getY() >= -.08) return false;
            q.require(onlyEffectDisplays() && q.two.getHealth() == 20, "missing crests or direct damage");
            q.put(q.b(7, -1, 12), Material.STONE);
            return true;
        });
        q.until("shallow water ends the current and clears the crests", 4,
                () -> !q.live("Whirlpool") && q.displays() == 0 && q.b(7, 0, 12).getType() == Material.WATER);
    }

    private void stream() {
        q.group("Stream");
        Set<Block> observed = new HashSet<>();
        Draw interrupted = new Draw(), draw = new Draw();
        q.once("deny a held punch without permission", () -> {
            q.bind("Stream");
            q.bp(q.one).getAbilities().put(2, "AirBlast");
            pool(11, 1, 1);
            q.permission(q.one, "bending.ability.Stream", false);
            q.sneak(q.one, true);
            surface(11);
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            q.require(!q.live("Stream") && !q.bp(q.one).isOnCooldown("Stream"), "denied Stream started");
            q.require(q.displays() == 0 && restored(q.b(7, 1, 11)) && q.b(7, 0, 11).getType() == Material.WATER
                    && !TempBlock.owns(q.b(7, 0, 11)), "denied Stream animated or replaced its source");
            paid("denied Stream", 0);
        });
        q.once("begin an unpaid pickup", () -> {
            q.require(q.displays() == 0 && restored(q.b(7, 1, 11)), "late trail from the denied Stream");
            q.permission(q.one, "bending.ability.Stream", true);
            surface(11);
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            source("Stream", 11);
            interrupted.pending("Stream");
            south();
        });
        q.once("release before the hand receives the water", () -> {
            interrupted.pending("Stream");
            q.sneak(q.one, false);
        });
        q.until("an early release cancels without firing or charging", 2, () -> {
            if (q.live("Stream")) return false;
            interrupted.released();
            paid("interrupted Stream", 0);
            q.require(!q.bp(q.one).isOnCooldown("Stream") && q.displays() == 0, "early Stream cooldown or trail");
            return true;
        });
        q.once("draw again from the pool while holding sneak", () -> {
            surface(11);
            q.sneak(q.one, true);
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            source("Stream", 11);
            draw.pending("Stream");
            q.require(draw.cells.getFirst().equals(q.b(7, 1, 11)), "Stream did not lift from the selected pool");
            south();
        });
        q.until("a three-cell wake reaches the hand and arms exactly one head", 14, () -> {
            var cast = q.active("Stream");
            if (!cast.isCollidable()) {
                draw.pending("Stream");
                q.require(cast.getLocations().isEmpty(), "gathering Stream exposed a hitbox");
                return false;
            }
            paid("Stream", 16);
            q.require(draw.cells.size() >= 3 && q.elapsed + 1 >= 7 && cast.getLocation().getZ() <= 7.7
                    && WaterIntake.head(cast) == null && q.displays() == 0, "missing wake or premature launch");
            q.require(cast.getLocations().size() == 1, "trail created extra hitboxes");
            Block tip = cast.getLocations().getFirst().getBlock();
            q.require(TempBlock.owns(tip) && tip.getType() == Material.WATER
                    && TempBlock.get(tip).getAbility().orElse(null) == cast, "missing held water");
            observed.add(tip);
            q.sneak(q.one, false);
            return true;
        });
        q.until("release sends the head forward", 10, () -> {
            var tip = q.active("Stream").getLocation();
            observed.add(tip.getBlock());
            if (tip.getZ() < 12) return false;
            q.require(tip.getBlock().getType() == Material.WATER, "invisible outbound head");
            q.sneak(q.one, true);
            return true;
        });
        q.until("recall then release every layer on slot change", 12, () -> {
            var tip = q.active("Stream").getLocation();
            if (tip.getZ() > 7.7) return false;
            q.require(tip.getBlock().getType() == Material.WATER, "invisible returning head");
            q.slot(q.one, 2);
            draw.released();
            q.require(!q.live("Stream") && q.displays() == 0 && q.bp(q.one).isOnCooldown("Stream")
                    && observed.stream().allMatch(this::restored)
                    && q.b(7, 0, 11).getType() == Material.WATER, "stream survived slot change or damaged pool");
            return true;
        });
    }

    private void lawn(int radius, int firstZ, int lastZ) {
        turf.clear();
        for (int x = 7 - radius; x <= 7 + radius; x++) for (int z = firstZ; z <= lastZ; z++) {
            Block cell = q.b(x, 0, z);
            q.put(cell, Material.GRASS_BLOCK);
            turf.add(cell);
        }
    }

    private void dropParcel(boolean onGrass) {
        if (onGrass) lawn(1, 9, 10);
        parcel = q.remember(q.world.dropItem(q.at(7.5, onGrass ? 1.01 : 1.6, 9.5), new ItemStack(Material.EMERALD, 3)));
        parcel.setPickupDelay(100);
        parcel.setVelocity(new Vector());
    }

    private void aimOverTurf() {
        q.aim(q.one, parcel.getLocation().add(0, .15, 0));
        Block behind = BlockSource.aimed(q.one, 8);
        q.require(behind != null && behind.getType() == Material.GRASS_BLOCK && WaterAbility.isSource(q.one, behind),
                "item ray must also hit eligible unselected turf");
    }

    private void driedTurf(int expected) {
        int dried = 0;
        for (Block cell : turf) {
            Material type = cell.getType();
            if (type == Material.DIRT) dried++;
            else q.require(type == Material.GRASS_BLOCK, "unexpected turf replacement " + type);
        }
        q.require(dried == expected, "dried " + dried + " turf cells, expected " + expected);
    }

    private void freeParcel() {
        paid("uncollected TideParcel", 0);
        q.require(parcel.isValid() && parcel.hasGravity() && PhysicalObjects.free(parcel)
                && parcel.getItemStack().equals(new ItemStack(Material.EMERALD, 3))
                && !q.bp(q.one).isOnCooldown("TideParcel") && q.displays() == 0,
                "reserved, suspended or charged for a drop before the water reached it");
    }

    private void interruptedParcel() {
        q.group("TideParcel interruption");
        Draw draw = new Draw(), lost = new Draw();
        q.once("start two blocks from the loose item", () -> {
            q.bind("TideParcel");
            q.edit("Abilities.Water.TideParcel.Cooldown", 2000);
            q.put(q.b(7, 0, 7), Material.WATER);
            dropParcel(false);
            q.aim(q.one, parcel.getLocation().add(0, .24, 0));
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            source("TideParcel", 7);
            draw.beginParcel(q.b(7, 1, 7));
        });
        q.until("a punch cannot launch a loose drop", 3, () -> {
            if (!draw.parcelMoving()) return false;
            q.punch(q.one);
            freeParcel();
            q.require(q.live("TideParcel") && parcel.getVelocity().setY(0).lengthSquared() < .0001,
                    "early punch moved the drop or cancelled collection");
            return true;
        });
        q.once("release clears the water without claiming the drop", () -> {
            draw.pending("TideParcel");
            q.sneak(q.one, false);
            freeParcel();
            draw.released();
            q.require(!q.live("TideParcel") && q.b(7, 0, 7).getType() == Material.WATER, "stranded parcel or pool");
        });
        q.once("start the next collection", () -> {
            q.aim(q.one, parcel.getLocation().add(0, .15, 0));
            q.sneak(q.one, true);
            source("TideParcel", 7);
            lost.beginParcel(q.b(7, 1, 7));
        });
        q.until("the original drop disappears in transit", 3, () -> {
            if (!lost.parcelMoving()) return false;
            parcel.remove();
            return true;
        });
        q.until("lost drop cancels without a copy or payment", 3, () -> {
            if (q.live("TideParcel")) return false;
            lost.released();
            paid("lost TideParcel", 0);
            q.require(!q.bp(q.one).isOnCooldown("TideParcel") && !parcel.isValid() && q.displays() == 0
                    && q.world.getNearbyEntities(q.at(7.5, 2, 8), 4, 4, 6, Item.class::isInstance).isEmpty(),
                    "lost drop replaced or started recovery");
            return true;
        });
    }

    private void parcelTurf() {
        q.group("TideParcel turf selection");
        Draw draw = new Draw();
        q.once("aiming at a loose item cannot select the lawn underneath", () -> {
            q.bind("TideParcel");
            // The default cooldown is zero. Use a visible timer to catch premature recovery.
            q.edit("Abilities.Water.TideParcel.Cooldown", 2000);
            dropParcel(true);
            aimOverTurf();
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            paid("unselected TideParcel", 0);
            q.require(!q.live("TideParcel") && q.displays() == 0 && !q.bp(q.one).isOnCooldown("TideParcel")
                    && parcel.hasGravity() && PhysicalObjects.free(parcel), "unmarked turf funded the hold");
            driedTurf(0);
        });
        q.once("release the refused hold", () -> q.sneak(q.one, false));
        q.once("tap an adjacent grass cell away from the item", () -> {
            q.top(q.one, q.b(6, 0, 9));
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            paid("mark TideParcel", 0);
            q.require(!q.live("TideParcel") && turfCue(q.b(6, 0, 9)) && restored(q.b(6, 1, 9))
                    && !q.bp(q.one).isOnCooldown("TideParcel") && parcel.hasGravity() && PhysicalObjects.free(parcel),
                    "expected only a private turf marker and a free drop");
            driedTurf(0);
        });
        q.once("release the mark", () -> q.sneak(q.one, false));
        q.once("hold the item with the marked finite source", () -> {
            aimOverTurf();
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.require(q.active("TideParcel") instanceof WaterAbility cast
                    && q.b(6, 0, 9).equals(cast.getSourceBlock()), "hold did not use the deliberate grass selection");
            draw.beginParcel(q.b(6, 1, 9));
            driedTurf(0);
        });
        q.until("only arrival dries the marked turf and reserves the drop", 5, () -> {
            var cast = q.active("TideParcel");
            if (parcel.hasGravity()) {
                draw.parcelMoving();
                driedTurf(0);
                return false;
            }
            draw.released();
            q.require(WaterIntake.head(cast) == null && !PhysicalObjects.free(parcel) && q.bp(q.one).isOnCooldown("TideParcel"),
                    "marked parcel did not reserve the item and start recovery together");
            paid("marked TideParcel", 60);
            q.require(q.b(6, 0, 9).getType() == Material.DIRT && turfCue(q.b(6, 0, 9)), "missing marked turf extraction");
            driedTurf(2);
            return true;
        });
        q.once("release the original drop", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("TideParcel") && parcel.isValid() && parcel.hasGravity() && PhysicalObjects.free(parcel)
                    && parcel.getItemStack().equals(new ItemStack(Material.EMERALD, 3)), "lost marked parcel");
        });
        q.until("the drying cue expires", 8, () -> q.displays() == 0);
    }

    private void fullBottle() {
        q.require(WaterReturn.firstWaterBottle(q.one.getInventory()) == 6
                && !q.one.getInventory().contains(Material.GLASS_BOTTLE)
                && q.one.getInventory().all(Material.POTION).size() == 1, "expected the original full bottle");
        driedTurf(0);
    }

    private void parcel(boolean bottle) {
        q.group(bottle ? "TideParcel bottle" : "TideParcel");
        Draw draw = new Draw();
        q.once("sneak on the original stack", () -> {
            q.bind("TideParcel");
            if (bottle) q.one.getInventory().setItem(6, WaterReturn.waterBottleItem());
            else pool(9, 1, 1);
            dropParcel(bottle);
            if (bottle) aimOverTurf();
            else q.aim(q.one, parcel.getLocation().add(0, .24, 0));
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            if (bottle) fullBottle();
            else source("TideParcel", 9);
            draw.beginParcel(bottle ? null : q.b(7, 1, 9));
            south();
        });
        q.until("water reaches the drop before payment", bottle ? 14 : 4, () -> {
            var cast = q.active("TideParcel");
            if (parcel.hasGravity()) {
                draw.parcelMoving();
                if (bottle) fullBottle();
                return false;
            }
            draw.released();
            q.require(WaterIntake.head(cast) == null && q.displays() == 0 && !PhysicalObjects.free(parcel), "drop not reserved on arrival");
            paid("TideParcel", 60);
            if (bottle) {
                q.require(q.elapsed + 1 >= 10 && draw.cells.size() >= 5, "five-block bottle draw skipped travel");
                q.require(q.one.getInventory().contains(Material.GLASS_BOTTLE) && !WaterReturn.hasWaterBottle(q.one),
                        "did not borrow bottle water");
                driedTurf(0);
            } else q.require(draw.cells.getFirst().equals(q.b(7, 1, 9)), "water did not lift over the selected pool");
            return true;
        });
        q.until("guide the drop back toward the hand", 18, () -> {
            var cast = q.active("TideParcel");
            q.require(q.displays() == 0 && WaterIntake.head(cast) == null, "terrain trail during steering");
            q.require(parcel.isValid() && !parcel.hasGravity(), "lost item in flight");
            return parcel.getLocation().getZ() < 9 && parcel.getLocation().getY() > q.floor + 1.7;
        });
        q.once(bottle ? "drop and refill the same bottle" : "launch the drop with a punch", () -> {
            if (bottle) q.sneak(q.one, false);
            else q.punch(q.one);
            q.require(!q.live("TideParcel") && q.displays() == 0 && PhysicalObjects.free(parcel) && parcel.hasGravity()
                    && parcel.getItemStack().equals(new ItemStack(Material.EMERALD, 3))
                    && q.world.getNearbyEntities(q.at(7.5, 2, 8), 4, 4, 6, e -> e instanceof Item item
                    && item.getItemStack().getType() == Material.EMERALD).size() == 1, "parcel lost, duplicated or suspended");
            if (bottle) fullBottle();
            else q.require(parcel.getVelocity().getZ() > .5 && q.b(7, 0, 9).getType() == Material.WATER,
                    "parcel was not launched or spent the pool");
        });
    }

    private void fishing() {
        q.group("Fishing");
        q.once("stock the still pool with a live wild cod", () -> {
            q.bind("Fishing");
            pool(6, 1, 2);
            fish = q.spawn(q.at(7.5, .28, 6.5), Cod.class);
            // Spigot only exposes the native bucket provenance on a serializable entity.
            fish.setPersistent(true);
            fish.setRemoveWhenFarAway(true);
            health = fish.getHealth();
        });
        q.until("fish swimming in the selected pool", 5, () -> fish.isInWater());
        q.once("hold a wake on still water", () -> {
            surface(6);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            source("Fishing", 6);
            paid("uncommitted Fishing", 0);
        });
        q.until("punch lifts the live fish without a melee hit", 4, () -> {
            q.active("Fishing");
            if (Stamina.remaining(q.one) == before) return false;
            paid("Fishing", 12);
            q.require(fish.hasAI() && fish.isAware() && fish.isInWater() && fish.getRemoveWhenFarAway(),
                    "cod must be free and wild");
            fish.damage(1, q.one);
            var impulse = fish.getVelocity();
            q.require(fish.isValid() && fish.getHealth() == health && impulse.getY() > .32 && impulse.getZ() < -.1,
                    "catch injured or not lifted toward caster, health=" + fish.getHealth() + " impulse=" + impulse);
            return true;
        });
        q.until("one intact catch with no loot copy", 4, () -> {
            if (q.live("Fishing")) return false;
            q.require(q.bp(q.one).isOnCooldown("Fishing") && fish.isValid() && fish.getHealth() == health
                    && q.world.getNearbyEntities(q.at(7.5, 1, 6.5), 4, 3, 4, Item.class::isInstance).isEmpty(),
                    "lost the live fish, dropped extra loot or skipped recovery");
            return true;
        });
    }

    private void affinity() {
        q.group("WaterAffinity");
        q.once("stand in water above five hearts", () -> {
            q.edit("Abilities.Water.Passive.WaterAffinity.PulseInterval", 2);
            pool(8, 1, 2);
            q.one.setHealth(11);
            PassiveManager.registerPassives(q.one);
            q.face(q.one, q.at(7.5, .1, 8.5), null);
        });
        q.until("feet in water", 6, () -> q.one.isInWater());
        q.waitTicks(3);
        q.once("no pulse above threshold", () -> {
            q.active("WaterAffinity");
            q.require(!q.one.hasPotionEffect(PotionEffectType.REGENERATION), "early regeneration");
            q.one.setHealth(10);
        });
        q.until("finite regeneration at five hearts", 6, () -> {
            var heal = q.one.getPotionEffect(PotionEffectType.REGENERATION);
            if (heal == null) return false;
            q.require(!heal.isInfinite() && heal.getAmplifier() == 0 && heal.getDuration() <= 50, "wrong pulse");
            q.one.setHealth(7);
            q.one.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 2));
            return true;
        });
        q.waitTicks(3);
        q.once("preserve an existing regeneration timer", () -> {
            var heal = q.one.getPotionEffect(PotionEffectType.REGENERATION);
            q.require(heal != null && heal.getAmplifier() == 2 && heal.getDuration() > 90 && heal.getDuration() < 100,
                    "replaced or refreshed existing regeneration");
        });
    }

    private void channelPrefix(String group, boolean reservoir) {
        q.group(group);
        q.once("tap WaterManipulation", () -> {
            q.bind("WaterManipulation");
            q.bp(q.one).getAbilities().put(2, "Torrent");
            q.edit("Abilities.Water.WaterControl.Range", 12);
            q.edit("Abilities.Water.WaterControl.MinRange", 5);
            q.edit("Abilities.Water.WaterControl.FullMoon", false);
            q.edit("Abilities.Water.WaterControl.MeltDelay", 8);
            if (reservoir) pool(9, 1, 1);
            else lawn(2, 7, 11);
            q.sneak(q.one, true);
        });
        q.once("release WaterManipulation", () -> q.sneak(q.one, false));
        q.once("tap Torrent", () -> {
            q.slot(q.one, 2);
            q.sneak(q.one, true);
        });
        q.once("release Torrent", () -> q.sneak(q.one, false));
        q.once("hold Torrent", () -> q.sneak(q.one, true));
    }

    private void cancelledChannel() {
        channelPrefix("WaterControl cancelled release", false);
        q.once("late veto on the final release leaves the entire draw unspent", () -> {
            q.slot(q.one, 1);
            q.top(q.one, q.b(7, 0, 9));
            q.require(q.one.isSneaking() && !q.live("WaterControl"), "expected a pending release");
            before = Stamina.remaining(q.one);
            var release = new PlayerToggleSneakEvent(q.one, false);
            Listener veto = new Listener() {};
            Bukkit.getPluginManager().registerEvent(PlayerToggleSneakEvent.class, veto, EventPriority.HIGHEST,
                    (listener, event) -> { if (event == release) release.setCancelled(true); }, q, true);
            try {
                Bukkit.getPluginManager().callEvent(release);
            } finally {
                HandlerList.unregisterAll(veto);
            }
            q.require(release.isCancelled() && q.one.isSneaking() && !q.live("WaterControl") && q.displays() == 0
                    && restored(q.b(7, 1, 9))
                    && !q.bp(q.one).isOnCooldown("WaterControl"), "cancelled release committed a river or cooldown");
            paid("vetoed WaterControl", 0);
            driedTurf(0);
        });
        q.once("accept one release without replaying the recipe", () -> {
            q.require(!q.live("WaterControl") && q.displays() == 0 && restored(q.b(7, 1, 9)) && !q.bp(q.one).isOnCooldown("WaterControl"),
                    "vetoed release started late");
            driedTurf(0);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, false);
            source("WaterControl", 9);
            paid("accepted WaterControl", 30);
            directLift("WaterControl", 9);
            driedTurf(24);
            south();
        });
        q.until("the paid draw becomes a physical river after drying", 18, () -> {
            var cells = q.active("WaterControl").getLocations();
            return cells.stream().anyMatch(at -> TempBlock.owns(at.getBlock()) && at.getBlock().getType() == Material.WATER);
        });
    }

    private void channel(boolean interrupt) {
        channelPrefix(interrupt ? "WaterControl interruption" : "WaterControl", true);
        Set<Block> channel = new HashSet<>();
        q.once("release on WaterManipulation at a reservoir", () -> {
            q.require(!q.live("WaterControl"), "incomplete combo started");
            q.slot(q.one, 1);
            surface(9);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, false);
            source("WaterControl", 9);
            paid("WaterControl", 30);
            directLift("WaterControl", 9);
            south();
            q.face(q.two, q.at(7.5, 1, 12.5), null);
        });
        q.until("moving channel carries the swimmer forward", 8, () -> {
            var flow = q.active("WaterControl");
            flow.getLocations().forEach(p -> channel.add(p.getBlock()));
            if (q.two.getVelocity().getZ() <= .1) return false;
            q.require(channel.size() > 1 && channel.stream().allMatch(b -> b.getType() == Material.WATER
                    && TempBlock.owns(b)), "expected physical current");
            return true;
        });
        if (interrupt) {
            q.once("actual damage drops control", () -> {
                q.active("WaterControl").getLocations().forEach(p -> channel.add(p.getBlock()));
                q.one.damage(1);
                q.require(q.one.getHealth() < 20 && !q.live("WaterControl")
                        && q.bp(q.one).isOnCooldown("WaterControl"), "uninterrupted after damage");
            });
        } else {
            q.until("reach the far bank then recall", 12, () -> {
                var flow = q.active("WaterControl");
                flow.getLocations().forEach(p -> channel.add(p.getBlock()));
                if (flow.getLocation().getZ() < 15.5) return false;
                q.sneak(q.one, true);
                return true;
            });
            q.until("freeze the recalled channel but spare its rider", 14, () -> {
                var flow = q.active("WaterControl");
                flow.getLocations().forEach(p -> channel.add(p.getBlock()));
                if (flow.getLocation().getZ() > 10.5) return false;
                q.sneak(q.one, false);
                q.punch(q.one);
                var frozen = flow.getLocations();
                q.require(!frozen.isEmpty() && q.bp(q.one).isOnCooldown("WaterControl")
                        && frozen.stream().allMatch(p -> p.getBlock().getType() == Material.ICE
                        && !q.two.getBoundingBox().overlaps(org.bukkit.util.BoundingBox.of(p.getBlock()))),
                        "missing ice or trapped a rider");
                frozen.forEach(p -> channel.add(p.getBlock()));
                return true;
            });
        }
        q.until("release all observed channel cells", 18, () -> !q.live("WaterControl")
                && channel.stream().allMatch(b -> !TempBlock.owns(b) && !TempBlock.hasRecoveryRecord(b)
                && (b.getY() > q.floor ? b.getType().isAir() : b.getType() == Material.WATER))
                && q.b(7, 0, 9).getType() == Material.WATER);
    }

    private void whip() {
        q.group("Whip");
        q.once("veto ice draw before spending", () -> {
            q.bind("Whip");
            q.put(q.b(7, 0, 8), Material.ICE);
            q.sneak(q.one, true);
            q.top(q.one, q.b(7, 0, 8));
            before = Stamina.remaining(q.one);
            q.veto("Whip");
            q.punch(q.one);
            q.veto(null);
            paid("vetoed Whip", 0);
            q.require(!q.live("Whip") && q.displays() == 0 && restored(q.b(7, 1, 8)) && !q.bp(q.one).isOnCooldown("Whip")
                    && q.b(7, 0, 8).getType() == Material.ICE && !TempBlock.owns(q.b(7, 0, 8)),
                    "veto animated a draw or consumed source or cooldown");
        });
        q.once("hold and punch ice, then sweep south", () -> {
            q.require(q.displays() == 0 && restored(q.b(7, 1, 8)), "late trail from the vetoed Whip");
            q.top(q.one, q.b(7, 0, 8));
            before = Stamina.remaining(q.one);
            q.punch(q.one);
            source("Whip", 8);
            paid("Whip", 12);
            directLift("Whip", 8);
            south();
            q.face(q.two, q.at(7.5, 1, 12.5), null);
            nearMiss = q.spawn(q.at(8.6, 1, 12.5), Cow.class);
            nearMiss.setAI(false);
            health = nearMiss.getHealth();
        });
        q.until("physical ice head hits only the overlapping body", 12, () -> {
            var whip = q.active("Whip");
            q.require(q.hits("Whip", nearMiss) == 0 && nearMiss.getHealth() == health
                    && !nearMiss.hasPotionEffect(PotionEffectType.SLOWNESS),
                    "ice side hit");
            if (q.two.getHealth() == 20) return false;
            var slow = q.two.getPotionEffect(PotionEffectType.SLOWNESS);
            q.require(q.hits("Whip", q.two) == 1 && slow != null && slow.getAmplifier() == 2 && whip.getLocations().size() == 1
                    && q.b(7, 2, 10).getType() == Material.ICE && onlyEffectDisplays(),
                    "missing slow, trail or contact display");
            q.sneak(q.one, false);
            q.require(!q.live("Whip") && q.bp(q.one).isOnCooldown("Whip") && q.displays() == 0
                    && restored(q.b(7, 1, 8)) && q.b(7, 0, 8).getType() == Material.ICE, "whip did not release cleanly");
            for (int z = 8; z <= 12; z++) q.require(q.b(7, 2, z).getType().isAir(), "ice left at " + z);
            return true;
        });
    }
}
