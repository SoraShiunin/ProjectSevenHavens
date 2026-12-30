package com.projectsevenhavens.spirit.ability.water;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.UiColors;


import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

import org.bukkit.DyeColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.util.DamageHandler;
import com.projectsevenhavens.util.MovementHandler;
import com.projectsevenhavens.waterbending.blood.BloodControl;
import com.projectsevenhavens.waterbending.blood.Bloodbending;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.WaterAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.util.ChatUtil;

public abstract class SpiritConversion extends WaterAbility {
    // Reserve before any hooks run, including AbilityStartEvent, which precedes core registration.
    private static final Map<UUID, SpiritConversion> ACTIVE = new HashMap<>();
    private final boolean light;
    private boolean preparing, cancelled, closing, settling;
    private EffectTravel.Flight energy;
    private World castWorld;
    private int castSlot;
    private LivingEntity target;
    private boolean setElement;
    private double maximumHealthRatio;
    private int effectDuration, effectLevel, playerEffectDuration, playerEffectLevel;
    private double damage, playerDamage;
    private long chargeTicks;
    private final double[] pathPlan = new double[2];
    private final double[] orbit = new double[4];

    SpiritConversion(Player caster, boolean light) {
        super(caster);
        this.light = light;
    }

    protected final void prepare(Player caster) {
        var gate2103 = BloodGate.SpiritConversion_prepare_gate1.observe(bPlayer == null);
        if (gate2103.probe == 2) gate2103 = gate2103.observe(ACTIVE.putIfAbsent(caster.getUniqueId(), this) != null);
        if (gate2103.accept()) return;
        castWorld = caster.getWorld();
        castSlot = caster.getInventory().getHeldItemSlot();
        boolean accepted = false;
        try {
            int[] checks = new int[10];
            int count = BloodRules.soulpatch_prepare(checks);
            Location eye = null;
            LivingEntity selected = null;
            for (int i = 0; i < count; i++) {
                switch (checks[i]) {
                    case 1 -> { if (!ownsGesture()) return; }
                    case 2 -> { if (!bPlayer.canBend(this)) return; }
                    case 3 -> {
                        configureCast();
                        eye = GeneralMethods.getBendingEye(caster);
                    }
                    case 4 -> { if (!Double.isFinite(range()) || !loaded(eye)) return; }
                    case 5 -> {
                        var hit = castWorld.rayTraceEntities(eye, eye.getDirection(), range(), pathPlan[0],
                                entity -> entity instanceof LivingEntity living && eligible(living));
                        if (hit == null || !(hit.getHitEntity() instanceof LivingEntity living)) return;
                        selected = living;
                    }
                    case 6 -> {
                        target = selected;
                        energy = new EffectTravel.Flight(eye, pathPlan[1]);
                    }
                    case 7 -> {
                        preparing = true;
                        try { start(false); } finally { preparing = false; }
                    }
                    case 8 -> accepted = isStarted() && valid();
                    default -> throw new IllegalStateException("Unknown conversion step");
                }
            }
        } finally {
            if (!accepted) {
                ACTIVE.remove(caster.getUniqueId(), this);
                var effectGate395 = BloodGate.SpiritConversion_prepare_effect1.observe(isStarted());
                if (effectGate395.probe == 2) effectGate395 = effectGate395.observe(isRemoved());
                if (effectGate395.accept()) remove();
            }
        }
    }

    private void configureCast() {
        var config = SpiritModule.getConfig();
        String path = "Abilities.Spirits.Water." + getName() + ".";
        long[] clock = new long[1];
        long duration = BloodRules.drain_prepare(config.getLong(path + "Duration", BloodTuning.Read_SpiritConversion_Duration), clock, pathPlan);
        double[] bounds = {config.getDouble(path + "Range", BloodTuning.Read_SpiritConversion_Range), config.getDouble(path + "MaximumHealthRatio", BloodTuning.Read_SpiritConversion_MaximumHealthRatio)};
        int[] effects = {config.getInt(path + "PotionDuration", BloodTuning.Read_SpiritConversion_PotionDuration), config.getInt(path + "PotionLevel", BloodTuning.Read_SpiritConversion_PotionLevel),
                config.getInt(path + "PlayerPotionDuration", BloodTuning.Read_SpiritConversion_PlayerPotionDuration), config.getInt(path + "PlayerPotionLevel", BloodTuning.Read_SpiritConversion_PlayerPotionLevel)};
        chargeTicks = BloodRules.spirits_conversion(light, duration, config.getLong(path + "Charge", clock[0]), bounds, effects);
        configure(bounds[0], duration, config.getLong(path + "Cooldown", BloodTuning.Read_SpiritConversion_Cooldown));
        setElement = config.getBoolean(path + "SetElement", BloodTuning.Read_SpiritConversion_SetElement);
        maximumHealthRatio = bounds[1];
        effectDuration = effects[0];
        effectLevel = effects[1];
        playerEffectDuration = effects[2];
        playerEffectLevel = effects[3];
        damage = config.getDouble(path + "Damage", BloodTuning.Read_SpiritConversion_Damage);
        playerDamage = config.getDouble(path + "PlayerDamage", BloodTuning.Read_SpiritConversion_PlayerDamage);
    }

    private static SpiritConversion current(Player owner) {
        SpiritConversion cast = ACTIVE.get(owner.getUniqueId());
        return cast != null && cast.player == owner ? cast : null;
    }

    public static void slotChanged(Player owner, int newSlot) {
        SpiritConversion cast = current(owner);
        var effectGate396 = BloodGate.SpiritConversion_slotChanged_effect1.observe(cast != null);
        if (effectGate396.probe == 2) effectGate396 = effectGate396.observe(cast.castSlot != newSlot);
        if (effectGate396.accept()) cast.cancel();
    }

    public static void bindingChanged(Player owner, int oneBasedSlot, String replacement) {
        SpiritConversion cast = current(owner);
        var effectGate397 = BloodGate.SpiritConversion_bindingChanged_effect1.observe(cast != null);
        if (effectGate397.probe == 2) effectGate397 = effectGate397.observe(cast.castSlot + 1 == oneBasedSlot);
        if (effectGate397.probe == 3) effectGate397 = effectGate397.observe(cast.getName().equalsIgnoreCase(replacement));
        if (effectGate397.accept()) cast.cancel();
    }

    public static void leave(Player owner) {
        SpiritConversion cast = current(owner);
        if (cast != null) cast.cancel();
    }

    private void cancel() {
        // A start callback may invalidate the gesture before CoreAbility registers it.
        if (isStarted()) remove();
        else cancelled = true;
    }

    @Override public void remove() {
        if (player == null) return;
        int action = BloodRules.spirits_conversion_close(false, settling, closing, preparing, isStarted());
        if (action == 0) return;
        if (action == 1) {
            cancelled = true;
            return;
        }
        closing = true;
        try {
            super.remove();
        } finally {
            ACTIVE.remove(player.getUniqueId(), this);
        }
    }

    private boolean ownsGesture() {
        var policy = BloodGate.SpiritConversion_ownsGesture;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> cancelled;
                case 2 -> closing;
                case 3 -> current(player) == this;
                case 4 -> isEnabled();
                case 5 -> player.isOnline();
                case 6 -> player.isValid();
                case 7 -> player.isDead();
                case 8 -> player.hasMetadata("NPC");
                case 9 -> player.getGameMode() != GameMode.SPECTATOR;
                case 10 -> player.getWorld() == castWorld;
                case 11 -> BendingPlayer.getBendingPlayer(player) == bPlayer;
                case 12 -> player.getInventory().getHeldItemSlot() == castSlot;
                case 13 -> MultiAbilityManager.hasMultiAbilityBound(player);
                case 14 -> getName().equalsIgnoreCase(bPlayer.getAbilities().get(castSlot + 1));
                case 15 -> canCastHere();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private boolean valid() {
        var decision979 = BloodGate.SpiritConversion_valid_decision1.observe(BloodRules.spirits_conversion_time(getRunningTicks(), duration(), false, chargeTicks, false));
        if (decision979.probe == 2) decision979 = decision979.observe(ownsGesture());
        if (decision979.probe == 3) decision979 = decision979.observe(bPlayer.canBendIgnoreCooldowns(this));
        if (decision979.probe == 4) decision979 = decision979.observe(eligible(target));
        if (decision979.probe == 5) decision979 = decision979.observe(current(player) == this);
        if (decision979.probe == 6) decision979 = decision979.observe(closing);
        return decision979.accept();
    }

    private boolean canCastHere() {
        Location origin = player.getLocation();
        var decision980 = BloodGate.SpiritConversion_canCastHere_decision1.observe(loaded(origin));
        if (decision980.probe == 2) decision980 = decision980.observe(GeneralMethods.isRegionProtectedFromBuild(this, origin));
        return decision980.accept();
    }

    private static boolean loaded(Location point) {
        World world = point.getWorld();
        return world != null && point.getBlockY() >= world.getMinHeight() && point.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(point)
                && world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4);
    }

    private boolean eligible(LivingEntity living) {
        if (living == null || living.getWorld() != castWorld || player.getWorld() != castWorld
                || !Double.isFinite(range())) return false;
        return reachable(this, living, light, true,
                living.getLocation().distanceSquared(player.getLocation()), range(), range());
    }

    /** Direct and area conversions differ in shape, but share the same sight and protection checks. */
    public static boolean reachable(CoreAbility cast, LivingEntity living, boolean light) {
        return reachable(cast, living, light, false, 0, 0, 0);
    }

    private static boolean reachable(CoreAbility cast, LivingEntity living, boolean light, boolean direct,
                                     double distanceSquared, double range, double liveRange) {
        int[] checks = new int[7];
        int count = BloodRules.finalsymbiosis_contact(direct, distanceSquared, range, liveRange, light, checks);
        if (count == 0) return false;
        Player player = cast.getPlayer();
        var gate2104 = BloodGate.SpiritConversion_reachable_gate1.observe(player == null);
        if (gate2104.probe == 2) gate2104 = gate2104.observe(cast.isRemoved());
        if (gate2104.accept()) return false;
        World castWorld = player.getWorld();
        if (living instanceof Player recipient) {
            var liveBranch607 = BloodGate.SpiritConversion_reachable_branch1.observe(recipient.isOnline());
            if (liveBranch607.probe == 2) liveBranch607 = liveBranch607.observe(recipient.getGameMode() == GameMode.SPECTATOR);
            if (liveBranch607.accept()) return false;
        }
        var gate2105 = BloodGate.SpiritConversion_reachable_gate2.observe(living == null);
        if (gate2105.probe == 2) gate2105 = gate2105.observe(living == player);
        if (gate2105.probe == 3) gate2105 = gate2105.observe(living instanceof ArmorStand);
        if (gate2105.probe == 4) gate2105 = gate2105.observe(living.isValid());
        if (gate2105.probe == 5) gate2105 = gate2105.observe(living.isDead());
        if (gate2105.probe == 6) gate2105 = gate2105.observe(living.getWorld() != castWorld);
        if (gate2105.probe == 7) gate2105 = gate2105.observe(player.canSee(living));
        if (gate2105.probe == 8) gate2105 = gate2105.observe(living.hasMetadata("NPC"));
        if (gate2105.probe == 9) gate2105 = gate2105.observe(living.hasMetadata("citizens_npc"));
        if (gate2105.probe == 10) gate2105 = gate2105.observe(living.hasMetadata("BendingImmunity"));
        if (gate2105.accept()) return false;
        Location feet = living.getLocation();
        var box = living.getBoundingBox();
        var center = box.getCenter();
        double[] point = {center.getX(), center.getY(), center.getZ()};
        boolean requireHarm = BloodRules.drain_contact(light, box.getHeight(), point);
        Location contact = new Location(castWorld, point[0], point[1], point[2]);
        Location eye = player.getEyeLocation();
        for (int i = 0; i < count; i++) {
            boolean allowed = switch (checks[i]) {
                case BloodRules.FINALSYMBIOSIS_OP_FEET -> loaded(feet);
                case BloodRules.FINALSYMBIOSIS_OP_EYES -> loaded(living.getEyeLocation());
                case BloodRules.FINALSYMBIOSIS_OP_RAY -> clear(eye, contact);
                case BloodRules.FINALSYMBIOSIS_OP_SIGHT -> player.hasLineOfSight(living);
                case BloodRules.FINALSYMBIOSIS_OP_BUILD_FEET -> !GeneralMethods.isRegionProtectedFromBuild(cast, feet);
                case BloodRules.FINALSYMBIOSIS_OP_BUILD_CONTACT -> !GeneralMethods.isRegionProtectedFromBuild(cast, contact);
                case BloodRules.FINALSYMBIOSIS_OP_HARM -> !requireHarm || Methods.canHarm(cast, living);
                default -> false;
            };
            if (!allowed) return false;
        }
        return true;
    }

    private static boolean clear(Location from, Location to) {
        if (!loaded(from) || !loaded(to) || from.getWorld() != to.getWorld()) return false;
        World world = from.getWorld();
        // Check the bounded contact area first. Bukkit block rays can load missing chunks.
        int[] chunks = new int[4];
        double[] ray = new double[4];
        boolean trace = BloodRules.haunt_sight(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), chunks, ray);
        for (int x = chunks[0]; x <= chunks[1]; x++) {
            for (int z = chunks[2]; z <= chunks[3]; z++) if (!world.isChunkLoaded(x, z)) return false;
        }
        var decision981 = BloodGate.SpiritConversion_clear_decision1.observe(trace);
        if (decision981.probe == 2) decision981 = decision981.observe(world.rayTraceBlocks(from, new org.bukkit.util.Vector(ray[0], ray[1], ray[2]), ray[3], FluidCollisionMode.NEVER, true) == null);
        return decision981.accept();
    }

    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.SpiritConversion.consumesSustainedStamina; }

    @Override
    public void progress() {
        if (settling) return;
        var gate2106 = BloodGate.SpiritConversion_progress_gate1.observe(player.isSneaking());
        if (gate2106.probe == 2) gate2106 = gate2106.observe(valid());
        if (gate2106.accept()) {
            remove();
            return;
        }
        long elapsed = getRunningTicks();
        if (!energy.deliver(this, target, light ? Particle.END_ROD : Particle.WITCH)) return;
        long progress = BloodRules.haunt_orbit(elapsed, chargeTicks, light, orbit);
        boolean ready = orbit[2] != 0;
        if (progress >= 0) {
            ChatUtil.sendActionBar(getElement().getColor() + getName() + " " + UiColors.TITLE
                    + progress + "%"
                    + (ready ? UiColors.DIVIDER + " | " + UiColors.POSITIVE + "Ready" : ""), player);
        }
        double angle = orbit[0];
        Location point = target.getLocation().add(Math.cos(angle) * orbit[3], orbit[1], Math.sin(angle) * orbit[3]);
        var gate2107 = BloodGate.SpiritConversion_progress_gate2.observe(loaded(point));
        if (gate2107.probe == 2) gate2107 = gate2107.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
        if (gate2107.accept()) {
            (light ? SpiritPalette.LIGHT : SpiritPalette.DARK).conversion(point, ready);
        }
    }

    /** Called only for an accepted sneak-up. Polling a lost gesture must never commit a cast. */
    public static void release(Player owner) {
        SpiritConversion cast = current(owner);
        if (cast == null) return;
        int action = BloodRules.spirits_conversion_close(true, cast.settling, cast.closing, cast.preparing, cast.isStarted());
        if (action == 0) return;
        if (action == 1) {
            cast.cancel();
            return;
        }
        cast.settling = true;
        try {
            var decision982 = BloodGate.SpiritConversion_release_decision1.observe(BloodRules.spirits_conversion_time(cast.getRunningTicks(), cast.duration(), true, cast.chargeTicks, cast.energy.arrived()));
            if (decision982.probe == 2) decision982 = decision982.observe(cast.valid());
            if (decision982.probe == 3) decision982 = decision982.observe(Stamina.spend(cast, false));
            if (decision982.accept()) return;
            try {
                cast.applyConversion();
            } finally {
                cast.bPlayer.addCooldown(cast);
            }
        } finally {
            cast.remove();
        }
    }

    private void applyConversion() {
        if (!valid()) return;
        Location at = target.getLocation();
        boolean playerTarget = target instanceof Player;
        var recipient = new Recipient(this, target, light, this::valid);
        int[] settings = {effectDuration, effectLevel, playerEffectDuration, playerEffectLevel};
        int particles = BloodRules.spirits_conversion_result(playerTarget, setElement, settings);
        int[] effects = new int[3];
        double fallback = BloodRules.drain_effects(light, playerTarget, damage, playerDamage, settings, effects);
        var gate2108 = BloodGate.SpiritConversion_applyConversion_gate1.observe(particles != 0);
        if (gate2108.probe == 2) gate2108 = gate2108.observe(recipient.convert(maximumHealthRatio));
        if (gate2108.accept()) {
            feedback(at, FEEDBACK[effects[0]], particles);
            return;
        }
        var gate2109 = BloodGate.SpiritConversion_applyConversion_gate2.observe(recipient.fallback(settings[0], settings[1], fallback));
        if (gate2109.probe == 2) gate2109 = gate2109.observe(target.getWorld() == castWorld);
        if (gate2109.probe == 3) gate2109 = gate2109.observe(target.isDead());
        if (gate2109.probe == 4) gate2109 = gate2109.observe(valid());
        if (gate2109.accept()) {
            feedback(target.getBoundingBox().getCenter().toLocation(castWorld), FEEDBACK[effects[1]], effects[2]);
        }
    }

    private static final Particle[] FEEDBACK = {Particle.PORTAL, Particle.FIREWORK, Particle.WITCH};

    private void feedback(Location point, Particle particle, int count) {
        var gate2110 = BloodGate.SpiritConversion_feedback_gate1.observe(current(player) == this);
        if (gate2110.probe == 2) gate2110 = gate2110.observe(closing);
        if (gate2110.probe == 3) gate2110 = gate2110.observe(player.getWorld() == castWorld);
        if (gate2110.probe == 4) gate2110 = gate2110.observe(loaded(point));
        if (gate2110.probe == 5) gate2110 = gate2110.observe(GeneralMethods.isRegionProtectedFromBuild(this, point));
        if (gate2110.accept()) {
            castWorld.spawnParticle(particle, point, count, .35, .45, .35, .025);
        }
    }

    /** One locked recipient. Recheck the owning gesture and its particular hitbox after callbacks. */
    public record Recipient(CoreAbility cast, LivingEntity target, boolean light, BooleanSupplier valid) {
        public boolean fallback(int ticks, int level, double damage) {
            if (!valid.getAsBoolean()) return false;
            int[] grants = new int[3];
            int count = BloodRules.haunt_fallback(light, damage, grants);
            if (count == 0) return false;
            var gate2111 = BloodGate.SpiritConversion_fallback_gate1.observe(count < 0);
            if (gate2111.probe == 2) gate2111 = gate2111.observe(DamageHandler.damageEntityConfirmed(target, damage, cast));
            if (gate2111.accept()) return false;
            for (int i = 0; i < Math.abs(count); i++) {
                if (!valid.getAsBoolean()) return count < 0;
                PotionEffectType type = switch (grants[i]) {
                    case 0 -> PotionEffectType.REGENERATION;
                    case 1 -> PotionEffectType.HASTE;
                    case 2 -> PotionEffectType.SPEED;
                    case 3 -> PotionEffectType.SLOWNESS;
                    default -> throw new IllegalStateException("Unknown conversion effect");
                };
                target.addPotionEffect(new PotionEffect(type, ticks, level));
            }
            return true;
        }

        private boolean canTransform(double maximumHealthRatio) {
            var gate2112 = BloodGate.SpiritConversion_canTransform_gate1.observe(valid.getAsBoolean());
            if (gate2112.probe == 2) gate2112 = gate2112.observe(Methods.canHarm(cast, target));
            if (gate2112.probe == 3) gate2112 = gate2112.observe(cast.isRemoved());
            if (gate2112.accept()) return false;
            Player player = cast.getPlayer();
            if (target.getWorld() != player.getWorld()) return false;
            boolean human = target instanceof Player;
            double clearance = BloodRules.drain_transform(human,
                    human ? 0 : target.getLocation().distanceSquared(player.getLocation()));
            if (clearance < 0) return false;
            Location eye = player.getEyeLocation();
            var gate2113 = BloodGate.SpiritConversion_canTransform_gate2.observe(AirMovementRoute.clear(cast, eye, target.getEyeLocation().toVector().subtract(eye.toVector()), clearance));
            if (gate2113.probe == 2) gate2113 = gate2113.observe(valid.getAsBoolean());
            if (gate2113.accept()) return false;
            var health = target.getAttribute(Attribute.MAX_HEALTH);
            var decision983 = BloodGate.SpiritConversion_canTransform_decision1.observe(health != null);
            if (decision983.probe == 2) decision983 = decision983.observe(BloodRules.primal_transform(target.getHealth(), health.getValue(), maximumHealthRatio));
            return decision983.accept();
        }

        private enum ConversionStep { UNBOUND, TRANSFORM, SWITCH, REPLACEABLE, SPAWN, STILL, COMMIT }

        public boolean convert(double maximumHealthRatio) {
            int[] plan = new int[7];
            int count = BloodRules.haunt_convert(target instanceof Player, plan);
            ConversionStep[] steps = ConversionStep.values();
            Location origin = null;
            LivingEntity next = null;
            Entity replacement = null;
            boolean finished = false;
            try {
                for (int i = 0; i < count; i++) {
                    switch (steps[plan[i]]) {
                        case UNBOUND -> {
                            if (MultiAbilityManager.hasMultiAbilityBound((Player) target)) return false;
                        }
                        case TRANSFORM -> {
                            if (!canTransform(maximumHealthRatio)) return false;
                        }
                        case SWITCH -> {
                            BendingPlayer bending = BendingPlayer.getBendingPlayer((Player) target);
                            var decision984 = BloodGate.SpiritConversion_convert_decision1.observe(bending != null);
                            if (decision984.probe == 2) decision984 = decision984.observe(bending.spiritSwitch().apply(light));
                            return decision984.accept();
                        }
                        case REPLACEABLE -> {
                            if (!canReplaceMob(target, light)) return false;
                        }
                        case SPAWN -> {
                            origin = target.getLocation();
                            replacement = origin.getWorld().spawnEntity(origin.clone(), replacementType(target, light));
                            if (!(replacement instanceof LivingEntity living)) return false;
                            next = living;
                        }
                        case STILL -> {
                            var gate2114 = BloodGate.SpiritConversion_convert_gate1.observe(stillAt(target, origin));
                            if (gate2114.probe == 2) gate2114 = gate2114.observe(stillAt(next, origin));
                            if (gate2114.accept()) return false;
                        }
                        case COMMIT -> {
                            if (next instanceof Sheep sheep) {
                                DyeColor[] colors = {DyeColor.PINK, DyeColor.LIGHT_BLUE, DyeColor.WHITE};
                                sheep.setColor(colors[ThreadLocalRandom.current().nextInt(colors.length)]);
                            }
                            next.setRemoveWhenFarAway(target.getRemoveWhenFarAway());
                            next.setPersistent(target.isPersistent());
                            target.remove();
                            finished = true;
                        }
                    }
                }
                return finished;
            } finally {
                var effectGate398 = BloodGate.SpiritConversion_convert_effect1.observe(finished);
                if (effectGate398.probe == 2) effectGate398 = effectGate398.observe(replacement != null);
                if (effectGate398.accept()) replacement.remove();
            }
        }
    }

    private static boolean stillAt(LivingEntity entity, Location origin) {
        var policy = BloodGate.SpiritConversion_stillAt;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> entity.isValid();
                case 2 -> entity.isDead();
                case 3 -> entity.getWorld() == origin.getWorld();
                case 4 -> loaded(origin);
                case 5 -> entity.getLocation().distanceSquared(origin) < 1e-8;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private static boolean canReplaceMob(LivingEntity target, boolean light) {
        if (!BloodRules.spirits_conversion_mob(light, target instanceof Monster, target instanceof Animals,
                target instanceof Villager, target instanceof Allay, target.isInvulnerable(), target.getCustomName() != null,
                target.isInsideVehicle(), target instanceof Tameable pet && pet.isTamed(),
                target instanceof Mob mob && mob.isLeashed(), target instanceof Villager villager && villager.getVillagerExperience() > 0,
                switch (target.getType()) {
                    case WITHER, ENDER_DRAGON, WARDEN, ELDER_GUARDIAN -> true;
                    default -> false;
                })) return false;
        var decision985 = BloodGate.SpiritConversion_canReplaceMob_decision1.observe(MovementHandler.isStopped(target));
        if (decision985.probe == 2) decision985 = decision985.observe(Bloodbending.isBloodbent(target));
        if (decision985.probe == 3) decision985 = decision985.observe(BloodControl.held(target));
        if (decision985.probe == 4) decision985 = decision985.observe(target.getPassengers().isEmpty());
        if (decision985.probe == 5) decision985 = decision985.observe(target.getScoreboardTags().isEmpty());
        if (decision985.probe == 6) decision985 = decision985.observe(target.getPersistentDataContainer().isEmpty());
        if (decision985.accept()) return false;
        if (target instanceof InventoryHolder holder) {
            for (ItemStack item : holder.getInventory().getContents()) if (!empty(item)) return false;
        }
        var gear = target.getEquipment();
        if (gear == null) return true;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            var gate2115 = BloodGate.SpiritConversion_canReplaceMob_gate1.observe(slot != EquipmentSlot.HAND);
            if (gate2115.probe == 2) gate2115 = gate2115.observe(empty(gear.getItem(slot)));
            if (gate2115.accept()) return false;
        }
        ItemStack held = gear.getItemInMainHand();
        return empty(held) || BloodRules.spirits_conversion_weapon(held.getAmount(), held.hasItemMeta(),
                gear.getItemInMainHandDropChance(), switch (target.getType()) {
                    case SKELETON, STRAY, BOGGED -> true;
                    default -> false;
                }, target.getType() == EntityType.ZOMBIFIED_PIGLIN, held.getType() == org.bukkit.Material.BOW,
                held.getType() == org.bukkit.Material.GOLDEN_SWORD);
    }

    private static boolean empty(ItemStack item) {
        var policy = BloodGate.SpiritConversion_empty;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> item == null;
                case 2 -> item.getType().isAir();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    // Each hostile entry is followed by its purified counterpart. This table
    // deliberately does not rely on EntityType ordinal values.
    private static final java.util.List<EntityType> SPECIES = java.util.List.of(
            EntityType.ZOMBIE_VILLAGER, EntityType.VILLAGER, EntityType.ZOMBIFIED_PIGLIN, EntityType.PIG,
            EntityType.SKELETON, EntityType.COW, EntityType.STRAY, EntityType.RABBIT,
            EntityType.HUSK, EntityType.CHICKEN, EntityType.DROWNED, EntityType.DOLPHIN,
            EntityType.WITCH, EntityType.CAT, EntityType.VEX, EntityType.ALLAY, EntityType.SHEEP);

    private static EntityType replacementType(LivingEntity target, boolean light) {
        int kind = BloodRules.primal_species(light, SPECIES.indexOf(target.getType()));
        if (kind >= 0) return SPECIES.get(kind);
        return SPECIES.get(BloodRules.drain_species(ThreadLocalRandom.current().nextInt(100)));
    }

    @Override public String getAuthor() { return "Prride"; }
    @Override public Location getLocation() { return target == null ? null : target.getLocation(); }
    protected abstract void configure(double range, long duration, long cooldown);
    protected abstract double range();
    protected abstract long duration();
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritConversion.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritConversion.isHarmlessAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritConversion.isExplosiveAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.SpiritConversion.isIgniteAbility; }
}
