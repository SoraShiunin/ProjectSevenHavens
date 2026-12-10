package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.airbending.AirShield;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ProjectSevenHavens;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.attribute.Attribute;
import com.projectsevenhavens.util.ActionBar;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.DamageHandler;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.spirit.utilities.Methods;
import com.projectsevenhavens.spirit.utilities.PossessRecoil;
import com.projectsevenhavens.spirit.utilities.TempSpectator;
import net.md_5.bungee.api.ChatColor;

public class Possess extends SpiritAbility {

    //TODO: Test how it interacts with sudden change in pathway (like the spawning of a RaiseEarth that obstructs it's path)
    //TODO: Test how it interacts with abilities like AirShield and Shelter.
    //TODO: Add configurable speed for the armor stand/blast feature.

    public enum State {
        CHARGING, TRAVELING, POSSESSING
    }

    private static Map<UUID, Possess> VICTIMS = new HashMap<>();
    private static Map<Entity, Possess> ENTITY_VICTIMS = new HashMap<>();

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
    private boolean releasedSneak;
    private ArmorStand armorStand;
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

        if (!bPlayer.canBend(this)) {
            return;
        }

        setFields();
        start();
    }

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
        if (!player.isOnline() || player.isDead() || !bPlayer.canBendIgnoreBindsCooldowns(this)) {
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
        long charge = System.currentTimeMillis() - this.getStartTime();
        if (!player.isSneaking()) {
            if (charge < chargeTime) { remove(); return; }
            projection = player.getEyeLocation();
            state = State.TRAVELING;
            player.getWorld().playSound(projection, Sound.ENTITY_ILLUSIONER_PREPARE_BLINDNESS, .3f, .5f);
        } else if (getRunningTicks() >= 200) remove();
        else player.getWorld().spawnParticle(charge >= chargeTime ? Particle.FIREWORK : Particle.SMOKE, player.getEyeLocation(), 2,.1,.1,.1,0);
    }

    private boolean eligible(LivingEntity victim) {
        return Methods.canTargetOpponent(player, victim, this) && !(victim instanceof ArmorStand)
                && !victim.hasMetadata("BendingImmunity")
                && !com.projectsevenhavens.util.MovementHandler.isStopped(victim)
                && !(victim instanceof Player p && p.getGameMode() == GameMode.SPECTATOR)
                && player.hasLineOfSight(victim)
                && player.getEyeLocation().distanceSquared(victim.getEyeLocation()) <= Math.pow(Math.min(32, range) + 1, 2);
        }

    private void travelDisplay() {
        if (player.isSneaking() || !projection.getWorld().equals(player.getWorld())) { remove(); return; }
        Vector aim = player.getEyeLocation().getDirection();
        double step = Math.min(Math.clamp(speed, .05, 1.5), range - distanceTraveled);
        if (step <= 0) { remove(); return; }
        for (double d = 0; d < step;) {
            double length = Math.min(.15, step - d);
            Location next = projection.clone().add(aim.clone().multiply(length));
            if (next.distanceSquared(player.getEyeLocation()) > Math.pow(Math.min(32, range), 2)
                    || GeneralMethods.isRegionProtectedFromBuild(this, next)
                    || AirShield.blocksAttack(this, projection, next) || projection.getWorld().rayTraceBlocks(projection, aim, length, org.bukkit.FluidCollisionMode.NEVER, true) != null) { remove(); return; }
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
        if (!eligible(target)) {
            remove();
            return;
        }

        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 1));
        target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20, 1));
        double yy = target.getHeight() / 2D;
        double xx = (target.getWidth() * 1.2) / 2D;

        target.getWorld().spawnParticle(Particle.WITCH, target.getLocation().add(0, yy, 0), 1, xx, yy, xx, 0);
        Methods.playSpiritParticles(player, target.getLocation().add(0, yy, 0), xx, yy, xx, 0, 1);

        if (getRunningTicks() % 5 == 0) {
            player.getWorld().playSound(target.getEyeLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, this.volume, this.pitch);
        }

        if (player.isSneaking()) {
            this.finalBlow();
            return;
        }

        if (System.currentTimeMillis() > possessStartTime + Math.min(duration, 60000L)) {
            this.finalBlow();
            return;
        }

        ActionBar.sendActionBar(getDurabilityString(), player);

        if (target instanceof org.bukkit.entity.Enemy) {
            var maximum = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            double health = maximum == null ? 20 : maximum.getValue();
            double chance = 1 - Math.pow(.996, Math.clamp(health + 1, 1, 100));
            if (java.util.concurrent.ThreadLocalRandom.current().nextDouble() < chance) breakDurability();
        }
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
        this.target = entity;
        this.possessStartTime = System.currentTimeMillis();

        this.state = State.POSSESSING;
        if (!player.isSneaking()) releasedSneak = true;

        if (target instanceof Player) {
            if (VICTIMS.containsKey(target.getUniqueId())) { //From another player
                Possess other = VICTIMS.get(target.getUniqueId());
                other.remove(); //Force them out, damage the player
            }
            VICTIMS.put(target.getUniqueId(), this);
            ActionBar.sendActionBar(this.possessString, (Player) target);
        } else {
            if (ENTITY_VICTIMS.containsKey(target)) { //From another player
                Possess other = ENTITY_VICTIMS.get(target);
                other.remove(); //Force them out, damage the player
            }
            ENTITY_VICTIMS.put(target, this);
        }
    }

    /**
     * Called when the target needs to be damaged
     */
    private void finalBlow() {
        if (!eligible(target)) { remove(); return; }
        long currentDuration = System.currentTimeMillis() - possessStartTime;
        long effectiveDuration = Math.min(duration, 60000L);
        currentDuration = Math.min(currentDuration, effectiveDuration); //Make sure the duration is maxed at 100%
        double multiplier = (double)currentDuration / (double) Math.max(1, effectiveDuration);
        double extraDamage = (damage - minDamage) * multiplier; //Calculate the extra damage to give based on the duration possessed

        target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 30, 0));
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 4));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_HURT, 0.2F, 0F);
        player.getWorld().spawnParticle(Particle.SWEEP_ATTACK, target.getEyeLocation(), 1, 0, 0, 0, 0);
        player.getWorld().spawnParticle(Particle.CRIT, target.getEyeLocation(), 20, 0.3, 1, 0.3, 0);
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 0));
        DamageHandler.damageEntity(target, minDamage + extraDamage, this);
        
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 60, target.getHealth() < 40 ? 0 : 1));
        remove();       
        
    }

    private ArmorStand createArmorStand() {
        ArmorStand stand = player.getWorld().spawn(player.getLocation(), ArmorStand.class);
        stand.setVisible(false);
        stand.setGravity(false);
        stand.setCollidable(false);
        stand.setBasePlate(false);
        stand.setMarker(true);
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skullMeta = (SkullMeta) skull.getItemMeta();
        skullMeta.setOwningPlayer(this.player);
        skull.setItemMeta(skullMeta);
        stand.getEquipment().setHelmet(skull);
        return stand;
    }

    /**
     * Call to damage the possessor. If they do this enough, the target can break possession
     * @return True if the target broke out
     */
    public boolean breakDurability() {
        if (lastResistanceTick == getRunningTicks() || !eligible(target)) return false;
        lastResistanceTick = getRunningTicks();
        breakingDurability++;

        if (breakingDurability >= durability) {
            remove();
            CoreAbility recoil = new PossessRecoil(this);
            DamageHandler.damageEntity(player, target instanceof Player p ? p : null, selfDamage, recoil, true);
            player.getWorld().playSound(target.getEyeLocation(), Sound.ENTITY_VEX_DEATH, 1F, 1.5F);
            if (target instanceof Player p) ActionBar.sendActionBar(possessBreak, p);
            return true;
        } else {
            player.getWorld().playSound(target.getEyeLocation(), Sound.ENTITY_PANDA_BITE, 1F, 1.5F);
            return false;
        }
    }

    /**
     * Makes the player punch any players currently possessing them
     * @param player The player punching
     * @return True if the player managed to punch a possessor
     */
    public static boolean punchPossessing(Player player) {
        Possess instance = VICTIMS.get(player.getUniqueId());
        if (instance != null) {
            instance.breakDurability();
            return true;
        }
        return false;
    }

    public static boolean stopSpectating(Player player) {
        Possess possess = CoreAbility.getAbility(player, Possess.class);
        if (possess != null) {
            if (possess.state == State.TRAVELING) return true;
            if (possess.state == State.POSSESSING) {
                if (!possess.releasedSneak) {
                    possess.releasedSneak = true;
                    return true; //Stop them dismounting still
                } else {
                    possess.finalBlow();
                    return false;
                }
            }
        }
        return false;
    }

    @Override
    public void remove() {
        if (state != State.CHARGING && isStarted() && !isRemoved()) bPlayer.addCooldown(this);
        if (target instanceof Player) {
            VICTIMS.remove(target.getUniqueId(), this);
            ActionBar.sendActionBar(possessEnd, (Player) target);
        } else {
            ENTITY_VICTIMS.remove(target, this);
        }

        super.remove();
    }

    public static Possess getPossessed(Entity entity) {
        return ENTITY_VICTIMS.get(entity);
    }

    @Override
    public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return isCollidable() ? projection : this.player.getLocation();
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