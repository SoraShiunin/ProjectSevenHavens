package com.projectsevenhavens.team;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;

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

    private static final int[] GATES = new int[110];
    static {
        if (!BloodRules.teamwork_contacts(GATES)) throw new IllegalStateException("Invalid team contact plan");
    }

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
        final double depth, lift;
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
            var decision1065 = BloodGate.TeamContact_Mark_decision1.observe(caster == partner);
            if (decision1065.probe == 2) decision1065 = decision1065.observe(TeamLinks.solo(caster));
            solo = decision1065.accept();
            double[] settings = new double[2];
            int palette = BloodRules.responses_palette(recipe.id, solo, solo && recipe == TeamRecipe.DragonDance
                    && cast instanceof FireAbility fire && fire.getFireType() == Material.SOUL_FIRE, settings);
            depth = settings[0];
            lift = settings[1];
            particle = switch (palette) {
                case 0 -> null;
                case 1 -> Particle.SOUL_FIRE_FLAME;
                case 2 -> Particle.SMALL_FLAME;
                case 3 -> Particle.BLOCK;
                case 4 -> Particle.SPLASH;
                case 5 -> Particle.CLOUD;
                case 6 -> SpiritPalette.DARK.particle;
                default -> throw new IllegalStateException("Unknown team particle");
            };
            if (solo && cast instanceof EarthBlast earth) {
                Material type = earth.getSourcetype();
                if (type == Material.LAVA) type = Material.MAGMA_BLOCK;
                projectile = (type != null && type.isBlock() && type.isSolid() ? type : Material.STONE).createBlockData();
            } else projectile = null;
        }

        private BlockData ground(Location at) {
            var gate2259 = BloodGate.TeamContact_ground_gate1.observe(particle != Particle.BLOCK);
            if (gate2259.probe == 2) gate2259 = gate2259.observe(projectile != null);
            if (gate2259.accept()) return projectile;
            // Save the surface before a raised crest retracts or the launch block changes.
            Location floor = at.clone().subtract(0, depth, 0);
            var gate2260 = BloodGate.TeamContact_ground_gate2.observe(BlockSource.loaded(floor));
            if (gate2260.probe == 2) gate2260 = gate2260.observe(floor.getBlock().getType().isSolid());
            if (gate2260.accept()) return floor.getBlock().getBlockData();
            return Material.STONE.createBlockData();
        }

        boolean current() {
            int op = 20;
            while (op > 0) {
                boolean result = switch (op) {
                    case 20 -> cast.getPlayer() == caster;
                    case 21 -> caster.isOnline();
                    case 22 -> caster.isDead();
                    case 23 -> BendingPlayer.getBendingPlayer(caster) == cast.getBendingPlayer();
                    case 24 -> TeamComboManager.partner(caster) == partner;
                    case 25 -> solo;
                    case 26 -> TeamLinks.solo(caster);
                    case 27 -> caster != partner;
                    case 28 -> cast instanceof RaiseEarth;
                    case 29 -> CastChecks.active(cast);
                    case 30 -> previous == null;
                    case 31 -> previous.getWorld() == caster.getWorld();
                    default -> throw new IllegalStateException("Unknown team contact check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            return op == -1;
        }

        void add(Location point, Vector direction, long now) {
            // Rays use their actual outward heading. A projectile uses its last travelled segment.
            double[] unit = new double[4];
            boolean ready = direction != null
                    ? BloodRules.responses_heading(direction.getX(), direction.getY(), direction.getZ(), 0, 0, 0, false, false, unit)
                    : previous != null && segment(point, previous, unit);
            var gate2261 = BloodGate.TeamContact_add_gate1.observe(ready);
            if (gate2261.probe == 2) gate2261 = gate2261.observe(segment(point, caster.getEyeLocation(), unit));
            if (gate2261.accept()) {
                Vector eye = caster.getEyeLocation().getDirection();
                BloodRules.responses_heading(eye.getX(), eye.getY(), eye.getZ(), 0, 0, 0, false, true, unit);
            }
            Vector travel = new Vector(unit[0], unit[1], unit[2]);
            previous = point.clone();
            // Replace the previous frame as soon as the opener advances. A slow block shot
            // publishes only on movement, so its last frame must remain while the head is there.
            long last = marks.isEmpty() ? now : marks.lastEntry().getValue().tick;
            int[] key = new int[3];
            if (BloodRules.linked_mark(point.getX(), point.getY(), point.getZ(), solo, cast instanceof RaiseEarth,
                    !solo && last != now && cast instanceof Shockwave wave && wave.movesTerrain(), last, now, key))
                marks.clear();
            TempBlock stone = !solo && cast instanceof EarthBlast && BlockSource.loaded(point)
                    ? TempBlock.get(point.getBlock()) : null;
            Cell cell = new Cell(key[0], key[1], key[2]);
            marks.remove(cell);
            marks.put(cell, new Mark(previous, travel, now, stone, ground(point),
                    cast instanceof EarthBlast rock && rock.liveLegacyStone(point.getBlock())));
            if (marks.size() > recipe.markLimit) marks.pollFirstEntry();
        }

        private static boolean segment(Location point, Location from, double[] unit) {
            return BloodRules.responses_heading(point.getX(), point.getY(), point.getZ(),
                    from.getX(), from.getY(), from.getZ(), true, false, unit);
        }

        private boolean present(Mark mark, long now) {
            var gate2262 = BloodGate.TeamContact_present_gate1.observe(mark.legacy);
            if (gate2262.probe == 2) gate2262 = gate2262.observe(solo);
            if (gate2262.probe == 3) gate2262 = gate2262.observe(((EarthBlast) cast).liveLegacyStone(mark.point.getBlock()));
            if (gate2262.accept()) return false;
            int status = BloodRules.finalresonance_presence(recipe.id, solo, cast instanceof RaiseEarth,
                    cast instanceof Catapult, cast instanceof Shockwave, cast instanceof WaterSpout || cast instanceof SurgeWave,
                    cast instanceof Torrent, now, mark.tick);
            switch (status) {
                case 0 -> { return false; }
                case 1 -> { return true; }
                case 2 -> { return BlockSource.loaded(mark.point) && ((RaiseEarth) cast).liveRaisedCell(mark.point.getBlock()); }
            }
            if (!BlockSource.loaded(mark.point)) return false;
            Block cell = mark.point.getBlock();
            var gate2263 = BloodGate.TeamContact_present_gate2.observe(status == 4);
            if (gate2263.probe == 2) gate2263 = gate2263.observe(status == 5);
            if (gate2263.accept()) {
                Shockwave wave = (Shockwave) cast;
                // Display crests publish every second tick. Terrain crests own a real raised cell.
                if (!wave.movesTerrain()) return status == 4;
                if (cell.getY() <= cell.getWorld().getMinHeight()) return false;
                TempBlock crest = TempBlock.get(cell.getRelative(0, -1, 0));
                return crest != null && crest.getAbility().orElse(null) instanceof Ripple ripple
                        && ripple.belongsTo(wave) && !ripple.isRemoved() && crest.isExposed() && cell.isPassable();
            }
            TempBlock layer = TempBlock.get(cell);
            var gate2264 = BloodGate.TeamContact_present_gate3.observe(layer != null);
            if (gate2264.probe == 2) gate2264 = gate2264.observe(layer.getAbility().orElse(null) != cast);
            if (gate2264.probe == 3) gate2264 = gate2264.observe(layer.isExposed());
            if (gate2264.accept()) return false;
            if (status == 6)
                return layer != null && cell.getType() == Material.WATER;
            if (status == 7) {
                Torrent torrent = (Torrent) cast;
                int op = 14;
                while (op > 0) {
                    boolean result = switch (op) {
                        case 14 -> layer != null;
                        case 15 -> cell.getType() == Material.WATER;
                        case 16 -> torrent.isFormed();
                        case 17 -> torrent.getBlocks().contains(layer);
                        case 18 -> torrent.isLaunching();
                        case 19 -> torrent.getLaunchedBlocks().contains(layer);
                        default -> throw new IllegalStateException("Unknown team contact check");
                    };
                    op = GATES[op * 2 + (result ? 1 : 0)];
                }
                return op == -1;
            }
            Location head = cast.getLocation();
            var gate2265 = BloodGate.TeamContact_present_gate4.observe(BlockSource.loaded(head));
            if (gate2265.probe == 2) gate2265 = gate2265.observe(cell.equals(head.getBlock()));
            if (gate2265.accept()) return false;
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
            var decision1066 = BloodGate.TeamContact_valid_decision1.observe(entries != null);
            if (decision1066.probe == 2) decision1066 = decision1066.observe(entries.get(recipe) == this);
            if (decision1066.probe == 3) decision1066 = decision1066.observe(marks.get(new Cell(mark.point)) == mark);
            if (decision1066.probe == 4) decision1066 = decision1066.observe(current());
            if (decision1066.probe == 5) decision1066 = decision1066.observe(present(mark, CoreAbility.getCurrentTick()));
            if (decision1066.probe == 6) decision1066 = decision1066.observe(BlockSource.loaded(mark.point));
            return decision1066.accept();
        }

        Mark nearest(Location hit, CoreAbility incoming, long now) {
            double best = solo ? recipe.soloRadiusSquared : recipe.pairedRadiusSquared;
            if (marks.isEmpty()) return null;
            Mark chosen = null;
            Mark[] ordered = marks.values().toArray(Mark[]::new);
            double[] data = new double[ordered.length * 7];
            for (int i = 0; i < ordered.length; i++) {
                Location point = ordered[i].point;
                if (hit.getWorld() != point.getWorld()) continue;
                data[7*i] = point.getX();
                data[7*i + 1] = point.getY();
                data[7*i + 2] = point.getZ();
                data[7*i + 3] = 1;
            }
            int end = BloodRules.linked_candidates(recipe.id, best, hit.getX(), hit.getY(), hit.getZ(), data);
            for (int i = 0; i < end; i += 7) {
                Mark mark = ordered[(int) data[i]];
                double d = data[i + 1];
                var gate2266 = BloodGate.TeamContact_nearest_gate1.observe(d > best);
                if (gate2266.probe == 2) gate2266 = gate2266.observe(BlockSource.loaded(mark.point));
                if (gate2266.probe == 3) gate2266 = gate2266.observe(present(mark, now));
                if (gate2266.accept()) continue;
                boolean stoneFace = mark.legacy && recipe == TeamRecipe.MoltenSiege && cast instanceof EarthBlast rock
                        && rock.liveLegacyStone(mark.point.getBlock());
                if (data[i + 6] != 0 && !(data[i + 6] == 2 && stoneFace)
                        && !BlockSource.clearAim(hit, new Vector(data[i + 2], data[i + 3], data[i + 4]), data[i + 5], layer -> {
                            CoreAbility owner = layer.getAbility().orElse(null);
                            var decision1067 = BloodGate.TeamContact_nearest_decision1.observe(owner == cast);
                            if (decision1067.probe == 2) decision1067 = decision1067.observe(incoming != null);
                            if (decision1067.probe == 3) decision1067 = decision1067.observe(owner == incoming);
                            return decision1067.accept();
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
            if (marks.isEmpty()) return false;
            long[] ticks = new long[marks.size()];
            int order = 0;
            for (Mark mark : marks.values()) ticks[order++] = mark.tick;
            int[] sample = new int[1 + recipe.sampleBudget];
            int count = BloodRules.responses_wake(now, cast.getId(), recipe.sampleBudget, ticks, sample);
            for (int i = 0; i < sample[0]; i++) marks.pollFirstEntry();
            if (marks.isEmpty()) return false;
            if (count == 0) return true;
            // A shared opener may advertise multiple recipes on the same solo trail.
            var siblings = TRAILS.get(caster.getUniqueId());
            if (siblings != null) for (Trail sibling : siblings.values()) {
                if (sibling == this) break;
                var gate2267 = BloodGate.TeamContact_tick_gate1.observe(sibling.cast == cast);
                if (gate2267.probe == 2) gate2267 = gate2267.observe(sibling.particle == particle);
                if (gate2267.probe == 3) gate2267 = gate2267.observe(sibling.marks.isEmpty());
                if (gate2267.accept()) return true;
            }
            // Rotate the visible sample across large waves. No world-wide particle broadcasts.
            int index = 0, selected = 1;
            for (Mark mark : marks.values()) {
                if (selected > count) break;
                if (index++ != sample[selected]) continue;
                selected++;
                if (!BlockSource.loaded(mark.point)) continue;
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
        UUID other = null;
        String name = null;
        Double clearance = null;
        int op = 38;
        while (op > 0) {
            boolean passed = switch (op) {
                case 38 -> actor != null;
                case 39 -> cast.isStarted();
                case 40 -> cast.isRemoved();
                case 41 -> point != null;
                case 42 -> actor.getWorld() == point.getWorld();
                case 43 -> cast instanceof AirBlast blast && AirNation.contribute(blast, point);
                case 44 -> (other = TeamLinks.partner(actor.getUniqueId())) != null;
                case 45 -> TeamComboManager.busy(actor);
                case 46 -> {
                    name = cast.getName();
                    clearance = TeamRecipe.HAND_CLEARANCE.get(name);
                    yield clearance != null;
                }
                case 47 -> actor.getEyeLocation().distanceSquared(point) < clearance;
                case 48 -> {
                    var finishes = TeamRecipe.FINISHERS.get(name);
                    if (finishes != null) for (TeamRecipe finish : finishes)
                        if (touch(actor, other, finish, cast, point)) yield true;
                    yield false;
                }
                case 49 -> {
                    var starts = TeamRecipe.OPENERS.get(name);
                    if (starts != null) for (TeamRecipe start : starts) record(cast, point, direction, start);
                    yield false;
                }
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
    }

    private static boolean record(CoreAbility cast, Location point, Vector direction, TeamRecipe start) {
        Player actor = cast.getPlayer();
        UUID id = actor.getUniqueId();
        String name = cast.getName();
        var entries = TRAILS.get(id);
        Trail trail = entries == null ? null : entries.get(start);
        var gate2268 = BloodGate.TeamContact_record_gate1.observe(trail == null);
        if (gate2268.probe == 2) gate2268 = gate2268.observe(sameCast(trail.cast, cast));
        if (gate2268.accept()) {
            // A second cast may take several ticks to reach the first cast's solo trace.
            if (trail != null) {
                int op = 32;
                while (op > 0) {
                    boolean result = switch (op) {
                        case 32 -> trail.solo;
                        case 33 -> start.first.equals(start.second);
                        case 34 -> trail.current();
                        case 35 -> !trail.marks.isEmpty();
                        case 36 -> trail.cast.getStartTick() > cast.getStartTick();
                        case 37 -> BloodRules.responses_retain(CoreAbility.getCurrentTick(), trail.marks.lastEntry().getValue().tick);
                        default -> throw new IllegalStateException("Unknown team contact check");
                    };
                    op = GATES[op * 2 + (result ? 1 : 0)];
                }
                if (op == 0) return false;
            }
            Player partner = TeamComboManager.partner(actor);
            BendingPlayer profile = cast.getBendingPlayer();
            BendingPlayer mate = partner == null ? null : BendingPlayer.getBendingPlayer(partner);
            if (profile == null || mate == null) return false;
            int op = 8;
            while (op > 0) {
                boolean result = switch (op) {
                    case 8 -> profile.isOnCooldown(start.name());
                    case 9 -> mate.isOnCooldown(start.name());
                    case 10 -> BloodRules.responses_partner(start.id, mate.getAbilities().containsValue(start.second));
                    case 11 -> actor.hasPermission("bending.ability." + start.name());
                    case 12 -> partner.hasPermission("bending.ability." + start.name());
                    case 13 -> CoreAbility.getConfig().getBoolean("TeamCombos." + start.name() + ".Enabled", true);
                    default -> throw new IllegalStateException("Unknown team contact check");
                };
                op = GATES[op * 2 + (result ? 1 : 0)];
            }
            if (op == 0) return false;
            int slot = profile.getCurrentSlot();
            if (!name.equalsIgnoreCase(profile.getAbilities().get(slot + 1))) {
                slot = -1;
                for (var bind : profile.getAbilities().entrySet()) {
                    if (name.equalsIgnoreCase(bind.getValue())) { slot = bind.getKey() - 1; break; }
                }
            }
            var gate2269 = BloodGate.TeamContact_record_gate2.observe(slot < 0);
            if (gate2269.probe == 2) gate2269 = gate2269.observe(slot > 8);
            if (gate2269.accept()) return false;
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
        var gate2270 = BloodGate.TeamContact_awaitingSlam_gate1.observe(trail == null);
        if (gate2270.probe == 2) gate2270 = gate2270.observe(trail.partner != actor);
        if (gate2270.probe == 3) gate2270 = gate2270.observe(trail.current());
        if (gate2270.probe == 4) gate2270 = gate2270.observe(BlockSource.loaded(point));
        if (gate2270.probe == 5) gate2270 = gate2270.observe(TeamComboManager.busy(actor));
        if (gate2270.probe == 6) gate2270 = gate2270.observe(TeamComboManager.busy(trail.caster));
        if (gate2270.accept()) return false;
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
        var decision1068 = BloodGate.TeamContact_hitSurge_decision1.observe(other != null);
        if (decision1068.probe == 2) decision1068 = decision1068.observe(touch(actor, other, TeamRecipe.Slurry, shot, point));
        return decision1068.accept();
    }

    /** Keep Catapult active only for a partner who can actually use this launch. */
    public static boolean awaitingStrike(Catapult launch) {
        var entries = TRAILS.get(launch.getPlayer().getUniqueId());
        Trail trail = entries == null ? null : entries.get(TeamRecipe.BreakingPoint);
        var decision1069 = BloodGate.TeamContact_awaitingStrike_decision1.observe(trail != null);
        if (decision1069.probe == 2) decision1069 = decision1069.observe(trail.cast == launch);
        if (decision1069.probe == 3) decision1069 = decision1069.observe(trail.solo);
        if (decision1069.probe == 4) decision1069 = decision1069.observe(trail.current());
        return decision1069.accept();
    }

    /** QuickStrike also has a physical contact with the launch ground, without an entity target. */
    public static boolean strike(Player actor, Location point) {
        UUID other = TeamLinks.partner(actor.getUniqueId());
        var decision1070 = BloodGate.TeamContact_strike_decision1.observe(other != null);
        if (decision1070.probe == 2) decision1070 = decision1070.observe(touch(actor, other, TeamRecipe.BreakingPoint, null, point));
        return decision1070.accept();
    }

    private static boolean touch(Player actor, UUID other, TeamRecipe recipe, CoreAbility incoming, Location point) {
        var entries = TRAILS.get(other);
        Trail trail = entries == null ? null : entries.get(recipe);
        long now = CoreAbility.getCurrentTick();
        Mark mark = null;
        int op = 54;
        while (op > 0) {
            boolean passed = switch (op) {
                case 1 -> sameCast(trail.cast, incoming);
                case 2 -> trail.partner == actor;
                case 3 -> trail.tried == now;
                case 4 -> TeamComboManager.busy(actor);
                case 5 -> TeamComboManager.busy(trail.caster);
                case 6 -> trail.current();
                case 7 -> BlockSource.loaded(point);
                case 54 -> trail != null;
                case 50 -> (mark = trail.nearest(point, incoming, now)) != null;
                case 51 -> {
                    trail.tried = now;
                    Mark held = mark;
                    CooperativeMove move = recipe.create.apply(trail.caster);
                    yield move.fuse(trail.cast, trail.slot, actor, incoming, held.point, point, held.direction,
                            () -> trail.valid(held, point));
                }
                case 52 -> {
                    forget(actor);
                    yield trail.cast.isRemoved();
                }
                case 53 -> { trail.cast.remove(); yield true; }
                default -> throw new IllegalStateException("Unknown team operation");
            };
            op = GATES[op * 2 + (passed ? 1 : 0)];
        }
        return op == -1;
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
