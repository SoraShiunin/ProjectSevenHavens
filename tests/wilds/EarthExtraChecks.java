package checks;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import com.projectsevenhavens.BendingListener;
import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.earthbending.Tremorsense;
import com.projectsevenhavens.earthbending.lava.LavaFlow;
import com.projectsevenhavens.earthbending.lava.LavaSurge;
import com.projectsevenhavens.earthbending.lava.LavaSurgeWall;
import com.projectsevenhavens.earthbending.lava.LavaSurgeWave;
import com.projectsevenhavens.earthbending.metal.Extraction;
import com.projectsevenhavens.earthbending.passive.DensityShift;
import com.projectsevenhavens.earthbending.passive.EarthPassive;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.util.TempBlock;

/** Earth inputs and their effects on the disposable arena, including ownership and recovery. */
final class EarthExtraChecks {
    private final WildsCheck q;
    private double oreStart;
    private LavaFlow pool;
    private LavaSurgeWave externalWave;

    private EarthExtraChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var earth = new EarthExtraChecks(q);
        earth.lava();
        earth.legacySurge();
        earth.extract();
        earth.density();
        earth.ferro();
        earth.dome(true);
        earth.dome(false);
        earth.listening();
    }

    private boolean cooling(String key) { return q.bp(q.one).isOnCooldown(key); }

    private void spent(double expected) {
        double actual = Stamina.maximum() - Stamina.remaining(q.one);
        q.require(Math.abs(actual - expected) < .001, "stamina debit " + actual + " expected " + expected);
    }

    private boolean clean(Block cell, Material original) {
        return cell.getType() == original && !TempBlock.isTempBlock(cell) && !TempBlock.hasRecoveryRecord(cell);
    }

    private void flowLayer(Block cell, Material expected) {
        var layer = TempBlock.get(cell);
        q.require(cell.getType() == expected && LavaFlow.isLavaFlowBlock(cell)
                && layer != null && layer.isExposed() && layer.getAbility().orElse(null) == pool,
                "missing owned " + expected + " at " + cell.getLocation().toVector() + ", found " + cell.getType());
    }

    private void lava() {
        q.group("LavaFlow melt");
        q.once("veto leaves dry stone and no cooldown", () -> {
            q.bind("LavaFlow");
            q.edit("Abilities.Earth.LavaFlow.ClickRadius", 1.25);
            q.edit("Abilities.Earth.LavaFlow.ClickLavaCreateSpeed", 1.0);
            q.edit("Abilities.Earth.LavaFlow.ClickLavaStartDelay", 150L);
            q.edit("Abilities.Earth.LavaFlow.ClickLavaCleanupDelay", 600L);
            q.edit("Abilities.Earth.LavaFlow.ShiftRemoveSpeed", 2.0);
            q.put(q.b(6,1,9), Material.SNOW);
            q.protect(q.b(8,0,9));
            q.top(q.one, q.b(7,0,9));
            q.veto("LavaFlow");
            q.punch(q.one);
            q.veto(null);
            q.require(!q.live("LavaFlow") && !cooling("LavaFlow") && clean(q.b(7,0,9), Material.STONE),
                    "vetoed pool changed terrain or cooldown");
            spent(0);
        });
        q.once("start the melt delay", () -> {
            q.punch(q.one);
            pool = q.active(LavaFlow.class);
            q.require(pool.getOrigin().getBlock().equals(q.b(7,0,9)), "wrong pool center");
            spent(0);
        });
        q.once("no payment or edits while warming up", () -> {
            q.require(pool.getAffectedBlocks().isEmpty() && !cooling("LavaFlow")
                    && clean(q.b(7,0,9), Material.STONE), "premature melt");
            spent(0);
        });
        q.until("center melts before neighbors", 5, () -> {
            if (q.b(7,0,9).getType() != Material.LAVA) return false;
            flowLayer(q.b(7,0,9), Material.LAVA);
            q.require(cooling("LavaFlow") && pool.getAffectedBlocks().size() == 1
                    && clean(q.b(7,0,10), Material.STONE), "wrong initial melt front");
            spent(32);
            return true;
        });
        q.until("spread clears snow and respects protected neighbor", 4, () -> {
            if (q.b(6,0,9).getType() != Material.LAVA) return false;
            flowLayer(q.b(6,0,9), Material.LAVA);
            flowLayer(q.b(6,1,9), Material.AIR);
            flowLayer(q.b(7,0,8), Material.LAVA);
            flowLayer(q.b(7,0,10), Material.LAVA);
            q.require(pool.getAffectedBlocks().size() == 5 && clean(q.b(8,0,9), Material.STONE)
                    && clean(q.b(6,0,8), Material.STONE), "pool crossed its radius or protected cell");
            spent(32);
            return true;
        });
        q.until("retire every pool layer and restore snow", 20, () -> {
            if (q.live("LavaFlow") || !pool.getAffectedBlocks().isEmpty()) return false;
            for (int x = 6; x <= 8; x++) for (int z = 8; z <= 10; z++) {
                Block cell = q.b(x,0,z);
                q.require(clean(cell, Material.STONE) && !LavaFlow.isLavaFlowBlock(cell), "pool floor leaked");
            }
            return clean(q.b(6,1,9), Material.SNOW) && !LavaFlow.isLavaFlowBlock(q.b(6,1,9));
        });

        q.group("LavaFlow cooling");
        q.once("punch a natural source", () -> {
            q.bind("LavaFlow");
            q.edit("Abilities.Earth.LavaFlow.ClickLandCreateSpeed", 1.0);
            var source = q.b(7,0,8);
            q.put(source, Material.LAVA);
            q.top(q.one, source);
            q.punch(q.one);
            pool = q.active(LavaFlow.class);
            spent(0);
        });
        q.until("only lava solidifies", 4, () -> {
            if (q.b(7,0,8).getType() != Material.COAL_ORE) return false;
            flowLayer(q.b(7,0,8), Material.COAL_ORE);
            q.require(cooling("LavaFlow") && pool.getAffectedBlocks().size() == 1, "wrong cooled area");
            spent(32);
            return true;
        });
        q.once("removal returns natural lava", () -> {
            pool.remove();
            var source = q.b(7,0,8);
            q.require(clean(source, Material.LAVA) && !LavaFlow.isLavaFlowBlock(source)
                    && pool.getAffectedBlocks().isEmpty(), "cooled source not restored");
        });

        q.group("LavaFlow radial");
        q.once("hold over a safe platform", () -> {
            q.bind("LavaFlow");
            q.edit("Abilities.Earth.LavaFlow.ShiftRadius", 1.75);
            q.edit("Abilities.Earth.LavaFlow.ShiftFlowSpeed", 1.0);
            q.edit("Abilities.Earth.LavaFlow.ShiftRemoveSpeed", 2.0);
            q.sneak(q.one, true);
            pool = q.active(LavaFlow.class);
            spent(0);
        });
        q.until("spread around the platform", 5, () -> {
            if (pool.getAffectedBlocks().isEmpty()) return false;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                var cell = q.b(7 + dx, 0, 4 + dz);
                if (dx * dz != 0) flowLayer(cell, Material.LAVA);
                else q.require(clean(cell, Material.STONE), "platform melted");
            }
            q.require(!cooling("LavaFlow") && pool.getAffectedBlocks().size() == 4, "early radial cooldown");
            spent(32);
            return true;
        });
        q.once("release retains pool and starts cooldown", () -> {
            q.sneak(q.one, false);
            q.require(cooling("LavaFlow") && pool.isRemoving() && pool.getAffectedBlocks().size() == 4,
                    "release lost the pool or skipped recovery");
            spent(32);
        });
        q.once("second press during cooldown retires the pool", () -> {
            q.sneak(q.one, true);
            q.require(!q.live("LavaFlow") && pool.isRemoved(), "second press did not retire radial cast");
            spent(32);
        });
        q.until("radial ring restored", 6, () -> {
            if (!pool.getAffectedBlocks().isEmpty()) return false;
            for (int dx : new int[]{-1, 1}) for (int dz : new int[]{-1, 1})
                q.require(clean(q.b(7 + dx,0,4 + dz), Material.STONE), "radial residue");
            return true;
        });
    }

    private void legacySurge() {
        q.group("LavaSurge legacy controls");
        q.once("stock binds reject all three legacy names", () -> {
            q.require(Bukkit.dispatchCommand(q.one, "b bind LavaFlow 1")
                    && "LavaFlow".equals(q.bp(q.one).getBoundAbilityName()), "ordinary lava bind failed");
            for (String name : List.of("LavaSurge", "LavaSurgeWall", "LavaSurgeWave")) {
                q.require(Bukkit.dispatchCommand(q.one, "b bind " + name + " 1")
                        && "LavaFlow".equals(q.bp(q.one).getBoundAbilityName()), "legacy bind displaced LavaFlow: " + name);
            }
            q.slot(q.one, 2);
            Block source = q.b(7,0,8);
            q.put(source, Material.LAVA);
            q.top(q.one, source);
            q.sneak(q.one, true);
            q.punch(q.one);
            q.sneak(q.one, false);
            q.require(!q.live("LavaSurge") && !q.live("LavaSurgeWall") && !q.live("LavaSurgeWave")
                    && clean(source, Material.LAVA), "unbound gestures started a legacy surge");
            spent(0);
        });
        q.once("public wall helper prepares and launches an external wave", () -> {
            q.slot(q.one, 1);
            Block source = q.b(7,0,8);
            q.top(q.one, source);
            // An addon may mark a real source without casting the selected LavaFlow.
            BlockSource.update(q.one, ClickType.SHIFT_DOWN);
            q.require(source.equals(BlockSource.getLavaSourceBlock(q.one, 20, ClickType.SHIFT_DOWN)),
                    "missing lava gesture source");
            q.require(!new LavaSurge(q.one).isStarted() && !q.live("LavaSurge"), "wrong slot admitted surge");
            LavaSurgeWall.form(q.one);
            externalWave = q.active(LavaSurgeWave.class);
            q.require(!externalWave.isProgressing() && source.equals(externalWave.getSourceBlock())
                    && clean(source, Material.LAVA), "external preparation changed the source");
            q.top(q.one, q.b(7,0,14));
            LavaSurgeWave.launch(q.one);
            var layer = TempBlock.get(source);
            q.require(externalWave.isProgressing() && externalWave.getTargetDirection().getZ() > .9
                    && layer != null && layer.isExposed() && layer.getAbility().orElse(null) == externalWave
                    && LavaSurgeWave.isBlockWave(source) && !EarthPassive.canPhysicsChange(source)
                    && !EarthPassive.canFlowFromTo(source, q.b(7,0,9)), "wave did not claim and protect its source");
            // A second wall request during launch must not acquire a second layer.
            var wall = new LavaSurgeWall(q.one);
            q.require(!wall.isStarted() && q.active(LavaSurgeWave.class) == externalWave
                    && TempBlock.get(source) == layer && TempBlock.getAll(source).size() == 1, "duplicate lava lease");
        });
        // Normal progress requires the wave's own bind. No slot injection or permission override.
        q.until("unbound external wave retires and releases physics", 4, () -> {
            if (q.live("LavaSurgeWave")) return false;
            Block source = q.b(7,0,8);
            q.require(externalWave.isRemoved() && externalWave.getWaveBlocks().isEmpty()
                    && !LavaSurgeWave.isBlockWave(source) && clean(source, Material.LAVA)
                    && EarthPassive.canPhysicsChange(source) && EarthPassive.canFlowFromTo(source, q.b(7,0,9))
                    && LavaSurgeWall.getAffectedBlocks().isEmpty() && LavaSurgeWall.getWallBlocks().isEmpty()
                    && LavaSurge.getAllFallingBlocks().isEmpty() && clean(q.b(7,0,9), Material.STONE),
                    "legacy surge leaked a layer, flow guard or projectile");
            return true;
        });
    }

    private void extract() {
        // Use an otherwise unused wall cell. A committed Extraction receipt remembers this location.
        q.group("Extraction");
        q.once("protected quartz stays in place", () -> {
            q.bind("Extraction");
            q.edit("Abilities.Earth.Extraction.TripleLootChance", 100.0);
            q.edit("Abilities.Earth.Extraction.Cooldown", 2000L);
            var ore = q.b(3,2,19);
            q.put(ore, Material.NETHER_QUARTZ_ORE);
            q.face(q.one, q.at(3.5,1,15.5), q.mid(ore));
            q.protect(ore);
            q.sneak(q.one, true);
            q.sneak(q.one, false);
            q.protect(null);
            q.require(!q.live("Extraction") && !cooling("Extraction") && q.one.getInventory().isEmpty()
                    && clean(ore, Material.NETHER_QUARTZ_ORE), "protected ore used");
            spent(0);
        });
        q.once("start return without debiting ore", this::beginExtraction);
        q.until("ore in flight remains unpaid", 4, this::oreMoved);
        q.once("permission revoked before delivery", () -> q.permission(q.one, "bending.ability.Extraction", false));
        q.until("lost permission aborts without granting loot", 5, () -> {
            if (q.live("Extraction")) return false;
            q.require(clean(q.b(3,2,19), Material.NETHER_QUARTZ_ORE) && q.one.getInventory().isEmpty()
                    && !cooling("Extraction") && !Extraction.hasPending(q.one.getUniqueId()), "denied extraction settled");
            spent(0);
            q.permission(q.one, "bending.ability.Extraction", true);
            return true;
        });
        q.once("retry the same quartz", this::beginExtraction);
        q.until("visible return before delivery", 4, this::oreMoved);
        q.until("one reward and one debit on arrival", 8, () -> {
            if (q.live("Extraction")) return false;
            var ore = q.b(3,2,19);
            q.require(clean(ore, Material.NETHERRACK) && cooling("Extraction")
                    && !Extraction.hasPending(q.one.getUniqueId()), "missing substrate, cooldown or unsettled receipt");
            int count = 0;
            for (var item : q.one.getInventory().getStorageContents()) if (item != null && !item.getType().isAir()) {
                q.require(item.getType() == Material.QUARTZ, "unexpected reward " + item.getType());
                count += item.getAmount();
            }
            q.require(count == 3 && q.world.getNearbyEntities(q.mid(ore), 2, 3, 6,
                    e -> e instanceof Item && e.isValid()).isEmpty(), "expected exactly three stored quartz, got " + count);
            spent(9);
            return true;
        });
    }

    private void beginExtraction() {
        q.sneak(q.one, true);
        var cast = q.active(Extraction.class);
        q.sneak(q.one, false);
        var ore = q.b(3,2,19);
        q.require(ore.equals(cast.getOriginBlock()) && BlockSource.reservedMiningClick(q.one, ore),
                "did not reserve the selected ore");
        oreStart = cast.getLocation().getZ();
        q.require(oreStart > 18 && clean(ore, Material.NETHER_QUARTZ_ORE), "return did not start at the ore face");
        spent(0);
    }

    private boolean oreMoved() {
        var head = q.active(Extraction.class).getLocation();
        q.require(clean(q.b(3,2,19), Material.NETHER_QUARTZ_ORE) && !cooling("Extraction")
                && q.one.getInventory().isEmpty(), "reward or debit before arrival");
        spent(0);
        return head.getZ() < oreStart - .25 && head.getZ() > q.one.getEyeLocation().getZ() + .5;
    }

    private boolean fall(Player player, int blocks) {
        player.setFallDistance(blocks);
        try {
            var fall = new EntityDamageEvent(player, EntityDamageEvent.DamageCause.FALL,
                    DamageSource.builder(DamageType.FALL).build(), 3);
            Bukkit.getPluginManager().callEvent(fall);
            return fall.isCancelled();
        } finally { player.setFallDistance(0); }
    }

    private void density() {
        q.group("DensityShift");
        q.once("isolate earth fall protection and deny the passive", () -> {
            for (Player p : List.of(q.one, q.two)) q.bp(p).getElements().removeIf(element -> element != Element.EARTH);
            q.permission(q.one, "bending.ability.DensityShift", false);
            q.require(!fall(q.one, 8) && clean(q.b(7,0,4), Material.STONE), "denied landing softened");
            q.permission(q.one, "bending.ability.DensityShift", true);
        });
        q.once("small landing prevents damage without changing earth", () -> {
            q.require(fall(q.one, 3) && DensityShift.getSandBlocks().isEmpty()
                    && clean(q.b(7,0,4), Material.STONE), "small landing changed terrain or took damage");
        });
        q.once("large landings soften only supported permitted cells", () -> {
            var protectedCell = q.b(8,0,4);
            q.protect(protectedCell);
            q.put(q.b(6,-1,4), Material.AIR);
            q.require(fall(q.one, 8) && fall(q.two, 8), "missing fall protection");
            for (Block floor : List.of(q.b(7,0,4), q.b(12,0,13)))
                q.require(floor.getType() == Material.SAND && DensityShift.isPassiveSand(floor), "missing owned sand");
            q.require(clean(protectedCell, Material.STONE) && clean(q.b(6,0,4), Material.STONE)
                    && clean(q.b(7,0,7), Material.STONE), "protected, unsupported or distant earth changed");
            spent(0);
        });
        q.once("withdraw one owner's sand without disturbing the other", () -> {
            DensityShift.revertOwned(q.one.getUniqueId());
            q.require(clean(q.b(7,0,4), Material.STONE) && DensityShift.isPassiveSand(q.b(12,0,13)),
                    "wrong ownership on sand release");
            DensityShift.revertOwned(q.two.getUniqueId());
            q.require(clean(q.b(12,0,13), Material.STONE) && DensityShift.getSandBlocks().isEmpty(),
                    "orphan passive sand");
        });
    }

    private void door(boolean open) {
        for (int y = 1; y <= 2; y++) {
            Block cell = q.b(7,y,8);
            q.require(cell.getType() == Material.IRON_DOOR && cell.getBlockData() instanceof Door door
                    && door.getHalf() == (y == 1 ? Bisected.Half.BOTTOM : Bisected.Half.TOP)
                    && door.isOpen() == open && !TempBlock.isTempBlock(cell), "wrong door half at y=" + y);
        }
    }

    private void ferro() {
        q.group("FerroControl");
        q.once("aim at top half with another move bound", () -> {
            q.bind("AirBlade");
            q.edit("Abilities.Earth.Metal.Passive.FerroControl.Cooldown", 2000L);
            for (int y = 1; y <= 2; y++) {
                Block cell = q.b(7,y,8);
                q.put(cell, Material.IRON_DOOR);
                var door = (Door) Material.IRON_DOOR.createBlockData();
                door.setHalf(y == 1 ? Bisected.Half.BOTTOM : Bisected.Half.TOP);
                cell.setBlockData(door, false);
            }
            q.aim(q.one, q.mid(q.b(7,2,8)));
            door(false);
            q.protect(q.b(7,1,8));
            q.sneak(q.one, true);
            q.active("FerroControl");
        });
        q.until("protected lower half blocks both writes", 8, () -> {
            door(false);
            q.require(!cooling("FerroControl"), "protected pair started cooldown");
            if (q.live("FerroControl")) return false;
            q.sneak(q.one, false);
            q.protect(null);
            return true;
        });
        q.once("repeat on accessible pair", () -> {
            q.sneak(q.one, true);
            q.active("FerroControl");
            door(false);
        });
        q.once("pull travels before the door opens", () -> {
            q.active("FerroControl");
            door(false);
            q.require(!cooling("FerroControl"), "door cooldown before contact");
        });
        q.until("both halves open together on arrival", 8, () -> {
            if (q.live("FerroControl")) {
                door(false);
                return false;
            }
            door(true);
            q.require(cooling("FerroControl"), "door did not recover");
            q.sneak(q.one, false);
            spent(0);
            return true;
        });
    }

    private void dome(boolean blocked) {
        q.group(blocked ? "EarthDomeOthers obstruction" : "EarthDomeOthers");
        q.once("select RaiseEarth on real ground", () -> {
            q.bind("RaiseEarth");
            q.bp(q.one).getAbilities().put(2, "Shockwave");
            q.face(q.two, q.at(7.5,1,12.5), null);
            if (blocked) q.protect(q.b(7,0,8));
            q.edit("Abilities.Earth.EarthDome.Duration", 750L);
            q.edit("Abilities.Earth.EarthDome.Height", 3);
            q.edit("Abilities.Earth.EarthDome.Speed", 20.0);
            var source = q.b(7,0,6);
            q.top(q.one, source);
            q.use(q.one, source);
            q.require(!q.live("RaiseEarth") && !q.live("EarthDomeOthers"), "premature column or ripple");
            spent(0);
        });
        // A block use suppresses the paired air swing until the next scheduler callback.
        // Select the new slot on that tick and send a fresh punch on the following tick.
        q.once("switch to Shockwave with the projected recipe primed", () -> {
            q.slot(q.one, 2);
            var recipe = ComboManager.getComboAbilities().get("EarthDomeOthers");
            var inputs = ComboManager.getRecentlyUsedAbilities(q.one, 1);
            q.require(recipe != null && recipe.getAbilities().size() == 2 && inputs.size() == 1
                    && inputs.getFirst().equalsWithoutTime(recipe.getAbilities().getFirst()),
                    "missing projected opener, history=" + inputs);
        });
        q.once("Shockwave punch launches one prepaid projected dome", () -> {
            q.require(!BendingListener.getRightClickPlayers().contains(q.one.getUniqueId()), "swing still suppressed");
            q.punch(q.one);
            if (!q.live("EarthDomeOthers")) q.log("DOME history=" + ComboManager.getRecentlyUsedAbilities(q.one, 2)
                    + " sharedCooldown=" + cooling("EarthDome") + " support=" + q.b(7,0,4).getType()
                    + " permitted=" + q.one.hasPermission("bending.ability.EarthDomeOthers"));
            var ripple = q.active("EarthDomeOthers");
            q.require(ripple.getLocation().getBlockZ() == 4 && cooling("EarthDome")
                    && !q.live("Shockwave") && !q.live("EarthDomeHidden"), "wrong ripple origin or shared cooldown");
            spent(24);
        });
        q.until("ripple travels before any column rises", 4, () -> {
            var tip = q.active("EarthDomeOthers").getLocation();
            q.require(!q.live("RaiseEarth") && clean(q.b(9,1,12), Material.AIR), "instant remote dome");
            return tip.getBlockZ() > 4 && tip.getBlockZ() < 8;
        });
        q.until("ripple consumed", 12, () -> !q.live("EarthDomeOthers"));
        if (blocked) {
            q.once("protected support ends the trail without a dome", () -> {
                q.require(!q.live("EarthDomeHidden") && !q.live("RaiseEarth")
                        && clean(q.b(7,0,8), Material.STONE) && clean(q.b(9,1,12), Material.AIR), "crossed protection");
                spent(24);
            });
            return;
        }
        // Both rings always sample the positive X axis. Their jitter is less than a third of a block.
        q.until("raise staggered rings centered on the target", 16, () -> {
            Block inner = q.b(9,3,12), outer = q.b(10,2,12);
            if (inner.getType() != Material.STONE || outer.getType() != Material.STONE) return false;
            q.require(TempBlock.isTempBlock(inner) && TempBlock.isTempBlock(outer)
                    && clean(q.b(10,3,12), Material.AIR) && clean(q.b(7,1,12), Material.AIR)
                    && clean(q.b(9,1,4), Material.AIR), "wrong target, height or ownership");
            spent(24);
            return true;
        });
        q.until("all columns restore terrain", 48, () -> {
            if (q.live("RaiseEarth") || q.live("EarthDomeHidden")) return false;
            for (int x = 4; x <= 10; x++) for (int z = 9; z <= 15; z++) for (int y = -2; y <= 3; y++)
                if (!clean(q.b(x,y,z), y <= 0 ? Material.STONE : Material.AIR)) return false;
            return true;
        });
    }

    private void listening() {
        q.group("Ground Listening");
        q.once("aim down and position a runner ahead", () -> {
            q.bind("Tremorsense");
            q.edit("Abilities.Earth.Tremorsense.Listening.Duration", 9);
            var position = q.at(7.5,1,4.5);
            position.setPitch(90);
            q.face(q.one, position, null);
            q.face(q.two, q.at(7.5,1,8.9), null);
        });
        q.until("listener and tracked runner both grounded", 15, () -> q.one.isOnGround()
                && q.two.isOnGround() && q.two.getTrackedBy().contains(q.one) && Tremorsense.listeningAim(q.one));
        q.once("hold sneak and punch at natural support", () -> {
            q.log("LISTEN_BEGIN");
            q.sneak(q.one, true);
            q.punch(q.one);
            q.require(cooling("GroundListening") && !cooling("Tremorsense")
                    && BlockSource.reservedMiningClick(q.one, q.b(7,0,4)), "missing independent listening cooldown");
            cue("No strong vibration.");
            spent(12);
        });
        q.once("walking across cells gives no sprint cue", () -> {
            crossing(11, false);
            crossing(10, false);
            cue("No strong vibration.");
        });
        q.once("one sprint crossing alone is insufficient", () -> {
            crossing(10, true);
            cue("No strong vibration.");
        });
        q.once("second connected crossing gives the bearing", () -> {
            crossing(9, true);
            q.two.setSprinting(false);
            cue("Strong vibration ahead.");
            q.protect(q.b(7,1,6));
            cue("No strong vibration.");
            q.protect(null);
            cue("Strong vibration ahead.");
            spent(12);
        });
        q.until("one reading expires while still held", 10, () -> {
            if (reading() != null) return false;
            q.log("LISTEN_END");
            q.punch(q.one);
            q.require(cooling("GroundListening") && reading() == null, "listening restarted during cooldown");
            spent(12);
            q.sneak(q.one, false);
            return true;
        });

        q.group("Ground Listening interruption");
        q.once("aim at the floor", () -> {
            q.bind("Tremorsense");
            q.top(q.one, q.b(7,0,4));
        });
        q.until("standing before listening", 12, () -> Tremorsense.listeningAim(q.one));
        q.once("change slots during a paid reading", () -> {
            q.sneak(q.one, true);
            q.punch(q.one);
            q.require(reading() != null, "reading did not start");
            q.slot(q.one, 2);
            q.require(reading() == null && cooling("GroundListening"), "slot change failed to interrupt");
            q.sneak(q.one, false);
            spent(12);
        });
    }

    private void crossing(int boundary, boolean sprint) {
        q.two.setSprinting(sprint);
        var move = new PlayerMoveEvent(q.two, q.at(7.5,1,boundary + .1), q.at(7.5,1,boundary - .1));
        Bukkit.getPluginManager().callEvent(move);
        q.require(!move.isCancelled(), "runner movement refused");
    }

    // Only the private message exposes a reading. Observe the actual live cue without injecting steps
    // into the ability, changing the listener's state, or requiring a network client in this fixture.
    private Object reading() {
        if (!q.live("Tremorsense")) return null;
        try {
            var field = Tremorsense.class.getDeclaredField("listening");
            field.setAccessible(true);
            return field.get(q.active(Tremorsense.class));
        } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }

    private void cue(String expected) {
        var current = reading();
        q.require(current != null, "missing active ground reading");
        try {
            var method = current.getClass().getDeclaredMethod("cue");
            method.setAccessible(true);
            var message = method.invoke(current);
            q.require(expected.equals(message), "expected " + expected + " got " + message);
        } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
}
