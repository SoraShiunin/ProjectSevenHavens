package com.projectsevenhavens.spirit.ability.spirit;

import com.projectsevenhavens.util.UiColors;

import com.projectsevenhavens.GeneralMethods;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Particle.DustOptions;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import com.projectsevenhavens.spirit.SpiritModule;
import com.projectsevenhavens.spirit.ability.api.SpiritAbility;

public class Paint extends SpiritAbility {

    private static final String PATH = "Abilities.Spirits.Neutral.Paint.";
    private record Mark(Location point, DustOptions dust, long expires) {}
    private final java.util.Deque<Mark> marks = new java.util.ArrayDeque<>();
    private boolean suppressed;
    private final org.bukkit.World castWorld;
    private Location lastPoint;
    private long cooldown;
    private long duration;

    public Paint(Player player) {
        this(player, true);
    }

    private Paint(Player player, boolean punch) {
        super(player);
        castWorld = player.getWorld();
        if (bPlayer == null || !bPlayer.canBend(this)) return;
        cooldown = SpiritModule.getConfig().getLong(PATH + "Cooldown", 50);
        duration = Math.clamp(SpiritModule.getConfig().getLong(PATH + "Duration", 30000), 50, 60000);
        if (!beginSelection()) return;
        if (!selectedAtOrigin(castWorld) || !bPlayer.canBend(this) || isRemoved()
                || !com.projectsevenhavens.ability.util.Stamina.spend(this, false)) { remove(); return; }
        if (punch) punch();
    }

    public static void input(Player player, boolean punch) {
        Paint cast = getAbility(player, Paint.class);
        if (cast != null && cast.castWorld != player.getWorld()) { cast.remove(); cast = null; }
        if (cast == null) new Paint(player, punch);
        else if (punch && cast.bPlayer.canBend(cast)) cast.punch();
    }

    /** A quick release and re-press may arrive between two progress ticks. */
    public static void release(Player player) {
        Paint cast = getAbility(player, Paint.class);
        if (cast != null && !cast.isRemoved()) cast.suppressed = false;
    }

    private void punch() {
        if (player.isSneaking()) {
            marks.clear();
            lastPoint = null;
            suppressed = true;
        } else add(true);
        bPlayer.addCooldown(this);
    }

    public static boolean sample(Player player, org.bukkit.block.Block block) {
        var registered = getAbility(Paint.class);
        var profile = com.projectsevenhavens.BendingPlayer.getBendingPlayer(player);
        if (registered == null || profile == null || block == null || block.getWorld() != player.getWorld()
                || SelfScale.ownsModeInput(player) || com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)
                || !profile.canBend(registered) || !loaded(block.getLocation())) return false;
        Location eye = GeneralMethods.getBendingEye(player);
        double reach = range() + 1;
        Location center = block.getLocation().add(.5, .5, .5);
        if (eye.distanceSquared(center) > reach * reach || !loadedRay(eye, reach)) return false;
        var ray = eye.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach, org.bukkit.FluidCollisionMode.NEVER, false);
        if (ray == null || !block.equals(ray.getHitBlock())
                || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(player, "Paint", center)) return false;
        selectColor(player, block.getBlockData().getMapColor().asRGB());
        return true;
    }

    private static double range() {
        double raw = SpiritModule.getConfig().getDouble(PATH + "Range", 3);
        return Double.isFinite(raw) ? Math.clamp(raw, .25, 3) : 3;
    }

    private static boolean loaded(Location at) {
        var world = at.getWorld();
        return world != null && at.getBlockY() >= world.getMinHeight() && at.getBlockY() < world.getMaxHeight()
                && world.getWorldBorder().isInside(at) && world.isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4);
    }

    // Bukkit block rays can load chunks. A four-block ray spans at most four chunks.
    private static boolean loadedRay(Location eye, double distance) {
        Location end = eye.clone().add(eye.getDirection().multiply(distance));
        if (!loaded(eye) || !loaded(end)) return false;
        return eye.getWorld().isChunkLoaded(eye.getBlockX() >> 4, end.getBlockZ() >> 4)
                && eye.getWorld().isChunkLoaded(end.getBlockX() >> 4, eye.getBlockZ() >> 4);
    }

    public static void selectColor(Player player, int rgb) {
        rgb &= 0xffffff;
        player.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(SpiritModule.plugin, "paint_color"), org.bukkit.persistence.PersistentDataType.INTEGER, rgb);
        String code = String.format("#%06x", rgb);
        com.projectsevenhavens.util.ChatUtil.sendActionBar(UiColors.SETTING + "Paint colour " + UiColors.TEXT
                + code + " " + net.md_5.bungee.api.ChatColor.of(code) + "■", player);
    }

    private void add(boolean manual) {
        Location eye = GeneralMethods.getBendingEye(player);
        Vector direction = eye.getDirection();
        double range = range();
        if (!loadedRay(eye, range)) return;
        var trace = eye.getWorld().rayTraceBlocks(eye, direction, range, org.bukkit.FluidCollisionMode.NEVER, true);
        Location point = trace == null ? eye.clone().add(direction.multiply(range))
                : trace.getHitPosition().toLocation(eye.getWorld()).subtract(direction.multiply(.06));
        if (!loaded(point) || point.getBlock().getType().isSolid() || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, point)) return;
        if (!manual && lastPoint != null && lastPoint.distanceSquared(point) < .0225) return;
        if (marks.size() >= 64) marks.removeFirst();
        var casts = getAbilities(Paint.class);
        if (casts.stream().mapToInt(p -> p.marks.size()).sum() >= 256) {
            casts.stream().filter(p -> !p.marks.isEmpty()).min(java.util.Comparator.comparingLong(p -> p.marks.getFirst().expires()))
                    .ifPresent(p -> p.marks.removeFirst());
        }
        int rgb = player.getPersistentDataContainer().getOrDefault(new org.bukkit.NamespacedKey(SpiritModule.plugin, "paint_color"),
                org.bukkit.persistence.PersistentDataType.INTEGER, 0x8fc8f5);
        double size = SpiritModule.getConfig().getDouble(PATH + "DustSize", 1);
        float dust = Double.isFinite(size) ? (float) Math.clamp(size, .01, 4) : 1;
        marks.addLast(new Mark(point, new DustOptions(Color.fromRGB(rgb & 0xffffff), dust), getCurrentTick() + Math.round(duration / 50d)));
        lastPoint = point;
    }

    @Override
    public void progress() {
        if (!player.isOnline() || player.isDead() || player.getWorld() != castWorld || !bPlayer.canBendIgnoreBindsCooldowns(this)) { remove(); return; }
        boolean drawing = drawing();
        if (!player.isSneaking()) suppressed = false;
        int drawInterval = Math.max(1, SpiritModule.getConfig().getInt(PATH + "DrawInterval", 1));
        if (drawing && !suppressed && getRunningTicks() % drawInterval == 0) add(false);
        long now = getCurrentTick();
        marks.removeIf(m -> m.expires() <= now || !loaded(m.point())
                || com.projectsevenhavens.GeneralMethods.isRegionProtectedFromBuild(this, m.point()));
        int renderInterval = Math.max(1, SpiritModule.getConfig().getInt(PATH + "RenderInterval", 1));
        if (getRunningTicks() % renderInterval == 0 && !marks.isEmpty()) {
            for (Player viewer : castWorld.getPlayers()) {
                var at = viewer.getLocation();
                for (Mark mark : marks) if (at.distanceSquared(mark.point()) <= 32 * 32)
                    viewer.spawnParticle(Particle.DUST, mark.point(), 1, 0, 0, 0, 0, mark.dust());
            }
        }
        if (!drawing && marks.isEmpty()) remove();
    }

    private boolean drawing() {
        return player.isSneaking() && "Paint".equalsIgnoreCase(bPlayer.getBoundAbilityName())
                && !SelfScale.ownsModeInput(player) && !com.projectsevenhavens.spirit.ability.light.LightForm.ownsModeInput(player)
                && !com.projectsevenhavens.BendingListener.spiritInputReserved(player, getName());
    }

    @Override public boolean consumesSustainedStamina() {
        return !suppressed && drawing();
    }

    @Override public long getCooldown() {
        return cooldown;
    }

    @Override
    public Location getLocation() {
        return player.getLocation();
    }

    @Override
    public String getName() {
        return "Paint";
    }

    @Override
    public String getAbilityType() {
        return UTILITY;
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
        return true;
    }
}
