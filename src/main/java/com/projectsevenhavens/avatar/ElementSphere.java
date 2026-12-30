package com.projectsevenhavens.avatar;

import com.projectsevenhavens.util.BloodGate;

import com.projectsevenhavens.util.BloodTuning;

import com.projectsevenhavens.util.BloodRules;

import java.util.ArrayList;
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
    private static final int RING_SIZE = BloodTuning.Constant_ElementSphere_RING_SIZE;
    static final int ENDING = 5;
    private final AvatarVisuals rings = new AvatarVisuals(this, 4 * RING_SIZE);
    private final double[] angles = new double[RING_SIZE + 5], trig = new double[2 * (RING_SIZE + 5)];
    private final double[] positions = new double[4 * 3 * RING_SIZE];
    private final double[] rays = new double[positions.length], ring = new double[5];
    private final int[] commands = new int[positions.length], palette = new int[4];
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

    private enum Action {
        START, BIND, PAY, ANNOUNCE, REQUIRE_CONTROL, LOAD_RESERVES, PRESENT, REMOVE,
        END, FLY, REPEL, REDRAW, ADVANCE, FINISH
    }
    private static final Action[] ACTIONS = Action.values();
    private double repelRange;
    private int repelBudget, probeDepth;

    public ElementSphere(Player player) {
        super(player);
        CastChecks.open(this, this::open);
    }

    private boolean eligible() {
        var policy = BloodGate.ElementSphere_eligible;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> closing;
                case 2 -> isRemoved();
                case 3 -> player.getWorld() == world;
                case 4 -> bPlayer.hasElement(Element.AVATAR);
                case 5 -> player.getGameMode() != GameMode.SPECTATOR;
                case 6 -> player.isGliding();
                case 7 -> AvatarContact.movable(player);
                case 8 -> hasAbility(player, AirSpout.class);
                case 9 -> hasAbility(player, WaterSpout.class);
                case 10 -> hasAbility(player, FireJet.class);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void open() {
        world = player.getWorld();
        slot = player.getInventory().getHeldItemSlot() + 1;
        var gate372 = BloodGate.ElementSphere_open_gate1.observe(eligible());
        if (gate372.probe == 2) gate372 = gate372.observe(MultiAbilityManager.hasMultiAbilityBound(player));
        if (gate372.accept()) return;
        boolean any = false;
        for (int i = 0; i < uses.length; i++) {
            uses[i] = Wilds.ticks(this, MODES[i].key + "-uses", 20);
            var effectGate53 = BloodGate.ElementSphere_open_effect1.observe(uses[i] > 0);
            if (effectGate53.probe == 2) effectGate53 = effectGate53.observe(permitted(MODES[i]));
            if (effectGate53.accept()) any = true;
        }
        int streamCost = BloodRules.avatar_sphere_open(uses, Wilds.ticks(this, "stream-required-uses", BloodTuning.Wilds_ElementSphere_StreamRequiredUses));
        int stock = BloodRules.constellations_stock(any, !any && permitted(Mode.STREAM), streamCost);
        needed = Math.abs(stock);
        if (stock <= 0) return;
        long requested = Math.round(power("duration", BloodTuning.Rule_ElementSphere_power_duration_Default));
        double[] limits = { power("height", BloodTuning.Rule_ElementSphere_power_height_Default),
                AvatarState.referenceValue(bPlayer, "speed", Wilds.number(this, "flight-speed", BloodTuning.Wilds_ElementSphere_FlightSpeed)), 0, 0, 0 };
        int[] actions = new int[8];
        duration = BloodRules.elements_open(requested, limits, actions);
        probeDepth = (int) limits[2];
        repelRange = limits[3];
        repelBudget = (int) limits[4];
        height = limits[0];
        speed = limits[1];
        cooldown = Math.round(AvatarState.referenceValue(bPlayer, "cooldown", Wilds.cooldown(this, BloodTuning.Wilds_ElementSphere_Cooldown)));
        blue = bPlayer.canUseSubElement(Element.BLUE_FIRE);
        BloodRules.constellations_orbit(blue, ring, palette);
        runActions(actions, actions.length);
    }

    private void runActions(int[] actions, int count) {
        for (int i = 0; i < count; i++) {
            switch (ACTIONS[actions[i]]) {
                case START -> start(false);
                case BIND -> {
                    var gate373 = BloodGate.ElementSphere_runActions_gate1.observe(CastChecks.active(this));
                    if (gate373.probe == 2) gate373 = gate373.observe(eligible());
                    if (gate373.probe == 3) gate373 = gate373.observe(MultiAbilityManager.hasMultiAbilityBound(player));
                    if (gate373.probe == 4) gate373 = gate373.observe(player.getInventory().getHeldItemSlot() + 1 != slot);
                    if (gate373.probe == 5) gate373 = gate373.observe(bPlayer.canBend(this));
                    if (gate373.accept()) {
                        remove();
                        return;
                    }
                    MultiAbilityManager.bindMultiAbility(player, getName());
                    if (MultiAbilityManager.hasMultiAbilityBound(player, getName()))
                        overlay = MultiAbilityManager.getSessionToken(player);
                }
                case PAY -> {
                    var gate374 = BloodGate.ElementSphere_runActions_gate2.observe(ownsOverlay());
                    if (gate374.probe == 2) gate374 = gate374.observe(eligible());
                    if (gate374.probe == 3) gate374 = gate374.observe(CastChecks.bound(this, slot));
                    if (gate374.probe == 4) gate374 = gate374.observe(bPlayer.canBendIgnoreBinds(this));
                    if (gate374.probe == 5) gate374 = gate374.observe(ownsOverlay());
                    if (gate374.probe == 6) gate374 = gate374.observe(isRemoved());
                    if (gate374.probe == 7) gate374 = gate374.observe(Stamina.spend(this, false));
                    if (gate374.accept()) {
                        releaseOverlay();
                        remove();
                        return;
                    }
                    paid = true;
                }
                case ANNOUNCE -> { ChatUtil.castStarted(this); bPlayer.addCooldown(this); }
                case REQUIRE_CONTROL -> { if (!controls()) { remove(); return; } }
                case LOAD_RESERVES -> {
                    for (int k = 0; k < palette.length; k++) {
                        reserves[k] = switch (palette[k]) {
                            case 0 -> Material.GLASS.createBlockData();
                            case 1 -> earthSurface();
                            case 2 -> Material.FIRE.createBlockData();
                            case 3 -> Material.SOUL_FIRE.createBlockData();
                            case 4 -> Material.BLUE_ICE.createBlockData();
                            default -> throw new IllegalStateException("Unknown sphere reserve");
                        };
                    }
                }
                case PRESENT -> { render(); if (controls()) fly(); }
                case REMOVE -> { remove(); return; }
                case END -> end();
                case FLY -> fly();
                case REPEL -> { if (controls()) repel(); }
                case REDRAW -> { if (controls()) render(); }
                case ADVANCE -> {
                    for (var shot : List.copyOf(shots)) {
                        if (isRemoved()) return;
                        if (!shot.advance()) retire(shot);
                    }
                }
                case FINISH -> { if (BloodRules.constellations_finish(ended, false, shots.size())) remove(); }
            }
        }
    }

    double power(String key, double fallback) {
        return AvatarState.referenceValue(bPlayer, key, Wilds.number(this, key, fallback));
    }

    private boolean permitted(Mode mode) {
        return player.hasPermission("bending.ability.ElementSphere." + mode.label);
    }

    private boolean ownsOverlay() {
        var policy = BloodGate.ElementSphere_ownsOverlay;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> overlay != null;
                case 2 -> MultiAbilityManager.getSessionToken(player) == overlay;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    private void releaseOverlay() {
        boolean release = ownsOverlay();
        overlay = null;
        if (release) MultiAbilityManager.unbindMultiAbility(player);
    }

    public boolean controls() {
        var policy = BloodGate.ElementSphere_controls;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> ended;
                case 3 -> eligible();
                case 4 -> ownsOverlay();
                case 5 -> CastChecks.bound(this, slot);
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }

    void requestEnd() {
        // Bukkit commits the held slot after the event. Restore the saved slot in progress().
        if (controls()) endRequested = true;
    }

    private enum Fire { DEBIT, CHECK_OWNER, COMMIT, LAUNCH, STREAM, SINGLE, HINT }
    private static final Fire[] FIRE = Fire.values();

    void punch() {
        var gate375 = BloodGate.ElementSphere_punch_gate1.observe(firing);
        if (gate375.probe == 2) gate375 = gate375.observe(endRequested);
        if (gate375.probe == 3) gate375 = gate375.observe(controls());
        if (gate375.accept()) return;
        var gate376 = BloodGate.ElementSphere_punch_gate2.observe(CastChecks.maintain(this, false));
        if (gate376.probe == 2) gate376 = gate376.observe(endRequested);
        if (gate376.accept()) return;
        long tick = getCurrentTick();
        int index = player.getInventory().getHeldItemSlot();
        int[] price = new int[3];
        int decision = BloodRules.elements_punch(index, player.isSneaking(), tick, lastExitPunch,
                getRunningTicks(), duration, ready, shots.size(), uses, needed, price);
        if (decision == 3) { end(); return; }
        if (decision == 2) { lastExitPunch = tick; return; }
        if (decision != 1) return;
        Mode mode = MODES[index];
        boolean stream = price[0] != 0;
        if (!permitted(mode)) return;
        firing = true;
        try {
            Location eye = GeneralMethods.getBendingEye(player);
            var gate377 = BloodGate.ElementSphere_punch_gate3.observe(CastChecks.permitted(this, eye));
            if (gate377.probe == 2) gate377 = gate377.observe(Double.isFinite(eye.getDirection().lengthSquared()));
            if (gate377.probe == 3) gate377 = gate377.observe(endRequested);
            if (gate377.probe == 4) gate377 = gate377.observe(controls());
            if (gate377.probe == 5) gate377 = gate377.observe(index != player.getInventory().getHeldItemSlot());
            if (gate377.accept()) return;
            double cost = Wilds.number(this, stream ? "stream-cost" : "shot-cost", price[1]);
            int[] program = new int[6];
            double debit = BloodRules.constellations_fire(cost, stream, program);
            int remaining = 0;
            for (int code : program) {
                switch (FIRE[code]) {
                    case DEBIT -> {
                        if (!Stamina.spendAmount(this, debit)) {
                            if (BloodRules.constellations_settle(false, Stamina.exhausted(player), 0, false) == 1) remove();
                            return;
                        }
                    }
                    case CHECK_OWNER -> { if (!controls()) return; }
                    case COMMIT -> remaining = BloodRules.cosmic_commit(uses, index, needed, tick,
                            Math.round(power(mode.key + "-cooldown", price[2])), ready);
                    case LAUNCH -> {
                        var shot = new SphereShot(this, mode, eye, blue, terrain);
                        shots.add(shot);
                        shot.launch();
                        if (isRemoved()) return;
                    }
                    case STREAM, SINGLE -> {
                        var decision270 = BloodGate.ElementSphere_punch_decision1.observe(remaining >= 0);
                        if (decision270.probe == 2) decision270 = decision270.observe(FIRE[code] == Fire.STREAM);
                        if (decision270.probe == 3) decision270 = decision270.observe(Wilds.flag(this, "stream-ends", BloodTuning.Wilds_ElementSphere_StreamEnds));
                        boolean ends = decision270.accept();
                        if (BloodRules.constellations_settle(true, false, remaining, ends) == 2) { end(); return; }
                        render();
                    }
                    case HINT -> {
                        if (controls()) ChatUtil.sendActionBar(mode.element.getColor() + mode.label + " "
                                + remaining + " left", player);
                    }
                }
            }
        } finally { firing = false; }
    }

    private void fly() {
        Location feet = player.getLocation();
        var gate378 = BloodGate.ElementSphere_fly_gate1.observe(CastChecks.permitted(this, feet));
        if (gate378.probe == 2) gate378 = gate378.observe(controls());
        if (gate378.accept()) { remove(); return; }
        double floor = Double.NEGATIVE_INFINITY;
        int low = BloodRules.constellations_floor(feet.getBlockY(), probeDepth, world.getMinHeight());
        for (int y = feet.getBlockY(); y >= low; y--) {
            var block = world.getBlockAt(feet.getBlockX(), y, feet.getBlockZ());
            var gate379 = BloodGate.ElementSphere_fly_gate2.observe(block.isPassable());
            if (gate379.probe == 2) gate379 = gate379.observe(block.isLiquid());
            if (gate379.accept()) {
                floor = y;
                break;
            }
        }
        player.setFallDistance(0);
        int lease = BloodRules.elements_hover(feet.getY(), floor, height, flight,
                player.getGameMode() == GameMode.CREATIVE);
        if (lease != 0) {
            if (lease == 2) {
                flightHandler.createInstance(player, getName());
                flight = true;
            }
            if (!player.getAllowFlight()) player.setAllowFlight(true);
            if (!player.isFlying()) player.setFlying(true);
        } else releaseFlight();
        var gate380 = BloodGate.ElementSphere_fly_gate3.observe(player.isSneaking());
        if (gate380.probe == 2) gate380 = gate380.observe(speed == 0);
        if (gate380.accept()) return;
        Vector aim = GeneralMethods.getBendingEye(player).getDirection();
        double[] impulse = { aim.getX(), aim.getY(), aim.getZ() };
        if (BloodRules.cosmic_flight(feet.getY(), floor, height, speed, impulse))
            CastChecks.moveSelf(this, new Vector(impulse[0], impulse[1], impulse[2]));
    }

    private void releaseFlight() {
        if (!flight) return;
        flight = false;
        var lease = flightHandler.getInstance(player);
        var liveBranch78 = BloodGate.ElementSphere_releaseFlight_branch1.observe(lease != null);
        if (liveBranch78.probe == 2) liveBranch78 = liveBranch78.observe(lease.getPlayer() == player);
        if (liveBranch78.accept()) flightHandler.removeInstance(player, getName());
    }

    private void repel() {
        Location feet = player.getLocation(), origin = feet.clone().add(0, ring[1], 0);
        int budget = repelBudget;
        for (var entity : world.getNearbyEntities(origin, repelRange, repelRange, repelRange, GeneralMethods.getLivingEntityFilter())) {
            var liveBranch79 = BloodGate.ElementSphere_repel_branch1.observe(controls());
            if (liveBranch79.probe == 2) liveBranch79 = liveBranch79.observe(--budget < 0);
            if (liveBranch79.accept()) return;
            if (!(entity instanceof LivingEntity target)) continue;
            var liveBranch80 = BloodGate.ElementSphere_repel_branch2.observe(target == player);
            if (liveBranch80.probe == 2) liveBranch80 = liveBranch80.observe(ProjectileContact.overlapsSphere(origin, repelRange, target.getBoundingBox()));
            if (liveBranch80.probe == 3) liveBranch80 = liveBranch80.observe(AvatarContact.enemy(this, player.getEyeLocation(), target));
            if (liveBranch80.accept()) continue;
            Location eye = player.getEyeLocation(), at = target.getLocation();
            double[] v = new double[3];
            if (BloodRules.constellations_motion(4, at.getX(), at.getY(), at.getZ(), feet.getX(), feet.getY(), feet.getZ(),
                    0, 0, v)) AvatarContact.push(this, eye, target, new Vector(v[0], v[1], v[2]));
        }
    }

    /** Capture the first exposed floor once. A sphere never takes a block or looks through cover. */
    private BlockData earthSurface() {
        Location at = player.getLocation();
        int low = BloodRules.constellations_floor(at.getBlockY(), probeDepth, Integer.MIN_VALUE);
        for (; at.getBlockY() >= low && BlockSource.loaded(at); at.subtract(0, 1, 0)) {
            var floor = at.getBlock();
            var gate381 = BloodGate.ElementSphere_earthSurface_gate1.observe(floor.isPassable());
            if (gate381.probe == 2) gate381 = gate381.observe(floor.isLiquid());
            if (gate381.accept()) continue;
            var liveBranch81 = BloodGate.ElementSphere_earthSurface_branch1.observe(CastChecks.permitted(this, at));
            if (liveBranch81.probe == 2) liveBranch81 = liveBranch81.observe(EarthAbility.isEarthbendable(player, getName(), floor));
            if (liveBranch81.probe == 3) liveBranch81 = liveBranch81.observe(BlockSource.loaded(at));
            if (liveBranch81.probe == 4) liveBranch81 = liveBranch81.observe(floor.getType().isOccluding());
            if (liveBranch81.probe == 5) liveBranch81 = liveBranch81.observe(TempBlock.isTempBlock(floor));
            if (liveBranch81.probe == 6) liveBranch81 = liveBranch81.observe(floor.getState() instanceof TileState);
            if (liveBranch81.accept())
                return floor.getBlockData();
            break;
        }
        return Material.STONE.createBlockData();
    }

    BlockData reserve(Mode mode) {
        return reserves[mode.ordinal()];
    }

    private void render() {
        Location center = player.getLocation().add(0, ring[0], 0);
        double phase = BloodRules.cosmic_phase(getRunningTicks(), angles);
        for (int n = 0; n < angles.length; n++) {
            trig[2 * n] = Math.cos(angles[n]);
            trig[2 * n + 1] = Math.sin(angles[n]);
        }
        if (!BloodRules.cosmic_rings(trig, positions)) return;
        int count = BloodRules.constellations_rings(positions, uses, rays, commands);
        for (int index = 0; index < count; index++) {
            var gate382 = BloodGate.ElementSphere_render_gate1.observe(isRemoved());
            if (gate382.probe == 2) gate382 = gate382.observe(ended);
            if (gate382.accept()) return;
            int p = index * 3, mode = commands[p], fallback = commands[p + 2];
            var gate383 = BloodGate.ElementSphere_render_gate2.observe(fallback < 0);
            if (gate383.probe == 2) gate383 = gate383.observe(uses[mode] <= 0);
            if (gate383.accept()) { rings.hide(index); continue; }
            double angle = angles[commands[p + 1]];
            Location at = center.clone().add(positions[p], positions[p + 1], positions[p + 2]);
            Vector ray = new Vector(rays[p], rays[p + 1], rays[p + 2]);
            var gate384 = BloodGate.ElementSphere_render_gate3.observe(CastChecks.permitted(this, at));
            if (gate384.probe == 2) gate384 = gate384.observe(GeneralMethods.projectileClear(world, at.toVector(), ring[2]));
            if (gate384.probe == 3) gate384 = gate384.observe(BlockSource.clearAim(center, ray, ring[3], null));
            if (gate384.accept()) {
                rings.hide(index);
                continue;
            }
            BlockData block = reserves[mode];
            Quaternionf rotation = new Quaternionf().rotateY((float) phase).rotateZ((float) angle);
            float size = (float) ring[4];
            var effectGate54 = BloodGate.ElementSphere_render_effect1.observe(rings.place(index, at, block, size, size, rotation));
            if (effectGate54.probe == 2) effectGate54 = effectGate54.observe(isRemoved());
            if (effectGate54.probe == 3) effectGate54 = effectGate54.observe(fallback > 0);
            if (effectGate54.accept())
                world.spawnParticle(Particle.BLOCK, at, fallback, .02, .02, .02, 0, block);
        }
    }

    @Override public void progress() {
        var gate385 = BloodGate.ElementSphere_progress_gate1.observe(closing);
        if (gate385.probe == 2) gate385 = gate385.observe(isRemoved());
        if (gate385.accept()) return;
        var decision271 = BloodGate.ElementSphere_progress_decision1.observe(paid);
        if (decision271.probe == 2) decision271 = decision271.observe(world == player.getWorld());
        if (decision271.probe == 3) decision271 = decision271.observe(bPlayer.hasElement(Element.AVATAR));
        if (decision271.probe == 4) decision271 = decision271.observe(CastChecks.maintain(this, false));
        if (decision271.probe == 5) decision271 = decision271.observe(CastChecks.bound(this, slot));
        boolean maintained = decision271.accept();
        boolean finished = ended;
        var decision272 = BloodGate.ElementSphere_progress_decision2.observe(maintained);
        if (decision272.probe == 2) decision272 = decision272.observe(finished);
        if (decision272.probe == 3) decision272 = decision272.observe(controls());
        boolean owned = decision272.accept();
        int[] actions = new int[5];
        int count = BloodRules.elements_tick(maintained, finished, owned, endRequested,
                owned ? player.getInventory().getHeldItemSlot() : -1, owned ? getRunningTicks() : 0,
                duration, uses, actions);
        runActions(actions, count);
    }

    private void end() {
        if (ended) return;
        ended = true;
        try { releaseFlight(); }
        finally {
            try { rings.close(); }
            finally { releaseOverlay(); }
        }
        if (BloodRules.constellations_finish(ended, closing, shots.size())) remove();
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
        if (BloodRules.constellations_finish(ended, false, shots.size())) remove();
    }

    @Override public void remove() {
        var gate386 = BloodGate.ElementSphere_remove_gate1.observe(isRemoved());
        if (gate386.probe == 2) gate386 = gate386.observe(closing);
        if (gate386.accept()) return;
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
    @Override public boolean isCollidable() {
        var policy = BloodGate.ElementSphere_isCollidable;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> shots() > 0;
                case 2 -> isRemoved();
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public double getCollisionRadius() { return com.projectsevenhavens.util.BloodCatalog.ElementSphere.getCollisionRadius; }
    @Override public boolean consumesSustainedStamina() {
        var policy = BloodGate.ElementSphere_consumesSustainedStamina;
        while (policy.probe > 0) {
            policy = policy.observe(switch (policy.probe) {
                case 1 -> paid;
                case 2 -> endRequested;
                case 3 -> ended;
                default -> throw new IllegalStateException("Unknown cast observation");
            });
        }
        return policy.accept();
    }
    @Override public Location getLocation() { return player == null ? null : player.getLocation(); }
    @Override public String getName() { return "ElementSphere"; }
    @Override public long getCooldown() { return cooldown; }
    @Override public boolean isSneakAbility() { return com.projectsevenhavens.util.BloodCatalog.ElementSphere.isSneakAbility; }
    @Override public boolean isHarmlessAbility() { return com.projectsevenhavens.util.BloodCatalog.ElementSphere.isHarmlessAbility; }
    @Override public boolean isIgniteAbility() { return com.projectsevenhavens.util.BloodCatalog.ElementSphere.isIgniteAbility; }
    @Override public boolean isExplosiveAbility() { return com.projectsevenhavens.util.BloodCatalog.ElementSphere.isExplosiveAbility; }
}
