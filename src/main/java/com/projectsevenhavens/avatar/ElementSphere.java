package com.projectsevenhavens.avatar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.projectsevenhavens.Element;
import com.projectsevenhavens.GeneralMethods;
import com.projectsevenhavens.ability.AvatarAbility;
import com.projectsevenhavens.ability.EarthAbility;
import com.projectsevenhavens.ability.MultiAbility;
import com.projectsevenhavens.ability.util.Collision;
import com.projectsevenhavens.ability.util.MultiAbilityManager;
import com.projectsevenhavens.ability.util.MultiAbilityManager.MultiAbilityInfoSub;
import com.projectsevenhavens.ability.util.Stamina;
import com.projectsevenhavens.airbending.AirSpout;
import com.projectsevenhavens.firebending.FireJet;
import com.projectsevenhavens.interaction.CastChecks;
import com.projectsevenhavens.interaction.ElementalPart;
import com.projectsevenhavens.util.BlockSource;
import com.projectsevenhavens.util.ChatUtil;
import com.projectsevenhavens.util.ProjectileContact;
import com.projectsevenhavens.util.TempBlock;
import com.projectsevenhavens.waterbending.WaterSpout;
import com.projectsevenhavens.wilds.Wilds;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;

/** Finite orbiting reserves. The overlay and flight can end while the final shot is still travelling. */
public final class ElementSphere extends AvatarAbility implements MultiAbility {
    enum Mode {
        AIR("Air", Element.AIR, ElementalPart.AIR_SHOT),
        EARTH("Earth", Element.EARTH, ElementalPart.of(ElementalPart.Matter.EARTH, ElementalPart.State.LAUNCHED)),
        FIRE("Fire", Element.FIRE, ElementalPart.FIRE_SHOT),
        WATER("Water", Element.WATER, ElementalPart.WATER_SHOT),
        STREAM("Stream", Element.AVATAR, ElementalPart.of(ElementalPart.Matter.NONE, ElementalPart.State.LAUNCHED,
                ElementalPart.Effect.GUST, ElementalPart.Effect.WET, ElementalPart.Effect.HEAT));

        final String label, key;
        final Element element;
        final ElementalPart material;

        Mode(String label, Element element, ElementalPart material) {
            this.label = label;
            this.key = label.toLowerCase(java.util.Locale.ROOT);
            this.element = element;
            this.material = material;
        }
    }

    private static final Mode[] MODES = Mode.values();
    private static final int RING_SIZE = 12;
    static final int ENDING = 5;
    private final AvatarVisuals rings = new AvatarVisuals(this, 4 * RING_SIZE);
    private final int[] uses = new int[4];
    private final BlockData[] reserves = new BlockData[uses.length];
    private final long[] ready = new long[MODES.length];
    private final List<SphereShot> shots = new ArrayList<>();
    private final SphereTerrain terrain = new SphereTerrain(this);
    private long cooldown, lastExitPunch = -100;
    private int duration, slot, needed;
    private double height, speed;
    private World world;
    private Object overlay;
    private boolean paid, endRequested, ended, closing, firing, flight, blue;

    public ElementSphere(Player player) {
        super(player);
        CastChecks.open(this, this::open);
    }

    private boolean eligible() {
        return !closing && !isRemoved() && player.getWorld() == world && bPlayer.hasElement(Element.AVATAR)
                && player.getGameMode() != GameMode.SPECTATOR && !player.isGliding() && AvatarContact.movable(player)
                && !hasAbility(player, AirSpout.class) && !hasAbility(player, WaterSpout.class)
                && !hasAbility(player, FireJet.class);
    }

    private void open() {
        world = player.getWorld();
        slot = player.getInventory().getHeldItemSlot() + 1;
        if (!eligible() || MultiAbilityManager.hasMultiAbilityBound(player)) return;
        boolean any = false;
        for (int i = 0; i < uses.length; i++) {
            uses[i] = Math.clamp(Wilds.ticks(this, MODES[i].key + "-uses", 20), 0, 128);
            if (uses[i] > 0 && permitted(MODES[i])) any = true;
        }
        needed = Math.clamp(Wilds.ticks(this, "stream-required-uses", 2), 1, 128);
        if (!any && !(permitted(Mode.STREAM) && enough())) return;
        duration = Math.clamp(Math.round(power("duration", 600)), 1, 1800);
        height = Math.clamp(power("height", 10), 0, 32);
        speed = Math.clamp(AvatarState.referenceValue(bPlayer, "speed", Wilds.number(this, "flight-speed", .6)), 0, 1.5);
        cooldown = Math.round(AvatarState.referenceValue(bPlayer, "cooldown", Wilds.cooldown(this, 100000)));
        blue = bPlayer.canUseSubElement(Element.BLUE_FIRE);
        start(false);
        if (!CastChecks.active(this) || !eligible() || MultiAbilityManager.hasMultiAbilityBound(player)
                || player.getInventory().getHeldItemSlot() + 1 != slot || !bPlayer.canBend(this)) {
            remove();
            return;
        }
        MultiAbilityManager.bindMultiAbility(player, getName());
        if (MultiAbilityManager.hasMultiAbilityBound(player, getName())) overlay = MultiAbilityManager.getSessionToken(player);
        if (!ownsOverlay() || !eligible() || !CastChecks.bound(this, slot) || !bPlayer.canBendIgnoreBinds(this)
                || !ownsOverlay() || isRemoved() || !Stamina.spend(this, false)) {
            releaseOverlay();
            remove();
            return;
        }
        paid = true;
        ChatUtil.castStarted(this);
        bPlayer.addCooldown(this);
        if (!controls()) { remove(); return; }
        reserves[Mode.AIR.ordinal()] = Material.GLASS.createBlockData();
        reserves[Mode.EARTH.ordinal()] = earthSurface();
        reserves[Mode.FIRE.ordinal()] = (blue ? Material.SOUL_FIRE : Material.FIRE).createBlockData();
        reserves[Mode.WATER.ordinal()] = Material.BLUE_ICE.createBlockData();
        if (!controls()) { remove(); return; }
        render();
        if (controls()) fly();
    }

    double power(String key, double fallback) {
        return AvatarState.referenceValue(bPlayer, key, Wilds.number(this, key, fallback));
    }

    private boolean permitted(Mode mode) {
        return player.hasPermission("bending.ability.ElementSphere." + mode.label);
    }

    private boolean ownsOverlay() {
        return overlay != null && MultiAbilityManager.getSessionToken(player) == overlay;
    }

    private void releaseOverlay() {
        boolean release = ownsOverlay();
        overlay = null;
        if (release) MultiAbilityManager.unbindMultiAbility(player);
    }

    public boolean controls() {
        return paid && !ended && eligible() && ownsOverlay() && CastChecks.bound(this, slot);
    }

    private boolean enough() {
        for (int n : uses) if (n < needed) return false;
        return true;
    }

    private boolean empty() {
        for (int n : uses) if (n > 0) return false;
        return true;
    }

    void requestEnd() {
        // Bukkit commits the held slot after the event. Restore the saved slot in progress().
        if (controls()) endRequested = true;
    }

    void punch() {
        if (firing || endRequested || !controls()) return;
        if (!CastChecks.maintain(this, false) || endRequested) return;
        long tick = getCurrentTick();
        int index = player.getInventory().getHeldItemSlot();
        if (index == ENDING) { end(); return; }
        if (player.isSneaking()) {
            if (tick - lastExitPunch < 10) end();
            else lastExitPunch = tick;
            return;
        }
        if (index < 0 || index >= MODES.length || getRunningTicks() < 1 || getRunningTicks() >= duration
                || tick < ready[index] || shots.size() >= 16) return;
        Mode mode = MODES[index];
        boolean stream = mode == Mode.STREAM;
        if (!permitted(mode) || (stream ? !enough() : uses[index] < 1)) return;
        firing = true;
        try {
            Location eye = GeneralMethods.getBendingEye(player);
            if (!CastChecks.permitted(this, eye) || !Double.isFinite(eye.getDirection().lengthSquared())
                    || endRequested || !controls() || index != player.getInventory().getHeldItemSlot()) return;
            double cost = Wilds.number(this, stream ? "stream-cost" : "shot-cost", stream ? 25 : 5);
            if (!Stamina.spendAmount(this, Math.max(0, cost))) {
                if (Stamina.exhausted(player)) remove();
                return;
            }
            if (!controls()) return;
            if (stream) {
                for (int i = 0; i < uses.length; i++) uses[i] -= needed;
            } else uses[index]--;
            ready[index] = tick + Math.clamp(Math.round(power(mode.key + "-cooldown", stream ? 2000 : 10)), 0, 12000);
            var shot = new SphereShot(this, mode, eye, blue, terrain);
            shots.add(shot);
            shot.launch();
            if (isRemoved()) return;
            if (empty() || stream && Wilds.flag(this, "stream-ends", true)) end();
            else {
                render();
                if (controls()) ChatUtil.sendActionBar(mode.element.getColor() + mode.label + " "
                        + (stream ? Arrays.stream(uses).min().orElse(0) / needed : uses[index]) + " left", player);
            }
        } finally { firing = false; }
    }

    private void fly() {
        Location feet = player.getLocation();
        if (!CastChecks.permitted(this, feet) || !controls()) { remove(); return; }
        double floor = Double.NEGATIVE_INFINITY;
        int low = Math.max(world.getMinHeight(), feet.getBlockY() - (int) Math.ceil(height) - 5);
        for (int y = feet.getBlockY(); y >= low; y--) {
            var block = world.getBlockAt(feet.getBlockX(), y, feet.getBlockZ());
            if (!block.isPassable() || block.isLiquid()) {
                floor = y;
                break;
            }
        }
        player.setFallDistance(0);
        if (feet.getY() - floor <= height && player.getGameMode() != GameMode.CREATIVE) {
            if (!flight) {
                flightHandler.createInstance(player, getName());
                flight = true;
            }
            if (!player.getAllowFlight()) player.setAllowFlight(true);
            if (!player.isFlying()) player.setFlying(true);
        } else releaseFlight();
        if (!player.isSneaking() || speed == 0) return;
        Vector velocity = GeneralMethods.getBendingEye(player).getDirection().multiply(speed);
        if (feet.getY() + velocity.getY() > floor + 1 + height) velocity.setY(Math.min(-.08, velocity.getY()));
        CastChecks.moveSelf(this, velocity);
    }

    private void releaseFlight() {
        if (!flight) return;
        flight = false;
        var lease = flightHandler.getInstance(player);
        if (lease != null && lease.getPlayer() == player) flightHandler.removeInstance(player, getName());
    }

    private void repel() {
        Location feet = player.getLocation(), origin = feet.clone().subtract(0, 1, 0);
        int budget = 32;
        for (var entity : world.getNearbyEntities(origin, 2.5, 2.5, 2.5, GeneralMethods.getLivingEntityFilter())) {
            if (!controls() || --budget < 0) return;
            if (!(entity instanceof LivingEntity target) || target == player
                    || !ProjectileContact.overlapsSphere(origin, 2.5, target.getBoundingBox())
                    || !AvatarContact.enemy(this, player.getEyeLocation(), target)) continue;
            AvatarContact.push(this, player.getEyeLocation(), target, target.getLocation().toVector().subtract(feet.toVector()));
        }
    }

    /** Capture the first exposed floor once. A sphere never takes a block or looks through cover. */
    private BlockData earthSurface() {
        Location at = player.getLocation();
        int low = at.getBlockY() - (int) Math.ceil(height) - 5;
        for (; at.getBlockY() >= low && BlockSource.loaded(at); at.subtract(0, 1, 0)) {
            var floor = at.getBlock();
            if (floor.isPassable() && !floor.isLiquid()) continue;
            if (CastChecks.permitted(this, at) && EarthAbility.isEarthbendable(player, getName(), floor)
                    && BlockSource.loaded(at) && floor.getType().isOccluding()
                    && !TempBlock.isTempBlock(floor) && !(floor.getState() instanceof TileState))
                return floor.getBlockData();
            break;
        }
        return Material.STONE.createBlockData();
    }

    BlockData reserve(Mode mode) {
        return reserves[mode.ordinal()];
    }

    private void render() {
        Location center = player.getLocation().add(0, 1, 0);
        double phase = getRunningTicks() * .055;
        for (int i = 0; i < uses.length; i++) {
            Mode mode = MODES[i];
            for (int n = 0; n < RING_SIZE; n++) {
                if (isRemoved() || ended) return;
                int index = i * RING_SIZE + n;
                if (uses[i] <= 0) { rings.hide(index); continue; }
                double angle = phase + Math.TAU * n / RING_SIZE;
                Vector offset = new Vector(2 * Math.cos(angle), 2 * Math.sin(angle), 0);
                if (mode == Mode.FIRE) offset.rotateAroundX(Math.PI / 2);
                else if (mode == Mode.AIR) offset.rotateAroundY(phase * .5);
                else offset.rotateAroundY(mode == Mode.EARTH ? -1.1 : 1.1).rotateAroundX(.4);
                Location at = center.clone().add(offset);
                if (!CastChecks.permitted(this, at) || !GeneralMethods.projectileClear(world, at.toVector(), .125)
                        || !BlockSource.clearAim(center, offset.clone().normalize(), 2, null)) {
                    rings.hide(index);
                    continue;
                }
                BlockData block = reserves[i];
                Quaternionf rotation = new Quaternionf().rotateY((float) phase).rotateZ((float) angle);
                if (!rings.place(index, at, block, .25f, .25f, rotation) && !isRemoved() && n % 2 == 0)
                    world.spawnParticle(Particle.BLOCK, at, 1, .02, .02, .02, 0, block);
            }
        }
    }

    @Override public void progress() {
        if (closing || isRemoved()) return;
        if (!paid || world != player.getWorld() || !bPlayer.hasElement(Element.AVATAR)
                || !CastChecks.maintain(this, false) || !CastChecks.bound(this, slot)) { remove(); return; }
        if (!ended) {
            if (!controls()) { remove(); return; }
            if (endRequested || player.getInventory().getHeldItemSlot() == ENDING || getRunningTicks() >= duration || empty()) end();
            else {
                fly();
                if (controls()) repel();
                if (controls()) render();
            }
        }
        for (var shot : List.copyOf(shots)) {
            if (isRemoved()) return;
            if (!shot.advance()) retire(shot);
        }
        if (ended && shots.isEmpty()) remove();
    }

    private void end() {
        if (ended) return;
        ended = true;
        try { releaseFlight(); }
        finally {
            try { rings.close(); }
            finally { releaseOverlay(); }
        }
        if (!closing && shots.isEmpty()) remove();
    }

    private void retire(SphereShot shot) {
        if (shots.remove(shot)) shot.close();
    }

    @Override public void handleCollision(Collision collision) {
        if (!collision.isRemovingFirst()) return;
        for (var shot : List.copyOf(shots)) {
            if (!shot.point().equals(collision.getLocationFirst())) continue;
            retire(shot);
            break;
        }
        if (ended && shots.isEmpty()) remove();
    }

    @Override public void remove() {
        if (isRemoved() || closing) return;
        closing = true;
        try {
            end();
            for (var shot : List.copyOf(shots)) retire(shot);
        } finally { super.remove(); }
    }

    @Override public ArrayList<MultiAbilityInfoSub> getMultiAbilities() {
        var modes = new ArrayList<MultiAbilityInfoSub>();
        for (Mode mode : MODES) modes.add(new MultiAbilityInfoSub(mode.label, mode.element));
        modes.add(new MultiAbilityInfoSub("Ending", Element.AVATAR));
        return modes;
    }

    @Override public ElementalPart elementAt(Location point) {
        if (shots != null) for (var shot : shots) if (shot.point().equals(point)) return shot.material();
        return ElementalPart.NONE;
    }
    public int remaining(int mode) { return uses != null && mode >= 0 && mode < uses.length ? uses[mode] : 0; }
    public int shots() { return shots == null ? 0 : shots.size(); }
    @Override public List<Location> getLocations() {
        return shots == null ? List.of() : shots.stream().map(shot -> shot.point().clone()).toList();
    }
    @Override public boolean isCollidable() { return shots() > 0 && !isRemoved(); }
    @Override public double getCollisionRadius() { return .25; }
    @Override public boolean consumesSustainedStamina() { return paid && !endRequested && !ended; }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "ElementSphere"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return true; }
    @Override public boolean isHarmlessAbility() { return false; }
    @Override public boolean isIgniteAbility() { return true; }
    @Override public boolean isExplosiveAbility() { return true; }
}
