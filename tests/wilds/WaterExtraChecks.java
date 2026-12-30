package checks;

import java.util.HashSet;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.SweatLash;
import com.projectsevenhavens.waterbending.WaterBubble;
import com.projectsevenhavens.waterbending.ice.IceShelf;
import com.projectsevenhavens.waterbending.util.WaterIntake;

/** Exercise the water gestures and passives on the two loopback players. */
final class WaterExtraChecks {
    private final WildsCheck q;
    private double before;

    private WaterExtraChecks(WildsCheck q) { this.q = q; }

    static void plan(WildsCheck q) {
        var water = new WaterExtraChecks(q);
        water.sweat();
        water.bubble();
        water.mend();
        water.shelf(true);
        water.shelf(false);
        water.swim();
        water.landing();
        water.plantSounds();
        water.swing();
    }

    private void plantSounds() {
        q.group("Plant source audio");
        q.once("compare the real plant cue to vanilla grass, adjust it, then silence it", () -> {
            q.edit("Properties.Water.PlaySound", true);
            // Same socket as the sound packets. These markers avoid measuring console flush timing.
            q.one.sendMessage("WILDS_CHECK PLANT_AUDIO_BEGIN");
            q.one.getWorld().playSound(q.at(9.125, 2.25, 4.875), org.bukkit.Sound.BLOCK_GRASS_STEP, 1, 1);
            com.projectsevenhavens.ability.WaterAbility.playPlantbendingSound(q.at(9.125, 2.25, 5.875));
            q.edit("Properties.Water.PlantSound.Volume", .5);
            q.edit("Properties.Water.PlantSound.Pitch", .75);
            com.projectsevenhavens.ability.WaterAbility.playPlantbendingSound(q.at(9.125, 2.25, 6.875));
            q.edit("Properties.Water.PlaySound", false);
            com.projectsevenhavens.ability.WaterAbility.playPlantbendingSound(q.at(9.125, 2.25, 7.875));
            q.one.sendMessage("WILDS_CHECK PLANT_AUDIO_END");
        });
    }

    private boolean cooling(String name) { return q.bp(q.one).isOnCooldown(name); }

    private void spent(int expected) {
        double cost = before - Stamina.remaining(q.one);
        q.require(Math.abs(cost - expected) < .001, "spent " + cost + ", expected " + expected);
    }

    private boolean restored(Block block, Material type) {
        return block.getType() == type && !TempBlock.owns(block) && !TempBlock.hasRecoveryRecord(block);
    }

    private void sweat() {
        q.group("SweatLash");
        q.once("refuse the charge below six drumsticks", () -> {
            q.bind("SweatLash");
            q.edit("Abilities.Water.SweatLash.Charge", 5);
            q.one.setFoodLevel(11);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.require(!q.live("SweatLash") && !cooling("SweatLash") && q.one.getFoodLevel() == 11, "hungry cast accepted");
            spent(0);
        });
        q.once("release and replenish", () -> {
            q.sneak(q.one, false);
            q.one.setFoodLevel(20);
            q.face(q.two, q.at(7.5, 1, 7.5), null);
            q.aim(q.one, q.at(7.5, 2, 7.5));
        });
        q.once("begin gathering", () -> q.sneak(q.one, true));
        q.once("an early punch cannot launch the lash", () -> {
            q.punch(q.one);
            q.require(q.active(SweatLash.class).holding() && !cooling("SweatLash")
                    && q.one.getFoodLevel() == 20, "early launch or hunger cost");
            spent(0);
        });
        q.once("let go before firing", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("SweatLash") && !cooling("SweatLash"), "charge survived release");
            spent(0);
        });
        q.once("charge again", () -> q.sneak(q.one, true));
        q.until("punch after the charge spends food and stamina once", 9, () -> {
            if (q.active("SweatLash").getRunningTicks() < 5) return false;
            q.punch(q.one);
            q.require(!q.active(SweatLash.class).holding() && cooling("SweatLash")
                    && q.one.getFoodLevel() == 16 && q.one.getSaturation() <= 16, "missing launch or hunger debit");
            spent(26);
            return true;
        });
        q.until("push the first target without damage", 8, () -> {
            q.require(q.two.getHealth() == 20 && q.hits("SweatLash", q.two) == 0, "lash caused damage");
            if (q.live("SweatLash")) return false;
            q.require(q.two.getVelocity().getZ() > .2 && q.one.getFoodLevel() == 16,
                    "missing outward impulse " + q.two.getVelocity());
            q.sneak(q.one, false);
            return true;
        });
    }

    private void bubble() {
        q.group("WaterBubble");
        Block inner = q.b(7, 0, 5), edge = q.b(7, 0, 7), guarded = q.b(8, 0, 4), remote = q.b(7, 0, 13);
        q.once("a dry hold starts for free", () -> {
            q.bind("WaterBubble");
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.require(!q.active("WaterBubble").consumesSustainedStamina(), "dry pocket draining");
        });
        q.once("cancel the empty pocket", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("WaterBubble"), "empty pocket survived");
            spent(0);
            for (Block block : Set.of(inner, edge, guarded, remote)) q.put(block, Material.WATER);
            q.protect(guarded);
        });
        q.once("hold near water", () -> q.sneak(q.one, true));
        q.until("spend on the first displacement", 7, () -> {
            var cast = q.active("WaterBubble");
            if (!WaterBubble.isAir(inner)) {
                spent(0);
                return false;
            }
            q.require(inner.getType().isAir() && TempBlock.get(inner).getAbility().orElse(null) == cast
                    && cast.consumesSustainedStamina() && restored(edge, Material.WATER), "incorrect initial pocket");
            spent(16);
            return true;
        });
        q.until("grow past protected water and detach", 9, () -> {
            q.require(restored(guarded, Material.WATER), "displaced protected water");
            if (!WaterBubble.isAir(edge)) return false;
            q.sneak(q.one, false);
            q.require(!q.active("WaterBubble").consumesSustainedStamina(), "detached bubble draining");
            q.face(q.one, q.at(7.5, 1, 12.5), null);
            return true;
        });
        q.until("the outer cell refills before the center", 5, () -> {
            q.require(WaterBubble.isAir(inner) && restored(remote, Material.WATER), "pocket moved or collapsed at once");
            return restored(edge, Material.WATER);
        });
        q.until("refill the whole pocket", 10, () -> !q.live("WaterBubble")
                && restored(inner, Material.WATER) && restored(edge, Material.WATER) && restored(guarded, Material.WATER));
    }

    private void mend() {
        q.group("Mend");
        q.once("start a short healing charge", () -> {
            q.bind("Mend");
            q.edit("Abilities.Water.Mend.ChargeTicks", 4);
            q.edit("Abilities.Water.Mend.DurationTicks", 50);
            q.edit("Abilities.Water.Mend.HealingAmplifier", 0);
            q.edit("Abilities.Water.Mend.HungerAmplifier", 1);
            q.one.setHealth(12);
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.active("Mend");
        });
        q.once("early release cannot heal or charge", () -> {
            q.sneak(q.one, false);
            q.require(!q.live("Mend") && !cooling("Mend") && !q.one.hasPotionEffect(PotionEffectType.REGENERATION)
                    && !q.one.hasPotionEffect(PotionEffectType.HUNGER), "early effect");
            spent(0);
        });
        q.once("hold again", () -> q.sneak(q.one, true));
        q.until("release once after charging", 11, () -> {
            if (q.active("Mend").getRunningTicks() < 7) return false;
            spent(0);
            q.require(q.one.getHealth() == 12 && !cooling("Mend"), "healing before release");
            q.sneak(q.one, false);
            var cost = q.one.getPotionEffect(PotionEffectType.HUNGER);
            var healing = q.one.getPotionEffect(PotionEffectType.REGENERATION);
            q.require(!q.live("Mend") && cooling("Mend") && cost != null && cost.getAmplifier() == 1
                    && healing != null && healing.getAmplifier() == 0, "missing hunger, healing or cooldown");
            spent(20);
            return true;
        });
        q.until("regenerate health while natural regeneration is disabled", 5, () -> q.one.getHealth() > 12);
    }

    private void shelf(boolean cancel) {
        q.group(cancel ? "IceShelf interrupted" : "IceShelf");
        Block source = q.b(7, 0, 6), wall = q.b(7, 2, 11), step = q.b(7, 2, 10);
        Set<Block> wake = new HashSet<>();
        q.once("select pool", () -> {
            q.bind("IceShelf");
            q.put(source, Material.WATER);
            q.put(wall, Material.STONE);
            q.aim(q.one, q.at(7.5, .89, 6.5));
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.require(q.active("IceShelf").getLocation().getBlock().equals(source), "missed selection");
        });
        q.once("releasing sneak preserves the selection", () -> {
            q.sneak(q.one, false);
            q.require(q.active(IceShelf.class).holding() && !cooling("IceShelf"), "selection lost");
            spent(0);
            q.aim(q.one, q.mid(wall));
        });
        q.once("punch the wall face", () -> {
            q.punch(q.one);
            q.require(q.active("IceShelf").getLocation().getBlock().equals(step) && restored(step, Material.AIR),
                    "wrong wall face or instant shelf");
            spent(0);
        });
        q.until("follow the moving water before it freezes", 16, () -> {
            var cast = q.active(IceShelf.class);
            Location head = WaterIntake.head(cast);
            if (cast.holding()) {
                spent(0);
                q.require(!cooling("IceShelf") && step.getType() != Material.ICE, "shelf paid before arrival");
                if (head != null && TempBlock.owns(head.getBlock())) {
                    q.require(head.getBlock().getType() == Material.WATER, "missing physical stream");
                    wake.add(head.getBlock());
                }
                if (!cancel || wake.size() < 2) return false;
                q.put(wall, Material.AIR);
                return true;
            }
            q.require(!cancel && wake.size() >= 3 && head == null && step.getType() == Material.ICE
                    && TempBlock.get(step).getAbility().orElse(null) == cast && cooling("IceShelf"), "missing paid shelf");
            spent(18);
            q.put(wall, Material.AIR);
            return true;
        });
        q.until("loss of the wall releases all temporary cells", 4, () -> {
            if (q.live("IceShelf")) return false;
            q.require(restored(step, Material.AIR) && restored(source, Material.WATER)
                    && wake.stream().allMatch(b -> restored(b, Material.AIR)), "lost source or stranded shelf water");
            q.require(cooling("IceShelf") != cancel, "wrong shelf recovery");
            if (cancel) spent(0);
            return true;
        });
    }

    private void swim() {
        q.group("FastSwim");
        q.once("enter deep water with an empty slot", () -> {
            for (int x = 6; x <= 8; x++) for (int y = -3; y <= 0; y++) for (int z = 6; z <= 11; z++)
                q.put(q.b(x, y, z), Material.WATER);
            q.face(q.one, q.at(7.5, -2, 8.5), q.at(7.5, .1, 15.5));
        });
        q.until("submerge the swimmer", 5, () -> q.one.isInWater());
        q.once("hold sneak to swim", () -> {
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.active("FastSwim");
        });
        q.until("near-level aim holds depth", 5, () -> {
            Vector swim = q.one.getVelocity();
            if (swim.getZ() < .4) return false;
            q.require(Math.abs(swim.getY()) < .02, "depth drift " + swim);
            q.aim(q.one, q.one.getEyeLocation().add(0, 4, 5));
            return true;
        });
        q.until("tilt up to climb and let go to stop", 5, () -> {
            Vector climb = q.one.getVelocity();
            if (climb.getY() < .2 || climb.getZ() < .2) return false;
            q.sneak(q.one, false);
            q.require(!q.live("FastSwim"), "passive survived release");
            spent(0);
            q.one.setVelocity(new Vector());
            return true;
        });
        q.once("no new thrust after release", () -> q.require(Math.abs(q.one.getVelocity().getZ()) < .01, "extra swim thrust"));
    }

    private void landing() {
        q.group("HydroSink");
        q.once("water surfaces cushion a waterbender only while the passive is enabled", () -> {
            // Exclude GracefulDescent and DensityShift from the same fall handler.
            var profile = q.bp(q.one);
            profile.getElements().clear();
            profile.getElements().add(Element.WATER);
            profile.getSubElements().clear();
            before = Stamina.remaining(q.one);
            fall(Material.STONE, false);
            fall(Material.GRASS_BLOCK, false);
            fall(Material.WET_SPONGE, true);
            fall(Material.SNOW_BLOCK, true);
            fall(Material.WATER, true);
            var sink = CoreAbility.getAbility("HydroSink");
            profile.setIndividualPassive(sink, false);
            try {
                landingEvent("water with HydroSink disabled", false);
            } finally {
                profile.setIndividualPassive(sink, true);
            }
            landingEvent("water with HydroSink restored", true);
            q.put(q.b(7, 0, 4), Material.STONE);
            spent(0);
        });
        q.once("natural ice requires icebending but exposed temporary ice cushions on contact", () -> {
            var profile = q.bp(q.one);
            fall(Material.ICE, false);
            profile.getSubElements().add(Element.ICE);
            try {
                landingEvent("natural ice with icebending", true);
            } finally {
                profile.getSubElements().remove(Element.ICE);
            }
            Block floor = q.b(7, 0, 4);
            q.put(floor, Material.STONE);
            var ice = new TempBlock(floor, Material.ICE.createBlockData());
            try {
                q.require(ice.isExposed(), "temporary ice not installed");
                landingEvent("exposed temporary ice", true);
                var cover = new TempBlock(floor, Material.COBBLESTONE.createBlockData());
                try {
                    q.require(cover.isExposed() && !ice.isExposed(), "ice not covered");
                    landingEvent("temporary ice under stone", false);
                } finally {
                    cover.revertBlock();
                }
                q.require(ice.isExposed(), "ice not uncovered");
                landingEvent("uncovered temporary ice", true);
            } finally {
                ice.revertBlock();
            }
            q.require(restored(floor, Material.STONE), "landing left temporary terrain");
            landingEvent("restored stone", false);
            spent(0);
        });
    }

    private void fall(Material type, boolean safe) {
        q.put(q.b(7, 0, 4), type);
        landingEvent(type.name(), safe);
    }

    private void landingEvent(String surface, boolean safe) {
        var event = new EntityDamageEvent(q.one, EntityDamageEvent.DamageCause.FALL,
                DamageSource.builder(DamageType.FALL).build(), 3);
        Bukkit.getPluginManager().callEvent(event);
        q.require(event.isCancelled() == safe && (safe || event.getDamage() == 3),
                surface + " fall cancelled=" + event.isCancelled() + " damage=" + event.getDamage());
    }

    private void swing() {
        q.group("VineSwing");
        Block log = q.b(7, 7, 8);
        q.once("grow from a branch overhead", () -> {
            q.bind("VineSwing");
            q.put(log, Material.BIRCH_LOG);
            q.aim(q.one, q.mid(log));
            before = Stamina.remaining(q.one);
            q.sneak(q.one, true);
            q.active("VineSwing");
        });
        q.until("cancel before the vine catches", 5, () -> {
            var tip = q.active("VineSwing").getLocation();
            if (tip.getY() > q.floor + 6.5) return false;
            q.sneak(q.one, false);
            q.require(!q.live("VineSwing") && !cooling("VineSwing") && q.one.getVelocity().getZ() < .01, "early pull");
            spent(0);
            return true;
        });
        q.once("grow the vine again", () -> {
            q.aim(q.one, q.mid(log));
            q.sneak(q.one, true);
        });
        q.until("the completed vine lifts the player toward the log", 11, () -> {
            q.active("VineSwing");
            if (!cooling("VineSwing")) {
                spent(0);
                return false;
            }
            Vector motion = q.one.getVelocity();
            q.require(q.elapsed >= 3 && motion.getY() > .1 && motion.getZ() > .1 && motion.length() <= .901,
                    "instant or invalid catch " + motion);
            spent(22);
            q.sneak(q.one, false);
            return true;
        });
        q.until("release the vine and leave the branch intact", 5, () -> !q.live("VineSwing")
                && q.displays() == 0 && restored(log, Material.BIRCH_LOG));
    }
}
