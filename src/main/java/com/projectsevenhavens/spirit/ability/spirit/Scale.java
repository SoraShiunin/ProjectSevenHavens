package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.PersistentMobSize;
import com.projectsevenhavens.util.ActionBar;
import com.projectsevenhavens.util.DamageHandler;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Mob;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.util.Vector;

/** Wilds' persistent size adjustment, separate from the self-only temporary form. */
public final class Scale extends SpiritAbility {
    private static final String PATH = "Abilities.Spirits.Neutral.Scale.";
    private final long cooldown;
    private UUID mobId;
    private boolean shrink;
    private EffectTravel.Flight signal;
    private long changedAt;

    public Scale(Player player, Mob mob, boolean shrink) {
        this(player, mob, shrink, false);
    }

    private Scale(Player player, Mob mob, boolean shrink, boolean contact) {
        super(player);
        cooldown = BloodRules.statechange_cooldown(SpiritModule.getConfig().getLong(PATH + "Cooldown", BloodTuning.Read_Scale_Cooldown), false);
        var gate2014 = BloodGate.Scale_Scale_gate1.observe(bPlayer == null);
        if (gate2014.probe == 2) gate2014 = gate2014.observe(bPlayer.canBend(this));
        if (gate2014.probe == 3) gate2014 = gate2014.observe(valid(player, mob));
        if (gate2014.accept()) return;
        for (Scale other : getAbilities(Scale.class))
            {
                var liveBranch598 = BloodGate.Scale_open_branch1.observe(other.player == player);
                if (liveBranch598.probe == 2) liveBranch598 = liveBranch598.observe(other.signal != null);
                if (liveBranch598.accept()) return;
            }
        mobId = mob.getUniqueId();
        this.shrink = shrink;
        if (!contact) signal = new EffectTravel.Flight(player.getEyeLocation(), 1);
        var gate2015 = BloodGate.Scale_Scale_gate2.observe(beginSelection());
        if (gate2015.probe == 2) gate2015 = gate2015.observe(isRemoved());
        if (gate2015.accept()) return;
        if (contact) resize(mob);
    }

    private void resize(Mob mob) {
        var config = SpiritModule.getConfig();
        double hpCost = config.getDouble(PATH + "HealthCost", BloodTuning.Read_Scale_HealthCost);
        int foodCost = config.getInt(PATH + "FoodCost", BloodTuning.Read_Scale_FoodCost);
        double oldHealth = player.getHealth();
        int oldFood = player.getFoodLevel();
        double[] debit = new double[2];
        int[] gates = new int[7];
        if (!BloodRules.statechange_scale(oldHealth, oldFood, hpCost, foodCost, debit, gates)) { remove(); return; }
        var change = PersistentMobSize.prepare(mob, shrink, config.getDouble(PATH + "Step", BloodTuning.Read_Scale_Step));
        if (change == null) { remove(); return; }
        for (int gate : gates) {
            boolean pass = switch (gate) {
                case BloodRules.STATECHANGE_OP_VALIDATE -> valid(player, mob);
                case BloodRules.STATECHANGE_OP_PERMISSION -> bPlayer.canBend(this);
                case BloodRules.STATECHANGE_OP_SPEND -> com.projectsevenhavens.ability.util.Stamina.spend(this, false);
                case BloodRules.STATECHANGE_OP_TIME -> { changedAt = getRunningTicks(); yield true; }
                case BloodRules.STATECHANGE_OP_RECEIPT -> player.getHealth() == oldHealth && player.getFoodLevel() == oldFood;
                default -> false;
            };
            // Permission and protection hooks can end the cast on either side of payment.
            if (isRemoved()) return;
            if (!pass) { remove(); return; }
        }
        try {
            player.setHealth(debit[0]);
            player.setFoodLevel((int) debit[1]);
            if (!PersistentMobSize.apply(mob, change)) {
                refund(player, oldHealth, oldFood, debit);
                remove();
                return;
            }
        } catch (RuntimeException exception) {
            refund(player, oldHealth, oldFood, debit);
            remove();
            return;
        }
        for (Scale other : getAbilities(Scale.class))
            {
                var liveBranch599 = BloodGate.Scale_resize_branch1.observe(other != this);
                if (liveBranch599.probe == 2) liveBranch599 = liveBranch599.observe(other.player == player);
                if (liveBranch599.probe == 3) liveBranch599 = liveBranch599.observe(mobId.equals(other.mobId));
                if (liveBranch599.accept()) other.remove();
            }
        bPlayer.addCooldown(this);
        ActionBar.sendActionBar(getElement().getColor() + "Scale: " + UiColors.TITLE + Math.round(change.next() * 100) + "%", player);
    }

    private static void refund(Player player, double hp, int food, double[] debit) {
        var gate2016 = BloodGate.Scale_refund_gate1.observe(player.isOnline());
        if (gate2016.probe == 2) gate2016 = gate2016.observe(player.isDead());
        if (gate2016.accept()) return;
        if (player.getHealth() == debit[0]) player.setHealth(hp);
        if (player.getFoodLevel() == (int) debit[1]) player.setFoodLevel(food);
    }

    private static double rawRange() {
        return SpiritModule.getConfig().getDouble(PATH + "Range", BloodTuning.Read_Scale_Range);
    }

    private static boolean valid(Player player, Mob target) {
        var decision955 = BloodGate.Scale_valid_decision1.observe(player == null);
        if (decision955.probe == 2) decision955 = decision955.observe(player.isOnline());
        if (decision955.probe == 3) decision955 = decision955.observe(player.isDead());
        if (decision955.probe == 4) decision955 = decision955.observe(player.hasMetadata("NPC"));
        if (decision955.probe == 5) decision955 = decision955.observe(PersistentMobSize.eligible(target));
        if (decision955.probe == 6) decision955 = decision955.observe(player.getWorld() != target.getWorld());
        if (decision955.probe == 7) decision955 = decision955.observe(player.canSee(target));
        if (decision955.probe == 8) decision955 = decision955.observe(BloodRules.finalselfward_scale(player.getLocation().distanceSquared(target.getLocation()), rawRange(), rawRange()));
        if (decision955.accept()) return false;
        var eye = player.getEyeLocation();
        var center = target.getBoundingBox().getCenter().toLocation(player.getWorld());
        var gate2017 = BloodGate.Scale_valid_gate1.observe(GeneralMethods.isRegionProtectedFromBuild(player, "Scale", player.getLocation()));
        if (gate2017.probe == 2) gate2017 = gate2017.observe(GeneralMethods.isRegionProtectedFromBuild(player, "Scale", center));
        if (gate2017.probe == 3) gate2017 = gate2017.observe(GeneralMethods.isRegionProtectedFromBuild(player, "Scale", target.getLocation()));
        if (gate2017.accept()) return false;
        Vector direction = center.toVector().subtract(eye.toVector());
        double[] ray = {direction.getX(), direction.getY(), direction.getZ()};
        double distance = BloodRules.statechange_scale_ray(ray);
        var decision956 = BloodGate.Scale_valid_decision2.observe(distance == 0);
        if (decision956.probe == 2) decision956 = decision956.observe(eye.getWorld().rayTraceBlocks(eye, new Vector(ray[0], ray[1], ray[2]), distance, FluidCollisionMode.NEVER, true) == null);
        return decision956.accept();
    }

    @Override public void progress() {
        long age = getRunningTicks();
        var entity = mobId == null ? null : Bukkit.getEntity(mobId);
        int phase = BloodRules.statechange_scale_phase(age, changedAt, signal != null, entity instanceof Mob);
        if (phase < 0 || !(entity instanceof Mob mob) || !PersistentMobSize.eligible(mob)
                || mob.getWorld() != player.getWorld() || GeneralMethods.isRegionProtectedFromBuild(this, mob.getLocation())) {
            remove();
            return;
        }
        if (phase == 1) {
            var gate2018 = BloodGate.Scale_progress_gate1.observe(valid(player, mob));
            if (gate2018.probe == 2) gate2018 = gate2018.observe(bPlayer.canBend(this));
            if (gate2018.accept()) { remove(); return; }
            if (!signal.deliver(this, mob, Particle.END_ROD)) return;
            signal = null;
            resize(mob);
            if (isRemoved()) return;
        }
        age -= changedAt;
        var box = mob.getBoundingBox();
        double[] angles = new double[6];
        double radius = BloodRules.primal_scale_ring(age, shrink, box.getWidthX(), angles);
        var center = box.getCenter().toLocation(mob.getWorld());
        for (int i = 0; i < 6; i++) {
            double angle = angles[i];
            var at = center.clone().add(Math.cos(angle) * radius, Math.sin(angle * 2) * radius * .4, Math.sin(angle) * radius);
            if (!GeneralMethods.isRegionProtectedFromBuild(this, at))
                mob.getWorld().spawnParticle(Particle.BLOCK, at, 1, 0, 0, 0, 0,
                        SpiritPalette.SPIRIT.segment(i).createBlockData());
        }
    }

    // The persistent cast is already paid. Motes are presentation only.
    @Override public boolean consumesSustainedStamina() { return com.projectsevenhavens.util.BloodCatalog.Scale.consumesSustainedStamina; }

    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", BloodTuning.Read_Scale_Enabled); }
    @Override public String getName() { return "Scale"; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.Scale.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.Scale.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.Scale.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.Scale.isExplosiveAbility; }

    public static final class Controls implements Listener {
        // A contact without a mob claims the matching swing but cannot change a target.
        private record Pending(BendingPlayer owner, long tick, Mob mob, boolean shrink, boolean contact) {}
        private final Map<UUID, Pending> pending = new HashMap<>();

        private boolean bound(Player player) {
            var bender = BendingPlayer.getBendingPlayer(player);
            var ability = getAbility(Scale.class);
            var decision957 = BloodGate.Scale_bound_decision1.observe(bender != null);
            if (decision957.probe == 2) decision957 = decision957.observe(ability != null);
            if (decision957.probe == 3) decision957 = decision957.observe(bender.canCurrentlyBendWithWeapons());
            if (decision957.probe == 4) decision957 = decision957.observe(SelfScale.ownsModeInput(player));
            if (decision957.probe == 5) decision957 = decision957.observe(com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player));
            if (decision957.probe == 6) decision957 = decision957.observe(com.projectsevenhavens.ability.util.MultiAbilityManager.hasMultiAbilityBound(player));
            if (decision957.probe == 7) decision957 = decision957.observe(com.projectsevenhavens.BendingListener.spiritInputReserved(player, bender.getBoundAbilityName()));
            if (decision957.probe == 8) decision957 = decision957.observe("Scale".equalsIgnoreCase(bender.getBoundAbilityName()));
            if (decision957.probe == 9) decision957 = decision957.observe(bender.canBend(ability));
            return decision957.accept();
        }

        private void queue(Player player, Mob mob, boolean contact) {
            var owner = BendingPlayer.getBendingPlayer(player);
            var liveBranch600 = BloodGate.Scale_queue_branch1.observe(owner == null);
            if (liveBranch600.probe == 2) liveBranch600 = liveBranch600.observe(owner.getPlayer() != player);
            if (liveBranch600.accept()) return;
            var key = player.getUniqueId();
            long tick = getCurrentTick();
            var prior = pending.get(key);
            int action = BloodRules.finalselfward_swing(prior != null && prior.owner == owner, prior == null ? 0 : prior.tick, tick,
                    prior != null && prior.contact, prior != null && prior.mob != null, contact, mob != null);
            if (action == 0) return;
            pending.put(key, new Pending(owner, tick, mob, player.isSneaking(), contact));
            if (action == 1) return;
            Bukkit.getScheduler().runTask(SpiritModule.plugin, () -> {
                var cast = pending.get(key);
                if (cast == null) return;
                int next = BloodRules.statechange_pending(cast.owner == owner, cast.tick == tick, cast.mob != null, cast.contact);
                if (next < 0) return;
                pending.remove(key);
                var liveBranch601 = BloodGate.Scale_queue_branch2.observe(next > 0);
                if (liveBranch601.probe == 2) liveBranch601 = liveBranch601.observe(player.isOnline());
                if (liveBranch601.probe == 3) liveBranch601 = liveBranch601.observe(BendingPlayer.getBendingPlayer(player) == owner);
                if (liveBranch601.probe == 4) liveBranch601 = liveBranch601.observe(bound(player));
                if (liveBranch601.probe == 5) liveBranch601 = liveBranch601.observe(next == 2);
                if (liveBranch601.probe == 6) liveBranch601 = liveBranch601.observe(aimed(player) == cast.mob);
                if (liveBranch601.accept()) new Scale(player, cast.mob, cast.shrink, cast.contact);
            });
        }

        // Observe even a vetoed attack. Only the uncancelled HIGHEST handler can supply a real mob.
        @EventHandler(priority = EventPriority.LOWEST)
        public void observeContact(EntityDamageByEntityEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player p)
                    || event.getEntity() instanceof LivingEntity victim && DamageHandler.isReceivingDamage(victim)
                    || GeneralMethods.isFakeEvent(event)) return;
            var profile = BendingPlayer.getBendingPlayer(p);
            var effectGate377 = BloodGate.Scale_observeContact_effect1.observe(profile != null);
            if (effectGate377.probe == 2) effectGate377 = effectGate377.observe("Scale".equalsIgnoreCase(profile.getBoundAbilityName()));
            if (effectGate377.probe == 3) effectGate377 = effectGate377.observe(pending.containsKey(p.getUniqueId()));
            if (effectGate377.accept())
                queue(p, null, true);
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onSwing(PlayerAnimationEvent event) {
            var player = event.getPlayer();
            var gate2019 = BloodGate.Scale_onSwing_gate1.observe(event.getAnimationType() != PlayerAnimationType.ARM_SWING);
            if (gate2019.probe == 2) gate2019 = gate2019.observe(bound(player));
            if (gate2019.accept()) return;
            var mob = aimed(player);
            var liveBranch602 = BloodGate.Scale_onSwing_branch1.observe(mob != null);
            if (liveBranch602.probe == 2) liveBranch602 = liveBranch602.observe(valid(player, mob));
            if (liveBranch602.accept()) queue(player, mob, false);
        }

        // Pick the nearest eligible living contact before narrowing to mobs. Never aim through a player.
        private Mob aimed(Player player) {
            Location eye = GeneralMethods.getBendingEye(player);
            Vector aim = eye.getDirection();
            double radius = BloodRules.statechange_reach(rawRange(), false), nearest = Double.POSITIVE_INFINITY;
            LivingEntity chosen = null;
            for (var entity : player.getWorld().getNearbyEntities(eye, radius, radius, radius)) {
                if (!(entity instanceof LivingEntity living) || living == player || !living.isValid() || living.isDead()
                        || !player.canSee(living) || living instanceof Player other
                        && (other.getGameMode() == org.bukkit.GameMode.CREATIVE || other.getGameMode() == org.bukkit.GameMode.SPECTATOR)) continue;
                var box = living.getBoundingBox();
                var delta = box.getCenter().subtract(eye.toVector());
                double distance = delta.lengthSquared();
                var decision958 = BloodGate.Scale_aimed_decision1.observe(BloodRules.primal_scale_aim(delta.getX(), delta.getY(), delta.getZ(), aim.getX(), aim.getY(), aim.getZ(), box.getWidthX(), radius, nearest));
                if (decision958.probe == 2) decision958 = decision958.observe(GeneralMethods.isRegionProtectedFromBuild(player, "Scale", box.getCenter().toLocation(player.getWorld())));
                if (decision958.probe == 3) decision958 = decision958.observe(player.hasLineOfSight(living));
                if (decision958.accept()) continue;
                nearest = distance;
                chosen = living;
            }
            return chosen instanceof Mob mob ? mob : null;
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onMelee(EntityDamageByEntityEvent event) {
            if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player p)
                    || !(event.getEntity() instanceof Mob mob) || DamageHandler.isReceivingDamage(mob) || GeneralMethods.isFakeEvent(event)
                    || !bound(p) || !valid(p, mob)) return;
            event.setCancelled(true); // Scale replaces the melee strike on an eligible mob.
            queue(p, mob, true);
        }
    }
}
