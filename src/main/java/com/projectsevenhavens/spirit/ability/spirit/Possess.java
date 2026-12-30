package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.airbending.AirShield;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.CastTiming;
import com.projectsevenhavens.ability.util.ChargeParticles;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ActionBar;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.ability.light.Shelter;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.PossessRecoil;
import net.md_5.bungee.api.ChatColor;

public class Possess extends SpiritAbility {

    public enum State {
        CHARGING, TRAVELING, POSSESSING
    }

    private org.bukkit.World castWorld;
    private boolean closing, resolving, launching;

    private double minDamage;
    @Attribute("SelfDamage")
    private double selfDamage;
    @Attribute(Attribute.DAMAGE)
    private double damage;
    @Attribute(Attribute.RANGE)
    private double range;
    @Attribute("Durability")
    private int durability;
    @Attribute(Attribute.SPEED)
    private double speed;
    @Attribute(Attribute.COOLDOWN)
    private long cooldown;
    @Attribute(Attribute.DURATION)
    private long duration;
    @Attribute(Attribute.CHARGE_DURATION)
    private long chargeTime;

    private boolean chargeReady;
    private int breakingDurability; //The counter used to determine when the possession is broken.
    private State state = State.CHARGING;

    //Sound effect
    private final float pitch = 0F;
    private final float volume = 0.1F;

    private long possessStartTime;
    private LivingEntity target;
    private Location projection;
    private long lastResistanceTick = -1;

    private double distanceTraveled = 0;
    private final double[] travelPlan = new double[64];

    private String possessString;
    private String possessEnd;
    private String possessBreak;
    private String durabilityString;
    private String durabilityChar;

    public Possess(Player player) {
        super(player);

        var decision951 = BloodGate.Possess_Possess_decision1.observe(bPlayer == null);
        if (decision951.probe == 2) decision951 = decision951.observe(bPlayer.canBend(this));
        if (decision951.probe == 3) decision951 = decision951.observe(hasAbility(player, Possess.class));
        if (decision951.probe == 4) decision951 = decision951.observe(BloodTuning.Quota_PossessCasts.admit(getAbilities(Possess.class).size()));
        if (decision951.accept()) return;
        castWorld = player.getWorld();
        projection = player.getEyeLocation();
        setFields();
        int capacity = BloodRules.haunt_vessel(speed, range, durability);
        durability = Math.abs(capacity);
        var effectGate372 = BloodGate.Possess_Possess_effect1.observe(ownsBind());
        if (effectGate372.probe == 2) effectGate372 = effectGate372.observe(capacity > 0);
        if (effectGate372.probe == 3) effectGate372 = effectGate372.observe(beginSelection());
        if (effectGate372.probe == 4) effectGate372 = effectGate372.observe(live());
        if (effectGate372.accept()) remove();
    }

    private boolean ownsBind() {
        var saved = com.projectsevenhavens.ability.util.MultiAbilityManager.playerAbilities.get(player);
        return getName().equalsIgnoreCase((saved != null ? saved : bPlayer.getAbilities()).get(inputSlot()));
    }

    private boolean live() {
        var policy = BloodGate.Possess_live;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> isRemoved();
                case 3 -> player.isOnline();
                case 4 -> player.isDead();
                case 5 -> player.getWorld() == castWorld;
                case 6 -> ownsBind();
                case 7 -> bPlayer.canBendIgnoreBindsCooldowns(this);
                case 8 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        Possess active = getAbility(player, Possess.class);
        var effectGate373 = BloodGate.Possess_bindingChanged_effect1.observe(active != null);
        if (effectGate373.probe == 2) effectGate373 = effectGate373.observe(active.inputSlot() == slot);
        if (effectGate373.probe == 3) effectGate373 = effectGate373.observe(active.getName().equalsIgnoreCase(replacement));
        if (effectGate373.accept()) active.remove();
    }

    public static void release(Player player) {
        Possess active = getAbility(player, Possess.class);
        var liveBranch594 = BloodGate.Possess_release_branch1.observe(active != null);
        if (liveBranch594.probe == 2) liveBranch594 = liveBranch594.observe(active.state == State.CHARGING);
        if (liveBranch594.accept()) active.launch();
    }

    public static boolean sneak(Player player) {
        Possess active = getAbility(player, Possess.class);
        if (active == null) return false;
        int action = BloodRules.size_input(active.state.ordinal(), false, false, 0, 0);
        if (action == 0) return false;
        if (action == 3) active.finalBlow();
        else active.remove();
        return true;
    }

    public static void leave(Player player) {
        for (Possess active : List.copyOf(getAbilities(Possess.class))) {
            var effectGate374 = BloodGate.Possess_leave_effect1.observe(active.player == player);
            if (effectGate374.probe == 2) effectGate374 = effectGate374.observe(active.target == player);
            if (effectGate374.accept()) active.remove();
        }
    }

    @Override public boolean consumesSustainedStamina() { return BloodGate.Possess_consumesSustainedStamina.observe(state != State.CHARGING).accept(); }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Possess.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.Range");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.MaxDamage");
        this.minDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.MinDamage");
        this.selfDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.FailureSelfDamage");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Possess.Duration");
        this.chargeTime = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Possess.ChargeTime");
        this.durability = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Possess.Durability", BloodTuning.Read_Spirits_Neutral_Possess_Durability);
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.Speed");
        this.possessString = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.Possessed"));
        this.possessEnd = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.PossessionEnd"));
        this.possessBreak = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.PossessionBreak"));
        this.durabilityString = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.Durability"));
        this.durabilityChar = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.DurabilityChar"));
    }

    @Override
    public void progress() {
        var gate2003 = BloodGate.Possess_progress_gate1.observe(resolving);
        if (gate2003.probe == 2) gate2003 = gate2003.observe(launching);
        if (gate2003.probe == 3) gate2003 = gate2003.observe(closing);
        if (gate2003.probe == 4) gate2003 = gate2003.observe(isRemoved());
        if (gate2003.accept()) return;
        boolean valid = live();
        var decision952 = BloodGate.Possess_progress_decision1.observe(valid);
        if (decision952.probe == 2) decision952 = decision952.observe(state != State.POSSESSING);
        if (decision952.probe == 3) decision952 = decision952.observe(player.isSneaking());
        boolean held = decision952.accept();
        var decision953 = BloodGate.Possess_progress_decision2.observe(valid);
        if (decision953.probe == 2) decision953 = decision953.observe(state == State.TRAVELING);
        if (decision953.probe == 3) decision953 = decision953.observe(held);
        if (decision953.probe == 4) decision953 = decision953.observe(projection.getWorld().equals(player.getWorld()));
        boolean sameWorld = decision953.accept();
        int action = BloodRules.haunt_possess(state.ordinal(), valid, getRunningTicks(), chargeTime, held, sameWorld);
        switch (action) {
            case 0, 1 -> {
                chargeReady = action == 1;
                chargeDisplay();
            }
            case 2 -> travelDisplay();
            case 3 -> possessionTick();
            default -> remove();
        }
    }

    private void chargeDisplay() {
        // Only the accepted sneak-up input may launch the projection and pay for it.
        long age = getRunningTicks();
        boolean ready = chargeReady;
        ChargeParticles.gather(player.getLocation().add(0, 1, 0), age, CastTiming.ticksFromMillis(chargeTime),
                ready, 5, at -> at.getWorld().spawnParticle(ready ? Particle.FIREWORK : Particle.SMOKE, at, 1, 0, 0, 0, 0));
    }

    private void launch() {
        int[] gates = new int[3];
        int count = BloodRules.haunt_launch(state.ordinal(), launching || closing || isRemoved(), getRunningTicks(), chargeTime, gates);
        if (count == 0) return;
        launching = true;
        try {
            if (count < 0) { remove(); return; }
            for (int i = 0; i < count; i++) {
                boolean passed = gates[i] == 0 ? live() : com.projectsevenhavens.ability.util.Stamina.spend(this, false);
                if (!passed) { remove(); return; }
            }
            state = State.TRAVELING;
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_BLINDNESS, .3f, .5f);
        } finally {
            launching = false;
        }
    }

    private boolean eligible(LivingEntity victim) {
        var gate2004 = BloodGate.Possess_eligible_gate1.observe(victim == null);
        if (gate2004.probe == 2) gate2004 = gate2004.observe(victim.getWorld() != castWorld);
        if (gate2004.probe == 3) gate2004 = gate2004.observe(player.getWorld() != castWorld);
        if (gate2004.probe == 4) gate2004 = gate2004.observe(com.projectsevenhavens.util.MovementHandler.isStopped(victim));
        if (gate2004.probe == 5) gate2004 = gate2004.observe(Methods.canHarm(this, victim));
        if (gate2004.accept()) return false;
        Location eye = player.getEyeLocation();
        Vector center = victim.getBoundingBox().getCenter();
        double[] ray = new double[4];
        var decision954 = BloodGate.Possess_eligible_decision1.observe(BloodRules.gloom_target(center.getX(), center.getY(), center.getZ(), eye.getX(), eye.getY(), eye.getZ(), range, ray));
        if (decision954.probe == 2) decision954 = decision954.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, eye, new Vector(ray[0], ray[1], ray[2]), ray[3]));
        return decision954.accept();
    }

    private void travelDisplay() {
        Vector aim = GeneralMethods.getBendingEye(player).getDirection();
        double sampledRange = range;
        int count = BloodRules.gloom_flight(speed, sampledRange, distanceTraveled, aim.getX(), aim.getY(), aim.getZ(), travelPlan);
        if (count == 0) { remove(); return; }
        Vector step = new Vector(travelPlan[12], travelPlan[13], travelPlan[14]);
        var gate2005 = BloodGate.Possess_travelDisplay_gate1.observe(projection.clone().add(step).distanceSquared(player.getEyeLocation()) > travelPlan[48]);
        if (gate2005.probe == 2) gate2005 = gate2005.observe(com.projectsevenhavens.airbending.AirMovementRoute.clear(this, projection, step, travelPlan[60]));
        if (gate2005.accept()) {
            remove();
            return;
        }
        for (int i = 1; i <= count; i++) {
            double length = travelPlan[i];
            int p = 12 + i * 3;
            Location next = projection.clone().add(travelPlan[p], travelPlan[p + 1], travelPlan[p + 2]);
            if (range != sampledRange) {
                sampledRange = range;
                travelPlan[48] = BloodRules.size_reach(sampledRange, false);
            }
            var gate2006 = BloodGate.Possess_travelDisplay_gate2.observe(next.distanceSquared(player.getEyeLocation()) > travelPlan[48]);
            if (gate2006.probe == 2) gate2006 = gate2006.observe(GeneralMethods.isRegionProtectedFromBuild(this, next));
            if (gate2006.probe == 3) gate2006 = gate2006.observe(AirShield.blocksAttack(this, projection, next));
            if (gate2006.probe == 4) gate2006 = gate2006.observe(Shelter.blocksAttack(this, next));
            if (gate2006.probe == 5) gate2006 = gate2006.observe(projection.getWorld().rayTraceBlocks(projection, aim, length, org.bukkit.FluidCollisionMode.NEVER, true) != null);
            if (gate2006.accept()) { remove(); return; }
            var hit = projection.getWorld().rayTraceEntities(projection, aim, length, travelPlan[61], e -> e instanceof LivingEntity living && eligible(living));
            if (hit != null && hit.getHitEntity() instanceof LivingEntity living) { possess(living); return; }
            projection = next;
            distanceTraveled = travelPlan[48 + i];
        }
        projection.getWorld().spawnParticle(Particle.SOUL, projection, (int) travelPlan[63], travelPlan[60], travelPlan[60], travelPlan[60], 0);
        Methods.playSpiritParticles(player, projection, travelPlan[62], travelPlan[62], travelPlan[62], 0, (int) travelPlan[63]);
    }
    private static PotionEffect effect(int[] plan, int kind, int slot, LivingEntity victim) {
        int op = plan[kind];
        var type = switch (op) {
            case BloodRules.GLOOM_OP_SLOWNESS -> PotionEffectType.SLOWNESS;
            case BloodRules.GLOOM_OP_DARKNESS -> PotionEffectType.DARKNESS;
            case BloodRules.GLOOM_OP_WITHER -> PotionEffectType.WITHER;
            case BloodRules.GLOOM_OP_REGENERATION -> PotionEffectType.REGENERATION;
            case BloodRules.GLOOM_OP_RESISTANCE -> PotionEffectType.RESISTANCE;
            case BloodRules.GLOOM_OP_ABSORPTION -> PotionEffectType.ABSORPTION;
            default -> throw new IllegalStateException("Unknown Possess effect");
        };
        int power = plan[slot + 1];
        if (op == BloodRules.GLOOM_OP_ABSORPTION) power = victim.getHealth() < power ? 0 : 1;
        return new PotionEffect(type, plan[slot], power);
    }

    private void possessionTick() {
        if (!eligible(target)) { remove(); return; }
        long tick = getRunningTicks();
        int[] effects = new int[6];
        int action = BloodRules.gloom_hold(tick, possessStartTime, duration, player.isSneaking(), effects);
        if (action < 0) { finalBlow(); return; }
        if (action == 0) { remove(); return; }
        projection = target.getBoundingBox().getCenter().toLocation(castWorld);
        double[] pose = new double[2];
        if (target instanceof org.bukkit.entity.Enemy) {
            var maximum = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            double exponent = BloodRules.gloom_resistance(maximum == null ? 0 : maximum.getValue(), maximum != null, pose);
            double chance = pose[1] - Math.pow(pose[0], exponent);
            var gate2007 = BloodGate.Possess_possessionTick_gate1.observe(java.util.concurrent.ThreadLocalRandom.current().nextDouble() < chance);
            if (gate2007.probe == 2) gate2007 = gate2007.observe(breakDurability());
            if (gate2007.accept()) return;
        }
        for (int i = 0; i < 2; i++) {
            target.addPotionEffect(effect(effects, 4 + i, 2 * i, target));
            var gate2008 = BloodGate.Possess_possessionTick_gate2.observe(live());
            if (gate2008.probe == 2) gate2008 = gate2008.observe(eligible(target));
            if (gate2008.accept()) { remove(); return; }
        }
        boolean sound = BloodRules.gloom_body(target.getHeight(), target.getWidth(), action, pose);
        double yy = pose[0], xx = pose[1];

        target.getWorld().spawnParticle(Particle.WITCH, target.getLocation().add(0, yy, 0), 1, xx, yy, xx, 0);
        Methods.playSpiritParticles(player, target.getLocation().add(0, yy, 0), xx, yy, xx, 0, 1);

        if (sound) {
            player.getWorld().playSound(target.getEyeLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, this.volume, this.pitch);
        }

        ActionBar.sendActionBar(getDurabilityString(), player);
    }

    public String getDurabilityString() {
        int[] segments = new int[2];
        ChatColor color = switch (BloodRules.size_bar(breakingDurability, durability, segments)) {
            case 3 -> UiColors.POSITIVE;
            case 2 -> UiColors.TITLE;
            case 1 -> UiColors.WARNING;
            default -> UiColors.NEGATIVE;
        };

        String completed = (color + durabilityChar).repeat(segments[0])
                + (UiColors.DIVIDER + durabilityChar).repeat(segments[1]);
        return durabilityString.replace("{durability}", completed);
    }
    
    /**
     * Possess the target
     * @param entity The target to possess
     */
    private void possess(LivingEntity entity) {
        var gate2009 = BloodGate.Possess_possess_gate1.observe(live());
        if (gate2009.probe == 2) gate2009 = gate2009.observe(eligible(entity));
        if (gate2009.accept()) { remove(); return; }
        target = entity;
        projection = target.getBoundingBox().getCenter().toLocation(castWorld);
        possessStartTime = getRunningTicks();
        state = State.POSSESSING;
        if (target instanceof Player victim) ActionBar.sendActionBar(possessString, victim);
    }

    private void finalBlow() {
        var gate2010 = BloodGate.Possess_finalBlow_gate1.observe(resolving);
        if (gate2010.probe == 2) gate2010 = gate2010.observe(closing);
        if (gate2010.probe == 3) gate2010 = gate2010.observe(isRemoved());
        if (gate2010.accept()) return;
        resolving = true;
        try {
            var gate2011 = BloodGate.Possess_finalBlow_gate2.observe(live());
            if (gate2011.probe == 2) gate2011 = gate2011.observe(eligible(target));
            if (gate2011.probe == 3) gate2011 = gate2011.observe(isRemoved());
            if (gate2011.accept()) return;
            int[] effects = new int[15];
            double amount = BloodRules.gloom_blow(getRunningTicks(), possessStartTime, duration, minDamage, damage, effects);
            var gate2012 = BloodGate.Possess_finalBlow_gate3.observe(amount <= 0);
            if (gate2012.probe == 2) gate2012 = gate2012.observe(DamageHandler.damageEntityConfirmed(target, amount, this));
            if (gate2012.probe == 3) gate2012 = gate2012.observe(live());
            if (gate2012.probe == 4) gate2012 = gate2012.observe(target.getWorld() != castWorld);
            if (gate2012.accept()) return;
            long plan = BloodRules.finalmarktime_finish(target.isValid() && !target.isDead());
            for (; plan != 0; plan >>>= 4) {
                switch ((int) (plan & 15)) {
                    case BloodRules.FINALMARKTIME_OP_ELIGIBLE -> { if (!eligible(target)) return; }
                    case BloodRules.FINALMARKTIME_OP_WITHER -> target.addPotionEffect(effect(effects, 10, 0, target));
                    case BloodRules.FINALMARKTIME_OP_RECHECK -> { var liveBranch595 = BloodGate.Possess_finalBlow_branch1.observe(live());
                    if (liveBranch595.probe == 2) liveBranch595 = liveBranch595.observe(eligible(target));
                    if (liveBranch595.accept()) return; }
                    case BloodRules.FINALMARKTIME_OP_SLOW -> target.addPotionEffect(effect(effects, 11, 2, target));
                    case BloodRules.FINALMARKTIME_OP_WORLD -> { var liveBranch596 = BloodGate.Possess_finalBlow_branch2.observe(live());
                    if (liveBranch596.probe == 2) liveBranch596 = liveBranch596.observe(target.getWorld() != castWorld);
                    if (liveBranch596.accept()) return; }
                    case BloodRules.FINALMARKTIME_OP_IMPACT -> {
                        castWorld.playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_HURT, .2F, 0F);
                        castWorld.spawnParticle(Particle.SWEEP_ATTACK, target.getEyeLocation(), 1);
                        castWorld.spawnParticle(Particle.CRIT, target.getEyeLocation(), 20, .3, 1, .3, 0);
                    }
                    case BloodRules.FINALMARKTIME_OP_REGENERATE -> player.addPotionEffect(effect(effects, 12, 4, target));
                    case BloodRules.FINALMARKTIME_OP_RESIST -> { if (live()) player.addPotionEffect(effect(effects, 13, 6, target)); }
                    case BloodRules.FINALMARKTIME_OP_ABSORB -> { if (live()) player.addPotionEffect(effect(effects, 14, 8, target)); }
                    default -> throw new IllegalStateException("Unknown Possess effect phase");
                }
            }
        } finally {
            remove();
        }
    }

    public boolean breakDurability() {
        if (resolving) return false;
        long plan = BloodRules.finalmarktime_resistance(lastResistanceTick, getRunningTicks());
        for (; plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.FINALMARKTIME_OP_LIVE -> { if (!live()) return false; }
                case BloodRules.FINALMARKTIME_OP_VICTIM -> { if (!eligible(target)) return false; }
                case BloodRules.FINALMARKTIME_OP_RECOIL -> { return applyResistance(); }
                default -> throw new IllegalStateException("Unknown Possess resistance phase");
            }
        }
        return false;
    }

    private boolean applyResistance() {
        lastResistanceTick = getRunningTicks();
        int[] recoil = new int[2];
        int resolution = BloodRules.haunt_recoil(breakingDurability, durability, selfDamage, recoil);
        breakingDurability = recoil[0];
        if (resolution == 0) {
            castWorld.playSound(target.getEyeLocation(), Sound.ENTITY_PANDA_BITE, 1F, 1.5F);
            return false;
        }
        resolving = true;
        try {
            var effectGate375 = BloodGate.Possess_applyResistance_effect1.observe(resolution == 2);
            if (effectGate375.probe == 2) effectGate375 = effectGate375.observe(GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()));
            if (effectGate375.accept())
                DamageHandler.damageSelf(new PossessRecoil(this), selfDamage, true);
            if (target.getWorld() == castWorld) {
                castWorld.playSound(target.getEyeLocation(), Sound.ENTITY_VEX_DEATH, 1F, 1.5F);
                castWorld.spawnParticle(Particle.END_ROD, target.getBoundingBox().getCenter().toLocation(castWorld), recoil[1], .4, .4, .4, 0);
            }
            return true;
        } finally {
            remove();
            if (target instanceof Player victim && victim.isOnline()) ActionBar.sendActionBar(possessBreak, victim);
        }
    }

    public static boolean punchPossessing(Player player) {
        boolean resisted = false;
        for (Possess active : List.copyOf(getAbilities(Possess.class))) {
            if (active.target != player) continue;
            active.breakDurability();
            resisted = true;
        }
        return resisted;
    }

    /** Legacy listener entry point. Possession never changes game mode. */
    public static boolean stopSpectating(Player player) {
        return sneak(player);
    }

    @Override
    public void remove() {
        var gate2013 = BloodGate.Possess_remove_gate1.observe(closing);
        if (gate2013.probe == 2) gate2013 = gate2013.observe(isRemoved());
        if (gate2013.accept()) return;
        closing = true;
        try {
            var effectGate376 = BloodGate.Possess_remove_effect1.observe(state != State.CHARGING);
            if (effectGate376.probe == 2) effectGate376 = effectGate376.observe(isStarted());
            if (effectGate376.accept()) bPlayer.addCooldown(this);
            if (target instanceof Player victim && victim.isOnline()) ActionBar.sendActionBar(possessEnd, victim);
        } finally {
            super.remove();
        }
    }

    public static Possess getPossessed(Entity entity) {
        if (entity == null) return null;
        for (Possess active : getAbilities(Possess.class)) {
            var liveBranch597 = BloodGate.Possess_getPossessed_branch1.observe(active.target == entity);
            if (liveBranch597.probe == 2) liveBranch597 = liveBranch597.observe(active.closing);
            if (liveBranch597.accept()) return active;
        }
        return null;
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return isCollidable() ? projection : player == null ? null : player.getLocation();
    }

    @Override
    public String getName() {
        return "Possess";
    }

    @Override
    public String getAbilityType() {
        return OFFENSE;
    }

    @Override
    public boolean isExplosiveAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Possess.isExplosiveAbility;
    }

    @Override
    public boolean isHarmlessAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Possess.isHarmlessAbility;
    }

    @Override
    public boolean isIgniteAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Possess.isIgniteAbility;
    }

    @Override
    public boolean isSneakAbility() {
        return com.projectsevenhavens.util.BloodCatalog.Possess.isSneakAbility;
    }

    @Override
    public boolean isCollidable() {
        var policy = BloodGate.Possess_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> state == State.TRAVELING;
                case 2 -> projection != null;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    @Override
    public double getCollisionRadius() {
        return com.projectsevenhavens.util.BloodCatalog.Possess.getCollisionRadius;
    }
}
