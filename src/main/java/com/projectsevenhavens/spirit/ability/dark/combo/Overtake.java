package com.projectsevenhavens.spirit.ability.dark.combo;

import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Boss;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.ComboAbility;
import com.projectsevenhavens.ability.CoreAbility;
import com.projectsevenhavens.spirit.ability.dark.DarkInputs;
import com.projectsevenhavens.spirit.utilities.SpiritSummons;
import com.projectsevenhavens.ability.util.ComboManager.AbilityInformation;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.DarkAbility;
import com.projectsevenhavens.util.ClickType;

/** Wilds Overtake combo using bounded, temporary leases for unowned native mobs in Spigot. */
public final class Overtake extends DarkAbility implements ComboAbility {
    private final DisplayMotion displayMotion = new DisplayMotion();
    private static final String PATH = "Abilities.Spirits.DarkSpirit.Combo.Overtake.";
    private static final int MAX_LEASES = 128;
    private static final Map<UUID, Link> CONTROLLED = new HashMap<>();
    private final Map<UUID, Link> links = new LinkedHashMap<>();
    private final Map<Mob, EffectTravel.Flight> incoming = new LinkedHashMap<>();
    private double range, targetRange;
    private int age;
    private long durationMillis;
    private boolean closing;
    private org.bukkit.World castWorld;

    private final class Link {
        private final DisplayMotion.Path tendril = new DisplayMotion.Path(17);
        final Mob mob;
        final LivingEntity previous;
        final List<BlockDisplay> displays = new ArrayList<>();
        UUID last;

        Link(Mob mob) {
            this.mob = mob;
            previous = mob.getTarget();
        }

        boolean targetAllowed(LivingEntity victim) {
            return validMob(mob, range) && victim != null && victim.isValid() && !victim.isDead()
                    && victim != mob && victim != player && victim.getWorld() == mob.getWorld() && !victim.isInvulnerable() && !(victim instanceof ArmorStand)
                    && !(victim instanceof Player other && (other.getGameMode() == org.bukkit.GameMode.CREATIVE
                            || other.getGameMode() == org.bukkit.GameMode.SPECTATOR))
                    && !CONTROLLED.containsKey(victim.getUniqueId())
                    && DarkInputs.opponent(Overtake.this, victim)
                    && victim.getLocation().distanceSquared(mob.getLocation()) <= targetRange * targetRange;
        }

        void close() {
            if (!CONTROLLED.remove(mob.getUniqueId(), this)) return;
            try {
                if (!mob.isValid() || mob.isDead()) return;
                LivingEntity current = mob.getTarget();
                if (current == null || Objects.equals(current.getUniqueId(), last))
                    mob.setTarget(previous != null && previous.isValid() && !previous.isDead()
                            && previous.getWorld().equals(mob.getWorld()) ? previous : null);
            } finally {
                displays.forEach(BlockDisplay::remove);
                displays.clear();
            }
        }

        void draw() {
            Location from = DisplayOrigin.body(player);
            Location to = mob.getBoundingBox().getCenter().toLocation(mob.getWorld());
            Vector delta = to.toVector().subtract(from.toVector());
            Vector side = delta.clone().crossProduct(new Vector(0, 1, 0));
            if (side.lengthSquared() < 1e-8) side = new Vector(1, 0, 0); else side.normalize();
            int count = Math.clamp((int) Math.ceil(delta.length() / .6), 1, 16);
            for (int i = 0; i <= count; i++) tendril.put(i, curve(from, delta, side, i / (double) count));
            boolean draw = displayMotion.due() && tendril.draw(count + 1);
            while (displays.size() > count) displays.removeLast().remove();
            for (int i = 0; i < count; i++) {
                Location at = tendril.at(i), next = tendril.at(i + 1);
                if (!at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)
                        || GeneralMethods.isRegionProtectedFromBuild(Overtake.this, at)) {
                    displays.forEach(BlockDisplay::remove);
                    displays.clear();
                    return;
                }
                at.setYaw(0);
                at.setPitch(0);
                BlockDisplay display;
                if (displays.size() <= i) {
                    display = DisplaySpawn.block(at, visual -> {
                        visual.setBlock(SpiritPalette.DARK.core.createBlockData());
                        visual.setPersistent(false);
                        visual.setInvulnerable(true);
                        visual.setGravity(false);
                        visual.setBrightness(SpiritPalette.DARK.brightness);
                        visual.setShadowRadius(0);
                        visual.setShadowStrength(0);
                        DisplayMotion.smooth(visual);
                        visual.addScoreboardTag("psh_overtake_tendril");
                    });
                    if (closing || CONTROLLED.get(mob.getUniqueId()) != this) { display.remove(); return; }
                    displays.add(display);
                } else {
                    display = displays.get(i);
                    if (!display.isValid()) {
                        displays.forEach(BlockDisplay::remove);
                        displays.clear();
                        return;
                    }
                    if (!draw) continue;
                    tendril.interpolate(display);
                    display.teleport(at);
                    if (closing || CONTROLLED.get(mob.getUniqueId()) != this) return;
                }
                Vector span = next.toVector().subtract(at.toVector());
                double length = span.length();
                if (length < 1e-6) continue;
                float width = .13f * (1f - .35f * i / count);
                var rotation = new Quaternionf().rotateTo(new Vector3f(0, 0, 1),
                        new Vector3f((float) span.getX(), (float) span.getY(), (float) span.getZ()).normalize());
                DisplayMotion.transform(display, new Transformation(new Vector3f(-width / 2, -width / 2, 0).rotate(rotation),
                        rotation, new Vector3f(width, width, (float) length), new Quaternionf()));
            }
        }

        Location curve(Location from, Vector delta, Vector side, double fraction) {
            double envelope = Math.sin(Math.PI * fraction), phase = fraction * 12 - age * .22;
            return from.clone().add(delta.clone().multiply(fraction))
                    .add(side.clone().multiply(Math.sin(phase) * .22 * envelope))
                    .add(0, Math.cos(phase) * .14 * envelope, 0);
        }
    }

    public Overtake(Player player) {
        super(player);
        if (player == null || bPlayer == null) return;
        Overtake active = CoreAbility.getAbility(player, Overtake.class);
        if (active != null) { active.remove(); return; }
        if (!bPlayer.canBendIgnoreBinds(this) || CONTROLLED.size() >= MAX_LEASES
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        var cfg = SpiritModule.getConfig();
        range = finite(cfg.getDouble(PATH + "Range", 16), 16, 1, 40);
        double selection = Math.min(range, finite(cfg.getDouble(PATH + "SelectionRange", 12), 12, 1, 40));
        targetRange = finite(cfg.getDouble(PATH + "TargetRange", 16), 16, 1, 32);
        durationMillis = Math.max(0, cfg.getLong(PATH + "Duration", 0));
        castWorld = player.getWorld();
        Location origin = player.getLocation();
        Vector eye = player.getEyeLocation().toVector();
        List<Mob> candidates = player.getWorld().getNearbyEntities(origin, selection, selection, selection).stream()
                .filter(Mob.class::isInstance).map(Mob.class::cast)
                .filter(mob -> validMob(mob, selection) && !CONTROLLED.containsKey(mob.getUniqueId()))
                .sorted(Comparator.comparingDouble(mob -> mob.getBoundingBox().getCenter().distanceSquared(eye)))
                .limit(Math.min(12, MAX_LEASES - CONTROLLED.size())).toList();
        if (candidates.isEmpty()) return;
        if (!DarkInputs.begin(this, MAX_LEASES)) return;
        for (Mob mob : candidates) {
            if (isRemoved()) return;
            if (!validMob(mob, selection) || closing || CONTROLLED.size() >= MAX_LEASES) continue;
            incoming.put(mob, new EffectTravel.Flight(DisplayOrigin.body(player), .85));
        }
        if (incoming.isEmpty()) remove();
    }

    private void extend() {
        for (Mob mob : List.copyOf(incoming.keySet())) {
            var flight = incoming.get(mob);
            if (closing || flight == null) return;
            if (getRunningTicks() > 80 || !validMob(mob, range) || CONTROLLED.size() >= MAX_LEASES
                    || CONTROLLED.containsKey(mob.getUniqueId())
                    || !flight.advance(this, mob.getBoundingBox().getCenter().toLocation(castWorld))) {
                incoming.remove(mob);
                continue;
            }
            castWorld.spawnParticle(org.bukkit.Particle.WITCH, flight.head(), 3, .04, .04, .04, .001);
            if (!flight.arrived() || incoming.remove(mob) != flight || closing) continue;
            Link link = new Link(mob);
            if (CONTROLLED.putIfAbsent(mob.getUniqueId(), link) != null) continue;
            links.put(mob.getUniqueId(), link);
            if (player.equals(mob.getTarget())) mob.setTarget(null);
        }
    }

    private static double finite(double n, double fallback, double min, double max) {
        return Double.isFinite(n) ? Math.clamp(n, min, max) : fallback;
    }

    private boolean validMob(Mob mob, double radius) {
        return !closing && player != null && player.getWorld() == castWorld && player.isOnline() && !player.isDead()
                && mob.isValid() && !mob.isDead() && !mob.isInvulnerable() && !SpiritSummons.marked(mob)
                && !(mob instanceof Boss) && !(mob instanceof Tameable pet && pet.isTamed())
                && !mob.hasMetadata("NPC") && !mob.hasMetadata("BendingImmunity") && !mob.hasMetadata("BendingMovementImmunity")
                && !mob.getScoreboardTags().contains("wilds:uncontrollable")
                && !mob.getScoreboardTags().contains("wilds:boss")
                && mob.getPersistentDataContainer().getKeys().stream().noneMatch(k -> switch (k.toString()) {
                    case "wildsmobs:mob_type", "wildsnpcs:npc-id" -> true;
                    default -> false;
                })
                && player.getWorld().equals(mob.getWorld())
                && player.getLocation().distanceSquared(mob.getLocation()) <= radius * radius
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, mob.getLocation())
                && !GeneralMethods.isRegionProtectedFromBuild(this, mob.getBoundingBox().getCenter().toLocation(mob.getWorld()))
                && !closing;
    }

    public static boolean permits(Mob mob, LivingEntity target) {
        Link link = CONTROLLED.get(mob.getUniqueId());
        return link == null || link.targetAllowed(target);
    }

    private boolean clear(Mob mob, LivingEntity target) {
        Location from = mob.getBoundingBox().getCenter().toLocation(mob.getWorld());
        Vector direction = target.getBoundingBox().getCenter().subtract(from.toVector());
        return com.projectsevenhavens.airbending.AirMovementRoute.clear(this, from, direction, .08);
    }

    @Override public void progress() {
        if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || durationMillis > 0 && getRunningTicks() * 50L > durationMillis) {
            remove();
            return;
        }
        // Debit every held lease before any mob can act or retarget this tick.
        if (!incoming.isEmpty()) extend();
        if (closing || isRemoved()) return;
        if (links.isEmpty() && !incoming.isEmpty()) return;
        if (links.isEmpty() || !Stamina.spendForAction(this, "PerMobPerTick", links.size())) { remove(); return; }
        for (Link link : new ArrayList<>(links.values())) {
            if (closing) return;
            if (CONTROLLED.get(link.mob.getUniqueId()) != link || !validMob(link.mob, range)) {
                link.close();
                links.remove(link.mob.getUniqueId());
                continue;
            }
            var current = link.mob.getTarget();
            if (current != null && !link.targetAllowed(current)) link.mob.setTarget(null);
            if (closing || CONTROLLED.get(link.mob.getUniqueId()) != link) return;
            link.draw();
            if (closing) return;
            if (getRunningTicks() <= 1 || getRunningTicks() % 10 == 0) {
                Location origin = link.mob.getBoundingBox().getCenter().toLocation(link.mob.getWorld());
                Vector center = origin.toVector();
                var candidates = origin.getWorld().getNearbyEntities(origin, targetRange, targetRange, targetRange).stream()
                        .filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast)
                        .filter(link::targetAllowed).filter(target -> clear(link.mob, target))
                        .sorted(Comparator.comparingDouble(target -> target.getBoundingBox().getCenter().distanceSquared(center))).toList();
                for (LivingEntity target : candidates) {
                    if (closing || CONTROLLED.get(link.mob.getUniqueId()) != link) return;
                    if (!link.targetAllowed(target) || !clear(link.mob, target)) continue;
                    link.mob.setTarget(target);
                    if (closing || CONTROLLED.get(link.mob.getUniqueId()) != link) return;
                    if (target.equals(link.mob.getTarget())) { link.last = target.getUniqueId(); break; }
                }
                var existing = link.mob.getTarget();
                if (existing != null && !link.targetAllowed(existing)) link.mob.setTarget(null);
            }
        }
        if (links.isEmpty() && incoming.isEmpty()) remove();
        age++;
    }

    @Override public void remove() {
        if (closing || isRemoved()) return;
        closing = true;
        incoming.clear();
        List.copyOf(links.values()).forEach(Link::close);
        links.clear();
        if (isStarted()) bPlayer.addCooldown(this);
        super.remove();
    }
    @Override public Object createNewComboInstance(Player player) { return new Overtake(player); }
    @Override public ArrayList<AbilityInformation> getCombination() {
        return new ArrayList<>(List.of(new AbilityInformation("MaliceStance", ClickType.SHIFT_DOWN),
                new AbilityInformation("DarkTether", ClickType.LEFT_CLICK), new AbilityInformation("DarkTether", ClickType.LEFT_CLICK),
                new AbilityInformation("DarkTether", ClickType.SHIFT_UP)));
    }
    @Override public String getName() { return "Overtake"; }
    @Override public String getAbilityType() { return OFFENSE; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(PATH + "Cooldown", 5000)); }
    @Override public boolean isSneakAbility() { return false; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
}
