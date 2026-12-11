package com.projectsevenhavens.spirit.ability.light;

import com.projectsevenhavens.ability.util.MultiAbilityManager;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.command.Commands;
import com.projectsevenhavens.event.AbilityDamageEntityEvent;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.LightAbility;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;
import com.projectsevenhavens.util.DamageHandler;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class LightBarrier extends LightAbility {
    private static final String PATH = "Abilities.Spirits.LightSpirit.LightBarrier.";
    private static final int LEASE_TICKS = 30;
    private final Map<UUID, Map<PotionEffectType, Lease>> recipients = new HashMap<>();
    private boolean committed;
    private int age;
    private int active;
    private int companions;
    private long cooldown;
    private World world;
    private final int castSlot;

    private record Lease(int tick, int amplifier) {
        boolean matches(Player target, PotionEffect effect) {
            int remaining = LEASE_TICKS - (target.getTicksLived() - tick);
            return effect != null && effect.getAmplifier() == amplifier && remaining >= 0
                    && Math.abs(remaining - effect.getDuration()) <= 1
                    && effect.isAmbient() && !effect.hasParticles() && !effect.hasIcon();
        }
    }

    public LightBarrier(Player player) {
        super(player);
        castSlot = bPlayer == null ? 0 : bPlayer.getCurrentSlot() + 1;
        if (bPlayer == null || hasAbility(player, LightBarrier.class) || Enlightenment.isPreparing(player) || !bPlayer.canBend(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        cooldown = SpiritModule.getConfig().getLong(PATH + "Cooldown", 21000);
        world = player.getWorld();
        start(false);
    }

    private boolean eligible(Player target) {
        if (target == null || !target.isOnline() || !target.isValid() || target.isDead() || target.getGameMode() == GameMode.SPECTATOR || world != target.getWorld()
                || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) return false;
        var profile = BendingPlayer.getBendingPlayer(target);
        return profile != null && !profile.isChiBlocked() && (target == player
                || profile.hasElement(SpiritElement.NEUTRAL) || profile.hasElement(SpiritElement.LIGHT));
    }

    static boolean isPreparing(Player player) {
        final LightBarrier session = getAbility(player, LightBarrier.class);
        return session != null && session.isStarted() && !session.isRemoved() && !session.committed;
    }

    private boolean ownsBlessing() {
        if (bPlayer == null) return false;
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(castSlot));
    }

    @Override public void progress() {
        if (!eligible(player) || !ownsBlessing()) { remove(); return; }
        var config = SpiritModule.getConfig();
        if (!committed) {
            if (!bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
            int charge = Math.clamp(config.getInt(PATH + "ChargeTicks", 40), 1, 200);
            if (player.isSneaking()) {
                if (++age % 5 == 0) animate();
                return;
            }
            if (age < charge || !Stamina.spend(this, false)) { remove(); return; }
            committed = true;
            bPlayer.addCooldown(this);
            recipients.put(player.getUniqueId(), new HashMap<>());
            double radius = Math.clamp(config.getDouble(PATH + "ShareRadius", 1.5), 0, 8);
            Location center = player.getLocation();
            if (radius > 0) world.getPlayers().stream()
                    .filter(target -> target != player && eligible(target) && target.getGameMode() != GameMode.CREATIVE
                        && player.canSee(target) && player.hasLineOfSight(target)
                        && center.distanceSquared(target.getLocation()) <= radius * radius)
                    .sorted(Comparator.comparingDouble(target -> center.distanceSquared(target.getLocation())))
                    .limit(8).forEach(target -> recipients.put(target.getUniqueId(), new HashMap<>()));
            companions = recipients.size() - 1;
            world.playSound(center, Sound.BLOCK_BEACON_ACTIVATE, 1, 1.4F);
        }
        if (++active > Math.clamp(config.getInt(PATH + "DurationTicks", 280), 1, 2400)) { remove(); return; }
        var entries = recipients.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            Player target = Bukkit.getPlayer(entry.getKey());
            if (!eligible(target)) {
                if (target != null) clear(target, entry.getValue());
                entries.remove();
            } else {
                var leases = entry.getValue();
                maintain(target, leases, PotionEffectType.NIGHT_VISION, 0);
                maintain(target, leases, PotionEffectType.DOLPHINS_GRACE, 0);
                maintain(target, leases, PotionEffectType.GLOWING, 0);
                maintain(target, leases, PotionEffectType.SPEED, 2 + Math.min(3, companions));
                maintain(target, leases, PotionEffectType.RESISTANCE, 1);
            }
        }
        if (active % 5 == 0) {
            animate();
            if (config.getBoolean(PATH + "DarkField", true)) repelDarkSpirits();
        }
    }

    private void repelDarkSpirits() {
        if (!world.getPVP()) return;
        Location center = player.getLocation();
        var team = player.getScoreboard().getEntryTeam(player.getName());
        for (var entity : world.getNearbyEntities(center, 4, 4, 4, e -> e instanceof Player)) {
            if (!(entity instanceof Player target) || target == player || !target.isValid() || target.isDead()
                    || Commands.invincible.contains(target.getName()) || target.hasMetadata("BendingImmunity")
                    || !player.canSee(target) || !player.hasLineOfSight(target)
                    || (team != null && team.hasEntry(target.getName()))
                    || GeneralMethods.isRegionProtectedFromBuild(this, target.getLocation())) continue;
            var profile = BendingPlayer.getBendingPlayer(target);
            if (profile == null || !profile.hasElement(SpiritElement.DARK)) continue;
            var offset = target.getLocation().toVector().subtract(center.toVector());
            if (offset.lengthSquared() > 16) continue;
            offset.setY(0);
            if (offset.lengthSquared() > 1e-6) target.setVelocity(target.getVelocity().add(offset.normalize().multiply(.3)));
            if (active % 20 == 0) DamageHandler.damageEntity(target, 3, this);
        }
    }

    private static void maintain(Player target, Map<PotionEffectType, Lease> leases, PotionEffectType type, int amplifier) {
        PotionEffect current = target.getPotionEffect(type);
        Lease lease = leases.get(type);
        if (current != null && (lease == null || !lease.matches(target, current))) {
            leases.remove(type);
            return;
        }
        if (current == null || current.getDuration() <= 15) {
            if (target.addPotionEffect(new PotionEffect(type, LEASE_TICKS, amplifier, true, false, false)))
                leases.put(type, new Lease(target.getTicksLived(), amplifier));
        }
    }

    private static void clear(Player target, Map<PotionEffectType, Lease> leases) {
        leases.forEach((effect, lease) -> {
            if (lease.matches(target, target.getPotionEffect(effect))) target.removePotionEffect(effect);
        });
    }

    @Override public void remove() {
        recipients.forEach((id, leases) -> {
            Player target = Bukkit.getPlayer(id);
            if (target != null) clear(target, leases);
        });
        recipients.clear();
        super.remove();
    }

    private void animate() {
        world.spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 9, .7, .7, .7, .01);
    }

    public static final class DamageListener implements Listener {
        @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
        public void onAbilityDamage(AbilityDamageEntityEvent event) {
            if (event.getAbility().getElement() != SpiritElement.LIGHT || event.getAbility() instanceof LightBarrier
                    || event.getSource() == null || event.getDamage() <= 0) return;
            Player source = event.getSource();
            double multiplier = 1;
            for (LightBarrier barrier : getAbilities(LightBarrier.class)) {
                if (barrier.committed && barrier.recipients.containsKey(source.getUniqueId()) && barrier.eligible(source))
                    multiplier = Math.max(multiplier, 1.25 + Math.min(.75, barrier.companions * .15));
            }
            event.setDamage(event.getDamage() * multiplier);
        }
    }

    @Override public long getCooldown() { return cooldown; }
    @Override public Location getLocation() { return player.getLocation(); }
    @Override public String getName() { return "LightBarrier"; }
    @Override public String getAbilityType() { return SpiritAbility.DEFENSE; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isEnabled() { return SpiritModule.getConfig().getBoolean(PATH + "Enabled", true); }
    @Override public String getDescription() { return "Share protective and mobility effects with nearby Spirits and strengthen their Light Spirit damage. A defensive aura repels nearby hostile Dark Spirits."; }
    @Override public String getInstructions() { return "Hold sneak to charge, then release near ally Spirits to share the barrier. It follows you until it expires."; }
}
