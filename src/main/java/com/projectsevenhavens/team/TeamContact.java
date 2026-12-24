package com.projectsevenhavens.team;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.FireAbility;
import com.projectsevenhavens.ability.util.TeamComboManager;
import com.projectsevenhavens.earthbending.Catapult;
import com.projectsevenhavens.earthbending.EarthBlast;
import com.projectsevenhavens.earthbending.Ripple;
import com.projectsevenhavens.earthbending.RaiseEarth;
import com.projectsevenhavens.airbending.AirBlast;
import com.projectsevenhavens.waterbending.SurgeWave;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.earthbending.Shockwave;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.Torrent;
import com.projectsevenhavens.waterbending.WaterManipulation;

/** Linked casts meet on their live effects. Only an operator in solo mode gets a visible wake. */
public final class TeamContact {
    private TeamContact() {}

    private static final int SOLO_LIFE = 120;
    private static final Map<UUID, EnumMap<TeamRecipe, Trail>> TRAILS = new HashMap<>();

    private record Cell(int x, int y, int z) {
        Cell(Location p) {
            this(Location.locToBlock(2 * p.getX()), Location.locToBlock(2 * p.getY()), Location.locToBlock(2 * p.getZ()));
        }
    }

    private record Mark(Location point, Vector direction, long tick, TempBlock stone, BlockData ground, boolean legacy) {}

    private static final class Trail {
        final CoreAbility cast;
        final Player caster, partner;
        final int slot;
        final TeamRecipe recipe;
        final boolean solo;
        final Particle particle;
        final BlockData projectile;
        final LinkedHashMap<Cell, Mark> marks = new LinkedHashMap<>();
        long tried = -1;
        Location previous;

        Trail(CoreAbility cast, Player partner, int slot, TeamRecipe recipe) {
            this.cast = cast;
            this.caster = cast.getPlayer();
            this.partner = partner;
            this.slot = slot;
            this.recipe = recipe;
            solo = caster == partner && TeamLinks.solo(caster);
            particle = !solo ? null : switch (recipe) {
                case DragonDance -> cast instanceof FireAbility fire && fire.getFireType() == Material.SOUL_FIRE
                        ? Particle.SOUL_FIRE_FLAME : Particle.SMALL_FLAME;
                case TidalFault, BreakingPoint, MoltenSiege, PalaceBreach, SiegePillar, Colossus -> Particle.BLOCK;
                case Cloudburst, Thunderstorm, WaterSaw, CloudBending, Slurry -> Particle.SPLASH;
                case AirNation, CycloneShield -> Particle.CLOUD;
                case BeifongAssault -> null;
                case Eclipse -> SpiritPalette.DARK.particle;
            };
            if (solo && cast instanceof EarthBlast earth) {
                Material type = earth.getSourcetype();
                if (type == Material.LAVA) type = Material.MAGMA_BLOCK;
                projectile = (type != null && type.isBlock() && type.isSolid() ? type : Material.STONE).createBlockData();
            } else projectile = null;
        }

        private BlockData ground(Location at) {
            if (particle != Particle.BLOCK || projectile != null) return projectile;
            // Save the surface before a raised crest retracts or the launch block changes.
            Location floor = at.clone().subtract(0, recipe == TeamRecipe.TidalFault ? .2 : .05, 0);
            if (BlockSource.loaded(floor) && floor.getBlock().getType().isSolid()) return floor.getBlock().getBlockData();
            return Material.STONE.createBlockData();
        }

        boolean current() {
            return cast.getPlayer() == caster && caster.isOnline() && !caster.isDead()
                    && BendingPlayer.getBendingPlayer(caster) == cast.getBendingPlayer()
                    && TeamComboManager.partner(caster) == partner
                    && (solo ? TeamLinks.solo(caster) : caster != partner && (cast instanceof RaiseEarth || CastChecks.active(cast)))
                    && (previous == null || previous.getWorld() == caster.getWorld());
        }

        void add(Location point, Vector direction, long now) {
            // Rays use their actual outward heading. A projectile uses its last travelled segment.
            Vector travel = direction != null ? direction.clone() : previous == null ? null
                    : point.toVector().subtract(previous.toVector());
            if (travel == null || travel.lengthSquared() < 1e-8) travel = point.toVector().subtract(caster.getEyeLocation().toVector());
            if (travel.lengthSquared() < 1e-8) travel = caster.getEyeLocation().getDirection();
            previous = point.clone();
            // Replace the previous frame as soon as the opener advances. A slow block shot
            // publishes only on movement, so its last frame must remain while the head is there.
            if (!solo && !marks.isEmpty() && marks.lastEntry().getValue().tick != now
                    && !(cast instanceof RaiseEarth || cast instanceof Shockwave wave && wave.movesTerrain())) marks.clear();
            TempBlock stone = !solo && cast instanceof EarthBlast && BlockSource.loaded(point)
                    ? TempBlock.get(point.getBlock()) : null;
            Cell cell = new Cell(point);
            marks.remove(cell);
            marks.put(cell, new Mark(previous, travel.normalize(), now, stone, ground(point),
                    cast instanceof EarthBlast rock && rock.liveLegacyStone(point.getBlock())));
            if (marks.size() > (recipe == TeamRecipe.TidalFault ? 768 : 160)) marks.pollFirstEntry();
        }

        private boolean present(Mark mark, long now) {
            long age = now - mark.tick;
            if (solo && age > SOLO_LIFE) return false;
            if (mark.legacy && !solo && !((EarthBlast) cast).liveLegacyStone(mark.point.getBlock())) return false;
            if (solo && !(cast instanceof RaiseEarth)) return true;
            if (recipe == TeamRecipe.AirNation || recipe == TeamRecipe.CycloneShield) return age <= 1;
            if (cast instanceof RaiseEarth column)
                return BlockSource.loaded(mark.point) && column.liveRaisedCell(mark.point.getBlock());
            // DarkBeam is sampled before LightBeam. Other casts may progress in either order.
            if (recipe == TeamRecipe.Eclipse) return age == 0;
            if (recipe == TeamRecipe.DragonDance) return age <= 1;
            if (cast instanceof Catapult) return true; // The cast tracks its one launch surface.
            if (!BlockSource.loaded(mark.point)) return false;
            Block cell = mark.point.getBlock();
            if (cast instanceof Shockwave wave) {
                // Display crests publish every second tick. Terrain crests own a real raised cell.
                if (!wave.movesTerrain()) return age <= 2;
                if (cell.getY() <= cell.getWorld().getMinHeight()) return false;
                TempBlock crest = TempBlock.get(cell.getRelative(0, -1, 0));
                return crest != null && crest.getAbility().orElse(null) instanceof Ripple ripple
                        && ripple.belongsTo(wave) && !ripple.isRemoved() && crest.isExposed() && cell.isPassable();
            }
            TempBlock layer = TempBlock.get(cell);
            if (layer != null && (layer.getAbility().orElse(null) != cast || !layer.isExposed())) return false;
            if (cast instanceof WaterSpout || cast instanceof SurgeWave)
                return layer != null && cell.getType() == Material.WATER;
            if (cast instanceof Torrent torrent) {
                return layer != null && cell.getType() == Material.WATER
                        && (torrent.isFormed() && torrent.getBlocks().contains(layer)
                            || torrent.isLaunching() && torrent.getLaunchedBlocks().contains(layer));
            }
            Location head = cast.getLocation();
            if (!BlockSource.loaded(head) || !cell.equals(head.getBlock())) return false;
            if (cast instanceof WaterManipulation water)
                return water.isProgressing() && !water.isSettingUp() && !water.isFalling()
                        && cell.equals(water.getSourceBlock()) && cell.getType() == Material.WATER;
            return cast instanceof EarthBlast earth && earth.isProgressing() && !earth.isSettingUp()
                    && layer == mark.stone;
        }

        boolean valid(Mark mark, Location hit) {
            if (!solo && ((cast instanceof RaiseEarth
                    ? com.projectsevenhavens.region.RegionProtection.isRegionProtected(cast, mark.point)
                    : !CastChecks.permitted(cast, mark.point))
                    || cast instanceof Catapult launch && !launch.liveTakeoff(hit))) return false;
            var entries = TRAILS.get(caster.getUniqueId());
            return entries != null && entries.get(recipe) == this && marks.get(new Cell(mark.point)) == mark
                    && current() && present(mark, CoreAbility.getCurrentTick()) && BlockSource.loaded(mark.point);
        }

        Mark nearest(Location hit, CoreAbility incoming, long now) {
            double limit = switch (recipe) {
                case DragonDance, Eclipse -> .74;
                case TidalFault -> 1.08;
                case MoltenSiege, Cloudburst, Thunderstorm, CloudBending, WaterSaw, Slurry -> .98;
                case AirNation, CycloneShield -> 1.25;
                case PalaceBreach -> 1.001;
                case Colossus, SiegePillar, BeifongAssault -> .5;
                case BreakingPoint -> solo ? 1.08 : Math.sqrt(2); // Any part of the same top face.
            };
            double best = limit * limit;
            Mark chosen = null;
            for (Mark mark : marks.values()) {
                if (hit.getWorld() != mark.point.getWorld()) continue;
                double d = hit.distanceSquared(mark.point);
                if (d > best || !BlockSource.loaded(mark.point) || !present(mark, now)) continue;
                // The exposed cells of the two ingredients may contain their own temporary blocks.
                boolean stoneFace = mark.legacy && recipe == TeamRecipe.MoltenSiege && cast instanceof EarthBlast rock
                        && rock.liveLegacyStone(mark.point.getBlock())
                        && Math.max(Math.abs(hit.getX() - mark.point.getX()), Math.max(Math.abs(hit.getY() - mark.point.getY()),
                            Math.abs(hit.getZ() - mark.point.getZ()))) <= .5001;
                if (!stoneFace && recipe != TeamRecipe.PalaceBreach && d > 1e-8 && !BlockSource.clearAim(hit, mark.point.toVector().subtract(hit.toVector()).normalize(),
                        Math.sqrt(d), layer -> {
                            CoreAbility owner = layer.getAbility().orElse(null);
                            return owner == cast || incoming != null && owner == incoming;
                        })) continue;
                best = d;
                chosen = mark;
            }
            return chosen;
        }

        boolean tick(long now) {
            if (!current()) return false;
            if (!solo) {
                marks.values().removeIf(mark -> !present(mark, now));
                return !marks.isEmpty();
            }
            while (!marks.isEmpty() && now - marks.firstEntry().getValue().tick > SOLO_LIFE) marks.pollFirstEntry();
            if (marks.isEmpty()) return false;
            if ((now + cast.getId()) % 6 != 0) return true;
            // A shared opener may advertise multiple recipes on the same solo trail.
            var siblings = TRAILS.get(caster.getUniqueId());
            if (siblings != null) for (Trail sibling : siblings.values()) {
                if (sibling == this) break;
                if (sibling.cast == cast && sibling.particle == particle && !sibling.marks.isEmpty()) return true;
            }
            // Rotate the visible sample across large waves. No world-wide particle broadcasts.
            int stride = Math.max(1, Math.ceilDiv(marks.size(), recipe == TeamRecipe.TidalFault ? 18 : 8));
            int index = (int) (now / 6 % stride);
            for (Mark mark : marks.values()) {
                if (index++ % stride != 0 || !BlockSource.loaded(mark.point)) continue;
                double lift = recipe == TeamRecipe.BreakingPoint ? .09 : .025;
                caster.spawnParticle(particle, mark.point, 2, .055, lift, .055, 0, mark.ground);
            }
            return true;
        }
    }

    public static boolean sample(CoreAbility cast, Location point) {
        return sample(cast, point, null);
    }

    public static boolean sample(CoreAbility cast, Location point, Vector direction) {
        Player actor = cast.getPlayer();
        if (actor == null || !cast.isStarted() || cast.isRemoved() || point == null
                || actor.getWorld() != point.getWorld()) return false;
        if (cast instanceof AirBlast blast && AirNation.contribute(blast, point)) return true;
        UUID id = actor.getUniqueId(), other = TeamLinks.partner(id);
        if (other == null || TeamComboManager.busy(actor)) return false;
        String name = cast.getName();
        // Ignore the shared hand origin. Two shots aimed apart must not fuse at the caster.
        if (("FireBlast".equals(name) || "AirSwipe".equals(name) || "DarkBeam".equals(name)
                || "LightBeam".equals(name) || "AirBlast".equals(name))
                && actor.getEyeLocation().distanceSquared(point) < 1.44) return false;
        var finishes = TeamRecipe.FINISHERS.get(name);
        if (finishes != null) for (TeamRecipe finish : finishes)
            if (touch(actor, other, finish, cast, point)) return true;
        var starts = TeamRecipe.OPENERS.get(name);
        if (starts != null) for (TeamRecipe start : starts) record(cast, point, direction, start);
        return false;
    }

    private static boolean record(CoreAbility cast, Location point, Vector direction, TeamRecipe start) {
        Player actor = cast.getPlayer();
        UUID id = actor.getUniqueId();
        String name = cast.getName();
        var entries = TRAILS.get(id);
        Trail trail = entries == null ? null : entries.get(start);
        if (trail == null || !sameCast(trail.cast, cast)) {
            // A second cast may take several ticks to reach the first cast's solo trace.
            if (trail != null && trail.solo && start.first.equals(start.second) && trail.current()
                    && !trail.marks.isEmpty() && CoreAbility.getCurrentTick() - trail.marks.lastEntry().getValue().tick <= SOLO_LIFE)
                return false;
            if (trail != null && trail.cast.getStartTick() > cast.getStartTick()) return false;
            Player partner = TeamComboManager.partner(actor);
            BendingPlayer profile = cast.getBendingPlayer();
            BendingPlayer mate = partner == null ? null : BendingPlayer.getBendingPlayer(partner);
            if (profile == null || mate == null || profile.isOnCooldown(start.name()) || mate.isOnCooldown(start.name())
                    || !mate.getAbilities().containsValue(start.second) && start != TeamRecipe.CloudBending && start != TeamRecipe.SiegePillar
                    || !actor.hasPermission("bending.ability." + start.name())
                    || !partner.hasPermission("bending.ability." + start.name())
                    || !CoreAbility.getConfig().getBoolean("TeamCombos." + start.name() + ".Enabled", true)) return false;
            int slot = profile.getCurrentSlot();
            if (!name.equalsIgnoreCase(profile.getAbilities().get(slot + 1))) {
                slot = -1;
                for (var bind : profile.getAbilities().entrySet()) {
                    if (name.equalsIgnoreCase(bind.getValue())) { slot = bind.getKey() - 1; break; }
                }
            }
            if (slot < 0 || slot > 8) return false;
            trail = new Trail(cast, partner, slot, start);
            TRAILS.computeIfAbsent(id, key -> new EnumMap<>(TeamRecipe.class)).put(start, trail);
        }
        if (trail.previous == null || trail.previous.getWorld() == point.getWorld())
            trail.add(point, direction, CoreAbility.getCurrentTick());
        return false;
    }

    private static boolean sameCast(CoreAbility first, CoreAbility next) {
        return first == next || first instanceof RaiseEarth a && next instanceof RaiseEarth b && a.sameConstruction(b);
    }

    public static boolean awaitingSlam(Player actor, Location point) {
        UUID other = TeamLinks.partner(actor.getUniqueId());
        var entries = other == null ? null : TRAILS.get(other);
        Trail trail = entries == null ? null : entries.get(TeamRecipe.SiegePillar);
        if (trail == null || trail.partner != actor || !trail.current() || !BlockSource.loaded(point)
                || TeamComboManager.busy(actor) || TeamComboManager.busy(trail.caster)) return false;
        Mark mark = trail.nearest(point, null, CoreAbility.getCurrentTick());
        return mark != null && trail.valid(mark, point);
    }

    public static RaiseEarth slamColumn(Player actor, Block block) {
        UUID other = TeamLinks.partner(actor.getUniqueId());
        var entries = other == null ? null : TRAILS.get(other);
        Trail trail = entries == null ? null : entries.get(TeamRecipe.SiegePillar);
        return trail != null && trail.cast instanceof RaiseEarth earth
                && awaitingSlam(actor, block.getLocation().add(.5, .5, .5)) ? earth.raisedColumn(block) : null;
    }

    /** Meet the paid wave before an incoming stone treats its water as an obstruction. */
    public static boolean hitSurge(EarthBlast shot, Location point) {
        Player actor = shot.getPlayer();
        UUID other = TeamLinks.partner(actor.getUniqueId());
        return other != null && touch(actor, other, TeamRecipe.Slurry, shot, point);
    }

    /** Keep Catapult active only for a partner who can actually use this launch. */
    public static boolean awaitingStrike(Catapult launch) {
        var entries = TRAILS.get(launch.getPlayer().getUniqueId());
        Trail trail = entries == null ? null : entries.get(TeamRecipe.BreakingPoint);
        return trail != null && trail.cast == launch && !trail.solo && trail.current();
    }

    /** QuickStrike also has a physical contact with the launch ground, without an entity target. */
    public static boolean strike(Player actor, Location point) {
        UUID other = TeamLinks.partner(actor.getUniqueId());
        return other != null && touch(actor, other, TeamRecipe.BreakingPoint, null, point);
    }

    private static boolean touch(Player actor, UUID other, TeamRecipe recipe, CoreAbility incoming, Location point) {
        var entries = TRAILS.get(other);
        Trail trail = entries == null ? null : entries.get(recipe);
        long now = CoreAbility.getCurrentTick();
        if (trail == null || sameCast(trail.cast, incoming) || trail.partner != actor || trail.tried == now || TeamComboManager.busy(actor)
                || TeamComboManager.busy(trail.caster) || !trail.current() || !BlockSource.loaded(point)) return false;
        Mark mark = trail.nearest(point, incoming, now);
        if (mark == null) return false;
        trail.tried = now;
        CooperativeMove move = recipe.create.apply(trail.caster);
        if (!move.fuse(trail.cast, trail.slot, actor, incoming, mark.point, point, mark.direction,
                () -> trail.valid(mark, point))) return false;
        forget(actor);
        if (!trail.cast.isRemoved()) trail.cast.remove();
        return true;
    }

    public static void tick() {
        if (TRAILS.isEmpty()) return;
        long now = CoreAbility.getCurrentTick();
        for (Iterator<EnumMap<TeamRecipe, Trail>> it = TRAILS.values().iterator(); it.hasNext();) {
            var entries = it.next();
            entries.values().removeIf(trail -> !trail.tick(now));
            if (entries.isEmpty()) it.remove();
        }
    }

    public static void forget(Player player) {
        UUID id = player.getUniqueId();
        TRAILS.remove(id);
        UUID partner = TeamLinks.partner(id);
        if (partner != null) TRAILS.remove(partner);
    }

    public static void clear() { TRAILS.clear(); }
}
