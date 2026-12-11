package com.projectsevenhavens.spirit.ability.api;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.potion.*;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.Stamina;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import com.projectsevenhavens.spirit.SpiritElement;
import com.projectsevenhavens.spirit.ability.spirit.combo.TrueConnections;
import org.joml.Vector3f;
import org.joml.Quaternionf;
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
    private static final Map<LinkKey, TetherAbility> ACTIVE = new HashMap<>();
    private static final Map<UUID, Set<TetherAbility>> PREPARING = new HashMap<>();
    private static final class Link {
        final LivingEntity target;
        final List<BlockDisplay> segments = new ArrayList<>();
        final Map<PotionEffectType, Integer> granted = new HashMap<>();
        final Set<PotionEffectType> instantApplied = new HashSet<>();
        Link(LivingEntity target) { this.target = target; }
        void releaseRegeneration() {
            if (granted.remove(PotionEffectType.REGENERATION) != null)
                SpiritBuffs.release(target, this, PotionEffectType.REGENERATION);
        }
        void clear() {
            releaseRegeneration();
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
    private int ticks;
    private boolean cleaned;
    private final Map<PotionEffectType, Integer> configuredEffects = new HashMap<>();
    private boolean effectsConfigured;
    private final World castWorld;
    private final int preparationSlot;
    private boolean charged;
    private long retargetUntil;
    private int retargets;
    private long chargeMillis;
    protected TetherAbility(Player player) {
        super(player);
        castWorld = player == null ? null : player.getWorld();
        preparationSlot = player == null ? -1 : player.getInventory().getHeldItemSlot();
        if (player == null || bPlayer == null || !bPlayer.canBend(this)
                || !hasOwnerCapacity(player.getUniqueId())) return;
        String path = configPath();
        loadEffects(path);
        if (GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) return;
        double legacyRange = sharesHealth() ? SpiritModule.getConfig().getDouble("Abilities.Spirits.Spirit.SpiritTether.Range", 16) : 16;
        double configured = SpiritModule.getConfig().getDouble(path + "Range", legacyRange);
        chargeMillis = Math.clamp(SpiritModule.getConfig().getLong(path + "ChargeTime", 1500), 50, 10000);
        range = Double.isFinite(configured) ? Math.max(1, Math.min(64, configured)) : 16;
        TetherAbility old = ACTIVE.get(key());
        if (old != null && !old.hasOriginalBinding()) {
            old.remove();
            old = null;
        }
        if (old != null && (!old.charged || old.cleaned || getCurrentTick() < old.retargetUntil)) return;
        if (old != null && (isAreaTether() || (old.castWorld == castWorld && old.retargets >= MAX_RETARGETS))) {
            old.remove();
            bPlayer.addCooldown(this);
            return;
        }
        if (isAreaTether()) {
            double radius = SpiritModule.getConfig().getDouble(path + "SelectionRange", 12);
            radius = Math.max(1, Math.min(range, Double.isFinite(radius) ? radius : 12));
            var origin = player.getLocation();
            var eyePosition = player.getEyeLocation().toVector();
            GeneralMethods.getEntitiesAroundPoint(origin, radius).stream()
                    .filter(LivingEntity.class::isInstance)
                    .map(LivingEntity.class::cast)
                    .filter(living -> eligible(living) && living.getLocation().distanceSquared(origin) <= range * range
                            && player.hasLineOfSight(living))
                    .sorted(Comparator.comparingDouble(living -> living.getBoundingBox().getCenter().distanceSquared(eyePosition)))
                    .limit(MAX_AREA_RECIPIENTS)
                    .forEach(living -> links.add(new Link(living)));
        } else {
            var origin = player.getLocation();
            var eye = player.getEyeLocation();
            var block = player.getWorld().rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true);
            double reach = block == null ? range : eye.toVector().distance(block.getHitPosition());
            var hit = player.getWorld().rayTraceEntities(eye, eye.getDirection(), reach, 0.35,
                    entity -> entity instanceof LivingEntity living && eligible(living)
                            && living.getLocation().distanceSquared(origin) <= range * range
                            && player.hasLineOfSight(living));
            LivingEntity selected = hit != null && hit.getHitEntity() instanceof LivingEntity living ? living : null;
            if (old != null && selected != null && old.links.stream().anyMatch(link -> link.target.equals(selected))) {
                old.retargetUntil = getCurrentTick() + 10;
                return; // Keep the link and its effects without restarting recovery.
            }
            if (old != null) {
                if (selected != null && old.castWorld == castWorld) retargets = old.retargets + 1;
                old.remove();
                bPlayer.addCooldown(this);
            }
            if (selected != null) links.add(new Link(selected));
        }
        if (links.isEmpty()) return;
        start(false);
        if (!isStarted() || isRemoved() || cleaned) return;
        if (!hasOwnerCapacity(player.getUniqueId()) || ACTIVE.putIfAbsent(key(), this) != null) {
            remove();
            return;
        }
        PREPARING.computeIfAbsent(player.getUniqueId(), ignored -> new HashSet<>()).add(this);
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
        return charged && !cleaned && hasOriginalBinding();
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
        return recipient.isOnline() && !recipient.hasMetadata("NPC") && eligible(recipient)
                && recipient.getLocation().distanceSquared(player.getLocation()) <= range * range;
    }

    public static boolean hasChargedTether(String name, Player recipient) {
        if (recipient == null) return false;
        for (TetherAbility tether : List.copyOf(ACTIVE.values())) {
            if (!name.equals(tether.getName()) || tether.links.stream().noneMatch(link -> link.target == recipient)) continue;
            if (tether.canShareWithPlayers(name) && tether.connected(recipient) && !tether.cleaned) return true;
        }
        return false;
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
    public static Set<Player> tripleTargets(Player owner) {
        Set<Player> result = null;
        for (String name : List.of("SpiritTether", "LightTether", "DarkTether")) {
            TetherAbility tether = ACTIVE.get(new LinkKey(owner.getUniqueId(), name));
            if (tether == null || !tether.isChargedAndBound() || !owner.isOnline() || owner.isDead() || owner.hasMetadata("NPC")
                    || !tether.bPlayer.canBendIgnoreBindsCooldowns(tether)
                    || GeneralMethods.isRegionProtectedFromBuild(tether, owner.getLocation())) return Collections.emptySet();
            Set<Player> matches = new HashSet<>();
            for (Link link : tether.links) if (link.target instanceof Player target && target.isOnline() && !target.hasMetadata("NPC") && tether.eligible(target)
                    && target.getWorld().equals(owner.getWorld()) && target.getLocation().distanceSquared(owner.getLocation()) <= tether.range * tether.range) matches.add(target);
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
            link.releaseRegeneration();
            for (var entry : Map.copyOf(link.granted).entrySet()) {
                PotionEffect present = link.target.getPotionEffect(entry.getKey());
                if (present != null && present.getAmplifier() == entry.getValue() && !present.isInfinite()
                        && present.getDuration() <= 60) link.target.removePotionEffect(entry.getKey());
            }
            link.granted.clear(); link.clear();
        }
    }
    public static Set<LivingEntity> healthPartners(LivingEntity source) {
        return new HashSet<>(healthLinks(source).values());
    }

    /** Keep each direction of a reciprocal pair and the exact cast that observed the event. */
    public static Map<TetherAbility, LivingEntity> healthLinks(LivingEntity source) {
        Map<TetherAbility, LivingEntity> links = new LinkedHashMap<>();
        for (TetherAbility tether : List.copyOf(ACTIVE.values())) {
            LivingEntity partner = tether.healthPartner(source);
            if (partner != null) links.put(tether, partner);
        }
        return links;
    }

    public LivingEntity healthPartner(LivingEntity source) {
        if (!sharesHealth() || !isChargedAndBound() || links.isEmpty()) return null;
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
        return !entity.equals(player) && entity.isValid() && !entity.isDead() && !(entity instanceof ArmorStand)
                && loadedContact(contact) && !GeneralMethods.isRegionProtectedFromBuild(this, contact)
                && !(entity instanceof Player other && (other.getGameMode() == GameMode.SPECTATOR
                    || !other.hasMetadata("NPC") && (!other.isOnline() || !player.canSee(other))))
                && !((hasHarmfulEffects() || sharesHealth()) && entity instanceof Player other
                    && (other.getGameMode() == GameMode.CREATIVE || com.projectsevenhavens.command.Commands.invincible.contains(other.getName())))
                && (!(entity instanceof Player) || !(hasHarmfulEffects() || sharesHealth()) || entity.getWorld().getPVP())
                && !GeneralMethods.isRegionProtectedFromBuild(this, entity.getLocation());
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
    @Override public boolean consumesSustainedStamina() { return isChargedAndBound(); }

    @Override public void progress() {
        if (cleaned || links.isEmpty()) return;
        if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld
                || !hasOriginalBinding() || !bPlayer.canBendIgnoreBindsCooldowns(this)
                || GeneralMethods.isRegionProtectedFromBuild(this, player.getLocation())) { remove(); return; }
        if (!charged) {
            if (!player.isSneaking() || player.getInventory().getHeldItemSlot() != preparationSlot
                    || !getName().equalsIgnoreCase(bPlayer.getBoundAbilityName())) { remove(); return; }
            links.removeIf(link -> !link.target.getWorld().equals(player.getWorld()) || !eligible(link.target)
                    || link.target.getLocation().distanceSquared(player.getLocation()) > range * range
                    || (!isAreaTether() && !player.hasLineOfSight(link.target)));
            if (links.isEmpty()) { remove(); return; }
            long elapsed = getRunningTicks() * 50L;
            if (elapsed < chargeMillis) { chargeParticles(elapsed); return; }
            if (!Stamina.spend(this, false)) { remove(); return; }
            if (cleaned) return;
            charged = true;
            endPreparation();
            retargetUntil = getCurrentTick() + 10;
            bPlayer.addCooldown(this);
        }
        for (Link link : new ArrayList<>(links)) {
            if (!link.target.getWorld().equals(player.getWorld()) || !eligible(link.target)
                    || link.target.getLocation().distanceSquared(player.getLocation()) > range * range) {
                links.remove(link); link.clear();
            } else updateVisual(link);
            if (cleaned) return;
        }
        if (links.isEmpty()) { remove(); return; }
        if (++ticks % 5 != 0) return;
        if (!sharesHealth()) for (Link link : List.copyOf(links)) {
            if (cleaned) return;
            applyEffects(link);
        }
    }
    private void chargeParticles(long elapsed) {
        // Paired vertical hoops pulse around both endpoints; moving sparks carry energy along each link.
        double progress = Math.min(1, elapsed / (double) chargeMillis);
        var dust = new Particle.DustOptions(tetherColor(), 0.7f);
        chargeHoops(player, progress, elapsed, dust);
        Location origin = player.getLocation().add(0, 1, 0);
        for (Link link : links) {
            chargeHoops(link.target, progress, elapsed, dust);
            var delta = link.target.getLocation().add(0, Math.min(1, link.target.getHeight() / 2), 0)
                    .toVector().subtract(origin.toVector());
            for (int pulse = 0; pulse < 3; pulse++) {
                double fraction = ((elapsed / 650.0) + pulse / 3.0) % 1.0;
                for (int trail = 0; trail < 3; trail++) {
                    double along = fraction - trail * 0.035;
                    if (along < 0) continue;
                    Location point = origin.clone().add(delta.clone().multiply(along))
                            .add(0, Math.sin(Math.PI * along) * 0.22, 0);
                    spawnChargeParticle(point, dust);
                }
            }
        }
    }
    private void chargeHoops(LivingEntity entity, double progress, long elapsed, Particle.DustOptions dust) {
        Location center = entity.getLocation().add(0, Math.min(1, entity.getHeight() / 2), 0);
        double radius = 0.5 + 0.12 * Math.sin(elapsed / 120.0) + progress * 0.15;
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            double horizontal = Math.cos(angle) * radius;
            double vertical = Math.sin(angle) * radius;
            spawnChargeParticle(center.clone().add(horizontal, vertical, 0), dust);
            spawnChargeParticle(center.clone().add(0, vertical, horizontal), dust);
        }
    }
    private void spawnChargeParticle(Location point, Particle.DustOptions dust) {
        if (point.getWorld() == castWorld && loadedContact(point)
                && !GeneralMethods.isRegionProtectedFromBuild(this, point)) {
            castWorld.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
        }
    }

    private void applyEffects(Link link) {
        LivingEntity target = link.target;
        Map<PotionEffectType, PotionEffect> effects = new HashMap<>();
        for (var entry : configuredEffects.entrySet())
            effects.put(entry.getKey(), new PotionEffect(entry.getKey(), entry.getKey().isInstant() ? 1 : 60, entry.getValue(), true, false, true));
        for (PotionEffect source : sharesEffects() ? player.getActivePotionEffects() : Collections.<PotionEffect>emptyList()) {
            var type = source.getType();
            if (type.getCategory() != PotionEffectTypeCategory.BENEFICIAL || type.isInstant()
                    || !SharedBenefits.TYPES.contains(type)) continue;
            // Do not feed effects supplied by another tether back into a loop of recipients.
            boolean borrowed = ACTIVE.values().stream().flatMap(tether -> tether.links.stream()).anyMatch(other -> other.target.equals(player)
                    && Objects.equals(other.granted.get(source.getType()), source.getAmplifier())
                    && !source.isInfinite() && source.getDuration() <= 100);
            if (borrowed || (!source.isInfinite() && source.getDuration() <= 0)) continue;
            PotionEffect copy = new PotionEffect(type, 60, source.getAmplifier(),
                    source.isAmbient(), source.hasParticles(), source.hasIcon());
            PotionEffect previous = effects.get(source.getType());
            if (previous == null || copy.getAmplifier() > previous.getAmplifier()) effects.put(source.getType(), copy);
        }
        if (!effects.containsKey(PotionEffectType.REGENERATION)) link.releaseRegeneration();
        for (PotionEffect desired : effects.values()) {
            if (cleaned || !links.contains(link)) return;
            if (desired.getType().equals(PotionEffectType.REGENERATION)) {
                link.granted.put(desired.getType(), desired.getAmplifier());
                SpiritBuffs.maintain(target, link, desired.getType(), desired.getAmplifier());
                continue;
            }
            if (desired.getType().isInstant()) {
                if (!link.instantApplied.contains(desired.getType()) && target.addPotionEffect(desired))
                    link.instantApplied.add(desired.getType());
                continue;
            }
            PotionEffect present = target.getPotionEffect(desired.getType());
            // Preserve stronger or longer effects the target already has, and avoid resetting tick-based healing constantly.
            if (present == null || present.getAmplifier() < desired.getAmplifier()
                    || (present.getAmplifier() == desired.getAmplifier() && !present.isInfinite()
                        && present.getDuration() <= 10 && desired.getDuration() > present.getDuration()))
                if (target.addPotionEffect(desired)) link.granted.put(desired.getType(), desired.getAmplifier());
        }
    }
    private Material tetherMaterial(boolean light, int index) {
        Material[] materials = sharesHealth()
                ? new Material[] {Material.PRISMARINE, Material.CYAN_STAINED_GLASS, Material.LIGHT_BLUE_CONCRETE}
                : isAreaTether()
                    ? (light ? new Material[] {Material.SEA_LANTERN, Material.CALCITE, Material.WHITE_STAINED_GLASS}
                             : new Material[] {Material.OBSIDIAN, Material.AMETHYST_BLOCK, Material.PURPLE_STAINED_GLASS})
                    : (light ? new Material[] {Material.WHITE_CONCRETE, Material.QUARTZ_BLOCK, Material.WHITE_STAINED_GLASS}
                             : new Material[] {Material.PURPLE_CONCRETE, Material.BLACK_CONCRETE, Material.TINTED_GLASS});
        return materials[index % materials.length];
    }
    private void updateVisual(Link link) {
        LivingEntity target = link.target;
        List<BlockDisplay> segments = link.segments;
        Location from = player.getLocation().add(0, 1, 0);
        Location end = target.getLocation().add(0, Math.min(1, target.getHeight() / 2), 0);
        boolean light = getName().endsWith("LightTether");
        int count = Math.min(24, Math.max(1, (int)Math.ceil(from.distance(end) / .6)));
        while (segments.size() > count) segments.remove(segments.size() - 1).remove();
        for (int i = 0; i < count; i++) {
            Location start = curvePoint(from, end, i / (double)count, light);
            Location next = curvePoint(from, end, (i + 1) / (double)count, light);
            if (!start.getWorld().isChunkLoaded(start.getBlockX() >> 4, start.getBlockZ() >> 4)
                    || !next.getWorld().isChunkLoaded(next.getBlockX() >> 4, next.getBlockZ() >> 4)) { remove(); return; }
            Material material = tetherMaterial(light, i);
            BlockDisplay display;
            if (segments.size() <= i) {
                Location zero = start.clone(); zero.setYaw(0); zero.setPitch(0);
                display = start.getWorld().spawn(zero, BlockDisplay.class, entity -> {
                    entity.setBlock(material.createBlockData());
                    entity.setPersistent(false); entity.setInvulnerable(true); entity.setGravity(false);
                    entity.setGlowing(true); entity.setGlowColorOverride(tetherColor());
                    entity.setBrightness(new Display.Brightness(15,15));
                    entity.setShadowRadius(0); entity.setShadowStrength(0); entity.setViewRange(1.5f);
                    entity.setInterpolationDuration(2); entity.setTeleportDuration(2);
                    entity.addScoreboardTag("psh_spirit_tether");
                });
                segments.add(display);
            } else display = segments.get(i);
            if (!display.isValid()) { remove(); return; }
            if (display.getBlock().getMaterial() != material) display.setBlock(material.createBlockData());
            display.setGlowColorOverride(tetherColor());
            start.setYaw(0); start.setPitch(0); display.teleport(start); display.setInterpolationDelay(0);
            float base = isAreaTether() ? .19f : .15f;
            float width = base * (1 - .35f * i / count);
            display.setTransformation(rod(next.toVector().subtract(start.toVector()), width));
        }
    }
    private Location curvePoint(Location start, Location end, double fraction, boolean light) {
        var point = wave(start.toVector(), end.toVector(), fraction, ticks);
        // Separate simultaneous cords while keeping both endpoints attached.
        var delta = end.toVector().subtract(start.toVector());
        var side = delta.clone().crossProduct(new org.bukkit.util.Vector(0,1,0));
        if (side.lengthSquared() < 1e-8) side = new org.bukkit.util.Vector(1,0,0); else side.normalize();
        double offset = sharesHealth() ? 0 : light ? .14 : -.14;
        point.add(side.multiply(offset * Math.sin(Math.PI * fraction)));
        return point.toLocation(start.getWorld());
    }
    private static Vector wave(Vector start, Vector end, double fraction, int tick) {
        Vector delta = end.clone().subtract(start);
        Vector side = delta.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-8) side = new Vector(1, 0, 0); else side.normalize();
        double envelope = Math.sin(Math.PI * fraction), phase = fraction * 12 - tick * .22;
        return start.clone().add(delta.multiply(fraction)).add(side.multiply(Math.sin(phase) * .22 * envelope))
                .add(new Vector(0, Math.cos(phase) * .14 * envelope, 0));
    }
    private static Transformation rod(Vector delta, float width) {
        double length = delta.length();
        if (length < 1e-6) return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.001f), new Quaternionf());
        var direction = new Vector3f((float) delta.getX(), (float) delta.getY(), (float) delta.getZ()).normalize();
        var rotation = new Quaternionf().rotateTo(new Vector3f(0, 0, 1), direction);
        return new Transformation(new Vector3f(-width / 2, -width / 2, 0).rotate(rotation),
                rotation, new Vector3f(width, width, (float) length), new Quaternionf());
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
        for (Link link : links) link.clear();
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
    @Override public String getInstructions() { return "Hold sneak while aiming at a living entity until the particles form a tether. Stay nearby to sustain the tether. Sneak at another entity to retarget, or away from entities to disconnect this tether. Light and dark links can coexist."; }
}
