package com.projectsevenhavens.spirit.ability.spirit;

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

    private String possessString;
    private String possessEnd;
    private String possessBreak;
    private String durabilityString;
    private String durabilityChar;

    public Possess(Player player) {
        super(player);

        if (bPlayer == null || !bPlayer.canBend(this) || hasAbility(player, Possess.class)
                || getAbilities(Possess.class).size() >= 256) return;
        castWorld = player.getWorld();
        projection = player.getEyeLocation();
        setFields();
        if (ownsBind() && Double.isFinite(speed) && speed > 0 && Double.isFinite(range) && range > 0
                && beginSelection() && !live()) remove();
    }

    private boolean ownsBind() {
        var saved = com.projectsevenhavens.ability.util.MultiAbilityManager.playerAbilities.get(player);
        return getName().equalsIgnoreCase((saved != null ? saved : bPlayer.getAbilities()).get(inputSlot()));
    }

    private boolean live() {
        return !closing && !isRemoved() && player.isOnline() && !player.isDead() && player.getWorld() == castWorld
                && ownsBind() && bPlayer.canBendIgnoreBindsCooldowns(this) && !isRemoved();
    }

    public static void bindingChanged(Player player, int slot, String replacement) {
        Possess active = getAbility(player, Possess.class);
        if (active != null && active.inputSlot() == slot && !active.getName().equalsIgnoreCase(replacement)) active.remove();
    }

    public static void release(Player player) {
        Possess active = getAbility(player, Possess.class);
        if (active != null && active.state == State.CHARGING) active.launch();
    }

    public static boolean sneak(Player player) {
        Possess active = getAbility(player, Possess.class);
        if (active == null || active.state == State.CHARGING) return false;
        if (active.state == State.POSSESSING) active.finalBlow();
        else active.remove();
        return true;
    }

    public static void leave(Player player) {
        for (Possess active : List.copyOf(getAbilities(Possess.class))) {
            if (active.player == player || active.target == player) active.remove();
        }
    }

    @Override public boolean consumesSustainedStamina() { return state != State.CHARGING; }

    private void setFields() {
        this.cooldown = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Possess.Cooldown");
        this.range = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.Range");
        this.damage = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.MaxDamage");
        this.minDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.MinDamage");
        this.selfDamage = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.FailureSelfDamage");
        this.duration = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Possess.Duration");
        this.chargeTime = SpiritModule.getConfig().getLong("Abilities.Spirits.Neutral.Possess.ChargeTime");
        this.durability = SpiritModule.getConfig().getInt("Abilities.Spirits.Neutral.Possess.Durability", 8);
        this.speed = SpiritModule.getConfig().getDouble("Abilities.Spirits.Neutral.Possess.Speed");
        this.possessString = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.Possessed"));
        this.possessEnd = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.PossessionEnd"));
        this.possessBreak = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.PossessionBreak"));
        this.durabilityString = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.Durability"));
        this.durabilityChar = ChatUtil.color(SpiritModule.getConfig().getString("Language.Abilities.Spirit.Possess.DurabilityChar"));
        this.durability = Math.clamp(durability, 1, 100);
    }

    @Override
    public void progress() {
        if (resolving || launching || closing || isRemoved()) return;
        if (!live()) {
            remove();
        }
        else if (state == State.CHARGING) {
            chargeDisplay();
        } else if (state == State.TRAVELING) {
            travelDisplay();
        } else {
            possessionTick();
        }
    }

    /**
     * Called every tick while charging. Displays particles and plays sounds.
     */
    private void chargeDisplay() {
        long charge = getRunningTicks() * 50L;
        // Only the accepted sneak-up input may launch the projection and pay for it.
        if (!player.isSneaking() || getRunningTicks() >= 200) remove();
        else player.getWorld().spawnParticle(charge >= chargeTime ? Particle.FIREWORK : Particle.SMOKE, player.getEyeLocation(), 2,.1,.1,.1,0);
    }

    private void launch() {
        if (launching || closing || isRemoved() || state != State.CHARGING) return;
        launching = true;
        try {
            if (getRunningTicks() * 50L < chargeTime || getRunningTicks() > 200 || !live()
                    || !com.projectsevenhavens.ability.util.Stamina.spend(this, false) || !live()) {
                remove();
                return;
            }
            state = State.TRAVELING;
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_BLINDNESS, .3f, .5f);
        } finally {
            launching = false;
        }
    }

    private boolean eligible(LivingEntity victim) {
        if (victim == null || victim.getWorld() != castWorld || player.getWorld() != castWorld
                || com.projectsevenhavens.util.MovementHandler.isStopped(victim)
                || !Methods.canHarm(this, victim)) return false;
        Location eye = player.getEyeLocation();
        Vector delta = victim.getBoundingBox().getCenter().subtract(eye.toVector());
        return delta.lengthSquared() <= Math.pow(Math.min(32, range) + 1, 2)
                && com.projectsevenhavens.airbending.AirMovementRoute.clear(this, eye, delta, .08);
    }

    private void travelDisplay() {
        if (player.isSneaking() || !projection.getWorld().equals(player.getWorld())) { remove(); return; }
        Vector aim = GeneralMethods.getBendingEye(player).getDirection();
        double step = Math.min(speed, 1.5);
        if (!Double.isFinite(step) || !(step > 0) || distanceTraveled + step > range
                || projection.clone().add(aim.clone().multiply(step)).distanceSquared(player.getEyeLocation()) > Math.pow(Math.min(32, range), 2)
                || !com.projectsevenhavens.airbending.AirMovementRoute.clear(this, projection, aim.clone().multiply(step), .12)) {
            remove();
            return;
        }
        for (double d = 0; d < step;) {
            double length = Math.min(.15, step - d);
            Location next = projection.clone().add(aim.clone().multiply(length));
            if (next.distanceSquared(player.getEyeLocation()) > Math.pow(Math.min(32, range), 2)
                    || GeneralMethods.isRegionProtectedFromBuild(this, next)
                    || AirShield.blocksAttack(this, projection, next) || Shelter.blocksAttack(this, next)
                    || projection.getWorld().rayTraceBlocks(projection, aim, length, org.bukkit.FluidCollisionMode.NEVER, true) != null) { remove(); return; }
            var hit = projection.getWorld().rayTraceEntities(projection, aim, length, .35, e -> e instanceof LivingEntity living && eligible(living));
            if (hit != null && hit.getHitEntity() instanceof LivingEntity living) { possess(living); return; }
            projection = next;
            distanceTraveled += length;
            d += length;
        }
        projection.getWorld().spawnParticle(Particle.SOUL, projection, 2,.12,.12,.12,0);
        Methods.playSpiritParticles(player, projection, .15,.15,.15,0,2);
    }
    private void possessionTick() {
        if (!eligible(target)) { remove(); return; }
        if (getRunningTicks() - possessStartTime >= durationTicks()) { finalBlow(); return; }
        if (player.isSneaking()) { remove(); return; }
        projection = target.getBoundingBox().getCenter().toLocation(castWorld);
        if (target instanceof org.bukkit.entity.Enemy) {
            var maximum = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            double health = maximum == null ? 20 : maximum.getValue();
            double chance = 1 - Math.pow(.996, Math.clamp(health + 1, 1, 100));
            if (java.util.concurrent.ThreadLocalRandom.current().nextDouble() < chance && breakDurability()) return;
        }
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 1));
        if (!live() || !eligible(target)) { remove(); return; }
        target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20, 1));
        if (!live() || !eligible(target)) { remove(); return; }
        double yy = target.getHeight() / 2D;
        double xx = (target.getWidth() * 1.2) / 2D;

        target.getWorld().spawnParticle(Particle.WITCH, target.getLocation().add(0, yy, 0), 1, xx, yy, xx, 0);
        Methods.playSpiritParticles(player, target.getLocation().add(0, yy, 0), xx, yy, xx, 0, 1);

        if (getRunningTicks() % 5 == 0) {
            player.getWorld().playSound(target.getEyeLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, this.volume, this.pitch);
        }

        ActionBar.sendActionBar(getDurabilityString(), player);
    }

    private long durationTicks() {
        return Math.clamp(com.projectsevenhavens.ability.util.CastTiming.ticksFromMillis(duration), 1, 1200);
    }

    public String getDurabilityString() {
        double percentage = 1 - ((double) breakingDurability) / ((double) durability);
        double bigPercentage = percentage * 100;
        ChatColor color = ChatColor.DARK_RED;
        if (bigPercentage >= 90) color = ChatColor.DARK_GREEN;
        else if (bigPercentage >= 60) color = ChatColor.GREEN;
        else if (bigPercentage >= 40) color = ChatColor.YELLOW;
        else if (bigPercentage > 25) color = ChatColor.GOLD;
        else if (bigPercentage > 5) color = ChatColor.RED; //5% or lower will be dark red since that is the default

        String completed = "";
        for (int i = 1; i <= durability; i++) {
            if (i <= breakingDurability) {
                completed =  ChatColor.GRAY + durabilityChar + completed;
            } else {
                completed = color + durabilityChar + completed;
            }
        }

        return durabilityString.replace("{durability}", completed);
    }
    
    /**
     * Possess the target
     * @param entity The target to possess
     */
    private void possess(LivingEntity entity) {
        if (!live() || !eligible(entity)) { remove(); return; }
        target = entity;
        projection = target.getBoundingBox().getCenter().toLocation(castWorld);
        possessStartTime = getRunningTicks();
        state = State.POSSESSING;
        if (target instanceof Player victim) ActionBar.sendActionBar(possessString, victim);
    }

    private void finalBlow() {
        if (resolving || closing || isRemoved()) return;
        resolving = true;
        try {
            if (!live() || !eligible(target) || isRemoved()) return;
            double fraction = Math.clamp((getRunningTicks() - possessStartTime) / (double) durationTicks(), 0, 1);
            double amount = minDamage + (damage - minDamage) * fraction;
            if (!Double.isFinite(amount) || amount <= 0 || !DamageHandler.damageEntityConfirmed(target, amount, this)
                    || !live() || target.getWorld() != castWorld) return;
            if (target.isValid() && !target.isDead()) {
                if (!eligible(target)) return;
                target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 30, 0));
                if (!live() || !eligible(target)) return;
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 4));
            }
            if (!live() || target.getWorld() != castWorld) return;
            castWorld.playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_HURT, .2F, 0F);
            castWorld.spawnParticle(Particle.SWEEP_ATTACK, target.getEyeLocation(), 1);
            castWorld.spawnParticle(Particle.CRIT, target.getEyeLocation(), 20, .3, 1, .3, 0);
            player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 1));
            if (live()) player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 0));
            if (live()) player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 60, target.getHealth() < 40 ? 0 : 1));
        } finally {
            remove();
        }
    }

    public boolean breakDurability() {
        if (resolving || lastResistanceTick == getRunningTicks() || !live() || !eligible(target)) return false;
        lastResistanceTick = getRunningTicks();
        if (++breakingDurability < durability) {
            castWorld.playSound(target.getEyeLocation(), Sound.ENTITY_PANDA_BITE, 1F, 1.5F);
            return false;
        }
        resolving = true;
        try {
            if (Double.isFinite(selfDamage) && selfDamage > 0 && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation()))
                DamageHandler.damageEntity(player, player, selfDamage, new PossessRecoil(this), true);
            if (target.getWorld() == castWorld) {
                castWorld.playSound(target.getEyeLocation(), Sound.ENTITY_VEX_DEATH, 1F, 1.5F);
                castWorld.spawnParticle(Particle.END_ROD, target.getBoundingBox().getCenter().toLocation(castWorld), 16, .4, .4, .4, 0);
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
        if (closing || isRemoved()) return;
        closing = true;
        try {
            if (state != State.CHARGING && isStarted()) bPlayer.addCooldown(this);
            if (target instanceof Player victim && victim.isOnline()) ActionBar.sendActionBar(possessEnd, victim);
        } finally {
            super.remove();
        }
    }

    public static Possess getPossessed(Entity entity) {
        if (entity == null) return null;
        for (Possess active : getAbilities(Possess.class)) if (active.target == entity && !active.closing) return active;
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
        return false;
    }

    @Override
    public boolean isHarmlessAbility() {
        return false;
    }

    @Override
    public boolean isIgniteAbility() {
        return false;
    }

    @Override
    public boolean isSneakAbility() {
        return false;
    }

    @Override
    public boolean isCollidable() {
        return state == State.TRAVELING && projection != null;
    }

    @Override
    public double getCollisionRadius() {
        return 0.5;
    }
}
