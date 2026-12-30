package checks;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.airbending.AirSlam;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.EarthSmash;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.team.TeamContact;
import com.projectsevenhavens.team.TeamLinks;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.WaterManipulation;

/** Real raised columns and paired casts. Synthetic projectile samples avoid races between moving heads. */
final class TeamEarthChecks {
    private final WildsCheck q;
    private RaiseEarth pillar;
    private Cow victim;
    private Block spray;
    private double left, right;

    private TeamEarthChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var checks = new TeamEarthChecks(q);
        checks.palace();
        checks.colossus();
        checks.siege();
        checks.slurry();
        checks.fault();
    }

    private void pair(String name, String first, String last) {
        q.face(q.two, q.at(10.5, 1, 4.5), null);
        q.bind(first);
        // AirSlam is a combo. Its final input is on AirBlast.
        q.bind(q.two, last.equals("AirSlam") ? "AirBlast" : last, 1);
        q.permission(q.one, "bending.ability." + name, true);
        q.permission(q.two, "bending.ability." + name, true);
        q.edit("Properties.Earth.RevertEarthbending", true);
        // Keep the first debit intact while a second pillar rises or the gust travels.
        q.edit("Stamina.RegenerationDelayTicks", 80L);
        q.edit("Stamina.Abilities." + first + ".Activation", 4.0);
        q.edit("Stamina.Abilities." + last + ".Activation", 4.0);
        q.edit("Stamina.Abilities." + name + ".Activation", 15.0);
        q.require(TeamLinks.pair(q.one, q.two) && TeamComboManager.teammates(q.one, q.two), "pair unavailable");
        snapshot();
    }

    private void snapshot() {
        left = Stamina.remaining(q.one);
        right = Stamina.remaining(q.two);
    }

    private void debit(double expected) {
        double a = left - Stamina.remaining(q.one), b = right - Stamina.remaining(q.two);
        q.require(Math.abs(a - expected) < .001 && Math.abs(b - expected) < .001,
                "team debit " + a + "/" + b + ", expected " + expected + " each");
    }

    private void refused(String name) {
        debit(0);
        q.require(!q.live(name) && !TeamComboManager.busy(q.one) && !TeamComboManager.busy(q.two)
                && !q.bp(q.one).isOnCooldown(name) && !q.bp(q.two).isOnCooldown(name),
                name + " rejected contact left reservations or cooldowns");
    }

    private CoreAbility committed(String name, double cost) {
        CoreAbility cast = q.active(name);
        q.require(TeamComboManager.recipe(q.one) == cast && TeamComboManager.recipe(q.two) == cast
                && TeamComboManager.linked(cast, q.two) && q.bp(q.one).isOnCooldown(name)
                && q.bp(q.two).isOnCooldown(name), name + " missing paired reservation or cooldown");
        debit(cost);
        return cast;
    }

    private void released(String name) {
        q.require(!q.live(name) && !TeamComboManager.busy(q.one) && !TeamComboManager.busy(q.two)
                && TeamLinks.linked(q.one, q.two), name + " failed to release both roles or lost link");
    }

    private void raise(String name, String finisher, int height) {
        q.once("raise a temporary pillar", () -> {
            pair(name, "RaiseEarth", finisher);
            pillar = new RaiseEarth(q.one, q.b(7, 0, 8).getLocation(), height);
            q.require(pillar.isStarted() && !pillar.isRemoved(), "RaiseEarth rejected");
        });
        q.until("settled pillar remains eligible after RaiseEarth ends", 16, () ->
                pillar.isRemoved() && pillar.liveRaisedCell(q.b(7, height, 8)));
    }

    private void restoredColumn() {
        for (int y = -1; y <= 2; y++) {
            Block cell = q.b(7, y, 8);
            q.require(cell.getType() == (y <= 0 ? Material.STONE : Material.AIR)
                    && !TempBlock.owns(cell) && !TempBlock.hasRecoveryRecord(cell), "column residue at y=" + y);
        }
    }

    private void palace() {
        q.group("PalaceBreach");
        raise("PalaceBreach", "RaiseEarth", 1);
        q.once("raise a distinct adjacent ridge", () -> {
            q.one.setSneaking(true);
            q.two.setSneaking(true);
            var other = new RaiseEarth(q.two, q.b(8, 0, 8).getLocation(), 1);
            q.require(other.isStarted() && !pillar.sameConstruction(other), "second ridge not independent");
        });
        q.until("two paid columns form one rampart", 12, () -> {
            if (!q.live("PalaceBreach")) return false;
            committed("PalaceBreach", 15);
            return true;
        });
        q.until("rampart travels along caster heading", 10, () ->
                q.active("PalaceBreach").getLocation().getZ() > 9 && q.displays() > 0);
        q.once("partner releases the channel", () -> q.two.setSneaking(false));
        q.once("independent ridges survive wall removal", () -> {
            released("PalaceBreach");
            q.require(pillar.liveRaisedCell(q.b(7, 1, 8)) && q.b(8, 1, 8).getType() == Material.STONE,
                    "wall consumed a component ridge");
        });
    }

    private void colossus() {
        q.group("Colossus");
        record Frame(Location center, org.bukkit.util.Transformation pose, boolean hinge) {}
        var frames = new java.util.HashMap<BlockDisplay, Frame>();
        raise("Colossus", "EarthSmash", 2);
        q.once("sample a thrown boulder against the top layer", () -> {
            Location hit = q.mid(q.b(7, 2, 8));
            var smash = new EarthSmash(q.two, ClickType.SHIFT_DOWN);
            q.require(smash.isStarted() && !smash.isRemoved(), "EarthSmash preparation denied");
            smash.setLocation(hit.clone().subtract(0, 0, 1));
            smash.setDestination(hit.clone().add(0, 0, 8));
            smash.setState(EarthSmash.State.SHOT);
            snapshot();
            q.require(!TeamContact.sample(smash, hit.clone().add(.6, 0, 0)), "distant smash fused");
            refused("Colossus");
            q.require(TeamContact.sample(smash, hit), "live pillar rejected smash");
            smash.remove();
            committed("Colossus", 11);
        });
        q.until("slab rises beyond restored hinge", 10, () -> {
            CoreAbility cast = q.active("Colossus");
            if (q.displays() < 18) return false;
            restoredColumn();
            Location top = cast.getLocation();
            q.require(top.getZ() > 9, "slab did not clear the hinge");
            for (var part : q.world.getEntitiesByClass(BlockDisplay.class)) {
                if (!part.isValid()) continue;
                Location center = part.getLocation();
                frames.put(part, new Frame(center, part.getTransformation(), top.getY() - center.getY() > 4.5));
            }
            q.require(frames.size() == 18 && frames.values().stream().filter(Frame::hinge).count() == 3,
                    "expected six rows of three displays");
            return true;
        });
        q.until("slab sweeps every tick and draws together every third tick", 15, () -> {
            int step = q.elapsed + 1;
            boolean draw = step % 3 == 0;
            Location front = q.active("Colossus").getLocation();
            double leadingZ = Double.NEGATIVE_INFINITY;
            for (var entry : frames.entrySet()) {
                var part = entry.getKey();
                var prior = entry.getValue();
                q.require(part.isValid() && part.getTeleportDuration() == 3 && part.getInterpolationDuration() == 3,
                        "slab display lost or wrong duration on step " + step);
                var now = new Frame(part.getLocation(), part.getTransformation(), prior.hinge());
                boolean moved = now.center().distanceSquared(prior.center()) > .000001;
                boolean rotated = !now.pose().equals(prior.pose());
                q.require(moved == (draw && !prior.hinge()) && rotated == draw,
                        "step " + step + " moved=" + moved + " rotated=" + rotated + " hinge=" + prior.hinge());
                leadingZ = Math.max(leadingZ, now.center().getZ());
                entry.setValue(now);
            }
            q.require(draw ? Math.abs(front.getZ() - leadingZ) < .001 : front.getZ() > leadingZ,
                    "step " + step + " sweep z=" + front.getZ() + " display z=" + leadingZ);
            if (step == 14) q.require(front.getZ() > 11, "slab did not tip forward");
            return step == 15;
        });
        q.until("slab lands", 24, () -> !q.live("Colossus"));
        q.once("arc leaves the floor and air intact", () -> {
            released("Colossus");
            for (int z = 9; z <= 15; z++) q.require(q.b(7, 0, z).getType() == Material.STONE
                    && q.b(7, 1, z).getType().isAir(), "slab placed terrain at z=" + z);
        });
    }

    private void siege() {
        q.group("SiegePillar");
        raise("SiegePillar", "AirSlam", 2);
        q.once("launch a gust at the exposed raised face", () -> {
            Block top = q.b(7, 2, 8);
            q.require(TeamContact.slamColumn(q.two, top) == pillar
                    && TeamContact.slamColumn(q.two, q.b(7, 0, 8)) == null, "wrong slam target");
            q.aim(q.two, q.mid(top));
            new AirSlam(q.two);
            q.active(q.two, "AirSlam");
            q.require(!q.live("SiegePillar"), "impact before the gust travelled");
        });
        q.until("impact pays and claims both roles", 12, () -> {
            if (!q.live("SiegePillar")) return false;
            committed("SiegePillar", 15);
            return true;
        });
        q.until("rupture releases raised and buried cells", 6, () -> {
            q.active("SiegePillar");
            if (!q.b(7, 1, 8).getType().isAir()) return false;
            restoredColumn();
            return true;
        });
        q.until("spokes expire", 16, () -> !q.live("SiegePillar"));
        q.once("roles released", () -> released("SiegePillar"));
    }

    private void pool(Player p, int x) {
        for (int dx = -1; dx <= 1; dx++) for (int z = 5; z <= 7; z++)
            for (int y = -1; y <= 0; y++) q.put(q.b(x + dx, y, z), Material.WATER);
        q.aim(p, q.at(x + .5, .89, 6.5));
    }

    private void slurry() {
        q.group("Slurry");
        q.once("only a live water layer can fuse with EarthBlast", () -> {
            pair("Slurry", "Surge", "EarthBlast");
            pool(q.one, 7);
            q.top(q.two, q.b(10, 0, 7));
            var wave = new SurgeWave(q.one);
            var shot = new EarthBlast(q.two);
            q.require(wave.isStarted() && !wave.isRemoved() && shot.isStarted() && !shot.isRemoved(),
                    "missing Surge or EarthBlast");
            q.one.setSneaking(true);
            q.two.setSneaking(true);
            Block cell = q.b(7, 2, 9);
            Location hit = q.mid(cell);
            Vector heading = new Vector(0, 0, 1);
            snapshot();
            q.require(!TeamContact.sample(wave, hit, heading) && !TeamContact.hitSurge(shot, hit),
                    "fused with a dry trail");
            refused("Slurry");
            TeamContact.forget(q.one);
            var layer = new TempBlock(cell, Material.WATER.createBlockData(), wave).setBendableSource(false);
            try {
                q.require(layer.isExposed() && !TeamContact.sample(wave, hit, heading)
                        && TeamContact.hitSurge(shot, hit), "owned Surge layer missed EarthBlast");
                q.require(wave.isRemoved(), "Surge survived handoff");
                committed("Slurry", 11);
            } finally {
                layer.revertBlock();
                shot.remove();
            }
            q.put(q.b(7, 0, 12), Material.DIRT);
            victim = q.spawn(q.at(7.5, 1, 12.5), Cow.class);
            victim.setAI(false);
        });
        q.until("mud descends and catches the target on dirt", 24, () -> {
            CoreAbility cast = q.active("Slurry");
            if (!victim.hasPotionEffect(PotionEffectType.SLOWNESS)) return false;
            Block floor = q.b(7, 0, 12);
            TempBlock layer = TempBlock.get(floor);
            q.require(floor.getType() == Material.MUD && layer != null && layer.getAbility().orElse(null) == cast
                    && q.b(7, 1, 12).getType().isAir(), "mud replaced the wrong cell");
            q.two.setSneaking(false);
            return true;
        });
        q.once("release restores supporting dirt", () -> {
            released("Slurry");
            q.require(q.b(7, 0, 12).getType() == Material.DIRT && !TempBlock.owns(q.b(7, 0, 12)),
                    "mound still leased after release");
        });
    }

    private void fault() {
        q.group("TidalFault");
        q.once("reject a buried crest then open an exposed fault", () -> {
            pair("TidalFault", "Shockwave", "WaterManipulation");
            pool(q.two, 10);
            var wave = new Shockwave(q.one, false);
            var shot = new WaterManipulation(q.two);
            q.require(wave.isStarted() && !wave.isRemoved() && shot.isStarted() && !shot.isRemoved(),
                    "missing Shockwave or WaterManipulation");
            Block cell = q.b(7, 1, 8);
            Location hit = q.mid(cell);
            Vector heading = new Vector(0, 0, 1);
            snapshot();
            q.put(cell, Material.STONE);
            q.require(!TeamContact.sample(wave, hit, heading) && !TeamContact.sample(shot, hit),
                    "fault opened inside solid rock");
            refused("TidalFault");
            TeamContact.forget(q.one);
            q.put(cell, Material.AIR);
            q.require(!TeamContact.sample(wave, hit, heading) && TeamContact.sample(shot, hit),
                    "exposed crest rejected incoming water");
            q.require(wave.isRemoved(), "Shockwave survived handoff");
            shot.remove();
            committed("TidalFault", 11);
        });
        q.until("seam follows the outward ray", 8, () -> q.active("TidalFault").getLocation().getZ() > 9
                && q.world.getEntitiesByClass(BlockDisplay.class).stream()
                .anyMatch(d -> d.isValid() && d.getBlock().getMaterial() == Material.STONE));
        q.until("geyser owns its water over unbroken ground", 36, () -> {
            CoreAbility cast = q.active("TidalFault");
            for (int z = 8; z <= 21; z++) {
                Block cell = q.b(7, 1, z);
                if (cell.getType() != Material.WATER) continue;
                var layer = TempBlock.get(cell);
                q.require(layer != null && layer.isExposed() && layer.getAbility().orElse(null) == cast
                        && q.b(7, 0, z).getType() == Material.STONE, "unowned water or damaged ground");
                spray = cell;
                return true;
            }
            return false;
        });
        q.once("cancel with live spray and restore air", () -> {
            q.active("TidalFault").remove();
            released("TidalFault");
            q.require(spray.getType().isAir() && !TempBlock.owns(spray), "spray survived cancellation");
        });
    }
}
