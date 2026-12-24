package com.projectsevenhavens.spirit.ability.api;

import com.projectsevenhavens.interaction.DisplayMotion;
import com.projectsevenhavens.interaction.DisplayOrigin;
import com.projectsevenhavens.interaction.DisplaySpawn;
import com.projectsevenhavens.interaction.EffectTravel;
import com.projectsevenhavens.spirit.utilities.SpiritPalette;
import com.projectsevenhavens.spirit.utilities.SpiritShards;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.potion.*;
import com.projectsevenhavens.BendingPlayer;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.region.RegionProtection;
import com.projectsevenhavens.airbending.AirMovementRoute;
import com.projectsevenhavens.spirit.utilities.Methods;
import org.bukkit.util.BoundingBox;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.util.TetherPath;
import org.bukkit.util.Vector;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import com.projectsevenhavens.spirit.SpiritModule;

/** Darkermoon's Spirit add-on tether family, integrated with native ProjectSevenHavens safety and configuration. */
public abstract class TetherAbility extends SpiritAbility {
    private record LinkKey(UUID owner, String ability) { }
    private static final class SharedBenefits {
        private static final Set<PotionEffectType> TYPES = java.util.stream.Stream.of(
                "speed", "haste", "strength", "jump_boost", "regeneration", "resistance",
                "fire_resistance", "water_breathing", "night_vision", "luck", "slow_falling",
                "conduit_power", "dolphins_grace", "absorption", "health_boost", "invisibility",
                "hero_of_the_village")
                .map(NamespacedKey::minecraft).map(Registry.EFFECT::get).filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static final int MAX_AREA_RECIPIENTS = 8;
    private static final int MAX_RETARGETS = 64;
    private static final int MAX_ACTIVE_OWNERS = 256;
    private static final double[] HOOP_X = new double[12], HOOP_Y = new double[12];
    static {
        for (int i = 0; i < HOOP_X.length; i++) {
            double angle = i * Math.PI / 6;
            HOOP_X[i] = Math.cos(angle);
            HOOP_Y[i] = Math.sin(angle);
        }
    }
    private static final Map<LinkKey, TetherAbility> ACTIVE = new LinkedHashMap<>();
    private static final Map<UUID, Set<TetherAbility>> PREPARING = new HashMap<>();
    // Only fully extended links participate in lending or health events. Key by the current entity,
    // so a reconnect cannot inherit a queued receipt from the preceding login.
    private static final Map<LivingEntity, Set<TetherAbility>> INCOMING = new IdentityHashMap<>();
    private static final Map<LivingEntity, Set<TetherAbility>> HEALTH = new IdentityHashMap<>();

    private void connect(Link link) {
        link.arrived = true;
        if (connectedCount++ == 0) {
            formedAt = getCurrentTick();
            retargetUntil = formedAt + 10;
        }
        INCOMING.computeIfAbsent(link.target, ignored -> new LinkedHashSet<>()).add(this);
        if (!sharesHealth()) return;
        HEALTH.computeIfAbsent(player, ignored -> new LinkedHashSet<>()).add(this);
        HEALTH.computeIfAbsent(link.target, ignored -> new LinkedHashSet<>()).add(this);
    }

    private void unindex(Map<LivingEntity, Set<TetherAbility>> index, LivingEntity endpoint) {
        var set = index.get(endpoint);
        if (set != null && set.remove(this) && set.isEmpty()) index.remove(endpoint);
    }

    private void detach(Link link) {
        if (!link.arrived) { link.clear(); return; }
        link.arrived = false;
        connectedCount--;
        unindex(INCOMING, link.target);
        if (sharesHealth()) {
            unindex(HEALTH, player);
            unindex(HEALTH, link.target);
        }
        link.clear();
    }

    private static final class Link {
        final LivingEntity target;
        final List<BlockDisplay> segments = new ArrayList<>();
        final Set<PotionEffectType> granted = new HashSet<>();
        final Set<PotionEffectType> instantApplied = new HashSet<>();
        final TetherPath path = new TetherPath();
        final DisplayMotion.Path strand = new DisplayMotion.Path(25);
        long born = -1;
        boolean awakened, arrived;
        Link(LivingEntity target) { this.target = target; }
        void release(PotionEffectType type) {
            if (granted.remove(type)) SpiritBuffs.release(target, this, type);
        }
        void clear() {
            for (var type : Set.copyOf(granted)) release(type);
            for (BlockDisplay segment : segments) segment.remove();
            segments.clear();
        }
    }
    private final List<Link> links = new ArrayList<>();
    private LinkKey key() { return new LinkKey(player.getUniqueId(), getName()); }

    private static boolean hasOwnerCapacity(UUID owner) {
        if (ACTIVE.size() < MAX_ACTIVE_OWNERS) return true;
        Set<UUID> owners = new HashSet<>();
        for (LinkKey key : ACTIVE.keySet()) {
            if (key.owner().equals(owner)) return true;
            owners.add(key.owner());
        }
        return owners.size() < MAX_ACTIVE_OWNERS;
    }
    private double range;
    private int ticks, connectedCount;
    private boolean cleaned;
    private final Map<PotionEffectType, Integer> configuredEffects = new HashMap<>();
    private boolean effectsConfigured;
    private final World castWorld;
    private final int preparationSlot;
    private boolean charged;
    private SpiritShards chargeShards;
    private SpiritPalette palette;
    private long retargetUntil, formedAt;
    private int retargets;
    private long chargeMillis;
    protected TetherAbility(Player player) {
        super(player);
        castWorld = player == null ? null : player.getWorld();
        preparationSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        if (player == null || bPlayer == null || !hasOwnerCapacity(player.getUniqueId())) return;
        TetherAbility old = ACTIVE.get(key());
        if (old != null && !old.hasOriginalBinding()) {
            old.remove();
            old = null;
        }
        if (old == null ? !bPlayer.canBend(this) : !bPlayer.canBendIgnoreCooldowns(this)) return;
        String path = configPath();
        loadEffects(path);
        if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        double legacyRange = sharesHealth() ? SpiritModule.getConfig().getDouble("Abilities.Spirits.Spirit.SpiritTether.Range", 16) : 16;
        double configured = SpiritModule.getConfig().getDouble(path + "Range", legacyRange);
        chargeMillis = Math.clamp(SpiritModule.getConfig().getLong(path + "ChargeTime", 1500), 50, 10000);
        range = Double.isFinite(configured) ? Math.max(1, Math.min(64, configured)) : 16;
        if (old != null && (old.connectedCount == 0 || old.cleaned || getCurrentTick() < old.retargetUntil)) return;
        if (old != null && isAreaTether()) {
            old.remove();
            return;
        }
        List<LivingEntity> selected = select(path);
        if (old != null) {
            if (old.cleaned || ACTIVE.get(key()) != old) return;
            if (!selected.isEmpty() && old.links.stream().anyMatch(link -> link.target == selected.getFirst())) {
                old.retargetUntil = getCurrentTick() + 10;
                return;
            }
            old.remove();
            if (selected.isEmpty() || old.retargets >= MAX_RETARGETS) return;
            retargets = old.retargets + 1;
        }
        for (LivingEntity recipient : selected) links.add(new Link(recipient));
        if (links.isEmpty()) return;
        if (!beginSelection() || cleaned) return;
        if (player.getWorld() != castWorld || !hasOriginalBinding() || player.getInventory().getHeldItemSlot() != preparationSlot
                || !player.isOnline() || player.isDead()) { remove(); return; }
        if (!hasOwnerCapacity(player.getUniqueId()) || ACTIVE.putIfAbsent(key(), this) != null) {
            remove();
            return;
        }
        PREPARING.computeIfAbsent(player.getUniqueId(), ignored -> new HashSet<>()).add(this);
        // Primal variants use the matching Light or Dark cord throughout their windup.
        palette = sharesHealth() ? SpiritPalette.SPIRIT : getName().endsWith("LightTether") ? SpiritPalette.LIGHT : SpiritPalette.DARK;
        if (getElement() == SpiritElement.LIGHT || getElement() == SpiritElement.DARK) chargeShards = new SpiritShards(6, palette);
    }
    private List<LivingEntity> select(String path) {
        double radius = isAreaTether() ? SpiritModule.getConfig().getDouble(path + "SelectionRange", 12) : range;
        double reach = Math.max(1, Math.min(range, Double.isFinite(radius) ? radius : 12));
        var origin = player.getLocation();
        var eye = GeneralMethods.getBendingEye(player);
        var from = eye.toVector();
        var direction = eye.getDirection();
        var box = isAreaTether() ? BoundingBox.of(origin.toVector(), reach, reach, reach)
                : BoundingBox.of(from, from.clone().add(direction.clone().multiply(reach))).expand(.35);
        return castWorld.getNearbyEntities(box).stream().filter(LivingEntity.class::isInstance)
                .map(LivingEntity.class::cast)
                .filter(target -> target.getWorld() == castWorld && target.getLocation().distanceSquared(origin) <= range * range
                        && (isAreaTether() || target.getBoundingBox().expand(.35).rayTrace(from, direction, reach) != null)
                        && eligible(target))
                .sorted(Comparator.comparingDouble(target -> target.getBoundingBox().getCenter().distanceSquared(from)))
                .filter(this::visible)
                .limit(isAreaTether() ? MAX_AREA_RECIPIENTS : 1)
                .toList();
    }

    private boolean visible(LivingEntity target) {
        var eye = player.getEyeLocation();
        return target.getWorld() == castWorld && eye.getWorld() == castWorld
                && AirMovementRoute.clear(this, eye, target.getBoundingBox().getCenter().subtract(eye.toVector()), .08)
                && player.hasLineOfSight(target);
    }

    protected boolean isAreaTether() { return false; }
    protected boolean sharesEffects() { return true; }
    protected boolean sharesHealth() { return false; }
    private boolean hasOriginalBinding() {
        var saved = MultiAbilityManager.playerAbilities.get(player);
        var binds = saved != null ? saved : bPlayer.getAbilities();
        return getName().equalsIgnoreCase(binds.get(preparationSlot + 1));
    }

    private boolean isChargedAndBound() {
        return connectedCount > 0 && !cleaned && hasOriginalBinding();
    }

    /** Existing cords may follow their owner. A new cast cannot borrow this exemption. */
    public boolean trackedBy(Player owner) {
        return owner != null && player == owner && isChargedAndBound() && ACTIVE.get(key()) == this;
    }

    public static void release(Player owner) {
        var pending = PREPARING.get(owner.getUniqueId());
        if (pending != null) for (var tether : List.copyOf(pending)) if (!tether.charged) tether.remove();
    }

    public static boolean reserves(Player owner, String boundName) {
        if (owner == null) return false;
        var pending = PREPARING.get(owner.getUniqueId());
        return pending != null && pending.stream().anyMatch(tether -> !tether.getName().equalsIgnoreCase(boundName));
    }

    private void endPreparation() {
        UUID id = player.getUniqueId();
        var pending = PREPARING.get(id);
        if (pending != null && pending.remove(this) && pending.isEmpty()) PREPARING.remove(id);
        if (chargeShards != null) chargeShards.close();
    }

    public static void preparationSlotChanged(Player owner, int selectedSlot) {
        removeOwnedIf(owner, tether -> !tether.charged && tether.preparationSlot != selectedSlot);
    }

    public static void casterChangedWorld(Player owner, World departedWorld) {
        removeOwnedIf(owner, tether -> tether.castWorld == departedWorld);
    }

    public static void originalBindingChanged(Player owner, int editedSlot, String replacement) {
        removeOwnedIf(owner, tether -> tether.preparationSlot + 1 == editedSlot
                && !tether.getName().equalsIgnoreCase(replacement));
    }

    private static void removeOwnedIf(Player owner, java.util.function.Predicate<TetherAbility> shouldRemove) {
        final UUID ownerId = owner.getUniqueId();
        ACTIVE.entrySet().stream()
                .filter(entry -> entry.getKey().owner().equals(ownerId))
                .map(Map.Entry::getValue)
                .filter(shouldRemove)
                .toList().forEach(TetherAbility::remove);
    }

    private boolean canShareWithPlayers(String name) {
        return name.equals(getName()) && isChargedAndBound() && player.isOnline() && player.isValid()
                && !player.isDead() && !player.hasMetadata("NPC") && player.getGameMode() != GameMode.SPECTATOR
                && player.getWorld() == castWorld && bPlayer.canBendIgnoreBindsCooldowns(this)
                && !GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation());
    }

    private boolean connected(Player recipient) {
        var incoming = INCOMING.get(recipient);
        return incoming != null && incoming.contains(this) && recipient.isOnline() && !recipient.hasMetadata("NPC") && eligible(recipient)
                && recipient.getLocation().distanceSquared(player.getLocation()) <= range * range;
    }

    public static boolean hasChargedTether(String name, Player recipient) {
        return sourceOf(name, recipient) != null;
    }

    /** Display only. Read the last accepted links without replaying cast or region callbacks. */
    public static TetherAbility displayedSource(String name, Player recipient) {
        if (recipient == null || name == null || !Bukkit.isPrimaryThread()) return null;
        Set<TetherAbility> incoming = INCOMING.get(recipient);
        if (incoming == null || recipient.isInvisible()) return null;
        for (TetherAbility tether : List.copyOf(incoming)) {
            Player owner = tether.player;
            var profile = tether.bPlayer;
            if (name.equals(tether.getName()) && tether.trackedBy(owner) && !tether.isRemoved()
                    && owner.isOnline() && owner.isValid() && !owner.isDead() && !owner.hasMetadata("NPC")
                    && owner.getGameMode() != GameMode.SPECTATOR && Bukkit.getPlayer(owner.getUniqueId()) == owner
                    && owner.getWorld() == tether.castWorld && recipient.getWorld() == tether.castWorld
                    && owner.canSee(recipient) && owner.getLocation().distanceSquared(recipient.getLocation()) <= tether.range * tether.range
                    && profile != null && profile.getPlayer() == owner && BendingPlayer.getBendingPlayer(owner) == profile
                    && !profile.isPermaRemoved() && profile.canBendInWorld() && profile.isToggled()
                    && profile.isElementToggled(tether.getElement()) && profile.hasElement(tether.getElement())
                    && tether.isEnabled() && owner.hasPermission("bending.ability." + name)) return tether;
        }
        return null;
    }

    public static TetherAbility sourceOf(String name, Player recipient) {
        Set<TetherAbility> incoming = INCOMING.get(recipient);
        if (incoming == null) return null;
        for (TetherAbility tether : List.copyOf(incoming)) {
            if (tether.canShareWithPlayers(name) && tether.connected(recipient)
                    && !tether.cleaned && incoming.contains(tether)) return tether;
        }
        return null;
    }

    public static boolean hasIncoming(Player player) {
        return INCOMING.containsKey(player);
    }

    public static List<Player> connectedRecipients() {
        if (INCOMING.isEmpty()) return List.of();
        return INCOMING.keySet().stream().filter(Player.class::isInstance).map(Player.class::cast).toList();
    }

    public static Set<UUID> connectedPlayers(String name) {
        Set<UUID> result = new HashSet<>();
        for (Player target : connectedPlayerEntities(name)) result.add(target.getUniqueId());
        return result;
    }

    public static Set<Player> connectedPlayerEntities(String name) {
        Set<Player> result = new HashSet<>();
        for (TetherAbility tether : List.copyOf(ACTIVE.values())) {
            if (!tether.canShareWithPlayers(name)) continue;
            for (Link link : List.copyOf(tether.links)) {
                if (link.target instanceof Player target && tether.connected(target) && !tether.cleaned) result.add(target);
            }
        }
        return result;
    }
    public static Set<Player> chargedSpiritOwners() {
        Set<Player> owners = new HashSet<>();
        for (TetherAbility tether : ACTIVE.values())
            if (tether.isChargedAndBound() && "SpiritTether".equals(tether.getName())
                    && tether.player.isOnline() && !tether.player.isDead() && !tether.player.hasMetadata("NPC"))
                owners.add(tether.player);
        return owners;
    }
    public static long tripleAge(Player owner) {
        long latest = 0;
        for (String name : List.of("SpiritTether", "LightTether", "DarkTether")) {
            TetherAbility tether = ACTIVE.get(new LinkKey(owner.getUniqueId(), name));
            if (tether == null || !tether.trackedBy(owner)) return -1;
            latest = Math.max(latest, tether.formedAt);
        }
        return getCurrentTick() - latest;
    }

    public static Set<Player> tripleTargets(Player owner) {
        Set<Player> result = null;
        for (String name : List.of("SpiritTether", "LightTether", "DarkTether")) {
            TetherAbility tether = ACTIVE.get(new LinkKey(owner.getUniqueId(), name));
            if (tether == null || !tether.isChargedAndBound() || !owner.isOnline() || owner.isDead() || owner.hasMetadata("NPC")
                    || !tether.bPlayer.canBendIgnoreBindsCooldowns(tether)
                    || GeneralMethods.isRegionProtectedFromBuild(tether, owner.getLocation())) return Collections.emptySet();
            Set<Player> matches = new HashSet<>();
            for (Link link : List.copyOf(tether.links)) if (link.target instanceof Player target && tether.connected(target)
                    && tether.trackedBy(owner)) matches.add(target);
            if (result == null) result = matches; else result.retainAll(matches);
        }
        return result == null ? Collections.emptySet() : result;
    }
    public static void endOwned(Player owner) {
        removeOwnedIf(owner, tether -> true);
    }
    public static void suspendPrimalEffects(Player caster, Player target) {
        for (TetherAbility tether : List.copyOf(ACTIVE.values())) for (Link link : List.copyOf(tether.links)) {
            if (!tether.player.equals(caster) && !link.target.equals(caster) && !link.target.equals(target)) continue;
            link.clear();
        }
    }
    public static Set<LivingEntity> healthPartners(LivingEntity source) {
        return new HashSet<>(healthLinks(source).values());
    }

    /** Keep each direction of a reciprocal pair and the exact cast that observed the event. */
    public static Map<TetherAbility, LivingEntity> healthLinks(LivingEntity source) {
        Set<TetherAbility> involved = HEALTH.get(source);
        if (involved == null) return Collections.emptyMap();
        Map<TetherAbility, LivingEntity> links = new LinkedHashMap<>();
        for (TetherAbility tether : List.copyOf(involved)) {
            LivingEntity partner = tether.healthPartner(source);
            if (partner != null) links.put(tether, partner);
        }
        return links;
    }

    public LivingEntity healthPartner(LivingEntity source) {
        if (!sharesHealth() || !isChargedAndBound() || links.isEmpty() || !links.getFirst().arrived) return null;
        LivingEntity target = links.getFirst().target;
        if (source != player && source != target) return null;
        if (!player.isOnline() || !player.isValid() || player.isDead() || player.getWorld() != castWorld
                || !bPlayer.canBendIgnoreBindsCooldowns(this) || !eligible(target)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())
                || target.getLocation().distanceSquared(player.getLocation()) > range * range
                || cleaned || ACTIVE.get(key()) != this) return null;
        return source == player ? target : player;
    }

    private static boolean loadedContact(Location at) {
        World world = at.getWorld();
        return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    private boolean eligible(LivingEntity entity) {
        if (player.getWorld() != castWorld || entity.getWorld() != castWorld) return false;
        Location contact = entity.getBoundingBox().getCenter().toLocation(entity.getWorld());
        if (entity.equals(player) || !entity.isValid() || entity.isDead() || entity instanceof ArmorStand
                || !loadedContact(contact) || !loadedContact(entity.getLocation()) || !player.canSee(entity)
                || GeneralMethods.isRegionProtectedFromBuild(this, contact)
                || GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation())) return false;
        if (entity instanceof Player other && (other.getGameMode() == GameMode.SPECTATOR || other.isInvisible()
                || !other.hasMetadata("NPC") && !other.isOnline())) return false;
        // A custom effect list must never turn PrimalDarkTether into a friendly target selector.
        boolean hostile = !sharesHealth() && !isHarmlessAbility();
        if (!hostile && !sharesHealth()) return true;
        if (entity instanceof Player other && other.getGameMode() == GameMode.CREATIVE
                || entity.isInvulnerable() || entity.hasMetadata("BendingImmunity")
                || entity instanceof Tameable tame && tame.getOwner() != null
                && player.getUniqueId().equals(tame.getOwner().getUniqueId())) return false;
        // A friendly health cord can support a companion without authorizing damage in either direction.
        if (sharesHealth() && !hostile) return !(entity instanceof Player other
                && com.projectsevenhavens.command.Commands.invincible.contains(other.getName()));
        return Methods.canTargetOpponent(player, entity, this);
    }

    private void loadEffects(String path) {
        effectsConfigured = true;

        if (sharesHealth()) return;
        var config = SpiritModule.getConfig();
        Object raw = config.get(path + "Effects");
        List<String> entries = new ArrayList<>();
        if (raw instanceof String text) entries.addAll(Arrays.asList(text.split(",")));
        else if (raw instanceof List<?> list) for (Object entry : list) entries.add(String.valueOf(entry));
        else {
            var section = config.getConfigurationSection(path + "Effects");
            if (section != null) for (String name : section.getKeys(false)) {
                if (section.getBoolean(name + ".Enabled", true)) entries.add(name + section.getInt(name + ".Level", 1));
            }
            else if (intrinsicEffect() != null) configuredEffects.put(intrinsicEffect(), 0);
        }
        for (String entry : entries) {
            String text = entry.trim();
            if (text.isEmpty()) continue;
            var match = java.util.regex.Pattern.compile("([A-Za-z_:]+?)([0-9]+)?").matcher(text);
            if (!match.matches()) { SpiritModule.getInstance().getLogger().warning(getName() + ": invalid effect '" + text + "'; skipped."); continue; }
            String name = match.group(1).replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
            name = switch (name) {
                case "fireresistance" -> "fire_resistance";
                case "healthboost" -> "health_boost";
                case "nightvision" -> "night_vision";
                case "waterbreathing" -> "water_breathing";
                default -> name;
            };
            NamespacedKey key = NamespacedKey.fromString(name);
            PotionEffectType type = key == null ? null : Registry.EFFECT.get(key);
            if (type == null) {
                SpiritModule.getInstance().getLogger().warning(getName() + ": unknown effect '" + text + "'; skipped.");
                continue;
            }
            int level = 1;
            if (match.group(2) != null) {
                try { level = Integer.parseInt(match.group(2)); }
                catch (NumberFormatException invalid) { SpiritModule.getInstance().getLogger().warning(getName() + ": invalid power '" + text + "'; skipped."); continue; }
            }
            level = Math.max(1, Math.min(256, level));
            configuredEffects.merge(type, level - 1, Math::max);
        }
    }
    private boolean hasHarmfulEffects() {
        if (!effectsConfigured) return intrinsicEffect() != null && intrinsicEffect().getCategory() == PotionEffectTypeCategory.HARMFUL;
        return configuredEffects.keySet().stream().anyMatch(type -> type.getCategory() == PotionEffectTypeCategory.HARMFUL);
    }
    protected abstract PotionEffectType intrinsicEffect();
    protected abstract Color tetherColor();
    @Override public boolean consumesSustainedStamina() {
        // A new recipient needs its own charge, but the original paid session still owes upkeep.
        return (charged || retargets > 0) && !cleaned && hasOriginalBinding();
    }

    @Override public void progress() {
        if (cleaned || links.isEmpty()) return;
        if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld
                || !hasOriginalBinding() || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) { remove(); return; }
        if (!charged) {
            if (!player.isSneaking() || player.getInventory().getHeldItemSlot() != preparationSlot
                    || !getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())) { remove(); return; }
            for (Link link : List.copyOf(links)) {
                if (!link.target.getWorld().equals(player.getWorld()) || !eligible(link.target)
                        || link.target.getLocation().distanceSquared(player.getLocation()) > range * range
                        || !isAreaTether() && !visible(link.target)) links.remove(link);
                if (cleaned) return;
            }
            if (links.isEmpty()) { remove(); return; }
            long elapsed = getRunningTicks() * 50L;
            if (elapsed < chargeMillis) { chargeParticles(elapsed); return; }
            if (!Stamina.spend(this, false)) { remove(); return; }
            if (cleaned) return;
            charged = true;
            endPreparation();
            if (cleaned) return;
            bPlayer.addCooldown(this);
        }
        for (Link link : new ArrayList<>(links)) {
            if (!link.target.getWorld().equals(player.getWorld()) || !eligible(link.target)
                    || link.target.getLocation().distanceSquared(player.getLocation()) > range * range
                    || !link.arrived && !visible(link.target)) {
                if (links.remove(link)) detach(link);
            } else updateVisual(link);
            if (cleaned) return;
        }
        if (links.isEmpty()) { remove(); return; }
        if (connectedCount == 0 || ++ticks % 5 != 0) return;
        if (!sharesHealth()) for (Link link : List.copyOf(links)) {
            if (cleaned) return;
            if (link.arrived) applyEffects(link);
        }
    }
    private void chargeParticles(long elapsed) {
        // Paired vertical hoops pulse around both endpoints; moving sparks carry energy along each link.
        double progress = Math.min(1, elapsed / (double) chargeMillis);
        double radius = 0.5 + 0.12 * Math.sin(elapsed / 120.0) + progress * 0.15;
        chargeHoops(player, progress, elapsed, radius);
        Location origin = player.getLocation().add(0, 1, 0);
        // All outgoing pulses meet at exactly zero progress. Combine only those points,
        // inside this cast and frame. Custom protection callbacks still see each original draw.
        boolean packOrigin = links.size() > 1 && RegionProtection.getActiveProtections().isEmpty();
        int atOrigin = 0;
        for (Link link : List.copyOf(links)) {
            if (cleaned) break;
            chargeHoops(link.target, progress, elapsed, radius);
            var delta = link.target.getLocation().add(0, Math.min(1, link.target.getHeight() / 2), 0)
                    .toVector().subtract(origin.toVector());
            for (int pulse = 0; pulse < 3; pulse++) {
                double fraction = ((elapsed / 650.0) + pulse / 3.0) % 1.0;
                for (int trail = 0; trail < 3; trail++) {
                    double along = fraction - trail * 0.035;
                    if (along < 0) continue;
                    if (packOrigin && along == 0 && RegionProtection.getActiveProtections().isEmpty()) {
                        if (chargePointAllowed(origin)) atOrigin++;
                        continue;
                    }
                    Location point = origin.clone().add(delta.getX() * along, delta.getY() * along, delta.getZ() * along)
                            .add(0, Math.sin(Math.PI * along) * 0.22, 0);
                    spawnChargeParticle(point, 1);
                }
            }
        }
        if (atOrigin > 0) castWorld.spawnParticle(palette.particle, origin, atOrigin, 0, 0, 0, 0);
    }
    private void chargeHoops(LivingEntity entity, double progress, long elapsed, double radius) {
        Location center = entity.getLocation().add(0, Math.min(1, entity.getHeight() / 2), 0);
        for (int i = 0; i < HOOP_X.length; i++) {
            double horizontal = HOOP_X[i] * radius, vertical = HOOP_Y[i] * radius;
            Location first = center.clone().add(horizontal, vertical, 0);
            // At the two crossings the next zero-spread particle can have exactly the
            // same coordinates. Keep both particles and every custom protection callback.
            if (first.getX() == center.getX() && center.getZ() + horizontal == center.getZ()
                    && RegionProtection.getActiveProtections().isEmpty()) {
                spawnChargeParticle(first, 2);
            } else {
                spawnChargeParticle(first, 1);
                spawnChargeParticle(center.clone().add(0, vertical, horizontal), 1);
            }
        }
        if (chargeShards == null) return;
        // The two endpoint hoops spin toward one another without drawing a connected cord early.
        boolean owner = entity == player;
        for (int i = 0; i < 3 && !cleaned && !charged; i++) {
            double angle = i * Math.TAU / 3 + (owner ? 1 : -1) * elapsed / 300.0;
            double side = radius * Math.cos(angle);
            Location at = center.clone().add(owner ? side : 0, radius * Math.sin(angle), owner ? 0 : side);
            int index = (owner ? 0 : 3) + i;
            if (at.getWorld() != castWorld || !loadedContact(at) || !castWorld.getWorldBorder().isInside(at)
                    || GeneralMethods.isRegionProtectedFromBuild(this, at)) {
                chargeShards.hide(index);
                continue;
            }
            chargeShards.place(index, at, i == 0 ? palette.body : palette.core, .09F,
                    (float) (.14 + .09 * progress), .09F, owner ? 0 : -Math.PI / 2, angle);
        }
    }
    private boolean chargePointAllowed(Location point) {
        return !cleaned && point.getWorld() == castWorld && loadedContact(point)
                && !GeneralMethods.isRegionProtectedFromBuild(this, point);
    }

    private void spawnChargeParticle(Location point, int count) {
        if (chargePointAllowed(point)) {
            castWorld.spawnParticle(palette.particle, point, count, 0, 0, 0, 0);
        }
    }

    private void applyEffects(Link link) {
        LivingEntity target = link.target;
        Map<PotionEffectType, Integer> effects = new HashMap<>(configuredEffects);
        for (PotionEffect source : sharesEffects() ? player.getActivePotionEffects() : Collections.<PotionEffect>emptyList()) {
            var type = source.getType();
            if (type.getCategory() != PotionEffectTypeCategory.BENEFICIAL || type.isInstant()
                    || !SharedBenefits.TYPES.contains(type)) continue;
            // A borrowed effect can outlive its incoming link. Never copy it back around a loop.
            if (SpiritBuffs.suppliedByTether(player, source) || (!source.isInfinite() && source.getDuration() <= 0)) continue;
            effects.merge(type, Math.clamp(source.getAmplifier(), 0, 255), Math::max);
        }
        for (var type : Set.copyOf(link.granted)) if (!effects.containsKey(type)) link.release(type);
        for (var entry : effects.entrySet()) {
            if (cleaned || !links.contains(link) || !eligible(target)) return;
            // Protection callbacks may have detached the recipient or changed either world.
            if (cleaned || target.getWorld() != castWorld || player.getWorld() != castWorld
                    || target.getLocation().distanceSquared(player.getLocation()) > range * range) return;
            var type = entry.getKey();
            if (type.isInstant()) {
                if (!link.instantApplied.contains(type)
                        && target.addPotionEffect(new PotionEffect(type, 1, entry.getValue(), true, false, true)))
                    link.instantApplied.add(type);
            } else {
                link.granted.add(type);
                SpiritBuffs.maintainTether(target, link, type, entry.getValue());
            }
        }
    }
    private void updateVisual(Link link) {
        LivingEntity target = link.target;
        List<BlockDisplay> segments = link.segments;
        Location from = DisplayOrigin.body(player);
        Location end = target.getLocation().add(0, Math.min(1, target.getHeight() / 2), 0);
        boolean light = palette == SpiritPalette.LIGHT;
        boolean awakened = sharesEffects() && !sharesHealth() && target instanceof Player recipient
                && TrueConnections.awakened(recipient);
        long now = getCurrentTick();
        if (link.born < 0 || link.awakened != awakened) {
            if (link.born < 0) link.born = now;
            link.awakened = awakened;
            link.path.reset();
        }
        // A change of palette never restarts growth. Each recipient connects at its own tip.
        Vector body = from.toVector(), delta = end.toVector().subtract(body);
        double budget = EffectTravel.reach(now - link.born, .45, range + 2);
        if (!link.arrived && budget == 0) return;
        boolean landing = !link.arrived && delta.lengthSquared() <= budget * budget;
        if (!link.arrived && !landing) delta.normalize().multiply(budget);
        double length = delta.length();
        double spacing = Math.max(.6, length / 24);
        int count = Math.clamp((int) Math.ceil(length / spacing), 1, 24);
        link.path.follow(body, delta);
        // Sample the spring every tick. Publish one coherent pose for the entire cord.
        boolean sample = landing || (now - link.born - 1) % DisplayMotion.TICKS == 0;
        var strand = link.strand;
        if (sample) strand.put(0, from);
        double separation = sharesHealth() ? 0 : light ? .14 : -.14;
        while (segments.size() > count) segments.remove(segments.size() - 1).remove();
        Location start = from;
        for (int i = 0; i < count; i++) {
            double fraction = i + 1 == count ? 1 : (i + 1) * spacing / length;
            Location next = link.path.point(from, delta, length, fraction, getRunningTicks(), separation, 1);
            if (!loadedContact(start) || !loadedContact(next)) { remove(); return; }
            if (i < segments.size() && !segments.get(i).isValid()) { remove(); return; }
            if (sample) strand.put(i + 1, next);
            start = next;
        }
        if (!sample || !strand.draw(count + 1) && !landing && segments.size() == count) return;
        for (int i = 0; i < count; i++) {
            start = strand.at(i);
            Location next = strand.at(i + 1);
            // Gold marks a joined LightTether. An ordinary light cord stays ivory.
            Material material = light ? (i % 2 == 1 ? palette.core : awakened ? palette.accent : palette.body)
                    : palette.segment(i);
            BlockDisplay display;
            if (segments.size() <= i) {
                Location zero = start.clone(); zero.setYaw(0); zero.setPitch(0);
                display = DisplaySpawn.block(zero, entity -> {
                    entity.setBlock(material.createBlockData());
                    entity.setPersistent(false); entity.setInvulnerable(true); entity.setGravity(false);
                    entity.setGlowing(true); entity.setGlowColorOverride(tetherColor());
                    entity.setBrightness(palette.brightness);
                    entity.setShadowRadius(0); entity.setShadowStrength(0); entity.setViewRange(1.5f);
                    DisplayMotion.smooth(entity);
                    entity.addScoreboardTag("psh_spirit_tether");
                });
                if (cleaned || !links.contains(link)) { display.remove(); return; }
                segments.add(display);
            } else display = segments.get(i);
            if (!display.isValid()) { remove(); return; }
            if (display.getBlock().getMaterial() != material) display.setBlock(material.createBlockData());
            strand.interpolate(display);
            display.setGlowColorOverride(tetherColor());
            start.setYaw(0); start.setPitch(0);
            if (!display.teleport(start) || cleaned || !links.contains(link)) { remove(); return; }
            float base = isAreaTether() ? .19f : .15f;
            float width = base * (1 - .35f * i / count);
            DisplayMotion.transform(display, TetherPath.rod(start, next, width, 0));
        }
        if (landing && !cleaned && links.contains(link)) connect(link);
    }

    private String configPath() {
        return "Abilities.Spirits." + ((SpiritElement) getElement()).getConfigName() + "." + getName() + ".";
    }
    public static void cleanupAll() {
        for (TetherAbility link : List.copyOf(ACTIVE.values())) link.remove();
        TrueConnections.clearConnections();
    }
    @Override public void remove() {
        if (cleaned) return;
        cleaned = true;
        if (player != null) {
            endPreparation();
            ACTIVE.remove(key(), this);
        }
        for (Link link : List.copyOf(links)) detach(link);
        links.clear();
        super.remove();
    }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public long getCooldown() { return Math.max(0, SpiritModule.getConfig().getLong(configPath() + "Cooldown", 500)); }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return !sharesHealth() && !hasHarmfulEffects(); }
    @Override public boolean isIgniteAbility() { return false; }
    @Override public boolean isExplosiveAbility() { return false; }
    @Override public String getAbilityType() { return UTILITY; }
    @Override public String getAuthor() { return "Darkermoon"; }
    @Override public String getInstructions() {
        return isAreaTether()
                ? "Hold sneak to link up to eight nearby visible creatures. Release after charging. Sneak again to disconnect."
                : "Aim at a creature and hold sneak to link. Release after charging. Hold sneak on another target to retarget or sneak away from creatures to disconnect.";
    }
}
