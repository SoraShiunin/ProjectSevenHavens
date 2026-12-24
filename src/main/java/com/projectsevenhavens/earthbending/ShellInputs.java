package com.projectsevenhavens.earthbending;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.util.Vector;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.ability.util.ComboManager;
import com.projectsevenhavens.airbending.AirWallImpact;
import com.projectsevenhavens.event.AbilityCollisionEvent;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.MovingBlock;
import com.projectsevenhavens.interaction.PhysicalObjects;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ClickType;
import com.projectsevenhavens.wilds.Wilds;
import com.projectsevenhavens.wilds.WildsInput;

/** Follow-up gestures and combat events belonging to active earth defenses. */
public final class ShellInputs implements WildsInput {
    private record Debit(EarthSphere sphere, double amount) {}
    private final Map<EntityDamageEvent, Debit> debits = new IdentityHashMap<>();
    private static final Map<UUID, ComboManager.AbilityInformation> GROUNDED = new HashMap<>();

    /** A ride dismount or a press in midair must not become the first half of the stock combo. */
    static boolean validSpherePress(Player player) {
        var inputs = ComboManager.getRecentlyUsedAbilities(player, 2);
        // Operator shortcuts and custom recipes still check the actual foundation at activation.
        if (inputs.size() != 2 || !"EarthSurf".equals(inputs.getFirst().getAbilityName())
                || inputs.getFirst().getClickType() != ClickType.SHIFT_DOWN
                || !"EarthArmor".equals(inputs.getLast().getAbilityName())
                || inputs.getLast().getClickType() != ClickType.SHIFT_UP) return true;
        return GROUNDED.get(player.getUniqueId()) == inputs.getFirst();
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        if (action == Action.SNEAK_UP) {
            GROUNDED.remove(player.getUniqueId());
            SandDome dome = CoreAbility.getAbility(player, SandDome.class);
            if (dome == null) return false;
            dome.collapse();
            return true;
        }
        if (action == Action.SNEAK_DOWN) {
            GROUNDED.remove(player.getUniqueId());
            EarthSphere sphere = CoreAbility.getAbility(player, EarthSphere.class);
            if (sphere != null) { sphere.remove(); return true; }
            if ("EarthSurf".equalsIgnoreCase(name)) {
                var inputs = ComboManager.getRecentlyUsedAbilities(player, 1);
                if (!inputs.isEmpty() && inputs.getLast().getClickType() == ClickType.SHIFT_DOWN
                        && name.equals(inputs.getLast().getAbilityName()) && EarthSphere.foundation(player) != null) {
                    GROUNDED.put(player.getUniqueId(), inputs.getLast());
                    return true;
                }
                return false;
            }
        }
        if ("SandDome".equalsIgnoreCase(name)) {
            if (action == Action.SNEAK_DOWN) { new SandDome(player); return true; }
            SandDome dome = CoreAbility.getAbility(player, SandDome.class);
            if (dome == null) return false;
            if (action == Action.PUNCH) { dome.harden(); return true; }
        } else if ("SandSurge".equalsIgnoreCase(name)) {
            if (action == Action.SNEAK_DOWN) { new SandSurge(player); return true; }
            SandSurge surge = CoreAbility.getAbility(player, SandSurge.class);
            if (action == Action.PUNCH && surge != null) return surge.launch();
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void absorb(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player wearer) || !(event.getDamage() > 0)) return;
        EarthSphere sphere = CoreAbility.getAbility(wearer, EarthSphere.class);
        if (sphere == null || GeneralMethods.isFakeEvent(event)) return;
        var source = event.getDamageSource();
        if (source.getCausingEntity() instanceof LivingEntity attacker) {
            if (!Wilds.hostile(sphere, attacker)) return;
        } else if (!(source.getDirectEntity() instanceof Projectile shot)
                || !AirWallImpact.opposingProjectile(sphere, shot)) return;
        double debit = sphere.reserve(event.getDamage());
        if (debit <= 0) return;
        debits.put(event, new Debit(sphere, debit));
        event.setDamage(event.getDamage() - debit);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void changedSlot(PlayerItemHeldEvent event) {
        if (event.getNewSlot() == event.getPreviousSlot()) return;
        SandDome dome = CoreAbility.getAbility(event.getPlayer(), SandDome.class);
        if (dome != null) dome.collapse();
        EarthSphere sphere = CoreAbility.getAbility(event.getPlayer(), EarthSphere.class);
        if (sphere != null) sphere.remove();
    }

    // Later damage listeners can veto the hit. Do not lose shell durability on a veto.
    @EventHandler(priority = EventPriority.MONITOR)
    public void settle(EntityDamageEvent event) {
        Debit debit = debits.remove(event);
        if (debit != null) debit.sphere.settle(debit.amount, event.isCancelled());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void checkContact(AbilityCollisionEvent event) {
        var hit = event.getCollision();
        if (hit == null) return;
        if (hit.getAbilityFirst() instanceof SandSurge surge
                && !surge.contacts(hit.getAbilitySecond(), hit.getLocationFirst(), hit.getLocationSecond()))
            event.setCancelled(true);
        else if (hit.getAbilitySecond() instanceof SandSurge other
                && !other.contacts(hit.getAbilityFirst(), hit.getLocationSecond(), hit.getLocationFirst()))
            event.setCancelled(true);
    }

    @Override public void clear() {
        debits.clear();
        GROUNDED.clear();
    }

    @Override public void leave(Player player) {
        GROUNDED.remove(player.getUniqueId());
        for (var type : List.of(EarthSphere.class, SandDome.class, SandSurge.class)) {
            CoreAbility cast = CoreAbility.getAbility(player, type);
            if (cast != null) cast.remove();
        }
    }

    static BlockDisplay display(CoreAbility owner, Location at, BlockData data, float size) {
        BlockDisplay display = MovingBlock.spawn(owner, at, data, size);
        if (display != null) display.setBrightness(new Display.Brightness(11, 12));
        return display;
    }

    /** Sweep a free projectile's next step. A dome can redirect more kinds than a shell can absorb. */
    static boolean incoming(CoreAbility cast, Projectile shot, Location center, double radius, boolean dome) {
        if (!PhysicalObjects.missile(shot) || !AirWallImpact.opposingProjectile(cast, shot)) return false;
        if (!switch (shot.getType()) {
            case ARROW, SPECTRAL_ARROW, SNOWBALL, EGG, SMALL_FIREBALL -> true;
            case FIREBALL, TRIDENT, SPLASH_POTION, LINGERING_POTION -> dome;
            default -> false;
        }) return false;
        Location at = shot.getLocation();
        if (!CastChecks.permitted(cast, at) || at.getWorld() != center.getWorld()) return false;
        Vector out = at.toVector().subtract(center.toVector());
        Vector flight = shot.getVelocity();
        double approach = -out.dot(flight);
        if (approach <= 0 || flight.lengthSquared() < .000001 || flight.lengthSquared() > 25
                || out.lengthSquared() < .001) return false;
        Vector path = flight.clone().multiply(Math.min(1, approach / flight.lengthSquared()));
        Vector near = out.clone().add(path);
        if (near.lengthSquared() > radius * radius || dome && Math.max(out.getY(), near.getY()) < -.5
                || !BlockSource.clearAim(center, out.clone().normalize(), out.length(), null)
                || out.lengthSquared() > radius * radius && !CastChecks.canMove(cast, shot, path)) return false;
        return CastChecks.active(cast) && shot.getLocation().equals(at) && shot.getVelocity().equals(flight)
                && PhysicalObjects.missile(shot) && AirWallImpact.opposingProjectile(cast, shot);
    }
}
