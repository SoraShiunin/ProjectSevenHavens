package com.projectsevenhavens.earthbending;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodRules;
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
import com.projectsevenhavens.earthbending.EarthInput.Intent;
import com.projectsevenhavens.earthbending.EarthInput.Technique;

/** Follow-up gestures and combat events belonging to active earth defenses. */
public final class ShellInputs implements WildsInput {
    private record Debit(EarthSphere sphere, double amount) {}
    private final Map<EntityDamageEvent, Debit> debits = new IdentityHashMap<>();
    private static final Map<UUID, ComboManager.AbilityInformation> GROUNDED = new HashMap<>();

    /** A ride dismount or a press in midair must not become the first half of the stock combo. */
    static boolean validSpherePress(Player player) {
        var inputs = ComboManager.getRecentlyUsedAbilities(player, 2);
        // Operator shortcuts and custom recipes still check the actual foundation at activation.
        if (inputs.size() != 2) return true;
        var first = inputs.getFirst();
        var last = inputs.getLast();
        return BloodRules.sand_press("EarthSurf".equals(first.getAbilityName()), first.getClickType() == ClickType.SHIFT_DOWN,
                "EarthArmor".equals(last.getAbilityName()), last.getClickType() == ClickType.SHIFT_UP,
                GROUNDED.get(player.getUniqueId()) == first);
    }

    @Override public boolean handle(Player player, String name, Action action, Entity target, Block block) {
        var route = new EarthInput.Route(EarthInput.Family.SHELL, name, action);
        SandDome dome = null;
        SandSurge surge = null;
        for (int checks = route.queries(); checks != 0; checks >>>= 4) {
            switch (checks & 15) {
                case BloodRules.ROCKCAST_OP_FORGET -> GROUNDED.remove(player.getUniqueId());
                case BloodRules.ROCKCAST_OP_COLLAPSE -> {
                    var current = CoreAbility.getAbility(player, SandDome.class);
                    if (current == null) return false;
                    current.collapse();
                    return true;
                }
                case BloodRules.ROCKCAST_OP_SPHERE -> {
                    var sphere = CoreAbility.getAbility(player, EarthSphere.class);
                    if (sphere != null) { sphere.remove(); return true; }
                }
                case BloodRules.ROCKCAST_OP_GROUND -> {
                    var inputs = ComboManager.getRecentlyUsedAbilities(player, 1);
                    var liveBranch377 = BloodGate.ShellInputs_handle_branch1.observe(route.intent(!inputs.isEmpty() && inputs.getLast().getClickType() == ClickType.SHIFT_DOWN,
                            !inputs.isEmpty() && name.equals(inputs.getLast().getAbilityName())) != Intent.SAVE_PRESS);
                    if (liveBranch377.probe == 2) liveBranch377 = liveBranch377.observe(EarthSphere.foundation(player) == null);
                    if (liveBranch377.accept()) return false;
                    GROUNDED.put(player.getUniqueId(), inputs.getLast());
                    return true;
                }
                case BloodRules.ROCKCAST_OP_EXISTING -> {
                    if (route.technique() == Technique.SandDome) dome = CoreAbility.getAbility(player, SandDome.class);
                    else surge = CoreAbility.getAbility(player, SandSurge.class);
                }
            }
        }
        switch (route.intent(dome != null || surge != null, false)) {
            case START -> {
                if (route.technique() == Technique.SandDome) new SandDome(player);
                else new SandSurge(player);
            }
            case STRIKE -> dome.harden();
            case RELEASE -> { return surge.launch(); }
            default -> { return false; }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void absorb(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player wearer)) return;
        EarthSphere sphere = null;
        org.bukkit.damage.DamageSource source = null;
        boolean attributed = false;
        double debit = 0;
        for (long plan = BloodRules.rockcast_absorb(event.getDamage()); plan != 0; plan >>>= 4) {
            switch ((int) (plan & 15)) {
                case BloodRules.ROCKCAST_OP_LOOKUP -> {
                    sphere = CoreAbility.getAbility(wearer, EarthSphere.class);
                    if (sphere == null) return;
                }
                case BloodRules.ROCKCAST_OP_REAL -> {
                    if (GeneralMethods.isFakeEvent(event)) return;
                }
                case BloodRules.ROCKCAST_OP_HOSTILE -> {
                    source = event.getDamageSource();
                    if (source.getCausingEntity() instanceof LivingEntity attacker) {
                        if (!Wilds.hostile(sphere, attacker)) return;
                        attributed = true;
                    }
                }
                case BloodRules.ROCKCAST_OP_PROJECTILE -> {
                    if (!attributed && (!(source.getDirectEntity() instanceof Projectile shot)
                            || !AirWallImpact.opposingProjectile(sphere, shot))) return;
                }
                case BloodRules.ROCKCAST_OP_RESERVE -> {
                    debit = sphere.reserve(event.getDamage());
                    if (debit <= 0) return;
                }
                case BloodRules.ROCKCAST_OP_REMEMBER -> debits.put(event, new Debit(sphere, debit));
                case BloodRules.ROCKCAST_OP_REDUCE -> event.setDamage(event.getDamage() - debit);
            }
        }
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
        var gate913 = BloodGate.ShellInputs_incoming_gate1.observe(PhysicalObjects.missile(shot));
        if (gate913.probe == 2) gate913 = gate913.observe(AirWallImpact.opposingProjectile(cast, shot));
        if (gate913.accept()) return false;
        if (!switch (shot.getType()) {
            case ARROW, SPECTRAL_ARROW, SNOWBALL, EGG, SMALL_FIREBALL -> true;
            case FIREBALL, TRIDENT, SPLASH_POTION, LINGERING_POTION -> dome;
            default -> false;
        }) return false;
        Location at = shot.getLocation();
        var gate914 = BloodGate.ShellInputs_incoming_gate2.observe(CastChecks.permitted(cast, at));
        if (gate914.probe == 2) gate914 = gate914.observe(at.getWorld() != center.getWorld());
        if (gate914.accept()) return false;
        Vector out = at.toVector().subtract(center.toVector());
        Vector flight = shot.getVelocity();
        double[] path = new double[3];
        int sweep = com.projectsevenhavens.util.BloodRules.shell_incoming(out.getX(), out.getY(), out.getZ(),
                flight.getX(), flight.getY(), flight.getZ(), radius, dome, path);
        var gate915 = BloodGate.ShellInputs_incoming_gate3.observe(sweep == 0);
        if (gate915.probe == 2) gate915 = gate915.observe(BlockSource.clearAim(center, out.clone().normalize(), out.length(), null));
        if (gate915.probe == 3) gate915 = gate915.observe(sweep == 2);
        if (gate915.probe == 4) gate915 = gate915.observe(CastChecks.canMove(cast, shot, new Vector(path[0], path[1], path[2])));
        if (gate915.accept()) return false;
        var decision525 = BloodGate.ShellInputs_incoming_decision1.observe(CastChecks.active(cast));
        if (decision525.probe == 2) decision525 = decision525.observe(shot.getLocation().equals(at));
        if (decision525.probe == 3) decision525 = decision525.observe(shot.getVelocity().equals(flight));
        if (decision525.probe == 4) decision525 = decision525.observe(PhysicalObjects.missile(shot));
        if (decision525.probe == 5) decision525 = decision525.observe(AirWallImpact.opposingProjectile(cast, shot));
        return decision525.accept();
    }
}
